package com.krishna.pathokbondhu;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Pure-Java text extraction for EPUB / TXT / HTML. JVM-testable. */
public final class Extract {
    private Extract() {}

    public static final class Meta {
        public String title = "";
        public String author = "";
    }

    static byte[] readAll(InputStream in, long cap) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > cap) throw new IOException("too-large");
        }
        return out.toByteArray();
    }

    public static String readTextFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return decodeText(readAll(in, 64L * 1024 * 1024));
        }
    }

    /** UTF-8 (BOM aware), falling back to UTF-16 BOM, then windows-1252. */
    public static String decodeText(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF)
            return new String(b, 3, b.length - 3, StandardCharsets.UTF_8);
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE)
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16LE"));
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF)
            return new String(b, 2, b.length - 2, Charset.forName("UTF-16BE"));
        try {
            java.nio.charset.CharsetDecoder dec = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            return dec.decode(java.nio.ByteBuffer.wrap(b)).toString();
        } catch (Exception e) {
            return new String(b, Charset.forName("windows-1252"));
        }
    }

    // ---------- EPUB ----------
    private static Map<String, byte[]> unzip(File f, long capEach) throws IOException {
        Map<String, byte[]> map = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName().replace('\\', '/');
                // Only keep text-ish entries we may need; skip images/fonts.
                String low = name.toLowerCase();
                if (low.endsWith(".xhtml") || low.endsWith(".html") || low.endsWith(".htm")
                        || low.endsWith(".opf") || low.endsWith(".xml")
                        || low.endsWith(".txt") || low.endsWith(".ncx")) {
                    map.put(name, readAll(zis, capEach));
                } else {
                    // drain
                    byte[] buf = new byte[8192];
                    while (zis.read(buf) != -1) { /* skip */ }
                }
            }
        }
        if (map.isEmpty()) throw new IOException("not-epub");
        return map;
    }

    private static String findOpfPath(Map<String, byte[]> map) {
        byte[] container = map.get("META-INF/container.xml");
        if (container != null) {
            String s = decodeText(container);
            Matcher m = Pattern.compile("full-path\\s*=\\s*\"([^\"]+)\"").matcher(s);
            if (m.find()) return m.group(1);
        }
        for (String k : map.keySet()) if (k.toLowerCase().endsWith(".opf")) return k;
        return null;
    }

    private static String dirOf(String path) {
        int i = path.lastIndexOf('/');
        return i < 0 ? "" : path.substring(0, i + 1);
    }

    /** Resolve href relative to OPF dir, normalising ../ and ./ and %20 etc. */
    static String resolve(String baseDir, String href) {
        String h = href;
        int hash = h.indexOf('#');
        if (hash >= 0) h = h.substring(0, hash);
        try { h = java.net.URLDecoder.decode(h, "UTF-8"); } catch (Exception ignored) {}
        String joined = h.startsWith("/") ? h.substring(1) : baseDir + h;
        List<String> parts = new ArrayList<>();
        for (String p : joined.split("/")) {
            if (p.equals(".") || p.isEmpty()) continue;
            if (p.equals("..")) { if (!parts.isEmpty()) parts.remove(parts.size() - 1); }
            else parts.add(p);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) { if (i > 0) sb.append('/'); sb.append(parts.get(i)); }
        return sb.toString();
    }

    public static Meta epubMeta(File f) {
        Meta meta = new Meta();
        try {
            Map<String, byte[]> map = unzip(f, 8L * 1024 * 1024);
            String opfPath = findOpfPath(map);
            if (opfPath == null || !map.containsKey(opfPath)) return meta;
            String opf = decodeText(map.get(opfPath));
            meta.title = firstTag(opf, "dc:title");
            if (meta.title.isEmpty()) meta.title = firstTag(opf, "title");
            meta.author = firstTag(opf, "dc:creator");
            if (meta.author.isEmpty()) meta.author = firstTag(opf, "creator");
        } catch (Exception ignored) {}
        return meta;
    }

    private static String firstTag(String xml, String tag) {
        Matcher m = Pattern.compile("<" + Pattern.quote(tag) + "(?:\\s[^>]*)?>(.*?)</"
                + Pattern.quote(tag) + ">", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(xml);
        if (!m.find()) return "";
        return decodeEntities(stripTags(m.group(1))).trim();
    }

    /** Full reflowed text of an EPUB in spine order. Throws on corrupt file. */
    public static String epubText(File f) throws IOException {
        Map<String, byte[]> map = unzip(f, 32L * 1024 * 1024);
        String opfPath = findOpfPath(map);
        List<String> ordered = new ArrayList<>();
        if (opfPath != null && map.containsKey(opfPath)) {
            String opf = decodeText(map.get(opfPath));
            String base = dirOf(opfPath);
            Map<String, String> manifest = new HashMap<>();
            Matcher items = Pattern.compile("<item\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            while (items.find()) {
                String tag = items.group();
                String id = attr(tag, "id"), href = attr(tag, "href");
                if (id != null && href != null) manifest.put(id, resolve(base, href));
            }
            Matcher refs = Pattern.compile("<itemref\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            while (refs.find()) {
                String idref = attr(refs.group(), "idref");
                String path = idref == null ? null : manifest.get(idref);
                if (path != null && map.containsKey(path)) ordered.add(path);
            }
        }
        if (ordered.isEmpty()) {
            // Fallback: every html/xhtml entry, sorted by name.
            List<String> keys = new ArrayList<>(map.keySet());
            java.util.Collections.sort(keys);
            for (String k : keys) {
                String low = k.toLowerCase();
                if (low.endsWith(".xhtml") || low.endsWith(".html") || low.endsWith(".htm"))
                    ordered.add(k);
            }
        }
        if (ordered.isEmpty()) throw new IOException("not-epub");
        StringBuilder sb = new StringBuilder();
        for (String path : ordered) {
            String text = htmlToText(decodeText(map.get(path)));
            if (!text.trim().isEmpty()) {
                if (sb.length() > 0) sb.append("\n\n");
                sb.append(text.trim());
            }
        }
        if (sb.length() == 0) throw new IOException("empty-epub");
        return sb.toString();
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*\"([^\"]*)\"",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        if (m.find()) return m.group(1);
        m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*'([^']*)'",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    // ---------- HTML / wiki ----------
    public static String stripTags(String s) {
        return s.replaceAll("(?s)<[^>]*>", "");
    }

    public static String htmlToText(String html) {
        String s = html;
        s = s.replaceAll("(?is)<script\\b[^>]*>.*?</script>", " ");
        s = s.replaceAll("(?is)<style\\b[^>]*>.*?</style>", " ");
        s = s.replaceAll("(?is)<head\\b[^>]*>.*?</head>", " ");
        s = s.replaceAll("(?i)<br\\s*/?>", "\n");
        s = s.replaceAll("(?i)</(p|div|h[1-6]|li|tr|blockquote|section|article)>", "\n\n");
        s = s.replaceAll("(?i)<li\\b[^>]*>", "• ");
        s = stripTags(s);
        s = decodeEntities(s);
        return tidy(s);
    }

    /** Rough wikitext -> plain text (for Wikisource fallback). */
    public static String wikitextToText(String w) {
        String s = w;
        s = s.replaceAll("(?s)<!--.*?-->", " ");
        s = s.replaceAll("(?s)\\{\\|.*?\\|\\}", " ");            // tables
        // templates, nested-ish: repeat a few times
        for (int i = 0; i < 4; i++) s = s.replaceAll("\\{\\{[^{}]*\\}\\}", " ");
        s = s.replaceAll("\\[\\[(?:[^\\]|]*\\|)?([^\\]]*)\\]\\]", "$1"); // [[a|b]] -> b
        s = s.replaceAll("\\[(?:https?://\\S+)\\s+([^\\]]*)\\]", "$1");
        s = s.replaceAll("\\[https?://\\S+\\]", " ");
        s = s.replaceAll("(?m)^=+\\s*(.*?)\\s*=+\\s*$", "\n$1\n");
        s = s.replaceAll("'{2,}", "");
        s = s.replaceAll("(?m)^[#*:;]+\\s*", "");
        s = stripTags(s);
        s = decodeEntities(s);
        return tidy(s);
    }

    public static String tidy(String s) {
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        s = s.replaceAll("[ \\t\\u00A0]+", " ");
        s = s.replaceAll("(?m)^ +", "");
        s = s.replaceAll("\n{3,}", "\n\n");
        return s.trim();
    }

    public static String decodeEntities(String s) {
        String out = s
                .replace("&nbsp;", " ").replace("&#160;", " ")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'")
                .replace("&mdash;", "—").replace("&ndash;", "–")
                .replace("&hellip;", "…").replace("&rsquo;", "’")
                .replace("&lsquo;", "‘").replace("&rdquo;", "”").replace("&ldquo;", "“");
        Matcher m = Pattern.compile("&#(x[0-9a-fA-F]+|\\d+);").matcher(out);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                String g = m.group(1);
                int cp = g.startsWith("x") ? Integer.parseInt(g.substring(1), 16)
                        : Integer.parseInt(g);
                m.appendReplacement(sb, Matcher.quoteReplacement(
                        new String(Character.toChars(cp))));
            } catch (Exception e) {
                m.appendReplacement(sb, " ");
            }
        }
        m.appendTail(sb);
        return sb.toString().replace("&amp;", "&");
    }

    /** Strip Project Gutenberg header/footer boilerplate if present. */
    public static String stripGutenbergBoilerplate(String s) {
        int start = indexOfMarker(s, "*** START OF");
        if (start >= 0) {
            int nl = s.indexOf('\n', start);
            if (nl >= 0) s = s.substring(nl + 1);
        }
        int end = indexOfMarker(s, "*** END OF");
        if (end >= 0) s = s.substring(0, end);
        return tidy(s);
    }

    private static int indexOfMarker(String s, String marker) {
        int i = s.indexOf(marker);
        return i;
    }

    /** Plain-language unsupported-format error (Bengali + English). */
    public static final class Unsupported extends Exception {
        public final String bn, en;
        Unsupported(String bn, String en) { super(en); this.bn = bn; this.en = en; }
    }

    /** Dispatch by type for every text format v1 supports. */
    public static String bookText(File f, String type) throws Exception {
        switch (type) {
            case "epub": return epubText(f);
            case "txt": return tidy(readTextFile(f));
            case "html": return htmlToText(readTextFile(f));
            case "fb2": return fb2Text(f);
            case "docx": return docxText(f);
            case "rtf": return rtfText(readTextFile(f));
            case "mobi": return mobiText(f);
            case "azw3": case "azw": case "kfx":
                throw new Unsupported(
                        "AZW3/KF8 বই এখনো পাঠকবন্ধুতে চলবে না। EPUB বা MOBI সংস্করণ থাকলে সেটা যোগ করো।",
                        "AZW3/KF8 books do not work in PathokBondhu yet. Add an EPUB or MOBI copy if you have one.");
            case "cbr":
                throw new Unsupported(
                        "CBR (RAR) কমিক এখনো চলবে না। CBZ সংস্করণ থাকলে সেটা যোগ করো।",
                        "CBR (RAR) comics do not work yet. Add a CBZ copy if you have one.");
            case "djvu":
                throw new Unsupported(
                        "DJVU বই এখনো পাঠকবন্ধুতে চলবে না। PDF সংস্করণ থাকলে সেটা যোগ করো।",
                        "DJVU books do not work in PathokBondhu yet. Add a PDF copy if you have one.");
            default:
                throw new Unsupported(
                        "এই ধরনের ফাইল এখনো চলবে না। PDF, EPUB, TXT, FB2, HTML, DOCX, RTF, MOBI বা CBZ দাও।",
                        "This file type is not supported yet. Use PDF, EPUB, TXT, FB2, HTML, DOCX, RTF, MOBI or CBZ.");
        }
    }

    public static Meta metaFor(File f, String type) {
        Meta meta = new Meta();
        try {
            if ("epub".equals(type)) return epubMeta(f);
            if ("fb2".equals(type)) {
                String xml = readTextFile(f);
                meta.title = firstTag(xml, "book-title");
                String first = firstTag(xml, "first-name");
                String last = firstTag(xml, "last-name");
                meta.author = (first + " " + last).trim();
            } else if ("docx".equals(type)) {
                Map<String, byte[]> map = unzipAll(f);
                byte[] core = map.get("docProps/core.xml");
                if (core != null) {
                    String xml = decodeText(core);
                    meta.title = firstTag(xml, "dc:title");
                    meta.author = firstTag(xml, "dc:creator");
                }
            } else if ("html".equals(type)) {
                String html = readTextFile(f);
                meta.title = firstTag(html, "title");
            } else if ("mobi".equals(type)) {
                meta.title = mobiTitle(f);
            }
        } catch (Exception ignored) {}
        return meta;
    }

    private static Map<String, byte[]> unzipAll(File f) throws IOException {
        Map<String, byte[]> map = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                map.put(e.getName().replace('\\', '/'), readAll(zis, 32L * 1024 * 1024));
            }
        }
        return map;
    }

    // ---------- FB2 ----------
    public static String fb2Text(File f) throws IOException {
        String xml = readTextFile(f);
        // body only, drop description/binary
        String body = xml;
        Matcher bm = Pattern.compile("(?is)<body\\b[^>]*>(.*?)</body>").matcher(xml);
        if (bm.find()) body = bm.group(1);
        body = body.replaceAll("(?is)<binary\\b[^>]*>.*?</binary>", " ");
        body = body.replaceAll("(?i)</(p|title|subtitle|v|text-author|date)>", "\n\n");
        body = body.replaceAll("(?i)<empty-line\\s*/>", "\n");
        body = body.replaceAll("(?i)<br\\s*/?>", "\n");
        String text = tidy(decodeEntities(stripTags(body)));
        if (text.isEmpty()) throw new IOException("empty-fb2");
        return text;
    }

    // ---------- DOCX ----------
    public static String docxText(File f) throws IOException {
        Map<String, byte[]> map = unzipAll(f);
        byte[] doc = map.get("word/document.xml");
        if (doc == null) throw new IOException("not-docx");
        String xml = decodeText(doc);
        xml = xml.replaceAll("(?i)</w:p>", "\n\n");
        xml = xml.replaceAll("(?i)<w:br[^>]*/>", "\n");
        xml = xml.replaceAll("(?i)<w:tab[^>]*/>", " ");
        String text = tidy(decodeEntities(stripTags(xml)));
        if (text.isEmpty()) throw new IOException("empty-docx");
        return text;
    }

    // ---------- RTF ----------
    public static String rtfText(String rtf) {
        StringBuilder out = new StringBuilder();
        int i = 0, n = rtf.length();
        int ucSkip = 1;          // chars to skip after unicode fallback
        int skip = 0;
        java.util.Deque<Boolean> ignoreStack = new java.util.ArrayDeque<>();
        boolean ignore = false;
        while (i < n) {
            char c = rtf.charAt(i);
            if (c == '{') { ignoreStack.push(ignore); i++; continue; }
            if (c == '}') { ignore = ignoreStack.isEmpty() ? false : ignoreStack.pop(); i++; continue; }
            if (c == '\\') {
                if (i + 1 >= n) break;
                char next = rtf.charAt(i + 1);
                if (next == '\'' && i + 3 < n) {
                    if (!ignore && skip == 0) {
                        try {
                            int v = Integer.parseInt(rtf.substring(i + 2, i + 4), 16);
                            out.append((char) v);
                        } catch (Exception ignored) {}
                    } else if (skip > 0) skip--;
                    i += 4;
                    continue;
                }
                if (!Character.isLetter(next)) {
                    if (!ignore) {
                        if (next == '~') out.append(' ');
                        else if (next == '-' ) { /* soft hyphen */ }
                        else if (next == '\\' || next == '{' || next == '}') out.append(next);
                        else if (next == '*') ignore = true; // destination group
                    }
                    i += 2;
                    continue;
                }
                int j = i + 1;
                while (j < n && Character.isLetter(rtf.charAt(j))) j++;
                String word = rtf.substring(i + 1, j);
                int k = j;
                if (k < n && (rtf.charAt(k) == '-' || Character.isDigit(rtf.charAt(k)))) {
                    k++;
                    while (k < n && Character.isDigit(rtf.charAt(k))) k++;
                }
                String num = rtf.substring(j, k);
                if (k < n && rtf.charAt(k) == ' ') k++; // delimiter
                if (isRtfIgnoredDestination(word)) ignore = true;
                else if (!ignore) {
                    switch (word) {
                        case "par": case "sect": out.append("\n\n"); break;
                        case "line": out.append("\n"); break;
                        case "tab": out.append(" "); break;
                        case "uc":
                            try { ucSkip = Integer.parseInt(num); } catch (Exception ignored) {}
                            break;
                        case "u":
                            try {
                                int cp = Integer.parseInt(num);
                                if (cp < 0) cp += 65536;
                                out.append((char) cp);
                                skip = ucSkip;
                            } catch (Exception ignored) {}
                            break;
                        default: break;
                    }
                }
                i = k;
                continue;
            }
            if (!ignore && c != '\r' && c != '\n') {
                if (skip > 0) skip--;
                else out.append(c);
            }
            i++;
        }
        return tidy(out.toString());
    }

    private static boolean isRtfIgnoredDestination(String w) {
        switch (w) {
            case "fonttbl": case "colortbl": case "stylesheet": case "info":
            case "pict": case "object": case "header": case "footer":
            case "footnote": case "annotation": case "generator":
            case "themedata": case "colorschememapping": case "latentstyles":
            case "datastore": case "rsidtbl": case "listtable":
            case "listoverridetable": case "revtbl": case "filetbl":
                return true;
            default: return false;
        }
    }

    // ---------- MOBI (classic PalmDOC) ----------
    private static byte[] readFileBytes(File f, long cap) throws IOException {
        try (InputStream in = new FileInputStream(f)) { return readAll(in, cap); }
    }

    private static int u16(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }
    private static long u32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
                | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    public static String mobiTitle(File f) {
        try {
            byte[] data = readFileBytes(f, 64L * 1024 * 1024);
            int[] rec = mobiRecordOffsets(data);
            if (rec.length < 2) return "";
            int r0 = rec[0];
            // Full name offset/length at record0+84/+88 (MOBI spec)
            if (data.length < r0 + 92) return "";
            long nameOff = u32(data, r0 + 84);
            long nameLen = u32(data, r0 + 88);
            if (nameLen <= 0 || nameLen > 512 || r0 + nameOff + nameLen > data.length) return "";
            byte[] nb = new byte[(int) nameLen];
            System.arraycopy(data, (int) (r0 + nameOff), nb, 0, (int) nameLen);
            return decodeText(nb).trim();
        } catch (Exception e) { return ""; }
    }

    private static int[] mobiRecordOffsets(byte[] data) throws IOException {
        if (data.length < 78) throw new IOException("not-mobi");
        String type = new String(data, 60, 8, StandardCharsets.US_ASCII);
        if (!type.startsWith("BOOKMOBI") && !type.startsWith("TEXtREAd"))
            throw new IOException("not-mobi");
        int numRecords = u16(data, 76);
        if (numRecords <= 0 || 78 + numRecords * 8 > data.length)
            throw new IOException("not-mobi");
        int[] offs = new int[numRecords];
        for (int i = 0; i < numRecords; i++) offs[i] = (int) u32(data, 78 + i * 8);
        return offs;
    }

    public static String mobiText(File f) throws Exception {
        byte[] data = readFileBytes(f, 128L * 1024 * 1024);
        int[] rec = mobiRecordOffsets(data);
        if (rec.length < 2) throw new IOException("not-mobi");
        int r0 = rec[0];
        if (data.length < r0 + 16) throw new IOException("not-mobi");
        int compression = u16(data, r0);            // 1 none, 2 PalmDOC, 17480 HUFF/CDIC
        long textLen = u32(data, r0 + 4);
        int recordCount = u16(data, r0 + 8);
        int recordSize = u16(data, r0 + 10);
        int encryption = u16(data, r0 + 12);
        if (encryption != 0) {
            throw new Unsupported(
                    "এই MOBI বইটা তালা দেওয়া (DRM), তাই খোলা যাবে না। তালা ছাড়া কপি থাকলে সেটা যোগ করো।",
                    "This MOBI book is DRM-protected, so it cannot be opened. Add an unprotected copy if you have one.");
        }
        // MOBI header: encoding at +12 (65001 UTF-8, 1252 cp1252), extra flags at +240
        long encoding = 1252;
        int extraFlags = 0;
        if (data.length >= r0 + 16 + 16) encoding = u32(data, r0 + 16 + 12);
        // Extra data flags: u16 at record0+242, valid when MOBI header >= 228 bytes
        long mobiHeaderLen = data.length >= r0 + 24 ? u32(data, r0 + 20) : 0;
        if (mobiHeaderLen >= 228 && data.length >= r0 + 244) extraFlags = u16(data, r0 + 242);
        if (compression == 17480) {
            throw new Unsupported(
                    "এই MOBI বইয়ের ভেতরের চাপ (HUFF) পাঠকবন্ধু এখনো খুলতে পারে না। EPUB সংস্করণ থাকলে সেটা যোগ করো।",
                    "This MOBI book uses HUFF compression, which PathokBondhu cannot open yet. Add an EPUB copy if you have one.");
        }
        if (compression != 1 && compression != 2) throw new IOException("bad-mobi");
        if (recordCount <= 0 || recordCount > rec.length - 1) recordCount = rec.length - 1;
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        for (int i = 1; i <= recordCount; i++) {
            int start = rec[i];
            int end = (i + 1 < rec.length) ? rec[i + 1] : data.length;
            if (start < 0 || start >= data.length || end <= start) continue;
            end = Math.min(end, data.length);
            int len = end - start;
            // trailing entries per extra flags: strip multibyte + trailing size entries
            len -= trailingBytes(data, start, len, extraFlags);
            if (len <= 0) continue;
            byte[] chunk = new byte[len];
            System.arraycopy(data, start, chunk, 0, len);
            byte[] plain = compression == 2 ? palmdocDecompress(chunk) : chunk;
            text.write(plain, 0, plain.length);
            if (text.size() > 64L * 1024 * 1024) break;
        }
        byte[] bytes = text.toByteArray();
        if (textLen > 0 && textLen < bytes.length) {
            byte[] trimmed = new byte[(int) textLen];
            System.arraycopy(bytes, 0, trimmed, 0, (int) textLen);
            bytes = trimmed;
        }
        if (bytes.length == 0) throw new IOException("empty-mobi");
        String raw = encoding == 65001
                ? new String(bytes, StandardCharsets.UTF_8)
                : new String(bytes, Charset.forName("windows-1252"));
        String out = htmlToText(raw);
        if (out.trim().isEmpty()) throw new IOException("empty-mobi");
        return out;
    }

    private static int trailingBytes(byte[] data, int start, int len, int extraFlags) {
        if (extraFlags == 0 || len <= 0) return 0;
        int total = 0;
        int flags = extraFlags >> 1;
        int pos = start + len;
        while (flags != 0) {
            if ((flags & 1) != 0) {
                // variable-length size encoded backwards from pos
                int size = 0, shift = 0, p = pos - 1, guard = 0;
                while (p >= start && guard++ < 4) {
                    int b = data[p] & 0xFF;
                    size |= (b & 0x7F) << shift;
                    shift += 7;
                    p--;
                    if ((b & 0x80) != 0) break;
                }
                total += size;
                pos -= size;
                if (pos <= start) break;
            }
            flags >>= 1;
        }
        if ((extraFlags & 1) != 0 && pos > start) {
            int last = data[pos - 1] & 0x03;
            total += last + 1;
        }
        return Math.max(0, Math.min(total, len));
    }

    /** PalmDOC LZ77 decompression. */
    public static byte[] palmdocDecompress(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int i = 0;
        while (i < in.length) {
            int c = in[i++] & 0xFF;
            if (c == 0) {
                out.write(0);
            } else if (c >= 1 && c <= 8) {
                for (int k = 0; k < c && i < in.length; k++) out.write(in[i++]);
            } else if (c <= 0x7F) {
                out.write(c);
            } else if (c <= 0xBF) {
                if (i >= in.length) break;
                int c2 = in[i++] & 0xFF;
                int dist = ((c << 8) | c2) >> 3 & 0x7FF;
                int length = (c2 & 0x07) + 3;
                byte[] cur = out.toByteArray();
                int from = cur.length - dist;
                if (dist == 0 || from < 0) continue;
                for (int k = 0; k < length; k++) {
                    byte[] now = out.toByteArray();
                    out.write(now[from + k < now.length ? from + k : now.length - 1]);
                }
            } else {
                out.write(' ');
                out.write(c ^ 0x80);
            }
        }
        return out.toByteArray();
    }

    // ---------- CBZ ----------
    public static List<String> cbzPageNames(File f) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String low = e.getName().toLowerCase();
                if (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png")
                        || low.endsWith(".gif") || low.endsWith(".webp")
                        || low.endsWith(".bmp")) {
                    names.add(e.getName());
                }
            }
        }
        java.util.Collections.sort(names, Extract::naturalCompare);
        return names;
    }

    public static byte[] cbzPageBytes(File f, String name) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (e.getName().equals(name)) return readAll(zis, 32L * 1024 * 1024);
            }
        }
        throw new IOException("page-not-found");
    }

    /**
     * One CBZ page by random access (v1.14 scroll mode renders a few
     * neighbouring pages; scanning the zip from the start for each
     * would inflate every skipped page). Falls back to the streaming
     * reader when the central directory can't be used.
     */
    public static byte[] cbzPageBytesRandom(File f, String name) throws IOException {
        try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(f)) {
            ZipEntry e = zf.getEntry(name);
            if (e != null) {
                try (InputStream in = zf.getInputStream(e)) {
                    return readAll(in, 32L * 1024 * 1024);
                }
            }
        } catch (IOException ignored) {
            // fall through to the streaming reader below
        }
        return cbzPageBytes(f, name);
    }

    static int naturalCompare(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?!$)", "");
                String nb = b.substring(sj, j).replaceFirst("^0+(?!$)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int cmp = na.compareTo(nb);
                if (cmp != 0) return cmp;
            } else {
                int cmp = Character.toLowerCase(ca) - Character.toLowerCase(cb);
                if (cmp != 0) return cmp;
                i++; j++;
            }
        }
        return a.length() - b.length();
    }


    // ---------- Covers (v1.1: the book's own cover image) ----------
    public static boolean isImageName(String name) {
        String low = name.toLowerCase();
        return low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png")
                || low.endsWith(".gif") || low.endsWith(".webp") || low.endsWith(".bmp");
    }

    /** Raw cover image bytes for a book, or null if the book has none. Never throws. */
    public static byte[] coverBytes(File f, String type) {
        try {
            switch (type) {
                case "epub": return epubCoverBytes(f);
                case "cbz": {
                    List<String> pages = cbzPageNames(f);
                    return pages.isEmpty() ? null : cbzPageBytes(f, pages.get(0));
                }
                case "fb2": return fb2CoverBytes(f);
                case "docx": return docxCoverBytes(f);
                case "mobi": return mobiCoverBytes(f);
                default: return null; // pdf handled by PdfRenderer; txt/html/rtf: generated
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] zipEntryBytes(File f, String wanted) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (!e.isDirectory() && e.getName().replace('\\', '/').equals(wanted))
                    return readAll(zis, 16L * 1024 * 1024);
            }
        }
        return null;
    }

    private static List<String> zipEntryNames(File f) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null)
                if (!e.isDirectory()) names.add(e.getName().replace('\\', '/'));
        }
        return names;
    }

    static final class ManifestItem {
        String id, href, mediaType, properties;
    }

    private static List<ManifestItem> opfManifest(String opf, String base) {
        List<ManifestItem> items = new ArrayList<>();
        Matcher m = Pattern.compile("<item\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
        while (m.find()) {
            String tag = m.group();
            ManifestItem it = new ManifestItem();
            it.id = attr(tag, "id");
            String href = attr(tag, "href");
            it.href = href == null ? null : resolve(base, href);
            it.mediaType = attr(tag, "media-type");
            it.properties = attr(tag, "properties");
            if (it.href != null) items.add(it);
        }
        return items;
    }

    /** EPUB cover: meta name=cover, properties=cover-image, guide cover, first image. */
    public static byte[] epubCoverBytes(File f) throws IOException {
        Map<String, byte[]> text = unzip(f, 8L * 1024 * 1024);
        String opfPath = findOpfPath(text);
        String coverPath = null;
        if (opfPath != null && text.containsKey(opfPath)) {
            String opf = decodeText(text.get(opfPath));
            String base = dirOf(opfPath);
            List<ManifestItem> items = opfManifest(opf, base);
            Map<String, ManifestItem> byId = new HashMap<>();
            for (ManifestItem it : items) if (it.id != null) byId.put(it.id, it);
            // 1) <meta name="cover" content="id"/>
            Matcher meta = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            while (meta.find() && coverPath == null) {
                String tag = meta.group();
                if ("cover".equalsIgnoreCase(attr(tag, "name"))) {
                    ManifestItem it = byId.get(attr(tag, "content"));
                    if (it != null) coverPath = it.href;
                }
            }
            // 2) properties="cover-image"
            if (coverPath == null) for (ManifestItem it : items) {
                if (it.properties != null && it.properties.contains("cover-image")) {
                    coverPath = it.href; break;
                }
            }
            // 3) guide reference type="cover" (image, or cover page xhtml with <img>)
            if (coverPath == null) {
                Matcher refs = Pattern.compile("<reference\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
                while (refs.find()) {
                    String tag = refs.group();
                    String typeAttr = attr(tag, "type");
                    if (typeAttr != null && typeAttr.toLowerCase().contains("cover")) {
                        String href = attr(tag, "href");
                        if (href != null) {
                            String resolved = resolve(base, href);
                            if (isImageName(resolved)) coverPath = resolved;
                            else {
                                byte[] page = text.get(resolved);
                                if (page != null) coverPath = firstImgSrc(
                                        decodeText(page), dirOf(resolved));
                            }
                        }
                        break;
                    }
                }
            }
            // 4) manifest image whose name/id says cover, else first manifest image
            if (coverPath == null) {
                ManifestItem firstImage = null;
                for (ManifestItem it : items) {
                    boolean img = (it.mediaType != null && it.mediaType.startsWith("image/"))
                            || isImageName(it.href);
                    if (!img) continue;
                    if (firstImage == null) firstImage = it;
                    String probe = (it.id + " " + it.href).toLowerCase();
                    if (probe.contains("cover")) { coverPath = it.href; break; }
                }
                if (coverPath == null && firstImage != null) coverPath = firstImage.href;
            }
        }
        if (coverPath == null) {
            // last resort: first image entry in the zip, cover-named first
            String first = null;
            for (String name : zipEntryNames(f)) {
                if (!isImageName(name)) continue;
                if (first == null) first = name;
                if (name.toLowerCase().contains("cover")) { first = name; break; }
            }
            coverPath = first;
        }
        if (coverPath == null) return null;
        byte[] bytes = zipEntryBytes(f, coverPath);
        return (bytes != null && bytes.length > 0) ? bytes : null;
    }

    private static String firstImgSrc(String html, String baseDir) {
        Matcher m = Pattern.compile("<(?:img|image)\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(html);
        while (m.find()) {
            String tag = m.group();
            String src = attr(tag, "src");
            if (src == null) src = attr(tag, "xlink:href");
            if (src == null) src = attr(tag, "href");
            if (src != null && !src.startsWith("data:") && !src.startsWith("http"))
                return resolve(baseDir, src);
        }
        return null;
    }

    /** FB2 cover: <coverpage><image href="#id"/></coverpage> + <binary id>. */
    public static byte[] fb2CoverBytes(File f) throws IOException {
        String xml = readTextFile(f);
        String id = null;
        Matcher cp = Pattern.compile("(?is)<coverpage>(.*?)</coverpage>").matcher(xml);
        if (cp.find()) {
            Matcher im = Pattern.compile("<image\\b[^>]*>", Pattern.CASE_INSENSITIVE)
                    .matcher(cp.group(1));
            if (im.find()) {
                String href = attr(im.group(), "xlink:href");
                if (href == null) href = attr(im.group(), "href");
                if (href != null && href.startsWith("#")) id = href.substring(1);
            }
        }
        Matcher bins = Pattern.compile(
                "(?is)<binary\\b([^>]*)>(.*?)</binary>").matcher(xml);
        String firstB64 = null;
        while (bins.find()) {
            String binId = attr("<binary" + bins.group(1) + ">", "id");
            if (firstB64 == null) firstB64 = bins.group(2);
            if (id != null && id.equals(binId)) return base64Decode(bins.group(2));
        }
        return firstB64 == null ? null : base64Decode(firstB64);
    }

    static byte[] base64Decode(String s) {
        String clean = s.replaceAll("[^A-Za-z0-9+/=]", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int[] table = new int[128];
        java.util.Arrays.fill(table, -1);
        String alpha = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        for (int i = 0; i < alpha.length(); i++) table[alpha.charAt(i)] = i;
        int acc = 0, bits = 0;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c == '=') break;
            if (c >= 128 || table[c] < 0) continue;
            acc = (acc << 6) | table[c];
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out.write((acc >> bits) & 0xFF);
            }
        }
        byte[] b = out.toByteArray();
        return b.length == 0 ? null : b;
    }

    /** DOCX cover: first embedded image under word/media/. */
    public static byte[] docxCoverBytes(File f) throws IOException {
        List<String> media = new ArrayList<>();
        for (String name : zipEntryNames(f))
            if (name.startsWith("word/media/") && isImageName(name)) media.add(name);
        if (media.isEmpty()) return null;
        java.util.Collections.sort(media, Extract::naturalCompare);
        return zipEntryBytes(f, media.get(0));
    }

    /** MOBI cover: EXTH record 201 (cover offset) from first image record. */
    public static byte[] mobiCoverBytes(File f) throws IOException {
        byte[] data = readFileBytes(f, 128L * 1024 * 1024);
        int[] rec = mobiRecordOffsets(data);
        if (rec.length < 2) return null;
        int r0 = rec[0];
        if (data.length < r0 + 132) return null;
        long headerLen = u32(data, r0 + 20);
        long firstImage = u32(data, r0 + 108);
        long exthFlags = u32(data, r0 + 128);
        if (firstImage == 0xFFFFFFFFL || firstImage >= rec.length) return null;
        long coverOffset = -1;
        if ((exthFlags & 0x40) != 0) {
            int exth = (int) (r0 + 16 + headerLen);
            if (exth + 12 <= data.length
                    && "EXTH".equals(new String(data, exth, 4, StandardCharsets.US_ASCII))) {
                long exthLen = u32(data, exth + 4);
                long count = u32(data, exth + 8);
                int pos = exth + 12;
                int end = (int) Math.min(data.length, exth + exthLen);
                for (int i = 0; i < count && pos + 8 <= end; i++) {
                    long type = u32(data, pos);
                    long len = u32(data, pos + 4);
                    if (len < 8 || pos + len > end) break;
                    if ((type == 201 || type == 202) && len >= 12) {
                        long v = u32(data, pos + 8);
                        if (type == 201) coverOffset = v;
                        else if (coverOffset < 0) coverOffset = v;
                    }
                    pos += len;
                }
            }
        }
        if (coverOffset < 0) return null;
        long idx = firstImage + coverOffset;
        if (idx < 0 || idx >= rec.length) return null;
        int start = rec[(int) idx];
        int end = (idx + 1 < rec.length) ? rec[(int) idx + 1] : data.length;
        if (start < 0 || start >= data.length || end <= start) return null;
        end = Math.min(end, data.length);
        if (end - start > 16 * 1024 * 1024) return null;
        byte[] img = new byte[end - start];
        System.arraycopy(data, start, img, 0, img.length);
        return looksLikeImage(img) ? img : null;
    }

    public static boolean looksLikeImage(byte[] b) {
        if (b == null || b.length < 4) return false;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return true;        // JPEG
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F') return true;              // GIF
        if (b[0] == 'B' && b[1] == 'M') return true;                             // BMP
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E'; // WEBP
    }

    // ---------- EPUB reading blocks (text + inline images) ----------
    public static final class Block {
        public String text;      // non-null for text blocks
        public byte[] image;     // non-null for image blocks
        Block(String text, byte[] image) { this.text = text; this.image = image; }
    }

    /** Spine-ordered blocks; inline <img> become image blocks. Throws if corrupt. */
    public static List<Block> epubBlocks(File f) throws IOException {
        Map<String, byte[]> map = unzip(f, 32L * 1024 * 1024);
        String opfPath = findOpfPath(map);
        List<String> ordered = new ArrayList<>();
        if (opfPath != null && map.containsKey(opfPath)) {
            String opf = decodeText(map.get(opfPath));
            String base = dirOf(opfPath);
            Map<String, String> manifest = new HashMap<>();
            for (ManifestItem it : opfManifest(opf, base))
                if (it.id != null) manifest.put(it.id, it.href);
            Matcher refs = Pattern.compile("<itemref\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(opf);
            while (refs.find()) {
                String path = manifest.get(attr(refs.group(), "idref"));
                if (path != null && map.containsKey(path)) ordered.add(path);
            }
        }
        if (ordered.isEmpty()) {
            List<String> keys = new ArrayList<>(map.keySet());
            java.util.Collections.sort(keys);
            for (String k : keys) {
                String low = k.toLowerCase();
                if (low.endsWith(".xhtml") || low.endsWith(".html") || low.endsWith(".htm"))
                    ordered.add(k);
            }
        }
        if (ordered.isEmpty()) throw new IOException("not-epub");
        List<Block> blocks = new ArrayList<>();
        Map<String, byte[]> imageCache = new HashMap<>();
        Pattern imgTag = Pattern.compile("<(?:img|image)\\b[^>]*?/?>",
                Pattern.CASE_INSENSITIVE);
        for (String path : ordered) {
            String html = decodeText(map.get(path));
            String baseDir = dirOf(path);
            Matcher m = imgTag.matcher(html);
            int last = 0;
            while (m.find()) {
                addTextBlock(blocks, html.substring(last, m.start()));
                String tag = m.group();
                String src = attr(tag, "src");
                if (src == null) src = attr(tag, "xlink:href");
                if (src == null) src = attr(tag, "href");
                if (src != null && !src.startsWith("data:") && !src.startsWith("http")) {
                    String resolved = resolve(baseDir, src);
                    byte[] img = imageCache.get(resolved);
                    if (img == null && !imageCache.containsKey(resolved)) {
                        img = zipEntryBytes(f, resolved);
                        imageCache.put(resolved, img);
                    }
                    if (img != null && img.length > 0) blocks.add(new Block(null, img));
                }
                last = m.end();
            }
            addTextBlock(blocks, html.substring(last));
        }
        boolean anyText = false;
        for (Block b : blocks) if (b.text != null && !b.text.trim().isEmpty()) anyText = true;
        if (!anyText) throw new IOException("empty-epub");
        return blocks;
    }

    private static void addTextBlock(List<Block> blocks, String html) {
        String text = htmlToText(html).trim();
        if (!text.isEmpty()) blocks.add(new Block(text, null));
    }

}
