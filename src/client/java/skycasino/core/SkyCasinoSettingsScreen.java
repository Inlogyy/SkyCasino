package skycasino.core;

import org.jetbrains.annotations.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import skycasino.dice.config.DiceSettingsPanel;
import skycasino.jerry.config.JerrySettingsPanel;

/**
 * All of the mod's settings in one window: what both halves share, then a tab
 * each for the slot machine and the prize wheel.
 */
public class SkyCasinoSettingsScreen extends TabbedScreen {
	@Nullable
	private GeneralSettingsPanel general;

	private boolean awaitingSkipKey;

	public SkyCasinoSettingsScreen(@Nullable Screen parent) {
		super(Component.literal("SkyCasino Settings"), parent);
	}

	@Override
	protected String[] tabs() {
		return new String[] { "General", "Dice", "Jerry Box" };
	}

	@Override
	protected ScreenPanel panelFor(int index) {
		general = null;

		return switch (index) {
			case 0 -> {
				general = new GeneralSettingsPanel();
				yield general;
			}
			case 1 -> new DiceSettingsPanel();
			default -> new JerrySettingsPanel();
		};
	}

	/** The General tab asks for this when its skip-key button is pressed. */
	void beginSkipKeyRebind() {
		awaitingSkipKey = true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (awaitingSkipKey) {
			// Escape clears the binding, matching the vanilla Controls screen.
			InputConstants.Key bound = event.key() == InputConstants.KEY_ESCAPE
					? InputConstants.UNKNOWN
					: InputConstants.Type.KEYBOARD.getOrCreate(event.key());

			SkyCasinoKeys.SKIP.setKey(bound);
			KeyMapping.resetMapping();
			Minecraft.getInstance().options.save();

			awaitingSkipKey = false;

			if (general != null) {
				general.refreshSkipKeyLabel();
			}

			return true;
		}

		return super.keyPressed(event);
	}
}
