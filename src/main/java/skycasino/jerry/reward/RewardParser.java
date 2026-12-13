package skycasino.jerry.reward;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Reads Hypixel's Jerry Box result item (slot 24 of the "Open a Jerry Box" menu) from its plain-text name and lore.
 * <p>
 * Result item format (from in-game screenshots):
 * <pre>
 * Green Jerry Box
 * You found coins!            | You found Skill XP!   | You found a jerry item!
 *                             |                       | This is an uncommon drop!
 * Amount: 20,000              | Skill: Foraging       |
 *                             | Amount: 2,500         | Jerry Candy
 *                             |                       | ...item lore...
 * Click to claim!
 * </pre>
 * Every match is exact and anchored. Anything that does not match a reward in the box's table is reported as
 * {@link Status#UNRECOGNIZED} instead of being guessed.
 */
public final class RewardParser {
	public static final String MENU_TITLE = "Open a Jerry Box";
	public static final String CLAIM_LINE = "Click to claim!";
	/** Lore line of the box in the menu before opening (real: "Green Jerry Box ... Click to open!", slot 22). */
	public static final String OPEN_LINE = "Click to open!";
	/** Lore of the box while Hypixel animates (real: "It's rolling..."). */
	public static final String ROLLING_LINE = "It's rolling...";

	/** The clickable box in the "Open a Jerry Box" menu: named exactly like a Jerry Box, with a "Click to open!" line. */
	public static boolean isOpenButton(String plainName, List<String> plainLore) {
		return JerryBoxType.fromDisplayName(plainName) != null && plainLore.stream().anyMatch(l -> l.trim().equals(OPEN_LINE));
	}

	public static boolean isRolling(String plainName, List<String> plainLore) {
		return JerryBoxType.fromDisplayName(plainName) != null && plainLore.stream().anyMatch(l -> l.trim().equals(ROLLING_LINE));
	}

	private static final Pattern FOUND = Pattern.compile("^You found (.+)!$");
	private static final Pattern AMOUNT = Pattern.compile("^Amount: ([0-9][0-9,]*)$");
	private static final Pattern SKILL = Pattern.compile("^Skill: ([A-Za-z]+)$");
	private static final Pattern DROP_RARITY = Pattern.compile("^This is an? .+ drop!$");
	private static final Pattern CLAIMED = Pattern.compile("You claimed (.+) from the Jerry Box!$");
	private static final Pattern CLAIMED_XP = Pattern.compile("^([0-9][0-9,]*) ([A-Za-z]+) XP$");
	private static final Pattern CLAIMED_COINS = Pattern.compile("^([0-9][0-9,]*) [Cc]oins$");

	private RewardParser() {
	}

	public enum Status {
		/** Not a finished result (e.g. the open button, an animation frame, or an unrelated item). */
		NOT_A_RESULT,
		/** A finished result that maps to exactly one reward in the box's table. */
		RECOGNIZED,
		/** A finished result ("Click to claim!") that could not be mapped. The lore is kept for an honest fallback. */
		UNRECOGNIZED
	}

	public record Result(Status status, @Nullable JerryBoxType box, @Nullable Reward reward, List<String> lore, String reason) {
		static Result notAResult(String reason) {
			return new Result(Status.NOT_A_RESULT, null, null, List.of(), reason);
		}
	}

	public static boolean isJerryMenuTitle(String plainTitle) {
		return MENU_TITLE.equals(plainTitle.trim());
	}

	/**
	 * @param plainName item name without formatting
	 * @param plainLore lore lines without formatting
	 */
	public static Result parse(String plainName, List<String> plainLore) {
		JerryBoxType box = JerryBoxType.fromDisplayName(plainName);
		if (box == null) {
			return Result.notAResult("name is not a Jerry Box: " + plainName);
		}
		List<String> lore = plainLore.stream().map(String::trim).toList();
		if (!lore.contains(CLAIM_LINE)) {
			return Result.notAResult("no '" + CLAIM_LINE + "' line");
		}

		int foundIndex = -1;
		String found = null;
		for (int i = 0; i < lore.size(); i++) {
			Matcher m = FOUND.matcher(lore.get(i));
			if (m.matches()) {
				foundIndex = i;
				found = m.group(1);
				break;
			}
		}
		if (found == null) {
			return unrecognized(box, lore, "no 'You found ...!' line");
		}

		String what = found.toLowerCase(Locale.ROOT);
		if (what.equals("coins")) {
			Long amount = findAmount(lore, foundIndex);
			if (amount == null) {
				return unrecognized(box, lore, "coins without a valid 'Amount:' line");
			}
			for (Reward reward : box.rewards()) {
				if (reward.kind() == RewardKind.COINS && reward.amount() == amount) {
					return recognized(box, reward, lore);
				}
			}
			return unrecognized(box, lore, "coin amount " + amount + " is not in the " + box.displayName() + " table");
		}

		if (what.equals("skill xp")) {
			String skill = null;
			for (int i = foundIndex + 1; i < lore.size(); i++) {
				Matcher m = SKILL.matcher(lore.get(i));
				if (m.matches()) {
					skill = m.group(1);
					break;
				}
			}
			Long amount = findAmount(lore, foundIndex);
			if (skill == null || amount == null) {
				return unrecognized(box, lore, "skill XP without valid 'Skill:'/'Amount:' lines");
			}
			for (Reward reward : box.rewards()) {
				if (reward.kind() == RewardKind.SKILL_XP && reward.subject().equalsIgnoreCase(skill) && reward.amount() == amount) {
					return recognized(box, reward, lore);
				}
			}
			return unrecognized(box, lore, skill + " XP " + amount + " is not in the " + box.displayName() + " table");
		}

		if (what.endsWith(" item")) {
			String itemName = null;
			for (int i = foundIndex + 1; i < lore.size(); i++) {
				String line = lore.get(i);
				if (line.isEmpty() || DROP_RARITY.matcher(line).matches()) {
					continue;
				}
				itemName = line;
				break;
			}
			if (itemName == null) {
				return unrecognized(box, lore, "item result without an item name line");
			}
			String normalized = normalizeItemName(itemName);
			for (Reward reward : box.rewards()) {
				if (reward.kind() == RewardKind.ITEM && normalizeItemName(reward.subject()).equals(normalized)) {
					return recognized(box, reward, lore);
				}
			}
			return unrecognized(box, lore, "item '" + itemName + "' is not in the " + box.displayName() + " table");
		}

		return unrecognized(box, lore, "unknown result kind 'You found " + found + "!'");
	}

	/**
	 * Checks Hypixel's claim chat line (e.g. " ☺ You claimed 2,500 Foraging XP from the Jerry Box!") against a reward.
	 *
	 * @return null if the message is not a claim message, otherwise whether it agrees with {@code reward}
	 */
	public static @Nullable Boolean claimMatches(String plainMessage, Reward reward) {
		String claimed = claimedText(plainMessage);
		if (claimed == null) {
			return null;
		}
		return switch (reward.kind()) {
			case SKILL_XP -> {
				Matcher m = CLAIMED_XP.matcher(claimed);
				yield m.matches() && parseAmount(m.group(1)) == reward.amount() && m.group(2).equalsIgnoreCase(reward.subject());
			}
			case COINS -> {
				Matcher m = CLAIMED_COINS.matcher(claimed);
				yield m.matches() && parseAmount(m.group(1)) == reward.amount();
			}
			case ITEM -> normalizeItemName(claimed).contains(normalizeItemName(reward.subject()));
		};
	}

	/**
	 * Reads the reward from Hypixel's claim chat line, e.g. " ☺ You claimed 20,000 coins from the Jerry Box!" (real,
	 * from a capture). The line doesn't name the box, so the caller supplies the box being opened.
	 */
	public static Result parseClaim(JerryBoxType box, String plainMessage) {
		String claimed = claimedText(plainMessage);
		if (claimed == null) {
			return Result.notAResult("not a claim message");
		}
		List<String> lore = List.of(plainMessage.trim());
		Matcher xp = CLAIMED_XP.matcher(claimed);
		if (xp.matches()) {
			long amount = parseAmount(xp.group(1));
			for (Reward reward : box.rewards()) {
				if (reward.kind() == RewardKind.SKILL_XP && reward.amount() == amount && reward.subject().equalsIgnoreCase(xp.group(2))) {
					return recognized(box, reward, lore);
				}
			}
			return unrecognized(box, lore, "claimed " + claimed + " is not in the " + box.displayName() + " table");
		}
		Matcher coins = CLAIMED_COINS.matcher(claimed);
		if (coins.matches()) {
			long amount = parseAmount(coins.group(1));
			for (Reward reward : box.rewards()) {
				if (reward.kind() == RewardKind.COINS && reward.amount() == amount) {
					return recognized(box, reward, lore);
				}
			}
			return unrecognized(box, lore, "claimed " + claimed + " is not in the " + box.displayName() + " table");
		}
		String item = normalizeItemName(claimed.replaceFirst("^\\d+x\\s+", ""));
		for (Reward reward : box.rewards()) {
			if (reward.kind() == RewardKind.ITEM && normalizeItemName(reward.subject()).equals(item)) {
				return recognized(box, reward, lore);
			}
		}
		return unrecognized(box, lore, "claimed '" + claimed + "' does not match a " + box.displayName() + " reward");
	}

	public static @Nullable String claimedText(String plainMessage) {
		Matcher m = CLAIMED.matcher(plainMessage.trim());
		return m.find() ? m.group(1).trim() : null;
	}

	/** Lower-cases and drops decoration such as a leading "◆ " so "◆ Jerry Rune III" matches "Jerry Rune III". */
	static String normalizeItemName(String name) {
		return name.replaceAll("^[^A-Za-z0-9]+", "").trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	private static @Nullable Long findAmount(List<String> lore, int from) {
		for (int i = from + 1; i < lore.size(); i++) {
			Matcher m = AMOUNT.matcher(lore.get(i));
			if (m.matches()) {
				return parseAmount(m.group(1));
			}
		}
		return null;
	}

	private static long parseAmount(String digits) {
		return Long.parseLong(digits.replace(",", ""));
	}

	private static Result recognized(JerryBoxType box, Reward reward, List<String> lore) {
		return new Result(Status.RECOGNIZED, box, reward, lore, "ok");
	}

	private static Result unrecognized(JerryBoxType box, List<String> lore, String reason) {
		return new Result(Status.UNRECOGNIZED, box, null, lore, reason);
	}
}
