package dev.redstonelab;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

/**
 * Draws the lab's overlays in the world: work plane grid, cursor, selection box,
 * and the paste hologram (a see-through, colour-tinted copy of every copied block) with axis arrows.
 */
public final class LabRenderer {
	private LabRenderer() {
	}

	private static final int CURSOR = argb(0.9f, 0.31f, 0.82f, 0.77f);
	private static final int REMOVE = argb(0.9f, 0.9f, 0.3f, 0.3f);
	private static final int SELECTION_EDGE = argb(0.85f, 1f, 1f, 1f);
	private static final int SELECTION_FILL = argb(0.04f, 1f, 1f, 1f);
	private static final int GRID = argb(0.22f, 1f, 1f, 1f);
	private static final int HOLO_EDGE = argb(0.9f, 0.67f, 0.92f, 1f);
	private static final int AXIS_X = argb(1f, 0.9f, 0.28f, 0.3f);
	private static final int AXIS_Y = argb(1f, 0.25f, 0.73f, 0.31f);
	private static final int AXIS_Z = argb(1f, 0.24f, 0.48f, 0.95f);

	private static final double EDGE = 0.012;

	private static int argb(float a, float r, float g, float b) {
		return ((int) (a * 255) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
	}

	public static void render(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		boolean labVisible = FreeCam.isActive() || RunMode.isRunning();
		if (!labVisible && !PowerOverlay.enabled && InfiniteSources.all().isEmpty()) return;

		Vec3 cam = context.levelState().cameraRenderState.pos;
		PoseStack poseStack = context.poseStack();
		poseStack.pushPose();
		poseStack.translate(-cam.x, -cam.y, -cam.z);

		CameraRenderState camState = context.levelState().cameraRenderState;
		if (labVisible && Editor.pasting && Editor.clipboard != null) drawHologramModels(context, poseStack);
		drawLabels(context, poseStack, camState, mc, labVisible);

		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(), (pose, buffer) -> {
			drawSources(pose, buffer);
			if (PowerOverlay.enabled) PowerOverlay.drawBoxes(pose, buffer);
			if (!labVisible) return;
			drawZones(pose, buffer);
			drawChanged(pose, buffer);
			if (FreeCam.isActive()) {
				if (!RunMode.isRunning()) drawGrid(pose, buffer);
				drawCursor(pose, buffer);
				drawSelection(pose, buffer);
				drawPaste(pose, buffer, mc);
			}
			drawRun(pose, buffer);
			drawProbes(pose, buffer);
		});

		poseStack.popPose();
	}

	private static final int RUN_EDGE = argb(0.85f, 0.9f, 0.28f, 0.3f);
	private static final int KEEP = argb(0.9f, 0.96f, 0.75f, 0.29f);

	private static void drawRun(PoseStack.Pose pose, VertexConsumer buffer) {
		if (!RunMode.isRunning()) return;
		BlockPos a = RunMode.areaMin(), b = RunMode.areaMax();
		edges(pose, buffer, new AABB(a.getX(), a.getY(), a.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1), RUN_EDGE);
		for (BlockPos p : RunMode.kept()) edges(pose, buffer, new AABB(p).inflate(0.01), KEEP);
	}

	private static final int PROBE = argb(0.95f, 1f, 0.6f, 0.15f);

	private static void drawProbes(PoseStack.Pose pose, VertexConsumer buffer) {
		for (Probes.Probe p : Probes.all()) {
			edges(pose, buffer, new AABB(p.pos).inflate(0.02), PROBE);
			double cx = p.pos.getX() + 0.5, cz = p.pos.getZ() + 0.5, top = p.pos.getY() + 1.02;
			box(pose, buffer, new AABB(cx - 0.12, top, cz - 0.12, cx + 0.12, top + 0.4, cz + 0.12), PROBE);
		}
	}

	private static void drawGrid(PoseStack.Pose pose, VertexConsumer buffer) {
		if (Editor.planeY == Integer.MIN_VALUE) return;
		BlockPos center = Editor.placeCell != null ? Editor.placeCell : BlockPos.containing(FreeCam.eyePos());
		int r = 10;
		double y = Editor.planeY + 0.001;
		double t = 0.015;
		for (int i = -r; i <= r + 1; i++) {
			double x = center.getX() + i;
			box(pose, buffer, new AABB(x - t, y, center.getZ() - r, x + t, y + t, center.getZ() + r + 1), GRID);
			double z = center.getZ() + i;
			box(pose, buffer, new AABB(center.getX() - r, y, z - t, center.getX() + r + 1, y + t, z + t), GRID);
		}
	}

	private static void drawCursor(PoseStack.Pose pose, VertexConsumer buffer) {
		if (Editor.pasting) return;
		if (Editor.tool == Editor.Tool.PLACE) {
			if (Editor.placeCell != null && Editor.heldBlock() != null) edges(pose, buffer, new AABB(Editor.placeCell), CURSOR);
			if (Editor.hitBlock != null) edges(pose, buffer, new AABB(Editor.hitBlock).inflate(0.004), REMOVE);
		} else {
			BlockPos p = Editor.hitBlock != null ? Editor.hitBlock : Editor.placeCell;
			if (p != null) edges(pose, buffer, new AABB(p).inflate(0.004), CURSOR);
		}
	}

	private static void drawSelection(PoseStack.Pose pose, VertexConsumer buffer) {
		if (!Editor.hasSelection()) return;
		BlockPos min = Editor.selMin(), max = Editor.selMax();
		AABB area = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1).inflate(0.01);
		box(pose, buffer, area, SELECTION_FILL);
		edges(pose, buffer, area, SELECTION_EDGE);
	}

	private static void drawPaste(PoseStack.Pose pose, VertexConsumer buffer, Minecraft mc) {
		if (!Editor.pasting || Editor.clipboard == null) return;
		Clipboard clip = Editor.clipboard;
		BlockPos o = Editor.pasteOrigin;
		// Big pastes skip the real block models (too heavy), so they get tinted see-through cubes instead.
		if (clip.blockCount() > MAX_MODEL_BLOCKS) {
			for (Clipboard.Entry e : clip.entries()) {
				BlockPos p = o.offset(e.offset());
				int tinted = mix(e.state().getMapColor(mc.level, p).col, 0x6ECDFF, 0.35f);
				box(pose, buffer, new AABB(p).deflate(0.02), (0x60 << 24) | tinted);
			}
		}
		AABB bounds = new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + clip.sizeX(), o.getY() + clip.sizeY(), o.getZ() + clip.sizeZ()).inflate(0.01);
		edges(pose, buffer, bounds, HOLO_EDGE);

		// Small axis arrows floating just above the paste's corner, so blocks never hide them.
		double x = o.getX(), y = o.getY() + clip.sizeY() + 0.25, z = o.getZ(), len = 0.8, w = 0.02;
		box(pose, buffer, new AABB(x, y - w, z - w, x + len, y + w, z + w), AXIS_X);
		box(pose, buffer, new AABB(x - w, y, z - w, x + w, y + len, z + w), AXIS_Y);
		box(pose, buffer, new AABB(x - w, y - w, z, x + w, y + w, z + len), AXIS_Z);
	}

	private static final int MAX_MODEL_BLOCKS = 4096;
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int[] WHITE_TINTS = {-1, -1, -1, -1, -1, -1, -1, -1};

	/** The paste preview as real block models at their real size, inside one thin blue box. */
	private static void drawHologramModels(LevelRenderContext context, PoseStack poseStack) {
		Clipboard clip = Editor.clipboard;
		if (clip.blockCount() > MAX_MODEL_BLOCKS) return;
		Minecraft mc = Minecraft.getInstance();
		RandomSource random = RandomSource.create(42L);
		List<BlockStateModelPart> parts = new ArrayList<>();
		BlockPos o = Editor.pasteOrigin;
		for (Clipboard.Entry e : clip.entries()) {
			BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(e.state());
			if (model == null) continue;
			parts.clear();
			random.setSeed(42L);
			model.collectParts(random, parts);
			if (parts.isEmpty()) continue;
			BlockPos p = o.offset(e.offset());
			poseStack.pushPose();
			poseStack.translate(p.getX(), p.getY(), p.getZ());
			context.submitNodeCollector().submitBlockModel(poseStack, Sheets.translucentBlockItemSheet(), new ArrayList<>(parts), WHITE_TINTS, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}
	}

	private static final int ZONE = argb(0.9f, 0.93f, 0.58f, 0.69f);
	private static final int SOURCE = argb(0.95f, 0.35f, 0.85f, 0.45f);
	private static final int CHANGED = argb(1f, 1f, 0.84f, 0.1f);

	private static void drawZones(PoseStack.Pose pose, VertexConsumer buffer) {
		if (!FreeCam.isActive()) return;
		for (BiomeZones.Zone z : BiomeZones.all()) {
			edges(pose, buffer, new AABB(z.min().getX(), z.min().getY(), z.min().getZ(), z.max().getX() + 1, z.max().getY() + 1, z.max().getZ() + 1).inflate(0.02), ZONE);
		}
	}

	private static void drawSources(PoseStack.Pose pose, VertexConsumer buffer) {
		for (BlockPos p : InfiniteSources.all().keySet()) edges(pose, buffer, new AABB(p).inflate(0.03), SOURCE);
	}

	private static void drawChanged(PoseStack.Pose pose, VertexConsumer buffer) {
		for (BlockPos p : TickDebug.changed()) edges(pose, buffer, new AABB(p).inflate(0.015), CHANGED);
	}

	/** Floating labels: biome zone names, infinite source items, and the power overlay's signal numbers. */
	private static void drawLabels(LevelRenderContext context, PoseStack poseStack, CameraRenderState cam, Minecraft mc, boolean labVisible) {
		if (labVisible && FreeCam.isActive()) {
			for (BiomeZones.Zone z : BiomeZones.all()) {
				label(context, poseStack, cam, (z.min().getX() + z.max().getX() + 1) / 2.0, z.max().getY() + 1.4, (z.min().getZ() + z.max().getZ() + 1) / 2.0,
						"Biome: " + z.biome().replace("minecraft:", ""));
			}
		}
		for (var e : InfiniteSources.all().entrySet()) {
			BlockPos p = e.getKey();
			label(context, poseStack, cam, p.getX() + 0.5, p.getY() + 1.3, p.getZ() + 0.5, "∞ " + Materials.name(e.getValue()));
		}
		if (PowerOverlay.enabled) {
			for (PowerOverlay.Label l : PowerOverlay.labels()) label(context, poseStack, cam, l.x(), l.y(), l.z(), l.text());
		}
	}

	private static void label(LevelRenderContext context, PoseStack poseStack, CameraRenderState cam, double x, double y, double z, String text) {
		poseStack.pushPose();
		poseStack.translate(x, y, z);
		context.submitNodeCollector().submitNameTag(poseStack, Vec3.ZERO, 0, Component.literal(text), true, FULL_BRIGHT, cam);
		poseStack.popPose();
	}

	private static int mix(int rgb, int other, float t) {
		int r = (int) (((rgb >> 16) & 255) * (1 - t) + ((other >> 16) & 255) * t);
		int g = (int) (((rgb >> 8) & 255) * (1 - t) + ((other >> 8) & 255) * t);
		int b = (int) ((rgb & 255) * (1 - t) + (other & 255) * t);
		return (r << 16) | (g << 8) | b;
	}

	static void fill(PoseStack.Pose pose, VertexConsumer buffer, AABB a, int color) {
		box(pose, buffer, a, color);
	}

	static void outline(PoseStack.Pose pose, VertexConsumer buffer, AABB a, int color) {
		edges(pose, buffer, a, color);
	}

	/** The twelve edges of a box, each drawn as a thin bar. */
	private static void edges(PoseStack.Pose pose, VertexConsumer buffer, AABB a, int color) {
		double e = EDGE;
		double[] xs = {a.minX, a.maxX}, ys = {a.minY, a.maxY}, zs = {a.minZ, a.maxZ};
		for (double y : ys) for (double z : zs) box(pose, buffer, new AABB(a.minX, y - e, z - e, a.maxX, y + e, z + e), color);
		for (double x : xs) for (double z : zs) box(pose, buffer, new AABB(x - e, a.minY, z - e, x + e, a.maxY, z + e), color);
		for (double x : xs) for (double y : ys) box(pose, buffer, new AABB(x - e, y - e, a.minZ, x + e, y + e, a.maxZ), color);
	}

	private static void v(PoseStack.Pose pose, VertexConsumer buffer, double x, double y, double z, int color) {
		buffer.addVertex(pose, (float) x, (float) y, (float) z).setColor(color);
	}

	/** A filled box as six quads. */
	private static void box(PoseStack.Pose pose, VertexConsumer b, AABB a, int c) {
		double x0 = a.minX, y0 = a.minY, z0 = a.minZ, x1 = a.maxX, y1 = a.maxY, z1 = a.maxZ;
		v(pose, b, x0, y0, z0, c); v(pose, b, x1, y0, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x0, y1, z0, c);
		v(pose, b, x1, y0, z1, c); v(pose, b, x0, y0, z1, c); v(pose, b, x0, y1, z1, c); v(pose, b, x1, y1, z1, c);
		v(pose, b, x0, y0, z1, c); v(pose, b, x0, y0, z0, c); v(pose, b, x0, y1, z0, c); v(pose, b, x0, y1, z1, c);
		v(pose, b, x1, y0, z0, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y1, z1, c); v(pose, b, x1, y1, z0, c);
		v(pose, b, x0, y1, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x1, y1, z1, c); v(pose, b, x0, y1, z1, c);
		v(pose, b, x0, y0, z1, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y0, z0, c); v(pose, b, x0, y0, z0, c);
	}
}
