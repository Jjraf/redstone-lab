package dev.redstonelab.test;

import java.nio.file.*;
import java.util.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Clipboard;
import dev.redstonelab.SchematicFiles;

/** Loads the delivered file as it is, pastes it, and checks it once more from scratch. */
@SuppressWarnings("UnstableApiUsage")
public class FinalCheckTest extends RowBTest {
	@Override
	void all() throws Exception {
		Path f = SchematicFiles.folder().resolve("final.litematic");
		Files.createDirectories(f.getParent());
		try (var in = getClass().getResourceAsStream("/ref/final.litematic")) { Files.copy(in, f, StandardCopyOption.REPLACE_EXISTING); }
		Clipboard c = SchematicFiles.load(f);
		log("file " + c.sizeX() + "x" + c.sizeY() + "x" + c.sizeZ() + " blocks " + c.blockCount());
		clear(o);
		for (int pass = 0; pass < 2; pass++) for (Clipboard.Entry e : c.entries()) if (late(e.state()) == (pass == 1)) lv.setBlock(o.offset(MIN).offset(e.offset()), e.state(), 2 | 16);
		tick(100); log("pasted: " + diff(o, c));
		zero = lv.getGameTime() + 2; lever(o, true); tick(200);
		for (int sw : new int[] {6, 7, 8}) { long sum = 0; StringBuilder b = new StringBuilder(); for (int i = 0; i < 7; i++) { tick(90 + 13 * i); mine(o, sw, i % sw, 210, false); mine(o, sw, i % sw, 1260, false); sum += last * 72000L / 1260; b.append(last * 72000L / 1260).append(' '); } log("CHECK swing " + sw + " average " + sum / 7 + " from " + b); }
		// reach: only the first 3 or 4 layers can be hit
		int[] age = new int[5];
		for (int off : new int[] {40, 60, 80, 100}) { StringBuilder b = new StringBuilder(); for (int i = 0; i < 8; i++) { mine(o, 7, 0, 30 + 7 * i, false); lever(o, false); tick(off); lever(o, true); tick(60); mine(o, 0, 0, 90, false); mine(o, 0, 0, 300, false); b.append(last).append(' '); lever(o, false); tick(300); lever(o, true); tick(100); } log("off for " + off + " gt, blocks in 300 gt (500 = full speed): " + b); }
		log("fluid in wall " + leak(o) + ", items on the ground " + loose());
		lever(o, false); tick(200); log("afterwards: " + diff(o, c));
	}
}
