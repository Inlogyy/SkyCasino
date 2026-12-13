package skycasino.mixin;

import skycasino.jerry.debug.CaptureRecorder;
import skycasino.jerry.detect.JerryMenuTracker;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes container clicks: the player's own (manual mode opening) and the mod's automated ones (for the log). */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "handleContainerInput", at = @At("HEAD"))
	private void jerryroulette$onContainerInput(int containerId, int slotNum, int buttonNum, ContainerInput input, Player player, CallbackInfo ci) {
		CaptureRecorder.onPlayerClick(containerId, slotNum, buttonNum, input, player, JerryMenuTracker.isAutomatedClick());
		JerryMenuTracker.onContainerInput(containerId, slotNum);
	}
}
