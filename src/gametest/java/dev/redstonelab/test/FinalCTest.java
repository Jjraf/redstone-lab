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
		Path f = SchematicFiles.folder().resolve("synced.litematic");
		Files.createDirectories(f.getParent());
		try (var in = getClass().getResourceAsStream("/ref/synced.litematic")) { Files.copy(in, f, StandardCopyOption.REPLACE_EXISTING); }
		Clipboard c = SchematicFiles.load(f); clear(o);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(100); log("size " + c.sizeX() + "x" + c.sizeY() + "x" + c.sizeZ() + " blocks " + c.blockCount() + " pasted: " + diff(o, c));
		zero = lv.getGameTime() + 2; lever(o, true); tick(200);
		mine(o, 7, 0, 300, false);
		for (int i = 0; i < 5; i++) log("LONG 7 gt part " + i + " " + mine(o, 7, 0, 4200, false));
		items().forEach(ItemEntity::discard); boxes(o, true); mine(o, 7, 0, 3000, true); boxes(o, true);
		for (int i = 0; i < 2; i++) { banked = 0; long l0 = loose(); String m = mine(o, 7, 0, 6000, true); banked += boxes(o, true); log("DROPS " + m + " | containers " + banked + " = " + 100 * banked / Math.max(1, last) + "% loose " + l0 + " -> " + loose()); }
		Map<String, Integer> where = new TreeMap<>(); for (var e : items()) { BlockPos w = e.blockPosition().subtract(o); where.merge("y" + w.getY() + " x" + w.getX(), e.getItem().getCount(), Integer::sum); } log("loose at " + where);
		items().forEach(ItemEntity::discard);
		// waits: how long a stone sits in a generator, in a feed cell, and how long a feed cell stays empty
		int[][] gen = {{-5,4},{-2,4},{0,4},{2,4},{4,4},{7,4},{-5,-1},{-3,-1},{5,-1},{7,-1}}, feed = {{-2,2},{4,2},{-3,1},{5,1},{-5,0},{7,0}};
		mine(o, 0, 0, 300, false);
		for (int[][] set : new int[][][] {gen, feed}) { StringBuilder b = new StringBuilder(); int[] full = new int[set.length], empty = new int[set.length], move = new int[set.length];
			for (int t = 0; t < 300; t++) { tick(1); wipe(o); for (int i = 0; i < set.length; i++) for (int z = 0; z < 5; z++) { char k = ch(o.offset(set[i][0], set[i][1], z)); if (k == 'c') full[i]++; else if (k == '.') empty[i]++; else move[i]++; } }
			for (int i = 0; i < set.length; i++) b.append(set[i][0]).append(',').append(set[i][1]).append(" waiting ").append(full[i] / 50.0).append(" moving ").append(move[i] / 50.0).append(" empty ").append(empty[i] / 50.0).append(" | ");
			log((set == gen ? "GEN" : "FEED") + " ticks per 30: " + b); }
		tick(300); lever(o, false); tick(200); log("afterwards: " + diff(o, c));
	}
}
