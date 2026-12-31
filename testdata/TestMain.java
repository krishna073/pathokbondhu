import com.krishna.pathokbondhu.Extract;
import com.krishna.pathokbondhu.Scan;
import com.krishna.pathokbondhu.PdfText;
import com.krishna.pathokbondhu.ReaderTools;
import com.krishna.pathokbondhu.Stats;
import com.krishna.pathokbondhu.Swipe;
import com.krishna.pathokbondhu.UpdateCheck;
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

        System.out.println("RESULT pass=" + pass + " fail=" + fail);
        if (fail > 0) System.exit(1);
    }
}
