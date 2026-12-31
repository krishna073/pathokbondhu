package com.krishna.pathokbondhu;

/**
 * Pure logic for v1.4 reader tools: brightness slider mapping and
 * auto-scroll speed. No Android imports, so the JVM harness can test it.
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
}
