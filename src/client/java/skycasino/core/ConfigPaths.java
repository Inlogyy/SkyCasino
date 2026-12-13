package skycasino.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Where the mod keeps its files, and a one-off move for anything left behind by
 * the two mods this one was merged from.
 * <p>
 * Everything now lives under {@code config/skycasino/}. Without the migration a
 * rename would quietly orphan an existing roll history, which is the sort of
 * thing you only notice once it is gone.
 */
public final class ConfigPaths {
	private ConfigPaths() {
	}

	/** {@code config/skycasino/<name>}, with the directory created. */
	public static Path file(String name) {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID);

		try {
			Files.createDirectories(dir);
		} catch (IOException e) {
			SkyCasino.LOGGER.warn("Could not create {}", dir, e);
		}

		return dir.resolve(name);
	}

	/** A file directly in the config directory, as the old mods used. */
	public static Path legacy(String name) {
		return FabricLoader.getInstance().getConfigDir().resolve(name);
	}

	/**
	 * Moves an old file into place if the new one does not exist yet. The
	 * original is left alone, so a downgrade still finds its data.
	 */
	public static void migrate(Path from, Path to) {
		if (Files.exists(to) || !Files.exists(from)) {
			return;
		}

		try {
			Files.createDirectories(to.getParent());
			Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING);
			SkyCasino.LOGGER.info("Carried {} over to {}", from.getFileName(), to);
		} catch (IOException e) {
			SkyCasino.LOGGER.warn("Could not carry {} over to {}", from, to, e);
		}
	}
}
