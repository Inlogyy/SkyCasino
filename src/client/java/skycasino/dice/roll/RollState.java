package skycasino.dice.roll;

/**
 * Phases of a single dice roll presentation.
 * <p>
 * The machine never leaves {@link #SPINNING} on its own: it waits there until
 * Hypixel's real result arrives (or the timeout expires). That guarantees the
 * reels can't stop before the result is actually known.
 */
public enum RollState {
	IDLE,
	SPINNING,
	POST_RESULT_DELAY,
	STOPPING_REEL_1,
	STOPPING_REEL_2,
	STOPPING_REEL_3,
	RESULT_DISPLAY,
	FINISHED;

	/** True while the overlay should be drawn. */
	public boolean isActive() {
		return this != IDLE && this != FINISHED;
	}

	/** True once every reel has settled on the final result. */
	public boolean isShowingResult() {
		return this == RESULT_DISPLAY;
	}
}
