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

	private static final BooleanSupplier NEVER = () -> false;
	private static final BooleanSupplier ALWAYS = () -> true;

	private static List<Placed> placed = new ArrayList<>();

	private static List<Button> buttons() {
		List<Button> b = new ArrayList<>();
		b.add(new Button("Place", "Place tool: right click places, left click removes · N", () -> Editor.tool == Editor.Tool.PLACE && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.PLACE), false));
		b.add(new Button("Select", "Select tool: left click corner 1, right click corner 2 · B", () -> Editor.tool == Editor.Tool.SELECT && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.SELECT), false));
		b.add(new Button("Probe", "Probe tool: click a chest or hopper to count its items in Run · O", () -> Editor.tool == Editor.Tool.PROBE && !Editor.pasting, ALWAYS,
				() -> setTool(Editor.Tool.PROBE), false));

		b.add(new Button("Copy", "Copy the selection · Ctrl+C", NEVER, Editor::hasSelection, () -> Editor.copy(false), true));
		b.add(new Button("Cut", "Cut the selection · Ctrl+X", NEVER, Editor::hasSelection, () -> Editor.copy(true), false));
		b.add(new Button("Paste", "Paste with a preview · Ctrl+V", () -> Editor.pasting, () -> Editor.clipboard != null, Editor::startPaste, false));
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

		b.add(new Button("Power", "Power overlay: redstone signal strength · I", () -> PowerOverlay.enabled, ALWAYS, PowerOverlay::toggle, true));
		b.add(new Button("Exit", "Leave free cam · C", NEVER, ALWAYS, () -> {
			FreeCam.disable();
			RunMode.syncFreeze();
		}, false));
		return b;
	}

	private static void setTool(Editor.Tool tool) {
		if (Editor.pasting) Editor.cancel();
		Editor.tool = tool;
	}

	private static final int BAR = 0xE0141619;
	private static final int BTN = 0xFF24272E;
	private static final int BTN_HOVER = 0xFF323743;
	private static final int ACTIVE = 0xFF3D7BF2;
	private static final int TEXT = 0xFFE8E8EA;
	private static final int DISABLED = 0xFF6A6E78;

	/** Draws the bar across the top; mouse coordinates (in lab units) highlight the hovered button, or -1 when the cursor is hidden. */
	static void draw(GuiGraphicsExtractor g, Font font, int screenW, double mouseX, double mouseY) {
		g.fill(0, 0, screenW, HEIGHT, BAR);
		g.fill(0, HEIGHT - 1, screenW, HEIGHT, 0xFF2A2E36);
		String title = "Redstone Lab";
		g.text(font, title, 5, 4, 0xFF8FB4FF);
		int x = 5 + font.width(title) + 10;
		List<Placed> out = new ArrayList<>();
		Placed hovered = null;
		for (Button b : buttons()) {
			if (b.gapBefore()) {
				g.fill(x + 2, 3, x + 3, HEIGHT - 3, 0xFF3A3F4A);
				x += 7;
			}
			int w = font.width(b.label()) + 10;
			Placed p = new Placed(b, x, 2, w, HEIGHT - 4);
			boolean enabled = b.enabled().getAsBoolean();
			boolean active = b.active().getAsBoolean();
			boolean hover = enabled && p.contains(mouseX, mouseY);
			if (hover) hovered = p;
			int bg = active ? ACTIVE : hover ? BTN_HOVER : BTN;
			if (b.enabled() != NEVER || active) g.fill(p.x(), p.y(), p.x() + w, p.y() + p.h(), bg);
			g.text(font, b.label(), x + 5, 5, enabled || active || b.enabled() == NEVER ? TEXT : DISABLED);
			out.add(p);
			x += w + 2;
		}
		String mode = RunMode.isRunning() ? "Run" : "Edit · frozen";
		int mw = font.width(mode);
		if (x + mw + 12 < screenW) g.text(font, mode, screenW - mw - 6, 4, RunMode.isRunning() ? 0xFFE5484D : 0xFF7FD39A);
		placed = out;

		if (hovered != null) {
			String tip = hovered.button().tip();
			int tw = font.width(tip) + 8;
			int tx = Math.min(Math.max(2, hovered.x()), screenW - tw - 2);
			int ty = HEIGHT + 2;
			g.fill(tx, ty, tx + tw, ty + 13, 0xF0101216);
			g.outline(tx, ty, tw, 13, 0xFF3A3F4A);
			g.text(font, tip, tx + 4, ty + 3, TEXT);
		}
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
		return my < HEIGHT;
	}

	/** Alt in free cam: show a mouse cursor for the lab's panels (camera stops turning until Alt is released). */
	public static void clientTick(Minecraft mc) {
		if (!FreeCam.isActive() || mc.player == null) return;
		if (LabInput.alt(mc) && mc.gui.screen() == null) {
			mc.gui.setScreen(new LabCursorScreen());
		}
	}
}
