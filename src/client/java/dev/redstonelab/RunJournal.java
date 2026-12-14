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
		// Redstone that was about to fire when the run stopped must not fire in the next run.
		if (box != null) {
			lvl.getBlockTicks().clearArea(box);
			lvl.getFluidTicks().clearArea(box);
		}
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
