package skycasino.jerry.test;

import java.util.List;
import java.util.concurrent.atomic.AtomicIntegerArray;

import skycasino.core.SkyCasino;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.anim.RouletteSession;
import skycasino.core.SkyCasinoSettingsScreen;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.detect.JerryMenuTracker;
import skycasino.core.SpoilerGuard;
import skycasino.jerry.stats.OpeningHistory;
import skycasino.core.SkyCasinoStatsScreen;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.reward.RewardTier;
import skycasino.jerry.stats.OpeningRecord;
import skycasino.jerry.stats.RewardStats;
import skycasino.jerry.wheel.SpinMath;
import skycasino.jerry.wheel.WheelLayout;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * End-to-end client tests in a real Minecraft client (singleplayer). Screenshots land in
 * build/run/clientGameTest/screenshots. The "Hypixel simulator" part uses FakeJerryMenu to reproduce the menu flow the
 * user described (right-click → "Open a Jerry Box" → slot 24 animates → result → click to claim).
 */
public class JerryRouletteClientTest implements FabricClientGameTest {
	private static final int LONG = 20 * 60;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			context.runOnClient(mc -> {
				RouletteConfig c = RouletteConfig.get();
				c.enabled = true;
				c.autoClick = true;
				c.slowdownSeconds = 5.0;
				c.resultDelaySeconds = 0.3;
				c.scale = 1.0;
				c.positionX = 0;
				c.positionY = 0;
			});

			fullScreenSizes(context);
			previewEachThemeAndTier(context);
			skipWhileUnknownWaitsForResult(context);
			skipDuringSlowdownRevealsImmediately(context);
			queuedSessionsRunInOrder(context);
			scaleAndPosition(context);
			blurringScreenDuringSpinDoesNotCrash(context);
			int historyBefore = context.computeOnClient(mc -> OpeningHistory.all().size());
			realFlowChatClaim(context, sp);
			clickToClaimFlow(context, sp);
			unrecognisedResultIsNotGuessed(context, sp);
			historyAndStats(context, historyBefore);
		}
		SkyCasino.LOGGER.info("JerryRouletteClientTest: ALL CHECKS PASSED");
	}

	// ------------------------------------------------------------------ previews

	private void previewEachThemeAndTier(ClientGameTestContext context) {
		preview(context, JerryBoxType.GREEN, "Jerry Candy", "green");
		preview(context, JerryBoxType.BLUE, "Jerry-chine Gun", "blue");
		preview(context, JerryBoxType.PURPLE, "300,000 Coins", "purple");
		preview(context, JerryBoxType.GOLDEN, "10,000,000 Coins", "golden");
	}

	private void preview(ClientGameTestContext context, JerryBoxType box, String rewardName, String label) {
		Reward reward = reward(box, rewardName);
		context.runOnClient(mc -> RouletteManager.startPreview(box, reward));
		waitPhase(context, RouletteSession.Phase.SPINNING);
		context.waitTicks(12);
		check(context.computeOnClient(mc -> SpoilerGuard.isActive()), "spoiler guard active while spinning");
		context.takeScreenshot(label + "-1-spinning");
		waitPhase(context, RouletteSession.Phase.DECELERATING);
		context.waitTicks(20);
		context.takeScreenshot(label + "-2-slowing");
		context.waitFor(mc -> {
			RouletteSession s = RouletteManager.current();
			return s != null && s.phase == RouletteSession.Phase.DECELERATING && s.motion.velocityAt(RouletteManager.now()) < 40;
		}, LONG);
		context.takeScreenshot(label + "-3-creep");
		waitPhase(context, RouletteSession.Phase.REVEAL);
		assertLandedOn(context, reward);
		context.waitTicks(reward.tier() == RewardTier.JACKPOT ? 14 : 10);
		context.takeScreenshot(label + "-4-reveal-" + reward.tier().name().toLowerCase());
		waitIdle(context);
		check(context.computeOnClient(mc -> !SpoilerGuard.isActive()), "spoiler guard released after the wheel");
	}

	/** Real full-screen resolutions: the wheel must stay round (art pixels are whole, square screen pixels). */
	private void fullScreenSizes(ClientGameTestContext context) {
		int[][] sizes = {{1920, 1080}, {2560, 1440}};
		for (int[] size : sizes) {
			context.getInput().resizeWindow(size[0], size[1]);
			context.waitTicks(5);
			context.runOnClient(mc -> RouletteManager.startPreview(JerryBoxType.GREEN, reward(JerryBoxType.GREEN, "20,000 Coins")));
			waitPhase(context, RouletteSession.Phase.SPINNING);
			context.waitTicks(10);
			context.takeScreenshot("fullscreen-" + size[0] + "x" + size[1]);
			context.runOnClient(mc -> {
				check(mc.getWindow().getWidth() == size[0] && mc.getWindow().getHeight() == size[1],
						"window really is " + size[0] + "x" + size[1] + " (is " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ")");
				RouletteManager.clearAll();
			});
			context.waitTicks(3);
		}
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
	}

	// ------------------------------------------------------------------ skip / queue / layout

	private void skipWhileUnknownWaitsForResult(ClientGameTestContext context) {
		Reward reward = reward(JerryBoxType.GOLDEN, "Jerry Rune III");
		context.runOnClient(mc -> RouletteManager.startPreview(JerryBoxType.GOLDEN, reward));
		waitPhase(context, RouletteSession.Phase.SPINNING);
		context.runOnClient(mc -> {
			RouletteSession s = RouletteManager.current();
			check(!s.hasResult(), "preview result not known yet");
			RouletteManager.requestSkip();
			check(s.phase == RouletteSession.Phase.SPINNING, "skip without a result must keep waiting, not invent one");
		});
		waitPhase(context, RouletteSession.Phase.REVEAL);
		context.runOnClient(mc -> check(RouletteManager.current().plan == null, "skip jumped straight to the reveal once the result was known"));
		assertLandedOn(context, reward);
		context.runOnClient(mc -> RouletteManager.requestSkip()); // skip during reveal closes it
		waitIdle(context);
	}

	private void skipDuringSlowdownRevealsImmediately(ClientGameTestContext context) {
		Reward reward = reward(JerryBoxType.BLUE, "+5,000 Mining XP");
		context.runOnClient(mc -> RouletteManager.startPreview(JerryBoxType.BLUE, reward));
		waitPhase(context, RouletteSession.Phase.DECELERATING);
		context.runOnClient(mc -> RouletteManager.requestSkip());
		context.runOnClient(mc -> check(RouletteManager.current().phase == RouletteSession.Phase.REVEAL, "skip during slowdown reveals"));
		assertLandedOn(context, reward);
		waitIdle(context);
	}

	private void queuedSessionsRunInOrder(ClientGameTestContext context) {
		Reward first = reward(JerryBoxType.GREEN, "20,000 Coins");
		Reward second = reward(JerryBoxType.PURPLE, "Jerry Stone");
		context.runOnClient(mc -> {
			RouletteManager.startPreview(JerryBoxType.GREEN, first);
			RouletteManager.startPreview(JerryBoxType.PURPLE, second);
		});
		waitPhase(context, RouletteSession.Phase.SPINNING);
		context.runOnClient(mc -> {
			check(RouletteManager.sessions().size() == 2, "second opening is queued, not dropped");
			check(RouletteManager.current().box() == JerryBoxType.GREEN, "first opening shown first");
		});
		waitPhase(context, RouletteSession.Phase.REVEAL);
		assertLandedOn(context, first);
		context.waitFor(mc -> RouletteManager.current() != null && RouletteManager.current().box() == JerryBoxType.PURPLE, LONG);
		waitPhase(context, RouletteSession.Phase.REVEAL);
		assertLandedOn(context, second);
		waitIdle(context);
	}

	private void scaleAndPosition(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			RouletteConfig.get().scale = 0.6;
			RouletteConfig.get().positionX = 0.25;
			RouletteConfig.get().positionY = 0.1;
			RouletteManager.startPreview(JerryBoxType.PURPLE, reward(JerryBoxType.PURPLE, "150,000 Coins"));
		});
		waitPhase(context, RouletteSession.Phase.SPINNING);
		context.waitTicks(10);
		context.takeScreenshot("layout-scale60-offset");
		context.runOnClient(mc -> {
			RouletteManager.clearAll();
			RouletteConfig.get().scale = 1.0;
			RouletteConfig.get().positionX = 0;
			RouletteConfig.get().positionY = 0;
		});
		context.waitTicks(5);
	}

	private void blurringScreenDuringSpinDoesNotCrash(ClientGameTestContext context) {
		context.runOnClient(mc -> RouletteManager.startPreview(JerryBoxType.GREEN, reward(JerryBoxType.GREEN, "Jerry Candy")));
		waitPhase(context, RouletteSession.Phase.SPINNING);
		// The settings screen blurs its own background; the overlay must not request a second blur in the same frame.
		context.setScreen(() -> new SkyCasinoSettingsScreen(null));
		context.waitTicks(10);
		context.takeScreenshot("settings-over-spinning-wheel");
		context.setScreen(() -> null);
		context.runOnClient(mc -> RouletteManager.clearAll());
		context.waitTicks(5);
	}

	// ------------------------------------------------------------------ Hypixel simulator (modelled on the real capture)

	/** Exactly what the capture showed: box in slot 22 → click → "It's rolling..." → chat claim + menu closes. */
	private void realFlowChatClaim(ClientGameTestContext context, TestSingleplayerContext sp) {
		SimpleContainer container = new SimpleContainer(54);
		AtomicIntegerArray clicks = new AtomicIntegerArray(54);
		rightClickAndOpen(context, sp, JerryBoxType.GREEN, container, clicks);
		context.runOnClient(mc -> {
			RouletteSession s = RouletteManager.sessions().getFirst();
			check(s.mode == RouletteSession.Mode.AUTO, "right-click + menu = automatic mode");
			check(s.box() == JerryBoxType.GREEN, "box type from the held item's custom_data id");
		});

		sp.getServer().waitFor(server -> clicks.get(FakeJerryMenu.BOX_SLOT) >= 1, 100);
		context.waitTicks(4);
		check(clicks.get(FakeJerryMenu.BOX_SLOT) == 1, "exactly one open click on the box (slot 22)");
		check(FakeJerryMenu.clicksElsewhere(clicks, FakeJerryMenu.BOX_SLOT) == 0, "no clicks on any other slot (e.g. the panes in slot 24)");
		context.runOnClient(mc -> check(JerryMenuTracker.isHiddenJerryScreen(mc.gui.screen()), "Jerry menu hidden under the wheel"));
		context.takeScreenshot("sim-1-menu-hidden-wheel-spinning");

		roll(context, sp, container, "Green");
		context.runOnClient(mc -> check(RouletteManager.sessions().getFirst().rollingSeen, "'It's rolling...' recognised"));

		// Hypixel claims by itself and closes the menu (no "Click to claim!" item in the capture).
		sp.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.sendSystemMessage(Component.literal(" ☺ You claimed 20,000 coins from the Jerry Box!"));
			player.closeContainer();
		});
		sp.getConnection().waitForClientboundPackets();
		context.waitTicks(3);
		context.runOnClient(mc -> {
			RouletteSession s = RouletteManager.sessions().getFirst();
			check(s.reward() != null && s.reward().displayName().equals("20,000 Coins"), "reward read from the claim message: " + s.reward());
			check(Boolean.TRUE.equals(s.claimConfirmed), "claim message counted as confirmed");
			check(SpoilerGuard.heldCount() >= 1, "claim message held back during the spin");
			check(mc.gui.screen() == null, "menu closed by Hypixel");
		});
		check(clicks.get(FakeJerryMenu.BOX_SLOT) == 1, "no extra click after Hypixel already claimed");
		context.takeScreenshot("sim-2-menu-closed-wheel-continues");
		waitPhase(context, RouletteSession.Phase.REVEAL);
		assertLandedOn(context, reward(JerryBoxType.GREEN, "20,000 Coins"));
		context.waitTicks(10);
		context.takeScreenshot("sim-3-reveal-20k-coins");
		waitIdle(context);
		context.runOnClient(mc -> check(SpoilerGuard.heldCount() == 0, "held chat messages released after the reveal"));
		context.waitTicks(3);
		context.takeScreenshot("sim-4-back-to-game-chat-restored");
	}

	/** The screenshot format: after rolling, slot 22 shows a "Click to claim!" result, which the mod clicks. */
	private void clickToClaimFlow(ClientGameTestContext context, TestSingleplayerContext sp) {
		SimpleContainer container = new SimpleContainer(54);
		AtomicIntegerArray clicks = new AtomicIntegerArray(54);
		rightClickAndOpen(context, sp, JerryBoxType.GOLDEN, container, clicks);
		sp.getServer().waitFor(server -> clicks.get(FakeJerryMenu.BOX_SLOT) >= 1, 100);
		roll(context, sp, container, "Golden");
		sp.getServer().runOnServer(server -> container.setItem(FakeJerryMenu.BOX_SLOT,
				FakeJerryMenu.result(Items.GOLD_BLOCK, "Golden", "coins", List.of("Amount: 1,000,000"))));
		sp.getServer().waitFor(server -> clicks.get(FakeJerryMenu.BOX_SLOT) >= 2, 100);
		context.waitTicks(4);
		check(clicks.get(FakeJerryMenu.BOX_SLOT) == 2, "exactly one claim click on the result");
		check(FakeJerryMenu.clicksElsewhere(clicks, FakeJerryMenu.BOX_SLOT) == 0, "never clicked another slot");
		sp.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			player.closeContainer();
			player.sendSystemMessage(Component.literal(" ☺ You claimed 1,000,000 coins from the Jerry Box!"));
		});
		sp.getConnection().waitForClientboundPackets();
		context.waitTicks(3);
		context.runOnClient(mc -> {
			RouletteSession s = RouletteManager.sessions().getFirst();
			check(s.reward() != null && s.reward().displayName().equals("1,000,000 Coins"), "reward read from the result item: " + s.reward());
			check(Boolean.TRUE.equals(s.claimConfirmed), "claim chat line confirms the reward");
			InteractionResult blocked = JerryMenuTracker.onUse(mc.player, InteractionHand.MAIN_HAND);
			check(blocked == InteractionResult.FAIL, "new Jerry Box right-clicks are blocked while the wheel runs");
		});
		waitPhase(context, RouletteSession.Phase.REVEAL);
		assertLandedOn(context, reward(JerryBoxType.GOLDEN, "1,000,000 Coins"));
		context.waitTicks(10);
		context.takeScreenshot("sim-5-reveal-1m-coins");
		waitIdle(context);
	}

	private void unrecognisedResultIsNotGuessed(ClientGameTestContext context, TestSingleplayerContext sp) {
		SimpleContainer container = new SimpleContainer(54);
		AtomicIntegerArray clicks = new AtomicIntegerArray(54);
		rightClickAndOpen(context, sp, JerryBoxType.GOLDEN, container, clicks);
		sp.getServer().waitFor(server -> clicks.get(FakeJerryMenu.BOX_SLOT) >= 1, 100);
		roll(context, sp, container, "Golden");
		// 7,777 coins is not in the Golden table: the mod must not land anywhere.
		sp.getServer().runOnServer(server -> container.setItem(FakeJerryMenu.BOX_SLOT,
				FakeJerryMenu.result(Items.GOLD_BLOCK, "Golden", "coins", List.of("Amount: 7,777"))));
		waitPhase(context, RouletteSession.Phase.FAILED);
		context.runOnClient(mc -> check(RouletteManager.current().plan == null, "no landing planned for an unknown reward"));
		context.waitTicks(4);
		context.takeScreenshot("sim-6-unrecognised-result");
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().closeContainer());
		waitIdle(context);
	}

	/** Real openings are recorded (previews and unknown rewards are not), and the stats screen shows them. */
	private void historyAndStats(ClientGameTestContext context, int before) {
		context.runOnClient(mc -> {
			List<OpeningRecord> history = OpeningHistory.all();
			int added = history.size() - before;
			check(added == 2, "exactly the two recognised openings were recorded (previews and unknown rewards are not), got " + added);
			OpeningRecord last = history.getLast();
			check(last.rewardKey().equals("coins_1000000") && last.box() == JerryBoxType.GOLDEN, "last entry is the 1M golden opening");
			RewardStats.Summary golden = RewardStats.of(history, JerryBoxType.GOLDEN);
			check(golden.coins() >= 1_000_000, "golden coin total includes the 1M");
			check(golden.sinceJackpot() == golden.total(), "no jackpot yet, so the streak is the whole history");
		});
		// The per-box filter now lives inside the stats panel rather than in a
		// constructor, so this covers the default all-boxes view.
		context.setScreen(() -> new SkyCasinoStatsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("stats-all-boxes");
		context.setScreen(() -> null);
		context.waitTicks(3);
	}

	// ------------------------------------------------------------------ helpers

	private static void rightClickAndOpen(ClientGameTestContext context, TestSingleplayerContext sp, JerryBoxType type,
			SimpleContainer container, AtomicIntegerArray clicks) {
		giveBox(sp, type);
		sp.getConnection().waitForClientboundPackets();
		context.waitTicks(3);
		context.getInput().lookAt(0, -90);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(2);
		sp.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			FakeJerryMenu.fill(container, type.colorName());
			player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new FakeJerryMenu(id, inventory, container, clicks),
					Component.literal("Open a Jerry Box")));
		});
		context.waitFor(mc -> !RouletteManager.sessions().isEmpty(), 100);
	}

	/** "It's rolling..." in slot 22 while the panes flash, like the capture (~1.2s). No frame may count as a result. */
	private static void roll(ClientGameTestContext context, TestSingleplayerContext sp, SimpleContainer container, String color) {
		sp.getServer().runOnServer(server -> container.setItem(FakeJerryMenu.BOX_SLOT, FakeJerryMenu.rolling(color)));
		for (int frame = 0; frame < 6; frame++) {
			int f = frame;
			sp.getServer().runOnServer(server -> {
				for (int slot : new int[] {18, 19, 20, 21, 23, 24, 25, 26}) {
					container.setItem(slot, FakeJerryMenu.named((slot + f) % 2 == 0 ? Items.SLIME_BALL : Items.GLASS_PANE, "",
							ChatFormatting.GRAY, List.of()));
				}
			});
			context.waitTicks(4);
			context.runOnClient(mc -> check(!RouletteManager.sessions().getFirst().hasResult(), "rolling frame must not count as the result"));
		}
	}

	private static void giveBox(TestSingleplayerContext sp, JerryBoxType type) {
		sp.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ItemStack box = new ItemStack(Items.PLAYER_HEAD, 3);
			CompoundTag tag = new CompoundTag();
			tag.putString("id", type.skyblockId());
			box.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
			box.set(DataComponents.CUSTOM_NAME, Component.literal(type.displayName()).withStyle(ChatFormatting.GOLD));
			player.getInventory().setItem(0, box);
			player.getInventory().setSelectedSlot(0);
		});
	}

	private static void waitPhase(ClientGameTestContext context, RouletteSession.Phase phase) {
		context.waitFor(mc -> {
			RouletteSession s = RouletteManager.current();
			return s != null && s.phase == phase;
		}, LONG);
	}

	private static void waitIdle(ClientGameTestContext context) {
		context.waitFor(mc -> RouletteManager.sessions().isEmpty() && RouletteManager.current() == null, LONG);
		context.waitTicks(2);
	}

	private static void assertLandedOn(ClientGameTestContext context, Reward reward) {
		context.runOnClient(mc -> {
			RouletteSession s = RouletteManager.current();
			double angle = RouletteManager.wheelAngle(s, RouletteManager.now());
			double local = SpinMath.localUnderPointer(angle);
			WheelLayout.Segment target = s.layout().segmentFor(reward);
			double error = Math.abs(SpinMath.wrap(local - target.center() + 180) - 180);
			check(error < 1e-3, "pointer should be on the centre of " + reward.displayName() + " but is " + error + "° off");
			check(s.layout().segmentAt(local).reward().equals(reward), "pointer is inside the " + reward.displayName() + " slice");
		});
	}

	private static Reward reward(JerryBoxType box, String name) {
		for (Reward reward : box.rewards()) {
			if (reward.displayName().equals(name)) {
				return reward;
			}
		}
		throw new AssertionError(name + " not in " + box);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
		SkyCasino.LOGGER.info("  ok: {}", message);
	}
}
