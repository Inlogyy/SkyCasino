package skycasino.dice.config;

/**
 * Controls how the reels spin down once Hypixel's result is known.
 * <p>
 * This only affects timing and easing of the presentation. It can never affect
 * which symbol the reels land on.
 */
public enum AnimationStyle {
	/** Even, arcade-style stagger between the three reels. */
	CLASSIC("Classic", 1.0f, 1.0f),
	/** Everything spins down quickly. Good for players who roll in bulk. */
	FAST("Fast", 0.55f, 0.6f),
	/** Long spin-down with a pronounced near-miss crawl on the final reel. */
	DRAMATIC("Dramatic", 1.6f, 2.2f);

	private final String displayName;
	private final float durationMultiplier;
	private final float lastReelSuspense;

	AnimationStyle(String displayName, float durationMultiplier, float lastReelSuspense) {
		this.displayName = displayName;
		this.durationMultiplier = durationMultiplier;
		this.lastReelSuspense = lastReelSuspense;
	}

	public String displayName() {
		return displayName;
	}

	/** Scales the overall stop sequence length. */
	public float durationMultiplier() {
		return durationMultiplier;
	}

	/** Extra slow-down applied to reel 3 only, to build anticipation. */
	public float lastReelSuspense() {
		return lastReelSuspense;
	}

	public AnimationStyle next() {
		AnimationStyle[] values = values();
		return values[(ordinal() + 1) % values.length];
	}
}
