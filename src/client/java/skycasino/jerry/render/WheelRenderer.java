package skycasino.jerry.render;

import java.util.List;
import java.util.Locale;

import skycasino.core.SkyCasinoKeys;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.anim.RouletteSession;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.icons.RewardIcons;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardTier;
import skycasino.jerry.wheel.SpinMath;
import skycasino.jerry.wheel.WheelLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Pixel-art prize machine in the style of the user's reference: a dark outlined cabinet with a coloured header plate,
 * a lever, a round wheel with chasing bulbs, a red pointer and a name plate. The wheel itself is rasterised on the
 * art-pixel grid every frame, so it rotates as genuine chunky pixels and stays perfectly round.
 */
public final class WheelRenderer {
	// Layout in art pixels (origin = top-left of the header/cabinet area).
	public static final int W = 120;
	public static final int HEADER_X = 14;
	public static final int HEADER_W = 92;
	public static final int HEADER_H = 22;
	public static final int BT = 16;
	public static final int RW = 50;
	public static final int CX = 60;
	public static final int CY = 26 + RW;
	public static final int R_SLICE = RW - 10;
	public static final int R_HUB = 10;
	public static final int PLATE_Y = 132;
	public static final int PLATE_H = 16;
	public static final int BB = 156;
	private static final int BULBS = 20;
	private static final int PIVOT_Y = 24;

	private static final String[] STAR = {
			"....#....",
			"...#+#...",
			"##+++####",
			".#+#####.",
			"..#####..",
			"..##-##..",
			".##...##.",
			".#.....#.",
	};
	private static final ItemStack[] DECOR = {
			new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.BELL), new ItemStack(Items.DIAMOND), new ItemStack(Items.GOLD_NUGGET)};
	private static final int[][] DECOR_POS = {{-30, 20}, {-32, 104}, {W + 26, 16}, {W + 28, 110}};
	private static final int[][] SPARKLE_POS = {{-14, 142}, {W + 14, 2}, {-44, 64}, {W + 46, 70}, {-8, -6}, {W + 4, 150}};

	/** Where the machine is drawn this frame: origin and art-pixel size in GUI units. */
	public record Frame(float ox, float oy, float p, int guiWidth, int guiHeight) {
		public PixelCanvas canvas(GuiGraphicsExtractor g, double alpha) {
			return new PixelCanvas(g, ox, oy, p, alpha);
		}
	}

	private WheelRenderer() {
	}

	public static Frame frame(GuiGraphicsExtractor g) {
		RouletteConfig config = RouletteConfig.get();
		int w = g.guiWidth();
		int h = g.guiHeight();
		int guiScale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		double raw = Math.min(0.80 * h / (BB + 8.0), 0.62 * w / W) * config.scale;
		// Whole screen pixels per art pixel keeps every pixel square and crisp.
		int screenPixels = Math.max(1, (int) Math.floor(raw * guiScale));
		float p = screenPixels / (float) guiScale;
		double centerX = w / 2.0 + config.positionX * w;
		double centerY = h / 2.0 + config.positionY * h;
		float ox = snap(centerX - W / 2.0 * p, guiScale);
		float oy = snap(centerY - (BB + 8) / 2.0 * p, guiScale);
		return new Frame(ox, oy, p, w, h);
	}

	private static float snap(double v, int guiScale) {
		return (float) (Math.round(v * guiScale) / (double) guiScale);
	}

	public static void render(GuiGraphicsExtractor g, RouletteSession s, double now, double alpha, Frame f) {
		WheelLayout layout = s.layout();
		if (layout == null) {
			return;
		}
		JerryBoxType box = layout.box();
		WheelTheme t = WheelTheme.of(box);
		double angle = RouletteManager.wheelAngle(s, now);
		boolean revealed = s.revealed && s.reward() != null;
		RewardTier tier = revealed ? s.reward().tier() : null;
		Font font = Minecraft.getInstance().font;
		PixelCanvas c = f.canvas(g, alpha);

		sparkles(c, f, now, tier);

		// Cabinet with drop shadow.
		c.rect(4, BT + 4, W, BB - BT, 0x66000000);
		c.box(0, BT, W, BB - BT, WheelTheme.OUTLINE, WheelTheme.CABINET, WheelTheme.CABINET_LIGHT, WheelTheme.CABINET_DARK);
		lever(c, s, now);

		// Header plate with stars.
		c.rect(HEADER_X + 3, 3, HEADER_W, HEADER_H, 0x66000000);
		c.box(HEADER_X, 0, HEADER_W, HEADER_H, WheelTheme.OUTLINE, t.plate(), t.plateLight(), t.plateDark());
		c.sprite(STAR, HEADER_X + 6, 7, WheelTheme.OUTLINE, WheelTheme.GOLD, WheelTheme.GOLD_LIGHT, WheelTheme.GOLD_DARK);
		c.sprite(STAR, HEADER_X + HEADER_W - 15, 7, WheelTheme.OUTLINE, WheelTheme.GOLD, WheelTheme.GOLD_LIGHT, WheelTheme.GOLD_DARK);

		// The wheel.
		rasterWheel(c, s, layout, t, angle, now, revealed, tier);
		pointer(c);

		// Name plate and the little buttons.
		String plateText = plateText(s, layout, angle, revealed, tier);
		int textWidth = font.width(plateText);
		int plateW = Math.max(50, Math.min(72, textWidth + 14)); // stays clear of the dots and the red button
		boolean flashPlate = tier == RewardTier.JACKPOT && (int) (now * 6) % 2 == 0;
		int plateFill = flashPlate ? WheelTheme.GOLD : tier == RewardTier.JACKPOT ? WheelTheme.RED : t.plate();
		int plateLight = flashPlate ? WheelTheme.GOLD_LIGHT : tier == RewardTier.JACKPOT ? WheelTheme.RED_LIGHT : t.plateLight();
		int plateDark = flashPlate ? WheelTheme.GOLD_DARK : tier == RewardTier.JACKPOT ? WheelTheme.RED_DARK : t.plateDark();
		c.rect(CX - plateW / 2 + 2, PLATE_Y + 2, plateW, PLATE_H, 0x66000000);
		c.box(CX - plateW / 2, PLATE_Y, plateW, PLATE_H, WheelTheme.OUTLINE, plateFill, plateLight, plateDark);
		c.knob(12, 140, 3.5, WheelTheme.OUTLINE, WheelTheme.CREAM, 0xFFFFFFFF);
		c.knob(21, 140, 3.5, WheelTheme.OUTLINE, WheelTheme.CREAM, 0xFFFFFFFF);
		c.knob(W - 13, 140, 4.5, WheelTheme.OUTLINE, WheelTheme.RED, WheelTheme.RED_LIGHT);
		c.flush();

		// Text and items go on top of the geometry.
		c.text(font, box.colorName().toUpperCase(Locale.ROOT), CX, 4, 0.5f, WheelTheme.CREAM, true, true);
		c.text(font, "JERRY BOX", CX, 10, 1f, WheelTheme.CREAM, true, true);
		sliceIcons(c, layout, angle);
		if (!s.boxStack.isEmpty()) {
			c.item(s.boxStack, CX - 8, CY - 8, 1f);
		}
		float plateScale = Math.min(1f, (plateW - 10f) / Math.max(1, textWidth));
		c.text(font, plateText, CX, PLATE_Y + (PLATE_H - 8 * plateScale) / 2.0 + 0.5, plateScale, WheelTheme.CREAM, true, true);
		decorItems(c, f, now);

		// Status line under the machine (normal GUI text size).
		String hint;
		int hintColor = 0xFFB8B8C8;
		if (s.mode == RouletteSession.Mode.PREVIEW) {
			hint = "PREVIEW - not a real reward";
			hintColor = 0xFFFF8A80;
		} else if (!s.hasResult()) {
			hint = s.skipRequested ? "Waiting for Hypixel's result..." : "Opening " + box.displayName() + "...";
		} else {
			hint = "Press " + SkyCasinoKeys.skipKeyName() + " to skip";
		}
		g.centeredText(font, hint, (int) c.gx(CX), (int) (c.gy(BB) + 4), Colors.alpha(hintColor, alpha));
	}

	private static String plateText(RouletteSession s, WheelLayout layout, double angle, boolean revealed, RewardTier tier) {
		if (s.phase == RouletteSession.Phase.FAILED || (s.failTitle != null && s.phase == RouletteSession.Phase.CLOSING)) {
			return "NO MATCH";
		}
		if (revealed) {
			return switch (tier) {
				case JACKPOT -> "JACKPOT!";
				case RARE -> "BIG WIN!";
				case NORMAL -> "YOU WON!";
			};
		}
		return layout.segmentAt(SpinMath.localUnderPointer(angle)).reward().displayName();
	}

	// ------------------------------------------------------------------ wheel raster

	private static void rasterWheel(PixelCanvas c, RouletteSession s, WheelLayout layout, WheelTheme t, double angle, double now,
			boolean revealed, RewardTier tier) {
		List<WheelLayout.Segment> segments = layout.segments();
		int[] colors = sliceColors(segments, t, now);
		int winner = revealed ? layout.segmentFor(s.reward()).index() : -1;
		boolean blinkOn = (int) (now * 5) % 2 == 0;
		boolean[] lit = new boolean[BULBS];
		for (int k = 0; k < BULBS; k++) {
			lit[k] = bulbLit(k, s.phase, tier, now);
		}

		for (int y = CY - RW; y < CY + RW; y++) {
			int runStart = 0;
			int runColor = 0;
			for (int x = CX - RW; x <= CX + RW; x++) {
				int color = x < CX + RW ? cell(x, y, segments, colors, t, angle, winner, blinkOn, lit, layout) : 0;
				if (color != runColor) {
					if (runColor != 0) {
						c.rect(runStart, y, x - runStart, 1, runColor);
					}
					runStart = x;
					runColor = color;
				}
			}
		}
	}

	private static int cell(int x, int y, List<WheelLayout.Segment> segments, int[] colors, WheelTheme t, double angle, int winner,
			boolean blinkOn, boolean[] lit, WheelLayout layout) {
		double dx = x + 0.5 - CX;
		double dy = y + 0.5 - CY;
		double r = Math.sqrt(dx * dx + dy * dy);
		if (r > RW) {
			return 0;
		}
		if (r > RW - 2) {
			return WheelTheme.OUTLINE;
		}
		double screenDeg = SpinMath.wrap(Math.toDegrees(Math.atan2(dx, -dy)));
		if (r > RW - 8) {
			// Rim with bulbs.
			double step = 360.0 / BULBS;
			int k = (int) (screenDeg / step) % BULBS;
			double bulbAngle = Math.toRadians((k + 0.5) * step);
			double bx = CX + (RW - 5) * Math.sin(bulbAngle);
			double by = CY - (RW - 5) * Math.cos(bulbAngle);
			double d = Math.hypot(x + 0.5 - bx, y + 0.5 - by);
			if (d <= 1.0 && lit[k]) {
				return 0xFFFFFFFF;
			}
			if (d <= 2.1) {
				return lit[k] ? WheelTheme.BULB_ON : WheelTheme.BULB_OFF;
			}
			if (d <= 2.9) {
				return WheelTheme.OUTLINE;
			}
			if (r > RW - 3) {
				return dy < 0 ? t.plateLight() : t.plate();
			}
			if (r <= RW - 7) {
				return t.plateDark();
			}
			return t.plate();
		}
		if (r > R_SLICE) {
			return WheelTheme.OUTLINE;
		}
		if (r <= R_HUB) {
			if (r > R_HUB - 2) {
				return WheelTheme.OUTLINE;
			}
			return dx < -1 && dy < -1 && r < R_HUB - 4 ? t.plateLight() : t.plate();
		}

		// Slices.
		double local = SpinMath.wrap(screenDeg - angle);
		WheelLayout.Segment seg = layout.segmentAt(local);
		double toBoundary = Math.toRadians(Math.min(local - seg.start(), seg.end() - local)) * r;
		double sweepPx = Math.toRadians(seg.sweep()) * r;
		if (r > R_SLICE - 3.5 && r <= R_SLICE - 0.5 && toBoundary < 1.3) {
			return WheelTheme.CREAM; // peg
		}
		if (toBoundary < Math.min(0.7, 0.22 * sweepPx)) {
			return WheelTheme.OUTLINE;
		}
		int color = colors[seg.index()];
		boolean special = seg.reward().tier() != RewardTier.NORMAL;
		if (winner >= 0) {
			if (seg.index() == winner) {
				color = blinkOn ? Colors.lighten(color, 0.35) : color;
			} else {
				color = Colors.darken(color, 0.5);
			}
		}
		if (r > R_SLICE - 3) {
			if (special && !WheelLayout.isWeightedSliver(seg.reward())) {
				return winner >= 0 && seg.index() != winner ? Colors.darken(WheelTheme.GOLD, 0.5) : WheelTheme.GOLD;
			}
			return Colors.darken(color, 0.14);
		}
		if (r < R_HUB + 3) {
			return Colors.darken(color, 0.2);
		}
		return color;
	}

	/** Slice colours: jackpots red, the 10M sliver flashing, the rest alternating so no two neighbours match. */
	private static int[] sliceColors(List<WheelLayout.Segment> segments, WheelTheme t, double now) {
		int n = segments.size();
		int[] colors = new int[n];
		for (int i = 0; i < n; i++) {
			Reward reward = segments.get(i).reward();
			if (WheelLayout.isWeightedSliver(reward)) {
				colors[i] = (int) (now * 6) % 2 == 0 ? 0xFFFFFFFF : WheelTheme.GOLD_LIGHT;
			} else if (reward.tier() == RewardTier.JACKPOT) {
				colors[i] = WheelTheme.RED;
			}
		}
		int[] palette = {t.sliceA(), t.sliceB(), t.sliceC()};
		for (int i = 0; i < n; i++) {
			if (colors[i] != 0) {
				continue;
			}
			int prev = colors[(i - 1 + n) % n];
			int next = colors[(i + 1) % n];
			for (int candidate : palette) {
				if (candidate != prev && candidate != next) {
					colors[i] = candidate;
					break;
				}
			}
		}
		return colors;
	}

	private static boolean bulbLit(int k, RouletteSession.Phase phase, RewardTier tier, double now) {
		if (tier == RewardTier.JACKPOT) {
			return Math.floorMod(k + (int) (now * 16), 2) == 0;
		}
		if (tier == RewardTier.RARE) {
			return (int) (now * 4) % 2 == 0;
		}
		double speed = switch (phase) {
			case SPINNING -> 9;
			case DECELERATING -> 5;
			default -> 3;
		};
		return Math.floorMod(k + (int) (now * speed), 3) == 0;
	}

	// ------------------------------------------------------------------ pointer, lever, icons, decorations

	private static void pointer(PixelCanvas c) {
		double flap = Math.toRadians(-RouletteManager.flapperAngle());
		double cos = Math.cos(flap);
		double sin = Math.sin(flap);
		double[][] tri = {{CX, CY - R_SLICE + 4}, {CX - 6.5, PIVOT_Y}, {CX + 6.5, PIVOT_Y}};
		for (double[] v : tri) {
			double dx = v[0] - CX;
			double dy = v[1] - PIVOT_Y;
			v[0] = CX + dx * cos - dy * sin;
			v[1] = PIVOT_Y + dx * sin + dy * cos;
		}
		int x0 = (int) Math.floor(Math.min(tri[0][0], Math.min(tri[1][0], tri[2][0]))) - 2;
		int x1 = (int) Math.ceil(Math.max(tri[0][0], Math.max(tri[1][0], tri[2][0]))) + 2;
		int y0 = (int) Math.floor(Math.min(tri[0][1], Math.min(tri[1][1], tri[2][1]))) - 2;
		int y1 = (int) Math.ceil(Math.max(tri[0][1], Math.max(tri[1][1], tri[2][1]))) + 2;
		for (int y = y0; y < y1; y++) {
			for (int x = x0; x < x1; x++) {
				double px = x + 0.5;
				double py = y + 0.5;
				if (inside(px, py, tri)) {
					boolean left = side(tri[1][0] / 2 + tri[2][0] / 2, tri[1][1] / 2 + tri[2][1] / 2, tri[0][0], tri[0][1], px, py) > 0;
					c.rect(x, y, 1, 1, left ? WheelTheme.RED_LIGHT : WheelTheme.RED);
				} else if (distance(px, py, tri) < 1.3) {
					c.rect(x, y, 1, 1, WheelTheme.OUTLINE);
				}
			}
		}
		c.knob(CX, PIVOT_Y, 4.5, WheelTheme.OUTLINE, WheelTheme.METAL, 0xFFFFFFFF);
	}

	private static double side(double ax, double ay, double bx, double by, double px, double py) {
		return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
	}

	private static boolean inside(double px, double py, double[][] t) {
		double d1 = side(t[0][0], t[0][1], t[1][0], t[1][1], px, py);
		double d2 = side(t[1][0], t[1][1], t[2][0], t[2][1], px, py);
		double d3 = side(t[2][0], t[2][1], t[0][0], t[0][1], px, py);
		boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
		boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
		return !(neg && pos);
	}

	private static double distance(double px, double py, double[][] t) {
		double best = Double.MAX_VALUE;
		for (int i = 0; i < 3; i++) {
			double[] a = t[i];
			double[] b = t[(i + 1) % 3];
			double vx = b[0] - a[0];
			double vy = b[1] - a[1];
			double u = Math.max(0, Math.min(1, ((px - a[0]) * vx + (py - a[1]) * vy) / (vx * vx + vy * vy)));
			best = Math.min(best, Math.hypot(px - (a[0] + u * vx), py - (a[1] + u * vy)));
		}
		return best;
	}

	private static void lever(PixelCanvas c, RouletteSession s, double now) {
		double t = now - s.displayStart;
		double pull = t < 0.25 ? t / 0.25 : t < 0.45 ? 1 : t < 0.85 ? 1 - (t - 0.45) / 0.4 : 0;
		int knobY = (int) Math.round(40 + pull * 50);
		int hub = 70;
		c.rect(W + 5, Math.min(knobY, hub), 4, Math.abs(hub - knobY), WheelTheme.OUTLINE);
		c.rect(W + 6, Math.min(knobY, hub), 2, Math.abs(hub - knobY), WheelTheme.METAL);
		c.box(W - 3, 62, 11, 16, WheelTheme.OUTLINE, WheelTheme.CABINET_LIGHT, WheelTheme.METAL, WheelTheme.CABINET_DARK);
		c.knob(W + 7, knobY, 5.5, WheelTheme.OUTLINE, WheelTheme.RED, WheelTheme.RED_LIGHT);
	}

	private static void sliceIcons(PixelCanvas c, WheelLayout layout, double angle) {
		for (WheelLayout.Segment seg : layout.segments()) {
			if (seg.sweep() < 15.0) {
				continue;
			}
			double mid = Math.toRadians(seg.center() + angle);
			// Icon size follows how much room the slice has at that radius, so wider slices show bigger icons.
			double radius = 27;
			int size = (int) Math.round(Math.max(14, Math.min(22, 2 * radius * Math.sin(Math.toRadians(seg.sweep()) / 2) * 0.95)));
			int x = (int) Math.round(CX + radius * Math.sin(mid) - size / 2.0);
			int y = (int) Math.round(CY - radius * Math.cos(mid) - size / 2.0);
			drawIcon(c, RewardIcons.icon(seg.reward()), x, y, size / 16f);
		}
	}

	/** Icon at one icon pixel = {@code scale} art pixels (16x16 base), top-left at (x, y). */
	public static void drawIcon(PixelCanvas c, RewardIcons.Icon icon, int x, int y, float scale) {
		if (icon.stack() != null) {
			c.item(icon.stack(), x, y, scale);
		} else if (icon.texture() != null && c.alpha > 0.35) {
			var pose = c.g.pose();
			pose.pushMatrix();
			pose.translate(c.gx(x), c.gy(y));
			pose.scale(c.p * scale * 16f / icon.width(), c.p * scale * 16f / icon.height());
			c.g.blit(RenderPipelines.GUI_TEXTURED, icon.texture(), 0, 0, 0f, 0f, icon.width(), icon.height(), icon.width(), icon.height());
			pose.popMatrix();
		}
	}

	private static void sparkles(PixelCanvas c, Frame f, double now, RewardTier tier) {
		double speed = tier == null ? 2.5 : 6.0;
		for (int i = 0; i < SPARKLE_POS.length; i++) {
			double twinkle = Math.sin(now * speed + i * 2.1);
			if (twinkle < (tier == null ? 0.2 : -0.3)) {
				continue;
			}
			int x = SPARKLE_POS[i][0];
			int y = SPARKLE_POS[i][1];
			if (!onScreen(c, f, x - 2, y - 2, 5, 5)) {
				continue;
			}
			int color = i % 2 == 0 ? WheelTheme.CREAM : WheelTheme.GOLD_LIGHT;
			boolean big = twinkle > 0.7;
			c.rect(x, y - (big ? 2 : 1), 1, big ? 5 : 3, color);
			c.rect(x - (big ? 2 : 1), y, big ? 5 : 3, 1, color);
		}
	}

	private static void decorItems(PixelCanvas c, Frame f, double now) {
		for (int i = 0; i < DECOR.length; i++) {
			int x = DECOR_POS[i][0];
			int y = DECOR_POS[i][1] + (int) Math.round(2 * Math.sin(now * 2.0 + i * 1.3));
			if (onScreen(c, f, x, y, 16, 16)) {
				c.item(DECOR[i], x, y, 1f);
			}
		}
	}

	private static boolean onScreen(PixelCanvas c, Frame f, int x, int y, int w, int h) {
		return c.gx(x) >= 0 && c.gy(y) >= 0 && c.gx(x + w) <= f.guiWidth() && c.gy(y + h) <= f.guiHeight();
	}
}
