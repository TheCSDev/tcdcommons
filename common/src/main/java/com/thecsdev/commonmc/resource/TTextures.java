package com.thecsdev.commonmc.resource;

import com.thecsdev.commonmc.TCDCommons;
import com.thecsdev.commonmc.api.client.gui.misc.TTextureElement;
import net.minecraft.resources.ResourceLocation;

import static com.thecsdev.commonmc.TCDCommons.MOD_ID;
import static net.minecraft.resources.ResourceLocation.fromNamespaceAndPath;

/**
 * {@link TCDCommons}'s {@link ResourceLocation}s for textures.
 * @see TTextureElement.Mode#TEXTURE
 */
public final class TTextures
{
	// ==================================================
	private TTextures() {}
	// ==================================================
	public static final ResourceLocation gui_ctxmenu() { return fromNamespaceAndPath(MOD_ID, "textures/gui/sprites/popup/ctxmenu.png"); }
	// ==================================================
}
