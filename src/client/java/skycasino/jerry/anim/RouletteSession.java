package skycasino.jerry.anim;

import java.util.List;

import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardParser;
import skycasino.jerry.wheel.SpinMotion;
import skycasino.jerry.wheel.SpinPlanner;
import skycasino.jerry.wheel.WheelLayout;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * One Jerry Box opening: which box, which menu, what Hypixel's result was, and where its animation is.
 * Sessions are processed in order; each keeps its own result so queued openings can never swap rewards.
 */
public final class RouletteSession {
	public enum Mode {
		/** Started by the player's right-click: the mod clicks slot 24 to open and to claim. */
		AUTO,
		/** Menu appeared without a fresh right-click, or auto-click is off: the player clicks, the wheel reacts. */
		MANUAL,
		/** Local demo from the settings screen / command. Never touches Hypixel. */
		PREVIEW
	}

	public enum Phase {
		/** Created but not on screen yet (queued, or MANUAL waiting for the player's open click). */
		PENDING,
		/** Spinning at full speed, result unknown (or known and within the configured delay). */
		SPINNING,
		DECELERATING,
		/** Stopped on the target; pointer settling. */
		SETTLING,
		REVEAL,
		/** Could not show a landing (timeout / unrecognised result). Shows an honest message. */
		FAILED,
		CLOSING,
		DONE
	}

	private static int nextId = 1;

	public final int id = nextId++;
	public final Mode mode;
	public final int containerId;
	public final double createdAt;
	public final double variety;

	private @Nullable JerryBoxType box;
	private @Nullable WheelLayout layout;
	public ItemStack boxStack;

	// ---- detection (driven by JerryMenuTracker)
	public int menuOpenedTick;
	public boolean openClicked;
	public int openClickTick = -1;
	public int openRetries;
	public boolean warnedNoButton;
	/** Hypixel showed "It's rolling..." (the open click was accepted). */
	public boolean rollingSeen;
	/** Looks (item type + head texture) of every item the menu showed before the result; used to vet learned icons. */
	public final java.util.Set<String> menuAppearances = new java.util.HashSet<>();
	public boolean claimClicked;
	public int resultTick = -1;
	public boolean menuGone;
	public int menuGoneTick = -1;
	public RewardParser.@Nullable Result result;
	public @Nullable ItemStack resultStack;
	public double resultKnownAt = Double.NaN;
	public @Nullable Boolean claimConfirmed;
	/** PREVIEW only: the reward the local demo lands on. */
	public @Nullable Reward previewReward;

	// ---- animation (driven by RouletteManager)
	public Phase phase = Phase.PENDING;
	public double phaseStart;
	public double displayStart = Double.NaN;
	public @Nullable SpinMotion motion;
	public SpinPlanner.@Nullable Plan plan;
	public boolean skipRequested;
	/** Set once the wheel has stopped on the reward (or skip jumped there) and the reward card is showing. */
	public boolean revealed;
	public double revealStart;
	public @Nullable String failTitle;
	public List<String> failLines = List.of();
	public double lastAngle;
	public double closingFrom = 1.0;

	public RouletteSession(Mode mode, @Nullable JerryBoxType box, int containerId, ItemStack boxStack, double now, double variety) {
		this.mode = mode;
		this.containerId = containerId;
		this.boxStack = boxStack;
		this.createdAt = now;
		this.variety = variety;
		setBox(box);
	}

	public @Nullable JerryBoxType box() {
		return box;
	}

	public @Nullable WheelLayout layout() {
		return layout;
	}

	public void setBox(@Nullable JerryBoxType box) {
		this.box = box;
		this.layout = box == null ? null : WheelLayout.of(box);
	}

	public @Nullable Reward reward() {
		return result != null && result.status() == RewardParser.Status.RECOGNIZED ? result.reward() : null;
	}

	public boolean hasResult() {
		return result != null;
	}

	/** Displayable = may be put on screen now. MANUAL sessions wait for the player's own open click. */
	public boolean isReadyToDisplay() {
		if (box == null) {
			return false;
		}
		return mode != Mode.MANUAL || openClicked || hasResult();
	}

	public boolean isFinished() {
		return phase == Phase.DONE;
	}
}
