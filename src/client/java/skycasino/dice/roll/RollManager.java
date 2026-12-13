package skycasino.dice.roll;

import java.util.ArrayDeque;
import java.util.Deque;

import org.jetbrains.annotations.Nullable;

import skycasino.core.SkyCasino;
import skycasino.dice.announce.JackpotAnnouncer;
import skycasino.dice.chat.ChatInterceptor;
import skycasino.dice.chat.DiceRollResult;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.config.DiceConfig;
import skycasino.dice.detect.DiceType;
import skycasino.dice.render.ReelAnimator;
import skycasino.dice.sound.DiceSounds;
import skycasino.dice.stats.StatsManager;
import net.minecraft.network.chat.Component;

/**
 * Drives one dice roll at a time through the animation, and queues any further
 * rolls that arrive while one is playing.
 * <p>
 * The important guarantee lives here: the machine sits in
 * {@link RollState#SPINNING} for as long as it takes, and only ever begins
 * stopping once a real result parsed from Hypixel's chat message is attached to
 * the roll. No result, no number - the overlay simply closes.
 */
public final class RollManager {
	private static final RollManager INSTANCE = new RollManager();

	private static final long FADE_MS = 180;
	/** Long enough for the health number to punch in, float up and fade out. */
	private static final long RESULT_DISPLAY_MS = 2300;

	/** The jackpot sequence is much longer, so it gets room to play out. */
	private static final long JACKPOT_DISPLAY_MS = 6000;

	/** The dye is the rarest result, so it gets the longest display of all. */
	private static final long DYE_DISPLAY_MS = 7200;

	/** Spacing of the sparkle chimes layered over a jackpot. */
	private static final long JACKPOT_CHIME_INTERVAL_MS = 190;
	private static final int JACKPOT_CHIME_COUNT = 9;

	/** Floor on tick spacing so fast reels do not machine-gun the sound. */
	private static final long MIN_TICK_INTERVAL_MS = 55;

	private RollState state = RollState.IDLE;

	@Nullable
	private PendingRoll active;

	private final Deque<PendingRoll> queue = new ArrayDeque<>();

	@Nullable
	private ReelAnimator reels;

	private long spinStartedMs;
	private long resultDetectedMs;
	private long resultDisplayStartMs;
	private long finishedAtMs;

	private long lastTickSoundMs;
	private long lastTickSlot = Long.MIN_VALUE;
	private int reelStopSoundsPlayed;
	private int jackpotChimesPlayed;

	/**
	 * Set when the player skips a roll whose result has not arrived yet. That
	 * result is still in flight and should go straight to chat instead of
	 * starting a fresh animation.
	 * <p>
	 * This is a deadline rather than a counter. A counter cannot tell an
	 * abandoned roll's result apart from a later, genuine roll's, so a single
	 * roll that never produced a result would silently swallow the next real
	 * one. Hypixel answers within about a second, so a short window is plenty.
	 */
	private long letNextResultThroughUntilMs;

	private static final long SKIPPED_RESULT_GRACE_MS = 5000;

	private RollManager() {
	}

	public static RollManager get() {
		return INSTANCE;
	}

	// ---------------------------------------------------------------- input

	/** Called when the player is seen right-clicking a dice. */
	public void onRollDetected(DiceType type) {
		PendingRoll roll = new PendingRoll(type, System.currentTimeMillis());

		if (state == RollState.IDLE) {
			begin(roll);
		} else {
			// Never overwrite a roll that is mid-animation.
			queue.addLast(roll);
			SkyCasino.LOGGER.debug("Queued a second {} roll", type.displayName());
		}
	}

	/**
	 * Called when a dice result message is parsed out of chat.
	 *
	 * @return true if this mod has taken ownership of the message, meaning the
	 *         caller should hide it from chat until the animation finishes
	 */
	public boolean onResultDetected(DiceRollResult result, Component originalMessage,
			boolean realRoll) {
		if (!ConfigManager.get().enabled) {
			return false;
		}

		if (active != null && !active.hasResult() && active.type() == result.type()) {
			active.setResult(result, originalMessage);
			SkyCasino.LOGGER.info("Result {} attached to the active roll.", result.value());
			recordReal(result, realRoll);
			return true;
		}

		for (PendingRoll queued : queue) {
			if (!queued.hasResult() && queued.type() == result.type()) {
				queued.setResult(result, originalMessage);
				recordReal(result, realRoll);
				return true;
			}
		}

		if (System.currentTimeMillis() < letNextResultThroughUntilMs) {
			// The player skipped a roll moments ago and this is its result
			// catching up, so let it show in chat untouched.
			letNextResultThroughUntilMs = 0;
			return false;
		}

		// The right-click was missed but Hypixel clearly rolled a dice, so still
		// show the animation. This keeps the feature working even if item or
		// interaction detection fails for any reason.
		if (!result.type().isImplemented() || !result.type().isEnabledIn(ConfigManager.get())) {
			return false;
		}

		PendingRoll roll = new PendingRoll(result.type(), System.currentTimeMillis());
		roll.setResult(result, originalMessage);
		recordReal(result, realRoll);

		if (state == RollState.IDLE) {
			begin(roll);
		} else {
			queue.addLast(roll);
		}

		return true;
	}

	/**
	 * Counts the roll and fires the party announce, but only for results that
	 * came from a genuine Hypixel message. Test rolls from {@code /diceroll}
	 * must never touch the stats or post to chat.
	 */
	private void recordReal(DiceRollResult result, boolean realRoll) {
		if (!realRoll) {
			return;
		}

		StatsManager.record(result.type(), result.value());
		JackpotAnnouncer.onResult(result);
	}

	/**
	 * Skip key. Shows the real result immediately if it is known; otherwise
	 * closes with nothing shown. It can never invent or change a result.
	 */
	public void skip() {
		if (!state.isActive() || active == null) {
			return;
		}

		long now = System.currentTimeMillis();
		DiceRollResult result = active.result();

		if (result == null) {
			// Nothing to show yet, and we will not make something up.
			abandon(true);
			return;
		}

		if (reels != null) {
			reels.snapTo(result.value(), now);
		}

		enterResultDisplay(now);
	}

	// ----------------------------------------------------------------- tick

	public void tick() {
		if (!ConfigManager.get().enabled && state.isActive()) {
			abandon(false);
			return;
		}

		if (state == RollState.IDLE) {
			return;
		}

		long now = System.currentTimeMillis();
		DiceConfig config = ConfigManager.get();

		switch (state) {
			case SPINNING -> {
				playSpinTicks(now);

				if (active != null && active.hasResult()) {
					resultDetectedMs = now;
					state = RollState.POST_RESULT_DELAY;
				} else if (now - spinStartedMs > config.resultTimeoutMs) {
					SkyCasino.LOGGER.warn(
							"No dice result seen within {}ms - closing without a result. "
									+ "If this keeps happening the chat message format may have changed.",
							config.resultTimeoutMs);
					abandon(false);
				}
			}
			case POST_RESULT_DELAY -> {
				playSpinTicks(now);

				if (now - resultDetectedMs >= config.postResultDelayMs) {
					beginStopSequence(now, config);
				}
			}
			case STOPPING_REEL_1, STOPPING_REEL_2, STOPPING_REEL_3 -> {
				playSpinTicks(now);
				updateStoppingState(now);
			}
			case RESULT_DISPLAY -> {
				playJackpotChimes(now);

				if (now - resultDisplayStartMs >= displayDurationMs()) {
					state = RollState.FINISHED;
					finishedAtMs = now;
				}
			}
			case FINISHED -> {
				if (now - finishedAtMs >= FADE_MS) {
					finish();
				}
			}
			default -> {
			}
		}
	}

	private void beginStopSequence(long now, DiceConfig config) {
		DiceRollResult result = active != null ? active.result() : null;

		if (result == null || reels == null) {
			abandon(false);
			return;
		}

		reels.beginStop(result.value(), config.animationDurationMs, config.animationStyle,
				result.isJackpot(), now);
		state = RollState.STOPPING_REEL_1;
	}

	private void updateStoppingState(long now) {
		if (reels == null) {
			abandon(false);
			return;
		}

		int stopped = reels.stoppedCount(now);

		while (reelStopSoundsPlayed < stopped) {
			DiceSounds.playReelStop(reelStopSoundsPlayed);
			reelStopSoundsPlayed++;
		}

		state = switch (stopped) {
			case 0 -> RollState.STOPPING_REEL_1;
			case 1 -> RollState.STOPPING_REEL_2;
			case 2 -> RollState.STOPPING_REEL_3;
			default -> state;
		};

		if (stopped >= ReelAnimator.REEL_COUNT) {
			enterResultDisplay(now);
		}
	}

	private void enterResultDisplay(long now) {
		// Make sure every stop sound has played, even when skipping.
		while (reelStopSoundsPlayed < ReelAnimator.REEL_COUNT) {
			DiceSounds.playReelStop(reelStopSoundsPlayed);
			reelStopSoundsPlayed++;
		}

		state = RollState.RESULT_DISPLAY;
		resultDisplayStartMs = now;

		DiceRollResult result = active != null ? active.result() : null;
		jackpotChimesPlayed = 0;

		if (result == null) {
			DiceSounds.playResult();
		} else if (result.isDye()) {
			DiceSounds.playDye();
		} else if (result.isJackpot()) {
			DiceSounds.playJackpot();
		} else if (result.isHealthLoss()) {
			DiceSounds.playHealthLoss();
		} else {
			DiceSounds.playHealthGain();
		}
	}

	/** A rising run of chimes layered over a jackpot or dye presentation. */
	private void playJackpotChimes(long now) {
		DiceRollResult result = active != null ? active.result() : null;

		if (result == null || !(result.isJackpot() || result.isDye())) {
			return;
		}

		long elapsed = now - resultDisplayStartMs;

		while (jackpotChimesPlayed < JACKPOT_CHIME_COUNT
				&& elapsed >= jackpotChimesPlayed * JACKPOT_CHIME_INTERVAL_MS) {
			// Each chime a semitone-ish above the last.
			float pitch = 0.9f + jackpotChimesPlayed * 0.12f;
			DiceSounds.playJackpotSparkle(pitch);
			jackpotChimesPlayed++;
		}
	}

	/** Ticks follow the last still-spinning reel, so they slow down with it. */
	private void playSpinTicks(long now) {
		if (reels == null) {
			return;
		}

		int source = ReelAnimator.REEL_COUNT - 1;

		for (int reel = 0; reel < ReelAnimator.REEL_COUNT; reel++) {
			if (!reels.isReelStopped(reel, now)) {
				source = reel;
				break;
			}
		}

		if (reels.isReelStopped(source, now)) {
			return;
		}

		long slot = (long) Math.floor(reels.position(source, now));

		if (slot != lastTickSlot && now - lastTickSoundMs >= MIN_TICK_INTERVAL_MS) {
			lastTickSlot = slot;
			lastTickSoundMs = now;
			DiceSounds.playReelTick(1.6f);
		}
	}

	// ------------------------------------------------------------ lifecycle

	private void begin(PendingRoll roll) {
		active = roll;
		state = RollState.SPINNING;
		spinStartedMs = System.currentTimeMillis();
		reels = new ReelAnimator(spinStartedMs);
		reelStopSoundsPlayed = 0;
		lastTickSlot = Long.MIN_VALUE;
		lastTickSoundMs = 0;
		DiceSounds.playSpinStart();
		SkyCasino.LOGGER.info("Roll started ({}), waiting for Hypixel's result.",
				roll.type().displayName());
	}

	/**
	 * Closes the overlay without showing any result.
	 *
	 * @param resultStillComing true only when the roll's result has not arrived
	 *                          but is expected imminently, i.e. the player
	 *                          skipped. On a timeout the result is clearly not
	 *                          coming, so nothing is held back and the next
	 *                          genuine roll is unaffected.
	 */
	private void abandon(boolean resultStillComing) {
		if (resultStillComing && active != null && !active.hasResult()) {
			letNextResultThroughUntilMs = System.currentTimeMillis() + SKIPPED_RESULT_GRACE_MS;
		}

		restoreMessage(active);
		active = null;
		reels = null;
		state = RollState.IDLE;
		startNextQueued();
	}

	private void finish() {
		restoreMessage(active);
		active = null;
		reels = null;
		state = RollState.IDLE;
		startNextQueued();
	}

	private void restoreMessage(@Nullable PendingRoll roll) {
		if (roll == null) {
			return;
		}

		Component message = roll.suppressedMessage();

		if (message != null) {
			ChatInterceptor.restoreMessage(message);
			roll.clearSuppressedMessage();
		}
	}

	private void startNextQueued() {
		PendingRoll next = queue.pollFirst();

		if (next != null) {
			begin(next);
		}
	}

	private long displayDurationMs() {
		DiceRollResult result = active != null ? active.result() : null;

		if (result == null) {
			return RESULT_DISPLAY_MS;
		}

		if (result.isDye()) {
			return DYE_DISPLAY_MS;
		}

		return result.isJackpot() ? JACKPOT_DISPLAY_MS : RESULT_DISPLAY_MS;
	}

	/** Drops all state, e.g. on disconnect. */
	public void reset() {
		active = null;
		reels = null;
		queue.clear();
		state = RollState.IDLE;
		letNextResultThroughUntilMs = 0;
	}

	// ------------------------------------------------------------ accessors

	public RollState state() {
		return state;
	}

	@Nullable
	public ReelAnimator reels() {
		return reels;
	}

	@Nullable
	public DiceRollResult result() {
		return active != null ? active.result() : null;
	}

	/** Which dice is being rolled, for the cabinet marquee. */
	@Nullable
	public DiceType activeType() {
		return active != null ? active.type() : null;
	}

	public int queuedCount() {
		return queue.size();
	}

	/** How long the result has been on screen, for the reveal animation. */
	public long resultDisplayElapsedMs(long now) {
		return state.isShowingResult() ? now - resultDisplayStartMs : 0;
	}

	/** Fade in at the start and out at the end, 0.0 - 1.0. */
	public float overlayAlpha(long now) {
		if (state == RollState.IDLE) {
			return 0.0f;
		}

		if (state == RollState.FINISHED) {
			float out = 1.0f - (now - finishedAtMs) / (float) FADE_MS;
			return Math.max(0.0f, Math.min(1.0f, out));
		}

		float in = (now - spinStartedMs) / (float) FADE_MS;
		return Math.max(0.0f, Math.min(1.0f, in));
	}
}
