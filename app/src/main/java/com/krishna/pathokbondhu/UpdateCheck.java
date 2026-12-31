package com.krishna.pathokbondhu;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-app update check against GitHub Releases of krishna073/pathokbondhu.
 *
 * Primary route: GET https://github.com/krishna073/pathokbondhu/releases/latest
 * with redirects disabled and parse the tag from the Location header
 * (.../releases/tag/vX.Y). This avoids api.github.com, whose unauthenticated
 * rate limit (60/hour per IP) is easily exhausted on mobile CGNAT IPs.
 * The API route remains as fallback only if the redirect route fails.
 * Asset URL is constructed from the version; release assets are always
 * named PathokBondhu-X.Y.apk.
 * Parsers are pure/static for off-device tests.
 */
public final class UpdateCheck {

    public static final String LATEST_PAGE_URL =
            "https://github.com/krishna073/pathokbondhu/releases/latest";
    public static final String LATEST_API_URL =
            "https://api.github.com/repos/krishna073/pathokbondhu/releases/latest";

    public static final class Release {
        public final String version;   // e.g. "1.4"
        public final String apkUrl;    // download URL of the .apk asset
        Release(String version, String apkUrl) {
            this.version = version;
            this.apkUrl = apkUrl;
        }
    }

    /** Outcome of a check, so manual check can toast honestly. */
    public static final class Result {
        public final Release newer;     // non-null only if a newer release exists
        public final boolean reached;   // true if GitHub answered at all
        Result(Release newer, boolean reached) {
            this.newer = newer;
            this.reached = reached;
        }
    }

    private UpdateCheck() {}

    /** Returns the latest release if newer than currentVersion, else null. */
    public static Release check(String currentVersion) {
        return checkDetailed(currentVersion).newer;
    }

    public static Result checkDetailed(String currentVersion) {
        Release latest = fetchViaRedirect(currentVersion);
        if (latest == null) latest = fetchViaApi(currentVersion);
        if (latest == null) return new Result(null, false);
        return new Result(isNewer(latest.version, currentVersion) ? latest : null, true);
    }

    /** Redirect route: no API, no rate limit. Null on any failure. */
    private static Release fetchViaRedirect(String currentVersion) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(LATEST_PAGE_URL).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "PathokBondhu/" + currentVersion);
            int code = conn.getResponseCode();
            if (code < 300 || code >= 400) return null;
            String version = parseTagFromLocation(conn.getHeaderField("Location"));
            if (version == null) return null;
            return new Release(version, assetUrlFor(version));
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** API fallback, only if the redirect route fails. Null on any failure. */
    private static Release fetchViaApi(String currentVersion) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(LATEST_API_URL).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "PathokBondhu/" + currentVersion);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            if (conn.getResponseCode() != 200) return null;
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) != -1) {
                sb.append(buf, 0, n);
                if (sb.length() > 512 * 1024) break;
            }
            reader.close();
            return parseRelease(sb.toString());
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** ".../releases/tag/v1.4" -> "1.4"; null if not a version tag. */
    public static String parseTagFromLocation(String location) {
        if (location == null) return null;
        Matcher m = Pattern.compile("/releases/tag/v?([0-9]+(?:\\.[0-9]+)*)(?:[/?#].*)?$")
                .matcher(location.trim());
        return m.find() ? m.group(1) : null;
    }

    /** Release assets are always named PathokBondhu-X.Y.apk. */
    public static String assetUrlFor(String version) {
        return "https://github.com/krishna073/pathokbondhu/releases/download/v"
                + version + "/PathokBondhu-" + version + ".apk";
    }

    /** Parse GitHub latest-release JSON: tag_name + first .apk asset URL. */
    public static Release parseRelease(String json) {
        if (json == null) return null;
        Matcher tag = Pattern.compile("\"tag_name\"\\s*:\\s*\"v?([0-9]+(?:\\.[0-9]+)*)\"")
                .matcher(json);
        if (!tag.find()) return null;
        // Case-insensitive: asset may end .apk or .APK (v1.2 release used .APK).
        Matcher asset = Pattern.compile(
                "\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"",
                Pattern.CASE_INSENSITIVE).matcher(json);
        if (!asset.find()) return null;
        return new Release(tag.group(1), asset.group(1));
    }

    /** Numeric dotted-version compare: isNewer("1.10","1.9") == true. */
    public static boolean isNewer(String candidate, String current) {
        String[] a = candidate.split("\\.");
        String[] b = current.split("\\.");
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int av = i < a.length ? parseIntSafe(a[i]) : 0;
            int bv = i < b.length ? parseIntSafe(b[i]) : 0;
            if (av != bv) return av > bv;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
