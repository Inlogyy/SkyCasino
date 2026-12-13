package skycasino.core;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import skycasino.dice.command.DiceCommands;
import skycasino.jerry.JerryBoxCommands;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.anim.RouletteSession;
import skycasino.jerry.config.RouletteConfig;

/**
 * The single {@code /skycasino} command root.
 * <p>
 * Shared actions live here; each half contributes its own subtree, so the two
 * features stay independent while the player only has one command to remember.
 * {@code /diceroll} survives separately as a shorthand for testing.
 */
public final class SkyCasinoCommands {
	private static boolean openSettingsNextTick;
	private static boolean openStatsNextTick;

	private SkyCasinoCommands() {
	}

	public static void register() {
		DiceCommands.register();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
				ClientCommands.literal("skycasino")
						.executes(ctx -> {
							openSettingsNextTick = true;
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommands.literal("settings").executes(ctx -> {
							openSettingsNextTick = true;
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("stats").executes(ctx -> {
							openStatsNextTick = true;
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("skip").executes(ctx -> {
							SkyCasinoKeys.skipEverything();
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("status").executes(SkyCasinoCommands::status))
						.then(DiceCommands.subcommand())
						.then(JerryBoxCommands.subcommand())));
	}

	/**
	 * Screens cannot open straight from a command, because the command's own
	 * chat screen is still closing. Both halves defer to the next tick.
	 */
	public static void tick(Minecraft client) {
		if (openSettingsNextTick) {
			openSettingsNextTick = false;
			client.gui.setScreen(new SkyCasinoSettingsScreen(null));
		}

		if (openStatsNextTick) {
			openStatsNextTick = false;
			client.gui.setScreen(new SkyCasinoStatsScreen(null));
		}
	}

	public static void openSettingsSoon() {
		openSettingsNextTick = true;
	}

	public static void openStatsSoon() {
		openStatsNextTick = true;
	}

	private static int status(CommandContext<FabricClientCommandSource> ctx) {
		StringBuilder sb = new StringBuilder("§e[SkyCasino] §f");
		sb.append(RouletteConfig.get().enabled ? "wheel enabled" : "wheel disabled")
				.append(", ").append(RouletteManager.sessions().size()).append(" session(s), ")
				.append(SpoilerGuard.heldCount()).append(" held message(s)");

		for (RouletteSession s : RouletteManager.sessions()) {
			sb.append("\n§7#").append(s.id).append(' ').append(s.mode).append(' ').append(s.box())
					.append(' ').append(s.phase).append(" result=")
					.append(s.result == null ? "none"
							: s.result.status() + " " + (s.reward() == null ? "" : s.reward().displayName()));
		}

		ctx.getSource().sendFeedback(Component.literal(sb.toString()));
		return Command.SINGLE_SUCCESS;
	}
}
