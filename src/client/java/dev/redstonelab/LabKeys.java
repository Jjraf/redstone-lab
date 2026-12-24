package dev.redstonelab;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

/**
 * Every Redstone Lab key. All of them show up under "Redstone Lab" in Controls and can be rebound there.
 * Defaults avoid vanilla keys (P is vanilla's social screen, so the place tool uses N).
 * Ctrl combos: Ctrl + free cam key copies, Ctrl + flip key pastes, Ctrl + cut / undo / redo keys do those.
 * Key mappings count every tap, so even very quick presses are never missed.
 */
public final class LabKeys {
	private LabKeys() {
	}

	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(RedstoneLabClient.MOD_ID, "main"));

	public static KeyMapping freeCam;
	public static KeyMapping toolSelect;
	public static KeyMapping toolPlace;
	public static KeyMapping rotate;
	public static KeyMapping flip;
	public static KeyMapping mirror;
	public static KeyMapping grab;
	public static KeyMapping confirm;
	public static KeyMapping cancel;
	public static KeyMapping fill;
	public static KeyMapping clear;
	public static KeyMapping nudgeForward;
	public static KeyMapping nudgeBack;
	public static KeyMapping nudgeLeft;
	public static KeyMapping nudgeRight;
	public static KeyMapping nudgeUp;
	public static KeyMapping nudgeDown;
	public static KeyMapping slowFly;
	public static KeyMapping cursor;
	public static KeyMapping settings;
	public static KeyMapping cut;
	public static KeyMapping undo;
	public static KeyMapping redo;
	public static KeyMapping run;
	public static KeyMapping probe;
	public static KeyMapping power;
	public static KeyMapping runPause;
	public static KeyMapping runStep;
	public static KeyMapping runFaster;
	public static KeyMapping runSlower;

	private static KeyMapping key(String name, int glfwKey) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.redstonelab." + name, InputConstants.Type.KEYSYM, glfwKey, CATEGORY));
	}

	/** Every Redstone Lab key, in the order the Hotkeys page lists them. */
	public static java.util.List<KeyMapping> all() {
		return java.util.List.of(freeCam, cursor, toolPlace, toolSelect, probe, rotate, flip, mirror, grab, confirm, cancel, fill, clear,
				nudgeForward, nudgeBack, nudgeLeft, nudgeRight, nudgeUp, nudgeDown, slowFly, cut, undo, redo,
				run, runPause, runStep, runFaster, runSlower, power, settings);
	}

	public static void register() {
		freeCam = key("free_cam", GLFW.GLFW_KEY_C);
		toolSelect = key("tool_select", GLFW.GLFW_KEY_B);
		toolPlace = key("tool_place", GLFW.GLFW_KEY_N);
		rotate = key("rotate", GLFW.GLFW_KEY_R);
		flip = key("flip", GLFW.GLFW_KEY_V);
		mirror = key("mirror", GLFW.GLFW_KEY_M);
		grab = key("grab", GLFW.GLFW_KEY_G);
		confirm = key("confirm", GLFW.GLFW_KEY_ENTER);
		cancel = key("cancel", GLFW.GLFW_KEY_BACKSPACE);
		fill = key("fill", GLFW.GLFW_KEY_K);
		clear = key("clear", GLFW.GLFW_KEY_DELETE);
		nudgeForward = key("nudge_forward", GLFW.GLFW_KEY_UP);
		nudgeBack = key("nudge_back", GLFW.GLFW_KEY_DOWN);
		nudgeLeft = key("nudge_left", GLFW.GLFW_KEY_LEFT);
		nudgeRight = key("nudge_right", GLFW.GLFW_KEY_RIGHT);
		nudgeUp = key("nudge_up", GLFW.GLFW_KEY_PAGE_UP);
		nudgeDown = key("nudge_down", GLFW.GLFW_KEY_PAGE_DOWN);
		slowFly = key("slow_fly", GLFW.GLFW_KEY_TAB);
		cursor = key("cursor", GLFW.GLFW_KEY_LEFT_ALT);
		settings = key("settings", GLFW.GLFW_KEY_UNKNOWN);
		cut = key("cut", GLFW.GLFW_KEY_X);
		undo = key("undo", GLFW.GLFW_KEY_Z);
		redo = key("redo", GLFW.GLFW_KEY_Y);
		run = key("run", GLFW.GLFW_KEY_U);
		probe = key("probe", GLFW.GLFW_KEY_O);
		power = key("power_overlay", GLFW.GLFW_KEY_I);
		runPause = key("run_pause", GLFW.GLFW_KEY_COMMA);
		runStep = key("run_step", GLFW.GLFW_KEY_PERIOD);
		runFaster = key("run_faster", GLFW.GLFW_KEY_RIGHT_BRACKET);
		runSlower = key("run_slower", GLFW.GLFW_KEY_LEFT_BRACKET);
	}
}
