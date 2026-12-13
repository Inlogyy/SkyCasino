package skycasino.jerry.reward;

import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * The four Jerry Boxes and their reward tables, in wheel order. Weights come straight from the spec; the order puts
 * tiny valuable slices between big common ones so near-misses happen naturally.
 */
public enum JerryBoxType {
	GREEN("JERRY_BOX_GREEN", "Green", List.of(
			Reward.coins(20_000, 100, "20k Coins"),
			Reward.item("Jerry Rune III", 1, "Rune III"),
			Reward.xp("Farming", 2_500, 30),
			Reward.item("Jerry Candy", 15, "Jerry Candy"),
			Reward.item("Jerry-chine Gun", 3, "Jerry-chine"),
			Reward.xp("Foraging", 2_500, 30),
			Reward.item("Jerry 3D Glasses", 1, "3D Glasses"),
			Reward.item("Green Jerry Talisman", 15, "Talisman"),
			Reward.xp("Mining", 2_500, 30),
			Reward.item("Jerry Stone", 2, "Jerry Stone"))),
	BLUE("JERRY_BOX_BLUE", "Blue", List.of(
			Reward.coins(50_000, 100, "50k Coins"),
			Reward.item("Jerry Rune III", 1, "Rune III"),
			Reward.xp("Farming", 5_000, 30),
			Reward.item("Jerry Candy", 15, "Jerry Candy"),
			Reward.item("Jerry-chine Gun", 3, "Jerry-chine"),
			Reward.xp("Foraging", 5_000, 30),
			Reward.item("Jerry 3D Glasses", 1, "3D Glasses"),
			Reward.item("Green Jerry Talisman", 15, "Talisman"),
			Reward.xp("Mining", 5_000, 30),
			Reward.item("Jerry Stone", 2, "Jerry Stone"))),
	PURPLE("JERRY_BOX_PURPLE", "Purple", List.of(
			Reward.coins(150_000, 100, "150k Coins"),
			Reward.item("Jerry Rune III", 1, "Rune III"),
			Reward.xp("Farming", 20_000, 30),
			Reward.item("Jerry Candy", 15, "Jerry Candy"),
			Reward.item("Jerry-chine Gun", 3, "Jerry-chine"),
			Reward.xp("Foraging", 20_000, 30),
			Reward.coins(300_000, 5, "300k Coins"),
			Reward.item("Green Jerry Talisman", 15, "Talisman"),
			Reward.xp("Mining", 20_000, 30),
			Reward.item("Jerry 3D Glasses", 1, "3D Glasses"),
			Reward.item("Jerry Stone", 2, "Jerry Stone"))),
	GOLDEN("JERRY_BOX_GOLDEN", "Golden", List.of(
			Reward.coins(500_000, 100, "500k Coins"),
			Reward.coins(10_000_000, 1, "10M Coins"),
			Reward.xp("Farming", 100_000, 2),
			Reward.coins(1_000_000, 10, "1M Coins"),
			Reward.item("Jerry Rune III", 1, "Rune III"),
			Reward.xp("Foraging", 100_000, 2),
			Reward.item("Jerry-chine Gun", 3, "Jerry-chine"),
			Reward.item("Jerry 3D Glasses", 1, "3D Glasses"),
			Reward.xp("Mining", 100_000, 2),
			Reward.item("Jerry Stone", 2, "Jerry Stone")));

	private final String skyblockId;
	private final String colorName;
	private final List<Reward> rewards;
	private final int totalWeight;

	JerryBoxType(String skyblockId, String colorName, List<Reward> rewards) {
		this.skyblockId = skyblockId;
		this.colorName = colorName;
		this.rewards = rewards;
		this.totalWeight = rewards.stream().mapToInt(Reward::weight).sum();
	}

	public String skyblockId() {
		return skyblockId;
	}

	public String colorName() {
		return colorName;
	}

	/** "Green Jerry Box" — exactly how Hypixel names the box and its result item. */
	public String displayName() {
		return colorName + " Jerry Box";
	}

	public List<Reward> rewards() {
		return rewards;
	}

	public int totalWeight() {
		return totalWeight;
	}

	/** Chance of a reward as a percentage, for display only. */
	public double chancePercent(Reward reward) {
		return reward.weight() * 100.0 / totalWeight;
	}

	public @Nullable Reward rewardByKey(String key) {
		for (Reward reward : rewards) {
			if (reward.key().equals(key)) {
				return reward;
			}
		}
		return null;
	}

	public static @Nullable JerryBoxType fromSkyblockId(@Nullable String id) {
		if (id == null) {
			return null;
		}
		for (JerryBoxType type : values()) {
			if (type.skyblockId.equals(id)) {
				return type;
			}
		}
		return null;
	}

	/** Matches the exact display name, e.g. "Golden Jerry Box". */
	public static @Nullable JerryBoxType fromDisplayName(String name) {
		String trimmed = name.trim();
		for (JerryBoxType type : values()) {
			if (type.displayName().equals(trimmed)) {
				return type;
			}
		}
		return null;
	}

	public static @Nullable JerryBoxType fromArgument(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		for (JerryBoxType type : values()) {
			if (type.colorName.toLowerCase(Locale.ROOT).equals(lower) || type.name().toLowerCase(Locale.ROOT).equals(lower)
					|| (type == GOLDEN && lower.equals("gold"))) {
				return type;
			}
		}
		return null;
	}
}
