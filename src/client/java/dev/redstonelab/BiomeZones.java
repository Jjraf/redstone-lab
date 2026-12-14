package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Biome painting: select an area, pick a biome, and it is simply there. No boxes, no labels. Uses vanilla's
 * /fillbiome on the singleplayer server, and remembers the old biomes so Ctrl+Z puts them back.
 * Minecraft stores biomes in 4 x 4 x 4 cells, so painting snaps outwards to that grid.
 */
public final class BiomeZones {
	private BiomeZones() {
	}

	/** Vanilla refuses more than this many blocks per /fillbiome (its default command block limit). */
	private static final int CHUNK = 32;

	/** Kept so older calls still work: there are no zones to forget any more. */
	public static void clear() {
	}

	/** Every biome id the world knows. */
	public static List<String> ids() {
		Minecraft mc = Minecraft.getInstance();
		List<String> out = new ArrayList<>();
		if (mc.level == null) return out;
		mc.level.registryAccess().lookupOrThrow(Registries.BIOME).listElementIds().forEach(k -> out.add(k.identifier().toString()));
		out.sort(String::compareTo);
		return out;
	}

	public static String biomeAt(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return "-";
		return mc.level.getBiome(pos).getRegisteredName();
	}

	private static int down4(int v) {
		return Math.floorDiv(v, 4) * 4;
	}

	private static int up4(int v) {
		return Math.floorDiv(v, 4) * 4 + 3;
	}

	/** One biome paint, as an undo step: the commands that paint it, and the ones that put the old biomes back. */
	public record Edit(String dimension, List<String> paint, List<String> restore) {
		void run(ServerLevel level, boolean undo) {
			var server = level.getServer();
			var source = server.createCommandSourceStack().withSuppressedOutput();
			for (String c : undo ? restore : paint) server.getCommands().performPrefixedCommand(source, "execute in " + dimension + " run " + c);
		}
	}

	private static List<String> fill(BlockPos min, BlockPos max, String id) {
		List<String> commands = new ArrayList<>();
		for (int x = min.getX(); x <= max.getX(); x += CHUNK) {
			for (int y = min.getY(); y <= max.getY(); y += CHUNK) {
				for (int z = min.getZ(); z <= max.getZ(); z += CHUNK) {
					int x2 = Math.min(max.getX(), x + CHUNK - 1), y2 = Math.min(max.getY(), y + CHUNK - 1), z2 = Math.min(max.getZ(), z + CHUNK - 1);
					commands.add("fillbiome " + x + " " + y + " " + z + " " + x2 + " " + y2 + " " + z2 + " " + id);
				}
			}
		}
		return commands;
	}

	/** Paints the biome over the selection (snapped to 4 x 4 x 4 cells). Returns an error message, or null when it worked. */
	public static String paint(String biome) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.level == null) return "Biomes can only be painted in singleplayer.";
		if (!Editor.hasSelection()) return "Select an area first (Select tool, left and right click).";
		String id = biome.contains(":") ? biome : "minecraft:" + biome;
		if (!ids().contains(id)) return "Unknown biome: " + biome;

		BlockPos a = Editor.selMin(), b = Editor.selMax();
		BlockPos min = new BlockPos(down4(a.getX()), Math.max(mc.level.getMinY(), down4(a.getY())), down4(a.getZ()));
		BlockPos max = new BlockPos(up4(b.getX()), Math.min(mc.level.getMaxY(), up4(b.getY())), up4(b.getZ()));
		long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
		if (volume > 4_000_000) return "Area too big to paint a biome (max 4 million blocks).";

		var dimension = mc.level.dimension();
		String dim = dimension.identifier().toString();
		server.execute(() -> {
			ServerLevel level = server.getLevel(dimension);
			if (level == null) return;
			// Remember the old biome of every 4 x 4 x 4 cell, joining neighbours along x into one command.
			List<String> restore = new ArrayList<>();
			for (int y = min.getY(); y <= max.getY(); y += 4) {
				for (int z = min.getZ(); z <= max.getZ(); z += 4) {
					int runStart = min.getX();
					String runId = null;
					for (int x = min.getX(); x <= max.getX() + 4; x += 4) {
						String here = x > max.getX() ? null : level.getNoiseBiome(x >> 2, y >> 2, z >> 2).getRegisteredName();
						if (runId != null && !runId.equals(here)) {
							restore.add("fillbiome " + runStart + " " + y + " " + z + " " + (x - 1) + " " + (y + 3) + " " + (z + 3) + " " + runId);
						}
						if (runId == null || !runId.equals(here)) {
							runStart = x;
							runId = here;
						}
					}
				}
			}
			Edit edit = new Edit(dim, fill(min, max, id), restore);
			edit.run(level, false);
			WorldEdits.pushBiome(edit);
		});
		return null;
	}
}
