package skycasino.jerry.reward;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * One entry in a Jerry Box reward table. The weight only sizes the wheel slice; it is never used to pick a reward.
 *
 * @param key         stable id, unique within a box (also the custom icon file name)
 * @param displayName full name, e.g. "+2,500 Farming XP"
 * @param shortLabel  short wheel label, e.g. "Farming XP"
 * @param amount      coins or XP amount (0 for items)
 * @param subject     skill name for XP ("Farming"), item name for items ("Jerry Candy"), empty for coins
 */
public record Reward(String key, String displayName, String shortLabel, int weight, RewardKind kind, long amount, String subject) {
	private static final NumberFormat GROUPED = NumberFormat.getIntegerInstance(Locale.US);

	public static Reward coins(long amount, int weight, String shortLabel) {
		return new Reward("coins_" + amount, format(amount) + " Coins", shortLabel, weight, RewardKind.COINS, amount, "");
	}

	public static Reward xp(String skill, long amount, int weight) {
		return new Reward(skill.toLowerCase(Locale.ROOT) + "_xp", "+" + format(amount) + " " + skill + " XP", skill + " XP",
				weight, RewardKind.SKILL_XP, amount, skill);
	}

	public static Reward item(String name, int weight, String shortLabel) {
		String key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
		return new Reward(key, name, shortLabel, weight, RewardKind.ITEM, 0, name);
	}

	public RewardTier tier() {
		return RewardTier.forWeight(weight);
	}

	/** Generic icon key shared by all amounts of the same kind, e.g. "coins". */
	public String genericIconKey() {
		return kind == RewardKind.COINS ? "coins" : key;
	}

	public static String format(long value) {
		synchronized (GROUPED) {
			return GROUPED.format(value);
		}
	}
}
