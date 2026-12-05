// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw;


import com.jozufozu.flywheel.backend.instancing.InstancedRenderDispatcher;
import com.jozufozu.flywheel.event.RenderLayerEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.coderbot.iris.compat.flywheel.flywheel.RenderLayerEventStateManager;

@Mixin(value = InstancedRenderDispatcher.class,remap = false)
public class MixinInstancedRenderDispatcher {
    @Inject(method = "renderLayer",at=@At("HEAD"),cancellable = true)
    private static void irisflw$renderLayer(RenderLayerEvent event, CallbackInfo ci){
        if(RenderLayerEventStateManager.isSkip())
            ci.cancel();
    }
}
