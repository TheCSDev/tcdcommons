package com.thecsdev.commonmc.mixin.events;

import com.mojang.brigadier.CommandDispatcher;
import com.thecsdev.commonmc.api.events.CommandEvent;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class MixinCommands
{
	// ==================================================
	@Inject(method = "registerVanillaCommands", at = @At("RETURN"))
	private static void onRegisterVanillaCommands(
			CommandDispatcher<CommandSourceStack> dispatcher,
			Commands.CommandSelection commandSelection,
			CommandBuildContext context,
			CallbackInfo ci)
	{
		CommandEvent.INIT_COMMANDS.invoker().invoke(dispatcher, context, commandSelection);
	}
	// ==================================================
}
