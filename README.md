# Redstone Lab

A CAD-style design space for redstone and farm builds in Minecraft **26.2** (Fabric), for singleplayer creative worlds.

Milestone 1: free cam, work plane, place and remove from anywhere, selections, copy / cut / paste with a hologram preview, grab and nudge, rotation, fill, undo and redo.

Milestone 2: save and load `.litematic` (Litematica) files.

## Install

1. Install Fabric Loader for 26.2 and Fabric API `0.161.2+26.2` or newer.
2. Download the latest jar from this repo's **Actions** tab (newest green run → `redstone-lab-jar`), unzip it, and put `redstone-lab-x.y.z.jar` in your `mods` folder.
3. Open a singleplayer creative world.

## The header bar

In free cam two rows run across the top. Top row: tools (Place, Select, Probe), Import, Paste, Undo / Redo, Run controls, power overlay, settings, Exit. Second row: what the current tool can do (Select: Copy, Cut, Fill, Clear, Biome, Materials, Export; Paste: Place, Hold still, Rotate, Mirror, Materials, Cancel; Probe: Drop counter, Clear probes). There are no chat commands. **Hold Alt** to get a mouse cursor and click it; hovering a button says what it does and its key. Let go of Alt to fly again.

## Controls (all rebindable under Controls → Redstone Lab)

| Key | Action |
|---|---|
| C | Free cam on / off |
| WASD, Space, Shift | Move camera (your normal movement keys) |
| Ctrl (sprint key) | Move 4× faster |
| Mouse wheel, 1–9 | Pick a hotbar slot (the lab shows its own hotbar in free cam) |
| Ctrl + wheel, `=` / `-` | Camera speed |
| PgUp / PgDn | Work plane up / down (or nudge a selection or paste) |
| N | Place tool: right click places the held block, left click removes |
| B | Select tool: left click sets corner 1 (red), right click corner 2 (blue), like Litematica |
| Alt + scroll | Move the last corner you set (or the paste) one block toward where you look, up/down included; scroll down moves it back |
| R / Shift+R | Rotate the held block's facing, the block under the cursor, or the paste |
| V | Flip top / bottom half (slabs, stairs, trapdoors) |
| Ctrl+C / Ctrl+X | Copy / cut the selection |
| Ctrl+V | Paste: a hologram follows the cursor |
| G | Grab the paste so it stays put |
| Arrow keys | Nudge the paste or selection 1 block (relative to where you look) |
| M | Mirror the paste |
| Enter or right click | Place the paste |
| Backspace | Cancel paste / clear selection |
| K | Fill the selection with the held block |
| Delete | Clear all blocks in the selection |
| Ctrl+Z / Ctrl+Y | Undo / redo |

Edits don't trigger neighbour updates, so sand stays floating and redstone doesn't fire when you place things, like Edit mode in the design.

## Edit and Run

Free cam on = **Edit**: the world's time is frozen (vanilla tick freeze), so nothing falls, flows or fires while you build.

| Key | Action |
|---|---|
| U | **Run**: snapshot the lab area, then let time run. U again: stop and put everything back |
| , | Pause / resume |
| . | Step one tick (pauses first) |
| ] / [ | Faster / slower: 1×, 10×, 100×, max |
| Y | Keep in design: the block you look at keeps its new state after the run |

The lab area is your selection plus 4 blocks around it, or 32 blocks around you when nothing is selected (red outline).
Run is a time save: stopping puts back every block that changed anywhere during the run (levers, lamps, pistons, crops, water), every container's contents, and removes every item and mob that appeared during it. Only blocks you marked "keep" stay as they are.
You can switch to player mode (C) during a run to walk around and flick levers. Closing the world mid-run reverts first.

## Probes and Run stats

Look at a chest, hopper, barrel or dispenser and press **O** to put a probe on it (orange marker). During a run, every probe counts what goes in and out, once per game tick.
The **Run stats** panel shows, per probe: items in and out per hour (game time), how full it is, when it will be full, and how often it was completely full (backed up). The numbers stay after the run until the next one. **Clear probes** in the Probe row removes them all.

## Files

Files go in `.minecraft/schematics`, the same folder Litematica uses, so both mods see each other's files.
**Export…** (Select tool row, needs a selection) saves it as a `.litematic`; **Import…** (top row) picks a file and starts a paste.

## Using blocks in free cam

Right click works like creative: on a chest, lever, button, repeater, trapdoor or door it **uses** the block (chests open even though your body is far away). Hold **Ctrl** while right clicking to place your block against it instead.

## Infinite sources

Open any container (chest, barrel, hopper, dispenser, dropper, shulker box...) holding exactly **one single item** and click **Infinite source** (just above the container window). Two items, even of the same kind, won't work. Every slot then stays full of that item, double chests included: infinite bone meal, fuel, anything. Click again to turn it off. Sources have a green outline and an ∞ label.

## Biome zones

Select an area and click **Biome…** in the Select row, then pick a biome (type to search). Minecraft keeps biomes in 4×4×4 cells, so the zone snaps outwards to that grid. The status panel shows the biome under the cursor.

## Materials list

**Materials…** (Select row, or Paste row) lists the items you need to build the selection or the current paste, with stacks and shulker boxes.

## Power overlay and tick stepping

**I** toggles the power overlay around you (12 blocks sideways, 8 up and down): redstone dust shows its signal strength, powered blocks are tinted red, and switched-on parts (repeaters, comparators, lamps, pistons, trapdoors, observers) get an orange outline.
When you step a paused run (period), every block that changed during that step gets a **yellow outline** until the next step.

## Drop counter

With a selection, press **O** while not looking at a container: the selection becomes a drop counter. During a run it counts items that land in it (per item, per hour), shown in Run stats. Handy for water streams and collection areas.

## Panel size

**⚙** in the top row: **Panel size** makes the lab's panels and text smaller or bigger without touching Minecraft's GUI scale (saved in `config/redstonelab.properties`).

## Building in free cam

Placing works like by hand: Minecraft's own placement decides, so torches stick to walls, stairs and slabs follow where you aim and doors place both halves. Right click uses chests, levers and repeaters; Ctrl + right click always places. Hold a mouse button to keep placing or removing (every 4 ticks, like creative). Middle click picks the block under the cursor. Press R to choose a facing yourself; click "Facing" in the Place row to go back to auto.

**The work plane** is where blocks go when the cursor points at empty air, so you can build mid-air on superflat. A real block under the cursor always wins when it is about as close as the plane. The plane follows the last block you placed. Alt + scroll moves it like Litematica's mover: toward where you look (looking down, scroll up moves it down). Plane ▲ / ▼ and PgUp / PgDn always move it straight up or down; "Plane to feet" resets it.

**Biomes**: select an area, Biome…, pick one: it is painted (snapped to Minecraft's 4×4×4 biome cells) with no box left behind. Ctrl+Z puts the old biomes back, Ctrl+Y paints again.

## Warp: hours of AFK in minutes

**Warp…** in the header bar runs the farm flat out until a set amount of AFK time has passed (10 min, 1 h, 8 h, 24 h, 3 or 7 days), then pauses and leaves the rates in Run stats. The run bar shows progress, the real speed reached and the time left.

Above 1× the lab cuts work a farm doesn't need: no autosave (vanilla saves every 6000 ticks, which at 3000× is every 2 seconds), only chunks around the run area tick, drop counters delete what they have counted, and the screen drops to 15 FPS. Each can be turned off in Settings → Run & tools. The real speed depends on your PC and the farm.

## Settings

The gear button opens the settings, in pages like Litematica's: General, Free cam (normal, fast with Sprint, slow with Tab), Building, Run & tools, Colors (every outline and overlay, as hex AARRGGBB), Panels (size and colours of the bar and panels) and Hotkeys (click to rebind, right click to unbind, red = clash). Every row has a reset button; the search box looks through all pages.

## Familiar from other mods

Where a feature already exists in a popular mod, Redstone Lab copies how it behaves so it feels the same:

| Feature | Works like |
|---|---|
| Free cam (fly the camera, body stays put) | Freecam mod / Tweakeroo free camera |
| Selection box, red/blue corners, Alt + scroll to move a corner or the paste | Litematica area selection |
| Paste ghost (translucent blocks, blue overlay), material list, `.litematic` files | Litematica schematic placement |
| Copy, cut, paste, fill, clear, undo/redo, rotate/mirror the clipboard | WorldEdit / Axiom |
| Rotate a block before placing it | Axiom / Tweakeroo flexible placement |
| Freeze, step one tick, speed up | Vanilla `/tick freeze`, `/tick step`, `/tick rate`, `/tick sprint` |
| Probes and the drop counter (items per hour) | Carpet hopper counters |
| Biome zones | Vanilla `/fillbiome` |

Redstone Lab's own: Run with full revert, infinite sources, power overlay, step outline, the header bar.

## Compatibility

Almost no mixins: the mod uses Fabric API events, plus one optional mixin that hides your hand in free cam. If another mod changes that same spot, the game still starts; only the hand stays visible.
Ctrl+C and Ctrl+V follow whatever you bind free cam and flip to (Ctrl + that key). Chest contents and other block entity data are not copied yet.

## License

Redstone Lab is licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0). See `COPYING.LESSER`, which builds on the GNU GPL v3 in `COPYING`.
