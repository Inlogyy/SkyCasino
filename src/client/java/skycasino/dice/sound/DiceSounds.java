package skycasino.dice.sound;

import skycasino.dice.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * All sound the slot machine makes.
 * <p>
 * Every slot currently points at a fitting vanilla sound so the mod is audible
 * out of the box. To swap in a real recording later, drop the .ogg into
 * {@code assets/dice-mod/sounds/}, add it to {@code sounds.json}, and change
 * that slot's event below to
 * {@code SoundEvent.createVariableRangeEvent(SkyCasino.id("reel_tick"))} - see
 * the README in the sounds folder.
 */
public final class DiceSounds {
	/** Ratchet click as symbols scroll past. */
	private static final SoundEvent REEL_TICK = SoundEvents.NOTE_BLOCK_HAT.value();

	/** Heavier clunk as a reel locks into place. */
	private static final SoundEvent REEL_STOP = SoundEvents.UI_BUTTON_CLICK.value();

	/** The lever being pulled. */
	private static final SoundEvent SPIN_START = SoundEvents.LEVER_CLICK;

	/** Normal (non-jackpot) result reveal. */
	private static final SoundEvent RESULT = SoundEvents.EXPERIENCE_ORB_PICKUP;

	/** The coin result, on either dice. */
	private static final SoundEvent JACKPOT = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;

	/** The Archfiend Dye, the rarest result of all. */
	private static final SoundEvent DYE = SoundEvents.PLAYER_LEVELUP;

	/** Sparkle layered over the jackpot presentation. */
	private static final SoundEvent JACKPOT_SPARKLE = SoundEvents.NOTE_BLOCK_BELL.value();

	/** Layered under the result sound when the roll gave health. */
	private static final SoundEvent HEALTH_GAIN = SoundEvents.NOTE_BLOCK_CHIME.value();

	/** Layered under the result sound when the roll cost health. */
	private static final SoundEvent HEALTH_LOSS = SoundEvents.NOTE_BLOCK_DIDGERIDOO.value();

	private DiceSounds() {
	}

	public static void playSpinStart() {
		play(SPIN_START, 1.2f, 0.7f);
	}

	/** Pitch rises slightly as the reels slow, which reads as deceleration. */
	public static void playReelTick(float pitch) {
		play(REEL_TICK, pitch, 0.35f);
	}

	public static void playReelStop(int reelIndex) {
		play(REEL_STOP, 0.8f + reelIndex * 0.15f, 0.9f);
	}

	public static void playResult() {
		play(RESULT, 1.4f, 0.9f);
	}

	/** Bright, rising chirp for a roll that gave health. */
	public static void playHealthGain() {
		play(RESULT, 1.6f, 1.0f);
		play(HEALTH_GAIN, 1.3f, 0.7f);
	}

	/** Dull, falling thud for a roll that cost health. */
	public static void playHealthLoss() {
		play(HEALTH_LOSS, 0.8f, 0.9f);
		play(RESULT, 0.6f, 0.5f);
	}

	public static void playJackpot() {
		play(JACKPOT, 1.0f, 1.0f);
	}

	/** The dye is rarer than a jackpot, so it gets its own heavier fanfare. */
	public static void playDye() {
		play(DYE, 1.0f, 1.0f);
		play(JACKPOT, 1.2f, 0.7f);
	}

	public static void playJackpotSparkle(float pitch) {
		play(JACKPOT_SPARKLE, pitch, 0.6f);
	}

	/**
	 * @param pitch          playback pitch
	 * @param relativeVolume per-sound balance, before the user's volume setting
	 */
	private static void play(SoundEvent event, float pitch, float relativeVolume) {
		float volume = ConfigManager.get().soundVolume * relativeVolume;

		if (volume <= 0.0f) {
			return;
		}

		Minecraft client = Minecraft.getInstance();

		if (client.getSoundManager() == null) {
			return;
		}

		client.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
	}
}
