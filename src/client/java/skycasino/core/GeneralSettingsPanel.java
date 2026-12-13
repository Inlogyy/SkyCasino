package skycasino.core;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.config.DiceConfig;
import skycasino.jerry.config.RouletteConfig;

/** The General tab: what both halves share. */
public final class GeneralSettingsPanel extends ScreenPanel {
	private static final int ROW = 24;
	private static final int BUTTON_W = 220;

	/** Set by the host while it is waiting for a key to bind. */
	@Nullable
	private Button skipKeyButton;

	@Override
	public void build() {
		DiceConfig dice = ConfigManager.get();
		RouletteConfig jerry = RouletteConfig.get();

		int x = (width - BUTTON_W) / 2;
		int y = top + 10;

		boolean[] diceOn = { dice.enabled };
		add(Button.builder(toggle("Dice slot machine", diceOn[0]), button -> {
			diceOn[0] = !diceOn[0];
			dice.enabled = diceOn[0];
			ConfigManager.save();
			button.setMessage(toggle("Dice slot machine", diceOn[0]));
		}).bounds(x, y, BUTTON_W, 20).build());
		y += ROW;

		boolean[] jerryOn = { jerry.enabled };
		add(Button.builder(toggle("Jerry Box wheel", jerryOn[0]), button -> {
			jerryOn[0] = !jerryOn[0];
			jerry.enabled = jerryOn[0];
			RouletteConfig.save();
			button.setMessage(toggle("Jerry Box wheel", jerryOn[0]));
		}).bounds(x, y, BUTTON_W, 20).build());
		y += ROW;

		boolean[] autoClick = { jerry.autoClick };
		add(Button.builder(toggle("Jerry auto-click", autoClick[0]), button -> {
			autoClick[0] = !autoClick[0];
			jerry.autoClick = autoClick[0];
			RouletteConfig.save();
			button.setMessage(toggle("Jerry auto-click", autoClick[0]));
		}).bounds(x, y, BUTTON_W, 20).build());
		y += ROW;

		skipKeyButton = add(Button.builder(skipKeyLabel(), button -> {
			SkyCasinoSettingsScreen screen = (SkyCasinoSettingsScreen) host;
			screen.beginSkipKeyRebind();
			button.setMessage(Component.literal("Skip key: press a key..."));
		}).bounds(x, y, BUTTON_W, 20).build());
		y += ROW;

		add(Button.builder(Component.literal("Statistics"),
				button -> client().gui.setScreen(new SkyCasinoStatsScreen(host)))
				.bounds(x, y, BUTTON_W, 20).build());
	}

	/** Called by the host once a key has been captured. */
	void refreshSkipKeyLabel() {
		if (skipKeyButton != null) {
			skipKeyButton.setMessage(skipKeyLabel());
		}
	}

	private static Component skipKeyLabel() {
		return Component.literal("Skip key: " + SkyCasinoKeys.skipKeyName());
	}

	private static Component toggle(String label, boolean value) {
		return Component.literal(label + ": " + (value ? "ON" : "OFF"));
	}

	@Override
	public void render(GuiGraphicsExtractor graphics) {
		int y = top + 10 + ROW * 5 + 10;

		centred(graphics, "Jerry auto-click presses the box and claim slots for you.", y, 0xFFFFC46B);
		centred(graphics, "That is GUI automation on Hypixel - turn it off to click yourself.",
				y + 11, 0xFF8A90A0);
	}

	@Override
	public void onClose() {
		ConfigManager.save();
		RouletteConfig.save();
	}
}
