package dev.redstonelab;

import net.minecraft.resources.Identifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.client.player.ClientHotbarScrollEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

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

		ClientTickEvents.START_CLIENT_TICK.register(LabInput::startTick);

		LevelRenderEvents.START_MAIN.register(context -> FreeCam.onFrame());
		// Overlays are added while Minecraft collects this frame's things to draw. Adding them later (after the
		// terrain) put them into the next frame, so they trailed a frame behind the blocks while moving.
		LevelRenderEvents.COLLECT_SUBMITS.register(LabRenderer::render);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), LabHud::extract);

		// Mouse wheel in free cam scrolls the hotbar like normal; Alt + wheel moves the paste, corner or work plane.
		ClientHotbarScrollEvents.ALLOW.register((inventory, currentSlot, newSlot, xOffset, yOffset) -> {
			if (!FreeCam.isActive()) return true;
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (LabInput.alt(mc)) {
				Editor.scrollNudge((int) Math.signum(yOffset));
				LabToolbar.noteScrollWhileHeld();
				return false;
			}
			return true;
		});

		// Closing the world in the middle of a run: revert first, so the run's changes are never saved.
		ServerLifecycleEvents.SERVER_STOPPING.register(RunMode::onServerStopping);

		// Probes count items, and infinite sources refill, on the singleplayer server's own thread every game tick.
		ServerTickEvents.END_SERVER_TICK.register(Probes::serverTick);
		ServerTickEvents.END_SERVER_TICK.register(InfiniteSources::serverTick);
		ServerTickEvents.END_SERVER_TICK.register(TickDebug::serverTick);

		// Run's time save: entities spawned during a run (not loaded from disk) are removed when it stops.
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (RunJournal.isRecording() && !(entity instanceof net.minecraft.world.entity.player.Player)
					&& !((net.fabricmc.fabric.api.event.lifecycle.v1.EntityLoadData) entity).isLoadedFromDisk()) {
				RunJournal.onEntitySpawned(entity, level);
			}
		});

		// Infinite source button in container screens; remember which container block was opened.
		ScreenEvents.AFTER_INIT.register(InfiniteSources::onScreenInit);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && level.getBlockEntity(hit.getBlockPos()) instanceof net.minecraft.world.Container) {
				InfiniteSources.noteOpened(hit.getBlockPos());
			}
			return net.minecraft.world.InteractionResult.PASS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			Warp.clientTick(client);
			TickDebug.clientTick();
			PowerOverlay.clientTick();
			LabToolbar.clientTick(client);
		});

		// A new world starts clean: Place tool, work plane at your feet, no selection.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			Editor.reset();
			// Probes, sources and outlines belong to the world they were made in.
			Probes.clear();
			InfiniteSources.clear();
			TickDebug.clear();
		}));

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			FreeCam.disable();
			Editor.reset();
			WorldEdits.reset();
			RunMode.reset();
			Probes.clear();
			InfiniteSources.clear();
			BiomeZones.clear();
			TickDebug.clear();
		}));
	}
}
