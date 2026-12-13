package skycasino.jerry.debug;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import skycasino.core.SkyCasino;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.util.ItemUtil;
import skycasino.jerry.util.TextUtil;
import skycasino.jerry.reward.RewardParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Passive diagnostic recorder. It never clicks, never sends packets and never changes what the player sees
 * (apart from two chat notices). It writes a timestamped log of everything the server sends around a
 * Jerry Box opening, so reward detection can be built from real data instead of guesses.
 */
public final class CaptureRecorder {
	private static final long IDLE_STOP_NANOS = 12_000_000_000L;
	private static final long HARD_CAP_NANOS = 300_000_000_000L;
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	private static BufferedWriter out;
	private static Path file;
	private static long startNanos;
	private static long lastRelevantNanos;
	private static boolean manual;
	private static int eventCount;

	private static final Set<Integer> jerryContainers = new HashSet<>();
	private static final Map<String, Integer> seenItems = new HashMap<>();
	private static final Map<Long, String> lastSlotJson = new HashMap<>();
	private static Screen lastInitScreen;

	private CaptureRecorder() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());

		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide()) {
				onUse("USE_ITEM", player, hand);
			}
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) {
				onUse("USE_ITEM_ON_BLOCK", player, hand);
			}
			return InteractionResult.PASS;
		});

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (isActive()) {
				event(overlay ? "SYSTEM_MESSAGE_OVERLAY (action bar)" : "SYSTEM_MESSAGE (chat)");
				componentLines(message);
			}
			return true;
		});

		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen == lastInitScreen) {
				return; // re-init due to window resize
			}
			lastInitScreen = screen;
			if (isActive()) {
				event("CLIENT_SCREEN_OPENED " + screen.getClass().getSimpleName() + " title=\"" + TextUtil.legacy(screen.getTitle()) + "\"");
			}
			ScreenEvents.remove(screen).register(removed -> {
				if (isActive()) {
					event("CLIENT_SCREEN_REMOVED " + removed.getClass().getSimpleName());
				}
			});
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (isActive()) {
				stop("disconnected");
			}
		});
	}

	public static boolean isActive() {
		return out != null;
	}

	// ------------------------------------------------------------------ triggers

	private static boolean isJerryLike(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		String id = ItemUtil.skyblockId(stack);
		if (id != null && id.toUpperCase(Locale.ROOT).contains("JERRY_BOX")) {
			return true;
		}
		return TextUtil.plain(stack.getHoverName()).toLowerCase(Locale.ROOT).contains("jerry box");
	}

	private static void onUse(String kind, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean jerry = isJerryLike(stack);
		if (jerry) {
			start("right-click with " + TextUtil.plain(stack.getHoverName()), false);
			lastRelevantNanos = System.nanoTime();
		}
		if (isActive()) {
			event(kind + " hand=" + hand + " selectedSlot=" + player.getInventory().getSelectedSlot()
					+ (jerry ? " (Jerry Box detected)" : ""));
			itemLines("held", stack, true);
		}
	}

	// ------------------------------------------------------------------ packet hooks (called from mixins, main thread)

	public static void onOpenScreen(ClientboundOpenScreenPacket packet) {
		String title = TextUtil.plain(packet.getTitle());
		boolean jerry = RewardParser.isJerryMenuTitle(title);
		if (jerry) {
			start("screen opened: " + title, false);
			jerryContainers.add(packet.getContainerId());
			lastRelevantNanos = System.nanoTime();
		}
		if (!isActive()) {
			return;
		}
		event("OPEN_SCREEN containerId=" + packet.getContainerId()
				+ " menuType=" + BuiltInRegistries.MENU.getKey(packet.getType())
				+ (jerry ? " (JERRY MENU)" : ""));
		line("title plain : " + title);
		line("title legacy: " + TextUtil.legacy(packet.getTitle()));
		line("title json  : " + TextUtil.json(packet.getTitle()));
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			itemLines("main hand at open", mc.player.getMainHandItem(), true);
		}
	}

	public static void onContainerContent(ClientboundContainerSetContentPacket packet) {
		if (!isActive()) {
			return;
		}
		int id = packet.containerId();
		boolean jerry = jerryContainers.contains(id);
		if (jerry) {
			lastRelevantNanos = System.nanoTime();
		}
		List<ItemStack> items = packet.items();
		event("CONTAINER_CONTENT containerId=" + id + " stateId=" + packet.stateId() + " slots=" + items.size()
				+ (jerry ? " (JERRY MENU)" : id == 0 ? " (player inventory)" : ""));
		for (int slot = 0; slot < items.size(); slot++) {
			ItemStack stack = items.get(slot);
			lastSlotJson.put(slotKey(id, slot), ItemUtil.json(stack));
			if (!stack.isEmpty()) {
				slotLines(slot, stack);
			}
		}
		if (!packet.carriedItem().isEmpty()) {
			itemLines("carried", packet.carriedItem(), false);
		}
	}

	public static void onContainerSetSlot(ClientboundContainerSetSlotPacket packet) {
		if (!isActive()) {
			return;
		}
		int id = packet.getContainerId();
		int slot = packet.getSlot();
		ItemStack stack = packet.getItem();
		boolean jerry = jerryContainers.contains(id);
		if (jerry) {
			lastRelevantNanos = System.nanoTime();
		}
		String json = ItemUtil.json(stack);
		String previous = lastSlotJson.put(slotKey(id, slot), json);
		String header = "SET_SLOT containerId=" + id + " slot=" + slot + " stateId=" + packet.getStateId()
				+ (jerry ? " (JERRY MENU)" : id == 0 ? " (player inventory)" : "");
		if (json.equals(previous)) {
			event(header + " -> unchanged: " + shortName(stack));
			return;
		}
		event(header);
		slotLines(slot, stack);
	}

	public static void onSetPlayerInventory(ClientboundSetPlayerInventoryPacket packet) {
		if (!isActive()) {
			return;
		}
		event("SET_PLAYER_INVENTORY slot=" + packet.slot());
		slotLines(packet.slot(), packet.contents());
	}

	public static void onContainerClose(ClientboundContainerClosePacket packet) {
		if (!isActive()) {
			return;
		}
		if (jerryContainers.contains(packet.getContainerId())) {
			lastRelevantNanos = System.nanoTime();
		}
		event("SERVER_CLOSED_CONTAINER containerId=" + packet.getContainerId());
	}

	public static void onTitlePacket(String kind, Component text) {
		if (!isActive()) {
			return;
		}
		event(kind);
		componentLines(text);
	}

	public static void onSound(ClientboundSoundPacket packet) {
		if (!isActive()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		String distance = "?";
		if (mc.player != null) {
			distance = String.format(Locale.ROOT, "%.1f",
					Math.sqrt(mc.player.distanceToSqr(packet.getX(), packet.getY(), packet.getZ())));
		}
		event(String.format(Locale.ROOT, "SOUND %s source=%s volume=%.2f pitch=%.3f distance=%s",
				packet.getSound().value().location(), packet.getSource(), packet.getVolume(), packet.getPitch(), distance));
	}

	public static void onPlayerClick(int containerId, int slot, int button, ContainerInput input, Player player, boolean automated) {
		if (!isActive()) {
			return;
		}
		if (jerryContainers.contains(containerId)) {
			lastRelevantNanos = System.nanoTime();
		}
		event((automated ? "MOD_AUTO_CLICK" : "PLAYER_CLICK") + " containerId=" + containerId + " slot=" + slot + " button=" + button
				+ " input=" + input + (jerryContainers.contains(containerId) ? " (JERRY MENU)" : ""));
		if (slot >= 0 && slot < player.containerMenu.slots.size()) {
			line("clicked item: " + shortName(player.containerMenu.getSlot(slot).getItem()));
		}
	}

	// ------------------------------------------------------------------ lifecycle

	public static void startManual() {
		if (isActive()) {
			manual = true;
			event("MANUAL capture requested (capture already running; will now only stop manually)");
			return;
		}
		start("manual /skycasino capture start", true);
	}

	public static void stopManual() {
		if (isActive()) {
			stop("manual stop");
		}
	}

	public static String status() {
		if (!isActive()) {
			return "not recording";
		}
		return "recording to " + file.getFileName() + " (" + eventCount + " events"
				+ (manual ? ", manual" : ", auto-stops after 12s idle") + ")";
	}

	/** Records one of the mod's own decisions (session created, result parsed, ...) into a running capture. */
	public static void note(String text) {
		if (isActive()) {
			event("MOD " + text);
		}
	}

	private static void start(String reason, boolean isManual) {
		if (isActive()) {
			event("TRIGGER " + reason);
			return;
		}
		if (!isManual && !RouletteConfig.get().captureLogs) {
			return;
		}
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID).resolve("captures");
			Files.createDirectories(dir);
			file = dir.resolve("capture-" + LocalDateTime.now().format(FILE_TIME) + ".log");
			out = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
		} catch (IOException e) {
			SkyCasino.LOGGER.error("Could not start capture", e);
			out = null;
			return;
		}
		startNanos = System.nanoTime();
		lastRelevantNanos = startNanos;
		manual = isManual;
		eventCount = 0;
		jerryContainers.clear();
		seenItems.clear();
		lastSlotJson.clear();

		Minecraft mc = Minecraft.getInstance();
		ServerData server = mc.getCurrentServer();
		raw("JerryRoulette capture log");
		raw("started    : " + LocalDateTime.now());
		raw("reason     : " + reason);
		raw("minecraft  : " + SharedConstants.getCurrentVersion().name());
		raw("server     : " + (server == null ? "singleplayer/unknown" : server.ip));
		raw("Timestamps are milliseconds since capture start. Items are dumped in full the first time they appear");
		raw("(item #N NEW) and referenced by number afterwards.");
		raw("");
		sidebarSnapshot("SIDEBAR at start");
		if (mc.player != null && mc.player.containerMenu.containerId != 0) {
			event("NOTE a container is already open: containerId=" + mc.player.containerMenu.containerId);
		}
		notifyPlayer("§e[JerryRoulette] §fRecording capture: §7" + file.getFileName());
	}

	private static void stop(String reason) {
		if (!isActive()) {
			return;
		}
		sidebarSnapshot("SIDEBAR at end");
		event("CAPTURE STOPPED (" + reason + ")");
		try {
			out.close();
		} catch (IOException e) {
			SkyCasino.LOGGER.error("Could not close capture", e);
		}
		out = null;
		notifyPlayer("§e[JerryRoulette] §fCapture saved: §a" + file.getFileName() + " §7(" + eventCount + " events)");
		SkyCasino.LOGGER.info("Capture saved to {}", file.toAbsolutePath());
	}

	private static void tick() {
		if (!isActive()) {
			return;
		}
		long now = System.nanoTime();
		if (now - startNanos > HARD_CAP_NANOS) {
			stop("5 minute limit");
			return;
		}
		if (manual) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean jerryMenuOpen = mc.player != null && mc.gui.screen() != null
				&& jerryContainers.contains(mc.player.containerMenu.containerId);
		if (jerryMenuOpen) {
			lastRelevantNanos = now;
		} else if (now - lastRelevantNanos > IDLE_STOP_NANOS) {
			stop("12s after the Jerry menu closed");
		}
	}

	// ------------------------------------------------------------------ formatting

	private static void slotLines(int slot, ItemStack stack) {
		if (stack.isEmpty()) {
			line("[slot " + slot + "] EMPTY");
			return;
		}
		String json = ItemUtil.json(stack);
		Integer number = seenItems.get(json);
		if (number != null) {
			line("[slot " + slot + "] item #" + number + " (seen before): " + shortName(stack));
			return;
		}
		number = seenItems.size() + 1;
		seenItems.put(json, number);
		line("[slot " + slot + "] item #" + number + " NEW:");
		detailLines(stack, json);
	}

	private static void itemLines(String label, ItemStack stack, boolean alwaysFull) {
		if (stack.isEmpty()) {
			line(label + ": EMPTY");
			return;
		}
		String json = ItemUtil.json(stack);
		Integer number = seenItems.get(json);
		if (number != null && !alwaysFull) {
			line(label + ": item #" + number + " (seen before): " + shortName(stack));
			return;
		}
		if (number == null) {
			number = seenItems.size() + 1;
			seenItems.put(json, number);
		}
		line(label + ": item #" + number + ":");
		detailLines(stack, json);
	}

	private static void detailLines(ItemStack stack, String json) {
		line("    type        : " + ItemUtil.itemTypeId(stack) + " x" + stack.getCount());
		line("    name        : " + TextUtil.legacy(stack.getHoverName()));
		line("    skyblock id : " + ItemUtil.skyblockId(stack));
		CompoundTag custom = ItemUtil.customData(stack);
		line("    custom_data : " + (custom == null ? "none" : custom.toString()));
		List<Component> lore = ItemUtil.lore(stack);
		for (int i = 0; i < lore.size(); i++) {
			line("    lore[" + i + "]     : " + TextUtil.legacy(lore.get(i)));
		}
		line("    full json   : " + json);
	}

	private static String shortName(ItemStack stack) {
		if (stack.isEmpty()) {
			return "EMPTY";
		}
		String id = ItemUtil.skyblockId(stack);
		return "\"" + TextUtil.legacy(stack.getHoverName()) + "\" " + ItemUtil.itemTypeId(stack)
				+ " x" + stack.getCount() + (id != null ? " id=" + id : "");
	}

	private static void componentLines(Component component) {
		line("plain : " + TextUtil.plain(component));
		line("legacy: " + TextUtil.legacy(component));
		line("json  : " + TextUtil.json(component));
	}

	private static void sidebarSnapshot(String label) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return;
		}
		Scoreboard scoreboard = mc.level.getScoreboard();
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) {
			event(label + ": no sidebar");
			return;
		}
		event(label + ": " + TextUtil.legacy(objective.getDisplayName()));
		List<PlayerScoreEntry> entries = new ArrayList<>(scoreboard.listPlayerScores(objective));
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
		for (PlayerScoreEntry entry : entries) {
			if (entry.isHidden()) {
				continue;
			}
			PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
			line("    " + TextUtil.legacy(PlayerTeam.formatNameForTeam(team, entry.ownerName())));
		}
	}

	private static long slotKey(int containerId, int slot) {
		return ((long) containerId << 32) | (slot & 0xFFFFFFFFL);
	}

	private static void event(String text) {
		eventCount++;
		long ms = (System.nanoTime() - startNanos) / 1_000_000L;
		raw(String.format(Locale.ROOT, "[%7d ms] %s", ms, text));
	}

	private static void line(String text) {
		raw("             " + text);
	}

	private static void raw(String text) {
		if (out == null) {
			return;
		}
		try {
			out.write(text);
			out.newLine();
			out.flush();
		} catch (IOException e) {
			SkyCasino.LOGGER.error("Capture write failed", e);
		}
	}

	private static void notifyPlayer(String legacyText) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.gui.hud.getChat().addClientSystemMessage(Component.literal(legacyText));
		}
	}
}
