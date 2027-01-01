package com.krishna.pathokbondhu;

/**
 * Pure logic for reader tools: brightness slider mapping (v1.4),
 * auto-scroll speed (v1.4), PDF/CBZ auto page-turn interval
 * (v1.12) and PDF/CBZ scroll-mode page geometry (v1.14).
 * No Android imports, so the JVM harness can test it.
 */
public final class ReaderTools {
    private ReaderTools() {}

    // ---- brightness ----
    /** Slider 0..100 -> window brightness 0.02 (very dim) .. 1.0 (full). */
    public static float brightnessForSlider(int slider) {
        int s = Math.max(0, Math.min(100, slider));
        return 0.02f + (s / 100f) * 0.98f;
    }

    /** Inverse of brightnessForSlider, clamped to 0..100. */
    public static int sliderForBrightness(float brightness) {
        float b = Math.max(0.02f, Math.min(1f, brightness));
        return Math.round((b - 0.02f) / 0.98f * 100f);
    }

    // ---- auto-scroll ----
    public static final int SPEED_MIN = 1, SPEED_MAX = 10, SPEED_DEFAULT = 3;

    public static int clampSpeed(int speed) {
        return Math.max(SPEED_MIN, Math.min(SPEED_MAX, speed));
    }

    /** Scroll speed in dp per second for a speed level 1..10. */
    public static float dpPerSecond(int speed) {
        return 12f + clampSpeed(speed) * 11f; // 23 .. 122 dp/s
    }

    /**
     * Pixels to scroll in one tick, keeping the fractional remainder so
     * slow speeds stay smooth instead of stuttering in whole pixels.
     * Returns {wholePixels, newRemainder}.
     */
    public static double[] autoStep(int speed, long tickMs, float density,
                                    double remainder) {
        double px = dpPerSecond(speed) * density * (tickMs / 1000.0) + remainder;
        double whole = Math.floor(px);
        return new double[]{whole, px - whole};
    }

    // ---- auto page-turn (v1.12, PDF/CBZ) ----
    public static final int PAGE_INTERVAL_MIN = 10;
    public static final int PAGE_INTERVAL_MAX = 120;
    public static final int PAGE_INTERVAL_STEP = 10;
    public static final int PAGE_INTERVAL_DEFAULT = 30;

    /** Clamp to 10..120s and snap to a whole 10s step. */
    public static int clampPageInterval(int seconds) {
        int s = Math.max(PAGE_INTERVAL_MIN,
                Math.min(PAGE_INTERVAL_MAX, seconds));
        int snapped = Math.round(s / (float) PAGE_INTERVAL_STEP)
                * PAGE_INTERVAL_STEP;
        return Math.max(PAGE_INTERVAL_MIN,
                Math.min(PAGE_INTERVAL_MAX, snapped));
    }

    /** Interval after one −/+ tap (deltaSteps usually -1 or +1). */
    public static int stepPageInterval(int seconds, int deltaSteps) {
        return clampPageInterval(clampPageInterval(seconds)
                + deltaSteps * PAGE_INTERVAL_STEP);
    }

    /** True while there is a next page to turn to (never wraps). */
    public static boolean hasNextPage(int page, int pageCount) {
        return pageCount > 1 && page >= 0 && page < pageCount - 1;
    }

    // ---- scroll mode geometry (v1.14, PDF/CBZ) ----
    /** Height a page of pageW x pageH takes at the given view width. */
    public static int pageHeightForWidth(int pageW, int pageH, int viewW) {
        if (pageW <= 0 || pageH <= 0 || viewW <= 0) return Math.max(1, viewW);
        long h = (long) viewW * pageH / pageW;
        return (int) Math.max(1, Math.min(Integer.MAX_VALUE / 4, h));
    }

    /**
     * Page with the largest visible area in the viewport — the
     * "current page" while scrolling. Ties go to the earlier page.
     * tops/heights are content coordinates, one entry per page.
     */
    public static int mostlyVisiblePage(int scrollY, int viewportH,
                                        int[] tops, int[] heights) {
        if (tops == null || tops.length == 0) return 0;
        int viewBottom = scrollY + Math.max(1, viewportH);
        int best = 0, bestOverlap = -1;
        for (int i = 0; i < tops.length; i++) {
            int overlap = Math.min(viewBottom, tops[i] + heights[i])
                    - Math.max(scrollY, tops[i]);
            if (overlap > bestOverlap) {
                bestOverlap = overlap;
                best = i;
            }
        }
        return best;
    }

    /**
     * Page under a content Y (for the 2-second hold copy). A Y in the
     * gap between pages belongs to the page above it; Y above the
     * first page is page 0, below the last is the last page.
     */
    public static int pageAtY(int y, int[] tops, int[] heights) {
        if (tops == null || tops.length == 0) return 0;
        int page = 0;
        for (int i = 0; i < tops.length; i++) {
            if (y >= tops[i]) page = i;
            else break;
        }
        return page;
    }

    /**
     * First/last page index to keep rendered: every page touching
     * the viewport, widened by radius pages on each side (clamped).
     * Everything outside this range gets its bitmap recycled, so a
     * 188-page book only ever holds a few page bitmaps.
     */
    public static int[] renderRange(int scrollY, int viewportH,
                                    int[] tops, int[] heights, int radius) {
        if (tops == null || tops.length == 0) return new int[]{0, -1};
        int viewBottom = scrollY + Math.max(1, viewportH);
        int first = tops.length - 1, last = 0;
        for (int i = 0; i < tops.length; i++) {
            if (tops[i] + heights[i] > scrollY && tops[i] < viewBottom) {
                if (i < first) first = i;
                if (i > last) last = i;
            }
        }
        if (first > last) { // viewport entirely in a gap / past the end
            first = last = mostlyVisiblePage(scrollY, viewportH, tops, heights);
        }
        int r = Math.max(0, radius);
        return new int[]{Math.max(0, first - r),
                Math.min(tops.length - 1, last + r)};
    }

    /** How far into a page the scroll position sits, 0..1. */
    public static float offsetFraction(int scrollY, int top, int height) {
        if (height <= 0) return 0f;
        float f = (scrollY - top) / (float) height;
        return Math.max(0f, Math.min(1f, f));
    }
}
