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
 *   /lab export litematic <name>   save the selection for Litematica
 *   /lab export schem <name>       save the selection for WorldEdit / Sponge
 *   /lab import <file>             load a file into the paste hologram
 *   /lab list                      list files in .minecraft/schematics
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
				.then(literal("export")
						.then(literal("litematic").then(argument("name", StringArgumentType.greedyString())
								.executes(ctx -> export(ctx, SchematicFiles.Format.LITEMATIC))))
						.then(literal("schem").then(argument("name", StringArgumentType.greedyString())
								.executes(ctx -> export(ctx, SchematicFiles.Format.SCHEM)))))
				.then(literal("import").then(argument("file", StringArgumentType.greedyString()).suggests(FILES)
						.executes(LabCommands::importFile)))
				.then(literal("list").executes(LabCommands::list)));
	}

	private static int export(CommandContext<FabricClientCommandSource> ctx, SchematicFiles.Format format) {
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
			Path file = SchematicFiles.save(clip, name, format);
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

	private static int list(CommandContext<FabricClientCommandSource> ctx) {
		var files = SchematicFiles.list();
		if (files.isEmpty()) {
			ctx.getSource().sendFeedback(Component.literal("No schematics yet. Save one with /lab export litematic <name>."));
		} else {
			ctx.getSource().sendFeedback(Component.literal(files.size() + " schematics: " + String.join(", ", files)));
		}
		return files.size();
	}
}
