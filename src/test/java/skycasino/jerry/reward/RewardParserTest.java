package skycasino.jerry.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import skycasino.jerry.reward.RewardParser.Result;
import skycasino.jerry.reward.RewardParser.Status;

/**
 * Fixtures marked REAL are transcribed from the user's in-game screenshots. The others follow the same format for
 * rewards that could not be observed yet (rare items, other boxes).
 */
class RewardParserTest {
	// REAL: "Green Jerry Box / You found coins! / Amount: 20,000 / Click to claim!"
	@Test
	void realGreenCoins() {
		Result r = RewardParser.parse("Green Jerry Box", List.of("You found coins!", "", "Amount: 20,000", "", "Click to claim!"));
		assertEquals(Status.RECOGNIZED, r.status());
		assertEquals(JerryBoxType.GREEN, r.box());
		assertEquals("20,000 Coins", r.reward().displayName());
	}

	// REAL: "Green Jerry Box / You found Skill XP! / Skill: Foraging / Amount: 2,500 / Click to claim!"
	@Test
	void realGreenForagingXp() {
		Result r = RewardParser.parse("Green Jerry Box",
				List.of("You found Skill XP!", "", "Skill: Foraging", "Amount: 2,500", "", "Click to claim!"));
		assertEquals(Status.RECOGNIZED, r.status());
		assertEquals("+2,500 Foraging XP", r.reward().displayName());
	}

	// REAL: Jerry Candy result with the item's own lore included.
	@Test
	void realGreenJerryCandy() {
		Result r = RewardParser.parse("Green Jerry Box", List.of(
				"You found a jerry item!",
				"This is an uncommon drop!",
				"",
				"Jerry Candy",
				"Right-click to consume and",
				"gain the Jerry Effect (20:00):",
				"+100❤ Health",
				"+20❁ Strength",
				"+2⫽ Ferocity",
				"+100✎ Intelligence",
				"+3✯ Magic Find",
				"",
				"UNCOMMON",
				"",
				"Click to claim!"));
		assertEquals(Status.RECOGNIZED, r.status());
		assertEquals("Jerry Candy", r.reward().displayName());
	}

	@Test
	void allGoldenCoinAmountsAreDistinguished() {
		assertCoins(JerryBoxType.GOLDEN, "500,000", "500,000 Coins");
		assertCoins(JerryBoxType.GOLDEN, "1,000,000", "1,000,000 Coins");
		assertCoins(JerryBoxType.GOLDEN, "10,000,000", "10,000,000 Coins");
		assertCoins(JerryBoxType.PURPLE, "150,000", "150,000 Coins");
		assertCoins(JerryBoxType.PURPLE, "300,000", "300,000 Coins");
		assertCoins(JerryBoxType.BLUE, "50,000", "50,000 Coins");
	}

	@Test
	void coinAmountNotInTableIsNotGuessed() {
		Result r = parseCoins(JerryBoxType.GOLDEN, "5,000,000");
		assertEquals(Status.UNRECOGNIZED, r.status());
		assertNull(r.reward());
		// A green box can never produce golden amounts.
		assertEquals(Status.UNRECOGNIZED, parseCoins(JerryBoxType.GREEN, "500,000").status());
		// Partial numbers must not match.
		assertEquals(Status.UNRECOGNIZED, parseCoins(JerryBoxType.GOLDEN, "100,000,000").status());
	}

	@Test
	void allXpSkillsAreDistinguished() {
		for (String skill : List.of("Farming", "Foraging", "Mining")) {
			Result r = RewardParser.parse("Golden Jerry Box",
					List.of("You found Skill XP!", "", "Skill: " + skill, "Amount: 100,000", "", "Click to claim!"));
			assertEquals(Status.RECOGNIZED, r.status(), skill);
			assertEquals("+100,000 " + skill + " XP", r.reward().displayName());
		}
		// Wrong amount for the box is rejected.
		assertEquals(Status.UNRECOGNIZED, RewardParser.parse("Golden Jerry Box",
				List.of("You found Skill XP!", "Skill: Mining", "Amount: 2,500", "Click to claim!")).status());
		// Unknown skill is rejected.
		assertEquals(Status.UNRECOGNIZED, RewardParser.parse("Green Jerry Box",
				List.of("You found Skill XP!", "Skill: Combat", "Amount: 2,500", "Click to claim!")).status());
	}

	@Test
	void allItemRewardsAreDistinguished() {
		for (JerryBoxType box : JerryBoxType.values()) {
			for (Reward reward : box.rewards()) {
				if (reward.kind() != RewardKind.ITEM) {
					continue;
				}
				Result r = parseItem(box, reward.subject());
				assertEquals(Status.RECOGNIZED, r.status(), box + " " + reward.subject());
				assertEquals(reward, r.reward());
			}
		}
		// Runes are usually shown with a leading symbol.
		assertEquals("Jerry Rune III", parseItem(JerryBoxType.GOLDEN, "◆ Jerry Rune III").reward().displayName());
	}

	@Test
	void itemsNotInTheBoxAreNotGuessed() {
		assertEquals(Status.UNRECOGNIZED, parseItem(JerryBoxType.GOLDEN, "Green Jerry Talisman").status(), "golden has no talisman");
		assertEquals(Status.UNRECOGNIZED, parseItem(JerryBoxType.GREEN, "Jerry Rune II").status());
		assertEquals(Status.UNRECOGNIZED, parseItem(JerryBoxType.GREEN, "Jerry Candy Deluxe").status());
	}

	@Test
	void nonResultsAreIgnored() {
		// Without "Click to claim!" the item is not a finished result (e.g. an animation frame or the open button).
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Green Jerry Box",
				List.of("You found coins!", "Amount: 20,000")).status());
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Jerry Candy", List.of("Click to claim!")).status());
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Open!", List.of("Click to open!")).status());
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Red Jerry Box", List.of("You found coins!", "Amount: 1", "Click to claim!")).status());
	}

	@Test
	void unknownResultKindIsUnrecognizedNotGuessed() {
		Result r = RewardParser.parse("Green Jerry Box", List.of("You found something new!", "Click to claim!"));
		assertEquals(Status.UNRECOGNIZED, r.status());
		assertEquals(JerryBoxType.GREEN, r.box());
	}

	@Test
	void claimMessageCrossCheck() {
		Reward foraging = RewardTablesTest.reward(JerryBoxType.GREEN, "+2,500 Foraging XP");
		Reward farming = RewardTablesTest.reward(JerryBoxType.GREEN, "+2,500 Farming XP");
		// REAL (from the user's game log)
		String real = " ☺ You claimed 2,500 Foraging XP from the Jerry Box!";
		assertTrue(RewardParser.claimMatches(real, foraging));
		assertFalse(RewardParser.claimMatches(real, farming));
		assertNull(RewardParser.claimMatches("Your Archfiend Dice rolled a 4! Bonus: +30", foraging));

		Reward tenMillion = RewardTablesTest.reward(JerryBoxType.GOLDEN, "10,000,000 Coins");
		Reward oneMillion = RewardTablesTest.reward(JerryBoxType.GOLDEN, "1,000,000 Coins");
		assertTrue(RewardParser.claimMatches("You claimed 10,000,000 coins from the Jerry Box!", tenMillion));
		assertFalse(RewardParser.claimMatches("You claimed 10,000,000 coins from the Jerry Box!", oneMillion));
	}

	// REAL (capture 2026-09-21): the claim line is a result source on its own.
	@Test
	void claimMessageIsAResultSource() {
		Result coins = RewardParser.parseClaim(JerryBoxType.GREEN, " ☺ You claimed 20,000 coins from the Jerry Box!");
		assertEquals(Status.RECOGNIZED, coins.status());
		assertEquals("20,000 Coins", coins.reward().displayName());
		Result xp = RewardParser.parseClaim(JerryBoxType.GREEN, " ☺ You claimed 2,500 Foraging XP from the Jerry Box!");
		assertEquals("+2,500 Foraging XP", xp.reward().displayName());
		assertEquals("10,000,000 Coins",
				RewardParser.parseClaim(JerryBoxType.GOLDEN, " ☺ You claimed 10,000,000 coins from the Jerry Box!").reward().displayName());
		assertEquals("1,000,000 Coins",
				RewardParser.parseClaim(JerryBoxType.GOLDEN, " ☺ You claimed 1,000,000 coins from the Jerry Box!").reward().displayName());
		assertEquals("Jerry Candy", RewardParser.parseClaim(JerryBoxType.GREEN, " ☺ You claimed Jerry Candy from the Jerry Box!").reward().displayName());
		// Wrong box / unknown text is never guessed.
		assertEquals(Status.UNRECOGNIZED, RewardParser.parseClaim(JerryBoxType.GREEN, " ☺ You claimed 500,000 coins from the Jerry Box!").status());
		assertEquals(Status.UNRECOGNIZED, RewardParser.parseClaim(JerryBoxType.GREEN, " ☺ You claimed a mystery from the Jerry Box!").status());
		assertEquals(Status.NOT_A_RESULT, RewardParser.parseClaim(JerryBoxType.GREEN, "[Bazaar] Bought 1x Green Jerry Box for 169,998 coins!").status());
	}

	// REAL (capture 2026-09-21): slot 22 before opening and while rolling.
	@Test
	void openButtonAndRollingStates() {
		List<String> openLore = List.of("Consume a jerry box to obtain a", "random reward!", "", "Rarer boxes hold more coins and",
				"Skill XP, but all have the same", "chances for items!", "", "Click to open!");
		assertTrue(RewardParser.isOpenButton("Green Jerry Box", openLore));
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Green Jerry Box", openLore).status());
		assertTrue(RewardParser.isRolling("Green Jerry Box", List.of("It's rolling...")));
		assertEquals(Status.NOT_A_RESULT, RewardParser.parse("Green Jerry Box", List.of("It's rolling...")).status());
		assertFalse(RewardParser.isOpenButton("", List.of()));
		assertFalse(RewardParser.isOpenButton("Close", List.of("Click to open!")));
	}

	@Test
	void menuTitle() {
		assertTrue(RewardParser.isJerryMenuTitle("Open a Jerry Box"));
		assertFalse(RewardParser.isJerryMenuTitle("Open a Jerry Box?"));
		assertFalse(RewardParser.isJerryMenuTitle("Jerry Box"));
	}

	private static void assertCoins(JerryBoxType box, String amount, String expected) {
		Result r = parseCoins(box, amount);
		assertEquals(Status.RECOGNIZED, r.status(), amount);
		assertEquals(expected, r.reward().displayName());
	}

	private static Result parseCoins(JerryBoxType box, String amount) {
		return RewardParser.parse(box.displayName(), List.of("You found coins!", "", "Amount: " + amount, "", "Click to claim!"));
	}

	private static Result parseItem(JerryBoxType box, String itemLine) {
		List<String> lore = new ArrayList<>(List.of("You found a jerry item!", "This is a rare drop!", "", itemLine, "Some lore", "", "Click to claim!"));
		return RewardParser.parse(box.displayName(), lore);
	}
}
