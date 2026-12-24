package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import dev.redstonelab.LabToolbar;

/** Clicks the lab's header bar (holding Alt, like a player) and buttons in its windows. */
@SuppressWarnings("UnstableApiUsage")
final class TestUi {
	private TestUi() {
	}

	private static volatile Screen last;
	private static boolean registered;

	static void init() {
		if (registered) return;
		registered = true;
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> last = screen);
	}

	private static void clickAt(ClientGameTestContext context, double guiX, double guiY) {
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(guiX * scale, guiY * scale);
		context.waitTick();
		context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	/** Tap Alt like a player: down for two ticks, then up. */
	static void tapAlt(ClientGameTestContext context) {
		context.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
		context.waitTicks(2);
		context.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
		context.waitTicks(3);
	}

	/** Tap Alt for the mouse, click a header bar button, tap Alt again (a window the button opens stays open). */
	static void toolbar(ClientGameTestContext context, String label) {
		tapAlt(context);
		double[] c = context.computeOnClient(mc -> LabToolbar.center(label));
		if (c == null) throw new AssertionError("no toolbar button " + label);
		clickAt(context, c[0], c[1]);
		if (context.computeOnClient(mc -> mc.gui.screen() instanceof dev.redstonelab.LabCursorScreen)) tapAlt(context);
	}

	/** Put the cursor back in the middle, like a player's mouse at rest. */
	static void centerCursor(ClientGameTestContext context) {
		int[] size = context.computeOnClient(mc -> new int[]{mc.getWindow().getWidth(), mc.getWindow().getHeight()});
		context.getInput().setCursorPos(size[0] / 2.0, size[1] / 2.0);
		context.waitTicks(2);
	}

	/** Click a button in the open window whose label starts with the text. */
	static void button(ClientGameTestContext context, String labelStart) {
		int[] c = context.computeOnClient(mc -> {
			for (AbstractWidget w : Screens.getWidgets(last)) {
				if (w.getMessage().getString().startsWith(labelStart)) return new int[]{w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2};
			}
			return null;
		});
		if (c == null) throw new AssertionError("no button " + labelStart + " in the open window");
		clickAt(context, c[0], c[1]);
	}
}
