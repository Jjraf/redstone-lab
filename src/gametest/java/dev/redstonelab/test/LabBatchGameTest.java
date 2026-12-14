package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import dev.redstonelab.BiomeZones;
import dev.redstonelab.Clipboard;
import dev.redstonelab.Editor;
import dev.redstonelab.FreeCam;
import dev.redstonelab.InfiniteSources;
import dev.redstonelab.LabKeys;
import dev.redstonelab.Materials;
import dev.redstonelab.PowerOverlay;
import dev.redstonelab.Probes;
import dev.redstonelab.RunMode;
import dev.redstonelab.TickDebug;

/** Using blocks from free cam, infinite sources, biome zones, materials, drop counter, power overlay, tick-step outlines. */
@SuppressWarnings("UnstableApiUsage")
public class LabBatchGameTest implements FabricClientGameTest {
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

	private static BlockState state(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> s.overworld().getBlockState(p));
	}

	private static volatile net.minecraft.client.gui.screens.Screen lastScreen;

	/** Put the free camera right above a block, looking straight down at it. */
	private static void lookDownAt(ClientGameTestContext context, BlockPos p) {
		context.runOnClient(mc -> {
			FreeCam.camera().setPos(p.getX() + 0.5, p.getY() + 3.5, p.getZ() + 0.5);
			mc.player.setYRot(0);
			mc.player.setXRot(90);
		});
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		dev.redstonelab.test.Screens.fullHd(context);
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> lastScreen = screen);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 12, y = feet.getY(), z = feet.getZ();
			srv.runCommand("gamemode creative @a");
			srv.runCommand("item replace entity @a hotbar.0 with minecraft:stone");

			BlockPos lever = new BlockPos(x, y, z);
			srv.runCommand("setblock " + at(lever) + " minecraft:lever[face=floor,facing=north,powered=false]");
			BlockPos chest = new BlockPos(x + 3, y, z);
			srv.runCommand("setblock " + at(chest) + " minecraft:chest");
			context.waitTicks(5);

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);

			// 1. Right click uses blocks, Ctrl + right click places.
			lookDownAt(context, lever);
			context.runOnClient(mc -> Editor.tool = Editor.Tool.PLACE); // the earlier biome step left the Select tool on
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(4);
			log("after lever click: " + state(sp, lever) + ", above " + state(sp, lever.above()) + ", vanilla clicks blocked " + context.computeOnClient(mc -> dev.redstonelab.LabInput.vanillaClicksBlocked)
					+ ", hit " + context.computeOnClient(mc -> Editor.hitBlock) + ", body " + context.computeOnClient(mc -> mc.player.blockPosition()));
			check(state(sp, lever).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED), "right click flips a lever from free cam (holding stone)");
			check(state(sp, lever.above()).isAir(), "and does not place the stone");

			lookDownAt(context, chest);
			context.getInput().holdControl();
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTick();
			context.getInput().releaseControl();
			context.waitTicks(4);
			check(state(sp, chest.above()).is(Blocks.STONE), "Ctrl + right click places the block on top of the chest");
			srv.runCommand("setblock " + at(chest.above()) + " minecraft:air");

			// 2. A double chest with one bone meal, opened from free cam 12+ blocks from the body, made infinite.
			BlockPos left = new BlockPos(x + 6, y, z);
			BlockPos[] right = new BlockPos[1];
			srv.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockState l = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
				Direction d = ChestBlock.getConnectedDirection(l);
				level.setBlock(left, l, 3);
				right[0] = left.relative(d);
				level.setBlock(right[0], l.setValue(ChestBlock.TYPE, ChestType.RIGHT), 3);
				((Container) level.getBlockEntity(left)).setItem(0, new ItemStack(Items.BONE_MEAL, 2));
			});
			lookDownAt(context, left);
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitForScreen(ContainerScreen.class);
			context.waitTicks(40);
			check(context.computeOnClient(mc -> mc.player.containerMenu instanceof ChestMenu), "the chest opens from free cam and stays open far from the body");
			int[] button = context.computeOnClient(mc -> {
				for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
					if (w.getMessage().getString().startsWith("Infinite source")) return new int[]{w.getX() + 5, w.getY() + 5};
				}
				return null;
			});
			check(button != null, "the chest screen has an Infinite source button");
			double guiScale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
			context.getInput().setCursorPos(button[0] * guiScale, button[1] * guiScale);
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			check(!context.computeOnClient(mc -> InfiniteSources.isSource(left)), "with 2 bone meal (same item) the button refuses");
			String refusal = context.computeOnClient(mc -> {
				for (AbstractWidget w : Screens.getWidgets(lastScreen)) {
					String m = w.getMessage().getString();
					if (m.startsWith("Needs") || m.startsWith("Infinite") || m.startsWith("Put")) return m;
				}
				return "";
			});
			log("button after refusing: " + refusal);
			check(refusal.startsWith("Needs exactly 1 item"), "the reason shows on the button itself, above the container (not hidden behind it)");
			context.takeScreenshot("rl-07b-infinite-refused");
			context.waitTicks(50);
			srv.runCommand("item replace block " + at(left) + " container.0 with minecraft:bone_meal 1");
			context.waitTicks(5);
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> InfiniteSources.isSource(left)), "with exactly 1 bone meal, clicking it makes an infinite source");
			context.takeScreenshot("rl-08-infinite-source-screen");
			context.setScreen(() -> null);
			context.waitTicks(5);
			boolean allFull = srv.computeOnServer(s -> {
				for (BlockPos p : new BlockPos[]{left, right[0]}) {
					Container c = (Container) s.overworld().getBlockEntity(p);
					for (int i = 0; i < c.getContainerSize(); i++) {
						ItemStack st = c.getItem(i);
						if (!st.is(Items.BONE_MEAL) || st.getCount() != 64) return false;
					}
				}
				return true;
			});
			check(allFull, "both halves of the double chest fill up with bone meal");
			srv.runCommand("item replace block " + at(left) + " container.0 with minecraft:air");
			context.waitTicks(3);
			ItemStack refilled = srv.computeOnServer(s -> ((Container) s.overworld().getBlockEntity(left)).getItem(0).copy());
			check(refilled.is(Items.BONE_MEAL) && refilled.getCount() == 64, "taking items out refills right away");

			// 3. Biome zone.
			BlockPos b1 = new BlockPos(x, y - 2, z + 6), b2 = new BlockPos(x + 5, y + 3, z + 11);
			TestUi.init();
			context.runOnClient(mc -> {
				Editor.tool = Editor.Tool.SELECT;
				Editor.corner1 = b1;
				Editor.corner2 = b2;
			});
			TestUi.toolbar(context, "Biome…");
			context.getInput().typeChars("cherry");
			context.waitTicks(2);
			context.takeScreenshot("rl-16-biome-window");
			TestUi.button(context, "cherry_grove");
			TestUi.centerCursor(context);
			context.waitTicks(10);
			context.runOnClient(mc -> Editor.tool = Editor.Tool.PLACE);
			boolean cherry = srv.computeOnServer(s -> s.overworld().getBiome(new BlockPos(x + 2, y, z + 8)).is(Biomes.CHERRY_GROVE));
			check(cherry, "Biome… then picking cherry_grove paints it on the selection");
			check(context.computeOnClient(mc -> BiomeZones.biomeAt(new BlockPos(x + 2, y, z + 8)).equals("minecraft:cherry_grove")), "the client sees the new biome (for the status panel)");
			context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.getInput().pressKey(GLFW.GLFW_KEY_Z);
			context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.waitTicks(10);
			check(srv.computeOnServer(s -> s.overworld().getBiome(new BlockPos(x + 2, y, z + 8)).is(Biomes.PLAINS)), "Ctrl+Z puts the old biome back");
			context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.getInput().pressKey(GLFW.GLFW_KEY_Y);
			context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.waitTicks(10);
			check(srv.computeOnServer(s -> s.overworld().getBiome(new BlockPos(x + 2, y, z + 8)).is(Biomes.CHERRY_GROVE)), "Ctrl+Y paints it again");

			// 4. Materials.
			srv.runCommand("setblock " + at(new BlockPos(x, y, z + 14)) + " minecraft:oak_slab[type=double]");
			srv.runCommand("setblock " + at(new BlockPos(x + 1, y, z + 14)) + " minecraft:oak_door[half=lower]");
			srv.runCommand("setblock " + at(new BlockPos(x + 1, y + 1, z + 14)) + " minecraft:oak_door[half=upper]");
			srv.runCommand("fill " + at(new BlockPos(x + 2, y, z + 14)) + " " + at(new BlockPos(x + 4, y, z + 14)) + " minecraft:piston");
			context.waitTicks(3);
			Materials.Result m = context.computeOnClient(mc -> Materials.count(Clipboard.copy(mc.level, new BlockPos(x, y, z + 14), new BlockPos(x + 4, y + 1, z + 14))));
			long slabs = m.lines().stream().filter(l -> l.item() == Items.OAK_SLAB).mapToLong(Materials.Line::count).sum();
			long doors = m.lines().stream().filter(l -> l.item() == Items.OAK_DOOR).mapToLong(Materials.Line::count).sum();
			long pistons = m.lines().stream().filter(l -> l.item() == Items.PISTON).mapToLong(Materials.Line::count).sum();
			log("materials: " + slabs + " slabs, " + doors + " doors, " + pistons + " pistons; 2000 = " + Materials.describe(Items.STONE, 2000));
			check(slabs == 2 && doors == 1 && pistons == 3, "materials count a double slab as 2 and a door once");
			check(Materials.describe(Items.STONE, 2000).equals("1 shulker + 4 stacks + 16"), "materials show shulkers and stacks");

			// 5. Power overlay: a powered lever next to a block and dust.
			BlockPos dust = new BlockPos(x, y, z + 18);
			srv.runCommand("setblock " + at(dust.west()) + " minecraft:redstone_block");
			srv.runCommand("setblock " + at(dust) + " minecraft:redstone_wire");
			srv.runCommand("setblock " + at(dust.east()) + " minecraft:redstone_wire");
			context.waitTicks(3);
			lookDownAt(context, dust);
			context.getInput().pressKey(LabKeys.power);
			context.waitTicks(3);
			boolean has15 = context.computeOnClient(mc -> PowerOverlay.labels().stream().anyMatch(l -> l.text().equals("15")));
			boolean has14 = context.computeOnClient(mc -> PowerOverlay.labels().stream().anyMatch(l -> l.text().equals("14")));
			check(has15 && has14, "power overlay shows dust strength 15 next to the redstone block and 14 after it");
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(x - 2, y + 3, z + 16);
				mc.player.setYRot(-45);
				mc.player.setXRot(35);
			});
			context.waitTicks(3);
			context.takeScreenshot("rl-09-power-overlay");
			context.getInput().pressKey(LabKeys.power);

			// 6. Run with a drop counter and a tick step.
			BlockPos z1 = new BlockPos(x, y, z + 22), z2 = new BlockPos(x + 3, y + 2, z + 25);
			context.runOnClient(mc -> {
				Editor.corner1 = z1;
				Editor.corner2 = z2;
				Probes.toggleZone(z1, z2);
			});
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);
			for (int i = 0; i < 4; i++) {
				srv.runCommand("summon minecraft:item " + (x + 1.5) + " " + (y + 1) + " " + (z + 23.5) + " {Item:{id:\"minecraft:pink_petals\",count:2}}");
				context.waitTicks(10);
			}
			long petals = context.computeOnClient(mc -> {
				for (Probes.Probe p : Probes.all()) if (p.isZone()) return p.in.getOrDefault(Items.PINK_PETALS, 0L);
				return -1L;
			});
			log("drop counter saw " + petals + " pink petals");
			check(petals == 8, "the drop counter counts 4 drops of 2 pink petals");

			if (!context.computeOnClient(mc -> RunMode.isPaused())) context.getInput().pressKey(LabKeys.runPause);
			context.waitTicks(3);
			log("before sand: running " + context.computeOnClient(mc -> RunMode.isRunning()) + ", paused " + context.computeOnClient(mc -> RunMode.isPaused())
					+ ", frozen " + srv.computeOnServer(s -> s.tickRateManager().isFrozen()));
			BlockPos sand = new BlockPos(x + 1, y + 4, z + 23);
			srv.runCommand("setblock " + at(sand) + " minecraft:sand");
			context.waitTicks(3);
			// Sand waits 2 ticks before falling: step one tick at a time until it moves (each step shows only its own changes).
			for (int i = 0; i < 8 && !context.computeOnClient(mc -> TickDebug.changed().contains(sand)); i++) {
				long t0 = srv.computeOnServer(s -> s.overworld().getGameTime());
				context.getInput().pressKey(LabKeys.runStep);
				context.waitTicks(8);
				long t1 = srv.computeOnServer(s -> s.overworld().getGameTime());
				log("step " + i + ": game time " + t0 + " -> " + t1 + ", sand on server " + srv.computeOnServer(s -> s.overworld().getBlockState(sand)).getBlock()
						+ ", on client " + context.computeOnClient(mc -> mc.level.getBlockState(sand)).getBlock() + ", area " + context.computeOnClient(mc -> RunMode.areaMin() + ".." + RunMode.areaMax()));
			}
			log("changed after stepping: " + context.computeOnClient(mc -> TickDebug.changed().size()) + " blocks");
			check(context.computeOnClient(mc -> TickDebug.changed().contains(sand)), "after stepping, the sand that started falling is outlined as changed");
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(x - 3, y + 6, z + 20);
				mc.player.setYRot(-35);
				mc.player.setXRot(35);
			});
			context.waitTicks(3);
			context.takeScreenshot("rl-10-step-outline");
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);
			check(!context.computeOnClient(mc -> RunMode.isRunning()) && context.computeOnClient(mc -> TickDebug.changed().isEmpty()), "stopping the run clears the step outlines");

			// 7. Paste hologram with real block models: just make sure it draws without trouble.
			context.runOnClient(mc -> {
				Editor.corner1 = new BlockPos(x, y, z + 14);
				Editor.corner2 = new BlockPos(x + 4, y + 1, z + 14);
				Editor.copy(false);
				Editor.startPaste();
				Editor.grabbed = true;
				Editor.pasteOrigin = new BlockPos(x, y, z + 16);
				FreeCam.camera().setPos(x - 2, y + 3, z + 12);
				mc.player.setYRot(-30);
				mc.player.setXRot(30);
			});
			context.waitTicks(10);
			context.takeScreenshot("rl-11-hologram-models");
			check(context.computeOnClient(mc -> Editor.pasting), "the real-block hologram draws (no crash)");
			context.runOnClient(mc -> Editor.cancel());

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			log("ALL BATCH CHECKS PASSED");
		}
	}
}
