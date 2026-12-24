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

	/** gap: 0 = hoppers touch the wall, 1 = air layer between, 2 = flowing water layer between. */
	record V(String name, int gap, int layers, int front, boolean roof, int canopy, int fence, boolean cheeks, boolean chain) {}

	final class Rig {
		final V v; final BlockPos b;
		long mined, picked, stored0, loose0; int[] hist = new int[10]; long full, swings;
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
			for (int y = 0; y < 3; y++) for (int x = -1; x < 4; x++) put(x, y, 5, Blocks.GLASS);
			for (int z = 0; z < 5; z++) { put(-1, 3, z, Blocks.GLASS); put(3, 3, z, Blocks.GLASS); put(-1, -1, z, Blocks.GLASS); put(3, -1, z, Blocks.GLASS); }
			if (v.roof) for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) put(x, 3, z, Blocks.GLASS);
			if (v.cheeks) for (int y = 0; y < 3; y++) { put(-1, y, -1, Blocks.GLASS); put(3, y, -1, Blocks.GLASS); }
			for (int z = -v.canopy; z < 0; z++) for (int x = -1; x < 4; x++) put(x, 3, z, Blocks.GLASS);
			for (int y = 0; y < v.fence; y++) {
				for (int z = -v.front; z < 0; z++) { put(-1, y, z, Blocks.GLASS); put(3, y, z, Blocks.GLASS); }
			}
			if (v.fence > 0) for (int x = -1; x < 4; x++) put(x, 0, -v.front - 1, Blocks.GLASS);
			collector(CobbleCollectTest.this.lv, b, v);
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
				mined += n; hist[n]++;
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
		long[] count(boolean clear) { // barrels, hoppers
			long[] n = new long[2];
			for (int x = -4; x <= 6; x++) for (int y = -5; y <= 4; y++) for (int z = -FRONT; z <= 7; z++) if (lv.getBlockEntity(b.offset(x, y, z)) instanceof net.minecraft.world.Container c) {
				boolean h = lv.getBlockState(b.offset(x, y, z)).is(Blocks.HOPPER);
				for (int i = 0; i < c.getContainerSize(); i++) n[h ? 1 : 0] += c.getItem(i).getCount();
				if (clear && !h) c.clearContent();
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
		void reset() { mined = picked = 0; hist = new int[10]; count(true); stored0 = count(false)[1]; loose0 = loose(); }
		String report(String mode) {
			long[] c = count(false); long l = loose(), got = c[0] + c[1] - stored0, lost = mined + loose0 - l - got - picked;
			return String.format(Locale.ROOT, "%s [%s] mined %d full9 %.1f%% containers %.1f%% (barrels %d, hoppers %+d) player %.1f%% loose %d->%d lost %d (%.1f%%) at %s | %s", mode, v.name, mined, 100.0 * hist[9] / Arrays.stream(hist).sum(), 100.0 * got / mined, c[0], c[1] - stored0, 100.0 * picked / mined, loose0, l, lost, 100.0 * lost / mined, where(), map());
		}
	}

	static BlockState hop(Direction d) { return Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, d); }

	/** The floor: everything below y 0. {@code b} is cell (0,0,0) of the wall. */
	static void collector(ServerLevel lv, BlockPos b, V v) {
		int top = v.gap > 0 ? -2 : -1;
		for (int z = -v.front; z < 5; z++) for (int x = 0; x < 3; x++) {
			int h = z < 0 && v.gap == 1 ? -1 : top;
			for (int i = 0; i < v.layers; i++) lv.setBlock(b.offset(x, h - i, z), hop(v.chain && x != 1 ? (x == 0 ? Direction.EAST : Direction.WEST) : Direction.DOWN), 3);
			if (!v.chain || x == 1) lv.setBlock(b.offset(x, h - v.layers, z), Blocks.BARREL.defaultBlockState(), 3);
		}
		if (v.gap > 0) {
			for (int x = -1; x < 4; x++) lv.setBlock(b.offset(x, -1, v.gap == 2 ? 6 : 5), Blocks.GLASS.defaultBlockState(), 3);
			if (v.gap == 2) {
				for (int z = -v.front; z < 6; z++) { lv.setBlock(b.offset(-1, -1, z), Blocks.GLASS.defaultBlockState(), 3); lv.setBlock(b.offset(3, -1, z), Blocks.GLASS.defaultBlockState(), 3); }
				for (int x = -1; x < 4; x++) lv.setBlock(b.offset(x, -1, -v.front - 1), Blocks.GLASS.defaultBlockState(), 3);
				for (int x = 0; x < 3; x++) { lv.setBlock(b.offset(x, -2, 5), Blocks.GLASS.defaultBlockState(), 3); lv.setBlock(b.offset(x, -1, 5), Blocks.WATER.defaultBlockState(), 3); }
			}
		}
	}

	static final V[] RUN = {
		//      name                       gap lay fr roof  can fence cheeks chain
		new V("A 15 hoppers, bare",         0, 1, 0, false, 0, 0, false, false),
		new V("B 15 hoppers, roof",         0, 1, 0, true,  0, 0, true,  false),
		new V("C roof, front 1",            0, 1, 1, true,  0, 0, true,  false),
		new V("D roof, front 2",            0, 1, 2, true,  0, 0, true,  false),
		new V("E roof, front 3, fence 1",   0, 1, 3, true,  0, 1, true,  false),
		new V("F as E, no roof",            0, 1, 3, false, 0, 1, true,  false),
		new V("G as E, 2 hopper layers",    0, 2, 3, true,  0, 1, true,  false),
		new V("H as E, air gap",            1, 1, 3, true,  0, 1, true,  false),
		new V("I water gap, front 2",       2, 1, 2, true,  0, 1, true,  false),
		new V("J as E, canopy, fence 3",    0, 1, 3, true,  3, 3, true,  false),
		new V("K as E, side hoppers chain", 0, 1, 3, true,  0, 1, true,  true),
		new V("L air gap, front 0",         1, 1, 0, true,  0, 0, true,  false),
	};
	final List<Rig> rigs = new ArrayList<>();
	int now = 0;

	void run(int n, boolean mine, boolean player) {
		for (int i = 0; i < n; i++, now++) {
			for (Rig r : rigs) { r.step(now); if (mine && now % 7 == 0) r.mine(); }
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
			for (int part = 1; part <= 2; part++) {
				run(6300, true, mode == 1);
				if (part == 2) for (Rig r : rigs) log(r.report(mode == 0 ? "NOBODY" : "PLAYER"));
			}
			if (mode == 0) for (Rig r : rigs) { int wet = 0; for (BlockPos q : BlockPos.betweenClosed(r.b.offset(-6, 0, -12), r.b.offset(8, 6, 10))) if (!lv.getFluidState(q).isEmpty()) wet++; if (wet > 0) log("WET at or above y 0: " + r.v.name + " " + wet); }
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
