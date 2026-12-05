<p align="center">
  <img src="banner.png">
</p>

# Spectacles
*An Oculus fork that got Distant Horizons 3.3.3 working on Forge 1.19.2 and got slightly carried away.*

Spectacles is an unofficial fork of [Oculus](https://github.com/Asek3/Oculus) (the Forge port of ["Iris"](https://www.curseforge.com/minecraft/mc-mods/irisshaders))
for Forge 1.19.2, focused on Distant Horizons. It was called Oculus until 2026-11-23; please don't report its issues to Oculus or Iris.

## TL;DR:
Spectacles is Oculus 1.6.9 for Forge 1.19.2 with the Distant Horizons 3.3.3 support of Oculus 1.8.0 backported: LODs with shaders, LOD shadows,
DH beacon beams and clouds. Tested with Complementary + Euphoria, Photon, Bliss and Sildur's Vibrant ([TEST_RESULTS.md](TEST_RESULTS.md)).
Dev branch only: optional optimizations from Emberlens and a CPU/GPU timing overlay on a new Experimental page (all off by default; first batch tested in game).

## Requirements and installation
- **Minecraft 1.19.2 with Forge.**
- **[Embeddium](https://www.curseforge.com/minecraft/mc-mods/embeddium) 0.3.18.1 or newer** (or
  [Rubidium](https://www.curseforge.com/minecraft/mc-mods/rubidium), which Embeddium is a maintained fork of). All testing used Embeddium 0.3.18.1.
- **[Distant Horizons](https://modrinth.com/mod/distanthorizons) 3.3.3**, the version Spectacles is built and tested against.
- Put `spectacles-mc1.19.2-<version>.jar` in your `mods` folder and remove any other Oculus jar: keep exactly one.
- Not compatible with OptiFine (like Oculus).
- Optional, for Create: [Oculus Flywheel Compat](https://www.curseforge.com/minecraft/mc-mods/iris-flywheel-compat)
  (`1.0.3b` tested). Choose your shader setting before joining a world (see Known quirks). The dev branch has it built in
  (being tested): there you don't need the separate mod, and if it is installed Spectacles leaves the work to it.

## Shader pack support

What was tested with Distant Horizons 3.3.3 (details in [TEST_RESULTS.md](TEST_RESULTS.md)):

| Pack | LOD terrain/water | LOD shadows | DH beacons/clouds | Notes |
|---|---|---|---|---|
| Bliss v2.1.2 | Yes | Yes, with Bliss's "DH shadowmap" option | Beams yes; DH clouds hidden (Bliss draws its own) | Far LOD shadows are faint (Bliss's DH shadowmap is experimental). Beam has a gap within ~32 blocks of you (Bliss's LOD overdraw cutoff) |
| Complementary Reimagined r5.10 + Euphoria Patches 1.11.2 | Yes | No (not supported by the pack) | Beams yes; DH clouds only with the cloud style set to vanilla | |
| Photon v1.3b | Yes | No (the pack turns them off) | Beams yes; DH clouds hidden (Photon draws its own) | LOD beams glow much brighter than vanilla beams (Photon treats them as full light sources) |
| Sildur's Vibrant 1.541 | Yes | Not tested | Not tested | |
| Sildur's Vibrant 1.41 | Hidden | No | No | Made before DH support: LODs are hidden while it is active instead of drawn wrong |

Packs without DH support get the same treatment as Sildur's 1.41: switching to a DH-aware pack or turning shaders off brings LODs
back without a restart. With shaders off, LODs render as normal.

## Notes
- **What Spectacles is:** Oculus 1.6.9 (Teqed's `1.19.2` branch) with the Distant Horizons features of Oculus 1.8.0 ported over.
  The rest of 1.8.0 (the Iris 1.7 rewrite, e.g. tessellation shaders) is not included; single features are ported when a pack
  needs them. Spectacles has its own version numbers, starting at 1.0.0.
- **Why the version says `1.8.0`:** Distant Horizons only accepts Oculus 1.8.0 or newer, so the version label inside the mod
  starts with `1.8.0`. The mod ID (`oculus`), the Java packages and the settings files (`config/oculus*.properties`) are also
  unchanged, so DH, Oculus Flywheel Compat and other mods that look for Oculus keep working.
- **Dev branch:** this is the `dh-3.3.3-mekanism-dev` branch, building betas of 1.1.0: `spectacles-mc1.19.2-1.1.0b1.jar` now (batch 1 and built-in Flywheel Compat), `1.1.0b2` with the next batch.
  It adds an Experimental page with optional Emberlens optimizations and a CPU/GPU timing overlay, all off by default; the first
  batch is tested in game (details under Changes). It also has Oculus Flywheel Compat built in (being tested): Create's Flywheel
  instancing keeps working under shader packs without the separate mod. If the separate mod is installed, Spectacles leaves the
  work to it.

## Known quirks (not Spectacles bugs)
These come from other mods or shader packs; they are listed so they are not reported as Spectacles bugs.

- **Oculus Flywheel Compat**
  - **Turning shaders on inside a world crashes the game** (a native access violation) once Create models have been built with
    shaders off. While shaders are off, the mod marks Flywheel's reused model buffers to use the plain 32-byte vertex format and
    never clears that mark. After shaders are switched on, those buffers keep producing 32-byte data, which the mod then reads
    with its 52-byte shader-format reader, running past the end of the data. Workaround: choose your shader setting before
    joining a world, or switch at the title screen. Fixed in the built-in copy on this dev branch (being tested); applies only
    to the separate mod.
- **Distant Horizons**
  - **Faintly glowing modded blocks glow as LODs with shaders** (e.g. all 26 Serene Shrubbery plants, which give off light level 1,
    and AE2's certus quartz buds and clusters). DH classifies any block that gives off light as illuminated. Workaround: add them to
    DH's Advanced > Graphics > Culling > "Ignored Block CSV" (exact `modid:block` IDs separated by commas; no wildcards), e.g.
    `ae2:small_quartz_bud,ae2:medium_quartz_bud,ae2:large_quartz_bud,ae2:quartz_cluster`. They then no longer appear in LODs;
    nearby chunks are unchanged.
  - **DH clouds show only with some packs.** Spectacles hides DH's clouds when the pack turns clouds off (Bliss, Photon,
    Complementary with its own clouds). With Complementary's cloud style set to vanilla, DH's clouds replace vanilla's and are drawn
    through the pack. If they clash with a pack's own clouds, turn off DH's cloud rendering in DH's settings. Far DH clouds can cover
    distant mountains that rise above cloud height; the clouds are closer, so that is correct.
  - **Blocks you just placed or removed are not updated in the LOD yet** (e.g. a new beacon has no LOD beam yet, or a beacon you
    broke still shows its beam). DH updates a changed chunk's LOD when the chunk is saved or unloaded, which can take a while while
    DH is still generating. Moving far enough away for the chunk to unload, or rejoining the world, updates it.
  - **LOD data from DH 2.x shows as magenta/black checkers** until DH regenerates it.
  - **An occasional crash on Save and Quit** (`NoClassDefFoundError: DhApiWorldUnloadEvent` in DH's own code). Seen once, not
    reproduced. If it repeats, try Java 17 or 21.
  - **`Unable to convert config value ... for config [mapTest]`** is logged each time DH saves its settings. Harmless.
- **Bliss**
  - **Far LOD shadows look faint** with its DH shadowmap option, most likely because that mode is experimental (one shadow map
    stretched over the whole LOD range).
  - **With a small shadow distance, light shafts seem to stream out of distant LODs.** Areas outside the shadow map count as lit.
    Set Bliss's shadow distance to about your DH render distance.
  - **Sunlight leaks into shallow caves at a low sun with the DH shadowmap option off and a low render distance.** Only terrain
    inside your Minecraft render distance is drawn into the shadow map, so a hill farther away than that casts no shadow. With a
    low sun, the light reaching a cave under that hill has to pass through it, so it lights the cave. Turn the DH shadowmap on (LODs
    then cast those shadows) or raise the render distance. Most other packs hide this by darkening sunlight wherever there is no
    sky light. Bliss can do the same: turn on `OLD_LIGHTLEAK_FIX` in its Direct Light menu (off by default). Side effect: sunlit
    spots with little sky light, such as under overhangs, get darker.
  - **Near the edge of your render distance, light shafts around buildings can change as you move** with the DH shadowmap on:
    the LOD version of a building is coarse (windows filled in), so its shadow differs from the real one. A higher render
    distance avoids it.
  - **The "IRIS REQUIRED" label** next to its DH options is fixed text in Bliss's menu, not a detection failure.
- **Photon**
  - **The upper part of a DH beacon beam turns dark with cloud shadows on.** Photon's clouds darken the beam from about the cloud
    layer upward; raising Photon's cloud altitude moves that point up with them. Its own behaviour with DH objects.
  - **DH beacon beams glow much more strongly than vanilla beams**, with a large halo in rain. DH gives beams its "illuminated"
    material (the one used for glowstone, lanterns and lava in LODs), which Photon renders as a full-strength light source;
    Minecraft's own beam goes through Photon's dedicated beacon-beam program. Real Oculus 1.8.0 passes the same data. Photon's
    bloom, emission or fog settings can soften it.
  - **`#endif without #if`** is logged on every load. It comes from Photon's own files and does not affect rendering.

## Changes
Compared with Teqed's Oculus 1.6.9 `1.19.2` branch. All DH features of real Oculus 1.8.0 are backported.

- DH shader integration from PolarBearEs's `Oculus` fork (itself based on fangyu-mc's `oculus-dh3-compat`): `dh_terrain` and
  `dh_water` programs, the `dhDepthTex`/`dhDepthTex1` samplers, the `dh*` uniforms, the `DISTANT_HORIZONS`/`DH_BLOCK_*` macros,
  framebuffer override and DH terrain transformer, so packs like Euphoria can see LOD depth. Mixins into DH 3.3.3:
  `MixinDHApplyShader`, `MixinDHFramebufferClear`, `MixinDHOculusAccessor`, `MixinDHRenderPassState`, `MixinDHShadowPassGuard`.
- The shadow guard stops DH from rendering LODs during the shadow pass unless the pack has `dh_shadow`, which fixed light leaks and
  a large FPS cost. It also hides LODs for packs without `dh_terrain` (as real Oculus 1.8.0 treats them as incompatible), instead of
  drawing them into a buffer the pack uses for something else.
- LOD shadows (`dh_shadow`), with shadow-pass culling of LODs that cannot cast a shadow into view.
- DH generic rendering (beacon beams, DH clouds, API boxes), ported from Oculus 1.8.0.
- `program.X.enabled` values are evaluated as boolean expressions.
- Fixes for packs written for Iris 1.7+: `shaders.properties` no longer has `IS_IRIS`/`DISTANT_HORIZONS` erased or `#ifndef` lines
  broken by text replacement (this broke Bliss, Photon and parts of Euphoria), and `dhRenderDistance`/`dhNearPlane`/`dhFarPlane`
  are visible to `shaders.properties` expressions (Photon rendered black without it).
- Entity batching rejects a `null` RenderType right away, so a crash caused by another mod names that mod instead of Spectacles
  (same code as Asek3/Oculus#874 on 1.20.1).
- DH's SSAO and fog overrides under shader packs now pass Spectacles as the caller, so DH no longer logs a deprecated-API warning.
- Mekanism fixes ported from Asek3's 1.19.2 branch and Mekalus: MekaSuit and flamethrower shaders, with a corrected flame vertex format.
- Memory leak fix for Flywheel's `WorldAttached` (Create's renderer; from Mekalus). Unrelated to the Oculus Flywheel Compat mod.
- Renamed to Spectacles (display name, jar name, log/F3 prefix); mod ID, packages and the 1.8.0 version label are unchanged.
- Experimental page with toggleable Emberlens optimizations (all off by default) and CPU/GPU pass timing. The shader pack screen's
  top row is now three buttons: Open Pack Folder, Shader Pack Settings, Experimental.
- `RenderTargets` re-attaches depth when Minecraft's depth texture id changes, not only its version (fix from Emberlens).

<details>
<summary><b>Technical details</b> (for pack authors and the curious)</summary>

**LOD shadows.** When a pack ships a `dh_shadow` program and doesn't disable it (`dhShadow.enabled`), LODs are drawn into the
shadow map using the sun's matrices, and DH never clears the shadow map. Only Bliss does this among the packs tested (its "DH
shadowmap support" option); Complementary, Euphoria and Photon turn LOD shadows off themselves. `shadowNearPlane`/`shadowFarPlane`
(Iris 1.7+) are supported; with `-1` the shadow depth range covers the full DH render distance (same as real Oculus 1.8.0), so
distant LODs fit in the shadow map.

**Shadow-pass LOD culling** (only while a pack's `dh_shadow` is active). DH culls LOD sections against the shadow frustum, with the
same rules as Oculus 1.8.0 but in one class instead of four mixins. The frustum's far plane is extended to DH's render distance
(`(renderDistance + 512) * sqrt(2)`, read live from DH's config), so distant LOD shadows are kept; unlike 1.8.0 the vanilla near
plane is kept, so the frustum is never smaller than before and nearby shadows cannot be culled. About half the LODs are skipped when
facing the sun or looking sideways, roughly 10-15% more FPS in Bliss; facing away from a low sun nothing is culled, which is correct.
DH's "Disable Shadow Pass Frustum Culling" option turns it off. Tested with Bliss at shadow map resolution 4096, DH 128 chunks and
Minecraft render distance 4: no shadows lost, nearby and player shadows unchanged, pack switches and DH render distance changes work
in-world.

**`program.X.enabled` expressions.** Values that combine options with `&&`, `||`, `!`, parentheses or `defined()` (Bliss uses
`TRANSLUCENT_ENTITIES && IS_IRIS`) are evaluated instead of being read as one unknown option that always counts as on. Names resolve
to boolean pack options, then to defined macros such as `IS_IRIS`; anything unreadable keeps the old behaviour (on), with a warning.
Real Oculus 1.8.0 does not do this.

**DH generic objects** (beacon beams beyond your render distance, DH's own clouds, and boxes other mods add through DH's API). They
are drawn through the pack's `dh_generic` program, or its `dh_terrain` program if it has none (as in real Oculus 1.8.0), with a
shader transformer for DH's instanced boxes and the LOD matrices and lightmap, so they are lit, fogged and hidden behind LOD terrain
like the LODs themselves, and glowing ones get the pack's glow (beacon beams are emissive at night in Bliss and get Photon's bloom;
DH clouds are lit and fogged by Complementary). Unlike 1.8.0 they are left out of the LOD shadow pass. A pack's own `dh_generic`
program was tested with a modified Bliss (no released pack ships one yet); like 1.8.0, it uses the pack's `blend.dh_generic`
setting. If the program cannot be built, DH's beams and clouds are hidden while that pack is active (before, DH drew them with its
own shader into the pack's buffers, which can show garbage colours). Packs that discard LOD pixels near the player (Bliss's DH
overdraw prevention) cut the same zone out of the beam; Minecraft's own beam covers it once the chunk is loaded.

**Oculus Flywheel Compat** raised FPS with Photon by about a third around Create contraptions in testing.

**Built-in Oculus Flywheel Compat (dev branch, being tested).** The dev branch includes leon-o's Oculus Flywheel Compat under
`compat/flywheel`, so Create's Flywheel instancing keeps working under shader packs without the separate mod. It is on whenever
Flywheel is installed and the separate mod is not (the log says which one is used). Changes from the separate mod: the
shader-toggle crash is fixed (block models are read in the format they were built in, and Flywheel's buffers no longer keep a stale
32-byte flag), and old pipelines no longer stay in its program cache. `-Dspectacles.flywheel=false` turns the built-in copy off for
troubleshooting only.

**Experimental page (dev branch; first batch tested in game 2026-12-04).** The shader pack screen's "Experimental..." button opens global options
(saved in `config/oculus-experimental.properties`, not per pack) for small CPU optimizations ported from the
[Emberlens](https://github.com/shuttheirprayer/Emberlens) fork. Everything is off by default, and with everything off Spectacles
runs the same code as before. Each option's tooltip gives what it does, the expected benefit, a risk level and when it applies.
"Enable safe optimizations" turns on the low-risk ones; "Reset to defaults" turns everything off again. The same page has a
**timing overlay** and **timing log**: CPU and GPU milliseconds per render pass (shadow, DH LODs, gbuffers, deferred, composite,
final), plus whole-frame FPS and 1% low; the log also notes the setup it measured (version, shader pack, Flywheel compat,
options on). No Emberbium needed. Next batch (planned): faster vertex writing for entities, after the built-in Flywheel Compat
has been tested, since both touch the same vertex code. See [BACKPORT_CANDIDATES.md](BACKPORT_CANDIDATES.md).

</details>

### Building
Needs JDK 17 (JDK 21+ fails to compile). Put `libs/DistantHorizons-3.3.3-1.19.2-fabric-forge.jar` in `libs/` (compile-only), then `./gradlew build`.

## Credits
- **Teqed**: the [Oculus `1.19.2` branch](https://github.com/Teqed/Oculus/tree/1.19.2) this fork is based on.
- **Asek3**: [Oculus](https://github.com/Asek3/Oculus); its 1.20.1 Oculus 1.8.0 source is the reference for the DH backport, and its 1.19.2 branch the source of the Mekanism fixes.
- **Askadar**: the original DH version spoof.
- **KostromDan**: the [Mekalus](https://github.com/KostromDan/Mekalus) fork (Mekanism and Flywheel fixes).
- **PolarBearEs** and **fangyu-mc**: DH shader integration ([PolarBearEs's Oculus fork](https://github.com/PolarBearEs/Oculus/tree/1.19.2),
  built on fangyu-mc's oculus-dh3-compat, whose repository is no longer online).
- **shuttheirprayer**: [Emberlens](https://github.com/shuttheirprayer/Emberlens) (1.20.1 Oculus fork, LGPL-3.0-only), source of the
  experimental optimizations, the `RenderTargets` depth fix and the idea for the pass timing tool. Ported code is marked
  "(Emberlens)" in comments; [BACKPORT_CANDIDATES.md](BACKPORT_CANDIDATES.md) lists each change with its Emberlens commit.
  Nothing from Emberlens's companion Embeddium fork (Emberbium) is used or required.
- **leon-o and contributors**: [Iris & Oculus Flywheel Compat](https://github.com/leon-o/iris-flw-compat) (MIT; its license names
  leon-o's other Git name, Red Face), built into the dev branch under `compat/flywheel`; the license is in `LICENSE-iris-flw-compat.txt`.
- **coderbot, IMS212 and contributors**: the original Iris.

## Contributors
<a href="https://github.com/Asek3/Oculus/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=Asek3/Oculus" />
</a>

## License

[LGPL-3.0 license](https://github.com/Asek3/Oculus/blob/1.16.5/LICENSE)

This fork, including the code ported from Emberlens (LGPL-3.0-only) and the other forks credited above, is distributed under the
same LGPL-3.0 license. This repository is the source for any jar built from it.
