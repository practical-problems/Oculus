package net.coderbot.iris.mixin.vertexstats;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultedVertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.coderbot.iris.vertices.VertexPathSource;
import net.coderbot.iris.vertices.VertexPathStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Developer counter, applied only while "Vertex path stats" is on (see VertexPathStatsMixinPlugin): classifies each
 * BufferBuilder.vertex(14 args) call (the entry point of a whole-vertex fast path, batch 2 item 17). Reads state only.
 */
@Mixin(BufferBuilder.class)
public abstract class MixinBufferBuilder_VertexPathStats extends DefaultedVertexConsumer {
	@Shadow
	private ByteBuffer buffer;

	@Shadow
	private int nextElementByte;

	@Shadow
	private int elementIndex;

	@Shadow
	private VertexFormat format;

	@Shadow
	private VertexFormat.Mode mode;

	@Inject(method = "vertex(FFFFFFFFFIIFFF)V", at = @At("HEAD"))
	private void iris$countVertexCall(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v,
									  int overlay, int light, float normalX, float normalY, float normalZ, CallbackInfo ci) {
		VertexPathStats.vertexCall(((VertexPathSource) (Object) this).iris$vertexPathKind(), this.format, this.mode,
			this.defaultColorSet, this.elementIndex, this.nextElementByte, this.buffer.capacity());
	}
}
