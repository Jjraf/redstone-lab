package dev.redstonelab;

import java.io.IOException;
import java.nio.file.Path;

import net.minecraft.client.Minecraft;

/** What the lab's buttons and windows do. Every action reports back with a short message on screen. */
public final class LabActions {
	private LabActions() {
	}

	public static boolean exportSelection(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (!Editor.hasSelection() || mc.level == null) {
			LabHud.toast("Select an area first");
			return false;
		}
		if (Editor.selectionVolume() > 262_144) {
			LabHud.toast("Selection too big to export (max 262144 blocks)");
			return false;
		}
		Clipboard clip = Clipboard.copy(mc.level, Editor.selMin(), Editor.selMax());
		try {
			Path file = SchematicFiles.save(clip, name);
			LabHud.toast("Saved " + clip.blockCount() + " blocks to schematics/" + file.getFileName());
			return true;
		} catch (IOException | RuntimeException e) {
			LabHud.toast("Couldn't save: " + e.getMessage());
			return false;
		}
	}

	/** Loads a .litematic into the clipboard and starts the paste preview (turning free cam on if needed). */
	public static boolean importFile(String file) {
		try {
			Clipboard clip = SchematicFiles.load(file);
			Editor.clipboard = clip;
			if (!FreeCam.isActive()) {
				FreeCam.enable();
				RunMode.syncFreeze();
			}
			Editor.updateCursor();
			Editor.startPaste();
			LabHud.toast("Loaded " + file + " · " + clip.sizeX() + " × " + clip.sizeY() + " × " + clip.sizeZ() + " · click to place");
			return true;
		} catch (IOException | RuntimeException e) {
			LabHud.toast("Couldn't load " + file + ": " + e.getMessage());
			return false;
		}
	}

	public static boolean setBiome(String biome) {
		String error = BiomeZones.paint(biome);
		LabHud.toast(error != null ? error : "Biome set to " + biome.replace("minecraft:", "") + " (snapped to 4×4×4 cells)");
		return error == null;
	}

	/** The paste if one is going, else the selection. Null when there is neither. */
	public static Clipboard materialsSource() {
		Minecraft mc = Minecraft.getInstance();
		if (Editor.pasting && Editor.clipboard != null) return Editor.clipboard;
		if (Editor.hasSelection() && mc.level != null && Editor.selectionVolume() <= 2_000_000) {
			return Clipboard.copy(mc.level, Editor.selMin(), Editor.selMax());
		}
		return null;
	}
}
