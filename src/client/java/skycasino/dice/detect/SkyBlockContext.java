package skycasino.dice.detect;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

/**
 * Works out whether the player is actually on Hypixel SkyBlock, without
 * depending on SkyHanni, NEU, SBA or anything else.
 * <p>
 * This is purely a guard against false positives: the mod stays quiet on other
 * servers and in singleplayer.
 */
public final class SkyBlockContext {
	private static final String HYPIXEL_DOMAIN = "hypixel.net";

	/** Set by the debug command so the pipeline can be exercised offline. */
	private static boolean testModeOverride = false;

	private SkyBlockContext() {
	}

	public static void setTestModeOverride(boolean override) {
		testModeOverride = override;
	}

	public static boolean isTestModeOverride() {
		return testModeOverride;
	}

	/** True when the animation is allowed to run. */
	public static boolean isActive() {
		return testModeOverride || (isOnHypixel() && isInSkyBlock());
	}

	public static boolean isOnHypixel() {
		Minecraft client = Minecraft.getInstance();

		if (client.isLocalServer()) {
			return false;
		}

		ServerData server = client.getCurrentServer();

		if (server == null || server.ip == null) {
			return false;
		}

		return server.ip.toLowerCase(Locale.ROOT).contains(HYPIXEL_DOMAIN);
	}

	/**
	 * SkyBlock puts "SKYBLOCK" in the sidebar objective title. This is the same
	 * signal every SkyBlock mod uses and it survives lobby switches.
	 */
	public static boolean isInSkyBlock() {
		ClientLevel level = Minecraft.getInstance().level;

		if (level == null) {
			return false;
		}

		Scoreboard scoreboard = level.getScoreboard();
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);

		if (objective == null) {
			return false;
		}

		String title = objective.getDisplayName().getString().toUpperCase(Locale.ROOT);
		return title.contains("SKYBLOCK");
	}
}
