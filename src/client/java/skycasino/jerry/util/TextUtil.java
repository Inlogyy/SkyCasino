package skycasino.jerry.util;

import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.jspecify.annotations.Nullable;

/**
 * Text helpers: plain text, legacy "§" formatted text (the format SkyBlock mods conventionally match against),
 * and raw JSON for exact dumps.
 */
public final class TextUtil {
	private static final Map<String, Character> COLOR_CODES = Map.ofEntries(
			Map.entry("black", '0'), Map.entry("dark_blue", '1'), Map.entry("dark_green", '2'),
			Map.entry("dark_aqua", '3'), Map.entry("dark_red", '4'), Map.entry("dark_purple", '5'),
			Map.entry("gold", '6'), Map.entry("gray", '7'), Map.entry("dark_gray", '8'),
			Map.entry("blue", '9'), Map.entry("green", 'a'), Map.entry("aqua", 'b'),
			Map.entry("red", 'c'), Map.entry("light_purple", 'd'), Map.entry("yellow", 'e'),
			Map.entry("white", 'f'));

	private TextUtil() {
	}

	/** Plain text with all formatting removed, including any literal "§x" codes embedded in the text. */
	public static String plain(@Nullable Component component) {
		if (component == null) {
			return "";
		}
		return stripCodes(component.getString());
	}

	public static String stripCodes(String text) {
		return text.replaceAll("§.", "");
	}

	/** Renders a component as a legacy formatted string, e.g. "§6§lJERRY BOX!§r§7 text". */
	public static String legacy(@Nullable Component component) {
		if (component == null) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		String[] last = {""};
		component.visit((style, text) -> {
			if (!text.isEmpty()) {
				String codes = codes(style);
				if (!codes.equals(last[0])) {
					sb.append("§r").append(codes);
					last[0] = codes;
				}
				sb.append(text);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return sb.toString();
	}

	private static String codes(Style style) {
		StringBuilder sb = new StringBuilder();
		TextColor color = style.getColor();
		if (color != null) {
			String name = color.serialize();
			Character code = COLOR_CODES.get(name);
			if (code != null) {
				sb.append('§').append(code);
			} else {
				sb.append("§{").append(name).append('}');
			}
		}
		if (style.isObfuscated()) {
			sb.append("§k");
		}
		if (style.isBold()) {
			sb.append("§l");
		}
		if (style.isStrikethrough()) {
			sb.append("§m");
		}
		if (style.isUnderlined()) {
			sb.append("§n");
		}
		if (style.isItalic()) {
			sb.append("§o");
		}
		return sb.toString();
	}

	public static String json(@Nullable Component component) {
		if (component == null) {
			return "null";
		}
		RegistryAccess access = registryAccess();
		if (access == null) {
			return "<no registry access>";
		}
		return ComponentSerialization.CODEC.encodeStart(access.createSerializationContext(JsonOps.INSTANCE), component)
				.result()
				.map(JsonElement::toString)
				.orElse("<unencodable>");
	}

	public static @Nullable RegistryAccess registryAccess() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) {
			return mc.level.registryAccess();
		}
		if (mc.getConnection() != null) {
			return mc.getConnection().registryAccess();
		}
		return null;
	}
}
