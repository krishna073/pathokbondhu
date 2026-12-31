package com.krishna.pathokbondhu;

/**
 * v1.7: whose name the greeting says.
 *
 * Fresh install: ask once on first open (type a name, or skip); the answer
 * is remembered and the question is never asked again. Upgrade from an
 * earlier version: never ask, keep the old default name (Krishna / কৃষ্ণ
 * by language) until the user changes it in Settings. A typed name is
 * stored as typed and used in both languages; blank means no name.
 * Pure logic, no Android, so the JVM harness can test every branch.
 */
public final class GreetingName {
    private GreetingName() {}

    public static final String LEGACY_EN = "Krishna";
    public static final String LEGACY_BN = "কৃষ্ণ";
    static final int MAX_NAME = 40;

    /** What first-open of v1.7 should do. */
    public static final class Decision {
        public final boolean prompt;  // show the one-time name prompt
        public final boolean legacy;  // keep Krishna / কৃষ্ণ default
        Decision(boolean prompt, boolean legacy) {
            this.prompt = prompt; this.legacy = legacy;
        }
    }

    /**
     * @param asked           the one-time prompt was already answered
     *                        (or an upgrade was already seeded)
     * @param legacy          stored legacy-default flag
     * @param existingInstall this phone already had the app before v1.7
     *                        (old prefs, library or book files present)
     */
    public static Decision decide(boolean asked, boolean legacy,
                                  boolean existingInstall) {
        if (asked) return new Decision(false, legacy);
        if (existingInstall) return new Decision(false, true); // upgrade: no prompt
        return new Decision(true, false);                      // fresh: ask once
    }

    /** Trim, collapse whitespace, cap length. Null/blank -> "". */
    public static String clean(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("\\s+", " ").trim();
        if (s.length() > MAX_NAME) s = s.substring(0, MAX_NAME).trim();
        return s;
    }

    /** Name shown in the greeting ("" = no name). */
    public static String displayName(boolean legacy, String stored, boolean en) {
        if (legacy) return en ? LEGACY_EN : LEGACY_BN;
        return clean(stored);
    }

    /**
     * Settings field shows the legacy name in the current language; saving
     * it unchanged must keep the legacy default (so BN stays কৃষ্ণ and EN
     * stays Krishna instead of freezing one spelling for both).
     */
    public static boolean legacyUnchanged(boolean legacy, String fieldText) {
        if (!legacy) return false;
        String s = clean(fieldText);
        return s.equals(LEGACY_EN) || s.equals(LEGACY_BN);
    }

    /**
     * Time-of-day greeting, with the name when there is one.
     * Bands (v1.9, as Krishna specified): 22-05 night, 05-12 morning,
     * 12-16 দুপুর / afternoon, 16-17 বিকাল / afternoon (English has no
     * separate বিকাল greeting), 17-22 evening.
     */
    public static String greeting(int hour, boolean en,
                                  boolean legacy, String stored) {
        String base;
        if (en) {
            if (hour >= 22 || hour < 5) base = "Good night";
            else if (hour < 12) base = "Good morning";
            else if (hour < 17) base = "Good afternoon";
            else base = "Good evening";
        } else {
            if (hour >= 22 || hour < 5) base = "শুভ রাত্রি";
            else if (hour < 12) base = "শুভ সকাল";
            else if (hour < 16) base = "শুভ দুপুর";
            else if (hour < 17) base = "শুভ বিকাল";
            else base = "শুভ সন্ধ্যা";
        }
        String name = displayName(legacy, stored, en);
        return name.isEmpty() ? base : base + ", " + name;
    }
}
