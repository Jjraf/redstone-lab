package dev.redstonelab.test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.LabKeys;
import dev.redstonelab.Probes;
import dev.redstonelab.RunMode;

/** Milestone 4: probes measure a hopper line (2.5 items per second = 9000 per hour) and spot a backed-up hopper. */
@SuppressWarnings("UnstableApiUsage")
public class LabProbeGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static String at(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}

	private static Probes.Probe probe(BlockPos pos) {
		for (Probes.Probe p : Probes.all()) if (p.pos.equals(pos)) return p;
		throw new AssertionError("no probe at " + pos);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ();

			// Line 1: chest of cobblestone -> hopper -> empty chest.
			BlockPos source = new BlockPos(x, y + 1, z), hopper = new BlockPos(x, y, z), dest = new BlockPos(x + 1, y, z);
			// Line 2: chest of dirt -> hopper -> chest that is already full.
			BlockPos source2 = new BlockPos(x, y + 1, z + 3), hopper2 = new BlockPos(x, y, z + 3), full = new BlockPos(x + 1, y, z + 3);

			var srv = sp.getServer();
			srv.runCommand("setblock " + at(source) + " minecraft:chest");
			srv.runCommand("setblock " + at(dest) + " minecraft:chest");
			srv.runCommand("setblock " + at(hopper) + " minecraft:hopper[facing=east]");
			srv.runCommand("item replace block " + at(source) + " container.0 with minecraft:cobblestone 64");
			srv.runCommand("setblock " + at(source2) + " minecraft:chest");
			srv.runCommand("setblock " + at(full) + " minecraft:chest");
			srv.runCommand("setblock " + at(hopper2) + " minecraft:hopper[facing=east]");
			srv.runCommand("item replace block " + at(source2) + " container.0 with minecraft:dirt 64");
			for (int i = 0; i < 27; i++) srv.runCommand("item replace block " + at(full) + " container." + i + " with minecraft:stone 64");

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				Probes.add(dest, "Chest");
				Probes.add(source, "Chest");
				Probes.add(hopper2, "Hopper");
				Editor.corner1 = new BlockPos(x - 1, y - 1, z - 1);
				Editor.corner2 = new BlockPos(x + 2, y + 2, z + 4);
			});
			check(context.computeOnClient(mc -> Probes.all().size() == 3), "three probes placed");

			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(3);
			log("running " + context.computeOnClient(mc -> RunMode.isRunning()) + ", frozen " + srv.computeOnServer(s -> s.tickRateManager().isFrozen())
					+ ", tick rate " + srv.computeOnServer(s -> s.tickRateManager().tickrate()) + ", probes " + context.computeOnClient(mc -> Probes.all().size()));
			long gt0 = srv.computeOnServer(s -> s.overworld().getGameTime());
			long seen0 = Probes.serverTicksSeen;
			context.waitTicks(200);
			log("game time " + gt0 + " -> " + srv.computeOnServer(s -> s.overworld().getGameTime()) + ", server ticks seen by probes " + seen0 + " -> " + Probes.serverTicksSeen
					+ ", running " + context.computeOnClient(mc -> RunMode.isRunning()) + ", frozen " + srv.computeOnServer(s -> s.tickRateManager().isFrozen()));

			Probes.Probe d = context.computeOnClient(mc -> probe(dest));
			Probes.Probe s = context.computeOnClient(mc -> probe(source));
			Probes.Probe h2 = context.computeOnClient(mc -> probe(hopper2));
			long in = d.in.getOrDefault(Items.COBBLESTONE, 0L);
			long out = s.out.getOrDefault(Items.COBBLESTONE, 0L);
			double inRate = Probes.perHour(in, d.ticks);
			log("after " + d.ticks + " ticks: chest got " + in + " cobblestone (" + Math.round(inRate) + "/h), source lost " + out + ", backed-up hopper full " + Math.round(h2.backedUpFraction() * 100) + "% of the time");
			for (String line : context.computeOnClient(mc -> Probes.describe(d))) log("  stats: " + line);
			check(d.ticks >= 190, "probes sample every game tick");
			check(in >= 20 && in <= 30, "receiving chest counts about 25 items in 10 seconds");
			check(inRate > 7000 && inRate < 11000, "rate comes out near the hopper speed of 9000 per hour");
			check(Math.abs(out - in) <= 2, "the source chest's out count matches what arrived");
			check(h2.backedUpFraction() > 0.8, "the hopper feeding a full chest shows as backed up");
			check(d.backedUpFraction() == 0.0, "the receiving chest is not backed up");
			context.takeScreenshot("rl-07-run-stats");

			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);
			long after = context.computeOnClient(mc -> probe(dest).in.getOrDefault(Items.COBBLESTONE, 0L));
			check(!context.computeOnClient(mc -> RunMode.isRunning()) && after == in && context.computeOnClient(mc -> RunMode.hasStats()),
					"after the run stops and reverts, the stats stay as the last run's");
			context.runOnClient(mc -> mc.player.connection.sendCommand("lab stats"));
			context.waitTicks(2);
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(2);
			log("ALL PROBE CHECKS PASSED");
		}
	}
}
