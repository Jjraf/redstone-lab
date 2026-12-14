package dev.redstonelab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * An invisible screen that only exists while Alt is held in free cam: it frees the mouse cursor so the lab's
 * header bar can be clicked. The world keeps running and stays fully visible; releasing Alt closes it.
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
		if (!LabInput.alt(mc) || !FreeCam.isActive()) close();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		float s = LabConfig.hudScale;
		LabToolbar.click(event.x() / s, event.y() / s);
		return true;
	}

	/** Alt + scroll: move the last corner (or the paste) toward where you look, like Litematica. */
	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int steps = (int) Math.signum(scrollY);
		Editor.scrollNudge(steps);
		return true;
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
