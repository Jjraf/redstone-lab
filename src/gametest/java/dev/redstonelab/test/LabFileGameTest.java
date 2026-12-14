package dev.redstonelab.test;

import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.selection.Box;

import dev.redstonelab.Clipboard;
import dev.redstonelab.Editor;
import dev.redstonelab.LabKeys;
import dev.redstonelab.LabSchematicBrowser;
import dev.redstonelab.SchematicFiles;

/**
 * Milestone 2: files. Checks our own round trips, then checks against the real Litematica mod both ways,
 * then drives the /lab export and /lab import chat commands in a world.
 */
@SuppressWarnings("UnstableApiUsage")
public class LabFileGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	/** A small build with facings and halves, so lost block state properties would show. 3 x 2 x 2. */
	private static Clipboard sample() {
		List<Clipboard.Entry> e = new ArrayList<>();
		for (int x = 0; x < 3; x++) e.add(new Clipboard.Entry(new BlockPos(x, 0, 0), Blocks.STONE.defaultBlockState()));
		e.add(new Clipboard.Entry(new BlockPos(0, 1, 0), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST)));
		e.add(new Clipboard.Entry(new BlockPos(1, 1, 0), Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.DELAY, 3).setValue(RepeaterBlock.FACING, Direction.WEST)));
		e.add(new Clipboard.Entry(new BlockPos(2, 1, 0), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP).setValue(StairBlock.FACING, Direction.NORTH)));
		e.add(new Clipboard.Entry(new BlockPos(0, 0, 1), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST)));
		e.add(new Clipboard.Entry(new BlockPos(2, 1, 1), Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.UP)));
		return Clipboard.of(e, 3, 2, 2);
	}

	private static Map<BlockPos, BlockState> asMap(Clipboard c) {
		Map<BlockPos, BlockState> m = new HashMap<>();
		for (Clipboard.Entry e : c.entries()) m.put(e.offset(), e.state());
		return m;
	}

	private static boolean same(Clipboard a, Clipboard b) {
		boolean ok = a.sizeX() == b.sizeX() && a.sizeY() == b.sizeY() && a.sizeZ() == b.sizeZ() && asMap(a).equals(asMap(b));
		if (!ok) log("  expected " + a.sizeX() + "x" + a.sizeY() + "x" + a.sizeZ() + " " + asMap(a) + "\n  got " + b.sizeX() + "x" + b.sizeY() + "x" + b.sizeZ() + " " + asMap(b));
		return ok;
	}

	private static LabSchematicBrowser browser(net.minecraft.client.Minecraft mc) {
		if (mc.gui.screen() instanceof LabSchematicBrowser b) return b;
		throw new AssertionError("the schematic browser isn't open");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try {
			run(context);
		} catch (RuntimeException | Error e) {
			throw e;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private void run(ClientGameTestContext context) throws Exception {
		Clipboard sample = sample();

		// 1. Our own round trips.
		context.runOnClient(mc -> {
			SchematicFiles.save(sample, "rl_round");
			check(same(sample, SchematicFiles.load("rl_round.litematic")), ".litematic saves and loads back identically");
		});

		// 2. Litematica opens our file.
		context.runOnClient(mc -> {
			Path dir = SchematicFiles.folder();
			SchematicFiles.save(sample, "rl_ours");
			LitematicaSchematic theirs = LitematicaSchematic.createFromFile(dir, "rl_ours.litematic");
			check(theirs != null, "Litematica opens our .litematic file");
			LitematicaBlockStateContainer c = theirs.getSubRegionContainer("rl_ours");
			check(c != null, "Litematica finds our region");
			boolean all = true;
			Map<BlockPos, BlockState> want = asMap(sample);
			for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
				BlockState expected = want.getOrDefault(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
				BlockState got = c.get(x, y, z);
				if (got != expected) {
					all = false;
					log("  Litematica sees " + got + " at " + x + "," + y + "," + z + ", expected " + expected);
				}
			}
			check(all, "Litematica reads every block and its facing exactly");
			check(theirs.getMetadata().getTotalBlocks() == sample.blockCount(), "Litematica reads our block count");
		});

		// 3. We open Litematica's file.
		context.runOnClient(mc -> {
			Path dir = SchematicFiles.folder();
			AreaSelection area = new AreaSelection();
			area.setName("rl_theirs");
			area.addSubRegionBox(new Box(new BlockPos(0, 0, 0), new BlockPos(2, 1, 1), "main"), false);
			LitematicaSchematic schematic = LitematicaSchematic.createEmptySchematic(area, "test");
			LitematicaBlockStateContainer c = schematic.getSubRegionContainer("main");
			for (Clipboard.Entry e : sample.entries()) c.set(e.offset().getX(), e.offset().getY(), e.offset().getZ(), e.state());
			check(schematic.writeToFile(dir, "rl_theirs", true), "Litematica writes its own file");
			check(Files.exists(dir.resolve("rl_theirs.litematic")), "Litematica's file is in the shared schematics folder");
			check(same(sample, SchematicFiles.load("rl_theirs.litematic")), "Redstone Lab reads Litematica's file exactly");
		});

		// 4. The chat commands in a real world.
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ();
			sp.getServer().runCommand("fill " + x + " " + y + " " + z + " " + (x + 2) + " " + y + " " + z + " minecraft:observer[facing=up]");
			sp.getServer().runCommand("setblock " + x + " " + (y + 1) + " " + z + " minecraft:repeater[delay=4,facing=south]");
			context.waitTicks(5);

			TestUi.init();
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			context.runOnClient(mc -> {
				Editor.tool = Editor.Tool.SELECT;
				Editor.corner1 = new BlockPos(x, y, z);
				Editor.corner2 = new BlockPos(x + 2, y + 1, z);
			});
			TestUi.toolbar(context, "Export…");
			check(context.computeOnClient(mc -> mc.gui.screen() instanceof LabSchematicBrowser), "Export… opens the schematic browser in save mode");
			context.waitTicks(2);
			// Create a folder, like Litematica's "Create directory".
			check(context.computeOnClient(mc -> browser(mc).click("+ Folder")), "the browser has + Folder");
			context.waitTicks(2);
			context.getInput().typeChars("rl_farms");
			context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			context.waitTicks(3);
			Path farms = context.computeOnClient(mc -> SchematicFiles.folder().resolve("rl_farms"));
			check(Files.isDirectory(farms), "typing a name and Enter creates schematics/rl_farms");
			check(context.computeOnClient(mc -> browser(mc).doubleClick("rl_farms")), "the new folder is listed");
			context.waitTicks(3);
			check(context.computeOnClient(mc -> browser(mc).currentDir().equals(farms)), "double clicking the folder opens it");
			context.getInput().typeChars("rl_cmd");
			context.waitTicks(2);
			context.takeScreenshot("rl-14-save-browser");
			context.runOnClient(mc -> browser(mc).click("Save"));
			context.waitTicks(3);
			check(Files.exists(farms.resolve("rl_cmd.litematic")), "Save writes the file into the folder you are in");
			check(context.computeOnClient(mc -> mc.gui.screen() == null), "the browser closes after saving");

			// Saving the same name again is refused unless Shift is held, like Litematica.
			TestUi.toolbar(context, "Export…");
			context.waitTicks(2);
			check(context.computeOnClient(mc -> browser(mc).currentDir().equals(farms)), "the browser remembers the last folder");
			context.getInput().typeChars("rl_cmd");
			context.runOnClient(mc -> browser(mc).click("Save"));
			context.waitTicks(2);
			String refusal = context.computeOnClient(mc -> mc.gui.screen() instanceof LabSchematicBrowser b ? b.message() : "closed");
			log("saving over an existing file: " + refusal);
			check(refusal.contains("hold Shift to overwrite"), "an existing file is not overwritten without Shift");
			context.setScreen(() -> null);
			context.waitTicks(2);

			TestUi.toolbar(context, "Import…");
			check(context.computeOnClient(mc -> mc.gui.screen() instanceof LabSchematicBrowser), "Import… opens the schematic browser");
			context.waitTicks(2);
			check(context.computeOnClient(mc -> browser(mc).currentDir().equals(farms)), "it opens in the same folder");
			check(context.computeOnClient(mc -> browser(mc).click("rl_cmd")), "the saved schematic is listed");
			context.waitTicks(2);
			context.takeScreenshot("rl-15-load-browser");
			context.runOnClient(mc -> browser(mc).click("Load"));
			context.waitTicks(3);
			check(context.computeOnClient(mc -> Editor.pasting && Editor.clipboard != null && Editor.clipboard.blockCount() == 4), "Load puts its 4 blocks into the paste preview");
			TestUi.centerCursor(context);

			context.runOnClient(mc -> {
				Editor.grabbed = true;
				Editor.pasteOrigin = new BlockPos(x, y, z + 3);
			});
			context.getInput().pressKey(LabKeys.confirm);
			context.waitTicks(5);
			BlockState placed = sp.getServer().computeOnServer(s -> s.overworld().getBlockState(new BlockPos(x, y + 1, z + 3)));
			check(placed.is(Blocks.REPEATER) && placed.getValue(RepeaterBlock.DELAY) == 4 && placed.getValue(RepeaterBlock.FACING) == Direction.SOUTH,
					"imported repeater is placed with delay 4 facing south");
			context.takeScreenshot("rl-04-imported");
		}
		log("ALL FILE CHECKS PASSED");
	}
}
