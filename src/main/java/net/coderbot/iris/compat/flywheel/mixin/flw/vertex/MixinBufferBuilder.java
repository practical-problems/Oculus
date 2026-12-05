// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw.vertex;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.coderbot.iris.compat.flywheel.IrisFlw;
import net.coderbot.iris.compat.flywheel.accessors.BufferBuilderAccessor;

@Mixin(value = BufferBuilder.class, priority = 1010)
public class MixinBufferBuilder implements BufferBuilderAccessor {

    @SuppressWarnings("unused")
    @Unique
    private boolean irisFlw$forceBlockFormat;

    // This field is from Iris's mixin.
    private boolean extending;

    @Override
    public void irisflw$setForceBlockFormat(boolean isFlyWheel) {
        this.irisFlw$forceBlockFormat = isFlyWheel;
    }

    @ModifyVariable(method = "begin", at = @At("HEAD"), argsOnly = true)
    private VertexFormat irisflw$begin(VertexFormat format) {
        // If forceBlockFormat is true, we set the format to BLOCK.
        // Notice that we only handle the format when shader pack is in use.
        // Spectacles fix: the flag now only marks Flywheel's model builders (set in ShadeSeparatingVertexConsumer.prepare),
        // and whether to force BLOCK is decided here, from the state at begin() time. Flywheel's ModelUtil calls begin()
        // BEFORE prepare(), so a decision made in prepare() applied to the next model: the first model built after shaders
        // were switched on was still built in the 32-byte format (caught by the reader safety net, 2026-12-04 test).
        // Forcing BLOCK is only meant for "shaders on but the extended format not used", which today never happens
        // (isUsingExtendedVertexFormat() == isShaderPackInUse()), so Iris's own decision in this same begin() call stands.
        if (irisFlw$forceBlockFormat && IrisFlw.isShaderPackInUse() && !IrisFlw.isUsingExtendedVertexFormat())
        {
            extending = false;
            return DefaultVertexFormat.BLOCK;
        }

        // If we are using extended vertex format, we should leave the format as it is.
        // Since the Iris's mixin will handle the format.
        return format;
    }
}
