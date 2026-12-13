package skycasino.dice.stats;

import java.util.LinkedHashMap;
import java.util.Map;

import skycasino.dice.detect.DiceType;

/**
 * Persisted roll counters, serialised to JSON as-is.
 * <p>
 * Only real results parsed from Hypixel are counted. Test rolls from
 * {@code /diceroll} are deliberately excluded, so the numbers stay honest.
 */
public class DiceStats {
	/** Keyed by {@link DiceType#name()} so the file survives enum reordering. */
	public Map<String, Entry> dice = new LinkedHashMap<>();

	public Entry forType(DiceType type) {
		return dice.computeIfAbsent(type.name(), key -> new Entry());
	}

	/** Counters for a single dice type. */
	public static class Entry {
		public int totalRolls;

		/** Indexed by face; slot 0 is unused so a face maps to its own index. */
		public int[] faces = new int[DiceType.MAX_FACE + 1];

		/** Rolls since the last coin jackpot on this dice. */
		public int rollsSinceJackpot;

		/** Lifetime count of coin jackpots. */
		public int jackpots;

		/** Lifetime count of Archfiend Dyes. */
		public int dyes;

		/** Worst run without a coin jackpot, for the drought figure. */
		public int longestDrought;

		/** Repairs a file written by an older or hand-edited version. */
		void sanitise() {
			if (faces == null || faces.length != DiceType.MAX_FACE + 1) {
				int[] replacement = new int[DiceType.MAX_FACE + 1];

				if (faces != null) {
					System.arraycopy(faces, 0, replacement, 0,
							Math.min(faces.length, replacement.length));
				}

				faces = replacement;
			}

			totalRolls = Math.max(0, totalRolls);
			rollsSinceJackpot = Math.max(0, rollsSinceJackpot);
			jackpots = Math.max(0, jackpots);
			dyes = Math.max(0, dyes);
			longestDrought = Math.max(0, longestDrought);
		}
	}

	public void sanitise() {
		if (dice == null) {
			dice = new LinkedHashMap<>();
			return;
		}

		dice.values().removeIf(entry -> entry == null);
		dice.values().forEach(Entry::sanitise);
	}
}
