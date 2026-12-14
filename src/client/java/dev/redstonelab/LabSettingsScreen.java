package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Settings, one page per topic like Litematica's and Tweakeroo's config screens, drawn in the lab's own style.
 * Every row has a reset button; hovering a row explains it at the bottom. The search box looks through all pages.
 */
public class LabSettingsScreen extends Screen {
	private static LabConfig.Page lastPage = LabConfig.Page.GENERAL;

	private LabConfig.Page page = lastPage;
	private double scroll;
	private EditBox search;
	private String query = "";

	private LabConfig.@Nullable Num dragging;
	private @Nullable KeyMapping listening;
	private LabConfig.@Nullable Color editingColor;
	private @Nullable EditBox colorBox;

	private static final int ROW = 20;
	private static final int TAB_H = 16;

	/** A row: one setting, one key, or a heading. */
	private record Row(@Nullable String heading, LabConfig.@Nullable Opt opt, @Nullable KeyMapping key) {
	}

	/** Where things are this frame, for clicks. */
	private record Hit(int x0, int y0, int x1, int y1, Runnable click, @Nullable Row row) {
		boolean contains(double x, double y) {
			return x >= x0 && x < x1 && y >= y0 && y < y1;
		}
	}

	private final List<Hit> hits = new ArrayList<>();
	private @Nullable Row hovered;

	public LabSettingsScreen() {
		super(Component.literal("Redstone Lab settings"));
	}

	public LabSettingsScreen(LabConfig.Page page) {
		this();
		this.page = page;
		lastPage = page;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---------------------------------------------------------------- layout

	private int x0() {
		return Math.max(8, width / 2 - 270);
	}

	private int x1() {
		return Math.min(width - 8, width / 2 + 270);
	}

	private int y0() {
		return 8;
	}

	private int y1() {
		return height - 8;
	}

	private int bodyTop() {
		return y0() + 22 + TAB_H + 6;
	}

	private int bodyBottom() {
		return y1() - 30;
	}

	@Override
	protected void init() {
		String keep = search == null ? "" : search.getValue();
		search = new EditBox(font, x1() - 128, y0() + 4, 120, 14, Component.literal("Search"));
		search.setHint(Component.literal("Search all settings"));
		search.setValue(keep);
		search.setResponder(s -> {
			query = s.trim().toLowerCase(Locale.ROOT);
			scroll = 0;
		});
		addRenderableWidget(search);
		if (colorBox != null) addRenderableWidget(colorBox);
	}

	private List<Row> rows() {
		List<Row> out = new ArrayList<>();
		if (!query.isEmpty()) {
			for (LabConfig.Page p : LabConfig.Page.values()) {
				List<Row> found = new ArrayList<>();
				if (p == LabConfig.Page.HOTKEYS) {
					for (KeyMapping k : LabKeys.all()) if (keyName(k).toLowerCase(Locale.ROOT).contains(query)) found.add(new Row(null, null, k));
				} else {
					for (LabConfig.Opt o : LabConfig.on(p)) {
						if (o.label.toLowerCase(Locale.ROOT).contains(query) || o.help.toLowerCase(Locale.ROOT).contains(query)) found.add(new Row(null, o, null));
					}
				}
				if (!found.isEmpty()) {
					out.add(new Row(p.title, null, null));
					out.addAll(found);
				}
			}
			return out;
		}
		if (page == LabConfig.Page.HOTKEYS) {
			for (KeyMapping k : LabKeys.all()) out.add(new Row(null, null, k));
		} else {
			for (LabConfig.Opt o : LabConfig.on(page)) out.add(new Row(null, o, null));
		}
		return out;
	}

	private static String keyName(KeyMapping k) {
		return Component.translatable(k.getName()).getString();
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, width, height, 0x90000000); // dim, no blur: the world stays readable behind
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		hits.clear();
		hovered = null;
		int x0 = x0(), x1 = x1(), y0 = y0(), y1 = y1();
		int text = LabConfig.C_TEXT.get(), muted = LabConfig.C_MUTED.get(), accent = LabConfig.C_ACCENT.get();

		g.fill(x0, y0, x1, y1, opaque(LabConfig.C_PANEL.get(), 0xF0));
		g.outline(x0, y0, x1 - x0, y1 - y0, 0xFF2A2E36);
		g.text(font, "Redstone Lab", x0 + 8, y0 + 7, 0xFF8FB4FF);
		g.text(font, "Settings", x0 + 8 + font.width("Redstone Lab "), y0 + 7, muted);

		// Page tabs.
		int tx = x0 + 6, ty = y0 + 22;
		for (LabConfig.Page p : LabConfig.Page.values()) {
			int w = font.width(p.title) + 14;
			boolean active = p == page && query.isEmpty();
			boolean over = mouseX >= tx && mouseX < tx + w && mouseY >= ty && mouseY < ty + TAB_H;
			g.fill(tx, ty, tx + w, ty + TAB_H, active ? accent : over ? 0xFF323743 : LabConfig.C_BUTTON.get());
			g.text(font, p.title, tx + 7, ty + 4, active ? 0xFFFFFFFF : text);
			LabConfig.Page target = p;
			hits.add(new Hit(tx, ty, tx + w, ty + TAB_H, () -> {
				page = target;
				lastPage = target;
				scroll = 0;
				search.setValue("");
				commitColor();
			}, null));
			tx += w + 3;
		}
		g.fill(x0 + 6, ty + TAB_H, x1 - 6, ty + TAB_H + 1, accent);

		// Rows.
		List<Row> rows = rows();
		int top = bodyTop(), bottom = bodyBottom();
		int content = rows.size() * ROW;
		double maxScroll = Math.max(0, content - (bottom - top));
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		g.enableScissor(x0 + 1, top, x1 - 1, bottom);
		int y = top - (int) scroll;
		boolean even = false;
		for (Row r : rows) {
			if (y + ROW > top && y < bottom) drawRow(g, r, x0 + 6, y, x1 - 6, mouseX, mouseY, even, top, bottom);
			y += ROW;
			even = !even;
		}
		g.disableScissor();
		if (rows.isEmpty()) g.centeredText(font, "Nothing matches \"" + query + "\"", (x0 + x1) / 2, top + 12, muted);
		if (maxScroll > 0) {
			int barH = Math.max(16, (bottom - top) * (bottom - top) / content);
			int barY = top + (int) ((bottom - top - barH) * (scroll / maxScroll));
			g.fill(x1 - 4, barY, x1 - 2, barY + barH, 0xFF4A505C);
		}

		// Footer: what the hovered row does; Done.
		g.fill(x0 + 6, bottom + 2, x1 - 6, bottom + 3, 0xFF2A2E36);
		String help = footerText();
		if (!help.isEmpty()) g.textWithWordWrap(font, Component.literal(help), x0 + 8, bottom + 7, x1 - x0 - 90, muted);
		int dx = x1 - 64, dy = y1 - 22;
		boolean overDone = mouseX >= dx && mouseX < dx + 56 && mouseY >= dy && mouseY < dy + 16;
		g.fill(dx, dy, dx + 56, dy + 16, overDone ? accent : LabConfig.C_BUTTON.get());
		g.centeredText(font, "Done", dx + 28, dy + 4, overDone ? 0xFFFFFFFF : text);
		hits.add(new Hit(dx, dy, dx + 56, dy + 16, this::onClose, null));

		super.extractRenderState(g, mouseX, mouseY, partialTick);
	}

	private String footerText() {
		if (listening != null) return "Press a key for \"" + keyName(listening) + "\" · Esc: cancel · middle or side mouse buttons work too";
		if (editingColor != null) return "Type a colour as RRGGBB or AARRGGBB (AA = opacity, FF = solid), then Enter";
		if (hovered == null) return "Hover a setting to see what it does. Changes save right away.";
		if (hovered.opt() != null) return hovered.opt().help;
		if (hovered.key() != null) {
			String c = conflicts(hovered.key());
			return c.isEmpty() ? "Click to change · right click: unbind · ↺: default" : "Also used by: " + c;
		}
		return "";
	}

	private static int opaque(int argb, int alpha) {
		return (Math.max(alpha, argb >>> 24) << 24) | (argb & 0xFFFFFF);
	}

	private void drawRow(GuiGraphicsExtractor g, Row r, int x0, int y, int x1, int mx, int my, boolean even, int clipTop, int clipBottom) {
		int text = LabConfig.C_TEXT.get(), muted = LabConfig.C_MUTED.get(), accent = LabConfig.C_ACCENT.get();
		boolean visible = my >= clipTop && my < clipBottom;
		boolean over = visible && mx >= x0 && mx < x1 && my >= y && my < y + ROW;
		if (r.heading() != null) {
			g.text(font, r.heading(), x0 + 4, y + 7, 0xFF8FB4FF);
			return;
		}
		if (over) hovered = r;
		g.fill(x0, y, x1, y + ROW, over ? 0x30FFFFFF : even ? 0x14FFFFFF : 0);

		int cx = x1 - 206; // controls start here
		int resetX = x1 - 20;
		boolean isDefault;
		Runnable reset;

		if (r.key() != null) {
			KeyMapping k = r.key();
			String conflict = conflicts(k);
			g.text(font, keyName(k), x0 + 6, y + 6, conflict.isEmpty() ? text : 0xFFFF6B6B);
			String label = k == listening ? "> press a key <" : k.isUnbound() ? "not set" : k.getTranslatedKeyMessage().getString();
			int bw = 150;
			boolean overB = over && mx >= cx && mx < cx + bw;
			g.fill(cx, y + 2, cx + bw, y + ROW - 2, k == listening ? accent : overB ? 0xFF323743 : LabConfig.C_BUTTON.get());
			if (!conflict.isEmpty()) g.outline(cx, y + 2, bw, ROW - 4, 0xFFFF6B6B);
			g.centeredText(font, label, cx + bw / 2, y + 6, k.isUnbound() && k != listening ? muted : text);
			if (visible) hits.add(new Hit(cx, y + 2, cx + bw, y + ROW - 2, () -> {
				commitColor();
				listening = k;
			}, r));
			isDefault = k.isDefault();
			reset = () -> setKey(k, k.getDefaultKey());
		} else {
			LabConfig.Opt o = r.opt();
			g.text(font, o.label, x0 + 6, y + 6, text);
			switch (o) {
				case LabConfig.Bool b -> {
					int pw = 36;
					g.fill(cx, y + 4, cx + pw, y + ROW - 4, b.get() ? accent : 0xFF3A3F4A);
					g.centeredText(font, b.get() ? "ON" : "OFF", cx + pw / 2, y + 6, b.get() ? 0xFFFFFFFF : muted);
					if (visible) hits.add(new Hit(cx, y + 2, cx + pw, y + ROW - 2, () -> {
						b.toggle();
						LabConfig.save();
					}, r));
				}
				case LabConfig.Num n -> {
					int tw = 120;
					int ty = y + ROW / 2;
					g.fill(cx, ty - 1, cx + tw, ty + 1, 0xFF3A3F4A);
					int kx = cx + (int) Math.round(n.fraction() * tw);
					g.fill(cx, ty - 1, kx, ty + 1, accent);
					g.fill(kx - 2, ty - 5, kx + 3, ty + 5, n == dragging ? 0xFFFFFFFF : 0xFFD0D4DC);
					g.text(font, n.display(), cx + tw + 8, y + 6, text);
					if (visible) hits.add(new Hit(cx - 4, y, cx + tw + 4, y + ROW, () -> {
						commitColor();
						dragging = n;
					}, r));
				}
				case LabConfig.Color c -> {
					// Checkerboard under the swatch so opacity shows.
					for (int i = 0; i < 4; i++) {
						for (int j = 0; j < 2; j++) {
							g.fill(cx + i * 6, y + 3 + j * 7, cx + i * 6 + 6, y + 3 + j * 7 + 7, ((i + j) & 1) == 0 ? 0xFF808080 : 0xFFC0C0C0);
						}
					}
					g.fill(cx, y + 3, cx + 24, y + ROW - 3, c.get());
					g.outline(cx, y + 3, 24, ROW - 6, 0xFF4A505C);
					if (c != editingColor) {
						boolean overH = over && mx >= cx + 30 && mx < cx + 110;
						g.text(font, "#" + c.hex(), cx + 32, y + 6, overH ? 0xFFFFFFFF : text);
					}
					if (visible) hits.add(new Hit(cx, y + 2, cx + 110, y + ROW - 2, () -> startColor(c, cx + 30, y + 3), r));
				}
			}
			isDefault = o.isDefault();
			reset = () -> {
				o.reset();
				LabConfig.save();
			};
		}

		boolean overR = over && mx >= resetX && mx < resetX + 16;
		if (!isDefault) {
			g.fill(resetX, y + 3, resetX + 16, y + ROW - 3, overR ? accent : LabConfig.C_BUTTON.get());
			g.centeredText(font, "↺", resetX + 8, y + 6, text);
			Runnable rr = reset;
			if (visible) hits.add(new Hit(resetX, y + 2, resetX + 16, y + ROW - 2, () -> {
				commitColor();
				rr.run();
			}, r));
		}
	}

	// ---------------------------------------------------------------- colours

	private void startColor(LabConfig.Color c, int x, int y) {
		commitColor();
		editingColor = c;
		colorBox = new EditBox(font, x, y, 80, 14, Component.literal("Colour"));
		colorBox.setMaxLength(9);
		colorBox.setValue(c.hex());
		addRenderableWidget(colorBox);
		setFocused(colorBox);
		colorBox.setFocused(true);
	}

	private void commitColor() {
		if (editingColor != null && colorBox != null) {
			if (editingColor.setHex(colorBox.getValue())) LabConfig.save();
			removeWidget(colorBox);
		}
		editingColor = null;
		colorBox = null;
	}

	// ---------------------------------------------------------------- keys

	private static void setKey(KeyMapping k, InputConstants.Key key) {
		k.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	/** Other keys on the same button that work at the same time as this one (free cam or player mode). */
	private static String conflicts(KeyMapping k) {
		if (k.isUnbound()) return "";
		List<String> out = new ArrayList<>();
		for (KeyMapping other : LabKeys.all()) {
			if (other != k && !other.isUnbound() && other.same(k)) out.add(keyName(other));
		}
		Options o = Minecraft.getInstance().options;
		List<KeyMapping> vanilla = new ArrayList<>(List.of(o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint,
				o.keyInventory, o.keyDrop, o.keySwapOffhand, o.keyChat, o.keyCommand, o.keyAttack, o.keyUse, o.keyPickItem));
		vanilla.addAll(List.of(o.keyHotbarSlots));
		for (KeyMapping other : vanilla) {
			if (!other.isUnbound() && other.same(k)) out.add(keyName(other) + " (Minecraft)");
		}
		return String.join(", ", out);
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (listening != null) {
			if (event.button() >= 2) {
				setKey(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()));
				listening = null;
				return true;
			}
			listening = null;
		}
		if (colorBox != null && colorBox.isMouseOver(event.x(), event.y())) return super.mouseClicked(event, doubleClick);
		if (search.isMouseOver(event.x(), event.y())) {
			commitColor();
			return super.mouseClicked(event, doubleClick);
		}
		for (Hit h : hits) {
			if (h.contains(event.x(), event.y())) {
				if (event.button() == 1 && h.row() != null && h.row().key() != null) {
					setKey(h.row().key(), InputConstants.UNKNOWN); // right click: unbind
					return true;
				}
				if (event.button() != 0) return true;
				h.click().run();
				if (dragging != null) drag(event.x());
				return true;
			}
		}
		commitColor();
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			drag(event.x());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null) {
			dragging = null;
			LabConfig.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	private void drag(double mouseX) {
		// The slider of the row being dragged: find its track from the hits list.
		for (Hit h : hits) {
			if (h.row() != null && h.row().opt() == dragging) {
				double f = (mouseX - (h.x0() + 4)) / (double) (h.x1() - h.x0() - 8);
				LabConfig.Num n = dragging;
				n.set(n.min + Math.max(0, Math.min(1, f)) * (n.max - n.min));
				LabConfig.changed();
				return;
			}
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll -= scrollY * ROW * 1.5;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening != null) {
			if (event.key() != GLFW.GLFW_KEY_ESCAPE) setKey(listening, InputConstants.getKey(event));
			listening = null;
			return true;
		}
		if (colorBox != null) {
			if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
				commitColor();
				return true;
			}
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				removeWidget(colorBox);
				colorBox = null;
				editingColor = null;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		commitColor();
		LabConfig.save();
		minecraft.gui.setScreen(null);
	}

	// ---------------------------------------------------------------- for tests

	public static LabConfig.Page currentPage() {
		return lastPage;
	}
}
