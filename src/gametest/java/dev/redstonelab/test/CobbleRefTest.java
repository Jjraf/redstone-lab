package dev.redstonelab.test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** Pastes the two reference stone farms, switches them on, mines them and logs every block change. */
@SuppressWarnings("UnstableApiUsage")
public class CobbleRefTest implements FabricClientGameTest {
	static void log(String s) { System.out.println("[RL-TEST] " + s); }
	ServerLevel lv;
	BlockPos o;
	int sx, sy, sz;
	String[] last;
	BlockPos[] cells; // the mined cells, nearest to the player first

	BlockPos p(int x, int y, int z) { return o.offset(x, y, z); }

	String str(BlockPos q) {
		BlockState s = lv.getBlockState(q);
		if (s.isAir()) return "air";
		if (s.is(Blocks.MOVING_PISTON)) {
			if (lv.getBlockEntity(q) instanceof PistonMovingBlockEntity m) return "MOV(" + BuiltInRegistries.BLOCK.getKey(m.getMovedState().getBlock()).getPath() + (m.isSourcePiston() ? ",src" : "") + "," + m.getMovementDirection().getName() + "," + (m.isExtending() ? "ext" : "ret") + ")";
			return "MOV(?)";
		}
		StringBuilder b = new StringBuilder(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
		for (Property<?> pr : s.getProperties()) {
			String n = pr.getName();
			if (Set.of("extended", "powered", "level", "open", "lit", "waterlogged", "triggered", "distance", "facing", "power", "note", "locked").contains(n)) b.append(",").append(n.charAt(0)).append(n.charAt(n.length() - 1)).append("=").append(s.getValue(pr));
		}
		return b.toString();
	}

	void snap() {
		last = new String[sx * sy * sz];
		for (int y = 0, i = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++, i++) last[i] = str(p(x, y, z));
	}
	String changes() {
		StringBuilder b = new StringBuilder();
		for (int y = 0, i = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++, i++) {
			String n = str(p(x, y, z));
			if (!n.equals(last[i])) { b.append(" ").append(x).append(",").append(y).append(",").append(z).append(":").append(last[i]).append(">").append(n); last[i] = n; }
		}
		return b.toString();
	}

	int mine(int mode) { // 1 = one block per tick, as a player does; 2 = all five
		int n = 0;
		for (int i = 0; i < cells.length; i++) if (lv.getBlockState(cells[i]).is(Blocks.STONE)) {
			lv.setBlock(cells[i], Blocks.AIR.defaultBlockState(), 3);
			per[i]++; n++;
			if (mode == 1) break;
		}
		return n;
	}
	int[] per = new int[5];

	void trace(String tag, int n, int mode) {
		snap();
		for (int t = 0; t < n; t++) {
			lv.tick(() -> true);
			String c = changes();
			int before = per[0] + per[1] + per[2] + per[3] + per[4];
			int m = mode > 0 ? mine(mode) : 0;
			String c2 = m > 0 ? changes() : "";
			if (!c.isEmpty() || m > 0) log("TR " + tag + " t" + t + " g" + lv.getGameTime() % 30 + c + " | mined " + m + c2);
		}
	}
	String run(int n, int mode) {
		Arrays.fill(per, 0);
		int m = 0;
		for (int t = 0; t < n; t++) { lv.tick(() -> true); m += mine(mode); }
		return "mode " + mode + " " + n + " gt: " + m + " = " + m * 72000L / n + "/h per cell " + Arrays.toString(per);
	}

	Clipboard load(String name) throws Exception {
		Path f = SchematicFiles.folder().resolve(name + ".litematic");
		try (var in = CobbleRefTest.class.getResourceAsStream("/ref/" + name + ".litematic")) { Files.write(f, in.readAllBytes()); }
		Clipboard c = SchematicFiles.load(f);
		sx = c.sizeX(); sy = c.sizeY(); sz = c.sizeZ();
		return c;
	}
	static boolean late(BlockState s) {
		return s.is(Blocks.REDSTONE_WIRE) || s.is(Blocks.REPEATER) || s.is(Blocks.LEVER) || s.is(Blocks.REDSTONE_WALL_TORCH);
	}
	void paste(Clipboard c) {
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(e.offset()), e.state(), 2 | 16);
	}
	void fill(int x, int y, int z, ItemStack s) {
		if (lv.getBlockEntity(p(x, y, z)) instanceof net.minecraft.world.Container c) c.setItem(4, s); else log("no container at " + x + "," + y + "," + z);
	}
	void noteSwitch() { BlockPos q = p(7, 3, 1); lv.setBlock(q, lv.getBlockState(q).cycle(BlockStateProperties.NOTE), 3); }
	void lever() { BlockPos q = p(13, 6, 7); lv.setBlock(q, lv.getBlockState(q).cycle(BlockStateProperties.POWERED), 3); lv.updateNeighborsAt(q.west(), Blocks.LEVER); }

	void all(BlockPos feet) throws Exception {
		o = feet.offset(-6, 10, 4);
		Clipboard c = load("tobiaskeu_70k");
		log("tobias " + sx + "x" + sy + "x" + sz + " blocks " + c.blockCount());
		paste(c);
		fill(7, 9, 2, new ItemStack(Items.LAVA_BUCKET));
		for (int[] d : new int[][] {{9, 0}, {3, 7}, {9, 7}, {3, 0}}) fill(d[0], 6, d[1], new ItemStack(Items.WATER_BUCKET));
		cells = new BlockPos[5];
		for (int i = 0; i < 5; i++) cells[i] = p(6, 3, 2 + i);
		trace("T-idle", 100, 0);
		noteSwitch();
		trace("T-start", 150, 1);
		log("T " + run(600, 1));
		log("T " + run(6000, 1));
		trace("T-steady", 62, 1);
		log("T " + run(300, 2));
		log("T " + run(6000, 2));
		trace("T-all", 31, 2);
		noteSwitch();
		trace("T-off", 100, 1);
		log("T off " + run(300, 1));
		noteSwitch();
		log("T on again " + run(300, 1));
		log("T on again " + run(3000, 1));

		o = feet.offset(-6, 40, 4);
		c = load("redberd_72k");
		log("redberd " + sx + "x" + sy + "x" + sz + " blocks " + c.blockCount());
		paste(c);
		for (int i = 0; i < 5; i++) cells[i] = p(10 - i, 4, 7);
		trace("R-idle", 100, 0);
		lever();
		trace("R-start", 150, 1);
		log("R " + run(600, 1));
		log("R " + run(6000, 1));
		trace("R-steady", 62, 1);
		log("R " + run(300, 2));
		log("R " + run(6000, 2));
		trace("R-all", 31, 2);
		lever();
		trace("R-off", 100, 1);
		log("R off " + run(300, 1));
		lever();
		log("R on again " + run(300, 1));
		log("R on again " + run(3000, 1));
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
			srv.runOnServer(s -> { lv = s.overworld(); try { all(feet); } catch (Throwable e) { log("ERR " + e); e.printStackTrace(System.out); } });
			context.waitTicks(20);
			context.takeScreenshot("ref");
			log("DONE");
		}
	}
}
