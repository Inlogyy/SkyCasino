package skycasino.jerry.render;

import skycasino.jerry.reward.JerryBoxType;

/**
 * Pixel-art palette (ARGB). The machine body, outlines and red accents follow the reference slot-machine style; each
 * Jerry Box gets its own plate/rim/slice colours.
 */
public record WheelTheme(int plate, int plateLight, int plateDark, int sliceA, int sliceB, int sliceC, int label) {
	public static final int OUTLINE = 0xFF141418;
	public static final int CABINET = 0xFF2F2F37;
	public static final int CABINET_LIGHT = 0xFF4A4A55;
	public static final int CABINET_DARK = 0xFF1F1F26;
	public static final int CREAM = 0xFFF4EDDC;
	public static final int CREAM_SHADE = 0xFFD6CBB0;
	public static final int RED = 0xFFD2352F;
	public static final int RED_LIGHT = 0xFFF26A5E;
	public static final int RED_DARK = 0xFF8E1F1C;
	public static final int GOLD = 0xFFFFC21A;
	public static final int GOLD_LIGHT = 0xFFFFE680;
	public static final int GOLD_DARK = 0xFFB07A0A;
	public static final int BULB_ON = 0xFFFFF3B0;
	public static final int BULB_OFF = 0xFF5E5236;
	public static final int METAL = 0xFF9A9AA6;
	public static final int TEXT_DARK = 0xFF2B2B33;

	private static final WheelTheme GREEN = new WheelTheme(0xFF3FA535, 0xFF84DB72, 0xFF1F6019, 0xFF4CB844, 0xFFE8F5D6, 0xFF9AD98B, 0xFF9CFF7A);
	private static final WheelTheme BLUE = new WheelTheme(0xFF2F6FD0, 0xFF83B6FF, 0xFF173C7A, 0xFF3F86E6, 0xFFE3EEFF, 0xFF9CC2F5, 0xFF8FD3FF);
	private static final WheelTheme PURPLE = new WheelTheme(0xFF8A3FD1, 0xFFC391FF, 0xFF4A1F7A, 0xFF9D55E3, 0xFFF1E6FF, 0xFFC7A2EE, 0xFFE39BFF);
	private static final WheelTheme GOLDEN = new WheelTheme(0xFFE0A21B, 0xFFFFD86A, 0xFF8A5A08, 0xFFF2B52A, 0xFFFFF4D6, 0xFFE8CF8A, 0xFFFFE070);

	public static WheelTheme of(JerryBoxType box) {
		return switch (box) {
			case GREEN -> GREEN;
			case BLUE -> BLUE;
			case PURPLE -> PURPLE;
			case GOLDEN -> GOLDEN;
		};
	}
}
