package skycasino.dice.render;

import skycasino.dice.config.CabinetTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The presentation for a result of 6, which pays coins.
 * <p>
 * The amount is supplied by the caller from the dice type - 15,000,000 for the
 * normal dice, 100,000,000 for High Class - so it is never hardcoded here.
 * <p>
 * Staged over the whole result display: a flash and shockwaves, a rotating
 * sunburst behind the cabinet, a coin fountain, and a payout figure counting up
 * under the machine. Everything is drawn on the same chunky grid as the
 * cabinet, and is a pure function of how long the result has been on screen, so
 * it plays identically every time regardless of frame rate.
 */
public final class JackpotEffects {

	private static final long FLASH_MS = 300;
	private static final long COUNT_START_MS = 400;
	private static final long COUNT_UP_MS = 1700;

	private static final int COIN_COUNT = 46;
	private static final int RAY_COUNT = 14;
	private static final int SPARKLE_COUNT = 14;

	private static final int GOLD = 0xFFF2C14E;
	private static final int GOLD_LIGHT = 0xFFFFF3C4;
	private static final int GOLD_DEEP = 0xFF8A6417;

	private static final float REST_SCALE = 4.0f;

	private JackpotEffects() {
	}

	/** Full-screen gold flash, drawn in screen space before the cabinet. */
	public static int screenTint(long elapsedMs, float alpha) {
		if (elapsedMs >= FLASH_MS) {
			return 0;
		}

		float t = 1.0f - elapsedMs / (float) FLASH_MS;
		return Draw.fade(0xFFFFF6D8, alpha * t * t * 0.85f);
	}

	/** Cabinet rumble, strongest at the moment of reveal. */
	public static float shakeAmount(long elapsedMs) {
		if (elapsedMs > 900) {
			return 0.0f;
		}

		float decay = 1.0f - elapsedMs / 900.0f;
		return decay * decay * 5.0f;
	}

	/**
	 * Behind the cabinet: a rotating sunburst so the machine reads as sitting
	 * in a spotlight.
	 */
	public static void drawBackdrop(GuiGraphicsExtractor g, long elapsedMs, float alpha, int artW,
			int artH) {
		int cx = artW / 2;
		int cy = artH / 2;

		float spin = elapsedMs / 2600.0f;
		int rayLength = Math.round(artW * 1.1f);
		int rayWidth = Math.round(artW * 0.12f);

		for (int i = 0; i < RAY_COUNT; i++) {
			float angle = (float) (spin * Math.PI * 2 + i * (Math.PI * 2 / RAY_COUNT));
			float brightness = 0.20f + 0.10f * (float) Math.sin(elapsedMs / 180.0 + i);

			g.pose().pushMatrix();
			g.pose().translate(cx * Pixel.P, cy * Pixel.P);
			g.pose().rotate(angle);

			// Wedge approximated by a tapering stack of blocks.
			for (int step = 0; step < 5; step++) {
				float t = step / 5.0f;
				int w = Math.round(rayWidth * (0.3f + t));
				int y0 = Math.round(rayLength * t);
				int y1 = Math.round(rayLength * (t + 1.0f / 5.0f));
				g.fill(-w * Pixel.P / 2, -y1 * Pixel.P, w * Pixel.P / 2, -y0 * Pixel.P,
						Draw.fade(GOLD_LIGHT, alpha * brightness * (1.0f - t)));
			}

			g.pose().popMatrix();
		}
	}

	/** Over the cabinet: shockwaves, coins, sparkles and the payout figure. */
	public static void draw(GuiGraphicsExtractor g, Font font, long elapsedMs, float alpha,
			int artW, int artH, long payout) {
		drawShockwaves(g, elapsedMs, alpha, artW / 2, artH / 2, artW);
		drawCoinFountain(g, elapsedMs, alpha, artW, artH);
		drawSparkles(g, elapsedMs, alpha, artW, artH);
		drawPayout(g, font, elapsedMs, alpha, artW, artH, payout);
	}

	private static void drawShockwaves(GuiGraphicsExtractor g, long elapsedMs, float alpha, int cx,
			int cy, int artW) {
		for (int wave = 0; wave < 3; wave++) {
			long age = elapsedMs - wave * 220L;

			if (age < 0 || age > 900) {
				continue;
			}

			float t = age / 900.0f;
			int radius = Math.round(artW * 0.18f + artW * 0.7f * t);
			int thickness = Math.max(1, Math.round(3 * (1.0f - t)));
			drawRing(g, cx, cy, radius, thickness, Draw.fade(GOLD_LIGHT, alpha * (1.0f - t) * 0.8f));
		}
	}

	/** Hollow blocky circle. */
	private static void drawRing(GuiGraphicsExtractor g, int cx, int cy, int radius, int thickness,
			int argb) {
		if (radius <= 0 || (argb >>> 24) == 0) {
			return;
		}

		int inner = Math.max(0, radius - thickness);

		for (int dy = -radius; dy <= radius; dy++) {
			int outerHalf = (int) Math.round(Math.sqrt(Math.max(0.0, radius * radius - dy * dy)));

			if (outerHalf <= 0) {
				continue;
			}

			int innerHalf = Math.abs(dy) >= inner
					? 0
					: (int) Math.round(Math.sqrt(Math.max(0.0, inner * inner - dy * dy)));

			if (innerHalf <= 0) {
				Pixel.rect(g, cx - outerHalf, cy + dy, outerHalf * 2, 1, argb);
			} else {
				Pixel.rect(g, cx - outerHalf, cy + dy, outerHalf - innerHalf, 1, argb);
				Pixel.rect(g, cx + innerHalf, cy + dy, outerHalf - innerHalf, 1, argb);
			}
		}
	}

	/**
	 * Coins launched upward and outward, falling under gravity. Each coin's
	 * width oscillates so it reads as tumbling end over end.
	 */
	private static void drawCoinFountain(GuiGraphicsExtractor g, long elapsedMs, float alpha,
			int artW, int artH) {
		int originX = artW / 2;
		int originY = Math.round(artH * 0.55f);

		for (int i = 0; i < COIN_COUNT; i++) {
			float delay = (i % 12) * 0.055f + (i / 12) * 0.16f;
			float t = elapsedMs / 1000.0f - delay;

			if (t <= 0.0f || t > 2.6f) {
				continue;
			}

			float spread = ((i * 37 % 100) / 100.0f - 0.5f) * 2.0f;
			float x = originX + spread * 58.0f * t;
			float y = originY - (52.0f + (i % 7) * 9.0f) * t + 74.0f * t * t;

			float life = t / 2.6f;
			float fade = life > 0.75f ? (1.0f - life) / 0.25f : 1.0f;

			if (fade <= 0.0f) {
				continue;
			}

			int ry = 2 + (i % 2);
			// |cos| gives the flat-on / edge-on cycle of a spinning coin.
			int rx = Math.max(1, Math.round(ry * Math.abs((float) Math.cos(t * 7.0 + i))));

			drawCoin(g, Math.round(x), Math.round(y), rx, ry, alpha * fade);
		}
	}

	private static void drawCoin(GuiGraphicsExtractor g, int cx, int cy, int rx, int ry,
			float alpha) {
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);
		int gold = Draw.fade(GOLD, alpha);
		int light = Draw.fade(GOLD_LIGHT, alpha);

		for (int dy = -ry; dy <= ry; dy++) {
			double scale = 1.0 - (dy / (double) ry) * (dy / (double) ry);

			if (scale <= 0.0) {
				continue;
			}

			int half = Math.max(1, (int) Math.round(rx * Math.sqrt(scale)));
			Pixel.rect(g, cx - half - 1, cy + dy, half * 2 + 2, 1, outline);
			Pixel.rect(g, cx - half, cy + dy, half * 2, 1, dy < 0 ? light : gold);
		}
	}

	private static void drawSparkles(GuiGraphicsExtractor g, long elapsedMs, float alpha, int artW,
			int artH) {
		for (int i = 0; i < SPARKLE_COUNT; i++) {
			float phase = (elapsedMs / 620.0f + i * 0.37f) % 1.0f;
			float twinkle = (float) Math.sin(phase * Math.PI);

			if (twinkle <= 0.05f) {
				continue;
			}

			// Fixed scatter so sparkles sit in the same places each time.
			int x = (int) ((i * 79 % 100) / 100.0f * artW);
			int y = (int) ((i * 43 % 100) / 100.0f * artH);
			int size = 1 + Math.round(twinkle * 3);
			int c = Draw.fade(GOLD_LIGHT, alpha * twinkle * 0.9f);

			Pixel.rect(g, x - size, y, size * 2 + 1, 1, c);
			Pixel.rect(g, x, y - size, 1, size * 2 + 1, c);
		}
	}

	/** The payout figure under the cabinet, counting up then locking in. */
	private static void drawPayout(GuiGraphicsExtractor g, Font font, long elapsedMs, float alpha,
			int artW, int artH, long payout) {
		if (elapsedMs < COUNT_START_MS) {
			return;
		}

		float t = Math.min(1.0f, (elapsedMs - COUNT_START_MS) / (float) COUNT_UP_MS);
		float eased = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
		long shown = (long) (payout * eased);
		boolean done = t >= 1.0f;

		String text = "+" + format(shown) + (done ? "!" : "");
		boolean flash = done && (elapsedMs / 130L) % 2 == 0;

		int fill = Draw.fade(flash ? 0xFFFFFFFF : GOLD_LIGHT, alpha);
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		// Settles to a whole-number scale so the glyphs finish crisp.
		float scale = REST_SCALE * (done ? 1.0f : 0.82f + 0.18f * eased);

		Pixel.bigOutlinedText(g, font, text, artW / 2.0f, artH + 3, scale, fill, outline);

		String label = "COINS";
		int labelX = Pixel.centreX(font, label, 0, artW, 1);
		Pixel.textShadowed(g, font, label, labelX, artH + 15, 1, Draw.fade(GOLD, alpha), outline);
	}

	private static String format(long value) {
		StringBuilder digits = new StringBuilder(Long.toString(value));

		for (int insertAt = digits.length() - 3; insertAt > 0; insertAt -= 3) {
			digits.insert(insertAt, ',');
		}

		return digits.toString();
	}

	/** Kept for the pill banner, which handles its own JACKPOT text. */
	public static int goldDeep() {
		return GOLD_DEEP;
	}
}
