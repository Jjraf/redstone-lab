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

	/**
	 * Right click exactly like your player would in creative, only from the camera: Minecraft's own code decides,
	 * so torches stick to walls, stairs and slabs follow where you aim, doors and beds place both halves, and a block
	 * that can be used (chest, lever, repeater) is used instead, unless {@code forcePlace} (Ctrl) is held.
	 * The result is one undo step. {@code facing} is a facing you set with R for this block, applied afterwards.
	 * {@code onPlaced} gets the Y of the placed block on the client.
	 */
	public static void rightClick(BlockHitResult hit, boolean forcePlace, java.util.function.@org.jspecify.annotations.Nullable UnaryOperator<BlockState> facing,
			java.util.function.IntConsumer onPlaced) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null || mc.level == null) return;
		var uuid = mc.player.getUUID();
		var dimension = mc.level.dimension();
		BlockPos pos = hit.getBlockPos().immutable();
		if (!forcePlace && mc.level.getBlockEntity(pos) instanceof net.minecraft.world.Container) InfiniteSources.noteOpened(pos);
		server.execute(() -> {
			ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
			ServerLevel level = server.getLevel(dimension);
			if (sp == null || level == null) return;
			var stack = sp.getMainHandItem();
			net.minecraft.world.level.block.Block held = stack.getItem() instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock() : null;
			WorldEdits.Snapshot before = WorldEdits.snapshot(level, pos, 2);
			labUser = true;
			try {
				boolean used = false;
				if (!forcePlace) {
					// First the block's own use (chest, lever, repeater), like a right click by hand.
					BlockState clicked = level.getBlockState(pos);
					InteractionResult r = clicked.useItemOn(stack, level, sp, InteractionHand.MAIN_HAND, hit);
					if (!r.consumesAction()) r = clicked.useWithoutItem(level, sp, hit);
					used = r.consumesAction();
				}
				// Otherwise the held item's own placing code: wall torches, stair halves, both halves of a door.
				if (Boolean.getBoolean("redstonelab.debug") || System.getenv("CI") != null) {
					System.out.println("[RL-TEST] rightClick at " + pos + " face " + hit.getDirection() + " force " + forcePlace + " used " + used + " block " + level.getBlockState(pos) + " item " + stack);
				}
				if (!used && !stack.isEmpty()) {
					stack.useOn(new net.minecraft.world.item.context.UseOnContext(sp, InteractionHand.MAIN_HAND, hit));
				}
			} finally {
				labUser = false;
			}
			// A facing chosen with R wins over the one Minecraft picked.
			if (held != null && facing != null) {
				for (BlockPos p : BlockPos.betweenClosed(before.min, before.max)) {
					BlockState now = level.getBlockState(p);
					if (now.is(held) && before.states.get(p.immutable()) != now) {
						BlockState turned = facing.apply(now);
						if (turned != now) level.setBlock(p.immutable(), turned, net.minecraft.world.level.block.Block.UPDATE_ALL);
					}
				}
			}
			java.util.List<BlockPos> changed = WorldEdits.recordSince(level, before, null);
			int placedY = Integer.MIN_VALUE;
			if (held != null) {
				for (BlockPos p : changed) {
					if (level.getBlockState(p).is(held)) {
						placedY = placedY == Integer.MIN_VALUE ? p.getY() : Math.min(placedY, p.getY());
					}
				}
			}
			int y = placedY;
			if (y != Integer.MIN_VALUE) mc.execute(() -> onPlaced.accept(y));
		});
	}

	/** Left click: break the block like creative does (both halves of a door, a bed...), as one undo step. */
	public static void leftClick(BlockPos target) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null || mc.level == null) return;
		var uuid = mc.player.getUUID();
		var dimension = mc.level.dimension();
		BlockPos pos = target.immutable();
		server.execute(() -> {
			ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
			ServerLevel level = server.getLevel(dimension);
			if (sp == null || level == null) return;
			WorldEdits.Snapshot before = WorldEdits.snapshot(level, pos, 1);
			if (!sp.gameMode.destroyBlock(pos)) {
				// A sword in creative can't break blocks: remove it anyway, it's a design tool.
				level.removeBlock(pos, false);
			}
			WorldEdits.recordSince(level, before, null);
		});
	}
}
