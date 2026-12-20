package dev.redstonelab;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;

import net.fabricmc.fabric.api.client.screen.v1.Screens;

/**
 * Infinite source containers: open any container (chest, barrel, hopper, dispenser, dropper, shulker box...) holding exactly one single item,
 * click "Infinite source", and from then on every slot stays full of that item. Double chests fill both halves.
 */
public final class InfiniteSources {
	private InfiniteSources() {
	}

	/** Container position -> the item it keeps full of. */
	private static final Map<BlockPos, Item> sources = new ConcurrentHashMap<>();
	private static @Nullable BlockPos lastOpened;
	private static long lastOpenedAt;

	public static Map<BlockPos, Item> all() {
		return sources;
	}

	public static boolean isSource(BlockPos pos) {
		return sources.containsKey(pos);
	}

	public static void set(BlockPos pos, Item item) {
		sources.put(pos.immutable(), item);
	}

	public static void remove(BlockPos pos) {
		sources.remove(pos);
	}

	public static void clear() {
		sources.clear();
		limits.clear();
		supplied.clear();
		contents.clear();
		ranOutAt.clear();
	}

	// ---------------------------------------------------------------- limits
	// A limit is the total number of items a source gives in a run (the start fill included). No limit = endless.

	private static final Map<BlockPos, Long> limits = new ConcurrentHashMap<>();
	/** Items the source has put in during this run, counting what was in it when the run started. */
	private static final Map<BlockPos, Long> supplied = new ConcurrentHashMap<>();
	/** Items of the source's item in the container right now (both halves of a double chest). */
	private static final Map<BlockPos, Long> contents = new ConcurrentHashMap<>();
	/** Game time a limited source gave its last item, during this run. */
	private static final Map<BlockPos, Long> ranOutAt = new ConcurrentHashMap<>();
	private static volatile boolean recount = true;
	private static volatile long runStartTime = -1, lastGameTime = -1;

	/** -1 when there is no limit. */
	public static long limit(BlockPos pos) {
		return limits.getOrDefault(pos, -1L);
	}

	public static void setLimit(BlockPos pos, long limit) {
		if (limit < 0) limits.remove(pos);
		else limits.put(pos.immutable(), limit);
		recount = true;
	}

	/** Items taken out of the source so far in this run. */
	public static long used(BlockPos pos) {
		return Math.max(0, supplied.getOrDefault(pos, 0L) - contents.getOrDefault(pos, 0L));
	}

	/** Items it can still give: what's in it plus what it may still add. -1 when endless. */
	public static long left(BlockPos pos) {
		long lim = limit(pos);
		if (lim < 0) return -1;
		return Math.max(0, lim - used(pos));
	}

	public static boolean ranOut(BlockPos pos) {
		return ranOutAt.containsKey(pos);
	}

	/** Server thread, when a run starts or stops: counting starts again from what the containers hold right now. */
	public static void resetCounts(ServerLevel level) {
		ranOutAt.clear();
		runStartTime = level.getGameTime();
		for (Map.Entry<BlockPos, Item> e : sources.entrySet()) {
			BlockPos pos = e.getKey();
			if (!(level.getBlockEntity(pos) instanceof Container c)) continue;
			long have = count(c, e.getValue());
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof ChestBlock && state.hasProperty(BlockStateProperties.CHEST_TYPE)
					&& state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE
					&& level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))) instanceof Container o) {
				have += count(o, e.getValue());
			}
			supplied.put(pos, have);
			contents.put(pos, have);
		}
	}

	/**
	 * Reads "100000", "100k", "1.5m", "2b" (any case, spaces, commas or underscores ignored). Empty, "none", "no limit",
	 * "inf" or "∞" mean no limit (-1). Returns null when it can't read it.
	 */
	public static @Nullable Long parseLimit(String text) {
		String t = text.trim().toLowerCase(java.util.Locale.ROOT).replace(",", "").replace("_", "").replace(" ", "");
		if (t.isEmpty() || t.equals("none") || t.equals("nolimit") || t.equals("inf") || t.equals("infinite") || t.equals("∞")) return -1L;
		double mul = 1;
		char last = t.charAt(t.length() - 1);
		if (last == 'k') mul = 1_000;
		else if (last == 'm') mul = 1_000_000;
		else if (last == 'b') mul = 1_000_000_000;
		if (mul > 1) t = t.substring(0, t.length() - 1);
		if (t.isEmpty()) return null;
		try {
			double v = Double.parseDouble(t) * mul;
			if (v < 0 || Double.isNaN(v) || v > 9e15) return null;
			return Math.round(v);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** 1234 -> "1.2k", 2500000 -> "2.5m". */
	public static String shortCount(long n) {
		if (n < 1_000) return Long.toString(n);
		if (n < 1_000_000) return trim(n / 1_000.0) + "k";
		if (n < 1_000_000_000) return trim(n / 1_000_000.0) + "m";
		return trim(n / 1_000_000_000.0) + "b";
	}

	private static String trim(double v) {
		String s = v >= 100 ? String.format(java.util.Locale.ROOT, "%.0f", v) : String.format(java.util.Locale.ROOT, "%.1f", v);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	// The last run's numbers, kept for Run stats after Stop (the revert refills the containers).
	private static final Map<BlockPos, Long> lastUsed = new ConcurrentHashMap<>();
	private static final Map<BlockPos, Long> lastRanOut = new ConcurrentHashMap<>();
	private static volatile long lastTicks, lastStart;

	/** Server thread, just before a run is put back: remember its numbers. */
	public static void keepLastRun() {
		lastUsed.clear();
		lastRanOut.clear();
		for (BlockPos pos : sources.keySet()) lastUsed.put(pos, used(pos));
		lastRanOut.putAll(ranOutAt);
		lastStart = runStartTime;
		lastTicks = runStartTime < 0 || lastGameTime < runStartTime ? 0 : lastGameTime - runStartTime;
	}

	/** Lines for the Run stats panel: how much each source gave, and per hour. */
	public static List<String> describe() {
		List<String> out = new java.util.ArrayList<>();
		boolean live = RunMode.isRunning();
		long ticks = live ? (runStartTime < 0 || lastGameTime < runStartTime ? 0 : lastGameTime - runStartTime) : lastTicks;
		long start = live ? runStartTime : lastStart;
		Map<BlockPos, Long> outs = live ? ranOutAt : lastRanOut;
		for (Map.Entry<BlockPos, Item> e : sources.entrySet()) {
			BlockPos pos = e.getKey();
			String name = new ItemStack(e.getValue()).getHoverName().getString();
			long used = live ? used(pos) : lastUsed.getOrDefault(pos, 0L), lim = limit(pos);
			out.add(name + " source");
			String line = "  used " + String.format(java.util.Locale.ROOT, "%,d", used) + (lim >= 0 ? " / " + String.format(java.util.Locale.ROOT, "%,d", lim) : "");
			if (ticks > 0) line += "  ·  " + String.format(java.util.Locale.ROOT, "%,.0f", Probes.perHour(used, ticks)) + "/h";
			out.add(line);
			Long at = outs.get(pos);
			if (at != null && start >= 0) {
				long t = at - start;
				out.add("  ran out after " + String.format(java.util.Locale.ROOT, "%d:%02d:%02d", t / 72000, (t / 1200) % 60, (t / 20) % 60) + " game time");
			}
		}
		return out;
	}

	/** Remembers which container was just opened, so its screen knows which block it belongs to. */
	public static void noteOpened(BlockPos pos) {
		lastOpened = pos.immutable();
		lastOpenedAt = System.currentTimeMillis();
	}

	/** Adds the "Infinite source" button to container screens opened from a block. */
	public static void onScreenInit(Minecraft mc, Screen screen, int width, int height) {
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.level == null) return;
		BlockPos pos = null;
		if (lastOpened != null && System.currentTimeMillis() - lastOpenedAt < 3000) pos = lastOpened;
		// Fallback: the container block under the crosshair (player mode), for anything opened without us seeing the click.
		if (pos == null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr) pos = bhr.getBlockPos();
		if (pos == null || !(mc.level.getBlockEntity(pos) instanceof Container)) return;

		Button[] holder = new Button[1];
		BlockPos at = pos;
		int y = Math.max(4, height / 2 - 111 - 24);
		int bw = 150, fw = 70;
		int x0 = width / 2 - (bw + 4 + fw) / 2;
		holder[0] = Button.builder(label(pos), b -> toggle(mc, acs, at, holder[0]))
				.bounds(x0, y, bw, 20)
				.build();
		Screens.getWidgets(screen).add(holder[0]);
		// Limit: how many items it gives in total. Empty = no limit. 100000, 100k, 1.5m...
		net.minecraft.client.gui.components.EditBox limitBox = new net.minecraft.client.gui.components.EditBox(mc.font, x0 + bw + 4, y, fw, 20,
				Component.literal("Limit"));
		limitBox.setMaxLength(16);
		limitBox.setHint(Component.literal("No limit").withColor(0xFF808080));
		long current = limit(pos);
		if (current >= 0) limitBox.setValue(shortCount(current).equals(Long.toString(current)) ? Long.toString(current) : shortCount(current));
		limitBox.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
				"Most items this source gives in a run: 100000, 100k, 1.5m (any case). Empty: no limit.")));
		limitBox.setResponder(text -> {
			Long v = parseLimit(text);
			limitBox.setTextColor(v == null ? 0xFFFF6B6B : 0xFFE0E0E0);
			if (v != null) {
				setLimit(at, v);
				holder[0].setMessage(label(at));
			}
		});
		Screens.getWidgets(screen).add(limitBox);
		// While it's open, remember a lone item seen in it: a hopper below may take it before you click (player mode
		// doesn't freeze time).
		recentItem = null;
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterTick(screen).register(s -> {
			// Remember the lone item for as long as the screen is open; forget it if more items go in.
			int total = 0;
			for (Slot slot : acs.getMenu().slots) {
				if (!(slot.container instanceof Inventory)) total += slot.getItem().getCount();
			}
			Item lone = loneItem(acs);
			if (lone != null) {
				recentItem = lone;
				recentAt = System.currentTimeMillis();
			} else if (total > 1) {
				recentItem = null;
			}
			// Keep the count on the button live while it's open.
			String m = holder[0].getMessage().getString();
			if (m.startsWith("Infinite") || m.startsWith("Source")) holder[0].setMessage(label(at));
		});
	}

	private static @Nullable Item recentItem;
	private static long recentAt;

	/** The item when the container holds exactly one single item, else null. */
	private static @Nullable Item loneItem(AbstractContainerScreen<?> screen) {
		int total = 0;
		Item item = null;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack st = slot.getItem();
			if (st.isEmpty()) continue;
			total += st.getCount();
			item = st.getItem();
		}
		return total == 1 ? item : null;
	}

	private static Component label(BlockPos pos) {
		if (!isSource(pos)) return Component.literal("Infinite source: off");
		long lim = limit(pos);
		if (lim < 0) return Component.literal("Infinite source: ON");
		long used = used(pos);
		if (ranOut(pos) || used >= lim) return Component.literal("Source empty · " + shortCount(used) + "/" + shortCount(lim)).withColor(0xFFF8D98A);
		return Component.literal("Source ON · " + shortCount(used) + "/" + shortCount(lim));
	}

	private static void toggle(Minecraft mc, AbstractContainerScreen<?> screen, BlockPos pos, Button button) {
		if (isSource(pos)) {
			remove(pos);
			LabHud.toast("Infinite source off");
		} else {
			// Exactly one single item in the whole container: not two, not a stack, nothing else.
			int total = 0;
			Item item = null;
			List<Slot> slots = screen.getMenu().slots;
			for (Slot slot : slots) {
				if (slot.container instanceof Inventory) continue;
				ItemStack s = slot.getItem();
				if (s.isEmpty()) continue;
				total += s.getCount();
				item = s.getItem();
			}
			if (total == 0 && recentItem != null) {
				// It was there a moment ago and a hopper took it: that's the item meant.
				total = 1;
				item = recentItem;
			}
			if (total != 1 || item == null) {
				// Said on the button itself: a message on the HUD would be hidden behind the container screen.
				button.setMessage(Component.literal(total == 0 ? "Put 1 item in first" : "Needs exactly 1 item (has " + total + ")").withColor(0xFFFF8A80));
				long until = System.currentTimeMillis() + 2000;
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterTick(screen).register(s -> {
					if (until > 0 && System.currentTimeMillis() > until && !button.getMessage().getString().startsWith("Infinite")) button.setMessage(label(pos));
				});
				return;
			}
			set(pos, item);
			supplied.put(pos.immutable(), 0L);
			recount = false;
			ranOutAt.remove(pos);
			LabHud.toast("Infinite " + new ItemStack(item).getHoverName().getString());
		}
		button.setMessage(label(pos));
	}

	/** Server tick: top every source back up to full stacks of its item, within its limit. */
	public static void serverTick(MinecraftServer server) {
		if (sources.isEmpty()) return;
		ServerLevel level = server.getLevel(RunMode.dimension());
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) level = server.getLevel(mc.level.dimension());
		if (level == null) return;
		long now = level.getGameTime();
		lastGameTime = now;
		boolean doRecount = recount;
		recount = false;
		for (Map.Entry<BlockPos, Item> e : sources.entrySet()) {
			BlockPos pos = e.getKey();
			Item item = e.getValue();
			if (!level.isLoaded(pos)) continue;
			BlockEntity be = level.getBlockEntity(pos);
			if (!(be instanceof Container c)) {
				sources.remove(pos);
				continue;
			}
			Container other = null;
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof ChestBlock && state.hasProperty(BlockStateProperties.CHEST_TYPE)
					&& state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) {
				Direction d = ChestBlock.getConnectedDirection(state);
				if (level.getBlockEntity(pos.relative(d)) instanceof Container o) other = o;
			}
			long lim = limit(pos);
			if (doRecount) {
				// Counting starts again from what it holds now; above a new, lower limit the extra is taken out.
				long have = count(c, item) + (other == null ? 0 : count(other, item));
				if (lim >= 0 && have > lim && !RunMode.isRunning()) {
					long extra = have - lim;
					extra -= take(c, item, extra);
					if (other != null && extra > 0) take(other, item, extra);
					have = lim;
				}
				supplied.put(pos, have);
			}
			long budget = lim < 0 ? Long.MAX_VALUE : Math.max(0, lim - supplied.getOrDefault(pos, 0L));
			long added = fill(c, item, budget);
			if (other != null) added += fill(other, item, budget - added);
			if (added > 0) supplied.merge(pos, added, Long::sum);
			long have = count(c, item) + (other == null ? 0 : count(other, item));
			contents.put(pos, have);
			if (lim >= 0 && RunMode.isRunning() && have == 0 && supplied.getOrDefault(pos, 0L) >= lim && !ranOutAt.containsKey(pos)) {
				ranOutAt.put(pos, now);
				String name = new ItemStack(item).getHoverName().getString();
				mc.execute(() -> LabHud.toast(name + " source ran out (" + String.format(java.util.Locale.ROOT, "%,d", lim) + " used)"));
			}
		}
	}

	private static long count(Container c, Item item) {
		long n = 0;
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (s.is(item)) n += s.getCount();
		}
		return n;
	}

	/** Takes up to {@code n} of the item out; returns how many it took. */
	private static long take(Container c, Item item, long n) {
		long took = 0;
		for (int i = c.getContainerSize() - 1; i >= 0 && took < n; i--) {
			ItemStack s = c.getItem(i);
			if (!s.is(item)) continue;
			int t = (int) Math.min(s.getCount(), n - took);
			s.shrink(t);
			c.setItem(i, s.isEmpty() ? ItemStack.EMPTY : s);
			took += t;
		}
		if (took > 0) c.setChanged();
		return took;
	}

	/** Tops slots up with the item, adding at most {@code budget}; returns how many it added. */
	private static long fill(Container c, Item item, long budget) {
		if (budget <= 0) return 0;
		ItemStack full = new ItemStack(item);
		int max = full.getMaxStackSize();
		long added = 0;
		for (int i = 0; i < c.getContainerSize() && added < budget; i++) {
			ItemStack s = c.getItem(i);
			if (s.isEmpty() || (s.is(item) && s.getCount() < max)) {
				int have = s.isEmpty() ? 0 : s.getCount();
				int give = (int) Math.min(max - have, budget - added);
				c.setItem(i, new ItemStack(item, have + give));
				added += give;
			}
			// Something else in a slot (a hopper pushed it in): left alone, so nothing is lost.
		}
		if (added > 0) c.setChanged();
		return added;
	}
}
