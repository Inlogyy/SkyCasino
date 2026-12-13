package skycasino.core;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import skycasino.dice.stats.DiceStatsPanel;
import skycasino.jerry.stats.JerryStatsPanel;

/**
 * Statistics for both halves in one window, a tab each.
 * <p>
 * Dice faces and Jerry rewards are very different shapes of data, so each tab
 * draws its own rather than trying to share a layout.
 */
public class SkyCasinoStatsScreen extends TabbedScreen {
	public SkyCasinoStatsScreen(@Nullable Screen parent) {
		super(Component.literal("SkyCasino Statistics"), parent);
	}

	@Override
	protected String[] tabs() {
		return new String[] { "Dice", "Jerry Box" };
	}

	@Override
	protected ScreenPanel panelFor(int index) {
		return index == 0 ? new DiceStatsPanel() : new JerryStatsPanel();
	}
}
