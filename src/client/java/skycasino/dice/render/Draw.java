package skycasino.dice.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/**
 * Small drawing helpers built on the primitives 26.2 gives us
 * ({@code fill} and {@code fillGradient}).
 * <p>
 * Curved shapes are drawn as horizontal scanlines: for each row we work out how
 * wide the shape is and fill a one-pixel-tall rectangle. At the sizes used here
 * that reads as a smooth edge, and it avoids needing any texture assets.
 */
public final class Draw {
	private Draw() {
	}

	/** Multiplies a colour's alpha, for fading the whole overlay in and out. */
	public static int fade(int argb, float factor) {
		return ARGB.multiplyAlpha(argb, factor);
	}

	public static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}

		g.fill(x, y, x + w, y + h, argb);
	}

	public static void verticalGradient(GuiGraphicsExtractor g, int x, int y, int w, int h,
			int topArgb, int bottomArgb) {
		if (w <= 0 || h <= 0) {
			return;
		}

		g.fillGradient(x, y, x + w, y + h, topArgb, bottomArgb);
	}

	/** Filled rectangle with rounded corners. */
	public static void roundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius,
			int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}

		int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));

		for (int row = 0; row < h; row++) {
			int inset = cornerInset(row, h, r);
			g.fill(x + inset, y + row, x + w - inset, y + row + 1, argb);
		}
	}

	/** Rounded rectangle with a vertical gradient. */
	public static void roundedGradient(GuiGraphicsExtractor g, int x, int y, int w, int h,
			int radius, int topArgb, int bottomArgb) {
		if (w <= 0 || h <= 0) {
			return;
		}

		int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));

		for (int row = 0; row < h; row++) {
			int inset = cornerInset(row, h, r);
			float t = h <= 1 ? 0.0f : row / (float) (h - 1);
			g.fill(x + inset, y + row, x + w - inset, y + row + 1, lerpColour(topArgb, bottomArgb, t));
		}
	}

	/** Outline-only rounded rectangle, drawn as a border of given thickness. */
	public static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h,
			int radius, int thickness, int argb) {
		if (w <= 0 || h <= 0 || thickness <= 0 || (argb >>> 24) == 0) {
			return;
		}

		int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));

		for (int row = 0; row < h; row++) {
			int inset = cornerInset(row, h, r);
			boolean capRow = row < thickness || row >= h - thickness;

			if (capRow) {
				g.fill(x + inset, y + row, x + w - inset, y + row + 1, argb);
			} else {
				g.fill(x + inset, y + row, x + inset + thickness, y + row + 1, argb);
				g.fill(x + w - inset - thickness, y + row, x + w - inset, y + row + 1, argb);
			}
		}
	}

	/** How far in from the edge this row starts, to round the corners off. */
	private static int cornerInset(int row, int h, int r) {
		if (r <= 0) {
			return 0;
		}

		int distance;

		if (row < r) {
			distance = r - row - 1;
		} else if (row >= h - r) {
			distance = row - (h - r);
		} else {
			return 0;
		}

		double dx = r - Math.sqrt(Math.max(0.0, r * r - distance * distance));
		return (int) Math.round(dx);
	}

	/** Filled circle, used for the marquee bulbs and coin effects. */
	public static void circle(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb) {
		if (radius <= 0 || (argb >>> 24) == 0) {
			return;
		}

		for (int dy = -radius; dy <= radius; dy++) {
			double halfWidth = Math.sqrt(Math.max(0.0, radius * radius - dy * dy));
			int hw = (int) Math.round(halfWidth);

			if (hw > 0) {
				g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 1, argb);
			}
		}
	}

	/** Blends two ARGB colours. */
	public static int lerpColour(int from, int to, float t) {
		float clamped = Math.max(0.0f, Math.min(1.0f, t));

		int a = lerpChannel(from >>> 24, to >>> 24, clamped);
		int r = lerpChannel((from >> 16) & 0xFF, (to >> 16) & 0xFF, clamped);
		int gg = lerpChannel((from >> 8) & 0xFF, (to >> 8) & 0xFF, clamped);
		int b = lerpChannel(from & 0xFF, to & 0xFF, clamped);

		return ARGB.color(a, r, gg, b);
	}

	private static int lerpChannel(int from, int to, float t) {
		return Math.round(from + (to - from) * t);
	}

	/** Filled ellipse. Squashing the width is how spinning coins are drawn. */
	public static void ellipse(GuiGraphicsExtractor g, int cx, int cy, int rx, int ry, int argb) {
		if (rx <= 0 || ry <= 0 || (argb >>> 24) == 0) {
			return;
		}

		for (int dy = -ry; dy <= ry; dy++) {
			double scale = 1.0 - (dy / (double) ry) * (dy / (double) ry);

			if (scale <= 0.0) {
				continue;
			}

			int hw = (int) Math.round(rx * Math.sqrt(scale));

			if (hw > 0) {
				g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 1, argb);
			}
		}
	}

	/** Hollow circle, used for expanding shockwaves. */
	public static void ring(GuiGraphicsExtractor g, int cx, int cy, int radius, int thickness,
			int argb) {
		if (radius <= 0 || thickness <= 0 || (argb >>> 24) == 0) {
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
				g.fill(cx - outerHalf, cy + dy, cx + outerHalf, cy + dy + 1, argb);
			} else {
				g.fill(cx - outerHalf, cy + dy, cx - innerHalf, cy + dy + 1, argb);
				g.fill(cx + innerHalf, cy + dy, cx + outerHalf, cy + dy + 1, argb);
			}
		}
	}

	/**
	 * Soft radial glow, built from a few translucent circles. Cheaper than a
	 * per-pixel gradient and reads the same at these sizes.
	 */
	public static void glow(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb,
			int layers) {
		for (int i = layers; i >= 1; i--) {
			float t = i / (float) layers;
			circle(g, cx, cy, Math.round(radius * t), multiplyAlphaSafe(argb, (1.0f - t) * 0.5f));
		}
	}

	private static int multiplyAlphaSafe(int argb, float factor) {
		int alpha = Math.round(((argb >>> 24) & 0xFF) * Math.max(0.0f, factor));
		return (Math.min(255, alpha) << 24) | (argb & 0x00FFFFFF);
	}

	/** Four-point twinkle: a bright cross with a smaller diagonal cross. */
	public static void sparkle(GuiGraphicsExtractor g, int cx, int cy, int size, int argb) {
		if (size <= 0 || (argb >>> 24) == 0) {
			return;
		}

		int thin = Math.max(1, size / 5);
		g.fill(cx - size, cy - thin / 2, cx + size, cy - thin / 2 + thin, argb);
		g.fill(cx - thin / 2, cy - size, cx - thin / 2 + thin, cy + size, argb);
		circle(g, cx, cy, Math.max(1, thin), argb);
	}
}
