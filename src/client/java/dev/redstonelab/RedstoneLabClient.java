package dev.redstonelab;

import net.minecraft.resources.Identifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * Redstone Lab: a CAD-style design space for singleplayer creative.
 * Uses Fabric API events, plus one small optional mixin (hiding the hand in free cam), so it stays out of other mods' way.
 */
public final class RedstoneLabClient implements ClientModInitializer {
	public static final String MOD_ID = "redstonelab";

	@Override
	public void onInitializeClient() {
		LabConfig.load();
		LabKeys.register();
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> LabCommands.register(dispatcher));

		ClientTickEvents.START_CLIENT_TICK.register(LabInput::startTick);

		LevelRenderEvents.START_MAIN.register(context -> FreeCam.onFrame());
		LevelRenderEvents.AFTER_TRANSLUCENT_TERRAIN.register(LabRenderer::render);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), LabHud::extract);

		// Mouse wheel in free cam: move along the view (Ctrl: change speed) instead of changing hotbar slot.
		ClientHotbarScrollEvents.ALLOW.register((inventory, currentSlot, newSlot, xOffset, yOffset) -> {
			if (!FreeCam.isActive()) return true;
			int dir = (int) Math.signum(yOffset);
			if (dir == 0) return true;
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (LabInput.ctrl(mc)) {
				FreeCam.changeSpeed(dir);
			} else {
				FreeCam.dolly(dir * 2.0 * Math.max(1.0, FreeCam.speed));
			}
			return false;
		});

		// Closing the world in the middle of a run: revert first, so the run's changes are never saved.
		ServerLifecycleEvents.SERVER_STOPPING.register(RunMode::onServerStopping);

		// Probes count items on the singleplayer server's own thread, once per game tick.
		ServerTickEvents.END_SERVER_TICK.register(Probes::serverTick);

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			FreeCam.disable();
			Editor.reset();
			WorldEdits.reset();
			RunMode.reset();
			Probes.clear();
		}));
	}
}
