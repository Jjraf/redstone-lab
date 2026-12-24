package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

/** The on-screen panels: status window top left, key hints bottom right, short messages in the middle. */
public final class LabHud {
	private LabHud() {
	}

	private static final int TITLE = 0xFF2A2D35;

	/** Screen size in the lab's own scaled units (Minecraft's GUI size divided by the lab panel scale). */
	private static int screenW, screenH;

	/** Mouse position in lab units while Alt frees the cursor; -1 when there is no cursor. */
	private static double mouseX = -1, mouseY = -1;

	static void setMouse(int guiX, int guiY) {
		if (guiX < 0) {
			mouseX = -1;
			mouseY = -1;
		} else {
			mouseX = guiX / LabConfig.hudScale;
			mouseY = guiY / LabConfig.hudScale;
		}
	}

	private static int top() {
		return FreeCam.isActive() ? LabToolbar.totalHeight() + 4 : 8;
	}

	private static String toastText = "";
	private static long toastUntil;

	public static void toast(String text) {
		if (!LabConfig.TOASTS.get()) return;
		toastText = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	private static final int RUN = 0xFFE5484D;

	/** Top-center bar while a run is going: state, speed, game time since Run started. */
	private static void runBar(GuiGraphicsExtractor g, Font font) {
		long ticks = RunMode.elapsedTicks();
		long secs = ticks / 20;
		String time = secs >= 3600 ? String.format("%d h %02d min", secs / 3600, (secs / 60) % 60) : String.format("%d:%02d", secs / 60, secs % 60);
		String speed = RunMode.speedLabel() + (RunMode.isFast() && !RunMode.isPaused() && !Warp.realSpeed().isEmpty() ? " (" + Warp.realSpeed() + " real)" : "");
		if (Warp.toTarget()) {
			speed = "Warp " + Warp.targetLabel() + " " + Math.round(Warp.progress() * 100) + "%  ·  " + Warp.realSpeed() + "  ·  " + Warp.timeLeft() + " left";
		}
		String text = (RunMode.isPaused() ? "Paused" : "Running") + "  ·  " + speed + "  ·  " + time + " game time  ·  " + ticks + " ticks"
				+ (RunMode.kept().isEmpty() ? "" : "  ·  keeping " + RunMode.kept().size());
		int w = font.width(text) + 16;
		int x = (screenW - w) / 2;
		int y = screenH - 64;
		g.fill(x, y, x + w, y + 16, LabConfig.C_PANEL.get());
		if (Warp.toTarget()) g.fill(x, y + 14, x + (int) (w * Warp.progress()), y + 16, LabConfig.C_ACCENT.get());
		g.fill(x, y, x + 3, y + 16, RUN);
		g.text(font, text, x + 9, y + 4, LabConfig.C_TEXT.get());
	}

	/** Right side panel: every probe's numbers, live during a run and kept afterwards. */
	private static void stats(GuiGraphicsExtractor g, Font font) {
		boolean limitedSources = InfiniteSources.all().keySet().stream().anyMatch(p -> InfiniteSources.limit(p) >= 0);
		if ((Probes.all().isEmpty() && !limitedSources) || !RunMode.hasStats()) return;
		List<String> lines = new ArrayList<>();
		for (Probes.Probe p : Probes.all()) lines.addAll(Probes.describe(p));
		// How much fuel went in: every source, so output and input sit side by side.
		lines.addAll(InfiniteSources.describe());
		int w = 0;
		for (String l : lines) w = Math.max(w, font.width(l));
		w = Math.min(w + 12, screenW / 2);
		int x = screenW - w - 8, y = top(), rowH = 10;
		int h = 14 + lines.size() * rowH + 4;
		g.fill(x, y, x + w, y + h, LabConfig.C_PANEL.get());
		g.fill(x, y, x + w, y + 13, TITLE);
		g.fill(x, y + 13, x + w, y + 14, 0xFFFF9926);
		g.text(font, "Run stats" + (RunMode.isRunning() ? "  ·  live" : "  ·  last run"), x + 5, y + 3, LabConfig.C_TEXT.get());
		int ry = y + 17;
		for (String l : lines) {
			g.text(font, l, x + 5, ry, l.startsWith("  ") ? (l.contains("backed up") ? 0xFFF8D98A : LabConfig.C_MUTED.get()) : LabConfig.C_TEXT.get());
			ry += rowH;
		}
	}

	/** Key chips for the current tool only: [key] what it does. Small, bottom right. */
	private static void hints(GuiGraphicsExtractor g, Font font) {
		String[][] chips;
		if (Editor.pasting) {
			chips = new String[][]{{"RMB", "place"}, {"G", "hold still"}, {"Arrows", "nudge"}, {"R", "rotate"}, {"M", "mirror"}, {"Bksp", "cancel"}};
		} else if (RunMode.isRunning()) {
			chips = new String[][]{{"U", "stop"}, {",", "pause"}, {".", "step"}, {"[ ]", "speed"}, {"Y", "keep block"}};
		} else if (Editor.tool == Editor.Tool.SELECT) {
			chips = new String[][]{{"LMB", "corner 1"}, {"RMB", "corner 2"}, {"Ctrl+C", "copy"}, {"K", "fill"}, {"Del", "clear"}};
		} else if (Editor.tool == Editor.Tool.PROBE) {
			chips = new String[][]{{"Click", "chest/hopper"}, {"O", "drop counter on selection"}};
		} else {
			chips = new String[][]{{"RMB", "place"}, {"LMB", "remove"}, {"R", "rotate"}, {"Ctrl+RMB", "place on chest"}};
		}
		float s = 0.8f;
		int total = 0;
		for (String[] c : chips) total += font.width(c[0]) + 6 + 3 + font.width(c[1]) + 8;
		String alt = LabKeys.cursor.getTranslatedKeyMessage().getString() + ": tap for mouse";
		total += font.width(alt);
		g.pose().pushMatrix();
		int startX = (int) ((screenW - 6) / s - total);
		int y = (int) ((screenH - 6) / s) - 11;
		g.pose().scale(s);
		int x = startX;
		for (String[] c : chips) {
			int kw = font.width(c[0]) + 6;
			g.fill(x, y, x + kw, y + 11, 0xFF2A2E36);
			g.outline(x, y, kw, 11, 0xFF4A505C);
			g.text(font, c[0], x + 3, y + 2, 0xFFFFFFFF);
			x += kw + 3;
			g.text(font, c[1], x, y + 2, 0xFFC8CCD4);
			x += font.width(c[1]) + 8;
		}
		g.text(font, alt, x, y + 2, 0xFF8FB4FF);
		g.pose().popMatrix();
	}

	/** Minecraft hides its hotbar when the camera isn't your player, so the lab draws its own in free cam. */
	private static void hotbar(GuiGraphicsExtractor g, Font font, Minecraft mc) {
		if (mc.player == null) return;
		var inv = mc.player.getInventory();
		int selected = inv.getSelectedSlot();
		int slot = 20, w = 9 * slot + 2;
		int x = (screenW - w) / 2, y = screenH - slot - 4;
		g.fill(x, y, x + w, y + slot + 2, LabConfig.C_PANEL.get());
		for (int i = 0; i < 9; i++) {
			int sx = x + 1 + i * slot, sy = y + 1;
			if (i == selected) {
				g.fill(sx, sy, sx + slot, sy + slot, 0x553D7BF2);
				g.outline(sx, sy, slot, slot, LabConfig.C_ACCENT.get());
			}
			var stack = inv.getItem(i);
			if (!stack.isEmpty()) {
				g.item(stack, sx + 2, sy + 2);
				g.itemDecorations(font, stack, sx + 2, sy + 2);
			}
		}
		var held = inv.getItem(selected);
		if (!held.isEmpty()) {
			String name = held.getHoverName().getString();
			net.minecraft.world.level.block.Block block = Editor.heldBlock();
			if (block != null) name += Editor.hasFacingOverride(block) ? "  ·  facing " + Editor.facingFor(block).getSerializedName() + (Editor.topFor(block) ? ", top" : "") : "  ·  auto facing";
			int nw = font.width(name);
			g.text(font, name, (screenW - nw) / 2, y - 11, LabConfig.C_TEXT.get());
		}
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		float scale = LabConfig.hudScale;
		screenW = (int) (g.guiWidth() / scale);
		screenH = (int) (g.guiHeight() / scale);
		g.pose().pushMatrix();
		g.pose().scale(scale);
		try {
			draw(g);
		} finally {
			g.pose().popMatrix();
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;

		if (System.currentTimeMillis() < toastUntil) {
			int w = font.width(toastText) + 12;
			int x = (screenW - w) / 2;
			int y = screenH / 2 + 24;
			g.fill(x, y, x + w, y + 16, LabConfig.C_PANEL.get());
			g.text(font, toastText, x + 6, y + 4, LabConfig.C_TEXT.get());
		}

		if (!FreeCam.isActive()) {
			if (RunMode.isRunning()) {
				runBar(g, font);
				stats(g, font);
			}
			return;
		}
		LabToolbar.draw(g, font, screenW, mouseX, mouseY);
		if (RunMode.isRunning()) runBar(g, font);
		stats(g, font);

		List<String[]> rows = new ArrayList<>();
		rows.add(new String[]{"Tool", Editor.tool.label + (Editor.pasting ? "  ·  pasting" + (Editor.grabbed ? " (grabbed)" : "") : "")});
		BlockPos cur = Editor.hitBlock != null ? Editor.hitBlock : Editor.placeCell;
		rows.add(new String[]{"Cursor", cur == null ? "-" : cur.getX() + ", " + cur.getY() + ", " + cur.getZ()});
		if (cur != null) rows.add(new String[]{"Biome", BiomeZones.biomeAt(cur).replace("minecraft:", "")});
		rows.add(new String[]{"Work plane", "Y " + (Editor.planeY == Integer.MIN_VALUE ? "-" : Editor.planeY)});
		if (PowerOverlay.enabled) rows.add(new String[]{"Power", "overlay on (I)"});
		rows.add(new String[]{"Fly speed", String.format(java.util.Locale.ROOT, "%.1f blocks/s", FreeCam.speed)});
		if (Editor.hasSelection()) {
			BlockPos a = Editor.selMin(), b = Editor.selMax();
			rows.add(new String[]{"Selection", (b.getX() - a.getX() + 1) + " × " + (b.getY() - a.getY() + 1) + " × " + (b.getZ() - a.getZ() + 1)});
		}
		if (Editor.clipboard != null) {
			Clipboard c = Editor.clipboard;
			rows.add(new String[]{"Clipboard", c.sizeX() + " × " + c.sizeY() + " × " + c.sizeZ() + "  (" + c.blockCount() + ")"});
		}
		Block held = Editor.heldBlock();
		if (held != null) {
			rows.add(new String[]{"Held", held.getName().getString() + "  ·  " + (Editor.hasFacingOverride(held)
					? Editor.facingFor(held).getSerializedName() + (Editor.topFor(held) ? ", top" : "") : "auto facing")});
		}
		if (!WorldEdits.available()) rows.add(new String[]{"Note", "edits need singleplayer"});

		int x = 8, y = top(), w = 170, rowH = 11;
		int h = rows.size() * rowH + 6;
		if (!LabConfig.SHOW_STATUS.get()) rows.clear();
		if (!rows.isEmpty()) g.fill(x, y, x + w, y + h, LabConfig.C_PANEL.get());
		int ry = y + 4;
		for (String[] r : rows) {
			g.text(font, r[0], x + 5, ry, LabConfig.C_MUTED.get());
			g.text(font, r[1], x + 62, ry, LabConfig.C_TEXT.get());
			ry += rowH;
		}

		if (LabConfig.SHOW_HOTBAR.get()) hotbar(g, font, mc);
		if (LabConfig.HINTS.get()) hints(g, font);
	}
}
