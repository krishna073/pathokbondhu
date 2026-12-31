package com.krishna.pathokbondhu;

/**
 * Pure reader gesture logic (v1.3 swipe, v1.8 tap zones + 2s copy press).
 * No Android imports so the JVM harness can test it directly.
 * Swipe LEFT (dx negative) = next page (+1).
 * Swipe RIGHT (dx positive) = previous page (-1).
 * Tap LEFT zone = previous page (-1), tap RIGHT zone = next page (+1).
 */
public final class Swipe {
    public interface Listener {
        void onSwipe(int direction);
    }

    /** Longest gesture still counted as a swipe (ms). Longer = drag/selection. */
    static final long MAX_DURATION_MS = 700;
    /** Horizontal must dominate vertical by this factor. */
    static final double DOMINANCE = 1.6;

    /** v1.8: copy/share only after holding this long (Krishna: full 2s). */
    public static final long COPY_HOLD_MS = 2000;
    /** v1.8: a page-turn tap must be quick. */
    static final long TAP_MAX_MS = 350;
    /** v1.8: outer fraction of the width on each side that turns the page. */
    static final double TAP_ZONE = 0.28;

    private Swipe() {}

    /**
     * @return +1 next page, -1 previous page, 0 not a page swipe.
     */
    public static int decide(float dx, float dy, long durationMs, float thresholdPx) {
        if (durationMs < 0 || durationMs > MAX_DURATION_MS) return 0;
        float ax = Math.abs(dx);
        if (ax < thresholdPx) return 0;
        if (ax < Math.abs(dy) * DOMINANCE) return 0;
        return dx < 0 ? 1 : -1;
    }

    /**
     * v1.8 tap-to-turn: quick, nearly still touch in the outer zones.
     * @return -1 previous (left zone), +1 next (right zone), 0 no turn
     *         (middle, too slow, or moved too much).
     */
    public static int decideTap(float x, float width, float dx, float dy,
                                long durationMs, float slopPx) {
        if (width <= 0 || durationMs < 0 || durationMs > TAP_MAX_MS) return 0;
        if (Math.abs(dx) > slopPx || Math.abs(dy) > slopPx) return 0;
        if (x < width * TAP_ZONE) return -1;
        if (x > width * (1.0 - TAP_ZONE)) return 1;
        return 0;
    }

    /**
     * v1.8 text selection: the touch is handed to the text view this long
     * after finger-down, so the system's own long-press selection starts
     * at about COPY_HOLD_MS, not at the usual ~0.5s. A shorter press
     * never reaches the text view, so no selection popup appears.
     */
    public static long selectionForwardDelayMs(long systemLongPressMs) {
        long delay = COPY_HOLD_MS - Math.max(0, systemLongPressMs);
        return Math.max(800, delay);
    }

    /** Page index after a turn, clamped to [0, pageCount-1]; no wrap. */
    public static int clampPage(int page, int delta, int pageCount) {
        if (pageCount <= 0) return 0;
        int next = page + delta;
        if (next < 0) return 0;
        if (next >= pageCount) return pageCount - 1;
        return next;
    }
}
