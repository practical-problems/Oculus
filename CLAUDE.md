# Spectacles (Oculus 1.6.9 fork for Forge 1.19.2 + Distant Horizons 3.3.3)

Notes for future sessions. Read this first. Catch up with the QUICK files in `claudeOld/` (latest:
`CLAUDE-20261219-1438-QUICK.md`, then `CLAUDE-20261204-2313-QUICK.md`); test numbers are in `TEST_RESULTS.md`.

## What this is
- Fork of `Teqed/Oculus` branch `1.19.2` (Oculus 1.6.9, package `net.coderbot.iris`), renamed **Spectacles**. It carries the
  Distant Horizons features of real Oculus 1.8.0 (Asek3/Oculus `1.20.1-new`), Mekanism fixes (Asek3 1.19.2 / Mekalus), PolarBearEs's
  DH integration (built on fangyu-mc's oculus-dh3-compat), and on dev the Emberlens optimizations.
- Branches: `dh-3.3.3-mekanism` = stable (Spectacles 1.0.0), `dh-3.3.3-mekanism-dev` = dev (1.1.0b3). Stable must stay an ancestor of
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
  or edit releases). Next stable release: cherry-pick `11e0bc1` (RenderTargets depth-id fix; alone not worth a bump).
- Dev 1.1.0b1: Experimental page with batch 1 (13 Emberlens toggles) **tested and done**: small CPU gain where CPU-bound
  (village), neutral elsewhere, no visual cost. Pass timing tool with FPS/1% low and a "Timing config:" line per setup.
- Dev: **Oculus Flywheel Compat built in** (`compat/flywheel`), **tested and done 2026-12-19** (toggles, start-OFF crash case,
  at least as fast as the standalone mod). Log noise: two upstream `MixinFormats` "@Final" warnings, leave as is. If "a block model
  was built ..." ever shows, find the path first; no self-repair reload (if ever: one deferred reload per pipeline transition,
  guarded). `-Dspectacles.flywheel=false` is a diagnostic kill switch only, never a performance setting or A/B arm.
- **Batch 2: vertex writing (16-18), dev 1.1.0b2.** Vertex path stats validated in game (Create ~1/3 of widened vertices per
  element, village ~6%, Touhou maids 100%, worn gear ~2300/frame, all world text; every `vertex(14 args)` call a candidate).
  Implemented 2026-12-19, **not compiled yet**: Vertex self-check `f9fd38ed`, item 16 `1ae4d7fa`, item 17 `4403b3df`, item 18
  `4d37fcbc` (each an option in "Vertex writing (batch 2, testing)", off by default; offline harness clean for all 8 combinations).
  **Next**: build; in game the self-check with 16-18 off, then each alone, then all three (Photon village, Create spot, Touhou
  maids): no MISMATCH, no visual glitches; then benchmarks (self-check and stats off, cool start, alternating pairs) with arms
  off, 16, 17, 18, **17+18**, 16+17+18 (17+18 vs all three isolates 16, which with 17 on only covers element-written vertices).
  Nothing to main until correctness and gain are shown. Text-rendering fix: separate, later. Details, Embeddium findings and the
  self-check padding rule: `BACKPORT_CANDIDATES.md`.
- **Batch 3 (dev 1.1.0b3, 2026-12-20)**: item 24 "Cached texture unbind" (upstream Iris 1.7) `86ec7bd6`, off, outside the safe
  set, **not compiled yet**. The jar also carries batch 2. Test for correctness only (gain is microseconds): shaders on/off,
  pack reload and switch. Before default-on: confirm in IntelliJ that 1.19.2 `GlStateManager._activeTexture`/`_bindTexture` skip
  the GL call when cached. Other scan findings are ideas in `IDEAS.md`; shadow chunk-list caching rejected (`BACKPORT_CANDIDATES.md`).
- Open observation: with batch 1 on, `dh_lods` CPU +0.08 ms while its parent pass and totals stay the same (redistribution, timer
  boundaries or variation); bisect options by group if it ever matters.
- DH 3.4.0: checked from its jar; one break (`MixinDHRenderPassState` handler type). Temporary branch **`dh-3.4.0`**, rebuilt
  on **stable** 2026-12-05 (`962d8f2`, force-pushed; version `1.0.1-dh340b`; no experimental or Flywheel code) so it can later
  merge into stable and flow stable -> dev; its CLAUDE.md has the test plan (incl. shaders OFF -> ON -> OFF -> ON for DH's two
  LOD vertex formats). Dev stays on 3.3.3. Before merging into stable: one jar for both (check the 3.3.3 jar: inheritance of
  `RenderParams`, targets) or a 3.4.0-only release.
- Test world (user's choice): weather and daylight cycle gamerules off; mobs may carry `abtest` + NoAI. Full freeze for counts
  and benchmarks: also `/time set 6000`, `/weather clear`, `doMobSpawning false`, `randomTickSpeed 0`, then
  `/tag @e[type=!player,distance=..64] add abtest` and `/execute as @e[tag=abtest] run data merge entity @s {NoAI:1b}`. Undo: NoAI
  0b, `/tag @e[tag=abtest] remove abtest`, gamerules back, `randomTickSpeed 3`. Save views with F3+C.
- Lowest priority: tessellation shaders (feature flag `TESSELLATION_SHADERS`). Unplanned ideas: `IDEAS.md` (dev only).
- Docs: `BACKPORT_CANDIDATES.md` and `TEST_RESULTS.md` differ between stable and dev (dev has the Flywheel/batch 2 status); when
  merging stable into dev, keep dev's copies.

## Build and CI
- JDK 17 (JDK 21+ fails in repackaged commons-collections). Loom `dev.architectury.loom 1.2-SNAPSHOT`, Gradle 8.1.1.
- `libs/DistantHorizons-3.3.3-1.19.2-fabric-forge.jar` (git-ignored, `compileOnly`); dev also needs a `libs/create-1.19.2-*.jar`
  (Flywheel is extracted from it, see Code map). `mod_version` names the jar (stable `1.0.0`,
  dev `1.1.0b3`; dev builds are betas of the next release, `<next version>b<N>` with N counting up per batch: batch 1 = `1.1.0b1`, batch 2 = `1.1.0b2`, batch 3 = `1.1.0b3`; user 2026-12-05, replaces the 2026-12-04 "ends in b" rule); `mod_label` is the mods.toml version ("1.8.0 # spoof for DH 3.3").
- `.github/workflows/build.yml`: JDK 17, fetches the DH jar from Modrinth and checks its SHA-512 (dev also downloads Create for
  Flywheel), builds, uploads the jar on pushes to
  stable and dev (skipped when a push only changes `doc/`, `docs/` or `.md` files); a `v*` tag drafts a release with the jar.
- A good build prints about 19 mixin warnings ("target is public", "Unable to locate ... mapping", `setActive`, `@Overwrite`): noise.
- Loom cache: a truncated `~/.gradle/caches/fabric-loom/1.19.2/forge/1.19.2-43.2.23/forge-config.json` breaks configuration
  ("End of input ... runs.gameTestServer"); delete that file. After a `build.gradle` change let IntelliJ's sync finish first.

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
- Dev only, batch 2: `vertices/ExtendedVertexLayout` (layouts + PATH_* bits), `VertexSelfCheck` (recorder/replay/compare),
  `VertexPathControl` (builder state for the self-check), `SeparateAoState`; fast paths in `MixinBufferBuilder`
  (`iris$finishAttributesDirect` = 16, `iris$writeWholeEntityVertex` = 17) and `BufferBuilderPolygonView.setupRaw` (18).
  Embeddium overwrites `BufferBuilder.nextElement` and keeps private element state: never set element state directly.
- Dev only: `vertices/VertexPathStats` + `VertexPathSource` (vertex path counters; `MixinBufferBuilder` implements the source and
  counts in its `endVertex` hook; our Embeddium writers count too), gated mixins in `mixin/vertexstats` (`vertex(14 args)` hook,
  Embeddium fallback writers) via `VertexPathStatsMixinPlugin` and `mixins.oculus.vertexstats.json`.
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
- Flywheel: its `ModelUtil` calls `BufferBuilder.begin()` before `ShadeSeparatingVertexConsumer.prepare()`, so format decisions
  belong in `begin()`. The standalone Oculus Flywheel Compat crashes on in-world shader toggles (fixed in our copy). Not ours: a one-off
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
- Repeatable views: note position and facing from F3 and return with `/tp @s <x> <y> <z> <yaw> <pitch>`; copy `latest.log`
  after each launch (the next one overwrites it). The overlay's first window after switching it on is empty; ignore it.
- Heat (2026-12-19): the laptop reaches its CPU thermal limit (~97 C) after about 8-10 minutes and loses 6-13 FPS. Start each
  run from a cool idle (below ~60 C), keep the same power mode for all runs (Cooler Boost needs Extreme Performance, which also
  raises power limits: only for cooling down between runs), FPS limit off, and compare windows from before the heat builds.
- A/B timing: timing log (overlay off, its text costs FPS when GPU-bound), same spot and view, no mouse movement, alternate
  off/on/off/on and compare averages; one off-then-on pair can show fake gains from drift. Reset to defaults also turns the
  timing log off. Batch 1 options are CPU-side, so compare the CPU column; a light scene is GPU-bound (Bliss composite).

## Pointers
`README.md` (users, pack table, credits) · `TEST_RESULTS.md` (all measurements) · `BACKPORT_CANDIDATES.md` (Emberlens list, Flywheel
plan, batch 2 requirements) · `doc/LOD_Shadow_Cache_Idea.md` (dropped item 20) · `IDEAS.md` (dev) · `claudeOld/`: per session a QUICK file (fast catch-up), a RESULT file (its test results) and the full snapshot; latest
`CLAUDE-20261219-1438-*`, before that `CLAUDE-20261204-2313-*`.
