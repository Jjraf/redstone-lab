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

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** Three rows fed from both sides, 45 generators, one 10 gt beat line. x is measured from the middle column of the mined face. */
@SuppressWarnings("UnstableApiUsage")
public class RowATest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	static final Direction E = Direction.EAST, W = Direction.WEST, U = Direction.UP, D = Direction.DOWN, S = Direction.SOUTH;
	static final BlockPos MIN = new BlockPos(-7, -4, -1), MAX = new BlockPos(7, 6, 7), LEVER = new BlockPos(2, 4, 6);
	BlockPos o;
	ServerLevel lv;

	final Map<BlockPos, BlockState> m = new TreeMap<>(Comparator.<BlockPos>comparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()).thenComparingInt(p -> p.getX()));
	void put(int x, int y, int z, BlockState b) { m.put(new BlockPos(x, y, z), b); }
	void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }
	void line(int x, int y, Block b) { for (int z = 0; z < 5; z++) put(x, y, z, b); }
	void line(int x, int y, Block b, Direction d) { for (int z = 0; z < 5; z++) face(x, y, z, b, d); }
	void face(int x, int y, int z, Block b, Direction d) { put(x, y, z, b.defaultBlockState().setValue(BlockStateProperties.FACING, d)); }
	void solid(int x, int y, int z) { m.putIfAbsent(new BlockPos(x, y, z), Blocks.SMOOTH_STONE.defaultBlockState()); }
	void dust(int x, int y, int z) { put(x, y, z, Blocks.REDSTONE_WIRE); }
	void dustLine(int x, int y) { for (int z = 0; z < 5; z++) dust(x, y, z); }

	/** true = the two top columns over the mined face form one block higher, so their lava never has an open hole beside it */
	boolean raised;

	/*
	 * Timing rule behind the wiring: 30 is a multiple of the 10 gt beat, so a lava whose tick falls while its own piston's head is in the
	 * forming cell is woken again by the retraction and stays locked out for good. Nothing may wake a lava 1 or 2 gt after its piston
	 * starts: no dust within taxicab 2 and no observer beside it on that phase.
	 */
	void design() {
		m.clear();
		Block C = Blocks.COBBLESTONE, X = Blocks.OBSIDIAN, P = Blocks.PISTON, O = Blocks.OBSERVER, Q = Blocks.SMOOTH_STONE;
		for (int x = -5; x <= 5; x++) for (int y = 0; y < 3; y++) line(x, y, C);
		// row ends
		line(-6, 2, P, E); line(-7, 2, X); line(6, 2, P, W); line(7, 2, X);
		line(-4, 1, P, E); line(-5, 1, X); line(6, 1, P, W); line(7, 1, X);
		line(-6, 0, P, E); line(-7, 0, X); line(4, 0, P, W); line(5, 0, X);
		// top generators: lava at x -6 -2 2 6, water at -4 0 4
		for (int x = -5; x <= 5; x += 2) { line(x, 3, C); line(x, 4, P, D); }
		for (int x = -4; x <= 4; x += 4) { for (int z = 0; z < 5; z++) put(x, 3, z, CobbleGameTest.WATER); line(x, 4, Q); dustLine(x, 5); }
		line(-3, 5, X); line(3, 5, X);
		// bottom generators
		for (int x : new int[] {-5, -3, 3}) { line(x, -1, C); line(x, -2, P, U); }
		line(-3, -4, X); line(3, -4, X);
		for (int x : new int[] {-6, -2, 2}) for (int z = 0; z < 5; z++) put(x, -1, z, CobbleGameTest.WATER);
		line(-4, -2, Q); line(4, -2, Q); line(5, -1, Q);
		// top row power
		for (int k = -1; k <= 1; k += 2) {
			line(k * 7, 3, O, U); line(k * 7, 4, Blocks.NOTE_BLOCK); dustLine(k * 7, 5); face(k * 7, 5, 5, O, S); dust(k * 7, 5, 6); solid(k * 7, 4, 6);
			dust(k * 6, 5, 6); solid(k * 6, 4, 6);
		}
		for (int x = -6; x <= 6; x++) { dust(x, 5, 5); solid(x, 4, 5); }
		// left, middle and bottom row
		dustLine(-7, 1); line(-6, 1, O, W); // the powered obsidian above this dust drives it
		// right, middle and bottom row
		dustLine(7, -1); line(7, -2, Q); line(7, 0, O, D); line(6, 0, O, E);
		face(7, -1, 5, O, S); dust(7, -1, 6); solid(7, -2, 6);
		// bottom feeds
		for (int[] q : new int[][] {{-5, -6}, {-3, -2}, {3, 2}}) { line(q[0], -3, Blocks.TARGET); dustLine(q[1], -3); line(q[1], -4, Q); }
		for (int x = -6; x <= 6; x++) { dust(x, -2, 5); solid(x, -3, 5); }
		dust(6, -2, 6); solid(6, -3, 6);
		// top beat line -> bottom beat line: five observers = exactly one beat
		dust(-1, 5, 6); for (int y = 0; y <= 4; y++) face(-1, y, 6, O, U);
		dust(-1, -1, 6); solid(-1, -2, 6);
		// clock: torch + 4 tick repeater, an edge every 10 gt
		dust(1, 5, 6); face(1, 4, 6, O, D);
		put(2, 3, 6, Q); put(1, 3, 6, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, W).setValue(BlockStateProperties.LIT, false));
		put(3, 3, 6, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, E).setValue(BlockStateProperties.DELAY, 3));
		dust(4, 3, 6); for (int x = 1; x <= 4; x++) { dust(x, 3, 7); solid(x, 2, 7); }
		solid(3, 2, 6); solid(4, 2, 6);
		put(2, 3, 7, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, W).setValue(BlockStateProperties.DELAY, 1)); // not dust: the powered torch block would latch it
		put(2, 4, 6, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true));
		// drops
		for (int z = -1; z < 5; z++) {
			boolean even = z % 2 == 0;
			for (int x = -1; x <= 1; x++) put(x, -1, z, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, x != 0 ? D : even ? W : E));
			if (z >= 0) put(0, -2, z, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, even ? E : W));
			for (int x = -1; x <= 1; x += 2) put(x, -2, z, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, E).setValue(BlockStateProperties.CHEST_TYPE, even ? net.minecraft.world.level.block.state.properties.ChestType.RIGHT : net.minecraft.world.level.block.state.properties.ChestType.LEFT));
		}
		for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) put(x, y, 5, Blocks.GLASS);
		for (int y = 0; y < 3; y++) { put(-2, y, -1, Blocks.GLASS); put(2, y, -1, Blocks.GLASS); }
		if (raised) for (int k = -1; k <= 1; k += 2) {
			line(k, 4, C); line(k, 5, P, D); solid(k * 2, 4, -1); line(0, 5, Q); dustLine(0, 6);
			for (int z = 0; z < 5; z++) put(0, 4, z, CobbleGameTest.WATER);
		}
		// lava ends
		for (int x : new int[] {-6, -2, 2, 6}) { solid(x, 3, -1); solid(x, 3, 5); }
		for (int x : new int[] {-4, 4}) { solid(x, -1, -1); solid(x, -1, 5); }
	}

	void clear(BlockPos c) {
		for (int x = -9; x <= 9; x++) for (int y = -5; y <= 8; y++) for (int z = -4; z <= 10; z++) lv.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
	}
	void build() {
		design(); clear(o);
		m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3));
		for (int x : new int[] {-6, -2, 2, 6}) lv.setBlock(o.offset(x, 3, 2), Blocks.LAVA.defaultBlockState(), 3);
		for (int x : new int[] {-4, 4}) lv.setBlock(o.offset(x, -1, 2), Blocks.LAVA.defaultBlockState(), 3);
		if (raised) for (int x = -2; x <= 2; x += 4) for (int z = 0; z < 5; z++) lv.setBlock(o.offset(x, 4, z), Blocks.LAVA.defaultBlockState(), 3);
		tick(200);
		int c = 0; StringBuilder b = new StringBuilder();
		for (var e : m.entrySet()) if (lv.getBlockState(o.offset(e.getKey())).getBlock() != e.getValue().getBlock() && c++ < 20) b.append(e.getValue().getBlock().getName().getString()).append("@").append(e.getKey().toShortString()).append(" ");
		log("build check: " + c + " wrong " + b);
	}

	boolean ideal; int beat;
	void step() {
		if (ideal) {
			int q = beat++ % 10;
			if (q == 0) lv.setBlock(o.offset(1, 6, 5), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
			if (q == 2) lv.setBlock(o.offset(1, 6, 5), Blocks.AIR.defaultBlockState(), 3);
		}
		lv.tick(() -> true);
	}
	void tick(int n) { for (int i = 0; i < n; i++) lv.tick(() -> true); }
	void lever(BlockPos at, boolean run) {
		BlockPos l = at.offset(LEVER);
		lv.setBlock(l, lv.getBlockState(l).setValue(BlockStateProperties.POWERED, !run), 3);
		lv.updateNeighborsAt(l.below(), Blocks.LEVER);
	}
	boolean cob(BlockPos at, int x, int y, int z) { return lv.getBlockState(at.offset(x, y, z)).is(Blocks.COBBLESTONE); }

	long picked;
	void pickup(BlockPos at) {
		var box = new net.minecraft.world.phys.AABB(at.getX() - 0.8, at.getY() - 0.5, at.getZ() - 2.5, at.getX() + 1.8, at.getY() + 2.3, at.getZ() + 0.1);
		for (var e : lv.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) if (e.tickCount > 10) { picked += e.getItem().getCount(); e.discard(); }
	}
	long stored(BlockPos at) {
		long n = 0;
		for (int x = -1; x <= 1; x++) for (int y = -2; y <= -1; y++) for (int z = -1; z < 5; z++) if (lv.getBlockEntity(at.offset(x, y, z)) instanceof net.minecraft.world.Container c) { for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount(); c.clearContent(); }
		return n;
	}
	long loose() { long n = 0; for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) n += ie.getItem().getCount(); return n; }
	void sweep() { List<net.minecraft.world.entity.Entity> g = new ArrayList<>(); for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity) g.add(e); g.forEach(net.minecraft.world.entity.Entity::discard); }

	/** drops: 0 none, 1 hoppers only, 2 hoppers and a standing player. swing 0 = take every block at once. */
	String mine(BlockPos at, int swing, int warm, int ticks, int drops) {
		int mined = 0; int[] hist = new int[10], row = new int[3];
		for (int t = 0; t < warm + ticks; t++) {
			step();
			if (drops == 2 && t % 2 == 0) pickup(at);
			if (t % Math.max(swing, 1) != 0) continue;
			for (int z = 0; z < 5; z++) {
				if (swing > 0 && !cob(at, 0, 1, z)) continue;
				int n = 0;
				for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) {
					n++; if (t >= warm) row[y]++;
					if (drops > 0) lv.destroyBlock(at.offset(x, y, z), true); else lv.setBlock(at.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
				}
				if (t >= warm) { mined += n; hist[n]++; }
				if (swing > 0) break;
			}
		}
		int tot = 0; for (int i = 1; i < 10; i++) tot += hist[i];
		return String.format(Locale.ROOT, "swing %d: %d/h, full9 %d%%, rows %s, sizes %s", swing, mined * 72000L / ticks, swing == 0 || tot == 0 ? 0 : 100 * hist[9] / tot, Arrays.toString(row), Arrays.toString(hist));
	}

	String diff(BlockPos at, Map<BlockPos, BlockState> want) {
		Map<String, Integer> d = new TreeMap<>(); int cobble = 0;
		for (var e : want.entrySet()) {
			BlockState now = lv.getBlockState(at.offset(e.getKey()));
			if (now.getBlock() == e.getValue().getBlock()) continue;
			if (e.getValue().is(Blocks.COBBLESTONE) && now.isAir()) { cobble++; continue; }
			d.merge(e.getValue().getBlock().getName().getString() + "->" + now.getBlock().getName().getString() + "@" + e.getKey().toShortString(), 1, Integer::sum);
		}
		int stray = 0; StringBuilder s = new StringBuilder();
		for (int x = -8; x <= 8; x++) for (int y = -5; y <= 7; y++) for (int z = -3; z <= 8; z++) { BlockPos p = new BlockPos(x, y, z); BlockState n = lv.getBlockState(at.offset(p)); if (!n.isAir() && !want.containsKey(p) && stray++ < 10) s.append(n.getBlock().getName().getString()).append("@").append(p.toShortString()).append(" "); }
		return d.size() + " changed " + d.keySet().stream().limit(20).toList() + ", empty cobble cells " + cobble + ", stray " + stray + " " + s;
	}

	/** One slice as letters, top layer first. */
	String slice(BlockPos at, int z) {
		StringBuilder b = new StringBuilder();
		for (int y = 6; y >= -4; y--) { for (int x = -7; x <= 7; x++) { BlockState s = lv.getBlockState(at.offset(x, y, z)); b.append(s.isAir() ? '.' : s.is(Blocks.COBBLESTONE) ? 'c' : s.is(Blocks.PISTON) ? 'P' : s.is(Blocks.PISTON_HEAD) ? 'h' : s.is(Blocks.MOVING_PISTON) ? 'm' : s.is(Blocks.LAVA) ? 'L' : s.is(Blocks.OBSIDIAN) ? 'X' : s.is(Blocks.OBSERVER) ? (s.getValue(BlockStateProperties.POWERED) ? 'O' : 'o') : s.is(Blocks.REDSTONE_WIRE) ? (s.getValue(BlockStateProperties.POWER) > 0 ? '+' : '-') : s.is(CobbleGameTest.WATER.getBlock()) ? 'w' : '#'); } b.append('/'); }
		return b.toString();
	}

	void all() throws Exception { for (int v = 0; v < 2; v++) { raised = v == 1; log("=== raised " + raised); one(); } }
	void one() throws Exception {
		build();
		Map<BlockPos, BlockState> want = new HashMap<>();
		Clipboard clip = Clipboard.copy(lv, o.offset(MIN), o.offset(MAX));
		for (Clipboard.Entry e : clip.entries()) if (!e.state().isAir()) want.put(MIN.offset(e.offset()), e.state());
		log("size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + want.size());
		log("slice " + slice(o, 2));
		ideal = true; beat = 0;
		for (int t = 0; t < 30; t++) step();
		log("IDEAL raw " + mine(o, 0, 300, 3000, 0));
		for (int t = 0; t < 30; t++) { mine(o, 0, 0, 1, 0); if (t % 3 == 0) log("mined t" + t + " " + slice(o, 2)); }
		for (int sw = 5; sw <= 8; sw++) log("IDEAL " + mine(o, sw, 600, 3000, 0));
		while (beat % 10 != 5) step();
		ideal = false; tick(200);
		log("after ideal: " + diff(o, want));
		lever(o, true);
		StringBuilder ck = new StringBuilder(); BlockState was = lv.getBlockState(o.offset(1, 3, 6));
		for (int t = 0; t < 100; t++) { tick(1); BlockState n = lv.getBlockState(o.offset(1, 3, 6)); if (n != was) ck.append(t).append(" "); was = n; }
		log("torch edges " + ck);
		for (int sw : new int[] {0, 5, 6, 7, 8}) log("CLOCK " + mine(o, sw, 600, 3000, 0));
		lever(o, false); tick(200);
		log("after clock: " + diff(o, want));
		lever(o, true); tick(300); lever(o, false); tick(200);
		log("refilled: " + diff(o, want));
		var file = SchematicFiles.save(clip, raised ? "Cobble Rows A raised" : "Cobble Rows A");
		log("saved " + file);
		Clipboard in = SchematicFiles.load(file);
		Map<String, Integer> mats = new TreeMap<>();
		for (Clipboard.Entry e : in.entries()) if (!e.state().isAir()) mats.merge(e.state().getBlock().getName().getString() + (e.state().is(Blocks.LAVA) && !e.state().getFluidState().isSource() ? " (flowing)" : ""), 1, Integer::sum);
		log("materials " + mats);
		BlockPos q = o.above(24);
		clear(q);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : in.entries())
			if ((e.state().is(Blocks.REDSTONE_WIRE) || e.state().is(Blocks.REPEATER) || e.state().is(Blocks.LEVER) || e.state().is(Blocks.REDSTONE_WALL_TORCH)) == (pass == 1)) lv.setBlock(q.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(300);
		log("pasted, idle: " + diff(q, want));
		lever(q, true);
		for (int sw : new int[] {0, 5, 6, 7, 8}) log("PASTED " + mine(q, sw, 600, 4200, 0));
		for (int pause : new int[] {60, 405}) { tick(pause); log("PASTED after pause " + pause + " " + mine(q, 7, 0, 2100, 0)); }
		for (int off = 0; off < 5; off++) {
			lever(q, false); mine(q, 7, 0, 50 + off, 0); tick(60 + off * 7); lever(q, true);
			log("PASTED after off half empty (" + off + ") " + mine(q, 7, 0, 2100, 0));
		}
		for (int mode = 1; mode <= 2; mode++) {
			mine(q, 7, 210, 1, mode); sweep(); stored(q); picked = 0;
			String r = mine(q, 7, 0, 4200, mode);
			log("DROPS " + (mode == 1 ? "hoppers only " : "with player ") + r + " | stored " + stored(q) + " player " + picked + " loose " + loose());
		}
		tick(300); lever(q, false); tick(300);
		log("pasted, afterwards: " + diff(q, want));
		sweep();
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
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(0, 9, 6); try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			String[] views = {"0.5 0 -5 0 5 front", "-11 9 -8 -45 35 left", "11 8 15 135 28 back"};
			for (String v : views) {
				String[] a = v.split(" ");
				String cmd = "execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4];
				srv.runCommand(cmd);
				context.waitTicks(3);
				context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
				srv.runCommand(cmd);
				context.waitTicks(30);
				context.takeScreenshot("rowa-" + a[5]);
			}
			log("DONE");
		}
	}
}
