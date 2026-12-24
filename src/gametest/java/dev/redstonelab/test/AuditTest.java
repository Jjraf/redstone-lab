package dev.redstonelab.test;

import java.nio.file.*;
import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** Tick-by-tick audit: when every piston fires, when stone lands, waits, moves on, and when each generator reforms. */
@SuppressWarnings("UnstableApiUsage")
public class AuditTest extends RowBTest {
	// name, piston x, y, front dx, dy
	static final int[][] P = {{-5,5,0,-1},{-2,5,0,-1},{0,5,0,-1},{2,5,0,-1},{4,5,0,-1},{7,5,0,-1},{-5,-2,0,1},{-3,-2,0,1},{5,-2,0,1},{7,-2,0,1},{-3,2,1,0},{5,2,-1,0},{-4,1,1,0},{6,1,-1,0},{-6,0,1,0},{8,0,-1,0}};
	static final String[] PN = {"top-5","top-2","top0","top2","top4","top7","low-5","low-3","low5","low7","rowY2L","rowY2R","rowY1L","rowY1R","rowY0L","rowY0R"};
	char ch(BlockPos b) { BlockState s = lv.getBlockState(b); return s.is(C) ? 'c' : s.isAir() ? '.' : s.is(Blocks.PISTON_HEAD) ? 'h' : s.is(Blocks.MOVING_PISTON) ? 'm' : s.is(Blocks.PISTON) ? (s.getValue(BlockStateProperties.EXTENDED) ? 'E' : 'R') : '?'; }

	void audit(BlockPos at, int swing, int zz) {
		int n = P.length; Map<Integer, StringBuilder> fire = new TreeMap<>(); boolean[][] was = new boolean[n][5];
		int len = 90; StringBuilder[] st = new StringBuilder[n], fr = new StringBuilder[n]; for (int i = 0; i < n; i++) { st[i] = new StringBuilder(); fr[i] = new StringBuilder(); }
		int[][] feeds = {{-2,2},{4,2},{-3,1},{5,1},{-5,0},{7,0},{1,2},{1,1},{1,0},{0,1},{2,1}}; StringBuilder[] fd = new StringBuilder[feeds.length]; for (int i = 0; i < fd.length; i++) fd[i] = new StringBuilder();
		while (Math.floorMod(lv.getGameTime() - zero, 30) != 0) tick(1);
		for (int t = 0; t < len; t++) {
			for (int i = 0; i < n; i++) { st[i].append(ch(at.offset(P[i][0], P[i][1], zz))); fr[i].append(ch(at.offset(P[i][0] + P[i][2], P[i][1] + P[i][3], zz)));
				for (int z = 0; z < 5; z++) { BlockState s = lv.getBlockState(at.offset(P[i][0], P[i][1], z)); boolean e = s.is(Blocks.PISTON) && s.getValue(BlockStateProperties.EXTENDED); if (e && !was[i][z] && t > 0) fire.computeIfAbsent(i * 5 + z, k -> new StringBuilder()).append(t).append(' '); was[i][z] = e; } }
			for (int i = 0; i < fd.length; i++) fd[i].append(ch(at.offset(feeds[i][0], feeds[i][1], zz)));
			lv.tick(() -> true);
			if (swing == 0) wipe(at); else if (t % swing == 0) for (int z = 0; z < 5; z++) if (cob(at, 1, 1, z)) { for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(at, x, y, z)) take(at, x, y, z, false); break; }
		}
		log("AUDIT swing " + swing + " slice z" + zz + ", tick 0 = clock torch");
		for (int i = 0; i < n; i++) { StringBuilder b = new StringBuilder(); for (int z = 0; z < 5; z++) b.append(" z").append(z).append("[").append(fire.getOrDefault(i * 5 + z, new StringBuilder()).toString().trim()).append("]"); log("FIRE " + PN[i] + b); }
		for (int i = 0; i < n; i++) log(String.format("%-7s piston %s", PN[i], st[i])); 
		for (int i = 0; i < n; i++) log(String.format("%-7s front  %s", PN[i], fr[i]));
		for (int i = 0; i < fd.length; i++) log(String.format("cell %d,%d %s", feeds[i][0], feeds[i][1], fd[i]));
		log("lava " + phases(at));
	}

	@Override
	void all() throws Exception {
		Path f = SchematicFiles.folder().resolve("final.litematic");
		Files.createDirectories(f.getParent());
		try (var in = getClass().getResourceAsStream("/ref/final.litematic")) { Files.copy(in, f, StandardCopyOption.REPLACE_EXISTING); }
		Clipboard c = SchematicFiles.load(f);
		clear(o);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(100); zero = lv.getGameTime() + 2; lever(o, true); tick(200);
		mine(o, 0, 0, 300, false); audit(o, 0, 2);
		mine(o, 7, 0, 600, false); audit(o, 7, 1);
	}
}
