package skycasino.jerry.stats;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardKind;
import skycasino.jerry.reward.RewardTier;
import org.jspecify.annotations.Nullable;

/** Aggregates opening history into the numbers the stats screen shows. Pure logic, unit-tested. */
public final class RewardStats {
	/**
	 * One line of the reward breakdown.
	 *
	 * @param listedPercent Hypixel's listed chance, or null when several boxes are mixed together (their odds differ)
	 */
	public record Row(String label, String iconKey, int count, double observedPercent, @Nullable Double listedPercent) {
	}

	public record Summary(
			int total,
			Map<JerryBoxType, Integer> perBox,
			long coins,
			Map<String, Long> xpBySkill,
			int items,
			List<Row> rows,
			int sinceRare,
			int sinceJackpot,
			@Nullable OpeningRecord best) {
	}

	private RewardStats() {
	}

	/**
	 * @param records newest last
	 * @param filter  a single box, or null for all boxes together
	 */
	public static Summary of(List<OpeningRecord> records, @Nullable JerryBoxType filter) {
		List<OpeningRecord> selected = new ArrayList<>();
		for (OpeningRecord record : records) {
			if (filter == null || record.box() == filter) {
				selected.add(record);
			}
		}

		Map<JerryBoxType, Integer> perBox = new EnumMap<>(JerryBoxType.class);
		long coins = 0;
		Map<String, Long> xp = new LinkedHashMap<>();
		int items = 0;
		Map<String, Integer> counts = new LinkedHashMap<>();
		Map<String, String> iconKeys = new LinkedHashMap<>();
		OpeningRecord best = null;

		for (OpeningRecord record : selected) {
			perBox.merge(record.box(), 1, Integer::sum);
			Reward reward = record.reward();
			if (reward == null) {
				continue;
			}
			switch (reward.kind()) {
				case COINS -> coins += reward.amount();
				case SKILL_XP -> xp.merge(reward.subject(), reward.amount(), Long::sum);
				case ITEM -> items++;
			}
			String label = filter == null ? groupLabel(reward) : reward.displayName();
			counts.merge(label, 1, Integer::sum);
			iconKeys.putIfAbsent(label, reward.genericIconKey());
			if (best == null || isRarer(reward, best)) {
				best = record;
			}
		}

		List<Row> rows = new ArrayList<>();
		if (filter != null) {
			// Every reward of this box, in wheel order, so zero-count rewards are visible too.
			for (Reward reward : filter.rewards()) {
				int count = counts.getOrDefault(reward.displayName(), 0);
				rows.add(new Row(reward.displayName(), reward.genericIconKey(), count, percent(count, selected.size()),
						filter.chancePercent(reward)));
			}
		} else {
			for (Map.Entry<String, Integer> entry : counts.entrySet()) {
				rows.add(new Row(entry.getKey(), iconKeys.get(entry.getKey()), entry.getValue(),
						percent(entry.getValue(), selected.size()), null));
			}
			rows.sort((a, b) -> Integer.compare(b.count(), a.count()));
		}

		return new Summary(selected.size(), perBox, coins, xp, items, rows,
				since(selected, RewardTier.RARE), since(selected, RewardTier.JACKPOT), best);
	}

	/** Coin amounts and XP amounts differ per box, so mixed views group them as "Coins" / "Farming XP". */
	private static String groupLabel(Reward reward) {
		return switch (reward.kind()) {
			case COINS -> "Coins";
			case SKILL_XP -> reward.subject() + " XP";
			case ITEM -> reward.subject();
		};
	}

	/** How many boxes since the last reward of at least this tier (equal to the total when there has never been one). */
	private static int since(List<OpeningRecord> records, RewardTier tier) {
		int count = 0;
		for (int i = records.size() - 1; i >= 0; i--) {
			Reward reward = records.get(i).reward();
			if (reward != null && reward.tier().ordinal() >= tier.ordinal()) {
				return count;
			}
			count++;
		}
		return count;
	}

	private static boolean isRarer(Reward candidate, OpeningRecord currentBest) {
		Reward best = currentBest.reward();
		if (best == null) {
			return true;
		}
		if (candidate.weight() != best.weight()) {
			return candidate.weight() < best.weight();
		}
		return candidate.kind() == RewardKind.COINS && best.kind() == RewardKind.COINS && candidate.amount() > best.amount();
	}

	private static double percent(int count, int total) {
		return total == 0 ? 0 : count * 100.0 / total;
	}

	public static String formatAmount(long value) {
		if (value >= 1_000_000) {
			String text = String.format(Locale.US, "%.2f", value / 1_000_000.0);
			return trimZeros(text) + "M";
		}
		if (value >= 10_000) {
			String text = String.format(Locale.US, "%.1f", value / 1_000.0);
			return trimZeros(text) + "k";
		}
		return Reward.format(value);
	}

	private static String trimZeros(String text) {
		return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
	}
}
