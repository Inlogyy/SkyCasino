package skycasino.jerry.test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicIntegerArray;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Singleplayer stand-in for Hypixel's "Open a Jerry Box" menu, modelled on a real capture: read-only slots (clicks never
 * move items), the box in slot 22 with "Click to open!", "It's rolling..." while animating, then either a chat claim
 * (what the capture showed) or a "Click to claim!" result item (what the user's screenshots showed). Counts clicks per
 * slot so tests can prove the mod clicked only the right slot. Test-only; never shipped.
 */
public final class FakeJerryMenu extends ChestMenu {
	public static final int BOX_SLOT = 22;
	public final AtomicIntegerArray clicks;

	public FakeJerryMenu(int id, Inventory inventory, SimpleContainer container, AtomicIntegerArray clicks) {
		super(MenuType.GENERIC_9x6, id, inventory, container, 6);
		this.clicks = clicks;
	}

	@Override
	public void clicked(int slotIndex, int buttonNum, ContainerInput input, Player player) {
		if (slotIndex >= 0 && slotIndex < clicks.length()) {
			clicks.incrementAndGet(slotIndex);
		}
		// Read-only: nothing moves. The server re-syncs the client's predicted pickup.
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slotIndex) {
		return ItemStack.EMPTY;
	}

	/** Real layout: black panes everywhere, the box in slot 22, "Close" barrier in slot 49. */
	public static void fill(SimpleContainer container, String color) {
		for (int i = 0; i < 54; i++) {
			container.setItem(i, named(Items.GLASS_PANE, "", ChatFormatting.GRAY, List.of()));
		}
		container.setItem(49, named(Items.BARRIER, "Close", ChatFormatting.RED, List.of()));
		container.setItem(BOX_SLOT, named(Items.PLAYER_HEAD, color + " Jerry Box", ChatFormatting.GREEN, List.of(
				Component.literal("Consume a jerry box to obtain a"), Component.literal("random reward!"), Component.empty(),
				Component.literal("Rarer boxes hold more coins and"), Component.literal("Skill XP, but all have the same"),
				Component.literal("chances for items!"), Component.empty(), Component.literal("Click to open!").withStyle(ChatFormatting.YELLOW))));
	}

	public static ItemStack rolling(String color) {
		return named(Items.PLAYER_HEAD, color + " Jerry Box", ChatFormatting.GREEN, List.of(Component.literal("It's rolling...")));
	}

	public static ItemStack named(Item item, String name, ChatFormatting color, List<Component> lore) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(color));
		if (!lore.isEmpty()) {
			stack.set(DataComponents.LORE, new ItemLore(lore));
		}
		return stack;
	}

	/** A result item in the screenshot format, e.g. result(GOLD_BLOCK, "Golden", "coins", List.of("Amount: 1,000,000")). */
	public static ItemStack result(Item item, String color, String found, List<String> body) {
		ArrayList<Component> lore = new ArrayList<>();
		lore.add(Component.literal("You found ").withStyle(ChatFormatting.GRAY).append(Component.literal(found).withStyle(ChatFormatting.GOLD))
				.append(Component.literal("!").withStyle(ChatFormatting.GRAY)));
		lore.add(Component.empty());
		for (String line : body) {
			lore.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
		}
		lore.add(Component.empty());
		lore.add(Component.literal("Click to claim!").withStyle(ChatFormatting.YELLOW));
		return named(item, color + " Jerry Box", ChatFormatting.GOLD, lore);
	}

	/** Clicks on every slot except {@code allowed}. */
	public static int clicksElsewhere(AtomicIntegerArray clicks, int allowed) {
		int total = 0;
		for (int i = 0; i < clicks.length(); i++) {
			if (i != allowed) {
				total += clicks.get(i);
			}
		}
		return total;
	}
}
