package dev.redstonelab;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Every setting, grouped in pages like Litematica's and Tweakeroo's config screens. Saved in
 * config/redstonelab.properties. Key bindings live in Minecraft's options as usual and are edited on the Hotkeys page.
 */
public final class LabConfig {
	private LabConfig() {
	}

	/** Declared first: the options below add themselves to it as they are created. */
	public static final List<Opt> ALL = new ArrayList<>();

	public enum Page {
		GENERAL("General"), FREE_CAM("Free cam"), BUILDING("Building"), RUN("Run & tools"), COLORS("Colors"), PANELS("Panels"), HOTKEYS("Hotkeys");

		public final String title;

		Page(String title) {
			this.title = title;
		}
	}

	public abstract static sealed class Opt permits Bool, Num, Color {
		public final String key, label, help;
		public final Page page;

		Opt(Page page, String key, String label, String help) {
			this.page = page;
			this.key = key;
			this.label = label;
			this.help = help;
			ALL.add(this);
		}

		public abstract boolean isDefault();

		public abstract void reset();

		abstract String write();

		abstract void read(String s);
	}

	public static final class Bool extends Opt {
		private final boolean def;
		private boolean value;

		Bool(Page page, String key, String label, String help, boolean def) {
			super(page, key, label, help);
			this.def = def;
			this.value = def;
		}

		public boolean get() {
			return value;
		}

		public void set(boolean v) {
			value = v;
		}

		public void toggle() {
			value = !value;
		}

		@Override
		public boolean isDefault() {
			return value == def;
		}

		@Override
		public void reset() {
			value = def;
		}

		@Override
		String write() {
			return Boolean.toString(value);
		}

		@Override
		void read(String s) {
			value = Boolean.parseBoolean(s.trim());
		}
	}

	public static final class Num extends Opt {
		public final double def, min, max, step;
		public final String unit;
		private double value;

		Num(Page page, String key, String label, String help, double def, double min, double max, double step, String unit) {
			super(page, key, label, help);
			this.def = def;
			this.min = min;
			this.max = max;
			this.step = step;
			this.unit = unit;
			this.value = def;
		}

		public double get() {
			return value;
		}

		public float getF() {
			return (float) value;
		}

		public int getInt() {
			return (int) Math.round(value);
		}

		public void set(double v) {
			double snapped = Math.round(v / step) * step;
			value = Math.max(min, Math.min(max, Math.round(snapped * 1000) / 1000.0));
		}

		/** 0..1 position along the slider. */
		public double fraction() {
			return (value - min) / (max - min);
		}

		public String display() {
			boolean whole = step >= 1 && Math.abs(value - Math.round(value)) < 1e-9;
			String n = whole ? Long.toString(Math.round(value)) : String.format(Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", value);
			return unit.isEmpty() ? n : n + " " + unit;
		}

		@Override
		public boolean isDefault() {
			return Math.abs(value - def) < 1e-9;
		}

		@Override
		public void reset() {
			value = def;
		}

		@Override
		String write() {
			return Double.toString(value);
		}

		@Override
		void read(String s) {
			set(Double.parseDouble(s.trim()));
		}
	}

	public static final class Color extends Opt {
		private final int def;
		private int value;

		Color(Page page, String key, String label, String help, int def) {
			super(page, key, label, help);
			this.def = def;
			this.value = def;
		}

		/** ARGB. */
		public int get() {
			return value;
		}

		public void set(int argb) {
			value = argb;
		}

		/** Same colour with another opacity (0..1). */
		public int withAlpha(float a) {
			return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (value & 0xFFFFFF);
		}

		public float alpha() {
			return (value >>> 24) / 255f;
		}

		public String hex() {
			return String.format(Locale.ROOT, "%08X", value);
		}

		/** Accepts RRGGBB or AARRGGBB, with or without #. Returns false when it can't read it. */
		public boolean setHex(String s) {
			String h = s.trim().replace("#", "").replace("0x", "");
			try {
				if (h.length() == 6) {
					value = 0xFF000000 | Integer.parseUnsignedInt(h, 16);
					return true;
				}
				if (h.length() == 8) {
					value = (int) Long.parseLong(h, 16);
					return true;
				}
			} catch (NumberFormatException ignored) {
			}
			return false;
		}

		@Override
		public boolean isDefault() {
			return value == def;
		}

		@Override
		public void reset() {
			value = def;
		}

		@Override
		String write() {
			return hex();
		}

		@Override
		void read(String s) {
			setHex(s);
		}
	}

	private static Bool bool(Page p, String key, String label, String help, boolean def) {
		return new Bool(p, key, label, help, def);
	}

	private static Num num(Page p, String key, String label, String help, double def, double min, double max, double step, String unit) {
		return new Num(p, key, label, help, def, min, max, step, unit);
	}

	private static Color color(Page p, String key, String label, String help, int def) {
		return new Color(p, key, label, help, def);
	}

	// ---------------------------------------------------------------- General
	public static final Bool FREEZE_IN_EDIT = bool(Page.GENERAL, "freezeInEdit", "Freeze time while editing",
			"In free cam (Edit) the world stands still until you press Run.", true);
	public static final Bool TOASTS = bool(Page.GENERAL, "toasts", "Messages",
			"Short messages at the bottom of the screen (\"Copied 12 blocks\").", true);
	public static final Bool TOOLTIPS = bool(Page.GENERAL, "tooltips", "Button tooltips",
			"Hovering a header bar button says what it does and its key.", true);
	public static final Bool HINTS = bool(Page.GENERAL, "hints", "Key hints",
			"The small key chips in the bottom right corner.", true);

	// ---------------------------------------------------------------- Free cam
	public static final Num FLY_SPEED = num(Page.FREE_CAM, "flySpeed", "Fly speed",
			"Normal free cam speed.", 10, 1, 60, 1, "blocks/s");
	public static final Num FLY_SPEED_FAST = num(Page.FREE_CAM, "flySpeedFast", "Fast fly speed",
			"While holding Sprint (Ctrl by default).", 35, 2, 200, 1, "blocks/s");
	public static final Num FLY_SPEED_SLOW = num(Page.FREE_CAM, "flySpeedSlow", "Slow fly speed",
			"While holding the Slow fly key (Tab by default): for lining up details.", 2.5, 0.5, 10, 0.5, "blocks/s");
	public static final Bool HIDE_HAND = bool(Page.FREE_CAM, "hideHand", "Hide hand",
			"Don't draw the player's hand in free cam.", true);
	public static final Bool START_AT_PLAYER = bool(Page.FREE_CAM, "startAtPlayer", "Start at the player's eyes",
			"Off: free cam starts where you left it last time.", true);

	// ---------------------------------------------------------------- Building
	public static final Num REACH = num(Page.BUILDING, "reach", "Reach",
			"How far the cursor reaches from the camera.", 128, 8, 512, 8, "blocks");
	public static final Num REPEAT_DELAY = num(Page.BUILDING, "repeatDelay", "Hold to place / remove",
			"Holding a mouse button keeps placing or removing, every this many ticks (creative uses 4).", 4, 1, 20, 1, "ticks");
	public static final Bool RIGHT_CLICK_USES = bool(Page.BUILDING, "rightClickUses", "Right click uses blocks",
			"Like creative: right click opens chests, flicks levers, sets repeaters. Ctrl + right click always places.", true);
	public static final Bool PLANE_FOLLOWS = bool(Page.BUILDING, "planeFollows", "Work plane follows placed blocks",
			"After you place a block, the work plane moves to its height, so you keep building on that layer.", true);
	public static final Bool SHOW_GRID = bool(Page.BUILDING, "showGrid", "Show work plane grid",
			"The grid where blocks go when the cursor points at nothing.", true);
	public static final Num GRID_RADIUS = num(Page.BUILDING, "gridRadius", "Grid size",
			"How far the work plane grid reaches around the cursor.", 8, 2, 32, 1, "blocks");
	public static final Bool REMEMBER_FACING = bool(Page.BUILDING, "rememberFacing", "Remember facing per block",
			"Rotate a piston once and the next piston faces the same way. Off: blocks face away from the camera.", true);
	public static final Num MAX_EDIT = num(Page.BUILDING, "maxEdit", "Largest copy / fill",
			"Selections bigger than this are refused, so a misclick can't freeze the game.", 262144, 4096, 2097152, 4096, "blocks");

	// ---------------------------------------------------------------- Run & tools
	public static final Bool REVERT_ON_STOP = bool(Page.RUN, "revertOnStop", "Revert when Run stops",
			"Stopping puts the world back exactly as it was when Run started. Off: keep what the run made.", true);
	public static final Num RUN_RADIUS = num(Page.RUN, "runRadius", "Run area without a selection",
			"With nothing selected, Run saves this far around the camera.", 32, 8, 128, 8, "blocks");
	public static final Num POWER_RADIUS = num(Page.RUN, "powerRadius", "Power overlay reach",
			"How far around the camera the power overlay shows signal strengths.", 12, 4, 32, 1, "blocks");
	public static final Bool WARP_ONLY_AREA = bool(Page.RUN, "warpOnlyArea", "Warp: only simulate the farm",
			"Above 1x, only chunks around the run area tick: the rest of the world waits. Much faster in big worlds.", true);
	public static final Bool WARP_DELETE_COUNTED = bool(Page.RUN, "warpDeleteCounted", "Drop counters delete what they count",
			"Items are removed once counted, so thousands of items don't pile up and slow the run down.", true);
	public static final Bool WARP_LOW_FPS = bool(Page.RUN, "warpLowFps", "Warp: low frame rate",
			"Above 1x the screen is drawn at 15 FPS so the CPU goes to the farm. Autosave is always paused while warping.", true);
	public static final Bool STEP_OUTLINE = bool(Page.RUN, "stepOutline", "Outline changes after a step",
			"Yellow outline on every block a tick step changed.", true);

	// ---------------------------------------------------------------- Colors
	public static final Color C_CURSOR = color(Page.COLORS, "colorCursor", "Place cursor", "Where the next block goes.", 0xE64FD1C4);
	public static final Color C_REMOVE = color(Page.COLORS, "colorRemove", "Block under the cursor", "The block a left click removes.", 0xE6E64D4D);
	public static final Color C_SELECTION = color(Page.COLORS, "colorSelection", "Selection box", "Edges of the selection.", 0xD9FFFFFF);
	public static final Color C_CORNER1 = color(Page.COLORS, "colorCorner1", "Corner 1", "Left click corner (Litematica: red).", 0xFFFF4545);
	public static final Color C_CORNER2 = color(Page.COLORS, "colorCorner2", "Corner 2", "Right click corner (Litematica: blue).", 0xFF4D8CFF);
	public static final Color C_HOLOGRAM = color(Page.COLORS, "colorHologram", "Paste overlay", "Tint and outline on every block of a paste.", 0x8C8CD9FF);
	public static final Num HOLOGRAM_OPACITY = num(Page.COLORS, "hologramOpacity", "Paste block opacity",
			"How solid the see-through blocks of a paste look.", 60, 10, 100, 5, "%");
	public static final Color C_GRID = color(Page.COLORS, "colorGrid", "Work plane grid", "", 0x38FFFFFF);
	public static final Color C_POWERED = color(Page.COLORS, "colorPowered", "Powered block tint", "Power overlay: blocks that carry power.", 0x50E5484D);
	public static final Color C_ACTIVE = color(Page.COLORS, "colorActive", "Active component outline", "Power overlay: lit torches, open repeaters, extended pistons.", 0xF0FF9A26);
	public static final Color C_CHANGED = color(Page.COLORS, "colorChanged", "Step outline", "Blocks that changed in the last tick step.", 0xFFFFD61A);
	public static final Color C_PROBE = color(Page.COLORS, "colorProbe", "Probes", "", 0xF2FF9926);
	public static final Color C_DROP_COUNTER = color(Page.COLORS, "colorDropCounter", "Drop counters", "", 0xE6ED94B0);
	public static final Color C_SOURCE = color(Page.COLORS, "colorSource", "Infinite sources", "", 0xF259D973);
	public static final Color C_RUN_AREA = color(Page.COLORS, "colorRunArea", "Run area", "The box Run saves and puts back.", 0xD9E6474D);
	public static final Color C_KEEP = color(Page.COLORS, "colorKeep", "Kept blocks", "Blocks marked to keep their state after Run.", 0xE6F5BF4A);

	// ---------------------------------------------------------------- Panels
	public static final Num HUD_SCALE = num(Page.PANELS, "hudScale", "Panel size",
			"Size of the lab's bar, panels and text on top of Minecraft's GUI scale.", 1.0, 0.5, 2.0, 0.1, "×");
	public static final Color C_BAR = color(Page.PANELS, "colorBar", "Header bar", "", 0xE0141619);
	public static final Color C_PANEL = color(Page.PANELS, "colorPanel", "Panel background", "", 0xE0181A1F);
	public static final Color C_BUTTON = color(Page.PANELS, "colorButton", "Buttons", "", 0xFF24272E);
	public static final Color C_ACCENT = color(Page.PANELS, "colorAccent", "Accent", "Active tool, selected page, sliders.", 0xFF3D7BF2);
	public static final Color C_TEXT = color(Page.PANELS, "colorText", "Text", "", 0xFFE8E8EA);
	public static final Color C_MUTED = color(Page.PANELS, "colorMuted", "Secondary text", "", 0xFFA0A0A8);
	public static final Bool SHOW_STATUS = bool(Page.PANELS, "showStatus", "Status panel", "Tool, cursor, biome, plane, speed (top left).", true);
	public static final Bool SHOW_HOTBAR = bool(Page.PANELS, "showHotbar", "Hotbar in free cam", "", true);

	/** Kept for older code: same as {@link #HUD_SCALE}. */
	public static float hudScale = 1.0f;

	public static List<Opt> on(Page page) {
		List<Opt> out = new ArrayList<>();
		for (Opt o : ALL) if (o.page == page) out.add(o);
		return out;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("redstonelab.properties");
	}

	public static void load() {
		Path f = file();
		if (Files.exists(f)) {
			Properties p = new Properties();
			try (Reader r = Files.newBufferedReader(f)) {
				p.load(r);
				for (Opt o : ALL) {
					String v = p.getProperty(o.key);
					if (v == null) continue;
					try {
						o.read(v);
					} catch (RuntimeException ignored) {
						o.reset();
					}
				}
			} catch (IOException ignored) {
			}
		}
		changed();
	}

	public static void save() {
		changed();
		Properties p = new Properties();
		for (Opt o : ALL) p.setProperty(o.key, o.write());
		try (Writer w = Files.newBufferedWriter(file())) {
			p.store(w, "Redstone Lab settings (also editable in game: the gear button in free cam)");
		} catch (IOException ignored) {
		}
	}

	/** Copies values that older code reads as plain fields. */
	public static void changed() {
		hudScale = HUD_SCALE.getF();
	}
}
