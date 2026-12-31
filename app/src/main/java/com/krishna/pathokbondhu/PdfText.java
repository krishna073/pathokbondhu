package com.krishna.pathokbondhu;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

/**
 * Best-effort PDF text-layer extraction (own implementation, no library).
 * Handles FlateDecode content streams, Tj/TJ text, literal + hex strings,
 * UTF-16BE strings, and ToUnicode CMaps (bfchar/bfrange) — the piece that
 * makes embedded-font Bengali PDFs copy as real Bengali when the book
 * carries a proper text layer. Returns null when there is no usable text
 * layer or the result looks garbled, so the UI can say so plainly instead
 * of copying nonsense. Scanned/image PDFs have no text layer: null.
 */
public final class PdfText {
    private PdfText() {}

    private static final class Obj {
        String dict = "";
        byte[] stream; // decoded if FlateDecode
    }

    public static String extractPageText(File file, int pageIndex) {
        try {
            if (file == null || !file.exists() || file.length() > 80L * 1024 * 1024)
                return null;
            byte[] data = new byte[(int) file.length()];
            try (FileInputStream in = new FileInputStream(file)) {
                int off = 0, n;
                while (off < data.length && (n = in.read(data, off, data.length - off)) > 0)
                    off += n;
            }
            return extractPageText(data, pageIndex);
        } catch (Exception e) {
            return null;
        }
    }

    public static String extractPageText(byte[] pdf, int pageIndex) {
        try {
            Map<Integer, Obj> objs = parseObjects(pdf);
            List<Integer> pages = pageOrder(objs);
            if (pageIndex < 0 || pageIndex >= pages.size()) return null;
            Obj page = objs.get(pages.get(pageIndex));
            if (page == null) return null;

            Map<String, Map<Integer, String>> fontCmaps = fontCmaps(objs, page);
            StringBuilder out = new StringBuilder();
            int[] bad = {0}, total = {0};
            for (int contentRef : contentRefs(page.dict)) {
                Obj content = objs.get(contentRef);
                if (content == null || content.stream == null) continue;
                parseContent(content.stream, fontCmaps, out, bad, total);
            }
            String text = clean(out.toString());
            if (!usable(text, bad[0], total[0])) return null;
            return text;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------- object / page structure ----------

    private static Map<Integer, Obj> parseObjects(byte[] pdf) {
        Map<Integer, Obj> map = new HashMap<>();
        String latin = new String(pdf, StandardCharsets.ISO_8859_1);
        Matcher m = Pattern.compile("(\\d+)\\s+\\d+\\s+obj\\b").matcher(latin);
        while (m.find()) {
            int num = Integer.parseInt(m.group(1));
            int start = m.end();
            int end = latin.indexOf("endobj", start);
            if (end < 0) continue;
            Obj o = new Obj();
            int streamAt = latin.indexOf("stream", start);
            if (streamAt >= 0 && streamAt < end) {
                o.dict = latin.substring(start, streamAt);
                int dataStart = streamAt + 6;
                if (dataStart < pdf.length && pdf[dataStart] == '\r') dataStart++;
                if (dataStart < pdf.length && pdf[dataStart] == '\n') dataStart++;
                int dataEnd = latin.indexOf("endstream", dataStart);
                if (dataEnd < 0 || dataEnd > end + 9) dataEnd = end;
                while (dataEnd > dataStart
                        && (pdf[dataEnd - 1] == '\n' || pdf[dataEnd - 1] == '\r'))
                    dataEnd--;
                byte[] raw = new byte[Math.max(0, dataEnd - dataStart)];
                System.arraycopy(pdf, dataStart, raw, 0, raw.length);
                o.stream = o.dict.contains("FlateDecode") ? inflate(raw) : raw;
            } else {
                o.dict = latin.substring(start, end);
            }
            map.put(num, o);
        }
        return map;
    }

    private static byte[] inflate(byte[] raw) {
        try {
            Inflater inf = new Inflater();
            inf.setInput(raw);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0) break;
                out.write(buf, 0, n);
            }
            inf.end();
            return out.size() == 0 ? null : out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Integer> refsIn(String s) {
        List<Integer> refs = new ArrayList<>();
        Matcher m = Pattern.compile("(\\d+)\\s+\\d+\\s+R").matcher(s);
        while (m.find()) refs.add(Integer.parseInt(m.group(1)));
        return refs;
    }

    private static List<Integer> pageOrder(Map<Integer, Obj> objs) {
        // Walk the Pages tree from the root (largest /Count) via /Kids.
        Obj root = null;
        int bestCount = -1;
        for (Obj o : objs.values()) {
            if (o.dict.contains("/Type") && o.dict.contains("/Pages")
                    && o.dict.contains("/Kids")) {
                Matcher cm = Pattern.compile("/Count\\s+(\\d+)").matcher(o.dict);
                int count = cm.find() ? Integer.parseInt(cm.group(1)) : 0;
                if (count > bestCount) { bestCount = count; root = o; }
            }
        }
        List<Integer> pages = new ArrayList<>();
        if (root != null) collectPages(objs, root, pages, 0);
        if (pages.isEmpty()) {
            List<Integer> nums = new ArrayList<>(objs.keySet());
            java.util.Collections.sort(nums);
            for (int n : nums) {
                String d = objs.get(n).dict;
                if (d.contains("/Type") && Pattern.compile("/Type\\s*/Page(?![a-zA-Z])")
                        .matcher(d).find()) pages.add(n);
            }
        }
        return pages;
    }

    private static void collectPages(Map<Integer, Obj> objs, Obj node,
                                     List<Integer> pages, int depth) {
        if (depth > 12) return;
        Matcher km = Pattern.compile("/Kids\\s*\\[([^\\]]*)\\]").matcher(node.dict);
        if (!km.find()) return;
        for (int ref : refsIn(km.group(1))) {
            Obj kid = objs.get(ref);
            if (kid == null) continue;
            if (kid.dict.contains("/Kids")) collectPages(objs, kid, pages, depth + 1);
            else pages.add(ref);
        }
    }

    private static List<Integer> contentRefs(String pageDict) {
        Matcher m = Pattern.compile("/Contents\\s*(\\[[^\\]]*\\]|\\d+\\s+\\d+\\s+R)")
                .matcher(pageDict);
        if (!m.find()) return new ArrayList<>();
        return refsIn(m.group(1));
    }

    /** font resource name (e.g. F1) -> ToUnicode map, when present. */
    private static Map<String, Map<Integer, String>> fontCmaps(
            Map<Integer, Obj> objs, Obj page) {
        Map<String, Map<Integer, String>> result = new HashMap<>();
        String resources = page.dict;
        Matcher rm = Pattern.compile("/Resources\\s+(\\d+)\\s+\\d+\\s+R").matcher(page.dict);
        if (rm.find()) {
            Obj res = objs.get(Integer.parseInt(rm.group(1)));
            if (res != null) resources = res.dict;
        }
        // Font entries may be inline or in a referenced /Font dict object.
        String fontDict = resources;
        Matcher fm = Pattern.compile("/Font\\s+(\\d+)\\s+\\d+\\s+R").matcher(resources);
        if (fm.find()) {
            Obj fd = objs.get(Integer.parseInt(fm.group(1)));
            if (fd != null) fontDict = fd.dict;
        }
        Matcher entries = Pattern.compile("/([A-Za-z0-9_\\-\\.]+)\\s+(\\d+)\\s+\\d+\\s+R")
                .matcher(fontDict);
        while (entries.find()) {
            String name = entries.group(1);
            if (name.equals("Font") || name.equals("Resources")
                    || name.equals("XObject") || name.equals("ProcSet")) continue;
            Obj font = objs.get(Integer.parseInt(entries.group(2)));
            if (font == null) continue;
            Matcher tm = Pattern.compile("/ToUnicode\\s+(\\d+)\\s+\\d+\\s+R")
                    .matcher(font.dict);
            if (!tm.find()) continue;
            Obj cmapObj = objs.get(Integer.parseInt(tm.group(1)));
            if (cmapObj == null || cmapObj.stream == null) continue;
            Map<Integer, String> cmap = parseCmap(
                    new String(cmapObj.stream, StandardCharsets.ISO_8859_1));
            if (!cmap.isEmpty()) result.put(name, cmap);
        }
        return result;
    }

    private static String hexToUtf16(String hex) {
        hex = hex.replaceAll("\\s", "");
        if (hex.length() % 2 == 1) hex += "0";
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF)
            return new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        // CMap destinations are UTF-16BE code units.
        if (b.length % 2 == 0 && b.length >= 2)
            return new String(b, StandardCharsets.UTF_16BE);
        return new String(b, StandardCharsets.ISO_8859_1);
    }

    private static Map<Integer, String> parseCmap(String cmap) {
        Map<Integer, String> map = new HashMap<>();
        Matcher bfchar = Pattern.compile(
                "beginbfchar(.*?)endbfchar", Pattern.DOTALL).matcher(cmap);
        while (bfchar.find()) {
            Matcher pairs = Pattern.compile("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(bfchar.group(1));
            while (pairs.find())
                map.put(Integer.parseInt(pairs.group(1), 16),
                        hexToUtf16(pairs.group(2)));
        }
        Matcher bfrange = Pattern.compile(
                "beginbfrange(.*?)endbfrange", Pattern.DOTALL).matcher(cmap);
        while (bfrange.find()) {
            String body = bfrange.group(1);
            Matcher ranged = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
                    .matcher(body);
            while (ranged.find()) {
                int lo = Integer.parseInt(ranged.group(1), 16);
                int hi = Integer.parseInt(ranged.group(2), 16);
                String base = hexToUtf16(ranged.group(3));
                if (hi - lo > 4096 || base.isEmpty()) continue;
                int baseCp = base.codePointAt(0);
                for (int code = lo; code <= hi; code++)
                    map.put(code, new String(Character.toChars(baseCp + (code - lo))));
            }
            Matcher listed = Pattern.compile(
                    "<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]*)\\]")
                    .matcher(body);
            while (listed.find()) {
                int lo = Integer.parseInt(listed.group(1), 16);
                Matcher vals = Pattern.compile("<([0-9A-Fa-f]+)>")
                        .matcher(listed.group(3));
                int code = lo;
                while (vals.find()) map.put(code++, hexToUtf16(vals.group(1)));
            }
        }
        return map;
    }

    // ---------- content stream ----------

    private static void parseContent(byte[] stream,
                                     Map<String, Map<Integer, String>> fontCmaps,
                                     StringBuilder out, int[] bad, int[] total) {
        String s = new String(stream, StandardCharsets.ISO_8859_1);
        String font = null;
        List<Object> operands = new ArrayList<>(); // byte[] strings, Double, String names
        int i = 0, n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == '%') { while (i < n && s.charAt(i) != '\n') i++; continue; }
            if (c == '(') {
                StringBuilder lit = new StringBuilder();
                i = readLiteral(s, i, lit);
                operands.add(latinBytes(lit.toString()));
                continue;
            }
            if (c == '<' && i + 1 < n && s.charAt(i + 1) != '<') {
                int end = s.indexOf('>', i);
                if (end < 0) break;
                operands.add(hexBytes(s.substring(i + 1, end)));
                i = end + 1;
                continue;
            }
            if (c == '[') {
                List<Object> arr = new ArrayList<>();
                i++;
                while (i < n && s.charAt(i) != ']') {
                    char ac = s.charAt(i);
                    if (Character.isWhitespace(ac)) { i++; continue; }
                    if (ac == '(') {
                        StringBuilder lit = new StringBuilder();
                        i = readLiteral(s, i, lit);
                        arr.add(latinBytes(lit.toString()));
                    } else if (ac == '<' && i + 1 < n && s.charAt(i + 1) != '<') {
                        int end = s.indexOf('>', i);
                        if (end < 0) { i = n; break; }
                        arr.add(hexBytes(s.substring(i + 1, end)));
                        i = end + 1;
                    } else {
                        int j = i;
                        while (j < n && !Character.isWhitespace(s.charAt(j))
                                && s.charAt(j) != ']') j++;
                        try { arr.add(Double.parseDouble(s.substring(i, j))); }
                        catch (Exception ignored) {}
                        i = j;
                    }
                }
                i++; // skip ]
                operands.add(arr);
                continue;
            }
            if (c == '/') {
                int j = i + 1;
                while (j < n && !Character.isWhitespace(s.charAt(j))
                        && "()<>[]{}/%".indexOf(s.charAt(j)) < 0) j++;
                operands.add("/" + s.substring(i + 1, j));
                i = j;
                continue;
            }
            // number or operator word
            int j = i;
            while (j < n && !Character.isWhitespace(s.charAt(j))
                    && "()<>[]{}/%".indexOf(s.charAt(j)) < 0) j++;
            if (j == i) { i++; continue; }
            String word = s.substring(i, j);
            i = j;
            try {
                operands.add(Double.parseDouble(word));
                continue;
            } catch (Exception notNumber) {
                // operator: act, then clear operands
            }
            switch (word) {
                case "Tf":
                    for (Object o : operands)
                        if (o instanceof String) font = ((String) o).substring(1);
                    break;
                case "Tj":
                case "'":
                case "\"":
                    for (Object o : operands)
                        if (o instanceof byte[])
                            out.append(decode((byte[]) o, fontCmaps.get(font), bad, total));
                    if (!word.equals("Tj")) newline(out);
                    break;
                case "TJ":
                    for (Object o : operands) {
                        if (o instanceof List) {
                            for (Object item : (List<?>) o) {
                                if (item instanceof byte[])
                                    out.append(decode((byte[]) item,
                                            fontCmaps.get(font), bad, total));
                                else if (item instanceof Double
                                        && (Double) item < -180) out.append(' ');
                            }
                        }
                    }
                    break;
                case "Td":
                case "TD": {
                    double ty = 0;
                    List<Double> nums = new ArrayList<>();
                    for (Object o : operands) if (o instanceof Double) nums.add((Double) o);
                    if (nums.size() >= 2) ty = nums.get(nums.size() - 1);
                    if (ty != 0) newline(out);
                    break;
                }
                case "T*":
                case "ET":
                    newline(out);
                    break;
                default:
                    break;
            }
            operands.clear();
        }
    }

    private static void newline(StringBuilder out) {
        if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append('\n');
    }

    private static int readLiteral(String s, int i, StringBuilder lit) {
        int depth = 1;
        i++; // skip (
        while (i < s.length() && depth > 0) {
            char c = s.charAt(i++);
            if (c == '\\' && i < s.length()) {
                char e = s.charAt(i++);
                switch (e) {
                    case 'n': lit.append('\n'); break;
                    case 'r': lit.append('\r'); break;
                    case 't': lit.append('\t'); break;
                    case '(': lit.append('('); break;
                    case ')': lit.append(')'); break;
                    case '\\': lit.append('\\'); break;
                    case '\n': break;
                    case '\r': if (i < s.length() && s.charAt(i) == '\n') i++; break;
                    default:
                        if (e >= '0' && e <= '7') {
                            int val = e - '0';
                            for (int k = 0; k < 2 && i < s.length(); k++) {
                                char d = s.charAt(i);
                                if (d < '0' || d > '7') break;
                                val = val * 8 + (d - '0');
                                i++;
                            }
                            lit.append((char) val);
                        } else lit.append(e);
                        break;
                }
            } else if (c == '(') {
                depth++;
                lit.append(c);
            } else if (c == ')') {
                depth--;
                if (depth > 0) lit.append(c);
            } else {
                lit.append(c);
            }
        }
        return i;
    }

    private static byte[] latinBytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] hexBytes(String hex) {
        hex = hex.replaceAll("\\s", "");
        if (hex.length() % 2 == 1) hex += "0";
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++) {
            try {
                b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            } catch (Exception e) {
                b[i] = 0;
            }
        }
        return b;
    }

    private static String decode(byte[] bytes, Map<Integer, String> cmap,
                                 int[] bad, int[] total) {
        if (bytes.length == 0) return "";
        if (cmap != null && !cmap.isEmpty()) {
            // Code length unknown (Bengali subset codes can be < 256 yet
            // stored as 2 bytes): pick the reading that maps better.
            boolean twoByte = false;
            for (int k : cmap.keySet()) if (k > 0xFF) { twoByte = true; break; }
            if (!twoByte && bytes.length >= 2 && bytes.length % 2 == 0) {
                int pairHit = 0, singleHit = 0;
                for (int i = 0; i < bytes.length; i += 2) {
                    int code = ((bytes[i] & 0xFF) << 8) | (bytes[i + 1] & 0xFF);
                    if (cmap.containsKey(code)) pairHit++;
                }
                for (byte b : bytes) if (cmap.containsKey(b & 0xFF)) singleHit++;
                twoByte = pairHit * 2 >= singleHit && pairHit > 0;
            }
            StringBuilder sb = new StringBuilder();
            if (twoByte && bytes.length % 2 == 0) {
                for (int i = 0; i < bytes.length; i += 2) {
                    int code = ((bytes[i] & 0xFF) << 8) | (bytes[i + 1] & 0xFF);
                    total[0]++;
                    String mapped = cmap.get(code);
                    if (mapped == null) { bad[0]++; }
                    else sb.append(mapped);
                }
            } else {
                for (byte b : bytes) {
                    total[0]++;
                    String mapped = cmap.get(b & 0xFF);
                    if (mapped == null) { bad[0]++; sb.append((char) (b & 0xFF)); }
                    else sb.append(mapped);
                }
            }
            return sb.toString();
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF)
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        // Heuristic UTF-16BE without BOM: high bytes mostly zero.
        if (bytes.length >= 4 && bytes.length % 2 == 0) {
            int zeros = 0;
            for (int i = 0; i < bytes.length; i += 2) if (bytes[i] == 0) zeros++;
            if (zeros >= bytes.length / 4)
                return new String(bytes, StandardCharsets.UTF_16BE);
        }
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private static String clean(String text) {
        String[] lines = text.split("\n");
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            String t = line.replaceAll("[ \\t]+", " ").trim();
            if (!t.isEmpty()) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(t);
            }
        }
        return sb.toString();
    }

    private static boolean usable(String text, int bad, int total) {
        if (text.length() < 8) return false;
        if (total > 0 && bad > total * 0.3) return false;
        int good = 0, garbled = 0, counted = 0;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) continue;
            counted++;
            if (cp == 0xFFFD || (cp >= 0xE000 && cp <= 0xF8FF)
                    || (cp < 0x20)) garbled++;
            else if (Character.isLetter(cp) || (cp >= 0x0980 && cp <= 0x09FF)
                    || Character.isDigit(cp)) good++;
        }
        if (counted == 0) return false;
        if (garbled > counted * 0.15) return false;
        return good >= counted * 0.5;
    }
}
