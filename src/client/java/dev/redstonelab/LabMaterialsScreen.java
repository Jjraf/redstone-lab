package dev.redstonelab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Materials: every item needed to build the selection or the paste, with stacks and shulker boxes. */
public class LabMaterialsScreen extends Screen {
	private static final int PER_PAGE = 14;
	private final Materials.Result result;
	private int page;

	public LabMaterialsScreen(Clipboard clip) {
		super(Component.literal("Materials"));
		this.result = Materials.count(clip);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		int cx = width / 2, by = 48 + PER_PAGE * 18 + 8;
		int pages = Math.max(1, (result.lines().size() + PER_PAGE - 1) / PER_PAGE);
		Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			page--;
			clearWidgets();
			init();
		}).bounds(cx - 110, by, 30, 20).build());
		prev.active = page > 0;
		Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			page++;
			clearWidgets();
			init();
		}).bounds(cx - 76, by, 30, 20).build());
		next.active = page < pages - 1;
		addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(cx + 40, by, 70, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		long total = result.lines().stream().mapToLong(Materials.Line::count).sum();
		g.centeredText(font, Component.literal("Materials · " + total + " items"), width / 2, 24, 0xFFFFFFFF);
		int x = width / 2 - 110, y = 48;
		for (int i = page * PER_PAGE; i < Math.min(result.lines().size(), (page + 1) * PER_PAGE); i++) {
			Materials.Line l = result.lines().get(i);
			g.item(new ItemStack(l.item()), x, y);
			g.text(font, Materials.name(l.item()) + " × " + l.count(), x + 20, y + 4, 0xFFFFFFFF);
			String d = Materials.describe(l.item(), l.count());
			g.text(font, d, x + 220 - font.width(d), y + 4, 0xFFA0A0A8);
			y += 18;
		}
		if (result.skipped() > 0) g.text(font, "+" + result.skipped() + " blocks with no item (water, lava...)", x, 36, 0xFFA0A0A8);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}
}
