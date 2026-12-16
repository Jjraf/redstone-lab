package dev.redstonelab.test;

import net.minecraft.core.BlockPos;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;
import dev.redstonelab.Probes;
import dev.redstonelab.Warp;

/**
 * Benchmark: how fast does a farm run at Max speed? A 4-module bone-meal flower farm (observer clocks, infinite bone
 * meal, items piling up in a drop counter) sprints for 20 real seconds; the log reports game ticks per real second.
 */
@SuppressWarnings("UnstableApiUsage")
public class LabWarpGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	/** Runs at Max for 20 real seconds and reports the speed. */
	private static double sprint(ClientGameTestContext context, TestSingleplayerContext sp, boolean speedupsOff, String label) {
		var srv = sp.getServer();
		Warp.speedupsOffForTest = speedupsOff;
		TestUi.toolbar(context, "▶");
		context.waitTicks(20);
		for (int i = 0; i < 4; i++) context.getInput().pressKey(LabKeys.runFaster);
		context.waitTicks(2);
		long t0 = srv.computeOnServer(s -> s.overworld().getGameTime());
		long r0 = System.nanoTime();
		context.waitFor(mc -> System.nanoTime() - r0 > 20_000_000_000L, 100_000);
		long t1 = srv.computeOnServer(s -> s.overworld().getGameTime());
		double secs = (System.nanoTime() - r0) / 1e9;
		int entities = srv.computeOnServer(s -> {
			int n = 0;
			for (var e : s.overworld().getAllEntities()) n++;
			return n;
		});
		double tps = (t1 - t0) / secs;
		log(String.format(java.util.Locale.ROOT, "WARP BENCHMARK %s: %d game ticks in %.1f s = %.0f ticks/s (%.0fx real time), entities %d, shown %s",
				label, t1 - t0, secs, tps, tps / 20, entities, context.computeOnClient(mc -> Warp.realSpeed())));
		context.takeScreenshot("warp-bench-" + (speedupsOff ? "off" : "on"));
		TestUi.toolbar(context, "■");
		context.waitTicks(10);
		Warp.speedupsOffForTest = false;
		return tps;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		TestUi.init();
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			srv.runCommand("gamemode creative @a");
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ() + 4;
			// Four modules: observer clock -> dispenser of bone meal -> pink petals.
			for (int m = 0; m < 4; m++) {
				int mx = x + m * 2;
				srv.runCommand("setblock " + mx + " " + y + " " + (z + 1) + " minecraft:pink_petals");
				srv.runCommand("setblock " + mx + " " + y + " " + z + " minecraft:dispenser[facing=south]");
				srv.runCommand("item replace block " + mx + " " + y + " " + z + " container.0 with minecraft:bone_meal 1");
				srv.runCommand("setblock " + mx + " " + y + " " + (z - 1) + " minecraft:observer[facing=north]");
				srv.runCommand("setblock " + mx + " " + y + " " + (z - 2) + " minecraft:observer[facing=south]");
			}
			context.waitTicks(5);
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				for (int m = 0; m < 4; m++) InfiniteSources.set(new BlockPos(x + m * 2, y, z), net.minecraft.world.item.Items.BONE_MEAL);
				Editor.corner1 = new BlockPos(x - 1, y, z);
				Editor.corner2 = new BlockPos(x + 7, y + 1, z + 2);
			});
			TestUi.toolbar(context, "Probe");
			TestUi.toolbar(context, "Drop counter");
			context.runOnClient(mc -> {
				Editor.corner1 = new BlockPos(x - 2, y - 1, z - 3);
				Editor.corner2 = new BlockPos(x + 8, y + 2, z + 3);
			});
			// Kick the clocks: an observer only starts when something changes in front of it.
			for (int m = 0; m < 4; m++) srv.runCommand("setblock " + (x + m * 2) + " " + y + " " + (z - 2) + " minecraft:observer[facing=south,powered=true]");
			double before = sprint(context, sp, true, "without speedups");
			double after = sprint(context, sp, false, "with speedups");
			log(String.format(java.util.Locale.ROOT, "WARP SPEEDUP: %.1fx faster", after / Math.max(1, before)));

			// Warp to a target: 1 h of AFK time, then it pauses on its own.
			TestUi.toolbar(context, "▶");
			context.waitTicks(5);
			long g0 = srv.computeOnServer(s -> s.overworld().getGameTime());
			long r0 = System.nanoTime();
			context.runOnClient(mc -> dev.redstonelab.Warp.warpTo(dev.redstonelab.Warp.HOUR));
			context.waitFor(mc -> dev.redstonelab.RunMode.isPaused() && !dev.redstonelab.Warp.toTarget(), 20 * 60 * 10);
			long g1 = srv.computeOnServer(s -> s.overworld().getGameTime());
			double secs = (System.nanoTime() - r0) / 1e9;
			log(String.format(java.util.Locale.ROOT, "WARP TO 1 h: %d ticks in %.1f s real (%.0fx), paused by itself", g1 - g0, secs, (g1 - g0) / secs / 20));
			check(g1 - g0 >= Warp.HOUR && g1 - g0 < Warp.HOUR + 2000, "Warp to 1 h runs one hour of game time and pauses");
			long petals = context.computeOnClient(mc -> {
				long n = 0;
				for (Probes.Probe p : Probes.all()) n += p.in.getOrDefault(net.minecraft.world.item.Items.PINK_PETALS, 0L);
				return n;
			});
			log("petals counted in the warped hour: " + petals);
			context.takeScreenshot("warp-01-done");
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL WARP CHECKS PASSED");
		}
	}
}
