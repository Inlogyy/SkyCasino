package skycasino.dice.chat;

import java.util.Locale;
import java.util.Optional;

import skycasino.core.SkyCasino;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.detect.SkyBlockContext;
import skycasino.dice.roll.RollManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Watches incoming system messages for Hypixel's dice result and hides it while
 * the slot machine is playing, so the overlay does not spoil its own reveal.
 * <p>
 * Only the single matching dice line is ever suppressed, and it is put back into
 * chat once the animation finishes. Every other message passes through
 * untouched, so chat is never broken.
 */
public final class ChatInterceptor {
	/** Narrow enough that the diagnostic below can never spam the log. */
	private static final String DIAGNOSTIC_KEYWORD = "archfiend";

	/** When on, every incoming game message is logged. Set by /dicemod debug. */
	private static boolean debugLogging;

	private ChatInterceptor() {
	}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register(ChatInterceptor::allowGameMessage);

		// Hypixel sends almost everything as system messages, but if a dice
		// result ever arrives on the player-chat path instead, this says so
		// rather than the mod silently doing nothing.
		ClientReceiveMessageEvents.CHAT.register(
				(message, signed, sender, boundType, timestamp) -> noteIfDiceMessage(message, "CHAT"));
	}

	public static void setDebugLogging(boolean enabled) {
		debugLogging = enabled;
	}

	public static boolean isDebugLogging() {
		return debugLogging;
	}

	private static boolean allowGameMessage(Component message, boolean overlay) {
		if (debugLogging) {
			SkyCasino.LOGGER.info("[debug] game message (overlay={}): {}", overlay, describe(message));
		}

		// Action-bar messages are never the dice result and must not be touched.
		if (overlay) {
			return true;
		}

		boolean suppress = shouldSuppress(message);

		if (!suppress) {
			noteIfDiceMessage(message, "GAME");
		}

		return !suppress;
	}

	/**
	 * Decides whether a message is a dice result this mod is going to animate.
	 * Shared with the debug command so simulated rolls take exactly the same
	 * path as real ones.
	 *
	 * @return true if the mod has taken ownership of the message, meaning it
	 *         should be hidden from chat until the animation finishes
	 */
	public static boolean shouldSuppress(Component message) {
		return shouldSuppress(message, true);
	}

	/**
	 * @param realRoll false for a simulated test roll, which must not be
	 *                 recorded in the stats or trigger a party announce
	 */
	public static boolean shouldSuppress(Component message, boolean realRoll) {
		if (!ConfigManager.get().enabled || !SkyBlockContext.isActive()) {
			return false;
		}

		Optional<DiceRollResult> parsed = ResultParser.parse(message);

		if (parsed.isEmpty()) {
			return false;
		}

		// Suppress only if the roll manager actually took ownership of it.
		// If it did not, the message must still reach the player.
		return RollManager.get().onResultDetected(parsed.get(), message, realRoll);
	}

	/**
	 * Logs any dice-looking message the mod did not act on, with enough detail
	 * to see exactly why. This is the fast way to spot a wording change or a
	 * message arriving on an unexpected path, and it stays quiet otherwise
	 * because it only fires on messages mentioning the dice.
	 */
	private static void noteIfDiceMessage(Component message, String path) {
		String plain = message.getString();

		if (!plain.toLowerCase(Locale.ROOT).contains(DIAGNOSTIC_KEYWORD)) {
			return;
		}

		SkyCasino.LOGGER.warn(
				"Saw a dice message on the {} path but did not act on it. "
						+ "parsed={} enabled={} onHypixel={} inSkyBlock={} testMode={} text={}",
				path,
				ResultParser.parse(plain).map(r -> String.valueOf(r.value())).orElse("NO"),
				ConfigManager.get().enabled,
				SkyBlockContext.isOnHypixel(),
				SkyBlockContext.isInSkyBlock(),
				SkyBlockContext.isTestModeOverride(),
				describe(message));
	}

	/** Shows the text with section signs made visible, plus the raw component. */
	private static String describe(Component message) {
		String plain = message.getString().replace("§", "<sec>");
		String raw = message.toString();

		if (raw.length() > 400) {
			raw = raw.substring(0, 400) + "...";
		}

		return "\"" + plain + "\" component=" + raw;
	}

	/**
	 * Puts a previously suppressed message back into the chat log, as though it
	 * had just arrived.
	 */
	public static void restoreMessage(Component message) {
		Minecraft client = Minecraft.getInstance();

		if (client.gui != null) {
			client.gui.hud.getChat().addServerSystemMessage(message);
		}
	}
}
