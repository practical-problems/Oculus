# Test results

In-game tests of this fork (Oculus 1.6.9 base + Distant Horizons 3.3.3 backport), run on a backup copy of a modded world.

## Test setup

| Item | Value |
|---|---|
| Date | 2026-11-23 |
| Build | `1.8.0 # spoof for DH 3.3 20261123-1401` (branch `dh-3.3.3-mekanism`) |
| Minecraft / Forge | 1.19.2, Forge 43, Embeddium 0.3.18.1 |
| Minecraft render distance | 4 chunks (everything beyond is drawn by DH as LODs) |
| Distant Horizons | 3.3.3, LOD render distance 128 chunks |
| Shader pack | Bliss v2.1.2 with its DH shadowmap option on, shadow map resolution 4096 (unless noted) |
| Java | Temurin 24.0.2, ZGC, 12 GB heap |
| Hardware | AMD Ryzen 9 8940HX, NVIDIA RTX 5070 Ti Laptop GPU (driver 581.83), 2560x1411 |
| Notes | DH was generating LODs in the background during all tests, so FPS varies by a few frames. Oculus Flywheel Compat disabled. |

"Shadow sections" is DH's F3 line `Shadow VBO Render Count: [drawn/total]`. The culling A/B switch is DH's own option
"Disable Shadow Pass Frustum Culling" (Advanced > Graphics > Culling).

## Shadow-pass LOD culling

| Test | Culling on | Culling off | Result |
|---|---|---|---|
| Facing the sun, morning (time 1000), shadow distance 128 chunks | 82/181, 140-149 FPS | 181/181, 118-133 FPS | Pass: about half skipped, ~10-15% faster |
| Facing the sun, evening (time 11000), hill | 91/175, 150-152 FPS | 175/175, 132-137 FPS | Pass: ~12% faster |
| Facing away from a low sun, rooftop | 184/184, 108-117 FPS | 184/184, 106-117 FPS | Pass: nothing skipped (correct: every LOD can shadow something in view) |
| Far LOD shadows, mountain view (time 1000) | 78/184, 146-149 FPS | 184/184, 131-132 FPS | Pass: screenshots pixel-identical, no far shadows lost |

## Bliss shadow distance (culling on, hill, facing the sun)

| Bliss shadow distance | Shadow sections | FPS | Result |
|---|---|---|---|
| 128 chunks (2048 blocks) | 91/175 | 135-153 | Pass |
| 64 chunks (1024 blocks) | 91/175 | 139-150 | Pass |
| 32 chunks (512 blocks) | 91/175 | 143-148 | Pass |
| 8 chunks (128 blocks) | 91/175 | 148-149 | Pass: light shafts seem to stream out of distant LODs (outside the shadow map counts as lit); expected Bliss behaviour |

The count does not depend on shadow distance: like Oculus 1.8.0, culling does not skip LODs outside the shadow map's area.
At the mountain view, 64 and 128 chunks gave identical images.

## Shadow correctness

| Test | Result |
|---|---|
| Nearby shadows at noon, Bliss DH shadowmap on vs off (shadow distance 64 chunks) | Pass: same tree, lamp post and player shadows; softer with it on (one map over 2048 blocks) |
| Nearby shadows, low sun behind the player (time 11000) | Pass: same shadows; 139 FPS off vs 111 FPS on (cost of LOD shadows in this direction) |
| Fly ~25 blocks up so the area below is drawn as LODs, DH shadowmap on vs off | Pass: only added shadows (hills, trees, the tower), none removed; 130 FPS on vs 160 off |
| Cave check with Bliss LOD shadows on | Pass: caves stay dark, no light leak |

## Robustness

| Test | Result |
|---|---|
| Pack switch Bliss -> Photon -> Bliss in-world (twice) | Pass: culling rebinds (79/184 before and after); Photon logs LOD shadows off, Bliss logs them enabled |
| DH render distance 128 -> 64 -> 128 chunks in-world | Pass: 184 -> 142 sections (62/142 in shadow) -> 184 (80/184); no errors |
| 13 Bliss pipeline reloads (option changes) | Pass: correct log lines each time, no culling errors |
| Log check (whole session) | Pass: no errors from Oculus or DH; remaining errors come from other mods or DH's own `mapTest` config message |

## DH generic rendering (beacon beam)

Build `d2fc7b4` (dev branch). An active beacon on a diamond pyramid, viewed from 10+ chunks away so DH draws the beam. None of the
three packs ships `dh_generic`, so all use their `dh_terrain` program (logged once per pack load).

| Test | Result |
|---|---|
| Bliss vs shaders off, same spot (~160 blocks) | Pass: beam drawn through Bliss on the pyramid, same position and width as DH's own beam, lit by the pack |
| Beam behind an LOD hill (~225 blocks) | Pass: the hill hides the lower part of the beam |
| Bliss at night (time 18000) | Pass: beam stays bright (emissive) while LOD terrain is dark |
| Bliss DH shadowmap on, low sun (time 1000) | Pass: no shadow from the beam on LOD terrain |
| Complementary r5.10 + Euphoria 1.11.2 (~80 blocks) | Pass: beam drawn, shaded by the pack |
| Photon v1.3b (~80 blocks) | Pass: beam drawn with Photon's bloom glow |
| Photon, night and rain: DH (LOD) beam vs Minecraft's beam up close | Photon behaviour: the LOD beam gets a much larger glow halo (DH "illuminated" material = full-strength light source in Photon); Minecraft's beam uses Photon's beacon-beam program and glows modestly |
| Photon at night, cloud shadows on vs off, then cloud altitude raised (~800 blocks) | Photon behaviour: with cloud shadows on the beam turns dark from about the cloud layer up; the dark part moves up with the clouds, and with them far up the beam stays bright to the cloud layer |
| Close to the beacon (within ~32 blocks) | Expected gap: Bliss's DH overdraw prevention discards LOD pixels within `far - 32` blocks (32 at render distance 4), and DH's own shader does the same without shaders. Minecraft's own beam covers that zone once the chunk is loaded |
| Freshly placed beacon/pyramid | Not shown in the LOD until DH updates the chunk (save or unload); DH behaviour, also with shaders off |
| DH clouds (DH cloud rendering on), Complementary with its cloud style set to vanilla | Pass: DH clouds drawn through the pack at cloud height over the LODs, lit by the pack (white by day, dark blue at night), fogged near the horizon; slightly see-through (DH draws them blended), so stars show through at night |
| DH clouds with Complementary's own clouds, Bliss, Photon | Pass: hidden, because the pack turns vanilla clouds off |
| Distant DH clouds through a spyglass (Complementary) | Pass: confirmed as DH's clouds (vanilla clouds off; they vanish when DH cloud rendering is off). Far clouds cover parts of tall LOD mountains behind them, which is expected: the clouds are closer than peaks that rise above cloud height |
| Pack-owned `dh_generic` (Bliss copy with `world0/dh_terrain.*` copied to `dh_generic.*`, build `7f822b0`) | Pass: log says "use dh_generic"; beam clean white on the pyramid, hidden behind the hill and trees, glows at night. Without a `blend.dh_generic` line the beam was blended into Bliss's packed buffers (pink/yellow over trees); adding `blend.dh_generic = off` (Bliss uses that for `dh_terrain`) fixed it. Same as 1.8.0: the pack's blend setting is applied, otherwise DH's blending stays on |
| Pack's generic program fails to build (junk line in the Bliss copy's `dh_generic.fsh`, build `20261123-1721`) | Pass: log "Could not build the Distant Horizons generic object program from dh_generic; DH clouds and beacon beams are hidden while this pack is active." with the parse error; no crash, LOD integration still enabled, DH beam gone, LODs normal. Removing the line and reloading brings the beam back |
| `dh_generic` after window resize (windowed and fullscreen) | Pass: beam still hidden behind the trees, so DH's depth stays attached (fixed in `7f822b0`) |
| Null-RenderType check in entity batching (build `20261123-1736`, Bliss and Photon) | Pass: chests, anvils, furnaces render normally, no errors from Oculus (no mod in this pack passes null, so only a regression check is possible) |
| Log check | Pass: "generic objects ... use dh_terrain" for Bliss (3 loads), Complementary and Photon; no build warnings or shader errors |

## Other results from the same day

| Test | Result |
|---|---|
| Oculus Flywheel Compat 1.0.3b, Photon | Pass: 67-81 -> 90-110 FPS near Create builds; shaders off unchanged (227-258) |
| Oculus Flywheel Compat, turning shaders on inside a world | Crash (access violation) in that mod's unsafe vertex reader: existing 32-byte vertex data is read with its 52-byte shader stride. Its bug. Workaround: choose shaders before joining a world. Root cause found 2026-12-04 (a force-32-byte flag on Flywheel's reused buffers is never cleared); fixed in dev's built-in copy (`f59118d`, `65c035b`), awaiting the in-game test |
| Pack without `dh_terrain` (Sildur's Vibrant 1.41) | Pass: LODs hidden while active; back after switching to Photon, no restart |
| Sildur's Vibrant 1.541, Complementary r5.10 + Euphoria 1.11.2, Photon v1.3b | Pass: render correctly with LODs |
| `program.X.enabled` expressions (Bliss `TRANSLUCENT_ENTITIES && IS_IRIS`) | Pass: Bliss loads, its six "defaulting to true" warnings are gone, no new warnings |
| DH config overrides with caller name | Pass: DH's deprecated-API warning is gone |
| Overworld -> Nether (Photon) | Pass: pipeline rebuilt, DH integration re-enabled, no errors. Prism's console stopped at 100,000 lines afterwards: 85,000 "broken basalt columns" warnings from YUNG's Better Dungeons/Better Nether Fortresses on DH's world-gen threads while it built Nether LODs (not Oculus; the game kept running) |

Not tested in game, by decision (2026-11-23): the End (same code path as the Nether), launching without DH (DH code only loads
when DH is in the mod list), shaders-off chests for the null check (shaders off is the default path), minimize/restore, and
multiplayer (client-side only; a server would only matter to DH). All reviewed in code; see CLAUDE.md "Lifecycle edge cases".

## 2026-11-29 and 2026-12-04: dev build, batch 1 (Experimental page), done

Build `1.1.0-dev-20261129-2043` (dev, includes the method-shape fix `d9d1ee6`), the full pack, Bliss v2.1.2 with the DH
shadowmap on, shadow map 4096 and shadow distance 128 chunks, render distance 4, DH 128 chunks (as in the setup above unless noted).
Timing numbers come from the timing log (10/30/60 s averages); entries that cover a menu, a command or a pause are left out.

| Test | Result |
|---|---|
| Startup in the full pack | Pass: no mixin failures; only pack/other-mod warnings (Photon menu/item.properties entries, Farmer's Delight block-ID entry) |
| Experimental page: layout, tooltips, settings kept after a restart, Reset to defaults | Pass |
| All options off vs 1.0.0, Bliss facing the sun | Pass: 141-143 FPS (1.0.0 test: 140-149); on the hill 147 (1.0.0: 135-153 at 128 chunks) |
| Timing overlay and log | Pass: CPU and GPU per pass, F3 hides the overlay, log every 10 s; drawing the overlay text costs a few FPS where the GPU is the limit (135-145 vs 147), measuring itself costs nothing. Shadow map 2048 vs 4096 (hill): shadow pass GPU 0.78 vs 1.21 ms, `dh_shadow` 0.32 vs 0.61 ms, composite unchanged at 3.44 ms, 153-154 vs 147 FPS |
| "Enable safe optimizations" vs all off, hill (alternating 60 s entries) | No measurable difference: CPU world 2.51-2.60 ms on vs 2.54 ms off, GPU about 6.1-6.2 ms both. An earlier off/on pair suggested a 7% gain, but the GPU dropped by as much in the same minutes, so it was drift, not the options |
| Rain with options on (render distance 4) | Pass: looks the same; translucent pass about 0.83-0.86 ms CPU / 0.33 ms GPU with options on or off; rain fades out and back in smoothly |
| Day cycle with options on (sunset, night, morning) | Pass: sky, water waves and clouds move normally |
| F5 / turning with options on | Pass: shadows stay attached; slow full circle 127-130 FPS on and off; fast flicking within noise (133-138 with brief dips to 107-112) |
| Village, first look | Heavier scene: CPU world 6.2-9.3 ms, GPU 8.7-11.3 ms, 71-88 FPS. Off/on comparison not finished (the scene changed between runs) |
| Village A/B, 2026-12-04 (build with FPS logging `6992412`; Photon, render distance 4; mobs frozen with NoAI, weather and daylight cycle off; same spot and view; alternating 30 s entries) | "Enable safe optimizations" saves about 0.25-0.35 ms CPU per frame (3-4%): world CPU 8.19-8.43 and 7.98-8.08 ms off vs 7.69-7.87 and 7.58-7.80 ms on, about +2-3 FPS. Most of it is in gbuffers_opaque (-0.27 ms). Later entries rose for both settings alike (heat or background load) |
| Village visuals with options on | Pass |
| Shaders off, options on and off | Pass: looks the same; 220-230 FPS, no meaningful difference (most options speed up the shader pipeline, which does not run). The log prints an empty pass list before `fps=` with shaders off (cosmetic, to be tidied) |
| Timing log Off | Pass: lines stop |
| Oculus Flywheel Compat with options on | Not tested: moved to our own `compat/flywheel` integration (its hooks don't touch batch 1 changes, see `BACKPORT_CANDIDATES.md`) |

Summary: batch 1 is safe (no visual or stability issue with any option on) and gives a small CPU gain in busier scenes
(a village with mobs); GPU-bound scenes see no difference.

Pack findings during the same session (not Spectacles, not batch 1; same with all options off):
- Bliss light shafts around a building change as you move at render distance 4: the building is drawn as an LOD near the edge of
  the render distance, and its coarse LOD shadow (windows filled in) differs from the real one; at render distance 6 the shafts
  come out of the windows as expected. A shaft through a whole building was correct (far windows, open hall, near window in line).
- Bliss, sealed shallow cave (roof 4-8 blocks) at a low sun with the DH shadowmap off: sunlight leaks in at render distance 4,
  dark at 6-8, and dark with the DH shadowmap on. The hill that should block the low sun is beyond render distance 4, so it is not
  in the shadow map; LOD shadows fill that gap. Shadow-pass section counts were the same above and below ground (no culling
  involved). Photon, Complementary, Euphoria and Sildur's stay dark (they also dim sunlight without sky light). Small specks of
  light a few blocks away that close as you walk up are normal shadow-map detail falloff.
- DH: a broken beacon keeps its LOD beam until DH updates the chunk (save or unload), like a freshly placed one.
- 2026-12-04: Bliss's `OLD_LIGHTLEAK_FIX` option (Direct Light menu, off by default) makes the leaking cave dark with the DH
  shadowmap off at render distance 4 (added to the README). `OLD_CAVE_DETECTION` is unrelated (cave fog and sky only).
- 2026-12-04, Photon: name tags have a slightly darker background with shaders on than off. Most likely the pack's own
  text/name-tag shading; not checked with all options off.

## 2026-12-04 and 2026-12-19: dev 1.1.0b1, built-in Oculus Flywheel Compat, done

Build `1.1.1b-20261204-2212` (dev with the built-in copy, crash fix `f59118d` and reader safety net `65c035b`; not yet the
begin-time fix `c5b047d`), the full pack with the standalone `oculus-flywheel-compat` jar disabled, Flywheel 0.6.11-22 (bundled
in the pack's Create), Photon v1.3b, render distance 4, DH 128 chunks. Test spot: an underground Create setup with an active hose
pulley and mechanical crafter (Flywheel-instanced, rotating) and an idle sheet press; fixed position and view via `/tp`.

| Test | Result |
|---|---|
| Startup | Pass: log says "Built-in Flywheel compat active"; no mixin errors from `compat/flywheel` or the DH mixins; Bliss and Photon load with the self-mixins in place |
| Baseline at the spot, options off | 130-133 FPS, 1% low 75-87, CPU world 5.5 ms, GPU 6.7 ms (GPU-bound). "Timing config" line labels the setup correctly |
| Batch 1 options at the spot (off/on/off/on, 30 s entries) | Performance-neutral: FPS, world CPU/GPU and `gbuffers_opaque` unchanged; 1% low differences were noise (second on stretch 76-83). With options on `dh_lods` CPU 0.52 -> 0.60 and translucent 0.72 -> 0.80 ms in both on stretches while their parent pass and the totals stayed the same: open observation (work redistribution, timer boundaries, or variation). Screenshots with options on and off match the reference |
| Shaders off -> on -> off -> on inside the world (about 15 s apart) | No crash (this sequence crashed the standalone mod); contraptions match the reference. But the warning "a block model was built without the shader vertex format but is used with shaders on" appeared once after the first off -> on: Flywheel calls `begin()` before `prepare()`, so the flag set in `prepare()` lagged one model. The safety net read that model as 32-byte data instead of crashing. Fixed in `c5b047d` (decide at `begin()` time), not yet tested |
| 2026-12-19, retest with `c5b047d` (build `1.1.0b1-20261218-1630`, options off): Photon, shaders off -> on three times (about 30-90 s apart), then Photon -> Bliss inside the world | Pass: no crash, no "a block model was built ..." warning, no Flywheel or buffer errors; each toggle destroys the old pipeline before building the new one; contraptions look like a fresh start after every toggle and in Bliss. The begin-time fix is confirmed |
| 2026-12-19, Run A (same build, options off): fresh launch with shaders off, join, then Bliss (DH shadowmap on) inside the world, then Photon | Pass: the original crash case (first off -> on after a fresh launch) no longer crashes; no warning, no Flywheel or buffer errors; contraptions like a fresh start in both packs. Log noise from our port: two mixin warnings "@Final field BLOCK / POS_TEX_NORMAL ... should be final" (`MixinFormats`, upstream code that replaces Flywheel's formats through the shadow fields' initializers; left as is) |
| 2026-12-19, Run C: FPS at the test spot, built-in vs the standalone mod (Photon, options off, timing log on and overlay off, FPS limit off, same view, 60 s windows; built-in continued the Run A session, standalone a fresh launch from about 62 C idle) | Pass, built-in at least as fast: steady windows built-in 134.2-138.4 FPS (about 136, 1% low 74-86, world CPU/GPU 5.25-5.42/6.52-6.71 ms), standalone 130.1-133.5 FPS (about 131-133, 1% low 68-82, 5.37-5.53/6.67-6.86 ms). Per pass the differences are about 0.1 ms either way (standalone: `gbuffers_opaque` CPU 0.1 lower, GPU 0.1-0.2 higher; shadow CPU 0.1 higher), within drift. Both runs lose 6-13 FPS after about 8-10 minutes as the laptop heats up (CPU about 97 C, at its thermal limit: lower boost, no HTC/PROCHOT throttling); those windows and the first settling windows are left out. With the standalone jar present the log says "Standalone Oculus Flywheel Compat (irisflw) is installed; using it, built-in Flywheel compat off" and the Timing config line says `standalone mod`: the conflict guard works. The standalone mod prints the same two `MixinFormats` "@Final" warnings (upstream noise) |

## 2026-12-19: dev 1.1.0b2, vertex path counters (batch 2 step 0), validated

Build `1.1.0b2` (`1635514b`), the full pack, Embeddium 0.3.18.1, render distance 4, DH 128 chunks, batch 1 options off, timing
log 10 s with the overlay off, "Vertex path stats" on (restart). Counts are vertices per gameplay frame and include the shadow pass.

| Test | Result |
|---|---|
| Startup | Pass: "Vertex path stats requested: counting mixins applied ... (with Embeddium writer hooks)"; in the world "Entity vertex layout matches the 56-byte fast-path layout (size 56, normal@32, ids@36, midUV@42, tangent@50)"; "Timing config" line ends with "vertex path stats: ON" |
| Shaders off (Create spot) | Pass: every counter 0 in all 15 windows (no widened formats, so Iris's per-element path never runs) |
| Photon, Create spot (hose pulley, mechanical crafters; fixed view) | Per frame: per-element path entity 5470, terrain 632, text 0; 1525 quads; `vertex(14 args)` on entity builders 4230, all fast-path candidates (no declines); Embeddium entity writer 11896. About a third of the widened vertices take the per-element path |
| Photon, village with two named villagers (names forced visible) and a sign; mobs frozen | Per frame: per-element entity 2308 (2260 via `vertex(14 args)`, all candidates), text 472, terrain 32; 703 quads; Embeddium entity writer 45232, Embeddium text writer 0, Embeddium glyph fallback into Iris builders 432. Confirms that all world text goes per element under shaders (our glyph writer is never used); the other ~40 text vertices are font code outside Embeddium (likely name-tag backgrounds). About 6% of the widened vertices take the per-element path |
| Consistency | Pass: per-element vertices = 4 x finished quads in both scenes (6102 / 1525, 2812 / 703); counts identical in every window of a fixed view; windows with a menu open count only gameplay frames |
| Stats on vs off (restart), Photon, same view via F3+C, F1 screenshots | Pass: geometry identical (pixel diff only on edges = Photon's AA jitter). The floor near a lava jar was brighter in one shot: stale block light (a lighting-engine update issue, fixed in game by placing and breaking a torch next to it); terrain is drawn by Embeddium's chunk meshes, which the counters do not touch |

| Photon, open grassland, fixed view (F3+C), scene frozen: player gear on vs off | With armor, backpack and Curios worn: per-element entity 2308 (2260 via `vertex(14 args)`, all candidates), Embeddium entity 1672, world CPU 2.43-2.46 ms (shadow 0.96-0.98). Gear off: per-element entity 0, Embeddium entity 852, world CPU 2.13-2.15 ms (shadow 0.58). The constant 2308 seen in the village too was the player's own gear, mostly drawn in the shadow pass. Terrain 32 stays (held block). GPU-bound (about 203 FPS either way) |
| Same view, gear off, + 4 Touhou Little Maid maids (NoAI) | Per-element entity 0 -> 7886-7890, **all via `vertex(14 args)`, all fast-path candidates**; Embeddium entity unchanged (852): the maid renderer bypasses Embeddium entirely. About 1970 vertices per maid per frame (both passes). World CPU 2.13-2.15 -> 3.14-3.22 ms (shadow +0.49, gbuffers_opaque +0.47): the four maids cost about 1 ms of CPU per frame in total (all of their rendering, not only vertex writing). Speech bubbles add a few glyph-fallback vertices |

Summary for the batch 2 decision: every `vertex(14 args)` call seen in four scenes was a fast-path candidate (no declines). The
per-element path carries the modded renderers Embeddium cannot reach: Create block entities (about a third of the widened vertices at
the Create spot), worn modded gear, Touhou maids (all of their vertices), and all world text. Vanilla-style mobs are already on
Embeddium's writer. Upper bound of the cost: about 0.1-0.13 us per per-element vertex including all other per-entity work (gear
-0.3 ms for ~2300 vertices; maids +1 ms for ~7900). How much a fast path would save of that is unknown until it exists.

Not measured: FPS with the counters on (they add CPU work; the timing numbers of these runs are not comparable to others).

## 2026-12-19: dev 1.1.0b2, batch 2 items 16-18 + vertex self-check, offline check (sandbox)

Not an in-game test. A 1.19.2 BufferBuilder stand-in (vanilla element/vertex logic, Embeddium 0.3.18.1 `nextElement` table) with
our real `MixinBufferBuilder` merged in and the real Iris classes (`ExtendedVertexLayout`, `VertexSelfCheck`, `NormalHelper`,
`BufferBuilderPolygonView`, ...). Random scene per round: entity quads/triangles from `vertex(14 args)` and from element calls,
text (element calls and whole vertices), terrain (both), separate-AO pending, a 96-byte starting buffer (growth), some batches
appended without `discard()`; NaN and out-of-range normals and colours. 200 rounds, 9898 polygons.

| Paths tested vs old path | Result |
|---|---|
| none (old vs old; replay vs live) | Pass: no mismatch; layouts terrain/entity/text valid |
| 16, 17, 18 alone; 16+17, 16+18, 17+18, 16+17+18 | Pass: no mismatch in any combination. Taken: 16 on 23257 vertices (declined 1976 = whole vertices on text builders, old path by design), 17 on 11559 (declined 1980 with separate AO pending), 18 on 9898 polygons; 782460 raw reads bounds- and value-checked |
| Planted bugs | Reported: 16 item ID off (field iris_Entity+4, byte 40), 17 NaN normal in a triangle (byte 34), 18 triangle read one vertex too far (raw vs ByteBuffer value) |

Next: compile, then the same checks in game, then benchmarks.
