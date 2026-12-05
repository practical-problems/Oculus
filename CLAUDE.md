# Spectacles (Oculus 1.6.9 fork for Forge 1.19.2 + Distant Horizons 3.3.3)

Notes for future sessions. Read this first. Catch up with the QUICK files in `claudeOld/` (latest:
`CLAUDE-20261129-2213-QUICK.md`, then `CLAUDE-20261123-2157-QUICK.md`); test numbers are in `TEST_RESULTS.md`.

## What this is
- Fork of `Teqed/Oculus` branch `1.19.2` (Oculus 1.6.9, package `net.coderbot.iris`), renamed **Spectacles**. It carries the
  Distant Horizons features of real Oculus 1.8.0 (Asek3/Oculus `1.20.1-new`), Mekanism fixes (Asek3 1.19.2 / Mekalus), PolarBearEs's
  DH integration (built on fangyu-mc's oculus-dh3-compat), and on dev the Emberlens optimizations.
- Branches: `dh-3.3.3-mekanism` = stable (Spectacles 1.0.0), `dh-3.3.3-mekanism-dev` = dev (1.1.1b). Stable must stay an ancestor of
  dev: commit shared docs on stable and merge stable into dev (`-s ours` when dev must keep its own version of a file).
- The user tests in game (Prism instance with a ~400-mod pack, a backup world, Java 24, RTX 5070 Ti laptop,
  Embeddium 0.3.18.1, render distance 4, DH 128 chunks) and builds with JDK 17 in IntelliJ.

## Rules (user decisions; always apply)
- **CRITICAL: at the end of every long session**, copy `CLAUDE.md` to `claudeOld/CLAUDE-YYYYMMDD-HHMM.md` (user's local time), write `CLAUDE-YYYYMMDD-HHMM-QUICK.md` (critical info only, linking to the RESULT file) and `CLAUDE-YYYYMMDD-HHMM-RESULT.md` (that session's test results), then trim the live `CLAUDE.md` back to current rules, state and pointers. Dev branch only.
- Stable moves forward only after the user has tested. Docs-only changes may go to both branches.
- Commit messages end with the session's attribution lines. Don't commit DH jars or other people's binaries. Oculus is LGPL-3.0.
- Keep for compatibility: mod ID `oculus` (`Iris.MODID`, config file names), packages `net.coderbot.iris`, mixin config names,
  `mod_label` starting with `1.8.0` (DH's version check), shader macros. Display names say Spectacles (`Iris.MODNAME`, mods.toml,
  jar `spectacles-mc1.19.2-...`, log prefix `[Spectacles/]`).
- Don't port the whole Iris 1.7 refactor (`net.irisshaders`). Port single features when a pack needs them, each with its own
  feature flag; never define `IRIS_VERSION` as 1.7.
- Experimental (Emberlens) work: every optimization defaults to off; all off = the tested DH baseline (new path behind an `if` on a
  static flag, old code untouched); correctness fixes are separate commits and always on; no Emberbium dependency; keep Oculus
  Flywheel Compat working; measure CPU and GPU time separately, in ms. Keep the original method shape even with the option
  off (same locals in scope, no extra calls of targets the method already uses; new paths go in helper methods), so other
  mods' mixins still match: see "Method shape rule" in `BACKPORT_CANDIDATES.md`.
- This sandbox cannot compile Minecraft code (no Minecraft/Forge jars, Maven blocked). The user's Gradle build or CI is the check.
- GitHub: branch pushes work from the sandbox; tag pushes are refused (403), so the user pushes tags. Leave branch housekeeping alone.

## Current state and next steps
- Stable: **Spectacles 1.0.0 released 2026-11-23** (GitHub release `v1.0.0`, tag on `1a52897`, jar built by CI). Release flow:
  the user pushes the tag, CI drafts the release with the jar, the user pastes the notes and publishes (the sandbox cannot push tags
  or edit releases).
- Dev: Experimental page (13 Emberlens toggles, CPU/GPU pass timing with FPS/1% low, `RenderTargets` depth fix). Batch 1 is
  **tested and done** (2026-12-04, results in `TEST_RESULTS.md`): no visual or stability issue; about 0.25-0.35 ms CPU (3-4%) saved
  in a village with Photon, nothing measurable on GPU-bound scenes or with shaders off. Flywheel Compat with the options was not
  tested: it moves to our own `compat/flywheel` integration. With shaders off the timing log now prints
  `Frame timing, last N s: fps=...` (`dfa46cb`).
- Dev 1.1.1b: **Oculus Flywheel Compat built in** (`f8e6694`, plan steps 1-2, untested in game): `compat/flywheel`, see Code map.
  Test next (plan step 3): build, remove the standalone `oculus-flywheel-compat` jar, log line "Built-in Flywheel compat active",
  Photon near moving and stationary Create contraptions (standalone gave 67-81 -> 90-110 FPS), shadows, clean log; batch 1
  options on and off there, and **switch shaders on and off inside a world** (crash fix `f59118d`: stale force-BLOCK flag on
  Flywheel's reused BufferBuilders; plus safety net choosing the reader from BlockModel's real VertexFormat (65c035b) and program-cache leak fix; reload order was already
  right, see `BACKPORT_CANDIDATES.md`). Pass criteria (user, 2026-12-04): no crash AND contraptions look the same after
  toggling as after a fresh start with shaders on (same spot, time, pack): lighting, shadows, geometry, normal maps/material
  effects. Screenshot both. No "Flywheel compat: a block model was built ..." warning: it means the safety net caught a
  path the fix missed, and that model then lacks the extra shader attributes (zeros), i.e. it may look wrong until rebuilt.
  Both the thread-local format handoff and the full rebuild on toggle are only checked by code reading until this passes.
  Toggle sequences, each from a fresh launch (user, 2026-12-04): start ON -> OFF -> ON (rebuild after disabling);
  **start OFF -> ON** (the original stale 32-byte crash, contraptions never built in the shader format first: most
  important); ON -> OFF -> ON repeatedly (repeated pipeline/cache invalidation); ON, then Photon -> Bliss (pack switch,
  program-cache cleanup). The timing log writes a "Timing config:" line (version, shader pack, Flywheel compat
  built-in/standalone/off/not installed, options on) at its start and on every change, so separate launches stay
  attributable. `-Dspectacles.flywheel=false` is a diagnostic kill switch only (to isolate a suspected integration
  problem), never a performance setting or A/B arm.
  2026-12-04 Run B (Photon, hose pulley + mechanical crafter): no crash over off->on->off->on, visuals matched the reference,
  but the warning appeared once after the first off->on: Flywheel's ModelUtil calls begin() before prepare(), so the flag
  set in prepare() lagged one model. Fixed in `c5b047d` (decide at begin() time); retest the toggles, expect no warning.
  Batch 1 at this spot (GPU-bound, Photon, off/on/off/on, 30 s entries): no FPS or visual change; `dh_lods` CPU 0.52 -> 0.60
  and translucent 0.72 -> 0.80 ms with options on, in both on stretches, while `gbuffers_opaque` (which contains `dh_lods`)
  and world totals stayed the same; 1% low differences were noise. Open observation, not a problem. Possible explanations
  (user, 2026-12-04): work redistribution (an option moves CPU work into the DH interval), instrumentation effects (timer
  start/end points shift what lands in each interval), or measurement variation (less likely, the shift repeated). To
  tell them apart later: turn options on in groups and see which one moves `dh_lods` and where the time leaves from.
  If the warning shows: find and fix the path first. Self-repair (`Backend.reloadWorldRenderers()` on a mismatch) is not
  implemented on purpose (frame spike, repeated reloads, hides the real bug); if ever needed: one deferred reload per
  pipeline transition, guarded against repeat requests (user, 2026-12-04).
- Test world state (user's choice): weather and daylight cycle gamerules stay off; village mobs may still carry the `abtest` tag
  with NoAI (undo: `/execute as @e[tag=abtest] run data modify entity @s NoAI set value 0b`, then `/tag @e[tag=abtest] remove abtest`).
- 2026-12-04: Bliss's `OLD_LIGHTLEAK_FIX` (Direct Light menu) fixes the shallow-cave leak (DH shadowmap off, RD4, 17:00); now in
  the README's Bliss cave tip. (`OLD_CAVE_DETECTION` is unrelated: cave fog/sky only.)
- Next: (1) test the built-in Flywheel Compat and its toggle-crash fix; (2) batch 2: vertex writing (16-18). Plans and requirements:
  `BACKPORT_CANDIDATES.md`. Item 20 (LOD shadow cache) was dropped 2026-11-24; its design is in `doc/LOD_Shadow_Cache_Idea.md`.
- DH 3.4.0 (released 2026-12-03; jar checked 2026-12-04, not tested in game): every DH class, mixin target method, `glClear`
  call site, override interface, event, config path, `DhApiRenderParam` field, block material ID (16, unchanged) and the
  generic-object layout match what we use; DH still requires Oculus `[1.8.0,)`. One break: `MixinDHRenderPassState`'s handler
  takes 3.3.3's `core.render.RenderParams`; in 3.4.0 `runRenderPassSetup` takes `DhApiRenderParam` (`RenderParams` is gone,
  `core.render.RenderParam extends DhApiRenderParam`), so the mixin is expected to fail at startup. Before fixing: check in the
  3.3.3 jar whether `RenderParams` extends `DhApiRenderParam` (then the handler can take the API type in both; no @Coerce or
  reflection needed) and that the target method and injection point resolve in both jars (user, 2026-12-04). Also new: DH
  picks the LOD vertex format from `isShaderPackInUse()` (16-byte with shaders, what our `dh_terrain` path reads; 24-byte
  block-model format without), so a shader toggle switches formats. Unconfirmed failure mode, test before fixing anything:
  shaders OFF -> load LODs -> ON -> OFF -> ON, watch for stretched geometry, missing terrain, corrupted textures, errors.
  **Temporary branch `dh-3.4.0`** (from dev, `1ba777c`, user 2026-12-04): dev built against DH 3.4.0 (mixin handler takes
  `DhApiRenderParam`, build and CI use the 3.4.0 jar, version `1.1.1-dh340b`); its CLAUDE.md has the test plan. Dev itself
  stays on 3.3.3. Merge dev into it to pick up dev changes; decide one-jar-for-both vs a 3.4.0 line before merging back.
- Next stable release: cherry-pick `11e0bc1` (RenderTargets depth-id fix, the only stable-worthy fix on dev so far; user 2026-12-04:
  not worth a bump alone).
- Lowest priority: tessellation shaders (feature flag `TESSELLATION_SHADERS`). Unplanned ideas: `IDEAS.md` (dev only).

## Build and CI
- JDK 17 (JDK 21+ fails in repackaged commons-collections). Loom `dev.architectury.loom 1.2-SNAPSHOT`, Gradle 8.1.1.
- `libs/DistantHorizons-3.3.3-1.19.2-fabric-forge.jar` (git-ignored, `compileOnly`); dev also needs a `libs/create-1.19.2-*.jar`
  (Flywheel is extracted from it, see Code map). `mod_version` names the jar (stable `1.0.0`,
  dev `1.1.1b`; dev versions always end in `b`, user 2026-12-04); `mod_label` is the mods.toml version ("1.8.0 # spoof for DH 3.3").
- `.github/workflows/build.yml`: JDK 17, fetches the DH jar from Modrinth and checks its SHA-512, builds, uploads the jar on pushes to
  stable and dev (skipped when a push only changes `doc/`, `docs/` or `.md` files); a `v*` tag drafts a release with the jar.
- A good build prints about 19 mixin warnings ("target is public", "Unable to locate ... mapping", `setActive`, `@Overwrite`): noise.

## Code map
- `compat/dh/`: `DHCompatBridge` (loads DH code only if DH is installed), `DHCompat` (event handlers, DH overrides, framebuffers,
  generic objects), `IrisLodRenderProgram` (`dh_terrain`/`dh_water`/`dh_shadow`), `IrisGenericRenderProgram` (beams/clouds;
  `dh_generic`, else `dh_terrain`), `DhShadowCullingFrustum` (LOD shadow culling against `ShadowRenderer.FRUSTUM`),
  `DhFrameBufferWrapper`. Mixins in `compat/dh/mixin/`, gated by `IrisDHCompatMixinPlugin`; `MixinDHShadowPassGuard` decides
  when DH may draw (no LODs for packs without `dh_terrain`, no LODs in the shadow pass without `dh_shadow`).
- Shader transformers for DH programs: `pipeline/transform/transformer/DHTerrainTransformer` and `DHGenericTransformer`
  (`Patch.DH`, `Patch.DH_GENERIC`).
- `shaderpack/parsing/BooleanExpression`: `program.X.enabled` expressions. `shadowNearPlane`/`shadowFarPlane` (-1 = DH distance).
- Dev only: `compat/flywheel/` = Oculus Flywheel Compat (leon-o, MIT, notice `LICENSE-iris-flw-compat.txt`), upstream class
  names kept; mixins in `mixins.oculus.compat.flywheel.json` (`mixin/flw`: Flywheel + MC targets; `mixin/iris`: self-mixins
  into our classes, kept as mixins so our methods keep their shape for the standalone mod), gated by `IrisFlwCompatMixinPlugin`
  (Flywheel loaded, `irisflw` absent, no `-Dspectacles.flywheel=false`). Flywheel is `modCompileOnly files(...)`:
  build.gradle extracts it from `libs/create-1.19.2-*.jar` (Create bundles it; no Maven has 0.6.9+ for 1.19.2, tterrag 404s)
  into `libs/flywheel-forge-1.19.2.jar`; CI downloads Create 1.19.2-0.5.1.i from Modrinth (SHA-512 from Modrinth's API).
- Dev only: `config/ExperimentalConfig` (options, `config/oculus-experimental.properties`), `gui/screen/ExperimentalScreen`,
  `pipeline/PassTiming` (timestamp queries + nanoTime per pass, whole-frame FPS/1% low on Forge's RenderTickEvent, frames with a
  menu open skipped; overlay and log).

## Gotchas
- DH 3.3.3: `ClientApi.renderLods()` / `renderDeferredLodsForShaders()` draw LODs, from inside Minecraft's `renderChunkLayer`, so also
  during Oculus's shadow pass. `getTargetFramebuffer()` is lowercase-b. DH's Forge `OculusAccessor` is patched to report real state.
  DH fade and TAA are off under shader packs by DH's design.
- Every level change rebuilds the pipeline (dimension ids are compared by reference); `DHCompat.destroy()` unbinds DH overrides.
- DH's framebuffer/depth are game-wide; attach DH depth with `addExternalDepthAttachment` so `RenderTargets` never swaps it on resize.
- A pack's own `dh_generic` needs `blend.dh_generic` (e.g. `off` for Bliss); a program that fails to build hides beams/clouds.
- Faintly glowing modded blocks (Serene Shrubbery, AE2 certus buds) glow as LODs: DH behaviour; add them to DH's
  `ignoredRenderBlockCsv` (exact IDs).
- DH clouds clash with pack clouds; they are hidden when the pack turns vanilla clouds off.
- The standalone Oculus Flywheel Compat crashes when shaders are switched on inside a world (fixed in our built-in copy, `f59118d`); a one-off
  `NoClassDefFoundError: DhApiWorldUnloadEvent` on Save and Quit (seen once, never came back; suspects DH/Java 24); Photon's harmless "#endif without #if" log line;
  YUNG's "broken basalt columns" log spam while DH generates the Nether.

## Testing tips (from the user)
- A small test instance (Forge 43.5.0, Java 24 + ZGC like the main pack, only Spectacles/Embeddium/DH plus Create or Mekanism when
  needed) is planned for quick iterations; the 400-mod pack stays the final check.
- Render distance 4 with DH 128 chunks; one Spectacles jar enabled; send `latest.log` (Prism's console stops at 100,000 lines).
- LOD shadows: fly ~25 blocks up so the ground below is LODs, or put a tall LOD object between you and a low sun; compare on/off
  from the same spot after chunks settle. DH's F3 line "Shadow VBO Render Count" shows shadow culling.
- Create/Flywheel: test near moving and stationary contraptions with Photon.
- Test matrix (user, 2026-12-04), each from a fixed spot, time and weather: **Photon village** = CPU / entity / Flywheel
  benchmark (mobs frozen with NoAI); **Bliss sun-facing hillside** (DH shadowmap on, 4096, shadow distance 128) = LOD shadow
  benchmark; **Bliss fog/rain** = volumetric/composite (GPU) stress test; plus **shaders off** as a "nothing broke" check.
  Pick the cells a change can affect (CPU-side options: Photon village first).
- A/B timing: timing log (overlay off, its text costs FPS when GPU-bound), same spot and view, no mouse movement, alternate
  off/on/off/on and compare averages; one off-then-on pair can show fake gains from drift. Reset to defaults also turns the
  timing log off. Batch 1 options are CPU-side, so compare the CPU column; a light scene is GPU-bound (Bliss composite).

## Pointers
`README.md` (users, pack table, credits) · `TEST_RESULTS.md` (all measurements) · `BACKPORT_CANDIDATES.md` (Emberlens list, Flywheel
plan, batch 2 requirements) · `doc/LOD_Shadow_Cache_Idea.md` (dropped item 20) · `IDEAS.md` (dev) · `claudeOld/`: per session a QUICK file (fast catch-up), a RESULT file (its test results) and the full snapshot; latest
`CLAUDE-20261129-2213-*`, before that `CLAUDE-20261123-2157-*`.
