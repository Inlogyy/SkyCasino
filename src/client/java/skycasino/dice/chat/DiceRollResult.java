package skycasino.dice.chat;

import org.jetbrains.annotations.Nullable;

import skycasino.dice.detect.DiceType;

/**
 * A dice result that Hypixel has already decided and announced in chat.
 * This mod only ever displays one of these - it never creates one from a
 * random number.
 *
 * @param type        which dice produced the result
 * @param value       the face rolled, 1-7
 * @param healthBonus the health change Hypixel reported, read straight from the
 *                    message, or null if the message carried no bonus. Never
 *                    inferred from the face value, so a change on Hypixel's
 *                    side can't make the mod display a wrong number.
 */
public record DiceRollResult(DiceType type, int value, @Nullable Integer healthBonus) {
	public DiceRollResult {
		if (value < DiceType.MIN_FACE || value > DiceType.MAX_FACE) {
			throw new IllegalArgumentException("Dice result out of range: " + value);
		}
	}

	public DiceRollResult(DiceType type, int value) {
		this(type, value, null);
	}

	/** The coin result: 15,000,000 on a normal dice, 100,000,000 on High Class. */
	public boolean isJackpot() {
		return value == DiceType.COIN_FACE;
	}

	/** The rarest result, awarding an Archfiend Dye on either dice. */
	public boolean isDye() {
		return value == DiceType.DYE_FACE;
	}

	/** Coins this result pays, or 0 if it is not a coin result. */
	public long coinPayout() {
		return isJackpot() ? type.coinPayout() : 0L;
	}

	public boolean hasHealthBonus() {
		return healthBonus != null;
	}

	/** True when the roll cost the player health. */
	public boolean isHealthLoss() {
		return healthBonus != null && healthBonus < 0;
	}

	/** e.g. "+30" or "-120". */
	public String formattedHealthBonus() {
		if (healthBonus == null) {
			return "";
		}

		return (healthBonus > 0 ? "+" : "") + healthBonus;
	}
}
