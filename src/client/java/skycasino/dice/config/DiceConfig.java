package skycasino.dice.config;

/**
 * Plain holder for user settings. Serialised to JSON as-is, so field names are
 * the config file keys. Every field must have a sane default, because a config
 * file written by an older version of the mod will simply be missing the newer
 * fields.
 * <p>
 * The skip keybind is deliberately NOT stored here: it lives in Minecraft's own
 * options.txt via {@code KeyMapping}, so it shows up in the vanilla Controls
 * screen like any other keybind.
 */
public class DiceConfig {
	/** Master switch. When false the mod does nothing at all. */
	public boolean enabled = true;

	/** Base length of the reel stop sequence, in milliseconds. */
	public int animationDurationMs = 2600;

	/** Timing/easing preset for the stop sequence. */
	public AnimationStyle animationStyle = AnimationStyle.CLASSIC;

	/** Colour scheme for the cabinet. */
	public CabinetTheme cabinetTheme = CabinetTheme.PURPLE_GOLD;

	/** 0.0 - 1.0, applied on top of Minecraft's own master volume. */
	public float soundVolume = 0.8f;

	/** Show the animation for a normal Archfiend Dice. */
	public boolean showArchfiendDice = true;

	/**
	 * Show the animation for a High Class Archfiend Dice.
	 * Not implemented in v1 - the setting exists so the config file does not
	 * change shape when support is added.
	 */
	public boolean showHighClassArchfiendDice = true;

	/** Horizontal offset from screen centre, in scaled GUI pixels. */
	public int posX = 0;

	/** Vertical offset from screen centre, in scaled GUI pixels. */
	public int posY = 0;

	/** Size multiplier for the whole machine. */
	public float scale = 1.0f;

	/**
	 * How long to keep spinning after Hypixel's result has been parsed, before
	 * the reels begin stopping. Deliberately separate from animationDurationMs.
	 */
	public int postResultDelayMs = 700;

	/**
	 * How long to keep spinning while waiting for a result that never arrives
	 * before giving up and closing with nothing shown.
	 */
	public int resultTimeoutMs = 15000;

	/**
	 * Sends a party-chat message when a coin jackpot or a dye lands.
	 * <p>
	 * Off by default on purpose: this posts a real message from your account,
	 * and automated chat can read as spam to other players. It is rate-limited
	 * to one message a minute whatever the templates say.
	 */
	public boolean announceEnabled = false;

	/** Placeholders: {coins}, {dice}, {face}. */
	public String announceArchfiendJackpot =
			"JACKPOT! I just rolled a 6 and won {coins} coins from my {dice}!";

	public String announceHighClassJackpot =
			"JACKPOT! I just rolled a 6 and won {coins} coins from my {dice}!";

	public String announceDye = "I just rolled a 7 and got an Archfiend Dye from my {dice}!";

	/** Clamps every value into a usable range. Called after loading. */
	public void sanitise() {
		animationDurationMs = clamp(animationDurationMs, 400, 15000);
		soundVolume = clamp(soundVolume, 0.0f, 1.0f);
		posX = clamp(posX, -2000, 2000);
		posY = clamp(posY, -2000, 2000);
		scale = clamp(scale, 0.25f, 4.0f);
		postResultDelayMs = clamp(postResultDelayMs, 0, 10000);
		resultTimeoutMs = clamp(resultTimeoutMs, 1000, 120000);

		if (animationStyle == null) {
			animationStyle = AnimationStyle.CLASSIC;
		}

		if (cabinetTheme == null) {
			cabinetTheme = CabinetTheme.PURPLE_GOLD;
		}
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}
}
