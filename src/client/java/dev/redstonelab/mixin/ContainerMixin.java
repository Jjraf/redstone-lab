package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

import dev.redstonelab.FreeCam;

/**
 * While free cam is on in singleplayer, containers you opened from the camera stay open even though your body is far away.
 * Only affects the singleplayer host; optional (require = 0).
 */
@Mixin(Container.class)
public interface ContainerMixin {
	@Inject(method = "stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private static void redstonelab$stayOpenInFreeCam(BlockEntity blockEntity, Player player, float distance, CallbackInfoReturnable<Boolean> cir) {
		if (FreeCam.isActive() && !blockEntity.isRemoved() && blockEntity.getLevel() != null && blockEntity.getLevel().getBlockEntity(blockEntity.getBlockPos()) == blockEntity) {
			cir.setReturnValue(true);
		}
	}
}
