package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The header bar across the top of the screen in free cam (like Blender's): tools, editing, Run controls, view.
 * Hold Alt to get a mouse cursor and click it; hovering a button says what it does and which key does the same.
 */
public final class LabToolbar {
	private LabToolbar() {
	}

	public static final int HEIGHT = 16;

	record Button(String label, String tip, BooleanSupplier active, BooleanSupplier enabled, Runnable action, boolean gapBefore) {
	}

	record Placed(Button button, int x, int y, int w, int h) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private static void warp(String choice) {
		long ticks = switch (choice) {
			case "10 min" -> Warp.HOUR / 6;
			case "1 h" -> Warp.HOUR;
			case "8 h" -> Warp.HOUR * 8;
			case "24 h" -> Warp.HOUR * 24;
			case "3 days" -> Warp.HOUR * 72;
			default -> Warp.HOUR * 168;
		};
		Minecraft.getInstance().gui.setScreen(null);
		Warp.warpTo(ticks);
	}

	private static final BooleanSupplier NEVER = () -> false;
	private static final BooleanSupplier ALWAYS = () -> true;

	private static List<Placed> placed = new ArrayList<>();

	private static void open(net.minecraft.client.gui.screens.Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}

	/** Top row: tools, files and editing, Run, view. */
	private static List<Button> mainRow() {
		List<Button> b = new ArrayList<>();
		b.add(new Button("Place", "Place tool: right click places, left click removes · N", () -> Editor.tool == Editor.Tool.PLACE && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.PLACE), false));
		b.add(new Button("Select", "Select tool: left click corner 1, right click corner 2 · B", () -> Editor.tool == Editor.Tool.SELECT && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.SELECT), false));
		b.add(new Button("Probe", "Probe tool: click a chest or hopper to count its items during Run · O", () -> Editor.tool == Editor.Tool.PROBE && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.PROBE), false));

		b.add(new Button("Import…", "Load a .litematic from the schematics folder into a paste", NEVER, ALWAYS,
				() -> open(new LabSchematicBrowser(LabSchematicBrowser.Mode.LOAD)), true));
		b.add(new Button("Paste", "Paste the clipboard with a preview · Ctrl+V", () -> Editor.pasting, () -> Editor.clipboard != null, Editor::startPaste, false));
		b.add(new Button("Undo", "Undo · Ctrl+Z", NEVER, ALWAYS, WorldEdits::undo, false));
		b.add(new Button("Redo", "Redo · Ctrl+Y", NEVER, ALWAYS, WorldEdits::redo, false));

		boolean running = RunMode.isRunning();
		b.add(new Button(running ? "■ Stop" : "▶ Run", running ? "Stop and put everything back · U" : "Run: time starts, everything is saved first · U",
				RunMode::isRunning, ALWAYS, RunMode::toggle, true));
		b.add(new Button(RunMode.isPaused() ? "Resume" : "Pause", "Pause or resume the run · ,", RunMode::isPaused, RunMode::isRunning, RunMode::togglePause, false));
		b.add(new Button("Step", "Step one tick (changed blocks get a yellow outline) · .", NEVER, RunMode::isRunning, () -> RunMode.step(1), false));
		b.add(new Button("−", "Slower · [", NEVER, RunMode::isRunning, RunMode::slower, false));
		b.add(new Button(running ? RunMode.speedLabel() : "1×", "Run speed", NEVER, NEVER, () -> {
		}, false));
		b.add(new Button("+", "Faster · ]", NEVER, RunMode::isRunning, RunMode::faster, false));
		b.add(new Button("Warp…", "Run flat out until a set amount of AFK time has passed, then pause and show the rates", Warp::toTarget, ALWAYS,
				() -> open(new LabListScreen("Warp: AFK time to simulate", () -> java.util.List.of("10 min", "1 h", "8 h", "24 h", "3 days", "7 days"),
						LabToolbar::warp, "")), false));

		b.add(new Button("Power", "Power overlay: redstone signal strength · I", () -> PowerOverlay.enabled, ALWAYS, PowerOverlay::toggle, true));
		b.add(new Button("⚙", "Settings: speeds, colours, keys, panels", NEVER, ALWAYS, () -> open(new LabSettingsScreen()), false));
		b.add(new Button("Exit", "Leave free cam · C", NEVER, ALWAYS, () -> {
			FreeCam.disable();
			RunMode.syncFreeze();
		}, false));
		return b;
	}

	/** Second row: what the current tool (or the paste) can do. */
	private static List<Button> contextRow() {
		List<Button> b = new ArrayList<>();
		BooleanSupplier sel = Editor::hasSelection;
		if (Editor.pasting) {
			b.add(new Button("Place here", "Place the paste · Enter or right click", NEVER, ALWAYS, Editor::placePaste, false));
			b.add(new Button(Editor.grabbed ? "Follow cursor" : "Hold still", "Hold the paste in place, then nudge with arrows · G", () -> Editor.grabbed, ALWAYS,
					() -> Editor.grabbed = !Editor.grabbed, false));
			b.add(new Button("Rotate", "Turn the paste 90° · R", NEVER, ALWAYS, () -> Editor.rotate(false), false));
			b.add(new Button("Mirror", "Mirror the paste · M", NEVER, ALWAYS, () -> {
				if (Editor.clipboard != null) Editor.clipboard = Editor.clipboard.mirrorX();
			}, false));
			b.add(new Button("Materials…", "What you need to build this paste", NEVER, ALWAYS, LabToolbar::openMaterials, true));
			b.add(new Button("Cancel", "Cancel the paste · Backspace", NEVER, ALWAYS, Editor::cancel, true));
		} else if (Editor.tool == Editor.Tool.SELECT) {
			b.add(new Button("Copy", "Copy the selection · Ctrl+C", NEVER, sel, () -> Editor.copy(false), false));
			b.add(new Button("Cut", "Cut the selection · Ctrl+X", NEVER, sel, () -> Editor.copy(true), false));
			b.add(new Button("Fill", "Fill with the held block · K", NEVER, sel, Editor::fillSelection, false));
			b.add(new Button("Clear", "Remove every block in the selection · Delete", NEVER, sel, Editor::clearSelection, false));
			b.add(new Button("Biome…", "Paint a biome on the selection (4×4×4 cells)", NEVER, sel,
					() -> open(new LabListScreen("Biome for the selection", LabToolbar::biomeNames, LabActions::setBiome, "No biomes")), true));
			b.add(new Button("Materials…", "What you need to build the selection", NEVER, sel, LabToolbar::openMaterials, false));
			b.add(new Button("Export…", "Save the selection as a .litematic file", NEVER, sel, () -> open(new LabSchematicBrowser(LabSchematicBrowser.Mode.SAVE)), false));
			b.add(new Button("Deselect", "Clear the selection · Backspace", NEVER, sel, () -> {
				Editor.corner1 = null;
				Editor.corner2 = null;
			}, true));
		} else if (Editor.tool == Editor.Tool.PROBE) {
			b.add(new Button("Drop counter", "Count items landing in the selection during Run", NEVER, sel,
					() -> Probes.toggleZone(Editor.selMin(), Editor.selMax()), false));
			b.add(new Button("Clear probes", "Remove every probe and drop counter", NEVER, () -> !Probes.all().isEmpty(), () -> {
				Probes.clear();
				LabHud.toast("All probes removed");
			}, false));
		} else {
			net.minecraft.world.level.block.Block held = Editor.heldBlock();
			BooleanSupplier hasBlock = () -> Editor.heldBlock() != null;
			b.add(new Button("Plane ▲", "Work plane up: where blocks go when you point at nothing · PgUp or Alt+scroll", NEVER, ALWAYS, () -> Editor.movePlane(1), false));
			b.add(new Button("Plane ▼", "Work plane down · PgDn or Alt+scroll", NEVER, ALWAYS, () -> Editor.movePlane(-1), false));
			b.add(new Button("Plane to feet", "Put the work plane back at your player's feet", NEVER, ALWAYS, () -> {
				Editor.planeY = Integer.MIN_VALUE;
				Editor.movePlane(0);
			}, false));
			b.add(new Button("Rotate", "Choose the held block's facing yourself · R (Shift+R back)", NEVER, hasBlock, () -> Editor.rotate(false), true));
			b.add(new Button("Flip", "Top or bottom half (slabs, stairs, trapdoors) · V", NEVER, hasBlock, Editor::flip, false));
			if (held != null) {
				boolean custom = Editor.hasFacingOverride(held);
				b.add(new Button(custom ? "Facing " + Editor.facingFor(held).getSerializedName() + (Editor.topFor(held) ? ", top" : "") + "  ✕" : "Facing: auto",
						custom ? "Click to go back to auto facing (decided by where you aim, like by hand)" : "Faces the way it would by hand. Rotate to choose yourself",
						NEVER, () -> custom, () -> Editor.clearFacingOverride(held), false));
			}
		}
		return b;
	}

	private static List<String> biomeNames() {
		List<String> out = new ArrayList<>();
		for (String id : BiomeZones.ids()) out.add(id.replace("minecraft:", ""));
		return out;
	}

	private static void openMaterials() {
		Clipboard c = LabActions.materialsSource();
		if (c == null) {
			LabHud.toast("Select an area or start a paste first");
			return;
		}
		open(new LabMaterialsScreen(c));
	}

	private static void setTool(Editor.Tool tool) {
		if (Editor.pasting) Editor.cancel();
		Editor.tool = tool;
	}

	private static final int BTN_HOVER = 0xFF323743;
	private static final int DISABLED = 0xFF6A6E78;

	public static final int ROW2 = 14;

	/** Total height of both rows. */
	public static int totalHeight() {
		return HEIGHT + ROW2;
	}

	/** Draws both rows; mouse coordinates (in lab units) highlight the hovered button, or -1 when the cursor is hidden. */
	static void draw(GuiGraphicsExtractor g, Font font, int screenW, double mouseX, double mouseY) {
		List<Placed> out = new ArrayList<>();
		g.fill(0, 0, screenW, HEIGHT + ROW2, LabConfig.C_BAR.get());
		g.fill(0, HEIGHT - 1, screenW, HEIGHT, 0xFF2A2E36);
		g.fill(0, HEIGHT + ROW2 - 1, screenW, HEIGHT + ROW2, 0xFF2A2E36);
		String title = "Redstone Lab";
		g.text(font, title, 5, 4, 0xFF8FB4FF);
		Placed hovered = row(g, font, mainRow(), 5 + font.width(title) + 10, 2, HEIGHT - 4, mouseX, mouseY, out);

		String ctx = Editor.pasting ? "Paste" : Editor.tool.label;
		g.text(font, ctx, 5, HEIGHT + 3, 0xFF8E96A3);
		Placed h2 = row(g, font, contextRow(), 5 + font.width(title) + 10, HEIGHT + 1, ROW2 - 3, mouseX, mouseY, out);
		if (h2 != null) hovered = h2;

		String mode = RunMode.isRunning() ? "Run" : "Edit · frozen";
		int mw = font.width(mode);
		g.text(font, mode, screenW - mw - 6, 4, RunMode.isRunning() ? 0xFFE5484D : 0xFF7FD39A);
		placed = out;

		if (hovered != null && LabConfig.TOOLTIPS.get()) {
			String tip = hovered.button().tip();
			int tw = font.width(tip) + 8;
			int tx = Math.min(Math.max(2, hovered.x()), screenW - tw - 2);
			int ty = HEIGHT + ROW2 + 2;
			g.fill(tx, ty, tx + tw, ty + 13, 0xF0101216);
			g.outline(tx, ty, tw, 13, 0xFF3A3F4A);
			g.text(font, tip, tx + 4, ty + 3, LabConfig.C_TEXT.get());
		}
	}

	private static Placed row(GuiGraphicsExtractor g, Font font, List<Button> buttons, int x, int y, int h, double mouseX, double mouseY, List<Placed> out) {
		Placed hovered = null;
		for (Button b : buttons) {
			if (b.gapBefore()) {
				g.fill(x + 2, y + 1, x + 3, y + h - 1, 0xFF3A3F4A);
				x += 7;
			}
			int w = font.width(b.label()) + 10;
			Placed p = new Placed(b, x, y, w, h);
			boolean enabled = b.enabled().getAsBoolean();
			boolean active = b.active().getAsBoolean();
			boolean label = b.enabled() == NEVER && !active;
			boolean hover = enabled && p.contains(mouseX, mouseY);
			if (hover) hovered = p;
			if (!label) g.fill(p.x(), p.y(), p.x() + w, p.y() + h, active ? LabConfig.C_ACCENT.get() : hover ? BTN_HOVER : LabConfig.C_BUTTON.get());
			g.text(font, b.label(), x + 5, y + (h - 8) / 2, enabled || active || label ? LabConfig.C_TEXT.get() : DISABLED);
			out.add(p);
			x += w + 2;
		}
		return hovered;
	}

	/** A click from the Alt cursor screen, in lab units. Returns true when it hit a button. */
	static boolean click(double mx, double my) {
		for (Placed p : placed) {
			if (p.contains(mx, my) && p.button().enabled().getAsBoolean()) {
				p.button().action().run();
				return true;
			}
		}
		return false;
	}

	/** Center of the button whose label starts with the given text, in GUI units (for tests). Null when not shown. */
	public static double[] center(String labelStart) {
		for (Placed p : placed) {
			if (p.button().label().startsWith(labelStart)) {
				float s = LabConfig.hudScale;
				return new double[]{(p.x() + p.w() / 2.0) * s, (p.y() + p.h() / 2.0) * s};
			}
		}
		return null;
	}

	static boolean isOver(double mx, double my) {
		return my < HEIGHT + ROW2;
	}

	/** Alt in free cam: show a mouse cursor for the lab's panels (camera stops turning until Alt is released). */
	public static void clientTick(Minecraft mc) {
		if (!FreeCam.isActive() || mc.player == null) return;
		if (LabInput.alt(mc) && mc.gui.screen() == null) {
			mc.gui.setScreen(new LabCursorScreen());
		}
	}
}
