package dev.redstonelab.test;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.level.block.HopperBlock;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import dev.redstonelab.Editor;
import dev.redstonelab.RunMode;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;

/** Infinite sources feeding real item transport during Run: hoppers pull from them, and an infinite hopper pushes. */
@SuppressWarnings("UnstableApiUsage")
public class LabTransportGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static ClientGameTestContext ctx;

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) {
			// The screenshot's name says which check failed (readable without the logs).
			if (ctx != null) ctx.takeScreenshot("FAIL-" + what.replaceAll("[^A-Za-z0-9]+", "-"));
			throw new AssertionError(what);
		}
	}

	private static int count(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> {
			if (!(s.overworld().getBlockEntity(p) instanceof Container c)) return -1;
			int n = 0;
			for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
			return n;
		});
	}

	private static volatile net.minecraft.client.gui.screens.Screen lastScreen;

	/** Clicks a slot of the open container screen with the mouse, like a player. */
	private static void clickSlot(ClientGameTestContext context, java.util.function.Predicate<net.minecraft.world.inventory.Slot> which) {
		double[] at = context.computeOnClient(mc -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) mc.gui.screen();
			int left = 0, top = 0;
			try {
				var lf = AbstractContainerScreen.class.getDeclaredField("leftPos");
				var tf = AbstractContainerScreen.class.getDeclaredField("topPos");
				lf.setAccessible(true);
				tf.setAccessible(true);
				left = lf.getInt(screen);
				top = tf.getInt(screen);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
			for (net.minecraft.world.inventory.Slot slot : screen.getMenu().slots) {
				if (which.test(slot)) {
					double scale = mc.getWindow().getGuiScale();
					return new double[]{(left + slot.x + 8) * scale, (top + slot.y + 8) * scale};
				}
			}
			return null;
		});
		check(at != null, "found the slot to click");
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
	}

	/** Clicks the limit box next to the Infinite source button and types into it, like a player. */
	private static void typeLimit(ClientGameTestContext context, String text) {
		context.waitTicks(3);
		int[] b = context.computeOnClient(mc -> {
			for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
				if (w instanceof net.minecraft.client.gui.components.EditBox) return new int[]{w.getX() + 10, w.getY() + 10};
			}
			return null;
		});
		check(b != null, "the container screen has a limit box next to the button");
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(b[0] * scale, b[1] * scale);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
		context.getInput().typeChars(text);
		context.waitTicks(2);
	}

	/** Clicks the Infinite source button on the open container screen, like a player. */
	private static void clickInfinite(ClientGameTestContext context) {
		context.waitTicks(5);
		int[] b = context.computeOnClient(mc -> {
			for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
				if (w.getMessage().getString().startsWith("Infinite source")) return new int[]{w.getX() + 5, w.getY() + 5};
			}
			return null;
		});
		check(b != null, "the container screen shows the Infinite source button");
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(b[0] * scale, b[1] * scale);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		log("button now: " + context.computeOnClient(mc -> {
			for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
				String m = w.getMessage().getString();
				if (m.startsWith("Infinite") || m.startsWith("Needs") || m.startsWith("Put")) return m;
			}
			return "?";
		}));
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> lastScreen = screen);
		TestUi.init();
		dev.redstonelab.test.Screens.fullHd(context);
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
			context.waitTicks(3);

			// C: the way a player does it, in player mode: open the chest by right click, put 1 item in, click the
			// button, close, press Run (U). A double chest, hoppers under both halves.
			int cx = x + 8, cz = z + 8;
			BlockPos left = new BlockPos(cx, y + 1, cz), right = new BlockPos(cx + 1, y + 1, cz);
			srv.runCommand("setblock " + cx + " " + (y + 1) + " " + cz + " minecraft:chest[facing=south,type=right]");
			srv.runCommand("setblock " + (cx + 1) + " " + (y + 1) + " " + cz + " minecraft:chest[facing=south,type=left]");
			BlockPos hl = left.below(), hr = right.below();
			srv.runCommand("setblock " + hl.getX() + " " + hl.getY() + " " + hl.getZ() + " minecraft:hopper[facing=south]");
			srv.runCommand("setblock " + hr.getX() + " " + hr.getY() + " " + hr.getZ() + " minecraft:hopper[facing=south]");
			BlockPos out1 = hl.south(), out2 = hr.south();
			srv.runCommand("setblock " + out1.getX() + " " + out1.getY() + " " + out1.getZ() + " minecraft:barrel");
			srv.runCommand("setblock " + out2.getX() + " " + out2.getY() + " " + out2.getZ() + " minecraft:barrel");
			srv.runCommand("tp @p " + (cx + 1) + " " + y + " " + (cz + 3) + " 180 3");
			context.waitTicks(10);
			log("player looks at " + context.computeOnClient(mc -> String.valueOf(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h ? h.getBlockPos() : mc.hitResult)));
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(5);
			check(context.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && (h.getBlockPos().equals(left) || h.getBlockPos().equals(right))),
					"the player is looking at the double chest");
			check(context.computeOnClient(mc -> mc.gui.screen() instanceof AbstractContainerScreen<?> c && c.getMenu().slots.size() == 54 + 36),
					"right click as the player opens the double chest (54 slots)");
			// By hand: pick up 1 redstone from the hotbar and drop it in the chest's first slot.
			srv.runCommand("item replace entity @p hotbar.0 with minecraft:redstone 1");
			context.waitTicks(3);
			clickSlot(context, slot -> slot.container instanceof net.minecraft.world.entity.player.Inventory && slot.getContainerSlot() == 0);
			clickSlot(context, slot -> !(slot.container instanceof net.minecraft.world.entity.player.Inventory) && slot.index == 0);
			typeLimit(context, "2K");
			context.takeScreenshot("transport-limit-box");
			clickInfinite(context);
			check(context.computeOnClient(mc -> InfiniteSources.limit(left) == 2000 || InfiniteSources.limit(right) == 2000), "typing 2K in the box sets a limit of 2000");
			log("sources after the button: " + context.computeOnClient(mc -> InfiniteSources.all().toString()));
			check(context.computeOnClient(mc -> InfiniteSources.isSource(left) || InfiniteSources.isSource(right)),
					"player mode: the button works even though the hopper below already pulled the lone item out");
			log("hopper states: " + srv.computeOnServer(s -> s.overworld().getBlockState(hl) + " / " + s.overworld().getBlockState(hr)));
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);
			log("run: running " + context.computeOnClient(mc -> RunMode.isRunning()) + ", frozen " + srv.computeOnServer(s -> s.tickRateManager().isFrozen())
					+ ", rate " + srv.computeOnServer(s -> s.tickRateManager().tickrate()));
			context.waitTicks(200);
			int a = count(sp, out1), b2 = count(sp, out2);
			log("player-mode double chest after 200 ticks: barrel under left " + a + ", under right " + b2 + ", chest halves " + count(sp, left) + " / " + count(sp, right)
					+ ", hoppers " + count(sp, hl) + " / " + count(sp, hr) + ", sources " + context.computeOnClient(mc -> InfiniteSources.all().toString()));
			check(a >= 15 && b2 >= 15, "player mode: hoppers under both halves of an infinite double chest pull from it");
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);

			// D: limits. Reading what people type, then a chest limited to 50 items feeding hoppers.
			check(InfiniteSources.parseLimit("100000") == 100000 && InfiniteSources.parseLimit("100k") == 100000 && InfiniteSources.parseLimit("100K") == 100000
					&& InfiniteSources.parseLimit("1m") == 1000000 && InfiniteSources.parseLimit("1M") == 1000000 && InfiniteSources.parseLimit("1.5k") == 1500
					&& InfiniteSources.parseLimit("") == -1 && InfiniteSources.parseLimit("abc") == null && InfiniteSources.parseLimit("2b") == 2000000000L,
					"limits read 100000, 100k, 100K, 1m, 1M, 1.5k, 2b; empty is no limit; nonsense is refused");
			int dx = x + 16;
			BlockPos limChest = new BlockPos(dx, y + 1, z), limHop = new BlockPos(dx, y, z), limOut = new BlockPos(dx + 1, y, z);
			srv.runCommand("setblock " + dx + " " + (y + 1) + " " + z + " minecraft:chest");
			srv.runCommand("setblock " + dx + " " + y + " " + z + " minecraft:hopper[facing=east]");
			srv.runCommand("setblock " + (dx + 1) + " " + y + " " + z + " minecraft:barrel");
			srv.runCommand("item replace block " + dx + " " + (y + 1) + " " + z + " container.0 with minecraft:redstone 1");
			context.waitTicks(3);
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				InfiniteSources.setLimit(limChest, 50);
				InfiniteSources.set(limChest, Items.REDSTONE);
				Editor.corner1 = new BlockPos(dx - 2, y - 1, z - 2);
				Editor.corner2 = new BlockPos(dx + 3, y + 3, z + 2);
			});
			context.waitTicks(3);
			log("limited chest before run: " + count(sp, limChest));
			check(count(sp, limChest) == 50, "a source limited to 50 fills only 50, not full stacks");
			int outBefore = count(sp, limOut) + count(sp, limHop); // the starting item may already have gone through
			TestUi.toolbar(context, "▶");
			context.waitTicks(500);
			int out = count(sp, limOut) - outBefore, inHop = count(sp, limHop), inChest = count(sp, limChest);
			long used = context.computeOnClient(mc -> InfiniteSources.used(limChest));
			boolean ranOut = context.computeOnClient(mc -> InfiniteSources.ranOut(limChest));
			java.util.List<String> stats = context.computeOnClient(mc -> InfiniteSources.describe());
			log("limited source after 500 ticks: barrel " + out + ", hopper " + inHop + ", chest " + inChest + ", used " + used + ", ran out " + ranOut + ", stats " + stats);
			check(out + inHop == 50 && inChest == 0, "exactly 50 items come out of a source limited to 50 (barrel " + out + " hopper " + inHop + " chest " + inChest + ")");
			check(used == 50 && ranOut, "the source reports 50 used and that it ran out");
			check(stats.stream().anyMatch(l -> l.contains("used 50 / 50")), "Run stats show how much the source gave");
			context.takeScreenshot("transport-limit-stats");
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			check(count(sp, limChest) == 50, "Stop puts the 50 back in the chest");
			check(context.computeOnClient(mc -> InfiniteSources.describe().stream().anyMatch(l -> l.contains("used 50 / 50"))), "Run stats keep the last run's numbers after Stop");
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL TRANSPORT CHECKS PASSED");
		}
	}
}
