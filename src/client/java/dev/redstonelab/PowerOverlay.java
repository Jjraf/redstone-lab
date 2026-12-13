package dev.redstonelab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * Power overlay (I): around where you look, shows redstone signal strength.
 *  - redstone dust: its power level as a number
 *  - solid blocks that are powered: red tint and the strongest signal reaching them
 *  - components that are switched on (repeaters, comparators, lamps, pistons, trapdoors, doors, observers...): orange outline
 */
public final class PowerOverlay {
	private PowerOverlay() {
	}

	public static boolean enabled;
	public static final int RADIUS = 10;

	public record Label(double x, double y, double z, String text) {
	}

	private static List<Label> labels = Collections.emptyList();
	private static List<AABB> powered = Collections.emptyList();
	private static List<AABB> active = Collections.emptyList();

	public static List<Label> labels() {
		return labels;
	}

	public static void toggle() {
		enabled = !enabled;
		LabHud.toast(enabled ? "Power overlay on: numbers are signal strength" : "Power overlay off");
	}

	/** Recomputed every client tick around the cursor (free cam) or the player. */
	public static void clientTick() {
		if (!enabled) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		BlockPos center;
		if (FreeCam.isActive()) center = Editor.hitBlock != null ? Editor.hitBlock : BlockPos.containing(FreeCam.eyePos());
		else center = mc.player.blockPosition();

		List<Label> ls = new ArrayList<>();
		List<AABB> pw = new ArrayList<>();
		List<AABB> ac = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-RADIUS, -RADIUS, -RADIUS), center.offset(RADIUS, RADIUS, RADIUS))) {
			BlockState s = mc.level.getBlockState(p);
			if (s.isAir()) continue;
			if (s.getBlock() instanceof RedStoneWireBlock) {
				int power = s.getValue(RedStoneWireBlock.POWER);
				if (power > 0) ls.add(new Label(p.getX() + 0.5, p.getY() + 0.35, p.getZ() + 0.5, Integer.toString(power)));
				continue;
			}
			boolean on = (s.hasProperty(BlockStateProperties.POWERED) && s.getValue(BlockStateProperties.POWERED))
					|| (s.getBlock() instanceof net.minecraft.world.level.block.RedstoneLampBlock && s.getValue(BlockStateProperties.LIT))
					|| (s.hasProperty(BlockStateProperties.EXTENDED) && s.getValue(BlockStateProperties.EXTENDED));
			if (on) ac.add(new AABB(p).inflate(0.025));
			if (s.isRedstoneConductor(mc.level, p)) {
				int signal = mc.level.getBestNeighborSignal(p);
				if (signal > 0) {
					pw.add(new AABB(p).inflate(0.01));
					ls.add(new Label(p.getX() + 0.5, p.getY() + 1.15, p.getZ() + 0.5, Integer.toString(signal)));
				}
			}
		}
		labels = ls;
		powered = pw;
		active = ac;
	}

	private static final int POWERED_FILL = 0x50E5484D;
	private static final int ACTIVE_EDGE = 0xF0FF9A26;

	static void drawBoxes(PoseStack.Pose pose, VertexConsumer buffer) {
		for (AABB a : powered) LabRenderer.fill(pose, buffer, a, POWERED_FILL);
		for (AABB a : active) LabRenderer.outline(pose, buffer, a, ACTIVE_EDGE);
	}
}
