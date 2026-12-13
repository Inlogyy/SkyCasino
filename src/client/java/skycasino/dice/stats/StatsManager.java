package skycasino.dice.stats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import skycasino.core.SkyCasino;
import skycasino.dice.detect.DiceType;
import skycasino.core.ConfigPaths;

/**
 * Loads, updates and saves {@link DiceStats}.
 * <p>
 * Follows the same pattern as the config: a corrupt file is never fatal, it
 * falls back to empty counters and logs.
 */
public final class StatsManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path STATS_PATH = ConfigPaths.file("dice-stats.json");

	private static DiceStats stats = new DiceStats();

	private StatsManager() {
	}

	public static DiceStats get() {
		return stats;
	}

	public static void load() {
		ConfigPaths.migrate(ConfigPaths.legacy("dice-mod-stats.json"), STATS_PATH);

		if (!Files.exists(STATS_PATH)) {
			stats = new DiceStats();
			return;
		}

		try {
			DiceStats loaded = GSON.fromJson(Files.readString(STATS_PATH), DiceStats.class);
			stats = loaded != null ? loaded : new DiceStats();
		} catch (Exception e) {
			SkyCasino.LOGGER.warn("Could not read {}, starting from empty stats", STATS_PATH, e);
			stats = new DiceStats();
		}

		stats.sanitise();
	}

	public static void save() {
		try {
			Files.createDirectories(STATS_PATH.getParent());
			Files.writeString(STATS_PATH, GSON.toJson(stats));
		} catch (IOException e) {
			SkyCasino.LOGGER.error("Could not write {}", STATS_PATH, e);
		}
	}

	/**
	 * Records one real roll. Only ever called for a result parsed from a genuine
	 * Hypixel message - simulated test rolls do not reach here.
	 */
	public static void record(DiceType type, int face) {
		if (face < DiceType.MIN_FACE || face > DiceType.MAX_FACE) {
			return;
		}

		DiceStats.Entry entry = stats.forType(type);
		entry.totalRolls++;
		entry.faces[face]++;

		if (face == DiceType.COIN_FACE) {
			entry.jackpots++;
			entry.longestDrought = Math.max(entry.longestDrought, entry.rollsSinceJackpot);
			entry.rollsSinceJackpot = 0;
		} else {
			entry.rollsSinceJackpot++;
			// An ongoing drought counts even before it ends, otherwise the
			// figure only updates on a jackpot and looks stuck.
			entry.longestDrought = Math.max(entry.longestDrought, entry.rollsSinceJackpot);
		}

		if (face == DiceType.DYE_FACE) {
			entry.dyes++;
		}

		save();
	}

	/** Counters for one dice, never null. */
	public static DiceStats.Entry entryFor(DiceType type) {
		return stats.forType(type);
	}

	/** Highest single face count, used to scale the stats chart. */
	public static int busiestFace(DiceType type) {
		DiceStats.Entry entry = stats.dice.get(type.name());

		if (entry == null) {
			return 0;
		}

		int max = 0;

		for (int face = DiceType.MIN_FACE; face <= DiceType.MAX_FACE; face++) {
			max = Math.max(max, entry.faces[face]);
		}

		return max;
	}

	/** Wipes every counter. Only ever called from the stats screen. */
	public static void resetAll() {
		stats = new DiceStats();
		save();
		SkyCasino.LOGGER.info("Dice statistics reset.");
	}
}
