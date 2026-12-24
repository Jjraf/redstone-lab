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

/** Three planes (left, right, top) of checkerboard generators around the 3x3x5 wall, ideal test-driven power. Layouts come from the C model. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleCompactTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	/** ph: L mid, R mid, L outer, R outer, T even z, T odd z. rows: left y3..0, right y3..0, top x-1..3, each z -1..5; G generator, W water, A/B/C lava. */
	record Layout(String name, int H, boolean timing, int[] ph, String[] rows) {}
	BlockPos o;
	ServerLevel lv;

	static Layout parse(String s) {
		String[] a = s.trim().split("\\s+");
		int[] ph = new int[7];
		for (int i = 0; i < 7; i++) ph[i] = Integer.parseInt(a[3 + i]);
		return new Layout(a[0], Integer.parseInt(a[1]), a[2].equals("1"), ph, Arrays.copyOfRange(a, 10, 27));
	}
	void put(int x, int y, int z, BlockState b, int f) { lv.setBlock(o.offset(x, y, z), b, f); }
	void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState(), 3); }
	static BlockState face(Block b, Direction d) { return b.defaultBlockState().setValue(BlockStateProperties.FACING, d); }
	record Gen(int g, BlockPos cell, BlockPos power) {}
	record Lava(int plane, int type, BlockPos pos) {}
	final List<Gen> gens = new ArrayList<>();
	final List<Lava> lavas = new ArrayList<>();

	void clear() {
		for (int x = -8; x <= 10; x++) for (int y = -5; y <= 9; y++) for (int z = -5; z <= 12; z++) put(x, y, z, Blocks.AIR.defaultBlockState(), 2 | 16);
		lv.getFluidTicks().clearArea(new net.minecraft.world.level.levelgen.structure.BoundingBox(o.getX() - 9, o.getY() - 6, o.getZ() - 6, o.getX() + 11, o.getY() + 10, o.getZ() + 13));
	}
	void build(Layout l) {
		clear(); gens.clear(); lavas.clear();
		for (int x = -3; x <= 5; x++) for (int y = -1; y <= 5; y++) for (int z = -2; z <= 6; z++) {
			if ((z == -2 || z == 6) && x > -2 && x < 4 && y < 4) continue;
			boolean open = x >= 0 && x <= 2 && y >= 0 && y <= 2 && z < 5;
			if (!open) put(x, y, z, x == -1 || x == 3 || y == 3 ? Blocks.OBSIDIAN : Blocks.SMOOTH_STONE);
		}
		if (!l.rows[14].equals(".......")) for (int x = -2; x <= 4; x++) for (int y = -1; y <= 3; y++) for (int z = 5; z <= 7; z++) if (lv.getBlockState(o.offset(x, y, z)).isAir()) put(x, y, z, Blocks.SMOOTH_STONE);
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) put(x, y, z, Blocks.COBBLESTONE);
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 17; i++) for (int z = -1; z <= 5; z++) {
			int plane = i < 4 ? 0 : i < 8 ? 1 : i < 13 ? 2 : 3, a = plane == 2 ? i - 9 : plane == 3 ? 16 - i : 3 - i % 4;
			char c = l.rows[i].charAt(z + 1);
			if (c == '.' || c == 'x' || c == 'S') continue;
			BlockPos cell = plane == 0 ? new BlockPos(-2, a, z) : plane == 1 ? new BlockPos(4, a, z) : plane == 2 ? new BlockPos(a, 4, z) : new BlockPos(z, a, 6);
			if (c == 'G' && pass == 0) {
				Direction in = plane == 0 ? Direction.EAST : plane == 1 ? Direction.WEST : plane == 2 ? Direction.DOWN : Direction.NORTH;
				BlockPos con = cell.relative(in), pi = cell.relative(in.getOpposite());
				put(cell.getX(), cell.getY(), cell.getZ(), Blocks.COBBLESTONE);
				put(con.getX(), con.getY(), con.getZ(), Blocks.COBBLESTONE);
				put(pi.getX(), pi.getY(), pi.getZ(), face(Blocks.PISTON, in), 3);
				int g = plane == 3 ? 6 : plane == 2 ? 4 + Math.floorMod(z, 2) : a == 1 ? plane : 2 + plane;
				gens.add(new Gen(g, cell, pi.relative(in.getOpposite())));
			} else if (c == 'W' && pass == 0) put(cell.getX(), cell.getY(), cell.getZ(), CobbleGameTest.WATER, 3);
			else if (c != 'G' && c != 'W' && pass == 1) { put(cell.getX(), cell.getY(), cell.getZ(), Blocks.LAVA); lavas.add(new Lava(plane, c - 'A', cell)); }
		}
	}
	boolean cob(int x, int y, int z) { return lv.getBlockState(o.offset(x, y, z)).is(Blocks.COBBLESTONE); }

	/** swing 0 = take every block every tick. */
	String run(Layout l, int swing, int offset, int idle, int ticks) {
		build(l);
		for (int t = 0; t < 45; t++) lv.tick(() -> true);
		int[] hist = new int[10], per = new int[45]; int mined = 0, warm = 900 + idle;
		for (int t = 0; t < warm + ticks; t++) {
			for (Gen g : gens) {
				int u = t - l.ph[g.g];
				if (u < 0) continue;
				if (u % l.H == 0) put(g.power.getX(), g.power.getY(), g.power.getZ(), Blocks.REDSTONE_BLOCK);
				else if (u % l.H == 2) put(g.power.getX(), g.power.getY(), g.power.getZ(), Blocks.AIR);
			}
			lv.tick(() -> true);
			// stands in for a timing piston behind the lava: a neighbour update after this tick's fluid ticks
			if (l.timing) for (Lava v : lavas) {
				int u = t - l.ph[v.plane == 3 ? 6 : v.plane == 2 ? 4 : v.plane] - l.H * v.type;
				if (u >= 0 && u % l.H == 0) lv.neighborChanged(o.offset(v.pos), Blocks.STONE, null);
			}
			if (t < 70 || t >= 600 && t < 600 + idle) continue;
			if (swing != 0 && (t + offset) % swing != 0) continue;
			for (int z = 0; z < 5; z++) {
				if (swing != 0 && !cob(1, 1, z)) continue;
				int n = 0;
				for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(x, y, z)) { put(x, y, z, Blocks.AIR); n++; if (t >= warm) per[(z * 3 + y) * 3 + x]++; }
				if (t >= warm) { mined += n; hist[n]++; }
				if (swing != 0) break;
			}
		}
		int bad = 0, leak = 0, swings = 0;
		for (Lava v : lavas) if (!lv.getFluidState(o.offset(v.pos)).isSource()) bad++;
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = -3; z < 5; z++) if (!lv.getFluidState(o.offset(x, y, z)).isEmpty()) leak++;
		for (int i = 1; i < 10; i++) swings += hist[i];
		return String.format(Locale.ROOT, "%s H%d swing%d+%d idle%d: %d/h full9 %d%% %s lavaLost %d leak %d%s", l.name, l.H, swing, offset, idle, mined * 72000L / ticks, swings == 0 ? 0 : 100 * hist[9] / swings, Arrays.toString(hist), bad, leak, swing == 0 ? " cells " + Arrays.toString(per) : "");
	}

	@SuppressWarnings("unchecked")
	String slots(int plane) {
		Map<BlockPos, Long> due = new HashMap<>();
		for (int cx = (o.getX() - 9) >> 4; cx <= (o.getX() + 11) >> 4; cx++) for (int cz = (o.getZ() - 6) >> 4; cz <= (o.getZ() + 13) >> 4; cz++)
			((net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.material.Fluid>) lv.getChunk(cx, cz).getFluidTicks()).getAll().forEach(t -> due.put(t.pos(), t.triggerTick()));
		StringBuilder b = new StringBuilder();
		for (Lava v : lavas) if (v.plane == plane) { Long d = due.get(o.offset(v.pos)); b.append((char) ('A' + v.type)).append(v.pos.toShortString().replace(" ", "")).append("=").append(d == null ? "-" : "" + (d - lv.getGameTime())).append(" "); }
		return b.toString();
	}
	void trace(Layout l) {
		build(l);
		for (int t = 0; t < 45; t++) lv.tick(() -> true);
		for (int t = 0; t < 165; t++) {
			for (Gen g : gens) {
				int u = t - l.ph[g.g];
				if (u < 0) continue;
				if (u % l.H == 0) put(g.power.getX(), g.power.getY(), g.power.getZ(), Blocks.REDSTONE_BLOCK);
				else if (u % l.H == 2) put(g.power.getX(), g.power.getY(), g.power.getZ(), Blocks.AIR);
			}
			lv.tick(() -> true);
			for (Lava v : lavas) { int u = t - l.ph[v.plane == 3 ? 6 : v.plane == 2 ? 4 : v.plane] - l.H * v.type; if (u >= 0 && u % l.H == 0) lv.neighborChanged(o.offset(v.pos), Blocks.STONE, null); }
			if (t >= 70) for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) if (cob(x, y, z)) put(x, y, z, Blocks.AIR);
			if (t % 10 == 1 && t < 70) log("t" + t + " top " + slots(2));
			if (t >= 70) { StringBuilder b = new StringBuilder(); for (Gen g : gens) if (g.g == 4 || g.g == 5) { BlockState s = lv.getBlockState(o.offset(g.cell)); b.append(s.is(Blocks.COBBLESTONE) ? "c" : s.isAir() ? "." : s.is(Blocks.MOVING_PISTON) ? "m" : s.is(Blocks.PISTON_HEAD) ? "h" : s.is(Blocks.LAVA) ? "L" : "?"); }
				log("t" + t + " cells " + b + (t % 10 == 1 || t % 10 == 0 ? " " + slots(2) : "")); }
		}
	}

	void all() throws Exception {
		try (var in = CobbleCompactTest.class.getResourceAsStream("/compact_layouts.txt")) {
			for (String s : new String(in.readAllBytes()).split("\n")) {
				if (s.isBlank()) continue;
				Layout l = parse(s);
				if (l.name.equals("P4")) trace(l); else continue;
				log(run(l, 0, 0, 0, 900));
				for (int[] c : new int[][] {{0, 77}, {2, 300}, {4, 77}, {6, 300}}) log(run(l, 7, c[0], c[1], 2100));
			}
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
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			srv.runOnServer(s -> { lv = s.overworld(); o = feet.offset(-1, 9, 6); try { all(); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			log("DONE");
		}
	}
}
