package net.coderbot.iris.mixin.vertexstats.sodium;

import net.coderbot.iris.vertices.VertexPathStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Developer counter (Vertex path stats): Embeddium's glyph sink fell back to per-element calls, e.g. text into a
 * builder Iris widened to its entity format. Counted only when the target is an Iris-extended BufferBuilder.
 */
@Mixin(targets = "me.jellysquid.mods.sodium.client.model.vertex.formats.glyph.writer.GlyphVertexWriterFallback", remap = false)
public abstract class MixinGlyphVertexWriterFallback_VertexPathStats {
	@Inject(method = "writeGlyph(FFFIFFI)V", at = @At("HEAD"), remap = false, require = 0)
	private void iris$countFallbackGlyph(float x, float y, float z, int color, float u, float v, int light, CallbackInfo ci) {
		VertexPathStats.fallbackVertex(((AccessorVertexWriterFallback) this).iris$consumer(), VertexPathStats.FALLBACK_GLYPH);
	}
}
