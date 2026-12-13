package skycasino.dice.command;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import skycasino.core.SkyCasinoCommands;
import skycasino.dice.chat.ChatInterceptor;
import skycasino.dice.detect.DiceType;
import skycasino.dice.detect.SkyBlockContext;
import skycasino.dice.roll.RollManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * {@code /dicemod} - opens the settings screen, plus a simulate subcommand used
 * for testing the animation without being on Hypixel.
 * <p>
 * Simulation only ever feeds a message through the normal parsing path. It does
 * not talk to any server and cannot influence a real dice roll.
 */
public final class DiceCommands {
	/** How long a simulated roll waits before its result "arrives". */
	private static final long SIMULATED_RESULT_DELAY_MS = 1600;

	/** A simulated result waiting to be delivered. */
	private record Scheduled(long dueAtMs, DiceType type, int value) {
	}

	private static final Deque<Scheduled> scheduledResults = new ArrayDeque<>();

	/**
	 * Only ever used to pick a face for the {@code /diceroll} test command.
	 * A real roll's result is never chosen here - it comes solely from
	 * Hypixel's chat message.
	 */
	private static final Random TEST_RANDOM = new Random();

	private DiceCommands() {
	}

	/** Registers only the shorthand; the main tree is attached under /skycasino. */
	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> registerTestRollCommand(dispatcher));
	}

	/** The dice tree, attached under /skycasino by SkyCasinoCommands. */
	public static LiteralArgumentBuilder<FabricClientCommandSource> subcommand() {
		return ClientCommands.literal("dice")
						.executes(ctx -> {
							openSettings();
							return 1;
						})
						.then(ClientCommands.literal("settings").executes(ctx -> {
							openSettings();
							return 1;
						}))
						.then(ClientCommands.literal("simulate")
								.then(ClientCommands.argument("result",
												IntegerArgumentType.integer(DiceType.MIN_FACE, DiceType.MAX_FACE))
										.executes(ctx -> {
											int value = IntegerArgumentType.getInteger(ctx, "result");
											simulate(value);
											ctx.getSource().sendFeedback(Component.literal(
													"Simulating a roll of " + value + "."));
											return 1;
										})))
						.then(ClientCommands.literal("stats").executes(ctx -> {
							SkyCasinoCommands.openStatsSoon();
							return 1;
						}))
						.then(ClientCommands.literal("debug")
								.then(ClientCommands.argument("enabled", BoolArgumentType.bool())
										.executes(ctx -> {
											boolean on = BoolArgumentType.getBool(ctx, "enabled");
											ChatInterceptor.setDebugLogging(on);
											ctx.getSource().sendFeedback(Component.literal(
													"Chat debug logging " + (on ? "enabled" : "disabled")
															+ ". Every incoming message is written to latest.log."));
											return 1;
										})))
						.then(ClientCommands.literal("testmode")
								.then(ClientCommands.argument("enabled", BoolArgumentType.bool())
										.executes(ctx -> {
											boolean on = BoolArgumentType.getBool(ctx, "enabled");
											SkyBlockContext.setTestModeOverride(on);
											ctx.getSource().sendFeedback(Component.literal(
													"Test mode " + (on ? "enabled" : "disabled") + "."));
											return 1;
										})));
	}

	/**
	 * {@code /diceroll [1-7]} - plays the animation for a made-up result.
	 * <p>
	 * With a number, that number is what the reels land on. With no number one
	 * is picked at random, purely so repeated testing is not monotonous.
	 * <p>
	 * This is a local test only. Nothing is sent to any server, no real dice is
	 * rolled, and a genuine roll's result can never come from here.
	 */
	private static void registerTestRollCommand(
			CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("diceroll")
				.executes(ctx -> {
					int value = DiceType.MIN_FACE + TEST_RANDOM.nextInt(DiceType.MAX_FACE);
					simulate(value);
					ctx.getSource().sendFeedback(testFeedback(value, true));
					return 1;
				})
				.then(ClientCommands.argument("result",
								IntegerArgumentType.integer(DiceType.MIN_FACE, DiceType.MAX_FACE))
						.executes(ctx -> {
							int value = IntegerArgumentType.getInteger(ctx, "result");
							simulate(DiceType.ARCHFIEND, value);
							ctx.getSource().sendFeedback(testFeedback(value, false));
							return 1;
						}))
				// /diceroll highclass <face> exercises the other dice, which has
				// a different payout, marquee tier and health range.
				.then(ClientCommands.literal("highclass")
						.then(ClientCommands.argument("result",
										IntegerArgumentType.integer(DiceType.MIN_FACE, DiceType.MAX_FACE))
								.executes(ctx -> {
									int value = IntegerArgumentType.getInteger(ctx, "result");
									simulate(DiceType.HIGH_CLASS_ARCHFIEND, value);
									ctx.getSource().sendFeedback(Component.literal(
											"Test roll (High Class): the reels will land on " + value
													+ ". Simulated locally - no real dice was rolled."));
									return 1;
								}))));
	}

	private static Component testFeedback(int value, boolean random) {
		String what = switch (value) {
			case DiceType.COIN_FACE -> value + " (coin jackpot)";
			case DiceType.DYE_FACE -> value + " (Archfiend Dye)";
			default -> Integer.toString(value);
		};

		return Component.literal("Test roll: the reels will land on " + what
				+ (random ? " (picked at random)." : ".")
				+ " Simulated locally - no real dice was rolled.");
	}

	private static void openSettings() {
		SkyCasinoCommands.openSettingsSoon();
	}

	/**
	 * Starts a roll and queues a matching result message for a moment later, so
	 * the whole pipeline - parsing, suppression, the delay, the stop sequence
	 * and chat restoration - runs exactly as it does for a real roll.
	 */
	public static void simulate(int value) {
		simulate(DiceType.ARCHFIEND, value);
	}

	public static void simulate(DiceType type, int value) {
		SkyBlockContext.setTestModeOverride(true);
		RollManager.get().onRollDetected(type);
		scheduledResults.addLast(
				new Scheduled(System.currentTimeMillis() + SIMULATED_RESULT_DELAY_MS, type, value));
	}

	/** Delivers any simulated results that are now due. */
	public static void tick() {
		long now = System.currentTimeMillis();

		while (!scheduledResults.isEmpty() && scheduledResults.peekFirst().dueAtMs() <= now) {
			Scheduled entry = scheduledResults.pollFirst();
			deliver(entry.type(), entry.value());
		}
	}

	private static void deliver(DiceType type, int value) {
		Component message = Component.literal(simulatedMessage(type, value));

		// Exactly what the real chat hook does, except flagged as not real so
		// it cannot touch the stats or fire a party announce.
		if (!ChatInterceptor.shouldSuppress(message, false)) {
			ChatInterceptor.restoreMessage(message);
		}
	}

	/**
	 * Builds a message in the shape the parser expects.
	 * <p>
	 * The health figures for 1-5 on the normal dice are the real ones. The
	 * High Class figures, and the wording of a 6 and a 7 on either dice, are
	 * <b>unconfirmed</b> - they reproduce the part the parser keys on so the
	 * animations can be exercised locally. A simulated roll passing here does
	 * not prove the real message will be recognised; only a real roll can.
	 */
	private static String simulatedMessage(DiceType type, int value) {
		String bonus = switch (type) {
			case ARCHFIEND -> switch (value) {
				case 1 -> " Bonus: -120";
				case 2 -> " Bonus: -60";
				case 3 -> " Bonus: -30";
				case 4 -> " Bonus: +30";
				case 5 -> " Bonus: +60";
				case 6 -> " Bonus: +100";
				default -> "";
			};
			case HIGH_CLASS_ARCHFIEND -> switch (value) {
				case 1 -> " Bonus: -300";
				case 2 -> " Bonus: -200";
				case 3 -> " Bonus: -100";
				case 4 -> " Bonus: +100";
				case 5 -> " Bonus: +200";
				case 6 -> " Bonus: +300";
				default -> "";
			};
		};

		return "Your " + type.displayName() + " rolled a " + value + "!" + bonus;
	}

	public static boolean hasPendingSimulations() {
		return !scheduledResults.isEmpty();
	}

	public static void reset() {
		scheduledResults.clear();
	}
}
