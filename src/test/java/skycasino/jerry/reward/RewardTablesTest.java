package skycasino.jerry.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import skycasino.jerry.wheel.WheelLayout;

class RewardTablesTest {
	@Test
	void totalWeightsMatchSpec() {
		assertEquals(227, JerryBoxType.GREEN.totalWeight());
		assertEquals(227, JerryBoxType.BLUE.totalWeight());
		assertEquals(232, JerryBoxType.PURPLE.totalWeight());
		assertEquals(124, JerryBoxType.GOLDEN.totalWeight());
	}

	@Test
	void greenTableMatchesSpec() {
		assertTable(JerryBoxType.GREEN, Map.of(
				"20,000 Coins", 100, "+2,500 Farming XP", 30, "+2,500 Foraging XP", 30, "+2,500 Mining XP", 30,
				"Jerry Candy", 15, "Green Jerry Talisman", 15, "Jerry-chine Gun", 3, "Jerry Stone", 2,
				"Jerry Rune III", 1, "Jerry 3D Glasses", 1));
		assertEquals(44.05, JerryBoxType.GREEN.chancePercent(reward(JerryBoxType.GREEN, "20,000 Coins")), 0.005);
		assertEquals(0.44, JerryBoxType.GREEN.chancePercent(reward(JerryBoxType.GREEN, "Jerry Rune III")), 0.005);
	}

	@Test
	void blueTableMatchesSpec() {
		assertTable(JerryBoxType.BLUE, Map.of(
				"50,000 Coins", 100, "+5,000 Farming XP", 30, "+5,000 Foraging XP", 30, "+5,000 Mining XP", 30,
				"Jerry Candy", 15, "Green Jerry Talisman", 15, "Jerry-chine Gun", 3, "Jerry Stone", 2,
				"Jerry Rune III", 1, "Jerry 3D Glasses", 1));
	}

	@Test
	void purpleTableMatchesSpec() {
		Map<String, Integer> expected = new LinkedHashMap<>();
		expected.put("150,000 Coins", 100);
		expected.put("+20,000 Farming XP", 30);
		expected.put("+20,000 Foraging XP", 30);
		expected.put("+20,000 Mining XP", 30);
		expected.put("Jerry Candy", 15);
		expected.put("Green Jerry Talisman", 15);
		expected.put("300,000 Coins", 5);
		expected.put("Jerry-chine Gun", 3);
		expected.put("Jerry Stone", 2);
		expected.put("Jerry Rune III", 1);
		expected.put("Jerry 3D Glasses", 1);
		assertTable(JerryBoxType.PURPLE, expected);
		assertEquals(43.10, JerryBoxType.PURPLE.chancePercent(reward(JerryBoxType.PURPLE, "150,000 Coins")), 0.005);
		assertEquals(2.16, JerryBoxType.PURPLE.chancePercent(reward(JerryBoxType.PURPLE, "300,000 Coins")), 0.005);
	}

	@Test
	void goldenTableMatchesSpec() {
		assertTable(JerryBoxType.GOLDEN, Map.of(
				"500,000 Coins", 100, "+100,000 Farming XP", 2, "+100,000 Foraging XP", 2, "+100,000 Mining XP", 2,
				"1,000,000 Coins", 10, "Jerry-chine Gun", 3, "Jerry Stone", 2, "10,000,000 Coins", 1,
				"Jerry Rune III", 1, "Jerry 3D Glasses", 1));
		assertEquals(80.65, JerryBoxType.GOLDEN.chancePercent(reward(JerryBoxType.GOLDEN, "500,000 Coins")), 0.005);
		assertEquals(8.06, JerryBoxType.GOLDEN.chancePercent(reward(JerryBoxType.GOLDEN, "1,000,000 Coins")), 0.005);
		assertEquals(0.81, JerryBoxType.GOLDEN.chancePercent(reward(JerryBoxType.GOLDEN, "10,000,000 Coins")), 0.005);
	}

	@Test
	void oneEqualSlicePerRewardExceptTheTenMillionSliver() {
		for (JerryBoxType box : JerryBoxType.values()) {
			WheelLayout layout = WheelLayout.of(box);
			assertEquals(box.rewards().size(), layout.segments().size(), box + " has one slice per unique reward");
			double sum = 0;
			double previousEnd = 0;
			for (WheelLayout.Segment segment : layout.segments()) {
				assertEquals(previousEnd, segment.start(), 1e-9, "slices are contiguous");
				sum += segment.sweep();
				previousEnd = segment.end();
			}
			assertEquals(360.0, sum, 1e-9);
		}
		// Green / Blue: 10 equal slices of 36°; Purple: 11 equal slices.
		for (WheelLayout.Segment s : WheelLayout.of(JerryBoxType.GREEN).segments()) {
			assertEquals(36.0, s.sweep(), 1e-9);
		}
		for (WheelLayout.Segment s : WheelLayout.of(JerryBoxType.PURPLE).segments()) {
			assertEquals(360.0 / 11, s.sweep(), 1e-9);
		}
		// Golden: 10M keeps its weighted size (1/124 × 360°), the other 9 share the rest equally.
		WheelLayout golden = WheelLayout.of(JerryBoxType.GOLDEN);
		double sliver = 360.0 / 124;
		for (WheelLayout.Segment s : golden.segments()) {
			double expected = s.reward().displayName().equals("10,000,000 Coins") ? sliver : (360.0 - sliver) / 9;
			assertEquals(expected, s.sweep(), 1e-9, s.reward().displayName());
		}
	}

	@Test
	void keysAreUniqueWithinEachBox() {
		for (JerryBoxType box : JerryBoxType.values()) {
			Set<String> keys = new HashSet<>();
			for (Reward reward : box.rewards()) {
				assertEquals(true, keys.add(reward.key()), "duplicate key " + reward.key() + " in " + box);
			}
		}
	}

	@Test
	void tiersFollowWeights() {
		assertEquals(RewardTier.JACKPOT, reward(JerryBoxType.GOLDEN, "10,000,000 Coins").tier());
		assertEquals(RewardTier.JACKPOT, reward(JerryBoxType.GREEN, "Jerry Rune III").tier());
		assertEquals(RewardTier.JACKPOT, reward(JerryBoxType.BLUE, "Jerry 3D Glasses").tier());
		assertEquals(RewardTier.RARE, reward(JerryBoxType.GOLDEN, "1,000,000 Coins").tier());
		assertEquals(RewardTier.RARE, reward(JerryBoxType.PURPLE, "300,000 Coins").tier());
		assertEquals(RewardTier.RARE, reward(JerryBoxType.GREEN, "Jerry-chine Gun").tier());
		assertEquals(RewardTier.RARE, reward(JerryBoxType.GREEN, "Jerry Stone").tier());
		assertEquals(RewardTier.RARE, reward(JerryBoxType.GOLDEN, "+100,000 Mining XP").tier());
		assertEquals(RewardTier.NORMAL, reward(JerryBoxType.GREEN, "Jerry Candy").tier());
		assertEquals(RewardTier.NORMAL, reward(JerryBoxType.GOLDEN, "500,000 Coins").tier());
	}

	@Test
	void boxLookups() {
		assertEquals(JerryBoxType.GREEN, JerryBoxType.fromSkyblockId("JERRY_BOX_GREEN"));
		assertEquals(JerryBoxType.BLUE, JerryBoxType.fromSkyblockId("JERRY_BOX_BLUE"));
		assertEquals(JerryBoxType.PURPLE, JerryBoxType.fromSkyblockId("JERRY_BOX_PURPLE"));
		assertEquals(JerryBoxType.GOLDEN, JerryBoxType.fromSkyblockId("JERRY_BOX_GOLDEN"));
		assertEquals(null, JerryBoxType.fromSkyblockId("JERRY_BOX_RED"));
		assertEquals(null, JerryBoxType.fromSkyblockId("JERRY_CANDY"));
		assertEquals(JerryBoxType.GOLDEN, JerryBoxType.fromDisplayName("Golden Jerry Box"));
		assertEquals(null, JerryBoxType.fromDisplayName("Golden Jerry Box Deluxe"));
	}

	private static void assertTable(JerryBoxType box, Map<String, Integer> expected) {
		assertEquals(expected.size(), box.rewards().size(), box + " reward count");
		for (Map.Entry<String, Integer> entry : expected.entrySet()) {
			assertEquals(entry.getValue(), reward(box, entry.getKey()).weight(), box + " " + entry.getKey());
		}
	}

	static Reward reward(JerryBoxType box, String displayName) {
		for (Reward reward : box.rewards()) {
			if (reward.displayName().equals(displayName)) {
				return reward;
			}
		}
		assertNotNull(null, displayName + " not in " + box);
		return null;
	}
}
