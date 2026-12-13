package skycasino.jerry.config;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.Component;
import skycasino.core.ScreenPanel;
import skycasino.core.SkyCasinoKeys;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.icons.RewardIcons;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;

/** The Jerry Box tab of the settings window. */
public final class JerrySettingsPanel extends ScreenPanel {
	private static final Map<JerryBoxType, Integer> previewIndex = new EnumMap<>(JerryBoxType.class);

	private static final int COL_W = 150;
	private static final int GAP = 8;
	private static final int ROW = 24;

	@Override
	public void build() {
		RouletteConfig c = RouletteConfig.get();
		int left = width / 2 - COL_W - GAP / 2;
		int right = width / 2 + GAP / 2;
		int y = top;

		// Left column: behaviour
		add(toggle(left, y, COL_W, "Enabled", c.enabled, v -> c.enabled = v));
		add(toggle(left, y + ROW, COL_W, "Auto-click the box", c.autoClick, v -> c.autoClick = v));
		add(new OptionSlider(left, y + ROW * 2, COL_W, "Slowdown", 2, 15,
				() -> c.slowdownSeconds, v -> c.slowdownSeconds = v,
				v -> String.format(Locale.US, "%.1fs", v), 0.5));
		add(new OptionSlider(left, y + ROW * 3, COL_W, "Result delay", 0, 3,
				() -> c.resultDelaySeconds, v -> c.resultDelaySeconds = v,
				v -> String.format(Locale.US, "%.1fs", v), 0.1));
		add(new OptionSlider(left, y + ROW * 4, COL_W, "Sound volume", 0, 1,
				() -> c.soundVolume, v -> c.soundVolume = v, v -> Math.round(v * 100) + "%", 0.05));
		add(toggle(left, y + ROW * 5, COL_W, "Capture logs", c.captureLogs, v -> c.captureLogs = v));

		// Right column: placement and boxes
		add(new OptionSlider(right, y, COL_W, "Position X", -0.5, 0.5,
				() -> c.positionX, v -> c.positionX = v, v -> Math.round(v * 100) + "%", 0.01));
		add(new OptionSlider(right, y + ROW, COL_W, "Position Y", -0.5, 0.5,
				() -> c.positionY, v -> c.positionY = v, v -> Math.round(v * 100) + "%", 0.01));
		add(new OptionSlider(right, y + ROW * 2, COL_W, "Scale", 0.4, 1.6,
				() -> c.scale, v -> c.scale = v, v -> Math.round(v * 100) + "%", 0.05));

		int half = (COL_W - 4) / 2;
		JerryBoxType[] boxes = JerryBoxType.values();

		for (int i = 0; i < boxes.length; i++) {
			JerryBoxType box = boxes[i];
			int bx = right + (i % 2) * (half + 4);
			int by = y + ROW * (3 + i / 2);
			add(toggle(bx, by, half, box.colorName(), c.isBoxEnabled(box), v -> c.setBoxEnabled(box, v)));
		}

		add(Button.builder(Component.literal("Reset position & scale"), b -> {
			c.positionX = 0;
			c.positionY = 0;
			c.scale = 1;
			RouletteConfig.save();
			rebuild();
		}).bounds(right, y + ROW * 5, COL_W, 20).build());

		// Preview row
		int previewY = y + ROW * 6 + 14;
		int previewW = (COL_W * 2 + GAP - 12) / 4;

		for (int i = 0; i < boxes.length; i++) {
			JerryBoxType box = boxes[i];
			add(Button.builder(Component.literal("Preview " + box.colorName()), b -> preview(box))
					.bounds(left + i * (previewW + 4), previewY, previewW, 20).build());
		}
	}

	private void preview(JerryBoxType box) {
		int index = previewIndex.getOrDefault(box, 0) % box.rewards().size();
		previewIndex.put(box, index + 1);
		Reward reward = box.rewards().get(index);

		onClose();
		host.onClose();

		if (client().player != null) {
			RouletteManager.startPreview(box, reward);
		}
	}

	@Override
	public void render(GuiGraphicsExtractor graphics) {
		int previewLabelY = top + ROW * 6 + 2;
		centred(graphics, "Previews cycle through each box's rewards (local demo only)",
				previewLabelY, 0xFFA0A0A0);
		centred(graphics, "Skip key: " + SkyCasinoKeys.skipKeyName() + "  (rebind on the General tab)",
				previewLabelY + 38, 0xFFA0A0A0);
		centred(graphics, "Custom icons: config/skycasino/icons/<reward>.png",
				previewLabelY + 50, 0xFF808080);
	}

	@Override
	public void onClose() {
		RouletteConfig.save();
		RewardIcons.reloadCustomTextures();
	}

	private static CycleButton<Boolean> toggle(int x, int y, int w, String label, boolean value,
			Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(value).create(x, y, w, 20, Component.literal(label),
				(button, v) -> {
					setter.accept(v);
					RouletteConfig.save();
				});
	}

	/** Slider over [min, max] with a step. */
	private static final class OptionSlider extends AbstractSliderButton {
		private final String label;
		private final double min;
		private final double max;
		private final double step;
		private final DoubleConsumer setter;
		private final DoubleFunction<String> format;

		OptionSlider(int x, int y, int w, String label, double min, double max, DoubleSupplier getter,
				DoubleConsumer setter, DoubleFunction<String> format, double step) {
			super(x, y, w, 20, Component.empty(), (getter.getAsDouble() - min) / (max - min));
			this.label = label;
			this.min = min;
			this.max = max;
			this.step = step;
			this.setter = setter;
			this.format = format;
			updateMessage();
		}

		private double actual() {
			double raw = min + value * (max - min);
			return Math.max(min, Math.min(max, Math.round(raw / step) * step));
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.literal(label + ": " + format.apply(actual())));
		}

		@Override
		protected void applyValue() {
			setter.accept(actual());
		}

		@Override
		public void onRelease(net.minecraft.client.input.MouseButtonEvent event) {
			super.onRelease(event);
			RouletteConfig.save();
		}
	}
}
