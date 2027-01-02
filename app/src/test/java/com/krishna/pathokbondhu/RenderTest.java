package com.krishna.pathokbondhu;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w412dp-h915dp-xxhdpi",
        manifest = "/home/hatch/workspace/book-app/.build/build16/AndroidManifest.xml",
        resourceDir = "/home/hatch/workspace/book-app/app/src/main/res")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenderTest {
    static final String TESTDATA = "/home/hatch/workspace/book-app/testdata";

    static void copy(File src, File dest) throws Exception {
        try (InputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }

    static Books.Book seedBook(Context ctx, String id, String title, String author,
                               String type, String sample, double progress,
                               boolean fav, long lastOpened) throws Exception {
        Books.Book b = new Books.Book();
        b.id = id; b.title = title; b.author = author; b.type = type;
        b.file = id + "." + type; b.progress = progress; b.fav = fav;
        b.lastOpened = lastOpened; b.added = lastOpened;
        copy(new File(TESTDATA, sample), new File(Books.booksDir(ctx), b.file));
        return b;
    }

    /** Fake heart backend: tests never hit the real counter. */
    static final class FakeHeart implements Heart.Api {
        long count = 20;
        boolean online = true;
        int gives = 0, fetches = 0;
        @Override public long fetchCount() throws Exception {
            fetches++;
            if (!online) throw new java.io.IOException("offline");
            return count;
        }
        @Override public long giveHeart() throws Exception {
            gives++;
            if (!online) throw new java.io.IOException("offline");
            return ++count;
        }
    }
    static final FakeHeart FAKE_HEART = new FakeHeart();

    static List<Books.Book> seed(Context ctx) throws Exception {
        FAKE_HEART.count = 20; FAKE_HEART.online = true;
        FAKE_HEART.gives = 0; FAKE_HEART.fetches = 0;
        MainActivity.heartApi = FAKE_HEART;
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("nocopy_migration_done", true)
                // heart popup already settled for this version in
                // non-heart tests; heart test sets its own state
                .putInt("heart_last_seen_version", Version.CODE)
                .remove("paged_scroll_mode").commit(); // default page mode
        long now = System.currentTimeMillis();
        List<Books.Book> list = new ArrayList<>();
        list.add(seedBook(ctx, "s1", "গল্পগুচ্ছ", "রবীন্দ্রনাথ ঠাকুর", "epub",
                "sample.epub", 0.38, true, now));
        list.add(seedBook(ctx, "s2", "দেবদাস", "শরৎচন্দ্র চট্টোপাধ্যায়", "txt",
                "sample.txt", 0.72, false, now - 100000));
        list.add(seedBook(ctx, "s3", "নমুনা কমিক", "", "cbz",
                "sample.cbz", 0.5, false, now - 200000));
        list.add(seedBook(ctx, "s4", "নমুনা PDF", "", "pdf",
                "sample.pdf", 0, false, 0));
        Books.save(ctx, list);
        return list;
    }

    static int countImages(View v) {
        int n = v instanceof android.widget.ImageView ? 1 : 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) n += countImages(g.getChildAt(i));
        }
        return n;
    }

    static TextView findText(View v, String needle) {
        if (v instanceof TextView
                && ((TextView) v).getText().toString().contains(needle))
            return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView f = findText(g.getChildAt(i), needle);
                if (f != null) return f;
            }
        }
        return null;
    }

    static View findByClass(View v, Class<?> cls) {
        if (cls.isInstance(v)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = findByClass(g.getChildAt(i), cls);
                if (f != null) return f;
            }
        }
        return null;
    }

    static void swipe(View v, float fromX, float toX) {
        long t = android.os.SystemClock.uptimeMillis();
        float y = 600f;
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, fromX, y, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t + 90, android.view.MotionEvent.ACTION_MOVE,
                (fromX + toX) / 2, y + 8, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t + 180, android.view.MotionEvent.ACTION_UP, toX, y + 12, 0));
        ShadowLooper.idleMainLooper();
    }

    /** Quick tap at x (100ms, no movement). */
    static void tap(View v, float x) {
        long t = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, x, 600f, 0));
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t + 100, android.view.MotionEvent.ACTION_UP, x, 600f, 0));
        ShadowLooper.idleMainLooper();
    }

    /** Press at x, hold holdMs (clock advanced), release. */
    static void hold(View v, float x, long holdMs) {
        long t = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, x, 600f, 0));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(holdMs));
        ShadowLooper.idleMainLooper();
        long t2 = android.os.SystemClock.uptimeMillis();
        v.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t2, android.view.MotionEvent.ACTION_UP, x, 600f, 0));
        ShadowLooper.idleMainLooper();
    }

    static void render(MainActivity a, String outPath) throws Exception {
        ShadowLooper.idleMainLooper();
        View decor = a.getWindow().getDecorView();
        int w = 412 * 3, h = 915 * 3;
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(bmp));
        File out = new File(outPath);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
        java.util.Set<Integer> colors = new java.util.HashSet<>();
        for (int y = 0; y < h; y += 4) for (int x = 0; x < w; x += 4)
            colors.add(bmp.getPixel(x, y));
        System.out.println("RENDER " + outPath + " colors=" + colors.size());
        assertTrue("screen looks blank: " + outPath, colors.size() > 8);
    }

    static void renderView(View decor, String outPath) throws Exception {
        ShadowLooper.idleMainLooper();
        int w = 412 * 3, h = 915 * 3;
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, w, h);
        ShadowLooper.idleMainLooper();
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(bmp));
        try (FileOutputStream fos = new FileOutputStream(new File(outPath))) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
        }
        System.out.println("RENDER-VIEW " + outPath);
    }

    @Test public void screensRender() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        boolean en = "en".equals(System.getProperty("render.lang", "bn"));
        int theme = Integer.parseInt(System.getProperty("render.theme", "0"));
        String screenName = System.getProperty("render.screen", "home");
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", en).putInt("theme", theme).commit();
        List<Books.Book> seeded = seed(ctx);
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        View decor = a.getWindow().getDecorView();
        assertNotNull("app title missing", findText(decor, en ? "PathokBondhu" : "পাঠকবন্ধু"));

        switch (screenName) {
            case "library":
                a.show(MainActivity.SCREEN_LIBRARY);
                ShadowLooper.idleMainLooper();
                assertNotNull(findText(a.getWindow().getDecorView(), "গল্পগুচ্ছ"));
                assertNotNull(findText(a.getWindow().getDecorView(), "38%"));
                break;
            case "scan":
                a.scanning = true; a.scanFound = 12; a.scanAdded = 8;
                a.scanFoundList.add(new String[]{"থাংলিয়ানা", "epub", "added"});
                a.scanFoundList.add(new String[]{"গল্পগুচ্ছ", "epub", "exists"});
                a.show(MainActivity.SCREEN_HOME);
                ShadowLooper.idleMainLooper();
                assertNotNull("scan progress missing", findText(
                        a.getWindow().getDecorView(), "স্ক্যান চলছে"));
                assertNotNull(findText(a.getWindow().getDecorView(), "যোগ হয়েছে"));
                break;
            case "online":
                a.show(MainActivity.SCREEN_ONLINE);
                ShadowLooper.idleMainLooper();
                assertNotNull(findText(a.getWindow().getDecorView(),
                        en ? "Project Gutenberg" : "বাংলা উইকিসংকলন"));
                // v1.6: popular shelf is already there, no search needed;
                // seeded গল্পগুচ্ছ/দেবদাস are owned, others offer download
                assertNotNull("popular shelf head missing", findText(
                        a.getWindow().getDecorView(),
                        en ? "Popular Bangla books" : "জনপ্রিয় বাংলা বই"));
                assertNotNull("shelf book missing", findText(
                        a.getWindow().getDecorView(), "শ্রীকান্ত"));
                assertNotNull("owned label missing", findText(
                        a.getWindow().getDecorView(),
                        en ? "In your library" : "লাইব্রেরিতে আছে"));
                assertNotNull("download label missing", findText(
                        a.getWindow().getDecorView(), en ? "Download" : "নামাও"));
                break;
            case "settings":
                a.show(MainActivity.SCREEN_SETTINGS);
                ShadowLooper.idleMainLooper();
                assertNotNull(findText(a.getWindow().getDecorView(), "Developed by Krishna Dhar"));
                assertNotNull(findText(a.getWindow().getDecorView(), Version.NAME));
                assertNotNull("storage card missing", findText(
                        a.getWindow().getDecorView(), en ? "Storage" : "জায়গা"));
                assertNotNull("autoscan toggle missing", findText(
                        a.getWindow().getDecorView(), en ? "Auto scan" : "অটো স্ক্যান"));
                assertNotNull("stats card missing in settings", findText(
                        a.getWindow().getDecorView(), en ? "Reading stats" : "পড়ার হিসাব"));
                break;
            case "reader":
                a.openBook(seeded.get(0));
                // reader loads text on a thread; wait for it
                for (int i = 0; i < 50; i++) {
                    Thread.sleep(100);
                    ShadowLooper.idleMainLooper();
                    if (findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) break;
                }
                assertNotNull("reader text missing",
                        findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে"));
                assertTrue("epub inline image missing",
                        countImages(a.getWindow().getDecorView()) >= 1);
                break;
            case "cbz":
                a.openBook(seeded.get(2));
                for (int i = 0; i < 50; i++) {
                    Thread.sleep(100);
                    ShadowLooper.idleMainLooper();
                    if (findText(a.getWindow().getDecorView(), "/ 3") != null) break;
                }
                assertNotNull("cbz page label missing",
                        findText(a.getWindow().getDecorView(), "/ 3"));
                break;
            default: // home
                assertNotNull(findText(decor, en ? "Continue reading" : "পড়া চালিয়ে যান"));
                assertNotNull(findText(decor, en ? "Recent" : "সম্প্রতি পড়া"));
                assertNotNull(findText(decor, en ? "My books" : "আমার বই"));
                assertNotNull(findText(decor, en ? "Online library" : "অনলাইন লাইব্রেরি"));
                assertNotNull(findText(decor, "গল্পগুচ্ছ"));
                assertNotNull("scan card missing", findText(decor,
                        en ? "Find all books" : "ফোনের সব বই"));
                assertNotNull("stats card missing", findText(decor,
                        en ? "Reading stats" : "পড়ার হিসাব"));
                assertNotNull("stats streak missing", findText(decor,
                        en ? "Reading streak" : "টানা পড়া"));
        }
        // wait for background cover generation, then re-show so covers load
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100);
            ShadowLooper.idleMainLooper();
            boolean all = true;
            for (Books.Book b : seeded) {
                File cf = Covers.coverFile(ctx, b);
                if (!cf.exists() || cf.length() == 0) all = false;
            }
            if (all) break;
        }
        for (Books.Book b : seeded) {
            File cf = Covers.coverFile(ctx, b);
            assertTrue("cover missing for " + b.title, cf.exists() && cf.length() > 500);
            android.graphics.Bitmap bmp =
                    android.graphics.BitmapFactory.decodeFile(cf.getAbsolutePath());
            assertNotNull("cover not decodable " + b.title, bmp);
            assertTrue("cover too small " + b.title, bmp.getWidth() >= 100);
            System.out.println("COVER " + b.title + " " + bmp.getWidth() + "x"
                    + bmp.getHeight() + " " + cf.length() + "B");
        }
        if (!screenName.equals("reader") && !screenName.equals("cbz")) {
            int scr = screenName.equals("library") ? MainActivity.SCREEN_LIBRARY
                    : screenName.equals("online") ? MainActivity.SCREEN_ONLINE
                    : screenName.equals("settings") ? MainActivity.SCREEN_SETTINGS
                    : MainActivity.SCREEN_HOME; // scan state re-shows home too
            a.show(scr);
            Thread.sleep(600);
            ShadowLooper.idleMainLooper();
        }
        render(a, System.getProperty("render.out",
                "/home/hatch/workspace/book-app/test-render-home-bn.png"));
    }

    @Test public void swipeTurnsPageAndScrollsText() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 2).commit();
        List<Books.Book> seeded = seed(ctx);
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();

        // CBZ paged reader: swipe left = next, right = previous, clamp at first
        a.openBook(seeded.get(2));
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "1 / 3") != null) break;
        }
        assertNotNull("cbz page 1 label", findText(a.getWindow().getDecorView(), "1 / 3"));
        View pageArea = findByClass(a.getWindow().getDecorView(), SwipeFrameLayout.class);
        assertNotNull("swipe page area missing", pageArea);
        swipe(pageArea, 900f, 200f); // left
        for (int i = 0; i < 30; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "2 / 3") != null) break;
        }
        assertNotNull("swipe left -> page 2", findText(a.getWindow().getDecorView(), "2 / 3"));
        swipe(pageArea, 200f, 900f); // right
        assertNotNull("swipe right -> page 1", findText(a.getWindow().getDecorView(), "1 / 3"));
        swipe(pageArea, 200f, 900f); // right at first page: stays, no wrap/crash
        assertNotNull("first page clamp", findText(a.getWindow().getDecorView(), "1 / 3"));
        swipe(pageArea, 600f, 560f); // tiny touch: ignored
        assertNotNull("small touch ignored", findText(a.getWindow().getDecorView(), "1 / 3"));
        // CBZ 2-second hold: plain message, no copy (v1.8)
        hold(pageArea, 600f, 2100);
        ShadowLooper.idleMainLooper();
        String toast = org.robolectric.shadows.ShadowToast.getTextOfLatestToast();
        System.out.println("CBZ LONGPRESS toast=" + toast);
        assertNotNull(toast);
        assertTrue(toast.contains("কপি করা যায় না"));
        System.out.println("SWIPE CBZ OK");

        // Text reader: swipe left scrolls one screenful down
        Books.Book longBook = new Books.Book();
        longBook.id = "long1"; longBook.title = "লম্বা বই"; longBook.author = "";
        longBook.type = "txt"; longBook.file = "long1.txt";
        longBook.lastOpened = System.currentTimeMillis(); longBook.added = longBook.lastOpened;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; i++)
            sb.append("পাঠকবন্ধুতে বই পড়া সহজ, লাইন ").append(i).append("\n\n");
        try (FileOutputStream fos = new FileOutputStream(
                new File(Books.booksDir(ctx), longBook.file))) {
            fos.write(sb.toString().getBytes("UTF-8"));
        }
        List<Books.Book> all = new ArrayList<>(seeded);
        all.add(longBook);
        Books.save(ctx, all);
        a.openBook(longBook);
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "লাইন 399") != null
                    || findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) break;
        }
        render(a, "/home/hatch/workspace/book-app/test-render-reader-themeC.png");
        View scroll = findByClass(a.getWindow().getDecorView(), SwipeScrollView.class);
        assertNotNull("swipe scroll view missing", scroll);
        android.widget.ScrollView sv = (android.widget.ScrollView) scroll;
        assertEquals(0, sv.getScrollY());
        swipe(scroll, 900f, 200f); // left = page down
        for (int i = 0; i < 60 && sv.getScrollY() == 0; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
            sv.computeScroll();
            View decor = a.getWindow().getDecorView();
            decor.draw(new Canvas(Bitmap.createBitmap(
                    Math.max(1, decor.getWidth()), Math.max(1, decor.getHeight()),
                    Bitmap.Config.ARGB_8888)));
            Thread.sleep(20);
        }
        System.out.println("SWIPE TEXT scrollY=" + sv.getScrollY()
                + " height=" + sv.getHeight());
        assertTrue("swipe left scrolls text down", sv.getScrollY() > 0);
        // text selection: yellow highlight set on reader text
        TextView body = findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে");
        assertNotNull(body);
        assertEquals(0x8CFFD54F, body.getHighlightColor());
        System.out.println("SELECTION HIGHLIGHT OK");
    }

    @Test public void tapSidesAndTwoSecondCopy() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 0).commit();
        List<Books.Book> seeded = seed(ctx);
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();

        // --- CBZ page reader: tap sides turn, middle does nothing ---
        a.openBook(seeded.get(2));
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "1 / 3") != null) break;
        }
        View pageArea = findByClass(a.getWindow().getDecorView(), SwipeFrameLayout.class);
        assertNotNull(pageArea);
        float w = pageArea.getWidth();
        assertTrue("page area laid out", w > 300);
        tap(pageArea, w * 0.9f); // right side = next
        assertNotNull("tap right -> page 2", findText(a.getWindow().getDecorView(), "2 / 3"));
        tap(pageArea, w * 0.5f); // middle = nothing
        assertNotNull("tap middle stays", findText(a.getWindow().getDecorView(), "2 / 3"));
        tap(pageArea, w * 0.1f); // left side = previous
        assertNotNull("tap left -> page 1", findText(a.getWindow().getDecorView(), "1 / 3"));
        tap(pageArea, w * 0.1f); // clamp at first
        assertNotNull("tap left clamp", findText(a.getWindow().getDecorView(), "1 / 3"));
        tap(pageArea, w * 0.9f);
        tap(pageArea, w * 0.9f);
        assertNotNull("tap right -> page 3", findText(a.getWindow().getDecorView(), "3 / 3"));
        tap(pageArea, w * 0.9f); // clamp at last
        assertNotNull("tap right clamp", findText(a.getWindow().getDecorView(), "3 / 3"));
        tap(pageArea, w * 0.1f);
        tap(pageArea, w * 0.1f);
        assertNotNull("back to page 1", findText(a.getWindow().getDecorView(), "1 / 3"));

        // short hold (1s) on right side: no copy message, no page turn
        org.robolectric.shadows.ShadowToast.reset();
        hold(pageArea, w * 0.9f, 1000);
        assertNull("1s hold: no copy toast",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertNotNull("1s hold: no page turn", findText(a.getWindow().getDecorView(), "1 / 3"));
        // full 2s hold: copy message fires; release must not turn page
        hold(pageArea, w * 0.9f, 2100);
        String toast = org.robolectric.shadows.ShadowToast.getTextOfLatestToast();
        System.out.println("CBZ 2S HOLD toast=" + toast);
        assertNotNull(toast);
        assertTrue(toast.contains("কপি করা যায় না"));
        assertNotNull("2s hold release: no page turn",
                findText(a.getWindow().getDecorView(), "1 / 3"));
        // hold cancelled by movement: press, move far, wait, release
        org.robolectric.shadows.ShadowToast.reset();
        long t = android.os.SystemClock.uptimeMillis();
        pageArea.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, w * 0.5f, 600f, 0));
        pageArea.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t + 100, android.view.MotionEvent.ACTION_MOVE, w * 0.5f + 200, 600f, 0));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2200));
        ShadowLooper.idleMainLooper();
        assertNull("moved hold: no copy toast",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        pageArea.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_CANCEL, w * 0.5f + 200, 600f, 0));
        ShadowLooper.idleMainLooper();
        System.out.println("TAP+HOLD CBZ OK");

        // --- text reader gesture timing with a recording child ---
        final java.util.List<Integer> childActions = new ArrayList<>();
        final int[] tapDir = {0};
        final boolean[] suppressTap = {false};
        SwipeScrollView unit = new SwipeScrollView(ctx);
        View recorder = new View(ctx) {
            @Override public boolean onTouchEvent(android.view.MotionEvent ev) {
                childActions.add(ev.getActionMasked());
                return true;
            }
        };
        recorder.setMinimumHeight(3000);
        recorder.setLayoutParams(new android.widget.ScrollView.LayoutParams(1080, 3000));
        unit.addView(recorder);
        unit.setSwipeListener(dir -> {}, 150);
        unit.setTapListener(dir -> tapDir[0] = dir);
        unit.setTouchDownListener(() -> suppressTap[0]);
        unit.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY));
        unit.layout(0, 0, 1080, 800);
        // 1s hold in middle: child never sees the touch (no selection popup)
        hold(unit, 540f, 1000);
        assertTrue("1s text hold: child untouched", childActions.isEmpty());
        assertEquals("1s text hold: no tap", 0, tapDir[0]);
        // 2.2s hold: touch handed over so system selection can start
        long t3 = android.os.SystemClock.uptimeMillis();
        unit.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t3, t3, android.view.MotionEvent.ACTION_DOWN, 540f, 600f, 0));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(1000));
        ShadowLooper.idleMainLooper();
        assertTrue("still held back at 1s", childActions.isEmpty());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(1200));
        ShadowLooper.idleMainLooper();
        assertFalse("handed over by 2.2s for selection", childActions.isEmpty());
        assertEquals(android.view.MotionEvent.ACTION_DOWN,
                (int) childActions.get(0));
        unit.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t3, android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, 540f, 600f, 0));
        ShadowLooper.idleMainLooper();
        assertEquals("hold release: no tap turn", 0, tapDir[0]);
        // tap zones on text view
        childActions.clear();
        tap(unit, 100f);
        assertEquals("text tap left = prev", -1, tapDir[0]);
        tap(unit, 980f);
        assertEquals("text tap right = next", 1, tapDir[0]);
        tapDir[0] = 0;
        tap(unit, 540f);
        assertEquals("text tap middle = nothing", 0, tapDir[0]);
        assertTrue("taps never reach child", childActions.isEmpty());
        // auto-scroll stop tap: suppressed, no turn
        suppressTap[0] = true;
        tap(unit, 980f);
        assertEquals("auto-scroll tap: no turn", 0, tapDir[0]);
        suppressTap[0] = false;
        System.out.println("TEXT GESTURE UNIT OK");

        // --- text reader in activity: tap turns screenful, auto-scroll tap stops ---
        Books.Book longBook = new Books.Book();
        longBook.id = "long3"; longBook.title = "লম্বা বই"; longBook.author = "";
        longBook.type = "txt"; longBook.file = "long3.txt";
        longBook.lastOpened = System.currentTimeMillis(); longBook.added = longBook.lastOpened;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; i++)
            sb.append("পাঠকবন্ধুতে বই পড়া সহজ, লাইন ").append(i).append("\n\n");
        try (FileOutputStream fos = new FileOutputStream(
                new File(Books.booksDir(ctx), longBook.file))) {
            fos.write(sb.toString().getBytes("UTF-8"));
        }
        List<Books.Book> all = new ArrayList<>(seeded);
        all.add(longBook);
        Books.save(ctx, all);
        a.openBook(longBook);
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) break;
        }
        View scroll = findByClass(a.getWindow().getDecorView(), SwipeScrollView.class);
        assertNotNull(scroll);
        android.widget.ScrollView sv = (android.widget.ScrollView) scroll;
        float sw = scroll.getWidth();
        assertEquals(0, sv.getScrollY());
        tap(scroll, sw * 0.5f); // middle: nothing
        assertEquals("text middle tap stays", 0, sv.getScrollY());
        tap(scroll, sw * 0.9f); // right: one screenful down
        for (int i = 0; i < 60 && sv.getScrollY() == 0; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
            Thread.sleep(20);
        }
        int afterTap = sv.getScrollY();
        System.out.println("TEXT TAP scrollY=" + afterTap);
        assertTrue("tap right scrolls text down", afterTap > 0);
        tap(scroll, sw * 0.1f); // left: back up
        for (int i = 0; i < 60 && sv.getScrollY() >= afterTap; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
            Thread.sleep(20);
        }
        assertTrue("tap left scrolls text up", sv.getScrollY() < afterTap);
        // auto-scroll: tap stops it without also turning a page
        a.startAutoScroll();
        ShadowLooper.idleMainLooper();
        assertTrue("auto-scroll running", a.autoScrolling);
        int beforeStopTap = sv.getScrollY();
        tap(scroll, sw * 0.9f);
        assertFalse("tap stops auto-scroll", a.autoScrolling);
        for (int i = 0; i < 10; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
        }
        System.out.println("AUTOSCROLL TAP scrollY before=" + beforeStopTap
                + " after=" + sv.getScrollY());
        assertTrue("auto-scroll tap does not turn page",
                sv.getScrollY() - beforeStopTap < sv.getHeight() / 2);
        System.out.println("TAP+HOLD TEXT OK");
    }

    @Test public void readerToolsBrightnessAutoScrollStats() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        java.util.TimeZone zone = java.util.TimeZone.getDefault();
        String today = Stats.dayKey(System.currentTimeMillis(), zone);
        java.util.Map<String, long[]> sm = new java.util.TreeMap<>();
        Stats.add(sm, Stats.shiftDay(today, -1, zone), 1200, 7);
        Stats.add(sm, today, 2700, 12);
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 2)
                .putInt("brightness_slider", 20)
                .putString("reading_stats", Stats.serialize(sm)).commit();
        List<Books.Book> seeded = seed(ctx);
        // long text book for auto-scroll
        Books.Book longBook = new Books.Book();
        longBook.id = "long2"; longBook.title = "লম্বা বই"; longBook.author = "";
        longBook.type = "txt"; longBook.file = "long2.txt";
        longBook.lastOpened = System.currentTimeMillis();
        longBook.added = longBook.lastOpened;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; i++)
            sb.append("পাঠকবন্ধুতে বই পড়া সহজ, লাইন ").append(i).append("\n\n");
        try (FileOutputStream fos = new FileOutputStream(
                new File(Books.booksDir(ctx), longBook.file))) {
            fos.write(sb.toString().getBytes("UTF-8"));
        }
        List<Books.Book> all = new ArrayList<>(seeded);
        all.add(longBook);
        Books.save(ctx, all);

        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        // stats card on home with Bengali numerals: আজ ৪৫ মিনিট, টানা ২ দিন
        assertNotNull("stats today bn", findText(a.getWindow().getDecorView(), "৪৫ মিনিট"));
        assertNotNull("stats streak bn", findText(a.getWindow().getDecorView(), "২ দিন"));
        render(a, "/home/hatch/workspace/book-app/test-render-stats-bn.png");

        a.openBook(longBook);
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) break;
        }
        // brightness override applied in reader (slider 20 -> ~0.216)
        float bright = a.getWindow().getAttributes().screenBrightness;
        System.out.println("BRIGHTNESS in reader=" + bright);
        assertTrue("brightness override", Math.abs(bright
                - ReaderTools.brightnessForSlider(20)) < 0.01f);
        // open tools panel via ☀
        TextView sun = findText(a.getWindow().getDecorView(), "☀");
        assertNotNull("tools button missing", sun);
        sun.performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull("brightness slider label", findText(
                a.getWindow().getDecorView(), "উজ্জ্বলতা"));
        assertNotNull("seekbar missing", findByClass(
                a.getWindow().getDecorView(), android.widget.SeekBar.class));
        TextView startBtn = findText(a.getWindow().getDecorView(), "অটো-স্ক্রল চালু");
        assertNotNull("auto-scroll button missing", startBtn);
        render(a, "/home/hatch/workspace/book-app/test-render-reader-tools-bn.png");

        View scroll = findByClass(a.getWindow().getDecorView(), SwipeScrollView.class);
        android.widget.ScrollView sv = (android.widget.ScrollView) scroll;
        assertEquals(0, sv.getScrollY());
        startBtn.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("auto-scroll running", a.autoScrolling);
        for (int i = 0; i < 80 && sv.getScrollY() == 0; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
            Thread.sleep(20);
        }
        System.out.println("AUTOSCROLL scrollY=" + sv.getScrollY());
        assertTrue("auto-scroll advances", sv.getScrollY() > 0);
        // touching the screen pauses it
        long t = android.os.SystemClock.uptimeMillis();
        scroll.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, 500f, 600f, 0));
        ShadowLooper.idleMainLooper();
        assertFalse("touch pauses auto-scroll", a.autoScrolling);
        // leaving reader restores system brightness
        a.show(MainActivity.SCREEN_HOME);
        ShadowLooper.idleMainLooper();
        assertEquals(-1f, a.getWindow().getAttributes().screenBrightness, 0.001f);
        System.out.println("READER TOOLS OK");
    }


    static int countClass(View v, Class<?> cls) {
        int n = cls.isInstance(v) ? 1 : 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++)
                n += countClass(g.getChildAt(i), cls);
        }
        return n;
    }

    static void waitReaderText(MainActivity a) throws Exception {
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100);
            ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) return;
        }
        fail("reader text never loaded");
    }

    @Test public void nightModeToggleWarmthAndPersistence() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs = ctx.getSharedPreferences(
                "pathokbondhu", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("lang_en", false).putInt("theme", 2)
                .putBoolean("night_mode", false).remove("night_strength").commit();
        List<Books.Book> seeded = seed(ctx);
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        a.openBook(seeded.get(0)); // epub with inline image
        waitReaderText(a);
        render(a, "/home/hatch/workspace/book-app/test-render-night-off-bn.png");
        int themeInk = MainActivity.THEMES[2].ink;
        TextView bodyOff = findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে");
        assertEquals("night off = theme ink", themeInk,
                bodyOff.getCurrentTextColor());

        // moon button beside ☀ toggles on, remembered in prefs
        TextView moon = findText(a.getWindow().getDecorView(), "☾");
        assertNotNull("moon button missing", moon);
        // v1.11: ☀ ☾ ⚑ full 48dp touch targets, moon clear of ⚑
        float density = a.getResources().getDisplayMetrics().density;
        TextView sunBtn = findText(a.getWindow().getDecorView(), "☀");
        TextView bmBtn = findText(a.getWindow().getDecorView(), "⚑");
        assertNotNull("sun button missing", sunBtn);
        assertNotNull("bookmark button missing", bmBtn);
        for (TextView btn : new TextView[]{sunBtn, moon, bmBtn}) {
            assertTrue("touch target width >=48dp: " + btn.getText()
                            + " w=" + btn.getWidth(),
                    btn.getWidth() >= Math.round(48 * density));
            assertTrue("touch target height >=48dp: " + btn.getText()
                            + " h=" + btn.getHeight(),
                    btn.getHeight() >= Math.round(48 * density));
        }
        int[] moonLoc = new int[2]; moon.getLocationOnScreen(moonLoc);
        int[] bmLoc = new int[2]; bmBtn.getLocationOnScreen(bmLoc);
        assertTrue("moon right edge clear of bookmark left edge",
                moonLoc[0] + moon.getWidth() <= bmLoc[0]);
        int[] sunLoc = new int[2]; sunBtn.getLocationOnScreen(sunLoc);
        assertTrue("sun right edge clear of moon left edge",
                sunLoc[0] + sunBtn.getWidth() <= moonLoc[0]);
        moon.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("night pref on", prefs.getBoolean("night_mode", false));
        waitReaderText(a);
        TextView bodyOn = findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে");
        int expectInk = NightMode.pageInk(NightMode.STRENGTH_DEFAULT);
        assertEquals("night on = dark brown ink on light cream", expectInk,
                bodyOn.getCurrentTextColor());
        render(a, "/home/hatch/workspace/book-app/test-render-night-on-bn.png");

        // tools panel: নাইট মোড toggle + উষ্ণতা slider beside brightness
        TextView sun = findText(a.getWindow().getDecorView(), "☀");
        assertNotNull(sun);
        sun.performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull("night label", findText(
                a.getWindow().getDecorView(), "নাইট মোড"));
        assertNotNull("warmth label", findText(
                a.getWindow().getDecorView(), "উষ্ণতা"));
        assertTrue("warmth+brightness sliders",
                countClass(a.getWindow().getDecorView(),
                        android.widget.SeekBar.class) >= 2);
        render(a, "/home/hatch/workspace/book-app/test-render-night-panel-bn.png");

        // warmth change applies live and persists
        prefs.edit().putInt("night_strength", 40).commit();
        a.applyNightLive();
        ShadowLooper.idleMainLooper();
        TextView body40 = findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে");
        assertEquals("warmth 40 live ink",
                NightMode.pageInk(40),
                body40.getCurrentTextColor());
        assertEquals(40, prefs.getInt("night_strength", -1));

        // moon again: off restores exactly the theme look
        TextView moon2 = findText(a.getWindow().getDecorView(), "☾");
        assertNotNull(moon2);
        moon2.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse("night pref off", prefs.getBoolean("night_mode", true));
        waitReaderText(a);
        TextView bodyBack = findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে");
        assertEquals("night off restores theme ink", themeInk,
                bodyBack.getCurrentTextColor());

        // CBZ page image gets the warm filter when on, none when off
        prefs.edit().putBoolean("night_mode", true).commit();
        a.openBook(seeded.get(2));
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "/ 3") != null) break;
        }
        android.widget.ImageView page = (android.widget.ImageView) findByClass(
                a.getWindow().getDecorView(), android.widget.ImageView.class);
        assertNotNull("cbz page image", page);
        assertNotNull("cbz warm filter on", page.getColorFilter());
        render(a, "/home/hatch/workspace/book-app/test-render-night-cbz-bn.png");
        prefs.edit().putBoolean("night_mode", false).commit();
        a.openBook(seeded.get(2));
        ShadowLooper.idleMainLooper();
        android.widget.ImageView pageOff = (android.widget.ImageView) findByClass(
                a.getWindow().getDecorView(), android.widget.ImageView.class);
        assertNull("cbz filter off", pageOff.getColorFilter());
        System.out.println("NIGHT MODE OK");
    }

    @Test public void autoPageTurnPanelTimerTouchAndLastPage() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs = ctx.getSharedPreferences(
                "pathokbondhu", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("night_mode", false)
                .remove("autopage_interval_sec")
                .remove("reading_stats").commit();
        List<Books.Book> seeded = seed(ctx);
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        a.openBook(seeded.get(2)); // CBZ, 3 pages (PDF shares this reader)
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "1 / 3") != null) break;
        }
        assertNotNull("cbz page 1", findText(a.getWindow().getDecorView(), "1 / 3"));
        View pageArea = findByClass(a.getWindow().getDecorView(),
                SwipeFrameLayout.class);
        assertNotNull(pageArea);
        float w = pageArea.getWidth();
        assertTrue("page area laid out", w > 300);

        // ☀ panel: অটো পাতা বদল toggle + interval, no old text-only note
        TextView sun = findText(a.getWindow().getDecorView(), "☀");
        assertNotNull("tools button missing", sun);
        sun.performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull("auto page label", findText(
                a.getWindow().getDecorView(), "অটো পাতা বদল"));
        assertNotNull("default interval 30s bn", findText(
                a.getWindow().getDecorView(), "প্রতি ৩০ সেকেন্ডে"));
        assertNull("old text-only note gone", findText(
                a.getWindow().getDecorView(), "অটো-স্ক্রল শুধু"));
        assertNotNull("auto page button", a.autoPageBtn);
        assertEquals("চালু", a.autoPageBtn.getText().toString());
        render(a, "/home/hatch/workspace/book-app/test-render-autopage-panel-bn.png");

        // countdown hidden before start (v1.13)
        assertNotNull("countdown view exists", a.autoPageCountdown);
        assertEquals("countdown hidden when off",
                View.GONE, a.autoPageCountdown.getVisibility());
        assertNull("countdown has no background",
                a.autoPageCountdown.getBackground());
        assertFalse("countdown never blocks touches",
                a.autoPageCountdown.isClickable());

        // start: advances only after the interval
        a.autoPageBtn.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("auto page running", a.autoPageTurning);
        assertEquals("বন্ধ", a.autoPageBtn.getText().toString());
        assertTrue("screen kept awake", (a.getWindow().getAttributes().flags
                & android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);
        // countdown shows the full interval, BN numerals, top-right
        assertEquals("countdown visible", View.VISIBLE,
                a.autoPageCountdown.getVisibility());
        assertEquals("৩০", a.autoPageCountdown.getText().toString());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(3));
        ShadowLooper.idleMainLooper();
        assertEquals("countdown decreases", "২৭",
                a.autoPageCountdown.getText().toString());
        sun.performClick(); // close panel for a clean screenshot
        ShadowLooper.idleMainLooper();
        render(a, "/home/hatch/workspace/book-app/test-render-autopage-countdown-bn.png");
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(26));
        ShadowLooper.idleMainLooper();
        assertNotNull("no turn before interval",
                findText(a.getWindow().getDecorView(), "1 / 3"));
        assertEquals("countdown last second", "১",
                a.autoPageCountdown.getText().toString());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(2));
        ShadowLooper.idleMainLooper();
        assertNotNull("auto turn to page 2",
                findText(a.getWindow().getDecorView(), "2 / 3"));
        assertTrue("still running on page 2", a.autoPageTurning);
        assertEquals("countdown resets after turn", "৩০",
                a.autoPageCountdown.getText().toString());

        // interval change while running: new 40s counts from now
        a.changeAutoPageInterval(1);
        assertEquals(40, prefs.getInt("autopage_interval_sec", -1));
        assertEquals("প্রতি ৪০ সেকেন্ডে",
                a.autoPageIntervalLabel.getText().toString());
        assertEquals("countdown resets on interval change", "৪০",
                a.autoPageCountdown.getText().toString());
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(30));
        ShadowLooper.idleMainLooper();
        assertNotNull("old interval no longer applies",
                findText(a.getWindow().getDecorView(), "2 / 3"));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(11));
        ShadowLooper.idleMainLooper();
        assertNotNull("auto turn to last page",
                findText(a.getWindow().getDecorView(), "3 / 3"));
        assertFalse("stops by itself on last page", a.autoPageTurning);
        assertEquals("চালু", a.autoPageBtn.getText().toString());
        assertEquals("countdown hidden on last page stop",
                View.GONE, a.autoPageCountdown.getVisibility());
        long pages = Stats.totalPages(
                Stats.parse(prefs.getString("reading_stats", "")));
        System.out.println("AUTOPAGE stats pages=" + pages);
        assertEquals("stats counted auto turns", 2, pages);

        // starting on the last page does not run
        a.startAutoPageTurn();
        assertFalse("no start on last page", a.autoPageTurning);

        // touch stops it without turning from that same touch: tap, swipe, hold
        tap(pageArea, w * 0.1f); // manual back to page 2
        assertNotNull("back to page 2", findText(a.getWindow().getDecorView(), "2 / 3"));
        a.startAutoPageTurn();
        assertTrue(a.autoPageTurning);
        tap(pageArea, w * 0.9f); // right tap would turn; here it only stops
        assertFalse("tap stops auto page", a.autoPageTurning);
        assertEquals("countdown hidden after touch stop",
                View.GONE, a.autoPageCountdown.getVisibility());
        assertNotNull("stop tap does not turn",
                findText(a.getWindow().getDecorView(), "2 / 3"));
        a.startAutoPageTurn();
        swipe(pageArea, 900f, 200f); // swipe left would turn; only stops
        assertFalse("swipe stops auto page", a.autoPageTurning);
        assertNotNull("stop swipe does not turn",
                findText(a.getWindow().getDecorView(), "2 / 3"));
        org.robolectric.shadows.ShadowToast.reset();
        a.startAutoPageTurn();
        hold(pageArea, w * 0.9f, 2100); // hold: stops, no copy, no turn
        assertFalse("hold stops auto page", a.autoPageTurning);
        assertNull("stop hold: no copy toast",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertNotNull("stop hold does not turn",
                findText(a.getWindow().getDecorView(), "2 / 3"));

        // Prev/Next button while running: first tap only stops
        a.startAutoPageTurn();
        TextView next = findText(a.getWindow().getDecorView(), "পরের পাতা");
        assertNotNull("next button", next);
        next.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse("next button stops auto page", a.autoPageTurning);
        assertNotNull("stop button tap does not turn",
                findText(a.getWindow().getDecorView(), "2 / 3"));

        // leaving the reader stops the timer and releases keep-awake
        a.startAutoPageTurn();
        assertTrue(a.autoPageTurning);
        a.show(MainActivity.SCREEN_HOME);
        ShadowLooper.idleMainLooper();
        assertFalse("leaving reader stops auto page", a.autoPageTurning);
        assertTrue("keep-awake released", (a.getWindow().getAttributes().flags
                & android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0);
        System.out.println("AUTO PAGE TURN OK");
    }

    static void waitPageLabel(MainActivity a, String label) throws Exception {
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), label) != null) return;
        }
        fail("page label never appeared: " + label);
    }

    static void waitPageBitmaps(MainActivity a, int... pages) throws Exception {
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            boolean ok = a.pageBitmaps != null;
            if (ok) for (int pg : pages)
                if (pg >= a.pageBitmaps.length || a.pageBitmaps[pg] == null)
                    ok = false;
            if (ok) return;
        }
        fail("scroll page bitmaps never rendered");
    }

    @Test public void scrollModeStackTrackingAutoScrollAndModeSwitch()
            throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs = ctx.getSharedPreferences(
                "pathokbondhu", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("night_mode", false)
                .remove("reading_stats").commit();
        List<Books.Book> seeded = seed(ctx); // removes paged_scroll_mode
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        Books.Book cbz = seeded.get(2);
        a.openBook(cbz); // CBZ, 3 pages; PDF shares this reader
        waitPageLabel(a, "1 / 3");
        assertFalse("default is page mode", a.scrollMode());
        assertNull("no scroll stack in page mode", a.pageScroll);
        assertNotNull("page area in page mode", findByClass(
                a.getWindow().getDecorView(), SwipeFrameLayout.class));

        // panel: mode toggle present, auto page-turn in page mode
        TextView sun = findText(a.getWindow().getDecorView(), "☀");
        assertNotNull(sun);
        sun.performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull("page mode btn", a.readerModePageBtn);
        assertNotNull("scroll mode btn", a.readerModeScrollBtn);
        assertEquals("পাতা মোড", a.readerModePageBtn.getText().toString());
        assertEquals("স্ক্রল মোড", a.readerModeScrollBtn.getText().toString());
        assertNotNull("auto page row in page mode", a.autoPageBtn);
        assertNull("no auto-scroll row in page mode", findText(
                a.getWindow().getDecorView(), "অটো-স্ক্রল চালু"));

        // switch to scroll mode: persisted, stacked pages, same page
        a.readerModeScrollBtn.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("scroll pref saved", prefs.getBoolean(
                "paged_scroll_mode", false));
        waitPageLabel(a, "1 / 3");
        assertNotNull("scroll stack built", a.pageScroll);
        assertEquals("one view per page", 3, a.pageViews.size());
        assertEquals("stack children", 3, a.pageStack.getChildCount());
        assertNull("no auto page row in scroll mode", a.autoPageBtn);
        assertNull("no countdown in scroll mode", a.autoPageCountdown);
        assertNotNull("auto-scroll row in scroll mode", findText(
                a.getWindow().getDecorView(), "অটো-স্ক্রল চালু"));
        render(a, "/home/hatch/workspace/book-app/test-render-scrollmode-panel-bn.png");
        waitPageBitmaps(a, 0, 1);
        assertTrue("pages stacked with gap",
                a.pageTops[1] > a.pageTops[0] + a.pageHeights[0]);
        System.out.println("SCROLL heights=" + a.pageHeights[0]
                + " tops=" + a.pageTops[0] + "," + a.pageTops[1]
                + " scrollH=" + a.pageScroll.getHeight());

        // close the panel, scroll so two pages show cleanly;
        // tracking follows the mostly-visible page
        sun.performClick();
        ShadowLooper.idleMainLooper();
        a.pageScroll.scrollTo(0, a.pageTops[0] + a.pageHeights[0] * 3 / 5);
        ShadowLooper.idleMainLooper();
        render(a, "/home/hatch/workspace/book-app/test-render-scrollmode-bn.png");
        a.pageScroll.scrollTo(0, a.pageTops[1] + 10);
        ShadowLooper.idleMainLooper();
        assertEquals("tracking page 2", 1, cbz.page);
        assertNotNull("label page 2", findText(
                a.getWindow().getDecorView(), "2 / 3"));
        waitPageBitmaps(a, 1, 2);
        long pagesRead = Stats.totalPages(
                Stats.parse(prefs.getString("reading_stats", "")));
        assertTrue("stats counted scrolled page", pagesRead >= 1);

        // tap side / horizontal swipe do NOT turn in scroll mode
        float sw = a.pageScroll.getWidth();
        tap(a.pageScroll, sw * 0.9f);
        assertEquals("tap does not turn", 1, cbz.page);
        swipe(a.pageScroll, sw * 0.9f, sw * 0.1f);
        assertEquals("horizontal swipe does not turn", 1, cbz.page);

        // 2-second hold still asks for copy (CBZ: plain message)
        org.robolectric.shadows.ShadowToast.reset();
        hold(a.pageScroll, sw * 0.5f, 2100);
        assertEquals("hold copy message",
                "ছবির বই থেকে লেখা কপি করা যায় না",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());

        // auto-scroll moves, touch stops it (reopen the panel first)
        sun.performClick();
        ShadowLooper.idleMainLooper();
        TextView startBtn = findText(a.getWindow().getDecorView(),
                "অটো-স্ক্রল চালু");
        assertNotNull(startBtn);
        int yBefore = a.pageScroll.getScrollY();
        startBtn.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("auto-scroll running", a.autoScrolling);
        for (int i = 0; i < 80 && a.pageScroll.getScrollY() <= yBefore; i++) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(100));
            ShadowLooper.idleMainLooper();
            Thread.sleep(20);
        }
        assertTrue("auto-scroll advances",
                a.pageScroll.getScrollY() > yBefore);
        long t = android.os.SystemClock.uptimeMillis();
        a.pageScroll.dispatchTouchEvent(android.view.MotionEvent.obtain(
                t, t, android.view.MotionEvent.ACTION_DOWN, 500f, 600f, 0));
        ShadowLooper.idleMainLooper();
        assertFalse("touch stops auto-scroll", a.autoScrolling);

        // night tint applies to stacked pages
        prefs.edit().putBoolean("night_mode", true).commit();
        a.applyNightLive();
        assertNotNull("night filter on stacked page",
                a.pageViews.get(1).getColorFilter());
        render(a, "/home/hatch/workspace/book-app/test-render-scrollmode-night-bn.png");
        prefs.edit().putBoolean("night_mode", false).commit();
        a.applyNightLive();
        assertNull("night filter off", a.pageViews.get(1).getColorFilter());

        // leave mid-page, reopen: scroll mode + page + offset restored
        a.pageScroll.scrollTo(0, a.pageTops[1] + a.pageHeights[1] / 3);
        ShadowLooper.idleMainLooper();
        a.onBackPressed();
        ShadowLooper.idleMainLooper();
        assertEquals("offset saved", 1f / 3f, cbz.pageOffset, 0.05f);
        a.openBook(cbz);
        waitPageLabel(a, "2 / 3");
        assertNotNull("still scroll mode on reopen", a.pageScroll);
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            render(a, "/home/hatch/workspace/book-app/test-render-scrollmode-reopen-bn.png");
            if (a.pageScroll.getScrollY() > a.pageTops[1]) break;
        }
        System.out.println("SCROLL reopen scrollY=" + a.pageScroll.getScrollY()
                + " top1=" + a.pageTops[1]);
        assertTrue("offset restored",
                a.pageScroll.getScrollY() > a.pageTops[1] + 100);
        assertEquals("same page on reopen", 1, cbz.page);

        // switch back to page mode: same page, countdown machinery back
        TextView sun2 = findText(a.getWindow().getDecorView(), "☀");
        assertNotNull(sun2);
        sun2.performClick();
        ShadowLooper.idleMainLooper();
        assertNotNull(a.readerModePageBtn);
        a.readerModePageBtn.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse("page pref saved", prefs.getBoolean(
                "paged_scroll_mode", true));
        waitPageLabel(a, "2 / 3");
        assertNull("stack gone in page mode", a.pageScroll);
        assertNotNull("countdown view back", a.autoPageCountdown);
        assertEquals("same page in page mode", 1, cbz.page);
        System.out.println("SCROLL MODE OK");
    }

    @Test public void emptyLibraryRenders() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 0).commit();
        Books.save(ctx, new ArrayList<>());
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        a.show(MainActivity.SCREEN_LIBRARY);
        ShadowLooper.idleMainLooper();
        assertNotNull(findText(a.getWindow().getDecorView(), "এখনো কোনো বই নেই"));
        render(a, "/home/hatch/workspace/book-app/test-render-empty-bn.png");
    }

    @Test public void persistenceAndParsing() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // theme/language persistence
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putInt("theme", 2).putBoolean("lang_en", true)
                .putFloat("font_sp", 22f).commit();
        assertEquals(2, ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE)
                .getInt("theme", -1));
        // library progress/bookmark round-trip
        List<Books.Book> seeded = seed(ctx);
        seeded.get(0).scrollY = 1234;
        seeded.get(0).progress = 0.55;
        seeded.get(0).bookmarks.add(new int[]{1234});
        seeded.get(0).bookmarkLabels.add("55%");
        Books.save(ctx, seeded);
        List<Books.Book> loaded = Books.load(ctx);
        assertEquals(4, loaded.size());
        Books.Book first = Books.find(loaded, "s1");
        assertNotNull(first);
        assertEquals(1234, first.scrollY);
        assertEquals(0.55, first.progress, 0.001);
        assertTrue(first.fav);
        assertEquals(1, first.bookmarks.size());
        assertEquals("গল্পগুচ্ছ", Books.recent(loaded, 10).get(0).title);

        // online parsing on saved live samples
        String wikiJson = Extract.readTextFile(new File(TESTDATA, "wikisource-search.json"));
        List<Online.Item> wiki = Online.parseWikisourceSearch(wikiJson);
        assertFalse(wiki.isEmpty());
        assertTrue(wiki.get(0).title.contains("গল্পগুচ্ছ"));
        String gutJson = Extract.readTextFile(new File(TESTDATA, "gutendex.json"));
        List<Online.Item> gut = Online.parseGutendex(gutJson);
        assertFalse(gut.isEmpty());
        assertTrue(gut.get(0).title.contains("Pride and Prejudice"));
        assertTrue(gut.get(0).ref.startsWith("http"));
        assertTrue(gut.get(0).author.contains("Austen"));
        System.out.println("PERSIST+PARSE OK wiki=" + wiki.size() + " gut=" + gut.size());
    }


    @Test public void noCopyMigrationDialogMissingAndDelete() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("nocopy_migration_done", false).commit();
        long now = System.currentTimeMillis();
        // phone original + duplicate app copy (the 687MB situation, small)
        File phone = new File(ctx.getFilesDir(), "phone/Download");
        phone.mkdirs();
        File origin = new File(phone, "golpo.epub");
        copy(new File(TESTDATA, "sample.epub"), origin);
        Books.Book ok = new Books.Book();
        ok.id = "nc1"; ok.title = "গল্পগুচ্ছ"; ok.author = "রবীন্দ্রনাথ ঠাকুর";
        ok.type = "epub"; ok.file = "nc1.epub"; ok.source = "scan";
        ok.originPath = origin.getAbsolutePath(); ok.originName = origin.getName();
        ok.originSize = origin.length();
        ok.progress = 0.42; ok.scrollY = 777; ok.fav = true;
        ok.lastOpened = now; ok.added = now;
        ok.bookmarks.add(new int[]{777}); ok.bookmarkLabels.add("42%");
        copy(origin, new File(Books.booksDir(ctx), ok.file));
        // online book: copy must stay
        Books.Book onl = seedBook(ctx, "nc2", "অনলাইন বই", "", "epub",
                "sample.epub", 0.1, false, now - 1000);
        onl.source = "wikisource";
        // already-reference book whose original is gone
        Books.Book gone = new Books.Book();
        gone.id = "nc3"; gone.title = "হারানো বই"; gone.type = "epub";
        gone.file = ""; gone.ref = true; gone.source = "scan";
        gone.originPath = new File(phone, "gone.epub").getAbsolutePath();
        gone.originName = "gone.epub"; gone.originSize = 12345;
        gone.progress = 0.3; gone.added = now - 2000; gone.lastOpened = now - 2000;
        // reference text book outside the app, for the reader
        File refOrigin = new File(phone, "ref.txt");
        copy(new File(TESTDATA, "sample.txt"), refOrigin);
        Books.Book refTxt = new Books.Book();
        refTxt.id = "nc4"; refTxt.title = "রেফারেন্স বই"; refTxt.type = "txt";
        refTxt.file = ""; refTxt.ref = true; refTxt.source = "scan";
        refTxt.originPath = refOrigin.getAbsolutePath();
        refTxt.originName = refOrigin.getName(); refTxt.originSize = refOrigin.length();
        refTxt.added = now - 3000;
        List<Books.Book> lib = new ArrayList<>();
        lib.add(ok); lib.add(onl); lib.add(gone); lib.add(refTxt);
        Books.save(ctx, lib);
        long copyBytes = new File(Books.booksDir(ctx), "nc1.epub").length();
        assertTrue(copyBytes > 0);

        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(2));
        ShadowLooper.idleMainLooper();

        // migration happened: copy gone, original untouched, data preserved
        assertFalse("app copy deleted", new File(Books.booksDir(ctx), "nc1.epub").exists());
        assertTrue("original untouched", origin.exists()
                && origin.length() == copyBytes);
        assertTrue("online copy kept",
                new File(Books.booksDir(ctx), "nc2.epub").exists());
        Books.Book loaded = Books.find(Books.load(ctx), "nc1");
        assertNotNull(loaded);
        assertTrue("now reference", loaded.ref && loaded.file.isEmpty());
        assertEquals(0.42, loaded.progress, 0.001);
        assertEquals(777, loaded.scrollY);
        assertTrue(loaded.fav && loaded.bookmarks.size() == 1);
        // cover generated from the original file
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (Covers.coverFile(ctx, ok).exists()
                    && Covers.coverFile(ctx, ok).length() > 500) break;
        }
        assertTrue("cover from original", Covers.coverFile(ctx, ok).length() > 500);

        // one-time migration dialog, plain Bengali
        android.app.AlertDialog dlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("migration dialog missing", dlg);
        assertTrue(dlg.isShowing());
        TextView msg = dlg.findViewById(android.R.id.message);
        assertNotNull(msg);
        String text = msg.getText().toString();
        System.out.println("MIGRATION DIALOG: " + text);
        assertTrue(text.contains("১টা বই এখন ফোনের আসল ফাইল থেকেই"));
        assertTrue(text.contains("জায়গা ফেরত পেয়েছো"));
        assertTrue(text.contains("কপি অ্যাপেই রাখা হয়েছে"));
        assertTrue(text.contains("আসল ফাইলটা মুছে ফেললে"));
        renderView(dlg.getWindow().getDecorView(),
                "/home/hatch/workspace/book-app/test-render-migration-bn.png");
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();

        // missing state in library + dialog on open, progress kept
        a.show(MainActivity.SCREEN_LIBRARY);
        ShadowLooper.idleMainLooper();
        assertNotNull("missing label in library", findText(
                a.getWindow().getDecorView(), "আসল ফাইল পাওয়া যাচ্ছে না"));
        render(a, "/home/hatch/workspace/book-app/test-render-missing-bn.png");
        a.openBook(gone);
        ShadowLooper.idleMainLooper();
        android.app.AlertDialog missDlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(missDlg);
        TextView missMsg = missDlg.findViewById(android.R.id.message);
        assertTrue(missMsg.getText().toString().contains("অগ্রগতি আর বুকমার্ক ঠিক আছে"));
        missDlg.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();

        // deleting a reference book from the library keeps the original file
        a.show(MainActivity.SCREEN_LIBRARY);
        ShadowLooper.idleMainLooper();
        TextView del = findText(a.getWindow().getDecorView(), "✕");
        assertNotNull("delete button missing", del);
        del.performClick(); // first row = newest book (গল্পগুচ্ছ)
        ShadowLooper.idleMainLooper();
        android.app.AlertDialog delDlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(delDlg);
        TextView delMsg = delDlg.findViewById(android.R.id.message);
        assertTrue("delete msg promises original stays",
                delMsg.getText().toString().contains("আসল ফাইলটা থাকবে"));
        delDlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("original survives library delete", origin.exists());
        assertNull("book removed from library", Books.find(Books.load(ctx), "nc1"));
        assertTrue("ignore list has origin", ctx.getSharedPreferences(
                "pathokbondhu", Context.MODE_PRIVATE)
                .getStringSet("scan_ignored", new java.util.HashSet<>())
                .contains(origin.getAbsolutePath()));

        // reader opens a referenced text book from its original path
        a.openBook(refTxt);
        for (int i = 0; i < 50; i++) {
            Thread.sleep(100); ShadowLooper.idleMainLooper();
            if (findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে") != null) break;
        }
        assertNotNull("referenced reader text",
                findText(a.getWindow().getDecorView(), "পাঠকবন্ধুতে"));
        System.out.println("NOCOPY MIGRATION+MISSING+DELETE OK");
    }

    @Test public void v10LibraryMigrationAndSearch() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // v1.0-style library.json written by hand (exact v1.0 schema)
        Books.Book epub = seedBook(ctx, "m1", "গল্পগুচ্ছ", "রবীন্দ্রনাথ ঠাকুর", "epub",
                "sample.epub", 0.42, true, System.currentTimeMillis());
        Books.Book txt = seedBook(ctx, "m2", "দেবদাস", "শরৎচন্দ্র চট্টোপাধ্যায়", "txt",
                "sample.txt", 0.1, false, System.currentTimeMillis() - 5000);
        String v10Json = "[{\"id\":\"m1\",\"title\":\"গল্পগুচ্ছ\","
                + "\"author\":\"রবীন্দ্রনাথ ঠাকুর\",\"type\":\"epub\",\"file\":\"m1.epub\","
                + "\"progress\":0.42,\"scrollY\":777,\"page\":0,\"pageCount\":0,"
                + "\"lastOpened\":" + epub.lastOpened + ",\"added\":" + epub.added + ","
                + "\"fav\":true,\"source\":\"\","
                + "\"bookmarks\":[{\"pos\":777,\"label\":\"42%\"}]},"
                + "{\"id\":\"m2\",\"title\":\"দেবদাস\","
                + "\"author\":\"শরৎচন্দ্র চট্টোপাধ্যায়\",\"type\":\"txt\",\"file\":\"m2.txt\","
                + "\"progress\":0.1,\"scrollY\":10,\"page\":0,\"pageCount\":0,"
                + "\"lastOpened\":" + txt.lastOpened + ",\"added\":" + txt.added + ","
                + "\"fav\":false,\"source\":\"\",\"bookmarks\":[]}]";
        try (FileOutputStream fos = new FileOutputStream(
                new File(ctx.getFilesDir(), "library.json"))) {
            fos.write(v10Json.getBytes("UTF-8"));
        }
        // no covers yet (as after updating from v1.0)
        Covers.deleteCover(ctx, epub);
        Covers.deleteCover(ctx, txt);
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("nocopy_migration_done", true).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        // covers generated on first open, without re-adding
        for (int i = 0; i < 60; i++) {
            Thread.sleep(100);
            ShadowLooper.idleMainLooper();
            if (Covers.coverFile(ctx, epub).exists()
                    && Covers.coverFile(ctx, txt).exists()) break;
        }
        assertTrue("epub cover generated after update",
                Covers.coverFile(ctx, epub).length() > 500);
        assertTrue("txt fallback cover generated",
                Covers.coverFile(ctx, txt).length() > 500);
        android.graphics.Bitmap fb = android.graphics.BitmapFactory.decodeFile(
                Covers.coverFile(ctx, txt).getAbsolutePath());
        assertNotNull(fb);
        assertEquals(480, fb.getWidth());
        // library data preserved
        List<Books.Book> loaded = Books.load(ctx);
        assertEquals(2, loaded.size());
        Books.Book m1 = Books.find(loaded, "m1");
        assertEquals(0.42, m1.progress, 0.001);
        assertEquals(777, m1.scrollY);
        assertTrue(m1.fav);
        assertEquals(1, m1.bookmarks.size());
        // search filter by title and author
        assertEquals(1, Books.filter(loaded, "গল্প").size());
        assertEquals(1, Books.filter(loaded, "শরৎচন্দ্র").size());
        assertEquals(0, Books.filter(loaded, "নেই").size());
        assertEquals(2, Books.filter(loaded, "").size());
        System.out.println("MIGRATION+SEARCH OK");
    }

    @Test public void gutenbergShelfFromCacheOffline() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putBoolean("lang_en", false).putInt("theme", 2).commit();
        List<Books.Book> seeded = seed(ctx);
        Books.Book pride = seedBook(ctx, "s9", "Pride and Prejudice", "Jane Austen",
                "txt", "sample.txt", 0, false, 0);
        seeded.add(pride);
        Books.save(ctx, seeded);
        List<Online.Item> cached = new ArrayList<>();
        Online.Item p1 = new Online.Item();
        p1.title = "Pride and Prejudice"; p1.author = "Jane Austen";
        p1.ref = "https://www.gutenberg.org/files/1342/1342-0.txt";
        p1.source = "gutenberg";
        cached.add(p1);
        Online.Item p2 = new Online.Item();
        p2.title = "Frankenstein"; p2.author = "Mary Wollstonecraft Shelley";
        p2.ref = "https://www.gutenberg.org/files/84/84-0.txt";
        p2.source = "gutenberg";
        cached.add(p2);
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE).edit()
                .putString("shelf_gutenberg", Shelf.serialize(cached))
                .putString("shelf_gutenberg_next", "").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class)
                .create().start().resume().visible().get();
        ShadowLooper.idleMainLooper();
        // deterministic offline: no live refresh in the test
        java.lang.reflect.Field src = MainActivity.class.getDeclaredField("onlineSource");
        src.setAccessible(true); src.set(a, "gutenberg");
        java.lang.reflect.Field tried = MainActivity.class.getDeclaredField("shelfTried");
        tried.setAccessible(true); tried.setBoolean(a, true);
        a.show(MainActivity.SCREEN_ONLINE);
        ShadowLooper.idleMainLooper();
        View decor = a.getWindow().getDecorView();
        assertNotNull("popular english head", findText(decor, "জনপ্রিয় ইংরেজি বই"));
        assertNotNull("cached pride", findText(decor, "Pride and Prejudice"));
        assertNotNull("cached frankenstein", findText(decor, "Frankenstein"));
        assertNotNull("owned label", findText(decor, "লাইব্রেরিতে আছে"));
        assertNotNull("download label", findText(decor, "নামাও"));
        render(a, "/home/hatch/workspace/book-app/test-render-online-gutenberg-bn.png");
    }

    static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        f.delete();
    }

    /** Wipe prefs + library so the next launch is a fresh install. */
    static void wipeToFresh(Context ctx) {
        ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE)
                .edit().clear().commit();
        new File(ctx.getFilesDir(), "library.json").delete();
        deleteTree(new File(ctx.getFilesDir(), "books"));
        deleteTree(new File(ctx.getFilesDir(), "covers"));
    }

    static android.content.SharedPreferences namePrefs(Context ctx) {
        return ctx.getSharedPreferences("pathokbondhu", Context.MODE_PRIVATE);
    }

    static void advancePastPrompt() {
        org.robolectric.shadows.ShadowSystemClock.advanceBy(
                java.time.Duration.ofSeconds(2));
        ShadowLooper.idleMainLooper();
    }

    @Test public void namePromptOnceUpgradeAndSettings() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();

        // ---- fresh install: asked once, typed name greets, never again
        wipeToFresh(ctx);
        org.robolectric.android.controller.ActivityController<MainActivity> c1 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        MainActivity a1 = c1.get();
        advancePastPrompt();
        android.app.AlertDialog dlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("fresh install name prompt missing", dlg);
        assertTrue("name prompt showing", dlg.isShowing());
        View dlgDecor = dlg.getWindow().getDecorView();
        assertNotNull("prompt title", findText(dlgDecor, "স্বাগতম"));
        assertNotNull("prompt only-once line",
                findText(dlgDecor, "শুধু এই একবারই জিজ্ঞেস করবো"));
        assertNotNull("prompt skip", findText(dlgDecor, "বাদ দাও"));
        android.widget.EditText input = (android.widget.EditText)
                findByClass(dlgDecor, android.widget.EditText.class);
        assertNotNull("prompt input", input);
        renderView(dlgDecor,
                "/home/hatch/workspace/book-app/test-render-name-prompt-bn.png");
        input.setText("রহিম");
        findText(dlgDecor, "ঠিক আছে").performClick();
        ShadowLooper.idleMainLooper();
        assertFalse("prompt dismissed", dlg.isShowing());
        assertTrue(namePrefs(ctx).getBoolean("name_asked", false));
        assertFalse(namePrefs(ctx).getBoolean("name_legacy", true));
        assertEquals("রহিম", namePrefs(ctx).getString("user_name", ""));
        assertNotNull("greeting says typed name",
                findText(a1.getWindow().getDecorView(), ", রহিম"));
        c1.pause().stop().destroy();
        // later opens: no prompt ever again
        org.robolectric.android.controller.ActivityController<MainActivity> c2 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog dlg2 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("no second prompt", dlg2 == null || !dlg2.isShowing());
        assertNotNull("name remembered",
                findText(c2.get().getWindow().getDecorView(), ", রহিম"));
        c2.pause().stop().destroy();

        // ---- fresh install + skip: no name, still never asked again
        wipeToFresh(ctx);
        org.robolectric.android.controller.ActivityController<MainActivity> c3 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog skipDlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(skipDlg);
        assertTrue(skipDlg.isShowing());
        findText(skipDlg.getWindow().getDecorView(), "বাদ দাও").performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(namePrefs(ctx).getBoolean("name_asked", false));
        assertEquals("", namePrefs(ctx).getString("user_name", "x"));
        View home3 = c3.get().getWindow().getDecorView();
        assertNotNull("greeting without name", findText(home3, "শুভ"));
        assertNull("no Krishna after skip", findText(home3, "কৃষ্ণ"));
        c3.pause().stop().destroy();
        org.robolectric.android.controller.ActivityController<MainActivity> c4 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog dlg4 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("skip never asked again", dlg4 == null || !dlg4.isShowing());
        c4.pause().stop().destroy();

        // ---- upgrade from v1.6: no prompt, Krishna / কৃষ্ণ kept
        wipeToFresh(ctx);
        namePrefs(ctx).edit().putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("nocopy_migration_done", true).commit();
        seed(ctx);
        org.robolectric.android.controller.ActivityController<MainActivity> c5 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        MainActivity a5 = c5.get();
        advancePastPrompt();
        android.app.AlertDialog dlg5 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("upgrade gets no prompt", dlg5 == null || !dlg5.isShowing());
        assertTrue(namePrefs(ctx).getBoolean("name_asked", false));
        assertTrue("upgrade legacy seeded",
                namePrefs(ctx).getBoolean("name_legacy", false));
        assertNotNull("upgrade greeting keeps কৃষ্ণ",
                findText(a5.getWindow().getDecorView(), ", কৃষ্ণ"));

        // ---- settings: name editable, then clearable
        a5.show(MainActivity.SCREEN_SETTINGS);
        ShadowLooper.idleMainLooper();
        View setDecor = a5.getWindow().getDecorView();
        assertNotNull("settings name card", findText(setDecor, "তোমার নাম"));
        android.widget.EditText nameInput = (android.widget.EditText)
                findByClass(setDecor, android.widget.EditText.class);
        assertNotNull(nameInput);
        assertEquals("কৃষ্ণ", nameInput.getText().toString());
        render(a5, "/home/hatch/workspace/book-app/test-render-settings-name-bn.png");
        nameInput.setText("প্রিয়া");
        findText(setDecor, "সেভ করো").performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("প্রিয়া", namePrefs(ctx).getString("user_name", ""));
        assertFalse(namePrefs(ctx).getBoolean("name_legacy", true));
        assertNotNull("greeting uses edited name",
                findText(a5.getWindow().getDecorView(), ", প্রিয়া"));
        a5.show(MainActivity.SCREEN_SETTINGS);
        ShadowLooper.idleMainLooper();
        findText(a5.getWindow().getDecorView(), "মুছে ফেলো").performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("", namePrefs(ctx).getString("user_name", "x"));
        assertNull("cleared name gone from greeting",
                findText(a5.getWindow().getDecorView(), ", প্রিয়া"));
        c5.pause().stop().destroy();
        System.out.println("NAME PROMPT ONCE + UPGRADE + SETTINGS OK");
    }

    static void waitHeart(MainActivity a) throws Exception {
        for (int i = 0; i < 50; i++) {
            Thread.sleep(50);
            ShadowLooper.idleMainLooper();
            if (!a.heartBusy) break;
        }
        ShadowLooper.idleMainLooper();
    }

    @Test public void heartPopupSettingsOfflineAndOnce() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        // pure logic
        assertEquals(20, Heart.parseUpCount(
                "{\"data\":{\"up_count\":20,\"down_count\":0}}"));
        assertEquals(-1, Heart.parseUpCount("{}"));
        assertFalse(Heart.shouldPopup(0, 16, false, false, 0)); // fresh
        assertTrue(Heart.shouldPopup(0, 16, true, false, 0));   // upgrade
        assertTrue(Heart.shouldPopup(15, 16, true, false, 15));
        assertFalse(Heart.shouldPopup(16, 16, true, false, 16)); // পরে
        assertFalse(Heart.shouldPopup(15, 16, true, true, 0));   // hearted
        assertEquals(21, Heart.displayCount(20, true));
        assertEquals(21, Heart.cacheAfterGive(20, 20)); // lagging reply
        assertEquals(25, Heart.cacheAfterFetch(25, 20)); // never backwards

        // ---- fresh install: name prompt only, no heart popup
        wipeToFresh(ctx);
        FAKE_HEART.count = 20; FAKE_HEART.online = true;
        FAKE_HEART.gives = 0; FAKE_HEART.fetches = 0;
        MainActivity.heartApi = FAKE_HEART;
        org.robolectric.android.controller.ActivityController<MainActivity> c1 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog nameDlg =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(nameDlg);
        assertNull("no heart popup on fresh install",
                findText(nameDlg.getWindow().getDecorView(), "হার্ট দিন"));
        findText(nameDlg.getWindow().getDecorView(), "বাদ দাও").performClick();
        ShadowLooper.idleMainLooper();
        assertEquals(Version.CODE,
                namePrefs(ctx).getInt("heart_last_seen_version", 0));
        c1.pause().stop().destroy();

        // ---- update: popup once with Krishna's exact text, পরে waits
        wipeToFresh(ctx);
        seed(ctx);
        namePrefs(ctx).edit().putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("name_asked", true)
                .putInt("heart_last_seen_version", Version.CODE - 1)
                .putInt("heart_popup_shown_version", Version.CODE - 1)
                .remove("heart_given").remove("heart_pending")
                .putLong("heart_count_cache", 20).commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c2 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog pop =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("heart popup missing", pop);
        assertTrue(pop.isShowing());
        View popDecor = pop.getWindow().getDecorView();
        assertNotNull(findText(popDecor,
                "পাঠকবন্ধু অ্যাপটি ভালো লাগলে একটি হার্ট দিন"));
        assertNotNull(findText(popDecor,
                "আপনার ছোট্ট অনুপ্রেরণা অ্যাপটি আরো উন্নত করতে সাহায্য করবে আমাদের"));
        renderView(popDecor,
                "/home/hatch/workspace/book-app/test-render-heart-popup-bn.png");
        findText(popDecor, "পরে").performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(pop.isShowing());
        assertEquals(0, FAKE_HEART.gives);
        c2.pause().stop().destroy();
        // same version again: no popup
        org.robolectric.android.controller.ActivityController<MainActivity> c3 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog pop3 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("পরে means not this version",
                pop3 == null || !pop3.isShowing());
        c3.pause().stop().destroy();
        // next version (simulated): popup again, heart gives once
        namePrefs(ctx).edit()
                .putInt("heart_last_seen_version", Version.CODE - 1)
                .putInt("heart_popup_shown_version", Version.CODE - 1)
                .commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c4 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        MainActivity a4 = c4.get();
        advancePastPrompt();
        android.app.AlertDialog pop4 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(pop4);
        assertTrue("popup returns next version", pop4.isShowing());
        findText(pop4.getWindow().getDecorView(), "হার্ট দাও").performClick();
        waitHeart(a4);
        assertFalse(pop4.isShowing());
        assertEquals(1, FAKE_HEART.gives);
        assertEquals(21, FAKE_HEART.count);
        assertTrue(namePrefs(ctx).getBoolean("heart_given", false));
        assertFalse(namePrefs(ctx).getBoolean("heart_pending", true));
        assertEquals(21, namePrefs(ctx).getLong("heart_count_cache", -1));

        // ---- settings card: shared count BN numerals, given state
        a4.show(MainActivity.SCREEN_SETTINGS);
        for (int i = 0; i < 50 && FAKE_HEART.fetches == 0; i++) {
            Thread.sleep(50); ShadowLooper.idleMainLooper();
        }
        ShadowLooper.idleMainLooper();
        View setDecor = a4.getWindow().getDecorView();
        assertNotNull(findText(setDecor, "পাঠকবন্ধুকে ভালোবাসা"));
        assertNotNull("BN count", findText(setDecor, "২১ জন হার্ট দিয়েছে"));
        assertNotNull(findText(setDecor, "হার্ট দিয়েছো"));
        assertFalse("given button disabled", a4.heartButtonView.isEnabled());
        // scroll the heart card into view for the screenshot
        android.widget.ScrollView sv = (android.widget.ScrollView)
                findByClass(setDecor, android.widget.ScrollView.class);
        int top = 0;
        View v = a4.heartButtonView;
        while (v != null && v.getParent() != sv) {
            top += v.getTop();
            v = (View) v.getParent();
        }
        if (v != null) top += v.getTop();
        sv.scrollTo(0, Math.max(0, top - 900));
        render(a4, "/home/hatch/workspace/book-app/test-render-heart-settings-bn.png");
        // EN wording
        namePrefs(ctx).edit().putBoolean("lang_en", true).commit();
        a4.show(MainActivity.SCREEN_SETTINGS);
        ShadowLooper.idleMainLooper();
        assertNotNull(findText(a4.getWindow().getDecorView(),
                "21 people gave a heart"));
        assertNotNull(findText(a4.getWindow().getDecorView(),
                "You gave a heart"));
        c4.pause().stop().destroy();
        // hearted: no popup on later versions either
        namePrefs(ctx).edit().putBoolean("lang_en", false)
                .putInt("heart_last_seen_version", Version.CODE - 1)
                .putInt("heart_popup_shown_version", Version.CODE - 1)
                .commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c5 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        advancePastPrompt();
        android.app.AlertDialog pop5 =
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue("hearted never asked again",
                pop5 == null || !pop5.isShowing());
        c5.pause().stop().destroy();

        // ---- offline: pending, double-tap once, retry next open
        wipeToFresh(ctx);
        seed(ctx);
        FAKE_HEART.count = 20; FAKE_HEART.online = false;
        FAKE_HEART.gives = 0; FAKE_HEART.fetches = 0;
        namePrefs(ctx).edit().putBoolean("lang_en", false).putInt("theme", 0)
                .putBoolean("name_asked", true)
                .remove("heart_given").remove("heart_pending")
                .putLong("heart_count_cache", 20).commit();
        org.robolectric.android.controller.ActivityController<MainActivity> c6 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        MainActivity a6 = c6.get();
        ShadowLooper.idleMainLooper();
        a6.show(MainActivity.SCREEN_SETTINGS);
        ShadowLooper.idleMainLooper();
        assertNotNull("cached count offline",
                findText(a6.getWindow().getDecorView(), "২০ জন হার্ট দিয়েছে"));
        a6.heartButtonView.performClick();
        a6.heartButtonView.performClick(); // double-tap
        a6.giveHeart();                    // and a direct second call
        waitHeart(a6);
        assertEquals("one send attempt", 1, FAKE_HEART.gives);
        assertTrue(namePrefs(ctx).getBoolean("heart_given", false));
        assertTrue("pending while offline",
                namePrefs(ctx).getBoolean("heart_pending", false));
        assertNotNull("optimistic count",
                findText(a6.getWindow().getDecorView(), "২১ জন হার্ট দিয়েছে"));
        c6.pause().stop().destroy();
        FAKE_HEART.online = true;
        org.robolectric.android.controller.ActivityController<MainActivity> c7 =
                Robolectric.buildActivity(MainActivity.class)
                        .create().start().resume().visible();
        MainActivity a7 = c7.get();
        waitHeart(a7);
        assertEquals("retried on next open", 2, FAKE_HEART.gives);
        assertEquals(21, FAKE_HEART.count);
        assertFalse(namePrefs(ctx).getBoolean("heart_pending", true));
        assertEquals(21, namePrefs(ctx).getLong("heart_count_cache", -1));
        a7.show(MainActivity.SCREEN_SETTINGS);
        ShadowLooper.idleMainLooper();
        assertNotNull(findText(a7.getWindow().getDecorView(),
                "২১ জন হার্ট দিয়েছে"));
        c7.pause().stop().destroy();
        System.out.println("HEART POPUP + SETTINGS + OFFLINE PENDING OK");
    }
}
