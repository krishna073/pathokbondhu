package com.krishna.pathokbondhu;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Real book covers (v1.1): extracted/rendered once into app-private cache
 * (files/covers/<id>.jpg), loaded off the UI thread. Books without a cover
 * get a generated gradient cover with title + author. Never crashes.
 */
public final class Covers {
    private Covers() {}

    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Map<String, Bitmap> MEM =
            new LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) {
                    return size() > 24;
                }
            };

    public static File coversDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "covers");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File coverFile(Context ctx, Books.Book b) {
        return new File(coversDir(ctx), b.id + ".jpg");
    }

    public static void deleteCover(Context ctx, Books.Book b) {
        synchronized (MEM) { MEM.remove(b.id); }
        try { coverFile(ctx, b).delete(); } catch (Exception ignored) {}
    }

    /** Generate covers for every book missing one (e.g. v1.0 library after update). */
    public static void ensureAll(final Context ctx, final List<Books.Book> books,
                                 final Runnable onDone) {
        final Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            for (Books.Book b : new ArrayList<>(books)) ensureCover(app, b);
            if (onDone != null) onDone.run();
        });
    }

    /** Synchronous: returns cached cover file, generating it if needed. BG thread only. */
    public static File ensureCover(Context ctx, Books.Book b) {
        File out = coverFile(ctx, b);
        if (out.exists() && out.length() > 0) return out;
        try {
            Bitmap bmp = null;
            File bookFile = Books.bookFile(ctx, b); // original for reference books
            if (!bookFile.isFile()) bookFile = null; // missing original: generated cover
            if (bookFile == null) {
                bmp = null;
            } else if ("pdf".equals(b.type)) {
                bmp = pdfFirstPage(bookFile);
            } else {
                byte[] raw = Extract.coverBytes(bookFile, b.type);
                if (raw != null) bmp = decodeDownscaled(raw, 640);
            }
            if (bmp == null) bmp = generatedCover(b.title, b.author);
            Bitmap scaled = scaleToWidth(bmp, 480);
            File tmp = new File(out.getParentFile(), b.id + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos);
            }
            if (!tmp.renameTo(out)) {
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos);
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
            // UI falls back to the drawn gradient placeholder
        }
        return out;
    }

    private static Bitmap pdfFirstPage(File f) {
        ParcelFileDescriptor fd = null;
        PdfRenderer renderer = null;
        try {
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            if (renderer.getPageCount() == 0) return null;
            PdfRenderer.Page page = renderer.openPage(0);
            int w = 480;
            int h = Math.max(1, (int) ((long) w * page.getHeight()
                    / Math.max(1, page.getWidth())));
            h = Math.min(h, 900);
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(0xFFFFFFFF);
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            page.close();
            return bmp;
        } catch (Exception e) {
            return null;
        } finally {
            try { if (renderer != null) renderer.close(); } catch (Exception ignored) {}
            try { if (fd != null) fd.close(); } catch (Exception ignored) {}
        }
    }

    static Bitmap decodeDownscaled(byte[] raw, int maxDim) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim)
                sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
            if (bmp == null) return null;
            return scaleToWidth(bmp, Math.min(maxDim, bmp.getWidth()));
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap scaleToWidth(Bitmap bmp, int width) {
        if (bmp.getWidth() <= width) return bmp;
        int h = Math.max(1, (int) ((long) width * bmp.getHeight() / bmp.getWidth()));
        return Bitmap.createScaledBitmap(bmp, width, h, true);
    }

    /** Gradient cover with title + author, for books that have no cover image. */
    public static Bitmap generatedCover(String title, String author) {
        int w = 480, h = 672;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int[] pair = Books.coverGradient(title);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, pair[0], pair[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        // spine
        p.setColor(0x55000000);
        c.drawRect(0, 0, 26, h, p);
        p.setColor(0x33FFFFFF);
        c.drawRect(26, 0, 30, h, p);
        // inner border
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(0x88FFFFFF);
        c.drawRoundRect(new RectF(52, 36, w - 36, h - 36), 18, 18, p);
        p.setStyle(Paint.Style.FILL);
        // title
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(0xFFFFF8EB);
        tp.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        tp.setTextAlign(Paint.Align.CENTER);
        String t = title == null || title.trim().isEmpty() ? "বই" : title.trim();
        float size = 52f;
        List<String> lines;
        do {
            tp.setTextSize(size);
            lines = wrap(t, tp, w - 150);
            size -= 4f;
        } while (lines.size() > 5 && size > 26f);
        float y = 120f;
        for (String line : lines) {
            c.drawText(line, w / 2f + 12, y, tp);
            y += tp.getTextSize() * 1.35f;
        }
        // ornament line
        p.setColor(0xFFFFDC96);
        c.drawRect(w / 2f - 36, y + 6, w / 2f + 60, y + 11, p);
        // author
        if (author != null && !author.trim().isEmpty()) {
            Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
            ap.setColor(0xFFF5E9D5);
            ap.setTextSize(32f);
            ap.setTextAlign(Paint.Align.CENTER);
            List<String> alines = wrap(author.trim(), ap, w - 150);
            float ay = h - 70f - (alines.size() - 1) * 42f;
            for (String line : alines) {
                c.drawText(line, w / 2f + 12, ay, ap);
                ay += 42f;
            }
        }
        return bmp;
    }

    private static List<String> wrap(String text, Paint paint, float maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String trial = cur.length() == 0 ? word : cur + " " + word;
            if (paint.measureText(trial) <= maxWidth || cur.length() == 0) {
                cur = new StringBuilder(trial);
            } else {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        if (lines.isEmpty()) lines.add(text);
        return lines;
    }

    /**
     * v1.6 online shelf cover: download the source's real cover once into
     * the covers cache, then reuse it (also offline). Books without a
     * cover URL keep the generated title-cover placeholder. Never crashes;
     * a failed download just leaves the placeholder.
     */
    public static void loadOnlineCover(final Context ctx, final Online.Item item,
                                       final ImageView image, final View placeholder) {
        if (item == null || item.coverUrl == null || item.coverUrl.isEmpty()) return;
        final String key = "online-" + Math.abs(item.coverUrl.hashCode());
        image.setTag(key);
        synchronized (MEM) {
            Bitmap hit = MEM.get(key);
            if (hit != null) {
                image.setImageBitmap(hit);
                if (placeholder != null) placeholder.setVisibility(View.GONE);
                return;
            }
        }
        final Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            Bitmap bmp = null;
            try {
                File cached = new File(coversDir(app), key + ".jpg");
                if (cached.exists() && cached.length() > 0) {
                    bmp = BitmapFactory.decodeFile(cached.getAbsolutePath());
                }
                if (bmp == null) {
                    byte[] raw = Online.fetchBytes(new Online.Call(), item.coverUrl,
                            2L * 1024 * 1024);
                    bmp = decodeDownscaled(raw, 480);
                    if (bmp != null) {
                        File tmp = new File(cached.getParentFile(), key + ".tmp");
                        try (FileOutputStream fos = new FileOutputStream(tmp)) {
                            bmp.compress(Bitmap.CompressFormat.JPEG, 86, fos);
                        }
                        if (!tmp.renameTo(cached)) tmp.delete();
                    }
                }
            } catch (Exception ignored) {
                // placeholder (generated title cover) stays
            }
            if (bmp == null) return;
            final Bitmap show = bmp;
            synchronized (MEM) { MEM.put(key, show); }
            image.post(() -> {
                if (key.equals(image.getTag())) {
                    image.setImageBitmap(show);
                    if (placeholder != null) placeholder.setVisibility(View.GONE);
                }
            });
        });
    }

    /**
     * Load the real cover into the ImageView off-thread; placeholder stays
     * visible until the bitmap arrives (and forever if generation fails).
     */
    public static void loadInto(final Context ctx, final Books.Book b,
                                final ImageView image, final View placeholder) {
        if (b == null || b.id == null || b.id.isEmpty())
            return; // reference books have no app copy file name (v1.5)
        final String id = b.id;
        image.setTag(id);
        synchronized (MEM) {
            Bitmap hit = MEM.get(id);
            if (hit != null) {
                image.setImageBitmap(hit);
                if (placeholder != null) placeholder.setVisibility(View.GONE);
                return;
            }
        }
        final Context app = ctx.getApplicationContext();
        POOL.execute(() -> {
            File f = ensureCover(app, b);
            Bitmap bmp = null;
            try {
                if (f.exists() && f.length() > 0)
                    bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            } catch (Exception ignored) {}
            if (bmp == null) return;
            final Bitmap show = bmp;
            synchronized (MEM) { MEM.put(id, show); }
            image.post(() -> {
                if (id.equals(image.getTag())) {
                    image.setImageBitmap(show);
                    if (placeholder != null) placeholder.setVisibility(View.GONE);
                }
            });
        });
    }
}
