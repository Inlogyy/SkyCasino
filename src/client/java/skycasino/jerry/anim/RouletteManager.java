package skycasino.jerry.anim;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import skycasino.core.SkyCasino;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.render.RevealRenderer;
import skycasino.jerry.sound.RouletteSounds;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardParser;
import skycasino.jerry.reward.RewardTier;
import skycasino.jerry.wheel.SpinMath;
import skycasino.jerry.wheel.SpinMotion;
import skycasino.jerry.wheel.SpinPlanner;
import skycasino.jerry.wheel.WheelLayout;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Owns the queue of sessions and runs the animation state machine for the one on screen:
 * <pre>
 * PENDING → SPINNING (result unknown / configured delay) → DECELERATING (planned landing) → SETTLING → REVEAL → CLOSING → DONE
 *                    ↘ FAILED (timeout or unrecognised result) → CLOSING
 * </pre>
 * The wheel never picks a reward: DECELERATING only starts once Hypixel's result has been read.
 */
public final class RouletteManager {
	public static final double SPIN_UP_SECONDS = 0.6;
	public static final double CRUISE_SPEED = 540.0;
	public static final double FADE_IN_SECONDS = 0.25;
	public static final double SETTLE_SECONDS = 0.45;
	public static final double CLOSE_SECONDS = 0.35;
	public static final double FAILED_HOLD_SECONDS = 3.5;
	public static final double RESULT_TIMEOUT_SECONDS = 30.0;
	public static final double PREVIEW_RESULT_AFTER = 1.3;

	private static final List<RouletteSession> sessions = new ArrayList<>();
	private static final Random visualRandom = new Random();
	private static @Nullable RouletteSession current;
	private static double lastFrame = Double.NaN;

	/** Pointer flapper deflection (degrees) and its angular velocity — purely visual. */
	private static double flapper;
	private static double flapperVelocity;
	private static final double FLAPPER_REACH = 5.0;
	private static final double FLAPPER_MAX = 24.0;

	private static int jackpotSparklesPlayed;

	private RouletteManager() {
	}

	public static double now() {
		return System.nanoTime() / 1_000_000_000.0;
	}

	// ------------------------------------------------------------------ queue

	public static RouletteSession create(RouletteSession.Mode mode, @Nullable JerryBoxType box, int containerId, ItemStack boxStack) {
		RouletteSession session = new RouletteSession(mode, box, containerId, boxStack, now(), visualRandom.nextDouble());
		sessions.add(session);
		SkyCasino.LOGGER.info("[JerryRoulette] session #{} created: mode={} box={} container={}", session.id, mode, box, containerId);
		return session;
	}

	public static void startPreview(JerryBoxType box, Reward reward) {
		RouletteSession session = create(RouletteSession.Mode.PREVIEW, box, -1, ItemStack.EMPTY);
		session.openClicked = true;
		session.previewReward = reward;
	}

	public static List<RouletteSession> sessions() {
		return sessions;
	}

	public static @Nullable RouletteSession current() {
		return current;
	}

	/** True while anything is on screen or queued to be — the spoiler guard stays on for this whole time. */
	public static boolean isGuardActive() {
		for (RouletteSession session : sessions) {
			if (session.phase != RouletteSession.Phase.DONE && (session.mode != RouletteSession.Mode.MANUAL || session.isReadyToDisplay())) {
				return true;
			}
		}
		return false;
	}

	/** New Jerry Box right-clicks are blocked client-side while a wheel is active (no packet is sent). */
	public static boolean blocksNewBoxes() {
		return isGuardActive();
	}

	public static void clearAll() {
		sessions.clear();
		current = null;
	}

	// ------------------------------------------------------------------ input

	public static void requestSkip() {
		RouletteSession s = current;
		if (s == null) {
			return;
		}
		double now = now();
		switch (s.phase) {
			case SPINNING -> {
				if (s.hasResult()) {
					goToRevealOrFail(s, now);
				} else {
					s.skipRequested = true; // never invent a result: reveal as soon as Hypixel's result is read
				}
			}
			case DECELERATING, SETTLING -> goToRevealOrFail(s, now);
			case REVEAL, FAILED -> setPhase(s, RouletteSession.Phase.CLOSING, now);
			default -> {
			}
		}
	}

	// ------------------------------------------------------------------ per-frame update

	/** Advances the state machine. Called once per rendered frame. */
	public static void frame() {
		double now = now();
		double dt = Double.isNaN(lastFrame) ? 0 : Math.min(0.1, now - lastFrame);
		lastFrame = now;

		sessions.removeIf(RouletteSession::isFinished);
		if (current != null && current.isFinished()) {
			current = null;
		}
		if (current == null) {
			for (RouletteSession session : sessions) {
				if (session.isReadyToDisplay()) {
					begin(session, now);
					break;
				}
			}
		}
		RouletteSession s = current;
		if (s == null) {
			return;
		}

		update(s, now);
		updatePointer(s, now, dt);
	}

	private static void begin(RouletteSession s, double now) {
		current = s;
		s.displayStart = now;
		double startAngle = visualRandom.nextDouble() * 360.0;
		s.motion = new SpinMotion(new SpinMotion.Ramp(now, SPIN_UP_SECONDS, startAngle, 0, CRUISE_SPEED));
		s.motion.append(new SpinMotion.Cruise(now + SPIN_UP_SECONDS, s.motion.pieces().getFirst().endAngle(), CRUISE_SPEED));
		s.lastAngle = startAngle;
		setPhase(s, RouletteSession.Phase.SPINNING, now);
		flapper = 0;
		flapperVelocity = 0;
		RevealRenderer.clearEffects();
		RouletteSounds.play(RouletteSounds.START, 0.9f, 0.8f);
	}

	private static void update(RouletteSession s, double now) {
		RouletteConfig config = RouletteConfig.get();

		if (s.mode == RouletteSession.Mode.PREVIEW && !s.hasResult() && now - s.displayStart >= PREVIEW_RESULT_AFTER) {
			s.result = new RewardParser.Result(RewardParser.Status.RECOGNIZED, s.box(), s.previewReward, List.of(), "preview");
			s.resultKnownAt = now;
		}

		switch (s.phase) {
			case SPINNING -> {
				if (s.hasResult()) {
					if (s.reward() == null) {
						fail(s, now, "Unknown reward", s.result.lore());
						return;
					}
					boolean spunUp = now >= s.displayStart + SPIN_UP_SECONDS;
					if (s.skipRequested) {
						goToRevealOrFail(s, now);
					} else if (spunUp && now >= s.resultKnownAt + config.resultDelaySeconds) {
						startSlowdown(s, now);
					}
				} else if (now - s.displayStart > RESULT_TIMEOUT_SECONDS) {
					fail(s, now, "No result", List.of("Hypixel's result never appeared.", "Check your inventory or stash."));
				}
			}
			case DECELERATING -> {
				if (now >= s.plan.endTime()) {
					setPhase(s, RouletteSession.Phase.SETTLING, now);
					RouletteSounds.play(RouletteSounds.STOP, 1.0f, 1.0f);
				}
			}
			case SETTLING -> {
				if (now - s.phaseStart >= SETTLE_SECONDS) {
					reveal(s, now);
				}
			}
			case REVEAL -> {
				RewardTier tier = s.reward().tier();
				if (tier == RewardTier.JACKPOT && jackpotSparklesPlayed < 4 && now - s.phaseStart > 0.45 + jackpotSparklesPlayed * 0.55) {
					jackpotSparklesPlayed++;
					RouletteSounds.play(RouletteSounds.SPARKLE, 0.9f + 0.15f * jackpotSparklesPlayed, 0.9f);
				}
				if (now - s.phaseStart >= revealSeconds(tier)) {
					setPhase(s, RouletteSession.Phase.CLOSING, now);
				}
			}
			case FAILED -> {
				if (now - s.phaseStart >= FAILED_HOLD_SECONDS) {
					setPhase(s, RouletteSession.Phase.CLOSING, now);
				}
			}
			case CLOSING -> {
				if (now - s.phaseStart >= CLOSE_SECONDS) {
					setPhase(s, RouletteSession.Phase.DONE, now);
				}
			}
			default -> {
			}
		}
	}

	public static double revealSeconds(RewardTier tier) {
		return switch (tier) {
			case NORMAL -> 2.5;
			case RARE -> 3.5;
			case JACKPOT -> 4.5;
		};
	}

	private static void startSlowdown(RouletteSession s, double now) {
		WheelLayout layout = s.layout();
		WheelLayout.Segment target = layout.segmentFor(s.reward());
		double angle = s.motion.angleAt(now);
		double velocity = Math.max(60.0, s.motion.velocityAt(now));
		SpinPlanner.Plan plan = SpinPlanner.plan(now, angle, velocity, layout, target, RouletteConfig.get().slowdownSeconds, s.variety);
		s.plan = plan;
		s.motion.replaceFrom(plan.pieces());
		setPhase(s, RouletteSession.Phase.DECELERATING, now);
		RouletteSounds.play(RouletteSounds.SLOWDOWN, 1.2f, 0.35f);
		SkyCasino.LOGGER.info("[JerryRoulette] session #{} landing on {} ({} extra turns, {}s)", s.id, s.reward().displayName(),
				plan.fullTurns(), String.format("%.2f", plan.endTime() - now));
	}

	private static void goToRevealOrFail(RouletteSession s, double now) {
		if (s.reward() == null) {
			fail(s, now, "Unknown reward", s.result.lore());
			return;
		}
		// Snap to the exact landing angle (planned, or the nearest one ahead) and reveal.
		double angle = s.motion.angleAt(now);
		double finalAngle = s.plan != null ? s.plan.finalAngle()
				: angle + SpinMath.wrap(-s.layout().segmentFor(s.reward()).center() - angle);
		s.motion = new SpinMotion(new SpinMotion.Ramp(now, 1e-3, finalAngle, 0, 0));
		s.lastAngle = finalAngle;
		reveal(s, now);
	}

	private static void reveal(RouletteSession s, double now) {
		setPhase(s, RouletteSession.Phase.REVEAL, now);
		s.revealed = true;
		s.revealStart = now;
		jackpotSparklesPlayed = 0;
		switch (s.reward().tier()) {
			case NORMAL -> RouletteSounds.play(RouletteSounds.REVEAL, 1.0f, 0.9f);
			case RARE -> RouletteSounds.play(RouletteSounds.REVEAL_RARE, 1.0f, 0.9f);
			case JACKPOT -> {
				RouletteSounds.play(RouletteSounds.REVEAL_JACKPOT, 1.0f, 0.8f);
				RouletteSounds.play(RouletteSounds.REVEAL_RARE, 1.0f, 0.9f);
			}
		}
	}

	private static void fail(RouletteSession s, double now, String title, List<String> lines) {
		s.failTitle = title;
		s.failLines = lines;
		setPhase(s, RouletteSession.Phase.FAILED, now);
		SkyCasino.LOGGER.warn("[JerryRoulette] session #{}: {} {}", s.id, title,
				s.result == null ? "" : "(" + s.result.reason() + ")");
	}

	private static void setPhase(RouletteSession s, RouletteSession.Phase phase, double now) {
		if (phase == RouletteSession.Phase.CLOSING) {
			s.closingFrom = overlayAlpha(s, now);
		}
		s.phase = phase;
		s.phaseStart = now;
	}

	// ------------------------------------------------------------------ pointer / ticks

	private static void updatePointer(RouletteSession s, double now, double dt) {
		double angle = wheelAngle(s, now);
		double moved = angle - s.lastAngle;
		WheelLayout layout = s.layout();
		if (layout != null && moved > 0) {
			double before = SpinMath.localUnderPointer(s.lastAngle);
			boolean crossed = moved >= 360.0;
			for (WheelLayout.Segment segment : layout.segments()) {
				double distance = SpinMath.wrap(before - segment.start());
				if (distance > 0 && distance <= moved) {
					crossed = true;
					break;
				}
			}
			if (crossed && s.phase.ordinal() <= RouletteSession.Phase.DECELERATING.ordinal()) {
				RouletteSounds.tick(s.motion.velocityAt(now));
			}
		}
		s.lastAngle = angle;

		// Flapper: pushed by the peg approaching from the left, springs back when it slips past.
		double push = 0;
		if (layout != null) {
			for (WheelLayout.Segment segment : layout.segments()) {
				double psi = SpinMath.wrap(SpinMath.screenAngle(segment.start(), angle) + 180.0) - 180.0;
				if (psi >= -FLAPPER_REACH && psi <= 0) {
					push = Math.max(push, (psi + FLAPPER_REACH) / FLAPPER_REACH);
				}
			}
		}
		double contact = push * FLAPPER_MAX;
		if (dt > 0) {
			double acceleration = -900.0 * flapper - 22.0 * flapperVelocity;
			flapperVelocity += acceleration * dt;
			flapper += flapperVelocity * dt;
		}
		if (flapper < contact) {
			flapper = contact;
			flapperVelocity = 0;
		}
	}

	// ------------------------------------------------------------------ queries for rendering

	public static double wheelAngle(RouletteSession s, double now) {
		if (s.motion == null) {
			return 0;
		}
		return s.motion.angleAt(now);
	}

	public static double flapperAngle() {
		return flapper;
	}

	/** Overall overlay opacity: fades in when a session starts and out while closing. */
	public static double overlayAlpha(RouletteSession s, double now) {
		if (s.phase == RouletteSession.Phase.CLOSING) {
			return s.closingFrom * Math.max(0, 1 - (now - s.phaseStart) / CLOSE_SECONDS);
		}
		if (s.phase == RouletteSession.Phase.DONE) {
			return 0;
		}
		return Math.min(1, (now - s.displayStart) / FADE_IN_SECONDS);
	}
}
