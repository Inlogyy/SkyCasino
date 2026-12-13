package skycasino.jerry.render;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * Pixel-art drawing surface. Coordinates are "art pixels": square cells of {@code p} GUI units whose size is a whole
 * number of screen pixels and whose origin sits on a screen pixel, so every art pixel is crisp and square (circles
 * are round at any window size or GUI scale).
 */
public final class PixelCanvas {
	public final GuiGraphicsExtractor g;
	public final float ox;
	public final float oy;
	public final float p;
	public final double alpha;
	private Mesh mesh = new Mesh();

	public PixelCanvas(GuiGraphicsExtractor g, float ox, float oy, float p, double alpha) {
		this.g = g;
		this.ox = ox;
		this.oy = oy;
		this.p = p;
		this.alpha = alpha;
	}

	public float gx(double ax) {
		return ox + (float) ax * p;
	}

	public float gy(double ay) {
		return oy + (float) ay * p;
	}

	/** Filled rectangle in art pixels. Colour alpha is multiplied by the canvas alpha. */
	public void rect(int x, int y, int w, int h, int color) {
		if (w <= 0 || h <= 0 || Colors.a(color) == 0) {
			return;
		}
		mesh.rect(gx(x), gy(y), gx(x + w), gy(y + h), Colors.alpha(color, alpha));
	}

	/** Chunky pixel-art box: 2px dark outline with cut corners, fill, 1px highlight (top/left) and shade (bottom/right). */
	public void box(int x, int y, int w, int h, int outline, int fill, int light, int shade) {
		rect(x + 2, y, w - 4, h, outline);
		rect(x + 1, y + 1, w - 2, h - 2, outline);
		rect(x, y + 2, w, h - 4, outline);
		rect(x + 2, y + 2, w - 4, h - 4, fill);
		rect(x + 2, y + 2, w - 4, 1, light);
		rect(x + 2, y + 3, 1, h - 5, light);
		rect(x + 2, y + h - 3, w - 4, 1, shade);
		rect(x + w - 3, y + 3, 1, h - 6, shade);
	}

	/** Filled pixel circle centred on (cx, cy) (art-pixel coordinates of the centre, may be .5). */
	public void circle(double cx, double cy, double r, int color) {
		int y0 = (int) Math.floor(cy - r);
		int y1 = (int) Math.ceil(cy + r);
		for (int y = y0; y < y1; y++) {
			double dy = y + 0.5 - cy;
			double half = r * r - dy * dy;
			if (half <= 0) {
				continue;
			}
			double w = Math.sqrt(half);
			int x0 = (int) Math.round(cx - w);
			int x1 = (int) Math.round(cx + w);
			rect(x0, y, x1 - x0, 1, color);
		}
	}

	/** Round pixel button/bulb with outline and a highlight pixel. */
	public void knob(double cx, double cy, double r, int outline, int fill, int light) {
		circle(cx, cy, r, outline);
		circle(cx, cy, r - 1, fill);
		rect((int) Math.floor(cx - r / 2), (int) Math.floor(cy - r / 2), Math.max(1, (int) (r / 3)), Math.max(1, (int) (r / 3)), light);
	}

	/**
	 * Draws a sprite given as rows of characters ('#' = fill, '+' = light, '-' = shade, anything else = empty) with a
	 * 1px outline around it.
	 */
	public void sprite(String[] rows, int x, int y, int outline, int fill, int light, int shade) {
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length(); c++) {
				if (rows[r].charAt(c) != '.' && rows[r].charAt(c) != ' ') {
					rect(x + c - 1, y + r - 1, 3, 3, outline);
				}
			}
		}
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length(); c++) {
				char ch = rows[r].charAt(c);
				int color = switch (ch) {
					case '#' -> fill;
					case '+' -> light;
					case '-' -> shade;
					default -> 0;
				};
				if (color != 0) {
					rect(x + c, y + r, 1, 1, color);
				}
			}
		}
	}

	/** Sends all rectangles drawn so far to the GUI (so later text/items layer on top), and starts a new batch. */
	public void flush() {
		mesh.submit(g);
		mesh = new Mesh(); // submitted meshes are read later in the frame: never reuse one
	}

	/** Text where one font pixel = {@code scale} art pixels. (ax, ay) is the top-left, or top-centre if centred. */
	public void text(Font font, String text, double ax, double ay, float scale, int color, boolean shadow, boolean centered) {
		if (Colors.a(color) < 8 || alpha < 0.03) {
			return;
		}
		int width = font.width(text);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(gx(ax), gy(ay));
		pose.scale(p * scale, p * scale);
		g.text(font, text, centered ? -width / 2 : 0, 0, Colors.alpha(color, alpha), shadow);
		pose.popMatrix();
	}

	/** An item drawn at one item pixel = {@code scale} art pixels; (ax, ay) is the top-left corner. */
	public void item(ItemStack stack, int ax, int ay, float scale) {
		if (stack.isEmpty() || alpha < 0.35) {
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(gx(ax), gy(ay));
		pose.scale(p * scale, p * scale);
		g.fakeItem(stack, 0, 0);
		pose.popMatrix();
	}
}
