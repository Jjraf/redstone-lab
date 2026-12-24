package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Collection variants for the 3x3x5 wall refilled by two-sided horizontal pistons; all rigs run side by side in one world. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleCollectTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	ServerLevel lv;
	static final int FRONT = 12; // lowest z looked at is -FRONT

	/**
	 * front: hopper rows in front of the wall. opts: split = middle hoppers have two outlets, water1/water2 = stream under the wall with its source at z -1/-2,
	 * chest = double chests instead of barrels, few = side hoppers share outlets, leakLow/leakHigh = feed cells open below/above, noroof, dry = solid floor in front.
	 */
	record V(String name, int front, int fence, int swing, String opts) { boolean is(String o) { return (" " + opts + " ").contains(" " + o + " "); } }

	final class Rig {
		final V v; final BlockPos b;
		long banked, mined, picked, stored0, box0, loose0; int[] hist = new int[10]; int[] deep = new int[5];
		Rig(V v, BlockPos b) { this.v = v; this.b = b; }
		void put(int x, int y, int z, BlockState s) { lv.setBlock(b.offset(x, y, z), s, 3); }
		void put(int x, int y, int z, Block s) { put(x, y, z, s.defaultBlockState()); }
		boolean cob(int x, int y, int z) { return lv.getBlockState(b.offset(x, y, z)).is(Blocks.COBBLESTONE); }

		void build() {
			for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) for (int s = 0; s < 2; s++) {
				put(s == 0 ? -3 : 5, y, z, Blocks.OBSIDIAN);
				put(s == 0 ? -2 : 4, y, z, Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, s == 0 ? Direction.EAST : Direction.WEST));
			}
			for (int y = 0; y < 3; y++) for (int x = -1; x < 4; x++) for (int z = 0; z < 5; z++) put(x, y, z, Blocks.COBBLESTONE);
			if (!v.is("noback")) for (int y = 0; y < 3; y++) for (int x = -1; x < 4; x++) put(x, y, 5, Blocks.GLASS);
			for (int z = 0; z < 5; z++) { if (!v.is("leakHigh")) { put(-1, 3, z, Blocks.GLASS); put(3, 3, z, Blocks.GLASS); } if (!v.is("leakLow")) { put(-1, -1, z, Blocks.GLASS); put(3, -1, z, Blocks.GLASS); } }
			if (!v.is("noroof")) for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) put(x, 3, z, Blocks.GLASS);
			if (!v.is("nocheeks")) for (int y = 0; y < 3; y++) { put(-1, y, -1, Blocks.GLASS); put(3, y, -1, Blocks.GLASS); }
			for (int y = 0; y < v.fence; y++) {
				for (int z = -v.front; z < 0; z++) { put(-1, y, z, Blocks.GLASS); put(3, y, z, Blocks.GLASS); }
			}
			if (v.fence > 0) for (int x = -1; x < 4; x++) put(x, 0, -v.front - 1, Blocks.GLASS);
			if (v.is("best")) bestCollector(CobbleCollectTest.this.lv, b); else collector(CobbleCollectTest.this.lv, b, v);
			if (v.is("deep")) for (int x = 0; x < 3; x += 2) for (int z = -v.front; z < 5; z++) { var c = (net.minecraft.world.Container) lv.getBlockEntity(b.offset(x, -2, z)); for (int i = 0; i < c.getContainerSize(); i++) c.setItem(i, new net.minecraft.world.item.ItemStack(Blocks.COBBLESTONE, 64)); }
		}

		void step(int t) {
			for (int s = 0; s < 2; s++) {
				int k = Math.floorMod(t - 10 * s, 20);
				if (k == 0 || k == 4) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) put(s == 0 ? -3 : 5, y, z, k == 0 ? Blocks.REDSTONE_BLOCK : Blocks.OBSIDIAN);
				if (k == 8) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (lv.getBlockState(b.offset(s == 0 ? -1 : 3, y, z)).isAir()) put(s == 0 ? -1 : 3, y, z, Blocks.COBBLESTONE);
			}
		}
		void mine() {
			for (int z = 0; z < 5; z++) if (cob(1, 1, z)) {
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(x, y, z)) { n++; lv.destroyBlock(b.offset(x, y, z), true); }
				mined += n; hist[n]++; deep[z]++;
				return;
			}
			hist[0]++;
		}
		void pickup() { // box of a player at x 1.5, z -1.2, feet y 0, inflated by 1/0.5/1
			AABB box = new AABB(b.getX() + 0.2, b.getY() - 0.5, b.getZ() - 2.5, b.getX() + 2.8, b.getY() + 2.3, b.getZ() + 0.1);
			for (ItemEntity e : lv.getEntitiesOfClass(ItemEntity.class, box)) if (e.tickCount > 10) { picked += e.getItem().getCount(); e.discard(); }
		}
		List<ItemEntity> items() { return lv.getEntitiesOfClass(ItemEntity.class, new AABB(b.getX() - 6, b.getY() - 40, b.getZ() - 12, b.getX() + 10, b.getY() + 20, b.getZ() + 12)); }
		long loose() { long n = 0; for (ItemEntity e : items()) n += e.getItem().getCount(); return n; }
		String where() {
			Map<String, Long> m = new TreeMap<>();
			for (ItemEntity e : items()) {
				double x = e.getX() - b.getX(), y = e.getY() - b.getY() + 0.01, z = e.getZ() - b.getZ();
				boolean in = !lv.getBlockState(BlockPos.containing(e.getX(), e.getY() + 0.1, e.getZ())).getCollisionShape(lv, e.blockPosition()).isEmpty();
				String k = y < -4 ? "ground" : y >= 3 ? "above" : z < -v.front ? "beyond front" : z < 0 ? "front" : z >= 5 ? "back" : y < -0.3 ? "gap" : x < 0 || x >= 3 ? "side" : "wall y" + (int) y;
				m.merge(k + (in ? " embedded" : ""), (long) e.getItem().getCount(), Long::sum);
			}
			return m.toString();
		}
		String stuck() { // items lying below y -0.3: cell, height, age
			Map<String, long[]> m = new TreeMap<>();
			for (ItemEntity e : items()) { double y = e.getY() - b.getY(); if (y > -0.3 || y < -4) continue;
				long[] a = m.computeIfAbsent(BlockPos.containing(e.getX(), e.getY(), e.getZ()).subtract(b).toShortString() + String.format(Locale.ROOT, " y%.2f", y), k -> new long[3]); a[0] += e.getItem().getCount(); a[1]++; a[2] = Math.max(a[2], e.tickCount); }
			StringBuilder t = new StringBuilder(); m.forEach((k, a) -> t.append(k).append(" n").append(a[0]).append("/").append(a[1]).append(" age").append(a[2]).append("; ")); return t.substring(0, Math.min(560, t.length()));
		}
		long[] count(boolean clear) { // barrels, hoppers
			long[] n = new long[2];
			for (int x = -4; x <= 6; x++) for (int y = -5; y <= 4; y++) for (int z = -FRONT; z <= 7; z++) if (lv.getBlockEntity(b.offset(x, y, z)) instanceof net.minecraft.world.Container c) {
				boolean h = lv.getBlockState(b.offset(x, y, z)).is(Blocks.HOPPER);
				for (int i = 0; i < c.getContainerSize(); i++) n[h ? 1 : 0] += c.getItem(i).getCount();
				if (clear && !h && !(v.is("deep") && y > -4)) c.clearContent();
			}
			return n;
		}
		String map() { // what each barrel received (rows z from back to front, x 0..2), then what the hoppers still hold
			StringBuilder s = new StringBuilder();
			for (int k = 0; k < 2; k++) { s.append(k == 0 ? "got " : " held "); for (int z = 4; z >= -v.front; z--) { s.append(z == -1 ? "|| " : ""); for (int x = 0; x < 3; x++) { long n = 0;
				for (int y = -5; y <= -1; y++) if (lv.getBlockEntity(b.offset(x, y, z)) instanceof net.minecraft.world.Container c && lv.getBlockState(b.offset(x, y, z)).is(Blocks.HOPPER) == (k == 1)) for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
				s.append(n).append(x < 2 ? "," : " "); } } }
			return s.toString();
		}
		/** Empties the boxes between parts so that a full chest never decides the result. */
		void bank() { banked += count(false)[0] - box0; count(true); box0 = count(false)[0]; }
		void reset() { banked = mined = picked = 0; hist = new int[10]; deep = new int[5]; count(true); long[] c0 = count(false); stored0 = c0[1]; box0 = c0[0]; loose0 = loose(); }
		String report(String mode) {
			long[] c = count(false); c[0] += banked - box0; long l = loose(), got = c[0] + c[1] - stored0, lost = mined + loose0 - l - got - picked;
			return String.format(Locale.ROOT, "%s [%s] mined %d full9 %.1f%% containers %.1f%% (barrels %d, hoppers %+d) player %.1f%% loose %d->%d lost %d (%.1f%%) at %s | swings per z %s | %s", mode, v.name, mined, 100.0 * hist[9] / Arrays.stream(hist).sum(), 100.0 * got / mined, c[0], c[1] - stored0, 100.0 * picked / mined, loose0, l, lost, 100.0 * lost / mined, where(), Arrays.toString(deep), map());
		}
	}

	static BlockState hop(Direction d) { return Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, d); }

	/** The floor: everything below y 0. {@code b} is cell (0,0,0) of the wall. */
	static void collector(ServerLevel lv, BlockPos b, V v) {
		int src = v.is("water1") ? -1 : v.is("water2") ? -2 : 0; // z of the water sources, 0 = dry
		int top = src < 0 ? -2 : -1;
		BlockState glass = Blocks.GLASS.defaultBlockState();
		if (v.is("side")) { sideChests(lv, b, v.front, v.is("deep"), v.is("flip")); return; }
		for (int z = -v.front; z < 5; z++) for (int x = 0; x < 3; x++) {
			boolean split = v.is("split") && x == 1;
			Direction out = split ? (z % 2 == 0 ? Direction.WEST : Direction.EAST) : Direction.DOWN;
			if (v.is("few") && x != 1 && (z == 1 || z == 4)) out = z == 1 ? Direction.SOUTH : Direction.NORTH; // 1 -> 2, 4 -> 3
			lv.setBlock(b.offset(x, top, z), hop(out), 3);
			if (split) lv.setBlock(b.offset(x, top - 1, z), hop(Direction.DOWN), 3);
			if (out != Direction.DOWN && !split) continue;
			BlockState box = Blocks.BARREL.defaultBlockState();
			if (v.is("chest")) {
				boolean first = x < 2 ? x == 0 : Math.floorMod(z + v.front, 2) == 0, single = x == 2 && first && z == 4;
				box = Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, x < 2 ? Direction.NORTH : Direction.EAST)
					.setValue(BlockStateProperties.CHEST_TYPE, single ? ChestType.SINGLE : first ? ChestType.LEFT : ChestType.RIGHT);
			}
			lv.setBlock(b.offset(x, top - (split ? 2 : 1), z), box, 2 | 16);
		}
		if (src < 0) { // channel y -1: closed at the sides and both ends, sources in front, flows under the wall to z 4
			for (int x = -1; x < 4; x++) { lv.setBlock(b.offset(x, -1, 5), glass, 3); lv.setBlock(b.offset(x, -1, src - 1), glass, 3); }
			for (int z = src; z < 0; z++) { lv.setBlock(b.offset(-1, -1, z), glass, 3); lv.setBlock(b.offset(3, -1, z), glass, 3); }
			for (int x = 0; x < 3; x++) { lv.setBlock(b.offset(x, -2, src), glass, 3); lv.setBlock(b.offset(x, -1, src), Blocks.WATER.defaultBlockState(), 3); }
		}
		if (v.is("dry")) for (int z = -3; z < src; z++) for (int x = -1; x < 4; x++) lv.setBlock(b.offset(x, -1, z), glass, 3);
	}

	static BlockState chest(Direction facing, ChestType t) { return Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.CHEST_TYPE, t); }

	/**
	 * Best layout. y -1: hoppers under every wall cell (z 0..4) and {@code front} rows before it. Side ones empty down into double chests at y -2.
	 * Middle ones push sideways into a side hopper AND are emptied by a second hopper below, which pushes into the chest on the other side: two outlets each.
	 * deep = the same again for storage: hoppers at y -3 under the chests, chests at y -4.
	 */
	static void sideChests(ServerLevel lv, BlockPos b, int front, boolean deep, boolean flip) {
		int fl = 2 | 16, n = 5 + front;
		for (int z = -front; z < 5; z++) {
			Direction a = (Math.floorMod(z, 2) == 0) != flip ? Direction.WEST : Direction.EAST;
			for (int x = 0; x < 3; x += 2) {
				int i = z + front; // chests pair up along z from the front
				boolean first = i % 2 == 0, single = first && i == n - 1;
				ChestType t = single ? ChestType.SINGLE : first ? ChestType.LEFT : ChestType.RIGHT;
				for (int k = 0; k < (deep ? 2 : 1); k++) {
					lv.setBlock(b.offset(x, -2 - 2 * k, z), chest(Direction.EAST, t), fl);
					lv.setBlock(b.offset(x, -1 - 2 * k, z), hop(Direction.DOWN), 3);
				}
			}
			lv.setBlock(b.offset(1, -1, z), hop(a), 3);
			if (z >= 0) lv.setBlock(b.offset(1, -2, z), hop(a.getOpposite()), 3); // in front one outlet is enough
		}
	}

	/**
	 * The recommended collector, complete: hoppers and chests (3 x 2 x 6: x 0..2, y -2..-1, z -1..4) plus the glass that keeps drops in:
	 * roof (y 3), back wall (z 5) and the two cheeks that hide the feed cells from the front (x -1 and 3, z -1). {@code b} is cell (0,0,0) of the wall.
	 */
	public static void bestCollector(ServerLevel lv, BlockPos b) {
		sideChests(lv, b, 1, false, false);
		BlockState glass = Blocks.GLASS.defaultBlockState();
		for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) lv.setBlock(b.offset(x, 3, z), glass, 3);
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) lv.setBlock(b.offset(x, y, 5), glass, 3);
		for (int y = 0; y < 3; y++) { lv.setBlock(b.offset(-1, y, -1), glass, 3); lv.setBlock(b.offset(3, y, -1), glass, 3); }
	}

	static final V[] RUN = {
		new V("BEST builder",                    1, 0, 7, "best noroof nocheeks noback leakLow leakHigh"),
		new V("BEST builder at 6 gt",            1, 0, 6, "best noroof nocheeks noback leakLow leakHigh"),
		new V("BEST + second storage layer",     1, 0, 7, "side deep leakLow leakHigh"),
		new V("BEST front 2, side fences 3 high", 2, 3, 7, "side"),
	};
	final List<Rig> rigs = new ArrayList<>();
	int now = 0;

	void run(int n, boolean mine, boolean player) {
		for (int i = 0; i < n; i++, now++) {
			for (Rig r : rigs) { r.step(now); if (mine && now % r.v.swing == 0) r.mine(); }
			lv.tick(() -> true);
			if (player) for (Rig r : rigs) r.pickup();
		}
	}
	void all() {
		for (Rig r : rigs) r.build();
		run(100, false, false);
		for (Rig r : rigs) r.items().forEach(ItemEntity::discard);
		for (int mode = 0; mode < 2; mode++) {
			run(2400, true, mode == 1);
			for (Rig r : rigs) r.reset();
			int parts = mode == 0 ? 4 : 2;
			for (int part = 1; part <= parts; part++) {
				run(6300, true, mode == 1);
				if (part < parts) { StringBuilder h = new StringBuilder(); for (Rig r : rigs) h.append(r.v.name).append("=").append(r.loose()).append(" "); log("loose after part " + part + ": " + h); rigs.forEach(Rig::bank); }
				if (part == parts) for (Rig r : rigs) { log(r.report(mode == 0 ? "NOBODY" : "PLAYER")); if (mode == 0) log("  stuck " + r.stuck()); }
			}
			if (mode == 0) for (Rig r : rigs) { StringBuilder wet = new StringBuilder(); for (BlockPos q : BlockPos.betweenClosed(r.b.offset(-6, -9, -12), r.b.offset(8, 6, 10))) { BlockPos d = q.subtract(r.b); if (!lv.getFluidState(q).isEmpty() && !(d.getY() == -1 && d.getX() >= 0 && d.getX() < 3)) wet.append(d.toShortString()).append("; "); } if (wet.length() > 0) log("WET outside the channel: " + r.v.name + " " + wet.substring(0, Math.min(200, wet.length()))); }
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		TestUi.init();
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			srv.runCommand("gamemode creative @a");
			srv.runCommand("time set noon");
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			BlockPos o = feet.offset(-48, 9, 10);
			srv.runCommand("forceload add " + (o.getX() - 16) + " " + (o.getZ() - 32) + " " + (o.getX() + 112) + " " + (o.getZ() + 48));
			context.waitTicks(200);
			srv.runOnServer(s -> {
				lv = s.overworld();
				for (int i = 0; i < RUN.length; i++) rigs.add(new Rig(RUN[i], o.offset(16 * (i % 6), 0, 28 * (i / 6))));
				try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); }
			});
			log("DONE");
		}
	}
}
