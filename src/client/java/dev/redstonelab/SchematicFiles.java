package dev.redstonelab;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Reads and writes Litematica (.litematic, version 7) and Sponge / WorldEdit (.schem, version 3; reads 1 to 3) files.
 * Files live in .minecraft/schematics, the same folder Litematica uses, so both mods see each other's files.
 * Blocks only for now: block entity data (chest contents) and entities are not saved.
 */
public final class SchematicFiles {
	private SchematicFiles() {
	}

	public enum Format {
		LITEMATIC(".litematic"), SCHEM(".schem");

		public final String ext;

		Format(String ext) {
			this.ext = ext;
		}
	}

	public static Path folder() throws IOException {
		Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("schematics");
		Files.createDirectories(dir);
		return dir;
	}

	/** Schematic files in the folder (and its subfolders), as paths relative to it. */
	public static List<String> list() {
		List<String> out = new ArrayList<>();
		try {
			Path dir = folder();
			try (Stream<Path> s = Files.walk(dir, 4)) {
				s.filter(Files::isRegularFile)
						.filter(p -> {
							String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
							return n.endsWith(".litematic") || n.endsWith(".schem");
						})
						.forEach(p -> out.add(dir.relativize(p).toString().replace('\\', '/')));
			}
		} catch (IOException ignored) {
		}
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	public static String safeName(String name) {
		String s = name.trim().replaceAll("[^A-Za-z0-9 _.\\-]", "_");
		if (s.isEmpty()) s = "untitled";
		return s;
	}

	private static int dataVersion() {
		return SharedConstants.getCurrentVersion().dataVersion().version();
	}

	private static String author() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null ? mc.player.getName().getString() : "Redstone Lab";
	}

	// ================================================================ save

	public static Path save(Clipboard clip, String name, Format format) throws IOException {
		String base = safeName(name);
		if (base.toLowerCase(Locale.ROOT).endsWith(format.ext)) base = base.substring(0, base.length() - format.ext.length());
		Path file = folder().resolve(base + format.ext);
		CompoundTag root = format == Format.LITEMATIC ? writeLitematic(clip, base) : writeSchem(clip, base);
		NbtIo.writeCompressed(root, file);
		return file;
	}

	private static BlockState[] toArray(Clipboard clip) {
		int sx = clip.sizeX(), sy = clip.sizeY(), sz = clip.sizeZ();
		BlockState[] states = new BlockState[sx * sy * sz];
		java.util.Arrays.fill(states, Blocks.AIR.defaultBlockState());
		for (Clipboard.Entry e : clip.entries()) {
			BlockPos o = e.offset();
			states[(o.getY() * sz + o.getZ()) * sx + o.getX()] = e.state();
		}
		return states;
	}

	private static CompoundTag xyz(int x, int y, int z) {
		CompoundTag t = new CompoundTag();
		t.putInt("x", x);
		t.putInt("y", y);
		t.putInt("z", z);
		return t;
	}

	static CompoundTag writeLitematic(Clipboard clip, String name) {
		int sx = clip.sizeX(), sy = clip.sizeY(), sz = clip.sizeZ();
		BlockState[] states = toArray(clip);

		// Palette: air first, as Litematica does.
		Map<BlockState, Integer> ids = new LinkedHashMap<>();
		ids.put(Blocks.AIR.defaultBlockState(), 0);
		for (BlockState s : states) ids.computeIfAbsent(s, k -> ids.size());

		int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(ids.size() - 1));
		long volume = (long) sx * sy * sz;
		long[] packed = new long[(int) ((volume * bits + 63) / 64)];
		long mask = (1L << bits) - 1L;
		for (int i = 0; i < states.length; i++) {
			long value = ids.get(states[i]) & mask;
			long start = (long) i * bits;
			int startLong = (int) (start >> 6);
			int endLong = (int) (((long) (i + 1) * bits - 1L) >> 6);
			int offset = (int) (start & 63);
			packed[startLong] = packed[startLong] & ~(mask << offset) | value << offset;
			if (startLong != endLong) {
				int endOffset = 64 - offset;
				int j = bits - endOffset;
				packed[endLong] = packed[endLong] >>> j << j | value >> endOffset;
			}
		}

		ListTag palette = new ListTag();
		for (BlockState s : ids.keySet()) palette.add(NbtUtils.writeBlockState(s));

		CompoundTag region = new CompoundTag();
		region.put("BlockStatePalette", palette);
		region.putLongArray("BlockStates", packed);
		region.put("TileEntities", new ListTag());
		region.put("Entities", new ListTag());
		region.put("PendingBlockTicks", new ListTag());
		region.put("PendingFluidTicks", new ListTag());
		region.put("Position", xyz(0, 0, 0));
		region.put("Size", xyz(sx, sy, sz));

		CompoundTag regions = new CompoundTag();
		regions.put(name, region);

		long now = System.currentTimeMillis();
		CompoundTag meta = new CompoundTag();
		meta.putString("Name", name);
		meta.putString("Author", author());
		meta.putString("Description", "Made with Redstone Lab");
		meta.putInt("RegionCount", 1);
		meta.putInt("TotalVolume", (int) volume);
		meta.putInt("TotalBlocks", clip.blockCount());
		meta.putLong("TimeCreated", now);
		meta.putLong("TimeModified", now);
		meta.put("EnclosingSize", xyz(sx, sy, sz));

		CompoundTag root = new CompoundTag();
		root.putInt("MinecraftDataVersion", dataVersion());
		root.putInt("Version", 7);
		root.putInt("SubVersion", 1);
		root.put("Metadata", meta);
		root.put("Regions", regions);
		return root;
	}

	static CompoundTag writeSchem(Clipboard clip, String name) {
		int sx = clip.sizeX(), sy = clip.sizeY(), sz = clip.sizeZ();
		BlockState[] lab = toArray(clip);

		Map<BlockState, Integer> ids = new LinkedHashMap<>();
		ids.put(Blocks.AIR.defaultBlockState(), 0);
		ByteArrayOutputStream data = new ByteArrayOutputStream();
		// Sponge order: x + z * Width + y * Width * Length, the same order as toArray uses.
		for (BlockState s : lab) {
			int id = ids.computeIfAbsent(s, k -> ids.size());
			writeVarInt(data, id);
		}

		CompoundTag palette = new CompoundTag();
		for (Map.Entry<BlockState, Integer> e : ids.entrySet()) palette.putInt(BlockStateParser.serialize(e.getKey()), e.getValue());

		CompoundTag blocks = new CompoundTag();
		blocks.put("Palette", palette);
		blocks.putByteArray("Data", data.toByteArray());
		blocks.put("BlockEntities", new ListTag());

		CompoundTag meta = new CompoundTag();
		meta.putString("Name", name);
		meta.putString("Author", author());
		meta.putLong("Date", System.currentTimeMillis());

		CompoundTag schem = new CompoundTag();
		schem.putInt("Version", 3);
		schem.putInt("DataVersion", dataVersion());
		schem.putShort("Width", (short) sx);
		schem.putShort("Height", (short) sy);
		schem.putShort("Length", (short) sz);
		schem.putIntArray("Offset", new int[]{0, 0, 0});
		schem.put("Metadata", meta);
		schem.put("Blocks", blocks);

		CompoundTag root = new CompoundTag();
		root.put("Schematic", schem);
		return root;
	}

	private static void writeVarInt(ByteArrayOutputStream out, int value) {
		while ((value & ~0x7F) != 0) {
			out.write((value & 0x7F) | 0x80);
			value >>>= 7;
		}
		out.write(value);
	}

	// ================================================================ load

	public static Clipboard load(String relativeName) throws IOException {
		Path dir = folder();
		Path file = dir.resolve(relativeName).normalize();
		if (!file.startsWith(dir)) throw new IOException("That file is outside the schematics folder");
		if (!Files.isRegularFile(file)) throw new IOException("No file named " + relativeName);
		CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
		String n = file.getFileName().toString().toLowerCase(Locale.ROOT);
		return n.endsWith(".litematic") ? readLitematic(root) : readSchem(root);
	}

	private static BlockState parseState(String s) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, s, false).blockState();
		} catch (Exception e) {
			return Blocks.AIR.defaultBlockState();
		}
	}

	static Clipboard readLitematic(CompoundTag root) throws IOException {
		CompoundTag regions = root.getCompoundOrEmpty("Regions");
		if (regions.keySet().isEmpty()) throw new IOException("No regions in that .litematic file");

		Map<BlockPos, BlockState> world = new HashMap<>();
		for (String key : regions.keySet()) {
			CompoundTag region = regions.getCompoundOrEmpty(key);
			CompoundTag pos = region.getCompoundOrEmpty("Position");
			CompoundTag size = region.getCompoundOrEmpty("Size");
			int px = pos.getIntOr("x", 0), py = pos.getIntOr("y", 0), pz = pos.getIntOr("z", 0);
			int rx = size.getIntOr("x", 0), ry = size.getIntOr("y", 0), rz = size.getIntOr("z", 0);
			// Negative sizes run backwards from the position.
			int minX = rx < 0 ? px + rx + 1 : px, minY = ry < 0 ? py + ry + 1 : py, minZ = rz < 0 ? pz + rz + 1 : pz;
			int sx = Math.abs(rx), sy = Math.abs(ry), sz = Math.abs(rz);
			if (sx == 0 || sy == 0 || sz == 0) continue;

			ListTag paletteTag = region.getListOrEmpty("BlockStatePalette");
			BlockState[] palette = new BlockState[paletteTag.size()];
			for (int i = 0; i < palette.length; i++) {
				palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, paletteTag.getCompoundOrEmpty(i));
			}
			if (palette.length == 0) continue;
			long[] packed = region.getLongArray("BlockStates").orElse(new long[0]);
			int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(palette.length - 1));
			long mask = (1L << bits) - 1L;
			long volume = (long) sx * sy * sz;
			if (packed.length < (volume * bits + 63) / 64) throw new IOException("Region " + key + " is cut short");

			for (long i = 0; i < volume; i++) {
				long start = i * bits;
				int startLong = (int) (start >> 6);
				int endLong = (int) (((i + 1) * bits - 1L) >> 6);
				int offset = (int) (start & 63);
				int id;
				if (startLong == endLong) {
					id = (int) (packed[startLong] >>> offset & mask);
				} else {
					int endOffset = 64 - offset;
					id = (int) ((packed[startLong] >>> offset | packed[endLong] << endOffset) & mask);
				}
				if (id <= 0 || id >= palette.length) continue;
				BlockState state = palette[id];
				if (state.isAir()) continue;
				int x = (int) (i % sx);
				int z = (int) ((i / sx) % sz);
				int y = (int) (i / ((long) sx * sz));
				world.put(new BlockPos(minX + x, minY + y, minZ + z), state);
			}
		}
		return fromWorld(world, root.getCompoundOrEmpty("Metadata").getCompoundOrEmpty("EnclosingSize"));
	}

	static Clipboard readSchem(CompoundTag root) throws IOException {
		CompoundTag schem = root.getCompound("Schematic").orElse(root);
		int version = schem.getIntOr("Version", 1);
		int sx = schem.getShortOr("Width", (short) 0) & 0xFFFF;
		int sy = schem.getShortOr("Height", (short) 0) & 0xFFFF;
		int sz = schem.getShortOr("Length", (short) 0) & 0xFFFF;
		if (sx == 0 || sy == 0 || sz == 0) throw new IOException("That .schem file is empty");

		CompoundTag paletteTag;
		byte[] data;
		if (version >= 3) {
			CompoundTag blocks = schem.getCompoundOrEmpty("Blocks");
			paletteTag = blocks.getCompoundOrEmpty("Palette");
			data = blocks.getByteArray("Data").orElse(new byte[0]);
		} else {
			paletteTag = schem.getCompoundOrEmpty("Palette");
			data = schem.getByteArray("BlockData").orElse(new byte[0]);
		}

		Map<Integer, BlockState> palette = new HashMap<>();
		for (String key : paletteTag.keySet()) palette.put(paletteTag.getIntOr(key, -1), parseState(key));

		List<Clipboard.Entry> entries = new ArrayList<>();
		int index = 0, i = 0;
		long volume = (long) sx * sy * sz;
		while (i < data.length && index < volume) {
			int value = 0, shift = 0;
			byte b;
			do {
				b = data[i++];
				value |= (b & 0x7F) << shift;
				shift += 7;
			} while ((b & 0x80) != 0 && i < data.length);
			BlockState state = palette.get(value);
			if (state != null && !state.isAir()) {
				int x = index % sx;
				int z = (index / sx) % sz;
				int y = index / (sx * sz);
				entries.add(new Clipboard.Entry(new BlockPos(x, y, z), state));
			}
			index++;
		}
		return Clipboard.of(entries, sx, sy, sz);
	}

	private static Clipboard fromWorld(Map<BlockPos, BlockState> world, CompoundTag enclosing) throws IOException {
		if (world.isEmpty()) throw new IOException("That file has no blocks");
		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		for (BlockPos p : world.keySet()) {
			minX = Math.min(minX, p.getX());
			minY = Math.min(minY, p.getY());
			minZ = Math.min(minZ, p.getZ());
			maxX = Math.max(maxX, p.getX());
			maxY = Math.max(maxY, p.getY());
			maxZ = Math.max(maxZ, p.getZ());
		}
		// Keep the file's full size when the blocks don't fill it (single region at 0,0,0).
		if (minX >= 0 && minY >= 0 && minZ >= 0) {
			maxX = Math.max(maxX, enclosing.getIntOr("x", 0) - 1);
			maxY = Math.max(maxY, enclosing.getIntOr("y", 0) - 1);
			maxZ = Math.max(maxZ, enclosing.getIntOr("z", 0) - 1);
			minX = 0;
			minY = 0;
			minZ = 0;
		}
		List<Clipboard.Entry> entries = new ArrayList<>(world.size());
		BlockPos min = new BlockPos(minX, minY, minZ);
		for (Map.Entry<BlockPos, BlockState> e : world.entrySet()) entries.add(new Clipboard.Entry(e.getKey().subtract(min), e.getValue()));
		return Clipboard.of(entries, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1);
	}
}
