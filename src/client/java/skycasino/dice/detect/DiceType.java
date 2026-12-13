package skycasino.dice.detect;

import java.util.Arrays;
import java.util.regex.Pattern;

import skycasino.dice.config.DiceConfig;

/**
 * The kinds of dice this mod knows about.
 * <p>
 * Everything Hypixel-specific about identifying a dice and reading its result
 * lives here, so the rest of the mod stays dice-agnostic.
 * <p>
 * Both dice roll <b>1-7</b>. Faces 1-5 are health changes, face 6 pays coins
 * (as well as health), and face 7 awards an Archfiend Dye. Only the face count
 * and which faces are special are fixed in code - the actual health figures are
 * always read from Hypixel's message, so a retune on their side cannot make the
 * mod show a wrong number.
 */
public enum DiceType {
	ARCHFIEND(
			"Archfiend Dice",
			// SkyBlock internal id, read from ExtraAttributes.id. Confirmed.
			"ARCHFIEND_DICE",
			// Fallback match against the item's display name, used if the
			// internal id is missing for any reason.
			"Archfiend Dice",
			// Matches "Your Archfiend Dice rolled a 4! Bonus: +30".
			//
			// Anchored at the start so a player typing the same text in chat
			// cannot spoof it - Hypixel prefixes player chat with rank/name,
			// which contains letters and so cannot match the prefix group.
			// That leading group still allows a symbol or spacing prefix, since
			// Hypixel decorates some messages that way.
			//
			// Group 2 is the health change. It is optional so a message without
			// a bonus still matches and simply shows no health figure, rather
			// than the roll going undetected entirely.
			Pattern.compile("^[^\\p{L}]*Your Archfiend Dice rolled a ([1-7])!"
					+ "(?:\\s*Bonus:\\s*([+-]?[\\d,]+))?"),
			15_000_000L,
			true),

	/**
	 * Rolls 1-7 like the normal dice, but with a wider health swing
	 * (-300 to +300), a 100,000,000 coin payout on a 6, and the same Archfiend
	 * Dye on a 7.
	 * <p>
	 * The id is as supplied and the pattern mirrors the normal dice's wording.
	 * That wording is <b>unverified</b> against a real High Class message - if
	 * Hypixel phrases it differently the roll will simply not be picked up, and
	 * the diagnostic in {@code ChatInterceptor} will log the real text so the
	 * pattern can be corrected.
	 */
	HIGH_CLASS_ARCHFIEND(
			"High Class Archfiend Dice",
			"HIGH_CLASS_ARCHFIEND_DICE",
			"High Class Archfiend Dice",
			Pattern.compile("^[^\\p{L}]*Your High Class Archfiend Dice rolled a ([1-7])!"
					+ "(?:\\s*Bonus:\\s*([+-]?[\\d,]+))?"),
			100_000_000L,
			true);

	/** Lowest face on the reels. */
	public static final int MIN_FACE = 1;

	/** Highest face. Both dice roll up to a 7. */
	public static final int MAX_FACE = 7;

	/** The face that pays coins. */
	public static final int COIN_FACE = 6;

	/** The face that awards an Archfiend Dye, on either dice. */
	public static final int DYE_FACE = 7;

	private final String displayName;
	private final String skyblockId;
	private final String displayNameFragment;
	private final Pattern resultPattern;
	private final long coinPayout;
	private final boolean implemented;

	DiceType(String displayName, String skyblockId, String displayNameFragment,
			Pattern resultPattern, long coinPayout, boolean implemented) {
		this.displayName = displayName;
		this.skyblockId = skyblockId;
		this.displayNameFragment = displayNameFragment;
		this.resultPattern = resultPattern;
		this.coinPayout = coinPayout;
		this.implemented = implemented;
	}

	public String displayName() {
		return displayName;
	}

	/** The tier shown on the cabinet marquee. */
	public String marqueeLabel() {
		return switch (this) {
			case ARCHFIEND -> "LOW TIER";
			case HIGH_CLASS_ARCHFIEND -> "HIGH CLASS";
		};
	}

	public String skyblockId() {
		return skyblockId;
	}

	public String displayNameFragment() {
		return displayNameFragment;
	}

	public Pattern resultPattern() {
		return resultPattern;
	}

	/** Coins awarded by a 6 on this dice. */
	public long coinPayout() {
		return coinPayout;
	}

	/**
	 * Coins it costs to use this dice once.
	 * <p>
	 * High Class is 6,600,000 per roll. The normal dice is treated as free,
	 * which is an assumption - if it does cost something, the profit figure in
	 * the stats screen will read high until this is corrected.
	 */
	public long rollCost() {
		return switch (this) {
			case ARCHFIEND -> 0L;
			case HIGH_CLASS_ARCHFIEND -> 6_600_000L;
		};
	}

	/** False for dice that are defined but not supported yet. */
	public boolean isImplemented() {
		return implemented;
	}

	/** Whether the user has enabled the animation for this dice. */
	public boolean isEnabledIn(DiceConfig config) {
		return switch (this) {
			case ARCHFIEND -> config.showArchfiendDice;
			case HIGH_CLASS_ARCHFIEND -> config.showHighClassArchfiendDice;
		};
	}

	/**
	 * Dice this mod will actually react to right now.
	 * <p>
	 * Derived from {@link #isImplemented()} rather than kept as its own list,
	 * so the two can never drift apart.
	 * <p>
	 * The two patterns are mutually exclusive: a High Class message cannot
	 * match the normal pattern, because that pattern is anchored at the start
	 * and "High Class" sits between "Your" and "Archfiend Dice".
	 */
	public static DiceType[] active() {
		return Arrays.stream(values()).filter(DiceType::isImplemented).toArray(DiceType[]::new);
	}
}
