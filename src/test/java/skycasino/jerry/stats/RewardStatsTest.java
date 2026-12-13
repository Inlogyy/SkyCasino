package skycasino.jerry.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import skycasino.jerry.reward.JerryBoxType;

class RewardStatsTest {
	private final List<OpeningRecord> history = new ArrayList<>();
	private long clock = 1_000;

	private void add(JerryBoxType box, String rewardKey) {
		history.add(new OpeningRecord(clock += 1000, box, rewardKey));
	}

	@Test
	void totalsPerKindAndBox() {
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GREEN, "farming_xp");
		add(JerryBoxType.GOLDEN, "coins_1000000");
		add(JerryBoxType.GOLDEN, "jerry_candy"); // not in the golden table: ignored in the totals

		RewardStats.Summary all = RewardStats.of(history, null);
		assertEquals(5, all.total());
		assertEquals(3, all.perBox().get(JerryBoxType.GREEN));
		assertEquals(2, all.perBox().get(JerryBoxType.GOLDEN));
		assertEquals(1_040_000, all.coins());
		assertEquals(2_500, all.xpBySkill().get("Farming"));
		assertEquals(0, all.items());

		RewardStats.Summary green = RewardStats.of(history, JerryBoxType.GREEN);
		assertEquals(3, green.total());
		assertEquals(40_000, green.coins());
	}

	@Test
	void mixedViewGroupsAmountsAndSortsByCount() {
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.BLUE, "coins_50000");
		add(JerryBoxType.BLUE, "foraging_xp");
		RewardStats.Summary all = RewardStats.of(history, null);
		assertEquals("Coins", all.rows().getFirst().label());
		assertEquals(2, all.rows().getFirst().count());
		assertEquals(66.67, all.rows().getFirst().observedPercent(), 0.01);
		assertNull(all.rows().getFirst().listedPercent(), "odds differ per box, so no listed chance in the mixed view");
		assertEquals("coins", all.rows().getFirst().iconKey());
	}

	@Test
	void singleBoxViewListsEveryRewardWithItsOdds() {
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GREEN, "jerry_candy");
		RewardStats.Summary green = RewardStats.of(history, JerryBoxType.GREEN);
		assertEquals(JerryBoxType.GREEN.rewards().size(), green.rows().size(), "zero-count rewards stay visible");
		RewardStats.Row coins = green.rows().getFirst();
		assertEquals("20,000 Coins", coins.label());
		assertEquals(1, coins.count());
		assertEquals(50.0, coins.observedPercent(), 1e-9);
		assertEquals(44.05, coins.listedPercent(), 0.005);
		RewardStats.Row rune = green.rows().stream().filter(r -> r.label().equals("Jerry Rune III")).findFirst().orElseThrow();
		assertEquals(0, rune.count());
	}

	@Test
	void dryStreaksCountBoxesSinceTheLastGoodDrop() {
		add(JerryBoxType.GREEN, "jerry_rune_iii"); // jackpot
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GREEN, "jerry_stone"); // rare
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GREEN, "farming_xp");
		RewardStats.Summary green = RewardStats.of(history, JerryBoxType.GREEN);
		assertEquals(2, green.sinceRare());
		assertEquals(4, green.sinceJackpot());

		// Never had one: the streak is the whole history.
		List<OpeningRecord> plain = List.of(new OpeningRecord(1, JerryBoxType.GREEN, "coins_20000"),
				new OpeningRecord(2, JerryBoxType.GREEN, "coins_20000"));
		assertEquals(2, RewardStats.of(plain, null).sinceRare());
	}

	@Test
	void bestDropIsTheRarestThenTheBiggest() {
		add(JerryBoxType.GREEN, "coins_20000");
		add(JerryBoxType.GOLDEN, "jerry_stone");
		RewardStats.Summary summary = RewardStats.of(history, null);
		assertEquals("jerry_stone", summary.best().rewardKey());

		add(JerryBoxType.GOLDEN, "coins_10000000"); // weight 1: rarer than the stone
		assertEquals("coins_10000000", RewardStats.of(history, null).best().rewardKey());

		assertNull(RewardStats.of(List.of(), null).best());
		assertEquals(0, RewardStats.of(List.of(), null).total());
	}

	@Test
	void amountsAreFormattedShort() {
		assertEquals("20k", RewardStats.formatAmount(20_000));
		assertEquals("2,500", RewardStats.formatAmount(2_500));
		assertEquals("1M", RewardStats.formatAmount(1_000_000));
		assertEquals("1.04M", RewardStats.formatAmount(1_040_000));
		assertEquals("10M", RewardStats.formatAmount(10_000_000));
		assertTrue(RewardStats.formatAmount(999).equals("999"));
	}
}
