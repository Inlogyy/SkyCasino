package skycasino.dice.roll;

import org.jetbrains.annotations.Nullable;

import skycasino.dice.chat.DiceRollResult;
import skycasino.dice.detect.DiceType;
import net.minecraft.network.chat.Component;

/**
 * One roll being tracked, from the moment it is detected until its animation
 * finishes. Queued rolls each keep their own result and their own suppressed
 * chat line, so messages are restored in the order they arrived.
 */
public final class PendingRoll {
	private final DiceType type;
	private final long startedAtMs;

	@Nullable
	private DiceRollResult result;

	@Nullable
	private Component suppressedMessage;

	public PendingRoll(DiceType type, long startedAtMs) {
		this.type = type;
		this.startedAtMs = startedAtMs;
	}

	public DiceType type() {
		return type;
	}

	public long startedAtMs() {
		return startedAtMs;
	}

	@Nullable
	public DiceRollResult result() {
		return result;
	}

	public boolean hasResult() {
		return result != null;
	}

	/**
	 * Records the result Hypixel announced. Only ever called with a value
	 * parsed from a real chat message, and only once per roll.
	 */
	public void setResult(DiceRollResult result, @Nullable Component originalMessage) {
		this.result = result;
		this.suppressedMessage = originalMessage;
	}

	/** The chat line that was hidden, to be put back once the overlay closes. */
	@Nullable
	public Component suppressedMessage() {
		return suppressedMessage;
	}

	public void clearSuppressedMessage() {
		this.suppressedMessage = null;
	}
}
