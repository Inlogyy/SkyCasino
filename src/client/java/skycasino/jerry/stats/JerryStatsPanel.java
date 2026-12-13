package skycasino.jerry.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import skycasino.core.ScreenPanel;
import skycasino.jerry.icons.RewardIcons;
import skycasino.jerry.render.WheelTheme;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;

/**
 * The Jerry Box tab of the statistics window: totals, a reward breakdown with
 * observed against listed chances, dry streaks and recent openings.
 */
public final class JerryStatsPanel extends ScreenPanel {
	private static final int PANEL_W = 360;
	private static final int LEFT_COLUMN = 132;
	private static final int RECENT_LINES = 4;

	@Nullable
	private JerryBoxType filter;

	private boolean confirmingClear;
	private RewardStats.Summary summary = RewardStats.of(List.of(), null);
	private List<OpeningRecord> history = List.of();
	private int scroll;

	@Override
	public void build() {
		refresh();

		int left = width / 2 - PANEL_W / 2;

		// CycleButton values may not be null, so "all boxes" is an empty Optional.
		add(CycleButton
				.builder((Optional<JerryBoxType> box) ->
						Component.literal(box.map(JerryBoxType::displayName).orElse("All boxes")),
						Optional.ofNullable(filter))
				.withValues(boxOptions())
				.displayOnlyValue()
				.create(left + 6, top + 4, 110, 18, Component.literal("Show"), (button, value) -> {
					filter = value.orElse(null);
					scroll = 0;
					refresh();
				}));

		add(Button.builder(Component.literal(confirmingClear ? "Really clear?" : "Clear history"), b -> {
			if (confirmingClear) {
				OpeningHistory.clear();
				confirmingClear = false;
				refresh();
			} else {
				confirmingClear = true;
			}

			rebuild();
		}).bounds(left + PANEL_W - 106, top + 4, 100, 18).build());
	}

	private List<Optional<JerryBoxType>> boxOptions() {
		List<Optional<JerryBoxType>> values = new ArrayList<>();
		values.add(Optional.empty());

		for (JerryBoxType box : JerryBoxType.values()) {
			values.add(Optional.of(box));
		}

		return values;
	}

	private void refresh() {
		history = OpeningHistory.all();
		summary = RewardStats.of(history, filter);
	}

	@Override
	public void render(GuiGraphicsExtractor graphics) {
		int left = width / 2 - PANEL_W / 2;
		int panelTop = top + 26;
		int bottom = Math.max(panelTop + 60, height - 38);

		graphics.fill(left, panelTop, left + PANEL_W, bottom, 0xE0101018);
		graphics.fill(left, panelTop, left + PANEL_W, panelTop + 16, 0xFF1D1D28);
		graphics.fill(left, panelTop + 15, left + PANEL_W, panelTop + 16, 0xFF3A3A4A);
		centred(graphics, "HISTORY & STATS", panelTop + 4, 0xFFFFD54A);

		int contentY = panelTop + 26;
		int inner = bottom - 6;
		int leftX = left + 8;
		int rightX = left + 8 + LEFT_COLUMN + 16;

		int recentY = drawSummary(graphics, leftX, contentY);

		if (recentY + 16 < inner) {
			drawRecent(graphics, leftX, recentY + 2, inner);
		}

		drawBreakdown(graphics, rightX, contentY, inner, left + PANEL_W - 8);
	}

	/** Left column: totals. Returns the y it finished at. */
	private int drawSummary(GuiGraphicsExtractor graphics, int x, int y) {
		line(graphics, x, y, filter == null ? "Boxes opened" : filter.displayName(),
				String.valueOf(summary.total()), 0xFFFFFFFF);
		y += 11;

		if (filter == null && summary.total() > 0) {
			StringBuilder perBox = new StringBuilder();

			for (JerryBoxType box : JerryBoxType.values()) {
				int count = summary.perBox().getOrDefault(box, 0);

				if (count > 0) {
					perBox.append(perBox.isEmpty() ? "" : "  ").append(shortName(box)).append(' ').append(count);
				}
			}

			graphics.text(font, trim(perBox.toString(), LEFT_COLUMN), x + 2, y, 0xFF8A8A98);
			y += 12;
		} else {
			y += 2;
		}

		line(graphics, x, y, "Coins", RewardStats.formatAmount(summary.coins()), 0xFFFFD54A);
		y += 10;

		for (String skill : List.of("Farming", "Foraging", "Mining")) {
			line(graphics, x, y, skill + " XP",
					RewardStats.formatAmount(summary.xpBySkill().getOrDefault(skill, 0L)), 0xFF8FD3FF);
			y += 10;
		}

		line(graphics, x, y, "Items", String.valueOf(summary.items()), 0xFF9CFF7A);
		y += 13;
		line(graphics, x, y, "Dry streak (rare/jackpot)",
				summary.sinceRare() + " / " + summary.sinceJackpot(), 0xFFB0B0C0);
		y += 13;

		graphics.text(font, "Best", x, y, 0xFF8A8A98);
		OpeningRecord best = summary.best();

		if (best == null || best.reward() == null) {
			graphics.text(font, "-", x + 28, y, 0xFF6A6A72);
		} else {
			Reward reward = best.reward();
			drawIcon(graphics, RewardIcons.iconForKey(reward.genericIconKey()), x + 26, y - 2, 10);
			graphics.text(font, trim(reward.displayName(), LEFT_COLUMN - 40), x + 39, y, tierColor(reward));
		}

		return y + 11;
	}

	/** Right column: one line per reward with how often it actually came up. */
	private void drawBreakdown(GuiGraphicsExtractor graphics, int x, int y, int bottom, int right) {
		graphics.text(font, filter == null ? "Rewards (all boxes)" : "Rewards", x, y - 11, 0xFF8A8A98);

		if (filter != null) {
			String header = "seen / listed";
			graphics.text(font, header, right - font.width(header), y - 11, 0xFF6A6A72);
		}

		List<RewardStats.Row> rows = summary.rows();
		int visible = Math.max(1, (bottom - y) / 11);
		scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));

		for (int i = 0; i < visible && i + scroll < rows.size(); i++) {
			RewardStats.Row row = rows.get(i + scroll);
			int rowY = y + i * 11;
			int color = row.count() == 0 ? 0xFF5A5A66 : 0xFFFFFFFF;
			String chance = row.listedPercent() == null
					? String.format(Locale.US, "%.1f%%", row.observedPercent())
					: String.format(Locale.US, "%.1f%% / %.1f%%", row.observedPercent(), row.listedPercent());
			String count = row.count() + "x";
			int chanceX = right - font.width(chance);
			int countX = chanceX - 8 - font.width(count);

			drawIcon(graphics, RewardIcons.iconForKey(row.iconKey()), x, rowY - 2, 10);
			graphics.text(font, trim(row.label(), countX - x - 16), x + 13, rowY, color);
			graphics.text(font, count, countX, rowY, color);
			graphics.text(font, chance, chanceX, rowY, row.count() == 0 ? 0xFF5A5A66 : 0xFF9FA8B5);
		}

		if (rows.size() > visible) {
			String hint = (scroll > 0 ? "^ " : "") + "scroll" + (scroll + visible < rows.size() ? " v" : "");
			graphics.text(font, hint, right - font.width(hint), bottom - 8, 0xFF5A5A66);
		}
	}

	/** Bottom of the left column: the most recent openings. */
	private void drawRecent(GuiGraphicsExtractor graphics, int x, int y, int bottom) {
		graphics.fill(x, y, x + LEFT_COLUMN, y + 1, 0xFF3A3A4A);
		graphics.text(font, "Recent", x, y + 3, 0xFF8A8A98);

		long now = System.currentTimeMillis();
		int lines = Math.min(RECENT_LINES, Math.max(0, (bottom - (y + 12)) / 10));
		int shown = 0;

		for (int i = history.size() - 1; i >= 0 && shown < lines; i--) {
			OpeningRecord record = history.get(i);

			if (filter != null && record.box() != filter) {
				continue;
			}

			Reward reward = record.reward();

			if (reward == null) {
				continue;
			}

			int rowY = y + 14 + shown * 10;
			graphics.text(font, ago(now - record.time()), x, rowY, 0xFF6A6A72);
			int nameX = x + 30;

			if (filter == null) {
				graphics.text(font, shortName(record.box()), x + 28, rowY, boxColor(record.box()));
				nameX = x + 44;
			}

			drawIcon(graphics, RewardIcons.iconForKey(reward.genericIconKey()), nameX, rowY - 2, 9);
			graphics.text(font, trim(reward.displayName(), x + LEFT_COLUMN - nameX - 12), nameX + 12,
					rowY, tierColor(reward));
			shown++;
		}

		if (shown == 0 && lines > 0) {
			graphics.text(font, "Nothing recorded yet", x, y + 14, 0xFF6A6A72);
		}
	}

	@Override
	public boolean mouseScrolled(double vertical) {
		scroll = Math.max(0, scroll - (int) Math.signum(vertical));
		return true;
	}

	// ------------------------------------------------------------------ helpers

	/** Label on the left, value right-aligned at the end of the left column. */
	private void line(GuiGraphicsExtractor graphics, int x, int y, String label, String value,
			int valueColor) {
		int valueX = x + LEFT_COLUMN - font.width(value);
		graphics.text(font, trim(label, valueX - x - 6), x, y, 0xFF8A8A98);
		graphics.text(font, value, valueX, y, valueColor);
	}

	private void drawIcon(GuiGraphicsExtractor graphics, RewardIcons.Icon icon, int x, int y, int size) {
		var pose = graphics.pose();

		if (icon.texture() != null) {
			pose.pushMatrix();
			pose.translate(x, y);
			pose.scale(size / (float) icon.width(), size / (float) icon.height());
			graphics.blit(RenderPipelines.GUI_TEXTURED, icon.texture(), 0, 0, 0f, 0f,
					icon.width(), icon.height(), icon.width(), icon.height());
			pose.popMatrix();
		} else if (icon.stack() != null && !icon.stack().isEmpty()) {
			pose.pushMatrix();
			pose.translate(x, y);
			pose.scale(size / 16f, size / 16f);
			graphics.fakeItem(icon.stack(), 0, 0);
			pose.popMatrix();
		}
	}

	private String trim(String text, int maxWidth) {
		if (font.width(text) <= maxWidth) {
			return text;
		}

		String cut = text;

		while (cut.length() > 1 && font.width(cut + "..") > maxWidth) {
			cut = cut.substring(0, cut.length() - 1);
		}

		return cut + "..";
	}

	private static int tierColor(Reward reward) {
		return switch (reward.tier()) {
			case NORMAL -> 0xFFFFFFFF;
			case RARE -> WheelTheme.GOLD;
			case JACKPOT -> 0xFFFF8A65;
		};
	}

	/** Two letters, because Green and Golden share their first one. */
	private static String shortName(JerryBoxType box) {
		return box.colorName().substring(0, 2);
	}

	private static int boxColor(JerryBoxType box) {
		return switch (box) {
			case GREEN -> 0xFF7BD66A;
			case BLUE -> 0xFF83B6FF;
			case PURPLE -> 0xFFC391FF;
			case GOLDEN -> 0xFFFFD86A;
		};
	}

	private static String ago(long millis) {
		long minutes = millis / 60_000;

		if (minutes < 1) {
			return "now";
		}

		if (minutes < 60) {
			return minutes + "m";
		}

		long hours = minutes / 60;

		if (hours < 24) {
			return hours + "h";
		}

		return hours / 24 + "d";
	}
}
