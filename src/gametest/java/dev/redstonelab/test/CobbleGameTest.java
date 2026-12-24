package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Measures a 3x3x5 cobblestone wall fed by a checkerboard of side generators. Wall is x 0..2, y 0..2, z 0..4; player at z<0. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleGameTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }

	// Spot = place a fluid can go, next to generator cells. kind: 0,1,2 = lava of that timing group, 3 = water.
	record Spot(BlockPos pos, BlockPos lamp, BlockPos power, String name) {}

	BlockPos o;
	ServerLevel lv;
	final List<Spot> spots = new ArrayList<>();
	final List<BlockPos> gens = new ArrayList<>();
	final Map<String, Integer> kind = new LinkedHashMap<>();
	boolean top = true, sides = true;

	BlockPos p(int side, int d, int y, int z) { return o.offset(side == 0 ? -d : 2 + d, y, z); }
	void set(BlockPos q, BlockState s) { lv.setBlock(q, s, 3); }
	static BlockState st(Block b) { return b.defaultBlockState(); }
	static final BlockState WATER = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:waxed_copper_grate")).defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);

	static boolean sideGen(int s, int y, int z) { return y >= 0 && y < 3 && z >= 0 && z < 5 && (y + z) % 2 == s; }
	static boolean topGen(int x, int z) { return x >= 0 && x < 3 && z >= 0 && z < 5 && (x + z) % 2 == 0; }

	static int deck(int y) { return 2 + 4 * y; }

	void layout() {
		spots.clear(); gens.clear();
		if (sides) for (int s = 0; s < 2; s++) for (int y = 0; y < 3; y++) {
			int d = deck(y), i = 0;
			for (int z = -1; z <= 5; z++) {
				if (sideGen(s, y, z)) spots.add(new Spot(p(s, d, y + 1, z), null, null, "W" + s + ":" + y + "," + z));
				else if (sideGen(s, y, z - 1) || sideGen(s, y, z + 1)) spots.add(new Spot(p(s, d, y, z), p(s, d + 1, y, z), p(s, d + 3, y, z), "S" + s + ":" + (i++ % 2) + ":" + y + "," + z));
			}
		}
		if (top) for (int x = -1; x <= 3; x++) for (int z = -1; z <= 5; z++)
			if (!topGen(x, z) && (topGen(x - 1, z) || topGen(x + 1, z) || topGen(x, z - 1) || topGen(x, z + 1))) spots.add(new Spot(o.offset(x, 4, z), o.offset(x, 5, z), o.offset(x, 7, z), "T:" + x + "," + z));
	}

	void defaults(int rot) {
		kind.clear();
		for (Spot q : spots) {
			if (q.name.startsWith("T")) {
				String[] c = q.name.substring(2).split(",");
				int v = Math.floorMod(Integer.parseInt(c[0]) + 3 * Integer.parseInt(c[1]), 8) / 2;
				kind.put(q.name, (v + rot) % 4);
			} else kind.put(q.name, q.name.startsWith("W") ? 3 : q.name.charAt(3) - '0');
		}
	}

	void build() {
		for (int x = -18; x <= 20; x++) for (int y = -3; y <= 8; y++) for (int z = -5; z <= 8; z++) lv.setBlock(o.offset(x, y, z), st(Blocks.AIR), 2 | 16);
		lv.getFluidTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(o.getX() - 19, o.getY() - 4, o.getZ() - 6, o.getX() + 21, o.getY() + 9, o.getZ() + 9));
		gens.clear();
		for (int x = 0; x <= 2; x++) for (int z = 0; z <= 4; z++) {
			set(o.offset(x, -2, z), st(Blocks.BARREL));
			set(o.offset(x, -1, z), st(Blocks.HOPPER));
			for (int y = 0; y < 3; y++) set(o.offset(x, y, z), st(Blocks.COBBLESTONE));
		}
		for (int x = 0; x <= 2; x++) for (int y = 0; y < 3; y++) set(o.offset(x, y, 5), st(Blocks.OBSIDIAN));
		for (int s = 0; s < 2; s++) for (int k = 0; k < 3; k++) for (int d = deck(k) - 1; d <= deck(k) + 1; d++) for (int y = k - 1; y <= k + 2; y++) for (int z = -2; z <= 6; z++) set(p(s, d, y, z), st(Blocks.SMOOTH_STONE));
		for (int s = 0; s < 2; s++) for (int y = -1; y <= 4; y++) for (int z = -2; z <= 6; z++) set(p(s, 1, y, z), st(Blocks.OBSIDIAN));
		for (int x = -2; x <= 4; x++) for (int y = 3; y <= 5; y++) for (int z = -2; z <= 6; z++) set(o.offset(x, y, z), st(y == 3 && x >= 0 && x <= 2 ? Blocks.OBSIDIAN : Blocks.SMOOTH_STONE));
		for (int s = 0; s < 2 && sides; s++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (sideGen(s, y, z)) {
			int dg = deck(y);
			for (int d = 1; d <= dg; d++) set(p(s, d, y, z), st(Blocks.COBBLESTONE));
			gens.add(p(s, dg, y, z));
			set(p(s, dg + 1, y, z), st(Blocks.PISTON).setValue(BlockStateProperties.FACING, s == 0 ? Direction.EAST : Direction.WEST));
		}
		if (top) for (int x = 0; x < 3; x++) for (int z = 0; z < 5; z++) if (topGen(x, z)) {
			set(o.offset(x, 3, z), st(Blocks.COBBLESTONE));
			set(o.offset(x, 4, z), st(Blocks.COBBLESTONE));
			gens.add(o.offset(x, 4, z));
			set(o.offset(x, 5, z), st(Blocks.PISTON).setValue(BlockStateProperties.FACING, Direction.DOWN));
		}
		for (Spot q : spots) if (q.lamp != null) set(q.lamp, st(Blocks.REDSTONE_LAMP));
		for (Spot q : spots) if (q.lamp == null) continue; else if (q.name.startsWith("T")) set(q.lamp.above(), st(Blocks.REDSTONE_WIRE));
		else {
			boolean left = q.name.startsWith("S0");
			BlockPos r = left ? q.lamp.west() : q.lamp.east();
			set(r.below(), st(Blocks.SMOOTH_STONE));
			set(r, st(Blocks.REPEATER).setValue(BlockStateProperties.HORIZONTAL_FACING, left ? Direction.WEST : Direction.EAST));
		}
		for (Spot q : spots) if (kind.get(q.name) == 3) set(q.pos, WATER);
		for (Spot q : spots) if (kind.get(q.name) != 3) set(q.pos, st(Blocks.LAVA));
	}

	boolean cob(int x, int y, int z) { return lv.getBlockState(o.offset(x, y, z)).is(Blocks.COBBLESTONE); }

	record Result(int mined, int ticks, String text) { long hour() { return mined * 72000L / ticks; } }

	/** swing = ticks per 3x3 swing, 0 = take everything every tick (raw supply). lag = start delay between lava groups. */
	Result run(int period, int on, int swing, int lag, int stall, int ticks) {
		build();
		for (int t = 0; t < 40; t++) lv.tick(() -> true); // settle: every lava goes quiet
		int mined = 0, warm = 500 + stall;
		int[] per = new int[15], hist = new int[10];
		for (int t = 0; t < warm + ticks; t++) {
			for (Spot q : spots) {
				if (q.power == null) continue;
				int k = kind.get(q.name), tt = t - (k == 3 ? 0 : k * lag);
				if (tt < 0) continue;
				if (tt % period == 0) set(q.power, st(Blocks.REDSTONE_BLOCK));
				else if (tt % period == on) set(q.power, st(Blocks.AIR));
			}
			lv.tick(() -> true);
			if (t < 100 || (t > 300 && t < 300 + stall)) continue;
			if (swing == 0 || t % swing == 0) for (int z = 0; z < 5; z++) {
				if (swing != 0 && !cob(1, 1, z)) continue;
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(x, y, z)) {
					set(o.offset(x, y, z), st(Blocks.AIR)); n++;
					if (t >= warm) per[y * 5 + z]++;
				}
				if (t >= warm) { mined += n; hist[n]++; }
				if (swing != 0) break;
			}
		}
		int bad = 0, leak = 0;
		for (Spot q : spots) if (kind.get(q.name) != 3 && !lv.getBlockState(q.pos).is(Blocks.LAVA)) bad++;
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -3; z < 5; z++) if (!lv.getFluidState(o.offset(x, y, z)).isEmpty()) leak++;
		return new Result(mined, ticks, String.format(Locale.ROOT, "top %b sides %b P%d on%d swing%d lag%d stall%d: %.3f/gt = %d/h | sizes %s | cells %s | bad %d leak %d",
				top, sides, period, on, swing, lag, stall, mined / (double) ticks, mined * 72000L / ticks, Arrays.toString(hist), Arrays.toString(per), bad, leak));
	}

	void all() {
		for (int m = 0; m < 3; m++) {
			top = m != 1; sides = m != 0; layout(); defaults(0);
			for (int[] c : new int[][] {{10,4},{10,2},{10,6},{12,4},{8,4}}) log(run(c[0], c[1], 0, 10, 0, 1500).text);
			for (int sw : new int[] {5, 6, 7, 8}) log(run(10, 4, sw, 10, 0, 3000).text);
			log(run(10, 4, 0, 10, 400, 1500).text);
			log(run(10, 4, 7, 10, 400, 3000).text);
		}
		for (int r = 1; r < 4; r++) { defaults(r); log("rot " + r + " " + run(10, 4, 7, 10, 0, 3000).text); }
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		TestUi.init();
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			var srv = sp.getServer();
			srv.runCommand("gamemode creative @a");
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(-1, 5, 6); });
			srv.runOnServer(s -> { try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			context.waitTicks(20);
			srv.runCommand("tp @a " + (o.getX() + 1.5) + " " + (o.getY() + 1) + " " + (o.getZ() - 5) + " 0 10");
			context.waitTicks(20);
			context.takeScreenshot("cobble-front");
			log("DONE");
		}
	}
}
