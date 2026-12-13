package dev.redstonelab;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/** Settings saved in config/redstonelab.properties. */
public final class LabConfig {
	private LabConfig() {
	}

	/** Size of the lab's panels and text, on top of Minecraft's GUI scale. 1 = same as the rest of the GUI. */
	public static float hudScale = 1.0f;

	public static final float MIN_HUD_SCALE = 0.5f;
	public static final float MAX_HUD_SCALE = 2.0f;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("redstonelab.properties");
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) return;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(f)) {
			p.load(r);
			hudScale = clampScale(Float.parseFloat(p.getProperty("hudScale", "1.0")));
		} catch (IOException | NumberFormatException ignored) {
		}
	}

	public static void save() {
		Properties p = new Properties();
		p.setProperty("hudScale", Float.toString(hudScale));
		try (Writer w = Files.newBufferedWriter(file())) {
			p.store(w, "Redstone Lab settings");
		} catch (IOException ignored) {
		}
	}

	public static float clampScale(float s) {
		return Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, s));
	}
}
