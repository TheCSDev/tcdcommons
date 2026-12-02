package com.thecsdev.commonmc.api.client.gui.util;

import org.jetbrains.annotations.ApiStatus;

import static java.lang.System.nanoTime;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

/**
 * Tracks consecutive mouse presses (ex. "double click").
 * @since 5.10.0
 */
public final class TMultiClickTracker
{
	// ==================================================
	/**
	 * The default time window for a click sequence, in milliseconds.
	 * @see #isClickCount(int)
	 */
	public static final long DEFAULT_TIMESPAN_MS = 500;

	/**
	 * The largest click count {@link TMultiClickTracker}s can test for.
	 */
	public static final int MAX_CLICK_COUNT = 7;

	/**
	 * The maximum distance between consecutive presses in a sequence,
	 * in in-game GUI units.
	 */
	private static final double MAX_DISTANCE = 4;
	// ==================================================
	private final long[] timestamps = new long[MAX_CLICK_COUNT + 1]; //one extra press to distinguish exact counts
	private int          size, nextIndex, button;
	private double       mouseX, mouseY;
	// ==================================================
	/**
	 * Returns the recorded {@link System#nanoTime()} value of a mouse press.
	 * @param fromEnd The position counted backward from the latest press,
	 *                where {@code 1} is the latest and {@link #size} is the oldest.
	 */
	@ApiStatus.Internal
	private final long getTimestamp(int fromEnd) {
		return this.timestamps[Math.floorMod(this.nextIndex - fromEnd, this.timestamps.length)];
	}
	// --------------------------------------------------
	/**
	 * Tests for an exact click count using {@link #DEFAULT_TIMESPAN_MS}.
	 * @param count The expected number of presses.
	 * @see #isClickCount(int, long)
	 */
	public final boolean isClickCount(int count) { return isClickCount(count, DEFAULT_TIMESPAN_MS); }

	/**
	 * Tests for an exact click count ending at the last recorded press.
	 * @param count The expected number of presses, from {@code 1} through {@link #MAX_CLICK_COUNT}.
	 * @param timespanMs The maximum time from the first to the last press, in milliseconds.
	 * @throws IllegalArgumentException If the count is out of range or the timespan is negative.
	 */
	public final boolean isClickCount(int count, long timespanMs) throws IllegalArgumentException
	{
		if(count < 1 || count > MAX_CLICK_COUNT || timespanMs < 0)
			throw new IllegalArgumentException("Invalid click count or timespan");
		if(count > this.size) return false;

		final long latest = getTimestamp(1);
		final long window = MILLISECONDS.toNanos(timespanMs);
		return latest - getTimestamp(count) <= window &&
				(count == this.size || latest - getTimestamp(count + 1) > window);
	}

	/**
	 * Returns whether the given position is within click distance of the last press.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @param mouseY The mouse Y coordinate in screen space.
	 */
	public final boolean isNearLastClick(double mouseX, double mouseY) {
		final double dx = mouseX - this.mouseX;
		final double dy = mouseY - this.mouseY;
		return this.size != 0 && dx * dx + dy * dy <= MAX_DISTANCE * MAX_DISTANCE;
	}
	// ==================================================
	/**
	 * Records a mouse press.
	 * @param button The pressed mouse button.
	 * @param mouseX The mouse X coordinate in screen space.
	 * @param mouseY The mouse Y coordinate in screen space.
	 * @apiNote A different mouse button or a distant press starts a new sequence.
	 */
	public final void recordClick(int button, double mouseX, double mouseY)
	{
		if(this.size != 0 && (this.button != button || !isNearLastClick(mouseX, mouseY)))
			reset();

		this.button   = button;
		this.mouseX   = mouseX;
		this.mouseY   = mouseY;
		this.timestamps[this.nextIndex] = nanoTime();
		this.nextIndex = (this.nextIndex + 1) % this.timestamps.length;
		if(this.size < this.timestamps.length) this.size++;
	}

	/**
	 * Clears the current click sequence.
	 */
	public final void reset() {
		this.size      = 0;
		this.nextIndex = 0;
	}
	// ==================================================
}
