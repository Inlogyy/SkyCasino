package skycasino.jerry.wheel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardKind;

/**
 * One slice per unique reward. All slices are the same size, except the 10,000,000 Coins jackpot which keeps its
 * weighted size (1/124 of the wheel = 2.9°) as a thin sliver (user's choice). Angles are "wheel-local": degrees
 * clockwise from the wheel's zero mark. Slice sizes only affect how the wheel looks, never the reward.
 */
public final class WheelLayout {
	public record Segment(int index, Reward reward, double start, double end) {
		public double sweep() {
			return end - start;
		}

		public double center() {
			return (start + end) / 2.0;
		}
	}

	private final JerryBoxType box;
	private final List<Segment> segments;

	private WheelLayout(JerryBoxType box, List<Segment> segments) {
		this.box = box;
		this.segments = segments;
	}

	public static WheelLayout of(JerryBoxType box) {
		List<Reward> rewards = box.rewards();
		double sliverTotal = 0;
		int equalCount = 0;
		for (Reward reward : rewards) {
			if (isWeightedSliver(reward)) {
				sliverTotal += sliverSweep(box, reward);
			} else {
				equalCount++;
			}
		}
		double equalSweep = (360.0 - sliverTotal) / equalCount;

		List<Segment> segments = new ArrayList<>();
		double angle = 0;
		for (int i = 0; i < rewards.size(); i++) {
			Reward reward = rewards.get(i);
			double sweep = isWeightedSliver(reward) ? sliverSweep(box, reward) : equalSweep;
			double end = i == rewards.size() - 1 ? 360.0 : angle + sweep;
			segments.add(new Segment(i, reward, angle, end));
			angle = end;
		}
		return new WheelLayout(box, Collections.unmodifiableList(segments));
	}

	/** Only the 10,000,000 Coins jackpot keeps its weighted (tiny) size. */
	public static boolean isWeightedSliver(Reward reward) {
		return reward.kind() == RewardKind.COINS && reward.amount() == 10_000_000L;
	}

	private static double sliverSweep(JerryBoxType box, Reward reward) {
		return reward.weight() * 360.0 / box.totalWeight();
	}

	public JerryBoxType box() {
		return box;
	}

	public List<Segment> segments() {
		return segments;
	}

	public Segment segmentFor(Reward reward) {
		for (Segment segment : segments) {
			if (segment.reward().equals(reward)) {
				return segment;
			}
		}
		throw new IllegalArgumentException(reward.key() + " is not on the " + box + " wheel");
	}

	/** The slice containing a wheel-local angle (any value; wrapped into [0, 360)). */
	public Segment segmentAt(double localAngle) {
		double a = SpinMath.wrap(localAngle);
		for (Segment segment : segments) {
			if (a >= segment.start() && a < segment.end()) {
				return segment;
			}
		}
		return segments.getLast();
	}

	/** The slice the pointer passes immediately before {@code segment} (the wheel turns so local angles decrease). */
	public Segment previousUnderPointer(Segment segment) {
		return segments.get((segment.index() + 1) % segments.size());
	}
}
