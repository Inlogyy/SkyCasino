package skycasino.jerry.icons;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.JsonOps;

import skycasino.core.SkyCasino;
import skycasino.jerry.util.TextUtil;
import skycasino.jerry.reward.Reward;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Icon for each reward, in priority order:
 * <ol>
 *   <li>a custom PNG: config/skycasino/icons/&lt;reward key&gt;.png (e.g. jerry_rune_iii.png, coins_10000000.png, coins.png)</li>
 *   <li>the icon shipped with the mod: assets/skycasino/textures/reward/&lt;key&gt;.png</li>
 *   <li>the item Hypixel showed for that reward in the Jerry Box menu (learned the first time it's seen, cached on disk)</li>
 *   <li>a vanilla stand-in</li>
 * </ol>
 */
public final class RewardIcons {
	public record Icon(@Nullable ItemStack stack, @Nullable Identifier texture, int width, int height) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, ItemStack> learned = new HashMap<>();
	private static final Map<String, String> learnedJson = new LinkedHashMap<>();
	private static final Map<String, Optional<Icon>> customTextures = new HashMap<>();
	private static final Map<String, Optional<Icon>> bundledTextures = new HashMap<>();
	private static final Map<String, ItemStack> fallbacks = new HashMap<>();
	private static boolean cacheLoaded;

	private RewardIcons() {
	}

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID);
	}

	public static Icon icon(Reward reward) {
		Optional<Icon> custom = customTexture(reward.key());
		if (custom.isEmpty() && !reward.genericIconKey().equals(reward.key())) {
			custom = customTexture(reward.genericIconKey());
		}
		if (custom.isPresent()) {
			return custom.get();
		}
		Optional<Icon> bundled = bundledTexture(reward.key());
		if (bundled.isEmpty() && !reward.genericIconKey().equals(reward.key())) {
			bundled = bundledTexture(reward.genericIconKey());
		}
		if (bundled.isPresent()) {
			return bundled.get();
		}
		loadCache();
		ItemStack stack = learned.get(reward.key());
		if (stack == null) {
			stack = fallbacks.computeIfAbsent(reward.key(), key -> fallback(reward));
		}
		return new Icon(stack, null, 16, 16);
	}

	/** Remembers the item Hypixel displayed for a reward (the caller has checked it is not just a menu item). */
	public static void remember(Reward reward, ItemStack resultStack) {
		if (resultStack.isEmpty()) {
			return;
		}
		loadCache();
		ItemStack icon = resultStack.copyWithCount(1);
		String json = encode(icon);
		if (json == null || json.equals(learnedJson.get(reward.key()))) {
			return;
		}
		learned.put(reward.key(), icon);
		learnedJson.put(reward.key(), json);
		saveCache();
	}

	// ------------------------------------------------------------------ custom PNGs

	private static Optional<Icon> customTexture(String key) {
		return customTextures.computeIfAbsent(key, k -> {
			Path file = dir().resolve("icons").resolve(k + ".png");
			if (!Files.isRegularFile(file)) {
				return Optional.empty();
			}
			try (InputStream in = Files.newInputStream(file)) {
				NativeImage image = NativeImage.read(in);
				Identifier id = SkyCasino.id("custom_icon/" + k);
				int w = image.getWidth();
				int h = image.getHeight();
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "jerryroulette icon " + k, image));
				SkyCasino.LOGGER.info("[JerryRoulette] loaded custom icon {}", file);
				return Optional.of(new Icon(null, id, w, h));
			} catch (IOException | RuntimeException e) {
				SkyCasino.LOGGER.warn("[JerryRoulette] could not load custom icon {}", file, e);
				return Optional.empty();
			}
		});
	}

	/** Icon for a bare icon key (the stats screen, where rows can mix boxes). Empty icon if there is none. */
	public static Icon iconForKey(String key) {
		Optional<Icon> custom = customTexture(key);
		if (custom.isPresent()) {
			return custom.get();
		}
		return bundledTexture(key).orElse(new Icon(null, null, 16, 16));
	}

	/** The icons shipped with the mod: assets/skycasino/textures/reward/&lt;key&gt;.png (any size). */
	private static Optional<Icon> bundledTexture(String key) {
		return bundledTextures.computeIfAbsent(key, k -> {
			Identifier id = SkyCasino.id("textures/reward/" + k + ".png");
			Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(id);
			if (resource.isEmpty()) {
				return Optional.empty();
			}
			try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
				return Optional.of(new Icon(null, id, image.getWidth(), image.getHeight()));
			} catch (IOException | RuntimeException e) {
				SkyCasino.LOGGER.warn("[JerryRoulette] could not read bundled icon {}", id, e);
				return Optional.empty();
			}
		});
	}

	/** Forget loaded custom textures so new/changed PNGs are picked up (called when settings close). */
	public static void reloadCustomTextures() {
		for (Optional<Icon> icon : customTextures.values()) {
			icon.ifPresent(i -> Minecraft.getInstance().getTextureManager().release(i.texture()));
		}
		customTextures.clear();
		bundledTextures.clear();
	}

	// ------------------------------------------------------------------ learned cache

	private static Path cacheFile() {
		return dir().resolve("icon-cache.json");
	}

	private static void loadCache() {
		if (cacheLoaded) {
			return;
		}
		RegistryAccess access = TextUtil.registryAccess();
		if (access == null) {
			return; // try again once in a world
		}
		cacheLoaded = true;
		Path file = cacheFile();
		if (!Files.isRegularFile(file)) {
			return;
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
				ItemStack.CODEC.parse(access.createSerializationContext(JsonOps.INSTANCE), entry.getValue()).result().ifPresent(stack -> {
					learned.put(entry.getKey(), stack);
					learnedJson.put(entry.getKey(), entry.getValue().toString());
				});
			}
		} catch (Exception e) {
			SkyCasino.LOGGER.warn("[JerryRoulette] could not read icon cache", e);
		}
	}

	private static void saveCache() {
		JsonObject root = new JsonObject();
		for (Map.Entry<String, String> entry : learnedJson.entrySet()) {
			root.add(entry.getKey(), JsonParser.parseString(entry.getValue()));
		}
		try {
			Files.createDirectories(dir());
			try (Writer writer = Files.newBufferedWriter(cacheFile(), StandardCharsets.UTF_8)) {
				GSON.toJson(root, writer);
			}
		} catch (IOException e) {
			SkyCasino.LOGGER.warn("[JerryRoulette] could not save icon cache", e);
		}
	}

	private static @Nullable String encode(ItemStack stack) {
		RegistryAccess access = TextUtil.registryAccess();
		if (access == null) {
			return null;
		}
		return ItemStack.CODEC.encodeStart(access.createSerializationContext(JsonOps.INSTANCE), stack)
				.result().map(JsonElement::toString).orElse(null);
	}

	// ------------------------------------------------------------------ vanilla stand-ins

	private static ItemStack fallback(Reward reward) {
		Item item = switch (reward.kind()) {
			// Distinct within every box: purple 150k/300k, golden 500k/1M/10M.
			case COINS -> reward.amount() >= 1_000_000 ? Items.GOLD_BLOCK
					: reward.amount() == 300_000 ? Items.RAW_GOLD
					: reward.amount() >= 150_000 ? Items.GOLD_INGOT
					: Items.GOLD_NUGGET;
			case SKILL_XP -> switch (reward.subject()) {
				case "Farming" -> Items.GOLDEN_HOE;
				case "Foraging" -> Items.JUNGLE_SAPLING;
				default -> Items.STONE_PICKAXE;
			};
			case ITEM -> switch (reward.key()) {
				case "jerry_candy" -> Items.SUGAR;
				case "green_jerry_talisman" -> Items.EMERALD;
				case "jerry_chine_gun" -> Items.CROSSBOW;
				case "jerry_stone" -> Items.STONE;
				case "jerry_rune_iii" -> Items.END_CRYSTAL;
				case "jerry_3d_glasses" -> Items.SPYGLASS;
				default -> Items.CHEST;
			};
		};
		ItemStack stack = new ItemStack(item);
		if (reward.amount() >= 10_000_000) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		return stack;
	}
}
