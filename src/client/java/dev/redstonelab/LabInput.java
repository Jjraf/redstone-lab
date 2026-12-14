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

	private static boolean down(Minecraft mc, int glfwKey) {
		return InputConstants.isKeyDown(mc.getWindow(), glfwKey);
	}

	public static boolean ctrl(Minecraft mc) {
		return down(mc, GLFW.GLFW_KEY_LEFT_CONTROL) || down(mc, GLFW.GLFW_KEY_RIGHT_CONTROL);
	}

	public static boolean alt(Minecraft mc) {
		return down(mc, GLFW.GLFW_KEY_LEFT_ALT) || down(mc, GLFW.GLFW_KEY_RIGHT_ALT);
	}

	public static boolean shift(Minecraft mc) {
		return down(mc, GLFW.GLFW_KEY_LEFT_SHIFT) || down(mc, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private static int useHeld, attackHeld;

	/** Whether the key or mouse button bound to a mapping is physically held right now. */
	static boolean held(Minecraft mc, KeyMapping mapping) {
		InputConstants.Key key = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(mapping);
		if (key.getType() == InputConstants.Type.MOUSE) {
			return org.lwjgl.glfw.GLFW.glfwGetMouseButton(mc.getWindow().handle(), key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
		}
		return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0 && InputConstants.isKeyDown(mc.getWindow(), key.getValue());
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
			LabHud.toast(FreeCam.isActive() ? (RunMode.isRunning() ? "Free cam on" : "Free cam on · Edit: time frozen") : "Free cam off");
			RunMode.syncFreeze();
		}

		// Probes: on the block under the cursor (free cam) or under the crosshair (player mode).
		if (presses(LabKeys.probe) % 2 == 1) {
			net.minecraft.core.BlockPos target = null;
			if (FreeCam.isActive()) {
				Editor.updateCursor();
				target = Editor.hitBlock;
			} else if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr && bhr.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
				target = bhr.getBlockPos();
			}
			var be = target == null ? null : mc.level.getBlockEntity(target);
			if (be instanceof net.minecraft.world.Container || Probes.has(target) || !Editor.hasSelection()) {
				Probes.toggle(target, be);
			} else {
				Probes.toggleZone(Editor.selMin(), Editor.selMax());
			}
		}

		if (presses(LabKeys.power) % 2 == 1) PowerOverlay.toggle();
		if (presses(LabKeys.settings) > 0 && mc.gui.screen() == null) mc.gui.setScreen(new LabSettingsScreen());

		// Run controls work in free cam and in player mode.
		if (presses(LabKeys.run) % 2 == 1) RunMode.toggle();
		if (RunMode.isRunning()) {
			if (presses(LabKeys.runPause) % 2 == 1) RunMode.togglePause();
			int steps = presses(LabKeys.runStep);
			if (steps > 0) RunMode.step(steps);
			for (int i = presses(LabKeys.runFaster); i > 0; i--) RunMode.faster();
			for (int i = presses(LabKeys.runSlower); i > 0; i--) RunMode.slower();
			if (!ctrl && !FreeCam.isActive()) {
				for (int i = presses(LabKeys.redo); i > 0; i--) RunMode.toggleKeep();
			}
		} else {
			presses(LabKeys.runPause);
			presses(LabKeys.runStep);
			presses(LabKeys.runFaster);
			presses(LabKeys.runSlower);
		}

		if (!FreeCam.isActive()) {
			Editor.pasting = false;
			return;
		}
		if (ctrl) {
			for (int i = 0; i < freeCamPresses; i++) Editor.copy(false);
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

		// Holding a button keeps placing or removing, like creative (every 4 ticks by default).
		int delay = Math.max(1, LabConfig.REPEAT_DELAY.getInt());
		boolean repeatable = Editor.tool == Editor.Tool.PLACE && !Editor.pasting;
		useHeld = repeatable && uses == 0 && held(mc, mc.options.keyUse) ? useHeld + 1 : 0;
		attackHeld = repeatable && attacks == 0 && held(mc, mc.options.keyAttack) ? attackHeld + 1 : 0;
		if (useHeld >= delay && useHeld % delay == 0) Editor.secondaryClick();
		if (attackHeld >= delay && attackHeld % delay == 0) Editor.primaryClick();

		// Middle click: pick the block under the cursor, like creative's pick block.
		if (presses(mc.options.keyPickItem) > 0) Editor.pickBlock();
		mc.options.keyPickItem.setDown(false);

		// Ctrl combos.
		int flips = presses(LabKeys.flip);
		int cuts = presses(LabKeys.cut);
		int undos = presses(LabKeys.undo);
		int redos = presses(LabKeys.redo);
		if (ctrl) {
			for (int i = 0; i < flips; i++) Editor.startPaste();
			for (int i = 0; i < cuts; i++) Editor.copy(true);
			for (int i = 0; i < undos; i++) {
				if (shift(mc)) WorldEdits.redo();
				else WorldEdits.undo();
			}
			for (int i = 0; i < redos; i++) WorldEdits.redo();
		} else {
			for (int i = 0; i < flips; i++) Editor.flip();
			if (RunMode.isRunning()) for (int i = 0; i < redos; i++) RunMode.toggleKeep();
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

	}
}
