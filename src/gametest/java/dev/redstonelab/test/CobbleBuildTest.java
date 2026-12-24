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
public class CobbleBuildTest implements FabricClientGameTest {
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
		for (int x = -19; x <= 21; x++) for (int y = -4; y <= 6; y++) for (int z = -6; z <= 15; z++) lv.setBlock(c.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
	}

	void build() {
		clear(o);
		// clock first, held off by its lever
		BlockPos k = o.offset(0, 0, 12);
		set(k, Blocks.SMOOTH_STONE);
		base(o.offset(0, 1, 12));
		set(k.above(), Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true));
		set(k.east(), Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST).setValue(BlockStateProperties.LIT, false));
		dust(o.offset(1, 0, 13));
		for (int x = 1; x >= -2; x--) dust(o.offset(x, 0, 14));
		dust(o.offset(-2, 0, 13));
		dust(o.offset(-2, 0, 12));
		rep(o.offset(-1, 0, 12), Direction.EAST, 4);
		set(o.offset(1, 0, 11), Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
		dust(o.offset(1, 0, 10));

		for (int x = 0; x < 3; x++) for (int z = -1; z < 5; z++) {
			set(o.offset(x, -2, z), Blocks.BARREL);
			set(o.offset(x, -1, z), Blocks.HOPPER);
			if (z >= 0) for (int y = 0; y < 3; y++) set(o.offset(x, y, z), Blocks.COBBLESTONE);
			if (z >= 0) set(o.offset(x, 3, z), Blocks.SMOOTH_STONE);
		}
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) set(o.offset(x, y, 5), Blocks.OBSIDIAN);
		for (int s = 0; s < 2; s++) {
			Direction in = s == 0 ? Direction.EAST : Direction.WEST;
			// rows, generators, pistons, fluids
			for (int y = 0; y < 3; y++) {
				int g = deck(y), i = 0;
				for (int z = 0; z < 5; z++) if (gen(s, y, z)) {
					for (int d = 1; d <= g; d++) set(p(s, d, y, z), Blocks.COBBLESTONE);
					set(p(s, g + 1, y, z), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, in));
				} else set(p(s, 1, y, z), Blocks.OBSIDIAN);
			}
			for (int y = 0; y < 3; y++) {
				int g = deck(y);
				int[] group = new int[7]; Arrays.fill(group, -1);
				int i = 0;
				for (int z = -1; z <= 5; z++) if (gen(s, y, z - 1) || gen(s, y, z + 1)) group[z + 1] = i++ % 2;
				for (int z = -1; z <= 5; z++) {
					if (group[z + 1] >= 0) { // lava spot: casing, and a timing piston that updates the lava on every beat
						solid(p(s, g - 1, y, z)); solid(p(s, g, y - 1, z)); solid(p(s, g, y + 1, z));
						solid(p(s, g, y, z - 1)); solid(p(s, g, y, z + 1));
						set(p(s, g + 1, y, z), Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, y == 2 ? Direction.UP : Direction.DOWN));
						if (group[z + 1] == 0) { rep(p(s, g + 2, y, z), in, 1); dust(p(s, g + 3, y, z)); dust(p(s, g + 4, y, z)); }
						else for (int d = 2; d <= 4; d++) rep(p(s, g + d, y, z), in, 2);
						dust(p(s, g + 5, y, z));
					} else if (gen(s, y, z)) { // generator lane; the lowest deck powers its pistons from below
						int ly = y == 0 ? -1 : y;
						set(p(s, g, y + 1, z), CobbleGameTest.WATER);
						if (y == 0) set(p(s, g + 1, -1, z), Blocks.SMOOTH_STONE);
						if (y == 1) { rep(p(s, g + 2, y, z), in, 1); dust(p(s, g + 3, y, z)); set(p(s, g + 4, y, z), Blocks.SMOOTH_STONE); } // floor of the lava above
						else for (int d = 2; d <= 4; d++) rep(p(s, g + d, ly, z), in, 2);
						dust(p(s, g + 5, ly, z));
					} else if (z == 5) dust(p(s, g + 5, y == 0 ? -1 : y, z)); // below the timing piston of the deck above
				}
				for (int z = 6; z <= 6 + y; z++) dust(p(s, g + 5, y, z));
				for (int z = -1; z <= 5; z++) if (group[z + 1] >= 0) set(p(s, g, y, z), Blocks.LAVA);
			}
			// feed: the back line runs out to the top deck first, then back in to the middle and bottom decks. A lower deck's
			// dust updates the lava above it, so each deck must already be in step before the next one starts.
			for (int d = -1; d <= 5; d++) dust(p(s, d, 0, 10));
			rep(p(s, 6, 0, 10), in.getOpposite(), 1);
			for (int d = 7; d <= 10; d++) dust(p(s, d, 0, 10));
			dust(p(s, 11, 1, 10)); dust(p(s, 12, 2, 10)); dust(p(s, 13, 2, 10));
			rep(p(s, 14, 2, 10), in.getOpposite(), 1);
			dust(p(s, 15, 2, 10));
			dust(p(s, 15, 2, 9));
			for (int d = 14; d >= 12; d--) rep(p(s, d, 2, 8), in, 2);
			dust(p(s, 11, 2, 8));
			for (int d = 10; d >= 8; d--) rep(p(s, d, 1, 7), in, 2);
			dust(p(s, 7, 1, 7));
		}
	}

	void tick(int n) { for (int i = 0; i < n; i++) lv.tick(() -> true); }
	void lever(BlockPos at, boolean run) {
		BlockPos l = at.offset(0, 1, 12);
		set(l, lv.getBlockState(l).setValue(BlockStateProperties.POWERED, !run));
		lv.updateNeighborsAt(l.below(), Blocks.LEVER);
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
			if (t % Math.max(swing, 1) == 0) for (int z = 0; z < 5; z++) {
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
		return d.size() + " changed " + d.keySet().stream().limit(40).toList();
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
		for (int s = 0; s < 2; s++) for (int y = 0; y < 3; y++) { b.append("s").append(s).append("y").append(y).append("["); for (int z = -1; z <= 5; z++) { BlockPos q = p(s, deck(y), y, z); if (lv.getBlockState(q).is(Blocks.LAVA)) b.append(due.containsKey(q) ? due.get(q) % 30 : "-").append(" "); } b.append("] "); }
		return b.toString();
	}

	void all() throws Exception {
		build();
		tick(200);
		BlockPos min = new BlockPos(-17, -2, -2), max = new BlockPos(19, 4, 14);
		Clipboard clip = Clipboard.copy(lv, o.offset(min), o.offset(max));
		log("size " + clip.sizeX() + "x" + clip.sizeY() + "x" + clip.sizeZ() + " blocks " + clip.blockCount());
		lever(o, true);
		StringBuilder tr = new StringBuilder();
		for (int i = 0; i < 45; i++) {
			tr.append(lv.getBlockState(o.offset(1, 0, 12)).getValue(BlockStateProperties.LIT) ? "T" : "t").append(lv.getBlockState(o.offset(-1, 0, 12)).getValue(BlockStateProperties.POWERED) ? "R" : "r")
				.append(lv.getBlockState(o.offset(1, 0, 11)).getValue(BlockStateProperties.POWERED) ? "O" : "o").append(lv.getBlockState(o.offset(1, 0, 10)).getValue(BlockStateProperties.POWER)).append("/").append(lv.getBlockState(p(0, 7, 0, 1)).getValue(BlockStateProperties.POWER)).append("/").append(lv.getBlockState(p(0, 3, -1, 1)).is(Blocks.PISTON_HEAD) ? "L" : "l").append(" ");
			tick(1);
		}
		lever(o, false); tick(150); lever(o, true);
		Map<BlockPos, String> last = new HashMap<>(); Map<String, StringBuilder> ev = new TreeMap<>();
		for (int t = 0; t < 64; t++) {
			tick(1);
			Map<BlockPos, Long> due = due();
			for (int sd = 0; sd < 2; sd++) for (int y = 0; y < 3; y++) for (int z = -1; z <= 5; z++) {
				BlockPos l = p(sd, deck(y), y, z), d = p(sd, deck(y) + 1, y, z);
				String key = "s" + sd + "y" + y + "z" + z;
				String now = beat(d) + (lv.getBlockState(l).is(Blocks.LAVA) ? (due.containsKey(l) ? "L" + (due.get(l) - lv.getGameTime()  + t) : "L-") : "");
				if (!lv.getBlockState(l).is(Blocks.LAVA) && !gen(sd, y, z)) continue;
				if (!now.equals(last.get(d))) ev.computeIfAbsent(key, k -> new StringBuilder()).append(t).append(":").append(now).append(" ");
				last.put(d, now);
			}
		}
		ev.forEach((k, v) -> log("start " + k + (lv.getBlockState(p(k.charAt(1) - '0', deck(k.charAt(3) - '0'), k.charAt(3) - '0', Integer.parseInt(k.substring(5)))).is(Blocks.LAVA) ? " LAVA " : " gen ") + v));
		log("trace " + tr + " lever " + lv.getBlockState(o.offset(0, 1, 12)));
		lever(o, false); tick(150); lever(o, true); tick(100);
		String[] when = {"idle 100", "mining 30", "mining 120", "mining 240"};
		log("lava slots " + when[0] + " " + slots());
		Map<String, List<Integer>> forms = new TreeMap<>();
		Map<String, Boolean> was = new HashMap<>();
		StringBuilder one = new StringBuilder();
		for (int t = 0; t < 240; t++) {
			lv.tick(() -> true);
			for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (cob(o, x, y, z)) set(o.offset(x, y, z), Blocks.AIR);
			if (t == 30) log("lava slots " + when[1] + " " + slots());
			if (t == 120) log("lava slots " + when[2] + " " + slots());
			if (t == 239) log("lava slots " + when[3] + " " + slots());
			if (t >= 120 && t < 160) { ext.append(beat(p(0, 11, 2, -1))).append(beat(p(0, 11, 2, 1))).append(beat(p(0, 11, 2, 2))).append(" "); }
			for (int sd = 0; sd < 2; sd++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (gen(sd, y, z)) {
				BlockState b = lv.getBlockState(p(sd, deck(y), y, z));
				String key = "s" + sd + "y" + y + "z" + z;
				boolean c = b.is(Blocks.COBBLESTONE) || (b.is(Blocks.MOVING_PISTON) && false);
				if (t >= 120 && c && !was.getOrDefault(key, false)) forms.computeIfAbsent(key, kk -> new ArrayList<>()).add(t % 30);
				was.put(key, c);
				if (t >= 120 && t < 180 && key.equals("s0y2z2")) one.append(c ? "C" : b.is(Blocks.AIR) ? "." : b.is(Blocks.PISTON_HEAD) ? "h" : b.is(Blocks.MOVING_PISTON) ? "m" : "?");
				if (!forms.containsKey(key)) forms.put(key, new ArrayList<>());
			}
		}
		log("deck 2 pistons g0/g1/gen " + ext);
		log("forms " + forms);
		log("one generator " + one);
		log("built: " + measure(o, 7, 0, 3000, false));
		var file = SchematicFiles.save(clip, "Cobble Wall 3x3x5");
		log("saved " + file);
		Clipboard in = SchematicFiles.load(file);
		Map<String, Integer> mats = new TreeMap<>();
		for (Clipboard.Entry e : in.entries()) mats.merge(e.state().getBlock().getName().getString(), 1, Integer::sum);
		log("materials " + mats);
		// paste the file somewhere else without block updates, the way a schematic paste does
		lever(o, false);
		BlockPos q = o.above(12);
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
		for (int sw : new int[] {0, 5, 6, 7, 8}) log("pasted: " + measure(q, sw, 0, 3000, false));
		for (int pause : new int[] {20, 60, 200, 405, 1003}) log("pasted: " + measure(q, 7, pause, 3000, false));
		refill = false;
		log("switched off half empty: " + measure(q, 7, 0, 3000, false));
		log("switched off half empty again: " + measure(q, 7, 0, 3000, false));
		refill = true;
		log("pasted with drops: " + measure(q, 7, 0, 6000, true));
		int inBarrels = 0, inHoppers = 0;
		for (int x = 0; x < 3; x++) for (int z = -1; z < 5; z++) for (int y = -2; y < 0; y++)
			if (lv.getBlockEntity(q.offset(x, y, z)) instanceof net.minecraft.world.Container c) for (int i = 0; i < c.getContainerSize(); i++) { if (y == -2) inBarrels += c.getItem(i).getCount(); else inHoppers += c.getItem(i).getCount(); }
		int loose = 0, front = 0;
		for (var e : lv.getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) { loose += ie.getItem().getCount(); if (ie.getZ() < q.getZ()) front += ie.getItem().getCount(); }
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
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(-1, 8, 6); try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			String[] views = {"1.5 13 -6 0 15 front", "-16 24 -9 -35 40 left", "1.5 30 24 180 50 back"};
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
