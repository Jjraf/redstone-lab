package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.core.BlockPos;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.FreeCam;
import dev.redstonelab.LabKeys;
import dev.redstonelab.PowerOverlay;

/** Overlays must stay drawn while the camera moves (power tint, outlines). Screenshots while standing and moving. */
@SuppressWarnings("UnstableApiUsage")
public class LabOverlayGameTest implements FabricClientGameTest {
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
			int x = feet.getX() + 5, y = feet.getY(), z = feet.getZ();
			for (int i = 0; i < 5; i++) {
				srv.runCommand("setblock " + (x) + " " + y + " " + (z + i * 2) + " minecraft:redstone_block");
				srv.runCommand("setblock " + (x) + " " + (y + 1) + " " + (z + i * 2) + " minecraft:stone");
				srv.runCommand("setblock " + (x - 1) + " " + y + " " + (z + i * 2) + " minecraft:redstone_lamp");
			}
			context.waitTicks(10);
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				FreeCam.camera().setPos(x - 4.5, y + 2.5, z + 4.5);
				mc.player.setYRot(-90);
				mc.player.setXRot(20);
				if (!PowerOverlay.enabled) PowerOverlay.toggle();
			});
			context.waitTicks(5);
			context.takeScreenshot("overlay-01-still");
			context.getInput().holdKey(GLFW.GLFW_KEY_A);
			context.waitTicks(4);
			context.runOnClient(mc -> dev.redstonelab.LabRenderer.debugFrames = 3);
			context.takeScreenshot("overlay-02-moving-freecam");
			context.waitTicks(2);
			context.takeScreenshot("overlay-03-moving-freecam");
			context.getInput().releaseKey(GLFW.GLFW_KEY_A);
			context.waitTicks(3);
			context.takeScreenshot("overlay-04-stopped");
			// Player mode, walking.
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				mc.player.setYRot(-90);
				mc.player.setXRot(25);
			});
			context.getInput().holdKey(GLFW.GLFW_KEY_D);
			context.waitTicks(6);
			context.runOnClient(mc -> dev.redstonelab.LabRenderer.debugFrames = 3);
			context.takeScreenshot("overlay-05-moving-player");
			context.runOnClient(mc -> mc.options.bobView().set(false));
			context.waitTicks(2);
			context.takeScreenshot("overlay-05b-moving-player-no-bob");
			context.runOnClient(mc -> mc.options.bobView().set(true));
			context.getInput().releaseKey(GLFW.GLFW_KEY_D);
			context.waitTicks(4);
			context.takeScreenshot("overlay-06-player-stopped");
			log("ALL OVERLAY SHOTS TAKEN");
		}
	}
}
