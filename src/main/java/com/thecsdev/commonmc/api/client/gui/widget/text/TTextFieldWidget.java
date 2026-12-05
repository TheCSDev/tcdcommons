package com.thecsdev.commonmc.api.client.gui.widget.text;

import com.thecsdev.common.math.Bounds2i;
import com.thecsdev.common.properties.DoubleProperty;
import com.thecsdev.common.properties.IntegerProperty;
import com.thecsdev.common.properties.NotNullProperty;
import com.thecsdev.common.util.enumerations.CompassDirection;
import com.thecsdev.commonmc.api.client.gui.TElement;
import com.thecsdev.commonmc.api.client.gui.render.TGuiGraphics;
import com.thecsdev.commonmc.api.client.gui.util.CursorType;
import com.thecsdev.commonmc.api.client.gui.util.TGuiUtils;
import com.thecsdev.commonmc.api.client.gui.util.TInputContext;
import com.thecsdev.commonmc.api.client.gui.util.TMultiClickTracker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.IMEPreeditOverlay;
import net.minecraft.client.gui.components.TextCursorUtils;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.BreakIterator;
import java.util.Objects;

import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE;
import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE_FOCUSED;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.IBEAM;
import static com.thecsdev.commonmc.api.client.gui.util.CursorType.NOT_ALLOWED;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_SHIFT;
import static org.lwjgl.sdl.SDLMouse.SDL_BUTTON_LEFT;
import static org.lwjgl.sdl.SDLScancode.*;

/**
 * A single-line text input widget.
 */
@Environment(EnvType.CLIENT)
public final class TTextFieldWidget extends TElement
{
	// ==================================================
	private final NotNullProperty<Font>             font          = new NotNullProperty<>(Minecraft.getInstance().font);
	private final NotNullProperty<Component>        placeholder   = new NotNullProperty<>(Component.empty());
	private final NotNullProperty<String>           text          = new NotNullProperty<>("");
	private final IntegerProperty                   textPadding   = new IntegerProperty(4);
	private final DoubleProperty                    textScale     = new DoubleProperty(1d);
	private final NotNullProperty<CompassDirection> textAlignment = new NotNullProperty<>(CompassDirection.WEST);
	// --------------------------------------------------
	private int    caret;     //utf-16 index of the caret
	private int    anchor;    //utf-16 index of the fixed end of the selection
	private double scrollX;   //horizontal text offset in font units
	private long   caretTime; //start time of the caret blink (ms)
	// --------------------------------------------------
	private @Nullable IMEPreeditOverlay  imePreeditOverlay = null;
	private final     TMultiClickTracker clickTracker      = new TMultiClickTracker();
	private @Nullable TextRange          wordDragOrigin    = null; //initial double-click selection
	// ==================================================
	public TTextFieldWidget()
	{
		//configure this element
		focusableProperty().set(true, TTextFieldWidget.class);

		//configure properties
		this.text.addChangeListener((_, _, n) -> {
			this.wordDragOrigin = null;
			moveCaret(n, this.caret);
		});
		this.textPadding.addFilter(n -> Math.max(0, n), TTextFieldWidget.class);
		this.textScale.addFilter(n -> n.floatValue() > 0 && Float.isFinite(n.floatValue()) ? n : 1d, TTextFieldWidget.class);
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

	/**
	 * The text padding in in-game GUI units/pixels on the sides named by
	 * {@link #textAlignmentProperty()}. Centered axes have no text padding.
	 */
	public final IntegerProperty textPaddingProperty() { return this.textPadding; }

	/**
	 * The visual scale of the text, placeholder, selection, and caret.
	 */
	public final DoubleProperty textScaleProperty() { return this.textScale; }

	/**
	 * A {@link NotNullProperty} for the horizontal and vertical alignment of text.
	 */
	public final NotNullProperty<CompassDirection> textAlignmentProperty() { return this.textAlignment; }
	// --------------------------------------------------
	/**
	 * Returns the bounds available for drawing the text and the placeholder.
	 * @param alignment The alignment determining which sides receive padding.
	 * @apiNote Excludes this text field's border and {@link #textPaddingProperty()}.
	 */
	private final @NotNull Bounds2i getTextBounds(@NotNull CompassDirection alignment)
	{
		//border inset and directional padding
		final var bb      = getBounds();
		final int width   = Math.max(0, bb.width - 2);
		final int height  = Math.max(0, bb.height - 2);
		final int padding = this.textPadding.getI();
		final int padX    = alignment.isCenterX() ? 0 : Math.min(padding, width);
		final int padY    = alignment.isCenterY() ? 0 : Math.min(padding, height);
		return new Bounds2i(
				bb.x + 1 + (alignment.isLeft() ? padX : 0),
				bb.y + 1 + (alignment.isTop() ? padY : 0),
				width - padX, height - padY);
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
		final var alignment = this.textAlignment.get();
		final var viewport  = getTextBounds(alignment);
		if(viewport.width <= 0 || viewport.height <= 0) return;
		final var   gfx     = pencil.getNative();
		final var   font    = this.font.get();
		final var   value   = this.text.get();
		final float scale   = this.textScale.getF();

		//vertical text alignment
		final float spaceY = viewport.height - font.lineHeight * scale;
		final float y      = viewport.y + (alignment.isTop() ? 0 : alignment.isCenterY() ? spaceY / 2 : spaceY);

		//horizontal scrolling in font units, with room for the caret
		final var    line     = FormattedCharSequence.forward(value, Style.EMPTY);
		final int    textW    = font.width(line);
		final int    caretX   = measureTextPrefix(font, value, this.caret);
		final double visibleW = getVisibleTextWidth(viewport, scale);
		this.scrollX = Math.clamp(this.scrollX, 0, Math.max(0, textW - visibleW));
		if(caretX < this.scrollX)                 this.scrollX = caretX;
		else if(caretX - this.scrollX > visibleW) this.scrollX = caretX - visibleW;
		final float x = getTextOriginX(viewport, alignment, scale, textW);

		//draw text and "typing caret"
		pencil.pushScissors(viewport.x, viewport.y, viewport.width, viewport.height);
		final var matrix = pencil.getNativeMatrices();
		matrix.pushMatrix();
		try
		{
			//draw the placeholder at its own text origin
			if(value.isEmpty())
			{
				final var   placeholder  = this.placeholder.get();
				final float placeholderX = getAlignedTextX(viewport, alignment, font.width(placeholder) * scale, 0);
				matrix.pushMatrix();
				try {
					matrix.translate(placeholderX, y);
					matrix.scale(scale, scale);
					gfx.text(font, placeholder, 0, 0, 0x55FFFFFF, false);
				}
				finally { matrix.popMatrix(); }
			}

			//transform the matrix stack
			matrix.translate(x, y);
			matrix.scale(scale, scale);

			//text and highlight drawing
			if(!value.isEmpty())
			{
				//draw the text selection highlight
				if(isFocused() && this.anchor != this.caret) {
					final int anchorX = measureTextPrefix(font, value, this.anchor);
					gfx.fill(Math.min(anchorX, caretX), -1, Math.max(anchorX, caretX), font.lineHeight, 0xFF345989);
				}
				//draw the text
				gfx.text(font, line, 0, 0, 0xFFFFFFFF, false);
			}

			//typing caret / text cursor
			if(isFocused() && this.imePreeditOverlay == null && TextCursorUtils.isCursorVisible(Util.getMillis() - this.caretTime))
				TextCursorUtils.extractInsertCursor(gfx, caretX, 0, 0xFFFFFFFF, font.lineHeight);
		}
		finally {
			matrix.popMatrix();
			pencil.popScissors();
		}

		//position the IME preview at the typing caret
		final var screen = screenProperty().get();
		final var client = Minecraft.getInstance();
		if(screen == null || !screen.isOpen() || client.gui.overlay() != null || !isFocused())
			return; //do nothing in this case
		final int cursorX = Math.round(x + caretX * scale);
		final int cursorY = Math.round(y);
		if(this.imePreeditOverlay != null) {
			this.imePreeditOverlay.updateInputPosition(cursorX, cursorY);
			gfx.setPreeditOverlay(this.imePreeditOverlay);
		}
		else client.textInputManager().setTextInputArea(cursorX, cursorY,
				cursorX + Math.max(1, Math.round(scale)), cursorY + Math.max(1, Math.round((font.lineHeight + 1) * scale)));
	}
	// --------------------------------------------------
	@SuppressWarnings({"DataFlowIssue", "DuplicateExpressions"}) //intentional
	public final @Override boolean inputCallback(
			TInputContext.@NotNull InputDiscoveryPhase phase,
			@NotNull TInputContext context)
	{
		//only handle the main phase, and only when focusable
		if(phase != TInputContext.InputDiscoveryPhase.MAIN || !isFocusable())
			return false;

		//caret placement when clicking on this element
		if(context.getInputType() == TInputContext.InputType.MOUSE_PRESS)
		{
			//check for mouse button and if explicitly hovered
			if(!isHovered()) return false;
			else if(context.getMouseButton() != SDL_BUTTON_LEFT) {
				this.clickTracker.reset();
				return false;
			}

			//track the click sequence
			final boolean focused = isFocused();
			final boolean shift   = hasShiftModifier(context);
			if(!focused || shift) this.clickTracker.reset();
			if(!shift)
				this.clickTracker.recordClick(SDL_BUTTON_LEFT, context.getMouseX(), context.getMouseY());

			//line selection, word selection, and caret placement
			final var value = this.text.get();
			this.wordDragOrigin = null;
			if(this.clickTracker.isClickCount(3)) //triple-click selects everything
				selectAll(); //NOTE - if this element ever gains multiline capabilities, switch this with selecting entire line
			else if(this.clickTracker.isClickCount(2)) //double-click selects a single word
				this.wordDragOrigin = selectWordAt(context.getMouseX());
			else //other clicks just reposition the caret
				moveCaret(value, findCaretAt(value, context.getMouseX(), true), focused && shift);

			//done, event handled - return
			return true;
		}
		//do nothing if not focused or visible
		else if(!isFocused() || !isVisible()) return false;

		//handle input based on type
		final var    value = this.text.get();
		final int    start = Math.min(this.anchor, this.caret);
		final int    end   = Math.max(this.anchor, this.caret);
		final String next;
		final int    nextCaret;
		switch(context.getInputType())
		{
			//handle mouse dragging
			case MOUSE_DRAG ->
			{
				//only handle LMB
				if(context.getMouseButton() != SDL_BUTTON_LEFT)
					return false;
				//preserve multi-click selection during small mouse movements
				if(!this.clickTracker.isNearLastClick(context.getMouseX(), context.getMouseY()))
					this.clickTracker.reset();
				else if(this.clickTracker.isClickCount(2) || this.clickTracker.isClickCount(3))
					return true;
				//extend the text selection as the mouse drags
				if(this.wordDragOrigin != null)
					extendWordDrag(context.getMouseX(), this.wordDragOrigin);
				else moveCaret(value, findCaretAt(value, context.getMouseX(), true), true);
				return true;
			}
			//handle textual character typing
			case CHAR_TYPE ->
			{
				//obtain character code point
				final int codePoint = context.getCodePoint();
				//ignore invalid code points
				if(!StringUtil.isAllowedChatCharacter(codePoint)) return false;
				//input the character string
				final var typed = Character.toString(codePoint);
				next      = value.substring(0, start) + typed + value.substring(end);
				nextCaret = start + typed.length();
			}
			//handle keyboard input
			case KEY_PRESS ->
			{
				//prerequisites
				final int     key    = context.getScanCode();
				final boolean extend = hasShiftModifier(context); //for extending the selection
				final var     event  = new KeyEvent(key, context.getKeyCode(), context.getModifiers(), false);
				final boolean byWord = event.hasControlDown() && !event.hasAltDown(); //for word navigation and deletion

				//[Ctrl + A] selecting all
				if(event.isSelectAll()) {
					selectAll();
					return true;
				}
				//[Ctrl + C] to copy and [Ctrl + X] to cut
				else if(event.isCopy() || event.isCut()) {
					if(start == end) return true;
					Minecraft.getInstance().keyboardHandler.setClipboard(value.substring(start, end));
					if(event.isCopy()) return true;
					next      = value.substring(0, start) + value.substring(end);
					nextCaret = start;
					break;
				}
				//[Ctrl + V] to paste
				else if(event.isPaste()) {
					final var pasted = StringUtil.filterText(Minecraft.getInstance().keyboardHandler.getClipboard());
					if(pasted.isEmpty()) return true;
					next      = value.substring(0, start) + pasted + value.substring(end);
					nextCaret = start + pasted.length();
					break;
				}

				//handle input based on key
				switch(key)
				{
					//moving the caret left and right
					case SDL_SCANCODE_LEFT, SDL_SCANCODE_RIGHT ->
					{
						final boolean isLeft = (key == SDL_SCANCODE_LEFT);
						//[Ctrl + Left/Right] navigation + holding [Shift] to select
						if(byWord) {
							moveCaret(value, findWordStep(value, this.caret, isLeft), extend);
							return true;
						}
						//an unmodified arrow first collapses the selection toward that side
						final int index = !extend && start != end ? (isLeft ? start : end) :
								Util.offsetByCodepoints(value, this.caret, isLeft ? -1 : 1);
						moveCaret(value, index, extend);
						return true;
					}
					//moving the caret to the start and end of text
					case SDL_SCANCODE_HOME, SDL_SCANCODE_END -> {
						moveCaret(value, key == SDL_SCANCODE_HOME ? 0 : value.length(), extend);
						return true;
					}
					//handling backspace and delete keys
					case SDL_SCANCODE_BACKSPACE, SDL_SCANCODE_DELETE ->
					{
						//deleting selections of text
						if(start != end) {
							nextCaret = start;
							next = value.substring(0, start) + value.substring(end);
							break;
						}
						//delete a code point or word
						final boolean isLeft = (key == SDL_SCANCODE_BACKSPACE);
						final int     edge   = byWord ?
								findWordStep(value, this.caret, isLeft) :
								Util.offsetByCodepoints(value, this.caret, isLeft ? -1 : 1);
						if(edge == this.caret) return true;
						nextCaret = Math.min(edge, this.caret);
						next      = value.substring(0, nextCaret) + value.substring(Math.max(edge, this.caret));
					}
					//ignore all other keys
					default -> { return false; }
				}
			}
			//ignore all other input types
			default -> { return false; }
		}

		//update text
		this.text.set(next, TTextFieldWidget.class);

		//read back the stored text (property filters can change or reject the edit)
		final var newText = this.text.get();
		//move caret and play typing sound only when the stored text changes
		if(!value.equals(newText)) {
			moveCaret(newText, nextCaret);
			TGuiUtils.playGuiTypingSound();
		}
		//replacing a selection with identical text still clears the selection
		//if a filter rejected a different value, leave the selection alone
		else if(next.equals(value)) moveCaret(value, nextCaret);

		//return true - input was handled
		return true;
	}
	// --------------------------------------------------
	protected final @Override void focusGainedCallback() { this.caretTime = Util.getMillis(); }
	protected final @Override void focusLostCallback() {
		this.clickTracker.reset();
		this.wordDragOrigin = null;
	}
	protected final @Override void dragEndCallback() { this.wordDragOrigin = null; }
	// --------------------------------------------------
	public final @Override boolean imePreeditCallback(@Nullable PreeditEvent event)
	{
		//do nothing if not focusable or visible
		if(event != null && (!isFocusable() || !isVisible())) return false;

		//update IME preview, reset caret blink
		final var font = this.font.get();
		this.imePreeditOverlay = (event == null) ? null : new IMEPreeditOverlay(event, font, font.lineHeight + 1);
		this.caretTime         = Util.getMillis();

		//callback was handled; return true
		return true;
	}
	// ==================================================
	/**
	 * Moves the caret and collapses the selection at the new position.
	 * @see #moveCaret(String, int, boolean)
	 */
	@ApiStatus.Internal
	private final void moveCaret(@NotNull String value, int index) throws NullPointerException {
		moveCaret(value, index, false);
	}

	/**
	 * Moves the caret to a UTF-16 index in the given text and restarts its blink.
	 * @param value The text in which to place the caret.
	 * @param index The desired UTF-16 index, clamped to the text's bounds.
	 * @param extend Whether to keep the selection anchored at its original position.
	 * @apiNote The caret is kept outside surrogate pairs.
	 * @throws NullPointerException If the {@link NotNull} argument is {@code null}.
	 */
	@ApiStatus.Internal
	private final void moveCaret(@NotNull String value, int index, boolean extend) throws NullPointerException
	{
		//not null requirement
		Objects.requireNonNull(value);

		//move
		index = Math.clamp(index, 0, value.length());
		if(index > 0 && index < value.length() && Character.isSurrogatePair(value.charAt(index - 1), value.charAt(index)))
			index--;

		//update values
		this.caret      = index;
		this.caretTime  = Util.getMillis();
		if(!extend)
			this.anchor = index;
	}
	// --------------------------------------------------
	/**
	 * Returns the (UTF-16) caret position at the given mouse X coordinate.
	 * @param value The text currently displayed in the field.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @param nearest Whether to use the nearest glyph edge instead of the left edge.
	 * @throws NullPointerException If the {@link NotNull} argument is {@code null}.
	 */
	@ApiStatus.Internal
	private final int findCaretAt(@NotNull String value, double mouseX, boolean nearest) throws NullPointerException
	{
		//not null requirement
		Objects.requireNonNull(value);

		//mouse position relative to the start of the text, in font units
		final var   alignment = this.textAlignment.get();
		final var   font      = this.font.get();
		final float scale     = this.textScale.getF();
		final int   textW     = measureTextPrefix(font, value, value.length());
		final float originX   = getTextOriginX(getTextBounds(alignment), alignment, scale, textW);
		final double x = (mouseX - originX) / scale;
		if(x <= 0 || value.isEmpty()) return 0;

		//left edge of the clicked glyph, or the end of the text
		final int left = font.getSplitter().plainIndexAtWidth(value, (int) x, Style.EMPTY);
		if(!nearest || left == value.length()) return left;

		//nearest caret position for a click or drag
		final int    right  = value.offsetByCodePoints(left, 1);
		final double middle = (measureTextPrefix(font, value, left) + (double) measureTextPrefix(font, value, right)) / 2;
		return (x < middle) ? left : right;
	}
	// --------------------------------------------------
	/**
	 * Selects the entire {@link String} of text.
	 */
	@ApiStatus.Internal
	private final void selectAll() {
		final var value = this.text.get();
		moveCaret(value, 0);
		moveCaret(value, value.length(), true);
	}

	/**
	 * Selects the word, whitespace, or symbol at the given mouse position.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @return The selected range, or {@code null} if the text is empty.
	 */
	@ApiStatus.Internal
	private final @Nullable TextRange selectWordAt(double mouseX)
	{
		//do nothing if current text value is empty
		final var value = this.text.get();
		if(value.isEmpty()) return null;

		//a click at the end of the text targets its last code point
		int index = findCaretAt(value, mouseX, false);
		if(index == value.length()) index = value.offsetByCodePoints(index, -1);

		//selection from the start to the end of the range
		final var range = findWordRange(value, index);
		moveCaret(value, range.start());
		moveCaret(value, range.end(), true);
		return range;
	}
	// --------------------------------------------------
	/**
	 * Extends a double-click selection to the word or symbol under the mouse.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @param origin The range selected by the double-click.
	 */
	@ApiStatus.Internal
	private final void extendWordDrag(double mouseX, @NotNull TextRange origin)
	{
		//prerequisites
		final var value = this.text.get();
		final int index = findCaretAt(value, mouseX, false);

		//drag direction relative to the initial selection
		final boolean left = index < origin.start();
		final int edge;
		if(index >= origin.start() && index < origin.end())
			edge = origin.end();
		else if(index == value.length())
			edge = index;
		else {
			final var range = findWordRange(value, index);
			//stop before the whitespace when the mouse is between words
			if(StringUtil.isWhitespace(value.codePointAt(index)))
				edge = left ? range.end() : range.start();
			else edge = left ? range.start() : range.end();
		}

		//keep the initial range selected in either direction
		this.anchor = left ? origin.end() : origin.start();
		moveCaret(value, edge, true);
	}
	// --------------------------------------------------
	/**
	 * Returns the horizontal origin of the editable text in GUI coordinates.
	 * @param viewport The text bounds in GUI coordinates.
	 * @param alignment The text alignment.
	 * @param scale The text scale.
	 * @param textWidth The text width in font units.
	 */
	@ApiStatus.Internal
	private final float getTextOriginX(@NotNull Bounds2i viewport, @NotNull CompassDirection alignment, float scale, int textWidth)
	{
		//overflowing text scrolls instead of aligning
		if(textWidth > getVisibleTextWidth(viewport, scale))
			return (float) (viewport.x - this.scrollX * scale);
		return getAlignedTextX(viewport, alignment, textWidth * scale, scale);
	}
	// ==================================================
	/**
	 * Returns the visible width in font units, excluding the caret's width.
	 * @param viewport The text bounds in GUI coordinates.
	 * @param scale The text scale.
	 * @throws NullPointerException If a {@link NotNull} argument is {@code null}.
	 */
	@ApiStatus.Internal
	private static final double getVisibleTextWidth(@NotNull Bounds2i viewport, float scale) throws NullPointerException {
		return Math.max(0, viewport.width / (double) scale - 1);
	}

	/**
	 * Returns the horizontal origin of a line in the text viewport.
	 * @param viewport The text bounds in GUI coordinates.
	 * @param alignment The text alignment.
	 * @param width The scaled line width.
	 * @param rightReserve The space to leave for the caret, in GUI pixels.
	 * @throws NullPointerException If a {@link NotNull} argument is {@code null}.
	 */
	@ApiStatus.Internal
	private static final float getAlignedTextX(
			@NotNull Bounds2i viewport, @NotNull CompassDirection alignment, float width, float rightReserve)
			throws NullPointerException
	{
		final float space = viewport.width - width;
		if(alignment.isLeft() || space <= rightReserve) return viewport.x;
		return viewport.x + (alignment.isCenterX() ? Math.min(space / 2, space - rightReserve) : space - rightReserve);
	}
	// --------------------------------------------------
	/**
	 * Returns width of the text before a caret position using the same literal text as rendering.
	 * @param font The font used to draw the text.
	 * @param value The full text of the field.
	 * @param index The UTF-16 index at which to stop measuring.
	 * @throws NullPointerException If a {@link NotNull} argument is {@code null}.
	 */
	@ApiStatus.Internal
	private static final int measureTextPrefix(@NotNull Font font, @NotNull String value, int index) throws NullPointerException {
		return font.width(FormattedCharSequence.forward(value.substring(0, index), Style.EMPTY));
	}
	// --------------------------------------------------
	/**
	 * Returns whether "shift" key modifier is present in a given {@link TInputContext}.
	 * @param context The input whose modifiers to check.
	 */
	@ApiStatus.Internal
	private static final boolean hasShiftModifier(@NotNull TInputContext context) {
		final var modifiers = context.getModifiers();
		return (modifiers != null) && ((modifiers & SDL_KMOD_SHIFT) != 0);
	}
	// --------------------------------------------------
	/**
	 * Returns the next word or symbol run boundary in the given direction.
	 * @param value The text currently displayed in the field.
	 * @param index The caret's UTF-16 index.
	 * @param left Whether to search to the left of the caret.
	 */
	@ApiStatus.Internal
	private static final int findWordStep(@NotNull String value, int index, boolean left)
	{
		//text boundary in the direction of travel
		final int limit = left ? 0 : value.length();
		while(index != limit)
		{
			//code point immediately to the left or right of the caret
			final int at = left ? value.offsetByCodePoints(index, -1) : index;
			final int codePoint = value.codePointAt(at);

			//far edge of the first word
			if(isWordCodePoint(codePoint)) {
				final var range = findWordRange(value, at);
				return left ? range.start() : range.end();
			}
			//far edge of the first symbol run
			else if(!StringUtil.isWhitespace(codePoint))
			{
				int edge = left ? at : at + Character.charCount(codePoint);
				while(edge != limit) {
					final int adjacent = left ? value.codePointBefore(edge) : value.codePointAt(edge);
					if(isWordCodePoint(adjacent) || StringUtil.isWhitespace(adjacent)) break;
					edge += (left ? -1 : 1) * Character.charCount(adjacent);
				}
				return edge;
			}
			//skip intervening whitespace
			index = left ? at : value.offsetByCodePoints(index, 1);
		}
		//no word or symbol before the text boundary
		return limit;
	}
	// --------------------------------------------------
	/**
	 * Returns the range of the word, whitespace run, or single symbol at the given index.
	 * @param value The text currently displayed in the field.
	 * @param index The UTF-16 index at the start of a code point in the text.
	 * @throws NullPointerException If the {@link NotNull} argument is {@code null}.
	 * @throws IndexOutOfBoundsException If the index is outside the text.
	 */
	@ApiStatus.Internal
	private static final @NotNull TextRange findWordRange(@NotNull String value, int index)
			throws NullPointerException, IndexOutOfBoundsException
	{
		//prerequisites
		final int codePoint = value.codePointAt(index);
		int start           = index, end = index + Character.charCount(codePoint);

		//whitespace range
		if(StringUtil.isWhitespace(codePoint)) {
			while(start > 0 && StringUtil.isWhitespace(value.codePointBefore(start)))
				start = value.offsetByCodePoints(start, -1);
			while(end < value.length() && StringUtil.isWhitespace(value.codePointAt(end)))
				end = value.offsetByCodePoints(end, 1);
		}
		//word range
		else if(isWordCodePoint(codePoint)) {
			final var words     = BreakIterator.getWordInstance();
			words.setText(value);
			final int wordEnd   = words.following(index);
			final int wordStart = words.previous();
			while(start > wordStart && isWordCodePoint(value.codePointBefore(start)))
				start = value.offsetByCodePoints(start, -1);
			while(end < wordEnd && isWordCodePoint(value.codePointAt(end)))
				end = value.offsetByCodePoints(end, 1);
		}
		return new TextRange(start, end);
	}

	/**
	 * Returns whether the code point can be part of a "word".
	 * @param codePoint The Unicode code point to check.
	 * @apiNote Used for caret navigation when the caret hops around words.
	 */
	@ApiStatus.Internal
	private static final boolean isWordCodePoint(int codePoint) {
		return Character.isLetterOrDigit(codePoint) || switch(Character.getType(codePoint)) {
			case Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true;
			default -> false;
		};
	}
	// ==================================================
	/**
	 * A range of UTF-16 indices with an exclusive end.
	 */
	private static @ApiStatus.Internal record TextRange(int start, int end) {}
	// ==================================================
}
