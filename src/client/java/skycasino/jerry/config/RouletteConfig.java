package skycasino.jerry.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import skycasino.core.SkyCasino;
import skycasino.jerry.reward.JerryBoxType;
import net.fabricmc.loader.api.FabricLoader;

/** Simple JSON settings stored in config/jerryroulette.json. */
public final class RouletteConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static RouletteConfig instance = new RouletteConfig();

	public boolean enabled = true;
	/** Click slot 24 automatically to open and to claim (user's choice). Off = you click; the wheel still reacts. */
	public boolean autoClick = true;
	/** Seconds of slowdown once Hypixel's result is known. */
	public double slowdownSeconds = 6.0;
	/** Extra seconds of full-speed spinning after the result is read, before slowing down. */
	public double resultDelaySeconds = 0.4;
	/** 0..1 master volume for all wheel sounds. */
	public double soundVolume = 1.0;
	/** Wheel centre offset as a fraction of the screen size (-0.5..0.5). */
	public double positionX = 0.0;
	public double positionY = 0.0;
	/** Wheel size multiplier. */
	public double scale = 1.0;
	public boolean greenEnabled = true;
	public boolean blueEnabled = true;
	public boolean purpleEnabled = true;
	public boolean goldenEnabled = true;
	/** Diagnostic recorder: automatically write a capture log for every Jerry Box opening. */
	public boolean captureLogs = true;

	public static RouletteConfig get() {
		return instance;
	}

	public boolean isBoxEnabled(JerryBoxType type) {
		return switch (type) {
			case GREEN -> greenEnabled;
			case BLUE -> blueEnabled;
			case PURPLE -> purpleEnabled;
			case GOLDEN -> goldenEnabled;
		};
	}

	public void setBoxEnabled(JerryBoxType type, boolean value) {
		switch (type) {
			case GREEN -> greenEnabled = value;
			case BLUE -> blueEnabled = value;
			case PURPLE -> purpleEnabled = value;
			case GOLDEN -> goldenEnabled = value;
		}
	}

	private void sanitize() {
		slowdownSeconds = clamp(slowdownSeconds, 2, 15);
		resultDelaySeconds = clamp(resultDelaySeconds, 0, 3);
		soundVolume = clamp(soundVolume, 0, 1);
		positionX = clamp(positionX, -0.5, 0.5);
		positionY = clamp(positionY, -0.5, 0.5);
		scale = clamp(scale, 0.4, 1.6);
	}

	private static double clamp(double v, double lo, double hi) {
		return Double.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID + ".json");
	}

	public static void load() {
		skycasino.core.ConfigPaths.migrate(skycasino.core.ConfigPaths.legacy("jerryroulette.json"), file());

		Path file = file();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				RouletteConfig loaded = GSON.fromJson(reader, RouletteConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				SkyCasino.LOGGER.warn("Could not read {}, using defaults", file, e);
			}
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		instance.sanitize();
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			SkyCasino.LOGGER.warn("Could not save config", e);
		}
	}
}
