package dev.redstonelab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Settings: panel size (and room for more later). */
public class LabSettingsScreen extends Screen {
	public LabSettingsScreen() {
		super(Component.literal("Redstone Lab settings"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		int cx = width / 2, y = height / 2 - 10;
		addRenderableWidget(Button.builder(Component.literal("−"), b -> change(-0.1f)).bounds(cx + 20, y, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal("+"), b -> change(0.1f)).bounds(cx + 80, y, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(cx - 50, y + 40, 100, 20).build());
	}

	private void change(float d) {
		LabConfig.hudScale = LabConfig.clampScale(Math.round((LabConfig.hudScale + d) * 10) / 10f);
		LabConfig.save();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.centeredText(font, title, width / 2, height / 2 - 40, 0xFFFFFFFF);
		g.text(font, "Panel size", width / 2 - 100, height / 2 - 4, 0xFFFFFFFF);
		g.centeredText(font, Component.literal(String.format("%.1f", LabConfig.hudScale)), width / 2 + 60, height / 2 - 4, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}
}
