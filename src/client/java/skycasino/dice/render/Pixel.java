package skycasino.dice.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Drawing in chunky "art pixels".
 * <p>
 * The whole cabinet is laid out on a coarse grid and every block is drawn as a
 * {@link #P}x{@link #P} square, which is what gives the deliberate pixel-art
 * look of the reference: hard edges, stepped curves and no gradients. Working
 * in grid units also keeps the layout readable, since one unit is one visible
 * block rather than an arbitrary fraction of a pixel.
 */
public final class Pixel {
	/** GUI pixels per art pixel. */
	public static final int P = 3;

	private Pixel() {
	}

	/** Converts a grid coordinate to GUI pixels. */
	public static int at(int gridUnits) {
		return gridUnits * P;
	}

	public static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}

		g.fill(x * P, y * P, (x + w) * P, (y + h) * P, argb);
	}

	/** Filled block with a one-unit outline drawn just outside it. */
	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill,
			int outline) {
		outline(g, x - 1, y - 1, w + 2, h + 2, 1, outline);
		rect(g, x, y, w, h, fill);
	}

	/** Hollow rectangle, {@code thickness} units wide, drawn inside the bounds. */
	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int thickness,
			int argb) {
		if (w <= 0 || h <= 0 || thickness <= 0 || (argb >>> 24) == 0) {
			return;
		}

		rect(g, x, y, w, thickness, argb);
		rect(g, x, y + h - thickness, w, thickness, argb);
		rect(g, x, y + thickness, thickness, h - thickness * 2, argb);
		rect(g, x + w - thickness, y + thickness, thickness, h - thickness * 2, argb);
	}

	/**
	 * Block with the corner units removed, which is how pixel art suggests a
	 * rounded edge without anti-aliasing.
	 */
	public static void roundedBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int corner,
			int fill) {
		if (w <= 0 || h <= 0) {
			return;
		}

		int c = Math.max(0, Math.min(corner, Math.min(w, h) / 2));

		rect(g, x + c, y, w - c * 2, h, fill);
		rect(g, x, y + c, c, h - c * 2, fill);
		rect(g, x + w - c, y + c, c, h - c * 2, fill);

		// Step the corners in by one unit per row for a chunky bevel.
		for (int i = 0; i < c; i++) {
			int inset = c - i;
			int rowW = w - inset * 2;

			if (rowW > 0) {
				rect(g, x + inset, y + i, rowW, 1, fill);
				rect(g, x + inset, y + h - 1 - i, rowW, 1, fill);
			}
		}
	}

	/**
	 * How far a row is stepped in from the edge, for a block with corners of
	 * the given size. Shared by {@link #roundedBox} and
	 * {@link #roundedOutline} so the two always trace the same silhouette.
	 */
	private static int insetFor(int row, int h, int corner) {
		if (corner <= 0) {
			return 0;
		}

		if (row < corner) {
			return corner - row;
		}

		if (row >= h - corner) {
			return corner - (h - 1 - row);
		}

		return 0;
	}

	/**
	 * Outline that follows a rounded block's silhouette rather than boxing it
	 * in. Drawn as the gap between the shape and the same shape inset by
	 * {@code thickness}, so the corners step exactly like {@link #roundedBox}.
	 */
	public static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h,
			int corner, int thickness, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
			return;
		}

		int[] spans = new int[4];

		for (int row = 0; row < h; row++) {
			int count = outlineSpans(row, w, h, corner, thickness, spans);

			for (int i = 0; i < count; i++) {
				int left = x + spans[i * 2];
				int right = x + spans[i * 2 + 1];
				g.fill(left * P, (y + row) * P, right * P, (y + row + 1) * P, argb);
			}
		}
	}

	/**
	 * Works out which horizontal spans of a row belong to a rounded outline:
	 * the gap between the shape and the same shape inset by {@code thickness}.
	 * <p>
	 * Kept separate from the drawing so the silhouette can be checked without a
	 * running game.
	 *
	 * @param out filled with {@code left,right} pairs, relative to the shape
	 * @return how many spans were written, 0 to 2
	 */
	static int outlineSpans(int row, int w, int h, int corner, int thickness, int[] out) {
		int c = Math.max(0, Math.min(corner, Math.min(w, h) / 2));
		int t = Math.max(1, Math.min(thickness, Math.min(w, h) / 2));

		int outerInset = insetFor(row, h, c);
		int left = outerInset;
		int right = w - outerInset;

		if (right <= left) {
			return 0;
		}

		int innerW = w - t * 2;
		int innerH = h - t * 2;
		int innerRow = row - t;

		// Rows above or below the inner shape are solid caps.
		if (innerW <= 0 || innerH <= 0 || innerRow < 0 || innerRow >= innerH) {
			out[0] = left;
			out[1] = right;
			return 1;
		}

		int innerInset = insetFor(innerRow, innerH, Math.max(0, c - t)) + t;
		int innerLeft = innerInset;
		int innerRight = w - innerInset;

		// Where the corner steps in faster than the thickness, the row is solid.
		if (innerLeft <= left || innerRight >= right) {
			out[0] = left;
			out[1] = right;
			return 1;
		}

		out[0] = left;
		out[1] = innerLeft;
		out[2] = innerRight;
		out[3] = right;
		return 2;
	}

	/** Rounded block with a one-unit outline hugging its silhouette. */
	public static void roundedBoxOutlined(GuiGraphicsExtractor g, int x, int y, int w, int h,
			int corner, int fill, int outline) {
		roundedBox(g, x - 1, y - 1, w + 2, h + 2, corner + 1, outline);
		roundedBox(g, x, y, w, h, corner, fill);
	}

	/** Blocky filled circle. */
	public static void circle(GuiGraphicsExtractor g, int cx, int cy, int radius, int argb) {
		if (radius <= 0 || (argb >>> 24) == 0) {
			return;
		}

		for (int dy = -radius; dy <= radius; dy++) {
			int half = (int) Math.round(Math.sqrt(Math.max(0.0, radius * radius - dy * dy)));

			if (half > 0) {
				rect(g, cx - half, cy + dy, half * 2, 1, argb);
			}
		}
	}

	/** Blocky circle with a one-unit outline around it. */
	public static void circleOutlined(GuiGraphicsExtractor g, int cx, int cy, int radius, int fill,
			int outline) {
		circle(g, cx, cy, radius + 1, outline);
		circle(g, cx, cy, radius, fill);
	}

	/**
	 * Draws text snapped to the art grid at an integer scale, so glyphs stay
	 * pixel-crisp instead of blurring between blocks.
	 *
	 * @param gridX left edge in grid units
	 * @param gridY top edge in grid units
	 * @param scale integer font scale
	 */
	public static void text(GuiGraphicsExtractor g, Font font, String text, int gridX, int gridY,
			int scale, int argb) {
		g.pose().pushMatrix();
		g.pose().translate(gridX * P, gridY * P);
		g.pose().scale(scale);
		g.text(font, text, 0, 0, argb, false);
		g.pose().popMatrix();
	}

	/** Text with a hard one-pixel drop shadow, as used throughout the cabinet. */
	public static void textShadowed(GuiGraphicsExtractor g, Font font, String text, int gridX,
			int gridY, int scale, int argb, int shadowArgb) {
		g.pose().pushMatrix();
		g.pose().translate(gridX * P, gridY * P);
		g.pose().scale(scale);
		g.text(font, text, 1, 1, shadowArgb, false);
		g.text(font, text, 0, 0, argb, false);
		g.pose().popMatrix();
	}

	/** Width of a string in grid units at the given integer scale. */
	public static float textWidth(Font font, String text, int scale) {
		return font.width(text) * scale / (float) P;
	}

	/** Centres text horizontally within a grid-unit span. */
	public static int centreX(Font font, String text, int gridX, int gridW, int scale) {
		return Math.round(gridX + (gridW - textWidth(font, text, scale)) / 2.0f);
	}

	/**
	 * Large centred text with a thick outline on every side, as used for the
	 * payout figure under the cabinet.
	 * <p>
	 * The outline copies are offset before the scale is applied, so the border
	 * grows with the text and stays a solid block rather than a hairline.
	 * Scale is a float here because this text animates; it lands on a whole
	 * number at rest so the glyphs finish crisp.
	 */
	public static void bigOutlinedText(GuiGraphicsExtractor g, Font font, String text,
			float centreGridX, float gridY, float scale, int fill, int outline) {
		float width = font.width(text) * scale;

		g.pose().pushMatrix();
		g.pose().translate(centreGridX * P - width / 2.0f, gridY * P);
		g.pose().scale(scale);

		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) {
					g.text(font, text, dx, dy, outline, false);
				}
			}
		}

		g.text(font, text, 0, 0, fill, false);
		g.pose().popMatrix();
	}
}
