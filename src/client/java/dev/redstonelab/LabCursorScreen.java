package dev.redstonelab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * An invisible screen that frees the mouse cursor in free cam so the lab's header bar and panels can be clicked.
 * Tap the Free mouse key (Left Alt) to open it, tap it again or press Esc to close it. The world stays visible.
 */
public class LabCursorScreen extends Screen {
	public LabCursorScreen() {
		super(Component.literal("Redstone Lab"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// No dimming or blur: the world stays as it is.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		LabHud.setMouse(mouseX, mouseY);
	}

	@Override
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (!FreeCam.isActive()) close();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		float s = LabConfig.hudScale;
		LabToolbar.click(event.x() / s, event.y() / s);
		return true;
	}

	/** Alt + scroll still moves the paste, corner or plane while the mouse is free. */
	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (LabInput.alt(Minecraft.getInstance())) Editor.scrollNudge((int) Math.signum(scrollY));
		return true;
	}

	/** Tapping the Free mouse key again locks the mouse (Esc works too). */
	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(LabKeys.cursor).equals(com.mojang.blaze3d.platform.InputConstants.getKey(event))) {
			close();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		LabHud.setMouse(-1, -1);
		// The cursor may have moved far while Alt was held: don't let that turn the camera when it locks again.
		Minecraft.getInstance().mouseHandler.setIgnoreFirstMove();
	}

	private void close() {
		Minecraft.getInstance().gui.setScreen(null);
	}
}
