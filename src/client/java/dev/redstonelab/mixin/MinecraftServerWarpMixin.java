package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.MinecraftServer;

import dev.redstonelab.Warp;

/**
 * No autosave while warping. Vanilla saves every 6000 server ticks; at 3000x that is a full world save every two
 * seconds. Saving resumes as soon as the run is back at 1x, paused or stopped.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerWarpMixin {
	@Inject(method = "autoSave", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$noAutosave(CallbackInfo ci) {
		if (Warp.active()) ci.cancel();
	}
}
