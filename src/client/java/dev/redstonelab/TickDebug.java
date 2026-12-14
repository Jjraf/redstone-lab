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

	private static BlockState[] before;
	private static BlockPos min, max;
	private static int waitTicks;
	private static volatile Set<BlockPos> changed = Collections.emptySet();

	public static Set<BlockPos> changed() {
		return changed;
	}

	public static void clear() {
		changed = Collections.emptySet();
		before = null;
		waitTicks = 0;
	}

	/** Called right before a step: remember every block in the area. */
	public static void beforeStep() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !RunMode.isRunning() || !LabConfig.STEP_OUTLINE.get()) return;
		min = RunMode.areaMin();
		max = RunMode.areaMax();
		long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
		if (volume > 2_000_000) return;
		BlockState[] arr = new BlockState[(int) volume];
		int i = 0;
		for (int y = min.getY(); y <= max.getY(); y++)
			for (int z = min.getZ(); z <= max.getZ(); z++)
				for (int x = min.getX(); x <= max.getX(); x++)
					arr[i++] = mc.level.getBlockState(new BlockPos(x, y, z));
		before = arr;
		waitTicks = 3; // give the server's step and the block updates time to reach the client
	}

	/** Client tick: once the step has arrived, compare and keep the changed blocks. */
	public static void clientTick() {
		if (before == null || waitTicks <= 0) return;
		if (--waitTicks > 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			before = null;
			return;
		}
		Set<BlockPos> out = new HashSet<>();
		int i = 0;
		for (int y = min.getY(); y <= max.getY(); y++)
			for (int z = min.getZ(); z <= max.getZ(); z++)
				for (int x = min.getX(); x <= max.getX(); x++) {
					BlockPos p = new BlockPos(x, y, z);
					if (mc.level.getBlockState(p) != before[i++]) out.add(p);
				}
		before = null;
		changed = out;
		LabHud.toast(out.isEmpty() ? "Step: nothing changed" : "Step: " + out.size() + (out.size() == 1 ? " block changed" : " blocks changed"));
	}
}
