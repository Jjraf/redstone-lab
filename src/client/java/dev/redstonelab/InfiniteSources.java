package dev.redstonelab;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;

import net.fabricmc.fabric.api.client.screen.v1.Screens;

/**
 * Infinite source containers: open any container (chest, barrel, hopper, dispenser, dropper, shulker box...) holding exactly one single item,
 * click "Infinite source", and from then on every slot stays full of that item. Double chests fill both halves.
 */
public final class InfiniteSources {
	private InfiniteSources() {
	}

	/** Container position -> the item it keeps full of. */
	private static final Map<BlockPos, Item> sources = new ConcurrentHashMap<>();
	private static @Nullable BlockPos lastOpened;
	private static long lastOpenedAt;

	public static Map<BlockPos, Item> all() {
		return sources;
	}

	public static boolean isSource(BlockPos pos) {
		return sources.containsKey(pos);
	}

	public static void set(BlockPos pos, Item item) {
		sources.put(pos.immutable(), item);
	}

	public static void remove(BlockPos pos) {
		sources.remove(pos);
	}

	public static void clear() {
		sources.clear();
	}

	/** Remembers which container was just opened, so its screen knows which block it belongs to. */
	public static void noteOpened(BlockPos pos) {
		lastOpened = pos.immutable();
		lastOpenedAt = System.currentTimeMillis();
	}

	/** Adds the "Infinite source" button to container screens opened from a block. */
	public static void onScreenInit(Minecraft mc, Screen screen, int width, int height) {
		if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.level == null) return;
		BlockPos pos = null;
		if (lastOpened != null && System.currentTimeMillis() - lastOpenedAt < 3000) pos = lastOpened;
		// Fallback: the container block under the crosshair (player mode), for anything opened without us seeing the click.
		if (pos == null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr) pos = bhr.getBlockPos();
		if (pos == null || !(mc.level.getBlockEntity(pos) instanceof Container)) return;

		Button[] holder = new Button[1];
		BlockPos at = pos;
		holder[0] = Button.builder(label(pos), b -> toggle(mc, acs, at, holder[0]))
				.bounds(width / 2 - 80, Math.max(4, height / 2 - 111 - 24), 160, 20)
				.build();
		Screens.getWidgets(screen).add(holder[0]);
		// While it's open, remember a lone item seen in it: a hopper below may take it before you click (player mode
		// doesn't freeze time).
		recentItem = null;
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterTick(screen).register(s -> {
			Item lone = loneItem(acs);
			if (lone != null) {
				recentItem = lone;
				recentAt = System.currentTimeMillis();
			}
		});
	}

	private static @Nullable Item recentItem;
	private static long recentAt;

	/** The item when the container holds exactly one single item, else null. */
	private static @Nullable Item loneItem(AbstractContainerScreen<?> screen) {
		int total = 0;
		Item item = null;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack st = slot.getItem();
			if (st.isEmpty()) continue;
			total += st.getCount();
			item = st.getItem();
		}
		return total == 1 ? item : null;
	}

	private static Component label(BlockPos pos) {
		return Component.literal(isSource(pos) ? "Infinite source: ON" : "Infinite source: off");
	}

	private static void toggle(Minecraft mc, AbstractContainerScreen<?> screen, BlockPos pos, Button button) {
		if (isSource(pos)) {
			remove(pos);
			LabHud.toast("Infinite source off");
		} else {
			// Exactly one single item in the whole container: not two, not a stack, nothing else.
			int total = 0;
			Item item = null;
			List<Slot> slots = screen.getMenu().slots;
			for (Slot slot : slots) {
				if (slot.container instanceof Inventory) continue;
				ItemStack s = slot.getItem();
				if (s.isEmpty()) continue;
				total += s.getCount();
				item = s.getItem();
			}
			if (total == 0 && recentItem != null && System.currentTimeMillis() - recentAt < 5000) {
				// It was there a moment ago and a hopper took it: that's the item meant.
				total = 1;
				item = recentItem;
			}
			if (total != 1 || item == null) {
				// Said on the button itself: a message on the HUD would be hidden behind the container screen.
				button.setMessage(Component.literal(total == 0 ? "Put 1 item in first" : "Needs exactly 1 item (has " + total + ")").withColor(0xFFFF8A80));
				long until = System.currentTimeMillis() + 2000;
				net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterTick(screen).register(s -> {
					if (until > 0 && System.currentTimeMillis() > until && !button.getMessage().getString().startsWith("Infinite")) button.setMessage(label(pos));
				});
				return;
			}
			set(pos, item);
			LabHud.toast("Infinite " + new ItemStack(item).getHoverName().getString());
		}
		button.setMessage(label(pos));
	}

	/** Server tick: top every source back up to full stacks of its item. */
	public static void serverTick(MinecraftServer server) {
		if (sources.isEmpty()) return;
		ServerLevel level = server.getLevel(RunMode.dimension());
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) level = server.getLevel(mc.level.dimension());
		if (level == null) return;
		for (Map.Entry<BlockPos, Item> e : sources.entrySet()) {
			BlockPos pos = e.getKey();
			if (!level.isLoaded(pos)) continue;
			BlockEntity be = level.getBlockEntity(pos);
			if (!(be instanceof Container c)) {
				sources.remove(pos);
				continue;
			}
			fill(c, e.getValue());
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof ChestBlock && state.hasProperty(BlockStateProperties.CHEST_TYPE)
					&& state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) {
				Direction d = ChestBlock.getConnectedDirection(state);
				if (level.getBlockEntity(pos.relative(d)) instanceof Container other) fill(other, e.getValue());
			}
		}
	}

	private static void fill(Container c, Item item) {
		ItemStack full = new ItemStack(item);
		int max = full.getMaxStackSize();
		boolean changed = false;
		for (int i = 0; i < c.getContainerSize(); i++) {
			ItemStack s = c.getItem(i);
			if (s.isEmpty() || (s.is(item) && s.getCount() < max)) {
				c.setItem(i, new ItemStack(item, max));
				changed = true;
			} else if (!s.is(item)) {
				// Something else got in (a hopper pushed it): leave it, so nothing is lost.
			}
		}
		if (changed) c.setChanged();
	}
}
