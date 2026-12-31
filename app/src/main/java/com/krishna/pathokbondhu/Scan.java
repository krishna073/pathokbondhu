package com.krishna.pathokbondhu;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Auto-scan walker (pure Java, JVM-testable): finds book files under shared
 * storage. Skips hidden folders, Android/data+obb, caches/trash, junk sizes.
 */
public final class Scan {
    private Scan() {}

    public static final String[] EXTS = {"pdf", "epub", "mobi", "fb2", "txt",
            "html", "htm", "docx", "rtf", "cbz"};
    private static final Set<String> EXT_SET = new HashSet<>(Arrays.asList(EXTS));
    private static final Set<String> SKIP_DIRS = new HashSet<>(Arrays.asList(
            "android", ".thumbnails", ".trash", "trash", ".trashed", "cache",
            ".cache", "thumbnail", "thumbnails", ".git", "node_modules",
            ".recycle", "$recycle.bin", "system volume information"));
    static final long MIN_SIZE = 10L * 1024;      // below this: junk (except txt)
    static final long MAX_SIZE = 300L * 1024 * 1024;
    static final int MAX_DEPTH = 8;
    static final int MAX_FILES = 2000;

    public interface Progress {
        /** return false to cancel */
        boolean onFile(File f, int foundSoFar);
    }

    public static String extOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return ext.equals("htm") ? "html" : ext;
    }

    public static boolean isBookFile(File f) {
        if (f == null || !f.isFile()) return false;
        String name = f.getName();
        if (name.startsWith(".")) return false;
        String ext = extOf(name);
        if (!EXT_SET.contains(ext)) return false;
        long len = f.length();
        if (len <= 0 || len > MAX_SIZE) return false;
        if (len < MIN_SIZE && !ext.equals("txt")) return false;
        return true;
    }

    static boolean skipDir(File dir, int depth) {
        String name = dir.getName();
        String low = name.toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) return true;
        if (SKIP_DIRS.contains(low)) return true;
        if (low.contains("thumbnail") || low.contains("cache")) return true;
        return depth > MAX_DEPTH;
    }

    /**
     * Walk roots recursively; common book folders first is the caller's job
     * (pass them first, then the storage root — paths are de-duplicated here).
     */
    public static List<File> findBooks(List<File> roots, Set<String> ignorePaths,
                                       Progress progress) {
        List<File> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (File root : roots) {
            if (root == null || !root.exists()) continue;
            if (!walk(root, 0, ignorePaths, seen, out, progress)) break;
            if (out.size() >= MAX_FILES) break;
        }
        return out;
    }

    private static boolean walk(File f, int depth, Set<String> ignorePaths,
                                Set<String> seen, List<File> out, Progress progress) {
        if (out.size() >= MAX_FILES) return false;
        try {
            if (f.isDirectory()) {
                if (depth > 0 && skipDir(f, depth)) return true;
                File[] kids = f.listFiles();
                if (kids == null) return true;
                // folders after files? keep stable: sort by name
                Arrays.sort(kids, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                for (File k : kids) {
                    if (!walk(k, depth + 1, ignorePaths, seen, out, progress)) return false;
                }
                return true;
            }
            String path = f.getAbsolutePath();
            if (seen.contains(path)) return true;
            seen.add(path);
            if (ignorePaths != null && ignorePaths.contains(path)) return true;
            if (!isBookFile(f)) return true;
            out.add(f);
            return progress == null || progress.onFile(f, out.size());
        } catch (Exception e) {
            return true; // unreadable file/folder: skip, never crash the scan
        }
    }

    /** Normalized name key for dedupe: base name without extension, lowercased. */
    public static String nameKey(String fileName) {
        if (fileName == null) return "";
        String base = fileName.replaceAll("(?i)\\.[a-z0-9]+$", "");
        return base.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** Dedupe key: normalized name + exact size. */
    public static String dedupeKey(String fileName, long size) {
        return nameKey(fileName) + "|" + size;
    }
}
