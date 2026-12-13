package skycasino.jerry.stats;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import skycasino.core.SkyCasino;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.Reward;
import skycasino.jerry.stats.OpeningRecord;
import net.fabricmc.loader.api.FabricLoader;

/** Every recognised Jerry Box opening, kept in config/skycasino/history.json so stats survive restarts. */
public final class OpeningHistory {
	private static final int MAX_ENTRIES = 5000;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Type ENTRY_LIST = new TypeToken<List<Entry>>() {
	}.getType();

	private record Entry(long time, String box, String reward) {
	}

	private static final List<OpeningRecord> records = new ArrayList<>();
	private static boolean loaded;

	private OpeningHistory() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID).resolve("history.json");
	}

	public static synchronized void record(JerryBoxType box, Reward reward) {
		load();
		records.add(new OpeningRecord(System.currentTimeMillis(), box, reward.key()));
		while (records.size() > MAX_ENTRIES) {
			records.removeFirst();
		}
		save();
	}

	/** All openings, oldest first. */
	public static synchronized List<OpeningRecord> all() {
		load();
		return Collections.unmodifiableList(new ArrayList<>(records));
	}

	public static synchronized void clear() {
		load();
		records.clear();
		save();
	}

	private static void load() {
		if (loaded) {
			return;
		}
		loaded = true;
		Path file = file();
		if (!Files.isRegularFile(file)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			List<Entry> entries = GSON.fromJson(reader, ENTRY_LIST);
			if (entries == null) {
				return;
			}
			for (Entry entry : entries) {
				JerryBoxType box = boxByName(entry.box());
				if (box != null && entry.reward() != null) {
					records.add(new OpeningRecord(entry.time(), box, entry.reward()));
				}
			}
			records.sort((a, b) -> Long.compare(a.time(), b.time()));
		} catch (Exception e) {
			SkyCasino.LOGGER.warn("[JerryRoulette] could not read the opening history", e);
		}
	}

	private static void save() {
		List<Entry> entries = new ArrayList<>(records.size());
		for (OpeningRecord record : records) {
			entries.add(new Entry(record.time(), record.box().name(), record.rewardKey()));
		}
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(entries, ENTRY_LIST, writer);
			}
		} catch (IOException e) {
			SkyCasino.LOGGER.warn("[JerryRoulette] could not save the opening history", e);
		}
	}

	private static JerryBoxType boxByName(String name) {
		for (JerryBoxType type : JerryBoxType.values()) {
			if (type.name().equals(name)) {
				return type;
			}
		}
		return null;
	}
}
