package skycasino.dice.chat;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

import skycasino.dice.detect.DiceType;
import net.minecraft.network.chat.Component;

/**
 * Turns a Hypixel chat message into a {@link DiceRollResult}.
 * <p>
 * This is the only place that decides what a dice result is. It reads the
 * message and nothing else - it never guesses, defaults or randomises a value.
 * If the message does not match, no result is produced and no number is shown.
 */
public final class ResultParser {
	/**
	 * Strips legacy section-sign colour codes. Component.getString() already
	 * drops style-based formatting, but Hypixel sometimes embeds literal
	 * codes in the text itself, so both cases are handled.
	 */
	private static final Pattern LEGACY_COLOUR_CODES = Pattern.compile("\u00a7[0-9a-fk-orA-FK-OR]");

	/**
	 * TODO(user-input): the exact result-6 / jackpot message has not been
	 * supplied yet, so nothing is matched here on purpose.
	 * <p>
	 * If Hypixel words the jackpot like the others ("Your Archfiend Dice rolled
	 * a 6! ..."), {@link DiceType#resultPattern()} already catches it and this
	 * extra pattern is not needed at all. This constant only exists for the
	 * case where the 15,000,000 coin message is worded differently - fill in
	 * the real text and it will be picked up automatically.
	 */
	private static final Pattern JACKPOT_PATTERN = null;

	private ResultParser() {
	}

	/** Convenience overload for chat components. */
	public static Optional<DiceRollResult> parse(Component message) {
		return parse(message.getString());
	}

	/**
	 * @param rawText the message with formatting already flattened
	 * @return the result Hypixel announced, or empty if this is not a dice
	 *         result message
	 */
	public static Optional<DiceRollResult> parse(String rawText) {
		if (rawText == null || rawText.isEmpty()) {
			return Optional.empty();
		}

		String text = LEGACY_COLOUR_CODES.matcher(rawText).replaceAll("").trim();

		if (text.isEmpty()) {
			return Optional.empty();
		}

		for (DiceType type : DiceType.active()) {
			Matcher matcher = type.resultPattern().matcher(text);

			if (matcher.find()) {
				int value = Integer.parseInt(matcher.group(1));
				return Optional.of(new DiceRollResult(type, value, parseBonus(matcher.group(2))));
			}
		}

		return parseJackpot(text);
	}

	/**
	 * Reads the health change out of the "Bonus:" part, e.g. "-120" or
	 * "+1,200". Returns null when it is absent or unreadable, so a surprising
	 * format costs the health figure but never the roll itself.
	 */
	@Nullable
	private static Integer parseBonus(@Nullable String raw) {
		if (raw == null || raw.isEmpty()) {
			return null;
		}

		try {
			String digits = raw.replace(",", "").replace("+", "");
			return Integer.valueOf(digits);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static Optional<DiceRollResult> parseJackpot(String text) {
		if (JACKPOT_PATTERN == null) {
			return Optional.empty();
		}

		Matcher matcher = JACKPOT_PATTERN.matcher(text);

		if (matcher.find()) {
			return Optional.of(new DiceRollResult(DiceType.ARCHFIEND, DiceType.COIN_FACE));
		}

		return Optional.empty();
	}
}
