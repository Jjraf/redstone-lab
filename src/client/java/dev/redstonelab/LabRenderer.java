package dev.redstonelab;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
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

	private static final int AXIS_X = argb(1f, 0.9f, 0.28f, 0.3f);
	private static final int AXIS_Y = argb(1f, 0.25f, 0.73f, 0.31f);
	private static final int AXIS_Z = argb(1f, 0.24f, 0.48f, 0.95f);

	private static final double EDGE = 0.012;

	private static int argb(float a, float r, float g, float b) {
		return ((int) (a * 255) << 24) | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
	}

	private static java.lang.reflect.Method cameraGetter, cameraPos;
	private static boolean cameraLooked;

	/** Position of Minecraft's main camera, looked up once by type so it doesn't depend on method names. */
	private static Vec3 liveCamera(Minecraft mc) {
		try {
			if (!cameraLooked) {
				cameraLooked = true;
				for (java.lang.reflect.Method m : mc.gameRenderer.getClass().getMethods()) {
					if (m.getParameterCount() == 0 && m.getReturnType().getSimpleName().equals("Camera")) {
						cameraGetter = m;
						break;
					}
				}
				if (cameraGetter != null) {
					for (String name : new String[]{"position", "getPosition"}) {
						try {
							java.lang.reflect.Method m = cameraGetter.getReturnType().getMethod(name);
							if (m.getReturnType() == Vec3.class) {
								cameraPos = m;
								break;
							}
						} catch (NoSuchMethodException ignored) {
						}
					}
				}
			}
			if (cameraGetter == null || cameraPos == null) return null;
			return (Vec3) cameraPos.invoke(cameraGetter.invoke(mc.gameRenderer));
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	/** Tests: log this many frames' camera positions. */
	public static int debugFrames;

	public static void render(LevelRenderContext context) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		boolean labVisible = FreeCam.isActive() || RunMode.isRunning();
		if (!labVisible && !PowerOverlay.enabled && InfiniteSources.all().isEmpty()) return;

		// The live camera Minecraft draws the terrain from this frame. The render state's copy can be a frame old,
		// which made overlays slide off their blocks while moving.
		Vec3 stateCam = context.levelState().cameraRenderState.pos;
		Vec3 live = liveCamera(mc);
		Vec3 cam = live != null ? live : stateCam;
		if (debugFrames > 0) {
			debugFrames--;
			System.out.println("[RL-TEST] frame state cam " + stateCam + " live cam " + live);
		}
		PoseStack poseStack = context.poseStack();
		poseStack.pushPose();
		poseStack.translate(-cam.x, -cam.y, -cam.z);

		CameraRenderState camState = context.levelState().cameraRenderState;
		if (labVisible && Editor.pasting && Editor.clipboard != null) drawHologramModels(context, poseStack);
		drawLabels(context, poseStack, camState, mc, labVisible);

		// Two passes over the same drawing code: filled shapes, then crisp lines for every outline (like Litematica).
		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(), (pose, buffer) -> {
			linePass = false;
			drawAll(pose, buffer, mc, labVisible);
		});
		context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
			linePass = true;
			drawAll(pose, buffer, mc, labVisible);
			linePass = false;
		});

		poseStack.popPose();
	}

	/** True while the lines pass runs: outlines draw only then, fills only in the other pass. */
	private static boolean linePass;

	private static void drawAll(PoseStack.Pose pose, VertexConsumer buffer, Minecraft mc, boolean labVisible) {
			drawSources(pose, buffer);
			if (PowerOverlay.enabled) PowerOverlay.drawBoxes(pose, buffer);
			if (!labVisible) return;
			drawChanged(pose, buffer);
			if (FreeCam.isActive()) {
				if (!RunMode.isRunning()) drawGrid(pose, buffer);
				drawCursor(pose, buffer);
				drawSelection(pose, buffer);
				drawPaste(pose, buffer, mc);
			}
			drawRun(pose, buffer);
			drawProbes(pose, buffer);
	}


	private static void drawRun(PoseStack.Pose pose, VertexConsumer buffer) {
		if (!RunMode.isRunning()) return;
		BlockPos a = RunMode.areaMin(), b = RunMode.areaMax();
		edges(pose, buffer, new AABB(a.getX(), a.getY(), a.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1), LabConfig.C_RUN_AREA.get());
		for (BlockPos p : RunMode.kept()) edges(pose, buffer, new AABB(p).inflate(0.01), LabConfig.C_KEEP.get());
	}


	private static void drawProbes(PoseStack.Pose pose, VertexConsumer buffer) {
		for (Probes.Probe p : Probes.all()) {
			edges(pose, buffer, new AABB(p.pos).inflate(0.02), LabConfig.C_PROBE.get());
			double cx = p.pos.getX() + 0.5, cz = p.pos.getZ() + 0.5, top = p.pos.getY() + 1.02;
			box(pose, buffer, new AABB(cx - 0.12, top, cz - 0.12, cx + 0.12, top + 0.4, cz + 0.12), LabConfig.C_PROBE.get());
		}
	}

	private static void drawGrid(PoseStack.Pose pose, VertexConsumer buffer) {
		if (Editor.planeY == Integer.MIN_VALUE || !LabConfig.SHOW_GRID.get() || Editor.tool != Editor.Tool.PLACE) return;
		BlockPos center = Editor.placeCell != null ? Editor.placeCell : BlockPos.containing(FreeCam.eyePos());
		int r = LabConfig.GRID_RADIUS.getInt();
		double y = Editor.planeY + 0.001;
		double t = 0.015;
		for (int i = -r; i <= r + 1; i++) {
			double x = center.getX() + i;
			line(pose, buffer, x, y, center.getZ() - r, x, y, center.getZ() + r + 1, LabConfig.C_GRID.get(), 1.0f);
			double z = center.getZ() + i;
			line(pose, buffer, center.getX() - r, y, z, center.getX() + r + 1, y, z, LabConfig.C_GRID.get(), 1.0f);
		}
	}

	private static void drawCursor(PoseStack.Pose pose, VertexConsumer buffer) {
		if (Editor.pasting) return;
		if (Editor.tool == Editor.Tool.PLACE) {
			if (Editor.placeCell != null && Editor.heldBlock() != null) edges(pose, buffer, new AABB(Editor.placeCell), LabConfig.C_CURSOR.get());
			if (Editor.hitBlock != null) edges(pose, buffer, new AABB(Editor.hitBlock).inflate(0.004), LabConfig.C_REMOVE.get());
		} else if (Editor.tool == Editor.Tool.PROBE) {
			if (Editor.hitBlock != null) edges(pose, buffer, new AABB(Editor.hitBlock).inflate(0.004), LabConfig.C_PROBE.get());
		} else {
			BlockPos p = Editor.hitBlock != null ? Editor.hitBlock : Editor.placeCell;
			if (p != null) edges(pose, buffer, new AABB(p).inflate(0.004), LabConfig.C_CURSOR.get());
		}
	}

	private static void drawSelection(PoseStack.Pose pose, VertexConsumer buffer) {
		if (!Editor.hasSelection()) return;
		BlockPos min = Editor.selMin(), max = Editor.selMax();
		AABB area = new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1).inflate(0.01);
		box(pose, buffer, area, LabConfig.C_SELECTION.withAlpha(0.04f));
		edges(pose, buffer, area, LabConfig.C_SELECTION.get());
		// Corners like Litematica: corner 1 red, corner 2 blue; the one Alt + scroll moves is drawn brighter.
		AABB c1 = new AABB(Editor.corner1).inflate(0.03), c2 = new AABB(Editor.corner2).inflate(0.03);
		box(pose, buffer, c1, Editor.lastCorner == 1 ? LabConfig.C_CORNER1.withAlpha(0.25f) : LabConfig.C_CORNER1.withAlpha(0.12f));
		edges(pose, buffer, c1, LabConfig.C_CORNER1.get(), Editor.lastCorner == 1 ? 3f : 2f);
		box(pose, buffer, c2, Editor.lastCorner == 2 ? LabConfig.C_CORNER2.withAlpha(0.25f) : LabConfig.C_CORNER2.withAlpha(0.12f));
		edges(pose, buffer, c2, LabConfig.C_CORNER2.get(), Editor.lastCorner == 2 ? 3f : 2f);
	}


	/** Paste preview, like Litematica's missing-block overlay: a faint light-blue box and thin outline on every block. */
	private static void drawPaste(PoseStack.Pose pose, VertexConsumer buffer, Minecraft mc) {
		if (!Editor.pasting || Editor.clipboard == null) return;
		Clipboard clip = Editor.clipboard;
		BlockPos o = Editor.pasteOrigin;
		java.util.Set<BlockPos> filled = new java.util.HashSet<>();
		for (Clipboard.Entry e : clip.entries()) filled.add(e.offset());
		for (Clipboard.Entry e : clip.entries()) {
			BlockPos p = o.offset(e.offset());
			AABB a = new AABB(p).inflate(0.002);
			if (!linePass) faces(pose, buffer, a, LabConfig.C_HOLOGRAM.withAlpha(LabConfig.C_HOLOGRAM.alpha() * 0.3f), e.offset(), filled);
			edges(pose, buffer, a, LabConfig.C_HOLOGRAM.get(), 1.0f);
		}
		AABB bounds = new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + clip.sizeX(), o.getY() + clip.sizeY(), o.getZ() + clip.sizeZ()).inflate(0.01);
		edges(pose, buffer, bounds, LabConfig.C_HOLOGRAM.withAlpha(0.9f), 2.0f);

		// Small axis arrows floating just above the paste's corner, so blocks never hide them.
		double x = o.getX(), y = o.getY() + clip.sizeY() + 0.25, z = o.getZ(), len = 0.8;
		line(pose, buffer, x, y, z, x + len, y, z, AXIS_X, 4f);
		line(pose, buffer, x, y, z, x, y + len, z, AXIS_Y, 4f);
		line(pose, buffer, x, y, z, x, y, z + len, AXIS_Z, 4f);
	}

	/** Only the faces that don't touch another block of the paste, so the overlay reads as one shape. */
	private static void faces(PoseStack.Pose pose, VertexConsumer b, AABB a, int c, BlockPos rel, java.util.Set<BlockPos> filled) {
		double x0 = a.minX, y0 = a.minY, z0 = a.minZ, x1 = a.maxX, y1 = a.maxY, z1 = a.maxZ;
		if (!filled.contains(rel.north())) { v(pose, b, x0, y0, z0, c); v(pose, b, x1, y0, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x0, y1, z0, c); }
		if (!filled.contains(rel.south())) { v(pose, b, x1, y0, z1, c); v(pose, b, x0, y0, z1, c); v(pose, b, x0, y1, z1, c); v(pose, b, x1, y1, z1, c); }
		if (!filled.contains(rel.west())) { v(pose, b, x0, y0, z1, c); v(pose, b, x0, y0, z0, c); v(pose, b, x0, y1, z0, c); v(pose, b, x0, y1, z1, c); }
		if (!filled.contains(rel.east())) { v(pose, b, x1, y0, z0, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y1, z1, c); v(pose, b, x1, y1, z0, c); }
		if (!filled.contains(rel.above())) { v(pose, b, x0, y1, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x1, y1, z1, c); v(pose, b, x0, y1, z1, c); }
		if (!filled.contains(rel.below())) { v(pose, b, x0, y0, z1, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y0, z0, c); v(pose, b, x0, y0, z0, c); }
	}

	private static final int MAX_MODEL_BLOCKS = 4096;
	private static final int FULL_BRIGHT = 0xF000F0;

	private static final Direction[] FACES_AND_NULL = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};

	/** The paste preview as see-through real blocks (textures at about 60% opacity), like Litematica's ghost blocks. */
	private static void drawHologramModels(LevelRenderContext context, PoseStack poseStack) {
		Clipboard clip = Editor.clipboard;
		if (clip.blockCount() > MAX_MODEL_BLOCKS) return;
		Minecraft mc = Minecraft.getInstance();
		BlockPos o = Editor.pasteOrigin;
		context.submitNodeCollector().submitCustomGeometry(poseStack, Sheets.translucentBlockItemSheet(), (pose, buffer) -> {
			RandomSource random = RandomSource.create(42L);
			List<BlockStateModelPart> parts = new ArrayList<>();
			for (Clipboard.Entry e : clip.entries()) {
				BlockStateModel model = mc.getModelManager().getBlockStateModelSet().get(e.state());
				if (model == null) continue;
				parts.clear();
				random.setSeed(42L);
				model.collectParts(random, parts);
				BlockPos p = o.offset(e.offset());
				for (BlockStateModelPart part : parts) {
					for (Direction d : FACES_AND_NULL) {
						for (BakedQuad q : part.getQuads(d)) quad(pose, buffer, q, p);
					}
				}
			}
		});
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer b, BakedQuad q, BlockPos p) {
		Direction d = q.direction();
		float shade = switch (d) {
			case UP -> 1.0f;
			case DOWN -> 0.5f;
			case NORTH, SOUTH -> 0.8f;
			default -> 0.6f;
		};
		int c = (int) (255 * shade);
		for (int i = 0; i < 4; i++) {
			org.joml.Vector3fc v = q.position(i);
			long uv = q.packedUV(i);
			b.addVertex(pose, p.getX() + v.x(), p.getY() + v.y(), p.getZ() + v.z())
					.setColor(c, c, c, (int) (LabConfig.HOLOGRAM_OPACITY.get() * 2.55))
					.setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
					.setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(FULL_BRIGHT)
					.setNormal(pose, d.getStepX(), d.getStepY(), d.getStepZ());
		}
	}


	private static void drawSources(PoseStack.Pose pose, VertexConsumer buffer) {
		for (BlockPos p : InfiniteSources.all().keySet()) edges(pose, buffer, new AABB(p).inflate(0.03), LabConfig.C_SOURCE.get());
	}

	private static void drawChanged(PoseStack.Pose pose, VertexConsumer buffer) {
		for (BlockPos p : TickDebug.changed()) edges(pose, buffer, new AABB(p).inflate(0.015), LabConfig.C_CHANGED.get());
	}

	/** Floating labels: infinite source items, and the power overlay's signal numbers. */
	private static void drawLabels(LevelRenderContext context, PoseStack poseStack, CameraRenderState cam, Minecraft mc, boolean labVisible) {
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

	/** The twelve edges of a box as real lines (only in the lines pass). */
	private static void edges(PoseStack.Pose pose, VertexConsumer buffer, AABB a, int color) {
		edges(pose, buffer, a, color, 2.0f);
	}

	private static void edges(PoseStack.Pose pose, VertexConsumer buffer, AABB a, int color, float width) {
		if (!linePass) return;
		double[] xs = {a.minX, a.maxX}, ys = {a.minY, a.maxY}, zs = {a.minZ, a.maxZ};
		for (double y : ys) for (double z : zs) line(pose, buffer, a.minX, y, z, a.maxX, y, z, color, width);
		for (double x : xs) for (double z : zs) line(pose, buffer, x, a.minY, z, x, a.maxY, z, color, width);
		for (double x : xs) for (double y : ys) line(pose, buffer, x, y, a.minZ, x, y, a.maxZ, color, width);
	}

	private static void line(PoseStack.Pose pose, VertexConsumer b, double x0, double y0, double z0, double x1, double y1, double z1, int color, float width) {
		if (!linePass) return;
		float dx = (float) (x1 - x0), dy = (float) (y1 - y0), dz = (float) (z1 - z0);
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len == 0) return;
		dx /= len;
		dy /= len;
		dz /= len;
		b.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(color).setNormal(pose, dx, dy, dz).setLineWidth(width);
		b.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(color).setNormal(pose, dx, dy, dz).setLineWidth(width);
	}

	private static void v(PoseStack.Pose pose, VertexConsumer buffer, double x, double y, double z, int color) {
		buffer.addVertex(pose, (float) x, (float) y, (float) z).setColor(color);
	}

	/** A filled box as six quads (only in the fill pass). */
	private static void box(PoseStack.Pose pose, VertexConsumer b, AABB a, int c) {
		if (linePass) return;
		double x0 = a.minX, y0 = a.minY, z0 = a.minZ, x1 = a.maxX, y1 = a.maxY, z1 = a.maxZ;
		v(pose, b, x0, y0, z0, c); v(pose, b, x1, y0, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x0, y1, z0, c);
		v(pose, b, x1, y0, z1, c); v(pose, b, x0, y0, z1, c); v(pose, b, x0, y1, z1, c); v(pose, b, x1, y1, z1, c);
		v(pose, b, x0, y0, z1, c); v(pose, b, x0, y0, z0, c); v(pose, b, x0, y1, z0, c); v(pose, b, x0, y1, z1, c);
		v(pose, b, x1, y0, z0, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y1, z1, c); v(pose, b, x1, y1, z0, c);
		v(pose, b, x0, y1, z0, c); v(pose, b, x1, y1, z0, c); v(pose, b, x1, y1, z1, c); v(pose, b, x0, y1, z1, c);
		v(pose, b, x0, y0, z1, c); v(pose, b, x1, y0, z1, c); v(pose, b, x1, y0, z0, c); v(pose, b, x0, y0, z0, c);
	}
}
