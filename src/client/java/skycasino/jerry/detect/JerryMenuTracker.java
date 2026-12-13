package skycasino.jerry.detect;

import java.util.List;

import skycasino.core.SkyCasino;
import skycasino.jerry.anim.RouletteManager;
import skycasino.jerry.anim.RouletteSession;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.debug.CaptureRecorder;
import skycasino.jerry.icons.RewardIcons;
import skycasino.jerry.stats.OpeningHistory;
import skycasino.jerry.util.ItemUtil;
import skycasino.jerry.util.TextUtil;
import skycasino.jerry.reward.JerryBoxType;
import skycasino.jerry.reward.RewardParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Detects Jerry Box openings and reads Hypixel's result.
 * <p>
 * Real flow (from a capture on Hypixel): right-click → menu "Open a Jerry Box" with the box in slot 22
 * ("Green Jerry Box ... Click to open!") → click it → the box shows "It's rolling..." for ~1s → the reward arrives as
 * a "Click to claim!" item and/or the chat line " ☺ You claimed 20,000 coins from the Jerry Box!". Nothing depends on
 * slot numbers: the mod looks for those items wherever they are, and takes the result from whichever source comes first.
 * <p>
 * Automatic clicks (the user's choice) are tightly limited: only in a menu titled exactly "Open a Jerry Box", only for
 * the container that menu opened with, only on an item that is exactly a Jerry Box with "Click to open!" / a "Click to
 * claim!" result, only after the player's own right-click with a Jerry Box (one right-click = one box), at most one open
 * click (+1 retry if Hypixel ignored it) and one claim click per session.
 */
public final class JerryMenuTracker {
	private static final int RIGHT_CLICK_FRESH_TICKS = 100;
	private static final int OPEN_CLICK_DELAY_TICKS = 3;
	private static final int OPEN_RETRY_AFTER_TICKS = 60;
	private static final int NO_BUTTON_WARN_TICKS = 60;
	private static final int CLAIM_CLICK_DELAY_TICKS = 2;
	private static final int MENU_GONE_FAIL_TICKS = 60;

	private static int clientTick;
	private static @Nullable JerryBoxType rightClickBox;
	private static ItemStack rightClickStack = ItemStack.EMPTY;
	private static int rightClickTick = -10_000;
	private static boolean rightClickUsed = true;
	private static boolean automatedClick;

	private JerryMenuTracker() {
	}

	// ------------------------------------------------------------------ right-click

	/** Client-side use of an item. Remembers Jerry Box right-clicks; blocks new ones while a wheel is active. */
	public static InteractionResult onUse(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		JerryBoxType type = JerryBoxType.fromSkyblockId(ItemUtil.skyblockId(stack));
		if (type == null || !RouletteConfig.get().enabled) {
			return InteractionResult.PASS;
		}
		if (RouletteManager.blocksNewBoxes()) {
			// FAIL on the client means no packet is sent: the box is not opened while a wheel is still running.
			Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("§eFinish the current Jerry Box spin first"), false);
			return InteractionResult.FAIL;
		}
		rightClickBox = type;
		rightClickStack = stack.copyWithCount(1);
		rightClickTick = clientTick;
		rightClickUsed = false;
		return InteractionResult.PASS;
	}

	// ------------------------------------------------------------------ menu opened (from ClientPacketListenerMixin)

	public static void onOpenScreen(ClientboundOpenScreenPacket packet) {
		RouletteConfig config = RouletteConfig.get();
		if (!config.enabled || !RewardParser.isJerryMenuTitle(TextUtil.plain(packet.getTitle()))) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		boolean fresh = !rightClickUsed && clientTick - rightClickTick <= RIGHT_CLICK_FRESH_TICKS;
		JerryBoxType type = fresh ? rightClickBox : null;
		ItemStack boxStack = fresh ? rightClickStack : ItemStack.EMPTY;
		if (type == null && mc.player != null) {
			ItemStack held = mc.player.getMainHandItem();
			type = JerryBoxType.fromSkyblockId(ItemUtil.skyblockId(held));
			if (type != null) {
				boxStack = held.copyWithCount(1);
			}
		}
		if (type != null && !config.isBoxEnabled(type)) {
			log(type.displayName() + " is disabled in settings; leaving the menu alone");
			return;
		}
		rightClickUsed = true;
		RouletteSession.Mode mode = config.autoClick && fresh ? RouletteSession.Mode.AUTO : RouletteSession.Mode.MANUAL;
		RouletteSession session = RouletteManager.create(mode, type, packet.getContainerId(), boxStack);
		session.menuOpenedTick = clientTick;
		log("session #" + session.id + " created: mode=" + mode + " box=" + type + " container=" + packet.getContainerId()
				+ (fresh ? " (after right-click)" : " (no fresh right-click)"));
	}

	// ------------------------------------------------------------------ player's own clicks (from MultiPlayerGameModeMixin)

	/** Called before a click is processed, so the clicked slot still holds the item that was clicked. */
	public static void onContainerInput(int containerId, int slotIndex) {
		if (automatedClick) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || slotIndex < 0 || slotIndex >= mc.player.containerMenu.slots.size()) {
			return;
		}
		ItemStack clicked = mc.player.containerMenu.getSlot(slotIndex).getItem();
		boolean openButton = !clicked.isEmpty()
				&& RewardParser.isOpenButton(TextUtil.plain(clicked.getHoverName()), ItemUtil.plainLore(clicked));
		for (RouletteSession session : RouletteManager.sessions()) {
			if (session.containerId == containerId && openButton && !session.openClicked && !session.hasResult()) {
				session.openClicked = true;
				session.openClickTick = clientTick;
				log("session #" + session.id + ": player clicked the box (slot " + slotIndex + ")");
			}
		}
	}

	// ------------------------------------------------------------------ per tick

	public static void tick() {
		clientTick++;
		Minecraft mc = Minecraft.getInstance();
		for (RouletteSession session : RouletteManager.sessions()) {
			if (session.mode == RouletteSession.Mode.PREVIEW || session.isFinished()) {
				continue;
			}
			AbstractContainerMenu menu = openMenuFor(mc, session.containerId);
			if (menu == null) {
				if (!session.menuGone) {
					session.menuGone = true;
					session.menuGoneTick = clientTick;
					log("session #" + session.id + ": the menu closed" + (session.hasResult() ? "" : " (no result yet; waiting for the claim message)"));
				}
				if (!session.hasResult() && clientTick - session.menuGoneTick > MENU_GONE_FAIL_TICKS
						&& session.phase == RouletteSession.Phase.PENDING) {
					session.phase = RouletteSession.Phase.DONE; // never shown (e.g. manual menu closed without opening)
				}
				continue;
			}

			// Scan the menu's own slots (not the player inventory part) for the box, the rolling state and a result.
			int openSlot = -1;
			int resultSlot = -1;
			boolean rolling = false;
			RewardParser.Result found = null;
			ItemStack foundStack = ItemStack.EMPTY;
			for (Slot slot : menu.slots) {
				if (slot.container instanceof Inventory || !slot.hasItem()) {
					continue;
				}
				ItemStack stack = slot.getItem();
				String name = TextUtil.plain(stack.getHoverName());
				List<String> lore = ItemUtil.plainLore(stack);
				if (RewardParser.isOpenButton(name, lore)) {
					openSlot = slot.index;
				} else if (RewardParser.isRolling(name, lore)) {
					rolling = true;
				} else {
					RewardParser.Result r = RewardParser.parse(name, lore);
					if (r.status() != RewardParser.Status.NOT_A_RESULT) {
						found = r;
						resultSlot = slot.index;
						foundStack = stack;
					}
				}
				if (!session.hasResult()) {
					session.menuAppearances.add(appearance(stack));
				}
			}

			if (rolling && !session.rollingSeen) {
				session.rollingSeen = true;
				session.openClicked = true;
				log("session #" + session.id + ": Hypixel is rolling the box");
			}
			if (!session.hasResult() && found != null) {
				onResult(session, found, foundStack.copy(), "slot " + resultSlot);
			}
			if (!session.hasResult() && !session.rollingSeen) {
				maybeClickOpen(mc, session, menu, openSlot);
			}
			if (session.mode == RouletteSession.Mode.AUTO && resultSlot >= 0 && !session.claimClicked && session.claimConfirmed == null
					&& clientTick - session.resultTick >= CLAIM_CLICK_DELAY_TICKS) {
				click(mc, session.containerId, resultSlot);
				session.claimClicked = true;
				log("session #" + session.id + ": clicked 'Click to claim!' (slot " + resultSlot + ")");
			}
		}
	}

	private static void maybeClickOpen(Minecraft mc, RouletteSession session, AbstractContainerMenu menu, int openSlot) {
		if (session.mode != RouletteSession.Mode.AUTO) {
			return;
		}
		if (openSlot < 0) {
			if (!session.openClicked && !session.warnedNoButton && clientTick - session.menuOpenedTick >= NO_BUTTON_WARN_TICKS) {
				session.warnedNoButton = true;
				log("session #" + session.id + ": no 'Click to open!' Jerry Box found in the menu - not clicking anything");
			}
			return;
		}
		if (!session.openClicked) {
			if (clientTick - session.menuOpenedTick >= OPEN_CLICK_DELAY_TICKS) {
				String name = TextUtil.plain(menu.getSlot(openSlot).getItem().getHoverName());
				click(mc, session.containerId, openSlot);
				session.openClicked = true;
				session.openClickTick = clientTick;
				log("session #" + session.id + ": clicked \"" + name + "\" (slot " + openSlot + ") to open");
			}
		} else if (session.openRetries < 1 && clientTick - session.openClickTick >= OPEN_RETRY_AFTER_TICKS) {
			// Still showing "Click to open!" 3s later and never started rolling: Hypixel ignored the click, try once more.
			session.openRetries++;
			session.openClickTick = clientTick;
			click(mc, session.containerId, openSlot);
			log("session #" + session.id + ": box still says 'Click to open!' after 3s, retrying once (slot " + openSlot + ")");
		}
	}

	private static void onResult(RouletteSession session, RewardParser.Result result, ItemStack stack, String source) {
		session.result = result;
		session.resultStack = stack;
		session.resultTick = clientTick;
		session.resultKnownAt = RouletteManager.now();
		if (result.box() != null && result.box() != session.box() && session.phase.ordinal() <= RouletteSession.Phase.SPINNING.ordinal()) {
			// Hypixel's result names the box: it is authoritative over the right-click guess.
			session.setBox(result.box());
		}
		if (result.status() == RewardParser.Status.RECOGNIZED) {
			// Only learn an icon if the result item looks different from the menu's own items (box, rolling head, panes).
			if (!stack.isEmpty() && !session.menuAppearances.contains(appearance(stack))) {
				RewardIcons.remember(result.reward(), stack);
			}
			OpeningHistory.record(result.box(), result.reward());
			log("session #" + session.id + ": Hypixel result = " + result.reward().displayName() + " (from " + source + ")");
		} else {
			log("session #" + session.id + ": UNRECOGNISED result from " + source + " (" + result.reason() + "): " + result.lore());
		}
	}

	/**
	 * Hypixel's "You claimed ... from the Jerry Box!" chat line: the result itself if nothing was read yet (Hypixel may
	 * claim without showing a "Click to claim!" item), otherwise a cross-check of the result that was read.
	 */
	public static void onChatMessage(String plain) {
		if (RewardParser.claimedText(plain) == null) {
			return;
		}
		for (RouletteSession session : RouletteManager.sessions()) {
			if (session.mode == RouletteSession.Mode.PREVIEW || session.isFinished() || session.claimConfirmed != null) {
				continue;
			}
			if (session.reward() != null) {
				Boolean matches = RewardParser.claimMatches(plain, session.reward());
				session.claimConfirmed = Boolean.TRUE.equals(matches);
				log("session #" + session.id + (session.claimConfirmed ? ": claim message confirms " + session.reward().displayName()
						: ": WARNING claim message '" + plain.trim() + "' does not match " + session.reward().displayName()));
				return;
			}
			if (!session.hasResult() && session.box() != null && (session.openClicked || session.rollingSeen)) {
				RewardParser.Result result = RewardParser.parseClaim(session.box(), plain);
				if (result.status() != RewardParser.Status.NOT_A_RESULT) {
					onResult(session, result, ItemStack.EMPTY, "claim message");
					session.claimConfirmed = result.status() == RewardParser.Status.RECOGNIZED;
					session.claimClicked = true; // already claimed by Hypixel: never click again
					return;
				}
			}
		}
	}

	// ------------------------------------------------------------------ helpers

	/** Game log + the running capture log, so a capture shows what the mod decided next to what Hypixel sent. */
	private static void log(String message) {
		SkyCasino.LOGGER.info("[JerryRoulette] {}", message);
		CaptureRecorder.note(message);
	}

	/** What an item looks like (type + head texture), to tell reward icons apart from the menu's own items. */
	private static String appearance(ItemStack stack) {
		return ItemUtil.itemTypeId(stack) + "|" + stack.get(DataComponents.PROFILE);
	}

	public static RewardParser.Result parse(ItemStack stack) {
		if (stack.isEmpty()) {
			return RewardParser.parse("", List.of());
		}
		return RewardParser.parse(TextUtil.plain(stack.getHoverName()), ItemUtil.plainLore(stack));
	}

	private static @Nullable AbstractContainerMenu openMenuFor(Minecraft mc, int containerId) {
		if (mc.player == null) {
			return null;
		}
		AbstractContainerMenu menu = mc.player.containerMenu;
		if (menu.containerId != containerId || !(mc.gui.screen() instanceof AbstractContainerScreen<?> screen) || screen.getMenu() != menu) {
			return null;
		}
		return menu;
	}

	private static void click(Minecraft mc, int containerId, int slot) {
		if (mc.gameMode == null || mc.player == null) {
			return;
		}
		automatedClick = true;
		try {
			mc.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.PICKUP, mc.player);
		} finally {
			automatedClick = false;
		}
	}

	public static boolean isAutomatedClick() {
		return automatedClick;
	}

	/** The session owning this screen's menu, if it is a Jerry menu we're tracking. */
	public static @Nullable RouletteSession sessionForScreen(Screen screen) {
		if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
			return null;
		}
		int id = containerScreen.getMenu().containerId;
		for (RouletteSession session : RouletteManager.sessions()) {
			if (session.containerId == id && session.mode != RouletteSession.Mode.PREVIEW && !session.isFinished()) {
				return session;
			}
		}
		return null;
	}

	/**
	 * Whether a screen is a Jerry menu that must stay hidden under the wheel (not drawn, no input). MANUAL menus are
	 * visible until the player's own open click, and again after their wheel finishes so the player can claim.
	 */
	public static boolean isHiddenJerryScreen(Screen screen) {
		RouletteSession session = sessionForScreen(screen);
		if (session == null || RouletteManager.current() == null) {
			return false;
		}
		if (session.mode == RouletteSession.Mode.MANUAL) {
			return session.isReadyToDisplay() && session.phase.ordinal() < RouletteSession.Phase.CLOSING.ordinal();
		}
		return true;
	}

	/** Esc is only let through once the reward has been claimed or the session has given up. */
	public static boolean allowsEscape(Screen screen) {
		RouletteSession session = sessionForScreen(screen);
		if (session == null) {
			return true;
		}
		return session.claimClicked || session.phase == RouletteSession.Phase.FAILED
				|| session.phase.ordinal() >= RouletteSession.Phase.CLOSING.ordinal();
	}
}
