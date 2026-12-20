# Ideas for later

Not planned work. Things worth trying one day, written down so they don't get lost. Planned ports live in
[BACKPORT_CANDIDATES.md](BACKPORT_CANDIDATES.md).

## Modern OpenGL experiment branch (way later)

The user runs ThreatenGL, which makes Minecraft request an OpenGL 4.6 context instead of 3.2. That opens up newer GL features.
Idea: a separate branch off dev (for example `gl46-experiments`), every feature behind a capability check with the current
path as fallback, and measured with the timing overlay (CPU and GPU ms) before anything moves to dev.

Starting point (what the tree already has):
- **DSA** is already used when GL 4.5 or `ARB_direct_state_access` is present (log line "OpenGL 4.5 detected, enabling DSA").
  There may be leftover bind-to-edit code paths to convert, but it is not a new feature.
- **Compute shaders and SSBOs** are already supported *for shader packs* (`COMPUTE_SHADERS`, `SSBO` feature flags). New here would
  be Spectacles using them for its own work.

Candidates, roughly from least to most work:
1. **`GL_KHR_parallel_shader_compile`**: compile all of a pack's programs at once and link when ready, instead of one after
   another. Should cut pack load and pack switch time, which is the slowest thing users see. Self-contained, low risk, easy to
   measure (load time in the log). Good first experiment.
2. **Persistently mapped buffers** (`ARB_buffer_storage`, `GL_MAP_PERSISTENT_BIT`): stream per-frame data (uniform blocks, entity
   vertex uploads) into a buffer that stays mapped, instead of re-uploading every frame. Needs fences so the CPU never writes into
   data the GPU is still reading.
3. **SSBO + multi-draw indirect**: batch many draws into one call. Scope is limited: chunk terrain is Embeddium's job (it already
   batches draws per region) and LODs are DH's, so the realistic target is entity and block-entity rendering in Spectacles's own
   batching. Big change; only worth it if the timing overlay shows draw-call CPU cost dominates.
4. **Compute shaders for GPU offloading**: candidates are clearing or copying render targets, depth copies (`copyPreTranslucentDepth`
   and friends), or culling. Each needs a clear measured win over the current GL calls.

More candidates (2026-11-23 brainstorm), grouped by what they save:

*Pack load and switch time*
5. **Program binary cache** (`glGetProgramBinary` / `glProgramBinary`, GL 4.1): save each linked pack program to disk, keyed by
   driver version + shader source hash, and load it next time instead of compiling. Pairs with parallel compile (first load) for
   near-instant later loads. Drivers may reject old binaries after an update: fall back to compiling.

*CPU cost per program switch / draw*
6. **Multi-bind textures** (`glBindTextures`, GL 4.4): bind all of a program's samplers in one call instead of one
   active-texture + bind per unit. Note: the tree already has an `IrisRenderSystem.bindTextures` using it, but it is commented
   out; find out why before reviving it.
7. **Uniform buffer for shared per-frame uniforms** (UBO): matrices, camera, time and so on are uploaded to every program
   separately today. One buffer written once per frame and bound for all programs could remove many `glUniform*` calls.
   Needs the shader transformer to move plain `uniform` declarations into a block, and GLSL 1.40+, so it can only apply to packs
   whose version allows it. Big change; measure uniform upload cost first.
8. **Framebuffer invalidation** (`glInvalidateFramebuffer`, GL 4.3): tell the driver which render targets don't need their old
   contents. Small, low risk; the gain on desktop GPUs is probably small.

*Letting the GPU skip work*
9. **Occlusion queries + conditional rendering** (GL 3.0/3.3): draw a block entity's or entity's bounding box as a query and let
   the GPU skip the real draw if it was hidden, without the CPU waiting for the answer. Useful in bases full of chests and machines.
10. **GPU-driven culling**: compute shader culls instances and writes indirect draw commands, drawn with
    `glMultiDrawElementsIndirectCount` (GL 4.6) so the GPU also decides how many draws there are. The largest idea here; only
    for entity/block-entity batching (terrain is Embeddium's, LODs are DH's).

Already present, so not new: `glCopyImageSubData` for depth copies (`DepthCopyStrategy.Gl43CopyImage`, picked automatically when
available), `glClearTexImage` for custom images, `glBindSamplers` multi-bind (and its fast path on the Experimental page).

Not useful here: SPIR-V shaders (packs are GLSL source), bindless textures (vendor extension, every pack shader would change),
separate shader objects (little to gain).

### Notes: parallel compile + program binary cache (user, 2026-11-23)
Candidates 1 and 5 work as one feature:
- **First load:** with `GL_KHR_parallel_shader_compile` / `GL_ARB_parallel_shader_compile`, submit compile and link for all of a
  pack's programs first, so the driver's worker threads run them side by side, and only then check `GL_LINK_STATUS` (checking early
  makes the driver wait).
- **Later loads:** once a program links cleanly, save its blob with `glGetProgramBinary` (store the binary format with it). Key it by
  a SHA-256 of the final GLSL sources actually sent to the driver (after preprocessing and our transformers), the active pack options
  and macros, and `GL_RENDERER` + `GL_VERSION`. Next time, `glProgramBinary` skips compiling entirely. If `GL_LINK_STATUS` is
  `GL_FALSE` afterwards (driver update, changed GPU), delete the entry and compile normally.
- Some drivers may need `GL_PROGRAM_BINARY_RETRIEVABLE_HINT` set before linking to give a binary back.
- **Driver caches:** NVIDIA already keeps its own shader disk cache, so the gain there may be small; Mesa/AMD, and modded Java
  launches, often bypass or evict theirs when pack macros change. Measure cold launch vs. warm reload pack-load times in the log
  to see what our cache adds on top of the driver's.

Constraints:
- Without ThreatenGL (or on drivers that only give 3.2 core) everything must fall back to today's path. macOS stops at GL 4.1.
- Only NVIDIA on Windows is available for testing; AMD and Intel drivers behave differently with persistent mapping and
  parallel compile.
- Must not break DH, Embeddium or Oculus Flywheel Compat (or our built-in copy in `compat/flywheel`, dev).

## Other ideas from the 2026-11-23 brainstorm

- **Pack compatibility readout**: show on pack load which DH programs and feature flags the pack asked for and which Spectacles
  has (`dh_terrain`, `dh_shadow`, `dh_generic`, missing features), instead of only log lines.
- **DH clouds vs pack clouds**: detect a pack that draws its own clouds and offer to turn DH's cloud rendering off.
- **Shader patching in CI**: run the glsl-transformer harness (the offline check used for `dh_terrain`/`dh_generic`) over sample
  pack shaders on every push, so a broken transformer fails the build instead of the game.
- **Ortho-box culling for LOD shadows**: skip LOD sections outside the shadow map's box (helps Bliss's DH shadowmap with a short
  shadow distance only).
- **Publishing beyond GitHub** (Modrinth): allowed under the LGPL; needs a clear note that the "1.8.0" label is only for DH and
  that this is not official Oculus.
- **Newer DH versions on 1.19.2**: check how much of the integration survives if DH ships updates for 1.19.2.
- **Trim CLAUDE.md**: keep current rules up front, shorten the day-by-day history.

## Redundant rendering scan (2026-12-20; ideas for later, user decision)

Found while reading the shadow pass, pipeline, composite/final and DH glue. No double draws; these are leftovers. Item 24
(cached texture unbind) went into batch 3; shadow chunk-list caching was rejected (`BACKPORT_CANDIDATES.md`, Not porting).
- **Duplicate allocation**: `ShadowRenderer.renderShadows` sets `visibleBlockEntities = new ArrayList<>()` twice in a row
  (approved to remove; trivial, do it with the next batch that touches the shadow pass).
- **Entity vertices built twice per frame**: entity geometry is built on the CPU for the main view and again for the shadow pass
  (4 Touhou maids: ~1 ms main, about as much again in the shadow pass). Building once and drawing twice needs the vertices in
  world space (1.19.2 bakes the camera rotation into the PoseStack), so it is a large change, not a batch item.
- **Name tags / text in the shadow pass**: entities in the shadow pass render their name tags, and the pack's shadow text program
  keeps any non-zero alpha, so the dark name plate probably casts a shadow. Check in game first (F5 own name, or a name-tagged
  mob). Skipping it changes visuals, so it would be its own option; fits with the later text-rendering fix.
- **`dhDepthTex1` copy**: `DHCompat.copyOpaqueDepth` copies DH's depth every frame even when no program samples `dhDepthTex1`.
  Skip when unused; ~0.02-0.05 ms GPU at laptop resolution (compare the GPU column, Bliss and Photon).
- **DH generic renderer in the shadow pass**: DH sets up its generic object renderer (clouds, beams) in the LOD shadow pass and we
  then cancel every object one by one; cancelling the whole generic pass there would save the setup. Microseconds.
