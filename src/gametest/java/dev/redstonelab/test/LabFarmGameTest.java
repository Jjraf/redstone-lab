package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import dev.redstonelab.Editor;
import dev.redstonelab.FreeCam;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;
import dev.redstonelab.Probes;
import dev.redstonelab.RunMode;

/**
 * Dogfooding: build a bone-meal pink petal farm module the way a player would with the mod (free cam, hand placing,
 * infinite source, drop counter), measure it, copy it into a second module, measure again, and check the time save
 * lets the clock start again on the next run.
 */
@SuppressWarnings("UnstableApiUsage")
public class LabFarmGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static volatile net.minecraft.client.gui.screens.Screen lastScreen;

	private static String at(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}

	private static BlockState state(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> s.overworld().getBlockState(p));
	}

	/** Free camera right above a cell, looking straight down, body turned to the given yaw (sets the block facing). */
	private static void lookDown(ClientGameTestContext context, BlockPos p, float yaw) {
		context.runOnClient(mc -> {
			FreeCam.camera().setPos(p.getX() + 0.5, p.getY() + 3.5, p.getZ() + 0.5);
			mc.player.setYRot(yaw);
			mc.player.setXRot(90);
		});
		context.waitTicks(3);
	}

	/** Hold the hotbar slot, choose its facing with R if given, and right click the cell above the block under it. */
	private static void place(ClientGameTestContext context, TestSingleplayerContext sp, int slot, BlockPos cell, float yaw) {
		place(context, sp, slot, cell, yaw, null);
	}

	private static void place(ClientGameTestContext context, TestSingleplayerContext sp, int slot, BlockPos cell, float yaw, Direction facing) {
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
		context.waitTicks(2);
		if (facing != null) {
			for (int i = 0; i < 7 && !context.computeOnClient(mc -> Editor.heldBlock() != null && Editor.hasFacingOverride(Editor.heldBlock())
					&& Editor.facingFor(Editor.heldBlock()) == facing); i++) {
				context.getInput().pressKey(LabKeys.rotate);
				context.waitTicks(2);
			}
		}
		lookDown(context, cell.below(), yaw);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		context.waitTicks(4);
	}

	private static long petalsCounted() {
		long n = 0;
		for (Probes.Probe p : Probes.all()) if (p.isZone()) n += p.in.getOrDefault(Items.PINK_PETALS, 0L);
		return n;
	}

	private static long counterTicks() {
		for (Probes.Probe p : Probes.all()) if (p.isZone()) return p.ticks;
		return 0;
	}

	/** Open a dispenser from free cam and click its Infinite source button. */
	private static void makeInfinite(ClientGameTestContext context, BlockPos dispenser) {
		TestUi.toolbar(context, "Place"); // the Select tool's right click sets corner 2, like Litematica's stick
		TestUi.centerCursor(context);
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(8)); // empty hand
		lookDown(context, dispenser, 0);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
		context.waitForScreen(DispenserScreen.class);
		context.waitTicks(5);
		int[] button = context.computeOnClient(mc -> {
			for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
				if (w.getMessage().getString().startsWith("Infinite source")) return new int[]{w.getX() + 5, w.getY() + 5};
			}
			return null;
		});
		check(button != null, "the dispenser screen has the Infinite source button");
		double s = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(button[0] * s, button[1] * s);
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
		context.setScreen(() -> null);
		context.waitTicks(3);
		TestUi.centerCursor(context);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> lastScreen = screen);
		TestUi.init();
		dev.redstonelab.test.Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			srv.runCommand("gamemode creative @a");
			srv.runCommand("time set day");
			srv.runCommand("gamerule doDaylightCycle false");
			srv.runCommand("item replace entity @a hotbar.0 with minecraft:dispenser");
			srv.runCommand("item replace entity @a hotbar.1 with minecraft:observer");
			srv.runCommand("item replace entity @a hotbar.2 with minecraft:pink_petals");
			srv.runCommand("item replace entity @a hotbar.8 with minecraft:air");
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 3, y = feet.getY(), z = feet.getZ() + 3;
			BlockPos petals = new BlockPos(x, y, z + 1);
			BlockPos dispenser = new BlockPos(x, y, z);
			BlockPos obs1 = new BlockPos(x, y, z - 1);
			BlockPos obs2 = new BlockPos(x, y, z - 2);
			context.waitTicks(5);

			// --- Build module 1 by hand from free cam. Edit freezes time, so nothing runs while building.
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			TestUi.toolbar(context, "Place");
			TestUi.centerCursor(context);
			place(context, sp, 2, petals, 0);
			log("after placing petals: " + state(sp, petals) + ", tool " + context.computeOnClient(mc -> Editor.tool)
					+ ", held " + context.computeOnClient(mc -> mc.player.getMainHandItem()) + ", hit " + context.computeOnClient(mc -> Editor.hitBlock)
					+ ", cell " + context.computeOnClient(mc -> Editor.placeCell) + ", screen " + context.computeOnClient(mc -> String.valueOf(mc.gui.screen())));
			// Facing chosen with R (looking straight down, Minecraft would point them up, as it does by hand).
			place(context, sp, 0, dispenser, 0, Direction.SOUTH); // faces the petals
			place(context, sp, 1, obs1, 0, Direction.NORTH);      // looks north at the other observer, fires south into the dispenser
			place(context, sp, 1, obs2, 0, Direction.SOUTH);      // looks south at the first: an observer clock
			check(state(sp, petals).is(Blocks.PINK_PETALS), "petals placed");
			check(state(sp, dispenser).is(Blocks.DISPENSER) && state(sp, dispenser).getValue(BlockStateProperties.FACING) == Direction.SOUTH,
					"dispenser placed facing the petals (facing chosen with R)");
			check(state(sp, obs1).getValue(BlockStateProperties.FACING) == Direction.NORTH
					&& state(sp, obs2).getValue(BlockStateProperties.FACING) == Direction.SOUTH, "observers face each other");
			boolean armed = srv.computeOnServer(s -> s.overworld().getBlockTicks().hasScheduledTick(obs1, Blocks.OBSERVER)
					|| s.overworld().getBlockTicks().hasScheduledTick(obs2, Blocks.OBSERVER));
			check(armed, "placing by hand tells neighbours: the observer clock is armed and waits for Run");

			// One bone meal in, then the dispenser's Infinite source button.
			srv.runCommand("item replace block " + at(dispenser) + " container.0 with minecraft:bone_meal 1");
			context.waitTicks(3);
			makeInfinite(context, dispenser);
			check(context.computeOnClient(mc -> InfiniteSources.isSource(dispenser)), "the dispenser is an infinite bone meal source");

			// Drop counter over the petals: Select corners, then Probe → Drop counter.
			TestUi.toolbar(context, "Select");
			context.runOnClient(mc -> {
				Editor.corner1 = petals.offset(-1, 0, -1);
				Editor.corner2 = petals.offset(1, 1, 1);
			});
			TestUi.toolbar(context, "Probe");
			TestUi.toolbar(context, "Drop counter");
			check(context.computeOnClient(mc -> Probes.all().stream().anyMatch(Probes.Probe::isZone)), "drop counter added over the petals");
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(x - 4.5, y + 4, z + 4.5);
				mc.player.setYRot(-135);
				mc.player.setXRot(35);
			});
			context.waitTicks(5);
			context.takeScreenshot("farm-01-module-built");

			// --- Run module 1 for 30 seconds of game time.
			context.runOnClient(mc -> {
				Editor.corner1 = obs2.offset(-1, -1, -1);
				Editor.corner2 = petals.offset(1, 2, 1);
			});
			TestUi.toolbar(context, "▶");
			context.waitTicks(600);
			long one = petalsCounted();
			long t1 = counterTicks();
			double rate1 = Probes.perHour(one, t1);
			log("module 1: " + one + " petals in " + t1 + " ticks = " + Math.round(rate1) + "/h");
			context.takeScreenshot("farm-02-module-running");
			check(one > 50, "one module makes petals (clock, dispenser and infinite bone meal all work)");
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			int left = srv.computeOnServer(s -> s.overworld().getEntities((Entity) null, new AABB(petals).inflate(8), e -> e instanceof ItemEntity).size());
			check(left == 0, "Stop removes every petal the run dropped");
			check(state(sp, petals).is(Blocks.PINK_PETALS) && state(sp, petals).getValue(BlockStateProperties.FLOWER_AMOUNT) == 1,
					"the petals are back to 1, as built");

			// --- Copy the module and paste a second one two blocks east, Factorio style.
			TestUi.toolbar(context, "Select");
			context.runOnClient(mc -> {
				Editor.corner1 = obs2;
				Editor.corner2 = petals;
				Editor.lastCorner = 2;
			});
			log("before copy: module 1 dispenser is a source: " + context.computeOnClient(mc -> InfiniteSources.isSource(dispenser))
					+ ", sources " + context.computeOnClient(mc -> InfiniteSources.all().toString()));
			TestUi.toolbar(context, "Copy");
			context.waitTicks(3);
			log("clipboard: " + context.computeOnClient(mc -> {
				StringBuilder b = new StringBuilder();
				for (var e : Editor.clipboard.entries()) b.append(e.offset().toShortString()).append(' ').append(e.state().getBlock()).append(" data=").append(e.data() != null)
						.append(" armed=").append(e.armed()).append(" source=").append(e.source()).append("; ");
				return b.toString();
			}));
			TestUi.toolbar(context, "Paste");
			context.runOnClient(mc -> {
				Editor.grabbed = true;
				Editor.pasteOrigin = obs2.east(2);
			});
			TestUi.toolbar(context, "Place here");
			context.waitTicks(5);
			BlockPos dispenser2 = dispenser.east(2), petals2 = petals.east(2), obs1b = obs1.east(2);
			check(state(sp, dispenser2).is(Blocks.DISPENSER) && state(sp, petals2).is(Blocks.PINK_PETALS), "second module pasted");
			boolean armed2 = srv.computeOnServer(s -> s.overworld().getBlockTicks().hasScheduledTick(obs1b, Blocks.OBSERVER)
					|| s.overworld().getBlockTicks().hasScheduledTick(obs1b.north(), Blocks.OBSERVER));
			log("pasted clock armed: " + armed2);
			boolean copiedSource = context.computeOnClient(mc -> InfiniteSources.isSource(dispenser2));
			log("pasted dispenser is an infinite source: " + copiedSource);
			check(armed2, "the pasted clock is armed, like the one it was copied from");
			check(copiedSource, "the pasted dispenser is an infinite source too");
			check(srv.computeOnServer(s -> !((net.minecraft.world.Container) s.overworld().getBlockEntity(dispenser2)).isEmpty()),
					"the pasted dispenser has the bone meal (container contents copy along)");
			if (!copiedSource) {
				srv.runCommand("item replace block " + at(dispenser2) + " container.0 with minecraft:bone_meal 1");
				context.waitTicks(3);
				makeInfinite(context, dispenser2);
			}
			TestUi.toolbar(context, "Probe");
			context.runOnClient(mc -> {
				Editor.corner1 = petals.offset(-1, 0, -1);
				Editor.corner2 = petals2.offset(1, 1, 1);
				Probes.clear();
			});
			TestUi.toolbar(context, "Drop counter");

			// --- Run both. The first module's clock must start again: the time save restored its scheduled tick.
			context.runOnClient(mc -> {
				Editor.corner1 = obs2.offset(-1, -1, -1);
				Editor.corner2 = petals2.offset(1, 2, 1);
			});
			TestUi.toolbar(context, "▶");
			context.waitTicks(600);
			long two = petalsCounted();
			long t2 = counterTicks();
			double rate2 = Probes.perHour(two, t2);
			log("two modules: " + two + " petals in " + t2 + " ticks = " + Math.round(rate2) + "/h (x" + String.format("%.2f", rate2 / rate1) + ")");
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(x - 4.5, y + 5, z + 5.5);
				mc.player.setYRot(-135);
				mc.player.setXRot(40);
			});
			context.waitTicks(3);
			context.takeScreenshot("farm-03-two-modules-running");
			check(rate2 > rate1 * 1.6, "two modules make about twice as much (the old clock restarted after the revert)");
			TestUi.toolbar(context, "■");
			context.waitTicks(5);
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL FARM CHECKS PASSED");
		}
	}
}
