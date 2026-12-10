# Android performance roadmap: eliminate redundant frame work

Research and implementation handoff, 2026-12-10. Target: Android Full 3D.
Baseline: TA26 (`50350f731`, versionCode 60). Testing checkpoint: TA28
(`159a69d2c`, versionCode 62); branch checkpoint `3b5cd9152`.
Reconcile the current branch, newer builds and device evidence before editing.
This is a research roadmap, not an implemented fix or a device certification.

## Executive decision

The Android bottleneck is primarily CPU-side frame preparation and submission,
not the small simulation tick cost measured in the current captures. Do not
rewrite the renderer, switch APIs, disable Full 3D, or reduce simulation
fidelity as a first response. Use existing renderer seams and eliminate work
that has no visible contribution, reuse work with provable invalidation,
then improve command locality without altering painter order.

A comparison with a separately maintained native RTS port informed these
principles. No private source, private commit identifiers, raw captures,
game assets or local paths are included here. The agent may consult that
reference in its authorized private workspace, but must not copy private
implementation or documentation into this public repository.

## Transferable performance patterns

| Reference pattern | TA existing implementation | Transfer or decision |
| --- | --- | --- |
| Cached terrain painter order, projected positions, visible rows and O(1) cell access | Full terrain atlas, mosaics, LOD and view-keyed segment cache | Retain current cache; profile copied bytes, camera churn and chunk-based reuse |
| Version-gated expensive map scans, rather than rescanning unchanged state | Fog-aware water corner and vertex sharing | Cache static shoreline eligibility, reject whole invisible cells/regions before dynamic foam work |
| Bounded texture caches, pinning and asset prewarm | SpritePages, persistent sprite cells, model pages, reduced meshes, cached body images | Improve page locality, eviction safety and measurable first-use work; do not duplicate caches |
| Cached pose/facing representations and static versus dynamic draw separation | Prepared model draws, depth-plane order cache, body images and strip simplification | Profile body emission, use valid pose/material/clip keys for reusable geometry; keep exact fallback |
| Spatial queries and content-validated pathfinding memoization | Spatial simulation subsystem; small measured tick cost | Spatial scenery candidate rejection first; simulation changes only after a real sim profile |
| Reused buffers and shared offset-based archive reads | HPI ranged reads, persistent presentation state, water scratch | Audit allocations, copies and archive decompression only where measured; avoid speculative loading rewrite |
| Separate render, present and simulation timing; deterministic stress replay | Frame-stat CSV, executor counters, benchmark suite and native checks | Fix counter semantics and create repeatable Android tests before judging FPS |
| Deadline-based frame pacing and cached render-target composition | Current captures show low swap and no material idle | Preserve pacing; profile target transitions and CPU submissions rather than imposing a lower cap |

The reference port's sprite/isometric workload is not equivalent to TA Full
3D model geometry, foam, fog and blend composition. Do not compare FPS across
different games as a speedup or port its renderer wholesale.

## Evidence: TA28 device capture

The latest capture is from build 62, with a Full 3D, 100% scale session
containing 129 one-second reporting rows. Previous sessions retained in the
archive were separated using the session field; never mix versions. The
table excludes t_ms=0 and nonpositive zoom. Buckets use explicit zoom100
ranges. Numbers below are medians of reported rows, not per-frame percentile
estimates and not a controlled A/B. The scenes and visible unit counts differ.

| zoom100 | TA26 n / FPS | TA27 n / FPS | TA28 n / FPS | TA28 visible units median |
| --- | ---: | ---: | ---: | ---: |
| 1-25 | 12 / 13.25 | 26 / 6.95 | 13 / 9.10 | 13 |
| 26-75 | 13 / 12.50 | 3 / 9.90 | 10 / 11.65 | 11 |
| 76-199 | 7 / 26.30 | 9 / 23.70 | 1 / 20.50 | 11 |
| 200-349 | 34 / 27.20 | 18 / 25.30 | 72 / 23.75 | 11 |
| 350-400 | no rows | 41 / 24.10 | 32 / 31.50 | 10 |

TA28 stage medians (milliseconds unless otherwise indicated):

| zoom100 | tick | draw | present | pdraw | sprites | model bodies | water surface | executor | swap | executor calls/frame |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1-25 | 0.41 | 39.63 | 52.98 | 46.32 | 15.51 | 8.29 | 0.00 | 5.34 | 0.63 | 825 |
| 26-75 | 0.80 | 20.64 | 59.54 | 55.86 | 10.96 | 9.72 | 16.68 | 4.81 | 0.82 | 636 |
| 200-349 | 0.50 | 8.82 | 29.91 | 25.99 | 0.80 | 19.90 | 0.36 | 2.28 | 0.90 | 116 |
| 350-400 | 0.55 | 6.66 | 23.12 | 19.94 | 0.44 | 16.20 | 0.19 | 1.68 | 0.84 | 91.5 |

Stages are nested: pdraw is part of present, stage/emission and executor
are not independent additions to total frame time. Small swap and tick
times do not prove GPU execution is free; use GPU traces if warranted.
The far draw stage is separate and expensive, so optimizing only the
executor or Full-stage emission cannot reach the target alone.

Water: all 16 TA28 rows with newly evaluated water corners had every new
corner outside sight and zero emitted water vertices. One row reports
80,343 newly evaluated corners, 80,343 outside sight, 12,719 skipped cells,
zero vertices, and 18.27 ms surface time. These geometry counters are
interval totals, not counts per frame.

Model: every one of the 129 new rows reports smbld=0. This does not by
itself prove the model LOD implementation is broken: setting, eligibility,
body-image path and accounting must be checked. A sample reports
43,717,740 polygons and 26,902,129 strips; these counters are invalid for
geometry analysis until the cumulative-count bug below is fixed.

## Source map and implementation order

### P0-A. Correct model telemetry before making geometry decisions

Files: `src/app/runtime_full.hpp`, `src/app/runtime_full_models.cpp`,
`src/app/runtime_full.cpp`, `src/app/runtime_frame_stats.cpp`.

At the TA28 revision, ModelStage::counts() explicitly returns counts
since the stage was made (runtime_full.hpp, around line 762).
ModelStage::begin_frame() resets body_lod_counts, not lifetime counts_.
runtime_full.cpp adds counts().polygons and strip_quads after emission
(around lines 2278-2279), then adds those values to the accumulating
phase totals. The frame logger differences the phase totals again.
This is a cumulative-of-cumulative accounting defect.

- Retain lifetime semantics for existing callers. Record before/after
  deltas for each emission or define a separate frame counter; ensure
  multi-pass views cannot double count. Handle stage replacement/reset.
- Verify body LOD counters also have correct per-emission/per-frame
  semantics and report why an eligible body chose original geometry,
  reduced geometry, or a cached image.
- Distinguish interval totals from per-frame counts; add actual rendered
  frame count and interval duration to the CSV if absent. Do not divide
  counters by rounded FPS as if it were the exact frame count.
- Add tests for repeated identical frames, multi-view emission, no-draw
  frames, session resets and stage recreation. Confirm expected polygon
  counts against a known tiny scene.
- Reuse diagnostics infrastructure, maintain backwards-compatible CSV
  parsing, and measure profiling overhead. No new geometry conclusions
  from the old inflated counters.

### P0-B. Reject invisible water before all expensive work

File: `src/app/renderer_water_classic.cpp` (surface, around lines 435-655).

TA26 shares water corners/vertices and reuses thread-local scratch.
TA28's shortcut tests the middle of a water cell only if both ends of
each coordinate lie in one visibility cell. Cells touching/crossing fog
boundaries still enter the corner loop. The sea-height-adjusted Y
coordinate also affects which fog cells are intersected.

- Add a conservative visibility-footprint query covering every grid
  cell touched by actual sample coordinates, including boundary samples
  and the sea-height adjustment. Test map-edge clamping and the real
  visibility callback semantics. Reject only when every possible sample
  is proven unseen; fall back to the old exact loop for uncertain cases.
- Reject invisible regions before foam colour, depth spline, wave, fetch
  and per-corner work. Check whether the existing per-view depth array
  and nine-neighbour may_foam tests can use a map/sea-level-revision
  shoreline mask. Invalidate on map changes, sea level or any mutable
  depth source; never cache wave time as static.
- Prefer compact row runs or bounded regional masks. Keep corner/vertex
  cache validity correct across skipped cells. Preserve blending, water
  reflections, shoreline pixels, and both fog styles.
- Add counters for candidate/visible/rejected cells and depth/colour/
  corner calls. Prove a fully hidden water view emits the same empty
  geometry without costly corner calls.
- Extend the existing water-classic and full-fog tests with fog boundary,
  mixed visibility, camera pans, nonzero sea level, visible shoreline,
  and sea-less map cases. Compare reference output before/after.

### P0-C. Far-zoom draw and sprite cost

Files: `src/app/runtime_match_render.cpp`,
`src/app/runtime_full_sprites.cpp`, `src/app/full_fog.cpp`,
`src/app/card/src/executor.cpp`, `src/app/runtime_full.cpp`.

The Full stage has a persistent sprite-cell cache, bounded by page owner
and evictions, subpixel culling, and a fog-cover path. It still emits
draws in world-list order; per-sprite fog coverage is computed before
page lookup. The executor's mergeable() requires consecutive draws with
matching target, page, level, blend, sampling, scissor and contiguous
indices. Most TA28 rows have zero merges. This is not evidence that
reordering translucent draws is safe.

- First instrument the separate draw_ms owner (match surface preparation,
  scene/draw-list construction, HUD, software bands, overlays and any
  fallback path). Confirm whether both software and Full world work occur
  or whether the CPU stage is legitimate planning; do not assume duplicate
  drawing. Keep simulation and UI timing separate.
- Profile candidates, culled items, fog-cover classifications, geometry
  generation, allocations and state transitions. Count merge rejection
  reasons, run lengths, atlas/page switches, blend and clip transitions.
- Add conservative spatial indexing for static scenery and query only
  intersecting map regions; preserve stable draw order and conservative
  bounds including elevation, animation, shadows and effects. Cache
  static list membership/metadata and invalidate on relevant mutations.
- Optimize all-visible and all-grey fog classifications where exact;
  retain pixel clipping for mixed cover. Measure whether per-region fog
  generation keys and reusable scratch eliminate repeated clipping.
- Improve texture page locality, page admission, exact state-compatible
  adjacent runs, and compatible draw geometry reuse. Merge only with
  guaranteed order/index correctness; no global material/depth sort.
  If a wider merge is proposed, demonstrate nonoverlap or proven
  commutativity and test overlapping translucent sprites.
- Measure whether CPU state validation or SDL geometry submission is
  costly before changing the executor. Existing state setters already
  cache some state. Keep card command validation and backend fallbacks.

### P0-D. Near-zoom body emission and strip geometry

Files: `src/app/runtime_full_models.cpp`, `src/app/runtime_full.hpp`,
`src/app/runtime_full.cpp`.

ModelStage already includes reusable geometry scratch, reduced mesh caches,
body images, kept plane orders, and worker preparation. The current
prepare_draws threshold is 64 draws; small scenes may not use workers.
Textured strips are intentionally used to preserve the original texture
mapping; the two-triangle shortcut and frame limits already exist.

- After P0-A, split time into mesh/pose preparation, depth order/cuts,
  texture selection, strip tessellation, vertex/index append and
  submission. Inspect body_detail setting and ModelStage eligibility.
  Report visible/cached/reduced/full body counts and fallback reasons.
- Test whether repeated static or unchanged-pose units can reuse prepared
  polygon/strip topology or exact body images. Reuse only with complete
  validity keys: model and piece poses/visibility, placement, zoom,
  projection, lighting, player palette, material/page generation,
  construction/cloak/damage effects, water, fog, target/scissor and
  all other geometry-affecting state. Separate transformable topology
  from view-dependent strips. Bound cache memory; use exact fallback.
- Evaluate batch state fragmentation and shared solid materials before
  merely reducing triangles. Investigate worker threshold and task size
  with real timings, immutable prepared data and ordered emission.
  Do not introduce SDL calls on worker threads or race world state.
- Validate moving/rotating units, animated parts, construction, terrain
  occlusion, shadows, water and transformed views. Preserve visual
  fidelity and existing settings; optional quality changes are separate
  from exact optimization and require explicit labeling.

### P1. Terrain, render targets, memory and simulation

- Current moved-target terrain cache replays copied batches, vertices and
  indices; the inspected code fills a cache on a repeated view key.
  Profile hit rate, bytes copied, cache churn and camera motion before
  optimizing. Consider immutable chunks with correct rebasing and page
  generation checks; preserve mosaics, sampling and fog.
- Count render target changes, resolves, upload bytes and blend changes;
  investigate event-driven reuse of static composition only where
  applicable. Never infer a Vulkan rewrite from SDL timings alone.
- Record allocation counts and PSS over repeated load/play/unload
  cycles. Review HPI range reads and cache behavior before proposing
  archive or memory changes. No unbounded caches.
- Leave simulation pathfinding, target acquisition and AI unchanged
  unless a reproducible large-battle benchmark identifies a hotspot.
  If needed, use bounded content-validated memoization and versioned
  invalidation; preserve determinism, RNG order and save compatibility.

## Benchmark and acceptance protocol

Read AGENTS.md, [conventions](conventions.md),
[testing](testing.md), and AndroidDevSkill in its authorized workspace.
Work on an isolated branch/worktree; do not force-push, touch unrelated
files, or modify shared release assets. Use existing benchmark infrastructure
(`src/app/battle-benchmark`, `src/app/benchmark-suite`), native renderer
checks and an installed-game headless suite; discover actual test names
with ctest -N. Keep game data, raw captures and credentials out of Git.

1. Pin TA26, TA28 and each candidate SHA, build flags, device/backend,
   display and render resolution, graphics settings, map, save/replay,
   seed, camera coordinates and zoom, visible unit/effect counts,
   thermal conditions and game mode. Use the same test scene for A/B.
2. Cover far overview (with fog and many features), mid over unseen and
   visible coast, near crowded base, 400% zoom, static camera and
   continuous camera movement, plus a large-battle simulation test.
   Include 2D/Basic/Legacy tier and turned-view smoke/regression checks.
3. Warm caches consistently; capture at least three interleaved
   30-second measured runs per condition where practical. Record actual
   frame count, p50/p95/p99 frame time, mean throughput, 1% low definition,
   stage times, draw state counters, allocation/cache and PSS data.
   Do not derive frame percentiles from one-second averages or compare
   unrelated scenes as an A/B.
4. Require exact deterministic state digests for unchanged simulation,
   save/load compatibility, and golden/reference screenshots for exact
   rendering changes. Report any deliberate visual difference separately.
   Run focused tests, full asset-backed ctest, doc-links/style/format/
   licensing checks, and ARM64 build; report failures and skips.
5. Keep improvements only when their owned metric improves on matched
   runs without significant regression elsewhere. As an initial
   engineering target aim for at least 20% less time in each confirmed
   hotspot; do not promise FPS. At roughly 9 FPS the far frame budget
   is around 111 ms, so 30 FPS needs about 78 ms removed and 60 FPS
   needs about 94 ms removed: small water-only changes cannot solve it.
6. Publish a verified signed candidate to the rolling testing release
   using the project's current policy and exact artifact provenance.
   Do not promote nightly until device acceptance; do not invent device
   results from CI or desktop tests. Update PROGRESS.md with evidence,
   SHA, run, test outcomes, limitations and next decision.

## Agent execution handoff

Implement in measured stages, starting with telemetry correctness and
conservative water rejection; parallelize independent investigations
where safe. In the same candidate cycle, attribute draw_ms and sprite
batch fragmentation, and implement the smallest demonstrated exact
improvement. Use corrected model metrics to decide the following body
optimization. Reconcile newer work rather than duplicating it. Do not
stop at another general research document: deliver source changes,
targeted regression tests, reproducible benchmark commands and verified
testing artifacts when the available environment permits. If device
access or installed game data is missing, explicitly record the gate as
unverified and retain the working baseline.

## Evidence provenance and limitations

TA source inspected at the TA28 revision: runtime_full.cpp,
runtime_full.hpp, runtime_full_models.cpp, runtime_full_sprites.cpp,
renderer_water_classic.cpp, card/src/executor.cpp, runtime_frame_stats.cpp,
runtime_match_render.cpp, full_presentation.hpp and HPI archive source.
See the branch's PROGRESS.md for prior checkpoints TA19 through TA28.
The aggregate diagnostics table above was recalculated from session-
separated CSV rows; raw captures are deliberately not checked in.
The historical reference was a selected source/commit/benchmark audit,
not an exhaustive proof that the other engine is fully optimized.
No runtime or benchmark was executed for this documentation commit.
