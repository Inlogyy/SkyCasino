package skycasino.jerry.stats;

import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import org.jspecify.annotations.Nullable;

/**
 * One Jerry Box opening that Hypixel resolved: when, which box, which reward. Only rewards the mod actually
 * recognised are recorded, and only from real openings (never previews).
 *
 * @param time      epoch milliseconds
 * @param rewardKey {@link Reward#key()} within that box
 */
public record OpeningRecord(long time, JerryBoxType box, String rewardKey) {
	public @Nullable Reward reward() {
		return box.rewardByKey(rewardKey);
	}
}
