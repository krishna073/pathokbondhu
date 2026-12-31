package com.krishna.pathokbondhu;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v1.6 popular shelf for the Online tab.
 *
 * Bangla shelf: curated Wikisource books. Every ref below was live-verified
 * on 31 Dec 2026: the page exists on bn.wikisource.org AND ws-export
 * produced a full EPUB for it (chapter text checked, not just HTTP 200 —
 * bare titles like দেবদাস/গোরা are disambiguation stubs whose export is
 * near-empty, so the edition page is used as ref). Books that are not on
 * Bangla Wikisource at all (চোখের বালি, পথের পাঁচালী root, নজরুলের বই,
 * আরণ্যক, অপরাজিত…) are deliberately absent — no dead cards.
 *
 * Gutenberg shelf is fetched live (Gutendex popular) and cached as JSON
 * so it still shows offline.
 */
public final class Shelf {
    private Shelf() {}

    private static Online.Item bn(String title, String author, String ref) {
        Online.Item it = new Online.Item();
        it.title = title;
        it.author = author;
        it.ref = ref;
        it.source = "wikisource";
        it.fromShelf = true;
        return it;
    }

    private static Online.Item bnCover(String title, String author, String ref,
                                       String coverUrl) {
        Online.Item it = bn(title, author, ref);
        it.coverUrl = coverUrl;
        return it;
    }

    /** Curated popular Bengali books (33, all live-verified 31 Dec 2026). */
    public static List<Online.Item> curatedBangla() {
        List<Online.Item> out = new ArrayList<>();
        String rabi = "রবীন্দ্রনাথ ঠাকুর";
        String sarat = "শরৎচন্দ্র চট্টোপাধ্যায়";
        String bankim = "বঙ্কিমচন্দ্র চট্টোপাধ্যায়";
        String bibhuti = "বিভূতিভূষণ বন্দ্যোপাধ্যায়";
        String aban = "অবনীন্দ্রনাথ ঠাকুর";
        out.add(bn("গল্পগুচ্ছ (প্রথম খণ্ড)", rabi, "গল্পগুচ্ছ (প্রথম খণ্ড)"));
        out.add(bn("দেবদাস", sarat, "দেবদাস (শরৎচন্দ্র চট্টোপাধ্যায়)"));
        out.add(bn("শ্রীকান্ত (প্রথম পর্ব)", sarat, "শ্রীকান্ত (প্রথম পর্ব)"));
        out.add(bn("গোরা", rabi, "গোরা (রবীন্দ্রনাথ ঠাকুর)"));
        out.add(bn("শেষের কবিতা", rabi, "শেষের কবিতা (রবীন্দ্রনাথ ঠাকুর, ১৯২৯)"));
        out.add(bn("চাঁদের পাহাড়", bibhuti, "চাঁদের পাহাড়"));
        out.add(bn("আবোল তাবোল", "সুকুমার রায়",
                "সুকুমার সমগ্র রচনাবলী (প্রথম খণ্ড)/আবোল তাবোল"));
        out.add(bn("পথের দাবী", sarat, "পথের দাবী (শরৎচন্দ্র চট্টোপাধ্যায়, ১৯৫৮)"));
        out.add(bn("কপালকুণ্ডলা", bankim, "কপালকুণ্ডলা (বঙ্কিমচন্দ্র চট্টোপাধ্যায়, ১৮৭০)"));
        out.add(bn("গীতাঞ্জলি", rabi, "গীতাঞ্জলি (১৯১৩)"));
        out.add(bn("তিতাস একটি নদীর নাম", "অদ্বৈত মল্লবর্মণ", "তিতাস একটি নদীর নাম"));
        out.add(bnCover("টুনটুনির বই", "উপেন্দ্রকিশোর রায়চৌধুরী", "টুনটুনির বই",
                "https://thumb.wikimedia.org/wikisource/bn/thumb/e/ed/"
                + "%E0%A6%9F%E0%A7%81%E0%A6%A8%E0%A6%9F%E0%A7%81%E0%A6%A8%E0%A6%BF"
                + "%E0%A6%B0_%E0%A6%AC%E0%A6%87_%28page_1_crop%29.jpg"
                + "/400px-%E0%A6%9F%E0%A7%81%E0%A6%A8%E0%A6%9F%E0%A7%81%E0%A6%A8%E0%A6%BF"
                + "%E0%A6%B0_%E0%A6%AC%E0%A6%87_%28page_1_crop%29.jpg"));
        out.add(bn("পল্লী-সমাজ", sarat, "পল্লী-সমাজ (শরৎচন্দ্র চট্টোপাধ্যায়, ১৯১৯)"));
        out.add(bn("যোগাযোগ", rabi, "যোগাযোগ (রবীন্দ্রনাথ ঠাকুর)"));
        out.add(bn("আনন্দমঠ", bankim, "আনন্দমঠ (১৮৮৩)"));
        out.add(bn("ইছামতী", bibhuti, "ইছামতী"));
        out.add(bnCover("গুপি গাইন ও বাঘা বাইন", "উপেন্দ্রকিশোর রায়চৌধুরী",
                "গুপি গাইন ও বাঘা বাইন (উপেন্দ্রকিশোর রায়চৌধুরী)",
                "https://upload.wikimedia.org/wikisource/bn/a/ab/"
                + "%E0%A6%97%E0%A7%81%E0%A6%AA%E0%A6%BF_%E0%A6%97%E0%A6%BE%E0%A6%87%E0%A6%A8"
                + "_%E0%A6%93_%E0%A6%AC%E0%A6%BE%E0%A6%98%E0%A6%BE_%E0%A6%AC%E0%A6%BE%E0%A6%87%E0%A6%A8"
                + "_-_%E0%A6%89%E0%A6%AA%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%A6%E0%A7%8D%E0%A6%B0"
                + "%E0%A6%95%E0%A6%BF%E0%A6%B6%E0%A7%8B%E0%A6%B0_%E0%A6%B0%E0%A6%BE%E0%A6%AF%E0%A6%BC"
                + "%E0%A6%9A%E0%A7%8C%E0%A6%A7%E0%A7%81%E0%A6%B0%E0%A7%80_%28%E0%A7%A7%E0%A7%AF%E0%A7%AC%E0%A7%A9%29"
                + "_%28page_4_crop%29.jpg"));
        out.add(bn("পরিণীতা", sarat, "শরৎ-সাহিত্য-সংগ্রহ (পঞ্চম সম্ভার)/পরিণীতা"));
        out.add(bn("রাজর্ষি", rabi, "রাজর্ষি (১৯৬১)"));
        out.add(bn("দেবী চৌধুরাণী", bankim, "দেবী চৌধুরাণী (বঙ্কিমচন্দ্র চট্টোপাধ্যায়, ১৯৩৯)"));
        out.add(bn("ছাড়পত্র", "সুকান্ত ভট্টাচার্য", "ছাড়পত্র (সুকান্ত ভট্টাচার্য)"));
        out.add(bn("বড়দিদি", sarat, "বড়দিদি (শরৎচন্দ্র চট্টোপাধ্যায়)"));
        out.add(bn("সোনার তরী", rabi, "সোনার তরী (১৮৯৩)"));
        out.add(bn("মৃণালিনী", bankim, "মৃণালিনী (১৮৭৪)"));
        out.add(bn("ক্ষীরের পুতুল", aban, "অবনীন্দ্র রচনাবলী (দ্বিতীয় খণ্ড)/ক্ষীরের পুতুল"));
        out.add(bn("আলালের ঘরের দুলাল", "প্যারীচাঁদ মিত্র", "আলালের ঘরের দুলাল (১৮৭০)"));
        out.add(bn("মেঘনাদবধ কাব্য", "মাইকেল মধুসূদন দত্ত", "সটীক মেঘনাদবধ কাব্য"));
        out.add(bn("বুড়ো আংলা", aban, "বুড়ো আংলা"));
        out.add(bn("চিত্রা", rabi, "চিত্রা (১৮৯৫)"));
        out.add(bn("সীতার বনবাস", "ঈশ্বরচন্দ্র বিদ্যাসাগর",
                "সীতার বনবাস (ঈশ্বরচন্দ্র বিদ্যাসাগর, ১৮৯৭)"));
        out.add(bn("বেতালপঞ্চবিংশতি", "ঈশ্বরচন্দ্র বিদ্যাসাগর", "বেতালপঞ্চবিংশতি"));
        out.add(bn("রাজকাহিনী", aban, "রাজকাহিনী"));
        out.add(bn("ছিন্নপত্র", rabi, "ছিন্নপত্র (১৯১২)"));
        return out;
    }

    // ---------- cache (Gutenberg shelf, shown offline) ----------
    public static String serialize(List<Online.Item> items) {
        try {
            JSONArray arr = new JSONArray();
            for (Online.Item it : items) {
                JSONObject o = new JSONObject();
                o.put("title", it.title);
                o.put("author", it.author);
                o.put("ref", it.ref);
                o.put("source", it.source);
                o.put("cover", it.coverUrl);
                arr.put(o);
            }
            return arr.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    public static List<Online.Item> deserialize(String json) {
        List<Online.Item> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Online.Item it = new Online.Item();
                it.title = o.optString("title");
                it.author = o.optString("author");
                it.ref = o.optString("ref");
                it.source = o.optString("source");
                it.coverUrl = o.optString("cover");
                it.fromShelf = true; // only shelf items are cached
                if (!it.title.isEmpty() && !it.ref.isEmpty()) out.add(it);
            }
        } catch (Exception ignored) {}
        return out;
    }

    // ---------- already in library? ----------
    /**
     * Normalise a title/author for matching: lower-case, drop a trailing
     * parenthetical (edition/volume), strip punctuation and spaces.
     * "গল্পগুচ্ছ (প্রথম খণ্ড)" and the EPUB's own "গল্পগুচ্ছ" match;
     * "Pride and Prejudice" matches itself.
     */
    public static String norm(String s) {
        if (s == null) return "";
        String t = s.trim().toLowerCase(Locale.ROOT);
        int paren = t.indexOf('(');
        if (paren > 0) t = t.substring(0, paren);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isLetterOrDigit(c)) sb.append(c);
        }
        return sb.toString();
    }

    /** The library copy of this online book, or null. Title must match;
     *  author must match too when both sides name one. */
    public static Books.Book findInLibrary(List<Books.Book> books, Online.Item item) {
        String wantTitle = norm(item.title);
        if (wantTitle.isEmpty()) return null;
        String wantAuthor = norm(item.author);
        for (Books.Book b : books) {
            if (!norm(b.title).equals(wantTitle)) continue;
            String haveAuthor = norm(b.author);
            if (wantAuthor.isEmpty() || haveAuthor.isEmpty()
                    || haveAuthor.equals(wantAuthor)
                    || haveAuthor.contains(wantAuthor)
                    || wantAuthor.contains(haveAuthor)) {
                return b;
            }
        }
        return null;
    }
}
