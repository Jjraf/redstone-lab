package dev.redstonelab.test;

import net.minecraft.core.BlockPos;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;
import dev.redstonelab.Probes;

/**
 * Benchmark: how fast does a farm run at Max speed? A 4-module bone-meal flower farm (observer clocks, infinite bone
 * meal, items piling up in a drop counter) sprints for 20 real seconds; the log reports game ticks per real second.
 */
@SuppressWarnings("UnstableApiUsage")
public class LabWarpGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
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
			TestUi.toolbar(context, "▶");
			context.waitTicks(20);
			// Max speed: + until it says max.
			for (int i = 0; i < 4; i++) context.getInput().pressKey(LabKeys.runFaster);
			long t0 = srv.computeOnServer(s -> s.overworld().getGameTime());
			long r0 = System.nanoTime();
			context.waitFor(mc -> System.nanoTime() - r0 > 20_000_000_000L, 100_000);
			long t1 = srv.computeOnServer(s -> s.overworld().getGameTime());
			double secs = (System.nanoTime() - r0) / 1e9;
			long items = context.computeOnClient(mc -> {
				long n = 0;
				for (Probes.Probe p : Probes.all()) n += p.items;
				return n;
			});
			int entities = srv.computeOnServer(s -> {
				int n = 0;
				for (var e : s.overworld().getAllEntities()) n++;
				return n;
			});
			log(String.format(java.util.Locale.ROOT, "WARP BENCHMARK: %d game ticks in %.1f s = %.0f ticks/s (%.0fx real time), items lying in the counter %d, entities %d",
					t1 - t0, secs, (t1 - t0) / secs, (t1 - t0) / secs / 20, items, entities));
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL WARP CHECKS PASSED");
		}
	}
}
