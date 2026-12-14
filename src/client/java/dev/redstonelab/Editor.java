package dev.redstonelab;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Everything the lab knows about what you are doing: tool, cursor, work plane, selection, clipboard, paste. */
public final class Editor {
	private Editor() {
	}

	public enum Tool {
		PLACE("Place"), SELECT("Select"), PROBE("Probe");

		public final String label;

		Tool(String label) {
			this.label = label;
		}
	}

	/** Use {@link LabConfig#REACH}. */
	public static double reach() {
		return LabConfig.REACH.get();
	}

	public static Tool tool = Tool.PLACE;
	public static int planeY = Integer.MIN_VALUE;

	/** The block the cursor points at (null when it points at the work plane or nothing). */
	public static @Nullable BlockPos hitBlock;
	/** The full ray hit on hitBlock (face and exact point), used to use blocks like a click would. */
	public static @Nullable BlockHitResult lastHit;
	/** Where a new block would go: the face in front of hitBlock, or the plane cell under the cursor. */
	public static @Nullable BlockPos placeCell;

	public static @Nullable BlockPos corner1;
	public static @Nullable BlockPos corner2;
	/** Which corner was set last (1 or 2): Alt + scroll moves that one, like Litematica. */
	public static int lastCorner = 2;

	public static @Nullable Clipboard clipboard;
	public static boolean pasting;
	public static boolean grabbed;
	public static BlockPos pasteOrigin = BlockPos.ZERO;

	/** Chosen facing and top/bottom per block, so the next piston faces the way the last one did. */
	private static final Map<Block, Direction> facingMemory = new HashMap<>();
	private static final Map<Block, Boolean> topMemory = new HashMap<>();

	public static void reset() {
		tool = Tool.PLACE;
		planeY = Integer.MIN_VALUE;
		hitBlock = null;
		placeCell = null;
		corner1 = null;
		corner2 = null;
		pasting = false;
		grabbed = false;
	}

	// ---------------------------------------------------------------- cursor

	/** Ray from the free camera: first block hit within reach, else the work plane. */
	public static void updateCursor() {
		Minecraft mc = Minecraft.getInstance();
		hitBlock = null;
		placeCell = null;
		lastHit = null;
		if (!FreeCam.isActive() || mc.level == null) return;

		if (planeY == Integer.MIN_VALUE && mc.player != null) {
			planeY = mc.player.blockPosition().getY();
		}

		Vec3 from = FreeCam.eyePos();
		Vec3 look = FreeCam.camera().getLookAngle();
		Vec3 to = from.add(look.scale(reach()));
		BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, FreeCam.camera()));

		double planeT = Double.MAX_VALUE;
		if (Math.abs(look.y) > 1e-6) {
			double t = (planeY - from.y) / look.y;
			if (t > 0 && t < reach()) planeT = t;
		}

		// A real block wins unless the plane is clearly in front of it: a plane lying just above your blocks
		// must not hide them (you could not flick a lever or open a chest under it).
		if (hit.getType() == HitResult.Type.BLOCK && from.distanceTo(hit.getLocation()) <= planeT + 1.5) {
			hitBlock = hit.getBlockPos().immutable();
			placeCell = hitBlock.relative(hit.getDirection());
			lastHit = hit;
		} else if (planeT != Double.MAX_VALUE) {
			Vec3 p = from.add(look.scale(planeT));
			placeCell = BlockPos.containing(p.x, planeY + 0.5, p.z);
		}

		if (pasting && !grabbed && placeCell != null) {
			pasteOrigin = placeCell;
		}
	}

	// ---------------------------------------------------------------- held block and rotation

	public static @Nullable Block heldBlock() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		ItemStack stack = mc.player.getMainHandItem();
		return stack.getItem() instanceof BlockItem bi ? bi.getBlock() : null;
	}

	public static Direction cameraFacing() {
		return FreeCam.isActive() ? Direction.fromYRot(FreeCam.camera().getYRot()) : Direction.NORTH;
	}

	/** True when you set this block's facing or half yourself (R / V); otherwise Minecraft decides, like by hand. */
	public static boolean hasFacingOverride(Block block) {
		return LabConfig.REMEMBER_FACING.get() && (facingMemory.containsKey(block) || topMemory.containsKey(block));
	}

	public static void clearFacingOverride(Block block) {
		facingMemory.remove(block);
		topMemory.remove(block);
	}

	public static Direction facingFor(Block block) {
		return facingMemory.getOrDefault(block, cameraFacing());
	}

	public static boolean topFor(Block block) {
		return topMemory.getOrDefault(block, false);
	}

	/** The state the held block will be placed with: its remembered facing and half applied. */
	public static BlockState placementState(Block block) {
		return orient(block.defaultBlockState(), facingFor(block), topFor(block));
	}

	public static BlockState orient(BlockState state, Direction dir, boolean top) {
		if (state.hasProperty(BlockStateProperties.FACING)) {
			state = state.setValue(BlockStateProperties.FACING, dir);
		} else if (state.hasProperty(BlockStateProperties.FACING_HOPPER)) {
			state = state.setValue(BlockStateProperties.FACING_HOPPER, dir == Direction.UP ? Direction.DOWN : dir);
		} else if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && dir.getAxis().isHorizontal()) {
			state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, dir);
		} else if (state.hasProperty(BlockStateProperties.AXIS)) {
			state = state.setValue(BlockStateProperties.AXIS, dir.getAxis());
		} else if (state.hasProperty(BlockStateProperties.HORIZONTAL_AXIS) && dir.getAxis().isHorizontal()) {
			state = state.setValue(BlockStateProperties.HORIZONTAL_AXIS, dir.getAxis());
		}
		if (state.hasProperty(BlockStateProperties.HALF)) {
			state = state.setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
		} else if (state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
			SlabType current = state.getValue(BlockStateProperties.SLAB_TYPE);
			if (current != SlabType.DOUBLE) state = state.setValue(BlockStateProperties.SLAB_TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
		}
		return state;
	}

	private static final Direction[] CYCLE = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN};

	private static Direction next(Direction d, boolean reverse, boolean horizontalOnly) {
		int n = horizontalOnly ? 4 : 6;
		int i = 0;
		for (int k = 0; k < n; k++) if (CYCLE[k] == d) i = k;
		return CYCLE[Math.floorMod(i + (reverse ? -1 : 1), n)];
	}

	private static boolean horizontalOnly(BlockState s) {
		return !s.hasProperty(BlockStateProperties.FACING) && !s.hasProperty(BlockStateProperties.FACING_HOPPER) && !s.hasProperty(BlockStateProperties.AXIS);
	}

	/** R: rotate the paste, else the held block's facing, else the block under the cursor. */
	public static void rotate(boolean reverse) {
		if (pasting && clipboard != null) {
			clipboard = reverse ? clipboard.rotateClockwise().rotateClockwise().rotateClockwise() : clipboard.rotateClockwise();
			LabHud.toast("Paste rotated");
			return;
		}
		Block held = heldBlock();
		if (held != null) {
			Direction d = next(facingFor(held), reverse, horizontalOnly(held.defaultBlockState()));
			facingMemory.put(held, d);
			LabHud.toast("Facing " + d.getSerializedName());
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (hitBlock != null && mc.level != null) {
			BlockState s = mc.level.getBlockState(hitBlock);
			Direction current = currentDirection(s);
			if (current == null) {
				LabHud.toast("That block has no facing");
				return;
			}
			BlockState rotated = orient(s, next(current, reverse, horizontalOnly(s)), isTop(s));
			Map<BlockPos, BlockState> m = new LinkedHashMap<>();
			m.put(hitBlock, rotated);
			WorldEdits.apply(m, "Rotated");
		}
	}

	/** V: flip top/bottom for the held block or the block under the cursor. */
	public static void flip() {
		Block held = heldBlock();
		if (held != null) {
			boolean top = !topFor(held);
			topMemory.put(held, top);
			LabHud.toast(top ? "Top half" : "Bottom half");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (hitBlock != null && mc.level != null) {
			BlockState s = mc.level.getBlockState(hitBlock);
			Direction d = currentDirection(s);
			BlockState flipped = orient(s, d == null ? Direction.NORTH : d, !isTop(s));
			if (flipped != s) {
				Map<BlockPos, BlockState> m = new LinkedHashMap<>();
				m.put(hitBlock, flipped);
				WorldEdits.apply(m, "Flipped");
			}
		}
	}

	private static @Nullable Direction currentDirection(BlockState s) {
		if (s.hasProperty(BlockStateProperties.FACING)) return s.getValue(BlockStateProperties.FACING);
		if (s.hasProperty(BlockStateProperties.FACING_HOPPER)) return s.getValue(BlockStateProperties.FACING_HOPPER);
		if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return s.getValue(BlockStateProperties.HORIZONTAL_FACING);
		return null;
	}

	private static boolean isTop(BlockState s) {
		if (s.hasProperty(BlockStateProperties.HALF)) return s.getValue(BlockStateProperties.HALF) == Half.TOP;
		if (s.hasProperty(BlockStateProperties.SLAB_TYPE)) return s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP;
		return false;
	}

	// ---------------------------------------------------------------- clicks

	public static void primaryClick() {
		if (pasting) return;
		if (tool == Tool.PROBE) {
			probeClick();
			return;
		}
		if (tool == Tool.SELECT) {
			BlockPos p = hitBlock != null ? hitBlock : placeCell;
			if (p != null) {
				corner1 = p;
				if (corner2 == null) corner2 = p;
				lastCorner = 1;
			}
			return;
		}
		if (hitBlock != null) Interact.leftClick(hitBlock);
	}

	public static void secondaryClick() {
		if (pasting) {
			placePaste();
			return;
		}
		if (tool == Tool.PROBE) {
			probeClick();
			return;
		}
		if (tool == Tool.SELECT) {
			BlockPos p = hitBlock != null ? hitBlock : placeCell;
			if (p != null) {
				corner2 = p;
				if (corner1 == null) corner1 = p;
				lastCorner = 2;
			}
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		BlockHitResult hit = lastHit;
		if (hit == null && placeCell != null) {
			// Pointing at the work plane: click the empty cell itself, so the block goes right there.
			hit = new BlockHitResult(Vec3.atBottomCenterOf(placeCell), Direction.UP, placeCell, false);
		}
		if (hit == null) return;
		Block held = heldBlock();
		boolean force = LabInput.ctrl(mc) || !LabConfig.RIGHT_CLICK_USES.get();
		java.util.function.UnaryOperator<BlockState> facing = held != null && hasFacingOverride(held)
				? st -> orient(st, facingFor(held), topFor(held)) : null;
		Interact.rightClick(hit, force, facing, y -> {
			if (LabConfig.PLANE_FOLLOWS.get()) planeY = y;
		});
	}

	/** Middle click: put the block under the cursor in your hand, like creative's pick block (works at any distance). */
	public static void pickBlock() {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		if (hitBlock == null || server == null || mc.player == null || mc.level == null) return;
		BlockPos pos = hitBlock;
		var uuid = mc.player.getUUID();
		var dimension = mc.level.dimension();
		server.execute(() -> {
			var sp = server.getPlayerList().getPlayer(uuid);
			var level = server.getLevel(dimension);
			if (sp == null || level == null) return;
			ItemStack stack = level.getBlockState(pos).getCloneItemStack(level, pos, false);
			if (stack.isEmpty()) return;
			var inv = sp.getInventory();
			int slot = inv.findSlotMatchingItem(stack);
			if (slot != -1) {
				if (net.minecraft.world.entity.player.Inventory.isHotbarSlot(slot)) inv.setSelectedSlot(slot);
				else inv.pickSlot(slot);
			} else if (sp.hasInfiniteMaterials()) {
				inv.addAndPickItem(stack);
			} else {
				return;
			}
			sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(inv.getSelectedSlot()));
			sp.inventoryMenu.broadcastChanges();
		});
	}

	/** Probe tool: clicking a container adds or removes a probe on it. */
	private static void probeClick() {
		Minecraft mc = Minecraft.getInstance();
		if (hitBlock == null || mc.level == null) return;
		Probes.toggle(hitBlock, mc.level.getBlockEntity(hitBlock));
	}

	// ---------------------------------------------------------------- selection, clipboard, paste

	public static long selectionVolume() {
		BlockPos a = selMin(), b = selMax();
		return (long) (b.getX() - a.getX() + 1) * (b.getY() - a.getY() + 1) * (b.getZ() - a.getZ() + 1);
	}

	private static boolean tooBig() {
		long max = Math.round(LabConfig.MAX_EDIT.get());
		if (selectionVolume() > max) {
			LabHud.toast("Selection too big (max " + max + " blocks, see Settings → Building)");
			return true;
		}
		return false;
	}

	public static boolean hasSelection() {
		return corner1 != null && corner2 != null;
	}

	public static BlockPos selMin() {
		return new BlockPos(Math.min(corner1.getX(), corner2.getX()), Math.min(corner1.getY(), corner2.getY()), Math.min(corner1.getZ(), corner2.getZ()));
	}

	public static BlockPos selMax() {
		return new BlockPos(Math.max(corner1.getX(), corner2.getX()), Math.max(corner1.getY(), corner2.getY()), Math.max(corner1.getZ(), corner2.getZ()));
	}

	public static void copy(boolean cut) {
		Minecraft mc = Minecraft.getInstance();
		if (!hasSelection() || mc.level == null) {
			LabHud.toast("Select an area first (B, then left and right click)");
			return;
		}
		if (tooBig()) return;
		BlockPos min = selMin(), max = selMax();
		java.util.function.Consumer<Clipboard> done = clip -> {
			clipboard = clip;
			LabHud.toast((cut ? "Cut " : "Copied ") + clip.blockCount() + " blocks");
			if (cut) {
				Map<BlockPos, BlockState> m = new LinkedHashMap<>();
				for (Clipboard.Entry e : clip.entries()) m.put(min.offset(e.offset()), Blocks.AIR.defaultBlockState());
				WorldEdits.apply(m, "Cut");
			}
		};
		// Copy on the server so container contents, running clocks and infinite sources come along, like Litematica.
		var server = mc.getSingleplayerServer();
		if (server == null) {
			done.accept(Clipboard.copy(mc.level, min, max));
			return;
		}
		var dimension = mc.level.dimension();
		server.execute(() -> {
			var level = server.getLevel(dimension);
			if (level == null) return;
			Clipboard clip = Clipboard.copy(level, min, max);
			mc.execute(() -> done.accept(clip));
		});
	}

	public static void startPaste() {
		if (clipboard == null) {
			LabHud.toast("Clipboard is empty (Ctrl+C a selection first)");
			return;
		}
		pasting = true;
		grabbed = false;
		if (placeCell != null) pasteOrigin = placeCell;
	}

	public static void placePaste() {
		if (!pasting || clipboard == null) return;
		Map<BlockPos, BlockState> m = new LinkedHashMap<>();
		Map<BlockPos, Clipboard.Entry> extras = new LinkedHashMap<>();
		for (Clipboard.Entry e : clipboard.entries()) {
			BlockPos p = pasteOrigin.offset(e.offset());
			m.put(p, e.state());
			if (e.data() != null || e.armed() || e.source() != null) extras.put(p.immutable(), e);
		}
		WorldEdits.apply(m, "Pasted", false, extras);
		pasting = false;
		grabbed = false;
	}

	public static void nudge(Direction dir) {
		if (pasting) {
			grabbed = true;
			pasteOrigin = pasteOrigin.relative(dir);
		} else if (tool == Tool.SELECT && hasSelection()) {
			corner1 = corner1.relative(dir);
			corner2 = corner2.relative(dir);
		} else if (dir.getAxis() == Direction.Axis.Y) {
			movePlane(dir.getStepY());
		}
	}

	/** The axis direction closest to where the camera looks, up and down included (as Litematica does). */
	public static Direction lookDirection() {
		Vec3 look = FreeCam.isActive() ? FreeCam.camera().getLookAngle() : Minecraft.getInstance().player.getLookAngle();
		return Direction.getApproximateNearest(look.x, look.y, look.z);
	}

	/**
	 * Alt + scroll, like Litematica: scrolling up moves the last corner you set (or the whole paste) one block toward
	 * where you look; scrolling down moves it the other way.
	 */
	/** Moves the work plane up or down: where blocks go when the cursor points at nothing. */
	public static void movePlane(int dy) {
		if (planeY == Integer.MIN_VALUE) {
			Minecraft mc = Minecraft.getInstance();
			planeY = mc.player != null ? mc.player.blockPosition().getY() : 0;
		}
		planeY += dy;
		LabHud.toast("Work plane Y " + planeY);
	}

	public static void scrollNudge(int steps) {
		if (steps == 0) return;
		// Place tool with nothing to move: Alt + scroll moves the work plane like Litematica's mover:
		// scrolling up moves it toward where you look (looking down: down, looking up or ahead: up).
		if (!pasting && (tool != Tool.SELECT || !hasSelection())) {
			if (tool == Tool.PLACE) {
				// The mouse turns the player, and the camera copies it each frame: the player's look is the freshest.
				Vec3 look = Minecraft.getInstance().player.getLookAngle();
				movePlane(look.y < -0.15 ? -steps : steps);
			}
			return;
		}
		Direction d = lookDirection();
		if (steps < 0) d = d.getOpposite();
		for (int i = 0; i < Math.abs(steps); i++) {
			if (pasting) {
				grabbed = true;
				pasteOrigin = pasteOrigin.relative(d);
			} else if (tool == Tool.SELECT && hasSelection()) {
				if (lastCorner == 1) corner1 = corner1.relative(d);
				else corner2 = corner2.relative(d);
			}
		}
	}

	public static void fillSelection() {
		Block held = heldBlock();
		if (!hasSelection()) {
			LabHud.toast("Select an area first");
			return;
		}
		if (held == null) {
			LabHud.toast("Hold a block to fill with");
			return;
		}
		if (tooBig()) return;
		BlockState state = placementState(held);
		Map<BlockPos, BlockState> m = new LinkedHashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(selMin(), selMax())) m.put(p.immutable(), state);
		WorldEdits.apply(m, "Filled");
	}

	public static void clearSelection() {
		if (!hasSelection() || tooBig()) return;
		Map<BlockPos, BlockState> m = new LinkedHashMap<>();
		for (BlockPos p : BlockPos.betweenClosed(selMin(), selMax())) m.put(p.immutable(), Blocks.AIR.defaultBlockState());
		WorldEdits.apply(m, "Cleared");
	}

	public static void cancel() {
		if (pasting) {
			pasting = false;
			grabbed = false;
			LabHud.toast("Paste cancelled");
		} else if (hasSelection()) {
			corner1 = null;
			corner2 = null;
		}
	}
}
