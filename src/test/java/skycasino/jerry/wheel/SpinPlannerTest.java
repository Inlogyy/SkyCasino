package skycasino.jerry.wheel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import skycasino.jerry.reward.JerryBoxType;

class SpinPlannerTest {
	@Test
	void landsExactlyOnTargetCentreForEveryRewardAndManyStates() {
		Random random = new Random(12345);
		int cases = 0;
		for (JerryBoxType box : JerryBoxType.values()) {
			WheelLayout layout = WheelLayout.of(box);
			for (WheelLayout.Segment target : layout.segments()) {
				for (int i = 0; i < 300; i++) {
					double t0 = random.nextDouble() * 60;
					double theta0 = random.nextDouble() * 100_000;
					double v0 = 150 + random.nextDouble() * 800;
					double duration = 2 + random.nextDouble() * 13;
					double variety = random.nextDouble();
					SpinPlanner.Plan plan = SpinPlanner.plan(t0, theta0, v0, layout, target, duration, variety);
					checkPlan(layout, target, plan, t0, theta0, v0);
					cases++;
				}
			}
		}
		assertTrue(cases > 10_000);
	}

	@Test
	void durationFollowsConfigurationWithinReason() {
		WheelLayout layout = WheelLayout.of(JerryBoxType.GREEN);
		for (WheelLayout.Segment target : layout.segments()) {
			for (double wanted : new double[] {3, 6, 10}) {
				SpinPlanner.Plan plan = SpinPlanner.plan(0, 1234.5, 540, layout, target, wanted, 0.5);
				double actual = plan.endTime();
				assertTrue(Math.abs(actual - wanted) < 2.5, "wanted " + wanted + "s, got " + actual + "s for " + target.reward().key());
			}
		}
	}

	@Test
	void creepStartsInsideAnEarlierSliceSoTheWheelVisiblyCrossesABoundary() {
		for (JerryBoxType box : JerryBoxType.values()) {
			WheelLayout layout = WheelLayout.of(box);
			for (WheelLayout.Segment target : layout.segments()) {
				SpinPlanner.Plan plan = SpinPlanner.plan(0, 0, 540, layout, target, 6, 0.5);
				double creepStartLocal = SpinMath.localUnderPointer(plan.finalAngle() - plan.creepDistance());
				assertTrue(layout.segmentAt(creepStartLocal).index() != target.index(),
						"creep for " + target.reward().key() + " should begin before the target slice");
			}
		}
	}

	@Test
	void isDeterministicForSameInputs() {
		WheelLayout layout = WheelLayout.of(JerryBoxType.GOLDEN);
		WheelLayout.Segment target = layout.segments().get(1);
		SpinPlanner.Plan a = SpinPlanner.plan(3, 777.7, 540, layout, target, 6, 0.3);
		SpinPlanner.Plan b = SpinPlanner.plan(3, 777.7, 540, layout, target, 6, 0.3);
		assertEquals(a.finalAngle(), b.finalAngle());
		assertEquals(a.endTime(), b.endTime());
	}

	private static void checkPlan(WheelLayout layout, WheelLayout.Segment target, SpinPlanner.Plan plan, double t0, double theta0, double v0) {
		List<SpinMotion.Piece> pieces = plan.pieces();
		SpinMotion motion = new SpinMotion(new SpinMotion.Cruise(t0 - 1, theta0 - v0, v0));
		motion.replaceFrom(pieces);

		// 1. Exact landing on the centre of the target slice.
		double landed = SpinMath.localUnderPointer(motion.angleAt(plan.endTime() + 5));
		double error = Math.abs(SpinMath.wrap(landed - target.center() + 180) - 180);
		assertTrue(error < 1e-6, "landing error " + error + "° for " + target.reward().key());
		assertEquals(target.index(), layout.segmentAt(landed).index());
		assertEquals(plan.finalAngle(), motion.angleAt(plan.endTime()), 1e-6);

		// 2. Continuity: starts where the wheel is, at the wheel's speed; phases join smoothly; ends stopped.
		assertEquals(theta0, pieces.getFirst().angleAt(0), 1e-9);
		assertEquals(v0, pieces.getFirst().velocityAt(0), 1e-9);
		for (int i = 1; i < pieces.size(); i++) {
			SpinMotion.Piece prev = pieces.get(i - 1);
			SpinMotion.Piece next = pieces.get(i);
			assertEquals(prev.endAngle(), next.startAngle(), 1e-6, "angle continuity");
			assertEquals(prev.velocityAt(prev.duration()), next.velocityAt(0), 1e-6, "velocity continuity");
			assertEquals(prev.endTime(), next.startTime(), 1e-9);
		}
		assertEquals(0, pieces.getLast().velocityAt(pieces.getLast().duration()), 1e-9);

		// 3. Never moves backwards, and at least one full turn of slowdown.
		double previous = Double.NEGATIVE_INFINITY;
		for (double t = t0; t <= plan.endTime() + 0.05; t += 0.01) {
			double angle = motion.angleAt(t);
			assertTrue(angle >= previous - 1e-9, "wheel moved backwards at t=" + t);
			previous = angle;
		}
		assertTrue(plan.finalAngle() - theta0 >= SpinPlanner.MIN_SLOWDOWN_DISTANCE);
	}
}
