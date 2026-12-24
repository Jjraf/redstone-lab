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

/** The complete side-fed cobble wall with its own clock and lever: build, export, paste the file elsewhere, measure the pasted copy. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleCoreTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	BlockPos o;
	ServerLevel lv;

	BlockPos p(int s, int d, int y, int z) { return o.offset(s == 0 ? -d : 2 + d, y, z); }
	void set(BlockPos q, BlockState b) { lv.setBlock(q, b, 3); }
	void set(BlockPos q, Block b) { set(q, b.defaultBlockState()); }
	static int deck(int y) { return 2 + 4 * y; }
	static boolean gen(int s, int y, int z) { return z >= 0 && z < 5 && (y + z) % 2 == s; }
	/** A repeater carrying the signal toward {@code out}. */
	void rep(BlockPos q, Direction out, int ticks) {
		base(q);
		set(q, Blocks.REPEATER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, out.getOpposite()).setValue(BlockStateProperties.DELAY, ticks));
	}
	void base(BlockPos q) { if (!lv.getBlockState(q.below()).isCollisionShapeFullBlock(lv, q.below())) set(q.below(), Blocks.SMOOTH_STONE); }
	void dust(BlockPos q) { base(q); set(q, Blocks.REDSTONE_WIRE); }
	void solid(BlockPos q) { if (lv.getBlockState(q).isAir()) set(q, Blocks.SMOOTH_STONE); }

	void clear(BlockPos c) {
		for (int x = -9; x <= 8; x++) for (int y = -8; y <= 11; y++) for (int z = -6; z <= 15; z++) lv.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
	}

	boolean slowFront = true;
	int phase = 0;
	int offset = 0; // game ticks between starting the top half and the bottom half
	final Set<String> dropped = new HashSet<>();
	static final Block OBS = Blocks.OBSERVER;
	static boolean topGen(int x, int z) { return x >= 0 && x < 3 && z >= 0 && z < 5 && (x + z) % 2 == 0; }
	static boolean lowGen(int x, int z) { return x >= 0 && x < 3 && z >= 0 && z < 5 && (x + z) % 2 == 1; }
	static boolean near(boolean top, int x, int z) {
		return top ? topGen(x - 1, z) || topGen(x + 1, z) || topGen(x, z - 1) || topGen(x, z + 1) : lowGen(x - 1, z) || lowGen(x + 1, z) || lowGen(x, z - 1) || lowGen(x, z + 1);
	}
	static boolean spot(boolean top, int x, int z) { return Math.floorMod(x + z, 2) == (top ? 1 : 0) && near(top, x, z); }
	static boolean water(boolean top, int x, int z) {
		if (!top) return x == 1 && (z == 1 || z == 3);
		return Math.floorMod(x + 3 * z, 8) / 2 == 3;
	}
	void put(int x, int y, int z, Block b) { set(o.offset(x, y, z), b); }
	void put(int x, int y, int z, BlockState b) { set(o.offset(x, y, z), b); }
	static BlockState face(Block b, Direction d) { return b.defaultBlockState().setValue(BlockStateProperties.FACING, d); }

	/** A row of repeaters on a sheet: ticks[i] is the delay of the i-th cell from startX onward in direction dx; 0 = nothing. */
	void row(int y, int z, int startX, int dx, int... ticks) {
		for (int i = 0; i < ticks.length; i++) if (ticks[i] > 0) rep(o.offset(startX + dx * i, y, z), dx > 0 ? Direction.EAST : Direction.WEST, ticks[i]);
	}

	void clock(int y) { // 20 gt square wave; every edge is a beat
		put(-6, y, 4, Blocks.SMOOTH_STONE);
		put(-6, y + 1, 4, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true));
		put(-5, y, 4, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.LIT, false));
		for (int z = -1; z <= 6; z++) dust(o.offset(-4, y, z));
		dust(o.offset(-5, y, 6)); dust(o.offset(-6, y, 6));
		rep(o.offset(-6, y, 5), Direction.NORTH, 4);
	}

	void build() {
		clear(o);
		// the wall, side walls, back
		for (int y = 0; y < 3; y++) {
			for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) put(x, y, z, Blocks.COBBLESTONE);
			for (int z = 0; z < 5; z++) { put(-1, y, z, Blocks.SMOOTH_STONE); put(3, y, z, Blocks.SMOOTH_STONE); }
			for (int x = 0; x < 3; x++) put(x, y, 5, Blocks.SMOOTH_STONE);
		}
		// floor: hoppers under the columns that are fed from above
		for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++) put(x, -1, z, Blocks.SMOOTH_STONE);
		for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) {
			if (lowGen(x, z)) put(x, -1, z, Blocks.COBBLESTONE);
			else if (x == 1) put(x, -1, z, Blocks.OBSIDIAN);
			else {
				put(x == 0 ? -1 : 3, -1, z, Blocks.BARREL);
				put(x, -1, z, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, x == 0 ? Direction.WEST : Direction.EAST));
			}
		}
		put(-1, -1, -1, Blocks.BARREL); put(3, -1, -1, Blocks.BARREL);
		put(0, -1, -1, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.WEST));
		put(1, -1, -1, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST));
		put(2, -1, -1, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.EAST));
		// roof
		for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++) if (near(true, x, z) || topGen(x, z)) put(x, 3, z, topGen(x, z) ? Blocks.COBBLESTONE : Blocks.OBSIDIAN);

		for (int half = 0; half < 2; half++) {
			boolean top = half == 0;
			int gy = top ? 4 : -2, py = top ? 5 : -3;
			for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++) {
				if (top ? topGen(x, z) : lowGen(x, z)) {
					put(x, gy, z, Blocks.COBBLESTONE);
					put(x, py, z, face(Blocks.PISTON, top ? Direction.DOWN : Direction.UP));
				} else if (!top && x == 1 && z == -1) { if (slowFront) put(x, gy, z, Blocks.SMOOTH_STONE); }
				else if (spot(top, x, z)) {
					for (Direction d : Direction.Plane.HORIZONTAL) { int nx = x + d.getStepX(), nz = z + d.getStepZ(); if (!(top ? topGen(nx, nz) : lowGen(nx, nz)) && !spot(top, nx, nz)) solid(o.offset(nx, gy, nz)); }
					boolean w = water(top, x, z);
					if (w) { put(x, gy, z, CobbleGameTest.WATER); put(x, py, z, Blocks.SMOOTH_STONE); }
					else if (top) put(x, py, z, face(Blocks.PISTON, Direction.UP));
					else put(x, py, z, face(Blocks.PISTON, x <= 0 ? Direction.WEST : x >= 2 ? Direction.EAST : z < 0 ? Direction.NORTH : Direction.SOUTH));
					if (top) { put(x, 7, z, face(OBS, Direction.UP)); if (w) put(x, 6, z, face(OBS, Direction.UP)); }
				}
			}
		}
		// top sheet (repeaters sit on the observers, which watch them)
		int t = 8;
		row(t, -1, -3, 1, 4, 4, 2, 1, 4, 1);
		row(t, 0, -3, 1, 4, 4, 3, 4, 1, 4, 1);
		row(t, 1, -3, 1, 2, 2, 1, 1, 4, 1, 4);
		dust(o.offset(4, t, 1)); dust(o.offset(4, t, 2));
		row(t, 2, 3, -1, 1, 4, 1, 4, 1);
		row(t, 3, -3, 1, 4, 4, 4, 4, 4, 1);
		row(t, 4, -3, 1, 2, 3, 1, 4, 1, 4, 1);
		row(t, 5, -3, 1, 4, 4, 2, 1, 4, 1);
		clock(t);
		// bottom sheet
		int b = -5;
		row(b, 0, -3, 1, 4, 4, 4, 4, 4, 1);
		row(b, 2, -3, 1, 2, 2, 1, 1, 4, 1, 4);
		for (int z = 1; z <= 3; z++) dust(o.offset(4, b, z));
		row(b, 1, 3, -1, 1, 4, 1, 4, 1);
		row(b, 3, 3, -1, 1, 4, 1, 4, 1);
		row(b, 4, -3, 1, 4, 4, 4, 4, 4, 1);
		row(b, 5, -3, 1, 3, 2, 2, 2, 2);
		clock(b);
		for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++) if (spot(false, x, z) && z != -1) put(x, -4, z, face(OBS, Direction.DOWN));
		// lava last
		for (int half = 0; half < 2; half++) for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++)
			if (spot(half == 0, x, z) && !water(half == 0, x, z) && !(half == 1 && z == -1)) put(x, half == 0 ? 4 : -2, z, dropped.contains(half + ":" + x + "," + z) ? Blocks.SMOOTH_STONE : Blocks.LAVA);
	}

	void tick(int n) { for (int i = 0; i < n; i++) lv.tick(() -> true); }
	void lever(BlockPos at, boolean run) {
		for (int y : new int[] {8, -5}) {
			BlockPos l = at.offset(-6, y + 1, 4);
			set(l, lv.getBlockState(l).setValue(BlockStateProperties.POWERED, !run));
			lv.updateNeighborsAt(l.below(), Blocks.LEVER);
			if (y == 8 && run && offset > 0) tick(offset);
		}
	}
	boolean cob(BlockPos at, int x, int y, int z) { return lv.getBlockState(at.offset(x, y, z)).is(Blocks.COBBLESTONE); }

	boolean refill = true;

	String measure(BlockPos at, int swing, int pause, int ticks, boolean drops) {
		if (refill) tick(150); // stop mining, let the wall fill, then switch off
		lever(at, false); tick(150);
		lever(at, true); tick(120);
		int mined = 0, warm = 300; int[] hist = new int[10];
		for (int t = 0; t < warm + pause + ticks; t++) {
			lv.tick(() -> true);
			if (t >= warm && t < warm + pause) continue;
			if ((t + phase) % Math.max(swing, 1) == 0) for (int z = 0; z < 5; z++) {
				if (swing > 0 && !cob(at, 1, 1, z)) continue;
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) {
					n++;
					if (drops) lv.destroyBlock(at.offset(x, y, z), true); else set(at.offset(x, y, z), Blocks.AIR);
				}
				if (t >= warm + pause) { mined += n; hist[n]++; }
				if (swing > 0) break;
			}
		}
		int leak = 0;
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -3; z < 5; z++) if (!lv.getFluidState(at.offset(x, y, z)).isEmpty()) leak++;
		return String.format(Locale.ROOT, "swing %d pause %d: %.3f/gt = %d/h sizes %s leak %d", swing, pause, mined / (double) ticks, mined * 72000L / ticks, Arrays.toString(hist), leak);
	}

	/** What a second look at the structure says: anything popped off, burnt or turned to stone. */
	String diff(BlockPos at, Clipboard c, BlockPos min) {
		Map<String, Integer> d = new TreeMap<>();
		for (Clipboard.Entry e : c.entries()) {
			BlockState now = lv.getBlockState(at.offset(min).offset(e.offset()));
			if (now.getBlock() != e.state().getBlock()) d.merge(e.state().getBlock().getName().getString() + "->" + now.getBlock().getName().getString() + "@" + e.offset().toShortString(), 1, Integer::sum);
		}
		return d.size() + " changed " + d.keySet().stream().limit(30).toList();
	}

	final StringBuilder ext = new StringBuilder();
	String beat(BlockPos b) { BlockState x = lv.getBlockState(b); return x.is(Blocks.PISTON) ? (x.getValue(BlockStateProperties.EXTENDED) ? "E" : "_") : "m"; }

	@SuppressWarnings("unchecked")
	Map<BlockPos, Long> due() {
		Map<BlockPos, Long> due = new HashMap<>();
		for (int cx = (o.getX() - 20) >> 4; cx <= (o.getX() + 22) >> 4; cx++) for (int cz = (o.getZ() - 6) >> 4; cz <= (o.getZ() + 14) >> 4; cz++)
			((net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.material.Fluid>) lv.getChunk(cx, cz).getFluidTicks()).getAll().forEach(t -> due.put(t.pos(), t.triggerTick()));
		return due;
	}

	/** For each lava: when its next tick is due (mod 30), or - if none is scheduled. */
	String slots() {
		Map<BlockPos, Long> due = new HashMap<>();
		for (int cx = (o.getX() - 20) >> 4; cx <= (o.getX() + 22) >> 4; cx++) for (int cz = (o.getZ() - 6) >> 4; cz <= (o.getZ() + 14) >> 4; cz++)
			((net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.material.Fluid>) lv.getChunk(cx, cz).getFluidTicks()).getAll().forEach(t -> due.put(t.pos(), t.triggerTick()));
		StringBuilder b = new StringBuilder("now " + lv.getGameTime() % 30 + ": ");
		for (int half = 0; half < 2; half++) { b.append(half == 0 ? "TOP " : " LOW "); for (int z = -1; z <= 5; z++) { b.append("z").append(z).append("["); for (int x = -1; x <= 3; x++) if (spot(half == 0, x, z)) { BlockPos q = o.offset(x, half == 0 ? 4 : -2, z); b.append(water(half == 0, x, z) ? "W " : !lv.getBlockState(q).is(Blocks.LAVA) ? "X " : due.containsKey(q) ? due.get(q) % 30 + " " : "- "); } b.append("] "); } }
		return b.toString();
	}

	void variants() {
		String[][] drops = {{}, {"1:1,-1"}, {"1:1,5"}, {"1:1,-1", "1:1,5"}, {"0:1,0"}, {"0:1,4"}, {"0:1,0", "0:1,4"}, {"1:1,-1", "1:1,5", "0:1,0"}, {"1:1,-1", "1:1,5", "0:1,0", "0:1,4"}, {"1:1,-1", "0:1,4"}};
		for (String[] d : drops) for (int off : new int[] {0, 2, 4, 6, 8}) {
			dropped.clear(); dropped.addAll(Arrays.asList(d)); offset = off;
			build(); tick(100);
			StringBuilder b = new StringBuilder();
			for (int sw : new int[] {0, 6, 7, 8, 9}) { String m = measure(o, sw, 0, 1260, false); b.append(sw).append(":").append(m.replaceAll(".*= (\\d+)/h.*", "$1")).append(" "); if (sw == 7) b.append(m.replaceAll(".*sizes (\\[.*?\\]).*", "$1")).append(" "); }
			log("VAR drop " + Arrays.toString(d) + " offset " + off + " -> " + b);
		}
		dropped.clear(); offset = 0;
	}

	void all() throws Exception {
		build();
		tick(200);
		BlockPos min = new BlockPos(-6, -6, -2), max = new BlockPos(4, 9, 6);
		Clipboard clip = Clipboard.copy(lv, o.offset(min), o.offset(max));
		log("size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + clip.blockCount());
		lever(o, true); tick(120);
		log("slots idle " + slots());
		int[][] per = new int[3][5];
		for (int t = 0; t < 600; t++) { lv.tick(() -> true); for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 3; y++) if (cob(o, x, y, z)) { set(o.offset(x, y, z), Blocks.AIR); if (t >= 300) per[x][z]++; } }
		log("slots mined " + slots());
		log("columns per 300 gt (30 = every beat) " + Arrays.deepToString(per));
		log("diff " + diff(o, clip, min));
		log("built: " + measure(o, 7, 0, 3000, false));
		var file = SchematicFiles.save(clip, "Cobble Core 3x3x5");
		log("saved " + file);
		Clipboard in = SchematicFiles.load(file);
		Map<String, Integer> mats = new TreeMap<>();
		for (Clipboard.Entry e : in.entries()) mats.merge(e.state().getBlock().getName().getString(), 1, Integer::sum);
		log("materials " + mats);
		// paste the file somewhere else without block updates, the way a schematic paste does
		lever(o, false);
		BlockPos q = o.above(22);
		clear(q);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : in.entries())
			if ((e.state().is(Blocks.REDSTONE_WIRE) || e.state().is(Blocks.REPEATER) || e.state().is(Blocks.LEVER) || e.state().is(Blocks.REDSTONE_WALL_TORCH)) == (pass == 1)) lv.setBlock(q.offset(min).offset(e.offset()), e.state(), 2 | 16);
		log("pasted, 0 ticks: " + diff(q, in, min));
		for (int i = 1; i <= 40; i++) { tick(1); String df = diff(q, in, min); if (!df.startsWith("0")) { log("pasted, tick " + i + ": " + df); break; } }
		StringBuilder near = new StringBuilder();
		for (var e : lv.getAllEntities()) near.append(e.getType().toShortString()).append("@").append(e.blockPosition().subtract(q).toShortString()).append(" ");
		log("entities " + near.substring(0, Math.min(400, near.length())));
		tick(200);
		log("pasted, idle: " + diff(q, in, min));
		for (int sw : new int[] {0, 5, 6, 7, 8}) {
			StringBuilder res = new StringBuilder(); long sum = 0; int n = 0;
			for (phase = 0; phase < Math.max(1, sw); phase += 2) { String m = measure(q, sw, 0, 1400, false); long v = Long.parseLong(m.replaceAll(".*= (\\d+)/h.*", "$1")); res.append(v).append(" "); sum += v; n++; if (sw == 7) res.append(m.replaceAll(".*sizes (\\[.*?\\]).*", "$1")).append(" "); }
			log("AVG swing " + sw + ": " + sum / n + "/h from " + res);
		}
		phase = 0;
		for (int pause : new int[] {60, 405}) log("pasted: " + measure(q, 7, pause, 2000, false));
		refill = false;
		log("switched off half empty: " + measure(q, 7, 0, 3000, false));
		log("switched off half empty again: " + measure(q, 7, 0, 3000, false));
		refill = true;
		log("pasted with drops: " + measure(q, 7, 0, 6000, true));
		int inBarrels = 0, inHoppers = 0;
		for (int x = -1; x <= 3; x++) for (int z = -1; z < 5; z++) for (int y = -1; y < 0; y++)
			if (lv.getBlockEntity(q.offset(x, y, z)) instanceof net.minecraft.world.Container c) for (int i = 0; i < c.getContainerSize(); i++) { if (x == -1 || x == 3) inBarrels += c.getItem(i).getCount(); else inHoppers += c.getItem(i).getCount(); }
		int loose = 0, front = 0;
		for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) { loose += ie.getItem().getCount(); if (ie.getZ() < q.getZ()) front += ie.getItem().getCount(); }
		Map<String, Integer> where = new TreeMap<>();
		for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) { BlockPos w = ie.blockPosition().subtract(q); where.merge("y" + w.getY() + " z" + w.getZ() + " x" + w.getX(), ie.getItem().getCount(), Integer::sum); }
		log("loose at " + where);
		log("barrels " + inBarrels + " hoppers " + inHoppers + " loose " + loose + " (in front " + front + ")");
		lever(q, false); tick(200);
		log("after running: " + diff(q, in, min));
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
			String[] views = {"1.5 22 -5 0 5 front", "-13 34 -11 -45 35 left", "14 32 17 135 30 back"};
			for (String v : views) {
				String[] a = v.split(" ");
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(3);
				context.runOnClient(mc -> { mc.player.getAbilities().flying = true; });
				srv.runCommand("execute as @a run tp @s " + (o.getX() + Double.parseDouble(a[0])) + " " + (o.getY() + Double.parseDouble(a[1])) + " " + (o.getZ() + Double.parseDouble(a[2])) + " " + a[3] + " " + a[4]);
				context.waitTicks(30);
				context.takeScreenshot("cobble-" + a[5]);
			}
			log("DONE");
		}
	}
}
