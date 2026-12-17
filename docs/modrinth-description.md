Redstone Lab is a client-side Fabric mod for designing and testing redstone farms in singleplayer creative.

Build a farm, run it, read the rates, change something and run it again. When you stop a run, the world goes back to exactly how it was before, so every test starts from the same state.

## Features

**Building**
- Free cam with a hotbar. Placing works like by hand: wall torches, stair halves, doors and beds behave as normal.
- Work plane for building in mid-air on superflat.
- Choose a block's facing before placing it, or leave it to where you aim.
- Hold to keep placing or removing, middle click to pick a block, undo and redo.

**Editing**
- Selection box with Litematica-style corners. Alt + scroll moves a corner or the paste toward where you look.
- Copy, cut, paste, fill and clear. A paste shows as a see-through preview before you place it.
- Copies keep container contents, running clocks and infinite sources.
- Material list for a selection or a paste.
- Import and export `.litematic` files from the same `schematics` folder Litematica uses, with subfolders.

**Testing**
- Edit freezes time. Run starts the farm and saves the world. Stop puts every block, container and entity back.
- Pause, step one tick (changed blocks are outlined) and speed up to 10x, 100x or as fast as your PC can go.
- Warp: simulate hours or days of AFK time in minutes, then pause and show the rates.
- Probes on containers and drop counters on areas, with items per hour.
- Infinite sources: any container with exactly one item keeps refilling with it.
- Power overlay showing signal strength and powered blocks.
- Paint biomes onto a selection, with undo.

All of it is in buttons and rebindable keys. There are no chat commands. Settings has pages for free cam speeds, building, run options, colours and hotkeys.

## Requirements
- Minecraft 26.2
- Fabric Loader
- Fabric API

## Notes
- Singleplayer only. Run, warp and the editing tools work on the built-in server and do nothing on multiplayer servers.
- Works alongside Litematica. Schematics go both ways.
- Warp speed depends on your PC and the farm. The run bar shows the real speed reached.
