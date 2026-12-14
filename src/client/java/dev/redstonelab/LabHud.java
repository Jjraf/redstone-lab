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

	private static final int PANEL = 0xE0181A1F;
	private static final int TITLE = 0xFF2A2D35;
	private static final int TEXT = 0xFFE8E8EA;
	private static final int MUTED = 0xFFA0A0A8;
	private static final int ACCENT = 0xFF3D7BF2;

	/** Screen size in the lab's own scaled units (Minecraft's GUI size divided by the lab panel scale). */
	private static int screenW, screenH;

	private static String toastText = "";
	private static long toastUntil;

	public static void toast(String text) {
		toastText = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	private static final int RUN = 0xFFE5484D;

	/** Top-center bar while a run is going: state, speed, game time since Run started. */
	private static void runBar(GuiGraphicsExtractor g, Font font) {
		long ticks = RunMode.elapsedTicks();
		long secs = ticks / 20;
		String time = secs >= 3600 ? String.format("%d h %02d min", secs / 3600, (secs / 60) % 60) : String.format("%d:%02d", secs / 60, secs % 60);
		String text = (RunMode.isPaused() ? "Paused" : "Running") + "  ·  " + RunMode.speedLabel() + "  ·  " + time + " game time  ·  " + ticks + " ticks"
				+ (RunMode.kept().isEmpty() ? "" : "  ·  keeping " + RunMode.kept().size());
		int w = font.width(text) + 16;
		int x = (screenW - w) / 2;
		int y = screenH - 64;
		g.fill(x, y, x + w, y + 16, PANEL);
		g.fill(x, y, x + 3, y + 16, RUN);
		g.text(font, text, x + 9, y + 4, TEXT);
	}

	/** Right side panel: every probe's numbers, live during a run and kept afterwards. */
	private static void stats(GuiGraphicsExtractor g, Font font) {
		if (Probes.all().isEmpty() || !RunMode.hasStats()) return;
		List<String> lines = new ArrayList<>();
		for (Probes.Probe p : Probes.all()) lines.addAll(Probes.describe(p));
		int w = 0;
		for (String l : lines) w = Math.max(w, font.width(l));
		w = Math.min(w + 12, screenW / 2);
		int x = screenW - w - 8, y = 8, rowH = 10;
		int h = 14 + lines.size() * rowH + 4;
		g.fill(x, y, x + w, y + h, PANEL);
		g.fill(x, y, x + w, y + 13, TITLE);
		g.fill(x, y + 13, x + w, y + 14, 0xFFFF9926);
		g.text(font, "Run stats" + (RunMode.isRunning() ? "  ·  live" : "  ·  last run"), x + 5, y + 3, TEXT);
		int ry = y + 17;
		for (String l : lines) {
			g.text(font, l, x + 5, ry, l.startsWith("  ") ? (l.contains("backed up") ? 0xFFF8D98A : MUTED) : TEXT);
			ry += rowH;
		}
	}

	/** Minecraft hides its hotbar when the camera isn't your player, so the lab draws its own in free cam. */
	private static void hotbar(GuiGraphicsExtractor g, Font font, Minecraft mc) {
		if (mc.player == null) return;
		var inv = mc.player.getInventory();
		int selected = inv.getSelectedSlot();
		int slot = 20, w = 9 * slot + 2;
		int x = (screenW - w) / 2, y = screenH - slot - 4;
		g.fill(x, y, x + w, y + slot + 2, PANEL);
		for (int i = 0; i < 9; i++) {
			int sx = x + 1 + i * slot, sy = y + 1;
			if (i == selected) {
				g.fill(sx, sy, sx + slot, sy + slot, 0x553D7BF2);
				g.outline(sx, sy, slot, slot, ACCENT);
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
			if (block != null) name += "  ·  facing " + Editor.facingFor(block).getSerializedName() + (Editor.topFor(block) ? ", top" : "");
			int nw = font.width(name);
			g.text(font, name, (screenW - nw) / 2, y - 11, TEXT);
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
			g.fill(x, y, x + w, y + 16, PANEL);
			g.text(font, toastText, x + 6, y + 4, TEXT);
		}

		if (!FreeCam.isActive()) {
			if (RunMode.isRunning()) {
				runBar(g, font);
				stats(g, font);
			}
			return;
		}
		if (RunMode.isRunning()) runBar(g, font);
		stats(g, font);

		List<String[]> rows = new ArrayList<>();
		rows.add(new String[]{"Tool", Editor.tool.label + (Editor.pasting ? "  ·  pasting" + (Editor.grabbed ? " (grabbed)" : "") : "")});
		BlockPos cur = Editor.hitBlock != null ? Editor.hitBlock : Editor.placeCell;
		rows.add(new String[]{"Cursor", cur == null ? "-" : cur.getX() + ", " + cur.getY() + ", " + cur.getZ()});
		if (cur != null) rows.add(new String[]{"Biome", BiomeZones.biomeAt(cur).replace("minecraft:", "")});
		rows.add(new String[]{"Work plane", "Y " + (Editor.planeY == Integer.MIN_VALUE ? "-" : Editor.planeY)});
		if (PowerOverlay.enabled) rows.add(new String[]{"Power", "overlay on (I)"});
		rows.add(new String[]{"Cam speed", String.format("%.1f×", FreeCam.speed)});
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
			rows.add(new String[]{"Held", held.getName().getString() + "  ·  " + Editor.facingFor(held).getSerializedName() + (Editor.topFor(held) ? ", top" : "")});
		}
		if (!WorldEdits.available()) rows.add(new String[]{"Note", "edits need singleplayer"});

		int x = 8, y = 8, w = 210, rowH = 11;
		int h = 14 + rows.size() * rowH + 4;
		g.fill(x, y, x + w, y + h, PANEL);
		g.fill(x, y, x + w, y + 13, TITLE);
		g.fill(x, y + 13, x + w, y + 14, ACCENT);
		g.text(font, "Redstone Lab  ·  " + (RunMode.isRunning() ? "Run" : "Edit · frozen") + "  ·  Free cam", x + 5, y + 3, TEXT);
		int ry = y + 17;
		for (String[] r : rows) {
			g.text(font, r[0], x + 5, ry, MUTED);
			g.text(font, r[1], x + 72, ry, TEXT);
			ry += rowH;
		}

		String hints = RunMode.isRunning()
				? "U stop + revert · , pause · . step · [ ] speed · Y keep · O probe · C player"
				: Editor.pasting
				? "Click/Enter place · G grab · Arrows nudge · R rotate · M mirror · Backspace cancel"
				: Editor.tool == Editor.Tool.SELECT
						? "LMB corner 1 · RMB corner 2 · Ctrl+C copy · Ctrl+X cut · Ctrl+V paste · K fill · Del clear"
						: "RMB place · LMB remove · R rotate · B select · O probe · U run · Ctrl+Z undo · C exit";
		hotbar(g, font, mc);

		int hw = font.width(hints) + 12;
		int hx = screenW - hw - 6;
		int hy = screenH - 22 - (hx < (screenW + 9 * 20) / 2 + 8 ? 30 : 0);
		g.fill(hx, hy, hx + hw, hy + 16, PANEL);
		g.text(font, hints, hx + 6, hy + 4, TEXT);
	}
}
