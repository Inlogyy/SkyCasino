package skycasino.dice.config;

/**
 * Colour schemes for the cabinet.
 * <p>
 * Every theme keeps the same three-part structure as the reference art: a
 * coloured cabinet, a near-black inner housing behind the reels, and cream reel
 * windows. Only the cabinet, trim and accent change, so the numerals stay
 * readable whichever theme is picked.
 */
public enum CabinetTheme {
	PURPLE_GOLD("Purple & Gold",
			0xFF7B3FA0, 0xFF4A2463, 0xFF2E1540,
			0xFFF2C14E, 0xFF9A7320,
			0xFF1B1C33, 0xFF0E0F1C,
			0xFFE24B6A),

	TEAL_GOLD("Teal & Gold",
			0xFF1F8A8C, 0xFF106063, 0xFF0A3C3F,
			0xFFF2C14E, 0xFF9A7320,
			0xFF10202E, 0xFF081420,
			0xFFE2734B),

	MIDNIGHT_GOLD("Midnight & Gold",
			0xFF2C3C6B, 0xFF1A2342, 0xFF0E1428,
			0xFFF2C14E, 0xFF9A7320,
			0xFF0B0F1C, 0xFF05070F,
			0xFFE24B4B),

	EMERALD_GOLD("Emerald & Gold",
			0xFF1E7A43, 0xFF115029, 0xFF0A3319,
			0xFFF2C14E, 0xFF9A7320,
			0xFF0C1A14, 0xFF06100C,
			0xFFE24B4B);

	/** Cream reel window, shared by every theme so symbols always read. */
	public static final int WINDOW = 0xFFF3E7CB;
	public static final int WINDOW_SHADE = 0xFFD9C8A2;

	/** Near-black used for every pixel-art outline. */
	public static final int OUTLINE = 0xFF0A0710;

	private final String displayName;
	private final int body;
	private final int bodyDark;
	private final int bodyDarkest;
	private final int trim;
	private final int trimDark;
	private final int housing;
	private final int housingDark;
	private final int accent;

	CabinetTheme(String displayName, int body, int bodyDark, int bodyDarkest, int trim,
			int trimDark, int housing, int housingDark, int accent) {
		this.displayName = displayName;
		this.body = body;
		this.bodyDark = bodyDark;
		this.bodyDarkest = bodyDarkest;
		this.trim = trim;
		this.trimDark = trimDark;
		this.housing = housing;
		this.housingDark = housingDark;
		this.accent = accent;
	}

	public String displayName() {
		return displayName;
	}

	public int body() {
		return body;
	}

	public int bodyDark() {
		return bodyDark;
	}

	public int bodyDarkest() {
		return bodyDarkest;
	}

	public int trim() {
		return trim;
	}

	public int trimDark() {
		return trimDark;
	}

	public int housing() {
		return housing;
	}

	public int housingDark() {
		return housingDark;
	}

	/** Lever, buttons and other highlights that should pop off the cabinet. */
	public int accent() {
		return accent;
	}

	public CabinetTheme next() {
		CabinetTheme[] values = values();
		return values[(ordinal() + 1) % values.length];
	}
}
