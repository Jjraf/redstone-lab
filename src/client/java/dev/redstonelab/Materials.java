package dev.redstonelab;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/** What you need to gather to build something in survival: items, in stacks and shulker boxes. */
public final class Materials {
	private Materials() {
	}

	public record Line(Item item, long count) {
	}

	public record Result(List<Line> lines, int skipped) {
	}

	public static Result count(Clipboard clip) {
		Map<Item, Long> counts = new LinkedHashMap<>();
		int skipped = 0;
		for (Clipboard.Entry e : clip.entries()) {
			BlockState s = e.state();
			// Two-block things count once.
			if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) continue;
			if (s.hasProperty(BlockStateProperties.BED_PART) && s.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) continue;
			Item item = s.getBlock().asItem();
			if (item == Items.AIR) {
				skipped++; // water, lava, fire, piston heads, moving blocks...
				continue;
			}
			long n = 1;
			if (s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) n = 2;
			if (s.hasProperty(BlockStateProperties.CANDLES)) n = s.getValue(BlockStateProperties.CANDLES);
			if (s.hasProperty(BlockStateProperties.PICKLES)) n = s.getValue(BlockStateProperties.PICKLES);
			if (s.hasProperty(BlockStateProperties.FLOWER_AMOUNT)) n = s.getValue(BlockStateProperties.FLOWER_AMOUNT);
			counts.merge(item, n, Long::sum);
		}
		List<Line> lines = new ArrayList<>();
		counts.forEach((i, c) -> lines.add(new Line(i, c)));
		lines.sort((a, b) -> Long.compare(b.count(), a.count()));
		return new Result(lines, skipped);
	}

	/** "9", "2 stacks + 13", "1 shulker + 3 stacks + 5" (counts stacks of the item's own stack size). */
	public static String describe(Item item, long count) {
		int stack = new ItemStack(item).getMaxStackSize();
		long shulker = 27L * stack;
		StringBuilder sb = new StringBuilder();
		long rest = count;
		if (rest >= shulker) {
			long s = rest / shulker;
			sb.append(s).append(s == 1 ? " shulker" : " shulkers");
			rest %= shulker;
		}
		if (rest >= stack && stack > 1) {
			long st = rest / stack;
			if (sb.length() > 0) sb.append(" + ");
			sb.append(st).append(st == 1 ? " stack" : " stacks");
			rest %= stack;
		}
		if (rest > 0 || sb.length() == 0) {
			if (sb.length() > 0) sb.append(" + ");
			sb.append(rest);
		}
		return sb.toString();
	}

	public static String name(Item item) {
		return new ItemStack(item).getHoverName().getString();
	}
}
