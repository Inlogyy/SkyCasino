package skycasino.mixin;

import skycasino.jerry.detect.JerryMenuTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips drawing the "Open a Jerry Box" menu while the wheel covers it, so Hypixel's own animation and result can't be
 * seen underneath. Fabric's afterExtract event still fires, which is where the wheel is drawn.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
	private void jerryroulette$hideJerryMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		if (JerryMenuTracker.isHiddenJerryScreen((Screen) (Object) this)) {
			ci.cancel();
		}
	}
}
