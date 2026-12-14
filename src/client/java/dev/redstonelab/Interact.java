package dev.redstonelab;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Using blocks from the free camera, the same way a creative player's right click would:
 * open chests, flip levers, change repeater delay, open trapdoors. Done on the singleplayer server as your player,
 * so it works at any distance; {@code ContainerMixin} keeps opened chests from closing because your body is far away.
 */
public final class Interact {
	private Interact() {
	}

	/** Set while the lab opens a container for you, so container menus stay valid at any distance. */
	public static volatile boolean labUser;

	public static void useOrElse(BlockHitResult hit, Runnable otherwise) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null || mc.level == null) {
			otherwise.run();
			return;
		}
		var uuid = mc.player.getUUID();
		var dimension = mc.level.dimension();
		BlockPos pos = hit.getBlockPos().immutable();
		// Record the container before the server opens it: its screen can arrive before anything we queue afterwards.
		if (mc.level.getBlockEntity(pos) instanceof net.minecraft.world.Container) InfiniteSources.noteOpened(pos);
		server.execute(() -> {
			ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
			ServerLevel level = server.getLevel(dimension);
			boolean used = false;
			if (sp != null && level != null) {
				BlockState state = level.getBlockState(pos);
				InteractionResult r = state.useItemOn(sp.getMainHandItem(), level, sp, InteractionHand.MAIN_HAND, hit);
				if (!r.consumesAction()) r = state.useWithoutItem(level, sp, hit);
				used = r.consumesAction();
			}
			boolean wasUsed = used;
			mc.execute(() -> {
				if (!wasUsed) otherwise.run();
			});
		});
	}
}
