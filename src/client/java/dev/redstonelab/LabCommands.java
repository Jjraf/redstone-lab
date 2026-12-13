package dev.redstonelab;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.io.IOException;
import java.nio.file.Path;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

/**
 * Chat commands for files (client side only, nothing is sent to a server):
 *   /lab export <name>   save the selection as a .litematic file
 *   /lab import <file>   load a .litematic file into the paste hologram
 *   /lab list            list .litematic files in .minecraft/schematics
 */
public final class LabCommands {
	private LabCommands() {
	}

	private static final SuggestionProvider<FabricClientCommandSource> FILES = (ctx, builder) -> {
		String typed = builder.getRemaining().toLowerCase(java.util.Locale.ROOT);
		for (String f : SchematicFiles.list()) {
			if (f.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) builder.suggest(f);
		}
		return builder.buildFuture();
	};

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(literal("lab")
				.then(literal("export").then(argument("name", StringArgumentType.greedyString())
						.executes(LabCommands::export)))
				.then(literal("import").then(argument("file", StringArgumentType.greedyString()).suggests(FILES)
						.executes(LabCommands::importFile)))
				.then(literal("list").executes(LabCommands::list))
				.then(literal("stats").executes(LabCommands::stats))
				.then(literal("biome").then(argument("biome", StringArgumentType.greedyString())
						.suggests((ctx, builder) -> {
							String typed = builder.getRemaining();
							for (String id : BiomeZones.ids()) {
								String shortId = id.replace("minecraft:", "");
								if (shortId.startsWith(typed) || id.startsWith(typed)) builder.suggest(shortId);
							}
							return builder.buildFuture();
						})
						.executes(ctx -> {
							String biome = StringArgumentType.getString(ctx, "biome").trim();
							String error = BiomeZones.paint(biome);
							if (error != null) {
								ctx.getSource().sendError(Component.literal(error));
								return 0;
							}
							ctx.getSource().sendFeedback(Component.literal("Biome set to " + biome + " (snapped to 4×4×4 cells)."));
							return 1;
						})))
				.then(literal("materials").executes(LabCommands::materials))
				.then(literal("hudscale")
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("Lab panel scale is " + LabConfig.hudScale + " (0.5 to 2). Set it with /lab hudscale <number>."));
							return 1;
						})
						.then(argument("scale", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(LabConfig.MIN_HUD_SCALE, LabConfig.MAX_HUD_SCALE))
								.executes(ctx -> {
									LabConfig.hudScale = LabConfig.clampScale(com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "scale"));
									LabConfig.save();
									ctx.getSource().sendFeedback(Component.literal("Lab panel scale set to " + LabConfig.hudScale + "."));
									return 1;
								})))
				.then(literal("probes").then(literal("clear").executes(ctx -> {
					Probes.clear();
					ctx.getSource().sendFeedback(Component.literal("All probes removed."));
					return 1;
				}))));
	}

	private static int export(CommandContext<FabricClientCommandSource> ctx) {
		String name = StringArgumentType.getString(ctx, "name");
		Minecraft mc = Minecraft.getInstance();
		if (!Editor.hasSelection() || mc.level == null) {
			ctx.getSource().sendError(Component.literal("Select an area first: free cam (C), select tool (B), left and right click."));
			return 0;
		}
		if (Editor.selectionVolume() > 262_144) {
			ctx.getSource().sendError(Component.literal("Selection too big to export (max 262144 blocks)."));
			return 0;
		}
		Clipboard clip = Clipboard.copy(mc.level, Editor.selMin(), Editor.selMax());
		try {
			Path file = SchematicFiles.save(clip, name);
			ctx.getSource().sendFeedback(Component.literal("Saved " + clip.blockCount() + " blocks to schematics/" + file.getFileName()));
			return 1;
		} catch (IOException | RuntimeException e) {
			ctx.getSource().sendError(Component.literal("Couldn't save: " + e.getMessage()));
			return 0;
		}
	}

	private static int importFile(CommandContext<FabricClientCommandSource> ctx) {
		String file = StringArgumentType.getString(ctx, "file");
		return importFile(file, msg -> ctx.getSource().sendFeedback(Component.literal(msg)), msg -> ctx.getSource().sendError(Component.literal(msg)));
	}

	/** Loads a file into the clipboard and starts the paste hologram (turning free cam on if needed). */
	public static int importFile(String file, java.util.function.Consumer<String> ok, java.util.function.Consumer<String> fail) {
		try {
			Clipboard clip = SchematicFiles.load(file);
			Editor.clipboard = clip;
			if (!FreeCam.isActive()) FreeCam.enable();
			Editor.updateCursor();
			Editor.startPaste();
			ok.accept("Loaded " + file + ": " + clip.sizeX() + " × " + clip.sizeY() + " × " + clip.sizeZ() + ", " + clip.blockCount() + " blocks. Click or Enter to place.");
			return 1;
		} catch (IOException | RuntimeException e) {
			fail.accept("Couldn't load " + file + ": " + e.getMessage());
			return 0;
		}
	}

	private static int stats(CommandContext<FabricClientCommandSource> ctx) {
		if (Probes.all().isEmpty()) {
			ctx.getSource().sendFeedback(Component.literal("No probes. Look at a chest or hopper and press O, then Run (U)."));
			return 0;
		}
		for (Probes.Probe p : Probes.all()) {
			for (String line : Probes.describe(p)) ctx.getSource().sendFeedback(Component.literal(line));
		}
		return 1;
	}

	private static int materials(CommandContext<FabricClientCommandSource> ctx) {
		Minecraft mc = Minecraft.getInstance();
		Clipboard clip;
		String what;
		if (Editor.pasting && Editor.clipboard != null) {
			clip = Editor.clipboard;
			what = "the paste";
		} else if (Editor.hasSelection() && mc.level != null) {
			if (Editor.selectionVolume() > 2_000_000) {
				ctx.getSource().sendError(Component.literal("Selection too big to count."));
				return 0;
			}
			clip = Clipboard.copy(mc.level, Editor.selMin(), Editor.selMax());
			what = "the selection";
		} else {
			ctx.getSource().sendError(Component.literal("Select an area, or start a paste (Ctrl+V or /lab import), then run /lab materials."));
			return 0;
		}
		Materials.Result r = Materials.count(clip);
		long total = r.lines().stream().mapToLong(Materials.Line::count).sum();
		ctx.getSource().sendFeedback(Component.literal("Materials for " + what + ": " + total + " items"));
		for (Materials.Line l : r.lines()) {
			ctx.getSource().sendFeedback(Component.literal("  " + Materials.name(l.item()) + " × " + l.count() + "  =  " + Materials.describe(l.item(), l.count())));
		}
		if (r.skipped() > 0) ctx.getSource().sendFeedback(Component.literal("  (+" + r.skipped() + " blocks with no item, like water or lava)"));
		return 1;
	}

	private static int list(CommandContext<FabricClientCommandSource> ctx) {
		var files = SchematicFiles.list();
		if (files.isEmpty()) {
			ctx.getSource().sendFeedback(Component.literal("No schematics yet. Save one with /lab export <name>."));
		} else {
			ctx.getSource().sendFeedback(Component.literal(files.size() + " schematics: " + String.join(", ", files)));
		}
		return files.size();
	}
}
