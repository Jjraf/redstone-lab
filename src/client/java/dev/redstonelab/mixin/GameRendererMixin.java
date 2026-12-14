package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;

import dev.redstonelab.FreeCam;

/**
 * The only mixin in Redstone Lab: skip drawing the first-person hand while in free cam.
 * It only cancels at the start of the method and is optional (require = 0),
 * so if another mod changes this method the game still starts and only the hand stays visible.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	/**
	 * Move the free cam at the very start of the frame, before Minecraft reads the camera position, so the terrain
	 * and the lab's overlays use the same position (otherwise overlays slide off their blocks while flying).
	 */
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void redstonelab$moveFreeCamFirst(CallbackInfo ci) {
		FreeCam.onFrameEarly();
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$hideHandInFreeCam(CallbackInfo ci) {
		if (FreeCam.isActive() && dev.redstonelab.LabConfig.HIDE_HAND.get()) ci.cancel();
	}
}
