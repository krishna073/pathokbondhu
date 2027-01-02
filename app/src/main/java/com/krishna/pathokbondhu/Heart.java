package com.krishna.pathokbondhu;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * v1.15 heart button: one heart per phone, shared online count via
 * CounterAPI (public workspace krishna-apps, counter
 * pathokbondhu-hearts, no token needed). /stats up_count is the
 * authoritative count; /up increments. There is no un-heart
 * (/down needs auth), so a heart is permanent.
 */
public final class Heart {
    private Heart() {}

    static final String BASE =
            "https://api.counterapi.dev/v2/krishna-apps/pathokbondhu-hearts";
    static final int HEART_RED = 0xFFF85A6E;

    /** Network seam so tests can fake it (never hit the real counter). */
    public interface Api {
        /** Current shared count, or -1 when the reply has no number. */
        long fetchCount() throws Exception;
        /** Give one heart; returns the new count or -1 if unreported. */
        long giveHeart() throws Exception;
    }

    public static final Api REAL = new Api() {
        @Override public long fetchCount() throws Exception {
            return parseUpCount(get(BASE + "/stats"));
        }
        @Override public long giveHeart() throws Exception {
            return parseUpCount(get(BASE + "/up"));
        }
    };

    private static String get(String url) throws Exception {
        HttpURLConnection conn =
                (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent",
                    "PathokBondhu/" + Version.NAME + " (Android book reader)");
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300)
                throw new java.io.IOException("HTTP " + code);
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    if (out.size() > 256 * 1024)
                        throw new java.io.IOException("too-large");
                }
                return new String(out.toByteArray(), "UTF-8");
            }
        } finally {
            conn.disconnect();
        }
    }

    private static final Pattern UP_COUNT =
            Pattern.compile("\"up_count\"\\s*:\\s*(-?\\d+)");
    private static final Pattern COUNT =
            Pattern.compile("\"count\"\\s*:\\s*(-?\\d+)");

    /** data.up_count from /stats (or /up); falls back to a plain
     *  "count" field. -1 when neither is present. */
    public static long parseUpCount(String json) {
        if (json == null) return -1;
        Matcher m = UP_COUNT.matcher(json);
        if (m.find()) {
            try { return Long.parseLong(m.group(1)); }
            catch (NumberFormatException ignored) { return -1; }
        }
        m = COUNT.matcher(json);
        if (m.find()) {
            try { return Long.parseLong(m.group(1)); }
            catch (NumberFormatException ignored) { return -1; }
        }
        return -1;
    }

    /**
     * Show the heart popup once on the first home open of a new
     * version, only if the reader has not hearted yet.
     * - Fresh install (lastSeen 0, no existing install): never.
     * - Upgrade from a pre-heart version (lastSeen 0, existing
     *   install): yes, this version counts as the update.
     * - Later update (code &gt; lastSeen): yes, unless already shown
     *   for this exact version (পরে waits for the next version).
     */
    public static boolean shouldPopup(int lastSeenVersion, int code,
                                      boolean existingInstall,
                                      boolean hearted,
                                      int popupShownVersion) {
        if (hearted) return false;
        if (popupShownVersion >= code) return false;
        if (lastSeenVersion == 0) return existingInstall;
        return code > lastSeenVersion;
    }

    /** Count to display: cached server count, +1 optimistic while our
     *  own heart is still pending confirmation. -1 = unknown. */
    public static long displayCount(long cached, boolean pending) {
        if (cached < 0) return pending ? 1 : -1;
        return cached + (pending ? 1 : 0);
    }

    /** Cache after a confirmed give: trust the server number, but
     *  never go backwards (the plain counter can lag /stats). */
    public static long cacheAfterGive(long cached, long serverCount) {
        long optimistic = cached >= 0 ? cached + 1 : 1;
        return serverCount >= 0 ? Math.max(serverCount, optimistic)
                : optimistic;
    }

    /** Cache after a fetch: counts only grow (no un-heart), so a
     *  smaller reply is lag, not truth. */
    public static long cacheAfterFetch(long cached, long fetched) {
        if (fetched < 0) return cached;
        return Math.max(cached, fetched);
    }
}
