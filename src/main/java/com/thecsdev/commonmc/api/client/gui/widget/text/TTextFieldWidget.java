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
import net.minecraft.client.gui.components.TextCursorUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE;
import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE_FOCUSED;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.IBEAM;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.NOT_ALLOWED;
import static org.lwjgl.sdl.SDLMouse.SDL_BUTTON_LEFT;
import static org.lwjgl.sdl.SDLScancode.*;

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
	// --------------------------------------------------
	private int  caret;     //utf-16 index of the caret
	private int  scrollX;   //horizontal text offset in gui pixels
	private long caretTime; //start time of the caret blink (ms)
	// ==================================================
	public TTextFieldWidget() {
		focusableProperty().set(true, TTextFieldWidget.class);
		this.text.addChangeListener((_, _, n) -> moveCaret(n, this.caret));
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
	// --------------------------------------------------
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

		//reserve one pixel at the right edge so the caret doesn't get clipped
		final var line     = FormattedCharSequence.forward(value, Style.EMPTY);
		final int caretX   = measureTextPrefix(font, value, this.caret);
		final int visibleW = viewport.width - 1;
		this.scrollX = Math.clamp(this.scrollX, 0, Math.max(0, font.width(line) - visibleW));
		if(caretX < this.scrollX) this.scrollX = caretX;
		else if(caretX - this.scrollX > visibleW) this.scrollX = caretX - visibleW;
		final int x = viewport.x - this.scrollX;

		//draw text and "typing caret"
		pencil.pushScissors(viewport.x, viewport.y, viewport.width, viewport.height);
		try {
			//text and placeholder
			if(value.isEmpty())
				gfx.text(font, this.placeholder.get(), viewport.x, y, 0x55FFFFFF, false);
			else gfx.text(font, line, x, y, 0xFFFFFFFF, false);

			//typing caret / text cursor
			if(isFocused() && TextCursorUtils.isCursorVisible(Util.getMillis() - this.caretTime))
				TextCursorUtils.extractInsertCursor(gfx, x + caretX, y, 0xFFFFFFFF, font.lineHeight);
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

		//place the caret before this element gains focus when clicked-on
		if(context.getInputType() == TInputContext.InputType.MOUSE_PRESS) {
			//check for mouse button and if explicitly hovered
			if(context.getMouseButton() != SDL_BUTTON_LEFT || !isHovered())
				return false;
			//move caret
			final var value = this.text.get();
			moveCaret(value, findCaretAt(value, context.getMouseX()));
			return true;
		}
		//do nothing if not focused or visible
		else if(!isFocused() || !isVisible()) return false;

		//handle input based on type
		final var    value = this.text.get();
		final String next;
		final int    nextCaret;
		switch(context.getInputType())
		{
			//handle textual character typing
			case CHAR_TYPE -> {
				final int codePoint = context.getCodePoint();
				if(!StringUtil.isAllowedChatCharacter(codePoint)) return false;
				final var typed = Character.toString(codePoint);
				next      = value.substring(0, this.caret) + typed + value.substring(this.caret);
				nextCaret = this.caret + typed.length();
			}
			//move the caret or remove one code point on either side of it
			case KEY_PRESS -> {
				final int key = context.getScanCode();
				switch(key) {
					case SDL_SCANCODE_LEFT, SDL_SCANCODE_RIGHT -> {
						moveCaret(value, Util.offsetByCodepoints(value, this.caret, key == SDL_SCANCODE_LEFT ? -1 : 1));
						return true;
					}
					case SDL_SCANCODE_HOME, SDL_SCANCODE_END -> {
						moveCaret(value, key == SDL_SCANCODE_HOME ? 0 : value.length());
						return true;
					}
					case SDL_SCANCODE_BACKSPACE, SDL_SCANCODE_DELETE -> {
						final int edge = Util.offsetByCodepoints(value, this.caret, key == SDL_SCANCODE_BACKSPACE ? -1 : 1);
						if(edge == this.caret) return true;
						nextCaret = Math.min(edge, this.caret);
						next = value.substring(0, nextCaret) + value.substring(Math.max(edge, this.caret));
					}
					default -> { return false; }
				}
			}
			default -> { return false; }
		}

		//update text value and return
		this.text.set(next, TTextFieldWidget.class);
		final var accepted = this.text.get();
		if(!value.equals(accepted)) {
			moveCaret(accepted, nextCaret);
			TGuiUtils.playGuiTypingSound();
		}
		return true;
	}
	// --------------------------------------------------
	protected final @Override void focusGainedCallback() { this.caretTime = Util.getMillis(); }
	// ==================================================
	/**
	 * Moves the caret to a UTF-16 index in the given text and restarts its blink.
	 * @param value The text in which to place the caret.
	 * @param index The desired UTF-16 index, clamped to the text's bounds.
	 * @apiNote The caret is kept outside surrogate pairs.
	 * @throws NullPointerException If the {@link NotNull} argument is {@code null}.
	 */
	private final void moveCaret(@NotNull String value, int index) throws NullPointerException
	{
		//not null requirement
		Objects.requireNonNull(value);
		//move
		index = Math.clamp(index, 0, value.length());
		if(index > 0 && index < value.length() && Character.isSurrogatePair(value.charAt(index - 1), value.charAt(index)))
			index--;
		//update values
		this.caret     = index;
		this.caretTime = Util.getMillis();
	}
	// --------------------------------------------------
	/**
	 * Returns the (UTF-16) caret position nearest to the given mouse X coordinate.
	 * @param value The text currently displayed in the field.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @throws NullPointerException If the {@link NotNull} argument is {@code null}.
	 */
	private final int findCaretAt(@NotNull String value, double mouseX) throws NullPointerException
	{
		//not null requirement
		Objects.requireNonNull(value);

		final double x = mouseX - getTextBounds().x + this.scrollX;
		if(x <= 0 || value.isEmpty()) return 0;

		final var font = this.font.get();
		final int left = font.getSplitter().plainIndexAtWidth(value, (int) x, Style.EMPTY);
		if(left == value.length()) return left;

		final int    right  = value.offsetByCodePoints(left, 1);
		final double middle = (measureTextPrefix(font, value, left) + (double) measureTextPrefix(font, value, right)) / 2;
		return (x < middle) ? left : right;
	}
	// ==================================================
	/**
	 * Returns width of the text before a caret position using the same literal text as rendering.
	 * @param font The font used to draw the text.
	 * @param value The full text of the field.
	 * @param index The UTF-16 index at which to stop measuring.
	 * @throws NullPointerException If a {@link NotNull} argument is {@code null}.
	 */
	private static final int measureTextPrefix(@NotNull Font font, @NotNull String value, int index) throws NullPointerException {
		return font.width(FormattedCharSequence.forward(value.substring(0, index), Style.EMPTY));
	}
	// ==================================================
}
