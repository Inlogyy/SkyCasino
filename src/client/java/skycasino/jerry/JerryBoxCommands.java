package skycasino.jerry;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.debug.CaptureRecorder;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;

/**
 * The Jerry Box half of {@code /skycasino}, attached as the {@code jerry}
 * subtree. Settings, stats, skip and status are shared and live in core.
 */
public final class JerryBoxCommands {
	private JerryBoxCommands() {
	}

	public static LiteralArgumentBuilder<FabricClientCommandSource> subcommand() {
		return ClientCommands.literal("jerry")
				.then(ClientCommands.literal("preview")
						.then(ClientCommands.argument("box", StringArgumentType.word())
								.suggests((ctx, builder) -> {
									for (JerryBoxType type : JerryBoxType.values()) {
										builder.suggest(type.colorName().toLowerCase());
									}

									return builder.buildFuture();
								})
								.executes(ctx -> preview(ctx, -1))
								.then(ClientCommands.argument("reward", IntegerArgumentType.integer(1))
										.executes(ctx ->
												preview(ctx, IntegerArgumentType.getInteger(ctx, "reward"))))))
				.then(ClientCommands.literal("capture")
						.then(ClientCommands.literal("start").executes(ctx -> {
							CaptureRecorder.startManual();
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommands.literal("stop").executes(ctx -> {
							CaptureRecorder.stopManual();
							return Command.SINGLE_SUCCESS;
						}))
						.executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal(
									"§e[SkyCasino] §fCapture: " + CaptureRecorder.status()));
							return Command.SINGLE_SUCCESS;
						}));
	}

	private static int preview(CommandContext<FabricClientCommandSource> ctx, int rewardNumber) {
		JerryBoxType box = JerryBoxType.fromArgument(StringArgumentType.getString(ctx, "box"));

		if (box == null) {
			ctx.getSource().sendError(Component.literal("Unknown box. Use green, blue, purple or golden."));
			return 0;
		}

		Reward reward;

		if (rewardNumber < 0) {
			reward = box.rewards().getFirst();
			StringBuilder list = new StringBuilder("§e[SkyCasino] §f" + box.displayName()
					+ " rewards (use /skycasino jerry preview " + box.colorName().toLowerCase() + " <number>):");

			for (int i = 0; i < box.rewards().size(); i++) {
				list.append("\n§7").append(i + 1).append(". §f").append(box.rewards().get(i).displayName());
			}

			ctx.getSource().sendFeedback(Component.literal(list.toString()));
		} else if (rewardNumber <= box.rewards().size()) {
			reward = box.rewards().get(rewardNumber - 1);
		} else {
			ctx.getSource().sendError(Component.literal(
					box.displayName() + " has " + box.rewards().size() + " rewards."));
			return 0;
		}

		RouletteManager.startPreview(box, reward);
		ctx.getSource().sendFeedback(Component.literal(
				"§e[SkyCasino] §fPreview (local demo): landing on §a" + reward.displayName()));
		return Command.SINGLE_SUCCESS;
	}
}
