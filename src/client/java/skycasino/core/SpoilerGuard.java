package skycasino.core;

import java.util.ArrayList;
import java.util.List;

import skycasino.dice.roll.RollManager;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.detect.JerryMenuTracker;
import skycasino.jerry.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Keeps the result hidden until the wheel reveals it: while a wheel is active (or queued) the chat, action bar,
 * titles, scoreboard sidebar (purse!) and hotbar are not drawn, and incoming chat messages are held back and re-added
 * in order afterwards. Nothing is changed permanently.
 */
public final class SpoilerGuard {
	private static final List<Identifier> HIDDEN = List.of(
			VanillaHudElements.CHAT,
			VanillaHudElements.OVERLAY_MESSAGE,
			VanillaHudElements.TITLE_AND_SUBTITLE,
			VanillaHudElements.SCOREBOARD,
			VanillaHudElements.HOTBAR,
			VanillaHudElements.HELD_ITEM_TOOLTIP,
			// Not spoilers, but they poke out under the machine; hidden for a clean overlay.
			VanillaHudElements.HEALTH_BAR,
			VanillaHudElements.ARMOR_BAR,
			VanillaHudElements.FOOD_BAR,
			VanillaHudElements.AIR_BAR,
			VanillaHudElements.MOUNT_HEALTH,
			VanillaHudElements.INFO_BAR,
			VanillaHudElements.EXPERIENCE_LEVEL);

	private static final List<Component> held = new ArrayList<>();
	private static boolean wasActive;

	private SpoilerGuard() {
	}

	public static void init() {
		for (Identifier id : HIDDEN) {
			HudElementRegistry.replaceElement(id, original -> (graphics, deltaTracker) -> {
				if (!isActive()) {
					original.extractRenderState(graphics, deltaTracker);
				}
			});
		}

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) {
				return true; // action bar: the element itself is hidden while active
			}
			JerryMenuTracker.onChatMessage(TextUtil.plain(message));
			if (isActive()) {
				held.add(message);
				return false;
			}
			return true;
		});
	}

	/**
	 * Active while either animation is on screen.
	 * <p>
	 * The dice half is included because the scoreboard sidebar shows the purse
	 * and the chat shows the roll result, either of which would give the answer
	 * away before the reels stop.
	 */
	public static boolean isActive() {
		return RouletteManager.isGuardActive() || RollManager.get().state().isActive();
	}

	/** Called every client tick: releases held messages once the last wheel has finished. */
	public static void tick() {
		boolean active = isActive();
		if (wasActive && !active) {
			flush();
		}
		wasActive = active;
	}

	public static void flush() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			held.clear();
			return;
		}
		for (Component message : held) {
			mc.gui.hud.getChat().addServerSystemMessage(message);
		}
		held.clear();
	}

	public static int heldCount() {
		return held.size();
	}
}
