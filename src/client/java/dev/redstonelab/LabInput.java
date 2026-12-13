package dev.redstonelab;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;

/** Reads keys and mouse clicks every tick and turns them into editor actions. */
public final class LabInput {
	private LabInput() {
	}

	private static final int[] COMBO_KEYS = {GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_Y};
	private static final boolean[] comboWasDown = new boolean[COMBO_KEYS.length];

	private static boolean down(Minecraft mc, int glfwKey) {
		return InputConstants.isKeyDown(mc.getWindow(), glfwKey);
	}

	public static boolean ctrl(Minecraft mc) {
		return down(mc, GLFW.GLFW_KEY_LEFT_CONTROL) || down(mc, GLFW.GLFW_KEY_RIGHT_CONTROL);
	}

	public static boolean shift(Minecraft mc) {
		return down(mc, GLFW.GLFW_KEY_LEFT_SHIFT) || down(mc, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private static int presses(KeyMapping key) {
		int n = 0;
		while (key.consumeClick()) n++;
		return n;
	}

	/**
	 * Runs at the start of each client tick, before vanilla handles its key mappings,
	 * so in free cam the attack and use clicks become lab actions instead of vanilla ones.
	 */
	public static void startTick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			if (FreeCam.isActive()) FreeCam.disable();
			return;
		}

		boolean ctrl = ctrl(mc);

		int freeCamPresses = presses(LabKeys.freeCam);
		if (!ctrl && freeCamPresses % 2 == 1) {
			FreeCam.toggle();
			LabHud.toast(FreeCam.isActive() ? "Free cam on" : "Free cam off");
		}

		if (!FreeCam.isActive()) {
			Editor.pasting = false;
			return;
		}

		if (!mc.mouseHandler.isMouseGrabbed()) return;

		Editor.updateCursor();

		// Mouse: take the clicks before vanilla sees them.
		int attacks = presses(mc.options.keyAttack);
		int uses = presses(mc.options.keyUse);
		mc.options.keyAttack.setDown(false);
		mc.options.keyUse.setDown(false);
		for (int i = 0; i < attacks; i++) Editor.primaryClick();
		for (int i = 0; i < uses; i++) Editor.secondaryClick();

		// Ctrl combos (fixed keys for now).
		for (int i = 0; i < COMBO_KEYS.length; i++) {
			boolean isDown = ctrl && down(mc, COMBO_KEYS[i]);
			if (isDown && !comboWasDown[i]) combo(mc, COMBO_KEYS[i]);
			comboWasDown[i] = isDown;
		}
		if (ctrl) {
			// A Ctrl combo must not also trigger the plain key (Ctrl+V is paste, not flip).
			presses(LabKeys.flip);
		}

		if (presses(LabKeys.toolSelect) > 0) {
			Editor.tool = Editor.Tool.SELECT;
			LabHud.toast("Select tool: left click = corner 1, right click = corner 2");
		}
		if (presses(LabKeys.toolPlace) > 0) {
			Editor.tool = Editor.Tool.PLACE;
			LabHud.toast("Place tool: right click = place, left click = remove");
		}
		for (int i = presses(LabKeys.rotate); i > 0; i--) Editor.rotate(shift(mc));
		for (int i = presses(LabKeys.flip); i > 0; i--) Editor.flip();
		if (presses(LabKeys.mirror) > 0 && Editor.pasting && Editor.clipboard != null) {
			Editor.clipboard = Editor.clipboard.mirrorX();
			LabHud.toast("Paste mirrored");
		}
		if (presses(LabKeys.grab) > 0 && Editor.pasting) {
			Editor.grabbed = !Editor.grabbed;
			LabHud.toast(Editor.grabbed ? "Grabbed: arrows nudge, PgUp/PgDn move up and down" : "Following the cursor");
		}
		if (presses(LabKeys.confirm) > 0) Editor.placePaste();
		if (presses(LabKeys.cancel) > 0) Editor.cancel();
		if (presses(LabKeys.fill) > 0) Editor.fillSelection();
		if (presses(LabKeys.clear) > 0) Editor.clearSelection();

		Direction forward = Editor.cameraFacing();
		for (int i = presses(LabKeys.nudgeForward); i > 0; i--) Editor.nudge(forward);
		for (int i = presses(LabKeys.nudgeBack); i > 0; i--) Editor.nudge(forward.getOpposite());
		for (int i = presses(LabKeys.nudgeRight); i > 0; i--) Editor.nudge(forward.getClockWise());
		for (int i = presses(LabKeys.nudgeLeft); i > 0; i--) Editor.nudge(forward.getCounterClockWise());
		for (int i = presses(LabKeys.nudgeUp); i > 0; i--) Editor.nudge(Direction.UP);
		for (int i = presses(LabKeys.nudgeDown); i > 0; i--) Editor.nudge(Direction.DOWN);

		for (int i = presses(LabKeys.speedUp); i > 0; i--) FreeCam.changeSpeed(1);
		for (int i = presses(LabKeys.speedDown); i > 0; i--) FreeCam.changeSpeed(-1);
	}

	private static void combo(Minecraft mc, int key) {
		switch (key) {
			case GLFW.GLFW_KEY_C -> Editor.copy(false);
			case GLFW.GLFW_KEY_X -> Editor.copy(true);
			case GLFW.GLFW_KEY_V -> Editor.startPaste();
			case GLFW.GLFW_KEY_Z -> {
				if (shift(mc)) WorldEdits.redo();
				else WorldEdits.undo();
			}
			case GLFW.GLFW_KEY_Y -> WorldEdits.redo();
			default -> {
			}
		}
	}
}
