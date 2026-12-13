package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.FreeCam;
import dev.redstonelab.LabKeys;

/**
 * Starts the real game in CI and drives Redstone Lab with simulated keys and clicks.
 * Each step logs an "RL-TEST" line; a failed check stops the run with an error.
 */
@SuppressWarnings("UnstableApiUsage")
public class LabClientGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static BlockState blockAt(TestSingleplayerContext sp, BlockPos pos) {
		return sp.getServer().computeOnServer(server -> server.overworld().getBlockState(pos));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getClientLevel().waitForChunksRender();

			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			log("player at " + feet);
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ();

			// A little build to copy: three pistons and a block of stone under them.
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 2) + " " + (y - 1) + " " + z + " minecraft:stone");
			sp.getServer().runCommand("fill " + x + " " + y + " " + z + " " + (x + 2) + " " + y + " " + z + " minecraft:piston[facing=east]");
			sp.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:redstone_block");
			context.waitTicks(10);

			// 1. Free cam on.
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(5);
			check(context.computeOnClient(mc -> FreeCam.isActive()), "free cam turns on with its key");
			check(context.computeOnClient(mc -> mc.getCameraEntity() == FreeCam.camera()), "game renders from the free camera");

			// 2. Fly up with the jump key; the body stays put.
			double camY0 = context.computeOnClient(mc -> FreeCam.camera().getY());
			double bodyY0 = context.computeOnClient(mc -> mc.player.getY());
			context.getInput().holdKeyFor(o -> o.keyJump, 20);
			double camY1 = context.computeOnClient(mc -> FreeCam.camera().getY());
			double bodyY1 = context.computeOnClient(mc -> mc.player.getY());
			log("camera y " + camY0 + " -> " + camY1 + ", body y " + bodyY0 + " -> " + bodyY1);
			check(camY1 > camY0 + 3, "camera flies up");
			check(Math.abs(bodyY1 - bodyY0) < 0.6, "player body stays where it was");

			// 3. Look straight down from above the stone at x+1 and right click: places the held block on top of the piston.
			final int px = x + 1;
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(px + 0.5, y + 6, z + 0.5);
				mc.player.setYRot(0);
				mc.player.setXRot(90);
			});
			context.waitTicks(3);
			BlockPos hit = context.computeOnClient(mc -> Editor.hitBlock);
			log("cursor hits " + hit + ", place cell " + context.computeOnClient(mc -> Editor.placeCell));
			context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			context.waitTicks(5);
			check(blockAt(sp, new BlockPos(px, y + 1, z)).is(Blocks.REDSTONE_BLOCK), "right click in free cam places the held block");
			context.takeScreenshot("rl-01-placed");

			// 4. Undo with Ctrl+Z.
			context.getInput().holdControl();
			context.getInput().pressKey(GLFW.GLFW_KEY_Z);
			context.getInput().releaseControl();
			context.waitTicks(5);
			check(blockAt(sp, new BlockPos(px, y + 1, z)).isAir(), "Ctrl+Z undoes the placement");

			// 5. Select the pistons and stone, copy, paste three blocks south.
			context.runOnClient(mc -> {
				Editor.corner1 = new BlockPos(x, y - 1, z);
				Editor.corner2 = new BlockPos(x + 2, y, z);
			});
			context.getInput().holdControl();
			context.getInput().pressKey(GLFW.GLFW_KEY_C);
			context.getInput().releaseControl();
			context.waitTicks(2);
			check(context.computeOnClient(mc -> Editor.clipboard != null && Editor.clipboard.blockCount() == 6), "Ctrl+C copies 6 blocks");

			context.getInput().holdControl();
			context.getInput().pressKey(GLFW.GLFW_KEY_V);
			context.getInput().releaseControl();
			context.waitTicks(2);
			check(context.computeOnClient(mc -> Editor.pasting), "Ctrl+V starts the paste hologram");

			// Grab it and put it 3 blocks south of the original, then view it from an angle for the screenshot.
			context.runOnClient(mc -> {
				Editor.grabbed = true;
				Editor.pasteOrigin = new BlockPos(x, y - 1, z + 3);
				FreeCam.camera().setPos(x - 3, y + 5, z - 3);
				mc.player.setYRot(-45);
				mc.player.setXRot(40);
			});
			context.waitTicks(3);
			context.takeScreenshot("rl-02-hologram");

			context.getInput().pressKey(LabKeys.confirm);
			context.waitTicks(5);
			check(blockAt(sp, new BlockPos(x, y, z + 3)).is(Blocks.PISTON), "Enter places the paste (piston)");
			check(blockAt(sp, new BlockPos(x + 2, y - 1, z + 3)).is(Blocks.STONE), "Enter places the paste (stone)");
			context.takeScreenshot("rl-03-pasted");

			// 6. Rotate the held piston's facing with R and place it.
			sp.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:piston");
			context.waitTicks(2);
			String before = context.computeOnClient(mc -> Editor.facingFor(Blocks.PISTON).getSerializedName());
			context.getInput().pressKey(LabKeys.rotate);
			context.waitTicks(2);
			String after = context.computeOnClient(mc -> Editor.facingFor(Blocks.PISTON).getSerializedName());
			log("held piston facing " + before + " -> " + after);
			check(!before.equals(after), "R rotates the held block's facing");

			// 7. Free cam off returns to the player.
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> !FreeCam.isActive() && mc.getCameraEntity() == mc.player), "free cam turns off and the view returns to the player");
			log("ALL CHECKS PASSED");
		}
	}
}
