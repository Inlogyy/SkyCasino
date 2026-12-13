package skycasino.dice.render;

import skycasino.dice.chat.DiceRollResult;
import skycasino.dice.config.CabinetTheme;
import skycasino.dice.detect.DiceType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The reveal for a health roll (faces 1-5 on either dice): the health Hypixel
 * gave or took, slamming in under the cabinet in big outlined pixel type like
 * the payout figure in the reference art.
 * <p>
 * Each face gets its own weight rather than one shared animation. The worst
 * roll lands in a washed-out grey-red with a hard shake and a dull thud; the
 * best arrives bright green with sparkles. The tier comes from the face value,
 * so it behaves the same on both dice despite their very different health
 * numbers.
 * <p>
 * The figure shown is always whatever was parsed from the message. If the
 * message carried no bonus, no number is drawn rather than a guessed one.
 */
public final class HealthEffects {
	private static final long PUNCH_MS = 190;
	private static final long HOLD_MS = 1350;
	private static final long FADE_MS = 550;

	/** Worst roll: drained, almost colourless red. */
	private static final int WORST = 0xFF8C4A4A;
	/** Ordinary loss. */
	private static final int LOSS = 0xFFFF5555;
	/** Ordinary gain. */
	private static final int GAIN = 0xFF6BE87A;
	/** Best roll: vivid, almost white-green. */
	private static final int BEST = 0xFFB6FFC2;

	/** Resting text scale. A whole number keeps the glyphs pixel-crisp. */
	private static final float REST_SCALE = 4.0f;

	/** Faces at or above this tier get sparkles around the number. */
	private static final float SPARKLE_TIER = 0.74f;

	private HealthEffects() {
	}

	public static long totalDurationMs() {
		return PUNCH_MS + HOLD_MS + FADE_MS;
	}

	/**
	 * How good the roll was, 0 for the worst face and 1 for the best health
	 * face. Derived from the face rather than the health figure so it means the
	 * same thing on a dice that swings by 60 and one that swings by 300.
	 */
	private static float tier(DiceRollResult result) {
		int highestHealthFace = DiceType.COIN_FACE - 1;
		float span = highestHealthFace - DiceType.MIN_FACE;
		float t = (result.value() - DiceType.MIN_FACE) / span;
		return Math.max(0.0f, Math.min(1.0f, t));
	}

	/** Colour for this face, running worst-red through to best-green. */
	private static int colourFor(DiceRollResult result) {
		float t = tier(result);

		if (t < 0.5f) {
			return Draw.lerpColour(WORST, LOSS, t / 0.5f);
		}

		return Draw.lerpColour(GAIN, BEST, (t - 0.5f) / 0.5f);
	}

	/**
	 * Only bad rolls shake, and the worse the face the harder it hits. Decays
	 * quickly either way.
	 */
	public static float shakeAmount(DiceRollResult result, long elapsedMs) {
		if (result == null || !result.isHealthLoss() || elapsedMs > 420) {
			return 0.0f;
		}

		float severity = 1.0f - tier(result) / 0.5f;

		if (severity <= 0.0f) {
			return 0.0f;
		}

		float decay = 1.0f - elapsedMs / 420.0f;
		return decay * decay * Math.min(1.0f, severity) * 4.0f;
	}

	/** Brief full-screen tint, drawn in screen space before the cabinet. */
	public static int screenTint(DiceRollResult result, long elapsedMs, float alpha) {
		if (result == null || !result.hasHealthBonus() || elapsedMs > 280) {
			return 0;
		}

		// The worst roll washes the screen harder than a mild one.
		float weight = result.isHealthLoss() ? 1.0f - tier(result) : tier(result);
		float strength = (1.0f - elapsedMs / 280.0f) * (0.16f + 0.20f * weight);
		return Draw.fade((colourFor(result) & 0x00FFFFFF) | 0xFF000000, alpha * strength);
	}

	/**
	 * @param elapsedMs how long the result has been on screen
	 * @param artW      cabinet width in grid units
	 * @param artH      cabinet height in grid units
	 */
	public static void draw(GuiGraphicsExtractor g, Font font, DiceRollResult result,
			long elapsedMs, float alpha, int artW, int artH) {
		if (!result.hasHealthBonus()) {
			return;
		}

		float fade = fadeFactor(elapsedMs);

		if (fade <= 0.0f) {
			return;
		}

		float scale = REST_SCALE * punchScale(elapsedMs);
		float rise = riseOffset(elapsedMs);
		float combined = alpha * fade;
		float t = tier(result);

		boolean loss = result.isHealthLoss();
		int fill = Draw.fade(colourFor(result), combined);
		int outline = Draw.fade(CabinetTheme.OUTLINE, combined);

		String text = result.formattedHealthBonus();
		float centreX = artW / 2.0f;
		float y = artH + 3 - rise;

		if (t >= SPARKLE_TIER) {
			drawSparkles(g, elapsedMs, combined, Math.round(centreX), Math.round(y) + 5);
		}

		Pixel.bigOutlinedText(g, font, text, centreX, y, scale, fill, outline);
		drawHeart(g, font, text, centreX, y, scale, combined, colourFor(result), loss);

		String label = labelFor(result, t);
		int labelX = Pixel.centreX(font, label, 0, artW, 1);
		Pixel.textShadowed(g, font, label, labelX, Math.round(y + 12), 1, fill, outline);
	}

	private static String labelFor(DiceRollResult result, float tier) {
		if (result.isHealthLoss()) {
			return tier <= 0.01f ? "BRUTAL" : "HEALTH LOST";
		}

		return tier >= 0.99f ? "EXCELLENT" : "HEALTH GAINED";
	}

	/** Twinkles around the number, only on the best rolls. */
	private static void drawSparkles(GuiGraphicsExtractor g, long elapsedMs, float alpha, int cx,
			int cy) {
		for (int i = 0; i < 6; i++) {
			double angle = elapsedMs / 520.0 + i * (Math.PI / 3);
			int x = cx + (int) Math.round(Math.cos(angle) * 30);
			int y = cy + (int) Math.round(Math.sin(angle) * 9);

			float twinkle = 0.5f + 0.5f * (float) Math.sin(elapsedMs / 140.0 + i);
			int size = 1 + Math.round(twinkle * 2);
			int c = Draw.fade(BEST, alpha * twinkle * 0.9f);

			Pixel.rect(g, x - size, y, size * 2 + 1, 1, c);
			Pixel.rect(g, x, y - size, 1, size * 2 + 1, c);
		}
	}

	/** Sits just right of the number, matching its colour. */
	private static void drawHeart(GuiGraphicsExtractor g, Font font, String text, float centreX,
			float y, float scale, float alpha, int colour, boolean loss) {
		float halfWidth = font.width(text) * scale / 2.0f / Pixel.P;
		int heartX = Math.round(centreX + halfWidth + 5);
		int heartY = Math.round(y + 4);
		int size = 4;

		int fill = Draw.fade(colour, alpha);
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.circleOutlined(g, heartX - 2, heartY - 1, 2, fill, outline);
		Pixel.circleOutlined(g, heartX + 2, heartY - 1, 2, fill, outline);

		for (int row = 0; row < size; row++) {
			int half = size - row;
			Pixel.rect(g, heartX - half - 1, heartY + row, half * 2 + 2, 1, outline);
			Pixel.rect(g, heartX - half, heartY + row, half * 2, 1, fill);
		}

		// A broken heart for a loss: a notch bitten out of the middle.
		if (loss) {
			Pixel.rect(g, heartX, heartY - 3, 1, 5, outline);
		}
	}

	/** Overshoots then settles, so the number lands with some weight. */
	private static float punchScale(long elapsedMs) {
		if (elapsedMs >= PUNCH_MS) {
			return 1.0f;
		}

		float t = elapsedMs / (float) PUNCH_MS;
		float c1 = 1.9f;
		float c3 = c1 + 1.0f;
		float p = t - 1.0f;
		float eased = 1.0f + c3 * p * p * p + c1 * p * p;
		return 0.35f + 0.65f * eased;
	}

	private static float riseOffset(long elapsedMs) {
		if (elapsedMs <= PUNCH_MS) {
			return 0.0f;
		}

		float t = (elapsedMs - PUNCH_MS) / (float) (HOLD_MS + FADE_MS);
		return Math.min(1.0f, t) * 8.0f;
	}

	private static float fadeFactor(long elapsedMs) {
		long fadeStart = PUNCH_MS + HOLD_MS;

		if (elapsedMs < fadeStart) {
			return 1.0f;
		}

		float t = (elapsedMs - fadeStart) / (float) FADE_MS;
		return Math.max(0.0f, 1.0f - t);
	}
}
