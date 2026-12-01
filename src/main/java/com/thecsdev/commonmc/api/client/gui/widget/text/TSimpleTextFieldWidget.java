package com.thecsdev.commonmc.api.client.gui.widget.text;

import com.thecsdev.common.math.Bounds2i;
import com.thecsdev.common.properties.NotNullProperty;
import com.thecsdev.common.util.annotations.Virtual;
import com.thecsdev.common.util.enumerations.CompassDirection;
import com.thecsdev.commonmc.api.client.gui.label.TLabelElement;
import com.thecsdev.commonmc.api.client.gui.render.TGuiGraphics;
import com.thecsdev.commonmc.api.client.gui.util.CursorType;
import com.thecsdev.commonmc.api.client.gui.util.TGuiUtils;
import com.thecsdev.commonmc.api.client.gui.util.TInputContext;
import com.thecsdev.commonmc.api.client.gui.widget.TClickableWidget;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.IMEPreeditOverlay;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE;
import static com.thecsdev.commonmc.api.client.gui.panel.TPanelElement.COLOR_OUTLINE_FOCUSED;
import static org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_BACKSPACE;

/**
 * Text input widget where the user may type in text. Very minimal and
 * does not feature the concept of cursors and multiline support.
 * @apiNote Uses unoptimal practices that cost extra memory and performance.
 */
@Environment(EnvType.CLIENT)
@Deprecated(forRemoval = true, since = "5.10.0")
public final class TSimpleTextFieldWidget extends TClickableWidget
{
	// ==================================================
	private final NotNullProperty<Font>      font        = new NotNullProperty<>(Minecraft.getInstance().font);
	private final NotNullProperty<Component> placeholder = new NotNullProperty<>(Component.empty());
	private final NotNullProperty<String>    text        = new NotNullProperty<>("");
	// --------------------------------------------------
	private final TLabelElement lbl_placeholder = new TLabelElement();
	private final TLabelElement lbl_text        = new TLabelElement();
	// --------------------------------------------------
	private @Nullable IMEPreeditOverlay imePreeditOverlay;
	// ==================================================
	public TSimpleTextFieldWidget()
	{
		//click sounds are not appropriate here
		super.eClicked.removeListener(ONCLICK_SOUND);

		//initialize labels
		this.lbl_text.hoverableProperty().set(false, TSimpleTextFieldWidget.class);
		this.lbl_text.textAlignmentProperty().set(CompassDirection.WEST, TSimpleTextFieldWidget.class);
		this.lbl_placeholder.hoverableProperty().set(false, TSimpleTextFieldWidget.class);
		this.lbl_placeholder.textAlignmentProperty().set(CompassDirection.WEST, TSimpleTextFieldWidget.class);
		this.lbl_placeholder.textColorProperty().set(0x55FFFFFF, TSimpleTextFieldWidget.class);

		//change listeners
		boundsProperty().addChangeListener((_, _, _) -> refreshAlignment());
		this.font.addChangeListener((_, _, n) -> {
			this.lbl_placeholder.fontProperty().set(n, TSimpleTextFieldWidget.class);
			this.lbl_text.fontProperty().set(n, TSimpleTextFieldWidget.class);
			refreshAlignment();
		});
		this.placeholder.addChangeListener((_, _, n) -> {
			this.lbl_placeholder.setText(n);
			refreshAlignment();
		});
		this.text.addChangeListener((_, _, n) -> {
			this.lbl_text.setText(Component.literal(n));
			this.lbl_placeholder.visibleProperty().set(n.isEmpty(), TSimpleTextFieldWidget.class);
			refreshAlignment();
		});
	}
	// ==================================================
	/**
	 * Refreshes the alignment of the text and placeholder labels, based on their
	 * text width and available space.
	 */
	private final @ApiStatus.Internal void refreshAlignment()
	{
		//do nothing while not initialized - avoids wasteful calls
		if(getParent() == null) return;
		//text label alignment
		final int textW = (int) ((double) this.font.get().width(this.text.get()) * this.lbl_text.textScaleProperty().getD());
		this.lbl_text.textAlignmentProperty().set(
				(this.lbl_text.getBounds().width > textW) ? CompassDirection.WEST : CompassDirection.EAST,
				TSimpleTextFieldWidget.class
		);
		//placeholder label alignment
		final var ptextW = (int) ((double) this.font.get().width(this.placeholder.get()) * this.lbl_placeholder.textScaleProperty().getD());
		this.lbl_placeholder.textAlignmentProperty().set(
				(this.lbl_placeholder.getBounds().width > ptextW) ? CompassDirection.WEST : CompassDirection.EAST,
				TSimpleTextFieldWidget.class
		);
	}
	// ==================================================
	/**
	 * The {@link NotNullProperty} holding this {@link TSimpleTextFieldWidget}'s text
	 * the user typed in.
	 */
	public final NotNullProperty<String> textProperty() { return this.text; }

	/**
	 * The {@link NotNullProperty} for this {@link TSimpleTextFieldWidget}'s {@link Font}
	 * used for text rendering.
	 */
	public final NotNullProperty<Font> fontProperty() { return this.font; }

	/**
	 * The {@link NotNullProperty} for this {@link TSimpleTextFieldWidget}'s placeholder
	 * text that is rendered when the user has yet to input (type) something.
	 */
	public final NotNullProperty<Component> placeholderProperty() { return this.placeholder; }
	// --------------------------------------------------
	/**
	 * Returns the {@link TLabelElement} that displays the user-typed text.<br>
	 * Your access to this label is intended for label property changing only!
	 */
	public final TLabelElement getTextLabel() { return this.lbl_text; }

	/**
	 * Returns the {@link TLabelElement} that displays the placeholder text.<br>
	 * Your access to this label is intended for label property changing only!
	 */
	public final TLabelElement getPlaceholderLabel() { return this.lbl_placeholder; }
	// ==================================================
	public @Virtual @Override @NotNull CursorType getCursor() {
		return isFocusable() ? CursorType.IBEAM : CursorType.NOT_ALLOWED;
	}
	// ==================================================
	protected final @Override void initCallback()
	{
		final var bb  = getBounds();
		final var lbb = new Bounds2i(bb.x + 4, bb.y + 2, bb.width - 8, bb.height - 4);
		this.lbl_placeholder.setBounds(lbb);
		add(this.lbl_placeholder);
		this.lbl_text.setBounds(lbb);
		add(this.lbl_text);
		refreshAlignment();
	}
	// --------------------------------------------------
	public @Virtual @Override void renderCallback(@NotNull TGuiGraphics pencil) {
		final var bb = getBounds();
		pencil.fillColor(bb.x, bb.y, bb.width, bb.height, 0xFF000000);
	}
	public @Virtual @Override void postRenderCallback(@NotNull TGuiGraphics pencil)
	{
		// ----- draw the element
		final var bb = getBounds();
		if(isHoveredOrFocused())
			pencil.drawOutlineIn(bb.x, bb.y, bb.width, bb.height, COLOR_OUTLINE_FOCUSED);
		else pencil.drawOutlineIn(bb.x, bb.y, bb.width, bb.height, COLOR_OUTLINE);

		// ----- tell IME where to position the IME editor box
		//the screen owning this element needs to be active for this
		//(this check is redundant but is there just in case)
		final var screen = screenProperty().get();
		final var client = Minecraft.getInstance();
		if(screen == null || !screen.isOpen() || client.gui.overlay() != null || !isFocused())
			return;

		//anchor the preedit overlay at the end of the displayed text
		final var lbb    = this.lbl_text.getBounds();
		final int x      = lbb.x + Math.clamp(this.lbl_text.getTextWidth(), 0, Math.max(0, lbb.width));
		final int height = this.font.get().lineHeight + 1;
		final int y      = lbb.y + (lbb.height - height) / 2;
		if(this.imePreeditOverlay != null) {
			this.imePreeditOverlay.updateInputPosition(x, y);
			pencil.getNative().setPreeditOverlay(this.imePreeditOverlay);
		} else client.textInputManager().setTextInputArea(x, y, x + 1, y + height);
	}
	// --------------------------------------------------
	@SuppressWarnings("DataFlowIssue")
	public final @Override boolean inputCallback(TInputContext.@NotNull InputDiscoveryPhase phase, @NotNull TInputContext context)
	{
		//forward to super first
		if(super.inputCallback(phase, context)) return true;
		//handle only the main phase and if focusable
		else if(phase != TInputContext.InputDiscoveryPhase.MAIN || !isFocused())
			return false;

		//handle based on input type
		final boolean typed = switch(context.getInputType()) {
			case CHAR_TYPE -> inputText(Character.toString(context.getCodePoint()));
			case KEY_PRESS -> context.getScanCode() == SDL_SCANCODE_BACKSPACE && inputBackspace(1);
			default -> false;
		};
		if(typed) TGuiUtils.playGuiTypingSound();
		return typed;
	}

	public final @Override boolean imePreeditCallback(@Nullable PreeditEvent event) {
		//do nothing if not focusable or visible
		if(event != null && (!isFocusable() || !isVisible())) return false;
		//update IME preview
		final var font = this.font.get();
		this.imePreeditOverlay = (event == null) ? null : new IMEPreeditOverlay(event, font, font.lineHeight + 1);
		//callback was handled; return true
		return true;
	}
	// ==================================================
	/**
	 * Inputs a textual {@link String}.
	 * @param text The text to insert.
	 * @return {@code true} if the text changed as a result of this operation.
	 */
	public final boolean inputText(@NotNull String text) {
		Objects.requireNonNull(text);
		final var old_text = this.text.get();
		this.text.set(old_text + text, TSimpleTextFieldWidget.class);
		return !Objects.equals(old_text, this.text.get());
	}

	/**
	 * Inputs backspace.
	 * @param amount The number of Unicode code points to remove from the end.
	 * @return {@code true} if the text changed as a result of this operation.
	 */
	public final boolean inputBackspace(int amount)
	{
		//prepare
		final var old_text     = this.text.get();
		final var old_text_len = old_text.length();
		amount        = Math.clamp(amount, 0, old_text.codePointCount(0, old_text_len));
		final var end = old_text.offsetByCodePoints(old_text_len, -amount);

		//update text
		this.text.set(old_text.substring(0, end), TSimpleTextFieldWidget.class);

		//return the result
		return !Objects.equals(old_text, this.text.get());
	}
	// ==================================================
}
