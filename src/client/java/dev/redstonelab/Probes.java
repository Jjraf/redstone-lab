package dev.redstonelab;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Probes watch containers (chests, hoppers, barrels, dispensers...) during a run.
 * Every game tick the server side compares each probed container with the tick before and counts
 * items that arrived and items that left, plus how often it was backed up: a hopper holding items it can't pass on,
 * or any other container being completely full.
 */
public final class Probes {
	private Probes() {
	}

	public static final class Probe {
		public final BlockPos pos;
		public volatile String name = "Container";
		final Map<Item, Integer> last = new HashMap<>();
		public final Map<Item, Long> in = new java.util.concurrent.ConcurrentHashMap<>();
		public final Map<Item, Long> out = new java.util.concurrent.ConcurrentHashMap<>();
		public volatile long ticks;
		public volatile long fullTicks;
		public volatile int items;
		public volatile int capacity;
		public volatile boolean missing;
		long lastGameTime = Long.MIN_VALUE;
		long lastOutTime;

		Probe(BlockPos pos) {
			this.pos = pos;
		}

		void reset() {
			last.clear();
			in.clear();
			out.clear();
			ticks = 0;
			fullTicks = 0;
			lastGameTime = Long.MIN_VALUE;
		}

		public long totalIn() {
			return in.values().stream().mapToLong(Long::longValue).sum();
		}

		public long totalOut() {
			return out.values().stream().mapToLong(Long::longValue).sum();
		}

		public double fillFraction() {
			return capacity == 0 ? 0 : (double) items / capacity;
		}

		public double backedUpFraction() {
			return ticks == 0 ? 0 : (double) fullTicks / ticks;
		}
	}

	private static final List<Probe> probes = new CopyOnWriteArrayList<>();

	public static List<Probe> all() {
		return probes;
	}

	public static boolean has(BlockPos pos) {
		return find(pos) != null;
	}

	private static @Nullable Probe find(BlockPos pos) {
		for (Probe p : probes) if (p.pos.equals(pos)) return p;
		return null;
	}

	/** O: add or remove a probe on the block under the cursor. */
	public static void toggle(@Nullable BlockPos pos, @Nullable BlockEntity be) {
		if (pos == null) return;
		Probe existing = find(pos);
		if (existing != null) {
			probes.remove(existing);
			LabHud.toast("Probe removed");
			return;
		}
		if (!(be instanceof Container)) {
			LabHud.toast("Probes go on containers: chests, hoppers, barrels, dispensers");
			return;
		}
		Probe p = new Probe(pos.immutable());
		p.name = be.getBlockState().getBlock().getName().getString();
		probes.add(p);
		LabHud.toast("Probe added on " + p.name + " · it counts items during Run");
	}

	public static void add(BlockPos pos, String name) {
		if (find(pos) != null) return;
		Probe p = new Probe(pos.immutable());
		p.name = name;
		probes.add(p);
	}

	public static void clear() {
		probes.clear();
	}

	/** Called when a run starts: counting starts from zero. */
	public static void resetCounts() {
		for (Probe p : probes) p.reset();
	}

	/** Server tick: sample every probe once per game tick while a run is going and not paused. */
	public static void serverTick(MinecraftServer server) {
		if (!RunMode.isRunning() || probes.isEmpty()) return;
		ServerLevel level = server.getLevel(RunMode.dimension());
		if (level == null) return;
		long now = level.getGameTime();
		for (Probe p : probes) {
			if (p.lastGameTime == now) continue;
			BlockEntity be = level.getBlockEntity(p.pos);
			if (!(be instanceof Container c)) {
				p.missing = true;
				continue;
			}
			p.missing = false;

			boolean passThrough = be instanceof net.minecraft.world.level.block.entity.HopperBlockEntity;
			Map<Item, Integer> counts = new HashMap<>();
			int total = 0, capacity = 0;
			boolean full = true;
			for (int i = 0; i < c.getContainerSize(); i++) {
				ItemStack s = c.getItem(i);
				int max = s.isEmpty() ? 64 : s.getMaxStackSize();
				capacity += max;
				if (s.isEmpty()) {
					full = false;
					continue;
				}
				if (s.getCount() < max) full = false;
				counts.merge(s.getItem(), s.getCount(), Integer::sum);
				total += s.getCount();
			}

			if (p.lastGameTime == Long.MIN_VALUE) {
				p.lastOutTime = now;
			} else {
				long steps = Math.max(1, now - p.lastGameTime);
				p.ticks += steps;
				boolean left = false;
				for (Map.Entry<Item, Integer> e : counts.entrySet()) {
					int diff = e.getValue() - p.last.getOrDefault(e.getKey(), 0);
					if (diff > 0) p.in.merge(e.getKey(), (long) diff, Long::sum);
					else if (diff < 0) {
						p.out.merge(e.getKey(), (long) -diff, Long::sum);
						left = true;
					}
				}
				for (Map.Entry<Item, Integer> e : p.last.entrySet()) {
					if (!counts.containsKey(e.getKey())) {
						p.out.merge(e.getKey(), (long) e.getValue(), Long::sum);
						left = true;
					}
				}
				if (left) p.lastOutTime = now;
				// Backed up: a hopper holding items that hasn't passed one on for longer than its 8-tick cooldown;
				// any other container when it is completely full.
				boolean stuck = passThrough ? total > 0 && now - p.lastOutTime > 8 : full;
				if (stuck) p.fullTicks += steps;
			}
			p.last.clear();
			p.last.putAll(counts);
			p.items = total;
			p.capacity = capacity;
			p.lastGameTime = now;
		}
	}

	// ---------------------------------------------------------------- report

	public static double perHour(long count, long ticks) {
		return ticks <= 0 ? 0 : count * 72000.0 / ticks;
	}

	public static String rate(double perHour) {
		if (perHour >= 10000) return String.format("%.1fk", perHour / 1000);
		return String.format("%.0f", perHour);
	}

	public static String duration(double hours) {
		if (Double.isInfinite(hours) || Double.isNaN(hours) || hours > 999) return "never";
		long mins = Math.round(hours * 60);
		if (mins < 60) return mins + " min";
		return (mins / 60) + " h " + (mins % 60) + " min";
	}

	private static String itemName(Item item) {
		return new ItemStack(item).getHoverName().getString();
	}

	/** Lines for one probe, used by the HUD and by /lab stats. */
	public static List<String> describe(Probe p) {
		long ticks = p.ticks;
		List<String> lines = new ArrayList<>();
		lines.add(p.name + " " + p.pos.getX() + " " + p.pos.getY() + " " + p.pos.getZ() + (p.missing ? "  (gone)" : ""));
		List<Map.Entry<Item, Long>> ins = new ArrayList<>(p.in.entrySet());
		ins.sort(Map.Entry.<Item, Long>comparingByValue(Comparator.reverseOrder()));
		List<Map.Entry<Item, Long>> outs = new ArrayList<>(p.out.entrySet());
		outs.sort(Map.Entry.<Item, Long>comparingByValue(Comparator.reverseOrder()));
		int shown = 0;
		for (Map.Entry<Item, Long> e : ins) {
			if (shown++ == 3) break;
			lines.add("  in  " + rate(perHour(e.getValue(), ticks)) + "/h  " + itemName(e.getKey()) + "  (" + e.getValue() + ")");
		}
		shown = 0;
		for (Map.Entry<Item, Long> e : outs) {
			if (shown++ == 2) break;
			lines.add("  out " + rate(perHour(e.getValue(), ticks)) + "/h  " + itemName(e.getKey()) + "  (" + e.getValue() + ")");
		}
		if (ins.isEmpty() && outs.isEmpty()) lines.add("  nothing moved yet");
		double net = perHour(p.totalIn() - p.totalOut(), ticks);
		String fill = String.format("  %.0f%% full", p.fillFraction() * 100);
		if (net > 0 && p.capacity > p.items) fill += " · full in " + duration((p.capacity - p.items) / net);
		lines.add(fill);
		if (p.backedUpFraction() > 0.2) lines.add(String.format("  backed up %.0f%% of the time", p.backedUpFraction() * 100));
		return lines;
	}
}
