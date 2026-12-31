package com.krishna.pathokbondhu;

/**
 * Pure logic for v1.10 নাইট মোড / Night Mode: warm, soft rendering for
 * reading at night. No Android imports, so the JVM harness can test it.
 *
 * Strength slider 0..100 (default 90). At strength 0 every transform is
 * the identity, so turning Night Mode off (or sliding to 0) restores
 * exactly the previous look.
 *
 * Two colour matrices (Android ColorMatrix layout, 4x5, offsets 0..255):
 *  - pageMatrix: for PDF pages. A white page becomes warm dark brown
 *    and black text becomes soft cream, like the approved demo.
 *  - imageMatrix: for CBZ pages and EPUB inline images. A warm dim
 *    filter only (blue cut hardest) — pictures are softened, never
 *    inverted into negatives.
 * Text books instead swap page/text colours directly (see MainActivity),
 * interpolating the theme palette toward the night palette below.
 */
public final class NightMode {
    private NightMode() {}

    public static final int STRENGTH_DEFAULT = 90;

    // Demo colours: warm dark-brown page, soft cream text.
    public static final int PAGE_BG = 0xFF2B2016;
    public static final int PAGE_INK = 0xFFE8CDAF;
    // Reader chrome at night (header/footer/panel), a touch darker.
    public static final int CHROME_BG = 0xFF1D140C;
    public static final int CHROME_CARD = 0xFF2E2115;
    public static final int CHROME_INK = 0xFFF0DCC0;
    public static final int CHROME_MUT = 0xFFB99B78;
    public static final int CHROME_LINE = 0xFF4A3826;
    public static final int GOLD = 0xFFD4AF37;

    public static int clampStrength(int strength) {
        return Math.max(0, Math.min(100, strength));
    }

    /** Slider 0..100 -> blend factor 0..1. */
    public static float factor(int strength) {
        return clampStrength(strength) / 100f;
    }

    /**
     * PDF page matrix at the given strength. Full strength maps
     * white (255,255,255) -> PAGE_BG and black (0,0,0) -> PAGE_INK,
     * linearly per channel; lower strength blends toward identity.
     */
    public static float[] pageMatrix(int strength) {
        float s = factor(strength);
        float[] m = identity();
        int[] bg = rgb(PAGE_BG), ink = rgb(PAGE_INK);
        for (int c = 0; c < 3; c++) {
            // full-strength: out = ink - (ink-bg)/255 * in
            float fullScale = -(ink[c] - bg[c]) / 255f;
            float fullOffset = ink[c];
            m[c * 5 + c] = 1f + s * (fullScale - 1f);
            m[c * 5 + 4] = s * fullOffset;
        }
        return m;
    }

    /**
     * Warm dim matrix for images (CBZ, EPUB pictures). Full strength
     * scales R/G/B by 0.64/0.53/0.34: white becomes soft amber
     * (163,135,87), black stays black, colours stay recognisable.
     */
    public static float[] imageMatrix(int strength) {
        float s = factor(strength);
        float[] m = identity();
        float[] full = {0.64f, 0.53f, 0.34f};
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
