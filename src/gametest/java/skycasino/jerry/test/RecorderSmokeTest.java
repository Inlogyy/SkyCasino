package skycasino.jerry.test;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import skycasino.core.SkyCasino;
import skycasino.jerry.config.RouletteConfig;
import skycasino.jerry.debug.CaptureRecorder;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Smoke test for the capture recorder: fakes a Jerry Box right-click and an "Open a Jerry Box" menu in singleplayer,
 * then checks every mixin hook fired and the log was written. Nothing here resembles Hypixel's real data.
 */
public class RecorderSmokeTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		SimpleContainer menu = new SimpleContainer(54);
		// This test only checks the passive recorder; keep the wheel (and its auto-clicks) out of it.
		context.runOnClient(mc -> RouletteConfig.get().enabled = false);

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();

			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				player.getInventory().setItem(0, fakeItem(Items.PLAYER_HEAD, "Green Jerry Box", "JERRY_BOX_GREEN"));
				player.getInventory().setSelectedSlot(0);
			});
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(5);

			// Right-click at the sky so nothing gets placed.
			context.getInput().lookAt(0, -90);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(5);

			singleplayer.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				menu.setItem(24, fakeItem(Items.CHEST, "Open!", null));
				player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.sixRows(id, inventory, menu),
						Component.literal("Open a Jerry Box")));
			});
			context.waitForScreen(ContainerScreen.class);

			// Fake "animation" in slot 24 so SET_SLOT packets get recorded.
			for (int i = 0; i < 4; i++) {
				int frame = i;
				singleplayer.getServer().runOnServer(server -> menu.setItem(24, frame % 2 == 0
						? fakeItem(Items.GOLD_NUGGET, "Fake Coins", null)
						: fakeItem(Items.EXPERIENCE_BOTTLE, "Fake XP", null)));
				context.waitTicks(4);
			}
			context.takeScreenshot("recorder-fake-jerry-menu");

			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(mc -> !CaptureRecorder.isActive(), 20 * 20);
		}

		context.runOnClient(mc -> RouletteConfig.get().enabled = true);
		verifyCaptureLog();
	}

	private static ItemStack fakeItem(net.minecraft.world.item.Item item, String name, String skyblockId) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(ChatFormatting.GREEN));
		if (skyblockId != null) {
			CompoundTag tag = new CompoundTag();
			tag.putString("id", skyblockId);
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
		return stack;
	}

	private static void verifyCaptureLog() {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve(SkyCasino.MOD_ID).resolve("captures");
		try (Stream<Path> files = Files.list(dir)) {
			Path newest = files.max(Path::compareTo).orElseThrow(() -> new AssertionError("no capture file written"));
			String log = Files.readString(newest, StandardCharsets.UTF_8);
			for (String expected : List.of("Jerry Box detected", "skyblock id : JERRY_BOX_GREEN", "OPEN_SCREEN",
					"(JERRY MENU)", "CONTAINER_CONTENT", "SET_SLOT", "Fake XP", "CLIENT_SCREEN_REMOVED", "CAPTURE STOPPED")) {
				if (!log.contains(expected)) {
					throw new AssertionError("capture log " + newest.getFileName() + " is missing: " + expected);
				}
			}
			SkyCasino.LOGGER.info("RecorderSmokeTest: capture log verified ({} bytes): {}", log.length(), newest.toAbsolutePath());
		} catch (IOException e) {
			throw new AssertionError("could not read capture log", e);
		}
	}
}
