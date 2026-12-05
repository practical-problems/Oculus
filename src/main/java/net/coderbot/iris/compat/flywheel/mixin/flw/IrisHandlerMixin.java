// Ported from Oculus Flywheel Compat (leon-o/iris-flw-compat, branch 1.19.2 at 28ec825), MIT License,
// Copyright (c) 2022 Red Face. Full notice: LICENSE-iris-flw-compat.txt. Changes for Spectacles are marked.
package net.coderbot.iris.compat.flywheel.mixin.flw;

import com.jozufozu.flywheel.backend.ShadersModHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShadersModHandler.class)
public class IrisHandlerMixin {
    @Inject(at = @At("HEAD"), method = "isShaderPackInUse()Z", cancellable = true,remap = false)
    private static void isShaderPackInUse(CallbackInfoReturnable<Boolean> cir){
        cir.setReturnValue(false);
    }}
