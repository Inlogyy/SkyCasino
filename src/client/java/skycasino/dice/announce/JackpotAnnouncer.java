package skycasino.dice.announce;

import skycasino.core.SkyCasino;
import skycasino.dice.chat.DiceRollResult;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.config.DiceConfig;
import skycasino.dice.detect.DiceType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * Posts a customisable message to party chat when a rare result lands.
 * <p>
 * This sends a real message from the player's account, so it is deliberately
 * conservative: <b>off by default</b>, limited to coin jackpots and dyes, and
 * hard-capped to one message a minute. Automated chat can read as spam to other
 * players, so nothing here fires unless the user has explicitly turned it on.
 * <p>
 * Only genuine results reach this class - simulated test rolls never do.
 */
public final class JackpotAnnouncer {
	/**
	 * Hard floor between messages. Jackpots are rare enough that this never
	 * gets in the way, and it means a bug upstream cannot flood party chat.
	 */
	private static final long COOLDOWN_MS = 60_000;

	/** Leaves room for the "/pc " prefix inside Minecraft's chat limit. */
	private static final int MAX_MESSAGE_LENGTH = 200;

	private static long lastAnnounceMs;

	private JackpotAnnouncer() {
	}

	/** Called only for real, parsed results. */
	public static void onResult(DiceRollResult result) {
		DiceConfig config = ConfigManager.get();

		if (!config.announceEnabled) {
			return;
		}

		if (!result.isJackpot() && !result.isDye()) {
			return;
		}

		String template = templateFor(result, config);

		if (template == null || template.isBlank()) {
			return;
		}

		long now = System.currentTimeMillis();

		if (now - lastAnnounceMs < COOLDOWN_MS) {
			SkyCasino.LOGGER.info("Skipping announce; still within the {}s cooldown.",
					COOLDOWN_MS / 1000);
			return;
		}

		String message = sanitise(fill(template, result));

		if (message.isEmpty()) {
			return;
		}

		if (send(message)) {
			lastAnnounceMs = now;
		}
	}

	private static String templateFor(DiceRollResult result, DiceConfig config) {
		if (result.isDye()) {
			return config.announceDye;
		}

		return result.type() == DiceType.HIGH_CLASS_ARCHFIEND
				? config.announceHighClassJackpot
				: config.announceArchfiendJackpot;
	}

	private static String fill(String template, DiceRollResult result) {
		return template
				.replace("{coins}", formatCoins(result.coinPayout()))
				.replace("{dice}", result.type().displayName())
				.replace("{face}", Integer.toString(result.value()));
	}

	/**
	 * Strips anything that would turn the message into a different command or
	 * split it across lines, and keeps it inside the chat length limit.
	 */
	private static String sanitise(String message) {
		String cleaned = message.replace('\n', ' ').replace('\r', ' ').trim();

		// A leading slash would make this run some other command entirely.
		while (cleaned.startsWith("/")) {
			cleaned = cleaned.substring(1).trim();
		}

		if (cleaned.length() > MAX_MESSAGE_LENGTH) {
			cleaned = cleaned.substring(0, MAX_MESSAGE_LENGTH);
		}

		return cleaned;
	}

	private static boolean send(String message) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();

		if (connection == null) {
			return false;
		}

		// sendCommand takes the command without its leading slash.
		connection.sendCommand("pc " + message);
		SkyCasino.LOGGER.info("Announced to party chat: {}", message);
		return true;
	}

	private static String formatCoins(long value) {
		StringBuilder digits = new StringBuilder(Long.toString(value));

		for (int insertAt = digits.length() - 3; insertAt > 0; insertAt -= 3) {
			digits.insert(insertAt, ',');
		}

		return digits.toString();
	}

	/** Lets the cooldown be cleared on disconnect. */
	public static void reset() {
		lastAnnounceMs = 0;
	}
}
