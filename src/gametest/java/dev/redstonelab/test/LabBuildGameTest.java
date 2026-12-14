package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.FreeCam;
import dev.redstonelab.LabConfig;
import dev.redstonelab.LabKeys;
import dev.redstonelab.LabSettingsScreen;

/** Building from free cam like by hand: wall torches, holding to repeat, pick block, the work plane; and the settings. */
@SuppressWarnings("UnstableApiUsage")
public class LabBuildGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static BlockState state(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> s.overworld().getBlockState(p));
	}

	private static void aim(ClientGameTestContext context, double x, double y, double z, float yaw, float pitch) {
		context.runOnClient(mc -> {
			FreeCam.camera().setPos(x, y, z);
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		TestUi.init();
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			srv.runCommand("gamemode creative @a");
			srv.runCommand("item replace entity @a hotbar.0 with minecraft:torch");
			srv.runCommand("item replace entity @a hotbar.1 with minecraft:stone");
			srv.runCommand("item replace entity @a hotbar.5 with minecraft:air");
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ() + 4;
			BlockPos wall = new BlockPos(x, y + 1, z);
			srv.runCommand("setblock " + x + " " + (y + 1) + " " + z + " minecraft:stone");
			context.waitTicks(5);

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			TestUi.toolbar(context, "Place");
			TestUi.centerCursor(context);

			// 1. A torch on the side of a floating block: Minecraft's own placement, so it sticks to the wall.
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
			aim(context, x - 2.5, y + 1.5, z + 0.5, -90, 0); // looking east at the block's west face
			log("cursor hits " + context.computeOnClient(mc -> Editor.hitBlock) + " face " + context.computeOnClient(mc -> Editor.lastHit == null ? null : Editor.lastHit.getDirection()));
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(5);
			BlockState torch = state(sp, wall.west());
			log("placed: " + torch);
			check(torch.is(Blocks.WALL_TORCH) && torch.getValue(WallTorchBlock.FACING) == Direction.WEST,
					"right click on a block's side places a wall torch on it, like by hand");
			context.takeScreenshot("build-01-wall-torch");

			// 2. Undo takes it back off.
			context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.getInput().pressKey(GLFW.GLFW_KEY_Z);
			context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL);
			context.waitTicks(5);
			check(state(sp, wall.west()).isAir(), "Ctrl+Z undoes a hand placement");

			// 3. Middle click picks the block under the cursor into the hand (empty slot selected).
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(5));
			context.waitTicks(2);
			aim(context, x - 2.5, y + 1.5, z + 0.5, -90, 0);
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
			context.waitTicks(5);
			check(context.computeOnClient(mc -> mc.player.getMainHandItem().is(Items.STONE)), "middle click picks the block under the cursor");

			// 4. Placing on top of the block moves the work plane to the new block's height.
			context.runOnClient(mc -> Editor.planeY = feet.getY());
			aim(context, x + 0.5, y + 5, z + 0.5, 0, 90);
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(5);
			check(state(sp, wall.above()).is(Blocks.STONE), "stone placed on top");
			int plane = context.computeOnClient(mc -> Editor.planeY);
			log("work plane after placing at y " + (y + 2) + ": " + plane);
			check(plane == y + 2, "the work plane follows the block you placed");

			// 5. Alt + scroll in the Place tool moves the work plane, even with a selection lying around.
			context.runOnClient(mc -> {
				Editor.corner1 = wall;
				Editor.corner2 = wall;
				mc.player.setXRot(-30); // looking up a bit
				Editor.scrollNudge(1);
			});
			check(context.computeOnClient(mc -> Editor.planeY) == y + 3 && context.computeOnClient(mc -> Editor.corner1.equals(wall)),
					"Place tool, looking up: Alt + scroll up moves the work plane up, not the selection");
			context.runOnClient(mc -> {
				mc.player.setXRot(60); // looking down
				Editor.scrollNudge(1);
				Editor.scrollNudge(1);
			});
			check(context.computeOnClient(mc -> Editor.planeY) == y + 1,
					"looking down, Alt + scroll up moves the plane down, toward where you look (like Litematica)");
			context.runOnClient(mc -> Editor.planeY = y + 3);
			context.runOnClient(mc -> {
				Editor.corner1 = null;
				Editor.corner2 = null;
			});

			// 6. Holding right click keeps placing (every 4 ticks), building a column toward the camera.
			context.runOnClient(mc -> {
				mc.player.getInventory().setSelectedSlot(1);
				Editor.planeY = feet.getY(); // back on the ground (the previous step moved it up)
			});
			BlockPos base = new BlockPos(x + 3, y - 1, z);
			aim(context, base.getX() + 0.5, y + 12, base.getZ() + 0.5, 0, 90);
			context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(22);
			context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(4);
			int column = 0;
			while (column < 12 && state(sp, base.above(column + 1)).is(Blocks.STONE)) column++;
			log("holding right click for 22 ticks placed " + column + " blocks");
			check(column >= 4, "holding right click keeps placing, like creative");
			context.takeScreenshot("build-02-held-column");

			// 7. Fly speeds come from the settings.
			check(LabConfig.FLY_SPEED.get() == 10 && LabConfig.FLY_SPEED_FAST.get() == 35 && LabConfig.FLY_SPEED_SLOW.get() == 2.5, "default fly speeds 10 / 35 / 2.5");
			LabConfig.FLY_SPEED.set(14);
			LabConfig.C_CORNER1.setHex("FF00FF00");
			LabConfig.save();
			LabConfig.FLY_SPEED.reset();
			LabConfig.C_CORNER1.reset();
			LabConfig.load();
			check(LabConfig.FLY_SPEED.get() == 14 && LabConfig.C_CORNER1.get() == 0xFF00FF00, "settings are saved and loaded back");
			LabConfig.FLY_SPEED.reset();
			LabConfig.C_CORNER1.reset();
			LabConfig.save();

			// 8. The settings window: every page.
			TestUi.toolbar(context, "⚙");
			context.waitTicks(5);
			check(context.computeOnClient(mc -> mc.gui.screen() instanceof LabSettingsScreen), "the gear button opens the settings");
			for (LabConfig.Page p : LabConfig.Page.values()) {
				context.setScreen(() -> new LabSettingsScreen(p));
				context.waitTicks(3);
				context.takeScreenshot("build-settings-" + p.name().toLowerCase(java.util.Locale.ROOT));
			}
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.getInput().pressKey(LabKeys.freeCam);
			log("ALL BUILD CHECKS PASSED");
		}
	}
}
