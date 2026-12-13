package skycasino.dice.config;

import java.util.function.DoubleConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import skycasino.core.ScreenPanel;
import skycasino.dice.command.DiceCommands;
import skycasino.dice.detect.SkyBlockContext;

/** The Dice tab of the settings window. */
public final class DiceSettingsPanel extends ScreenPanel {
	private static final int ROW_HEIGHT = 24;
	private static final int COLUMN_WIDTH = 150;
	private static final int COLUMN_GAP = 10;

	@Override
	public void build() {
		DiceConfig config = ConfigManager.get();

		int totalWidth = COLUMN_WIDTH * 2 + COLUMN_GAP;
		int left = (width - totalWidth) / 2;
		int rightColumn = left + COLUMN_WIDTH + COLUMN_GAP;

		// --- left column: behaviour ---
		int y = top;

		addToggle(left, y, "Enabled", config.enabled, value -> config.enabled = value);
		y += ROW_HEIGHT;

		addToggle(left, y, "Archfiend Dice", config.showArchfiendDice,
				value -> config.showArchfiendDice = value);
		y += ROW_HEIGHT;

		addToggle(left, y, "High Class Dice", config.showHighClassArchfiendDice,
				value -> config.showHighClassArchfiendDice = value);
		y += ROW_HEIGHT;

		addToggle(left, y, "Announce to /pc", config.announceEnabled,
				value -> config.announceEnabled = value);
		y += ROW_HEIGHT;

		add(Button.builder(styleLabel(config), button -> {
			config.animationStyle = config.animationStyle.next();
			button.setMessage(styleLabel(config));
		}).bounds(left, y, COLUMN_WIDTH, 20).build());
		y += ROW_HEIGHT;

		add(Button.builder(themeLabel(config), button -> {
			config.cabinetTheme = config.cabinetTheme.next();
			button.setMessage(themeLabel(config));
		}).bounds(left, y, COLUMN_WIDTH, 20).build());
		y += ROW_HEIGHT;

		add(Button.builder(Component.literal("Preview animation"), button -> previewAnimation())
				.bounds(left, y, COLUMN_WIDTH, 20).build());
		y += ROW_HEIGHT;

		addSlider(left, y, "Give up after", config.resultTimeoutMs / 1000, 1, 60, "s",
				value -> config.resultTimeoutMs = (int) value * 1000);

		// --- right column: numbers ---
		y = top;

		addSlider(rightColumn, y, "Duration", config.animationDurationMs, 400, 8000, "ms",
				value -> config.animationDurationMs = (int) value);
		y += ROW_HEIGHT;

		addSlider(rightColumn, y, "Result delay", config.postResultDelayMs, 0, 3000, "ms",
				value -> config.postResultDelayMs = (int) value);
		y += ROW_HEIGHT;

		addSlider(rightColumn, y, "Volume", Math.round(config.soundVolume * 100), 0, 100, "%",
				value -> config.soundVolume = (float) (value / 100.0));
		y += ROW_HEIGHT;

		addSlider(rightColumn, y, "Position X", config.posX, -400, 400, "",
				value -> config.posX = (int) value);
		y += ROW_HEIGHT;

		addSlider(rightColumn, y, "Position Y", config.posY, -400, 400, "",
				value -> config.posY = (int) value);
		y += ROW_HEIGHT;

		addSlider(rightColumn, y, "Scale", Math.round(config.scale * 100), 25, 400, "%",
				value -> config.scale = (float) (value / 100.0));
		y += ROW_HEIGHT;

		// The announce templates keep their own screen: three long text fields
		// would not fit alongside everything else.
		add(Button.builder(Component.literal("Announce messages..."), button -> {
			ConfigManager.save();
			Minecraft.getInstance().gui.setScreen(new AnnounceScreen(host));
		}).bounds(rightColumn, y, COLUMN_WIDTH, 20).build());
	}

	private void addToggle(int x, int y, String label, boolean initial, BooleanSetter setter) {
		// State is held here rather than read back out of the button label, so
		// the toggle cannot break if the wording ever changes.
		boolean[] state = { initial };

		add(Button.builder(toggleLabel(label, initial), button -> {
			state[0] = !state[0];
			setter.set(state[0]);
			button.setMessage(toggleLabel(label, state[0]));
		}).bounds(x, y, COLUMN_WIDTH, 20).build());
	}

	private static Component toggleLabel(String label, boolean value) {
		return Component.literal(label + ": " + (value ? "ON" : "OFF"));
	}

	private void addSlider(int x, int y, String label, double current, double min, double max,
			String suffix, DoubleConsumer setter) {
		add(new ValueSlider(x, y, COLUMN_WIDTH, label, current, min, max, suffix, setter));
	}

	/** Runs the animation locally so settings can be judged without rolling. */
	private void previewAnimation() {
		ConfigManager.save();
		SkyBlockContext.setTestModeOverride(true);
		DiceCommands.simulate(4);
		host.onClose();
	}

	private static Component styleLabel(DiceConfig config) {
		return Component.literal("Style: " + config.animationStyle.displayName());
	}

	private static Component themeLabel(DiceConfig config) {
		return Component.literal("Theme: " + config.cabinetTheme.displayName());
	}

	@Override
	public void onClose() {
		ConfigManager.get().sanitise();
		ConfigManager.save();
	}

	@FunctionalInterface
	private interface BooleanSetter {
		void set(boolean value);
	}

	/** Slider over an arbitrary numeric range, shown with its unit. */
	private static class ValueSlider extends AbstractSliderButton {
		private final String label;
		private final double min;
		private final double max;
		private final String suffix;
		private final DoubleConsumer setter;

		ValueSlider(int x, int y, int width, String label, double current, double min, double max,
				String suffix, DoubleConsumer setter) {
			super(x, y, width, 20, Component.empty(), (current - min) / (max - min));
			this.label = label;
			this.min = min;
			this.max = max;
			this.suffix = suffix;
			this.setter = setter;
			updateMessage();
		}

		private long actual() {
			return Math.round(min + (max - min) * this.value);
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(label + ": " + actual() + suffix));
		}

		@Override
		protected void applyValue() {
			setter.accept(actual());
		}
	}
}
