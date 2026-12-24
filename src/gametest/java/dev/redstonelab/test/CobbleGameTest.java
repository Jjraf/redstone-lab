package dev.redstonelab.test;

import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Measures a 3x3x5 cobblestone wall fed by a checkerboard of side generators. Wall is x 0..2, y 0..2, z 0..4; player at z<0. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleGameTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }

	// {y,z}; the left side feeds rows with y+z even, the right side the odd ones.
	static final int[][] LW = {{1,2},{0,-1},{0,5},{3,0},{3,2},{3,4}};
	static final int[][] LL = {{0,1},{0,3},{1,0},{1,4},{2,1},{2,3},{2,-1},{2,5}};
	static final int[][] RW = {{0,2},{2,2},{1,-1},{1,5}};
	static final int[][] RL = {{1,1},{0,0},{1,3},{0,4},{2,0},{2,4},{3,1},{3,3}};

	BlockPos o;
	ServerLevel lv;
	final List<BlockPos> lavas = new ArrayList<>(), gens = new ArrayList<>();

	BlockPos p(int side, int d, int y, int z) { return o.offset(side == 0 ? -d : 2 + d, y, z); } // d = distance outward from the wall
	void set(BlockPos q, BlockState s) { lv.setBlock(q, s, 3); }
	static BlockState st(Block b) { return b.defaultBlockState(); }

	void build() {
		lavas.clear(); gens.clear();
		for (int x = -8; x <= 10; x++) for (int y = -3; y <= 7; y++) for (int z = -5; z <= 8; z++) lv.setBlock(o.offset(x, y, z), st(Blocks.AIR), 2 | 16);
		for (int x = 0; x <= 2; x++) for (int z = 0; z <= 4; z++) {
			set(o.offset(x, -2, z), st(Blocks.BARREL));
			set(o.offset(x, -1, z), st(Blocks.HOPPER));
		}
		for (int s = 0; s < 2; s++) {
			Direction in = s == 0 ? Direction.EAST : Direction.WEST;
			for (int d = 1; d <= 3; d++) for (int y = -1; y <= 4; y++) for (int z = -2; z <= 6; z++) set(p(s, d, y, z), st(d == 1 ? Blocks.OBSIDIAN : Blocks.SMOOTH_STONE));
			for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if ((y + z) % 2 == s) {
				set(p(s, 1, y, z), st(Blocks.COBBLESTONE));
				set(p(s, 2, y, z), st(Blocks.COBBLESTONE));
				gens.add(p(s, 2, y, z));
				set(p(s, 3, y, z), st(Blocks.PISTON).setValue(BlockStateProperties.FACING, in));
			}
			for (int z = 0; z < 5; z++) { // drive: dust line -> repeaters -> the solid blocks between the pistons
				set(p(s, 4, 0, z), st(Blocks.SMOOTH_STONE));
				set(p(s, 5, 0, z), st(Blocks.SMOOTH_STONE));
				if ((1 + z) % 2 != s) set(p(s, 4, 1, z), st(Blocks.REPEATER).setValue(BlockStateProperties.HORIZONTAL_FACING, in.getOpposite()));
				set(p(s, 5, 1, z), st(Blocks.REDSTONE_WIRE));
			}
			set(p(s, 5, 0, 5), st(Blocks.SMOOTH_STONE));
			for (int[] w : s == 0 ? LW : RW) set(p(s, 2, w[0], w[1]), st(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:waxed_copper_grate"))).setValue(BlockStateProperties.WATERLOGGED, true));
			for (int[] w : s == 0 ? LL : RL) { set(p(s, 2, w[0], w[1]), st(Blocks.LAVA)); lavas.add(p(s, 2, w[0], w[1])); }
		}
		for (int x = 0; x <= 2; x++) for (int y = 0; y < 3; y++) set(o.offset(x, y, 5), st(Blocks.OBSIDIAN));
	}

	void clock(boolean on) {
		for (int s = 0; s < 2; s++) set(p(s, 5, 1, 5), st(on ? Blocks.REDSTONE_BLOCK : Blocks.AIR));
	}

	boolean cob(int x, int y, int z) { return lv.getBlockState(o.offset(x, y, z)).is(Blocks.COBBLESTONE); }

	/** swing: ticks per 3x3 swing, 0 = clear everything at once every tick (raw supply). */
	String run(int period, int on, int swing, boolean stagger, boolean drops, int ticks) {
		build();
		long g0 = lv.getGameTime();
		int mined = 0, swings = 0, warm = 600;
		int[] per = new int[15], hist = new int[10];
		for (int t = 0; t < warm + ticks; t++) {
			int ph = t % period;
			if (ph == 0) clock(true);
			if (ph == on) clock(false);
			if (stagger) for (int i = 0; i < lavas.size(); i++)
				if (t >= (i % 2) * 15 && !lv.getFluidTicks().hasScheduledTick(lavas.get(i), Fluids.LAVA) && lv.getBlockState(lavas.get(i)).is(Blocks.LAVA)) lv.scheduleTick(lavas.get(i), Fluids.LAVA, 30);
			lv.tick(() -> true);
			if (t < 200) continue; // fill up first
			if (swing == 0 || t % swing == 0) for (int z = 0; z < 5; z++) {
				if (swing != 0 && !cob(1, 1, z)) continue;
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(x, y, z)) {
					if (drops) lv.destroyBlock(o.offset(x, y, z), true); else set(o.offset(x, y, z), st(Blocks.AIR));
					n++;
					if (t >= warm) per[y * 5 + z]++;
				}
				if (t >= warm) { mined += n; if (n > 0) swings++; hist[n]++; }
				if (swing != 0) break;
			}
		}
		int bad = 0, leak = 0;
		for (BlockPos g : gens) if (lv.getBlockState(g).is(Blocks.OBSIDIAN) || lv.getBlockState(g).is(Blocks.STONE)) bad++;
		for (BlockPos l : lavas) if (!lv.getBlockState(l).is(Blocks.LAVA)) bad++;
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -3; z < 5; z++) if (!lv.getFluidState(o.offset(x, y, z)).isEmpty()) leak++;
		return String.format(Locale.ROOT, "period %d on %d swing %d stagger %b: %d in %d gt = %.3f/gt = %d/h | swings by size %s | per row %s | bad %d leak %d gt-advanced %d",
				period, on, swing, stagger, mined, ticks, mined / (double) ticks, mined * 72000L / ticks, Arrays.toString(hist), Arrays.toString(per), bad, leak, lv.getGameTime() - g0);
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
			for (boolean st : new boolean[] {false, true}) for (int per : new int[] {6, 8, 10, 12, 16}) for (int sw : new int[] {0, 7})
				log(srv.computeOnServer(s -> { try { return run(per, per / 2, sw, st, false, 3000); } catch (Throwable e) { e.printStackTrace(System.out); return "ERR " + e; } }));
			context.waitTicks(20);
			srv.runCommand("tp @a " + (o.getX() + 1.5) + " " + (o.getY() + 1) + " " + (o.getZ() - 5) + " 0 10");
			context.waitTicks(20);
			context.takeScreenshot("cobble-front");
			log("DONE");
		}
	}
}
