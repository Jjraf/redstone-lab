package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

import dev.redstonelab.Warp;

/** While warping, hoppers, furnaces and other ticking blocks away from the farm wait. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
	private void redstonelab$skip(CallbackInfo ci) {
		if (!Warp.active()) return;
		BlockPos pos = ((TickingBlockEntity) this).getPos();
		if (Warp.skipBlock(pos.getX(), pos.getZ())) ci.cancel();
	}
}
