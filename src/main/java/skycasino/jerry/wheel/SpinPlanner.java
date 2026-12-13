package skycasino.jerry.wheel;

import java.util.List;

/**
 * Plans the slowdown that lands the pointer exactly on the centre of the target slice.
 * <p>
 * The final angle is calculated, never "hoped for":
 * <pre>
 *   θ_final ≡ -c (mod 360)                 c = target slice centre (wheel-local)
 *   D       = θ_final - θ0 = 360·k + δ     δ = (-c - θ0) mod 360, k = extra full turns
 * </pre>
 * Two phases with continuous velocity:
 * <ol>
 *   <li><b>A — slowdown:</b> v(u) = v_h + (v0 - v_h)(1-u)^m from the current speed v0 down to a crawl speed v_h.</li>
 *   <li><b>B — creep:</b> v(s) = v_h (1-s)^q over the last d_h degrees, ending at exactly 0 on the target centre. The creep
 *   starts inside the preceding slice(s), so the wheel visibly almost stops, keeps crawling across a boundary, and
 *   settles. It never stops on, or implies, a different reward.</li>
 * </ol>
 * The landing depends only on the target and the current wheel state. {@code variety} only changes how the creep looks.
 */
public final class SpinPlanner {
	static final double CRAWL_SPEED = 28.0;
	static final double CREEP_EXPONENT = 2.0;
	static final double MAX_CREEP_TIME = 2.6;
	static final double MIN_PHASE_A_TIME = 1.0;
	static final double MIN_SLOWDOWN_DISTANCE = 360.0;
	static final double IDEAL_EXPONENT = 2.0;
	static final double MIN_EXPONENT = 1.2;
	static final double MAX_EXPONENT = 4.0;

	private SpinPlanner() {
	}

	public record Plan(List<SpinMotion.Piece> pieces, double finalAngle, double endTime, int fullTurns, double creepDistance) {
	}

	/**
	 * @param startTime       time the slowdown begins (seconds, same clock as the motion)
	 * @param startAngle      wheel angle θ0 at that time
	 * @param startVelocity   wheel velocity v0 at that time (degrees/second, must be > 0)
	 * @param layout          wheel layout
	 * @param target          slice to land on
	 * @param desiredDuration configured slowdown duration in seconds
	 * @param variety         0..1, visual variation of the creep only
	 */
	public static Plan plan(double startTime, double startAngle, double startVelocity, WheelLayout layout, WheelLayout.Segment target,
			double desiredDuration, double variety) {
		if (!(startVelocity > 0)) {
			throw new IllegalArgumentException("wheel must be moving to plan a slowdown");
		}
		double v = SpinMotion.clamp(variety, 0, 1);

		// --- creep distance: half the target slice plus a stretch of the preceding slice(s)
		WheelLayout.Segment prev = layout.previousUnderPointer(target);
		double into = SpinMotion.clamp(prev.sweep() * (0.3 + 0.5 * v), 0.6, 24.0);
		if (prev.sweep() < 6.0) {
			// Tiny preceding slice (e.g. a 1.5° jackpot): crawl all the way across it, starting in the slice before.
			WheelLayout.Segment prev2 = layout.previousUnderPointer(prev);
			into = prev.sweep() + SpinMotion.clamp(prev2.sweep() * (0.2 + 0.4 * v), 1.0, 15.0);
		} else {
			into = Math.min(into, prev.sweep() * 0.9);
		}
		double creepDistance = target.sweep() / 2.0 + into;

		// --- phase B timing: crawl speed, sped up if the creep would take too long (very large target slices)
		double crawl = CRAWL_SPEED * (0.85 + 0.3 * v);
		double creepTime = creepDistance * (CREEP_EXPONENT + 1) / crawl;
		double maxCreepTime = Math.min(MAX_CREEP_TIME, 0.4 * desiredDuration);
		if (creepTime > maxCreepTime) {
			creepTime = maxCreepTime;
			crawl = creepDistance * (CREEP_EXPONENT + 1) / creepTime;
		}
		if (crawl >= startVelocity * 0.8) {
			crawl = startVelocity * 0.5;
			creepTime = creepDistance * (CREEP_EXPONENT + 1) / crawl;
		}

		// --- phase A: choose extra full turns k so the slowdown takes about the configured time with exponent ≈ 2
		double phaseATime = Math.max(MIN_PHASE_A_TIME, desiredDuration - creepTime);
		double idealDistanceA = phaseATime * (crawl + (startVelocity - crawl) / (IDEAL_EXPONENT + 1));
		double delta = SpinMath.wrap(-target.center() - startAngle);
		int k = (int) Math.round((idealDistanceA + creepDistance - delta) / 360.0);
		while (delta + 360.0 * k - creepDistance < MIN_SLOWDOWN_DISTANCE) {
			k++;
		}
		double distanceA = delta + 360.0 * k - creepDistance;

		double averageExcess = distanceA / phaseATime - crawl;
		double exponent = averageExcess > 0 ? (startVelocity - crawl) / averageExcess - 1 : Double.POSITIVE_INFINITY;
		if (exponent < MIN_EXPONENT || exponent > MAX_EXPONENT) {
			exponent = SpinMotion.clamp(exponent, MIN_EXPONENT, MAX_EXPONENT);
			phaseATime = distanceA / (crawl + (startVelocity - crawl) / (exponent + 1));
		}

		double finalAngle = startAngle + delta + 360.0 * k;
		SpinMotion.Ease phaseA = new SpinMotion.Ease(startTime, phaseATime, startAngle, startVelocity, crawl, exponent);
		SpinMotion.Ease phaseB = new SpinMotion.Ease(startTime + phaseATime, creepTime, finalAngle - creepDistance, crawl, 0, CREEP_EXPONENT);
		return new Plan(List.of(phaseA, phaseB), finalAngle, startTime + phaseATime + creepTime, k, creepDistance);
	}
}
