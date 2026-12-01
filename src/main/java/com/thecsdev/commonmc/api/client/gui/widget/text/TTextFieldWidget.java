package com.thecsdev.commonmc.api.client.gui.widget.text;

import com.thecsdev.common.math.Bounds2i;
import com.thecsdev.common.properties.NotNullProperty;
import com.thecsdev.commonmc.api.client.gui.TElement;
import com.thecsdev.commonmc.api.client.gui.render.TGuiGraphics;
import com.thecsdev.commonmc.api.client.gui.util.CursorType;
import com.thecsdev.commonmc.api.client.gui.util.TGuiUtils;
import com.thecsdev.commonmc.api.client.gui.util.TInputContext;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;
import org.jetbrains.annotations.NotNull;

import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE;
import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE_FOCUSED;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.IBEAM;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.NOT_ALLOWED;
import static org.lwjgl.sdl.SDLMouse.SDL_BUTTON_LEFT;
import static org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_BACKSPACE;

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
	public TTextFieldWidget() {
		focusableProperty().set(true, TTextFieldWidget.class);
	}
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
	public final @Override @NotNull CursorType getCursor() { return isFocusable() ? IBEAM : NOT_ALLOWED; }
	// --------------------------------------------------
	public final @Override void renderCallback(@NotNull TGuiGraphics pencil)
	{
		//draw background
		final var bb = getBounds();
		pencil.fillColor(bb.x, bb.y, bb.width, bb.height, 0xFF000000);
		pencil.drawOutlineIn(bb.x, bb.y, bb.width, bb.height, isHoveredOrFocused() ? COLOR_OUTLINE_FOCUSED : COLOR_OUTLINE);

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
	// --------------------------------------------------
	@SuppressWarnings("DataFlowIssue")
	public final @Override boolean inputCallback(
			TInputContext.@NotNull InputDiscoveryPhase phase,
			@NotNull TInputContext context)
	{
		//only handle the main phase, and only when focusable
		if(phase != TInputContext.InputDiscoveryPhase.MAIN || !isFocusable())
			return false;

		//return 'true' for mouse press, to capture focus
		if(context.getInputType() == TInputContext.InputType.MOUSE_PRESS)
			return context.getMouseButton() == SDL_BUTTON_LEFT && isHovered();
		//do nothing if not focused or visible
		else if(!isFocused() || !isVisible()) return false;

		//handle input based on type
		final var    value = this.text.get();
		final String next;
		switch(context.getInputType())
		{
			//handle textual character typing
			case CHAR_TYPE -> {
				final int codePoint = context.getCodePoint();
				if(!StringUtil.isAllowedChatCharacter(codePoint)) return false;
				next = value + Character.toString(codePoint);
			}
			//handle backspace key
			case KEY_PRESS -> {
				if(context.getScanCode() != SDL_SCANCODE_BACKSPACE) return false;
				if(value.isEmpty()) return true;
				next = value.substring(0, value.offsetByCodePoints(value.length(), -1));
			}
			default -> { return false; }
		}

		//update text value and return
		this.text.set(next, TTextFieldWidget.class);
		if(!value.equals(this.text.get())) TGuiUtils.playGuiTypingSound();
		return true;
	}
	// ==================================================
}
