package dev.redstonelab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The schematic browser, laid out like Litematica's: the schematics folder with subfolders, a path bar with root and
 * up, "Create folder", rename and delete on each entry, a details panel, and (when saving) a file name box that saves
 * into the folder you are in. Shift overwrites an existing file, as in Litematica. It remembers the last folder.
 */
public class LabSchematicBrowser extends Screen {
	public enum Mode {
		LOAD, SAVE
	}

	private static @Nullable Path lastDir;

	private final Mode mode;
	private Path dir;
	private List<SchematicFiles.Entry> entries = List.of();
	private SchematicFiles.@Nullable Entry selected;
	private SchematicFiles.@Nullable Info selectedInfo;
	private double scroll;
	private String message = "";
	private boolean messageIsError;

	private EditBox search;
	private @Nullable EditBox fileName;

	/** A small dialog over the browser: new folder, rename, or delete. */
	private enum Dialog {
		NONE, NEW_FOLDER, RENAME, DELETE
	}

	private Dialog dialog = Dialog.NONE;
	private SchematicFiles.@Nullable Entry dialogTarget;
	private @Nullable EditBox dialogBox;

	private static final int ROW = 14;

	private record Hit(int x0, int y0, int x1, int y1, String label, Runnable click, SchematicFiles.@Nullable Entry entry) {
		boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	private final List<Hit> hits = new ArrayList<>();

	public LabSchematicBrowser(Mode mode) {
		super(Component.literal(mode == Mode.LOAD ? "Load schematic" : "Save schematic"));
		this.mode = mode;
		Path root;
		try {
			root = SchematicFiles.folder();
		} catch (IOException e) {
			root = Path.of("schematics");
		}
		dir = lastDir != null && Files.isDirectory(lastDir) && SchematicFiles.inside(lastDir) ? lastDir : root;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---------------------------------------------------------------- layout

	private int x0() {
		return width / 2 - panelW() / 2;
	}

	private int panelW() {
		return Math.min(600, width - 30);
	}

	private int panelH() {
		return Math.min(340, height - 30);
	}

	private int y0() {
		return height / 2 - panelH() / 2;
	}

	private int x1() {
		return x0() + panelW();
	}

	private int y1() {
		return y0() + panelH();
	}

	private int listX1() {
		return x0() + (int) (panelW() * 0.62);
	}

	private int listTop() {
		return y0() + 44;
	}

	private int listBottom() {
		return y1() - 30;
	}

	@Override
	protected void init() {
		String keepSearch = search == null ? "" : search.getValue();
		String keepName = fileName == null ? "" : fileName.getValue();
		search = new EditBox(font, x1() - 128, y0() + 22, 120, 14, Component.literal("Search"));
		search.setHint(Component.literal("Search this folder"));
		search.setValue(keepSearch);
		search.setResponder(s -> scroll = 0);
		addRenderableWidget(search);
		if (mode == Mode.SAVE) {
			fileName = new EditBox(font, x0() + 70, y1() - 23, listX1() - x0() - 76, 16, Component.literal("File name"));
			fileName.setHint(Component.literal("name, like petal_farm"));
			fileName.setMaxLength(80);
			fileName.setValue(keepName);
			addRenderableWidget(fileName);
			setInitialFocus(fileName);
		}
		if (dialogBox != null) addRenderableWidget(dialogBox);
		refresh();
	}

	private void refresh() {
		entries = SchematicFiles.listDir(dir);
		if (selected != null && entries.stream().noneMatch(e -> e.path().equals(selected.path()))) select(null);
		lastDir = dir;
	}

	private List<SchematicFiles.Entry> shown() {
		String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) return entries;
		List<SchematicFiles.Entry> out = new ArrayList<>();
		for (SchematicFiles.Entry e : entries) if (e.name().toLowerCase(Locale.ROOT).contains(q)) out.add(e);
		return out;
	}

	private Path root() {
		try {
			return SchematicFiles.folder();
		} catch (IOException e) {
			return dir;
		}
	}

	// ---------------------------------------------------------------- actions

	/** Opens a folder (double click, path bar, up or root). */
	public void openDir(Path d) {
		if (!SchematicFiles.inside(d) || !Files.isDirectory(d)) return;
		dir = d;
		scroll = 0;
		select(null);
		if (search != null) search.setValue("");
		refresh();
	}

	private void select(SchematicFiles.@Nullable Entry e) {
		selected = e;
		selectedInfo = e != null && !e.folder() ? SchematicFiles.info(e.path()) : null;
		if (e != null && !e.folder() && mode == Mode.SAVE && fileName != null) {
			String n = e.name();
			fileName.setValue(n.substring(0, n.length() - SchematicFiles.EXT.length()));
		}
	}

	private void activate(SchematicFiles.Entry e) {
		if (e.folder()) openDir(e.path());
		else if (mode == Mode.LOAD) load();
		else select(e);
	}

	private void load() {
		if (selected == null || selected.folder()) {
			say("Pick a schematic first", true);
			return;
		}
		if (LabActions.importFile(selected.path())) minecraft.gui.setScreen(null);
	}

	private void save() {
		if (fileName == null) return;
		boolean shift = LabInput.shift(minecraft);
		String error = LabActions.exportSelection(dir, fileName.getValue(), shift);
		if (error != null) {
			say(error, true);
			return;
		}
		minecraft.gui.setScreen(null);
	}

	private void say(String text, boolean error) {
		message = text;
		messageIsError = error;
	}

	private void openDialog(Dialog d, SchematicFiles.@Nullable Entry target) {
		closeDialog();
		dialog = d;
		dialogTarget = target;
		if (d == Dialog.NEW_FOLDER || d == Dialog.RENAME) {
			int w = 200;
			dialogBox = new EditBox(font, width / 2 - w / 2, height / 2 - 6, w, 16, Component.literal("Name"));
			dialogBox.setMaxLength(80);
			if (d == Dialog.RENAME && target != null) {
				String n = target.name();
				dialogBox.setValue(target.folder() ? n : n.substring(0, n.length() - SchematicFiles.EXT.length()));
			}
			addRenderableWidget(dialogBox);
			setFocused(dialogBox);
			dialogBox.setFocused(true);
		}
	}

	private void closeDialog() {
		if (dialogBox != null) removeWidget(dialogBox);
		dialogBox = null;
		dialog = Dialog.NONE;
		dialogTarget = null;
		if (fileName != null) {
			setFocused(fileName);
			fileName.setFocused(true);
		}
	}

	private void confirmDialog() {
		String error = null;
		switch (dialog) {
			case NEW_FOLDER -> {
				String n = dialogBox == null ? "" : dialogBox.getValue().trim();
				error = n.isEmpty() ? "Type a folder name" : SchematicFiles.createFolder(dir, n);
				if (error == null) say("Created folder " + SchematicFiles.safeName(n), false);
			}
			case RENAME -> {
				String n = dialogBox == null ? "" : dialogBox.getValue().trim();
				error = n.isEmpty() || dialogTarget == null ? "Type a name" : SchematicFiles.rename(dialogTarget.path(), n);
				if (error == null) say("Renamed", false);
			}
			case DELETE -> {
				error = dialogTarget == null ? null : SchematicFiles.delete(dialogTarget.path());
				if (error == null && dialogTarget != null) say("Deleted " + dialogTarget.name(), false);
			}
			default -> {
			}
		}
		if (error != null) {
			say(error, true);
			if (dialog == Dialog.DELETE) closeDialog();
			return;
		}
		closeDialog();
		refresh();
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, width, height, 0x80000000);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean enabled, int mx, int my, Runnable click) {
		boolean over = enabled && dialog == Dialog.NONE && mx >= x && mx < x + w && my >= y && my < y + h;
		g.fill(x, y, x + w, y + h, !enabled ? 0xFF1E2026 : over ? LabConfig.C_ACCENT.get() : LabConfig.C_BUTTON.get());
		g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, enabled ? (over ? 0xFFFFFFFF : LabConfig.C_TEXT.get()) : 0xFF5A5E68);
		if (enabled) hits.add(new Hit(x, y, x + w, y + h, label, click, null));
	}

	private static void folderIcon(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y + 1, x + 4, y + 2, 0xFFE0B341);
		g.fill(x, y + 2, x + 9, y + 8, 0xFFE0B341);
		g.fill(x + 1, y + 3, x + 8, y + 7, 0xFFF2CE6B);
	}

	private static void fileIcon(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x + 1, y, x + 8, y + 9, 0xFF6F9BE8);
		g.fill(x + 2, y + 1, x + 7, y + 8, 0xFF9EBDF2);
		g.fill(x + 3, y + 3, x + 6, y + 4, 0xFF3D6BC2);
		g.fill(x + 3, y + 5, x + 6, y + 6, 0xFF3D6BC2);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		hits.clear();
		int x0 = x0(), y0 = y0(), x1 = x1(), y1 = y1();
		int text = LabConfig.C_TEXT.get(), muted = LabConfig.C_MUTED.get(), accent = LabConfig.C_ACCENT.get();
		int mx = dialog == Dialog.NONE ? mouseX : -1, my = dialog == Dialog.NONE ? mouseY : -1;

		g.fill(x0, y0, x1, y1, (Math.max(0xF0, LabConfig.C_PANEL.get() >>> 24) << 24) | (LabConfig.C_PANEL.get() & 0xFFFFFF));
		g.outline(x0, y0, x1 - x0, y1 - y0, 0xFF2A2E36);
		g.text(font, "Redstone Lab", x0 + 8, y0 + 7, 0xFF8FB4FF);
		g.text(font, mode == Mode.LOAD ? "Load schematic" : "Save schematic", x0 + 8 + font.width("Redstone Lab "), y0 + 7, muted);

		// Path bar: root, up, then the folders of the path (each clickable), then Create folder.
		Path root = root();
		int bx = x0 + 6, by = y0 + 22;
		button(g, bx, by, 16, 14, "⌂", !dir.equals(root), mx, my, () -> openDir(root()));
		button(g, bx + 18, by, 16, 14, "↑", !dir.equals(root), mx, my, () -> openDir(dir.getParent()));
		int px = bx + 40;
		List<Path> crumbs = new ArrayList<>();
		for (Path p = dir; p != null && SchematicFiles.inside(p); p = p.getParent()) crumbs.add(0, p);
		int newFolderW = font.width("+ Folder") + 12;
		int pathEnd = x1 - 136 - newFolderW - 6;
		for (int i = 0; i < crumbs.size(); i++) {
			Path c = crumbs.get(i);
			String label = i == 0 ? "schematics" : c.getFileName().toString();
			int w = font.width(label);
			if (px + w > pathEnd) {
				g.text(font, "…", px, by + 3, muted);
				break;
			}
			boolean over = mx >= px && mx < px + w && my >= by && my < by + 14;
			g.text(font, label, px, by + 3, i == crumbs.size() - 1 ? text : over ? accent : muted);
			hits.add(new Hit(px, by, px + w, by + 14, label, () -> openDir(c), null));
			px += w;
			if (i < crumbs.size() - 1) {
				g.text(font, " / ", px, by + 3, 0xFF5A5E68);
				px += font.width(" / ");
			}
		}
		button(g, x1 - 136 - newFolderW, by, newFolderW, 14, "+ Folder", true, mx, my, () -> openDialog(Dialog.NEW_FOLDER, null));

		// The list.
		int lx0 = x0 + 6, lx1 = listX1(), top = listTop(), bottom = listBottom();
		g.fill(lx0, top, lx1, bottom, 0x40000000);
		List<SchematicFiles.Entry> list = shown();
		int content = list.size() * ROW;
		double maxScroll = Math.max(0, content - (bottom - top));
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		g.enableScissor(lx0, top, lx1, bottom);
		SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
		int y = top - (int) scroll;
		for (SchematicFiles.Entry e : list) {
			if (y + ROW > top && y < bottom) {
				boolean visible = my >= top && my < bottom;
				boolean over = visible && mx >= lx0 && mx < lx1 && my >= y && my < y + ROW;
				boolean sel = selected != null && selected.path().equals(e.path());
				if (sel) g.fill(lx0, y, lx1, y + ROW, (accent & 0xFFFFFF) | 0x90000000);
				else if (over) g.fill(lx0, y, lx1, y + ROW, 0x30FFFFFF);
				if (e.folder()) folderIcon(g, lx0 + 4, y + 3);
				else fileIcon(g, lx0 + 4, y + 2);
				String name = e.folder() ? e.name() : e.name().substring(0, e.name().length() - SchematicFiles.EXT.length());
				g.text(font, name, lx0 + 18, y + 3, text);
				int ax = lx1 - 4;
				if (over) {
					// Rename and Delete on the hovered entry.
					int dw = font.width("Delete") + 8, rw = font.width("Rename") + 8;
					ax -= dw;
					SchematicFiles.Entry target = e;
					button(g, ax, y + 1, dw, ROW - 2, "Delete", true, mx, my, () -> openDialog(Dialog.DELETE, target));
					ax -= rw + 2;
					button(g, ax, y + 1, rw, ROW - 2, "Rename", true, mx, my, () -> openDialog(Dialog.RENAME, target));
				} else if (!e.folder()) {
					String d = date.format(new Date(e.modified()));
					g.text(font, d, lx1 - 6 - font.width(d), y + 3, muted);
				}
				// Clickable wherever the row shows, clipped to the list.
				SchematicFiles.Entry target = e;
				hits.add(new Hit(lx0, Math.max(y, top), ax, Math.min(y + ROW, bottom), name, () -> select(target), e));
			}
			y += ROW;
		}
		g.disableScissor();
		if (list.isEmpty()) {
			g.centeredText(font, entries.isEmpty() ? "This folder is empty" : "Nothing matches", (lx0 + lx1) / 2, top + 10, muted);
		}

		// Details.
		int ix = lx1 + 8, iy = top + 2;
		if (selected == null) {
			int folders = 0, files = 0;
			for (SchematicFiles.Entry e : entries) if (e.folder()) folders++; else files++;
			g.text(font, "This folder", ix, iy, text);
			g.text(font, files + (files == 1 ? " schematic" : " schematics"), ix, iy + 14, muted);
			g.text(font, folders + (folders == 1 ? " folder" : " folders"), ix, iy + 26, muted);
			g.textWithWordWrap(font, Component.literal("Double click a folder to open it. Files live in .minecraft/schematics, shared with Litematica."), ix, iy + 46, x1 - ix - 8, muted);
		} else if (selected.folder()) {
			g.text(font, selected.name(), ix, iy, text);
			g.text(font, "Folder · double click to open", ix, iy + 14, muted);
		} else {
			g.text(font, font.plainSubstrByWidth(selected.name(), x1 - ix - 8), ix, iy, text);
			if (selectedInfo != null) {
				SchematicFiles.Info i = selectedInfo;
				String[][] rows = {
						{"Name", i.name()},
						{"Author", i.author()},
						{"Size", i.sx() + " × " + i.sy() + " × " + i.sz()},
						{"Blocks", Integer.toString(i.blocks())},
						{"Regions", Integer.toString(i.regions())},
						{"Modified", i.modified() > 0 ? date.format(new Date(i.modified())) : "-"},
						{"File size", Math.max(1, selected.size() / 1024) + " KB"}};
				int ry = iy + 16;
				for (String[] r : rows) {
					g.text(font, r[0], ix, ry, muted);
					g.text(font, font.plainSubstrByWidth(r[1], x1 - ix - 64), ix + 54, ry, text);
					ry += 12;
				}
				if (!i.description().isEmpty()) g.textWithWordWrap(font, Component.literal(i.description()), ix, ry + 4, x1 - ix - 8, muted);
			} else {
				g.text(font, "Couldn't read this file", ix, iy + 16, 0xFFFF6B6B);
			}
		}

		// Bottom bar.
		int fy = y1 - 24;
		if (mode == Mode.SAVE) {
			g.text(font, "File name", x0 + 8, fy + 4, muted);
			int sw = 56;
			button(g, x1 - sw - 6, fy, sw, 18, "Save", true, mx, my, this::save);
			button(g, x1 - sw * 2 - 10, fy, sw, 18, "Cancel", true, mx, my, this::onClose);
			if (message.isEmpty()) g.text(font, "Saves into the folder above · Shift + Save overwrites", lx1 + 8, fy - 14, muted);
		} else {
			int lw = 56;
			button(g, x1 - lw - 6, fy, lw, 18, "Load", selected != null && !selected.folder(), mx, my, this::load);
			button(g, x1 - lw * 2 - 10, fy, lw, 18, "Cancel", true, mx, my, this::onClose);
			int ow = font.width("Open folder") + 14;
			button(g, x0 + 6, fy, ow, 18, "Open folder", true, mx, my, () -> net.minecraft.util.Util.getPlatform().openPath(dir));
		}
		if (!message.isEmpty()) {
			String m = font.plainSubstrByWidth(message, x1 - lx1 - 14);
			g.text(font, m, lx1 + 8, fy - 14, messageIsError ? 0xFFFF6B6B : 0xFF7BD88F);
		}

		super.extractRenderState(g, mouseX, mouseY, partialTick);

		// Dialog on top.
		if (dialog != Dialog.NONE) {
			hits.clear();
			int dw = 240, dh = dialog == Dialog.DELETE ? 54 : 62;
			int dx = width / 2 - dw / 2, dy = height / 2 - 32;
			g.fill(dx, dy, dx + dw, dy + dh, 0xF8202229);
			g.outline(dx, dy, dw, dh, accent);
			String title = switch (dialog) {
				case NEW_FOLDER -> "New folder in " + (dir.equals(root) ? "schematics" : dir.getFileName());
				case RENAME -> "Rename " + (dialogTarget == null ? "" : dialogTarget.name());
				default -> "Delete " + (dialogTarget == null ? "" : dialogTarget.name()) + "?";
			};
			g.text(font, font.plainSubstrByWidth(title, dw - 16), dx + 8, dy + 8, text);
			if (dialog == Dialog.DELETE && dialogTarget != null && dialogTarget.folder()) {
				g.text(font, "Only empty folders can be deleted", dx + 8, dy + 20, muted);
			}
			int by2 = dy + dh - 22;
			String ok = dialog == Dialog.DELETE ? "Delete" : dialog == Dialog.NEW_FOLDER ? "Create" : "Rename";
			button2(g, dx + dw - 64, by2, 56, 16, ok, mouseX, mouseY, this::confirmDialog);
			button2(g, dx + dw - 124, by2, 56, 16, "Cancel", mouseX, mouseY, this::closeDialog);
		}
	}

	/** A dialog button (active while the dialog is open). */
	private void button2(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int mx, int my, Runnable click) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
		g.fill(x, y, x + w, y + h, over ? LabConfig.C_ACCENT.get() : LabConfig.C_BUTTON.get());
		g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, over ? 0xFFFFFFFF : LabConfig.C_TEXT.get());
		hits.add(new Hit(x, y, x + w, y + h, label, click, null));
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (dialog != Dialog.NONE) {
			if (dialogBox != null && dialogBox.isMouseOver(event.x(), event.y())) return super.mouseClicked(event, doubleClick);
			for (Hit h : hits) {
				if (h.contains(event.x(), event.y())) {
					h.click().run();
					return true;
				}
			}
			return true;
		}
		if (search.isMouseOver(event.x(), event.y()) || fileName != null && fileName.isMouseOver(event.x(), event.y())) {
			return super.mouseClicked(event, doubleClick);
		}
		for (Hit h : hits) {
			if (h.contains(event.x(), event.y())) {
				if (event.button() != 0) return true;
				h.click().run();
				if (doubleClick && h.entry() != null) activate(h.entry());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll -= scrollY * ROW * 2;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (dialog != Dialog.NONE) {
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				confirmDialog();
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				closeDialog();
				return true;
			}
			return super.keyPressed(event);
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			if (mode == Mode.SAVE) save();
			else if (selected != null) activate(selected);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}

	// ---------------------------------------------------------------- for tests

	public Path currentDir() {
		return dir;
	}

	public String message() {
		return message;
	}

	/** Clicks the button or entry with this label, as drawn last frame. */
	public boolean click(String label) {
		for (Hit h : new ArrayList<>(hits)) {
			if (h.label().equals(label)) {
				h.click().run();
				return true;
			}
		}
		return false;
	}

	/** Double clicks an entry: opens a folder, or loads a schematic. */
	public boolean doubleClick(String label) {
		for (Hit h : new ArrayList<>(hits)) {
			if (h.label().equals(label) && h.entry() != null) {
				h.click().run();
				activate(h.entry());
				return true;
			}
		}
		return false;
	}
}
