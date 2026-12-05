package net.coderbot.iris.compat.dh.mixin;

import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import net.coderbot.iris.compat.dh.DHCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.GlDhMetaRenderer_forge", remap = false)
public class MixinDHRenderPassState {
	// DH 3.4.0: runRenderPassSetup takes the API's DhApiRenderParam (3.3.3 passed core.render.RenderParams, which is gone).
	@Inject(method = "runRenderPassSetup", at = @At("HEAD"))
	private void oculus$selectDhFramebuffer(DhApiRenderParam params, CallbackInfo ci) {
		DHCompat.setRenderPass(params.renderPass);
	}
}
