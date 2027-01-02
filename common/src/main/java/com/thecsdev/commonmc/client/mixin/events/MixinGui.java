package com.thecsdev.commonmc.client.mixin.events;

import com.thecsdev.commonmc.api.client.gui.screen.TScreenWrapper;
import com.thecsdev.commonmc.api.client.registry.TClientRegistries;
import com.thecsdev.commonmc.client.mixin.hooks.AccessorScreen;
import net.minecraft.CrashReport;
import net.minecraft.ReportedException;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixins for the game's HUD (heads-up display).
 */
@Mixin(Gui.class)
public abstract class MixinGui
{
	// ==================================================
	private @Final @Shadow Minecraft minecraft;
	// ==================================================
	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void onPreRender(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci)
	{
		//cancel HUD rendering if a currently opened t-screen does not allow this
		if(this.minecraft.screen instanceof TScreenWrapper<?> tsw && !tsw.isAllowingInGameHud())
			ci.cancel();
	}
	// --------------------------------------------------
	@Inject(method = "render", at = @At("RETURN"))
	private void onPostRender(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci)
	{
		//render in-game-hud screens
		if(TClientRegistries.HUD_SCREEN.size() > 0)
		{
			//prepare variables for rendering
			final var currentScreen = minecraft.screen;
			final var clientWindow  = minecraft.getWindow();
			final var mouse         = minecraft.mouseHandler;
			final int windowW       = clientWindow.getGuiScaledWidth();
			final int windowH       = clientWindow.getGuiScaledHeight();
			final int mouseX        = (int) mouse.getScaledXPos(clientWindow);
		    final int mouseY        = (int) mouse.getScaledYPos(clientWindow);

			//iterate hud screens and render them
			for(final var hudScreen : TClientRegistries.HUD_SCREEN)
				try {
					//do not render current screen
					if(hudScreen == currentScreen) continue;
					//skip screens that belong to a different client (uninitialized screens have a null client)
					final var hudScreenClient = ((AccessorScreen)hudScreen).getMinecraft();
					if(hudScreenClient != null && hudScreenClient != this.minecraft)
						continue;
					//(re/)initialize screens whenever necessary
					if(hudScreenClient != this.minecraft || hudScreen.width != windowW || hudScreen.height != windowH)
						hudScreen.init(this.minecraft, windowW, windowH);
					//render the screen onto the in-game-hud
					hudScreen.render(guiGraphics, mouseX, mouseY, deltaTracker.getGameTimeDeltaPartialTick(false));
					//note: ticking screens is not done here, to avoid weird visual bugs
				}
				catch(Exception exc) {
					//hold modded screens accountable for any exceptions they throw
					final var hudScreenId = TClientRegistries.HUD_SCREEN.getKey(hudScreen);
					final var report = CrashReport.forThrowable(exc, "Rendering HUD Screen ID " + hudScreenId);
					throw new ReportedException(report);
				}
		}
	}
	// ==================================================
}
