package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A small window with a search box and a list of choices, one page at a time (Import, Biome). */
public class LabListScreen extends Screen {
	private static final int PER_PAGE = 10;

	private final Supplier<List<String>> entries;
	private final Consumer<String> onPick;
	private final String empty;
	private EditBox search;
	private String query = "";
	private int page;

	public LabListScreen(String title, Supplier<List<String>> entries, Consumer<String> onPick, String empty) {
		super(Component.literal(title));
		this.entries = entries;
		this.onPick = onPick;
		this.empty = empty;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private List<String> filtered() {
		List<String> out = new ArrayList<>();
		String q = query.toLowerCase(Locale.ROOT);
		for (String e : entries.get()) if (e.toLowerCase(Locale.ROOT).contains(q)) out.add(e);
		return out;
	}

	@Override
	protected void init() {
		int cx = width / 2;
		int top = 40;
		if (search == null) {
			search = new EditBox(font, cx - 100, top, 200, 18, Component.literal("Search"));
			search.setHint(Component.literal("Search"));
			search.setResponder(s -> {
				query = s;
				page = 0;
				rebuild();
			});
		} else {
			search.setX(cx - 100);
		}
		addRenderableWidget(search);
		setInitialFocus(search);

		List<String> list = filtered();
		int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
		page = Math.min(page, pages - 1);
		int y = top + 24;
		for (int i = page * PER_PAGE; i < Math.min(list.size(), (page + 1) * PER_PAGE); i++) {
			String e = list.get(i);
			addRenderableWidget(Button.builder(Component.literal(e), b -> {
				onClose();
				onPick.accept(e);
			}).bounds(cx - 100, y, 200, 18).build());
			y += 20;
		}
		int by = top + 24 + PER_PAGE * 20 + 6;
		Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			page--;
			rebuild();
		}).bounds(cx - 100, by, 30, 20).build());
		prev.active = page > 0;
		Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			page++;
			rebuild();
		}).bounds(cx - 66, by, 30, 20).build());
		next.active = page < pages - 1;
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 30, by, 70, 20).build());
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.centeredText(font, title, width / 2, 24, 0xFFFFFFFF);
		if (filtered().isEmpty()) g.centeredText(font, Component.literal(query.isEmpty() ? empty : "Nothing matches"), width / 2, 70, 0xFFA0A0A8);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}
}
