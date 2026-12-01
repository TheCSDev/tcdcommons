package com.thecsdev.commonmc.api.client.gui.widget.text;

import com.thecsdev.common.math.Bounds2i;
import com.thecsdev.common.properties.NotNullProperty;
import com.thecsdev.commonmc.api.client.gui.TElement;
import com.thecsdev.commonmc.api.client.gui.render.TGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;

import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE;

/**
 * A single-line text input widget.
 */
@Environment(EnvType.CLIENT)
public final class TTextFieldWidget extends TElement
{
	// ==================================================
	private static final int TEXT_PADDING = 4;
	// --------------------------------------------------
	private final NotNullProperty<Font>      font        = new NotNullProperty<>(Minecraft.getInstance().font);
	private final NotNullProperty<Component> placeholder = new NotNullProperty<>(Component.empty());
	private final NotNullProperty<String>    text        = new NotNullProperty<>("");
	// ==================================================
	/**
	 * The {@link NotNullProperty} holding the text displayed in this field.
	 */
	public final NotNullProperty<String> textProperty() { return this.text; }

	/**
	 * The {@link NotNullProperty} holding the {@link Font} used to render text.
	 */
	public final NotNullProperty<Font> fontProperty() { return this.font; }

	/**
	 * The {@link NotNullProperty} holding the placeholder shown when the field is empty.
	 */
	public final NotNullProperty<Component> placeholderProperty() { return this.placeholder; }
	// ==================================================
	/**
	 * Returns the bounds available for drawing the text and the placeholder.
	 * @apiNote Excludes this text field's border and {@link #TEXT_PADDING}.
	 */
	private final @NotNull Bounds2i getTextBounds() {
		final var bb = getBounds();
		return new Bounds2i(bb.x + TEXT_PADDING, bb.y + 1, Math.max(0, bb.width - TEXT_PADDING * 2), Math.max(0, bb.height - 2));
	}
	// ==================================================
	public final @Override void renderCallback(@NotNull TGuiGraphics pencil)
	{
		//draw background
		final var bb = getBounds();
		pencil.fillColor(bb.x, bb.y, bb.width, bb.height, 0xFF000000);
		pencil.drawOutlineIn(bb.x, bb.y, bb.width, bb.height, COLOR_OUTLINE);

		//prerequisites
		final var viewport = getTextBounds();
		if(viewport.width <= 0 || viewport.height <= 0) return;
		final var gfx   = pencil.getNative();
		final var font  = this.font.get();
		final var value = this.text.get();
		final int y     = viewport.y + (viewport.height - font.lineHeight) / 2;

		//draw text
		pencil.pushScissors(viewport.x, viewport.y, viewport.width, viewport.height);
		try {
			if(value.isEmpty())
				gfx.text(font, this.placeholder.get(), viewport.x, y, 0x55FFFFFF, false);
			else gfx.text(font, FormattedCharSequence.forward(value, Style.EMPTY), viewport.x, y, 0xFFFFFFFF, false);
		}
		finally { pencil.popScissors(); }
	}
	// ==================================================
}
