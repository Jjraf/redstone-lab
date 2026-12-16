package dev.redstonelab.test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;

/** Infinite sources feeding real item transport during Run: hoppers pull from them, and an infinite hopper pushes. */
@SuppressWarnings("UnstableApiUsage")
public class LabTransportGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static int count(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> {
			if (!(s.overworld().getBlockEntity(p) instanceof Container c)) return -1;
			int n = 0;
			for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
			return n;
		});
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
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ();

			// A: infinite chest on top, two hoppers under it (down then sideways), into a chest.
			BlockPos srcChest = new BlockPos(x, y + 2, z);
			BlockPos hop1 = new BlockPos(x, y + 1, z);
			BlockPos hop2 = new BlockPos(x, y, z);
			BlockPos dstChest = new BlockPos(x + 1, y, z);
			srv.runCommand("setblock " + srcChest.getX() + " " + srcChest.getY() + " " + srcChest.getZ() + " minecraft:chest");
			srv.runCommand("setblock " + hop1.getX() + " " + hop1.getY() + " " + hop1.getZ() + " minecraft:hopper[facing=down]");
			srv.runCommand("setblock " + hop2.getX() + " " + hop2.getY() + " " + hop2.getZ() + " minecraft:hopper[facing=east]");
			srv.runCommand("setblock " + dstChest.getX() + " " + dstChest.getY() + " " + dstChest.getZ() + " minecraft:chest");
			srv.runCommand("item replace block " + srcChest.getX() + " " + srcChest.getY() + " " + srcChest.getZ() + " container.0 with minecraft:redstone 1");

			// B: an infinite hopper pushing into a chest.
			BlockPos srcHopper = new BlockPos(x, y + 1, z + 4);
			BlockPos dst2 = new BlockPos(x, y, z + 4);
			srv.runCommand("setblock " + srcHopper.getX() + " " + srcHopper.getY() + " " + srcHopper.getZ() + " minecraft:hopper[facing=down]");
			srv.runCommand("setblock " + dst2.getX() + " " + dst2.getY() + " " + dst2.getZ() + " minecraft:chest");
			srv.runCommand("item replace block " + srcHopper.getX() + " " + srcHopper.getY() + " " + srcHopper.getZ() + " container.0 with minecraft:bone_meal 1");
			context.waitTicks(5);

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				InfiniteSources.set(srcChest, Items.REDSTONE);
				InfiniteSources.set(srcHopper, Items.BONE_MEAL);
				Editor.corner1 = new BlockPos(x - 2, y - 1, z - 2);
				Editor.corner2 = new BlockPos(x + 3, y + 3, z + 6);
			});
			context.waitTicks(3);
			log("before run: source chest " + count(sp, srcChest) + ", source hopper " + count(sp, srcHopper) + ", dest " + count(sp, dstChest) + ", dest2 " + count(sp, dst2));
			TestUi.toolbar(context, "▶");
			context.waitTicks(200);
			int got = count(sp, dstChest), got2 = count(sp, dst2);
			log("after 200 ticks of Run: source chest " + count(sp, srcChest) + ", hop1 " + count(sp, hop1) + ", hop2 " + count(sp, hop2)
					+ ", dest " + got + ", source hopper " + count(sp, srcHopper) + ", dest2 " + got2
					+ ", sources " + context.computeOnClient(mc -> InfiniteSources.all().toString()));
			check(got >= 15, "hoppers pull from an infinite chest and carry it along (about 25 in 200 ticks)");
			check(got2 >= 15, "an infinite hopper keeps pushing into the chest below");
			check(count(sp, srcChest) >= 64, "the infinite chest stays full");
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL TRANSPORT CHECKS PASSED");
		}
	}
}
