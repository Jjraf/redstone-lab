package dev.redstonelab;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * Edit and Run.
 * Edit: while free cam is on and nothing runs, the world's time is frozen (vanilla tick freeze).
 * Run: snapshot the lab area (blocks, block entities such as chest contents, and entities), then let time run,
 * with pause, single steps and faster speeds. Leaving Run puts the snapshot back, except blocks marked "keep".
 */
public final class RunMode {
	private RunMode() {
	}

	/** Lab area when no selection exists: this far around the camera (or player) sideways and up/down. */
	public static int radius = 32;
	/** Extra blocks around a selection, so water and items that spill out are still reverted. */
	private static final int SELECTION_MARGIN = 4;

	public static final float[] SPEEDS = {20f, 200f, 2000f};
	public static final String[] SPEED_LABELS = {"1×", "10×", "100×"};

	private static volatile boolean running;
	private static volatile boolean paused;
	private static volatile net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = net.minecraft.world.level.Level.OVERWORLD;
	private static boolean hasStats;
	private static int speedIndex;
	private static boolean sprinting;
	private static @Nullable StructureTemplate snapshot;
	private static BlockPos areaMin = BlockPos.ZERO;
	private static BlockPos areaMax = BlockPos.ZERO;
	private static long startGameTime;
	private static final Map<BlockPos, Boolean> keep = new LinkedHashMap<>();

	public static boolean isRunning() {
		return running;
	}

	public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension() {
		return dimension;
	}

	/** True once a run has happened, so the last run's stats can still be shown. */
	public static boolean hasStats() {
		return hasStats;
	}

	public static boolean isPaused() {
		return paused;
	}

	public static String speedLabel() {
		return sprinting ? "max" : SPEED_LABELS[speedIndex];
	}

	public static BlockPos areaMin() {
		return areaMin;
	}

	public static BlockPos areaMax() {
		return areaMax;
	}

	public static java.util.Set<BlockPos> kept() {
		return keep.keySet();
	}

	public static long elapsedTicks() {
		Minecraft mc = Minecraft.getInstance();
		return running && mc.level != null ? mc.level.getGameTime() - startGameTime : 0;
	}

	private static @Nullable MinecraftServer server() {
		return Minecraft.getInstance().getSingleplayerServer();
	}

	private static void onServer(java.util.function.Consumer<MinecraftServer> action) {
		MinecraftServer server = server();
		if (server != null) server.execute(() -> action.accept(server));
	}

	/** Keeps vanilla's freeze in line with the lab: frozen in Edit (free cam on, not running), otherwise left alone. */
	public static void syncFreeze() {
		boolean wantFrozen = LabConfig.FREEZE_IN_EDIT.get() && FreeCam.isActive() && !running || running && paused;
		onServer(server -> {
			ServerTickRateManager t = server.tickRateManager();
			if (t.isFrozen() != wantFrozen) t.setFrozen(wantFrozen);
		});
	}

	public static void toggle() {
		if (running) stop();
		else start();
	}

	public static void start() {
		Minecraft mc = Minecraft.getInstance();
		if (server() == null || mc.level == null || mc.player == null) {
			LabHud.toast("Run mode only works in singleplayer");
			return;
		}
		Editor.pasting = false;

		if (Editor.hasSelection()) {
			areaMin = Editor.selMin().offset(-SELECTION_MARGIN, -SELECTION_MARGIN, -SELECTION_MARGIN);
			areaMax = Editor.selMax().offset(SELECTION_MARGIN, SELECTION_MARGIN, SELECTION_MARGIN);
		} else {
			BlockPos c = FreeCam.isActive() ? BlockPos.containing(FreeCam.eyePos()) : mc.player.blockPosition();
			int radius = LabConfig.RUN_RADIUS.getInt();
			areaMin = c.offset(-radius, -radius, -radius);
			areaMax = c.offset(radius, radius, radius);
		}
		int minY = mc.level.getMinY();
		int maxY = mc.level.getMaxY();
		areaMin = new BlockPos(areaMin.getX(), Math.max(minY, areaMin.getY()), areaMin.getZ());
		areaMax = new BlockPos(areaMax.getX(), Math.min(maxY, areaMax.getY()), areaMax.getZ());

		keep.clear();
		dimension = mc.level.dimension();
		Probes.resetCounts();
		hasStats = true;
		running = true;
		paused = false;
		speedIndex = 0;
		sprinting = false;
		startGameTime = mc.level.getGameTime();

		var dimension = mc.level.dimension();
		BlockPos min = areaMin;
		BlockPos journalCenter = FreeCam.isActive() ? BlockPos.containing(FreeCam.eyePos()) : mc.player.blockPosition();
		Vec3i size = new Vec3i(areaMax.getX() - areaMin.getX() + 1, areaMax.getY() - areaMin.getY() + 1, areaMax.getZ() - areaMin.getZ() + 1);
		onServer(server -> {
			ServerLevel level = server.getLevel(dimension);
			if (level == null) return;
			StructureTemplate t = new StructureTemplate();
			t.fillFromWorld(level, min, size, true, List.of());
			snapshot = t;
			// The time save: every block changed anywhere, every container's contents, every entity spawned.
			int chunkRadius = Math.max(2, server.getPlayerList().getViewDistance());
			RunJournal.start(level, journalCenter, chunkRadius);
			InfiniteSources.resetCounts(level);
			ServerTickRateManager rate = server.tickRateManager();
			rate.setTickRate(SPEEDS[0]);
			rate.setFrozen(false);
		});
		LabHud.toast("Run: snapshot taken (" + size.getX() + " × " + size.getY() + " × " + size.getZ() + "). U again to stop and revert.");
	}

	public static void stop() {
		if (!running) return;
		TickDebug.clear();
		Minecraft mc = Minecraft.getInstance();
		running = false;
		paused = false;
		sprinting = false;
		if (mc.level == null) return;
		var dimension = mc.level.dimension();
		BlockPos min = areaMin, max = areaMax;
		List<BlockPos> keepList = List.copyOf(keep.keySet());
		keep.clear();
		boolean refreeze = FreeCam.isActive() && LabConfig.FREEZE_IN_EDIT.get();
		if (!LabConfig.REVERT_ON_STOP.get()) {
			onServer(server -> {
				ServerTickRateManager rate = server.tickRateManager();
				if (rate.isSprinting()) rate.stopSprinting();
				rate.setTickRate(SPEEDS[0]);
				rate.setFrozen(refreeze);
				snapshot = null;
				RunJournal.reset();
			});
			LabHud.toast("Run stopped: changes kept (Settings → Run & tools)");
			return;
		}
		onServer(server -> revertOnServer(server, dimension, min, max, keepList, refreeze));
		LabHud.toast("Reverted to the snapshot" + (keepList.isEmpty() ? "" : " (kept " + keepList.size() + " marked blocks)"));
	}

	/** Puts the snapshot back. Runs on the server thread. */
	private static void revertOnServer(MinecraftServer server, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
			BlockPos min, BlockPos max, List<BlockPos> keepList, boolean refreeze) {
		ServerTickRateManager rate = server.tickRateManager();
		if (rate.isSprinting()) rate.stopSprinting();
		rate.setTickRate(SPEEDS[0]);
		rate.setFrozen(true);

		ServerLevel level = server.getLevel(dimension);
		StructureTemplate t = snapshot;
		snapshot = null;
		if (level != null && t != null) {
			Map<BlockPos, BlockState> kept = new LinkedHashMap<>();
			for (BlockPos p : keepList) kept.put(p, level.getBlockState(p));

			AABB box = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
			InfiniteSources.keepLastRun();
			for (Entity e : level.getEntities((Entity) null, box, e -> !(e instanceof Player))) e.discard();

			t.placeInWorld(level, min, min, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
			RunJournal.revert();
			InfiniteSources.resetCounts(level);
			for (Map.Entry<BlockPos, BlockState> k : kept.entrySet()) level.setBlock(k.getKey(), k.getValue(), Block.UPDATE_CLIENTS);
		}
		rate.setFrozen(refreeze);
	}

	/** The world is closing while a run is going: revert right away so the run's changes are never saved. */
	public static void onServerStopping(MinecraftServer server) {
		if (!running || snapshot == null) return;
		if (!LabConfig.REVERT_ON_STOP.get()) {
			running = false;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		var dimension = mc.level != null ? mc.level.dimension() : net.minecraft.world.level.Level.OVERWORLD;
		running = false;
		revertOnServer(server, dimension, areaMin, areaMax, List.copyOf(keep.keySet()), false);
		keep.clear();
	}

	public static void togglePause() {
		if (!running) return;
		paused = !paused;
		if (paused) Warp.cancelTarget();
		if (!paused) TickDebug.clear();
		onServer(server -> {
			ServerTickRateManager rate = server.tickRateManager();
			if (paused && rate.isSprinting()) rate.stopSprinting();
			rate.setFrozen(paused);
		});
		sprinting = false;
		LabHud.toast(paused ? "Paused (period: step one tick)" : "Running");
	}

	public static void step(int ticks) {
		if (!running) return;
		if (!paused) togglePause();
		BlockPos a = areaMin(), b = areaMax();
		var dim = dimension();
		boolean outline = running && a != null && b != null && dim != null;
		onServer(server -> {
			if (outline) TickDebug.beforeStep(server, dim, a, b, ticks);
			server.tickRateManager().stepGameIfPaused(ticks);
		});
	}

	public static void faster() {
		if (!running) return;
		if (sprinting) return;
		if (speedIndex < SPEEDS.length - 1) {
			speedIndex++;
			float tps = SPEEDS[speedIndex];
			onServer(server -> server.tickRateManager().setTickRate(tps));
		} else {
			sprinting = true;
			// Practically endless: max stays max until you slow down (vanilla's sprint stops after the ticks given).
			onServer(server -> server.tickRateManager().requestGameToSprint(Integer.MAX_VALUE / 2));
		}
		LabHud.toast("Speed " + speedLabel());
	}

	/** True above 1x: the warp speedups apply. */
	public static boolean isFast() {
		return sprinting || speedIndex > 0;
	}

	/** Warp to a target: sprint exactly this many ticks. */
	static void sprintFor(long ticks) {
		sprinting = true;
		int t = (int) Math.min(Integer.MAX_VALUE / 2, ticks);
		onServer(server -> server.tickRateManager().requestGameToSprint(t));
	}

	public static void slower() {
		if (!running) return;
		Warp.cancelTarget();
		if (sprinting) {
			sprinting = false;
			onServer(server -> server.tickRateManager().stopSprinting());
		} else if (speedIndex > 0) {
			speedIndex--;
			float tps = SPEEDS[speedIndex];
			onServer(server -> server.tickRateManager().setTickRate(tps));
		}
		LabHud.toast("Speed " + speedLabel());
	}

	/** Y in Run: the block under the cursor keeps the state it has when Run ends. */
	public static void toggleKeep() {
		if (!running) return;
		BlockPos p = Editor.hitBlock;
		if (p == null) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr) p = bhr.getBlockPos();
		}
		if (p == null) return;
		if (keep.remove(p) == null) {
			markKeep(p);
			LabHud.toast("This block keeps its new state after Run");
		} else {
			LabHud.toast("Unmarked");
		}
	}

	public static void markKeep(BlockPos p) {
		keep.put(p.immutable(), true);
	}

	public static void reset() {
		running = false;
		paused = false;
		sprinting = false;
		snapshot = null;
		hasStats = false;
		keep.clear();
		RunJournal.reset();
	}
}
