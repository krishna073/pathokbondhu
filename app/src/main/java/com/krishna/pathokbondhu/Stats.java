package com.krishna.pathokbondhu;

import java.util.Calendar;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * Reading statistics (v1.4): seconds read and pages read per local day.
 * Stored locally only, as one compact string in SharedPreferences:
 *   2026-12-31:3600:12;2027-01-01:600:3
 * Pure logic (no Android imports) so the JVM harness can test it.
 * Counting starts with v1.4 — no past reading is invented.
 */
public final class Stats {
    private Stats() {}

    /** Idle longer than this (and not auto-scrolling) stops the clock. */
    public static final long IDLE_CAP_MS = 5 * 60 * 1000L;

    /** Local day key yyyy-MM-dd for an instant in the given zone. */
    public static String dayKey(long epochMs, TimeZone zone) {
        Calendar c = Calendar.getInstance(zone);
        c.setTimeInMillis(epochMs);
        return keyOf(c);
    }

    private static String keyOf(Calendar c) {
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH));
    }

    /** Day key shifted by delta days (handles month/year boundaries). */
    public static String shiftDay(String dayKey, int delta, TimeZone zone) {
        String[] p = dayKey.split("-");
        Calendar c = Calendar.getInstance(zone);
        c.clear();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1,
                Integer.parseInt(p[2]), 12, 0, 0);
        c.add(Calendar.DAY_OF_YEAR, delta);
        return keyOf(c);
    }

    /** Parse the stored string into day -> {seconds, pages}. Bad rows skipped. */
    public static Map<String, long[]> parse(String stored) {
        Map<String, long[]> map = new TreeMap<>();
        if (stored == null || stored.isEmpty()) return map;
        for (String row : stored.split(";")) {
            String[] p = row.split(":");
            if (p.length != 3) continue;
            try {
                long sec = Long.parseLong(p[1]);
                long pages = Long.parseLong(p[2]);
                if (sec < 0 || pages < 0) continue;
                map.put(p[0], new long[]{sec, pages});
            } catch (NumberFormatException ignored) {}
        }
        return map;
    }

    public static String serialize(Map<String, long[]> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, long[]> e : new TreeMap<>(map).entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue()[0])
              .append(':').append(e.getValue()[1]);
        }
        return sb.toString();
    }

    /** Add seconds/pages to a day (negative deltas are ignored). */
    public static void add(Map<String, long[]> map, String day,
                           long seconds, long pages) {
        long[] v = map.get(day);
        if (v == null) { v = new long[2]; map.put(day, v); }
        if (seconds > 0) v[0] += seconds;
        if (pages > 0) v[1] += pages;
    }

    public static long secondsOn(Map<String, long[]> map, String day) {
        long[] v = map.get(day);
        return v == null ? 0 : v[0];
    }

    /** Seconds over the last 7 days including today ("this week"). */
    public static long weekSeconds(Map<String, long[]> map, String today,
                                   TimeZone zone) {
        long total = 0;
        for (int i = 0; i < 7; i++)
            total += secondsOn(map, shiftDay(today, -i, zone));
        return total;
    }

    public static long totalPages(Map<String, long[]> map) {
        long total = 0;
        for (long[] v : map.values()) total += v[1];
        return total;
    }

    /**
     * Consecutive reading days ending today; if today has no reading yet
     * the streak still counts through yesterday (it breaks tomorrow).
     * A day counts when any seconds or pages were recorded.
     */
    public static int streak(Map<String, long[]> map, String today,
                             TimeZone zone) {
        String day = readOn(map, today) ? today : shiftDay(today, -1, zone);
        int n = 0;
        while (readOn(map, day)) {
            n++;
            day = shiftDay(day, -1, zone);
        }
        return n;
    }

    private static boolean readOn(Map<String, long[]> map, String day) {
        long[] v = map.get(day);
        return v != null && (v[0] > 0 || v[1] > 0);
    }

    /**
     * Whether a stats tick should count: reader must be foreground and the
     * reader either touched recently or auto-scrolling. This caps an
     * overnight open book — after IDLE_CAP_MS without a touch the clock
     * stops until the next interaction.
     */
    public static boolean tickCounts(boolean foreground, long idleMs,
                                     boolean autoScrolling) {
        if (!foreground) return false;
        return autoScrolling || idleMs < IDLE_CAP_MS;
    }

    /**
     * Text books: whole screenfuls newly passed. prevMaxY is the furthest
     * scroll position already counted; only forward progress counts, so
     * scrolling back and forth does not inflate the page count.
     */
    public static int screenfulsCrossed(int prevMaxY, int newY, int screenH) {
        if (screenH <= 0 || newY <= prevMaxY) return 0;
        int step = Math.max(1, (int) (screenH * 0.9f));
        return newY / step - prevMaxY / step;
    }
}
