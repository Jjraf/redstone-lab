package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.LabCursorScreen;
import dev.redstonelab.LabKeys;
import dev.redstonelab.LabToolbar;
import dev.redstonelab.RunMode;

/** The header bar: hold Alt for a cursor, click tools and Run with the mouse, let go of Alt to fly again. */
@SuppressWarnings("UnstableApiUsage")
public class LabToolbarGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static void clickButton(ClientGameTestContext context, String label) {
		double[] c = context.computeOnClient(mc -> LabToolbar.center(label));
		if (c == null) throw new AssertionError("no toolbar button " + label);
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(c[0] * scale, c[1] * scale);
		context.waitTick();
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);

			context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> mc.gui.screen() instanceof LabCursorScreen), "holding Alt in free cam frees the mouse");
			check(context.computeOnClient(mc -> !mc.mouseHandler.isMouseGrabbed()), "the cursor is free (camera stops turning)");

			clickButton(context, "Select");
			check(context.computeOnClient(mc -> Editor.tool == Editor.Tool.SELECT), "clicking Select in the bar switches to the select tool");
			clickButton(context, "Probe");
			check(context.computeOnClient(mc -> Editor.tool == Editor.Tool.PROBE), "clicking Probe switches to the probe tool");

			clickButton(context, "▶ Run");
			check(context.computeOnClient(mc -> RunMode.isRunning()), "clicking Run starts a run");
			double[] pause = context.computeOnClient(mc -> LabToolbar.center("Pause"));
			double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
			context.getInput().setCursorPos(pause[0] * scale, pause[1] * scale);
			context.waitTicks(3);
			context.takeScreenshot("rl-12-toolbar-hover");
			clickButton(context, "■ Stop");
			check(context.computeOnClient(mc -> !RunMode.isRunning()), "clicking Stop ends the run");

			context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> mc.gui.screen() == null), "letting go of Alt closes the cursor");
			clickButton(context, "Place");
			check(context.computeOnClient(mc -> Editor.tool == Editor.Tool.PROBE), "without Alt, clicks don't hit the bar");
			context.takeScreenshot("rl-13-toolbar");
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(2);
			log("ALL TOOLBAR CHECKS PASSED");
		}
	}
}
