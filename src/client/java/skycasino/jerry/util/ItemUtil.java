package skycasino.jerry.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;

/** Reads SkyBlock item data from item components. */
public final class ItemUtil {
	private ItemUtil() {
	}

	public static @Nullable CompoundTag customData(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? null : data.copyTag();
	}

	/**
	 * The SkyBlock item id. Modern Hypixel stores it at the top level of {@code minecraft:custom_data};
	 * the legacy {@code ExtraAttributes.id} location is checked as a fallback.
	 */
	public static @Nullable String skyblockId(ItemStack stack) {
		CompoundTag tag = customData(stack);
		if (tag == null) {
			return null;
		}
		Optional<String> id = tag.getString("id");
		if (id.isPresent()) {
			return id.get();
		}
		return tag.getCompound("ExtraAttributes").flatMap(extra -> extra.getString("id")).orElse(null);
	}

	public static List<Component> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		return lore == null ? List.of() : lore.lines();
	}

	public static List<String> plainLore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		for (Component line : lore(stack)) {
			out.add(TextUtil.plain(line));
		}
		return out;
	}

	public static String itemTypeId(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	/** Exact, complete serialization of the stack (all components), for diagnostics. */
	public static String json(ItemStack stack) {
		if (stack.isEmpty()) {
			return "EMPTY";
		}
		RegistryAccess access = TextUtil.registryAccess();
		if (access == null) {
			return "<no registry access>";
		}
		return ItemStack.CODEC.encodeStart(access.createSerializationContext(JsonOps.INSTANCE), stack)
				.result()
				.map(JsonElement::toString)
				.orElse("<unencodable>");
	}
}
