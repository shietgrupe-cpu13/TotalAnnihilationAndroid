# Fork and branch research

Compared against upstream `main` at
`0814f215809df974ebfd62c99a4029e45a4b781f` (0.9.5). All requested branches
diverge from current upstream and none contains Android platform or packaging
work. Treat them as sources for individual ideas, not merge candidates.

| Repository branch | Head | Ahead / behind | Finding |
|---|---|---:|---|
| `itconor/open-annihilation:dev-0.9.4` | `5c418c9ed6c1` | 90 / 17 | Broad renderer/GPU changes over 258 files; no focused Android integration. |
| `itconor/open-annihilation:oa094/turned-gpu` | `99302e5ffd01` | 26 / 17 | Live GPU renderer/shader changes over 71 files; high integration risk. |
| `itconor/open-annihilation:oa094/g4-instanced-units` | `49d46169fdf7` | 4 / 17 | Caches a per-instance card-type lookup; a possible CPU optimization to revisit only after Android profiling. |
| `itconor/open-annihilation:full-3d-effects` | `07a2e1d6363f` | 2 / 260 | Water and aircraft-shadow effects; no direct Android value. |
| `Tenax84/open-annihilation:perf/engine` | `62e2bca62ad8` | 29 / 202 | Mixed engine, simulation and rendering optimizations; stale baseline. |
| `Tenax84/open-annihilation:perf/engine-sim` | `77fbba3fa56b` | 33 / 200 | Combat/targeting and match-runtime changes; profile and determinism evidence would be needed. |
| `Tenax84/open-annihilation:perf/frontend` | `248bdefcbafd` | 13 / 239 | Frontend renderer changes; no Android capability. |
| `Tenax84/open-annihilation:perf/optimizations` | `45610183da84` | 29 / 269 | Broad, older simulation and rendering optimizations. |
| `Silencer0151/open-annihilation:vulkan-update-flush` | `aab2235ed1e4` | 1 / 300 | Vulkan mapped-page flush fix; relevance depends on Android renderer reachability. |
| `Silencer0151/open-annihilation:reserve-draw-lists` | `999e7334ea05` | 1 / 317 | Redundant: current upstream already reserves draw-order vectors. |
| `Silencer0151/open-annihilation:fog-mask` | `5b2428b2414d` | 1 / 317 | Older zoomed-out fog path; no direct Android value. |

No branch was merged or cherry-picked. Revisit the instanced-unit lookup only
if Android profiling identifies it as a bottleneck.
