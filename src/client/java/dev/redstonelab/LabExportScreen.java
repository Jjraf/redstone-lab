package dev.redstonelab;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

/** Export: type a name, Save (or Enter) writes the selection to schematics/<name>.litematic. */
public class LabExportScreen extends Screen {
	private EditBox name;

	public LabExportScreen() {
		super(Component.literal("Export selection as .litematic"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void init() {
		int cx = width / 2, y = height / 2 - 20;
		name = new EditBox(font, cx - 100, y, 200, 20, Component.literal("Name"));
		name.setHint(Component.literal("Name, like petal_farm"));
		name.setMaxLength(64);
		addRenderableWidget(name);
		setInitialFocus(name);
		addRenderableWidget(Button.builder(Component.literal("Save"), b -> save()).bounds(cx - 100, y + 26, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose()).bounds(cx + 2, y + 26, 98, 20).build());
	}

	private void save() {
		String n = name.getValue().trim();
		if (n.isEmpty()) {
			LabHud.toast("Type a name first");
			return;
		}
		if (LabActions.exportSelection(n)) onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.input() == GLFW.GLFW_KEY_ENTER || event.input() == GLFW.GLFW_KEY_KP_ENTER) {
			save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		g.centeredText(font, title, width / 2, height / 2 - 40, 0xFFFFFFFF);
		g.centeredText(font, Component.literal("Saved in .minecraft/schematics, where Litematica finds it"), width / 2, height / 2 + 54, 0xFFA0A0A8);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(null);
	}
}
