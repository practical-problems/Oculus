// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw.vertex;

import com.jozufozu.flywheel.core.model.BlockModel;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.coderbot.iris.compat.flywheel.vertex.block.ExtendedBlockVertex;
import net.coderbot.iris.vertices.IrisVertexFormats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = BlockModel.class)
public class MixinBlockModel {
    @Redirect(method = "<init>*", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder$DrawState;format()Lcom/mojang/blaze3d/vertex/VertexFormat;"))
    private VertexFormat irisFlw$ReturnIrisFormat(BufferBuilder.DrawState drawState) {
        // If we are using extended vertex format and the drawState format is TERRAIN, we must return the BLOCK format to avoid BlockModel throwing an exception.
        // Spectacles: also with shaders off, and the real format is handed to ExtendedBlockVertex, which creates the
        // reader for it a few instructions later in this constructor (data built with shaders on may reach BlockModel
        // after they were switched off, and the other way round). Other formats are not recorded: BlockModel throws.
        VertexFormat format = drawState.format();
        if (format == IrisVertexFormats.TERRAIN || format == DefaultVertexFormat.BLOCK) {
            ExtendedBlockVertex.setModelFormat(format);
        }
        if (format == IrisVertexFormats.TERRAIN) {
            return DefaultVertexFormat.BLOCK;
        }
        return format;
    }
}
