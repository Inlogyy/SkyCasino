package skycasino.mixin;

import skycasino.jerry.debug.CaptureRecorder;
import skycasino.jerry.detect.JerryMenuTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Observes incoming packets. All injections are at RETURN, so they only run on the main thread after vanilla has
 * handled the packet (the network-thread pass exits early via an exception and never reaches RETURN).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(method = "handleOpenScreen", at = @At("RETURN"))
	private void jerryroulette$onOpenScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
		CaptureRecorder.onOpenScreen(packet);
		JerryMenuTracker.onOpenScreen(packet);
	}

	@Inject(method = "handleContainerContent", at = @At("RETURN"))
	private void jerryroulette$onContainerContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
		CaptureRecorder.onContainerContent(packet);
	}

	@Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
	private void jerryroulette$onContainerSetSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
		CaptureRecorder.onContainerSetSlot(packet);
	}

	@Inject(method = "handleSetPlayerInventory", at = @At("RETURN"))
	private void jerryroulette$onSetPlayerInventory(ClientboundSetPlayerInventoryPacket packet, CallbackInfo ci) {
		CaptureRecorder.onSetPlayerInventory(packet);
	}

	@Inject(method = "handleContainerClose", at = @At("RETURN"))
	private void jerryroulette$onContainerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
		CaptureRecorder.onContainerClose(packet);
	}

	@Inject(method = "setTitleText", at = @At("RETURN"))
	private void jerryroulette$onTitle(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
		CaptureRecorder.onTitlePacket("TITLE", packet.text());
	}

	@Inject(method = "setSubtitleText", at = @At("RETURN"))
	private void jerryroulette$onSubtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
		CaptureRecorder.onTitlePacket("SUBTITLE", packet.text());
	}

	@Inject(method = "setActionBarText", at = @At("RETURN"))
	private void jerryroulette$onActionBar(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
		CaptureRecorder.onTitlePacket("ACTION_BAR_PACKET", packet.text());
	}

	@Inject(method = "handleSoundEvent", at = @At("RETURN"))
	private void jerryroulette$onSound(ClientboundSoundPacket packet, CallbackInfo ci) {
		CaptureRecorder.onSound(packet);
	}
}
