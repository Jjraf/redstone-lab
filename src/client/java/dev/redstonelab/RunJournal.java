package dev.redstonelab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The run's "time save": while a run goes, the first time any block changes anywhere in the world its original state
 * is written down; every container's contents are saved when the run starts; every entity the run spawns is noted.
 * Stopping puts all of it back, so whatever you flicked, filled or produced during the run is undone.
 * Everything here runs on the singleplayer server thread.
 */
public final class RunJournal {
	private RunJournal() {
	}

	private static volatile boolean recording;
	private static ServerLevel level;
	private static final Map<BlockPos, BlockState> blocks = new HashMap<>();
	private static final List<SavedBlockEntity> blockEntities = new ArrayList<>();
	private static final Set<UUID> spawned = new HashSet<>();
	// Scheduled block and fluid ticks at the start (a clock waiting to fire), so the next run starts the same way.
	private static net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block> savedBlockTicks;
	private static net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.material.Fluid> savedFluidTicks;
	private static BoundingBox tickBox;

	private record SavedBlockEntity(BlockPos pos, BlockState state, CompoundTag data) {
	}

	public static boolean isRecording() {
		return recording;
	}

	/** Start of a run: save every block entity (chests, hoppers, dispensers...) in the loaded area. */
	public static void start(ServerLevel lvl, BlockPos center, int chunkRadius) {
		blocks.clear();
		blockEntities.clear();
		spawned.clear();
		level = lvl;
		ChunkPos c = ChunkPos.containing(center);
		for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
			for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
				LevelChunk chunk = lvl.getChunkSource().getChunkNow(c.x() + dx, c.z() + dz);
				if (chunk == null) continue;
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					blockEntities.add(new SavedBlockEntity(be.getBlockPos().immutable(), be.getBlockState(), be.saveWithFullMetadata(lvl.registryAccess())));
				}
			}
		}
		ChunkPos lo = new ChunkPos(c.x() - chunkRadius, c.z() - chunkRadius), hi = new ChunkPos(c.x() + chunkRadius, c.z() + chunkRadius);
		tickBox = new BoundingBox(lo.getMinBlockX(), lvl.getMinY(), lo.getMinBlockZ(), hi.getMaxBlockX(), lvl.getMaxY(), hi.getMaxBlockZ());
		savedBlockTicks = new net.minecraft.world.ticks.LevelTicks<>(pos -> true);
		savedFluidTicks = new net.minecraft.world.ticks.LevelTicks<>(pos -> true);
		for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
			for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
				ChunkPos cp = new ChunkPos(c.x() + dx, c.z() + dz);
				savedBlockTicks.addContainer(cp, new net.minecraft.world.ticks.LevelChunkTicks<>());
				savedFluidTicks.addContainer(cp, new net.minecraft.world.ticks.LevelChunkTicks<>());
			}
		}
		savedBlockTicks.copyAreaFrom(lvl.getBlockTicks(), tickBox, net.minecraft.core.Vec3i.ZERO);
		savedFluidTicks.copyAreaFrom(lvl.getFluidTicks(), tickBox, net.minecraft.core.Vec3i.ZERO);
		recording = true;
	}

	/** From the chunk hook: a block is about to change. Only the first change per position is kept. */
	public static void beforeBlockChange(ServerLevel lvl, BlockPos pos, BlockState before) {
		if (!recording || lvl != level) return;
		blocks.putIfAbsent(pos.immutable(), before);
	}

	public static void onEntitySpawned(Entity entity, ServerLevel lvl) {
		if (!recording || lvl != level) return;
		spawned.add(entity.getUUID());
	}

	public static int changedBlocks() {
		return blocks.size();
	}

	/** End of a run: put everything back. */
	public static void revert() {
		recording = false;
		ServerLevel lvl = level;
		if (lvl == null) return;

		for (UUID id : spawned) {
			Entity e = lvl.getEntity(id);
			if (e != null && e.isAlive()) e.discard();
		}

		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
		BoundingBox box = null;
		for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
			lvl.setBlock(e.getKey(), e.getValue(), flags);
			box = box == null ? new BoundingBox(e.getKey()) : box.encapsulate(e.getKey());
		}
		for (SavedBlockEntity s : blockEntities) {
			if (lvl.getBlockState(s.pos()) != s.state()) lvl.setBlock(s.pos(), s.state(), flags);
			BlockEntity be = lvl.getBlockEntity(s.pos());
			if (be != null) {
				be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, lvl.registryAccess(), s.data()));
				be.setChanged();
				lvl.sendBlockUpdated(s.pos(), s.state(), s.state(), Block.UPDATE_CLIENTS);
			}
			box = box == null ? new BoundingBox(s.pos()) : box.encapsulate(s.pos());
		}
		// Scheduled ticks go back to how they were at the start: what was about to fire when the run stopped is
		// dropped, and a clock that was waiting to fire at the start waits again.
		if (tickBox != null) {
			lvl.getBlockTicks().clearArea(tickBox);
			lvl.getFluidTicks().clearArea(tickBox);
			lvl.getBlockTicks().copyAreaFrom(savedBlockTicks, tickBox, net.minecraft.core.Vec3i.ZERO);
			lvl.getFluidTicks().copyAreaFrom(savedFluidTicks, tickBox, net.minecraft.core.Vec3i.ZERO);
		} else if (box != null) {
			lvl.getBlockTicks().clearArea(box);
			lvl.getFluidTicks().clearArea(box);
		}
		savedBlockTicks = null;
		savedFluidTicks = null;
		tickBox = null;
		blocks.clear();
		blockEntities.clear();
		spawned.clear();
		level = null;
	}

	public static void reset() {
		recording = false;
		blocks.clear();
		blockEntities.clear();
		spawned.clear();
		level = null;
	}
}
