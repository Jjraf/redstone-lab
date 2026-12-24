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

/** Row machine C (B with one 10 gt beat, every generator line in step, the row right behind it): three stepped rows fed from both ends, ten generators per slice, ring clock, collector under the wall. */
@SuppressWarnings("UnstableApiUsage")
public class RowCTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	BlockPos o; ServerLevel lv;
	static final Block ST = Blocks.SMOOTH_STONE, OB = Blocks.OBSIDIAN, C = Blocks.COBBLESTONE, EYE = Blocks.OBSERVER;
	static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST, U = Direction.UP, D = Direction.DOWN;
	static final BlockPos MIN = new BlockPos(-7, -3, -1), MAX = new BlockPos(9, 6, 6);
	boolean together = true;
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
			line(l ? -4 : 6, 2, Blocks.GLASS); line(l ? -1 : 3, -1, ST); line(l ? -6 : 8, 2, OB); line(l ? -6 : 8, 1, OB); line(l ? -7 : 9, 0, OB);
			for (int z = 0; z < 5; z++) { dust(l ? -4 : 6, 3, z); dust(l ? -7 : 9, 1, z); }
			// outer column, fed from above and below
			int x5 = l ? -5 : 7; for (int y = -1; y <= 4; y++) line(x5, y, C);
			line(x5, 5, Blocks.PISTON, D); line(x5, 6, OB); line(x5, -2, Blocks.PISTON, U); line(x5, -3, OB);
			// column to the middle row, from below
			int x3 = l ? -3 : 5; line(x3, -1, C); line(x3, -2, Blocks.PISTON, U); line(x3, 3, Blocks.TRAPPED_CHEST);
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
		for (int x : new int[] {-7, -1, 3, 9}) { for (int z = 0; z < 5; z++) { st(x, -3, z); dust(x, -2, z); } st(x, -3, 5); rep(x, -2, 5, N, 2); }
		line(-6, -2, EYE, W); line(-2, -2, EYE, E); line(4, -2, EYE, W); line(8, -2, EYE, E);
		for (int x : new int[] {-4, 6}) line(x, -2, ST);
		for (int x : new int[] {-2, 4}) line(x, -3, OB);
		// top dust
		for (int x = -4; x <= 6; x += 2) for (int z = 0; z < 5; z++) dust(x, 6, z);
		for (int x = -4; x <= 6; x++) if (x != 4) { dust(x, 6, 5); st(x, 5, 5); }
		// bottom dust, fed over a hump at x 4
		for (int x = -7; x <= 9; x++) if (x == 4) { st(4, -2, 6); dust(4, -1, 6); } else { st(x, -3, 6); dust(x, -2, 6); }
		// clock: torch + one 8 gt repeater, an edge every 10 gt; the strongly powered block feeds the bottom line
		put(7, 1, 5, ST);
		put(7, 1, 6, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, S).setValue(BlockStateProperties.LIT, false));
		put(7, 0, 5, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.CEILING).setValue(BlockStateProperties.HORIZONTAL_FACING, S).setValue(BlockStateProperties.POWERED, true));
		rep(6, 1, 6, W, 8); st(6, 0, 6); st(5, 1, 6);
		dust(5, 1, 5); st(5, 0, 5); dust(6, 1, 5); st(6, 0, 5);
		dust(4, 0, 5); st(4, -1, 5);
		// row bus
		st(4, 2, 6); face(7, 2, 6, EYE, D); st(5, 2, 6); st(6, 2, 6); st(8, 2, 6);
		for (int x = 4; x <= 8; x++) dust(x, 3, 6);
		rep(6, 3, 5, N, 4); st(6, 2, 5); dust(9, 2, 6); st(9, 1, 6); rep(9, 1, 5, N, 4); st(9, 0, 5);
		dust(4, 3, 5); st(4, 2, 5); rep(3, 3, 5, W, 2); st(3, 2, 5);
		for (int x = 2; x >= -5; x--) { if (x == 1) rep(x, 3, 5, W, 2); else dust(x, 3, 5); put(x, 2, 5, x == -4 || x == -3 ? Blocks.GLASS : ST); }
		dust(-5, 3, 6); st(-5, 2, 6); dust(-6, 2, 6); st(-6, 1, 6); dust(-7, 1, 6); st(-7, 0, 6); dust(-7, 1, 5); st(-7, 0, 5);
		// second chance for drops that sink through the middle hoppers
		for (int z = 0; z < 5; z++) { put(1, -3, z, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, z % 2 == 0 ? W : E)); put(z % 2 == 0 ? 0 : 2, -3, z, Blocks.BARREL); }
		// from the bus to the top dust, one observer per 2 gt
		face(6, 4, 6, EYE, D); face(5, 4, 6, EYE, E); face(4, 4, 6, EYE, E);
		if (together) { face(3, 4, 6, EYE, E); face(3, 5, 6, EYE, D); dust(3, 6, 6); }
		else { face(4, 5, 6, EYE, D); dust(4, 6, 6); }
		dust(4, 6, 5); st(4, 5, 5);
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
		for (int x = 0; x < 3; x++) for (int y = -3; y < 0; y++) for (int z = -1; z < 5; z++) if (lv.getBlockEntity(at.offset(x, y, z)) instanceof net.minecraft.world.Container c) { for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount(); if (empty) c.clearContent(); }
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

	static final int[][] P = {{-5,5,0,-1},{-2,5,0,-1},{0,5,0,-1},{2,5,0,-1},{4,5,0,-1},{7,5,0,-1},{-5,-2,0,1},{-3,-2,0,1},{5,-2,0,1},{7,-2,0,1},{-3,2,1,0},{5,2,-1,0},{-4,1,1,0},{6,1,-1,0},{-6,0,1,0},{8,0,-1,0}};
	static final String[] PN = {"top-5","top-2","top0","top2","top4","top7","low-5","low-3","low5","low7","rowY2L","rowY2R","rowY1L","rowY1R","rowY0L","rowY0R"};
	void fire(BlockPos at, int swing) {
		int n = P.length; Map<Integer, StringBuilder> fire = new TreeMap<>(); boolean[][] was = new boolean[n][5];
		while (Math.floorMod(lv.getGameTime() - zero, 30) != 0) tick(1);
		for (int t = 0; t < 34; t++) {
			for (int i = 0; i < n; i++) for (int z = 0; z < 5; z++) { BlockState s = lv.getBlockState(at.offset(P[i][0], P[i][1], z)); boolean e = s.is(Blocks.PISTON) && s.getValue(BlockStateProperties.EXTENDED); if (e && !was[i][z] && t > 0) fire.computeIfAbsent(i * 5 + z, k -> new StringBuilder()).append(t).append(' '); was[i][z] = e; }
			lv.tick(() -> true); if (swing == 0) wipe(at);
		}
		for (int i = 0; i < n; i++) { StringBuilder b = new StringBuilder(); for (int z = 0; z < 5; z++) b.append(" z").append(z).append("[").append(fire.getOrDefault(i * 5 + z, new StringBuilder()).toString().trim()).append("]"); log("FIRE " + PN[i] + b); }
	}
	void check(BlockPos at, String name) {
		for (int sw : new int[] {0, 5, 6, 7, 8}) { long sum = 0; int full = 0, cuts = 0; StringBuilder b = new StringBuilder(); int n = sw == 0 ? 1 : 5;
			for (int i = 0; i < n; i++) { tick(90 + 13 * i); mine(at, sw, sw == 0 ? 0 : i % sw, 210, false); String m = mine(at, sw, sw == 0 ? 0 : i % sw, 1260, false); sum += last * 72000L / 1260; b.append(last * 72000L / 1260).append(' '); if (sw == 7 && i == 0) b.append(m.replaceAll(".*(\\[.*?\\]), swings.*", "$1")).append(' '); full += (int) Double.parseDouble(m.replaceAll(".*full 9s ([0-9.]+)%.*", "$1")); }
			log(name + " swing " + sw + " average " + sum / n + "/h, full 9s " + full / n + "% from " + b); }
	}
	char ch(BlockPos b) { BlockState s = lv.getBlockState(b); return s.is(C) ? 'c' : s.isAir() ? '.' : s.is(Blocks.PISTON_HEAD) ? 'h' : s.is(Blocks.MOVING_PISTON) ? 'm' : s.is(Blocks.PISTON) ? (s.getValue(BlockStateProperties.EXTENDED) ? 'E' : 'R') : s.is(EYE) ? (s.getValue(BlockStateProperties.POWERED) ? 'O' : 'o') : s.is(Blocks.REDSTONE_WIRE) ? (s.getValue(BlockStateProperties.POWER) > 0 ? '+' : '-') : s.is(Blocks.LAVA) ? 'L' : s.is(CobbleGameTest.WATER.getBlock()) ? 'w' : '#'; }
	void picture(BlockPos at, int z) { StringBuilder b = new StringBuilder(); for (int y = 6; y >= -3; y--) { for (int x = -7; x <= 9; x++) b.append(ch(at.offset(x, y, z))); b.append('/'); } log("PIC z" + z + " t" + Math.floorMod(lv.getGameTime() - zero, 30) + " " + b); }
	void jam() {
		together = false; build(); tick(200); zero = lv.getGameTime() + 2; lever(o, true); tick(200);
		int since = 0;
		for (int t = 0; t < 1500; t++) { lv.tick(() -> true); since++; if (t % 7 == 0) for (int z = 0; z < 5; z++) if (cob(o, 1, 1, z)) { for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(o, x, y, z)) take(o, x, y, z, false); since = 0; break; }
			if (since == 40) { log("JAM at " + t); for (int i = 0; i < 22; i++) { picture(o, 0); tick(1); } for (int z = 1; z < 5; z++) picture(o, z); return; } }
		log("no jam");
	}
	void all() throws Exception {

		for (boolean tg : new boolean[] {true}) {
			together = tg; String name = tg ? "TOGETHER" : "TOP-FIRST";
			build(); tick(200);
			Clipboard clip = Clipboard.copy(lv, o.offset(MIN), o.offset(MAX));
			StringBuilder miss = new StringBuilder();
			for (var e : plan.entrySet()) if (!lv.getBlockState(o.offset(e.getKey())).is(e.getValue().getBlock())) miss.append(e.getKey().toShortString()).append(e.getValue().getBlock().getName().getString()).append("->").append(lv.getBlockState(o.offset(e.getKey())).getBlock().getName().getString()).append("; ");
			log(name + " size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + clip.blockCount() + " wrong: " + miss);
			var file = SchematicFiles.save(clip, tg ? "Synced Together" : "Synced TopFirst"); Clipboard c = SchematicFiles.load(file);
			clear(o); tick(40); clear(o);
			for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
			tick(100); log(name + " pasted: " + diff(o, c));
			zero = lv.getGameTime() + 2; lever(o, true); tick(200); mine(o, 0, 0, 200, false); fire(o, 0); for (int i = 0; i < 1; i++) picture(o, 0); log(name + " lava " + phases(o));
			check(o, name); log(name + " lava " + phases(o));
			for (int off : new int[] {2, 10, 20, 40, 60, 100}) { StringBuilder b = new StringBuilder(); for (int i = 0; i < 6; i++) { mine(o, 7, 0, 30 + 7 * i, false); lever(o, false); tick(off); lever(o, true); tick(60); mine(o, 0, 0, 90, false); mine(o, 0, 0, 300, false); b.append(last).append(' '); } log(name + " off for " + off + " gt, blocks in 300 gt (500 = full speed): " + b); }
			items().forEach(ItemEntity::discard); boxes(o, true); mine(o, 7, 0, 600, true); boxes(o, true); banked = 0;
			String m = mine(o, 7, 0, 4000, true); banked += boxes(o, false); log(name + " drops: " + m + " | containers " + banked + " = " + 100 * banked / Math.max(1, last) + "%");
			lever(o, false); tick(200); log(name + " afterwards: " + diff(o, c));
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
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(-1, 9, 6); try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			String[] views = {"1.5 0.5 -5 0 5 front", "-11 11 -10 -40 32 left", "15 9 16 135 25 back", "1.5 5 -13 0 20 full"};
			for (String v : views) {
				String[] a = v.split(" ");
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(3);
				context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(30);
				context.takeScreenshot("rowc-" + a[5]);
			}
			log("DONE");
		}
	}
}
