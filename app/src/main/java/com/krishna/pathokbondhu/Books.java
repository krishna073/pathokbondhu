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
        public float pageOffset = 0;      // v1.14 scroll mode: 0..1 into page
        public int pageCount = 0;
        public long lastOpened = 0;
        public long added = 0;
        public boolean fav = false;
        public String source = "";        // "", "wikisource", "gutenberg", "scan"
        public boolean ref = false;       // v1.5: read originPath directly, no copy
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
            o.put("pageOffset", pageOffset);
            o.put("lastOpened", lastOpened); o.put("added", added); o.put("fav", fav);
            o.put("source", source); o.put("ref", ref); o.put("originPath", originPath);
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
            b.pageOffset = (float) Math.max(0, Math.min(1,
                    o.optDouble("pageOffset", 0)));
            b.pageCount = o.optInt("pageCount", 0);
            b.lastOpened = o.optLong("lastOpened", 0); b.added = o.optLong("added", 0);
            b.fav = o.optBoolean("fav", false); b.source = o.optString("source", "");
            b.ref = o.optBoolean("ref", false);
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

    // ---------- v1.5 no-copy reference books ----------

    /** The file to actually read: the phone's original for reference books,
     *  the app-private copy for online / kept-copy books. */
    public static File resolveFile(File booksDir, Book b) {
        if (b.ref && b.originPath != null && !b.originPath.isEmpty())
            return new File(b.originPath);
        return new File(booksDir, b.file == null ? "" : b.file);
    }

    public static File bookFile(Context ctx, Book b) {
        return resolveFile(booksDir(ctx), b);
    }

    /** Reference book whose original file is gone / moved / unreadable. */
    public static boolean isMissing(File booksDir, Book b) {
        if (!b.ref) return false;
        File f = resolveFile(booksDir, b);
        return !f.isFile() || !f.canRead();
    }

    public static boolean isOnline(Book b) {
        return "wikisource".equals(b.source) || "gutenberg".equals(b.source);
    }

    public static final class Migration {
        public int switched = 0;       // copy -> reference this run
        public int kept = 0;           // copies kept (sum of reasons below)
        public int keptOnline = 0;
        public int keptNoOrigin = 0;
        public int keptMissing = 0;    // origin recorded but not found/readable
        public int keptMismatch = 0;   // origin size differs from copy/record
        public long freedBytes = 0;    // app copies deleted this run
    }

    private static String canon(File f) {
        try { return f.getCanonicalPath(); }
        catch (Exception e) { return f.getAbsolutePath(); }
    }

    /**
     * Switch copy-books to reading their original file, deleting the app
     * copy only when the original is verified present, readable and the
     * same size as both the copy and the recorded origin size. Anything
     * doubtful keeps its copy — a book is never lost. Online books always
     * keep their copy (there is no original on the phone).
     * persist runs after marking references (before any copy is deleted)
     * and again at the end, so a crash mid-way still leaves a readable
     * library; leftover copies of reference books are cleaned next run.
     * Idempotent: a second run switches and frees nothing.
     */
    public static Migration migrateToReference(File booksDir, List<Book> books,
                                               Runnable persist) {
        Migration m = new Migration();
        List<Book> toClean = new ArrayList<>();
        for (Book b : books) {
            File copy = (b.file == null || b.file.isEmpty())
                    ? null : new File(booksDir, b.file);
            boolean copyExists = copy != null && copy.isFile();
            if (b.ref) {
                // already reference; clean a leftover copy only if the
                // original is verified good right now
                if (copyExists && originVerified(b, copy)) toClean.add(b);
                continue;
            }
            if (isOnline(b)) { if (copyExists) { m.kept++; m.keptOnline++; } continue; }
            if (b.originPath == null || b.originPath.isEmpty()) {
                if (copyExists) { m.kept++; m.keptNoOrigin++; } continue;
            }
            File origin = new File(b.originPath);
            if (copyExists && canon(origin).equals(canon(copy))) {
                if (copyExists) { m.kept++; m.keptMismatch++; } continue; // never delete the book itself
            }
            if (!origin.isFile() || !origin.canRead()) {
                if (copyExists) { m.kept++; m.keptMissing++; } continue;
            }
            long originLen = origin.length();
            if (originLen <= 0
                    || (b.originSize > 0 && originLen != b.originSize)
                    || (copyExists && originLen != copy.length())) {
                if (copyExists) { m.kept++; m.keptMismatch++; } continue;
            }
            b.ref = true;
            b.originSize = originLen;
            if (b.originName == null || b.originName.isEmpty())
                b.originName = origin.getName();
            m.switched++;
            if (copyExists) toClean.add(b);
            else b.file = "";
        }
        if (persist != null) persist.run(); // library now points at originals
        for (Book b : toClean) {
            File copy = new File(booksDir, b.file);
            long len = copy.isFile() ? copy.length() : 0;
            if (!copy.exists() || copy.delete()) {
                m.freedBytes += len;
                b.file = "";
            }
            // delete failed: keep b.file so a later run retries the cleanup
        }
        if (persist != null) persist.run();
        return m;
    }

    private static boolean originVerified(Book b, File copy) {
        if (b.originPath == null || b.originPath.isEmpty()) return false;
        File origin = new File(b.originPath);
        if (canon(origin).equals(canon(copy))) return false;
        if (!origin.isFile() || !origin.canRead()) return false;
        long len = origin.length();
        return len > 0 && (b.originSize <= 0 || len == b.originSize)
                && len == copy.length();
    }

    /** Total bytes of files directly inside a directory (books/, covers/). */
    public static long dirBytes(File dir) {
        long total = 0;
        try {
            File[] kids = dir == null ? null : dir.listFiles();
            if (kids != null) for (File k : kids) if (k.isFile()) total += k.length();
        } catch (Exception ignored) {}
        return total;
    }

    /** "৬৮৭ এমবি" / "687 MB" / "১.৫ জিবি" / "12 KB" — Bengali numerals in BN. */
    public static String fmtSize(long bytes, boolean en) {
        double v = Math.max(0, bytes);
        String unit;
        if (v < 1024) { unit = en ? " B" : " বাইট"; }
        else if (v < 1024.0 * 1024) { v /= 1024; unit = en ? " KB" : " কেবি"; }
        else if (v < 1024.0 * 1024 * 1024) { v /= 1024.0 * 1024; unit = en ? " MB" : " এমবি"; }
        else { v /= 1024.0 * 1024 * 1024; unit = en ? " GB" : " জিবি"; }
        String num = (v == Math.floor(v) || v >= 10)
                ? String.valueOf(Math.round(v))
                : String.format(java.util.Locale.ROOT, "%.1f", v);
        if (!en) {
            StringBuilder sb = new StringBuilder();
            for (char c : num.toCharArray())
                sb.append(c >= '0' && c <= '9' ? (char) ('০' + (c - '0'))
                        : c == '.' ? '.' : c);
            num = sb.toString();
        }
        return num + unit;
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
