package dev.redstonelab.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Screenshots at 1920x1080 with GUI scale 2, like a normal 1080p monitor. */
@SuppressWarnings("UnstableApiUsage")
final class Screens {
	private Screens() {
	}

	static void fullHd(ClientGameTestContext context) {
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			mc.resizeGui();
		});
		context.waitTicks(2);
	}
}
