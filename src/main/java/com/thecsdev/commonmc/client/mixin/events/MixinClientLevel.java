package com.thecsdev.commonmc.client.mixin.events;

import com.thecsdev.commonmc.api.client.events.ClientEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class MixinClientLevel
{
	// ==================================================
	@Inject(method = "<init>", at = @At("RETURN"))
	private void onInit(CallbackInfo ci)
	{
		Minecraft.getInstance().execute(() ->
				ClientEvent.LEVEL_INIT.invoker().invoke((ClientLevel)(Object)this));
	}
	// ==================================================
}
