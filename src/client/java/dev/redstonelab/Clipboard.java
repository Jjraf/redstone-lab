package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Copied blocks, stored relative to the copy's minimum corner. Air is not stored, so pastes merge into the world.
 * Rotating or mirroring turns the block states too (pistons, repeaters, stairs follow along).
 */
public final class Clipboard {
	/**
	 * One copied block. {@code data} is its block entity (chest items, hopper filters, sign text), {@code armed} says a
	 * scheduled tick was waiting on it (a running clock), {@code source} is set when it was an infinite source.
	 */
	public record Entry(BlockPos offset, BlockState state, net.minecraft.nbt.@Nullable CompoundTag data, boolean armed,
			net.minecraft.world.item.@Nullable Item source) {
		public Entry(BlockPos offset, BlockState state) {
			this(offset, state, null, false, null);
		}

		Entry moved(BlockPos newOffset, BlockState newState) {
			return new Entry(newOffset, newState, data, armed, source);
		}
	}

	private final List<Entry> entries;
	private final int sizeX, sizeY, sizeZ;

	private Clipboard(List<Entry> entries, int sizeX, int sizeY, int sizeZ) {
		this.entries = entries;
		this.sizeX = sizeX;
		this.sizeY = sizeY;
		this.sizeZ = sizeZ;
	}

	/** Builds a clipboard from loose entries (used when loading files). Air entries are dropped. */
	public static Clipboard of(List<Entry> entries, int sizeX, int sizeY, int sizeZ) {
		List<Entry> list = new ArrayList<>(entries.size());
		for (Entry e : entries) if (!e.state().isAir()) list.add(e);
		return new Clipboard(list, sizeX, sizeY, sizeZ);
	}

	public static Clipboard copy(BlockGetter level, BlockPos min, BlockPos max) {
		List<Entry> list = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) continue;
			if (level instanceof ServerLevel server) {
				BlockEntity be = server.getBlockEntity(pos);
				net.minecraft.nbt.CompoundTag data = be == null ? null : be.saveWithoutMetadata(server.registryAccess());
				boolean armed = server.getBlockTicks().hasScheduledTick(pos, state.getBlock());
				list.add(new Entry(pos.subtract(min).immutable(), state, data, armed, InfiniteSources.all().get(pos)));
			} else {
				list.add(new Entry(pos.subtract(min).immutable(), state));
			}
		}
		return new Clipboard(list, max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
	}

	public List<Entry> entries() {
		return entries;
	}

	public int sizeX() {
		return sizeX;
	}

	public int sizeY() {
		return sizeY;
	}

	public int sizeZ() {
		return sizeZ;
	}

	public int blockCount() {
		return entries.size();
	}

	/** Quarter turn clockwise seen from above. */
	public Clipboard rotateClockwise() {
		List<Entry> list = new ArrayList<>(entries.size());
		for (Entry e : entries) {
			BlockPos o = e.offset();
			list.add(e.moved(new BlockPos(sizeZ - 1 - o.getZ(), o.getY(), o.getX()), e.state().rotate(Rotation.CLOCKWISE_90)));
		}
		return new Clipboard(list, sizeZ, sizeY, sizeX);
	}

	/** Mirror east-west. */
	public Clipboard mirrorX() {
		List<Entry> list = new ArrayList<>(entries.size());
		for (Entry e : entries) {
			BlockPos o = e.offset();
			list.add(e.moved(new BlockPos(sizeX - 1 - o.getX(), o.getY(), o.getZ()), e.state().mirror(Mirror.FRONT_BACK)));
		}
		return new Clipboard(list, sizeX, sizeY, sizeZ);
	}
}
