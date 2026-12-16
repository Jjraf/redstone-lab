package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;

import dev.redstonelab.Warp;

/** While warping, chunks and entities away from the farm wait, so all the speed goes to the farm. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelWarpMixin {
	@Inject(method = "tickChunk", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$skipChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
		if (Warp.skipChunk(chunk.getPos().x(), chunk.getPos().z())) ci.cancel();
	}

	@Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$skipEntity(Entity entity, CallbackInfo ci) {
		if (!(entity instanceof Player) && Warp.skipBlock(entity.getBlockX(), entity.getBlockZ())) ci.cancel();
	}
}
