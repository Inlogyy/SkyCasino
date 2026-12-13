package skycasino.dice.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import skycasino.core.SkyCasino;
import skycasino.core.ConfigPaths;

/**
 * Loads and saves {@link DiceConfig} as JSON in the standard Fabric config dir.
 * A corrupt or unreadable file is never fatal - it falls back to defaults and
 * logs, so a bad config can't stop the mod from loading.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path CONFIG_PATH = ConfigPaths.file("dice.json");

	private static DiceConfig config = new DiceConfig();

	private ConfigManager() {
	}

	public static DiceConfig get() {
		return config;
	}

	public static void load() {
		ConfigPaths.migrate(ConfigPaths.legacy("dice-mod.json"), CONFIG_PATH);

		if (!Files.exists(CONFIG_PATH)) {
			config = new DiceConfig();
			config.sanitise();
			save();
			return;
		}

		try {
			String json = Files.readString(CONFIG_PATH);
			DiceConfig loaded = GSON.fromJson(json, DiceConfig.class);
			config = loaded != null ? loaded : new DiceConfig();
		} catch (Exception e) {
			SkyCasino.LOGGER.warn("Could not read {}, using defaults", CONFIG_PATH, e);
			config = new DiceConfig();
		}

		config.sanitise();
	}

	public static void save() {
		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, GSON.toJson(config));
		} catch (IOException e) {
			SkyCasino.LOGGER.error("Could not write {}", CONFIG_PATH, e);
		}
	}
}
