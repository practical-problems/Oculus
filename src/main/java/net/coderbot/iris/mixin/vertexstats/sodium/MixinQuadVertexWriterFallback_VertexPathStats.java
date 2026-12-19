package net.coderbot.iris.mixin.vertexstats.sodium;

import net.coderbot.iris.vertices.VertexPathStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Developer counter (Vertex path stats): Embeddium's quad sink fell back to per-element calls, e.g. block quads into a
 * builder Iris widened to its terrain format. Counted only when the target is an Iris-extended BufferBuilder.
 */
@Mixin(targets = "me.jellysquid.mods.sodium.client.model.vertex.formats.quad.writer.QuadVertexWriterFallback", remap = false)
public abstract class MixinQuadVertexWriterFallback_VertexPathStats {
	@Inject(method = "writeQuad(FFFIFFIII)V", at = @At("HEAD"), remap = false, require = 0)
	private void iris$countFallbackQuad(float x, float y, float z, int color, float u, float v, int light, int overlay, int normal, CallbackInfo ci) {
		VertexPathStats.fallbackVertex(((AccessorVertexWriterFallback) this).iris$consumer(), VertexPathStats.FALLBACK_QUAD);
	}
}
