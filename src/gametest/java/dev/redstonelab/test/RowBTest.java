package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.entity.item.ItemEntity;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** Row machine B: three stepped rows fed from both ends, ten generators per slice, ring clock, collector under the wall. */
@SuppressWarnings("UnstableApiUsage")
public class RowBTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	BlockPos o; ServerLevel lv;
	static final Block ST = Blocks.SMOOTH_STONE, OB = Blocks.OBSIDIAN, C = Blocks.COBBLESTONE, EYE = Blocks.OBSERVER;
	static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST, U = Direction.UP, D = Direction.DOWN;
	static final BlockPos MIN = new BlockPos(-7, -3, -1), MAX = new BlockPos(9, 6, 6);
	final LinkedHashMap<BlockPos, BlockState> plan = new LinkedHashMap<>();
	void put(int x, int y, int z, BlockState b) { BlockState old = plan.put(new BlockPos(x, y, z), b); if (old != null) log("CLASH " + x + "," + y + "," + z + " " + old + " -> " + b); }
	void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }
	void line(int x, int y, Block b) { for (int z = 0; z < 5; z++) if (b != C || !plan.containsKey(new BlockPos(x, y, z))) put(x, y, z, b); }
	void line(int x, int y, Block b, Direction d) { for (int z = 0; z < 5; z++) face(x, y, z, b, d); }
	void face(int x, int y, int z, Block b, Direction d) { put(x, y, z, b.defaultBlockState().setValue(BlockStateProperties.FACING, d)); }
	void dust(int x, int y, int z) { put(x, y, z, Blocks.REDSTONE_WIRE.defaultBlockState().setValue(BlockStateProperties.NORTH_REDSTONE, RedstoneSide.SIDE).setValue(BlockStateProperties.SOUTH_REDSTONE, RedstoneSide.SIDE).setValue(BlockStateProperties.EAST_REDSTONE, RedstoneSide.SIDE).setValue(BlockStateProperties.WEST_REDSTONE, RedstoneSide.SIDE)); }
	void rep(int x, int y, int z, Direction out, int gt) { put(x, y, z, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out.getOpposite()).setValue(BlockStateProperties.DELAY, gt / 2)); }
	void st(int x, int y, int z) { put(x, y, z, ST); }
	void fluid(int x, int y, boolean lava) { for (int z = 0; z < 5; z++) if (lava) put(x, y, z, Blocks.LAVA); else put(x, y, z, CobbleGameTest.WATER); if (lava) { st(x, y, -1); st(x, y, 5); } }
	void chain(int x, int y, boolean a) {
		for (int z = 5; z >= 0; z--) {
			if (a ? z % 2 == 0 : z == 3 || z == 1) { if (a) put(x, y, z, Blocks.NOTE_BLOCK); else face(x, y, z, Blocks.DROPPER, D); }
			else if (z == 0) st(x, y, z);
			else face(x, y, z, EYE, S);
		}
	}
	void plan() {
		plan.clear();
		for (int x = -2; x <= 4; x++) line(x, 2, C);
		for (int x = -3; x <= 5; x++) line(x, 1, C);
		for (int x = -5; x <= 7; x++) line(x, 0, C);
		for (int m = 0; m < 2; m++) {
			Direction in = m == 0 ? E : W; boolean l = m == 0;
			line(l ? -3 : 5, 2, Blocks.PISTON, in); line(l ? -4 : 6, 1, Blocks.PISTON, in); line(l ? -6 : 8, 0, Blocks.PISTON, in);
			line(l ? -4 : 6, 2, OB); line(l ? -6 : 8, 1, OB); line(l ? -7 : 9, 0, OB);
			for (int z = 0; z < 5; z++) { dust(l ? -4 : 6, 3, z); dust(l ? -6 : 8, 2, z); }
			// outer column, fed from above and below
			int x5 = l ? -5 : 7; for (int y = -1; y <= 4; y++) line(x5, y, C);
			line(x5, 5, Blocks.PISTON, D); line(x5, 6, OB); line(x5, -2, Blocks.PISTON, U); line(x5, -3, OB);
			// column to the middle row, from below
			int x3 = l ? -3 : 5; line(x3, -1, C); line(x3, -2, Blocks.PISTON, U); line(x3, 3, OB);
			// column to the top row, from above
			int x2 = l ? -2 : 4; line(x2, 3, C); line(x2, 4, C); line(x2, 5, Blocks.PISTON, D);
			line(l ? -6 : 8, 3, ST); line(l ? -7 : 9, 4, ST); line(l ? -1 : 3, 3, ST); line(l ? -4 : 6, 5, ST);
			for (int y = 0; y < 3; y++) put(l ? -1 : 3, y, -1, Blocks.GLASS);
		}
		for (int x = 0; x < 3; x += 2) { line(x, 3, C); line(x, 4, C); line(x, 5, Blocks.PISTON, D); }
		line(1, 3, ST);
		for (int x : new int[] {-6, -1, 3, 8}) fluid(x, 4, true);
		for (int x : new int[] {-4, -3, 1, 5, 6}) fluid(x, 4, false);
		for (int x : new int[] {-4, 6}) fluid(x, -1, true);
		for (int x : new int[] {-6, -2, 4, 8}) fluid(x, -1, false);
		for (int x : new int[] {-7, -1, 3, 9}) { chain(x, -3, true); for (int z = 0; z < 5; z += 2) st(x, -2, z); }
		line(-6, -3, EYE, W); line(-2, -3, EYE, E); line(4, -3, EYE, W); line(8, -3, EYE, E);
		for (int x : new int[] {-4, 6}) line(x, -2, ST);
		for (int x : new int[] {-3, 5}) line(x, -3, ST);
		for (int x : new int[] {-2, 4}) line(x, -2, OB);
		// top dust
		for (int x = -4; x <= 6; x += 2) for (int z = 0; z < 5; z++) dust(x, 6, z);
		for (int x = -4; x <= 6; x++) if (x != 4) { dust(x, 6, 5); st(x, 5, 5); }
		// bottom dust
		for (int x = -7; x <= 9; x++) { dust(x, -2, 6); if (x == -7 || x == -1 || x == 3 || x == 9) put(x, -3, 6, Blocks.NOTE_BLOCK); else st(x, -3, 6); }
		st(6, -1, 6); dust(4, -1, 5); st(4, -2, 5); dust(3, -1, 5); st(3, -2, 5);
		// ring clock
		put(7, 1, 5, ST);
		put(7, 1, 6, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, S).setValue(BlockStateProperties.LIT, false));
		put(7, 0, 5, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.CEILING).setValue(BlockStateProperties.HORIZONTAL_FACING, S).setValue(BlockStateProperties.POWERED, true));
		rep(6, 1, 6, W, 2); face(6, 0, 6, EYE, U);
		rep(5, 1, 6, W, 8); st(5, 0, 6);
		rep(4, 1, 6, W, 6); st(4, 0, 6);
		dust(3, 1, 6); st(3, 0, 6); dust(3, 1, 5); st(3, 0, 5);
		rep(4, 1, 5, E, 2); face(4, 0, 5, EYE, U);
		rep(5, 1, 5, E, 8); st(5, 0, 5);
		rep(6, 1, 5, E, 2); st(6, 0, 5);
		// row bus
		face(4, 2, 6, EYE, D); face(7, 2, 6, EYE, D); st(5, 2, 6); st(6, 2, 6); st(8, 2, 6);
		for (int x = 4; x <= 8; x++) dust(x, 3, 6);
		rep(6, 3, 5, N, 2); st(6, 2, 5); rep(8, 3, 5, N, 2); st(8, 2, 5);
		dust(4, 3, 5); st(4, 2, 5); rep(3, 3, 5, W, 2); st(3, 2, 5);
		for (int x = 2; x >= -5; x--) { dust(x, 3, 5); st(x, 2, 5); }
		dust(-6, 2, 5); st(-6, 1, 5);
		// from the bus to the top dust, 8 gt
		face(6, 4, 6, EYE, D); face(5, 4, 6, EYE, E); face(4, 4, 6, EYE, E); face(4, 5, 6, EYE, D);
		dust(4, 6, 6); dust(4, 6, 5); st(4, 5, 5);
		for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++) put(x, y, 5, Blocks.GLASS);
	}

	static boolean late(BlockState b) { return b.is(Blocks.REDSTONE_WIRE) || b.is(Blocks.REPEATER) || b.is(Blocks.REDSTONE_WALL_TORCH) || b.is(Blocks.LEVER); }
	static int rank(BlockState b) { return b.is(Blocks.LAVA) ? 3 : b.is(Blocks.LEVER) ? 1 : late(b) ? 2 : 0; }
	void clear(BlockPos c) { for (int x = -10; x <= 12; x++) for (int y = -5; y <= 9; y++) for (int z = -5; z <= 9; z++) lv.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16); }
	void build() {
		plan(); clear(o);
		for (int r = 0; r < 4; r++) for (var e : plan.entrySet()) if (rank(e.getValue()) == r && (r < 3 || e.getKey().getZ() == 2)) lv.setBlock(o.offset(e.getKey()), e.getValue(), 3);
		CobbleCollectTest.sideChests(lv, o, 1, false, false);
		for (var e : plan.entrySet()) if (e.getValue().is(Blocks.REDSTONE_WIRE)) { BlockPos q = o.offset(e.getKey()); lv.setBlock(q, Block.updateFromNeighbourShapes(lv.getBlockState(q), lv, q), 3); lv.updateNeighborsAt(q, Blocks.REDSTONE_WIRE); }
	}
	void tick(int n) { for (int i = 0; i < n; i++) lv.tick(() -> true); }
	void lever(BlockPos at, boolean run) { BlockPos l = at.offset(7, 0, 5); lv.setBlock(l, lv.getBlockState(l).setValue(BlockStateProperties.POWERED, !run), 3); lv.updateNeighborsAt(l, Blocks.LEVER); lv.updateNeighborsAt(l.above(), Blocks.LEVER); }
	boolean cob(BlockPos at, int x, int y, int z) { return lv.getBlockState(at.offset(x, y, z)).is(C); }
	void take(BlockPos at, int x, int y, int z, boolean drops) { if (drops) lv.destroyBlock(at.offset(x, y, z), true); else lv.setBlock(at.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3); }
	List<ItemEntity> items() { List<ItemEntity> g = new ArrayList<>(); for (var e : lv.getAllEntities()) if (e instanceof ItemEntity ie) g.add(ie); return g; }
	long loose() { long n = 0; for (var e : items()) n += e.getItem().getCount(); return n; }
	long banked;
	long boxes(BlockPos at, boolean empty) { long n = 0;
		for (int x = 0; x < 3; x++) for (int y = -2; y < 0; y++) for (int z = -1; z < 5; z++) if (lv.getBlockEntity(at.offset(x, y, z)) instanceof net.minecraft.world.Container c) { for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount(); if (empty) c.clearContent(); }
		return n; }
	int leak(BlockPos at) { int n = 0; for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -3; z < 5; z++) if (!lv.getFluidState(at.offset(x, y, z)).isEmpty()) n++; return n; }

	/** swing 0 = every finished block is taken every tick. */
	String mine(BlockPos at, int swing, int phase, int ticks, boolean drops) {
		int mined = 0, none = 0; int[] hist = new int[10], deep = new int[5];
		for (int t = 0; t < ticks; t++) {
			lv.tick(() -> true);
			if (drops && t % 1500 == 1499) banked += boxes(at, true);
			if ((t + phase) % Math.max(swing, 1) != 0) continue;
			boolean hit = false;
			for (int z = 0; z < 5; z++) {
				if (swing > 0 && !cob(at, 1, 1, z)) continue;
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) { n++; take(at, x, y, z, drops); }
				mined += n; hist[n]++; deep[z]++; hit = true;
				if (swing > 0) break;
			}
			if (!hit) none++;
		}
		int cuts = 0; for (int i = 1; i < 10; i++) cuts += hist[i];
		last = mined;
		return String.format(Locale.ROOT, "swing %d: %d in %d gt = %d/h, full 9s %.1f%% %s, swings with nothing %d, per z %s, fluid in wall %d", swing, mined, ticks, mined * 72000L / ticks, cuts == 0 ? 0 : 100.0 * hist[9] / cuts, Arrays.toString(hist), none, Arrays.toString(deep), leak(at));
	}
	int last;
	String diff(BlockPos at, Clipboard c) {
		Map<String, Integer> d = new TreeMap<>();
		for (Clipboard.Entry e : c.entries()) { BlockState now = lv.getBlockState(at.offset(MIN).offset(e.offset())); if (now.getBlock() != e.state().getBlock()) d.merge(e.state().getBlock().getName().getString() + "->" + now.getBlock().getName().getString() + "@" + e.offset().offset(MIN).toShortString(), 1, Integer::sum); }
		return d.size() + " changed " + d.keySet().stream().limit(20).toList();
	}
	void trace(BlockPos at, int n) {
		int[][] cells = {{7, 1, 6}, {6, 1, 6}, {4, 1, 6}, {4, 1, 5}, {5, 3, 6}, {-6, -1, 6}, {8, -1, 6}, {4, 6, 6}, {-4, 6, 0}, {-4, 3, 0}, {-6, 2, 0}, {6, 3, 0}, {8, 2, 0}, {-5, 5, 0}, {0, 5, 2}, {7, 5, 4}, {-5, -2, 4}, {-5, -2, 3}, {-3, -2, 0}, {7, -2, 1}, {5, -2, 2}, {-3, 2, 2}, {-4, 1, 2}, {-6, 0, 2}, {5, 2, 2}, {6, 1, 2}, {8, 0, 2}, {0, 4, 0}, {-5, 4, 2}, {-5, -1, 0}, {5, -1, 4}};
		String[] last = new String[cells.length]; StringBuilder[] b = new StringBuilder[cells.length];
		for (int i = 0; i < cells.length; i++) { b[i] = new StringBuilder(); last[i] = sig(at, cells[i]); }
		for (int t = 1; t <= n; t++) { tick(1); for (int i = 0; i < cells.length; i++) { String s = sig(at, cells[i]); if (!s.equals(last[i])) { b[i].append(t).append(s).append(' '); last[i] = s; } } wipe(at); }
		for (int i = 0; i < cells.length; i++) log("trace " + Arrays.toString(cells[i]) + " " + b[i]);
	}
	int wipe(BlockPos at) { int n = 0; for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (cob(at, x, y, z)) { n++; take(at, x, y, z, false); } return n; }
	String sig(BlockPos at, int[] c) {
		BlockState s = lv.getBlockState(at.offset(c[0], c[1], c[2]));
		if (s.is(Blocks.REDSTONE_WIRE)) return "=" + s.getValue(BlockStateProperties.POWER);
		if (s.is(Blocks.REPEATER)) return s.getValue(BlockStateProperties.POWERED) ? "+" : "-";
		if (s.is(Blocks.REDSTONE_WALL_TORCH)) return s.getValue(BlockStateProperties.LIT) ? "+" : "-";
		if (s.is(Blocks.PISTON)) return s.getValue(BlockStateProperties.EXTENDED) ? "E" : "R";
		return s.is(C) ? "c" : s.isAir() ? "." : s.is(Blocks.PISTON_HEAD) ? "h" : s.is(Blocks.MOVING_PISTON) ? "m" : "?" + s.getBlock().getName().getString();
	}
	void per(BlockPos at) {
		int[][] row = new int[3][5]; Map<String, int[]> gens = new TreeMap<>(); boolean[] was = new boolean[50];
		int[] gx = {-5, -2, 0, 2, 4, 7, -5, -3, 5, 7};
		for (int t = 0; t < 600; t++) { tick(1);
			for (int i = 0; i < 10; i++) for (int z = 0; z < 5; z++) { boolean c = cob(at, gx[i], i < 6 ? 4 : -1, z); if (c && !was[i * 5 + z]) gens.computeIfAbsent((i < 6 ? "top" : "low") + gx[i], k -> new int[5])[z]++; was[i * 5 + z] = c; }
			for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (cob(at, x, y, z)) { take(at, x, y, z, false); row[y][z]++; } }
		StringBuilder b = new StringBuilder(); gens.forEach((k, v) -> b.append(k).append(Arrays.toString(v)).append(' '));
		log("600 gt, blocks per row y and z (60 = 3 per 30 gt): " + Arrays.deepToString(row) + " | stones formed per generator and z (20 = every beat): " + b);
	}
	static final int[] GX = {-5, -2, 0, 2, 4, 7, -5, -3, 5, 7};
	/** Phase (tick mod 30, relative to the ring torch flipping at 0) of every lava cell's scheduled tick; - = none. */
	@SuppressWarnings("unchecked")
	String phases(BlockPos at) {
		Map<BlockPos, Long> due = new HashMap<>();
		for (int cx = (at.getX() - 10) >> 4; cx <= (at.getX() + 12) >> 4; cx++) for (int cz = (at.getZ() - 4) >> 4; cz <= (at.getZ() + 9) >> 4; cz++)
			((net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.material.Fluid>) lv.getChunk(cx, cz).getFluidTicks()).getAll().forEach(t -> due.put(t.pos(), t.triggerTick()));
		StringBuilder b = new StringBuilder();
		for (int[] l : new int[][] {{-6, 4}, {-1, 4}, {3, 4}, {8, 4}, {-4, -1}, {6, -1}}) { b.append(l[0]).append(l[1] > 0 ? "top[" : "low["); for (int z = 0; z < 5; z++) { Long d = due.get(at.offset(l[0], l[1], z)); b.append(!lv.getBlockState(at.offset(l[0], l[1], z)).is(Blocks.LAVA) ? "GONE " : d == null ? "- " : Math.floorMod(d - zero, 30) + " "); } b.append("] "); }
		return b.toString();
	}
	long zero;
	/** Counts strokes that moved a stone: the cell in front of the generator is a moving cobblestone right after the piston fires. */
	String work(BlockPos at, int ticks, int swing) {
		int[][] good = new int[10][5], dry = new int[10][5], stuck = new int[10][5]; boolean[][] was = new boolean[10][5];
		for (int t = 0; t < ticks; t++) { lv.tick(() -> true);
			for (int i = 0; i < 10; i++) for (int z = 0; z < 5; z++) { boolean top = i < 6; BlockState p = lv.getBlockState(at.offset(GX[i], top ? 5 : -2, z)); boolean ex = p.is(Blocks.PISTON) && p.getValue(BlockStateProperties.EXTENDED);
				if (ex && !was[i][z]) { if (lv.getBlockState(at.offset(GX[i], top ? 3 : 0, z)).is(Blocks.MOVING_PISTON)) good[i][z]++; else dry[i][z]++; } was[i][z] = ex; }
			if (swing == 0) wipe(at); else if (t % swing == 0) for (int z = 0; z < 5; z++) if (cob(at, 1, 1, z)) { for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) take(at, x, y, z, false); break; } }
		StringBuilder b = new StringBuilder(); for (int i = 0; i < 10; i++) b.append(i < 6 ? "top" : "low").append(GX[i]).append(Arrays.toString(good[i])).append(' '); return b.toString();
	}
	/** Everything that schedules a tick for a lava cell that had none, or finds the piston head in the way. */
	@SuppressWarnings("unchecked")
	void watch(BlockPos at, int ticks) {
		String prev = phases(at); int lines = 0;
		for (int t = 0; t < ticks && lines < 40; t++) { lv.tick(() -> true); if (t % 7 == 0) for (int z = 0; z < 5; z++) if (cob(at, 1, 1, z)) { for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) take(at, x, y, z, false); break; }
			String now = phases(at); if (!now.equals(prev)) { log("phase at " + Math.floorMod(lv.getGameTime() - zero, 30) + ": " + now); lines++; prev = now; } }
	}
	/** Why a swing is short: clock phase, slice, gt since that slice was last mined, missing cells (. air, m moving). */
	void shorts(BlockPos at, int swing, int ticks) {
		int[] age = new int[5]; Map<String, Integer> why = new TreeMap<>(); int lines = 0;
		for (int t = 0; t < ticks; t++) { lv.tick(() -> true); for (int z = 0; z < 5; z++) age[z]++;
			if (t % swing != 0) continue; int hit = -1, n = 0; long ph = Math.floorMod(lv.getGameTime() - zero, 30);
			for (int z = 0; z < 5 && hit < 0; z++) if (cob(at, 1, 1, z)) hit = z;
			StringBuilder b = new StringBuilder();
			for (int z = 0; z < 5; z++) { if (hit >= 0 && z != hit) continue; b.append(" z").append(z).append(" age ").append(age[z]).append(' '); for (int y = 2; y >= 0; y--) { for (int x = 0; x < 3; x++) b.append(sig(at, new int[] {x, y, z})); b.append('/'); }
				b.append(" feeds "); for (int[] c : new int[][] {{-2, 2}, {4, 2}, {-3, 1}, {5, 1}, {-5, 0}, {7, 0}}) b.append(sig(at, new int[] {c[0], c[1], z})); b.append(" gens "); for (int i = 0; i < 10; i++) b.append(sig(at, new int[] {GX[i], i < 6 ? 4 : -1, z})); }
			if (hit >= 0) for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, hit)) { n++; take(at, x, y, hit, false); }
			if (n < 9 && t > 300 && lines++ < 30) log("short " + n + " at phase " + ph + b);
			if (hit >= 0) age[hit] = 0; }
	}
	void swings(BlockPos at, String name, boolean drops) {
		for (int sw : new int[] {0, 5, 6, 7, 8}) { tick(150); mine(at, sw, 0, 300, false); log(name + " " + mine(at, sw, 0, 2100, false)); }
	}

	void all() throws Exception {
		build(); tick(200);
		Clipboard clip = Clipboard.copy(lv, o.offset(MIN), o.offset(MAX));
		log("size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + clip.blockCount());
		StringBuilder miss = new StringBuilder();
		for (var e : plan.entrySet()) if (!lv.getBlockState(o.offset(e.getKey())).is(e.getValue().getBlock())) miss.append(e.getKey().toShortString()).append(e.getValue().getBlock().getName().getString()).append("->").append(lv.getBlockState(o.offset(e.getKey())).getBlock().getName().getString()).append("; ");
		log("built, wrong: " + miss);
		zero = lv.getGameTime() + 2; lever(o, true); trace(o, 64); tick(100); log("built work 600 gt, all taken: " + work(o, 600, 0));
		for (int sw : new int[] {6, 7}) { tick(150); mine(o, sw, 0, 300, false); log("built " + mine(o, sw, 0, 2100, false)); }
		var file = SchematicFiles.save(clip, "Row Machine B 3x3x5");
		Clipboard in = SchematicFiles.load(file);
		Map<String, Integer> mats = new TreeMap<>();
		for (Clipboard.Entry e : in.entries()) mats.merge(e.state().getBlock().getName().getString(), 1, Integer::sum);
		log("materials " + mats);
		lever(o, false); tick(60); clear(o);
		BlockPos q = o.above(25); clear(q);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : in.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(q.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(300); log("pasted, idle 300 gt: " + diff(q, in));
		zero = lv.getGameTime() + 2; lever(q, true); tick(200);
		log("pasted work 600 gt, all taken: " + work(q, 600, 0)); log(phases(q));
		for (int sw : new int[] {5, 6, 7, 8}) for (int f = 0; f < 7; f++) { tick(120 + f); mine(q, sw, 0, 300, false); log("pasted run " + f + " " + mine(q, sw, 0, 1400, false)); }
		for (int pause : new int[] {60, 405}) { mine(q, 7, 0, 300, false); tick(pause); log("pasted, no mining for " + pause + " gt, then " + mine(q, 7, 0, 1050, false)); }
		for (int off : new int[] {60, 405}) { for (int i = 0; i < 2; i++) { mine(q, 7, 0, 37 + 11 * i, false); lever(q, false); mine(q, 7, 0, 21, false); tick(off); lever(q, true); tick(60); log("pasted, off half empty for " + off + " gt, on again, " + mine(q, 7, 0, 1050, false)); } }
		items().forEach(ItemEntity::discard); boxes(q, true); tick(20);
		mine(q, 7, 0, 1500, true); boxes(q, true); banked = 0; long l0 = loose();
		String m = mine(q, 7, 0, 6000, true); banked += boxes(q, false);
		log("pasted with drops: " + m + " | containers " + banked + " = " + 100 * banked / Math.max(1, last) + "% loose " + l0 + " -> " + loose());
		tick(200); lever(q, false); tick(100); log("pasted, after running: " + diff(q, in));
		for (int off : new int[] {40, 10}) { StringBuilder b = new StringBuilder(); int bad = 0;
			for (int i = 0; i < 15; i++) { lever(q, false); tick(off); lever(q, true); mine(q, 0, 0, 90, false); mine(q, 0, 0, 300, false); b.append(last).append(' '); if (last < 490) bad++; tick(2); if (last < 490) { lever(q, false); tick(60); lever(q, true); tick(60); } }
			log("stopped for " + off + " gt at 15 clock phases, then blocks in 300 gt (500 = perfect): " + b + " bad " + bad); }
		lever(q, false); tick(100); log("at the end: " + diff(q, in));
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
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(-1, 9, 6); try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			String[] views = {"1.5 0.5 -5 0 5 front", "-13 12 -9 -45 35 left", "15 9 15 135 25 back", "-12 8 15 -135 25 backleft"};
			for (String v : views) {
				String[] a = v.split(" ");
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(3);
				context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(30);
				context.takeScreenshot("rowb-" + a[5]);
			}
			log("DONE");
		}
	}
}
