package dev.redstonelab;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;

/**
 * A detached camera. The camera is a client-only marker entity that Minecraft renders from;
 * the player's body stays where it was (and is drawn, so you always see where it is).
 * Mouse look still turns the player, and the camera copies that rotation, so mouse sensitivity
 * and invert settings keep working. Movement reads the player's own movement keys, so rebinds carry over.
 */
public final class FreeCam {
	private FreeCam() {
	}

	private static Marker camera;
	private static ClientInput savedInput;
	private static long lastFrameNanos;

	/** Blocks per second at speed 1. */
	private static final double BASE_SPEED = 10.0;
	public static double speed = 1.0;

	public static boolean isActive() {
		return camera != null;
	}

	public static Marker camera() {
		return camera;
	}

	public static void toggle() {
		if (isActive()) {
			disable();
		} else {
			enable();
		}
	}

	public static void enable() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) return;

		Marker cam = new Marker(EntityTypes.MARKER, mc.level);
		Vec3 eye = player.getEyePosition();
		cam.setPos(eye.x, eye.y, eye.z);
		syncOld(cam);
		cam.setYRot(player.getYRot());
		cam.setXRot(player.getXRot());
		cam.yRotO = cam.getYRot();
		cam.xRotO = cam.getXRot();
		camera = cam;

		savedInput = player.input;
		player.input = new ClientInput();

		mc.setCameraEntity(cam);
		mc.gameRenderer.setRenderHand(false);
		lastFrameNanos = System.nanoTime();
	}

	public static void disable() {
		Minecraft mc = Minecraft.getInstance();
		mc.gameRenderer.setRenderHand(true);
		if (mc.player != null) {
			if (savedInput != null) mc.player.input = savedInput;
			mc.setCameraEntity(mc.player);
		}
		savedInput = null;
		camera = null;
	}

	/** Called every rendered frame. Moves the camera smoothly using real time, independent of tick rate. */
	public static void onFrame() {
		if (!isActive()) return;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null || camera.level() != mc.level) {
			disable();
			return;
		}

		long now = System.nanoTime();
		double dt = Math.min(0.1, (now - lastFrameNanos) / 1.0e9);
		lastFrameNanos = now;

		// Look direction follows the mouse (which turns the player).
		camera.setYRot(player.getYRot());
		camera.setXRot(player.getXRot());
		camera.yRotO = camera.getYRot();
		camera.xRotO = camera.getXRot();

		// Movement from the player's movement keys, unless a screen (chat, inventory) is open.
		if (mc.mouseHandler.isMouseGrabbed()) {
			double forward = 0, strafe = 0, vertical = 0;
			if (mc.options.keyUp.isDown()) forward += 1;
			if (mc.options.keyDown.isDown()) forward -= 1;
			if (mc.options.keyLeft.isDown()) strafe += 1;
			if (mc.options.keyRight.isDown()) strafe -= 1;
			if (mc.options.keyJump.isDown()) vertical += 1;
			if (mc.options.keyShift.isDown()) vertical -= 1;

			double mul = BASE_SPEED * speed * (mc.options.keySprint.isDown() ? 4.0 : 1.0) * dt;
			float yawRad = camera.getYRot() * Mth.DEG_TO_RAD;
			double sin = Math.sin(yawRad);
			double cos = Math.cos(yawRad);
			// Minecraft yaw: forward is (-sin, cos); left is (cos, sin).
			double dx = (-sin * forward + cos * strafe) * mul;
			double dz = (cos * forward + sin * strafe) * mul;
			double dy = vertical * mul;
			if (dx != 0 || dy != 0 || dz != 0) {
				camera.setPos(camera.getX() + dx, camera.getY() + dy, camera.getZ() + dz);
			}
		}
		syncOld(camera);
	}

	/** Move along the look direction (mouse wheel). */
	public static void dolly(double blocks) {
		if (!isActive()) return;
		Vec3 look = camera.getLookAngle();
		camera.setPos(camera.getX() + look.x * blocks, camera.getY() + look.y * blocks, camera.getZ() + look.z * blocks);
		syncOld(camera);
	}

	public static void changeSpeed(int steps) {
		speed = Mth.clamp(speed * Math.pow(1.25, steps), 0.1, 20.0);
	}

	public static Vec3 eyePos() {
		return camera.position();
	}

	private static void syncOld(Marker cam) {
		cam.xo = cam.getX();
		cam.yo = cam.getY();
		cam.zo = cam.getZ();
		cam.xOld = cam.getX();
		cam.yOld = cam.getY();
		cam.zOld = cam.getZ();
	}
}
