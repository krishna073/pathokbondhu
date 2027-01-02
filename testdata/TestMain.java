import com.krishna.pathokbondhu.Books;
import com.krishna.pathokbondhu.Online;
import com.krishna.pathokbondhu.Shelf;
import com.krishna.pathokbondhu.Extract;
import com.krishna.pathokbondhu.Scan;
import com.krishna.pathokbondhu.PdfText;
import com.krishna.pathokbondhu.ReaderTools;
import com.krishna.pathokbondhu.Stats;
import com.krishna.pathokbondhu.Swipe;
import com.krishna.pathokbondhu.UpdateCheck;
import com.krishna.pathokbondhu.GreetingName;
import com.krishna.pathokbondhu.NightMode;
import com.krishna.pathokbondhu.Heart;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** JVM harness: extraction for every v1 format + update parsing. */
public class TestMain {
    static int pass = 0, fail = 0;
    static void check(String name, boolean ok, String detail) {
        if (ok) { pass++; System.out.println("PASS " + name); }
        else { fail++; System.out.println("FAIL " + name + " :: " + detail); }
    }
    static void writeSized(File f, int size) throws Exception {
        f.getParentFile().mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) {
            o.write(new byte[size]);
        }
    }
    static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteTree(k);
        }
        f.delete();
    }

    static void copyFile(File src, File dest) throws Exception {
        dest.getParentFile().mkdirs();
        try (java.io.InputStream in = new java.io.FileInputStream(src);
             java.io.FileOutputStream o = new java.io.FileOutputStream(dest)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) != -1) o.write(buf, 0, n);
        }
    }
    static Books.Book mkBook(String id, String type, String file, String source,
                             File origin, long originSize) {
        Books.Book b = new Books.Book();
        b.id = id; b.title = id; b.type = type; b.file = file; b.source = source;
        if (origin != null) {
            b.originPath = origin.getAbsolutePath();
            b.originName = origin.getName();
            b.originSize = originSize;
        }
        return b;
    }
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        String bn = "পাঠকবন্ধুতে বই পড়া সহজ";
        String bn2 = "দ্বিতীয় অনুচ্ছেদ";

        for (String type : new String[]{"txt","html","fb2","epub","docx","rtf","mobi"}) {
            File f = new File(dir, "sample." + type);
            String text = Extract.bookText(f, type);
            check(type + " text", text.contains(bn) && text.contains(bn2),
                    text.substring(0, Math.min(120, text.length())));
            check(type + " paragraphs", text.contains("\n\n"), "no blank line");
        }
        String palmdoc = Extract.bookText(new File(dir, "sample-palmdoc.mobi"), "mobi");
        check("mobi palmdoc", palmdoc.contains(bn), palmdoc.substring(0, Math.min(80, palmdoc.length())));

        // PalmDOC back-reference + space-xor decoding
        byte[] encoded = new byte[]{3,'a','b','c', (byte)0x80, 0x1B, (byte)0xE1};
        // dist=3, len=6 -> abcabc ; 0xE1 -> ' a'
        String dec = new String(Extract.palmdocDecompress(encoded), StandardCharsets.UTF_8);
        check("palmdoc backref", dec.equals("abcabcabc a"), dec);

        check("epub meta", Extract.metaFor(new File(dir,"sample.epub"),"epub").title.contains("EPUB")
                && Extract.metaFor(new File(dir,"sample.epub"),"epub").author.contains("পরীক্ষা"), "");
        check("fb2 meta", Extract.metaFor(new File(dir,"sample.fb2"),"fb2").title.contains("FB2")
                && Extract.metaFor(new File(dir,"sample.fb2"),"fb2").author.contains("ঠাকুর"), "");
        check("docx meta", Extract.metaFor(new File(dir,"sample.docx"),"docx").title.contains("DOCX"), "");
        check("html meta", Extract.metaFor(new File(dir,"sample.html"),"html").title.contains("HTML"), "");
        check("mobi title", Extract.metaFor(new File(dir,"sample.mobi"),"mobi").title.contains("MOBI"),
                Extract.metaFor(new File(dir,"sample.mobi"),"mobi").title);
        check("html script stripped",
                !Extract.bookText(new File(dir,"sample.html"),"html").contains("alert"), "");

        List<String> pages = Extract.cbzPageNames(new File(dir, "sample.cbz"));
        check("cbz natural order", pages.toString().equals("[page1.png, page2.png, page10.png]"),
                pages.toString());
        check("cbz page bytes", Extract.cbzPageBytes(new File(dir,"sample.cbz"), pages.get(0)).length > 100, "");

        for (String deferred : new String[]{"azw3","cbr","djvu"}) {
            try {
                Extract.bookText(new File(dir,"sample.txt"), deferred);
                check(deferred + " deferred msg", false, "no exception");
            } catch (Extract.Unsupported e) {
                check(deferred + " deferred msg", e.bn.length() > 10 && e.en.length() > 10, e.en);
            }
        }
        // corrupt epub must throw, not crash silently
        try {
            Extract.bookText(new File(dir,"sample.txt"), "epub");
            check("corrupt epub throws", false, "no exception");
        } catch (Exception e) { check("corrupt epub throws", true, ""); }

        check("gutenberg strip", Extract.stripGutenbergBoilerplate(
                "header\n*** START OF THE PROJECT GUTENBERG EBOOK X ***\nHello\n"
                + "*** END OF THE PROJECT GUTENBERG EBOOK X ***\nfooter").equals("Hello"), "");
        check("wikitext", Extract.wikitextToText("== অধ্যায় ==\n[[গল্পগুচ্ছ|গল্প]] '''বড়''' {{টেমপ্লেট}}")
                .contains("গল্প"), Extract.wikitextToText("== অধ্যায় ==\n[[গল্পগুচ্ছ|গল্প]]"));
        check("update tag parse", "1.1".equals(UpdateCheck.parseTagFromLocation(
                "https://github.com/krishna073/pathokbondhu/releases/tag/v1.1")), "");
        check("update asset url", UpdateCheck.assetUrlFor("1.1").endsWith(
                "/releases/download/v1.1/PathokBondhu-1.1.apk"), UpdateCheck.assetUrlFor("1.1"));
        check("update isNewer", UpdateCheck.isNewer("1.10","1.9") && !UpdateCheck.isNewer("1.0","1.0"), "");

        // v1.1 real covers
        for (String type : new String[]{"epub","cbz","fb2","docx","mobi"}) {
            byte[] cover = Extract.coverBytes(new File(dir, "sample." + type), type);
            check(type + " cover bytes", cover != null && cover.length > 1000
                    && Extract.looksLikeImage(cover),
                    cover == null ? "null" : "len=" + cover.length);
        }
        check("txt cover null (generated fallback)",
                Extract.coverBytes(new File(dir,"sample.txt"), "txt") == null, "");
        check("corrupt cover null not crash",
                Extract.coverBytes(new File(dir,"sample.txt"), "epub") == null, "");
        java.util.List<Extract.Block> blocks =
                Extract.epubBlocks(new File(dir, "sample.epub"));
        int imgBlocks = 0; boolean blockText = false;
        for (Extract.Block b : blocks) {
            if (b.image != null && Extract.looksLikeImage(b.image)) imgBlocks++;
            if (b.text != null && b.text.contains(bn)) blockText = true;
        }
        check("epub inline image block", imgBlocks == 1, "images=" + imgBlocks);
        check("epub blocks text", blockText, "");

        // v1.2 auto-scan walker
        File scanRoot = new File(dir, "scan-tree");
        deleteTree(scanRoot);
        writeSized(new File(scanRoot, "Download/book1.pdf"), 20000);
        writeSized(new File(scanRoot, "Download/sub/book2.epub"), 20000);
        writeSized(new File(scanRoot, "Documents/small.txt"), 50);
        writeSized(new File(scanRoot, "Download/junk.pdf"), 100);
        writeSized(new File(scanRoot, "Download/photo.jpg"), 50000);
        writeSized(new File(scanRoot, "Download/skip.azw3"), 50000);
        writeSized(new File(scanRoot, ".hidden/secret.pdf"), 20000);
        writeSized(new File(scanRoot, "Android/data/x/book3.pdf"), 20000);
        writeSized(new File(scanRoot, "Download/.thumbnails/t.pdf"), 20000);
        writeSized(new File(scanRoot, "Books/deep/a/b/c/book4.cbz"), 20000);
        java.util.Set<String> ignored = new java.util.HashSet<>();
        ignored.add(new File(scanRoot, "Download/sub/book2.epub").getAbsolutePath());
        List<File> found = Scan.findBooks(
                java.util.Collections.singletonList(scanRoot), ignored, null);
        java.util.Set<String> names = new java.util.HashSet<>();
        for (File f : found) names.add(f.getName());
        check("scan finds nested books", names.contains("book1.pdf")
                && names.contains("book4.cbz") && names.contains("small.txt"), names.toString());
        check("scan skips junk/unsupported", !names.contains("junk.pdf")
                && !names.contains("photo.jpg") && !names.contains("skip.azw3"), names.toString());
        check("scan skips hidden/android/thumbs", !names.contains("secret.pdf")
                && !names.contains("book3.pdf") && !names.contains("t.pdf"), names.toString());
        check("scan ignore list", !names.contains("book2.epub"), names.toString());
        // dedupe across overlapping roots + cancel
        List<File> twice = Scan.findBooks(java.util.Arrays.asList(
                new File(scanRoot, "Download"), scanRoot),
                new java.util.HashSet<>(), null);
        java.util.Set<String> paths = new java.util.HashSet<>();
        for (File f : twice) paths.add(f.getAbsolutePath());
        check("scan dedupe overlapping roots", paths.size() == twice.size(),
                twice.size() + " vs " + paths.size());
        List<File> cancelled = Scan.findBooks(
                java.util.Collections.singletonList(scanRoot),
                new java.util.HashSet<>(), (f, n) -> false);
        check("scan cancellable", cancelled.size() == 1, "n=" + cancelled.size());
        check("scan dedupe key name+size",
                Scan.dedupeKey("গল্পগুচ্ছ.EPUB", 123).equals(Scan.dedupeKey("গল্পগুচ্ছ.epub", 123))
                && !Scan.dedupeKey("a.pdf", 1).equals(Scan.dedupeKey("a.pdf", 2)), "");
        check("scan ext normalize", Scan.extOf("x.HTM").equals("html")
                && Scan.extOf("noext").equals(""), "");

        // v1.3 swipe page-turn logic (threshold 150px as on phone ~56dp)
        check("swipe left = next", Swipe.decide(-300, 20, 200, 150) == 1, "");
        check("swipe right = prev", Swipe.decide(300, -20, 200, 150) == -1, "");
        check("swipe small touch ignored", Swipe.decide(-60, 5, 150, 150) == 0, "");
        check("swipe vertical ignored", Swipe.decide(-200, 260, 250, 150) == 0, "");
        check("swipe diagonal-ish ignored", Swipe.decide(-200, 150, 250, 150) == 0, "");
        check("swipe slow drag ignored", Swipe.decide(-400, 10, 1500, 150) == 0, "");
        check("swipe at threshold counts", Swipe.decide(-150, 0, 300, 150) == 1, "");
        check("swipe clamp first/last no wrap",
                Swipe.clampPage(0, -1, 188) == 0
                && Swipe.clampPage(187, 1, 188) == 187
                && Swipe.clampPage(6, 1, 188) == 7
                && Swipe.clampPage(6, -1, 188) == 5
                && Swipe.clampPage(0, 1, 0) == 0, "");

        // v1.8 tap sides to turn page (width 1080, slop 24px)
        check("tap left zone = prev", Swipe.decideTap(100, 1080, 4, 3, 120, 24) == -1, "");
        check("tap right zone = next", Swipe.decideTap(980, 1080, -4, 3, 120, 24) == 1, "");
        check("tap middle = nothing", Swipe.decideTap(540, 1080, 0, 0, 120, 24) == 0, "");
        check("tap zone edges", Swipe.decideTap(300, 1080, 0, 0, 120, 24) == -1
                && Swipe.decideTap(310, 1080, 0, 0, 120, 24) == 0
                && Swipe.decideTap(770, 1080, 0, 0, 120, 24) == 0
                && Swipe.decideTap(780, 1080, 0, 0, 120, 24) == 1, "");
        check("slow press is not a tap", Swipe.decideTap(980, 1080, 0, 0, 900, 24) == 0
                && Swipe.decideTap(100, 1080, 0, 0, 2000, 24) == 0, "");
        check("moved touch is not a tap", Swipe.decideTap(980, 1080, 60, 0, 120, 24) == 0
                && Swipe.decideTap(100, 1080, 0, 60, 120, 24) == 0, "");
        check("copy hold is full 2s", Swipe.COPY_HOLD_MS == 2000, "");
        check("selection forward delay lands at 2s",
                Swipe.selectionForwardDelayMs(500) == 1500
                && Swipe.selectionForwardDelayMs(400) == 1600
                && Swipe.selectionForwardDelayMs(0) == 2000
                && Swipe.selectionForwardDelayMs(5000) == 800, "");

        // v1.3 PDF text-layer extraction (samples: make_pdf_samples.py)
        String pdfText = PdfText.extractPageText(new File(dir, "sample-text.pdf"), 0);
        check("pdf text Tj+TJ flate", pdfText != null
                && pdfText.contains("PathokBondhu sample PDF page")
                && pdfText.contains("Second line here"),
                String.valueOf(pdfText));
        String pdfBn = PdfText.extractPageText(new File(dir, "sample-bengali.pdf"), 0);
        check("pdf bengali ToUnicode exact", "পাঠকবন্ধুতে বই পড়া সহজ".equals(pdfBn),
                String.valueOf(pdfBn));
        check("pdf image-only null", PdfText.extractPageText(
                new File(dir, "sample-image.pdf"), 0) == null, "");
        check("pdf bad page null", PdfText.extractPageText(
                new File(dir, "sample-text.pdf"), 5) == null, "");
        check("pdf corrupt null", PdfText.extractPageText(
                new File(dir, "sample.txt"), 0) == null, "");

        // v1.4 brightness mapping
        check("brightness dim end", Math.abs(ReaderTools.brightnessForSlider(0) - 0.02f) < 0.001, "");
        check("brightness full end", Math.abs(ReaderTools.brightnessForSlider(100) - 1f) < 0.001, "");
        check("brightness clamp", ReaderTools.brightnessForSlider(-5) == ReaderTools.brightnessForSlider(0)
                && ReaderTools.brightnessForSlider(500) == ReaderTools.brightnessForSlider(100), "");
        check("brightness roundtrip", ReaderTools.sliderForBrightness(
                ReaderTools.brightnessForSlider(37)) == 37
                && ReaderTools.sliderForBrightness(0f) == 0
                && ReaderTools.sliderForBrightness(2f) == 100, "");

        // v1.4 auto-scroll speed/step
        check("autoscroll speed clamp", ReaderTools.clampSpeed(0) == 1
                && ReaderTools.clampSpeed(99) == 10 && ReaderTools.clampSpeed(3) == 3, "");
        check("autoscroll faster = faster", ReaderTools.dpPerSecond(10)
                > ReaderTools.dpPerSecond(1) * 3, "");
        double rem = 0; double totalPx = 0;
        for (int i = 0; i < 20; i++) { // 20 ticks x 50ms = 1 second at density 3
            double[] step = ReaderTools.autoStep(3, 50, 3f, rem);
            totalPx += step[0]; rem = step[1];
        }
        double expectPx = ReaderTools.dpPerSecond(3) * 3;
        check("autoscroll step sums to speed", Math.abs(totalPx + rem - expectPx) < 0.01,
                totalPx + "+" + rem + " vs " + expectPx);
        double[] slow = ReaderTools.autoStep(1, 50, 1f, 0);
        check("autoscroll slow keeps remainder", slow[0] == 1 && slow[1] > 0 && slow[1] < 1,
                slow[0] + "," + slow[1]);

        // v1.12 auto page-turn interval/timer logic
        check("autopage interval default 30",
                ReaderTools.PAGE_INTERVAL_DEFAULT == 30
                        && ReaderTools.clampPageInterval(30) == 30, "");
        check("autopage interval clamp 10..120",
                ReaderTools.clampPageInterval(0) == 10
                        && ReaderTools.clampPageInterval(-50) == 10
                        && ReaderTools.clampPageInterval(999) == 120, "");
        check("autopage interval snaps to 10s steps",
                ReaderTools.clampPageInterval(34) == 30
                        && ReaderTools.clampPageInterval(36) == 40
                        && ReaderTools.clampPageInterval(115) == 120, "");
        check("autopage interval step up/down",
                ReaderTools.stepPageInterval(30, 1) == 40
                        && ReaderTools.stepPageInterval(30, -1) == 20
                        && ReaderTools.stepPageInterval(120, 1) == 120
                        && ReaderTools.stepPageInterval(10, -1) == 10, "");
        check("autopage has next page",
                ReaderTools.hasNextPage(0, 188)
                        && ReaderTools.hasNextPage(186, 188)
                        && !ReaderTools.hasNextPage(187, 188), "");
        check("autopage last/single/empty stops",
                !ReaderTools.hasNextPage(0, 1)
                        && !ReaderTools.hasNextPage(0, 0)
                        && !ReaderTools.hasNextPage(-1, 10), "");

        // v1.14 scroll-mode geometry: 188 pages, 1000px tall, 12px gap
        int[] tops = new int[188];
        int[] heights = new int[188];
        for (int i = 0; i < 188; i++) {
            heights[i] = 1000;
            tops[i] = 12 + i * 1012;
        }
        check("scroll page height aspect",
                ReaderTools.pageHeightForWidth(595, 842, 1080) == 1528
                        && ReaderTools.pageHeightForWidth(0, 0, 1080) == 1080,
                "" + ReaderTools.pageHeightForWidth(595, 842, 1080));
        check("scroll mostly visible page",
                ReaderTools.mostlyVisiblePage(tops[10], 900, tops, heights) == 10
                        && ReaderTools.mostlyVisiblePage(
                                tops[10] + 700, 900, tops, heights) == 11
                        && ReaderTools.mostlyVisiblePage(
                                tops[187], 900, tops, heights) == 187, "");
        check("scroll page at y gap/bounds",
                ReaderTools.pageAtY(0, tops, heights) == 0
                        && ReaderTools.pageAtY(tops[5] + 1005, tops, heights) == 5
                        && ReaderTools.pageAtY(tops[6] + 5, tops, heights) == 6
                        && ReaderTools.pageAtY(999999, tops, heights) == 187, "");
        int[] range = ReaderTools.renderRange(tops[50], 900, tops, heights, 1);
        check("scroll render window nearby only",
                range[0] == 49 && range[1] == 51,
                range[0] + ".." + range[1]);
        int[] rangeFirst = ReaderTools.renderRange(0, 900, tops, heights, 1);
        int[] rangeLast = ReaderTools.renderRange(
                tops[187], 900, tops, heights, 1);
        check("scroll render window clamped ends",
                rangeFirst[0] == 0 && rangeFirst[1] == 1
                        && rangeLast[0] == 186 && rangeLast[1] == 187,
                rangeFirst[0] + ".." + rangeFirst[1] + " / "
                        + rangeLast[0] + ".." + rangeLast[1]);
        check("scroll offset fraction clamp",
                ReaderTools.offsetFraction(tops[3], tops[3], 1000) == 0f
                        && Math.abs(ReaderTools.offsetFraction(
                                tops[3] + 250, tops[3], 1000) - 0.25f) < 0.001f
                        && ReaderTools.offsetFraction(0, tops[3], 1000) == 0f
                        && ReaderTools.offsetFraction(
                                tops[3] + 5000, tops[3], 1000) == 1f, "");
        check("cbz random access page bytes",
                Extract.cbzPageBytesRandom(new File(dir, "sample.cbz"),
                        "page2.png").length > 100, "");

        // v1.4 reading stats
        java.util.TimeZone dhaka = java.util.TimeZone.getTimeZone("Asia/Dhaka");
        java.util.Calendar cal = java.util.Calendar.getInstance(dhaka);
        cal.clear(); cal.set(2026, 11, 31, 23, 59, 0); // 31 Dec 2026 23:59 Dhaka
        check("stats dayKey local", Stats.dayKey(cal.getTimeInMillis(), dhaka)
                .equals("2026-12-31"), Stats.dayKey(cal.getTimeInMillis(), dhaka));
        check("stats dayKey UTC differs", Stats.dayKey(cal.getTimeInMillis(),
                java.util.TimeZone.getTimeZone("UTC")).equals("2026-12-31"), "");
        cal.add(java.util.Calendar.MINUTE, 2); // crosses midnight
        check("stats midnight boundary", Stats.dayKey(cal.getTimeInMillis(), dhaka)
                .equals("2027-01-01"), Stats.dayKey(cal.getTimeInMillis(), dhaka));
        check("stats shiftDay month/year", Stats.shiftDay("2026-12-31", 1, dhaka)
                .equals("2027-01-01") && Stats.shiftDay("2027-03-01", -1, dhaka)
                .equals("2027-02-28") && Stats.shiftDay("2028-03-01", -1, dhaka)
                .equals("2028-02-29"), "");
        java.util.Map<String, long[]> sm = Stats.parse("");
        Stats.add(sm, "2026-12-29", 600, 5);
        Stats.add(sm, "2026-12-30", 1200, 7);
        Stats.add(sm, "2026-12-31", 2700, 12);
        Stats.add(sm, "2026-12-31", -100, -3); // negatives ignored
        Stats.add(sm, "2026-12-20", 9999, 99); // outside week
        check("stats today", Stats.secondsOn(sm, "2026-12-31") == 2700, "");
        check("stats week last 7 days", Stats.weekSeconds(sm, "2026-12-31", dhaka)
                == 600 + 1200 + 2700, "" + Stats.weekSeconds(sm, "2026-12-31", dhaka));
        check("stats total pages", Stats.totalPages(sm) == 5 + 7 + 12 + 99, "");
        check("stats streak 3", Stats.streak(sm, "2026-12-31", dhaka) == 3, "");
        check("stats streak survives unread today",
                Stats.streak(sm, "2027-01-01", dhaka) == 3, "");
        check("stats streak breaks after gap",
                Stats.streak(sm, "2027-01-02", dhaka) == 0, "");
        String stored = Stats.serialize(sm);
        java.util.Map<String, long[]> sm2 = Stats.parse(stored + ";garbage;x:y:z");
        check("stats serialize roundtrip", Stats.secondsOn(sm2, "2026-12-31") == 2700
                && Stats.totalPages(sm2) == Stats.totalPages(sm), stored);
        check("stats idle cap", Stats.tickCounts(true, 1000, false)
                && !Stats.tickCounts(true, Stats.IDLE_CAP_MS + 1, false)
                && Stats.tickCounts(true, Stats.IDLE_CAP_MS + 1, true)
                && !Stats.tickCounts(false, 0, true), "");
        check("stats screenfuls forward only",
                Stats.screenfulsCrossed(0, 900, 1000) == 1
                && Stats.screenfulsCrossed(900, 100, 1000) == 0
                && Stats.screenfulsCrossed(0, 2700, 1000) == 3
                && Stats.screenfulsCrossed(0, 500, 0) == 0, "");


        // ---- v1.5 no-copy migration matrix ----
        File nc = new File(dir, "nocopy");
        deleteTree(nc);
        File ncBooks = new File(nc, "app/books"); ncBooks.mkdirs();
        File ncPhone = new File(nc, "phone/Download"); ncPhone.mkdirs();
        // ok: epub + pdf, copy and origin identical
        File okEpubOrigin = new File(ncPhone, "golpo.epub");
        copyFile(new File(dir, "sample.epub"), okEpubOrigin);
        copyFile(okEpubOrigin, new File(ncBooks, "ok1.epub"));
        Books.Book ok1 = mkBook("ok1", "epub", "ok1.epub", "scan",
                okEpubOrigin, okEpubOrigin.length());
        ok1.progress = 0.42; ok1.scrollY = 777; ok1.fav = true;
        ok1.bookmarks.add(new int[]{777}); ok1.bookmarkLabels.add("42%");
        File okPdfOrigin = new File(ncPhone, "thangliana.pdf");
        copyFile(new File(dir, "sample-text.pdf"), okPdfOrigin);
        copyFile(okPdfOrigin, new File(ncBooks, "ok2.pdf"));
        Books.Book ok2 = mkBook("ok2", "pdf", "ok2.pdf", "scan",
                okPdfOrigin, okPdfOrigin.length());
        ok2.page = 0; ok2.progress = 0.5;
        // kept: origin missing
        writeSized(new File(ncBooks, "miss.epub"), 5000);
        Books.Book miss = mkBook("miss", "epub", "miss.epub", "scan",
                new File(ncPhone, "gone.epub"), 5000);
        // kept: origin size differs from copy
        writeSized(new File(ncBooks, "mis1.epub"), 5000);
        File mis1Origin = new File(ncPhone, "mis1.epub"); writeSized(mis1Origin, 6000);
        Books.Book mis1 = mkBook("mis1", "epub", "mis1.epub", "scan", mis1Origin, 6000);
        // kept: recorded origin size differs (copy == origin now)
        writeSized(new File(ncBooks, "mis2.epub"), 5000);
        File mis2Origin = new File(ncPhone, "mis2.epub"); writeSized(mis2Origin, 5000);
        Books.Book mis2 = mkBook("mis2", "epub", "mis2.epub", "scan", mis2Origin, 9999);
        // kept: online book even though a matching file exists
        writeSized(new File(ncBooks, "onl.epub"), 5000);
        File onlOrigin = new File(ncPhone, "onl.epub"); writeSized(onlOrigin, 5000);
        Books.Book onl = mkBook("onl", "epub", "onl.epub", "wikisource", onlOrigin, 5000);
        // kept: manual book, no origin recorded
        writeSized(new File(ncBooks, "man.epub"), 5000);
        Books.Book man = mkBook("man", "epub", "man.epub", "", null, 0);
        // kept: origin path IS the copy (guard: never delete the book itself)
        writeSized(new File(ncBooks, "guard.epub"), 5000);
        Books.Book guard = mkBook("guard", "epub", "guard.epub", "scan",
                new File(ncBooks, "guard.epub"), 5000);
        // switch: copy already gone, origin verified by recorded size
        File nocopyOrigin = new File(ncPhone, "nocopy.txt"); writeSized(nocopyOrigin, 4000);
        Books.Book nocopy = mkBook("nocopy", "txt", "nocopy.txt", "scan",
                nocopyOrigin, 4000);

        java.util.List<Books.Book> lib = new java.util.ArrayList<>(
                java.util.Arrays.asList(ok1, ok2, miss, mis1, mis2, onl, man, guard, nocopy));
        long beforeBytes = Books.dirBytes(ncBooks);
        final int[] persistCalls = {0};
        final boolean[] copyAliveAtFirstPersist = {false};
        Books.Migration mig = Books.migrateToReference(ncBooks, lib, () -> {
            persistCalls[0]++;
            if (persistCalls[0] == 1)
                copyAliveAtFirstPersist[0] = new File(ncBooks, "ok1.epub").exists();
        });
        long expectFreed = okEpubOrigin.length() + okPdfOrigin.length();
        check("mig switched ok+nocopy", mig.switched == 3, "switched=" + mig.switched);
        check("mig kept matrix", mig.kept == 6 && mig.keptMissing == 1
                && mig.keptMismatch == 3 && mig.keptOnline == 1
                && mig.keptNoOrigin == 1,
                mig.kept + "/" + mig.keptMissing + "/" + mig.keptMismatch
                        + "/" + mig.keptOnline + "/" + mig.keptNoOrigin);
        check("mig freed bytes exact", mig.freedBytes == expectFreed,
                mig.freedBytes + " vs " + expectFreed);
        check("mig app storage drops by freed",
                Books.dirBytes(ncBooks) == beforeBytes - expectFreed,
                Books.dirBytes(ncBooks) + " vs " + (beforeBytes - expectFreed));
        check("mig persist before delete", persistCalls[0] >= 2
                && copyAliveAtFirstPersist[0], "calls=" + persistCalls[0]);
        check("mig ok books now reference", ok1.ref && ok2.ref && nocopy.ref
                && ok1.file.isEmpty() && !new File(ncBooks, "ok1.epub").exists()
                && !new File(ncBooks, "ok2.pdf").exists(), "");
        check("mig kept copies untouched", !miss.ref && !mis1.ref && !onl.ref
                && !man.ref && !guard.ref
                && new File(ncBooks, "miss.epub").exists()
                && new File(ncBooks, "onl.epub").exists()
                && new File(ncBooks, "guard.epub").exists(), "");
        check("mig progress/bookmark/fav preserved", ok1.progress == 0.42
                && ok1.scrollY == 777 && ok1.fav && ok1.bookmarks.size() == 1
                && ok2.progress == 0.5, "");
        check("mig resolve reads original epub",
                Books.resolveFile(ncBooks, ok1).getCanonicalFile().equals(okEpubOrigin.getCanonicalFile())
                && Extract.bookText(Books.resolveFile(ncBooks, ok1), "epub").contains(bn), "");
        String refPdfText = PdfText.extractPageText(Books.resolveFile(ncBooks, ok2), 0);
        check("mig resolve reads original pdf text", refPdfText != null
                && refPdfText.contains("PathokBondhu sample PDF page"),
                String.valueOf(refPdfText));
        // idempotent second run
        Books.Migration mig2 = Books.migrateToReference(ncBooks, lib, null);
        check("mig idempotent", mig2.switched == 0 && mig2.freedBytes == 0
                && mig2.kept == 6, mig2.switched + "/" + mig2.freedBytes + "/" + mig2.kept);
        // missing original later: state only, book + progress stay
        check("missing false while origin present", !Books.isMissing(ncBooks, ok2), "");
        okPdfOrigin.delete();
        check("missing true after origin deleted", Books.isMissing(ncBooks, ok2)
                && ok2.progress == 0.5 && lib.contains(ok2), "");
        copyFile(new File(dir, "sample-text.pdf"), okPdfOrigin);
        check("missing clears when file returns", !Books.isMissing(ncBooks, ok2), "");
        // leftover copy of a reference book cleaned on a later run
        copyFile(okEpubOrigin, new File(ncBooks, "ok1.epub"));
        ok1.file = "ok1.epub";
        Books.Migration mig3 = Books.migrateToReference(ncBooks, lib, null);
        check("mig leftover copy cleaned", mig3.switched == 0
                && mig3.freedBytes == okEpubOrigin.length()
                && !new File(ncBooks, "ok1.epub").exists() && ok1.file.isEmpty(),
                mig3.freedBytes + "");
        // 687MB-like library at small scale: 7 x 100KB copies -> ~0 app bytes
        File big = new File(dir, "nocopy-big");
        deleteTree(big);
        File bigBooks = new File(big, "app/books"); bigBooks.mkdirs();
        File bigPhone = new File(big, "phone"); bigPhone.mkdirs();
        java.util.List<Books.Book> bigLib = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            File origin = new File(bigPhone, "book" + i + ".pdf");
            writeSized(origin, 100 * 1024);
            copyFile(origin, new File(bigBooks, "b" + i + ".pdf"));
            bigLib.add(mkBook("b" + i, "pdf", "b" + i + ".pdf", "scan",
                    origin, origin.length()));
        }
        long bigBefore = Books.dirBytes(bigBooks);
        Books.Migration bigMig = Books.migrateToReference(bigBooks, bigLib, null);
        check("mig 687-like storage reclaimed", bigBefore == 700L * 1024
                && bigMig.switched == 7 && bigMig.freedBytes == bigBefore
                && Books.dirBytes(bigBooks) == 0,
                bigBefore + " freed=" + bigMig.freedBytes
                + " left=" + Books.dirBytes(bigBooks));
        check("fmtSize bn/en", Books.fmtSize(687L * 1024 * 1024, false).equals("৬৮৭ এমবি")
                && Books.fmtSize(687L * 1024 * 1024, true).equals("687 MB")
                && Books.fmtSize(1536L * 1024 * 1024, true).equals("1.5 GB")
                && Books.fmtSize(12 * 1024, false).equals("১২ কেবি"),
                Books.fmtSize(687L * 1024 * 1024, false));


        // ---- v1.6 popular shelf ----
        java.util.List<Online.Item> curated = Shelf.curatedBangla();
        check("shelf curated 24+", curated.size() >= 24, curated.size() + "");
        java.util.Set<String> refs = new java.util.HashSet<>();
        boolean curatedOk = true;
        for (Online.Item it : curated) {
            if (it.title.isEmpty() || it.author.isEmpty() || it.ref.isEmpty()
                    || !"wikisource".equals(it.source) || !it.fromShelf
                    || !refs.add(it.ref)) curatedOk = false;
        }
        check("shelf curated integrity", curatedOk, refs.size() + "/" + curated.size());
        // bare titles are disambiguation stubs on bn.wikisource (near-empty
        // export) and some famous books are not there at all: none may ship
        String[] bannedRefs = {"দেবদাস", "গোরা", "শেষের কবিতা", "সঞ্চিতা",
                "চোখের বালি", "পথের পাঁচালী", "নৌকাডুবি (রবীন্দ্রনাথ ঠাকুর)"};
        boolean noStubs = true;
        for (String b : bannedRefs) if (refs.contains(b)) noStubs = false;
        check("shelf no stub/dead refs", noStubs, refs.toString());
        check("shelf demo titles verified present",
                refs.contains("গল্পগুচ্ছ (প্রথম খণ্ড)")
                        && refs.contains("দেবদাস (শরৎচন্দ্র চট্টোপাধ্যায়)")
                        && refs.contains("শ্রীকান্ত (প্রথম পর্ব)"), "");

        // cache serialize roundtrip (offline Gutenberg shelf)
        Online.Item pride = new Online.Item();
        pride.title = "Pride and Prejudice"; pride.author = "Jane Austen";
        pride.ref = "https://www.gutenberg.org/files/1342/1342-0.txt";
        pride.source = "gutenberg";
        pride.coverUrl = "https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg";
        java.util.List<Online.Item> round = Shelf.deserialize(
                Shelf.serialize(java.util.Collections.singletonList(pride)));
        check("shelf cache roundtrip", round.size() == 1
                && round.get(0).title.equals(pride.title)
                && round.get(0).author.equals(pride.author)
                && round.get(0).ref.equals(pride.ref)
                && round.get(0).coverUrl.equals(pride.coverUrl)
                && round.get(0).fromShelf, round.size() + "");
        check("shelf cache junk safe",
                Shelf.deserialize("not json").isEmpty()
                        && Shelf.deserialize("").isEmpty()
                        && Shelf.deserialize(null).isEmpty(), "");

        // already-in-library matching
        java.util.List<Books.Book> lib2 = new java.util.ArrayList<>();
        Books.Book gg = new Books.Book();
        gg.id = "x1"; gg.title = "গল্পগুচ্ছ"; gg.author = "রবীন্দ্রনাথ ঠাকুর";
        lib2.add(gg);
        Books.Book pp = new Books.Book();
        pp.id = "x2"; pp.title = "Pride and Prejudice"; pp.author = "Jane Austen";
        lib2.add(pp);
        Books.Book other = new Books.Book();
        other.id = "x3"; other.title = "দেবদাস"; other.author = "অন্য লেখক";
        lib2.add(other);
        check("shelf owned bangla volume match",
                Shelf.findInLibrary(lib2, curated.get(0)) == gg, "");
        check("shelf owned gutenberg match",
                Shelf.findInLibrary(lib2, pride) == pp, "");
        Online.Item devdas = null;
        for (Online.Item it : curated) if (it.title.equals("দেবদাস")) devdas = it;
        check("shelf author mismatch not owned",
                devdas != null && Shelf.findInLibrary(lib2, devdas) == null, "");
        check("shelf norm", Shelf.norm("গল্পগুচ্ছ (প্রথম খণ্ড)").equals(Shelf.norm("গল্পগুচ্ছ"))
                && Shelf.norm("Pride and Prejudice!").equals("prideandprejudice"), "");

        // Gutendex popular parsing on the saved live sample
        String gutJson = new String(java.nio.file.Files.readAllBytes(
                new File(dir, "gutendex.json").toPath()), StandardCharsets.UTF_8);
        Online.Page gutPage = Online.parseGutendexPage(gutJson);
        check("gutendex popular parse", !gutPage.items.isEmpty()
                && gutPage.items.get(0).title.equals("Pride and Prejudice")
                && gutPage.items.get(0).author.equals("Jane Austen")
                && gutPage.items.get(0).coverUrl.contains("1342")
                && gutPage.next.isEmpty(),
                gutPage.items.isEmpty() ? "empty"
                        : gutPage.items.get(0).author + " " + gutPage.items.get(0).coverUrl);
        check("flipAuthor", Online.flipAuthor("Austen, Jane").equals("Jane Austen")
                && Online.flipAuthor("Homer").equals("Homer")
                && Online.flipAuthor("").equals(""), "");

        // ---- v1.7 greeting name: ask once, only on fresh install ----
        // fresh install, never asked -> prompt
        GreetingName.Decision fresh = GreetingName.decide(false, false, false);
        check("name fresh prompts once", fresh.prompt && !fresh.legacy, "");
        // after answering (typed or skipped) -> never again, even though
        // the install now counts as existing
        check("name answered never again",
                !GreetingName.decide(true, false, true).prompt
                        && !GreetingName.decide(true, false, false).prompt, "");
        // upgrade (existing prefs/library) -> no prompt, legacy Krishna kept
        GreetingName.Decision up = GreetingName.decide(false, false, true);
        check("name upgrade no prompt legacy", !up.prompt && up.legacy, "");
        // seeded upgrade on later opens stays legacy, still no prompt
        GreetingName.Decision up2 = GreetingName.decide(true, true, true);
        check("name upgrade seeded stays", !up2.prompt && up2.legacy, "");
        // legacy greeting per language, v1.9 time bands
        check("name legacy greeting bn/en",
                GreetingName.greeting(9, false, true, "").equals("শুভ সকাল, কৃষ্ণ")
                        && GreetingName.greeting(13, false, true, "").equals("শুভ দুপুর, কৃষ্ণ")
                        && GreetingName.greeting(16, false, true, "").equals("শুভ বিকাল, কৃষ্ণ")
                        && GreetingName.greeting(19, false, true, "").equals("শুভ সন্ধ্যা, কৃষ্ণ")
                        && GreetingName.greeting(23, false, true, "").equals("শুভ রাত্রি, কৃষ্ণ")
                        && GreetingName.greeting(0, false, true, "").equals("শুভ রাত্রি, কৃষ্ণ")
                        && GreetingName.greeting(9, true, true, "").equals("Good morning, Krishna")
                        && GreetingName.greeting(13, true, true, "").equals("Good afternoon, Krishna")
                        && GreetingName.greeting(16, true, true, "").equals("Good afternoon, Krishna")
                        && GreetingName.greeting(19, true, true, "").equals("Good evening, Krishna")
                        && GreetingName.greeting(23, true, true, "").equals("Good night, Krishna")
                        && GreetingName.greeting(0, true, true, "").equals("Good night, Krishna"),
                GreetingName.greeting(19, false, true, ""));
        // v1.9 band boundaries: 21:59/22:00, 04:59/05:00, 11:59/12:00,
        // 15:59/16:00, 16:59/17:00 (hour granularity), BN+EN, with/without name
        check("greeting band boundaries bn",
                GreetingName.greeting(21, false, false, "").equals("শুভ সন্ধ্যা")
                        && GreetingName.greeting(22, false, false, "").equals("শুভ রাত্রি")
                        && GreetingName.greeting(4, false, false, "").equals("শুভ রাত্রি")
                        && GreetingName.greeting(5, false, false, "").equals("শুভ সকাল")
                        && GreetingName.greeting(11, false, false, "").equals("শুভ সকাল")
                        && GreetingName.greeting(12, false, false, "").equals("শুভ দুপুর")
                        && GreetingName.greeting(15, false, false, "").equals("শুভ দুপুর")
                        && GreetingName.greeting(16, false, false, "").equals("শুভ বিকাল")
                        && GreetingName.greeting(17, false, false, "").equals("শুভ সন্ধ্যা"),
                GreetingName.greeting(0, false, false, ""));
        check("greeting band boundaries en",
                GreetingName.greeting(21, true, false, "").equals("Good evening")
                        && GreetingName.greeting(22, true, false, "").equals("Good night")
                        && GreetingName.greeting(4, true, false, "").equals("Good night")
                        && GreetingName.greeting(5, true, false, "").equals("Good morning")
                        && GreetingName.greeting(11, true, false, "").equals("Good morning")
                        && GreetingName.greeting(12, true, false, "").equals("Good afternoon")
                        && GreetingName.greeting(15, true, false, "").equals("Good afternoon")
                        && GreetingName.greeting(16, true, false, "").equals("Good afternoon")
                        && GreetingName.greeting(17, true, false, "").equals("Good evening"),
                GreetingName.greeting(0, true, false, ""));
        check("greeting band boundaries with name",
                GreetingName.greeting(0, false, false, "রহিম").equals("শুভ রাত্রি, রহিম")
                        && GreetingName.greeting(16, false, false, "রহিম").equals("শুভ বিকাল, রহিম")
                        && GreetingName.greeting(0, true, false, "Priya").equals("Good night, Priya")
                        && GreetingName.greeting(16, true, false, "Priya").equals("Good afternoon, Priya"),
                "");
        // typed name stored as typed, used in both languages
        check("name typed greeting bn/en",
                GreetingName.greeting(19, false, false, "রহিম").equals("শুভ সন্ধ্যা, রহিম")
                        && GreetingName.greeting(9, true, false, "Priya").equals("Good morning, Priya")
                        && GreetingName.greeting(9, false, false, "Priya").equals("শুভ সকাল, Priya"),
                "");
        // skip / cleared name -> greeting without a name
        check("name skip greeting no name",
                GreetingName.greeting(19, false, false, "").equals("শুভ সন্ধ্যা")
                        && GreetingName.greeting(9, true, false, "   ").equals("Good morning")
                        && GreetingName.greeting(9, true, false, null).equals("Good morning"),
                "");
        // clean: trim, collapse whitespace/newlines, cap length
        check("name clean",
                GreetingName.clean("  রহিম   উদ্দিন \n").equals("রহিম উদ্দিন")
                        && GreetingName.clean(null).equals("")
                        && GreetingName.clean(new String(new char[60])
                                .replace('\0', 'x')).length() == 40,
                GreetingName.clean("  রহিম   উদ্দিন \n"));
        // settings: saving the legacy name unchanged keeps per-language
        // default; any edit (incl. clear) leaves legacy behind
        check("name legacy unchanged in settings",
                GreetingName.legacyUnchanged(true, "Krishna")
                        && GreetingName.legacyUnchanged(true, "কৃষ্ণ")
                        && !GreetingName.legacyUnchanged(true, "রহিম")
                        && !GreetingName.legacyUnchanged(true, "")
                        && !GreetingName.legacyUnchanged(false, "Krishna"),
                "");
        check("name display legacy vs typed",
                GreetingName.displayName(true, "ignored", false).equals("কৃষ্ণ")
                        && GreetingName.displayName(true, "ignored", true).equals("Krishna")
                        && GreetingName.displayName(false, " রহিম ", true).equals("রহিম"),
                "");


        // ---- নাইট মোড / Night Mode (v1.11 light-warm look) ----
        // strength clamp + default (70: demo-like, not too orange)
        check("night strength clamp",
                NightMode.clampStrength(-5) == 0
                        && NightMode.clampStrength(150) == 100
                        && NightMode.clampStrength(80) == 80
                        && NightMode.STRENGTH_DEFAULT == 70, "");
        // off / strength 0 = identity, exactly the previous look
        int[] samples = {0xFFFFFFFF, 0xFF000000, 0xFF38BDF8, 0xFF9A3412, 0x80123456};
        boolean identity = true;
        for (int c : samples)
            identity &= NightMode.transform(NightMode.pageMatrix(0), c) == c
                    && NightMode.transform(NightMode.imageMatrix(0), c) == c;
        check("night strength 0 identity", identity, "");
        // PDF page full strength: white -> LIGHT cream (still light,
        // warm R>G>B), black text stays black — no inversion anywhere
        int pageWhite = NightMode.transform(NightMode.pageMatrix(100), 0xFFFFFFFF);
        int pageBlack = NightMode.transform(NightMode.pageMatrix(100), 0xFF000000);
        check("night pdf white to light cream",
                pageWhite == NightMode.PAGE_BG
                        && ((pageWhite >> 16) & 0xFF) > 240
                        && (pageWhite & 0xFF) > 190
                        && ((pageWhite >> 16) & 0xFF) > ((pageWhite >> 8) & 0xFF)
                        && ((pageWhite >> 8) & 0xFF) > (pageWhite & 0xFF),
                Integer.toHexString(pageWhite));
        check("night pdf black stays dark",
                pageBlack == 0xFF000000, Integer.toHexString(pageBlack));
        // default strength: white already light warm cream, not orange
        int defWhite = NightMode.transform(
                NightMode.pageMatrix(NightMode.STRENGTH_DEFAULT), 0xFFFFFFFF);
        check("night default light warm not orange",
                ((defWhite >> 16) & 0xFF) >= 248
                        && (defWhite & 0xFF) >= 215
                        && ((defWhite >> 16) & 0xFF) - (defWhite & 0xFF) <= 35,
                Integer.toHexString(defWhite));
        // strong readable contrast at default and full strength
        double cDef = NightMode.contrast(
                NightMode.transform(NightMode.pageMatrix(
                        NightMode.STRENGTH_DEFAULT), 0xFF000000),
                defWhite);
        double c100 = NightMode.contrast(pageBlack, pageWhite);
        check("night pdf contrast strong", cDef > 10.0 && c100 > 10.0,
                "cDef=" + cDef + " c100=" + c100);
        // warmth monotonic: blue (warmth) drops as strength rises,
        // page stays light at every strength
        int blue0 = NightMode.transform(NightMode.pageMatrix(0), 0xFFFFFFFF) & 0xFF;
        int blue50 = NightMode.transform(NightMode.pageMatrix(50), 0xFFFFFFFF) & 0xFF;
        int blue100 = pageWhite & 0xFF;
        check("night warmth monotonic light",
                blue0 > blue50 && blue50 > blue100 && blue100 > 190,
                blue0 + "/" + blue50 + "/" + blue100);
        // images: gentle warm tint, never inverted (black stays black,
        // white -> soft cream, still light)
        int imgWhite = NightMode.transform(NightMode.imageMatrix(100), 0xFFFFFFFF);
        int imgBlack = NightMode.transform(NightMode.imageMatrix(100), 0xFF000000);
        check("night image warm tint not inverted",
                imgBlack == 0xFF000000
                        && ((imgWhite >> 16) & 0xFF) == 245
                        && ((imgWhite >> 8) & 0xFF) == 230
                        && (imgWhite & 0xFF) == 201,
                Integer.toHexString(imgWhite));
        // text-book colours: white->cream page, black->dark brown ink
        check("night text page/ink endpoints",
                NightMode.pageBg(0) == 0xFFFFFFFF
                        && NightMode.pageBg(100) == NightMode.PAGE_BG
                        && NightMode.pageInk(0) == 0xFF000000
                        && NightMode.pageInk(100) == NightMode.PAGE_INK
                        && NightMode.contrast(NightMode.pageInk(
                                NightMode.STRENGTH_DEFAULT),
                                NightMode.pageBg(NightMode.STRENGTH_DEFAULT)) > 10.0,
                "");
        // colour lerp endpoints + midpoint
        check("night lerp endpoints",
                NightMode.lerpColor(0xFFFFFFFF, NightMode.PAGE_BG, 0f) == 0xFFFFFFFF
                        && NightMode.lerpColor(0xFFFFFFFF, NightMode.PAGE_BG, 1f)
                                == NightMode.PAGE_BG
                        && NightMode.lerpColor(0xFF000000, NightMode.PAGE_INK, 1f)
                                == NightMode.PAGE_INK, "");
        // chrome framing readable, not orange-washed (small R-B gap)
        check("night chrome contrast",
                NightMode.contrast(NightMode.CHROME_INK,
                        NightMode.CHROME_BG) > 7.0
                        && ((NightMode.CHROME_BG >> 16) & 0xFF)
                                - (NightMode.CHROME_BG & 0xFF) <= 16, "");

        // v1.15 heart: parse, popup decision, count cache rules
        check("heart parse up_count",
                Heart.parseUpCount("{\"data\":{\"up_count\":20}}") == 20, "");
        check("heart parse missing", Heart.parseUpCount("{}") == -1, "");
        check("heart popup fresh never",
                !Heart.shouldPopup(0, 16, false, false, 0), "");
        check("heart popup upgrade once",
                Heart.shouldPopup(0, 16, true, false, 0)
                        && !Heart.shouldPopup(16, 16, true, false, 16), "");
        check("heart popup later version",
                Heart.shouldPopup(15, 16, true, false, 15), "");
        check("heart popup hearted never",
                !Heart.shouldPopup(15, 16, true, true, 0), "");
        check("heart display optimistic pending",
                Heart.displayCount(20, true) == 21
                        && Heart.displayCount(-1, false) == -1, "");
        check("heart cache never backwards",
                Heart.cacheAfterGive(20, 20) == 21
                        && Heart.cacheAfterFetch(25, 20) == 25, "");

        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        if (fail > 0) System.exit(1);
    }
}
