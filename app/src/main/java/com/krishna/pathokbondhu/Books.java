package com.krishna.pathokbondhu;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Library model + JSON persistence in app-private storage. */
public final class Books {
    private Books() {}

    public static final class Book {
        public String id = "";
        public String title = "";
        public String author = "";
        public String type = "txt";       // pdf | epub | txt
        public String file = "";          // file name inside books/
        public double progress = 0;       // 0..1
        public int scrollY = 0;           // text reader position
        public int page = 0;              // pdf page (0-based)
        public int pageCount = 0;
        public long lastOpened = 0;
        public long added = 0;
        public boolean fav = false;
        public String source = "";        // "", "wikisource", "gutenberg", "scan"
        public String originPath = "";    // scanned/manual origin file (dedupe)
        public String originName = "";
        public long originSize = 0;
        public List<int[]> bookmarks = new ArrayList<>(); // [pos] pos=scrollY or page
        public List<String> bookmarkLabels = new ArrayList<>();

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("title", title); o.put("author", author);
            o.put("type", type); o.put("file", file); o.put("progress", progress);
            o.put("scrollY", scrollY); o.put("page", page); o.put("pageCount", pageCount);
            o.put("lastOpened", lastOpened); o.put("added", added); o.put("fav", fav);
            o.put("source", source); o.put("originPath", originPath);
            o.put("originName", originName); o.put("originSize", originSize);
            JSONArray bm = new JSONArray();
            for (int i = 0; i < bookmarks.size(); i++) {
                JSONObject b = new JSONObject();
                b.put("pos", bookmarks.get(i)[0]);
                b.put("label", i < bookmarkLabels.size() ? bookmarkLabels.get(i) : "");
                bm.put(b);
            }
            o.put("bookmarks", bm);
            return o;
        }

        static Book fromJson(JSONObject o) {
            Book b = new Book();
            b.id = o.optString("id"); b.title = o.optString("title");
            b.author = o.optString("author"); b.type = o.optString("type", "txt");
            b.file = o.optString("file"); b.progress = o.optDouble("progress", 0);
            b.scrollY = o.optInt("scrollY", 0); b.page = o.optInt("page", 0);
            b.pageCount = o.optInt("pageCount", 0);
            b.lastOpened = o.optLong("lastOpened", 0); b.added = o.optLong("added", 0);
            b.fav = o.optBoolean("fav", false); b.source = o.optString("source", "");
            b.originPath = o.optString("originPath", "");
            b.originName = o.optString("originName", "");
            b.originSize = o.optLong("originSize", 0);
            JSONArray bm = o.optJSONArray("bookmarks");
            if (bm != null) for (int i = 0; i < bm.length(); i++) {
                JSONObject x = bm.optJSONObject(i);
                if (x == null) continue;
                b.bookmarks.add(new int[]{x.optInt("pos", 0)});
                b.bookmarkLabels.add(x.optString("label", ""));
            }
            return b;
        }
    }

    public static File booksDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "books");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File metaFile(Context ctx) {
        return new File(ctx.getFilesDir(), "library.json");
    }

    public static synchronized List<Book> load(Context ctx) {
        List<Book> out = new ArrayList<>();
        try {
            File f = metaFile(ctx);
            if (!f.exists()) return out;
            String s;
            try (InputStream in = new FileInputStream(f)) {
                s = Extract.decodeText(Extract.readAll(in, 16L * 1024 * 1024));
            }
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(Book.fromJson(o));
            }
        } catch (Exception ignored) {}
        return out;
    }

    public static synchronized void save(Context ctx, List<Book> books) {
        try {
            JSONArray arr = new JSONArray();
            for (Book b : books) arr.put(b.toJson());
            File tmp = new File(ctx.getFilesDir(), "library.json.tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(arr.toString().getBytes("UTF-8"));
            }
            File dest = metaFile(ctx);
            if (!tmp.renameTo(dest)) {
                try (FileOutputStream fos = new FileOutputStream(dest)) {
                    fos.write(arr.toString().getBytes("UTF-8"));
                }
                tmp.delete();
            }
        } catch (Exception ignored) {}
    }

    public static Book find(List<Book> books, String id) {
        for (Book b : books) if (b.id.equals(id)) return b;
        return null;
    }

    public static List<Book> recent(List<Book> books, int max) {
        List<Book> copy = new ArrayList<>();
        for (Book b : books) if (b.lastOpened > 0) copy.add(b);
        Collections.sort(copy, new Comparator<Book>() {
            public int compare(Book a, Book b) { return Long.compare(b.lastOpened, a.lastOpened); }
        });
        return copy.size() > max ? new ArrayList<>(copy.subList(0, max)) : copy;
    }

    public static List<Book> favorites(List<Book> books) {
        List<Book> out = new ArrayList<>();
        for (Book b : books) if (b.fav) out.add(b);
        return out;
    }

    public static String newId() {
        return "b" + System.currentTimeMillis() + (int) (Math.random() * 100000);
    }

    /** Cover tile colour from title hash (stable per book). */
    public static int coverColor(String title) {
        int[] palette = {0xFF14653A, 0xFF9A3412, 0xFF1E40AF, 0xFF581C87,
                0xFF0F766E, 0xFFB45309, 0xFF9D174D, 0xFF334155};
        int h = title == null ? 0 : Math.abs(title.hashCode());
        return palette[h % palette.length];
    }

    /** Gradient pair for a generated cover (stable per book). */
    public static int[] coverGradient(String title) {
        int[][] pairs = {
                {0xFF1D7A4C, 0xFF0B3D27}, {0xFFC2410C, 0xFF6E1F04},
                {0xFF2563EB, 0xFF122A6E}, {0xFF7C3AED, 0xFF3B1470},
                {0xFF0F766E, 0xFF063F3A}, {0xFFD97706, 0xFF7A3E02},
                {0xFFDB2777, 0xFF6D0F3C}, {0xFF475569, 0xFF1E293B}};
        int h = title == null ? 0 : Math.abs(title.hashCode());
        return pairs[h % pairs.length];
    }

    /** Search filter by title/author (case-insensitive, Bengali-safe). */
    public static List<Book> filter(List<Book> books, String query) {
        if (query == null || query.trim().isEmpty()) return new ArrayList<>(books);
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Book> out = new ArrayList<>();
        for (Book b : books) {
            if (b.title.toLowerCase(java.util.Locale.ROOT).contains(q)
                    || b.author.toLowerCase(java.util.Locale.ROOT).contains(q))
                out.add(b);
        }
        return out;
    }

    public static String initialOf(String title) {
        if (title == null) return "ব";
        String t = title.trim();
        if (t.isEmpty()) return "ব";
        int cp = t.codePointAt(0);
        return new String(Character.toChars(cp));
    }
}
