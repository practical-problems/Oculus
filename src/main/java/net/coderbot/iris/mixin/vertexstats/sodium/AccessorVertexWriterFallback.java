package net.coderbot.iris.mixin.vertexstats.sodium;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Developer counter support (Vertex path stats): the consumer an Embeddium fallback writer feeds. */
@Mixin(targets = "me.jellysquid.mods.sodium.client.model.vertex.fallback.VertexWriterFallback", remap = false)
public interface AccessorVertexWriterFallback {
	@Accessor(value = "consumer", remap = false)
	VertexConsumer iris$consumer();
}
