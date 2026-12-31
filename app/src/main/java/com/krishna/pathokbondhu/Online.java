package com.krishna.pathokbondhu;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Free online sources only: Bangla Wikisource (MediaWiki API) and
 * Project Gutenberg via Gutendex. Timeouts capped, cancellable,
 * failures named plainly via Error.kind.
 */
public final class Online {
    private Online() {}

    public static final class Item {
        public String title = "";
        public String author = "";
        public String ref = "";      // wikisource page title / gutenberg text url
        public String source = "";   // wikisource | gutenberg
        public String coverUrl = ""; // real cover image, when the source has one
        public boolean fromShelf = false; // author is real (not a search snippet)
    }

    public static final class Error extends Exception {
        public final String kind; // network | notfound | server | cancelled | empty
        Error(String kind, String msg) { super(msg); this.kind = kind; }
    }

    /** Cancellation handle: call cancel() to abort the in-flight request. */
    public static final class Call {
        volatile boolean cancelled = false;
        volatile HttpURLConnection conn;
        public void cancel() {
            cancelled = true;
            HttpURLConnection c = conn;
            if (c != null) c.disconnect();
        }
    }

    private static byte[] fetch(Call call, String url, long cap) throws Error {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            call.conn = conn;
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "PathokBondhu/" + Version.NAME
                    + " (Android book reader)");
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            int code = conn.getResponseCode();
            if (call.cancelled) throw new Error("cancelled", "cancelled");
            if (code == 404) throw new Error("notfound", "HTTP 404");
            if (code < 200 || code >= 300) throw new Error("server", "HTTP " + code);
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    if (call.cancelled) throw new Error("cancelled", "cancelled");
                    out.write(buf, 0, n);
                    if (out.size() > cap) throw new Error("server", "too-large");
                }
                return out.toByteArray();
            }
        } catch (Error e) {
            throw e;
        } catch (UnknownHostException | SocketTimeoutException e) {
            if (call.cancelled) throw new Error("cancelled", "cancelled");
            throw new Error("network", String.valueOf(e));
        } catch (IOException e) {
            if (call.cancelled) throw new Error("cancelled", "cancelled");
            throw new Error("network", String.valueOf(e));
        } finally {
            call.conn = null;
            if (conn != null) conn.disconnect();
        }
    }

    /** Fetch raw bytes (cover images), capped. */
    public static byte[] fetchBytes(Call call, String url, long cap) throws Error {
        return fetch(call, url, cap);
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    // ---------- Bangla Wikisource ----------
    public static List<Item> searchWikisource(Call call, String query) throws Error {
        String url = "https://bn.wikisource.org/w/api.php?action=query&list=search"
                + "&srnamespace=0&srlimit=20&format=json&srsearch=" + enc(query);
        String json = Extract.decodeText(fetch(call, url, 4L * 1024 * 1024));
        List<Item> out = parseWikisourceSearch(json);
        if (out.isEmpty()) throw new Error("empty", "no results");
        return out;
    }

    public static List<Item> parseWikisourceSearch(String json) {
        List<Item> out = new ArrayList<>();
        try {
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONObject("query") == null ? null
                    : root.optJSONObject("query").optJSONArray("search");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Item it = new Item();
                it.title = o.optString("title");
                it.ref = it.title;
                it.source = "wikisource";
                String snippet = Extract.htmlToText(o.optString("snippet", ""));
                it.author = snippet.length() > 90 ? snippet.substring(0, 90) + "…" : snippet;
                if (!it.title.isEmpty()) out.add(it);
            }
        } catch (Exception ignored) {}
        return out;
    }

    /** Read a Wikisource page as plain text (extracts, wikitext fallback). */
    public static String fetchWikisourceText(Call call, String title) throws Error {
        String url = "https://bn.wikisource.org/w/api.php?action=query&prop=extracts"
                + "&explaintext=1&format=json&titles=" + enc(title);
        try {
            String json = Extract.decodeText(fetch(call, url, 16L * 1024 * 1024));
            String text = parseWikisourceExtract(json);
            if (text != null && text.trim().length() > 40) return Extract.tidy(text);
        } catch (Error e) {
            if ("cancelled".equals(e.kind) || "network".equals(e.kind)) throw e;
        }
        String url2 = "https://bn.wikisource.org/w/api.php?action=parse&prop=wikitext"
                + "&format=json&page=" + enc(title);
        String json2 = Extract.decodeText(fetch(call, url2, 16L * 1024 * 1024));
        String wiki = parseWikisourceWikitext(json2);
        if (wiki == null || wiki.trim().isEmpty()) throw new Error("notfound", "no text");
        String text = Extract.wikitextToText(wiki);
        if (text.trim().isEmpty()) throw new Error("notfound", "no text");
        return text;
    }

    public static String parseWikisourceExtract(String json) {
        try {
            JSONObject pages = new JSONObject(json).optJSONObject("query") == null ? null
                    : new JSONObject(json).optJSONObject("query").optJSONObject("pages");
            if (pages == null) return null;
            Iterator<String> keys = pages.keys();
            while (keys.hasNext()) {
                JSONObject page = pages.optJSONObject(keys.next());
                if (page != null && page.has("extract")) return page.optString("extract");
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static String parseWikisourceWikitext(String json) {
        try {
            JSONObject parse = new JSONObject(json).optJSONObject("parse");
            if (parse == null) return null;
            JSONObject wt = parse.optJSONObject("wikitext");
            return wt == null ? null : wt.optString("*", null);
        } catch (Exception ignored) {}
        return null;
    }

    /** Download a Wikisource book as EPUB via ws-export (book pages are
     *  transclusion indexes, so plain extracts are usually empty). */
    public static byte[] fetchWikisourceEpub(Call call, String title) throws Error {
        String url = "https://ws-export.wmcloud.org/?format=epub&lang=bn&page=" + enc(title);
        byte[] bytes = fetch(call, url, 64L * 1024 * 1024);
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K')
            throw new Error("notfound", "not an epub");
        return bytes;
    }

    // ---------- Project Gutenberg (Gutendex) ----------
    public static List<Item> searchGutenberg(Call call, String query) throws Error {
        String url = "https://gutendex.com/books/?search=" + enc(query);
        String json = Extract.decodeText(fetch(call, url, 4L * 1024 * 1024));
        List<Item> out = parseGutendex(json);
        if (out.isEmpty()) throw new Error("empty", "no results");
        return out;
    }

    /** One page of Gutendex results + the next page URL ("" when done). */
    public static final class Page {
        public final List<Item> items = new ArrayList<>();
        public String next = "";
    }

    public static Page parseGutendexPage(String json) {
        Page page = new Page();
        page.items.addAll(parseGutendex(json));
        try {
            String next = new JSONObject(json).optString("next", "");
            page.next = next == null || "null".equals(next) ? "" : next;
        } catch (Exception ignored) {}
        return page;
    }

    /** Popular English books for the shelf; pageUrl "" = first page. */
    public static Page popularGutenberg(Call call, String pageUrl) throws Error {
        String url = pageUrl == null || pageUrl.isEmpty()
                ? "https://gutendex.com/books/?sort=popular&languages=en"
                : pageUrl;
        String json = Extract.decodeText(fetch(call, url, 4L * 1024 * 1024));
        Page page = parseGutendexPage(json);
        if (page.items.isEmpty()) throw new Error("empty", "no results");
        return page;
    }

    /** "Austen, Jane" -> "Jane Austen"; names without a comma stay as-is. */
    public static String flipAuthor(String name) {
        if (name == null) return "";
        int comma = name.indexOf(',');
        if (comma <= 0) return name.trim();
        String last = name.substring(0, comma).trim();
        String first = name.substring(comma + 1).trim();
        return first.isEmpty() ? last : first + " " + last;
    }

    public static List<Item> parseGutendex(String json) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null) return out;
            for (int i = 0; i < results.length(); i++) {
                JSONObject o = results.optJSONObject(i);
                if (o == null) continue;
                JSONObject formats = o.optJSONObject("formats");
                if (formats == null) continue;
                String textUrl = null;
                Iterator<String> keys = formats.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    if (k.startsWith("text/plain")) {
                        String v = formats.optString(k);
                        if (v != null && !v.endsWith(".zip")) { textUrl = v; break; }
                    }
                }
                if (textUrl == null) continue;
                Item it = new Item();
                it.title = o.optString("title", "Untitled");
                JSONArray authors = o.optJSONArray("authors");
                if (authors != null && authors.length() > 0) {
                    JSONObject a = authors.optJSONObject(0);
                    if (a != null) it.author = flipAuthor(a.optString("name", ""));
                }
                it.ref = textUrl;
                it.source = "gutenberg";
                it.coverUrl = formats.optString("image/jpeg", "");
                out.add(it);
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static String fetchGutenbergText(Call call, String textUrl) throws Error {
        byte[] bytes = fetch(call, textUrl, 24L * 1024 * 1024);
        String text = Extract.stripGutenbergBoilerplate(Extract.decodeText(bytes));
        if (text.trim().isEmpty()) throw new Error("empty", "empty book");
        return text;
    }
}
