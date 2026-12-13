package skycasino.dice.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small procedurally drawn icons.
 */
public final class Icons {
	private Icons() {
	}

	/**
	 * A heart, for the health change a roll caused.
	 * <p>
	 * Built as two overlapping lobes with a tapering point below, rather than
	 * a texture, so it stays sharp at any scale.
	 *
	 * @param size half-width of the heart
	 */
	public static void heart(GuiGraphicsExtractor g, int cx, int cy, int size, int argb) {
		if (size <= 1 || (argb >>> 24) == 0) {
			return;
		}

		int lobeRadius = Math.max(1, Math.round(size * 0.55f));
		int lobeOffsetX = Math.round(size * 0.45f);
		int lobeOffsetY = Math.round(size * 0.32f);

		Draw.circle(g, cx - lobeOffsetX, cy - lobeOffsetY, lobeRadius, argb);
		Draw.circle(g, cx + lobeOffsetX, cy - lobeOffsetY, lobeRadius, argb);

		// Lower point: taper from the widest part of the lobes down to a tip.
		int topY = cy - lobeOffsetY;
		int bottomY = cy + size;
		int startHalf = lobeOffsetX + lobeRadius;

		for (int y = topY; y <= bottomY; y++) {
			float t = (y - topY) / (float) Math.max(1, bottomY - topY);
			int half = Math.round(startHalf * (1.0f - t * t));

			if (half > 0) {
				g.fill(cx - half, y, cx + half, y + 1, argb);
			}
		}
	}

	/** A coin: gold ellipse with a lighter rim highlight. */
	public static void coin(GuiGraphicsExtractor g, int cx, int cy, int rx, int ry, float alpha) {
		Draw.ellipse(g, cx, cy, rx, ry, Draw.fade(0xFF8A6417, alpha));
		Draw.ellipse(g, cx, cy, Math.max(1, rx - 1), Math.max(1, ry - 1),
				Draw.fade(0xFFE8B84B, alpha));

		if (rx >= 3 && ry >= 3) {
			Draw.ellipse(g, cx - rx / 3, cy - ry / 3, Math.max(1, rx / 3), Math.max(1, ry / 3),
					Draw.fade(0xFFFFF3C4, alpha));
		}
	}
}
