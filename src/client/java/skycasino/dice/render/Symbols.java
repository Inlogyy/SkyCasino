package skycasino.dice.render;

import skycasino.dice.config.CabinetTheme;
import skycasino.dice.detect.DiceType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The six reel symbols, drawn on the cream window like the reference art.
 * <p>
 * 1-5 are big outlined numerals whose gold shifts from a dull bronze for a bad
 * roll to bright gold for a good one, so the result reads at a glance without
 * losing the gold-on-cream look. 6 is a money bag, since that result pays coins
 * rather than health.
 */
public final class Symbols {
	/** Numeral fill, running from bronze (face 1) to bright gold (face 5). */
	private static final int[] FACE_FILL = {
			0xFFA9702F, 0xFFC08432, 0xFFD39B36, 0xFFE8B63F, 0xFFFFD75C, 0xFFFFD75C
	};

	/** Slightly darker tone used for the numeral's lower half. */
	private static final int[] FACE_SHADE = {
			0xFF7E4E1E, 0xFF915D22, 0xFFA06E25, 0xFFB4872C, 0xFFC9A238, 0xFFC9A238
	};

	private static final int BAG_LIGHT = 0xFFFFD75C;
	private static final int BAG_MID = 0xFFD39B36;
	private static final int BAG_DARK = 0xFF7E4E1E;

	/** Gold for the coin face, red for the lucky seven. */
	private static final int COIN_COLOUR = 0xFFF2C14E;
	private static final int SEVEN_COLOUR = 0xFFE23B3B;

	private Symbols() {
	}

	/**
	 * The colour this face is drawn in, for anything outside the reels that
	 * wants to stay consistent with them - the stats chart, for instance.
	 */
	public static int faceColour(int face) {
		if (face == DiceType.COIN_FACE) {
			return COIN_COLOUR;
		}

		if (face == DiceType.DYE_FACE) {
			return SEVEN_COLOUR;
		}

		int index = Math.max(DiceType.MIN_FACE, Math.min(5, face)) - 1;
		return FACE_FILL[index];
	}

	/**
	 * Draws a face centred in a reel cell. All coordinates are grid units.
	 *
	 * @param value the face to draw, 1-6
	 * @param alpha overall overlay fade
	 */
	public static void draw(GuiGraphicsExtractor g, Font font, int value, int cellX, int cellY,
			int cellW, int cellH, float alpha) {
		int face = Math.max(DiceType.MIN_FACE, Math.min(DiceType.MAX_FACE, value));

		if (face == DiceType.COIN_FACE) {
			drawMoneyBag(g, cellX, cellY, cellW, cellH, alpha);
		} else if (face == DiceType.DYE_FACE) {
			drawLuckySeven(g, font, cellX, cellY, cellW, cellH, alpha);
		} else {
			drawNumeral(g, font, face, face - 1, cellX, cellY, cellW, cellH, alpha);
		}
	}

	/**
	 * The classic red-and-gold slot machine seven, used for the dye face so it
	 * is unmistakable on the reel among the plain gold numerals.
	 */
	private static void drawLuckySeven(GuiGraphicsExtractor g, Font font, int cellX, int cellY,
			int cellW, int cellH, float alpha) {
		String digit = "7";
		int scale = 4;

		float widthUnits = Pixel.textWidth(font, digit, scale);
		float heightUnits = 9.0f * scale / (float) Pixel.P;

		int x = Math.round(cellX + (cellW - widthUnits) / 2.0f);
		int y = Math.round(cellY + (cellH - heightUnits) / 2.0f);

		int outer = Draw.fade(CabinetTheme.OUTLINE, alpha);
		int gold = Draw.fade(0xFFF2C14E, alpha);
		int red = Draw.fade(0xFFE23B3B, alpha);

		// Two outline rings: dark on the outside, gold just inside it.
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				if (Math.abs(dx) == 2 || Math.abs(dy) == 2) {
					Pixel.text(g, font, digit, x + dx, y + dy, scale, outer);
				}
			}
		}

		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) {
					Pixel.text(g, font, digit, x + dx, y + dy, scale, gold);
				}
			}
		}

		Pixel.text(g, font, digit, x, y, scale, red);
	}

	/**
	 * Big numeral with a hard outline. Drawn as several offset copies rather
	 * than a font shadow so the outline is even on all sides, which is what
	 * makes it look like placed pixels instead of text.
	 */
	private static void drawNumeral(GuiGraphicsExtractor g, Font font, int value, int index,
			int cellX, int cellY, int cellW, int cellH, float alpha) {
		String digit = Integer.toString(value);
		int scale = 4;

		float widthUnits = Pixel.textWidth(font, digit, scale);
		float heightUnits = 9.0f * scale / (float) Pixel.P;

		int x = Math.round(cellX + (cellW - widthUnits) / 2.0f);
		int y = Math.round(cellY + (cellH - heightUnits) / 2.0f);

		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) {
					Pixel.text(g, font, digit, x + dx, y + dy, scale, outline);
				}
			}
		}

		Pixel.text(g, font, digit, x, y, scale, Draw.fade(FACE_FILL[index], alpha));

		// A band of the darker tone across the lower half gives the numeral
		// some weight without needing a gradient.
		int bandY = Math.round(y + heightUnits * 0.58f);
		int bandH = Math.max(1, Math.round(heightUnits * 0.18f));
		clipTextBand(g, font, digit, x, y, scale, bandY, bandH,
				Draw.fade(FACE_SHADE[index], alpha * 0.55f));
	}

	/**
	 * Overlays a horizontal slice of translucent shade across the numeral.
	 * Scissoring is avoided here because the clip rectangle's interaction with
	 * the matrix stack is not worth depending on, so the band is simply drawn
	 * over the glyph's bounding slice.
	 */
	private static void clipTextBand(GuiGraphicsExtractor g, Font font, String digit, int x, int y,
			int scale, int bandY, int bandH, int argb) {
		float widthUnits = Pixel.textWidth(font, digit, scale);
		Pixel.rect(g, x, bandY, Math.round(widthUnits), bandH, argb);
	}

	/** The jackpot symbol: a gold sack with a tied neck and a coin mark. */
	private static void drawMoneyBag(GuiGraphicsExtractor g, int cellX, int cellY, int cellW,
			int cellH, float alpha) {
		int bagW = Math.max(6, Math.round(cellW * 0.68f));
		int bagH = Math.max(6, Math.round(cellH * 0.66f));
		int cx = cellX + cellW / 2;
		int top = cellY + (cellH - bagH) / 2;

		int light = Draw.fade(BAG_LIGHT, alpha);
		int mid = Draw.fade(BAG_MID, alpha);
		int dark = Draw.fade(BAG_DARK, alpha);
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		for (int row = 0; row < bagH; row++) {
			float t = row / (float) Math.max(1, bagH - 1);
			int half = Math.max(1, Math.round(bagW * widthFactor(t) / 2.0f));

			// Outline first, then the body one unit inside it.
			Pixel.rect(g, cx - half - 1, top + row, half * 2 + 2, 1, outline);

			int colour = t < 0.22f ? dark : mid;
			Pixel.rect(g, cx - half, top + row, half * 2, 1, colour);

			if (t > 0.3f && half > 2) {
				Pixel.rect(g, cx - half + 1, top + row, Math.max(1, half - 1), 1, light);
			}
		}

		Pixel.rect(g, cx - bagW / 2, top - 1, bagW, 1, outline);
		Pixel.rect(g, cx - bagW / 2, top + bagH, bagW, 1, outline);

		// Tie around the neck.
		int tieY = top + Math.round(bagH * 0.2f);
		int tieHalf = Math.max(2, Math.round(bagW * widthFactor(0.22f) / 2.0f) + 1);
		Pixel.rect(g, cx - tieHalf, tieY, tieHalf * 2, Math.max(1, bagH / 10), dark);

		// Coin mark on the body.
		int markY = top + Math.round(bagH * 0.62f);
		Pixel.rect(g, cx - 1, markY - 2, 2, 5, dark);
		Pixel.rect(g, cx - 3, markY - 1, 6, 1, dark);
		Pixel.rect(g, cx - 3, markY + 1, 6, 1, dark);
	}

	/** Silhouette of the sack: narrow neck flaring to a wide, rounded base. */
	private static float widthFactor(float t) {
		if (t < 0.16f) {
			return 0.34f;
		}

		if (t < 0.55f) {
			float local = (t - 0.16f) / 0.39f;
			return 0.34f + 0.66f * smoothstep(local);
		}

		if (t < 0.9f) {
			return 1.0f;
		}

		float local = (t - 0.9f) / 0.1f;
		return 1.0f - 0.3f * smoothstep(local);
	}

	private static float smoothstep(float t) {
		float c = Math.max(0.0f, Math.min(1.0f, t));
		return c * c * (3.0f - 2.0f * c);
	}
}
