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

	private static String toastText = "";
	private static long toastUntil;

	public static void toast(String text) {
		toastText = text;
		toastUntil = System.currentTimeMillis() + 2500;
	}

	public static void extract(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;

		if (System.currentTimeMillis() < toastUntil) {
			int w = font.width(toastText) + 12;
			int x = (g.guiWidth() - w) / 2;
			int y = g.guiHeight() / 2 + 24;
			g.fill(x, y, x + w, y + 16, PANEL);
			g.text(font, toastText, x + 6, y + 4, TEXT);
		}

		if (!FreeCam.isActive()) return;

		List<String[]> rows = new ArrayList<>();
		rows.add(new String[]{"Tool", Editor.tool.label + (Editor.pasting ? "  ·  pasting" + (Editor.grabbed ? " (grabbed)" : "") : "")});
		BlockPos cur = Editor.hitBlock != null ? Editor.hitBlock : Editor.placeCell;
		rows.add(new String[]{"Cursor", cur == null ? "-" : cur.getX() + ", " + cur.getY() + ", " + cur.getZ()});
		rows.add(new String[]{"Work plane", "Y " + (Editor.planeY == Integer.MIN_VALUE ? "-" : Editor.planeY)});
		rows.add(new String[]{"Speed", String.format("%.1f×", FreeCam.speed)});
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
		g.text(font, "Redstone Lab  ·  Edit  ·  Free cam", x + 5, y + 3, TEXT);
		int ry = y + 17;
		for (String[] r : rows) {
			g.text(font, r[0], x + 5, ry, MUTED);
			g.text(font, r[1], x + 72, ry, TEXT);
			ry += rowH;
		}

		String hints = Editor.pasting
				? "Click/Enter place · G grab · Arrows nudge · R rotate · M mirror · Backspace cancel"
				: Editor.tool == Editor.Tool.SELECT
						? "LMB corner 1 · RMB corner 2 · Ctrl+C copy · Ctrl+X cut · Ctrl+V paste · K fill · Del clear"
						: "RMB place · LMB remove · R rotate · V flip · B select · Ctrl+Z undo · C exit";
		int hw = font.width(hints) + 12;
		int hx = g.guiWidth() - hw - 6;
		int hy = g.guiHeight() - 22;
		g.fill(hx, hy, hx + hw, hy + 16, PANEL);
		g.text(font, hints, hx + 6, hy + 4, TEXT);
	}
}
