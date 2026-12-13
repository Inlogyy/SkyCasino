package skycasino.dice.stats;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import skycasino.core.ScreenPanel;
import skycasino.dice.detect.DiceType;
import skycasino.dice.render.Draw;
import skycasino.dice.render.Symbols;

/**
 * The Dice tab of the statistics window.
 * <p>
 * Each face is listed with the symbol the reels actually use for it, so the
 * breakdown reads the same way the machine does, and a bar scaled against the
 * most frequent face.
 */
public final class DiceStatsPanel extends ScreenPanel {
	private static final int PANEL_W = 320;
	private static final int MARGIN = 16;
	private static final int ROW_H = 20;

	private static final int DICE_TAB_W = 118;
	private static final int DICE_TAB_GAP = 6;

	private static final int SUMMARY_Y = 28;
	private static final int CHART_Y = 68;

	private static final int SYMBOL_X = MARGIN;
	private static final int BAR_X = 56;
	private static final int COUNT_COLUMN_W = 34;
	private static final int BAR_MAX_W = PANEL_W - MARGIN - COUNT_COLUMN_W - BAR_X;

	private static final int TEXT = 0xFFE8E2D2;
	private static final int TEXT_DIM = 0xFF8A90A0;
	private static final int BAR_TRACK = 0x40FFFFFF;
	private static final int ACCENT = 0xFFF2C14E;

	private DiceType selected = DiceType.ARCHFIEND;
	private boolean resetArmed;

	private final List<int[]> diceTabs = new ArrayList<>();

	@Override
	public void build() {
		diceTabs.clear();

		int left = panelLeft();
		DiceType[] active = DiceType.active();
		int total = active.length * DICE_TAB_W + (active.length - 1) * DICE_TAB_GAP;
		int startX = left + (PANEL_W - total) / 2;

		for (int i = 0; i < active.length; i++) {
			DiceType type = active[i];
			int x = startX + i * (DICE_TAB_W + DICE_TAB_GAP);

			add(Button.builder(Component.literal(type.marqueeLabel()), button -> {
				selected = type;
				resetArmed = false;
				rebuild();
			}).bounds(x, top, DICE_TAB_W, 18).build());

			diceTabs.add(new int[] { x, DICE_TAB_W, type == selected ? 1 : 0 });
		}

		add(Button.builder(Component.literal(resetArmed ? "Confirm?" : "Reset"), button -> {
			if (resetArmed) {
				StatsManager.resetAll();
			}

			resetArmed = !resetArmed;
			rebuild();
		}).bounds(left + MARGIN, top + CHART_Y + ROW_H * DiceType.MAX_FACE + 6, 96, 18).build());
	}

	private int panelLeft() {
		return (width - PANEL_W) / 2;
	}

	@Override
	public void render(GuiGraphicsExtractor g) {
		int left = panelLeft();

		// Mark the selected dice the same way the window marks its own tabs.
		for (int[] tab : diceTabs) {
			if (tab[2] == 1) {
				g.fill(tab[0], top + 18, tab[0] + tab[1], top + 20, ACCENT);
			} else {
				g.fill(tab[0], top, tab[0] + tab[1], top + 18, 0x99101018);
			}
		}

		DiceStats.Entry entry = StatsManager.entryFor(selected);
		drawSummary(g, left, top + SUMMARY_Y, entry);
		drawChart(g, left, top + CHART_Y, entry);
	}

	private void drawSummary(GuiGraphicsExtractor g, int left, int y, DiceStats.Entry entry) {
		String since = entry.totalRolls == 0
				? "Since jackpot: -"
				: "Since jackpot: " + entry.rollsSinceJackpot;

		centredIn(g, left, "Rolls: " + entry.totalRolls + "     " + since
				+ "     Worst drought: " + entry.longestDrought, y, TEXT);

		centredIn(g, left, "Jackpots: " + entry.jackpots + " (" + rateOf(entry.jackpots, entry)
				+ ")     Dyes: " + entry.dyes + " (" + rateOf(entry.dyes, entry) + ")",
				y + 11, TEXT_DIM);

		drawProfit(g, left, y + 22, entry);
	}

	/** Observed rate as "1 in N", which needs no assumption about the odds. */
	private String rateOf(int hits, DiceStats.Entry entry) {
		if (hits <= 0 || entry.totalRolls <= 0) {
			return "-";
		}

		return "1 in " + Math.round(entry.totalRolls / (float) hits);
	}

	/**
	 * Coins won against coins spent. High Class costs 6,600,000 a roll; the
	 * normal dice is assumed free.
	 */
	private void drawProfit(GuiGraphicsExtractor g, int left, int y, DiceStats.Entry entry) {
		long won = (long) entry.jackpots * selected.coinPayout();
		long spent = (long) entry.totalRolls * selected.rollCost();
		long net = won - spent;

		String text = selected.rollCost() > 0
				? "Won " + coins(won) + "   Spent " + coins(spent) + "   Net " + signed(net)
				: "Won " + coins(won) + " coins";

		int colour = net > 0 ? 0xFF6BE87A : net < 0 ? 0xFFFF7A7A : TEXT_DIM;
		centredIn(g, left, text, y, entry.totalRolls == 0 ? TEXT_DIM : colour);
	}

	private static String signed(long value) {
		return (value > 0 ? "+" : value < 0 ? "-" : "") + coins(Math.abs(value));
	}

	/** Compact coin figure, e.g. 1.5B / 240M / 12,000. */
	private static String coins(long value) {
		if (value >= 1_000_000_000L) {
			return String.format("%.1fB", value / 1_000_000_000.0);
		}

		if (value >= 1_000_000L) {
			return String.format("%.1fM", value / 1_000_000.0);
		}

		return String.format("%,d", value);
	}

	private void drawChart(GuiGraphicsExtractor g, int left, int chartTop, DiceStats.Entry entry) {
		int busiest = Math.max(1, StatsManager.busiestFace(selected));

		for (int face = DiceType.MIN_FACE; face <= DiceType.MAX_FACE; face++) {
			int y = chartTop + (face - DiceType.MIN_FACE) * ROW_H;
			int count = entry.faces[face];

			drawFaceSymbol(g, face, left + SYMBOL_X, y);

			int trackY = y + 5;
			g.fill(left + BAR_X, trackY, left + BAR_X + BAR_MAX_W, trackY + 8, BAR_TRACK);

			if (count > 0) {
				int barW = Math.max(2, Math.round(BAR_MAX_W * (count / (float) busiest)));
				int colour = Symbols.faceColour(face);
				g.fill(left + BAR_X, trackY, left + BAR_X + barW, trackY + 8, colour);
				// A lighter cap gives the bar some depth against the track.
				g.fill(left + BAR_X, trackY, left + BAR_X + barW, trackY + 2,
						Draw.lerpColour(colour, 0xFFFFFFFF, 0.35f));
			}

			// Right-aligned so the counts form a clean column whatever their width.
			String label = Integer.toString(count);
			int labelX = left + PANEL_W - MARGIN - font.width(label);
			g.text(font, label, labelX, trackY, count > 0 ? TEXT : TEXT_DIM);
		}

		if (entry.totalRolls == 0) {
			centredIn(g, left, "No rolls yet - /diceroll tests are not counted.",
					chartTop + ROW_H * DiceType.MAX_FACE + 26, TEXT_DIM);
		}
	}

	/**
	 * Draws the face using the reels' own artwork, scaled down to fit a row, so
	 * the two can never drift apart.
	 */
	private void drawFaceSymbol(GuiGraphicsExtractor g, int face, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.38f);
		Symbols.draw(g, font, face, 0, 0, 22, 15, 1.0f);
		g.pose().popMatrix();
	}

	private void centredIn(GuiGraphicsExtractor g, int left, String text, int y, int colour) {
		g.text(font, text, left + (PANEL_W - font.width(text)) / 2, y, colour);
	}
}
