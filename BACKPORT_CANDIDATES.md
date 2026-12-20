# Backport candidates (non-DH)

Changes from other Oculus forks that could be ported to this tree. Only changes that work with stock
Embeddium/Rubidium are listed. Items 1-13, 15 and 22 are ported (batch 1, 2026-11-23; tested in game and done 2026-12-04, results in `TEST_RESULTS.md`); 16-18 are batch 2 on dev (1.1.0b2): counters validated, then the self-check and all three items implemented 2026-12-19 (user decision after the counts), each its own option, off by default, checked offline; in-game self-check and benchmarks next (status below the batch 2 requirements); 20 (with 21 folded in) was dropped 2026-11-24.

Source so far: [Emberlens](https://github.com/shuttheirprayer/Emberlens) (1.20.1 fork of Oculus 1.8.x,
LGPL-3.0 like this repo; port with credit). Read 2026-11-23 at `44ebaaff9`. Each entry was checked
against this tree: the original code Emberlens changed is present here in the same form, under
`net.coderbot` instead of `net.irisshaders`.

Status: `todo` = not started, `ported` = in a commit (add the hash), `tested` = checked in game,
`skip` = decided against.

Ported optimizations are toggles on the Experimental page (shader pack screen > "Experimental..."), all off by
default and stored globally in `config/oculus-experimental.properties`; with all of them off the code paths are the
stock ones. Correctness fixes (15) are always on and committed separately. No Emberbium dependency.

**Method shape rule (2026-11-24).** "All off = baseline" also has to hold for other mods' mixins, which match the bytecode
shape of a method, not its behaviour. So a port must not change, even with its option off: the local variables in scope at
existing instructions (captured-locals injectors), or the number and order of calls/field accesses/`new` of targets the method
already uses (injection points by ordinal). New code paths go into helper methods with new names; the original method only
gains the flag check and a call to the helper (and possibly an early `return`, which is still a real return). Fixed for batch 1
in `d392ef5` -> `d9d1ee6` (dev): `NormalHelper` (item 9) had moved `bitcoeff` into the `if`, changing the local variable table
(javap on stub builds before/after: original and fixed tables identical, 47 and 50 locals); items 4, 5 and 6-7 had their fast paths
inlined next to calls the methods already make. Remaining always-on shape changes, judged harmless (vendored or internal code nobody
hooks; behaviour identical when off): `ExpressionResolver` named variables are a `NamedVariable` class instead of two anonymous
classes (item 10), `IrisTimeUniforms` lambdas read the time through a helper (item 11), sampler/coherent-memory tracking fields in
`IrisRenderSystem` (items 1-2). Oculus Flywheel Compat's hooks into Oculus (checked 2026-11-24 on leon-o/iris-flw-compat `1.19.2`:
`ProgramSamplers.builder` argument, `NewWorldRenderingPipeline.<init>` TAIL, invokers, an `ExtendedShader` accessor,
`ShadowRenderer.renderShadows` HEAD and TAIL) do not touch any batch 1 change.

Item 9 numeric note: the result can differ from today only on degenerate triangles (UV area close to zero), where the unnormalized
dot can underflow to -0 (read as "not negative") or the normalized one can overflow to 0, flipping the tangent sign. The tangent
itself is meaningless there, so no visible effect. No vertex format stores a bitangent (shaders rebuild it from normal, tangent and
the sign), and all callers, including other mods' writers, only see the packed return value.

## Small, low risk (CPU per draw; helps every pack)

| # | Change | Emberlens commit | Our file(s) | Status |
|---|---|---|---|---|
| 1 | `unbindAllSamplers` tracks the highest bound unit and clears only up to it with one `glBindSamplers`, instead of walking every texture unit | `15e3fe0e6` | `iris/gl/IrisRenderSystem.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 2 | Skip the `glMemoryBarrier` in `Program.use()` until the pack has bound an image or storage buffer | `f62845b4b` | `iris/gl/program/Program.java`, `IrisRenderSystem.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 3 | Cache the projection inverse, model-view inverse and normal matrix in `ExtendedShader`; recompute only when the matrix changes | `1e56e4871` | `iris/pipeline/newshader/ExtendedShader.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 4 | Custom uniforms: version counter per uniform and a flat per-pass push list, so `push()` uploads only changed values and stops boxing locations | `8c0ea4b2b`, part of `70d2cc4a9` | `iris/uniforms/custom/CustomUniforms.java`, `cached/CachedUniform.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 5 | Indexed loops instead of iterators over the per-bind uniform/sampler/image lists | `26ce8715f` | `iris/gl/program/Program{Uniforms,Samplers,Images}.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 6 | Entity buffer LRU: `Object2IntLinkedOpenHashMap` (`getAndMoveToLast`) instead of `LinkedHashMap<RenderType,Integer>` | part of `70d2cc4a9` | `batchedentityrendering/impl/FullyBufferedMultiBufferSource.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 7 | Entity render ordering: don't reallocate empty graphs every frame; skip empty graphs in `getRenderOrder` | `24911620d` | `batchedentityrendering/impl/ordering/GraphTranslucencyRenderOrderManager.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 8 | `MapDigraph` vertex map: `Object2ObjectLinkedOpenHashMap` instead of `LinkedHashMap` | `56b51f4e0` | `de/odysseus/ithaka/digraph/MapDigraph.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 9 | Drop the bitangent normalisation in tangent generation (only its sign is used; Emberlens ships a check) | `c85881622` | `iris/vertices/NormalHelper.java` | ported `d392ef5` (toggle), tested 2026-12-04; method shape restored `d9d1ee6` (see below) |
| 10 | Custom-uniform expressions: a named variable caches its lookup per context instead of resolving the name on every evaluation | part of `70d2cc4a9` | `kroppeb/stareval/resolver/ExpressionResolver.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 11 | Date/time uniforms read the clock lazily (once per tick, only if a pack uses them) | part of `70d2cc4a9` | `iris/uniforms/IrisTimeUniforms.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 12 | `PipelineManager.getPipeline()` returns a cached `Optional` instead of allocating one per call | part of `70d2cc4a9` | `iris/pipeline/PipelineManager.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 13 | Don't sort the entity list when no shader pack is active | part of `70d2cc4a9` | `batchedentityrendering/mixin/MixinLevelRenderer_EntityListSorting.java` | ported `d392ef5` (toggle), tested 2026-12-04 |
| 14 | Shadow pass: replace the outline buffer source with one that discards everything (outlines are never drawn into the shadow map) | part of `70d2cc4a9` | `batchedentityrendering/mixin/MixinRenderBuffers.java`, `iris/pipeline/ShadowRenderer.java` | skip: our shadow pass never calls `outlineBufferSource()` (entities draw into `buffers.bufferSource()`), so it would do nothing |
| 15 | Bug fix: `RenderTargets.resizeIfNeeded` also recreates depth when the depth texture id changes, not only the version | part of `70d2cc4a9` | `iris/rendertarget/RenderTargets.java` | ported `11e0bc1` (always on) |

## Larger

| # | Change | Emberlens commit | Our file(s) | Notes | Status |
|---|---|---|---|---|---|
| 16 | Extended vertex writing: precomputed offsets per format (`ExtendedVertexLayout`), one hook at the end of each vertex with direct buffer writes instead of `putShort`/`nextElement` chains | part of `70d2cc4a9` | `iris/mixin/vertices/MixinBufferBuilder.java` (+ new `ExtendedVertexLayout`) | The biggest CPU win for entities. Our 1.19.2 mixin differs a little (UV1 injection), so it needs adapting, not copying. Test entities, text/glyphs, terrain fallback, MekaSuit | ported `1ae4d7fa` (option "Direct extended attributes", off by default); offline self-check clean; in-game test next |
| 17 | Fast path that writes a whole 56-byte entity vertex with `MemoryUtil` stores | `44ebaaff9` | new `MixinBufferBuilder_FastEntityVertex` | Depends on 16. Guarded by a layout check | ported `4403b3df` (option "Whole entity vertex writer", off by default); offline self-check clean; in-game test next |
| 18 | `BufferBuilderPolygonView` reads through raw addresses | `44ebaaff9` | `iris/vertices/BufferBuilderPolygonView.java` | Small; fits with 16 | ported `4d37fcbc` (option "Raw polygon reads", off by default); offline self-check clean; in-game test next |
| 19 | Chunk meshing hooks: `@ModifyExpressionValue`/`@Local` instead of `@Inject` + `LocalCapture` (no callback object per block) | `c386e5ea5` | `iris/compat/sodium/mixin/block_id/MixinChunkRenderRebuildTask.java` | Needs MixinExtras, which this tree does not bundle (would need jar-in-jar). Our 1.19.2 Embeddium meshing code also differs | todo |

> Requirements for 16-18 (user, 2026-11-23): Oculus Flywheel Compat writes and reads its own unsafe 52-byte vertex format (`ExtendedBlockWriterUnsafe`, `IrisBlockVertexListUnsafe`) while shaders are on. `ExtendedVertexLayout` (16) and the 56-byte fast entity vertex path (17) must only engage when the BufferBuilder's current `VertexFormat` is exactly the Iris format they were built for (identity check, plus stride and element layout), fall back to the stock path for anything else, and never touch buffers or formats Flywheel owns. Test them together with Flywheel Compat near Create contraptions (moving and static, shaders on), with the options on and off, and watch for vertex corruption or an EXCEPTION_ACCESS_VIOLATION like the known shader-toggle crash.

> Equivalence self-check for 16-18 (user, 2026-12-04): a dev-only check that runs the old and the new path on the same inputs and
> compares not only the final vertex bytes but also: (1) the complete bytes of each vertex and each completed quad; (2) buffer
> position and stride advancement (`nextElementByte`, capacity growth); (3) vertex counts and element-state transitions
> (`elementIndex`/current element, the Iris vertex/polygon counter, `extending`, `injectNormalAndUV1`); (4) the computed mid-UV,
> tangent and normal per quad. Both paths run on **isolated buffers** (record the inputs of each vertex and quad, including the
> captured entity/block-entity/item IDs and the terrain block/render type/local position, and replay them into separate scratch
> builders) so neither path's state leaks into the other or into the real buffer. Item 18 specifically: raw reads can give
> correct-looking output while reading outside the quad, so in self-check mode every raw read asserts its address lies inside
> the current quad (`[quadStart, quadStart + vertices * stride)`) and inside the buffer's capacity. Off by default, dev only;
> it logs the first mismatch with the format, vertex index, field and both values, then disables itself.

> Fast-path counters for 16-18 (user, 2026-12-04): lightweight, aggregated counters, never per-vertex logging. Count fast-path hits
> and fallbacks per item, with fallbacks split by reason (format not the exact Iris layout, default color set, mid-vertex
> `elementIndex != 0`, not enough capacity, startup layout check failed, other). Reported through the pass timing tool: one
> summary per timing-log interval appended to the log line and a row on the overlay (hits, fallbacks, top reasons, hit rate),
> reset each interval. Counting only runs while a separate dev toggle "Fast-path stats" is on (one static boolean check
> otherwise) and is off for the final performance measurements; it must not change which path is taken. BufferBuilders are also
> used off the render thread (e.g. Flywheel's thread-local model builders), so the counters must be thread-safe and cheap
> (`LongAdder` or per-thread counts summed at report time), not plain shared ints.

> Batch 2 order (user, 2026-12-19): counters first, nothing else. First establish how much vertex traffic actually takes the
> per-element BufferBuilder path in our 1.19.2 setup, given Embeddium's own fast entity writer: count vertices by format and
> eligibility, and tell the slow path apart from Embeddium's fast path where practical. Dev-only, off by default, independent
> of rendering, aggregated counts reported through PassTiming, no per-vertex logging or timing calls. Once the counters are
> validated, profile the Photon village and a few modded-entity/GeckoLib scenes, then decide whether 16-18 are worth doing.
> For the later self-check: compare all meaningful vertex fields and builder state, and ignore padding bytes only after
> confirming they are not consumed downstream (the old path leaves the padding bytes as they were in memory, Emberlens's fast
> path writes zeros there). No fast path until that decision.

**Batch 2 status (2026-12-19): vertex path counters on dev (1.1.0b2), validated in game the same day** (results in `TEST_RESULTS.md`: Create spot about a third of the widened vertices per element, all `vertex(14 args)` calls fast-path candidates; village about 6%, world text entirely per element; next: a GeckoLib / modded-entity scene, then the decision). Experimental page > Timing >
"Vertex path stats" (`vertexPathStats`, off by default, applies after a restart; `-Dspectacles.vertexPathStats=true` also
works). `VertexPathStatsMixinPlugin` reads it at startup: off = the counting mixins (`mixins.oculus.vertexstats.json`) are not
applied and `VertexPathStats.ENABLED` (a static final from a system property the plugin sets) is false, so the guarded calls in
our own code compile away. Counted, per gameplay frame (menu frames dropped), in the timing log (one extra "Vertex paths" line
per entry) and the overlay:
- per-element BufferBuilder path (Iris's `endVertex` hook): vertices by kind (terrain, entity, text = widened
  POSITION_COLOR_TEX_LIGHTMAP), the part without polygon data (mode other than QUADS/TRIANGLES), polygons finished (item 18's work);
- `BufferBuilder.vertex(14 args)` calls (item 17's entry): fast-path candidates (Iris entity builder, exact `IrisVertexFormats.ENTITY`,
  56-byte layout checked once at startup, no default colour, `elementIndex == 0`, QUADS/TRIANGLES, capacity) and the first reason
  for every other call (text builder, default colour, mid-vertex, mode, capacity, layout; terrain builders; other formats);
- Embeddium's direct writers (our `EntityVertexBufferWriter*`, `GlyphVertexBufferWriter*`) and Embeddium's fallback writers feeding
  an Iris-extended builder (quads, glyphs).
Counters are `LongAdder`s folded once per frame on the render thread; the "Timing config" line says "vertex path stats: ON" so
windows measured with it on are marked. Logic checked offline (stand-in classes): classification, menu-frame drop, counts from
another thread, window reset.

What Embeddium 0.3.18.1 does (its source, tag `forge-19.2-final`): entity models (`ModelPart`), item models, `putBulkData`,
text, particles and lines go through its vertex sinks. A sink writes directly only when its vertex format equals the builder's;
our compat swaps `QUADS` on an Iris entity builder to our entity writer, so entity models and items are already fast. Under
shaders three things fall back to the per-element path: `putBulkData` (Embeddium's override needs `fastFormat`, which Iris turns
off for widened formats, so it calls `vertex(14 args)` per vertex), `QUADS` into terrain builders (block models), and text:
our compat only swaps `GLYPHS` when the builder is TERRAIN, but text is widened to ENTITY, so our glyph writer is never used and
all world text goes per element (expect `fallback glyphs` > 0 and `Embeddium text` = 0). Possible cheap follow-up, not done:
swap `GLYPHS` on entity builders to the entity writer (it writes the same overlay 0/10 and computes the face normal like the slow
path); needs the self-check style comparison first. Mods that call `vertex(14 args)` themselves (GeckoLib 3, many block entity
renderers) also take the per-element path.

**Batch 2 implementation (2026-12-19, dev, after the counts: user decision to do 16, 17 and 18).** Four commits, each option its
own toggle on the Experimental page (new group "Vertex writing (batch 2, testing)"), off by default, not part of "Enable safe
optimizations"; the old code is unchanged in the fallback branches. The text-rendering fix stays separate (not done).
- `f9fd38ed` **Vertex self-check** (Timing > "Vertex self-check", dev, applies at once). Records each polygon an Iris-extended
  builder finishes on the render thread (per vertex: the `vertex(14 args)` arguments, or the element bytes written before Iris's
  endVertex hook; plus entity/block-entity/item IDs and terrain block/render type/local position), replays it once per frame into
  two zero-filled scratch builders (old path vs the enabled paths) and compares after every vertex (nextElementByte, elementIndex
  and element, BufferBuilder vertex count, Iris polygon counter, extending/injectNormalAndUV1, capacity) and per polygon (every
  byte, so mid-UV, normal and tangent too). The live bytes are compared with the replay that used the live paths (with everything
  off: old vs old, which validates the recorder); only padding bytes are skipped there, because the old path leaves them as stale
  memory and PADDING elements are never bound as attributes (`VertexFormatElement.Usage.PADDING` sets up nothing), so no shader
  reads them. Scratch-vs-scratch comparisons include padding. First mismatch: logged (format, vertex, field, both values), check
  stops. Summary every 10 s. Plumbing: `ExtendedVertexLayout` (TERRAIN/ENTITY/TEXT, validated against the offsets the old code
  hardcodes), per-builder path mask (-1 = Experimental page), one `vertex(14 args)` hook in `MixinBufferBuilder` (also the stats
  classification; the separate stats mixin for it is gone).
- `1ae4d7fa` **Item 16** "Direct extended attributes": Iris's attributes written with direct stores at layout offsets in the
  endVertex hook. **The nextElement() calls stay (same count)**: Embeddium 0.3.18.1 overwrites `nextElement` and keeps a private
  copy of the current element (`fast_advance`), so setting elementIndex/currentElement/nextElementByte directly would desync it.
  Declines unless exact layout format and the expected pending element (e.g. whole vertices on a text builder end on a different
  element: old path).
- `4403b3df` **Item 17** "Whole entity vertex writer": `vertex(14 args)` on an Iris entity builder (exact `IrisVertexFormats.ENTITY`,
  56-byte layout, little-endian, no default colour, `elementIndex == 0`, QUADS/TRIANGLES, capacity) written with `MemoryUtil`
  stores; same bytes as the element calls + Iris's hook, padding untouched as there; polygon finished at the same point; then
  `endVertex()` runs (vanilla + other mods) with Iris's hook skipped. Also declines while `MixinBufferBuilder_SeparateAo` has a
  separate-AO alpha pending (new `SeparateAoState`), so the order of the two `vertex(14 args)` hooks never matters (note: with
  Embeddium, Iris's `MixinBufferBuilder_IntrinsicSeparateAo` overwrites `putBulkData`, so that alpha is normally never pending).
  Cancelling skips other mods' later HEAD hooks on `vertex(14 args)`, as in Emberlens; the self-check would show any effect on bytes.
- `4d37fcbc` **Item 18** "Raw polygon reads": `BufferBuilderPolygonView.setupRaw` (raw loads at base + stride * index + offset) for
  exactly the layout's format with position at 0 and UV0 at 16. Self-check on (render thread): every raw read checked for index,
  attribute offset, address inside the polygon (bounds from the old indexing, not from the raw base) and the buffer, and value
  equal to the ByteBuffer read.
- Counters: "fast paths taken" (16 and its declines, 17 and the separate-AO declines, 18 polygons) in the vertex path stats line.
- Benchmark plan (user, 2026-12-19): Photon village, Create spot, Touhou maids; arms off, 16, 17, 18, 17+18, 16+17+18, as
  alternating pairs from a cool start with self-check and stats off. 17+18 vs 16+17+18 isolates what 16 adds once 17 is on (17
  skips Iris's endVertex hook for whole vertices, leaving 16 only the element-written ones).
- Offline check (sandbox; no Minecraft jars): a 1.19.2 BufferBuilder stand-in with Embeddium's nextElement table, our
  `MixinBufferBuilder` merged into it mechanically, the real Iris classes. Random polygons (terrain, entity, text; whole-vertex
  and element input; quads and triangles; NaN/out-of-range normals and colours; buffer growth; batches without discard; text
  builders given whole vertices; separate AO pending): all 8 option combinations vs the old path, 9898 polygons each, no
  mismatch; planted bugs in 16, 17 and 18 were each reported at the right field. The stand-in is not committed (it re-implements
  Minecraft code from memory); the in-game self-check is the real test.

## Batch 3 (dev 1.1.0b3, from the 2026-12-20 redundant-rendering scan)

| # | Change | Source | Our file(s) | Status |
|---|---|---|---|---|
| 24 | **Cached texture unbind**: after each full-screen pass group (shadowcomp, prepare, deferred, composite in `CompositeRenderer.renderAll`, and `FinalPassRenderer`), switch only to texture units that GlStateManager's existing `TEXTURES` cache (128 units via `MixinGlStateManager`) says hold a texture, instead of all `GL_MAX_TEXTURE_IMAGE_UNITS` (32 on NVIDIA). The cache already skipped the unbind itself on empty units, but every unit switch reached the driver: ~33 `glActiveTexture` per loop, ~165 per frame (~16,500/s at 100 FPS). Unit 0 is still made active afterwards. No new tracking | upstream Iris 1.7 (IMS, merged 2024-04-23; seen in the Emberlens tree) | `gl/IrisRenderSystem.unbindBoundTextureUnits`, `postprocess/CompositeRenderer`, `postprocess/FinalPassRenderer` | implemented `86ec7bd6`, option "Cached texture unbind" (group "Batch 3 (testing)"), off and outside the safe set while being validated; **not compiled yet** |

Item 24 notes:
- Expected gain: a few microseconds of CPU per frame, below run-to-run noise. Validate for correctness, not speed: shaders on,
  off, pack reload and pack switch with the option on, no texture glitches (Photon, Bliss, shaders off).
- Same GL end state as the old loop as long as the cache is truthful; the old loop's unbind was equally blind to bindings made
  outside GlStateManager. One difference: if a mod changes the active unit behind the cache and no unit holds a texture, the old
  loop's real switches resynced the driver to unit 0 and the new path may not. Only matters with such a mod.
- **Before enabling it by default (user, 2026-12-20):** read the real 1.19.2 `GlStateManager._activeTexture` and `_bindTexture` in
  IntelliJ (decompiled sources) and confirm both skip the GL call when the cached value matches. The sandbox only saw a decompiled
  copy of unknown version (12-unit `TEXTURES`, both methods cached; this code is believed unchanged 1.17-1.20). Then move the option
  into the safe set / default on.

Other findings of the scan are kept as ideas for later (user, 2026-12-20), in `IDEAS.md` ("Redundant rendering scan"). Rejected:
shadow chunk-list caching (see Not porting).

## Optional features

| # | Change | Emberlens commit | Notes | Status |
|---|---|---|---|---|
| 20 | **LOD shadow update interval (1-4 frames)**: only the DH LOD shadows redrawn every N frames into a private cache copied into the shadow map each frame; near shadows live (user idea, 2026-11-24). Replaced Emberlens's whole-map skip | idea from `d3a976c4c`, `4215cefa8`, `022f07372`, `027d65610`, `82d486e6e` | TL;DR: few packs use LOD shadows, minimal gains. Design kept in [`doc/LOD_Shadow_Cache_Idea.md`](doc/LOD_Shadow_Cache_Idea.md) | skip (2026-11-24) |
| 21 | Skip clearing custom images that only the shadow pass writes, on frames where it is skipped | part of `70d2cc4a9` | Folded into 20: with the LOD cache the shadow pass still runs every frame, so its clears stay. If ever revived: Emberlens builds the regex with `"\b"` (a backspace in Java), so it never matches; use `"\\b"` | skip (folded into 20, 2026-11-24) |
| 22 | `PassTimers`: GPU time per composite pass via `GL_TIME_ELAPSED` queries, logged every 2000 frames, off by default | `c6528b012` | A debug tool for our own A/B tests | ported `d392ef5` as `PassTiming`: CPU + GPU per pass (timestamp queries), overlay and log; FPS/1% low `6992412` (dev); tested 2026-12-04 |

### Item 20: dropped (2026-11-24)

Not implementing: few packs use LOD shadows (of the tested packs only Bliss, behind its DH shadowmap option and warnings), and the
gains are minimal (the cache's copy cost scales with shadow resolution like the shadow cost itself; at 2048 or 1024 there is little
left to save). The full design, cost model and review notes are kept in [`doc/LOD_Shadow_Cache_Idea.md`](doc/LOD_Shadow_Cache_Idea.md).


## Not porting

| Change | Why |
|---|---|
| Vertex format via Emberbium's `getAttributeBindings()` hook (`685246315`) | Needs Emberbium; no speed gain (runs only at region creation) |
| Depth prepass + auto-tuner (`c6528b012`) | The prepass alpha threshold is a guess (pack threshold scraped by regex + 0.05) and the main pass then writes no depth, so pixels between the two thresholds lose depth; packs that discard for other reasons (dithering) would leave depth with no colour. Its band skip hooks Emberbium |
| Flywheel/Create instancing (`685f2de7a`, `50e018b22`) | Flywheel 1.0 (Create 6) only exists on 1.20.1. On 1.19.2 Oculus Flywheel Compat covers this (built into dev as `compat/flywheel`) |
| `MixinBufferBuilder_SegmentRendering` `@Redirect` on `ensureVertexCapacity` (part of `70d2cc4a9`) | Unclear gain; a redirect conflicts more easily with other mods |
| Shadow chunk-list caching (own idea, 2026-12-20 scan): reuse the shadow pass visibility list instead of the forced rebuild every frame (`ShadowRenderer` calls `needsUpdate()` and `MixinSodiumWorldRenderer` returns NaN for the last camera X) | Rejected (user, 2026-12-20). Correct invalidation needs shadow projection/view changes (the sun moves every frame in normal play), camera movement, chunk load/unload, section rebuilds and visibility changes, render-distance changes and shader reloads; one miss gives missing shadows that are hard to trace. The gain is under ~0.1 ms at render distance 4 (~2,000 sections), and a test world with the daylight cycle off would overstate it |

## Oculus Flywheel Compat integration (before batch 2's vertex work): in progress on dev

Source: [leon-o/iris-flw-compat](https://github.com/leon-o/iris-flw-compat) branch `1.19.2` (MIT, "Copyright (c) 2022 Red Face";
keep the notice and credit it). About 47 Java files / 2,700 lines; built against Oculus 1.6.9, i.e. our base, so its mixins into
Oculus classes (`IrisRenderingPipeline`, `ProgramSet`, `ShadowRenderer`, `ProgramSamplers`, ...) were first meant to become plain
code in our classes; they stayed self-mixins instead (see the status below), so our methods keep their shape.
Agreed plan (user, 2026-11-23), with progress:
1. (Done `f8e6694`.) Port as-is into an optional `compat/flywheel` module, loaded like the DH compat: a mixin plugin applies its mixins only when
   `flywheel` is loaded and the standalone mod `irisflw` is not (conflict guard; log which one is active).
2. (Done `f8e6694`, from Create's Maven instead of a CI download.) Flywheel 0.6 (Create 0.5.1's) as compile-only, fetched by CI like DH; never committed.
3. (Done 2026-12-19: in-world toggles, Run A and the FPS comparison passed; built-in at least as fast as the standalone mod.) Parity test against the standalone mod: Photon near Create (standalone gave 67-81 -> 90-110 FPS), shadows, clean log.
4. (Done `f59118d`, see status below.) Fix the shader-toggle crash in our copy: buffers remember the vertex format they were built in (or Flywheel models are rebuilt
   when shaders switch) instead of choosing the 52-byte reader/writer live from `isShaderPackInUse()`.
5. (Next.) Only then start the vertex-writing ports (16-18), with both sides of the vertex code in one codebase.

Status (2026-12-04): steps 1 and 2 done on dev (`f8e6694`, now version 1.1.0b1), untested in game. Package
`net.coderbot.iris.compat.flywheel` (45 files, upstream class names kept), config `mixins.oculus.compat.flywheel.json` with
`IrisFlwCompatMixinPlugin` (Flywheel present, `irisflw` absent, `-Dspectacles.flywheel=false` not set; logs which case applies).
Its 8 mixins into Oculus classes stay self-mixins rather than plain code, so our classes keep their shape and the standalone
mod keeps working against them. Flywheel comes from maven.tterrag.com as `modCompileOnly` (`flywheel-forge-1.19.2:0.6.10-20`),
not a CI download; 0.6.11 differs only in buffer/fence code we don't touch.
Step 4 done in code (`f59118d`, user chose to fix before the parity test; untested in game). The crash was not a reload-order
problem: our reload already runs in order on the render thread (old pipeline destroyed with its Flywheel programs, new
pipeline assigned, then `allChanged()` because shader on/off flips the extended vertex format, which fires Flywheel's
`ReloadRenderersEvent`: program caches, instance worlds, Create's contraptions; programs recompile on the next frame). Root
cause: `MixinShadeSeparatingVertexConsumer` set the force-BLOCK-format flag while shaders were off and never cleared it, so
Flywheel's reused BufferBuilders kept producing 32-byte data after shaders were switched on, read by the 52-byte reader. Now set
from the current state every time; plus a safety net (`65c035b`: the reader is chosen from the VertexFormat BlockModel was given, BlockModel accepts TERRAIN data with
shaders off, one warning on a mismatch) and a fix for the program cache keeping destroyed pipelines. The timing log writes a
"Timing config:" line (version, shader pack, Flywheel compat built-in/standalone/off/not installed, options on) so results from
separate launches stay attributable (`c113a25`).
2026-12-19: with `c5b047d` (decide the format at `begin()`), ON -> OFF -> ON three times and then Photon -> Bliss in one
launch passed: no warning, no errors, contraptions like a fresh start (`TEST_RESULTS.md`). Run A (fresh launch with shaders
off, then Bliss, then Photon) passed the same way. Run C: about 136 FPS built-in vs 131-133 standalone at the same spot,
per-pass differences within 0.1 ms. Step 3 is done; next is step 5 (batch 2). Pass criteria used = no crash AND contraptions look the same after toggling as after a fresh start (lighting, shadows, geometry,
normal maps/material effects) AND no "a block model was built ..." warning. Toggle runs, each from a fresh launch: start OFF -> ON
(the original crash; most important), start ON -> OFF -> ON, ON -> OFF -> ON repeatedly, ON then Photon -> Bliss. Comparison with the
standalone mod uses separate launches; `-Dspectacles.flywheel=false` is a diagnostic kill switch only, not an A/B arm. A self-repair
reload on a format mismatch is deliberately not implemented (frame spike, repeated reloads, hides the cause); if ever needed, one
deferred reload per pipeline transition with a repeat guard.

Notes (user ideas + source check, 2026-11-23):
- Take only the `irisflw` classes. On their 1.19.2 branch `1.0.3` bundled Flywheel via Loom `include(...)`; commit `28ec825`
  ("Will not include the flywheel in jar", the `1.0.3b` bump) removed it, so the source is compile-only against
  `flywheel-forge 0.6.10-20` (the version CI should fetch). Their main-branch changelog about bundling is `1.1.3` for newer MC.
- (Superseded 2026-12-04: the reload already happens in order, see the status; the crash had a different cause.) Fix the toggle crash with a rebuild, not dual 32/52-byte readers: after the new pipeline is active (creation and destruction),
  trigger Flywheel's backend/instance reload and clear their compiled-program cache (their own TODO in
  `MixinProgramCompiler.invalidate`: "remove cache when shader pack reloaded"). Today Oculus only calls `levelRenderer.allChanged()`
  in `PipelineManager` when the block ID map changed, so a toggle does not reliably reach Flywheel. Verify that Create rebuilds its
  cached contraption models on that reload, not only Flywheel instances. Optional safety net: a buffer remembers its build format and
  is skipped (not read) on a mismatch, so a missed case drops a frame instead of crashing.
- No player-facing toggle (user decision, 2026-11-23): when on, the hooks cost nothing measurable (the standalone mod showed no
  cost with shaders off: 227-258 FPS vs 246 baseline), and turning it off only loses Flywheel instancing under shaders (Photon near
  Create 90-110 -> 67-81 FPS). It is simply on whenever Flywheel is present and `irisflw` is not. For dev testing only: a startup
  kill switch (config-file key or JVM property, e.g. `-Dspectacles.flywheel=false`) that makes the mixin plugin skip the mixins, to
  A/B against the standalone mod or rule it out in a crash; needs a restart, not shown in any GUI. (Their mixins are 17 `@Inject`,
  2 `@Redirect`, 2 `@ModifyVariable`, no `@Overwrite`, so a live flag would also be possible if ever needed; the main switch would
  be `IrisHandlerMixin`, which forces Flywheel's `ShadersModHandler.isShaderPackInUse()` to false.)

## Iris 1.7 / Oculus 1.8.0 features (port only when a pack needs one; lowest priority)

| # | Feature | Notes | Status |
|---|---|---|---|
| 23 | Tessellation shaders (`.tcs`/`.tes`) | Our loader reads only `.vsh`/`.gsh`/`.fsh`/`.csh`, so a pack's tessellation files are ignored (effect missing, or a link error if later stages need their outputs). Port: load and link both stages, draw with `GL_PATCHES` when a program has them, and add the `TESSELLATION_SHADERS` feature flag (as in the 1.8 line's `FeatureFlags`): packs then get `IRIS_FEATURE_TESSELLATION_SHADERS` when they list it as optional, and a clear "missing feature" message when they require it. Do **not** define `IRIS_VERSION` as 1.7: packs could read it as support for other Iris 1.7 features Spectacles doesn't have. Advertise only what is implemented, feature by feature. None of the tested packs (Complementary, Euphoria, Photon, Bliss, Sildur's) need it, likely because packs also target OptiFine. | todo (last) |
