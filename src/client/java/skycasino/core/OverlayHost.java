package skycasino.core;


import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import skycasino.dice.render.SlotMachineRenderer;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.anim.RouletteSession;
import skycasino.jerry.detect.JerryMenuTracker;
import skycasino.jerry.render.Colors;
import skycasino.jerry.render.Mesh;
import skycasino.jerry.render.RevealRenderer;
import skycasino.jerry.render.WheelRenderer;
import skycasino.mixin.GuiRenderStateAccessor;

/**
 * Puts both overlays on screen: the Jerry wheel and the dice slot machine.
 * <p>
 * Drawn from the HUD when no screen is open and after the screen when one is,
 * so an open menu never hides the animation. Also blocks input to the hidden
 * Jerry menu.
 * <p>
 * Hosting both here matters for more than tidiness: Minecraft allows the blur
 * post-process to be requested only <b>once per frame</b> and throws on the
 * second attempt. With each half blurring independently, any frame where both
 * were active would have crashed the game. This is the single place that asks.
 */
public final class OverlayHost {
	private OverlayHost() {
	}

	public static void init() {
		HudElementRegistry.addLast(SkyCasino.id("overlay"), (graphics, deltaTracker) -> {
			if (Minecraft.getInstance().gui.screen() == null) {
				render(graphics);
			}
		});

		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> render(graphics));

			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !JerryMenuTracker.isHiddenJerryScreen(s));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> !JerryMenuTracker.isHiddenJerryScreen(s));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> !JerryMenuTracker.isHiddenJerryScreen(s));
			ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, h, v) -> !JerryMenuTracker.isHiddenJerryScreen(s));
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> {
				if (!JerryMenuTracker.isHiddenJerryScreen(s)) {
					return true;
				}
				if (SkyCasinoKeys.SKIP.matches(key)) {
					SkyCasinoKeys.skipEverything();
					return false;
				}
				// Esc only once the reward is claimed / the session gave up; every other key is swallowed so nothing
				// (hotbar swaps, drop, inventory key) can touch the hidden menu.
				return key.key() == InputConstants.KEY_ESCAPE && JerryMenuTracker.allowsEscape(s);
			});
		});
	}

	public static void render(GuiGraphicsExtractor graphics) {
		RouletteManager.frame();

		RouletteSession session = RouletteManager.current();
		double now = RouletteManager.now();
		double wheelAlpha = session == null || session.layout() == null
				? 0.0
				: RouletteManager.overlayAlpha(session, now);

		boolean wheelVisible = wheelAlpha > 0.01;
		boolean machineVisible = SlotMachineRenderer.isVisible();

		if (!wheelVisible && !machineVisible) {
			return;
		}

		graphics.nextStratum();

		// One blur request for the whole frame, whichever overlay asked for it.
		if ((wheelVisible && wheelAlpha > 0.3 || machineVisible) && canBlur(graphics)) {
			graphics.blurBeforeThisStratum();
		}

		if (wheelVisible) {
			Mesh background = new Mesh();
			background.rect(0, 0, graphics.guiWidth(), graphics.guiHeight(),
					Colors.withAlpha(0x05060A, 0.55 * wheelAlpha));
			background.submit(graphics);

			WheelRenderer.Frame frame = WheelRenderer.frame(graphics);
			WheelRenderer.render(graphics, session, now, wheelAlpha, frame);
			RevealRenderer.render(graphics, session, now, wheelAlpha, frame);
		}

		if (machineVisible) {
			SlotMachineRenderer.render(graphics);
		}
	}

	/** Vanilla allows one blur per frame (a second one throws), so only blur if nobody has yet and blur is enabled. */
	private static boolean canBlur(GuiGraphicsExtractor graphics) {
		if (Minecraft.getInstance().options.getMenuBackgroundBlurriness() < 1) {
			return false;
		}

		return ((GuiRenderStateAccessor) graphics.guiRenderState)
				.skycasino$getFirstStratumAfterBlur() == Integer.MAX_VALUE;
	}
}
