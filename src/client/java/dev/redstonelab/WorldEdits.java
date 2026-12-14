package dev.redstonelab;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * All block changes go through here. They run on the singleplayer world's server thread,
 * with updates to clients but without neighbour updates: like Edit mode, nothing falls, flows or fires
 * because you placed something. Every operation is one undo step.
 */
public final class WorldEdits {
	private WorldEdits() {
	}

	private record Change(BlockPos pos, BlockState before, BlockState after, int flags,
			net.minecraft.nbt.CompoundTag beforeData, net.minecraft.nbt.CompoundTag afterData, BiomeZones.Edit biome) {
		Change(BlockPos pos, BlockState before, BlockState after, int flags) {
			this(pos, before, after, flags, null, null, null);
		}

		Change(BlockPos pos, BlockState before, BlockState after, int flags, net.minecraft.nbt.CompoundTag beforeData, net.minecraft.nbt.CompoundTag afterData) {
			this(pos, before, after, flags, beforeData, afterData, null);
		}
	}

	/** Server thread: a biome paint becomes one undo step. */
	static void pushBiome(BiomeZones.Edit edit) {
		List<Change> step = List.of(new Change(null, null, null, 0, null, null, edit));
		Minecraft.getInstance().execute(() -> {
			undo.push(step);
			while (undo.size() > MAX_UNDO) undo.removeLast();
			redo.clear();
		});
	}

	/** Blocks and block entity contents in a box, taken on the server thread before a hand action. */
	public static final class Snapshot {
		final BlockPos min, max;
		final Map<BlockPos, BlockState> states = new java.util.HashMap<>();
		final Map<BlockPos, net.minecraft.nbt.CompoundTag> data = new java.util.HashMap<>();

		Snapshot(BlockPos min, BlockPos max) {
			this.min = min;
			this.max = max;
		}
	}

	/** Server thread: remember everything within {@code r} blocks of {@code center}. */
	public static Snapshot snapshot(ServerLevel level, BlockPos center, int r) {
		Snapshot s = new Snapshot(center.offset(-r, -r, -r), center.offset(r, r, r));
		for (BlockPos p : BlockPos.betweenClosed(s.min, s.max)) {
			BlockPos q = p.immutable();
			s.states.put(q, level.getBlockState(q));
			BlockEntity be = level.getBlockEntity(q);
			if (be != null) s.data.put(q, be.saveWithoutMetadata(level.registryAccess()));
		}
		return s;
	}

	/**
	 * Server thread: compares the box with the snapshot and records what changed as one undo step (blocks placed or
	 * broken by hand, including the second half of doors and beds and the contents of a broken chest).
	 * Returns the changed positions.
	 */
	public static List<BlockPos> recordSince(ServerLevel level, Snapshot before, String label) {
		List<Change> changes = new ArrayList<>();
		for (Map.Entry<BlockPos, BlockState> e : before.states.entrySet()) {
			BlockState now = level.getBlockState(e.getKey());
			if (now == e.getValue()) continue;
			BlockEntity be = level.getBlockEntity(e.getKey());
			changes.add(new Change(e.getKey(), e.getValue(), now, Block.UPDATE_ALL, before.data.get(e.getKey()),
					be == null ? null : be.saveWithoutMetadata(level.registryAccess())));
		}
		List<BlockPos> out = new ArrayList<>();
		for (Change c : changes) out.add(c.pos());
		if (!changes.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				undo.push(changes);
				while (undo.size() > MAX_UNDO) undo.removeLast();
				redo.clear();
				if (label != null) LabHud.toast(label);
			});
		}
		return out;
	}

	private static final int MAX_UNDO = 100;
	private static final int FLAGS = Block.UPDATE_CLIENTS;

	private static final Deque<List<Change>> undo = new ArrayDeque<>();
	private static final Deque<List<Change>> redo = new ArrayDeque<>();

	public static boolean available() {
		return Minecraft.getInstance().getSingleplayerServer() != null && Minecraft.getInstance().level != null;
	}

	/** Applies the given target states as one undo step. */
	public static void apply(Map<BlockPos, BlockState> targets, String label) {
		apply(targets, label, false);
	}

	/**
	 * Like a player placing by hand when {@code likeHand} is set: neighbours are told (dust connects, observers see it,
	 * fences join). Pastes, fills and clears set blocks as they are, like Litematica and WorldEdit.
	 */
	public static void apply(Map<BlockPos, BlockState> targets, String label, boolean likeHand) {
		apply(targets, label, likeHand, Map.of());
	}

	/** With extras from a clipboard: block entity contents, clocks that were running, infinite sources. */
	public static void apply(Map<BlockPos, BlockState> targets, String label, boolean likeHand, Map<BlockPos, Clipboard.Entry> extras) {
		int flags = likeHand ? Block.UPDATE_ALL : FLAGS;
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.level == null || targets.isEmpty()) {
			if (server == null) LabHud.toast("Redstone Lab edits only work in singleplayer");
			return;
		}
		var dimension = mc.level.dimension();
		Map<BlockPos, BlockState> copy = new LinkedHashMap<>(targets);
		server.execute(() -> {
			ServerLevel level = server.getLevel(dimension);
			if (level == null) return;
			List<Change> changes = new ArrayList<>(copy.size());
			for (Map.Entry<BlockPos, BlockState> e : copy.entrySet()) {
				BlockState before = level.getBlockState(e.getKey());
				BlockState after = likeHand ? Block.updateFromNeighbourShapes(e.getValue(), level, e.getKey()) : e.getValue();
				if (before == after) continue;
				level.setBlock(e.getKey(), after, flags);
				changes.add(new Change(e.getKey().immutable(), before, after, flags));
			}
			for (Map.Entry<BlockPos, Clipboard.Entry> x : extras.entrySet()) {
				BlockPos pos = x.getKey();
				Clipboard.Entry c = x.getValue();
				if (c.data() != null) {
					BlockEntity be = level.getBlockEntity(pos);
					if (be != null) {
						be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), c.data()));
						be.setChanged();
						level.sendBlockUpdated(pos, after(level, pos), after(level, pos), Block.UPDATE_CLIENTS);
					}
				}
				if (c.armed()) level.scheduleTick(pos, c.state().getBlock(), 2);
				if (c.source() != null) InfiniteSources.set(pos, c.source());
			}
			if (!changes.isEmpty()) {
				mc.execute(() -> {
					undo.push(changes);
					while (undo.size() > MAX_UNDO) undo.removeLast();
					redo.clear();
					LabHud.toast(label + " (" + changes.size() + (changes.size() == 1 ? " block)" : " blocks)"));
				});
			}
		});
	}

	private static BlockState after(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos);
	}

	public static void undo() {
		move(undo, redo, true);
	}

	public static void redo() {
		move(redo, undo, false);
	}

	private static void move(Deque<List<Change>> from, Deque<List<Change>> to, boolean useBefore) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.level == null) return;
		if (from.isEmpty()) {
			LabHud.toast(useBefore ? "Nothing to undo" : "Nothing to redo");
			return;
		}
		List<Change> step = from.pop();
		to.push(step);
		var dimension = mc.level.dimension();
		server.execute(() -> {
			ServerLevel level = server.getLevel(dimension);
			if (level == null) return;
			for (Change c : step) {
				if (c.biome() != null) {
					c.biome().run(level, useBefore);
					continue;
				}
				level.setBlock(c.pos(), useBefore ? c.before() : c.after(), c.flags());
				net.minecraft.nbt.CompoundTag data = useBefore ? c.beforeData() : c.afterData();
				BlockEntity be = data == null ? null : level.getBlockEntity(c.pos());
				if (be != null) {
					be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), data));
					be.setChanged();
					BlockState st = level.getBlockState(c.pos());
					level.sendBlockUpdated(c.pos(), st, st, Block.UPDATE_CLIENTS);
				}
			}
		});
		boolean biome = !step.isEmpty() && step.get(0).biome() != null;
		LabHud.toast((useBefore ? "Undo" : "Redo") + (biome ? " biome paint" : " (" + step.size() + " blocks)"));
	}

	public static void reset() {
		undo.clear();
		redo.clear();
	}
}
