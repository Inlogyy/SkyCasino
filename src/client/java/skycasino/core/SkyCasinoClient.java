package skycasino.core;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import skycasino.dice.chat.ChatInterceptor;
import skycasino.dice.command.DiceCommands;
import skycasino.dice.config.ConfigManager;
import skycasino.dice.detect.UseDetector;
import skycasino.dice.roll.RollManager;
import skycasino.dice.stats.StatsManager;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.debug.CaptureRecorder;
import skycasino.jerry.detect.JerryMenuTracker;

/**
 * Single entrypoint for both halves of the mod.
 * <p>
 * The two features stay independent - the dice slot machine and the Jerry
 * prize wheel share only the overlay host, the spoiler guard, the keybinds and
 * the command root. Everything that is specific to one of them lives in its own
 * package.
 */
public class SkyCasinoClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RouletteConfig.load();
		ConfigManager.load();
		StatsManager.load();

		SkyCasinoKeys.register();
		SkyCasinoCommands.register();

		// Order matters for message listeners: the recorder logs everything
		// before the spoiler guard holds messages back.
		CaptureRecorder.init();
		SpoilerGuard.init();
		ChatInterceptor.register();

		// One overlay host draws both animations, so only one blur is ever
		// requested per frame.
		OverlayHost.init();

		// Both halves watch right-clicks: the dice for the item in hand, the
		// Jerry tracker for the box that opens a menu. Neither cancels the
		// interaction, so it reaches the server exactly as normal.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide()) {
				return InteractionResult.PASS;
			}

			UseDetector.onUse(player, level, hand);
			return JerryMenuTracker.onUse(player, hand);
		});

		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!level.isClientSide()) {
				return InteractionResult.PASS;
			}

			UseDetector.onUse(player, level, hand);
			return JerryMenuTracker.onUse(player, hand);
		});

		ClientTickEvents.END_CLIENT_TICK.register(SkyCasinoClient::tick);

		// Never carry a half-finished animation across a server change.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			RouletteManager.clearAll();
			SpoilerGuard.flush();
			RollManager.get().reset();
			DiceCommands.reset();
			skycasino.dice.announce.JackpotAnnouncer.reset();
		});
	}

	private static void tick(Minecraft client) {
		JerryMenuTracker.tick();
		RouletteManager.frame();
		SpoilerGuard.tick();

		DiceCommands.tick();
		RollManager.get().tick();

		SkyCasinoKeys.handleInput(client);
		SkyCasinoCommands.tick(client);
	}
}
