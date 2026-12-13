package skycasino.jerry.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import skycasino.jerry.anim.RouletteSession;
import skycasino.jerry.icons.RewardIcons;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardTier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The reward reveal in the same pixel-art style: a cream "reel window" panel pops open over the wheel with a big icon
 * and the reward name. Rare rewards get blinking bulbs and sparkles (drawn by the machine), jackpots also get a flash
 * and pixel confetti. Also draws the honest fallback panel when no landing is possible.
 */
public final class RevealRenderer {
	private static final int[] CONFETTI_COLORS = {WheelTheme.GOLD, WheelTheme.CREAM, WheelTheme.RED, 0xFF5FD4FF, 0xFF8CFF6A, 0xFFB57BFF};
	private static final Random random = new Random();
	private static final List<double[]> confetti = new ArrayList<>();
	private static int confettiFor = -1;
	private static double lastUpdate = Double.NaN;

	private static final int PANEL_X = 12;
	private static final int PANEL_W = WheelRenderer.W - 24;
	private static final int PANEL_HALF = 38;
	private static final int ICON_SIZE = 40;

	private RevealRenderer() {
	}

	public static void render(GuiGraphicsExtractor g, RouletteSession s, double now, double alpha, WheelRenderer.Frame f) {
		PixelCanvas c = f.canvas(g, alpha);
		updateConfetti(now, f);
		if (s.failTitle != null && (s.phase == RouletteSession.Phase.FAILED || s.phase == RouletteSession.Phase.CLOSING)) {
			renderFailure(c, s);
		} else if (s.revealed && s.reward() != null) {
			renderReward(g, c, s, now, f);
		}
		drawConfetti(c);
	}

	private static void renderReward(GuiGraphicsExtractor g, PixelCanvas c, RouletteSession s, double now, WheelRenderer.Frame f) {
		Reward reward = s.reward();
		JerryBoxType box = s.box();
		RewardTier tier = reward.tier();
		double t = now - s.revealStart;

		if (tier == RewardTier.JACKPOT) {
			if (confettiFor != s.id) {
				spawnConfetti(s.id, c, f);
			}
			double flash = Math.max(0, 0.7 - t * 1.4);
			if (flash > 0) {
				Mesh m = new Mesh();
				m.rect(0, 0, f.guiWidth(), f.guiHeight(), Colors.withAlpha(0xFFFFFF, flash * c.alpha));
				m.submit(g);
			}
		}

		int half = (int) Math.round(PANEL_HALF * easeOutBack(Math.min(1, t / 0.28)));
		if (half < 3) {
			return;
		}
		panel(c, WheelRenderer.CY - half, 2 * half, tier);
		c.flush();
		if (half < PANEL_HALF - 2) {
			return;
		}

		Font font = Minecraft.getInstance().font;
		int top = WheelRenderer.CY - PANEL_HALF;
		c.text(font, box.displayName().toUpperCase(Locale.ROOT), WheelRenderer.CX, top + 5, 0.5f, 0xFF6A6A72, false, true);
		int bob = (int) Math.round(Math.sin(now * 4.0) * 1.5);
		WheelRenderer.drawIcon(c, RewardIcons.icon(reward), WheelRenderer.CX - ICON_SIZE / 2, top + 12 + bob, ICON_SIZE / 16f);

		String name = reward.displayName();
		float nameScale = Math.min(1f, (PANEL_W - 10f) / Math.max(1, font.width(name)));
		int nameColor = switch (tier) {
			case NORMAL -> WheelTheme.TEXT_DARK;
			case RARE -> 0xFFE08A00;
			case JACKPOT -> (int) (now * 6) % 2 == 0 ? WheelTheme.GOLD : WheelTheme.RED;
		};
		c.text(font, name, WheelRenderer.CX, top + 56, nameScale, nameColor, tier != RewardTier.NORMAL, true);

		String odds = String.format(Locale.US, "%.2f%% chance (1 in %s)", box.chancePercent(reward), formatOdds(box.totalWeight() / (double) reward.weight()));
		c.text(font, odds, WheelRenderer.CX, top + 66, 0.5f, 0xFF6A6A72, false, true);
		if (s.mode != RouletteSession.Mode.PREVIEW && Boolean.FALSE.equals(s.claimConfirmed)) {
			c.text(font, "CLAIM MESSAGE DIFFERED - CHECK CHAT", WheelRenderer.CX, top + 71, 0.5f, WheelTheme.RED, false, true);
		}
	}

	private static void renderFailure(PixelCanvas c, RouletteSession s) {
		panel(c, WheelRenderer.CY - PANEL_HALF, 2 * PANEL_HALF, null);
		c.flush();
		Font font = Minecraft.getInstance().font;
		int top = WheelRenderer.CY - PANEL_HALF;
		// Text never goes below half size so it stays readable at small window sizes.
		String title = s.failTitle.toUpperCase(Locale.ROOT);
		float titleScale = Math.max(0.5f, Math.min(1f, (PANEL_W - 8f) / Math.max(1, font.width(title))));
		c.text(font, title, WheelRenderer.CX, top + 5, titleScale, WheelTheme.RED, false, true);
		int y = top + 17;
		int shown = 0;
		for (String line : s.failLines) {
			if (line.isBlank() || line.equals("Click to claim!")) {
				continue;
			}
			if (shown++ >= 5) {
				break;
			}
			float scale = Math.max(0.5f, Math.min(0.75f, (PANEL_W - 8f) / Math.max(1, font.width(line))));
			c.text(font, line, WheelRenderer.CX, y, scale, WheelTheme.TEXT_DARK, false, true);
			y += 8;
		}
		c.text(font, "Rewards come from Hypixel", WheelRenderer.CX, top + 2 * PANEL_HALF - 10, 0.5f, 0xFF6A6A72, false, true);
	}

	/** Cream reel-window panel with a dark outline and notched top/bottom edges like the reference reels. */
	private static void panel(PixelCanvas c, int y, int h, RewardTier tier) {
		int border = tier == RewardTier.JACKPOT ? WheelTheme.GOLD : tier == RewardTier.RARE ? WheelTheme.GOLD_DARK : WheelTheme.OUTLINE;
		c.rect(PANEL_X + 3, y + 3, PANEL_W, h, 0x80000000);
		c.box(PANEL_X - 2, y - 2, PANEL_W + 4, h + 4, WheelTheme.OUTLINE, border, border, border);
		c.box(PANEL_X, y, PANEL_W, h, WheelTheme.OUTLINE, WheelTheme.CREAM, 0xFFFFFFFF, WheelTheme.CREAM_SHADE);
		for (int x = PANEL_X + 5; x < PANEL_X + PANEL_W - 5; x += 4) {
			c.rect(x, y + 2, 2, 1, WheelTheme.CREAM_SHADE);
			c.rect(x, y + h - 3, 2, 1, WheelTheme.CREAM_SHADE);
		}
	}

	// ------------------------------------------------------------------ confetti (in art pixels)

	private static void spawnConfetti(int sessionId, PixelCanvas c, WheelRenderer.Frame f) {
		confettiFor = sessionId;
		confetti.clear();
		double minX = -c.ox / c.p;
		double maxX = (f.guiWidth() - c.ox) / c.p;
		double minY = -c.oy / c.p;
		for (int i = 0; i < 120; i++) {
			confetti.add(new double[] {
					minX + random.nextDouble() * (maxX - minX),
					minY - 10 - random.nextDouble() * 120,
					(random.nextDouble() - 0.5) * 20,
					25 + random.nextDouble() * 35,
					CONFETTI_COLORS[random.nextInt(CONFETTI_COLORS.length)],
					random.nextDouble() * 10});
		}
	}

	private static void updateConfetti(double now, WheelRenderer.Frame f) {
		double dt = Double.isNaN(lastUpdate) ? 0 : Math.min(0.1, now - lastUpdate);
		lastUpdate = now;
		double maxY = (f.guiHeight() - f.oy()) / f.p() + 10;
		for (double[] p : confetti) {
			p[0] += (p[2] + Math.sin(now * 3 + p[5]) * 6) * dt;
			p[1] += p[3] * dt;
		}
		confetti.removeIf(p -> p[1] > maxY);
	}

	private static void drawConfetti(PixelCanvas c) {
		if (confetti.isEmpty()) {
			return;
		}
		double now = System.nanoTime() / 1e9;
		for (double[] p : confetti) {
			boolean flat = ((int) (now * 8 + p[5])) % 2 == 0;
			c.rect((int) Math.floor(p[0]), (int) Math.floor(p[1]), flat ? 2 : 1, 2, (int) p[4]);
		}
		c.flush();
	}

	public static void clearEffects() {
		confetti.clear();
		confettiFor = -1;
	}

	private static String formatOdds(double oneIn) {
		if (oneIn >= 10) {
			return String.valueOf(Math.round(oneIn));
		}
		return String.format(Locale.US, "%.1f", oneIn);
	}

	private static double easeOutBack(double x) {
		double c1 = 1.70158;
		double c3 = c1 + 1;
		return 1 + c3 * Math.pow(x - 1, 3) + c1 * Math.pow(x - 1, 2);
	}
}
