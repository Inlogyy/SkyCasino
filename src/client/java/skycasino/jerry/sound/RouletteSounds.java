package skycasino.jerry.sound;

import skycasino.core.SkyCasino;
import skycasino.jerry.config.RouletteConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

/**
 * Wheel sounds. Each is the mod's own sound event, defined in assets/skycasino/sounds.json and pointing at a vanilla
 * sound, so any of them can later be swapped for a custom .ogg without code changes. One master volume scales them all.
 */
public final class RouletteSounds {
	public static final SoundEvent START = event("wheel.start");
	public static final SoundEvent TICK = event("wheel.tick");
	public static final SoundEvent SLOWDOWN = event("wheel.slowdown");
	public static final SoundEvent STOP = event("wheel.stop");
	public static final SoundEvent REVEAL = event("reveal.normal");
	public static final SoundEvent REVEAL_RARE = event("reveal.rare");
	public static final SoundEvent REVEAL_JACKPOT = event("reveal.jackpot");
	public static final SoundEvent SPARKLE = event("reveal.sparkle");

	private static final long MIN_TICK_INTERVAL_NANOS = 32_000_000L;
	private static long lastTickNanos;

	private RouletteSounds() {
	}

	private static SoundEvent event(String name) {
		return SoundEvent.createVariableRangeEvent(SkyCasino.id(name));
	}

	public static void play(SoundEvent sound, float pitch, float volume) {
		float master = (float) RouletteConfig.get().soundVolume;
		if (master <= 0.001f) {
			return;
		}
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume * master));
	}

	/** Pointer tick as a slice boundary passes. Rate-limited so very fast spins don't turn into noise. */
	public static void tick(double wheelSpeed) {
		long now = System.nanoTime();
		if (now - lastTickNanos < MIN_TICK_INTERVAL_NANOS) {
			return;
		}
		lastTickNanos = now;
		double speed = Math.min(1.0, wheelSpeed / 600.0);
		float pitch = (float) (0.85 + 0.6 * speed);
		float volume = (float) (0.45 + 0.35 * (1 - speed));
		play(TICK, pitch, volume);
	}
}
