package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;

import dev.redstonelab.FreeCam;

/**
 * In free cam the lab handles the mouse (placing, breaking, pick block, holding a button to repeat), so vanilla's own
 * click handling stands aside. Only cancels at the start of each method; outside free cam nothing changes.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$use(CallbackInfo ci) {
		if (FreeCam.isActive()) {
			dev.redstonelab.LabInput.vanillaClicksBlocked++;
			ci.cancel();
		}
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$attack(CallbackInfoReturnable<Boolean> cir) {
		if (FreeCam.isActive()) cir.setReturnValue(false);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$continueAttack(boolean down, CallbackInfo ci) {
		if (FreeCam.isActive()) ci.cancel();
	}

	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$pick(CallbackInfo ci) {
		if (FreeCam.isActive()) ci.cancel();
	}
}
