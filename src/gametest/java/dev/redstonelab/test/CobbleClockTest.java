package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;
import dev.redstonelab.test.ClockModules.Mod;

@SuppressWarnings("UnstableApiUsage")
public class CobbleClockTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	BlockPos o;
	ServerLevel lv;

	void clear() {
		for (int x = -12; x <= 20; x++) for (int y = -8; y <= 14; y++) for (int z = -8; z <= 14; z++) lv.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
		lv.getBlockTicks().clearArea(area()); lv.getFluidTicks().clearArea(area());
		List<net.minecraft.world.entity.Entity> gone = new ArrayList<>();
		for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity) gone.add(e);
		gone.forEach(net.minecraft.world.entity.Entity::discard);
		tick(3);
	}
	BoundingBox area() { return BoundingBox.fromCorners(o.offset(-12, -8, -8), o.offset(20, 14, 14)); }
	void tick(int n) { for (int i = 0; i < n; i++) lv.tick(() -> true); }
	BlockState at(BlockPos p) { return lv.getBlockState(o.offset(p)); }
	BlockState at(int x, int y, int z) { return lv.getBlockState(o.offset(x, y, z)); }
	void set(int x, int y, int z, Block b) { lv.setBlock(o.offset(x, y, z), b.defaultBlockState(), 3); }

	/** Build with updates, let it settle, export, clear, paste the file without updates (no pending ticks). */
	Clipboard place(String name, Mod m, boolean dump) throws Exception {
		clear();
		m.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3));
		tick(120);
		StringBuilder bad = new StringBuilder();
		m.m.forEach((p, s) -> { BlockState n = at(p); if (n.getBlock() != s.getBlock() || (s.hasProperty(BlockStateProperties.POWERED) && !n.getValue(BlockStateProperties.POWERED).equals(s.getValue(BlockStateProperties.POWERED)))) bad.append(p.toShortString()).append("=").append(n).append(" "); });
		int[] a = {99, 99, 99, -99, -99, -99};
		for (BlockPos p : m.m.keySet()) { int[] v = {p.getX(), p.getY(), p.getZ()}; for (int i = 0; i < 3; i++) { a[i] = Math.min(a[i], v[i]); a[i + 3] = Math.max(a[i + 3], v[i]); } }
		BlockPos min = new BlockPos(a[0], a[1], a[2]);
		Clipboard clip = Clipboard.copy(lv, o.offset(min), o.offset(a[3], a[4], a[5]));
		log(name + " box " + min.toShortString() + ".." + a[3] + ", " + a[4] + ", " + a[5] + " size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + clip.blockCount() + " | built with updates, wrong after settling: [" + bad + "]");
		if (dump) {
			StringBuilder b = new StringBuilder(); int k = 0;
			for (Clipboard.Entry e : clip.entries()) { b.append(e.offset().offset(min).toShortString().replace(" ", "")).append(" ").append(e.state().toString().replace("Block{minecraft:", "").replace("}", "")).append("; "); if (++k % 12 == 0) { log("COORD " + name + ": " + b); b.setLength(0); } }
			log("COORD " + name + ": " + b);
		}
		Clipboard in = SchematicFiles.load(SchematicFiles.save(clip, "clock " + name));
		List<Clipboard.Entry> order = new ArrayList<>(in.entries());
		order.sort(Comparator.comparingInt((Clipboard.Entry e) -> e.offset().getY()).thenComparingInt(e -> e.offset().getZ()).thenComparingInt(e -> e.offset().getX()));
		for (int flags : new int[] {3, 2 | 16}) { // with block updates, then the way schematic mods paste; the second copy is the one tested further
			clear();
			for (Clipboard.Entry e : order) lv.setBlock(o.offset(min).offset(e.offset()), e.state(), flags);
			int pend = 0; for (Clipboard.Entry e : order) if (lv.getBlockTicks().hasScheduledTick(o.offset(min).offset(e.offset()), e.state().getBlock())) pend++;
			tick(1); String d = diff(in, min); tick(99);
			log(name + " pasted flags " + flags + ": pending ticks " + pend + ", changed after 1 gt " + d + ", after 100 gt " + diff(in, min));
		}
		return in;
	}
	String diff(Clipboard c, BlockPos min) {
		int n = 0; String f = "";
		for (Clipboard.Entry e : c.entries()) { BlockState s = lv.getBlockState(o.offset(min).offset(e.offset())); if (s != e.state()) { n++; if (f.isEmpty()) f = e.offset().offset(min).toShortString() + " " + s; } }
		return n + (n > 0 ? " first " + f : "");
	}
	void lever(BlockPos p, boolean on) {
		BlockState s = at(p);
		lv.setBlock(o.offset(p), s.setValue(BlockStateProperties.POWERED, on), 3);
		lv.updateNeighborsAt(o.offset(p).relative(s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()), Blocks.LEVER);
	}

	char st(BlockPos p) {
		BlockState s = at(p);
		if (s.is(Blocks.PISTON) || s.is(Blocks.STICKY_PISTON)) return s.getValue(BlockStateProperties.EXTENDED) ? 'E' : '_';
		if (s.is(Blocks.MOVING_PISTON)) return 'm';
		if (s.is(Blocks.REDSTONE_WIRE)) return s.getValue(BlockStateProperties.POWER) > 0 ? '1' : '0';
		if (s.hasProperty(BlockStateProperties.LIT)) return s.getValue(BlockStateProperties.LIT) ? '1' : '0';
		if (s.hasProperty(BlockStateProperties.POWERED)) return s.getValue(BlockStateProperties.POWERED) ? '1' : '0';
		return s.isAir() ? '.' : 's';
	}
	String row(BlockPos p) { StringBuilder b = new StringBuilder(); for (int z = 0; z < 5; z++) b.append(st(p.offset(0, 0, z))); return b.toString(); }
	/** Per-tick trace, printed as changes only. Names map to a cell (single) or to the z=0 end of a line of five. */
	Map<String, String> trace(Map<String, BlockPos> w, boolean lines, int n, Runnable each) {
		Map<String, StringBuilder> out = new LinkedHashMap<>(); Map<String, String> last = new HashMap<>();
		for (var e : w.entrySet()) { String s = lines ? row(e.getValue()) : "" + st(e.getValue()); out.put(e.getKey(), new StringBuilder("start " + s)); last.put(e.getKey(), s); }
		for (int t = 1; t <= n; t++) {
			tick(1);
			for (var e : w.entrySet()) { String s = lines ? row(e.getValue()) : "" + st(e.getValue()); if (!s.equals(last.get(e.getKey()))) { out.get(e.getKey()).append(" ").append(t).append(":").append(s); last.put(e.getKey(), s); } }
			if (each != null) each.run();
		}
		Map<String, String> r = new LinkedHashMap<>(); out.forEach((k, v) -> r.put(k, v.toString())); return r;
	}

	/** Ticks (from now) at which each watched thing starts: a piston extends, or any other cell changes. */
	List<List<Integer>> starts(List<BlockPos> w, int n, Runnable each) {
		List<List<Integer>> r = new ArrayList<>(); char[] last = new char[w.size()];
		for (int i = 0; i < last.length; i++) { r.add(new ArrayList<>()); last[i] = st(w.get(i)); }
		for (int t = 1; t <= n; t++) { tick(1); for (int i = 0; i < last.length; i++) { char c = st(w.get(i)); if (c != last[i] && ("01".indexOf(c) >= 0 || c == 'E')) r.get(i).add(t); last[i] = c; } if (each != null) each.run(); }
		return r;
	}
	/** Offsets relative to the first line, or null when any line does not fire exactly once per 30 gt. */
	List<Integer> phases(List<BlockPos> w, Runnable each) {
		List<List<Integer>> s = starts(w, 90, each); List<Integer> r = new ArrayList<>();
		for (var l : s) { if (l.size() != 3 || l.get(1) - l.get(0) != 30 || l.get(2) - l.get(1) != 30) return null; r.add(Math.floorMod(l.get(0) - s.get(0).get(0), 30)); }
		return r;
	}
	void stress(String name, BlockPos lev, List<BlockPos> w, Runnable each) {
		lever(lev, true); for (int i = 0; i < 200; i++) { tick(1); if (each != null) each.run(); }
		List<Integer> ref = phases(w, each); int bad = 0; String first = "";
		int[] pause = {1, 2, 3, 4, 5, 7, 11, 17, 29, 31, 45, 80};
		for (int ph = 0; ph < 60; ph++) {
			int pa = pause[ph * 7 % pause.length];
			for (int i = 0; i < ph; i++) { tick(1); if (each != null) each.run(); }
			lever(lev, false); for (int i = 0; i < pa; i++) { tick(1); if (each != null) each.run(); }
			lever(lev, true); for (int i = 0; i < 65; i++) { tick(1); if (each != null) each.run(); }
			List<Integer> p = phases(w, each);
			if (p == null || !p.equals(ref)) { bad++; if (first.isEmpty()) first = " first bad: phase " + ph + " pause " + pa + " " + p; }
		}
		lever(lev, false); tick(100);
		int moved = 0; for (var l : starts(w, 60, null)) moved += l.size();
		log(name + " phases rel. to first " + ref + "; 60 stops (one per gt of the 60 gt cycle, pauses 1-80 gt): " + bad + " bad" + first + "; changes while stopped " + moved);
	}

	void rings() throws Exception {
		Mod a = ClockModules.ring(8, 8, 8, 4);
		place("ringA", a, true);
		Map<String, BlockPos> w = new LinkedHashMap<>();
		w.put("torch", new BlockPos(0, 1, 0)); w.put("r1", new BlockPos(1, 1, 0)); w.put("r2", new BlockPos(2, 1, 0)); w.put("r3", new BlockPos(2, 1, 1)); w.put("r4", new BlockPos(1, 1, 1));
		lever(ClockModules.RING_LEVER, true);
		log("ringA from lever " + trace(w, false, 160, null));
		stress("ringA", ClockModules.RING_LEVER, new ArrayList<>(w.values()), null);

		Mod b = ClockModules.ring(2, 8, 2, 8, 4, 4);
		ClockModules.tap(b, 0, 0, 0); ClockModules.tap(b, 2, 0, 0); ClockModules.tap(b, 3, 0, 1);
		for (int x = 0; x <= 3; x++) b.dust(x, -1, 0);
		b.dust(3, -1, 1);
		for (int z = -5; z < 0; z++) { b.face(0, -2, z, Blocks.PISTON, Direction.DOWN); b.put(0, -1, z, Blocks.REDSTONE_WIRE); }
		place("ringB+beatline", b, true);
		w.clear(); w.put("torch", new BlockPos(0, 1, 0)); w.put("beat10", new BlockPos(2, 1, 0)); w.put("beat20", new BlockPos(3, 1, 1)); w.put("dust", new BlockPos(0, -1, 0));
		lever(ClockModules.RING_LEVER, true);
		log("ringB from lever " + trace(w, false, 100, null));
		log("ringB piston line " + trace(Map.of("beat pistons", new BlockPos(0, -2, -5)), true, 65, null));
		w.remove("dust");
		stress("ringB", ClockModules.RING_LEVER, new ArrayList<>(w.values()), null);
	}

	/** One line of five: kind of wiring, piston, direction. Trigger is a 2 gt observer pulse at z=5 (dust) or a level toggled at z=5 (rail). */
	void line(String kind, Block piston, Direction d) throws Exception {
		Mod m = new Mod(); BlockPos drive; boolean level = false;
		switch (kind) {
			case "dustOnBack" -> { ClockModules.lineDown(m, piston); drive = new BlockPos(0, 1, 5); }
			case "blockBeside" -> { ClockModules.lineBlock(m, piston, d); drive = new BlockPos(-1, 1, 5); }
			case "relay" -> { ClockModules.lineRelay(m, piston, d); drive = new BlockPos(-2, 0, 5); }
			case "targetBelow" -> { ClockModules.lineTargetBelow(m, 0, 0, piston); drive = new BlockPos(-1, -1, 5); }
			default -> throw new IllegalArgumentException(kind);
		}
		boolean lvl = level;
		if (!level) { m.dust(drive.getX(), drive.getY(), 5); m.face(drive.getX(), drive.getY(), 6, Blocks.OBSERVER, Direction.SOUTH); }
		clear(); m.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3)); tick(20);
		boolean[] on = {false};
		Runnable fire = () -> { on[0] = !on[0]; set(drive.getX(), drive.getY(), lvl ? 5 : 7, on[0] ? (lvl ? Blocks.REDSTONE_BLOCK : Blocks.GLASS) : Blocks.AIR); };
		boolean sticky = piston == Blocks.STICKY_PISTON;
		BlockPos f1 = BlockPos.ZERO.relative(d), f2 = f1.relative(d), f3 = f2.relative(d);
		String name = kind + (sticky ? " sticky " : " normal ") + d;
		for (int z = 0; z < 5; z++) { BlockPos s = (sticky ? f2 : f1).offset(0, 0, z); set(s.getX(), s.getY(), s.getZ(), Blocks.STONE); }
		Map<String, BlockPos> w = new LinkedHashMap<>(); w.put("P", BlockPos.ZERO); w.put("+1", f1); w.put("+2", f2); w.put("+3", f3);
		fire.run(); log("LINE " + name + " fire1 " + trace(w, true, 14, null));
		fire.run(); log("LINE " + name + " fire2 " + trace(w, true, 14, null));
		for (BlockPos f : new BlockPos[] {f1, f2, f3}) for (int z = 0; z < 5; z++) set(f.getX(), f.getY(), f.getZ() + z, Blocks.AIR);
		tick(20);
		if (sticky) return;
		// which cells around the line get their lava woken up (z=2 slice)
		StringBuilder map = new StringBuilder();
		for (int y = 4; y >= -5; y--) {
			map.append(" | y").append(y).append(" ");
			for (int x = -5; x <= 4; x++) {
				BlockPos q = o.offset(x, y, 2), r = new BlockPos(x, y, 0);
				if (r.equals(f1)) { map.append('^'); continue; }
				if (!lv.getBlockState(q).isAir()) { map.append('#'); continue; }
				lv.setBlock(q, Blocks.LAVA.defaultBlockState(), 2 | 16); lv.getFluidTicks().clearArea(area());
				fire.run(); boolean hit = false;
				for (int t = 0; t < 12; t++) { tick(1); hit |= lv.getFluidTicks().hasScheduledTick(q, Fluids.LAVA); }
				lv.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16); lv.getFluidTicks().clearArea(area());
				map.append(hit ? '!' : '.');
			}
		}
		log("LAVA " + name + " x -5..4" + map);
	}

	void lines() throws Exception {
		for (Block p : new Block[] {Blocks.PISTON, Blocks.STICKY_PISTON}) {
			line("dustOnBack", p, Direction.DOWN);
			for (Direction d : new Direction[] {Direction.EAST, Direction.UP}) { line("blockBeside", p, d); line("relay", p, d); }
			line("targetBelow", p, Direction.UP);
		}
		// how long a pulse a sticky piston needs to bring its stone back
		for (int hold = 1; hold <= 6; hold++) {
			Mod m = new Mod(); ClockModules.lineBlock(m, Blocks.STICKY_PISTON, Direction.EAST); m.dust(-1, 1, 5);
			clear(); m.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3)); for (int z = 0; z < 5; z++) set(1, 0, z, Blocks.STONE); tick(5);
			set(-1, 1, 6, Blocks.REDSTONE_BLOCK); tick(hold); set(-1, 1, 6, Blocks.AIR); tick(12);
			log("STICKY holding a stone, pulse " + hold + " gt: +1 " + row(new BlockPos(1, 0, 0)) + " +2 " + row(new BlockPos(2, 0, 0)));
		}
		// no line at all: observers watching the piston before them
		Mod c = new Mod();
		for (int z = 0; z < 5; z++) { c.face(0, 0, z, Blocks.STICKY_PISTON, Direction.UP); c.face(1, 0, z, Blocks.OBSERVER, Direction.WEST); c.face(2, 0, z, Blocks.PISTON, Direction.UP); c.dust(-1, 1, z); }
		c.dust(-1, 1, 5); c.face(-1, 1, 6, Blocks.OBSERVER, Direction.SOUTH);
		clear(); c.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3)); for (int z = 0; z < 5; z++) { set(0, 2, z, Blocks.STONE); set(2, 1, z, Blocks.STONE); } tick(10); set(-1, 1, 7, Blocks.GLASS);
		Map<String, BlockPos> cw = new LinkedHashMap<>(); cw.put("first", BlockPos.ZERO); cw.put("watcher", new BlockPos(1, 0, 0)); cw.put("second", new BlockPos(2, 0, 0)); cw.put("second+1", new BlockPos(2, 1, 0)); cw.put("second+2", new BlockPos(2, 2, 0));
		log("CHAIN " + trace(cw, true, 24, null));
		// one block line shared by three piston lines
		Mod m = new Mod(); ClockModules.lineBlock(m, Blocks.PISTON, Direction.EAST);
		for (int z = 0; z < 5; z++) { m.face(-2, 0, z, Blocks.STICKY_PISTON, Direction.WEST); m.face(-1, -1, z, Blocks.PISTON, Direction.DOWN); }
		m.dust(-1, 1, 5); m.face(-1, 1, 6, Blocks.OBSERVER, Direction.SOUTH);
		clear(); m.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3)); tick(10); set(-1, 1, 7, Blocks.GLASS);
		Map<String, BlockPos> w = new LinkedHashMap<>(); w.put("east", BlockPos.ZERO); w.put("west", new BlockPos(-2, 0, 0)); w.put("down", new BlockPos(-1, -1, 0));
		log("SHARED " + trace(w, true, 12, null));
	}

	int[] got = new int[2]; int[][] wait = new int[2][5];
	/** Stand-in for lava: a stone appears at (2,7) 14 gt after the last one left; the player takes everything that reaches the row. */
	void feed() {
		for (int s = 0; s < 2; s++) for (int z = 0; z < 5; z++) {
			int x = ClockModules.c(s, 2);
			if (at(x, 7, z).isAir()) { if (++wait[s][z] >= 14) { set(x, 7, z, Blocks.STONE); wait[s][z] = 0; } } else wait[s][z] = 0;
			for (int k = 4; k <= 5; k++) if (at(ClockModules.c(s, k), 3, z).is(Blocks.STONE)) { got[s]++; set(ClockModules.c(s, k), 3, z, Blocks.AIR); }
		}
	}
	void cornerTest() throws Exception {
		int[][] var = {{2, 2, 4, 2, 4, 8, 4, 2, 2, 2, 2, 4, 2}, {4, 4, 2, 2, 2, 8, 4, 2, 6, 2, 4, 2, 2}, {2, 2, 4, 4, 2, 6, 6, 2, 4, 2, 2, 4, 4}};
		for (int[] g : var) {
			place("corners " + Arrays.toString(g), ClockModules.corners(g), false);
			lever(ClockModules.CORNER_LEVER, true); tick(150);
			List<BlockPos> ps = new ArrayList<>(); int[][] cs = {{2, 5}, {1, 6}, {3, 7}, {2, 3}};
			for (int s = 0; s < 2; s++) for (int[] q : cs) ps.add(new BlockPos(ClockModules.c(s, q[0]), q[1], 0));
			int[] pr = ClockModules.predict(g); List<Integer> want = new ArrayList<>(); for (int v : pr) want.add(Math.floorMod(v - pr[0], 30));
			List<Integer> is = phases(ps, null); log("GAPS " + Arrays.toString(g) + " want " + want + " got " + is + (want.equals(is) ? " ok" : " WRONG"));
		}
		place("corners", ClockModules.corners(), false);
		Map<String, BlockPos> w = new LinkedHashMap<>();
		int[][] cells = {{2, 5}, {1, 6}, {3, 7}, {2, 3}}; String[] nm = {"pull", "merge", "column", "row"};
		for (int s = 0; s < 2; s++) for (int i = 0; i < 4; i++) w.put((s == 0 ? "L" : "R") + nm[i], new BlockPos(ClockModules.c(s, cells[i][0]), cells[i][1], 0));
		lever(ClockModules.CORNER_LEVER, true);
		trace(w, true, 1, this::feed).size();
		trace(w, true, 1, this::feed).forEach((k, v) -> log("CORNER first gt " + k + " " + v));
		trace(w, true, 94, this::feed).forEach((k, v) -> log("CORNER after paste+2 " + k + " " + v));
		for (int i = 0; i < 300; i++) { tick(1); feed(); }
		got[0] = got[1] = 0; for (int i = 0; i < 600; i++) { tick(1); feed(); }
		log("CORNER stones out in 600 gt (100 = one per line of five every 30 gt) L " + got[0] + " R " + got[1]);
		stress("corners", ClockModules.CORNER_LEVER, new ArrayList<>(w.values()), this::feed);
		lever(ClockModules.CORNER_LEVER, true); for (int i = 0; i < 200; i++) { tick(1); feed(); }
		got[0] = got[1] = 0; for (int i = 0; i < 600; i++) { tick(1); feed(); }
		log("CORNER stones out in 600 gt after all the stops L " + got[0] + " R " + got[1]);
		// no stone: when does lava in each free cell of the left half (slice z=2) get an update? 0 = the left row piston starts
		for (int s = 0; s < 2; s++) for (int z = 0; z < 5; z++) for (int y = 3; y <= 7; y++) for (int x = 2; x <= 8; x++) if (at(ClockModules.c(s, x), y, z).is(Blocks.STONE)) set(ClockModules.c(s, x), y, z, Blocks.AIR);
		tick(60);
		BlockPos lr = new BlockPos(2, 3, 0);
		for (int y = 11; y >= 1; y--) { StringBuilder b = new StringBuilder(); for (int x = -3; x <= 6; x++) {
			BlockPos q = o.offset(x, y, 2);
			if (!lv.getBlockState(q).isAir()) { b.append("# "); continue; }
			if ((x == 3 && y == 6) || (x == 3 && y == 3) || (x == 2 && y == 6)) { b.append("^ "); continue; }
			for (int i = 0; i < 40; i++) { char c0 = st(lr); tick(1); if (c0 != 'E' && st(lr) == 'E') break; }
			lv.setBlock(q, Blocks.LAVA.defaultBlockState(), 2 | 16); lv.getFluidTicks().clearArea(area());
			StringBuilder h = new StringBuilder();
			for (int t = 1; t <= 30; t++) { tick(1); if (lv.getFluidTicks().hasScheduledTick(q, Fluids.LAVA)) { h.append(h.isEmpty() ? "" : ",").append(t); lv.getFluidTicks().clearArea(area()); } }
			lv.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16); lv.getFluidTicks().clearArea(area());
			b.append(h.isEmpty() ? "." : h).append(' ');
		} log("CORNER LAVA y" + y + " x-3..6: " + b); }
	}

	/** The generator line with real lava, triggers toggled by the test every 30 gt. merge = pistons start this long after the sticky starts to retract. */
	void genTest() {
		for (int v = 0; v < 8; v++) {
			boolean cut = v >= 4; int hold = cut ? new int[] {4, 6, 8, 8}[v - 4] : 0, merge = new int[] {2, 4, 6, 10, 4, 4, 4, 12}[v];
			Mod m = new Mod();
			for (int z = 0; z < 5; z++) { m.face(-1, 1, z, Blocks.PISTON, Direction.EAST); m.dust(-2, 2, z); }
			m.dust(-2, 2, 5); m.face(-2, 2, 6, Blocks.OBSERVER, Direction.SOUTH);
			if (cut) { ClockModules.lineTargetBelow(m, 0, 0, Blocks.STICKY_PISTON); ClockModules.cutTail(m, -1, -1, hold); m.face(-1, -1, 8, Blocks.OBSERVER, Direction.SOUTH); }
			else { for (int z = 0; z < 5; z++) { m.face(0, 0, z, Blocks.STICKY_PISTON, Direction.UP); m.face(-1, 0, z, Blocks.OBSERVER, Direction.WEST); m.dust(-2, 0, z); } m.dust(-2, 0, 5); m.face(-2, 0, 6, Blocks.OBSERVER, Direction.SOUTH); }
			ClockModules.generator(m, 0, 0, Direction.EAST); ClockModules.lava(m, 0, 3);
			clear(); m.m.forEach((p, s) -> lv.setBlock(o.offset(p), s, 3)); tick(250);
			int c = cut ? 2 + hold + 2 : 2 + 2 + 2, n = 0; boolean on = false, on2 = false;
			StringBuilder tr = new StringBuilder(); String last = "";
			for (int t = 0; t < 30 * 30; t++) {
				if (t % 30 == 0) { on = !on; set(cut ? -1 : -2, cut ? -1 : 0, cut ? 9 : 7, on ? Blocks.GLASS : Blocks.AIR); }
				if (t % 30 == Math.floorMod(c + merge - 2, 30)) { on2 = !on2; set(-2, 2, 7, on2 ? Blocks.GLASS : Blocks.AIR); }
				tick(1);
				if (t >= 300 && t < 330) { String s = "" + st(new BlockPos(0, 0, 2)) + st(new BlockPos(0, 1, 2)) + st(new BlockPos(0, 2, 2)) + st(new BlockPos(1, 1, 2)); if (!s.equals(last)) tr.append(" ").append(t - 299).append(":").append(s); last = s; }
				for (int z = 0; z < 5; z++) if (at(1, 1, z).is(Blocks.COBBLESTONE) || at(1, 1, z).is(Blocks.STONE)) { if (t >= 300) n++; set(1, 1, z, Blocks.AIR); }
			}
			log("GEN " + (cut ? "rests powered, cut for " + hold : "rests off, 2 gt pulse") + " retract tick " + c + " merge +" + merge + ": " + n + " of 100 | slice 2 sticky,rest cell,forming cell,merge cell" + tr);
		}
	}
	void realTest() throws Exception {
		int[] g = ClockModules.REAL;
		place("realcorners", ClockModules.realCorners(g), true);
		List<BlockPos> ps = new ArrayList<>(); int[][] cs = {{2, 5}, {1, 6}, {3, 7}, {2, 3}};
		for (int s = 0; s < 2; s++) for (int[] q : cs) ps.add(new BlockPos(ClockModules.c(s, q[0]), q[1], 0));
		String[] nm = {"Lpull", "Lmerge", "Lcolumn", "Lrow", "Rpull", "Rmerge", "Rcolumn", "Rrow"};
		Map<String, BlockPos> w = new LinkedHashMap<>(); for (int i = 0; i < 8; i++) w.put(nm[i], ps.get(i));
		w.put("Lforming", new BlockPos(2, 7, 0)); w.put("Llava", new BlockPos(2, 8, 0));
		lever(ClockModules.REAL_LEVER, true);
		trace(w, true, 100, this::take).forEach((k, v) -> log("REAL after paste " + k + " " + v));
		for (int i = 0; i < 300; i++) { tick(1); take(); }
		got[0] = got[1] = 0; for (int i = 0; i < 1200; i++) { tick(1); take(); }
		log("REAL out in 1200 gt (200 = full) L " + got[0] + " R " + got[1]);
		int[] pr = ClockModules.predictReal(g); List<Integer> want = new ArrayList<>(); for (int v : pr) want.add(Math.floorMod(v - pr[0], 30));
		log("REAL phases want " + want + " got " + phases(ps, this::take));
		stress("realcorners", ClockModules.REAL_LEVER, ps, this::take);
		lever(ClockModules.REAL_LEVER, true); for (int i = 0; i < 300; i++) { tick(1); take(); }
		got[0] = got[1] = 0; for (int i = 0; i < 1200; i++) { tick(1); take(); }
		int lavaCells = 0; for (int z = 0; z < 5; z++) for (int x : new int[] {2, 10}) if (at(x, 8, z).is(Blocks.LAVA)) lavaCells++;
		log("REAL out in 1200 gt after all the stops L " + got[0] + " R " + got[1] + " lava cells " + lavaCells + " of 10");
	}
	void take() {
		for (int s = 0; s < 2; s++) for (int z = 0; z < 5; z++) { BlockPos q = new BlockPos(ClockModules.c(s, 4), 3, z); if (at(q).is(Blocks.COBBLESTONE) || at(q).is(Blocks.STONE)) { got[s]++; set(q.getX(), 3, z, Blocks.AIR); } }
	}

	void part(String n, java.util.concurrent.Callable<Void> r) { try { r.call(); } catch (Throwable e) { log("ERR " + n + " " + e); e.printStackTrace(System.out); } }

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
			srv.runOnServer(s -> {
				lv = s.overworld(); o = feet.offset(-6, 14, 6);
				part("rings", () -> { rings(); return null; });
				part("lines", () -> { lines(); return null; });
				part("gen", () -> { genTest(); return null; });
				part("corners", () -> { cornerTest(); return null; });
				part("real", () -> { realTest(); return null; });
			});
			srv.runCommand("execute as @a run tp @s " + (o.getX() + 18) + " " + (o.getY() + 14) + " " + (o.getZ() + 16) + " 140 35");
			context.waitTicks(3);
			context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
			srv.runCommand("execute as @a run tp @s " + (o.getX() + 18) + " " + (o.getY() + 14) + " " + (o.getZ() + 16) + " 140 35");
			context.waitTicks(30);
			context.takeScreenshot("clock-corners");
			log("DONE");
		}
	}
}
