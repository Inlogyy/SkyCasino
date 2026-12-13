package skycasino.dice.detect;

import java.util.Locale;
import java.util.Optional;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Identifies a SkyBlock dice from a held item.
 * <p>
 * Hypixel ships its item metadata in the vanilla {@code custom_data} component
 * as the historical {@code ExtraAttributes} compound, so the internal id is the
 * reliable signal. Display name matching is only a fallback for the case where
 * that data is missing.
 */
public final class DiceItemDetector {
	private static final String EXTRA_ATTRIBUTES = "ExtraAttributes";
	private static final String ID_KEY = "id";

	private DiceItemDetector() {
	}

	/** @return the dice this stack is, if it is a supported dice at all */
	public static Optional<DiceType> identify(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return Optional.empty();
		}

		String skyblockId = readSkyblockId(stack);

		if (!skyblockId.isEmpty()) {
			for (DiceType type : DiceType.active()) {
				if (type.skyblockId().equalsIgnoreCase(skyblockId)) {
					return Optional.of(type);
				}
			}

			// The item declared an id and it wasn't a dice we support. Trust
			// that over the display name rather than falling through.
			return Optional.empty();
		}

		return identifyByName(stack);
	}

	/** Reads ExtraAttributes.id, or an empty string if it isn't present. */
	public static String readSkyblockId(ItemStack stack) {
		CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		CompoundTag tag = customData.copyTag();
		return tag.getCompoundOrEmpty(EXTRA_ATTRIBUTES).getStringOr(ID_KEY, "");
	}

	private static Optional<DiceType> identifyByName(ItemStack stack) {
		String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);

		if (name.isEmpty()) {
			return Optional.empty();
		}

		// Checked longest-fragment-first so "High Class Archfiend Dice" can
		// never be mistaken for a plain "Archfiend Dice".
		DiceType best = null;

		for (DiceType type : DiceType.active()) {
			String fragment = type.displayNameFragment().toLowerCase(Locale.ROOT);

			if (name.contains(fragment)
					&& (best == null || fragment.length() > best.displayNameFragment().length())) {
				best = type;
			}
		}

		return Optional.ofNullable(best);
	}
}
