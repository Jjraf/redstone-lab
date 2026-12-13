package dev.redstonelab.test;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import dev.redstonelab.Editor;
import dev.redstonelab.FreeCam;
import dev.redstonelab.LabKeys;
import dev.redstonelab.RunMode;

/** Milestone 3: Edit freezes time, Run lets it go, stopping puts everything back. */
@SuppressWarnings("UnstableApiUsage")
public class LabRunGameTest implements FabricClientGameTest {
	private static void log(String s) {
		System.out.println("[RL-TEST] " + s);
	}

	private static void check(boolean ok, String what) {
		log((ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	private static BlockState at(TestSingleplayerContext sp, BlockPos p) {
		return sp.getServer().computeOnServer(s -> s.overworld().getBlockState(p));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		Screens.fullHd(context);
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			BlockPos feet = context.computeOnClient(mc -> mc.player.blockPosition());
			int x = feet.getX() + 4, y = feet.getY(), z = feet.getZ();
			BlockPos sandUp = new BlockPos(x, y + 4, z);
			BlockPos sandDown = new BlockPos(x, y, z);
			BlockPos piston = new BlockPos(x + 2, y, z);
			BlockPos chest = new BlockPos(x, y, z + 2);
			BlockPos marked = new BlockPos(x + 3, y, z + 2);

			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("setblock " + piston.getX() + " " + piston.getY() + " " + piston.getZ() + " minecraft:piston[facing=up]");
			sp.getServer().runCommand("setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " minecraft:chest");
			sp.getServer().runCommand("item replace block " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " container.0 with minecraft:diamond 5");
			context.waitTicks(5);

			// Edit: free cam freezes time, so floating sand stays put.
			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			check(sp.getServer().computeOnServer(s -> s.tickRateManager().isFrozen()), "free cam (Edit) freezes the world");
			sp.getServer().runCommand("setblock " + sandUp.getX() + " " + sandUp.getY() + " " + sandUp.getZ() + " minecraft:sand");
			context.waitTicks(30);
			check(at(sp, sandUp).is(Blocks.SAND), "in Edit, floating sand does not fall");

			// Run.
			context.runOnClient(mc -> {
				Editor.corner1 = new BlockPos(x - 1, y - 1, z - 1);
				Editor.corner2 = new BlockPos(x + 4, y + 5, z + 3);
			});
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> RunMode.isRunning()), "U starts Run");
			check(!sp.getServer().computeOnServer(s -> s.tickRateManager().isFrozen()), "Run unfreezes the world");
			context.waitTicks(40);
			check(at(sp, sandDown).is(Blocks.SAND) && at(sp, sandUp).isAir(), "in Run, the sand falls");

			// Change things during the run.
			sp.getServer().runCommand("setblock " + (piston.getX() + 1) + " " + piston.getY() + " " + piston.getZ() + " minecraft:redstone_block");
			sp.getServer().runCommand("summon minecraft:item " + x + " " + (y + 1) + " " + (z + 1) + " {Item:{id:\"minecraft:emerald\",count:3}}");
			sp.getServer().runCommand("item replace block " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " container.0 with minecraft:dirt 1");
			sp.getServer().runCommand("setblock " + marked.getX() + " " + marked.getY() + " " + marked.getZ() + " minecraft:gold_block");
			context.runOnClient(mc -> RunMode.markKeep(marked));
			context.waitTicks(6);
			check(at(sp, piston).getValue(PistonBaseBlock.EXTENDED), "a redstone block placed during Run pushes the piston out");

			// Pause, step, speed.
			context.getInput().pressKey(LabKeys.runPause);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> RunMode.isPaused()) && sp.getServer().computeOnServer(s -> s.tickRateManager().isFrozen()), "comma pauses");
			long t0 = sp.getServer().computeOnServer(s -> s.overworld().getGameTime());
			context.getInput().pressKey(LabKeys.runStep);
			context.waitTicks(5);
			long t1 = sp.getServer().computeOnServer(s -> s.overworld().getGameTime());
			log("game time while paused " + t0 + " -> " + t1 + " after one step");
			check(t1 - t0 >= 1 && t1 - t0 <= 2, "period steps exactly one tick");
			context.getInput().pressKey(LabKeys.runPause);
			context.getInput().pressKey(LabKeys.runFaster);
			context.waitTicks(3);
			float rate = sp.getServer().computeOnServer(s -> s.tickRateManager().tickrate());
			log("tick rate after ] is " + rate);
			check(rate == 200f && context.computeOnClient(mc -> RunMode.speedLabel()).equals("10×"), "] speeds up to 10×");
			context.takeScreenshot("rl-05-running");

			// Stop: everything goes back.
			context.getInput().pressKey(LabKeys.run);
			context.waitTicks(5);
			check(!context.computeOnClient(mc -> RunMode.isRunning()), "U stops Run");
			check(at(sp, sandUp).is(Blocks.SAND) && at(sp, sandDown).isAir(), "the sand is back up where it was");
			check(!at(sp, piston).getValue(PistonBaseBlock.EXTENDED) && at(sp, piston.east()).isAir(), "the piston is retracted and the redstone block is gone");
			int items = sp.getServer().computeOnServer(s -> {
				ServerLevel level = s.overworld();
				return level.getEntities((Entity) null, new AABB(x - 2, y - 2, z - 2, x + 6, y + 6, z + 4), e -> e instanceof ItemEntity).size();
			});
			check(items == 0, "items that appeared during Run are removed");
			ItemStack slot = sp.getServer().computeOnServer(s -> ((Container) s.overworld().getBlockEntity(chest)).getItem(0).copy());
			log("chest slot 0 after revert: " + slot);
			check(slot.is(Items.DIAMOND) && slot.getCount() == 5, "chest contents are restored (5 diamonds)");
			check(at(sp, marked).is(Blocks.GOLD_BLOCK), "a block marked keep in design keeps its new state");
			check(sp.getServer().computeOnServer(s -> s.tickRateManager().isFrozen() && s.tickRateManager().tickrate() == 20f), "back in Edit: frozen at normal speed");
			context.takeScreenshot("rl-06-reverted");

			context.getInput().pressKey(LabKeys.freeCam);
			context.waitTicks(3);
			check(!sp.getServer().computeOnServer(s -> s.tickRateManager().isFrozen()), "leaving free cam unfreezes the world");
			log("ALL RUN CHECKS PASSED");
		}
	}
}
