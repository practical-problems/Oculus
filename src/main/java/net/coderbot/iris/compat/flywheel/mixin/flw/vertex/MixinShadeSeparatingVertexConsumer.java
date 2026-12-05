// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw.vertex;

import com.jozufozu.flywheel.core.model.ShadeSeparatingVertexConsumer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.coderbot.iris.vertices.BlockSensitiveBufferBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.coderbot.iris.compat.flywheel.IrisFlw;
import net.coderbot.iris.compat.flywheel.accessors.BufferBuilderAccessor;

// Spectacles: remap = false, every member here is Flywheel's own (the AP found no mapping for "prepare" and failed the build).
@Mixin(value = ShadeSeparatingVertexConsumer.class, remap = false)
public class MixinShadeSeparatingVertexConsumer implements BlockSensitiveBufferBuilder {

    // Mixin this class to implement BlockSensitiveBufferBuilder interface
    // which allows us to pass the block id and render type to the buffer builder.

    @Shadow
    protected VertexConsumer shadedConsumer;

    @Shadow
    protected VertexConsumer unshadedConsumer;

    @Inject(method = "prepare", at = @At("TAIL"))
    public void irisflw$prepare(VertexConsumer shadedConsumer, VertexConsumer unshadedConsumer, CallbackInfo ci) {
        // Spectacles fix (shader-toggle crash): upstream only ever set the flag to true (while shaders were off) and never
        // cleared it. Flywheel reuses these BufferBuilders (thread-local in ModelUtil), so after shaders were switched on
        // in a world they kept building 32-byte BLOCK data, which BlockModel then read with the 52-byte Iris reader
        // (EXCEPTION_ACCESS_VIOLATION in ExtendedBlockWriterUnsafe.writeVertex). Set it from the current state every time.
        boolean forceBlockFormat = !IrisFlw.isUsingExtendedVertexFormat();
        if (shadedConsumer instanceof BufferBuilderAccessor bufferBuilderAccessor) {
            bufferBuilderAccessor.irisflw$setForceBlockFormat(forceBlockFormat);
        }
        if (unshadedConsumer instanceof BufferBuilderAccessor bufferBuilderAccessor) {
            bufferBuilderAccessor.irisflw$setForceBlockFormat(forceBlockFormat);
        }
    }

    @Override
    public void beginBlock(short blockId, short renderType, int blockX, int blockY, int blockZ) {
        if (shadedConsumer instanceof BlockSensitiveBufferBuilder sensitiveBufferBuilder) {
            sensitiveBufferBuilder.beginBlock(blockId, renderType, blockX, blockY, blockZ);
        }
        if (unshadedConsumer instanceof BlockSensitiveBufferBuilder sensitiveBufferBuilder) {
            sensitiveBufferBuilder.beginBlock(blockId, renderType, blockX, blockY, blockZ);
        }
    }

    @Override
    public void endBlock() {
        if (shadedConsumer instanceof BlockSensitiveBufferBuilder sensitiveBufferBuilder) {
            sensitiveBufferBuilder.endBlock();
        }
        if (unshadedConsumer instanceof BlockSensitiveBufferBuilder sensitiveBufferBuilder) {
            sensitiveBufferBuilder.endBlock();
        }
    }
}
