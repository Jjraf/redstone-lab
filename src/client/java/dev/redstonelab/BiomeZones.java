package dev.redstonelab;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;

/**
 * Biome zones: paint a biome onto the selection with vanilla's /fillbiome, run on the singleplayer server.
 * Minecraft stores biomes in 4 x 4 x 4 cells, so zones snap outwards to that grid.
 */
public final class BiomeZones {
	private BiomeZones() {
	}

	public record Zone(BlockPos min, BlockPos max, String biome) {
	}

	private static final List<Zone> zones = new CopyOnWriteArrayList<>();
	/** Vanilla refuses more than this many blocks per /fillbiome (its default command block limit). */
	private static final int CHUNK = 32;

	public static List<Zone> all() {
		return zones;
	}

	public static void clear() {
		zones.clear();
	}

	/** Every biome id the world knows, for command suggestions. */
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

	/** Paints the biome over the selection (snapped to 4 x 4 x 4 cells). Returns an error message, or null when it worked. */
	public static String paint(String biome) {
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null || mc.level == null) return "Biome zones only work in singleplayer.";
		if (!Editor.hasSelection()) return "Select an area first (free cam C, select tool B, left and right click).";
		String id = biome.contains(":") ? biome : "minecraft:" + biome;
		if (!ids().contains(id)) return "Unknown biome: " + biome;

		BlockPos a = Editor.selMin(), b = Editor.selMax();
		BlockPos min = new BlockPos(down4(a.getX()), Math.max(mc.level.getMinY(), down4(a.getY())), down4(a.getZ()));
		BlockPos max = new BlockPos(up4(b.getX()), Math.min(mc.level.getMaxY(), up4(b.getY())), up4(b.getZ()));
		long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
		if (volume > 4_000_000) return "Area too big for a biome zone (max 4 million blocks).";

		String dim = mc.level.dimension().identifier().toString();
		List<String> commands = new ArrayList<>();
		for (int x = min.getX(); x <= max.getX(); x += CHUNK) {
			for (int y = min.getY(); y <= max.getY(); y += CHUNK) {
				for (int z = min.getZ(); z <= max.getZ(); z += CHUNK) {
					int x2 = Math.min(max.getX(), x + CHUNK - 1), y2 = Math.min(max.getY(), y + CHUNK - 1), z2 = Math.min(max.getZ(), z + CHUNK - 1);
					commands.add("execute in " + dim + " run fillbiome " + x + " " + y + " " + z + " " + x2 + " " + y2 + " " + z2 + " " + id);
				}
			}
		}
		server.execute(() -> {
			var source = server.createCommandSourceStack().withSuppressedOutput();
			for (String c : commands) server.getCommands().performPrefixedCommand(source, c);
		});
		zones.removeIf(z -> z.min().equals(min) && z.max().equals(max));
		zones.add(new Zone(min, max, id));
		return null;
	}
}
