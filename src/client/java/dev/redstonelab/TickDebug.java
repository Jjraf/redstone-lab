package dev.redstonelab;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tick stepping: when you step a paused run, every block in the lab area that changed during that step
 * gets a yellow outline until the next step (or until the run continues).
 */
public final class TickDebug {
	private TickDebug() {
	}

	// Server thread only.
	private static BlockState[] before;
	private static BlockPos min, max;
	private static long targetTime = -1;
	private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;

	private static volatile Set<BlockPos> changed = Collections.emptySet();

	public static Set<BlockPos> changed() {
		return changed;
	}

	public static void clear() {
		changed = Collections.emptySet();
		targetTime = -1;
	}

	/**
	 * Server thread, right before the step: remember every block in the area. The comparison happens on the server
	 * as soon as the stepped ticks have run, so nothing slips past while the client catches up.
	 */
	public static void beforeStep(net.minecraft.server.MinecraftServer server, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
			BlockPos areaMin, BlockPos areaMax, int ticks) {
		if (!LabConfig.STEP_OUTLINE.get()) return;
		net.minecraft.server.level.ServerLevel level = server.getLevel(dim);
		if (level == null) return;
		long volume = (long) (areaMax.getX() - areaMin.getX() + 1) * (areaMax.getY() - areaMin.getY() + 1) * (areaMax.getZ() - areaMin.getZ() + 1);
		if (volume > 2_000_000) return;
		BlockState[] arr = new BlockState[(int) volume];
		int i = 0;
		for (int y = areaMin.getY(); y <= areaMax.getY(); y++)
			for (int z = areaMin.getZ(); z <= areaMax.getZ(); z++)
				for (int x = areaMin.getX(); x <= areaMax.getX(); x++)
					arr[i++] = level.getBlockState(new BlockPos(x, y, z));
		before = arr;
		min = areaMin;
		max = areaMax;
		dimension = dim;
		targetTime = level.getGameTime() + ticks;
	}

	/** End of every server tick: once the stepped ticks have run, compare and publish the changed blocks. */
	public static void serverTick(net.minecraft.server.MinecraftServer server) {
		if (targetTime < 0 || before == null) return;
		net.minecraft.server.level.ServerLevel level = server.getLevel(dimension);
		if (level == null) {
			targetTime = -1;
			return;
		}
		if (level.getGameTime() < targetTime) return;
		Set<BlockPos> out = new HashSet<>();
		int i = 0;
		for (int y = min.getY(); y <= max.getY(); y++)
			for (int z = min.getZ(); z <= max.getZ(); z++)
				for (int x = min.getX(); x <= max.getX(); x++) {
					BlockPos p = new BlockPos(x, y, z);
					if (level.getBlockState(p) != before[i++]) out.add(p);
				}
		before = null;
		targetTime = -1;
		Minecraft.getInstance().execute(() -> {
			changed = out;
			LabHud.toast(out.isEmpty() ? "Step: nothing changed" : "Step: " + out.size() + (out.size() == 1 ? " block changed" : " blocks changed"));
		});
	}

	/** Kept for the client tick hook; the work now happens on the server. */
	public static void clientTick() {
	}
}
