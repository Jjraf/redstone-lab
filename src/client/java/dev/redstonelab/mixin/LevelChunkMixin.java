package dev.redstonelab.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import dev.redstonelab.RunJournal;

/** During a run, notes each block's original state the first time it changes, so stopping can put it back. */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
	@Inject(method = "setBlockState", at = @At("HEAD"), require = 0)
	private void redstonelab$journal(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
		if (!RunJournal.isRecording()) return;
		LevelChunk self = (LevelChunk) (Object) this;
		if (self.getLevel() instanceof ServerLevel level) {
			RunJournal.beforeBlockChange(level, pos, self.getBlockState(pos));
		}
	}
}
