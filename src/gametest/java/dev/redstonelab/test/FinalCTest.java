package dev.redstonelab.test;

import java.nio.file.*;
import java.util.*;

import net.minecraft.core.BlockPos;

import net.minecraft.world.entity.item.ItemEntity;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** The delivered file, pasted as it is: long run, drops, audit of every wait. */
@SuppressWarnings("UnstableApiUsage")
public class FinalCTest extends RowCTest {
	@Override
	void all() throws Exception {
		build(); tick(200);
		Clipboard clip = Clipboard.copy(lv, o.offset(MIN), o.offset(MAX));
		StringBuilder miss = new StringBuilder();
		for (var e : plan.entrySet()) if (!lv.getBlockState(o.offset(e.getKey())).is(e.getValue().getBlock())) miss.append(e.getKey().toShortString()).append(e.getValue().getBlock().getName().getString()).append("; ");
		Clipboard c = SchematicFiles.load(SchematicFiles.save(clip, "Cobble Two-Sided Synced"));
		log("size " + c.sizeX() + "x" + c.sizeY() + "x" + c.sizeZ() + " blocks " + c.blockCount() + " wrong: " + miss);
		clear(o); tick(40); clear(o);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(100); log("pasted: " + diff(o, c));
		zero = lv.getGameTime() + 2; lever(o, true); tick(200);
		mine(o, 0, 0, 200, false); fire(o, 0); log("lava " + phases(o)); check(o, "CLEAN"); log("lava " + phases(o));
		stuck(4000, 7, "run 7"); stuck(2000, 6, "run 6"); stuck(1000, 0, "run all"); stuck(600, 99999, "idle");
		StringBuilder off = new StringBuilder();
		for (int i = 0; i < 12; i++) { stuck(100 + i, i % 2 == 0 ? 7 : 99999, "before off"); lever(o, false); tick(60); int n = 0; StringBuilder w = new StringBuilder(); for (int k = 0; k < P.length; k++) for (int z = 0; z < 5; z++) if (ch(o.offset(P[k][0], P[k][1], z)) != 'R') { n++; w.append(PN[k]).append("z").append(z).append(lv.hasNeighborSignal(o.offset(P[k][0], P[k][1], z)) ? "+ " : "- "); }
			off.append(i).append(":").append(n).append(" "); if (n > 0 && i < 12) { log("OFF " + i + " extended " + w); picture(o, 0); } lever(o, true); tick(100); }
		log("OFF counts " + off);
		for (int g : new int[] {2, 10, 20, 40, 60, 100}) { StringBuilder b = new StringBuilder(); for (int i = 0; i < 6; i++) { mine(o, 7, 0, 30 + 7 * i, false); lever(o, false); tick(g); lever(o, true); tick(60); mine(o, 0, 0, 90, false); mine(o, 0, 0, 300, false); b.append(last).append(' '); } log("off for " + g + " gt, blocks in 300 gt (500 = full speed): " + b); }
		lever(o, false); tick(120); lever(o, true); tick(100);
		mine(o, 7, 0, 300, false); for (int i = 0; i < 2; i++) log("LONG " + mine(o, 7, 0, 8400, false));
		items().forEach(ItemEntity::discard); boxes(o, true); mine(o, 7, 0, 3000, true); boxes(o, true);
		for (int i = 0; i < 2; i++) { banked = 0; long l0 = loose(); String m = mine(o, 7, 0, 6000, true); banked += boxes(o, true); log("DROPS " + m + " | containers " + banked + " = " + 100 * banked / Math.max(1, last) + "% loose " + l0 + " -> " + loose()); }
		Map<String, Integer> where = new TreeMap<>(); for (var e : items()) { BlockPos w = e.blockPosition().subtract(o); where.merge("y" + w.getY() + " x" + w.getX(), e.getItem().getCount(), Integer::sum); } log("loose at " + where);
		items().forEach(ItemEntity::discard); tick(300); lever(o, false); tick(200); log("afterwards: " + diff(o, c));
	}
	int lines = 0;
	void stuck(int ticks, int swing, String name) {
		int[][] age = new int[P.length][5]; int bad = 0;
		for (int t = 0; t < ticks; t++) { lv.tick(() -> true);
			for (int k = 0; k < P.length; k++) for (int z = 0; z < 5; z++) { BlockPos b = o.offset(P[k][0], P[k][1], z); if (ch(b) == 'E') { if (++age[k][z] == 9) { bad++; if (lines++ < 14) { log("STUCK " + name + " t" + t + " phase " + Math.floorMod(lv.getGameTime() - zero, 30) + " " + PN[k] + " z" + z + " signal " + lv.hasNeighborSignal(b)); picture(o, z); } } } else age[k][z] = 0; }
			if (swing == 0) wipe(o); else if (t % swing == 0) for (int z = 0; z < 5; z++) if (cob(o, 1, 1, z)) { for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) if (cob(o, x, y, z)) take(o, x, y, z, false); break; } }
		if (!name.startsWith("before") || bad > 0) log("STUCK COUNT " + name + ": " + bad);
	}
}
