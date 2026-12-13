package skycasino.dice.render;

import java.util.Random;

import skycasino.dice.config.AnimationStyle;
import skycasino.dice.detect.DiceType;

/**
 * Motion for the three reels.
 * <p>
 * Reels spin freely for as long as the machine needs to wait. Once the real
 * result is known, {@link #beginStop} picks, for each reel, a landing slot whose
 * symbol equals that result and eases the reel onto it. The landing slot is
 * always derived from the passed-in result - the random strips below only decide
 * which symbols blur past on the way there.
 */
public final class ReelAnimator {
	public static final int REEL_COUNT = 3;

	/** Each face appears this many times on a reel strip. */
	private static final int REPEATS_PER_SYMBOL = 3;
	private static final int STRIP_LENGTH = DiceType.MAX_FACE * REPEATS_PER_SYMBOL;

	/** Symbols per second while free-spinning. Slightly different per reel. */
	private static final double[] SPIN_SPEED = { 14.0, 15.5, 12.5 };

	/** Where each reel ends, as a fraction of the whole stop sequence. */
	private static final double[] END_FRACTION = { 0.38, 0.68, 1.0 };

	private static final double BASE_SPIN_DOWN_MS = 800.0;

	/** How much longer the deciding reel takes when it teases the jackpot. */
	private static final double TEASE_SLOWDOWN = 2.1;
	private static final double TEASE_EXTENSION = 1.35;

	private final int[][] strips = new int[REEL_COUNT][];
	private final double[] baseOffset = new double[REEL_COUNT];
	private final double[] startPos = new double[REEL_COUNT];
	private final double[] targetPos = new double[REEL_COUNT];
	private final long[] stopStart = new long[REEL_COUNT];
	private final long[] stopEnd = new long[REEL_COUNT];

	private final long spinStartMs;
	private boolean stopping;
	private boolean teasing;

	public ReelAnimator(long spinStartMs) {
		this.spinStartMs = spinStartMs;

		// Visual-only randomness: strip order and starting offset.
		Random random = new Random();

		for (int reel = 0; reel < REEL_COUNT; reel++) {
			strips[reel] = buildStrip(random);
			baseOffset[reel] = random.nextDouble() * STRIP_LENGTH;
		}
	}

	private static int[] buildStrip(Random random) {
		int[] strip = new int[STRIP_LENGTH];
		int index = 0;

		for (int symbol = DiceType.MIN_FACE; symbol <= DiceType.MAX_FACE; symbol++) {
			for (int repeat = 0; repeat < REPEATS_PER_SYMBOL; repeat++) {
				strip[index++] = symbol;
			}
		}

		for (int i = strip.length - 1; i > 0; i--) {
			int j = random.nextInt(i + 1);
			int tmp = strip[i];
			strip[i] = strip[j];
			strip[j] = tmp;
		}

		return strip;
	}

	/**
	 * Locks in the landing positions for the real result.
	 *
	 * @param resultValue the face Hypixel rolled, 1-7
	 * @param jackpot     whether to draw out the final reel for suspense
	 */
	public void beginStop(int resultValue, int baseDurationMs, AnimationStyle style,
			boolean jackpot, long now) {
		double total = baseDurationMs * style.durationMultiplier();

		for (int reel = 0; reel < REEL_COUNT; reel++) {
			double endMs = total * END_FRACTION[reel];
			double spinDownMs = BASE_SPIN_DOWN_MS * style.durationMultiplier();

			if (reel == REEL_COUNT - 1) {
				// The last reel is where the tension lives.
				spinDownMs *= style.lastReelSuspense();

				if (jackpot) {
					spinDownMs *= 1.8;
					endMs *= 1.5;
				}
			}

			boolean lastReel = reel == REEL_COUNT - 1;

			// Only worth teasing toward the jackpot on the deciding reel, and
			// only when the player did not actually get it.
			boolean tease = lastReel && resultValue != DiceType.COIN_FACE;

			stopEnd[reel] = now + (long) endMs;
			stopStart[reel] = stopEnd[reel] - (long) Math.min(spinDownMs, endMs);
			startPos[reel] = freePosition(reel, stopStart[reel]);
			targetPos[reel] = chooseLanding(reel, startPos[reel], resultValue, lastReel ? 3 : 2,
					tease);

			// Stretch the final approach when a tease landed, so the coin face
			// actually crawls through the window instead of flicking past.
			if (lastReel && teasing) {
				double teasedSpinDown = Math.min(spinDownMs * TEASE_SLOWDOWN, endMs);
				stopEnd[reel] = now + (long) (endMs * TEASE_EXTENSION);
				stopStart[reel] = stopEnd[reel] - (long) teasedSpinDown;
				startPos[reel] = freePosition(reel, stopStart[reel]);
				targetPos[reel] = chooseLanding(reel, startPos[reel], resultValue, 3, true);
			}
		}

		stopping = true;
	}

	/** True when the deciding reel drifted past the jackpot symbol. */
	public boolean isTeasing() {
		return teasing;
	}

	/**
	 * Finds the next slot at least {@code minExtraLoops} ahead whose symbol is
	 * the real result. Never returns a slot holding any other symbol.
	 * <p>
	 * When {@code tease} is set it first looks for a landing slot with the coin
	 * face just before it, so the jackpot symbol drifts through the window on
	 * the way past. That is presentation only: if no such slot exists on this
	 * strip it falls straight through to a normal landing, and either way the
	 * slot returned always holds the real result.
	 */
	private double chooseLanding(int reel, double from, int resultValue, int minExtraLoops,
			boolean tease) {
		int[] strip = strips[reel];
		long start = (long) Math.ceil(from) + (long) minExtraLoops * STRIP_LENGTH;

		if (tease) {
			for (int attempt = 0; attempt < STRIP_LENGTH; attempt++) {
				long candidate = start + attempt;

				if (symbolAtSlot(strip, candidate) != resultValue) {
					continue;
				}

				// One or two slots of run-up, so the bag is still visible as
				// the reel settles rather than having already scrolled away.
				if (symbolAtSlot(strip, candidate - 1) == DiceType.COIN_FACE
						|| symbolAtSlot(strip, candidate - 2) == DiceType.COIN_FACE) {
					teasing = true;
					return candidate;
				}
			}
		}

		for (int attempt = 0; attempt < STRIP_LENGTH; attempt++) {
			long candidate = start + attempt;

			if (symbolAtSlot(strip, candidate) == resultValue) {
				return candidate;
			}
		}

		// Unreachable: every symbol appears on every strip.
		throw new IllegalStateException("No slot for result " + resultValue);
	}

	private double freePosition(int reel, long atMs) {
		double seconds = (atMs - spinStartMs) / 1000.0;
		return baseOffset[reel] + seconds * SPIN_SPEED[reel];
	}

	/** Current scroll position of a reel, in symbol slots. */
	public double position(int reel, long now) {
		if (!stopping) {
			return freePosition(reel, now);
		}

		// Checked before the start test so an instant stop (the skip key, which
		// sets start == end == now) resolves to the landing slot rather than
		// falling back to the free-spin position.
		if (now >= stopEnd[reel]) {
			return targetPos[reel];
		}

		if (now <= stopStart[reel]) {
			return freePosition(reel, now);
		}

		double span = stopEnd[reel] - stopStart[reel];
		double t = (now - stopStart[reel]) / span;
		return startPos[reel] + (targetPos[reel] - startPos[reel]) * easeOutBack(t);
	}

	/**
	 * Decelerating ease that drifts a little past the landing slot and settles
	 * back, so the reel visibly rocks into place instead of snapping.
	 */
	private static double easeOutBack(double t) {
		double c1 = 1.1;
		double c3 = c1 + 1.0;
		double p = t - 1.0;
		return 1.0 + c3 * p * p * p + c1 * p * p;
	}

	/** Symbol shown {@code slotOffset} cells from the centre of the window. */
	public int symbolAt(int reel, int slotOffset, long now) {
		long slot = (long) Math.floor(position(reel, now)) + slotOffset;
		return symbolAtSlot(strips[reel], slot);
	}

	/** How far the reel is scrolled between cells, 0.0 - 1.0. */
	public double cellFraction(int reel, long now) {
		double pos = position(reel, now);
		return pos - Math.floor(pos);
	}

	private static int symbolAtSlot(int[] strip, long slot) {
		int index = (int) Math.floorMod(slot, (long) strip.length);
		return strip[index];
	}

	public boolean isStopping() {
		return stopping;
	}

	public boolean isReelStopped(int reel, long now) {
		return stopping && now >= stopEnd[reel];
	}

	public int stoppedCount(long now) {
		int count = 0;

		for (int reel = 0; reel < REEL_COUNT; reel++) {
			if (isReelStopped(reel, now)) {
				count++;
			}
		}

		return count;
	}

	public boolean allStopped(long now) {
		return stoppedCount(now) == REEL_COUNT;
	}

	public long lastStopMs() {
		return stopEnd[REEL_COUNT - 1];
	}

	/** Jumps every reel straight onto the result, for the skip key. */
	public void snapTo(int resultValue, long now) {
		for (int reel = 0; reel < REEL_COUNT; reel++) {
			double from = freePosition(reel, now);
			targetPos[reel] = chooseLanding(reel, from, resultValue, 0, false);
			startPos[reel] = targetPos[reel];
			stopStart[reel] = now;
			stopEnd[reel] = now;
		}

		stopping = true;
	}
}
