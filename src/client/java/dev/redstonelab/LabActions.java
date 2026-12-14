package dev.redstonelab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.minecraft.client.Minecraft;

/** What the lab's buttons and windows do. Every action reports back with a short message on screen. */
public final class LabActions {
	private LabActions() {
	}

	/**
	 * Saves the selection as dir/name.litematic. Returns an error message, or null when saved. An existing file is
	 * only replaced when {@code overwrite} (Shift held), like Litematica.
	 */
	public static String exportSelection(Path dir, String name, boolean overwrite) {
		Minecraft mc = Minecraft.getInstance();
		if (!Editor.hasSelection() || mc.level == null) return "Select an area first";
		long max = Math.round(LabConfig.MAX_EDIT.get());
		if (Editor.selectionVolume() > max) return "Selection too big to save (max " + max + " blocks)";
		if (name.isBlank()) return "Type a file name first";
		Path target = SchematicFiles.target(dir, name);
		if (Files.exists(target) && !overwrite) return target.getFileName() + " already exists: hold Shift to overwrite";
		Clipboard clip = Clipboard.copy(mc.level, Editor.selMin(), Editor.selMax());
		try {
			Path file = SchematicFiles.save(clip, dir, name);
			LabHud.toast("Saved " + clip.blockCount() + " blocks to " + SchematicFiles.folder().getParent().relativize(file).toString().replace('\\', '/'));
			return null;
		} catch (IOException | RuntimeException e) {
			return "Couldn't save: " + e.getMessage();
		}
	}

	public static boolean exportSelection(String name) {
		try {
			String error = exportSelection(SchematicFiles.folder(), name, true);
			if (error != null) LabHud.toast(error);
			return error == null;
		} catch (IOException e) {
			return false;
		}
	}

	/** Loads a .litematic into the clipboard and starts the paste preview (turning free cam on if needed). */
	public static boolean importFile(Path file) {
		try {
			return startPaste(SchematicFiles.load(file), file.getFileName().toString());
		} catch (IOException | RuntimeException e) {
			LabHud.toast("Couldn't load " + file.getFileName() + ": " + e.getMessage());
			return false;
		}
	}

	public static boolean importFile(String file) {
		try {
			return startPaste(SchematicFiles.load(file), file);
		} catch (IOException | RuntimeException e) {
			LabHud.toast("Couldn't load " + file + ": " + e.getMessage());
			return false;
		}
	}

	private static boolean startPaste(Clipboard clip, String label) {
		Editor.clipboard = clip;
		if (!FreeCam.isActive()) {
			FreeCam.enable();
			RunMode.syncFreeze();
		}
		Editor.updateCursor();
		Editor.startPaste();
		LabHud.toast("Loaded " + label + " · " + clip.sizeX() + " × " + clip.sizeY() + " × " + clip.sizeZ() + " · click to place");
		return true;
	}

	public static boolean setBiome(String biome) {
		String error = BiomeZones.paint(biome);
		LabHud.toast(error != null ? error : "Painted " + biome.replace("minecraft:", "") + " · Ctrl+Z to undo");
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
