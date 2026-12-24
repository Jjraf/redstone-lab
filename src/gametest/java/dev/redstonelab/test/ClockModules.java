package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Compact timing modules. All coordinates are relative; piston lines run along z 0..4. Delays are in game ticks. */
final class ClockModules {
	private ClockModules() {}

	static final Block SOLID = Blocks.SMOOTH_STONE;

	/** Blocks by relative position, in the order in which they are safe to place with updates. */
	static final class Mod {
		final LinkedHashMap<BlockPos, BlockState> m = new LinkedHashMap<>();
		void put(int x, int y, int z, BlockState s) { m.put(new BlockPos(x, y, z), s); }
		void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }
		/** Repeater carrying the signal toward {@code out}; delay 2, 4, 6 or 8 gt. */
		void rep(int x, int y, int z, Direction out, int gt) { put(x, y, z, repState(out, gt)); }
		void face(int x, int y, int z, Block b, Direction d) { put(x, y, z, b.defaultBlockState().setValue(BlockStateProperties.FACING, d)); }
		void floor(int x, int y, int z) { m.putIfAbsent(new BlockPos(x, y, z), SOLID.defaultBlockState()); }
		void dust(int x, int y, int z) { floor(x, y - 1, z); put(x, y, z, Blocks.REDSTONE_WIRE); }
		void torch(int x, int y, int z, Direction away, boolean lit) {
			put(x, y, z, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, away).setValue(BlockStateProperties.LIT, lit));
		}
		void lever(int x, int y, int z, Direction away) {
			put(x, y, z, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL).setValue(BlockStateProperties.HORIZONTAL_FACING, away));
		}
	}
	static BlockState repState(Direction out, int gt) {
		return Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out.getOpposite()).setValue(BlockStateProperties.DELAY, gt / 2);
	}

	/**
	 * Clock ring: torch + repeaters whose delays sum to 28, so ONE edge runs round it every 30 gt. Stopping locks the first repeater:
	 * the edge waits there, so no stop or start can ever add a second edge. Row z=0 runs east, row z=1 runs back west.
	 * Lever at (2,1,-1), up = running. Do not tap the first repeater (its "locked" flag also trips an observer).
	 */
	static Mod ring(int... gt) {
		int n = gt.length / 2;
		Mod r = new Mod();
		for (int x = 1; x <= n + 1; x++) for (int z = 0; z < 2; z++) r.floor(x, 0, z);
		r.floor(1, 0, -1);
		r.put(2, 1, -2, SOLID);
		r.lever(2, 1, -1, Direction.SOUTH);
		r.torch(1, 1, -2, Direction.WEST, true);
		r.put(1, 1, -1, repState(Direction.SOUTH, 2).setValue(BlockStateProperties.POWERED, true));
		r.put(1, 1, 0, repState(Direction.EAST, gt[0]).setValue(BlockStateProperties.LOCKED, true));
		for (int i = 1; i < n; i++) r.rep(1 + i, 1, 0, Direction.EAST, gt[i]);
		r.dust(n + 1, 1, 0); r.dust(n + 1, 1, 1);
		for (int i = 0; i < n; i++) r.rep(n - i, 1, 1, Direction.WEST, gt[n + i]);
		r.put(0, 1, 1, SOLID);
		r.torch(0, 1, 0, Direction.NORTH, true);
		return r;
	}
	static final BlockPos RING_LEVER = new BlockPos(2, 1, -1);
	/** One 2 gt pulse per 30 gt, coming out below: an observer as the floor of a repeater or of the ring's torch. */
	static void tap(Mod r, int x, int y, int z) { r.face(x, y, z, Blocks.OBSERVER, Direction.UP); }
	/** Observers stacked straight down from {@code top} to {@code bottom}: 2 gt per block, the pulse stays 2 gt long. */
	static void drop(Mod r, int x, int top, int bottom, int z) { for (int y = top; y >= bottom; y--) tap(r, x, y, z); }

	// ---- lines of five; pistons sit at (0,0,z)
	/** Dust straight on the backs of pistons facing down. */
	static void lineDown(Mod r, Block piston) { for (int z = 0; z < 5; z++) { r.face(0, 0, z, piston, Direction.DOWN); r.put(0, 1, z, Blocks.REDSTONE_WIRE); } }
	/** Solid line with dust on it, beside the pistons. Also fires pistons at (-2,0,z) and (-1,-1,z). */
	static void lineBlock(Mod r, Block piston, Direction d) { for (int z = 0; z < 5; z++) { r.face(0, 0, z, piston, d); r.dust(-1, 1, z); } }
	/** Dust line watched by observers behind the pistons: touches no other machine cell than the pistons. */
	static void lineRelay(Mod r, Block piston, Direction d) { for (int z = 0; z < 5; z++) { r.face(0, 0, z, piston, d); r.face(-1, 0, z, Blocks.OBSERVER, Direction.WEST); r.dust(-2, 0, z); } }
	/** Dust line pointing into target blocks under pistons that face up. No delay, also carries a steady level. */
	static void lineTargetBelow(Mod r, int x, int y, Block piston) { for (int z = 0; z < 5; z++) { r.face(x, y, z, piston, Direction.UP); r.put(x, y - 1, z, Blocks.TARGET); r.dust(x - 1, y - 1, z); } }
	/** Tail for a line that rests powered: a pulse into the repeater at z=7 cuts the dust line that starts at z=4, from +gt+2 for gt ticks (use 4, 6 or 8). */
	static void cutTail(Mod r, int x, int y, int gt) { r.put(x, y, 6, SOLID); r.torch(x, y, 5, Direction.NORTH, true); r.rep(x, y, 7, Direction.NORTH, gt); r.floor(x, y - 1, 7); }

	// ---- both corners with the ring built in
	static final BlockPos CORNER_LEVER = new BlockPos(2, 10, 7);
	/**
	 * Left corner x 0..3, right corner x 9..12 (mirror 12-x), wiring in z 5..8. Stone appears at (2,7), is pulled to (2,6), merged to (3,6),
	 * pushed down the column x=3 to y=3 and pushed out toward the middle x=6.
	 */
	static Mod corners() { return corners(STANDARD); }
	/** {row tap L, merge, column a, column b, link, back, lock, pull | branch, pull tap to row tap R, merge, column a, column b}; the first eight sum to 28. */
	static final int[] STANDARD = {2, 2, 2, 2, 6, 8, 4, 2, 2, 2, 2, 2, 2};
	/** When each line starts, relative to the left row tap: L pull, merge, column, row, then R. */
	static int[] predict(int[] g) {
		int k = g[1] + g[2] + g[3], ra = k + g[4] + g[8], rr = ra + g[9];
		return new int[] {12 - g[0], g[1] + 2, k + 2, 14, ra + 12, rr + g[10] + 2, rr + g[10] + g[11] + g[12] + 2, rr + 14};
	}
	static Mod corners(int[] g) {
		int sum = 0; for (int i = 0; i < 8; i++) sum += g[i];
		if (sum != 28) throw new IllegalArgumentException("ring sums to " + sum);
		Mod r = new Mod();
		Direction E = Direction.EAST, W = Direction.WEST;
		for (int s = 0; s < 2; s++) {
			Direction in = s == 0 ? E : W, out = s == 0 ? W : E;
			for (int z = 0; z < 5; z++) {
				r.put(c(s, 3), 2, z, Blocks.OBSIDIAN);
				r.face(c(s, 2), 5, z, Blocks.STICKY_PISTON, Direction.UP);
				r.face(c(s, 1), 6, z, Blocks.PISTON, in);
				r.face(c(s, 3), 7, z, Blocks.PISTON, Direction.DOWN);
				r.face(c(s, 2), 3, z, Blocks.PISTON, in);
				r.face(c(s, 1), 5, z, Blocks.OBSERVER, out);
				r.face(c(s, 1), 3, z, Blocks.OBSERVER, out);
				r.dust(c(s, 0), 5, z); r.dust(c(s, 0), 3, z);
				r.dust(c(s, 1), 8, z);
				r.put(c(s, 3), 8, z, Blocks.REDSTONE_WIRE);
			}
			// left taps the merge and column lines at z=5; so does the mirrored right
			r.dust(c(s, 1), 8, 5); r.dust(c(s, 3), 8, 5);
			r.dust(c(s, -1), 3, 5); r.dust(c(s, 0), 3, 5);
			r.dust(c(s, 0), 5, 6); r.face(c(s, 0), 5, 5, Blocks.OBSERVER, Direction.SOUTH);
			drop(r, c(s, -1), 9, 4, 5);
			drop(r, c(s, 0), 9, 6, 6);
			tap(r, c(s, 1), 9, 5); tap(r, c(s, 3), 9, 5);
		}
		// stop: lever up = running
		r.put(2, 10, 8, SOLID);
		r.lever(2, 10, 7, Direction.NORTH);
		r.torch(1, 10, 8, W, true);
		r.floor(1, 9, 7); r.floor(1, 9, 6);
		r.put(1, 10, 7, repState(Direction.NORTH, 2).setValue(BlockStateProperties.POWERED, true));
		r.put(1, 10, 6, repState(W, g[6]).setValue(BlockStateProperties.LOCKED, true));
		// left half of the ring: row tap, merge tap, column tap, back, torch, lock, pull tap
		r.rep(-1, 10, 5, E, g[0]); r.dust(0, 10, 5); r.rep(1, 10, 5, E, g[1]);
		r.floor(2, 9, 5); r.rep(2, 10, 5, E, g[2]); r.rep(3, 10, 5, E, g[3]);
		r.floor(4, 9, 5); r.rep(4, 10, 5, E, g[4]);
		r.dust(5, 10, 5); r.dust(5, 10, 6);
		r.floor(4, 9, 6); r.rep(4, 10, 6, W, g[5]);
		r.put(3, 10, 6, SOLID);
		r.torch(2, 10, 6, W, true);
		r.rep(0, 10, 6, W, g[7]);
		r.dust(-1, 10, 6); r.dust(-2, 10, 6); r.dust(-2, 10, 5);
		// branch to the right corner
		for (int x = 6; x <= 11; x++) r.dust(x, 10, 6);
		r.rep(12, 10, 6, E, g[8]);
		r.dust(13, 10, 6); r.dust(14, 10, 6); r.dust(14, 10, 5);
		r.rep(13, 10, 5, W, g[9]); r.dust(12, 10, 5); r.rep(11, 10, 5, W, g[10]);
		r.floor(10, 9, 5); r.rep(10, 10, 5, W, g[11]); r.rep(9, 10, 5, W, g[12]);
		return r;
	}
	static int c(int side, int x) { return side == 0 ? x : 12 - x; }

	/** One generator line: sticky (0,0) up, cell (0,2) under lava (0,3), water in a grate at (-1,2), sideways piston (-1,1) pushes (0,1) to (1,1). */
	static void generator(Mod r, int x, int y, Direction in) {
		int d = in.getStepX();
		for (int z = -1; z <= 5; z++) for (int k = 2; k <= 3; k++) {
			if (z < 0 || z > 4) { r.floor(x, y + k, z); continue; }
			r.floor(x + d, y + k, z);
			if (k == 3) r.floor(x - d, y + 3, z); else r.put(x - d, y + 2, z, CobbleGameTest.WATER);
		}
	}
	static void lava(Mod r, int x, int y) { r.put(x, y, 2, Blocks.LAVA); }

	static final BlockPos REAL_LEVER = new BlockPos(2, 11, 7);
	/** Ring taps: merge (x -1), row (x 1), column (x 3), link, back, lock, pull (x 0, z 6). Same meaning and order as in {@link #realCorners}. */
	static final int[] REAL = {2, 4, 4, 2, 2, 8, 4, 2, 2, 2, 4, 4, 2};
	/** Relative to the left merge tap: L pull, merge, column, row, then R. */
	static int[] predictReal(int[] g) {
		int k = g[1] + g[2] + g[3], ra = k + g[4] + g[8], m = ra + g[9];
		return new int[] {14 - g[0], 8, k + 2, g[1] + 16, ra + 14, m + 8, m + g[10] + g[11] + g[12] + 2, m + g[10] + 16};
	}
	/** Like {@link #corners} but with real lava and water: cobble forms at (2,7). Ring at y=11. */
	static Mod realCorners(int[] g) {
		int sum = 0; for (int i = 0; i < 8; i++) sum += g[i];
		if (sum != 28) throw new IllegalArgumentException("ring sums to " + sum);
		Mod r = new Mod();
		Direction E = Direction.EAST, W = Direction.WEST;
		for (int s = 0; s < 2; s++) {
			Direction in = s == 0 ? E : W, out = s == 0 ? W : E;
			for (int z = 0; z < 5; z++) {
				r.put(c(s, 3), 2, z, Blocks.OBSIDIAN);
				r.face(c(s, 2), 5, z, Blocks.STICKY_PISTON, Direction.UP);
				r.face(c(s, 1), 6, z, Blocks.PISTON, in);
				r.face(c(s, 3), 7, z, Blocks.PISTON, Direction.DOWN);
				r.face(c(s, 2), 3, z, Blocks.PISTON, in);
				r.put(c(s, 0), 6, z, Blocks.TARGET);
				r.dust(c(s, -1), 6, z);
				r.face(c(s, 1), 5, z, Blocks.OBSERVER, out); r.dust(c(s, 0), 5, z);
				r.face(c(s, 1), 3, z, Blocks.OBSERVER, out); r.dust(c(s, 0), 3, z);
				r.dust(c(s, 3), 9, z);
			}
			generator(r, c(s, 2), 5, in);
			r.dust(c(s, 3), 9, 5);
			r.dust(c(s, -1), 6, 5);
			r.dust(c(s, 1), 3, 5); r.dust(c(s, 0), 3, 5);
			r.dust(c(s, 0), 5, 6); r.face(c(s, 0), 5, 5, Blocks.OBSERVER, Direction.SOUTH);
			drop(r, c(s, -1), 10, 7, 5); drop(r, c(s, 1), 10, 4, 5); tap(r, c(s, 3), 10, 5);
			drop(r, c(s, 0), 10, 6, 6);
		}
		int y = 11;
		r.put(2, y, 8, SOLID);
		r.lever(2, y, 7, Direction.NORTH);
		r.torch(1, y, 8, W, true);
		r.floor(1, y - 1, 7); r.floor(1, y - 1, 6);
		r.put(1, y, 7, repState(Direction.NORTH, 2).setValue(BlockStateProperties.POWERED, true));
		r.put(1, y, 6, repState(W, g[6]).setValue(BlockStateProperties.LOCKED, true));
		r.rep(-1, y, 5, E, g[0]); r.dust(0, y, 5); r.rep(1, y, 5, E, g[1]);
		for (int x = 2; x <= 4; x++) { r.floor(x, y - 1, 5); r.rep(x, y, 5, E, g[x]); }
		r.dust(5, y, 5); r.dust(5, y, 6);
		r.floor(4, y - 1, 6); r.rep(4, y, 6, W, g[5]);
		r.put(3, y, 6, SOLID);
		r.torch(2, y, 6, W, true);
		r.rep(0, y, 6, W, g[7]);
		r.dust(-1, y, 6); r.dust(-2, y, 6); r.dust(-2, y, 5);
		for (int x = 6; x <= 11; x++) r.dust(x, y, 6);
		r.rep(12, y, 6, E, g[8]);
		r.dust(13, y, 6); r.dust(14, y, 6); r.dust(14, y, 5);
		r.rep(13, y, 5, W, g[9]); r.dust(12, y, 5); r.rep(11, y, 5, W, g[10]);
		r.floor(10, y - 1, 5); r.rep(10, y, 5, W, g[11]); r.rep(9, y, 5, W, g[12]);
		lava(r, 2, 8); lava(r, 10, 8);
		return r;
	}
}
