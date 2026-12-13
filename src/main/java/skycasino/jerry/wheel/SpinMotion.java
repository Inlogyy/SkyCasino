package skycasino.jerry.wheel;

import java.util.ArrayList;
import java.util.List;

/**
 * Piecewise wheel motion over time (seconds). Every piece starts where the previous one ended, with the same velocity,
 * so the wheel never jumps. Angles only ever increase.
 */
public final class SpinMotion {
	/** A motion piece on [startTime, startTime + duration). Infinite duration is allowed for the last piece. */
	public interface Piece {
		double startTime();

		double duration();

		double startAngle();

		/** Angle at local time tau in [0, duration]. */
		double angleAt(double tau);

		double velocityAt(double tau);

		default double endTime() {
			return startTime() + duration();
		}

		default double endAngle() {
			return angleAt(duration());
		}
	}

	/** Linear change of velocity (constant angular acceleration). */
	public record Ramp(double startTime, double duration, double startAngle, double fromVelocity, double toVelocity) implements Piece {
		@Override
		public double angleAt(double tau) {
			double t = clamp(tau, 0, duration);
			return startAngle + fromVelocity * t + (toVelocity - fromVelocity) * t * t / (2 * duration);
		}

		@Override
		public double velocityAt(double tau) {
			double t = clamp(tau, 0, duration);
			return fromVelocity + (toVelocity - fromVelocity) * t / duration;
		}
	}

	/** Constant velocity with no end (used while waiting for Hypixel's result). */
	public record Cruise(double startTime, double startAngle, double velocity) implements Piece {
		@Override
		public double duration() {
			return Double.POSITIVE_INFINITY;
		}

		@Override
		public double angleAt(double tau) {
			return startAngle + velocity * Math.max(0, tau);
		}

		@Override
		public double velocityAt(double tau) {
			return velocity;
		}
	}

	/**
	 * Power-law slowdown: v(u) = vEnd + (vStart - vEnd)(1 - u)^m with u = tau / duration.
	 * Distance covered = duration * (vEnd + (vStart - vEnd) / (m + 1)).
	 */
	public record Ease(double startTime, double duration, double startAngle, double fromVelocity, double toVelocity, double exponent)
			implements Piece {
		@Override
		public double angleAt(double tau) {
			double u = clamp(tau / duration, 0, 1);
			double m1 = exponent + 1;
			return startAngle + duration * (toVelocity * u + (fromVelocity - toVelocity) * (1 - Math.pow(1 - u, m1)) / m1);
		}

		@Override
		public double velocityAt(double tau) {
			double u = clamp(tau / duration, 0, 1);
			return toVelocity + (fromVelocity - toVelocity) * Math.pow(1 - u, exponent);
		}

		public static double distance(double duration, double fromVelocity, double toVelocity, double exponent) {
			return duration * (toVelocity + (fromVelocity - toVelocity) / (exponent + 1));
		}
	}

	private final List<Piece> pieces = new ArrayList<>();

	public SpinMotion(Piece first) {
		pieces.add(first);
	}

	/** Replaces everything from {@code piece.startTime()} onwards with the given pieces. */
	public void replaceFrom(List<Piece> newPieces) {
		double from = newPieces.getFirst().startTime();
		pieces.removeIf(p -> p.startTime() >= from);
		pieces.addAll(newPieces);
	}

	public void append(Piece piece) {
		pieces.add(piece);
	}

	public double angleAt(double time) {
		Piece piece = pieceAt(time);
		return piece.angleAt(time - piece.startTime());
	}

	public double velocityAt(double time) {
		Piece piece = pieceAt(time);
		if (time >= piece.endTime()) {
			return 0;
		}
		return piece.velocityAt(time - piece.startTime());
	}

	/** End time of the last piece (infinite while cruising). */
	public double endTime() {
		return pieces.getLast().endTime();
	}

	public double finalAngle() {
		return pieces.getLast().endAngle();
	}

	public List<Piece> pieces() {
		return pieces;
	}

	private Piece pieceAt(double time) {
		Piece result = pieces.getFirst();
		for (Piece piece : pieces) {
			if (time >= piece.startTime()) {
				result = piece;
			}
		}
		return result;
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : Math.min(v, hi);
	}
}
