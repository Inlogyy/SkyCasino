package skycasino.core;


import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import skycasino.dice.roll.RollManager;
import skycasino.jerry.anim.RouletteManager;

/**
 * The mod's two keybinds, shared by both halves.
 * <p>
 * Deliberately one skip key rather than one per feature: only one animation can
 * be on screen at a time, so two separate keys would just be two things to
 * remember. Defaults to X - the Jerry half previously used Enter, which is a
 * poor default because it opens chat.
 */
public final class SkyCasinoKeys {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(SkyCasino.id("main"));

	public static final KeyMapping SKIP =
			new KeyMapping("key.skycasino.skip", InputConstants.KEY_X, CATEGORY);

	/** Unbound by default so it cannot clash; /skycasino opens the same screen. */
	public static final KeyMapping SETTINGS =
			new KeyMapping("key.skycasino.settings", InputConstants.UNKNOWN.getValue(), CATEGORY);

	private SkyCasinoKeys() {
	}

	public static void register() {
		KeyMappingHelper.registerKeyMapping(SKIP);
		KeyMappingHelper.registerKeyMapping(SETTINGS);
	}

	/** Called every client tick. */
	public static void handleInput(Minecraft client) {
		while (SKIP.consumeClick()) {
			skipEverything();
		}

		while (SETTINGS.consumeClick()) {
			client.gui.setScreen(new SkyCasinoSettingsScreen(null));
		}
	}

	/**
	 * Skips whichever animation is running. Both are asked because only one can
	 * be active, and neither can change the result it is showing.
	 */
	public static void skipEverything() {
		RouletteManager.requestSkip();
		RollManager.get().skip();
	}

	public static String skipKeyName() {
		return SKIP.getTranslatedKeyMessage().getString();
	}
}
