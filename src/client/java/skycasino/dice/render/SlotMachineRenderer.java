package skycasino.dice.render;

import skycasino.core.SkyCasino;
import skycasino.dice.chat.DiceRollResult;
import skycasino.dice.config.CabinetTheme;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.config.DiceConfig;
import skycasino.dice.detect.DiceType;
import skycasino.dice.roll.RollManager;
import skycasino.dice.roll.RollState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Draws the slot machine as chunky pixel art.
 * <p>
 * The cabinet is laid out on a coarse grid (see {@link Pixel}) in flat colours
 * with hard black outlines, following the reference art: a two-tier marquee
 * with star badges, a dark housing holding three cream reel windows, scroll
 * brackets either side, a ball-topped lever, front buttons, and a pill banner
 * that shows the result. Nothing is textured, so it stays sharp at any scale.
 */
public final class SlotMachineRenderer {
	// --- cabinet layout, in grid units ---
	static final int ART_W = 104;
	static final int ART_H = 108;

	private static final int MARQUEE_X = 10;
	private static final int MARQUEE_Y = 0;
	private static final int MARQUEE_W = 84;
	private static final int MARQUEE_H = 23;

	private static final int BODY_X = 2;
	private static final int BODY_Y = 17;
	private static final int BODY_W = 100;
	private static final int BODY_H = 88;

	private static final int HOUSING_X = 10;
	private static final int HOUSING_Y = 25;
	private static final int HOUSING_W = 84;
	private static final int HOUSING_H = 53;

	private static final int REEL_W = 22;
	private static final int REEL_GAP = 3;
	private static final int REEL_X0 = 16;
	private static final int REEL_Y = 29;

	/**
	 * Three cells of 15 units each. A face is 12 units tall, so this leaves a
	 * clear gap above and below every symbol instead of them running together
	 * as the reel scrolls.
	 */
	private static final int REEL_H = 45;
	private static final int CELL_H = REEL_H / 3;

	private static final int PILL_X = 28;
	private static final int PILL_Y = 85;
	private static final int PILL_W = 48;
	private static final int PILL_H = 12;

	private static final String CREDIT_LINE = "MADE BY INLOGYY";

	/** Logged once rather than every frame. */
	private static boolean renderFailureLogged;

	private SlotMachineRenderer() {
	}

	/**
	 * Whether the machine has anything to draw this frame.
	 * <p>
	 * {@code OverlayHost} asks before it sets up the stratum and the blur, so
	 * the two overlays share one blur request instead of both asking and
	 * tripping Minecraft's once-per-frame limit.
	 */
	public static boolean isVisible() {
		RollManager manager = RollManager.get();

		if (manager.state() == RollState.IDLE) {
			return false;
		}

		return manager.overlayAlpha(System.currentTimeMillis()) > 0.0f;
	}

	/**
	 * Entry point from the HUD.
	 * <p>
	 * Nothing this mod draws is important enough to take the game down with it,
	 * so a failure here is swallowed and the overlay is dropped for the rest of
	 * the roll instead of throwing into Minecraft's render loop.
	 */
	public static void render(GuiGraphicsExtractor g) {
		try {
			draw(g);
		} catch (Exception e) {
			if (!renderFailureLogged) {
				renderFailureLogged = true;
				SkyCasino.LOGGER.error("Slot machine rendering failed; hiding the overlay.", e);
			}

			RollManager.get().reset();
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		RollManager manager = RollManager.get();
		RollState state = manager.state();

		if (state == RollState.IDLE) {
			return;
		}

		long now = System.currentTimeMillis();
		float alpha = manager.overlayAlpha(now);

		if (alpha <= 0.0f) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		DiceConfig config = ConfigManager.get();
		CabinetTheme theme = config.cabinetTheme;

		drawBackdrop(g, alpha);

		DiceRollResult result = manager.result();
		long resultElapsed = manager.resultDisplayElapsedMs(now);
		boolean showing = state.isShowingResult() && result != null;
		boolean jackpot = showing && result.isJackpot();
		boolean dye = showing && result.isDye();

		drawResultTint(g, showing, result, resultElapsed, alpha, jackpot, dye);

		int centreX = g.guiWidth() / 2 + config.posX;
		int centreY = g.guiHeight() / 2 + config.posY;

		float shake = 0.0f;

		if (showing) {
			if (dye) {
				shake = DyeEffects.shakeAmount(resultElapsed);
			} else if (jackpot) {
				shake = JackpotEffects.shakeAmount(resultElapsed);
			} else {
				shake = HealthEffects.shakeAmount(result, resultElapsed);
			}
		}

		float shakeX = shake == 0.0f ? 0.0f : (float) Math.sin(now / 21.0) * shake;
		float shakeY = shake == 0.0f ? 0.0f : (float) Math.cos(now / 17.0) * shake;

		g.pose().pushMatrix();
		g.pose().translate(centreX + shakeX, centreY + shakeY);
		g.pose().scale(config.scale);
		g.pose().translate(-ART_W * Pixel.P / 2.0f, -ART_H * Pixel.P / 2.0f);

		if (dye) {
			DyeEffects.drawBackdrop(g, resultElapsed, alpha, ART_W, ART_H);
		} else if (jackpot) {
			JackpotEffects.drawBackdrop(g, resultElapsed, alpha, ART_W, ART_H);
		}

		drawDecorations(g, now, alpha, theme);
		drawCabinet(g, font, manager, theme, now, alpha);

		if (showing) {
			if (dye) {
				DyeEffects.draw(g, font, resultElapsed, alpha, ART_W, ART_H);
			} else if (jackpot) {
				JackpotEffects.draw(g, font, resultElapsed, alpha, ART_W, ART_H,
						result.coinPayout());
			} else {
				HealthEffects.draw(g, font, result, resultElapsed, alpha, ART_W, ART_H);
			}
		}

		g.pose().popMatrix();
	}

	// ------------------------------------------------------------- backdrop

	/**
	 * Dims everything behind the machine, which is also what keeps the chat log
	 * from being readable during the animation.
	 * <p>
	 * The blur itself is requested by OverlayHost, which owns the single
	 * per-frame blur shared with the Jerry wheel.
	 */
	private static void drawBackdrop(GuiGraphicsExtractor g, float alpha) {
		int w = g.guiWidth();
		int h = g.guiHeight();

		g.fill(0, 0, w, h, Draw.fade(0xC8080A10, alpha));

		int band = Math.max(20, h / 4);
		g.fillGradient(0, 0, w, band, Draw.fade(0x99000000, alpha), Draw.fade(0x00000000, alpha));
		g.fillGradient(0, h - band, w, h, Draw.fade(0x00000000, alpha), Draw.fade(0x99000000, alpha));
	}

	/** Brief full-screen colour wash at the moment of the reveal. */
	private static void drawResultTint(GuiGraphicsExtractor g, boolean showing,
			DiceRollResult result, long resultElapsed, float alpha, boolean jackpot, boolean dye) {
		if (!showing) {
			return;
		}

		int tint;

		if (dye) {
			tint = DyeEffects.screenTint(resultElapsed, alpha);
		} else if (jackpot) {
			tint = JackpotEffects.screenTint(resultElapsed, alpha);
		} else {
			tint = HealthEffects.screenTint(result, resultElapsed, alpha);
		}

		if ((tint >>> 24) != 0) {
			g.fill(0, 0, g.guiWidth(), g.guiHeight(), tint);
		}
	}

	// -------------------------------------------------------------- cabinet

	private static void drawCabinet(GuiGraphicsExtractor g, Font font, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		drawBody(g, theme, alpha);
		drawBodyTrim(g, manager, theme, now, alpha);
		drawHousing(g, theme, alpha);
		drawReels(g, font, manager, alpha, now);
		maskReelOverflow(g, theme, alpha);
		drawReelFurniture(g, manager, theme, now, alpha);
		drawMarquee(g, font, manager, theme, now, alpha);
		drawPill(g, font, manager, theme, now, alpha);
		drawControls(g, manager, theme, alpha);
		drawMarqueeTrim(g, manager, theme, now, alpha);
	}

	private static void drawBody(GuiGraphicsExtractor g, CabinetTheme theme, float alpha) {
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		// Cast shadow, offset down-right like the reference.
		Pixel.roundedBox(g, BODY_X + 2, BODY_Y + 3, BODY_W, BODY_H, 4, Draw.fade(0x77000000, alpha));

		Pixel.roundedBoxOutlined(g, BODY_X, BODY_Y, BODY_W, BODY_H, 4,
				Draw.fade(theme.body(), alpha), outline);

		// Flat blocks of shade instead of a gradient: darker base, lighter top
		// edge. This is what keeps it reading as pixel art.
		Pixel.rect(g, BODY_X + 1, BODY_Y + BODY_H - 10, BODY_W - 2, 9,
				Draw.fade(theme.bodyDark(), alpha));
		Pixel.rect(g, BODY_X + 2, BODY_Y + 1, BODY_W - 4, 2, Draw.fade(brighten(theme.body()), alpha));

		// Gold trim rails down each side.
		Pixel.rect(g, BODY_X + 2, BODY_Y + 6, 2, BODY_H - 18, Draw.fade(theme.trim(), alpha));
		Pixel.rect(g, BODY_X + BODY_W - 4, BODY_Y + 6, 2, BODY_H - 18,
				Draw.fade(theme.trim(), alpha));
	}

	private static void drawMarquee(GuiGraphicsExtractor g, Font font, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.roundedBoxOutlined(g, MARQUEE_X, MARQUEE_Y, MARQUEE_W, MARQUEE_H, 3,
				Draw.fade(theme.bodyDark(), alpha), outline);
		// Trim rules sit clear of the text: the credit line is 3 units tall and
		// the tier line 9, so nothing overlaps either rule.
		Pixel.rect(g, MARQUEE_X + 2, MARQUEE_Y + 2, MARQUEE_W - 4, 1,
				Draw.fade(theme.trim(), alpha));
		Pixel.rect(g, MARQUEE_X + 2, MARQUEE_Y + MARQUEE_H - 2, MARQUEE_W - 4, 1,
				Draw.fade(theme.trim(), alpha));

		drawStarBadge(g, MARQUEE_X + 7, MARQUEE_Y + 13, theme, now, alpha, 0);
		drawStarBadge(g, MARQUEE_X + MARQUEE_W - 7, MARQUEE_Y + 13, theme, now, alpha, 1);

		// The credit line doubles as the queue indicator, so a second roll
		// waiting behind this one is visible rather than silent.
		int queued = manager.queuedCount();
		String topLine = queued > 0 ? "+" + queued + " QUEUED" : CREDIT_LINE;
		int topColour = queued > 0 ? 0xFFFFE9A8 : theme.trim();

		int creditX = Pixel.centreX(font, topLine, MARQUEE_X, MARQUEE_W, 1);
		Pixel.text(g, font, topLine, creditX, MARQUEE_Y + 4, 1, Draw.fade(topColour, alpha));

		DiceType type = manager.activeType();
		String tier = type != null ? type.marqueeLabel() : "LOW TIER";
		int tierX = Pixel.centreX(font, tier, MARQUEE_X, MARQUEE_W, 3);
		Pixel.textShadowed(g, font, tier, tierX, MARQUEE_Y + 9, 3,
				Draw.fade(0xFFFFE9A8, alpha), Draw.fade(CabinetTheme.OUTLINE, alpha));
	}

	/** Gold star on a dark square, blinking out of phase with its twin. */
	private static void drawStarBadge(GuiGraphicsExtractor g, int cx, int cy, CabinetTheme theme,
			long now, float alpha, int phase) {
		boolean lit = ((now / 420L) + phase) % 2 == 0;
		int star = lit ? 0xFFFFF0B0 : theme.trimDark();

		Pixel.roundedBoxOutlined(g, cx - 4, cy - 4, 8, 8, 1, Draw.fade(theme.bodyDarkest(), alpha),
				Draw.fade(CabinetTheme.OUTLINE, alpha));

		int c = Draw.fade(star, alpha);
		Pixel.rect(g, cx - 1, cy - 3, 2, 6, c);
		Pixel.rect(g, cx - 3, cy - 1, 6, 2, c);
		Pixel.rect(g, cx - 2, cy - 2, 1, 1, c);
		Pixel.rect(g, cx + 1, cy - 2, 1, 1, c);
		Pixel.rect(g, cx - 2, cy + 1, 1, 1, c);
		Pixel.rect(g, cx + 1, cy + 1, 1, 1, c);
	}

	private static void drawHousing(GuiGraphicsExtractor g, CabinetTheme theme, float alpha) {
		Pixel.roundedBoxOutlined(g, HOUSING_X, HOUSING_Y, HOUSING_W, HOUSING_H, 2,
				Draw.fade(theme.housing(), alpha), Draw.fade(CabinetTheme.OUTLINE, alpha));

		for (int reel = 0; reel < ReelAnimator.REEL_COUNT; reel++) {
			Pixel.rect(g, reelX(reel), REEL_Y, REEL_W, REEL_H, Draw.fade(CabinetTheme.WINDOW, alpha));
		}
	}

	private static void drawReels(GuiGraphicsExtractor g, Font font, RollManager manager,
			float alpha, long now) {
		ReelAnimator reels = manager.reels();

		if (reels == null) {
			return;
		}

		for (int reel = 0; reel < ReelAnimator.REEL_COUNT; reel++) {
			int x = reelX(reel);
			double fraction = reels.cellFraction(reel, now);
			int shift = (int) Math.round(fraction * CELL_H);

			for (int offset = -1; offset <= 2; offset++) {
				int symbol = reels.symbolAt(reel, offset, now);
				int cellY = REEL_Y + (offset + 1) * CELL_H - shift;
				Symbols.draw(g, font, symbol, x, cellY, REEL_W, CELL_H, alpha);
			}
		}
	}

	/**
	 * Symbols are drawn as whole cells and can spill outside their window, so
	 * everything around the windows is repainted on top. This is done instead
	 * of scissoring because it does not depend on how the clip rectangle
	 * interacts with the matrix stack.
	 */
	private static void maskReelOverflow(GuiGraphicsExtractor g, CabinetTheme theme, float alpha) {
		int housing = Draw.fade(theme.housing(), alpha);
		int bottom = REEL_Y + REEL_H;

		Pixel.rect(g, HOUSING_X, HOUSING_Y, HOUSING_W, REEL_Y - HOUSING_Y, housing);
		Pixel.rect(g, HOUSING_X, bottom, HOUSING_W, HOUSING_Y + HOUSING_H - bottom, housing);
		Pixel.rect(g, HOUSING_X, REEL_Y, REEL_X0 - HOUSING_X, REEL_H, housing);

		for (int reel = 0; reel < ReelAnimator.REEL_COUNT - 1; reel++) {
			Pixel.rect(g, reelX(reel) + REEL_W, REEL_Y, REEL_GAP, REEL_H, housing);
		}

		int lastRight = reelX(ReelAnimator.REEL_COUNT - 1) + REEL_W;
		Pixel.rect(g, lastRight, REEL_Y, HOUSING_X + HOUSING_W - lastRight, REEL_H, housing);

		// Anything that spilled past the housing entirely.
		int body = Draw.fade(theme.body(), alpha);
		Pixel.rect(g, BODY_X + 1, BODY_Y + 1, BODY_W - 2, HOUSING_Y - BODY_Y - 1, body);
		Pixel.rect(g, BODY_X + 1, HOUSING_Y + HOUSING_H, BODY_W - 2,
				BODY_Y + BODY_H - (HOUSING_Y + HOUSING_H) - 1, body);
		Pixel.rect(g, BODY_X + 1, BODY_Y + BODY_H - 10, BODY_W - 2, 9,
				Draw.fade(theme.bodyDark(), alpha));
	}

	/** Window outlines, shading and the scroll brackets either side. */
	private static void drawReelFurniture(GuiGraphicsExtractor g, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		ReelAnimator reels = manager.reels();
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		for (int reel = 0; reel < ReelAnimator.REEL_COUNT; reel++) {
			int x = reelX(reel);

			// Top and bottom shade bands sell the curve of a physical reel.
			Pixel.rect(g, x, REEL_Y, REEL_W, 2, Draw.fade(CabinetTheme.WINDOW_SHADE, alpha));
			Pixel.rect(g, x, REEL_Y + REEL_H - 2, REEL_W, 2,
					Draw.fade(CabinetTheme.WINDOW_SHADE, alpha));

			Pixel.outline(g, x - 1, REEL_Y - 1, REEL_W + 2, REEL_H + 2, 1, outline);

			boolean stopped = reels != null && reels.isReelStopped(reel, now);
			Pixel.outline(g, x - 2, REEL_Y - 2, REEL_W + 4, REEL_H + 4, 1,
					Draw.fade(stopped ? theme.trim() : theme.trimDark(), alpha));
		}

		drawScrollBracket(g, HOUSING_X + 2, REEL_Y + 1, false, theme, alpha);
		drawScrollBracket(g, HOUSING_X + HOUSING_W - 4, REEL_Y + 1, true, theme, alpha);
		drawScrollBracket(g, HOUSING_X + 2, REEL_Y + REEL_H - 9, false, theme, alpha);
		drawScrollBracket(g, HOUSING_X + HOUSING_W - 4, REEL_Y + REEL_H - 9, true, theme, alpha);
	}

	/** Small "C" shaped ornament, mirrored for the right-hand side. */
	private static void drawScrollBracket(GuiGraphicsExtractor g, int x, int y, boolean mirrored,
			CabinetTheme theme, float alpha) {
		int c = Draw.fade(theme.trim(), alpha);
		int dir = mirrored ? -1 : 1;
		int originX = mirrored ? x + 2 : x;

		Pixel.rect(g, originX, y, 2, 8, c);
		Pixel.rect(g, originX + dir * 2, y, 2, 2, c);
		Pixel.rect(g, originX + dir * 2, y + 6, 2, 2, c);
	}

	/** The banner across the front: status while spinning, result afterwards. */
	private static void drawPill(GuiGraphicsExtractor g, Font font, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		DiceRollResult result = manager.result();
		boolean showing = manager.state().isShowingResult() && result != null;

		int fill;
		String label;
		int labelColour;

		if (showing && result.isDye()) {
			boolean flash = (now / 130L) % 2 == 0;
			fill = flash ? DyeArt.MAROON_LIGHT : DyeArt.MAROON_DARK;
			label = "DYE!";
			labelColour = flash ? 0xFFFFF0C0 : DyeArt.GOLD;
		} else if (showing && result.isJackpot()) {
			boolean flash = (now / 130L) % 2 == 0;
			fill = flash ? theme.trim() : 0xFFB9451F;
			label = "JACKPOT!";
			labelColour = flash ? CabinetTheme.OUTLINE : 0xFFFFE9A8;
		} else if (showing) {
			fill = theme.bodyDarkest();
			label = "ROLLED " + result.value();
			labelColour = 0xFFFFE9A8;
		} else {
			fill = theme.bodyDarkest();
			label = manager.state() == RollState.SPINNING ? "ROLLING" : "GOOD LUCK";
			labelColour = theme.trim();
		}

		Pixel.roundedBoxOutlined(g, PILL_X, PILL_Y, PILL_W, PILL_H, 4, Draw.fade(fill, alpha),
				Draw.fade(CabinetTheme.OUTLINE, alpha));

		int labelX = Pixel.centreX(font, label, PILL_X, PILL_W, 2);
		Pixel.text(g, font, label, labelX, PILL_Y + 3, 2, Draw.fade(labelColour, alpha));
	}

	/** Front buttons and the side lever. */
	private static void drawControls(GuiGraphicsExtractor g, RollManager manager,
			CabinetTheme theme, float alpha) {
		int outline = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.circleOutlined(g, 16, 99, 3, Draw.fade(0xFFE8E2D2, alpha), outline);
		Pixel.circleOutlined(g, 25, 99, 3, Draw.fade(0xFF9AA0B0, alpha), outline);
		Pixel.circleOutlined(g, 88, 98, 5, Draw.fade(theme.accent(), alpha), outline);
		Pixel.rect(g, 86, 95, 2, 2, Draw.fade(brighten(theme.accent()), alpha));

		// Lever: drops once the reels are on their way down.
		boolean pulled = manager.state() != RollState.SPINNING;
		int travel = pulled ? 12 : 0;

		Pixel.rect(g, 99, 46, 5, 6, Draw.fade(theme.bodyDarkest(), alpha));
		Pixel.outline(g, 99, 46, 5, 6, 1, outline);
		Pixel.rect(g, 100, 32 + travel, 3, 16, Draw.fade(0xFFBFC4D4, alpha));
		Pixel.rect(g, 100, 32 + travel, 1, 16, Draw.fade(0xFF7B8090, alpha));
		Pixel.circleOutlined(g, 101, 30 + travel, 4, Draw.fade(theme.accent(), alpha), outline);
		Pixel.rect(g, 99, 28 + travel, 2, 2, Draw.fade(brighten(theme.accent()), alpha));
	}

	/**
	 * Strobing colour for the jackpot and dye trim, or 0 when neither is
	 * playing.
	 */
	private static int trimColour(RollManager manager, CabinetTheme theme, long now, float alpha) {
		DiceRollResult result = manager.result();

		if (!manager.state().isShowingResult() || result == null
				|| !(result.isJackpot() || result.isDye())) {
			return 0;
		}

		boolean flash = (now / 90L) % 2 == 0;
		int colour = result.isDye()
				? (flash ? DyeArt.GOLD_LIGHT : DyeArt.MAROON_LIGHT)
				: (flash ? 0xFFFFFFFF : theme.trim());

		return Draw.fade(colour, alpha * 0.9f);
	}

	/**
	 * Trim hugging the body's silhouette.
	 * <p>
	 * Drawn before the marquee so the marquee, which overlaps the top of the
	 * body, covers this pass's top edge. Outlining the body alone afterwards
	 * would drag a line straight across the marquee's face.
	 */
	private static void drawBodyTrim(GuiGraphicsExtractor g, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		int colour = trimColour(manager, theme, now, alpha);

		if (colour == 0) {
			return;
		}

		Pixel.roundedOutline(g, BODY_X - 2, BODY_Y - 2, BODY_W + 4, BODY_H + 4, 6, 1, colour);
	}

	/** Trim hugging the marquee, which sits proud of the body. */
	private static void drawMarqueeTrim(GuiGraphicsExtractor g, RollManager manager,
			CabinetTheme theme, long now, float alpha) {
		int colour = trimColour(manager, theme, now, alpha);

		if (colour == 0) {
			return;
		}

		Pixel.roundedOutline(g, MARQUEE_X - 2, MARQUEE_Y - 2, MARQUEE_W + 4, MARQUEE_H + 4, 5, 1,
				colour);
	}

	// ---------------------------------------------------------- decorations

	/**
	 * Floating charms around the cabinet, as in the reference. They bob on
	 * fixed paths so the frame feels alive without pulling focus.
	 */
	private static void drawDecorations(GuiGraphicsExtractor g, long now, float alpha,
			CabinetTheme theme) {
		float t = now / 1000.0f;

		drawCherries(g, -12, 20 + bob(t, 0), alpha);
		drawDiamond(g, 114, 26 + bob(t, 1), alpha);
		drawBell(g, -13, 64 + bob(t, 2), alpha);
		drawSeven(g, 115, 72 + bob(t, 3), theme, alpha);

		drawTwinkle(g, 112, 8, t, 0, alpha);
		drawTwinkle(g, -8, 92, t, 1, alpha);
		drawTwinkle(g, 108, 100, t, 2, alpha);
		drawTwinkle(g, -6, 4, t, 3, alpha);
	}

	private static int bob(float t, int index) {
		return Math.round((float) Math.sin(t * 1.3 + index * 1.7) * 2.0f);
	}

	private static void drawCherries(GuiGraphicsExtractor g, int x, int y, float alpha) {
		int red = Draw.fade(0xFFD8323C, alpha);
		int dark = Draw.fade(CabinetTheme.OUTLINE, alpha);
		int green = Draw.fade(0xFF4CA34C, alpha);

		Pixel.circleOutlined(g, x, y + 6, 3, red, dark);
		Pixel.circleOutlined(g, x + 7, y + 8, 3, red, dark);
		Pixel.rect(g, x + 1, y, 2, 6, green);
		Pixel.rect(g, x + 3, y, 4, 2, green);
		Pixel.rect(g, x + 6, y + 1, 2, 7, green);
	}

	private static void drawDiamond(GuiGraphicsExtractor g, int x, int y, float alpha) {
		int light = Draw.fade(0xFF7FE8F5, alpha);
		int mid = Draw.fade(0xFF3BB8D8, alpha);
		int dark = Draw.fade(CabinetTheme.OUTLINE, alpha);

		for (int row = 0; row < 5; row++) {
			int half = row < 2 ? row + 2 : 5 - row + 1;
			Pixel.rect(g, x - half - 1, y + row, half * 2 + 2, 1, dark);
			Pixel.rect(g, x - half, y + row, half * 2, 1, row < 2 ? light : mid);
		}

		Pixel.rect(g, x - 4, y - 1, 8, 1, dark);
		Pixel.rect(g, x - 1, y + 5, 2, 1, dark);
	}

	private static void drawBell(GuiGraphicsExtractor g, int x, int y, float alpha) {
		int gold = Draw.fade(0xFFF2C14E, alpha);
		int goldDark = Draw.fade(0xFFB0862A, alpha);
		int dark = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.rect(g, x - 1, y - 1, 2, 2, dark);

		for (int row = 0; row < 6; row++) {
			int half = 1 + row;
			Pixel.rect(g, x - half - 1, y + row, half * 2 + 2, 1, dark);
			Pixel.rect(g, x - half, y + row, half * 2, 1, row > 3 ? goldDark : gold);
		}

		Pixel.rect(g, x - 8, y + 6, 16, 2, gold);
		Pixel.outline(g, x - 8, y + 6, 16, 2, 1, dark);
		Pixel.rect(g, x - 1, y + 8, 2, 2, goldDark);
	}

	private static void drawSeven(GuiGraphicsExtractor g, int x, int y, CabinetTheme theme,
			float alpha) {
		int red = Draw.fade(0xFFD8323C, alpha);
		int dark = Draw.fade(CabinetTheme.OUTLINE, alpha);

		Pixel.rect(g, x - 5, y - 1, 10, 3, dark);
		Pixel.rect(g, x - 4, y, 8, 2, red);

		for (int row = 0; row < 7; row++) {
			int offset = 3 - row / 2;
			Pixel.rect(g, x + offset - 1, y + 2 + row, 4, 1, dark);
			Pixel.rect(g, x + offset, y + 2 + row, 2, 1, red);
		}
	}

	private static void drawTwinkle(GuiGraphicsExtractor g, int x, int y, float t, int index,
			float alpha) {
		float phase = (t * 0.9f + index * 0.37f) % 1.0f;
		float strength = (float) Math.sin(phase * Math.PI);

		if (strength <= 0.1f) {
			return;
		}

		int size = 1 + Math.round(strength * 2);
		int c = Draw.fade(0xFFFFF0B0, alpha * strength);

		Pixel.rect(g, x - size, y, size * 2 + 1, 1, c);
		Pixel.rect(g, x, y - size, 1, size * 2 + 1, c);
	}

	// ------------------------------------------------------------- helpers

	private static int reelX(int reel) {
		return REEL_X0 + reel * (REEL_W + REEL_GAP);
	}

	/** Lightens a colour for top-edge highlights. */
	private static int brighten(int argb) {
		return Draw.lerpColour(argb, 0xFFFFFFFF, 0.35f);
	}
}
