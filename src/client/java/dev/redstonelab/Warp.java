package dev.redstonelab;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Warp: running a farm far faster than real time, to see hours or days of AFK in minutes.
 *
 * While a run is going faster than 1x, the lab cuts work the farm doesn't need:
 * no autosaves (vanilla saves the whole world every 6000 ticks, which at 3000x is every 2 seconds),
 * only chunks around the run area are simulated, drop counters delete what they have counted,
 * and the screen is drawn at a low frame rate so the CPU goes to the simulation.
 *
 * "Warp to" runs flat out to a target (1 hour, 8 hours, 24 hours, 3 days of AFK time), then pauses on its own.
 */
public final class Warp {
	private Warp() {
	}

	/** A Minecraft hour of AFK = 72,000 ticks (20 per second). */
	public static final long HOUR = 72_000;

	// Chunk bounds the simulation is limited to while warping (server thread reads them).
	private static volatile int minChunkX = Integer.MIN_VALUE, maxChunkX = Integer.MAX_VALUE, minChunkZ = Integer.MIN_VALUE, maxChunkZ = Integer.MAX_VALUE;
	private static volatile boolean limiting;
	private static volatile boolean active;

	// Speed measurement (client thread).
	private static long sampleGameTime = -1, sampleNanos;
	private static double ticksPerSecond;

	// Warp to a target.
	private static long targetTicks, startGameTime, startNanos;
	private static boolean toTarget;

	// Frame rate while warping.
	private static int savedFps = -1;

	/** Tests: measure without the speedups. */
	public static volatile boolean speedupsOffForTest;

	/** True while the run goes faster than real time: the speedups apply. */
	public static boolean active() {
		return active;
	}

	/** Server thread: is this chunk outside the part of the world being simulated? */
	public static boolean skipChunk(int chunkX, int chunkZ) {
		return limiting && (chunkX < minChunkX || chunkX > maxChunkX || chunkZ < minChunkZ || chunkZ > maxChunkZ);
	}

	public static boolean skipBlock(int x, int z) {
		return skipChunk(x >> 4, z >> 4);
	}

	public static boolean toTarget() {
		return toTarget;
	}

	public static double ticksPerSecond() {
		return ticksPerSecond;
	}

	/** "max · 3,120×" style label of the real speed reached. */
	public static String realSpeed() {
		if (ticksPerSecond <= 0) return "";
		return String.format(Locale.ROOT, "%,.0f×", ticksPerSecond / 20.0);
	}

	/** 0..1 progress of a warp to a target. */
	public static double progress() {
		if (!toTarget || targetTicks <= 0) return 0;
		return Math.min(1, (double) (gameTime() - startGameTime) / targetTicks);
	}

	public static String targetLabel() {
		return label(targetTicks);
	}

	public static String label(long ticks) {
		long minutes = ticks / 1200;
		if (minutes < 60) return minutes + " min";
		long hours = minutes / 60;
		if (hours < 48) return hours + " h";
		return (hours / 24) + " days";
	}

	/** Real time left, from the speed reached so far. */
	public static String timeLeft() {
		if (!toTarget || ticksPerSecond <= 0) return "";
		long left = Math.max(0, targetTicks - (gameTime() - startGameTime));
		long secs = Math.round(left / ticksPerSecond);
		return secs >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60)
				: String.format(Locale.ROOT, "%d:%02d", secs / 60, secs % 60);
	}

	private static long gameTime() {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) return 0;
		ServerLevel level = server.getLevel(RunMode.dimension());
		return level == null ? 0 : level.getGameTime();
	}

	/** Starts (or restarts) a run that goes flat out until {@code ticks} of game time have passed, then pauses. */
	public static void warpTo(long ticks) {
		if (!RunMode.isRunning()) RunMode.toggle();
		if (!RunMode.isRunning()) return;
		if (RunMode.isPaused()) RunMode.togglePause();
		targetTicks = ticks;
		startGameTime = gameTime();
		startNanos = System.nanoTime();
		toTarget = true;
		RunMode.sprintFor(ticks);
		LabHud.toast("Warping " + label(ticks) + " of AFK time…");
	}

	public static void cancelTarget() {
		toTarget = false;
	}

	/** Client tick: keep the limits, the speed reading and the frame rate up to date, and finish a warp to a target. */
	public static void clientTick(Minecraft mc) {
		boolean on = RunMode.isRunning() && !RunMode.isPaused() && RunMode.isFast() && !speedupsOffForTest;
		active = on;
		if (on && LabConfig.WARP_ONLY_AREA.get() && RunMode.areaMin() != null && RunMode.areaMax() != null) {
			int margin = 16;
			minChunkX = (RunMode.areaMin().getX() - margin) >> 4;
			maxChunkX = (RunMode.areaMax().getX() + margin) >> 4;
			minChunkZ = (RunMode.areaMin().getZ() - margin) >> 4;
			maxChunkZ = (RunMode.areaMax().getZ() + margin) >> 4;
			limiting = true;
		} else {
			limiting = false;
		}

		// Real speed, measured over about half a second.
		long now = System.nanoTime();
		long gt = RunMode.isRunning() ? gameTime() : -1;
		if (gt < 0 || RunMode.isPaused()) {
			ticksPerSecond = 0;
			sampleGameTime = -1;
		} else if (sampleGameTime < 0) {
			sampleGameTime = gt;
			sampleNanos = now;
		} else if (now - sampleNanos > 500_000_000L) {
			double measured = (gt - sampleGameTime) / ((now - sampleNanos) / 1e9);
			ticksPerSecond = ticksPerSecond <= 0 ? measured : ticksPerSecond * 0.5 + measured * 0.5;
			sampleGameTime = gt;
			sampleNanos = now;
		}

		// A low frame rate while warping gives the simulation the CPU.
		boolean lowFps = on && LabConfig.WARP_LOW_FPS.get();
		if (lowFps && savedFps < 0) {
			savedFps = mc.options.framerateLimit().get();
			mc.options.framerateLimit().set(15);
		} else if (!lowFps && savedFps >= 0) {
			mc.options.framerateLimit().set(savedFps);
			savedFps = -1;
		}

		// Warp to a target: when the game time is reached, pause and report.
		if (toTarget) {
			if (!RunMode.isRunning()) {
				toTarget = false;
			} else if (gt - startGameTime >= targetTicks) {
				toTarget = false;
				if (!RunMode.isPaused()) RunMode.togglePause();
				double secs = (now - startNanos) / 1e9;
				LabHud.toast(String.format(Locale.ROOT, "Warp done: %s of AFK time in %d:%02d (%,.0f× real time) · see Run stats",
						label(targetTicks), (long) secs / 60, (long) secs % 60, targetTicks / Math.max(0.001, secs) / 20));
			}
		}
	}
}
