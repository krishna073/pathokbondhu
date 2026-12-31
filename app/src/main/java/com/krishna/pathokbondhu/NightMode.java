package com.krishna.pathokbondhu;

/**
 * Pure logic for নাইট মোড / Night Mode: gentle warm tint for reading
 * at night. No Android imports, so the JVM harness can test it.
 *
 * v1.11 look (Krishna's choice, style ক হালকা উষ্ণ): the page stays
 * LIGHT — soft cream paper with dark brown text. Nothing is inverted
 * anywhere. (v1.10 inverted PDF pages to dark brown; Krishna found
 * the whole warm-dark page strange, so that look is gone.)
 *
 * Strength slider 0..100 (default 70). At strength 0 every transform
 * is the identity, and turning Night Mode off restores exactly the
 * previous look.
 *
 * Two colour matrices (Android ColorMatrix layout, 4x5, offsets 0..255),
 * both plain diagonal warm tints (blue cut hardest, gentle dim):
 *  - pageMatrix: for PDF pages. White becomes light cream at full
 *    strength; black text stays black.
 *  - imageMatrix: for CBZ pages and EPUB inline images, a touch
 *    stronger dim so pictures soften too. Never inverted.
 * Text books swap page/text colours directly (see MainActivity),
 * interpolating white/black toward the cream/brown palette below.
 */
public final class NightMode {
    private NightMode() {}

    public static final int STRENGTH_DEFAULT = 70;

    // Demo ক colours: light cream page, dark brown text.
    public static final int PAGE_BG = 0xFFF6E7CB;
    public static final int PAGE_INK = 0xFF3C2D1E;
    // Reader chrome at night (header/footer/panel): neutral warm dark
    // framing the light page, not orange-washed.
    public static final int CHROME_BG = 0xFF221C16;
    public static final int CHROME_CARD = 0xFF2E2620;
    public static final int CHROME_INK = 0xFFF3E9D7;
    public static final int CHROME_MUT = 0xFFB8A88F;
    public static final int CHROME_LINE = 0xFF453A2F;
    public static final int GOLD = 0xFFD4AF37;

    public static int clampStrength(int strength) {
        return Math.max(0, Math.min(100, strength));
    }

    /** Slider 0..100 -> blend factor 0..1. */
    public static float factor(int strength) {
        return clampStrength(strength) / 100f;
    }

    /** Text-book page colour at a strength: white -> light cream. */
    public static int pageBg(int strength) {
        return lerpColor(0xFFFFFFFF, PAGE_BG, factor(strength));
    }

    /** Text-book ink colour at a strength: black -> dark brown. */
    public static int pageInk(int strength) {
        return lerpColor(0xFF000000, PAGE_INK, factor(strength));
    }

    /**
     * PDF page matrix at the given strength. Diagonal warm tint:
     * full strength maps white (255,255,255) -> PAGE_BG (light cream)
     * and leaves black (0,0,0) black, so dark text stays dark.
     * Lower strength blends toward identity.
     */
    public static float[] pageMatrix(int strength) {
        float s = factor(strength);
        float[] m = identity();
        int[] bg = rgb(PAGE_BG);
        for (int c = 0; c < 3; c++) {
            float fullScale = bg[c] / 255f;
            m[c * 5 + c] = 1f + s * (fullScale - 1f);
        }
        return m;
    }

    /**
     * Warm tint matrix for images (CBZ, EPUB pictures). Full strength
     * scales R/G/B by 0.96/0.90/0.79: white becomes soft cream
     * (245,230,201), black stays black, colours stay recognisable.
     */
    public static float[] imageMatrix(int strength) {
        float s = factor(strength);
        float[] m = identity();
        float[] full = {0.96f, 0.90f, 0.79f};
        for (int c = 0; c < 3; c++)
            m[c * 5 + c] = 1f + s * (full[c] - 1f);
        return m;
    }

    public static float[] identity() {
        return new float[]{
            1, 0, 0, 0, 0,
            0, 1, 0, 0, 0,
            0, 0, 1, 0, 0,
            0, 0, 0, 1, 0};
    }

    /** Apply a 4x5 matrix to an ARGB colour, clamped (test helper). */
    public static int transform(float[] m, int argb) {
        int[] in = {(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF,
                (argb >>> 24) & 0xFF};
        int[] out = new int[4];
        for (int r = 0; r < 4; r++) {
            float v = m[r * 5] * in[0] + m[r * 5 + 1] * in[1]
                    + m[r * 5 + 2] * in[2] + m[r * 5 + 3] * in[3]
                    + m[r * 5 + 4];
            out[r] = Math.max(0, Math.min(255, Math.round(v)));
        }
        return (out[3] << 24) | (out[0] << 16) | (out[1] << 8) | out[2];
    }

    /** Blend two ARGB colours; f=0 gives a, f=1 gives b. */
    public static int lerpColor(int a, int b, float f) {
        float t = Math.max(0f, Math.min(1f, f));
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    /** WCAG contrast ratio between two ARGB colours (1..21). */
    public static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        double hi = Math.max(la, lb), lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static double luminance(int argb) {
        double[] w = {0.2126, 0.7152, 0.0722};
        int[] c = rgb(argb);
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double v = c[i] / 255.0;
            sum += w[i] * (v <= 0.03928 ? v / 12.92
                    : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    private static int[] rgb(int argb) {
        return new int[]{(argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF};
    }
}
