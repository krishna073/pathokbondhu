package com.krishna.pathokbondhu;

/**
 * Pure swipe page-turn logic (v1.3). No Android imports so the JVM
 * harness can test direction/threshold directly.
 * Swipe LEFT (dx negative) = next page (+1).
 * Swipe RIGHT (dx positive) = previous page (-1).
 */
public final class Swipe {
    public interface Listener {
        void onSwipe(int direction);
    }

    /** Longest gesture still counted as a swipe (ms). Longer = drag/selection. */
    static final long MAX_DURATION_MS = 700;
    /** Horizontal must dominate vertical by this factor. */
    static final double DOMINANCE = 1.6;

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

    /** Page index after a turn, clamped to [0, pageCount-1]; no wrap. */
    public static int clampPage(int page, int delta, int pageCount) {
        if (pageCount <= 0) return 0;
        int next = page + delta;
        if (next < 0) return 0;
        if (next >= pageCount) return pageCount - 1;
        return next;
    }
}
