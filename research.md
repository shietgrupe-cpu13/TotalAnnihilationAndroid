# Research — how Beyond All Reasons & other Recoil games optimize, and what transfers to us

Date: 2026-12-08. Sources consulted are listed at the end; game-code
facts are from the public BAR and Recoil repositories (presets,
upkeep/hardware detection, CUS GL4, profilers) and Recoil docs/changelogs.

## Why this exists

Our measurements so far (see `PROGRESS.md`):

- TA01 TALogs: engine rendered ~9–17 FPS in a Canal Crossing match.
  Tick ~0.5 ms, CPU draw ~11–18 ms flat, and the **present path**
  (texture upload + quad draws + swap) dominating: 44.6 ms mean in
  no-construction seconds vs 117.2 ms in construction seconds.
- TA02 (published, awaiting TALogs) uploads only changed world
  texture bands and logs `upload_ms` / `present_phase_ms` /
  `up_bands=` separately, so the next measurement can split upload
  from swap.

BAR/Recoil is the closest mature reference: same genre, same
"$YEAR of units on screen" problem, and a decade of public
performance work. This file records what they actually do, and maps
each technique to our engine (Open Annihilation: CPU painters into
surfaces, presented via SDL textures in Legacy 3D; Full 3D GPU tier
currently cannot create its device on Android). It is a menu of
candidates, not a mandate — we only adopt what our own TALogs
confirm, per the standing rule.

## TL;DR

1. **BAR treats performance as settings + budgets, enforced in code.**
   Five graphics presets (lowest→ultra) are plain data mapping to
   engine keys; low-end hardware is auto-detected ("potato" GPU/CPU)
   and forced to safe values. Particle counts are hard caps
   (`MaxParticles`, and separately `MaxNanoParticles` for build
   beams). Shadows/water/reflections get their own resolution
   budgets. Nothing expensive is left unbounded.
2. **Recoil's renderer is LOD- and budget-driven everywhere:**
   ROAM adaptive terrain tessellation, per-pass LOD scales
   (normal/reflection/refraction/shadow separately), unit icons
   past a distance, texture atlases to cut state changes, batched
   GL4 unit shaders (CUS) with bind caching, and half-resolution
   distortion passes that are skipped entirely when empty.
3. **Recoil's sim is CPU-bound by design and they say so** —
   BAR's Lightbringer post calls the CPU (simulation) the main
   bottleneck with GPU headroom to spare. Their sim wins are
   multithreading with quality knobs (pathfinding, steering,
   collisions, animations). Our tick is 0.5 ms today, so this
   transfers only when large battles make tick grow.
4. **They profile like we now try to:** built-in widget/gadget CPU
   profilers, a GPU timer-query profiler read back non-blockingly
   three frames later, frame grapher, histograms. Lesson already
   learned the hard way here: a windowed/vsync number measures the
   display, not the renderer (a Recoil benchmark notes its windowed
   path "measures 16.68 ms = 60 Hz and says nothing about the
   renderer" — exactly our TA01 `perf.log` lesson).

## 1. BAR: presets, budgets, and hardware detection

### 1.1 Graphics presets are data (`luaui/Include/options/presets.lua`)

BAR's five presets differ in exactly the expensive subsystems:

| Setting | lowest | low | medium | high | ultra |
|---|---|---|---|---|---|
| bloom (deferred) | off | on q1 | on q1 | on q2 | on q3 |
| SSAO | off | off | on q2 | on q2 | on q3 |
| map edge extension | off | off | on | on | on |
| light effects (incl. screen-space shadows, flashes) | off | basic | full | full | full |
| **nano-particle lights** | **off** | **off** | on | on | on |
| distortion effects | off | on | on | on | on |
| snow weather | off | off | on | on | on |
| **particles cap** | **15 000** | **22 500** | **30 000** | **45 000** | **60 000** |
| GUI shader | off | off | off* | off* | off* |
| ground decals (GL4) | off | on | on | on | on |
| shadow quality slider | 1 | 3 | 4 | 5 | 6 |
| grass | off | off | on | on | on |
| LOS/attack range rings | off | off | on | on | on |
| CUS GL4 unit shaders | off | on | on | on | on |
| water mode | 1 | 2 | 2 | 2 | 2 |
| advanced map shading | off | on | on | on | on |

(\*gui shader value as in the current presets file.)

Read: every preset step is a budget decision. There is no
"particles: unlimited" — even ultra caps at 60 000, and lowest
still allows 15 000. Nano-beam *lights* are the first light effect
dropped at low presets.

### 1.2 Potato detection forces safe values (`hardware.lua`, `upkeep.lua`)

BAR detects weak hardware at options init:

- No GL4 → "potato GPU"; integrated Intel/AMD (non-Arc/non-RX),
  unknown Mesa vendor, or Nvidia < ~2.5 GB VRAM → potato.
- ≤2 physical/logical cores or < ~6.5 GB RAM → potato CPU.
- Potato GPU consequences: water mode 0, shadows off with a 1024
  shadow map, MSAA 0, (and ≥3 GB VRAM machines get CUS GL4 forced
  on instead).
- Shadow map size is computed from resolution × quality
  (`600 + min(10240, (vsx+vsy)·0.37) · quality·0.5`), not fixed.

BAR also simply hard-codes some choices for capable machines
(water bumpmapped, CUS GL4 on, GroundDetail 200 + ROAM on in
`luaintro/springconfig.lua`, `SmoothTimeOffset = 2`) and hides
those options from players.

### 1.3 Player-facing troubleshooting (their official page)

For crash/perf trouble BAR support tells players: fullscreen,
vsync enabled, **frame rate limit lowest**, **anti-aliasing off**,
**unit tracks 1 or lowest** — and driver-level triple buffering.
Community reports consistently name the same expensive toggles:
unit tracks/decals in late game, vsync behavior on some drivers,
and heavy Lua widgets (below).

## 2. Recoil engine techniques

### 2.1 Deferred rendering is optional and budgeted

- `AllowDeferredModelRendering` / `AllowDeferredMapRendering`
  default **0** in the engine; BAR builds its GL4 pipeline (CUS
  unit shaders, decals GL4, bloom, SSAO, light effects) on top,
  gated by the `cusgl4`/`cus2` config and preset toggles above.
- Reflection/refraction/shadow passes have **separate LOD scales**
  (`LODScaleReflection`, `LODScaleRefraction`, `LODScaleShadow`,
  plus ground-specific ones) — auxiliary passes are allowed to be
  cheaper than the main view.
- Water: five modes 0–4 (basic → reflective → reflective+refractive
  → dynamic → bumpmapped). Bumpmapped reflection has its own
  framebuffer size (`BumpWaterTexSizeReflection`, default 512) and
  amount (off / fast-skip-terrain / full); refraction is
  off or screen-copy. BAR's potato path forces mode 0.
- Shadows: modes −1 force-off, 0 off, 1 full, 2 fast (skip
  terrain); `ShadowMapSize` default 2048; shadow color buffer can
  be greyscale to save VRAM (`ShadowColorMode`).

### 2.2 Terrain: ROAM adaptive tessellation + compressed/streamed textures

- `ROAM = 1` (VBO mode): the terrain mesh is re-tessellated per
  frame by screen-space error (variance trees over heightmap
  patches); near terrain gets triangles, far terrain gets almost
  none. `GroundDetail` (default 60, range 4–200; BAR sets 200)
  bounds the tessellation budget — the *cap* is high but ROAM
  spends only what the view needs.
- SMF ground textures support hardware compression (S3TC/ETC2)
  and optional texture streaming (`SMFTextureStreaming`) to bound
  VRAM. `AdvMapShading` (terrain shaders) is a safe-mode-off toggle.
- Grass (`GrassDetail` default 7; BAR's GL4 grass widget) fades by
  distance (fade-end 8000 elmos in the widget config) and bends
  around units via an SSBO updated per frame — distance-faded,
  and simply off in low presets.

### 2.3 Units/features: icons instead of far LOD, atlases, batched shaders

- **Far units become icons.** `UnitIconDist` (default 200),
  `UseDistToGroundForIcons` (default ~0.95 — icon switching by
  height above ground, i.e. how big the unit appears), smooth
  fade start/vanish, icons-as-UI option, and an icon atlas
  (`$icons`, loadable directly from `icontypes.lua`). Note the
  history: Recoil **removed** the older far-2D-sprite *model* LOD
  (`UnitLodDist`, `/distdraw`) in 105-966 and replaced the concept
  with icons + shader LOD. BAR's infolog shows
  `UnitLodDist = 999999` legacy values floating around — the
  deprecated key is ignored.
- **Texture atlases** everywhere: projectile & Lua atlases
  (`MaxTextureAtlasSizeX/Y`, default 4096), unit textures tex1/tex2
  per def with a shared atlas path, ground-decal atlas (building
  plates, tracks, scars must live on the atlas), icon atlas.
  Fewer binds = fewer state changes.
- **CUS GL4 (BAR's custom unit shaders)** batches units by
  material "bin" (per-faction texture sets, features, wrecks…),
  caches bound textures across consecutive batches
  (`lastBoundTextures` mirror), sizes index buffers dynamically
  from 32 instead of a fixed 8192 max, and only processes units
  whose draw flags changed (engine callin added for exactly this).
  Construction/cloak/selection effects were folded into the same
  pipeline via per-unit uniforms (build progress in
  `userDefined[0].x`) — BAR notes this "significantly cuts down
  the performance overhead of cloaked units" vs a separate effect
  pipeline. (Their own comments also warn CUS is still expensive:
  one internal measure shows 110 FPS with old CUS vs 180 FPS
  without at 1440p with bloom+SSAO on.)
- **Preloading:** `PreloadModels` default on;
  `Spring.PreloadUnitDefModel` loads models/textures on a
  background thread (wrecks + build options included). A texture
  memory pool (`TextureMemPoolSize`) can be skipped to save
  ~512 MB statically allocated at some fragmentation risk.

### 2.4 Particles & effects: hard caps, and nano particles are capped separately

- `MaxParticles`: engine default 10 000, runtime-changeable.
  BAR presets raise it (15k→60k, §1.1) — i.e. the *content* wants
  more than the engine default, so the game budgets it explicitly.
- **`MaxNanoParticles`: default 2000.** Recoil caps build/repair
  nano particles as their own budget, separate from general
  particles. (Nano particles were also made unsynced and
  particle-capped in the engine.)
- CEG (custom explosion generator) cost scales with damage for
  default explosions (`basedamage` formula in the CEG docs:
  smoke/dist/debris/spikes/flash counts all grow with damage) —
  content authors budget spawner counts per effect.
- BAR's distortion FX renders its volume pass at **half
  resolution** ("2 costs a quarter of the fragment work") and
  **skips the screen-copy + combine passes entirely when no
  volume produced a fragment**, using an occlusion query read
  back non-blockingly three frames later.
- Lightbringer (BAR's dynamic-lighting update): deferred unit/
  weapon lights in the G-buffer; `lighteffects_nanoparticlelights`
  toggles lights emitted by nano particles. BAR's own framing:
  lights are "close to completely free" *because* the deferred
  pipeline amortizes them — the cost model only works inside that
  pipeline (see §4 for why we can't copy this directly).

### 2.5 Ground decals and unit tracks

`GroundDecals` controls building plates, unit tracks/footprints
and explosion scars — all drawn into a decal atlas. BAR caps the
value at 3 in `springconfig.lua`; presets turn decals off at
lowest; support pages tell players to set tracks to lowest when
stable. Decals are **persistent marks**: by construction they
keep changing ground pixels, which matters for any dirty-region
upload strategy (§4.2).

### 2.6 Simulation: multithreading with explicit quality knobs

Recoil's CPU wins are mostly here (BAR: "main performance
bottleneck is the CPU, due to the heavy simulation workload"):

- **QTPFS pathfinding overhaul** (105-2314): multithreaded
  requests and graph updates, path-cache grouping/sharing between
  requests, cheaper node layers; quality/performance modrules
  including `pfRepathDelayInFrames` (default 60 frames = 2 s
  between progress checks — repathing less often is a *budget*),
  node-search caps (absolute and relative-to-map).
- **Multithreaded steering & collisions** (105-1214) with update
  rates cycled over 3 sim frames by default
  (`groundUnitCollisionAvoidanceUpdateRate`,
  `unitQuadPositionUpdateRate`): do each unit's expensive update
  every Nth frame, staggered — a direct CPU budget knob.
- **Multithreaded animations** (`AnimationMT`, on by default),
  multithreaded bounding-volume/weapon-vector updates
  (in newer versions always-on behind the same idea).
- `PathingThreadCount`, and `ThreadPinPolicy` — pin worker
  threads to performance cores (1 = system default, 2 = exclusive
  P-cores, 3 = shared P-cores). On a big.LITTLE phone this is the
  one sim-adjacent knob with an obvious Android analogue.
- The older `UsePBO` setting is deprecated ("already did
  nothing") — a reminder that some classic GPU-upload advice is
  dead on modern drivers (see our SDL-texture case in §4).

### 2.7 Lua/UI: profiled, allocation-aware, and measured per-widget

- BAR ships three profilers: **Widget Profiler** (wraps every
  widget callin; CPU time + allocation rate per widget),
  **Gadget Profiler** (synced side, `luarules profile`), and a
  **GPU Profiler** (GL timestamp queries around every draw callin,
  read three frames later *without waiting*; frames still pending
  are counted as pending, never averaged as zero). Plus a Frame
  Grapher and histogram widgets for engine internals.
- Recurring widget patterns in BAR code: localize every
  `Spring.*`/`gl.*` call used in hot paths; cache view geometry;
  reuse row tables instead of allocating per frame (profiler code
  keeps `clickableRows` reused); draw text in one begin/end batch
  ("a draw per string cost 0.8 ms of CPU per frame"); cache
  display lists and rebuild only when contents change.
- One bad widget can halve FPS: Zero-K players report disabling
  the *Map Edge Extension* widget taking them 15→30 FPS at lowest
  settings; BAR presumably for the same reason defaults it off
  below medium (§1.1).
- `UseLuaMemPools` (memory pools for Lua VMs) is an engine config;
  BAR's infolog shows it 0 — pools are a choice, not free.
- Idle throttling: BAR has a "Limit idle FPS" widget that raises
  the vsync divisor when the mouse/camera have been still,
  reserving full rate for input.

### 2.8 Frame pacing & interpolation

- `VSync` modes: −N adaptive, +N standard, 0 off (new default −1
  adaptive in 105-1214). BAR support recommends vsync **on** with
  frame limit at lowest for stability; other players report vsync
  halving FPS on specific drivers (Intel Arc reports) — present
  behavior is driver-sensitive, which is precisely why our
  `present_phase_ms` split matters before touching pacing.
- `SmoothTimeOffset` (BAR sets 2; docs recommend 2–3): smooths
  the interpolated frame-time offset between sim frames. This is
  the Recoil analogue of our presentation-alpha interpolation —
  when frame times jitter (our construction seconds do), smoothing
  trades a little latency for steadier motion.

## 3. Other Recoil games (same engine surface)

Recoil powers (per recoilengine.org): Beyond All Reasons, Zero-K,
Metal Factions, Total Atomic Power, Tech Annihilation,
SplinterFaction, Mechcommander: Legacy. They share the same
config/preset surface; game-specific optimization mostly happens
in content budgets (CEG counts, model/texture sizes) and Lua
widgets rather than engine forks.

Zero-K specifics worth noting:

- Lobby graphics presets write plain `springsettings.cfg` keys
  (the same keys as above); ZK's own troubleshooting for early
  deferred-rendering builds was literally "set
  `AllowDeferredMapRendering = 0`, `AllowDeferredModelRendering = 0`,
  `LogFlush = 0`" — i.e. turning the deferred path off was the
  fix on weak hardware.
- ZK ships a **Benchmarker** tool: run engine/mod variants under
  fixed configs (per-run `springsettings.cfg` + mutators),
  collect named stats (`!transmitlobby pathing validity:0.3`,
  `max gameframe ms`), auto-bisect regressions. Our TALogs
  protocol is the manual version of this; worth borrowing the
  *fixed-scenario* discipline (same map, same scripted actions)
  when we A/B present-path changes.

## 4. Mapping to our engine (Open Annihilation on Android)

Our shape is different from Recoil's, and that decides what
transfers:

- **Ours today:** CPU painters draw the match into CPU surfaces
  (tick 0.5 ms, draw ~14 ms at ≤12 units drawn), then surfaces are
  uploaded as SDL streaming textures and presented
  (Legacy/accelerated tier). Full 3D (SDL GPU device) cannot be
  created on this Android device (`SDL_HINT_GPU_DRIVER vulkan
  unsupported`).
- **Recoil/BAR:** GPU-forward/deferred GL4, models never touch CPU
  surfaces; their "upload" problem is asset streaming, not a
  full-screen texture copy per presented frame. Their CPU problem
  is simulation + Lua.

So the transferable lessons are mostly the *budget* ones, plus
two present-path ideas (half-resolution effects, dirty-region
uploads). Ranked candidates for us, each gated on TA02 TALogs:

### 4.1 Present-path budgets (if `present_phase_ms` stays high after TA02)

- **Render the present at a fraction of native density.** BAR's
  distortion pass runs at ½ resolution for a quarter of the
  fragment/upload cost; bump-water reflections get a 512-texel
  budget regardless of screen size. Our analogue: present the
  world/HUD layers at 0.75× or 0.5× window density and let SDL
  scale. This is a visual-accuracy tradeoff to decide explicitly,
  not an invisible fix — but it is the single largest lever on
  upload+swap bytes (2712×1220 currently).
- **Halve upload bytes with RGB565.** We already convert to
  RGB565 on the software-window path; on Android the layer format
  is XRGB8888 (4 bytes/px). RGB565 halves upload bandwidth at a
  banding cost. TA02's `upload_ms` before/after dirty bands tells
  us the upload share that this would halve.
- **2D dirty tiles instead of full-width bands.** TA02 uploads
  changed *bands* (full-width 32-row strips, mirroring our HUD
  code). If `up_bands` comes back high (>50%) because activity is
  spread across many row bands, per-tile dirty rects (like the
  decal atlas's per-region updates, or our own TiledTexture
  tiles) upload only changed *rectangles*. Note decals/tracks in
  TA keep ground bands dirty — same caveat as Recoil §2.5.
- **Pacing audit before pacing changes.** `SmoothTimeOffset`
  lesson: jitter hurts perceived smoothness more than a slightly
  lower steady rate. Our paced rate flips 30↔120 with input
  activity; if TA02 shows present dominated by swap waiting,
  check vsync setting effects in our own prefs before changing
  pacing (BAR support's "vsync on + frame limit lowest" advice is
  driver-specific; don't copy blindly).

### 4.2 Draw-phase budgets (for the large-battle measurement we still owe)

- **Distance-based representation switching.** Recoil replaced
  far model LOD with icons; we already have unit-as-dots at some
  zooms (`units_as_dots` in frame draws). At zoom-out with
  hundreds of units, switching models→dots/icons earlier is the
  cheapest draw saving available, exactly analogous to
  `UnitIconDist`/`UseDistToGroundForIcons`.
- **Particle caps.** `MaxNanoParticles` (2000) exists because
  build beams are a *budgeted system*, not because one beam is
  slow. TA01 showed nano draw is flat today; a cap protects the
  100+-builder case. Same for explosion effects in big battles.
- **Half-resolution / skip-when-empty for full-screen effects.**
  Water animation, fog, shadows: BAR caps reflection resolution
  and skips empty distortion passes with deferred query reads.
  Our draw stats (`busiest frame: 129 136 vertices … sprites
  23 686`) give the vertex side; if draw_ms grows with unit
  count, sprite *count* (23.7k sprites at ≤12 units drawn is
  mostly ground/shadow/effect sprites) is where to look first.

### 4.3 Profiling parity (cheap, do regardless)

- BAR wraps *every* UI/gadget callin and times it; we have
  per-second native stats. The transferable principle: **never
  average pending/unmeasured work as zero, and never report a
  display-cadence number as engine FPS** (their GPU profiler
  counts pending frames separately; we learned this from
  `perf.log`).
- If Full 3D ever works on Android, GPU timestamp queries are the
  next split to add — Recoil exposes no GPU timer to Lua either,
  and their profiler had to go through the engine. SDL GPU has no
  timer-query surface we can use today; park this.

### 4.4 Threading (measure first)

- `ThreadPinPolicy` (pin workers to performance cores) has a real
  Android analogue for our `draw_pool_` conversion threads and
  any future job pools: on big.LITTLE, conversions landing on
  little cores would show up directly in `upload_ms`. Check only
  if TA02 `upload_ms` remains high *with few bands uploaded*.
- Recoil's sim multithreading (QTPFS, steering, animations)
  transfers only if large-battle `tick_ms` becomes the bottleneck
  our TALogs measure — it is 0.5 ms today. The *knob pattern*
  (stagger per-unit updates over N frames; repath-delay budget)
  is the part to remember, not the implementations.

### 4.5 Settings & defaults (BAR "potato" lesson)

- BAR auto-detects weak hardware and forces safe values; called
  out options (water, CUS) are hidden above the threshold.
  Analogue for us, *only if TA02+ measurements justify it*:
  first-run Android defaults for density/particles/vsync chosen
  from device class, with the upstream in-game settings left
  untouched and runtime-switchable. No gameplay-rule changes —
  presentation budgets only, consistent with project rules.

### 4.6 What not to copy

- **Deferred/CUS GL4 pipeline:** needs GL4-class rendering;
  BAR itself treats no-GL4 as potato. Our Android Full 3D device
  creation currently fails before any of this is reachable. The
  nano-particle-*lights* lesson also doesn't transfer: in their
  deferred pipeline lights are cheap by construction; our nano
  particles are CPU pixels whose cost we measured directly
  (flat draw, present-correlated).
- **Desktop driver advice** (triple buffering settings, monitor
  overclocking, etc.): Android present path is BufferQueue/EGL;
  BAR's own Intel/AMD driver sagas underline that present behavior
  is per-driver — measure ours.
- **Content-side budgets** (BAR unit/CEG authoring limits): we
  ship the original TA content; we can only budget *runtime*
  counts, not retune assets.

## 5. Decision tree for the TA02 TALogs

### TA02 outcome (TALogs 2026-12-08 10:46 Manila, build 29) — branch taken

Measured over 188 active match seconds (Canal Crossing, zoom 0.49,
busiest frame 98 508 vertices):

- `upload_ms` collapsed to **~3.3 ms mean** and is flat vs construction
  (corr(nano, upload) = −0.05). The dirty-band upload works — and
  was never the dominant cost.
- `present_phase_ms` is **~95% of present** and tracks construction:
  34.1 ms mean at `nano=0` (20.0 FPS) vs 132.4 ms at `nano>=150`
  (6.8 FPS); corr(nano, present_phase) = 0.797. Overall FPS did not
  improve vs TA01 (~14 avg).
- `up_bands=` logged `0/0` throughout TA02: a recording bug (the
  per-frame counts were reset between present and the stats roll).
  Fixed in TA03 with persistent members reset at present entry.
- TA03 therefore splits present_phase into `pdraw_ms` (layer draws
  before finish), `pfinish_ms` (touch/placed/OA layers to the swap)
  and `swap_ms` (`SDL_RenderPresent` itself). Read those next:
  swap-dominated ⇒ pacing/present-mode experiments (§4.1);
  finish-dominated ⇒ touch/OA layer uploads during input;
  draws-dominated ⇒ HUD strip/world quad GPU cost (density/RGB565).

**TA03 outcome (TALogs 2026-12-08 11:19 Manila, build 30):** the
draws sub-phase owns construction cost — `pdraw_ms` 27.7 ms mean at
`nano=0` (27.3 FPS) vs 100.5 ms at `nano>=150` (7.7 FPS),
corr(nano, pdraw) = 0.702; `swap_ms` ~1.1 ms flat (swap does not
block), `pfinish_ms` small (2.5 ms mean). `up_bands` still `0/0`,
consistent with the magnified (zoom > 1) accelerated path during
construction, which uploads no world tiles (its overlay bands now
counted in TA04). TA04 therefore logs `mag=`/`zoom100=` per second
and times the world draw itself (`wdraw_ms`: `draw_scaled_world`
incl. prescale target switches, or `draw_one_to_one`) separately
from clear/scale-mode/HUD-strip draws.

**TA04/TA05 outcome (TALogs 2026-12-08 11:45–12:38 Manila):** the
magnified accelerated path never ran (`mag=0` in all 277 TA04/TA05
active seconds, even at zoom 2.6–3.4 while building) — the actual
presenter is `present_full_match_layers` (Full presenter over the
Legacy CPU canvas; keyed-overlay upload, executor batches), which
TA04's `wdraw` timing did not cover (`wdraw_ms=0.00` throughout)
and TA05's prescale bypass therefore barely touched (only HUD
strips via `sharp_draw`: `pfinish_ms` 3.5 → 1.3–1.8 ms).
Construction `pdraw_ms` is unchanged (~100 ms, ~8 FPS) in TA05 —
**prescale was not the bound; no improvement is claimed.**
Remaining owner: inside `present_full_match_layers` — batch build
vs `executor.execute` (SDL_RenderGeometryRaw runs). TA06: log the
already-accumulated `full.build_ns`/`execute_ns` + executor
draw-call/target-switch deltas, then correct the larger one
(batch coalescing/cache, switch reduction, quad reduction) —
the CUS-style batching lesson, applied to the executor path.

**TA06 outcome (TALogs 2026-12-08 13:36 Manila, build 34) — user's
particle discovery confirmed and refined:** the Full effects pass
(`ffx_ms`) owns zoomed-in construction/D-gun cost: 75.5 ms mean at
`nano>=100` vs 7.2 ms at `nano=0` (corr 0.763), worst seconds
120–124 ms at zoom 4.0 with build/stage/exec all small. Mechanism:
the distortion (`Pass::world`) path reads the effect bounds back
(`SDL_RenderReadPixels` — "the processor waiting for the card"),
converts, processes per-pixel on CPU, and re-uploads; cost ∝
bounds area, and D-gun explosions/nano lathes are heat sources.
A second regime at zoomed-out overview (zoom ≈0.43) is owned by
batch build + stages (`fbuild` ~55–59 ms + `fstage` ~57–65 ms,
even at `nano=0`); executor execution is cheap in both regimes
(`fexec` 1.5–11 ms). **TA07 (pushed):** on Android, effect bounds
over 1/8 of the battlefield fall back to the light pass (no
readback; distortion dropped for that frame, lights kept) —
the BAR lowest-preset pattern (distortion off when it costs),
gated by measured bounds area. Overview build/stage caching is
the next candidate after TA07 validation.

**TA07 outcome (TALogs 2026-12-08 15:04 Manila, build 35):**
partial improvement — construction (`nano>=100`) present
132.3 → 98.6 ms, `ffx` 75.5 → 58.3 ms mean, FPS 7.0 → 9.4 vs TA06
(different session lengths, directional). Worst seconds still
spike 106–127 ms at zoom ≈4 with *small* bounds: the readback
sync wait itself dominates there, not area. **TA08 (pushed):**
Android light-pass fallback also at zoom ≥ 2.0 whenever
distortion would read back; distortion survives only at low
zoom with small bounds. Overview `fbuild+fstage` (~120 ms at
zoom 0.43 in TA06) is the following target.

**TA08 outcome (TALogs 2026-12-08 15:35 Manila, build 36):**
worst construction `ffx` fell 126.6 → 98.8 ms, but the light
pass itself still costs ~94 ms mean in sustained zoom≈3.3
construction (per-pixel composition over the bounds dominates
once the readback sync is gone; corr(nano, ffx) = 0.913).
Session composition differs from TA07, so mean comparisons
are directional only. **TA09 (pushed):** an Android governor —
effects passes over 40 ms trigger a 30-frame skip cooldown
before re-probing, bounding sustained effects cost while
leaving light moments untouched. Overview build/stage regime
is next after TA09 validation.

**Postscript (same day):** the governor was superseded before
device validation by the bulk fix — Android skips the CPU
effects pass outright (the TA07/TA08/TA09 thresholds were
noted as inefficient piecemeal fixes chasing one root cost:
readback + per-pixel composition over large bounds). Effect
sprites/stages still draw; only CPU lighting/distortion is
dropped on Android. Published as the next TA## on validation.

**TA09 outcome (TALogs 2026-12-08 16:35 Manila, build 38): bulk
skip validated.** `ffx_ms` ≈ 0.0–0.1 ms in every second (worst
in session 0.08 ms); construction (`nano>=100`) present
129.9 → 46.5 ms and FPS 6.7 → 17.1 vs TA08, corr(nano, present)
0.91 → −0.01. The remaining bound is the zoomed-out overview:
at zoom ≈0.29–0.47, batch build + stages reach ~230 ms
combined (3.5 FPS worst seconds) even at `nano=0` — identical
batch appends rebuilt every frame at a static far camera.
TA10 candidate: cache terrain/fog appends keyed by
(camera, zoom, fog revision); far-zoom stage reductions next.

When later TALogs arrive, read `upload_ms`, `present_phase_ms`,
`up_bands=changed/total` per construction vs idle second:

- **`upload_ms` collapsed (< ~10 ms), `present_phase_ms` still
  ~100 ms in construction seconds** → swap/present queue is the
  bound. Next candidates in order: 2D dirty rects are pointless
  here; try (a) vsync/pacing audit from our prefs, (b) density
  fraction present (§4.1) as an explicit experiment, (c) RGB565.
- **`upload_ms` still high and `up_bands` high (>50%)** → bands
  are too coarse. Next: 2D dirty tiles (§4.1), then RGB565 /
  density fraction.
- **`upload_ms` high with `up_bands` low** → per-byte cost is the
  problem (conversion on wrong cores, lock stalls): thread
  placement (§4.4), RGB565, or density.
- **Construction seconds now match idle seconds** → upload was
  the construction cost (via changed-pixel volume). Ship it,
  then aim at the large-battle draw/tick protocol (§4.2) before
  any more present work.

## Can Beyond All Reasons be ported to Android? (feasibility research, 2026-12-08)

Short answer: **not as a practical near-term port.** There is no
existing Android build of BAR or Recoil, and the two historic
blockers — desktop OpenGL 4.3+ compatibility-profile graphics and
ARM floating-point determinism — have only recently been proven
solvable on Apple Silicon (via Mesa Zink → Vulkan → Metal, and
upstream ARM64 streflop). Translating that recipe to Android/Mali
is a multi-month engine-port project with real feature-level risk
on Mali Vulkan, before even counting BAR's CPU-bound simulation
on a phone, its mouse/keyboard UI, and its Java lobby. The
practical ways to play BAR “on Android” today are streaming from a
PC (Moonlight/Steam Link) or hobbyist Termux/container stacks on
Adreno. Our Open Annihilation port remains the right vehicle for
TA on phones; this section records the evidence so the question
doesn’t need re-litigating.

### What BAR/Recoil actually require

- **Platforms today:** Windows and Linux x86_64 only (official
  download page). Minimum spec on the BAR site: quad-core 2.7 GHz
  CPU, GTX 960-class GPU, **12 GB RAM** (16 GB recommended), 4 GB
  install (20 GB advised with maps/replays). Flathub: x86_64 only.
- **Graphics:** OpenGL 4.3+ (compatibility profile — deprecated
  legacy features included) is a hard requirement. BAR's own Mac
  notice: *“No support for OpenGL 4.3 by Apple”* plus *“Dependency
  on a library not supporting ARM architectures.”* Recoil exposes
  raw GL (up to 4.6 compat) directly to game Lua, and BAR widgets
  depend on it: GL4 is “completely hard required … minimum 4.3”
  (upstream maintainer, on widget dependencies — health bars
  break without GL4 because they use shader storage buffers).
  Android offers OpenGL ES 3.x only — no desktop GL, no
  compatibility profile, GLSL ES shaders instead of GLSL 420/430.
- **Simulation:** lockstep-deterministic multiplayer — every
  client recomputes the whole sim and must be bit-identical.
  Synced FP runs on **streflop** (soft-float determinism library);
  synced Lua math is also streflop-routed. One ULP anywhere is a
  desync. BAR is CPU-bound by its own team's framing (sim + Lua
  gadgets; GPU usually has headroom) — phones are weakest exactly
  there (single-thread + thermals).
- **Build deps (desktop Linux list, for scale):** SDL2, GLEW,
  OpenAL, FreeType, fontconfig, DevIL, libcurl, minizip, jsoncpp,
  libogg/vorbis, libunwind, p7zip, gflags — all cross-compilable
  in principle, none trivial under the NDK/Bionic.

### Blocker 1 — graphics API: translation is the only proven route

- **Native Vulkan renderer: does not exist yet.** Upstream issues
  #936 (Metal hub), #2852 (Vulkan backend) and #3137 (staged
  Vulkan proposal, 2026-07) agree: rendering is spread across the
  engine and Lua APIs; a backend abstraction interface must land
  first, then backends. A previous Vulkan shim was removed after
  crashing many clients; the rendering lead has left. Foundation
  smoke-test PRs exist; no shipped Vulkan renderer.
- **Translation route is proven on Apple Silicon:** Mesa **Zink**
  (GL→Vulkan) → KosmicKrisp/MoltenVK → Metal gives a GL 4.6
  compatibility context; an unofficial macOS port now plays BAR
  natively and in sync (ExaDev fork lineage; Zink→KosmicKrisp
  graphics PR #2991). Its porting principles are explicit:
  *“Translate the graphics API, never shrink it”* — because Lua
  widgets call GL directly, the full compat surface must be
  provided. Even there, geometry-shader widgets (unit icons,
  health bars, range rings, some particles) simply disable
  themselves on Metal (no GS stage).
- **Android analog would be Zink → Vulkan directly** (no Metal
  layer): Zink on Android exists in container/Termux stacks
  (Turnip on Adreno is mature; PanVK on Mali is experimental but
  progressing — Vulkan 1.3/1.4 on kbase, Zink listed as the OpenGL
  path). UTDeck's Zink-on-Android test measured ~half the vendor
  GLES frame rate on a trivial scene. On Mali specifically,
  reports from the Droidspaces-Mali stack are sobering: Zink
  reaches only ~GL 3.1 there — geometry shaders hidden (Mali
  compiler crashes on Zink-generated GS), and the vendor Vulkan
  driver lacks `logicOp`, `fillModeNonSolid`, `shaderClipDistance`
  and `wideLines`, which caps Zink's feature level. Recoil has
  fallbacks for some blend modes (darken/minimum composed modes in
  its executor capabilities), but BAR's GL4 widget surface
  (SSBOs are fine on GLES 3.1+/Vulkan; GS and compat-profile
  legacy state are the gaps) would degrade unevenly.
- **Precedent for a native rewrite:** `recoil-metal` (native Metal
  renderer) reached a terrain-only milestone — 2.1M triangles,
  one texture, no water/GUI/sim — as a multi-stage project. A
  full renderer rewrite for Android Vulkan is larger than that.

### Blocker 2 — determinism on ARM: solved upstream, exacting on Android

- Historically the killer: streflop had no ARM support (2015
  Spring ARM/Android proposal rated “medium to very high”; BAR's
  Mac notice cites the ARM-unsupported library — streflop).
- **2026 update:** upstream merged ARM64 deterministic FP
  (PR #2819): streflop NEON mode with fixed FPCR (DN=1, FZ=0,
  round-to-nearest), `sse2neon` for SSE intrinsics (precise-FP
  knobs **off**), `-ffp-contract=off` globally (one emitted FMA =
  a 1-ULP desync), no fast-math anywhere, and a cross-arch
  `sync-test` gate (52 080 ops bit-exact vs the x86_64 SSE
  reference; full-demo replay certification). The macOS port
  plays public multiplayer in sync on this foundation.
- **Android delta:** the macOS recipe also needed fleet-parity
  work for clang-vs-gcc FP literal demotion (`-fsingle-precision-
  constant` is gcc-only; they swapped in gcc-built glibc dbl-64
  objects and hash-gated asin/acos families). Android's NDK clang
  + Bionic libm is a *different* libm from glibc — the same parity
  problem returns in a new form (likely: build the dbl-64 objects
  the same way and gate with the libm hash harness, plus run the
  streflop sync-test on device). Feasible, but it is a
  certification project, not a compile flag: several person-months
  of the macOS port went exactly here.
- ARM64 Linux builds now exist upstream (docker `arm64-linux`
  image; 2026.07 “ARM64 support”), which de-risks “does Recoil
  compile/run on ARM64 glibc” — Android adds Bionic libc, SDL2
  Android activity plumbing, scoped storage, and no X11/Wayland
  (SDL_VIDEODRIVER=android → ANativeWindow EGL/Vulkan surface).

### Blocker 3 — game shell: lobby, input, audio, files

- **Lobby:** BAR's launcher/lobby (Chobby) is a Java app. Android
  replacement = new minimal native lobby (account, battle list,
  startscript generation, pr-downloader content fetch) — a
  product-sized chunk on its own. (Upstream is migrating engine
  UI toward RmlUi 6.x, which may help long-term; BAR's shipped UI
  is still LuaUI widgets.)
- **Input:** LuaUI assumes mouse + keyboard everywhere (grid
  menu, hotkeys, camera keys). Touch needs an input layer and
  widget-level adaptation; mouse emulation alone makes an RTS
  nearly unplayable, as any phone-RTS player knows. Our own OA
  touch HUD took dedicated work and is not reusable here (different
  UI stack entirely).
- **Audio:** OpenAL Soft builds for Android; EFX extensions BAR
  wants are the usual caveat (the macOS port had to swap
  openal-soft for the same reason).
- **Storage:** ~4 GB base + maps (20 GB advised) in app-private
  storage is fine on modern phones; the downloader/lobby flow
  must be rebuilt for Android sandbox paths.

### Blocker 4 — performance envelope on a phone

- BAR's minimum desktop spec (GTX 960, 12 GB RAM, quad 2.7 GHz)
  already sits at/above a POCO X7 Pro-class phone (Mali-G720,
  8–12 GB unified memory shared with the OS/GPU, Dimensity 8400
  big cores well below desktop single-thread). The macOS Zink
  port needed a whole performance campaign (6.8 → 32+ FPS on
  heavy cells, on desktop-class Apple GPUs) just to make the
  translation stack respectable; a phone adds Zink CPU overhead,
  tile-based Mali fragment costs, unified-memory bandwidth, and
  thermal throttling on top of BAR's CPU-bound sim. Early-game
  at potato settings might run; BAR's defining hundreds-of-units
  battles would not, on either CPU or translation overhead.
- BAR's own “potato” detection would classify every phone as
  potato (no GL4 → potato GPU path forces water 0/shadows off/
  MSAA 0) — but the GL4 widget layer is still required to run at
  all, so potato presets don’t remove the API blocker.

### What already exists nearby (not an Android port)

- **macOS Apple Silicon port** (unofficial, Zink→KosmicKrisp):
  proves the translation + ARM-determinism recipe end-to-end,
  multiplayer included. It is the template an Android effort
  would copy — with Vulkan directly instead of Metal, and Mali
  feature gaps instead of Apple's.
- **Termux/container stacks** (Termux:X11 + Mesa Turnip on
  Adreno; PanVK-on-kbase for Mali; Droidspaces/PanPlay): run
  desktop GL software on phones today at hobbyist quality;
  Mali support is explicitly experimental (GL ~3.1 via Zink in
  the Droidspaces-Mali report).
- **Streaming:** Moonlight/Steam Link/Parsec from a PC — works
  today; input (mouse/keyboard for an RTS) is the constraint,
  best with tablet + mouse/keyboard or cloud PC.
- **Headless/dedicated on Android:** the sim-only build is the
  easiest slice (ARM64 determinism already upstream) — but a
  phone as a BAR server has no player value without a client.

### Verdict and realistic sequence, if ever attempted

Feasible in principle, **not feasible as a side project**: the
work is (1) NDK build of Recoil + deps (SDL2 Android, OpenAL Soft,
FreeType…), (2) on-device determinism certification (sync-test +
libm parity vs the x86 fleet — the macOS recipe, adapted to
Bionic), (3) Zink-on-Vulkan bring-up on Mali (or PanVK) with a
terrain-only smoke test, accepting GS-widget loss, (4) minimal
native lobby + touch input layer, (5) a performance campaign
against potato presets. Steps 2–3 are the multi-month risks;
step 5 may still cap late-game at unplayable on phones. The
upstream native-Vulkan direction (#2852/#3137), if it ever lands,
is the only path that makes Android BAR look ordinary — and its
own maintainers describe it as “grinding” work not scheduled soon.

For this project the conclusion is unchanged: **Open Annihilation
on Android is the TA-on-phone vehicle** (SDL3+GLES2, measured and
improving: TA07–TA09 effects-pass work in the FPS section above);
BAR-on-Android should be revisited only if upstream ships a
Vulkan renderer or a maintained Zink-on-Mali stack matures.

## Roadmap: full TA compatibility & optimization on Android (our port)

*Added 2026-12-08 at the owner's request. Targets are measured-first:
each step lands only if TALogs confirm its bottleneck, on the
identical protocol/zoom A/B used since TA02.*

### Compatibility checklist (TA on Android via Open Annihilation)

Done and device-verified: launcher with auto-discovery + SAF
fallback + All Files path; all archive types (`.hpi`/`.ufo`/`.ccx`/
`rev31.gp3`, incl. `totala1.hpi`); forced landscape; SDLActivity
`:game` process isolation; persistent signing + TA## nightlies;
16 KB page-size alignment of all shipped `.so` files (verified
2026-12-08 by ELF inspection of TA09 APK — Android 15+ safe);
AAudio low-latency sound; touch UI (upstream OA touch-first).

Gaps to close, in order:

1. **Full 3D turned-view device on Android.** The match currently
   falls back Full→Legacy because `SDL_CreateGPUDevice` finds no
   backend, and the explicit `"vulkan"` hint is rejected
   (`SDL_HINT_GPU_DRIVER vulkan unsupported`). The bundled
   `libSDL3.so` *does* contain the Vulkan GPU backend (verified
   by strings), so this is a driver/feature negotiation failure
   (device feature/extension requirements vs the Mali Vulkan
   driver), not a missing backend. Next probe: log
   `SDL_GetGPUDrivers()` and the exact failing requirements, try
   the default driver selection with SPIR-V only. If the device
   can be created, A/B Full vs Legacy presenter on TALogs —
   GPU-resident terrain may beat the executor path at overview.
2. **Cross-platform determinism proof:** record a demo on the
   phone (`.oademo` already records), replay it on desktop OA of
   the same build (and vice versa) — proves (or refutes) Android↔
   desktop lockstep for online play. Until measured, treat
   cross-play as unverified.
3. **Content coverage tests:** Core Contingency + Battle Tactics
   archives, custom maps/mods (`.ufo`/`.ccx` placement), save/
   load and mission files under scoped storage (Android 11+:
   SAF-granted trees map to real paths only via the picker +
   All Files; verify on Android 15/16 without All Files granted
   that the fallback still reaches a playable folder).
4. **Device coverage:** all measurements so far are one Mali
   device. Adreno (Turnip/vendor) behaves differently for
   prescale/flush costs — at least one Adreno TALogs pass before
   generalizing the Android-only paths (prescale bypass, effects
   skip are already Android-wide; confirm they don’t regress
   Adreno).
5. **Input breadth:** Bluetooth/USB mouse, keyboard and gamepad
   via SDL events (upstream supports them; untested on device),
   plus foldable/resize and multi-window layout survival.

### Optimization roadmap (from TA01–TA08 measurements)

Already landed, measured: dirty-band world upload (TA02,
`upload_ms` ~3 ms); Android direct-LINEAR card scale (TA05,
`pfinish` win); effects-pass readback skip for large bounds
(TA07) and at zoom ≥2 (TA08); CPU effects pass skipped outright
on Android (TA09, awaiting TALogs — expect `ffx_ms` ≈ 0).

Next, in measured order:

1. **Overview regime (~120 ms at zoom 0.43, TA06): batch caching.**
   At a static overview camera, terrain/fog batch appends repeat
   identical work every frame. Cache the terrain+fog portion of
   the Full frame keyed by (zoom, camera pixel position, fog
   revision); rebuild only dynamic stages. Correctness guard:
   any key change rebuilds wholesale (same pixels, less CPU).
2. **Far-zoom stage cost:** sprite/model stage appends dominate
   the same overview seconds (`fstage` ~60 ms). Options in
   order: earlier switch to far representations at low zoom
   (existing units-as-dots path, threshold tuned by TALogs),
   then per-stage quad budgets (particle/sprite caps in the
   Recoil `MaxParticles` spirit) only if large-battle TALogs
   show stage growth with unit count.
3. **Thread placement:** conversion/stage work uses job pools;
   on big.LITTLE phones, pinning pool threads to big cores (the
   Recoil `ThreadPinPolicy` lesson) is a measured experiment —
   only if `upload_ms`/`fstage_ms` stay high after (1)–(2).
4. **Render density option:** if overview remains bound after
   caching, an Android render-scale (0.75×) setting is the
   explicit fidelity-for-fps lever (BAR resolution lever).
   Last resort, user-settable, default native.
5. **Thermals/idle:** paced rate already drops when idle; verify
   sustained 10-minute sessions don’t throttle below the
   vocabulary of these measurements (PSS ~1 GB is fine on
   8 GB+ devices; low-RAM fallback is density+effects, already
   the Android defaults after TA09).

Explicitly not planned: porting BAR/Recoil (previous section),
native Vulkan renderer work in OA beyond the device-creation
fix in (1) above, or content/assets changes (original TA files
stay user-supplied). Every step above is Android-gated where it
diverges from desktop behavior, runtime-switchable where a
setting exists upstream, and validated by TALogs A/B at
identical zoom/activity before the number is claimed.

## Sources

BAR (game code & docs):
- Presets: https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Include/options/presets.lua
- Hardware detection & upkeep:
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Include/options/hardware.lua
  and `.../options/upkeep.lua`
- Options widget (settings definitions, idle-FPS limiter):
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/gui_options.lua
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/gfx_limit_idle_fps.lua
- CUS GL4: https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luarules/gadgets/cus_gl4.lua
  and PR https://github.com/beyond-all-reason/Beyond-All-Reason/pull/3536
- Distortion half-res/skip-empty:
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/gfx_distortion_gl4.lua
- Grass widget: https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/map_grass_gl4.lua
- Profilers:
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Include/widget_profiling.lua
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/dbg_widget_profiler.lua
  https://github.com/beyond-all-reason/Beyond-All-Reason/blob/master/luaui/Widgets/dbg_gpu_profiler.lua
- Lightbringer update (CPU-bottleneck framing):
  https://www.beyondallreason.info/news/lightbringer-update
- Troubleshooting (unit tracks, MSAA, vsync, frame limit):
  https://www.beyondallreason.info/troubleshooting

Recoil engine:
- Configuration variables (MaxParticles, MaxNanoParticles,
  deferred toggles, water/shadows/LOD scales, ThreadPinPolicy,
  SmoothTimeOffset, ROAM, GroundDetail/GroundDecals, GrassDetail,
  texture atlas sizes):
  https://recoilengine.org/docs/configuration-variables
- Changelogs (QTPFS overhaul 105-2314; multithreaded steering/
  collisions 105-1214; AnimationMT 105-2511; LOD-sprite removal
  105-966; icons-as-UI & icon fade 105-861):
  https://recoilengine.org/changelogs/
- Engine home (games list):
  https://recoilengine.org/

Zero-K:
- Performance wiki & forum threads (presets, deferred-off advice,
  Map Edge Extension widget cost, Benchmarker tool):
  http://zero-k.info/mediawiki/Performance_Optimizations
  http://zero-k.info/Forum/Thread/38313

Measurement cautionary tale (windowed ≠ renderer):
- https://github.com/akwiatkowski/recoil-metal/blob/main/docs/benchmark-m4.md

BAR on Android feasibility (2026-12-08 research):
- BAR download/system requirements & Mac notice (OpenGL 4.3, ARM
  library): https://www.beyondallreason.info/download
- macOS port (Zink→KosmicKrisp, ARM64 determinism PR #2819,
  sync certification): https://github.com/benbreen/RecoilEngine-AppleSilicon
  (docs/PORTING_PRINCIPLES.md, docs/SYNC_VALIDATION.md) and
  https://github.com/ShadyNawara/RecoilEngine-MacOS
- Vulkan backend proposals (#2852, #3137) and Metal hub (#936):
  https://github.com/beyond-all-reason/RecoilEngine/issues/2852
  https://github.com/beyond-all-reason/RecoilEngine/issues/3137
  https://github.com/beyond-all-reason/RecoilEngine/issues/936
- ARM64 support in Recoil 2026.07:
  https://www.gamingonlinux.com/2026/07/impressive-grand-scale-rts-game-beyond-all-reason-gets-a-major-engine-upgrade-with-arm64-support/
- Spring ARM/Android proposal (2015, streflop ARM gap):
  https://springrts.com/wiki/Project_proposals
- Mesa Zink feature requirements per GL version:
  https://docs.mesa3d.org/drivers/zink.html
- Zink/PanVK on Android Mali (feature gaps, experimental status):
  https://github.com/ravindu644/Droidspaces-Mali
  https://github.com/zenithblue-oss/panvk-kbase-android
  https://github.com/alpha-liu-01/UTDeck/blob/main/docs/ut-deck/stage1.3-zink.md
- Recoil build dependencies & ARM64 docker image:
  https://recoilengine.org/development/building-without-docker
  https://github.com/beyond-all-reason/RecoilEngine/blob/master/docker-build-v2/images/arm64-linux/build.sh
