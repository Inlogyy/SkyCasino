package skycasino.dice.render;

import skycasino.dice.config.CabinetTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The Archfiend Dye, drawn in the cabinet's flat pixel style.
 * <p>
 * Recreated in code from the item rather than imported as a texture, so it
 * stays sharp at every size, needs no asset pipeline, and sits naturally beside
 * the hand-drawn numerals instead of looking like a pasted-in 3D render.
 * <p>
 * The item is a squat pot: a deep maroon body with a darker rim, a black top
 * face, and a gold diamond ring inlaid into it.
 */
public final class DyeArt {
	public static final int MAROON = 0xFF8E1F3A;
	public static final int MAROON_LIGHT = 0xFFB02B4B;
	public static final int MAROON_DARK = 0xFF5E1226;
	public static final int TOP_BLACK = 0xFF141018;
	public static final int GOLD = 0xFFF5C33B;
	public static final int GOLD_LIGHT = 0xFFFFE27A;

	private DyeArt() {
	}

	/**
	 * Draws the dye centred in the given grid-unit box.
	 *
	 * @param unit thickness of one drawn band; scale the whole item by raising
	 *             this rather than by stretching, so edges stay on the grid
	 */
	public static void draw(GuiGraphicsExtractor g, int centreX, int centreY, int unit,
			float alpha) {
		if (unit < 1) {
			return;
		}

		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);
		int body = Draw.fade(MAROON, alpha);
		int bodyLight = Draw.fade(MAROON_LIGHT, alpha);
		int bodyDark = Draw.fade(MAROON_DARK, alpha);
		int top = Draw.fade(TOP_BLACK, alpha);
		int gold = Draw.fade(GOLD, alpha);
		int goldLight = Draw.fade(GOLD_LIGHT, alpha);

		int halfW = unit * 5;
		int bodyH = unit * 6;
		int topH = unit * 3;

		int left = centreX - halfW;
		int bodyTop = centreY - topH / 2;

		// Outline around the whole silhouette.
		Pixel.rect(g, left - 1, bodyTop - topH - 1, halfW * 2 + 2, topH + bodyH + 2, outline);

		// Black top face with the gold diamond ring inlaid.
		Pixel.rect(g, left, bodyTop - topH, halfW * 2, topH, top);
		drawGoldDiamond(g, centreX, bodyTop - topH / 2, unit, gold, goldLight, top);

		// Maroon body, lit on the left and shaded on the right.
		Pixel.rect(g, left, bodyTop, halfW * 2, bodyH, body);
		Pixel.rect(g, left, bodyTop, unit, bodyH, bodyLight);
		Pixel.rect(g, centreX + halfW - unit, bodyTop, unit, bodyH, bodyDark);
		Pixel.rect(g, left, bodyTop + bodyH - unit, halfW * 2, unit, bodyDark);

		// Two small speckles on the body, as on the item.
		Pixel.rect(g, centreX + unit, bodyTop + unit * 2, unit, unit, bodyLight);
		Pixel.rect(g, centreX + unit * 2, bodyTop + unit * 3, unit, unit, bodyLight);
	}

	/** Gold diamond ring on the top face. */
	private static void drawGoldDiamond(GuiGraphicsExtractor g, int centreX, int centreY, int unit,
			int gold, int goldLight, int topFace) {
		// Outer diamond, drawn as a stepped rhombus.
		for (int i = 0; i < 3; i++) {
			int half = (3 - i) * unit;
			Pixel.rect(g, centreX - half, centreY - i * unit, half * 2, unit, gold);

			if (i > 0) {
				Pixel.rect(g, centreX - half, centreY + i * unit - unit, half * 2, unit, gold);
			}
		}

		// Hollow the middle so it reads as a ring rather than a solid lozenge.
		// Uses the already-faded top face colour so it stays in step with the
		// overlay fade instead of punching a solid hole through it.
		Pixel.rect(g, centreX - unit, centreY - unit, unit * 2, unit * 2, topFace);

		// Highlight on the upper-left facet.
		Pixel.rect(g, centreX - unit * 3, centreY, unit, unit, goldLight);
		Pixel.rect(g, centreX + unit * 2, centreY, unit, unit, goldLight);
	}
}
