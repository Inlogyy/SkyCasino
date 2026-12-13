package skycasino.dice.detect;

import java.util.Optional;

import skycasino.dice.config.ConfigManager;
import skycasino.dice.roll.RollManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Notices the player right-clicking a dice and tells the {@link RollManager} to
 * start spinning straight away, so the overlay appears without waiting for
 * Hypixel.
 * <p>
 * This is observation only. Every handler returns {@link InteractionResult#PASS}
 * so the interaction reaches the server exactly as it normally would - the mod
 * never cancels, alters, replays or fabricates an interaction.
 */
public final class UseDetector {
	/**
	 * Hypixel's dice have a short cooldown, and a single right-click can land
	 * in both callbacks. This debounce stops one physical click being counted
	 * twice.
	 */
	private static final long DUPLICATE_CLICK_WINDOW_MS = 250;

	private static long lastTriggerMs = 0;

	private UseDetector() {
	}

	public static void onUse(Player player, Level level, InteractionHand hand) {
		if (!ConfigManager.get().enabled) {
			return;
		}

		// Only the player's own click on their own client.
		if (!level.isClientSide() || player != Minecraft.getInstance().player) {
			return;
		}

		if (!SkyBlockContext.isActive()) {
			return;
		}

		ItemStack stack = player.getItemInHand(hand);
		Optional<DiceType> dice = DiceItemDetector.identify(stack);

		if (dice.isEmpty()) {
			return;
		}

		DiceType type = dice.get();

		if (!type.isImplemented() || !type.isEnabledIn(ConfigManager.get())) {
			return;
		}

		long now = System.currentTimeMillis();

		if (now - lastTriggerMs < DUPLICATE_CLICK_WINDOW_MS) {
			return;
		}

		lastTriggerMs = now;
		RollManager.get().onRollDetected(type);
	}
}
