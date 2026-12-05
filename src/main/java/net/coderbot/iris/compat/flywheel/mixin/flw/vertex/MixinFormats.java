// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw.vertex;

import com.jozufozu.flywheel.core.Formats;
import com.jozufozu.flywheel.core.vertex.BlockVertex;
import com.jozufozu.flywheel.core.vertex.PosTexNormalVertex;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import net.coderbot.iris.compat.flywheel.vertex.block.ExtendedBlockVertex;
import net.coderbot.iris.compat.flywheel.vertex.postexnormal.ExtendedPosTexNormalVertex;

/**
 * Mixin to replace the default vertex formats with the extended formats.
 */
@Mixin(Formats.class)
public class MixinFormats {

    @SuppressWarnings("ShadowTarget")
    @Final
    @Shadow(remap = false)
    public static BlockVertex BLOCK = new ExtendedBlockVertex();

    @SuppressWarnings("ShadowTarget")
    @Final
    @Shadow(remap = false)
    public static final PosTexNormalVertex POS_TEX_NORMAL = new ExtendedPosTexNormalVertex();
}
