package skycasino.dice.render;

import skycasino.dice.config.CabinetTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The presentation for a 7 — an Archfiend Dye, from either dice.
 * <p>
 * Deliberately not a recoloured coin jackpot: no gold fountain, no counting
 * payout. This is the rarest outcome in the mod, so it gets the longest and
 * most elaborate sequence, built around the item itself in its own crimson and
 * gold palette.
 * <p>
 * Staged as: a crimson flash, a slow crest of light behind the cabinet, the dye
 * rising and hanging above the machine while it pulses, orbiting embers, and
 * the name landing underneath.
 */
public final class DyeEffects {
	private static final long FLASH_MS = 360;
	private static final long RISE_MS = 700;
	private static final long NAME_DELAY_MS = 900;
	private static final long NAME_PUNCH_MS = 240;

	private static final int EMBER_COUNT = 28;
	private static final int RAY_COUNT = 18;

	private static final String TITLE = "ARCHFIEND DYE";

	private static final float REST_SCALE = 3.0f;

	private DyeEffects() {
	}

	/** Deep crimson wash at the moment of reveal. */
	public static int screenTint(long elapsedMs, float alpha) {
		if (elapsedMs >= FLASH_MS) {
			return 0;
		}

		float t = 1.0f - elapsedMs / (float) FLASH_MS;
		return Draw.fade(0xFFFFD8E4, alpha * t * t * 0.9f);
	}

	/** A heavier, slower rumble than the coin jackpot. */
	public static float shakeAmount(long elapsedMs) {
		if (elapsedMs > 1100) {
			return 0.0f;
		}

		float decay = 1.0f - elapsedMs / 1100.0f;
		return decay * decay * 6.0f;
	}

	/** Behind the cabinet: a slow crimson-and-gold crest of light. */
	public static void drawBackdrop(GuiGraphicsExtractor g, long elapsedMs, float alpha, int artW,
			int artH) {
		int cx = artW / 2;
		int cy = artH / 2;

		float spin = elapsedMs / 4200.0f;
		int rayLength = Math.round(artW * 1.15f);
		int rayWidth = Math.round(artW * 0.09f);

		for (int i = 0; i < RAY_COUNT; i++) {
			float angle = (float) (spin * Math.PI * 2 + i * (Math.PI * 2 / RAY_COUNT));
			float brightness = 0.18f + 0.10f * (float) Math.sin(elapsedMs / 220.0 + i);
			boolean goldRay = i % 3 == 0;
			int colour = goldRay ? DyeArt.GOLD_LIGHT : DyeArt.MAROON_LIGHT;

			g.pose().pushMatrix();
			g.pose().translate(cx * Pixel.P, cy * Pixel.P);
			g.pose().rotate(angle);

			for (int step = 0; step < 5; step++) {
				float t = step / 5.0f;
				int w = Math.round(rayWidth * (0.3f + t));
				int y0 = Math.round(rayLength * t);
				int y1 = Math.round(rayLength * (t + 1.0f / 5.0f));
				g.fill(-w * Pixel.P / 2, -y1 * Pixel.P, w * Pixel.P / 2, -y0 * Pixel.P,
						Draw.fade(colour, alpha * brightness * (1.0f - t)));
			}

			g.pose().popMatrix();
		}
	}

	/** Over the cabinet: the item, its embers, and the name. */
	public static void draw(GuiGraphicsExtractor g, Font font, long elapsedMs, float alpha,
			int artW, int artH) {
		int cx = artW / 2;
		int restY = Math.round(artH * 0.30f);

		drawEmbers(g, elapsedMs, alpha, cx, artH);
		drawItem(g, elapsedMs, alpha, cx, restY);
		drawName(g, font, elapsedMs, alpha, artW, artH);
	}

	/**
	 * The dye rises out of the machine, overshoots slightly, and then hangs
	 * with a slow bob and a pulsing halo.
	 */
	private static void drawItem(GuiGraphicsExtractor g, long elapsedMs, float alpha, int cx,
			int restY) {
		float rise = Math.min(1.0f, elapsedMs / (float) RISE_MS);
		float eased = easeOutBack(rise);

		int startY = Math.round(restY + 34);
		int y = Math.round(startY + (restY - startY) * eased);

		if (elapsedMs > RISE_MS) {
			y += Math.round((float) Math.sin((elapsedMs - RISE_MS) / 420.0) * 2.0f);
		}

		// Halo behind the item, breathing in and out.
		float pulse = (float) (0.5 + 0.5 * Math.sin(elapsedMs / 260.0));
		int haloRadius = Math.round(12 + pulse * 3);

		for (int ring = 3; ring >= 1; ring--) {
			Pixel.circle(g, cx, y, haloRadius + ring * 2,
					Draw.fade(DyeArt.MAROON_LIGHT, alpha * 0.16f * (4 - ring) / 3.0f));
		}

		// Item grows into place as it rises.
		int unit = Math.max(1, Math.round(1.0f + 2.0f * Math.min(1.0f, rise * 1.4f)));
		DyeArt.draw(g, cx, y, unit, alpha);

		drawSparkleRing(g, elapsedMs, alpha, cx, y, haloRadius + 8);
	}

	/** Four twinkles orbiting the item. */
	private static void drawSparkleRing(GuiGraphicsExtractor g, long elapsedMs, float alpha, int cx,
			int cy, int radius) {
		for (int i = 0; i < 4; i++) {
			double angle = elapsedMs / 700.0 + i * (Math.PI / 2);
			int x = cx + (int) Math.round(Math.cos(angle) * radius);
			int y = cy + (int) Math.round(Math.sin(angle) * radius * 0.6);

			float twinkle = 0.5f + 0.5f * (float) Math.sin(elapsedMs / 150.0 + i);
			int size = 1 + Math.round(twinkle * 2);
			int c = Draw.fade(DyeArt.GOLD_LIGHT, alpha * (0.4f + twinkle * 0.6f));

			Pixel.rect(g, x - size, y, size * 2 + 1, 1, c);
			Pixel.rect(g, x, y - size, 1, size * 2 + 1, c);
		}
	}

	/** Embers drifting upward, crimson fading to gold. */
	private static void drawEmbers(GuiGraphicsExtractor g, long elapsedMs, float alpha, int cx,
			int artH) {
		float seconds = elapsedMs / 1000.0f;

		for (int i = 0; i < EMBER_COUNT; i++) {
			float delay = (i % 10) * 0.11f;
			float t = seconds - delay;

			if (t <= 0.0f) {
				continue;
			}

			// Wrap so embers keep flowing for the whole sequence.
			float cycle = 2.4f;
			float phase = t % cycle;
			float life = phase / cycle;

			float spread = ((i * 53 % 100) / 100.0f - 0.5f) * 2.0f;
			int x = cx + Math.round(spread * 34.0f + (float) Math.sin(t * 2.0 + i) * 4.0f);
			int y = Math.round(artH * 0.62f - phase * 30.0f);

			float fade = 1.0f - life;
			int size = life > 0.6f ? 1 : 2;
			int colour = life > 0.5f ? DyeArt.GOLD : DyeArt.MAROON_LIGHT;

			Pixel.rect(g, x, y, size, size, Draw.fade(colour, alpha * fade * 0.9f));
		}
	}

	/** The item name, landing under the cabinet after the item has risen. */
	private static void drawName(GuiGraphicsExtractor g, Font font, long elapsedMs, float alpha,
			int artW, int artH) {
		if (elapsedMs < NAME_DELAY_MS) {
			return;
		}

		long age = elapsedMs - NAME_DELAY_MS;
		float scale = REST_SCALE * punch(age);

		float pulse = (float) (0.5 + 0.5 * Math.sin(elapsedMs / 180.0));
		int fill = Draw.fade(Draw.lerpColour(DyeArt.GOLD, 0xFFFFFFFF, pulse * 0.6f), alpha);
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.bigOutlinedText(g, font, TITLE, artW / 2.0f, artH + 3, scale, fill, outline);

		String label = "RAREST DROP";
		int labelX = Pixel.centreX(font, label, 0, artW, 1);
		Pixel.textShadowed(g, font, label, labelX, artH + 14, 1,
				Draw.fade(DyeArt.MAROON_LIGHT, alpha), outline);
	}

	private static float punch(long age) {
		if (age >= NAME_PUNCH_MS) {
			return 1.0f;
		}

		float t = age / (float) NAME_PUNCH_MS;
		return 0.25f + 0.75f * easeOutBack(t);
	}

	private static float easeOutBack(float t) {
		float c1 = 1.7f;
		float c3 = c1 + 1.0f;
		float p = Math.min(1.0f, t) - 1.0f;
		return 1.0f + c3 * p * p * p + c1 * p * p;
	}
}
