package skycasino.jerry.render;

/** Small ARGB helpers. */
public final class Colors {
	private Colors() {
	}

	public static int a(int c) {
		return c >>> 24;
	}

	public static int argb(int a, int r, int g, int b) {
		return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
	}

	/** Multiplies the alpha channel by {@code f} (0..1). */
	public static int alpha(int c, double f) {
		int a = (int) Math.round(a(c) * Math.max(0, Math.min(1, f)));
		return (a << 24) | (c & 0xFFFFFF);
	}

	/** Replaces the alpha channel. */
	public static int withAlpha(int c, double a01) {
		return (clamp((int) Math.round(a01 * 255)) << 24) | (c & 0xFFFFFF);
	}

	public static int mix(int c1, int c2, double t) {
		double u = Math.max(0, Math.min(1, t));
		return argb(
				(int) Math.round(a(c1) + (a(c2) - a(c1)) * u),
				(int) Math.round(((c1 >> 16) & 255) + (((c2 >> 16) & 255) - ((c1 >> 16) & 255)) * u),
				(int) Math.round(((c1 >> 8) & 255) + (((c2 >> 8) & 255) - ((c1 >> 8) & 255)) * u),
				(int) Math.round((c1 & 255) + ((c2 & 255) - (c1 & 255)) * u));
	}

	public static int lighten(int c, double t) {
		return mix(c, (c & 0xFF000000) | 0xFFFFFF, t);
	}

	public static int darken(int c, double t) {
		return mix(c, c & 0xFF000000, t);
	}

	/** Opaque colour from hue (degrees), saturation and value (0..1). */
	public static int hsv(double hueDeg, double s, double v) {
		double h = ((hueDeg % 360) + 360) % 360 / 60.0;
		double c = v * s;
		double x = c * (1 - Math.abs(h % 2 - 1));
		double m = v - c;
		double r;
		double g;
		double b;
		if (h < 1) {
			r = c; g = x; b = 0;
		} else if (h < 2) {
			r = x; g = c; b = 0;
		} else if (h < 3) {
			r = 0; g = c; b = x;
		} else if (h < 4) {
			r = 0; g = x; b = c;
		} else if (h < 5) {
			r = x; g = 0; b = c;
		} else {
			r = c; g = 0; b = x;
		}
		return argb(255, (int) Math.round((r + m) * 255), (int) Math.round((g + m) * 255), (int) Math.round((b + m) * 255));
	}

	private static int clamp(int v) {
		return Math.max(0, Math.min(255, v));
	}
}
