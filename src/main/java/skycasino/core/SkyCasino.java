package skycasino.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;

/**
 * Shared constants for both halves of the mod.
 * <p>
 * SkyCasino turns two Hypixel SkyBlock moments into animations: rolling an
 * Archfiend Dice (a slot machine) and opening a Jerry Box (a prize wheel).
 * Hypixel decides every outcome; the mod reads the result and animates toward
 * it, never picking one itself.
 * <p>
 * The mod is client-only. The entrypoint is {@code skycasino.core.SkyCasinoClient}.
 */
public final class SkyCasino {
	public static final String MOD_ID = "skycasino";

	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private SkyCasino() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
