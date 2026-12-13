package skycasino.jerry.reward;

/**
 * How dramatic the reveal is. Derived only from the reward's weight within its box, never from a made-up rarity name.
 */
public enum RewardTier {
	/** Weight 11+ (the common rewards). */
	NORMAL,
	/** Weight 2-10: e.g. 1M / 300k coins, Jerry-chine Gun, Jerry Stone, Golden 100k XP. */
	RARE,
	/** Weight 1: 10M coins, Jerry Rune III, Jerry 3D Glasses. */
	JACKPOT;

	public static RewardTier forWeight(int weight) {
		if (weight <= 1) {
			return JACKPOT;
		}
		if (weight <= 10) {
			return RARE;
		}
		return NORMAL;
	}
}
