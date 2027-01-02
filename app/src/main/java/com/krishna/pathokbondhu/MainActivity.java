package com.krishna.pathokbondhu;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.graphics.pdf.PdfRenderer;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * পাঠকবন্ধু / PathokBondhu v1.15 — হার্ট বাটন / heart button (one per
 * phone, shared online count, settings card + once-per-update popup),
 * PDF/CBZ স্ক্রল মোড / scroll mode
 * (pages stacked, scroll up to read, auto-scroll, only nearby
 * pages rendered) beside পাতা মোড / page mode with অটো পাতা বদল /
 * auto page-turn (timed, touch stops, small countdown number
 * top-right, no background), নাইট মোড / Night Mode (light warm
 * cream page, dark text, moon button + warmth slider), greeting says the
 * reader's own name (asked once on fresh install, never on upgrade),
 * popular online shelf, real covers, black-gold logo, auto-scan,
 * swipe page-turn, brightness, auto-scroll, stats, no-copy books.
 * Own PDF/EPUB/TXT + free online books (Bangla Wikisource, Gutenberg).
 * Plain Android views, no dependencies. Three themes, বাংলা | EN.
 */
public class MainActivity extends Activity {
    static final int SCREEN_HOME = 0, SCREEN_LIBRARY = 1, SCREEN_ONLINE = 2,
            SCREEN_SETTINGS = 3, SCREEN_READER = 4;
    private static final int REQ_PICK = 41;

    // palette
    static final class Pal {
        int bg, card, ink, mut, acc, accInk, line, chip;
        Pal(int bg, int card, int ink, int mut, int acc, int accInk, int line, int chip) {
            this.bg = bg; this.card = card; this.ink = ink; this.mut = mut;
            this.acc = acc; this.accInk = accInk; this.line = line; this.chip = chip;
        }
    }
    static final Pal[] THEMES = {
        // A কালো প্রিমিয়াম (default, approved home look)
        new Pal(0xFF0A0F16, 0xFF151D27, 0xFFF5F8FC, 0xFF9AA7B4, 0xFF38BDF8, 0xFF061826, 0xFF263242, 0xFF102A3D),
        // B সাদা-কালো মিনিমাল
        new Pal(0xFFFFFFFF, 0xFFF5F5F4, 0xFF111111, 0xFF737373, 0xFF111111, 0xFFFFFFFF, 0xFFE4E4E4, 0xFFF0F0F0),
        // C কাগজের উষ্ণ
        new Pal(0xFFFFF7E8, 0xFFFFFEF9, 0xFF3B2A1A, 0xFF92785C, 0xFF9A3412, 0xFFFFFFFF, 0xFFEEE0C4, 0xFFF3E5CC),
    };

    private SharedPreferences prefs;
    // v1.15 heart: network seam (tests swap in a fake), in-flight guard
    // so a double-tap can never double-count, settings card views.
    static Heart.Api heartApi = Heart.REAL;
    boolean heartBusy = false;
    TextView heartCountView;
    TextView heartButtonView;
    private List<Books.Book> books = new ArrayList<>();
    private int screen = SCREEN_HOME;
    private int prevScreen = SCREEN_HOME;
    private final Handler ui = new Handler(Looper.getMainLooper());

    // online state
    private String onlineSource = "wikisource";
    private List<Online.Item> onlineResults = new ArrayList<>();
    private boolean onlineSearching = false; // false = popular shelf (v1.6)
    private String onlineQuery = "";
    private Online.Call onlineCall;
    // v1.6 popular shelf state
    private List<Online.Item> shelfGutenberg = new ArrayList<>();
    private String shelfNext = "";
    private boolean shelfLoading = false;
    private boolean shelfTried = false;
    private String shelfError = "";

    // reader state
    private String homeQuery = "";
    private String libQuery = "";
    private Books.Book readerBook;
    private ScrollView readerScroll;
    private View readerContent;
    private TextView readerTextView;
    private final List<TextView> readerTextViews = new ArrayList<>();
    private TextView readerProgressView;
    private PdfRenderer pdfRenderer;
    private ParcelFileDescriptor pdfFd;
    private ImageView pdfImage;
    private SwipeFrameLayout readerFrame;
    private final List<ImageView> readerImageViews = new ArrayList<>();
    private TextView nightWarmthLabel;
    private TextView pdfPageLabel;
    private int pendingPageAnimDir = 0; // swipe direction awaiting new page bitmap

    // v1.4 reader tools + stats state
    private boolean readerToolsOpen = false;
    private View readerToolsPanel;
    private TextView brightnessLabel;
    private TextView autoScrollBtn;
    private TextView autoSpeedLabel;
    boolean autoScrolling = false;
    private double autoRemainder = 0;
    private long autoLastTickMs = 0;
    // v1.12 PDF/CBZ auto page-turn state
    TextView autoPageBtn;
    TextView autoPageIntervalLabel;
    boolean autoPageTurning = false;
    // v1.13 countdown: plain number top-right of the page, no background
    TextView autoPageCountdown;
    private long autoPageDeadlineMs = 0;
    // v1.14 scroll mode (PDF/CBZ): stacked pages, nearby-only renders
    TextView readerModePageBtn;
    TextView readerModeScrollBtn;
    PageScrollView pageScroll;
    LinearLayout pageStack;
    final List<ImageView> pageViews = new ArrayList<>();
    Bitmap[] pageBitmaps;
    int[] pageTops;
    int[] pageHeights;
    private int pageViewWidth = 0;
    private int pageGapPx = 0;
    private int pendingScrollY = -1;
    private int lastStatsPage = 0;
    private int readerLoadGen = 0;
    private final java.util.Set<Integer> renderingPages =
            new java.util.HashSet<>();
    private final Runnable saveProgressDebounced = this::saveReaderProgress;
    private boolean foreground = false;
    private long lastActivityMs = 0;
    private int statsMaxCountedY = 0;
    private boolean statsBaselinePending = false;

    // auto-scan state (package-private for render tests)
    boolean scanning = false;
    volatile boolean scanCancel = false;
    int scanFound = 0, scanAdded = 0, scanRelinked = 0;
    String scanDoneMsg = "";
    final List<String[]> scanFoundList = new ArrayList<>(); // title,type,added|exists
    private boolean awaitingScanPerm = false;
    private TextView scanStatusView;
    private View scanBarFill;

    private Pal pal() { return THEMES[theme()]; }
    private int theme() {
        int t = prefs.getInt("theme", 0);
        return (t < 0 || t > 2) ? 0 : t;
    }
    private boolean en() { return prefs.getBoolean("lang_en", false); }
    private String t(String bn, String en) { return en() ? en : bn; }
    private float fontSp() { return prefs.getFloat("font_sp", 19f); }

    /** Did this phone already have the app before v1.7? Checked before any
     *  pref/file writes in onCreate, so a fresh install is not mistaken
     *  for an upgrade by the migration flags written below. */
    private boolean existingInstall() {
        if (!prefs.getAll().isEmpty()) return true;
        if (new File(getFilesDir(), "library.json").exists()) return true;
        for (String dir : new String[]{"books", "covers"}) {
            File[] kids = new File(getFilesDir(), dir).listFiles();
            if (kids != null && kids.length > 0) return true;
        }
        return false;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("pathokbondhu", MODE_PRIVATE);
        boolean existing = existingInstall();
        // v1.15 heart popup: once on the first home open of a new
        // version (never on fresh install, never after hearting).
        boolean heartPopup = Heart.shouldPopup(
                prefs.getInt("heart_last_seen_version", 0), Version.CODE,
                existing, prefs.getBoolean("heart_given", false),
                prefs.getInt("heart_popup_shown_version", 0));
        // v1.7 greeting name: fresh install asks once, upgrade never asks
        // and keeps Krishna / কৃষ্ণ (see GreetingName).
        GreetingName.Decision nameDecision = GreetingName.decide(
                prefs.getBoolean("name_asked", false),
                prefs.getBoolean("name_legacy", false),
                existing);
        if (!nameDecision.prompt
                && !prefs.getBoolean("name_asked", false)) {
            // upgrade seed: mark answered so the prompt can never appear
            prefs.edit().putBoolean("name_asked", true)
                    .putBoolean("name_legacy", nameDecision.legacy).apply();
        }
        books = Books.load(this);
        // v1.5: switch copy-books to reading the phone's original file and
        // delete the duplicate app copies (verified originals only).
        Books.Migration mig = Books.migrateToReference(
                Books.booksDir(this), books, () -> Books.save(this, books));
        boolean firstMig = !prefs.getBoolean("nocopy_migration_done", false);
        if (firstMig) prefs.edit().putBoolean("nocopy_migration_done", true).apply();
        // v1.1: covers for books added before this update, generated in background
        Covers.ensureAll(this, books, null);
        show(SCREEN_HOME);
        boolean otherDialog = nameDecision.prompt
                || (firstMig && (mig.switched > 0 || mig.kept > 0));
        if (nameDecision.prompt) {
            // শুধু প্রথমবার: answered once, never asked again
            ui.postDelayed(this::showNamePrompt, 500);
        } else if (firstMig && (mig.switched > 0 || mig.kept > 0)) {
            ui.postDelayed(() -> showMigrationDialog(mig), 600);
        } else if (!firstMig && mig.freedBytes > 0) {
            ui.postDelayed(() -> toast(t(
                    "আরো " + Books.fmtSize(mig.freedBytes, false) + " জায়গা ফেরত পেয়েছো।",
                    "Freed another " + Books.fmtSize(mig.freedBytes, true) + ".")), 600);
        }
        if (heartPopup && !otherDialog) {
            ui.postDelayed(this::showHeartPopup, 900);
        } else if (!heartPopup) {
            // fresh install / same version / already hearted: remember
            // this version so only a later update can ask again
            prefs.edit().putInt("heart_last_seen_version", Version.CODE)
                    .apply();
        }
        // else: another dialog owns this open; leave last-seen old so
        // the heart popup still gets its one chance next open.
        // Offline heart from before: keep trying until confirmed.
        if (prefs.getBoolean("heart_pending", false)) sendHeart();
        checkUpdate(false);
        // auto-scan on open (only if permission already granted; never nag)
        if (prefs.getBoolean("autoscan", true) && hasScanPerm()) {
            ui.postDelayed(() -> startScan(false), 800);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        foreground = true;
        lastActivityMs = System.currentTimeMillis();
        ui.removeCallbacks(statsTick);
        ui.postDelayed(statsTick, 5000);
        if (awaitingScanPerm) {
            awaitingScanPerm = false;
            if (hasScanPerm()) startScan(true);
            else if (screen == SCREEN_HOME || screen == SCREEN_LIBRARY
                    || screen == SCREEN_SETTINGS) show(screen);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        foreground = false;
        ui.removeCallbacks(statsTick);
        stopAutoScroll();
        stopAutoPageTurn();
        saveReaderProgress();
    }

    @Override protected void onDestroy() {
        stopAutoScroll();
        stopAutoPageTurn();
        closePdf();
        if (onlineCall != null) onlineCall.cancel();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (screen == SCREEN_READER) { saveReaderProgress(); closePdf(); show(prevScreen); }
        else if (screen != SCREEN_HOME) show(SCREEN_HOME);
        else super.onBackPressed();
    }

    // ---------- small view helpers ----------
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private GradientDrawable rounded(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    private View spacer(int hDp) {
        View v = new View(this);
        v.setLayoutParams(lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(hDp)));
        return v;
    }

    private TextView pillButton(String s, boolean primary, View.OnClickListener click) {
        Pal p = screen == SCREEN_READER ? readerPal() : pal();
        TextView b = tv(s, 15, primary ? p.accInk : p.ink, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(11), dp(16), dp(11));
        b.setBackground(rounded(primary ? p.acc : p.chip, primary ? 0 : p.line, 14));
        b.setOnClickListener(click);
        return b;
    }

    private LinearLayout card() {
        Pal p = pal();
        LinearLayout c = column();
        c.setBackground(rounded(p.card, p.line, 20));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams params = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(14);
        c.setLayoutParams(params);
        return c;
    }

    private LinearLayout sectionHead(String title, View.OnClickListener more) {
        LinearLayout r = row();
        TextView titleView = tv(title, 19, pal().ink, true);
        r.addView(titleView, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) titleView.getLayoutParams()).weight = 1;
        if (more != null) {
            TextView arrow = tv("›", 24, pal().mut, false);
            arrow.setPadding(dp(12), 0, dp(2), 0);
            arrow.setOnClickListener(more);
            r.addView(arrow);
            r.setOnClickListener(more);
        }
        return r;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void errorDialog(String bn, String en) {
        new AlertDialog.Builder(this)
                .setTitle(t("দুঃখিত", "Sorry"))
                .setMessage(t(bn, en))
                .setPositiveButton(t("ঠিক আছে", "OK"), null)
                .show();
    }

    /** Reference book whose original file is gone/moved/unreadable. */
    private boolean missing(Books.Book b) {
        return Books.isMissing(Books.booksDir(this), b);
    }

    private String missingLabel() {
        return t("আসল ফাইল পাওয়া যাচ্ছে না", "Original file not found");
    }

    /** One-time plain report of the v1.5 no-copy migration. */
    private void showMigrationDialog(Books.Migration m) {
        StringBuilder msg = new StringBuilder();
        if (m.switched > 0) {
            msg.append(t(num(m.switched) + "টা বই এখন ফোনের আসল ফাইল থেকেই পড়া হবে, "
                            + "অ্যাপের ভেতরের কপি মুছে গেছে।\n",
                    m.switched + " books now read from the phone's original file; "
                            + "the copies inside the app are deleted.\n"));
            msg.append(t(Books.fmtSize(m.freedBytes, false) + " জায়গা ফেরত পেয়েছো।\n",
                    "You got " + Books.fmtSize(m.freedBytes, true) + " back.\n"));
        }
        if (m.kept > 0) {
            msg.append(t("\n" + num(m.kept) + "টা বইয়ের কপি অ্যাপেই রাখা হয়েছে, যাতে বই না হারায়:",
                    "\nCopies of " + m.kept + " books were kept inside the app so nothing is lost:"));
            if (m.keptOnline > 0) msg.append(t(
                    "\n• অনলাইন থেকে নামানো " + num(m.keptOnline) + "টা (ফোনে আসল ফাইল নেই)",
                    "\n• " + m.keptOnline + " downloaded online (no original on the phone)"));
            if (m.keptMissing > 0) msg.append(t(
                    "\n• আসল ফাইল খুঁজে পাওয়া যায়নি " + num(m.keptMissing) + "টা",
                    "\n• original file not found for " + m.keptMissing));
            if (m.keptMismatch > 0) msg.append(t(
                    "\n• আসল ফাইলের সাইজ মেলেনি " + num(m.keptMismatch) + "টা",
                    "\n• original file size did not match for " + m.keptMismatch));
            if (m.keptNoOrigin > 0) msg.append(t(
                    "\n• আসল ফাইল কোথায় জানা নেই " + num(m.keptNoOrigin) + "টা",
                    "\n• original location unknown for " + m.keptNoOrigin));
            msg.append("\n");
        }
        msg.append(t("\nমনে রেখো: এখন ফোন থেকে আসল ফাইলটা মুছে ফেললে সেই বই অ্যাপে খুলবে না।",
                "\nRemember: deleting a book's original file from the phone "
                        + "will now make that book unopenable in the app."));
        new AlertDialog.Builder(this)
                .setTitle(t("জায়গা ফেরত পেয়েছো", "Space freed"))
                .setMessage(msg.toString())
                .setPositiveButton(t("ঠিক আছে", "OK"), null)
                .show();
    }

    // ---------- chrome ----------
    void show(int which) {
        if (which != SCREEN_READER) { stopAutoScroll(); stopAutoPageTurn(); }
        screen = which;
        Pal p = which == SCREEN_READER ? readerPal() : pal();
        getWindow().setStatusBarColor(p.bg);
        getWindow().setNavigationBarColor(p.bg);
        applyBrightness(which == SCREEN_READER);
        LinearLayout root = column();
        root.setBackgroundColor(p.bg);
        if (which == SCREEN_READER) {
            root.addView(readerHeader());
            readerToolsPanel = readerToolsPanel();
            readerToolsPanel.setVisibility(readerToolsOpen ? View.VISIBLE : View.GONE);
            root.addView(readerToolsPanel);
            View body = readerBody();
            root.addView(body, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            ((LinearLayout.LayoutParams) body.getLayoutParams()).weight = 1;
            root.addView(readerFooter());
        } else {
            root.addView(header());
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            LinearLayout content = column();
            content.setPadding(dp(16), dp(6), dp(16), dp(20));
            if (which == SCREEN_HOME) buildHome(content);
            else if (which == SCREEN_LIBRARY) buildLibrary(content);
            else if (which == SCREEN_ONLINE) buildOnline(content);
            else buildSettings(content);
            scroll.addView(content);
            if (which == SCREEN_ONLINE) {
                // v1.6: near the bottom of the Gutenberg shelf, load more
                scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
                    View child = scroll.getChildAt(0);
                    if (child != null && !onlineSearching
                            && onlineSource.equals("gutenberg")
                            && y + scroll.getHeight() >= child.getHeight() - dp(600)) {
                        loadMoreShelf();
                    }
                });
            }
            root.addView(scroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            ((LinearLayout.LayoutParams) scroll.getLayoutParams()).weight = 1;
            root.addView(bottomNav());
        }
        setContentView(root);
    }

    private String greeting() {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return GreetingName.greeting(hour, en(),
                prefs.getBoolean("name_legacy", false),
                prefs.getString("user_name", ""));
    }

    /** Save the greeting name answer. Asked is set either way (typed or
     *  skipped), so the prompt never comes back. Local only. */
    private void saveName(String raw, boolean legacy) {
        prefs.edit().putBoolean("name_asked", true)
                .putBoolean("name_legacy", legacy)
                .putString("user_name", GreetingName.clean(raw))
                .apply();
    }

    /** One-time first-open prompt (fresh install only). */
    private void showNamePrompt() {
        if (isFinishing()) return;
        Pal p = pal();
        LinearLayout box = column();
        box.setBackground(rounded(p.card, p.line, 20));
        box.setPadding(dp(22), dp(20), dp(22), dp(18));
        box.addView(tv(t("স্বাগতম!", "Welcome!"), 22, p.ink, true));
        box.addView(spacer(8));
        box.addView(tv(t("শুভেচ্ছায় তোমার নাম বলতে চাই। তোমার নাম কি?\n"
                        + "শুধু এই একবারই জিজ্ঞেস করবো।",
                "I'd like to greet you by name. What's your name?\n"
                        + "I'll only ask this once."), 15, p.mut, false));
        box.addView(spacer(16));
        EditText input = new EditText(this);
        input.setHint(t("তোমার নাম লেখো...", "Type your name..."));
        input.setSingleLine(true);
        input.setTextSize(17);
        input.setTextColor(p.ink);
        input.setHintTextColor(p.mut);
        input.setBackground(rounded(p.bg, p.line, 14));
        input.setPadding(dp(16), dp(13), dp(16), dp(13));
        box.addView(input, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(spacer(18));
        LinearLayout btns = row();
        AlertDialog[] holder = new AlertDialog[1];
        TextView skip = pillButton(t("বাদ দাও", "Skip"), false, v -> {
            saveName("", false);
            if (holder[0] != null) holder[0].dismiss();
            show(screen);
        });
        btns.addView(skip);
        View gap = new View(this);
        btns.addView(gap, lp(dp(12), 1));
        TextView ok = pillButton(t("ঠিক আছে", "OK"), true, v -> {
            saveName(input.getText().toString(), false);
            if (holder[0] != null) holder[0].dismiss();
            show(screen);
        });
        btns.addView(ok, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) ok.getLayoutParams()).weight = 1;
        box.addView(btns);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setCancelable(false)
                .create();
        holder[0] = dlg;
        dlg.show();
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(0));
    }

    private View header() {
        Pal p = pal();
        LinearLayout wrap = column();
        LinearLayout r = row();
        r.setPadding(dp(18), dp(14), dp(16), dp(2));
        TextView title = tv(t("পাঠকবন্ধু", "PathokBondhu"), 27, p.ink, true);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        r.addView(title, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) title.getLayoutParams()).weight = 1;
        // বাংলা | EN pill
        LinearLayout pill = row();
        pill.setBackground(rounded(p.card, p.line, 999));
        pill.setPadding(dp(3), dp(3), dp(3), dp(3));
        TextView bn = tv("বাংলা", 14, en() ? p.mut : p.accInk, true);
        bn.setGravity(Gravity.CENTER);
        bn.setPadding(dp(14), dp(6), dp(14), dp(6));
        if (!en()) bn.setBackground(rounded(p.acc, 0, 999));
        bn.setOnClickListener(v -> setLang(false));
        TextView enV = tv("EN", 14, en() ? p.accInk : p.mut, true);
        enV.setGravity(Gravity.CENTER);
        enV.setPadding(dp(14), dp(6), dp(14), dp(6));
        if (en()) enV.setBackground(rounded(p.acc, 0, 999));
        enV.setOnClickListener(v -> setLang(true));
        pill.addView(bn);
        pill.addView(enV);
        r.addView(pill);
        wrap.addView(r);
        TextView greet = tv(greeting(), 14, p.mut, false);
        greet.setPadding(dp(18), 0, dp(16), dp(8));
        wrap.addView(greet);
        return wrap;
    }

    private void setLang(boolean english) {
        if (en() == english) return;
        prefs.edit().putBoolean("lang_en", english).apply();
        show(screen);
    }

    private View bottomNav() {
        Pal p = pal();
        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(p.bg);
        outer.setPadding(dp(14), dp(4), dp(14), dp(12));
        LinearLayout nav = row();
        nav.setBackground(rounded(p.card, p.line, 999));
        nav.setPadding(dp(8), dp(6), dp(8), dp(6));
        String[] labels = {t("হোম", "Home"), t("আমার বই", "My books"),
                t("অনলাইন", "Online"), t("সেটিংস", "Settings")};
        String[] icons = {"⌂", "▦", "◎", "⚙"};
        int[] targets = {SCREEN_HOME, SCREEN_LIBRARY, SCREEN_ONLINE, SCREEN_SETTINGS};
        for (int i = 0; i < 4; i++) {
            final int target = targets[i];
            LinearLayout item = column();
            item.setGravity(Gravity.CENTER);
            int col = screen == target ? p.acc : p.mut;
            TextView icon = tv(icons[i], 19, col, false);
            icon.setGravity(Gravity.CENTER);
            TextView label = tv(labels[i], 13, col, screen == target);
            label.setGravity(Gravity.CENTER);
            item.addView(icon);
            item.addView(label);
            item.setPadding(0, dp(5), 0, dp(5));
            if (screen == target) item.setBackground(rounded(p.chip, 0, 999));
            item.setOnClickListener(v -> show(target));
            nav.addView(item, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) item.getLayoutParams()).weight = 1;
        }
        outer.addView(nav, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    // ---------- home ----------
    /** Real book cover; gradient title cover as placeholder/fallback. */
    private View coverView(Books.Book b, int wDp, int hDp) {
        return coverView(b, null, wDp, hDp);
    }

    private View coverView(Books.Book b, Online.Item onlineItem, int wDp, int hDp) {
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(lp(dp(wDp), dp(hDp)));
        // placeholder: gradient + title + author (never a single letter)
        LinearLayout ph = column();
        ph.setGravity(Gravity.CENTER);
        int[] pair = Books.coverGradient(b.title);
        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, pair);
        grad.setCornerRadius(dp(10));
        ph.setBackground(grad);
        ph.setPadding(dp(8), dp(8), dp(8), dp(8));
        TextView name = tv(b.title, wDp >= 90 ? 16 : 12, 0xFFFFF8EB, true);
        name.setTypeface(Typeface.SERIF, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(4);
        name.setEllipsize(TextUtils.TruncateAt.END);
        ph.addView(name);
        if (!b.author.isEmpty() && wDp >= 70) {
            TextView au = tv(b.author, 11, 0xFFF5E9D5, false);
            au.setGravity(Gravity.CENTER);
            au.setMaxLines(2);
            au.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams ap = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            ap.topMargin = dp(6);
            ph.addView(au, ap);
        }
        f.addView(ph, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(img, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // rounded corners for the photo too
        f.setClipToOutline(true);
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        if (onlineItem != null) Covers.loadOnlineCover(this, onlineItem, img, ph);
        else Covers.loadInto(this, b, img, ph);
        return f;
    }

    private EditText searchBox(String hint, String initial,
                               final java.util.function.Consumer<String> onChange) {
        Pal p = pal();
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setText(initial);
        if (initial != null && !initial.isEmpty())
            input.setSelection(initial.length());
        input.setTextColor(p.ink);
        input.setHintTextColor(p.mut);
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setBackground(rounded(p.card, p.line, 999));
        input.setPadding(dp(20), dp(13), dp(20), dp(13));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int n) {}
            public void onTextChanged(CharSequence c, int a, int b, int n) {}
            public void afterTextChanged(Editable e) { onChange.accept(e.toString()); }
        });
        return input;
    }

    private View progressBar(Books.Book b) {
        Pal p = pal();
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(rounded(p.line, 0, 999));
        View fill = new View(this);
        fill.setBackground(rounded(p.acc, 0, 999));
        bar.addView(fill, new FrameLayout.LayoutParams(0, dp(6)));
        final double prog = Math.max(0, Math.min(1, b.progress));
        bar.post(() -> fill.setLayoutParams(new FrameLayout.LayoutParams(
                Math.max(0, (int) (bar.getWidth() * prog)), dp(6))));
        return bar;
    }

    private View bookGridItem(Books.Book b, int coverWDp) {
        Pal p = pal();
        LinearLayout item = column();
        item.addView(coverView(b, coverWDp, (int) (coverWDp * 1.42f)));
        TextView name = tv(b.title, 15, p.ink, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams np = lp(dp(coverWDp), ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = dp(8);
        item.addView(name, np);
        String sub = missing(b) ? missingLabel()
                : (b.author.isEmpty() ? "" : b.author + " · ")
                + b.type.toUpperCase()
                + (b.progress > 0 ? " · " + Math.round(b.progress * 100) + "%" : "");
        TextView au = tv(sub, 12, missing(b) ? 0xFFDC2626 : p.mut, missing(b));
        au.setMaxLines(1);
        au.setEllipsize(TextUtils.TruncateAt.END);
        item.addView(au, lp(dp(coverWDp), ViewGroup.LayoutParams.WRAP_CONTENT));
        item.setOnClickListener(v -> openBook(b));
        return item;
    }

    /** 2-column cover grid into the given container. */
    private void fillGrid(LinearLayout container, List<Books.Book> list) {
        container.removeAllViews();
        if (list.isEmpty()) {
            container.addView(tv(t("কিছু পাওয়া যায়নি। অন্য নামে খুঁজো।",
                    "Nothing found. Try another name."), 15, pal().mut, false));
            return;
        }
        int screenDp = getResources().getDisplayMetrics().widthPixels
                / Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        int coverW = Math.max(120, (screenDp - 32 - 16) / 2);
        for (int i = 0; i < list.size(); i += 2) {
            LinearLayout rowView = row();
            rowView.setGravity(Gravity.TOP);
            rowView.addView(bookGridItem(list.get(i), coverW));
            View gap = new View(this);
            rowView.addView(gap, lp(dp(16), 1));
            if (i + 1 < list.size()) rowView.addView(bookGridItem(list.get(i + 1), coverW));
            LinearLayout.LayoutParams rp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = dp(18);
            container.addView(rowView, rp);
        }
    }

    private void buildHome(LinearLayout content) {
        Pal p = pal();
        // search
        final LinearLayout gridBox = column();
        content.addView(searchBox(t("বই খুঁজুন…", "Search books…"), homeQuery, q -> {
            homeQuery = q;
            fillGrid(gridBox, Books.filter(sortedBooks(), q));
        }));
        content.addView(spacer(16));
        content.addView(scanCard());
        content.addView(statsCard());

        List<Books.Book> recent = Books.recent(books, 10);
        // পড়া চালিয়ে যান (continue reading)
        if (!recent.isEmpty()) {
            Books.Book cur = recent.get(0);
            LinearLayout cont = card();
            cont.addView(sectionHead(t("পড়া চালিয়ে যান", "Continue reading"), null));
            cont.addView(spacer(12));
            LinearLayout r = row();
            r.setGravity(Gravity.TOP);
            r.addView(coverView(cur, 96, 136));
            LinearLayout mid = column();
            mid.setPadding(dp(16), dp(2), 0, 0);
            TextView title = tv(cur.title, 20, p.ink, true);
            title.setTypeface(Typeface.SERIF, Typeface.BOLD);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(title);
            String sub = (cur.author.isEmpty() ? "" : cur.author + " · ")
                    + cur.type.toUpperCase();
            TextView au = tv(sub, 13, p.mut, false);
            au.setMaxLines(1);
            au.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(au);
            mid.addView(spacer(14));
            mid.addView(progressBar(cur),
                    lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
            mid.addView(spacer(6));
            mid.addView(tv(Math.round(Math.max(0, Math.min(1, cur.progress)) * 100)
                    + t("% পড়া হয়েছে", "% read"), 13, p.mut, false));
            mid.addView(spacer(12));
            LinearLayout btnRow = row();
            btnRow.addView(pillButton(t("পড়ুন", "Read"), true, v -> openBook(cur)));
            mid.addView(btnRow);
            r.addView(mid, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) mid.getLayoutParams()).weight = 1;
            cont.addView(r);
            content.addView(cont);
        }

        // সম্প্রতি পড়া — horizontal real-cover row (Moon+ style)
        if (!recent.isEmpty()) {
            LinearLayout recentCard = card();
            recentCard.addView(sectionHead(t("সম্প্রতি পড়া", "Recent"),
                    v -> show(SCREEN_LIBRARY)));
            recentCard.addView(spacer(12));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout strip = row();
            strip.setGravity(Gravity.TOP);
            for (Books.Book b : recent) {
                LinearLayout item = column();
                item.setPadding(0, 0, dp(14), 0);
                item.addView(coverView(b, 104, 148));
                TextView name = tv(b.title, 14, p.ink, true);
                name.setMaxLines(2);
                name.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams np = lp(dp(104), ViewGroup.LayoutParams.WRAP_CONTENT);
                np.topMargin = dp(8);
                item.addView(name, np);
                if (!b.author.isEmpty()) {
                    TextView au = tv(b.author, 12, p.mut, false);
                    au.setMaxLines(1);
                    au.setEllipsize(TextUtils.TruncateAt.END);
                    item.addView(au, lp(dp(104), ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                final Books.Book book = b;
                item.setOnClickListener(v -> openBook(book));
                strip.addView(item);
            }
            hs.addView(strip);
            recentCard.addView(hs);
            content.addView(recentCard);
        }

        // আমার বই — cover grid
        LinearLayout gridHead = row();
        TextView gh = tv(t("আমার বই", "My books"), 19, p.ink, true);
        gridHead.addView(gh, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) gh.getLayoutParams()).weight = 1;
        TextView all = tv(t("সব দেখুন ›", "See all ›"), 14, p.acc, true);
        all.setOnClickListener(v -> show(SCREEN_LIBRARY));
        gridHead.addView(all);
        content.addView(gridHead);
        content.addView(spacer(12));
        if (books.isEmpty()) {
            content.addView(tv(t("এখনো কোনো বই নেই। নিচ থেকে বই যোগ করো।",
                    "No books yet. Add a book below."), 15, p.mut, false));
            content.addView(spacer(14));
        } else {
            fillGrid(gridBox, Books.filter(sortedBooks(), homeQuery));
            content.addView(gridBox);
        }

        // dashed add-book card
        TextView add = tv(t("+  নতুন বই যোগ করুন", "+  Add a new book"), 17, p.acc, true);
        add.setGravity(Gravity.CENTER);
        add.setPadding(dp(16), dp(20), dp(16), dp(20));
        GradientDrawable dash = new GradientDrawable();
        dash.setColor(p.card);
        dash.setCornerRadius(dp(20));
        dash.setStroke(Math.max(1, dp(2)), p.line, dp(8), dp(6));
        add.setBackground(dash);
        add.setOnClickListener(v -> pickBook());
        LinearLayout.LayoutParams addP = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        addP.bottomMargin = dp(14);
        content.addView(add, addP);

        // পছন্দের বই
        List<Books.Book> favs = Books.favorites(books);
        if (!favs.isEmpty()) {
            LinearLayout favCard = card();
            favCard.addView(sectionHead(t("পছন্দের বই", "Favorites"),
                    v -> show(SCREEN_LIBRARY)));
            favCard.addView(spacer(8));
            for (Books.Book b : favs) favCard.addView(bookRow(b, false));
            content.addView(favCard);
        }

        // আমার ফাইল
        LinearLayout filesCard = card();
        filesCard.addView(sectionHead(t("আমার ফাইল", "My files"),
                v -> show(SCREEN_LIBRARY)));
        filesCard.addView(spacer(14));
        LinearLayout circles = row();
        circles.addView(sourceCircle("ফ", t("ফোনের ফাইল", "Phone files"), t("সব ফরম্যাট", "All formats"),
                0xFF0284C7, true, v -> pickBook()));
        circles.addView(sourceCircle("G", "Google Drive", t("পরে আসবে", "Coming later"),
                0xFFD9A441, false, null));
        circles.addView(sourceCircle("D", "Dropbox", t("পরে আসবে", "Coming later"),
                0xFF2563EB, false, null));
        filesCard.addView(circles);
        content.addView(filesCard);

        // অনলাইন লাইব্রেরি
        LinearLayout netCard = card();
        netCard.addView(sectionHead(t("অনলাইন লাইব্রেরি", "Online library"),
                v -> show(SCREEN_ONLINE)));
        netCard.addView(spacer(14));
        LinearLayout netCircles = row();
        netCircles.addView(sourceCircle("ব", t("বাংলা উইকিসংকলন", "Bangla Wikisource"),
                t("ফ্রি বাংলা বই", "Free Bangla books"), 0xFF14653A, true,
                v -> { onlineSource = "wikisource"; onlineSearching = false; onlineQuery = ""; show(SCREEN_ONLINE); }));
        netCircles.addView(sourceCircle("G", "Project Gutenberg",
                t("ফ্রি ইংরেজি বই", "Free English books"), 0xFFBE3C3C, true,
                v -> { onlineSource = "gutenberg"; onlineSearching = false; onlineQuery = ""; show(SCREEN_ONLINE); }));
        netCard.addView(netCircles);
        content.addView(netCard);
    }

    private List<Books.Book> sortedBooks() {
        List<Books.Book> sorted = new ArrayList<>(books);
        java.util.Collections.sort(sorted, (a, b) ->
                Long.compare(Math.max(b.lastOpened, b.added), Math.max(a.lastOpened, a.added)));
        return sorted;
    }

    private View sourceCircle(String letter, String name, String sub, int color,
                              boolean enabled, View.OnClickListener click) {
        Pal p = pal();
        LinearLayout item = column();
        item.setGravity(Gravity.CENTER);
        TextView circle = tv(letter, 26, 0xFFFFFFFF, true);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(rounded(enabled ? color : 0xFF6B7280, 0, 999));
        item.addView(circle, lp(dp(64), dp(64)));
        TextView n = tv(name, 14, enabled ? p.ink : p.mut, true);
        n.setGravity(Gravity.CENTER);
        n.setMaxLines(2);
        LinearLayout.LayoutParams np = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = dp(8);
        item.addView(n, np);
        TextView s = tv(sub, 12, p.mut, false);
        s.setGravity(Gravity.CENTER);
        item.addView(s);
        if (enabled && click != null) item.setOnClickListener(click);
        else item.setAlpha(0.65f);
        LinearLayout.LayoutParams ip = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.weight = 1;
        item.setLayoutParams(ip);
        return item;
    }

    // ---------- auto scan ----------
    private TextView goldButton(String s, View.OnClickListener click) {
        TextView b = tv(s, 16, 0xFF201604, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(20), dp(13), dp(20), dp(13));
        b.setBackground(rounded(0xFFD4AF37, 0, 999));
        b.setOnClickListener(click);
        return b;
    }

    boolean hasScanPerm() {
        try {
            if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
            return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) { return false; }
    }

    private void requestScanPerm() {
        new AlertDialog.Builder(this)
                .setTitle(t("ফোনের বই খুঁজতে অনুমতি লাগবে", "Permission to find your books"))
                .setMessage(t("অ্যাপটা ফোনের Download, Documents আর Books ফোল্ডারে বইয়ের ফাইল খুঁজে লাইব্রেরিতে নিয়ে আসবে। "
                                + "এর জন্য পরের পাতায় \"সব ফাইলের অনুমতি\" চালু করে দাও। অনুমতি না দিলেও অ্যাপ আগের মতোই চলবে, "
                                + "শুধু নিজে বই যোগ করতে হবে।",
                        "The app will look for book files in your Download, Documents and Books folders "
                                + "and bring them into the library. On the next screen, turn on \"All files access\". "
                                + "Without it the app still works as before — you just add books yourself."))
                .setNegativeButton(t("পরে", "Later"), null)
                .setPositiveButton(t("অনুমতি দিন", "Allow"), (d, w) -> {
                    awaitingScanPerm = true;
                    try {
                        if (Build.VERSION.SDK_INT >= 30) {
                            Intent i = new Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:" + getPackageName()));
                            startActivity(i);
                        } else {
                            requestPermissions(new String[]{
                                    Manifest.permission.READ_EXTERNAL_STORAGE}, 42);
                        }
                    } catch (Exception e) {
                        try {
                            startActivity(new Intent(
                                    Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                        } catch (Exception e2) { awaitingScanPerm = false; }
                    }
                })
                .show();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == 42) {
            awaitingScanPerm = false;
            if (hasScanPerm()) startScan(true);
        }
    }

    private View scanCard() {
        Pal p = pal();
        LinearLayout c = card();
        c.setBackground(rounded(p.card, 0xFFD4AF37, 20));
        TextView title = tv(t("ফোনের সব বই নিজে খুঁজে আনবো",
                "Find all books on my phone"), 19, p.ink, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title);
        c.addView(spacer(6));
        TextView sub = tv(t("Download, Documents আর Books ফোল্ডারে\nPDF · EPUB · MOBI · FB2 · CBZ সহ সব বই",
                "In Download, Documents and Books folders\nPDF · EPUB · MOBI · FB2 · CBZ and more"),
                14, p.mut, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        c.addView(spacer(14));
        if (scanning) {
            TextView st = tv(scanStatusText(), 15, p.ink, true);
            st.setGravity(Gravity.CENTER);
            scanStatusView = st;
            c.addView(st);
            c.addView(spacer(10));
            FrameLayout bar = new FrameLayout(this);
            bar.setBackground(rounded(p.line, 0, 999));
            View fill = new View(this);
            fill.setBackground(rounded(0xFF38BDF8, 0, 999));
            scanBarFill = fill;
            bar.addView(fill, new FrameLayout.LayoutParams(dp(120), dp(8)));
            c.addView(bar, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
            c.addView(spacer(12));
            LinearLayout btnRow = row();
            btnRow.setGravity(Gravity.CENTER);
            btnRow.addView(pillButton(t("বাতিল", "Cancel"), false,
                    v -> { scanCancel = true; }));
            c.addView(btnRow);
        } else if (!hasScanPerm()) {
            LinearLayout btnRow = row();
            btnRow.setGravity(Gravity.CENTER);
            btnRow.addView(goldButton(t("অনুমতি দিন", "Allow"),
                    v -> requestScanPerm()));
            c.addView(btnRow);
        } else {
            LinearLayout btnRow = row();
            btnRow.setGravity(Gravity.CENTER);
            btnRow.addView(goldButton(t("এখনই স্ক্যান করুন", "Scan now"),
                    v -> startScan(true)));
            c.addView(btnRow);
            if (!scanDoneMsg.isEmpty()) {
                c.addView(spacer(10));
                TextView done = tv(scanDoneMsg, 14, p.mut, false);
                done.setGravity(Gravity.CENTER);
                c.addView(done);
            }
        }
        if (!scanFoundList.isEmpty()) {
            c.addView(spacer(14));
            c.addView(tv(t("পাওয়া বই", "Found books"), 16, p.ink, true));
            for (String[] rowData : scanFoundList) {
                LinearLayout r = row();
                r.setPadding(0, dp(7), 0, dp(7));
                TextView name = tv(rowData[0], 15, p.ink, true);
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                r.addView(name, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
                ((LinearLayout.LayoutParams) name.getLayoutParams()).weight = 1;
                boolean added = rowData[2].equals("added");
                r.addView(tv(rowData[1].toUpperCase() + " · "
                                + (added ? t("যোগ হয়েছে", "Added")
                                         : t("আগেই আছে", "Already here")),
                        13, added ? 0xFF22C55E : p.mut, false));
                c.addView(r);
            }
        }
        return c;
    }

    private String scanStatusText() {
        return t("স্ক্যান চলছে… " + scanFound + "টা বই পাওয়া গেছে · "
                        + scanAdded + "টা যোগ হয়েছে",
                "Scanning… " + scanFound + " books found · " + scanAdded + " added");
    }

    private void updateScanViews() {
        if (scanStatusView != null) scanStatusView.setText(scanStatusText());
        if (scanBarFill != null && scanBarFill.getParent() instanceof View) {
            View bar = (View) scanBarFill.getParent();
            int w = bar.getWidth();
            if (w > 0) {
                double frac = scanFound == 0 ? 0.08
                        : Math.min(0.95, 0.15 + scanFound * 0.02);
                scanBarFill.setLayoutParams(
                        new FrameLayout.LayoutParams((int) (w * frac), dp(8)));
            }
        }
    }

    void startScan(final boolean manual) {
        if (scanning) return;
        if (!hasScanPerm()) {
            if (manual) requestScanPerm();
            return;
        }
        scanning = true;
        scanCancel = false;
        scanFound = 0;
        scanAdded = 0;
        scanRelinked = 0;
        scanDoneMsg = "";
        scanFoundList.clear();
        if (manual && (screen == SCREEN_HOME || screen == SCREEN_LIBRARY)) show(screen);
        new Thread(() -> {
            try { runScan(); } catch (Exception ignored) {}
            scanning = false;
            // copies whose original the scan just located can now be freed
            Books.Migration mig = Books.migrateToReference(
                    Books.booksDir(this), books, () -> Books.save(this, books));
            ui.post(() -> {
                if (mig.freedBytes > 0) toast(t(
                        Books.fmtSize(mig.freedBytes, false) + " জায়গা ফেরত পেয়েছো।",
                        "Freed " + Books.fmtSize(mig.freedBytes, true) + "."));
                if (scanRelinked > 0) toast(t(
                        "হারানো " + num(scanRelinked) + "টা বই আবার পাওয়া গেছে।",
                        scanRelinked + " missing books found again."));
                if (scanAdded > 0) {
                    scanDoneMsg = t("নতুন " + scanAdded + "টা বই যোগ হয়েছে।",
                            scanAdded + " new books added.");
                    toast(scanDoneMsg);
                } else if (manual) {
                    scanDoneMsg = scanFound == 0
                            ? t("কোনো বই পাওয়া যায়নি।", "No books found.")
                            : t("সব বই আগেই লাইব্রেরিতে আছে।",
                                "All books are already in the library.");
                    toast(scanDoneMsg);
                }
                if (screen == SCREEN_HOME || screen == SCREEN_LIBRARY
                        || screen == SCREEN_SETTINGS) show(screen);
            });
        }).start();
    }

    private void runScan() {
        File root = Environment.getExternalStorageDirectory();
        List<File> roots = new ArrayList<>();
        for (String name : new String[]{"Download", "Downloads", "Documents",
                "Books", "eBooks", "Book", "EPUB", "MoonReader"}) {
            File d = new File(root, name);
            if (d.isDirectory()) roots.add(d);
        }
        roots.add(root); // broader scan; walker de-dupes paths
        java.util.Set<String> ignored = new java.util.HashSet<>(
                prefs.getStringSet("scan_ignored", new java.util.HashSet<>()));

        // dedupe maps from current library (incl. manually added books)
        final java.util.Map<String, Books.Book> byPath = new java.util.HashMap<>();
        final java.util.Map<String, Books.Book> byKey = new java.util.HashMap<>();
        synchronized (books) {
            for (Books.Book b : books) {
                if (!b.originPath.isEmpty()) byPath.put(b.originPath, b);
                long size = b.originSize > 0 ? b.originSize
                        : Books.bookFile(this, b).length();
                String nm = !b.originName.isEmpty() ? b.originName
                        : b.title + "." + b.type;
                if (size > 0) byKey.put(Scan.dedupeKey(nm, size), b);
            }
        }

        Scan.findBooks(roots, ignored, (file, foundSoFar) -> {
            if (scanCancel) return false;
            scanFound++;
            try {
                String path = file.getAbsolutePath();
                Books.Book dup = byPath.get(path);
                if (dup == null)
                    dup = byKey.get(Scan.dedupeKey(file.getName(), file.length()));
                if (dup != null) {
                    if (dup.originPath.isEmpty()) {
                        dup.originPath = path;
                        dup.originName = file.getName();
                        dup.originSize = file.length();
                        byPath.put(path, dup);
                        synchronized (books) { Books.save(this, books); }
                    } else if (dup.ref && !dup.originPath.equals(path)
                            && missing(dup)) {
                        // original moved: same name+size found elsewhere, relink
                        dup.originPath = path;
                        dup.originName = file.getName();
                        dup.originSize = file.length();
                        byPath.put(path, dup);
                        scanRelinked++;
                        synchronized (books) { Books.save(this, books); }
                    }
                    addFoundRow(dup.title, dup.type, "exists");
                } else {
                    Books.Book b = importScanned(file);
                    if (b != null) {
                        synchronized (books) {
                            books.add(0, b);
                            Books.save(this, books);
                        }
                        byPath.put(path, b);
                        byKey.put(Scan.dedupeKey(file.getName(), file.length()), b);
                        scanAdded++;
                        addFoundRow(b.title, b.type, "added");
                        Covers.ensureAll(this,
                                java.util.Collections.singletonList(b), null);
                    }
                }
            } catch (Exception ignored2) {}
            ui.post(this::updateScanViews);
            return !scanCancel;
        });
    }

    private void addFoundRow(String title, String type, String status) {
        synchronized (scanFoundList) {
            scanFoundList.add(0, new String[]{title, type, status});
            while (scanFoundList.size() > 6)
                scanFoundList.remove(scanFoundList.size() - 1);
        }
    }

    private Books.Book importScanned(File file) throws Exception {
        String ext = Scan.extOf(file.getName());
        Books.Book b = new Books.Book();
        b.id = Books.newId();
        b.type = ext;
        b.file = ""; // v1.5: reference the original, never copy it
        b.ref = true;
        b.added = System.currentTimeMillis();
        b.source = "scan";
        b.originPath = file.getAbsolutePath();
        b.originName = file.getName();
        b.originSize = file.length();
        b.title = file.getName().replaceAll("(?i)\\.[a-z0-9]+$", "");
        Extract.Meta meta = Extract.metaFor(file, ext);
        if (!meta.title.isEmpty()) b.title = meta.title;
        b.author = meta.author;
        return b;
    }

    // ---------- library ----------
    private View bookRow(Books.Book b, boolean withActions) {
        Pal p = pal();
        LinearLayout r = row();
        r.setPadding(0, dp(10), 0, dp(10));
        r.addView(coverView(b, 52, 74));
        LinearLayout mid = column();
        mid.setPadding(dp(14), 0, dp(8), 0);
        TextView title = tv(b.title, 17, p.ink, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(title);
        String sub = missing(b) ? missingLabel()
                : (b.author.isEmpty() ? "" : b.author + " · ") + b.type.toUpperCase();
        TextView au = tv(sub, 13, missing(b) ? 0xFFDC2626 : p.mut, missing(b));
        au.setMaxLines(1);
        au.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(au);
        // progress bar
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(rounded(p.line, 0, 999));
        View fill = new View(this);
        fill.setBackground(rounded(p.acc, 0, 999));
        bar.addView(fill, new FrameLayout.LayoutParams(0, dp(5)));
        LinearLayout.LayoutParams bp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(5));
        bp.topMargin = dp(8);
        mid.addView(bar, bp);
        final double prog = Math.max(0, Math.min(1, b.progress));
        bar.post(() -> {
            int w = bar.getWidth();
            fill.setLayoutParams(new FrameLayout.LayoutParams(
                    Math.max(0, (int) (w * prog)), dp(5)));
        });
        r.addView(mid, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) mid.getLayoutParams()).weight = 1;
        TextView pct = tv(Math.round(prog * 100) + "%", 13, p.mut, false);
        r.addView(pct);
        if (withActions) {
            TextView heart = tv(b.fav ? "♥" : "♡", 22, b.fav ? 0xFFE11D48 : p.mut, false);
            heart.setPadding(dp(12), dp(8), dp(4), dp(8));
            heart.setOnClickListener(v -> {
                b.fav = !b.fav;
                Books.save(this, books);
                show(screen);
            });
            r.addView(heart);
            TextView del = tv("✕", 19, p.mut, true);
            del.setPadding(dp(8), dp(8), dp(2), dp(8));
            del.setOnClickListener(v -> confirmDelete(b));
            r.addView(del);
        }
        r.setOnClickListener(v -> openBook(b));
        return r;
    }

    private void confirmDelete(Books.Book b) {
        new AlertDialog.Builder(this)
                .setTitle(t("বই মুছবে?", "Delete book?"))
                .setMessage(b.ref
                        ? t("“" + b.title + "” লাইব্রেরি থেকে মুছে যাবে। "
                                + "ফোনের আসল ফাইলটা থাকবে, মুছবে না।",
                            "“" + b.title + "” will be removed from the library. "
                                + "The original file on your phone stays.")
                        : t("“" + b.title + "” মুছে যাবে। আবার যোগ করা যাবে।",
                            "“" + b.title + "” will be deleted. You can add it again."))
                .setNegativeButton(t("না", "No"), null)
                .setPositiveButton(t("হ্যাঁ, মোছো", "Yes, delete"), (d, w) -> {
                    // only the app copy is ever deleted, never the original
                    if (!b.ref && b.file != null && !b.file.isEmpty())
                        new File(Books.booksDir(this), b.file).delete();
                    Covers.deleteCover(this, b);
                    if (!b.originPath.isEmpty()) {
                        java.util.Set<String> ig = new java.util.HashSet<>(
                                prefs.getStringSet("scan_ignored", new java.util.HashSet<>()));
                        ig.add(b.originPath);
                        prefs.edit().putStringSet("scan_ignored", ig).apply();
                    }
                    books.remove(b);
                    Books.save(this, books);
                    show(screen);
                })
                .show();
    }

    private void buildLibrary(LinearLayout content) {
        Pal p = pal();
        final LinearLayout listBox = column();
        content.addView(searchBox(t("বই খুঁজুন…", "Search books…"), libQuery, q -> {
            libQuery = q;
            fillLibraryList(listBox);
        }));
        content.addView(spacer(12));
        content.addView(pillButton(t("+ বই যোগ করো (সব ফরম্যাট)",
                "+ Add a book (all formats)"), true, v -> pickBook()));
        content.addView(spacer(8));
        content.addView(tv("PDF · EPUB · TXT · FB2 · HTML · DOCX · RTF · MOBI · CBZ",
                12, p.mut, false));
        content.addView(spacer(16));
        content.addView(scanCard());
        if (books.isEmpty()) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER);
            TextView icon = tv("বই", 34, p.acc, true);
            icon.setTypeface(Typeface.SERIF, Typeface.BOLD);
            icon.setGravity(Gravity.CENTER);
            empty.addView(icon);
            empty.addView(spacer(10));
            TextView msg = tv(t("এখনো কোনো বই নেই।\nফোনে ডাউনলোড করা বই যোগ করে পড়া শুরু করো।",
                    "No books yet.\nAdd a downloaded book from your phone and start reading."),
                    16, p.mut, false);
            msg.setGravity(Gravity.CENTER);
            empty.addView(msg);
            content.addView(empty);
            return;
        }
        content.addView(listBox);
        fillLibraryList(listBox);
    }

    private void fillLibraryList(LinearLayout listBox) {
        listBox.removeAllViews();
        List<Books.Book> shown = Books.filter(sortedBooks(), libQuery);
        LinearLayout list = card();
        list.addView(sectionHead(t("আমার বই", "My books") + " (" + shown.size() + ")", null));
        if (shown.isEmpty()) {
            list.addView(spacer(8));
            list.addView(tv(t("কিছু পাওয়া যায়নি। অন্য নামে খুঁজো।",
                    "Nothing found. Try another name."), 15, pal().mut, false));
        }
        for (Books.Book b : shown) list.addView(bookRow(b, true));
        listBox.addView(list);
    }

    // ---------- add book ----------
    private void pickBook() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/pdf", "application/epub+zip", "text/plain",
                "text/html", "application/x-fictionbook+xml",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/rtf", "text/rtf",
                "application/x-mobipocket-ebook", "application/vnd.amazon.ebook",
                "application/x-cbz", "application/vnd.comicbook+zip",
                "application/zip", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Exception e) {
            errorDialog("ফাইল বাছার অ্যাপ পাওয়া যায়নি।", "No file picker found.");
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        String name = queryName(uri);
        final String mime = getContentResolver().getType(uri);
        progressDialog(t("বই যোগ হচ্ছে…", "Adding book…"), null);
        new Thread(() -> {
            try {
                Books.Book b = importBook(uri, name, mime);
                ui.post(() -> {
                    dismissProgress();
                    books.add(0, b);
                    Books.save(this, books);
                    Covers.ensureAll(this, java.util.Collections.singletonList(b), null);
                    toast(t("বই যোগ হয়েছে: ", "Book added: ") + b.title);
                    show(SCREEN_LIBRARY);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    dismissProgress();
                    errorDialog("এই ফাইলটা যোগ করা যায়নি। PDF, EPUB, TXT, FB2, HTML, DOCX, RTF, MOBI বা CBZ ফাইল দাও।",
                            "Could not add this file. Please choose a PDF, EPUB, TXT, FB2, HTML, DOCX, RTF, MOBI or CBZ file.");
                });
            }
        }).start();
    }

    private String queryName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Exception ignored) {}
        return "book";
    }

    private void clearIgnored(String name) {
        if (name == null) return;
        java.util.Set<String> ig = new java.util.HashSet<>(
                prefs.getStringSet("scan_ignored", new java.util.HashSet<>()));
        ig.removeIf(path -> new File(path).getName().equalsIgnoreCase(name));
        prefs.edit().putStringSet("scan_ignored", ig).apply();
    }

    private long querySize(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.SIZE);
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx);
            }
        } catch (Exception ignored) {}
        return -1;
    }

    /**
     * v1.5: real on-phone path behind a picker Uri, only when it can be
     * established safely (file exists, readable, name and size agree).
     * Null means: fall back to copying into the app as before.
     */
    private File realPathFor(Uri uri, String name, long size) {
        try {
            String path = null;
            if ("file".equals(uri.getScheme())) {
                path = uri.getPath();
            } else if ("com.android.externalstorage.documents".equals(uri.getAuthority())) {
                String docId = DocumentsContract.getDocumentId(uri);
                if (docId != null && docId.startsWith("primary:")) {
                    path = Environment.getExternalStorageDirectory().getAbsolutePath()
                            + "/" + docId.substring("primary:".length());
                } else if (docId != null && docId.startsWith("raw:")) {
                    path = docId.substring("raw:".length());
                } else if (docId != null && docId.contains(":")) {
                    int colon = docId.indexOf(':');
                    path = "/storage/" + docId.substring(0, colon)
                            + "/" + docId.substring(colon + 1);
                }
            } else {
                // some providers still expose a plain _data path
                try (Cursor c = getContentResolver().query(
                        uri, new String[]{"_data"}, null, null, null)) {
                    if (c != null && c.moveToFirst() && !c.isNull(0))
                        path = c.getString(0);
                } catch (Exception ignored) {}
                if (path == null && "com.android.providers.downloads.documents"
                        .equals(uri.getAuthority())) {
                    String docId = DocumentsContract.getDocumentId(uri);
                    if (docId != null && docId.startsWith("raw:"))
                        path = docId.substring("raw:".length());
                }
            }
            if (path == null || path.isEmpty()) return null;
            File f = new File(path);
            if (!f.isFile() || !f.canRead()) return null;
            if (name != null && !name.isEmpty()
                    && !f.getName().equalsIgnoreCase(name)) return null;
            if (size > 0 && f.length() != size) return null;
            if (f.length() <= 0 || f.length() > 300L * 1024 * 1024) return null;
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private Books.Book importBook(Uri uri, String name, String mime) throws Exception {
        String ext = "";
        String low = name == null ? "" : name.toLowerCase();
        String[] known = {"pdf", "epub", "txt", "fb2", "html", "htm", "docx", "rtf",
                "mobi", "cbz", "azw3", "azw", "cbr", "djvu"};
        for (String k : known) if (low.endsWith("." + k)) { ext = k; break; }
        if (ext.equals("htm")) ext = "html";
        if (ext.isEmpty()) {
            if ("application/pdf".equals(mime)) ext = "pdf";
            else if ("application/epub+zip".equals(mime)) ext = "epub";
            else if ("text/html".equals(mime)) ext = "html";
            else if (mime != null && mime.contains("wordprocessingml")) ext = "docx";
            else if (mime != null && mime.contains("rtf")) ext = "rtf";
            else if (mime != null && mime.contains("mobipocket")) ext = "mobi";
            else if (mime != null && mime.startsWith("text/")) ext = "txt";
        }
        if (ext.isEmpty()) throw new Exception("unsupported");
        Books.Book b = new Books.Book();
        b.id = Books.newId();
        b.type = ext;
        b.added = System.currentTimeMillis();
        String base = name == null ? "book"
                : name.replaceAll("(?i)\\.[a-z0-9]+$", "");
        // v1.5: reference the original when its real path is certain;
        // otherwise keep the old safe copy (e.g. Drive/Telegram picker).
        File real = realPathFor(uri, name, querySize(uri));
        if (real != null) {
            b.file = "";
            b.ref = true;
            b.originPath = real.getAbsolutePath();
            b.originName = real.getName();
            b.originSize = real.length();
            clearIgnored(name);
            b.title = base;
            Extract.Meta meta = Extract.metaFor(real, ext);
            if (!meta.title.isEmpty()) b.title = meta.title;
            b.author = meta.author;
            return b;
        }
        b.file = b.id + "." + ext;
        File dest = new File(Books.booksDir(this), b.file);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(dest)) {
            if (in == null) throw new Exception("no stream");
            byte[] buf = new byte[32768];
            int n; long total = 0;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                total += n;
                if (total > 300L * 1024 * 1024) throw new Exception("too large");
            }
        }
        b.originName = name == null ? "" : name;
        b.originSize = dest.length();
        clearIgnored(name);
        b.title = base;
        Extract.Meta meta = Extract.metaFor(dest, ext);
        if (!meta.title.isEmpty()) b.title = meta.title;
        b.author = meta.author;
        return b;
    }

    /** Save downloaded text as a library book and open it. */
    private void saveTextBookAndOpen(String title, String author, String source, String text) {
        try {
            Books.Book b = new Books.Book();
            b.id = Books.newId();
            b.title = title;
            b.author = author == null ? "" : author;
            b.type = "txt";
            b.source = source;
            b.file = b.id + ".txt";
            b.added = System.currentTimeMillis();
            try (OutputStream out = new FileOutputStream(new File(Books.booksDir(this), b.file))) {
                out.write(text.getBytes("UTF-8"));
            }
            books.add(0, b);
            Books.save(this, books);
            Covers.ensureAll(this, java.util.Collections.singletonList(b), null);
            toast(t("বইটি লাইব্রেরিতে সেভ হয়েছে, অফলাইনেও পড়া যাবে।",
                    "Saved to your library — readable offline too."));
            openBook(b);
        } catch (Exception e) {
            errorDialog("বইটা সেভ করা যায়নি।", "Could not save the book.");
        }
    }

    private void saveBytesBookAndOpen(String title, String author, String source,
                                      String type, byte[] bytes) {
        try {
            Books.Book b = new Books.Book();
            b.id = Books.newId();
            b.title = title;
            b.author = author == null ? "" : author;
            b.type = type;
            b.source = source;
            b.file = b.id + "." + type;
            b.added = System.currentTimeMillis();
            File dest = new File(Books.booksDir(this), b.file);
            try (OutputStream out = new FileOutputStream(dest)) { out.write(bytes); }
            Extract.Meta meta = Extract.metaFor(dest, type);
            if (!meta.title.isEmpty()) b.title = meta.title;
            if (b.author.isEmpty()) b.author = meta.author;
            books.add(0, b);
            Books.save(this, books);
            Covers.ensureAll(this, java.util.Collections.singletonList(b), null);
            toast(t("বইটি লাইব্রেরিতে সেভ হয়েছে, অফলাইনেও পড়া যাবে।",
                    "Saved to your library — readable offline too."));
            openBook(b);
        } catch (Exception e) {
            errorDialog("বইটা সেভ করা যায়নি।", "Could not save the book.");
        }
    }

    // ---------- progress dialog ----------
    private AlertDialog progressDlg;
    private void progressDialog(String msg, Runnable onCancel) {
        dismissProgress();
        LinearLayout box = row();
        box.setPadding(dp(24), dp(20), dp(24), dp(20));
        box.addView(new ProgressBar(this));
        TextView label = tv(msg, 16, pal().ink, false);
        label.setPadding(dp(18), 0, 0, 0);
        box.addView(label);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setView(box);
        if (onCancel != null) {
            b.setNegativeButton(t("বাতিল", "Cancel"), (d, w) -> onCancel.run());
        }
        progressDlg = b.create();
        progressDlg.setCancelable(onCancel != null);
        progressDlg.show();
    }
    private void dismissProgress() {
        if (progressDlg != null) { try { progressDlg.dismiss(); } catch (Exception ignored) {} }
        progressDlg = null;
    }

    // ---------- online ----------
    private void buildOnline(LinearLayout content) {
        Pal p = pal();
        boolean wiki = onlineSource.equals("wikisource");
        // source segmented control
        LinearLayout seg = row();
        seg.setBackground(rounded(p.card, p.line, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.addView(segItem(t("বাংলা উইকিসংকলন", "Bangla Wikisource"), wiki, () -> {
            onlineSource = "wikisource";
            onlineSearching = false; onlineQuery = "";
            show(SCREEN_ONLINE);
        }));
        seg.addView(segItem("Project Gutenberg", !wiki, () -> {
            onlineSource = "gutenberg";
            onlineSearching = false; onlineQuery = "";
            show(SCREEN_ONLINE);
        }));
        content.addView(seg);
        content.addView(spacer(14));

        LinearLayout searchRow = row();
        EditText input = new EditText(this);
        input.setHint(wiki
                ? t("বই বা লেখকের নাম লেখো…", "Type a book or author name…")
                : t("Search book or author…", "Search book or author…"));
        input.setText(onlineQuery);
        if (!onlineQuery.isEmpty()) input.setSelection(onlineQuery.length());
        input.setTextColor(p.ink);
        input.setHintTextColor(p.mut);
        input.setSingleLine(true);
        input.setBackground(rounded(p.card, p.line, 14));
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int n) {}
            public void onTextChanged(CharSequence c, int a, int b, int n) {}
            public void afterTextChanged(Editable e) {
                // clearing the search brings the popular shelf back
                if (e.toString().trim().isEmpty() && onlineSearching) {
                    onlineSearching = false;
                    onlineQuery = "";
                    ui.post(() -> { if (screen == SCREEN_ONLINE) show(SCREEN_ONLINE); });
                }
            }
        });
        searchRow.addView(input, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) input.getLayoutParams()).weight = 1;
        TextView go = pillButton(t("খুঁজো", "Search"), true, v -> {
            onlineQuery = input.getText().toString().trim();
            if (onlineQuery.isEmpty()) {
                onlineSearching = false;
                show(SCREEN_ONLINE);
                return;
            }
            searchOnline();
        });
        LinearLayout.LayoutParams gp = lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.leftMargin = dp(10);
        searchRow.addView(go, gp);
        content.addView(searchRow);
        content.addView(spacer(10));
        content.addView(tv(t("এখানে শুধু ফ্রি বই আছে। বইয়ে চাপ দিলে লাইব্রেরিতে সেভ হয়ে পড়া শুরু হবে।",
                "Only free books here. Tap a book to save it to your library and start reading."),
                13, p.mut, false));
        content.addView(spacer(16));

        if (onlineSearching) {
            content.addView(tv(t("খোঁজার ফল", "Search results"), 20, p.ink, true));
            content.addView(spacer(4));
            content.addView(tv(t("খোঁজা মুছে ফেললেই জনপ্রিয় বই ফিরে আসবে।",
                    "Clear the search to return to popular books."), 13, p.mut, false));
            content.addView(spacer(14));
            addOnlineGrid(content, onlineResults);
            return;
        }

        // v1.6 popular shelf: books are already here, no search needed
        content.addView(tv(wiki
                ? t("জনপ্রিয় বাংলা বই", "Popular Bangla books")
                : t("জনপ্রিয় ইংরেজি বই", "Popular English books"), 20, p.ink, true));
        content.addView(spacer(4));
        content.addView(tv(t("খোঁজা ছাড়াই বেছে পড়ো, চাপ দিলেই নামবে।",
                "Pick one and read — no searching needed. Tap to download."),
                13, p.mut, false));
        content.addView(spacer(14));

        if (wiki) {
            addOnlineGrid(content, Shelf.curatedBangla());
            return;
        }
        ensureGutenbergShelf();
        if (shelfGutenberg.isEmpty()) {
            LinearLayout state = card();
            state.setGravity(Gravity.CENTER);
            if (shelfLoading) {
                ProgressBar bar = new ProgressBar(this);
                state.addView(bar);
                state.addView(spacer(10));
                TextView msg = tv(t("বই আসছে…", "Books are coming…"), 15, p.mut, false);
                msg.setGravity(Gravity.CENTER);
                state.addView(msg);
            } else {
                TextView msg = tv(t(onlineErrorBn(
                                shelfError.isEmpty() ? "network" : shelfError),
                        onlineErrorEn(shelfError.isEmpty() ? "network" : shelfError)),
                        15, p.mut, false);
                msg.setGravity(Gravity.CENTER);
                state.addView(msg);
                state.addView(spacer(12));
                TextView retry = pillButton(t("আবার চেষ্টা করুন", "Try again"), true,
                        v -> { shelfTried = false; shelfError = ""; ensureGutenbergShelf();
                               show(SCREEN_ONLINE); });
                LinearLayout.LayoutParams rp = lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.gravity = Gravity.CENTER_HORIZONTAL;
                state.addView(retry, rp);
            }
            content.addView(state);
            return;
        }
        addOnlineGrid(content, shelfGutenberg);
        if (!shelfNext.isEmpty()) {
            TextView more = pillButton(shelfLoading
                    ? t("বই আসছে…", "Loading…")
                    : t("আরো বই দেখাও", "Show more books"), false,
                    v -> loadMoreShelf());
            LinearLayout.LayoutParams mp = lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.gravity = Gravity.CENTER_HORIZONTAL;
            mp.topMargin = dp(4);
            mp.bottomMargin = dp(10);
            content.addView(more, mp);
        }
    }

    /** 2-column cards: cover, title, author, নামাও / লাইব্রেরিতে আছে. */
    private void addOnlineGrid(LinearLayout content, List<Online.Item> items) {
        Pal p = pal();
        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout rowL = row();
            rowL.setGravity(Gravity.TOP);
            for (int j = 0; j < 2; j++) {
                if (i + j >= items.size()) {
                    View empty = new View(this);
                    LinearLayout.LayoutParams ep = lp(0, 1);
                    ep.weight = 1;
                    ep.leftMargin = dp(7);
                    rowL.addView(empty, ep);
                    continue;
                }
                Online.Item item = items.get(i + j);
                Books.Book owned = Shelf.findInLibrary(books, item);
                LinearLayout cell = column();
                cell.setBackground(rounded(p.card, p.line, 20));
                cell.setPadding(dp(14), dp(14), dp(14), dp(14));
                Books.Book fake = new Books.Book();
                fake.title = item.title;
                fake.author = item.author;
                View cover = coverView(fake, item, 104, 148);
                LinearLayout.LayoutParams cp = lp(dp(104), dp(148));
                cp.gravity = Gravity.CENTER_HORIZONTAL;
                cell.addView(cover, cp);
                TextView title = tv(item.title, 16, p.ink, true);
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                tp.topMargin = dp(10);
                cell.addView(title, tp);
                if (!item.author.isEmpty()) {
                    TextView au = tv(item.author, 13, p.mut, false);
                    au.setMaxLines(2);
                    au.setEllipsize(TextUtils.TruncateAt.END);
                    cell.addView(au);
                }
                cell.addView(spacer(10));
                TextView btn = pillButton(owned != null
                        ? t("লাইব্রেরিতে আছে", "In your library")
                        : t("নামাও", "Download"), owned == null,
                        v -> openOnline(item));
                btn.setTextSize(14);
                cell.addView(btn, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                cell.setOnClickListener(v -> openOnline(item));
                LinearLayout.LayoutParams cellP = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
                cellP.weight = 1;
                if (j == 0) cellP.rightMargin = dp(7); else cellP.leftMargin = dp(7);
                cellP.bottomMargin = dp(14);
                rowL.addView(cell, cellP);
            }
            content.addView(rowL);
        }
    }

    /** Gutenberg shelf: cached copy first (offline-safe), then one live
     *  refresh per app session. No infinite retry. */
    private void ensureGutenbergShelf() {
        if (shelfGutenberg.isEmpty()) {
            shelfGutenberg = Shelf.deserialize(
                    prefs.getString("shelf_gutenberg", ""));
            shelfNext = prefs.getString("shelf_gutenberg_next", "");
        }
        if (shelfTried || shelfLoading) return;
        shelfTried = true;
        shelfLoading = true;
        final Online.Call call = new Online.Call();
        new Thread(() -> {
            try {
                Online.Page page = Online.popularGutenberg(call, "");
                for (Online.Item it : page.items) it.fromShelf = true;
                ui.post(() -> {
                    shelfLoading = false;
                    shelfError = "";
                    shelfGutenberg = page.items;
                    shelfNext = page.next;
                    cacheShelf();
                    if (screen == SCREEN_ONLINE && !onlineSearching) show(SCREEN_ONLINE);
                });
            } catch (Online.Error e) {
                ui.post(() -> {
                    shelfLoading = false;
                    if (shelfGutenberg.isEmpty()) shelfError = e.kind;
                    if (screen == SCREEN_ONLINE && !onlineSearching) show(SCREEN_ONLINE);
                });
            }
        }).start();
    }

    private void loadMoreShelf() {
        if (shelfLoading || shelfNext.isEmpty()) return;
        shelfLoading = true;
        final String nextUrl = shelfNext;
        final Online.Call call = new Online.Call();
        new Thread(() -> {
            try {
                Online.Page page = Online.popularGutenberg(call, nextUrl);
                ui.post(() -> {
                    shelfLoading = false;
                    for (Online.Item it : page.items) {
                        it.fromShelf = true;
                        boolean dup = false;
                        for (Online.Item have : shelfGutenberg)
                            if (have.ref.equals(it.ref)) { dup = true; break; }
                        if (!dup) shelfGutenberg.add(it);
                    }
                    shelfNext = page.next;
                    cacheShelf();
                    if (screen == SCREEN_ONLINE && !onlineSearching) show(SCREEN_ONLINE);
                });
            } catch (Online.Error e) {
                ui.post(() -> {
                    shelfLoading = false;
                    // keep what we have; stop paging instead of retrying forever
                    shelfNext = "";
                    if (screen == SCREEN_ONLINE && !onlineSearching) show(SCREEN_ONLINE);
                });
            }
        }).start();
    }

    private void cacheShelf() {
        List<Online.Item> keep = shelfGutenberg.size() > 96
                ? shelfGutenberg.subList(0, 96) : shelfGutenberg;
        prefs.edit()
                .putString("shelf_gutenberg", Shelf.serialize(keep))
                .putString("shelf_gutenberg_next", shelfNext)
                .apply();
    }

    private View segItem(String label, boolean active, Runnable click) {
        Pal p = pal();
        TextView v = tv(label, 15, active ? p.accInk : p.mut, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(10), dp(11), dp(10), dp(11));
        if (active) v.setBackground(rounded(p.acc, 0, 12));
        v.setOnClickListener(x -> click.run());
        LinearLayout.LayoutParams params = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.weight = 1;
        v.setLayoutParams(params);
        return v;
    }

    private String onlineErrorBn(String kind) {
        switch (kind) {
            case "network": return "ইন্টারনেট পাওয়া যাচ্ছে না। নেট চালু করে আবার চেষ্টা করো।";
            case "notfound": return "বইটা পাওয়া যায়নি।";
            case "empty": return "কিছু পাওয়া যায়নি। অন্য নামে খুঁজো।";
            case "cancelled": return "বাতিল করা হয়েছে।";
            default: return "সার্ভারে সমস্যা হচ্ছে। একটু পরে আবার চেষ্টা করো।";
        }
    }
    private String onlineErrorEn(String kind) {
        switch (kind) {
            case "network": return "No internet. Turn on data/Wi-Fi and try again.";
            case "notfound": return "That book was not found.";
            case "empty": return "Nothing found. Try another name.";
            case "cancelled": return "Cancelled.";
            default: return "Server problem. Please try again a little later.";
        }
    }

    private void searchOnline() {
        final Online.Call call = new Online.Call();
        onlineCall = call;
        progressDialog(t("খুঁজছি…", "Searching…"), call::cancel);
        new Thread(() -> {
            try {
                List<Online.Item> results = onlineSource.equals("wikisource")
                        ? Online.searchWikisource(call, onlineQuery)
                        : Online.searchGutenberg(call, onlineQuery);
                ui.post(() -> {
                    dismissProgress();
                    onlineResults = results;
                    onlineSearching = true;
                    if (screen == SCREEN_ONLINE) show(SCREEN_ONLINE);
                });
            } catch (Online.Error e) {
                ui.post(() -> {
                    dismissProgress();
                    if (!"cancelled".equals(e.kind))
                        errorDialog(onlineErrorBn(e.kind), onlineErrorEn(e.kind));
                });
            }
        }).start();
    }

    private void openOnline(Online.Item item) {
        Books.Book owned = Shelf.findInLibrary(books, item);
        if (owned != null) { openBook(owned); return; }
        final Online.Call call = new Online.Call();
        onlineCall = call;
        progressDialog(t("বই নামছে…", "Downloading book…"), call::cancel);
        new Thread(() -> {
            try {
                if (item.source.equals("wikisource")) {
                    try {
                        byte[] epub = Online.fetchWikisourceEpub(call, item.ref);
                        // A bare title can be a disambiguation stub whose
                        // export is near-empty (~25 KB, no book text).
                        // Never save that as a book; try plain text next.
                        if (epub.length >= 32768) {
                            ui.post(() -> {
                                dismissProgress();
                                saveBytesBookAndOpen(item.title,
                                        item.fromShelf ? item.author : "",
                                        item.source, "epub", epub);
                            });
                            return;
                        }
                    } catch (Online.Error epubError) {
                        if ("cancelled".equals(epubError.kind)
                                || "network".equals(epubError.kind)) throw epubError;
                        // fall through to plain-text route
                    }
                }
                String text = item.source.equals("wikisource")
                        ? Online.fetchWikisourceText(call, item.ref)
                        : Online.fetchGutenbergText(call, item.ref);
                if (text.trim().length() < 1500)
                    throw new Online.Error("notfound", "stub page, no book text");
                ui.post(() -> {
                    dismissProgress();
                    saveTextBookAndOpen(item.title,
                            item.source.equals("gutenberg") || item.fromShelf
                                    ? item.author : "",
                            item.source, text);
                });
            } catch (Online.Error e) {
                ui.post(() -> {
                    dismissProgress();
                    if (!"cancelled".equals(e.kind))
                        errorDialog(onlineErrorBn(e.kind), onlineErrorEn(e.kind));
                });
            }
        }).start();
    }

    // ---------- settings ----------
    private void buildSettings(LinearLayout content) {
        Pal p = pal();
        content.addView(statsCard());

        // v1.7: greeting name, editable anytime (change or clear)
        LinearLayout nameCard = card();
        nameCard.addView(sectionHead(t("তোমার নাম", "Your name"), null));
        nameCard.addView(spacer(6));
        nameCard.addView(tv(t("শুভেচ্ছায় এই নামটাই বলা হবে। খালি রাখলে নাম ছাড়াই শুভেচ্ছা আসবে।",
                "The greeting uses this name. Leave it empty for no name."),
                13, p.mut, false));
        nameCard.addView(spacer(12));
        boolean legacy = prefs.getBoolean("name_legacy", false);
        EditText nameInput = new EditText(this);
        nameInput.setText(GreetingName.displayName(legacy,
                prefs.getString("user_name", ""), en()));
        nameInput.setHint(t("তোমার নাম লেখো...", "Type your name..."));
        nameInput.setSingleLine(true);
        nameInput.setTextSize(17);
        nameInput.setTextColor(p.ink);
        nameInput.setHintTextColor(p.mut);
        nameInput.setBackground(rounded(p.bg, p.line, 14));
        nameInput.setPadding(dp(16), dp(13), dp(16), dp(13));
        nameCard.addView(nameInput, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        nameCard.addView(spacer(12));
        LinearLayout nameBtns = row();
        TextView clearName = pillButton(t("মুছে ফেলো", "Clear"), false, v -> {
            saveName("", false);
            toast(t("নাম মুছে গেছে।", "Name cleared."));
            show(SCREEN_SETTINGS);
        });
        nameBtns.addView(clearName);
        View nameGap = new View(this);
        nameBtns.addView(nameGap, lp(dp(12), 1));
        TextView saveNameBtn = pillButton(t("সেভ করো", "Save"), true, v -> {
            String typed = nameInput.getText().toString();
            if (GreetingName.legacyUnchanged(legacy, typed)) {
                saveName("", true); // Krishna / কৃষ্ণ default stays per language
            } else {
                saveName(typed, false);
            }
            toast(t("নাম সেভ হয়েছে।", "Name saved."));
            show(SCREEN_SETTINGS);
        });
        nameBtns.addView(saveNameBtn, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) saveNameBtn.getLayoutParams()).weight = 1;
        nameCard.addView(nameBtns);
        content.addView(nameCard);
        LinearLayout themeCard = card();
        themeCard.addView(sectionHead(t("থিম", "Theme"), null));
        themeCard.addView(spacer(6));
        themeCard.addView(tv(t("চোখের আরামের জন্য C ভালো, রাতে A।",
                "C is easiest on the eyes; A suits the night."), 13, p.mut, false));
        themeCard.addView(spacer(12));
        String[] names = {t("A · কালো প্রিমিয়াম", "A · Black premium"),
                t("B · সাদা-কালো মিনিমাল", "B · White-black minimal"),
                t("C · কাগজের উষ্ণ", "C · Warm paper")};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Pal tp = THEMES[i];
            LinearLayout r = row();
            r.setBackground(rounded(tp.bg, theme() == i ? p.acc : p.line, 16));
            r.setPadding(dp(16), dp(14), dp(16), dp(14));
            TextView swatch = tv("ব", 18, tp.accInk, true);
            swatch.setGravity(Gravity.CENTER);
            swatch.setBackground(rounded(tp.acc, 0, 999));
            r.addView(swatch, lp(dp(42), dp(42)));
            TextView name = tv(names[i], 16, tp.ink, true);
            name.setPadding(dp(14), 0, 0, 0);
            r.addView(name, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) name.getLayoutParams()).weight = 1;
            if (theme() == i) r.addView(tv("✓", 20, tp.acc, true));
            r.setOnClickListener(v -> {
                prefs.edit().putInt("theme", idx).apply();
                show(SCREEN_SETTINGS);
            });
            LinearLayout.LayoutParams rp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = dp(10);
            themeCard.addView(r, rp);
        }
        content.addView(themeCard);

        LinearLayout langCard = card();
        langCard.addView(sectionHead(t("ভাষা", "Language"), null));
        langCard.addView(spacer(12));
        LinearLayout seg = row();
        seg.setBackground(rounded(p.bg, p.line, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.addView(segItem("বাংলা", !en(), () -> setLang(false)));
        seg.addView(segItem("English", en(), () -> setLang(true)));
        langCard.addView(seg);
        content.addView(langCard);

        content.addView(heartCard());
        fetchHeartCount();

        LinearLayout scanSet = card();
        scanSet.addView(sectionHead(t("অটো স্ক্যান", "Auto scan"), null));
        scanSet.addView(spacer(8));
        scanSet.addView(tv(hasScanPerm()
                ? t("ফোনের ফাইল খোঁজার অনুমতি দেওয়া আছে।",
                    "Permission to find files on the phone is on.")
                : t("ফোনের ফাইল খোঁজার অনুমতি এখনো দেওয়া হয়নি।",
                    "Permission to find files on the phone is not given yet."),
                14, p.mut, false));
        scanSet.addView(spacer(12));
        LinearLayout togRow = row();
        TextView togLabel = tv(t("অ্যাপ খুললেই অটো স্ক্যান", "Auto scan when app opens"),
                16, p.ink, true);
        togRow.addView(togLabel, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) togLabel.getLayoutParams()).weight = 1;
        boolean autoOn = prefs.getBoolean("autoscan", true);
        togRow.addView(pillButton(autoOn ? t("চালু", "On") : t("বন্ধ", "Off"), autoOn,
                v -> {
                    prefs.edit().putBoolean("autoscan", !autoOn).apply();
                    show(SCREEN_SETTINGS);
                }));
        scanSet.addView(togRow);
        scanSet.addView(spacer(12));
        scanSet.addView(goldButton(t("এখনই স্ক্যান করুন", "Scan now"),
                v -> startScan(true)));
        content.addView(scanSet);

        LinearLayout storageCard = card();
        storageCard.addView(sectionHead(t("জায়গা", "Storage"), null));
        storageCard.addView(spacer(8));
        long appBytes = Books.dirBytes(Books.booksDir(this))
                + Books.dirBytes(Covers.coversDir(this));
        int refCount = 0, missingCount = 0;
        for (Books.Book b : books) {
            if (b.ref) refCount++;
            if (missing(b)) missingCount++;
        }
        storageCard.addView(tv(t("অ্যাপের ভেতরে বইয়ের জন্য জায়গা: "
                        + Books.fmtSize(appBytes, false),
                "Space used by books inside the app: "
                        + Books.fmtSize(appBytes, true)), 15, p.ink, true));
        storageCard.addView(spacer(6));
        storageCard.addView(tv(t(num(refCount) + "টা বই ফোনের আসল ফাইল থেকেই পড়া হয়, "
                        + "কপি রাখা হয় না। আসল ফাইল মুছে ফেললে সেই বই খুলবে না।",
                refCount + " books read from the phone's original file, with no copy. "
                        + "Deleting an original makes that book unopenable."),
                13, p.mut, false));
        if (missingCount > 0) {
            storageCard.addView(spacer(6));
            storageCard.addView(tv(t(num(missingCount)
                            + "টা বইয়ের আসল ফাইল পাওয়া যাচ্ছে না। ফাইল ফিরিয়ে এনে স্ক্যান করুন।",
                    missingCount + " books' original files are missing. "
                            + "Bring them back and scan again."),
                    13, 0xFFDC2626, true));
        }
        content.addView(storageCard);

        LinearLayout updateCard = card();
        updateCard.addView(sectionHead(t("আপডেট", "Update"), null));
        updateCard.addView(spacer(8));
        updateCard.addView(tv(t("সংস্করণ ", "Version ") + Version.NAME, 15, p.mut, false));
        updateCard.addView(spacer(12));
        updateCard.addView(pillButton(t("আপডেট আছে কিনা দেখো", "Check for updates"),
                false, v -> checkUpdate(true)));
        content.addView(updateCard);

        LinearLayout about = card();
        about.addView(sectionHead("About", null));
        about.addView(spacer(8));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoP = lp(dp(72), dp(72));
        logoP.bottomMargin = dp(10);
        about.addView(logo, logoP);
        about.addView(tv("পাঠকবন্ধু / PathokBondhu", 17, p.ink, true));
        about.addView(tv("Developed by Krishna Dhar", 14, p.mut, false));
        about.addView(spacer(6));
        about.addView(tv(t("নিজের বই আর ফ্রি অনলাইন বই পড়ার অ্যাপ।",
                "Read your own books and free online books."), 14, p.mut, false));
        content.addView(about);
    }

    // ---------- v1.15 heart ----------
    private boolean heartGiven() {
        return prefs.getBoolean("heart_given", false);
    }

    private boolean heartPending() {
        return prefs.getBoolean("heart_pending", false);
    }

    private long heartCached() {
        return prefs.getLong("heart_count_cache", -1);
    }

    private String heartCountText() {
        long n = Heart.displayCount(heartCached(), heartPending());
        if (n < 0) return t("ভালো লাগলে একটি হার্ট দিন",
                "Give a heart if you like it");
        if (en()) return n + (n == 1 ? " person gave a heart"
                : " people gave a heart");
        return num(n) + " জন হার্ট দিয়েছে";
    }

    /** Settings heart card (Krishna's approved demo): heart, title,
     *  shared count, full-width give button / given state. */
    private LinearLayout heartCard() {
        Pal p = pal();
        LinearLayout c = card();
        int tint = theme() == 0 ? 0xFF2D1C24
                : theme() == 1 ? 0xFFFFF1F2 : 0xFFFFF3E0;
        c.setBackground(rounded(tint, Heart.HEART_RED, 20));
        LinearLayout head = row();
        TextView heart = tv("❤", 30, Heart.HEART_RED, false);
        heart.setGravity(Gravity.CENTER);
        head.addView(heart, lp(dp(52), dp(52)));
        LinearLayout texts = column();
        texts.addView(tv(t("পাঠকবন্ধুকে ভালোবাসা", "Love PathokBondhu"),
                17, p.ink, true));
        heartCountView = tv(heartCountText(), 14, p.mut, false);
        texts.addView(heartCountView);
        head.addView(texts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) texts.getLayoutParams()).weight = 1;
        c.addView(head);
        c.addView(spacer(12));
        heartButtonView = tv("", 16, 0xFFFFFFFF, true);
        heartButtonView.setGravity(Gravity.CENTER);
        heartButtonView.setPadding(dp(16), dp(13), dp(16), dp(13));
        heartButtonView.setOnClickListener(v -> giveHeart());
        c.addView(heartButtonView, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        refreshHeartUi();
        return c;
    }

    private void refreshHeartUi() {
        if (heartCountView != null) heartCountView.setText(heartCountText());
        if (heartButtonView == null) return;
        boolean given = heartGiven();
        heartButtonView.setText(given
                ? t("হার্ট দিয়েছো ❤️", "You gave a heart ❤️")
                : t("হার্ট দাও", "Give a heart"));
        heartButtonView.setBackground(rounded(
                given ? pal().chip : Heart.HEART_RED,
                given ? pal().line : 0, 999));
        heartButtonView.setTextColor(given ? pal().mut : 0xFFFFFFFF);
        heartButtonView.setEnabled(!given);
    }

    /** One heart per phone, permanent. Offline: pending, retried on
     *  next app open / settings until the server confirms. */
    void giveHeart() {
        if (heartGiven() || heartBusy) return;
        prefs.edit().putBoolean("heart_given", true)
                .putBoolean("heart_pending", true).apply();
        refreshHeartUi();
        sendHeart();
    }

    private void sendHeart() {
        if (heartBusy || !heartPending()) return;
        heartBusy = true;
        new Thread(() -> {
            long server = -2;
            try { server = heartApi.giveHeart(); }
            catch (Exception ignored) { /* stays pending, retried later */ }
            final long result = server;
            ui.post(() -> {
                heartBusy = false;
                if (result >= -1) { // server confirmed (count may be -1)
                    prefs.edit().putBoolean("heart_pending", false)
                            .putLong("heart_count_cache",
                                    Heart.cacheAfterGive(heartCached(), result))
                            .apply();
                }
                refreshHeartUi();
            });
        }).start();
    }

    /** Refresh the shared count when Settings opens. Cached count
     *  shows instantly; offline just keeps the cache. Never blocks. */
    private void fetchHeartCount() {
        if (heartPending()) { sendHeart(); return; }
        new Thread(() -> {
            long fetched;
            try { fetched = heartApi.fetchCount(); }
            catch (Exception e) { return; }
            if (fetched < 0) return;
            ui.post(() -> {
                prefs.edit().putLong("heart_count_cache",
                        Heart.cacheAfterFetch(heartCached(), fetched)).apply();
                refreshHeartUi();
            });
        }).start();
    }

    /** Once-per-update popup with Krishna's exact words. পরে waits
     *  for the next version; a heart means never again. */
    void showHeartPopup() {
        if (isFinishing() || heartGiven()) return;
        prefs.edit().putInt("heart_popup_shown_version", Version.CODE)
                .putInt("heart_last_seen_version", Version.CODE).apply();
        Pal p = pal();
        LinearLayout box = column();
        box.setBackground(rounded(p.card, Heart.HEART_RED, 20));
        box.setPadding(dp(22), dp(20), dp(22), dp(18));
        TextView heart = tv("❤", 44, Heart.HEART_RED, false);
        heart.setGravity(Gravity.CENTER);
        box.addView(heart);
        box.addView(spacer(10));
        TextView title = tv(t("পাঠকবন্ধু অ্যাপটি ভালো লাগলে একটি হার্ট দিন",
                "If you like the PathokBondhu app, give it a heart"),
                19, p.ink, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        box.addView(spacer(8));
        TextView sub = tv(t(
                "আপনার ছোট্ট অনুপ্রেরণা অ্যাপটি আরো উন্নত করতে সাহায্য করবে আমাদের 🥰",
                "Your little encouragement will help us make the app even better 🥰"),
                15, p.mut, false);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub);
        box.addView(spacer(18));
        LinearLayout btns = row();
        AlertDialog[] holder = new AlertDialog[1];
        TextView later = pillButton(t("পরে", "Later"), false, v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        View gap = new View(this);
        TextView give = tv(t("হার্ট দাও", "Give a heart"), 16, 0xFFFFFFFF, true);
        give.setGravity(Gravity.CENTER);
        give.setPadding(dp(16), dp(11), dp(16), dp(11));
        give.setBackground(rounded(Heart.HEART_RED, 0, 14));
        give.setOnClickListener(v -> {
            giveHeart();
            if (holder[0] != null) holder[0].dismiss();
            toast(t("ধন্যবাদ ❤️", "Thank you ❤️"));
        });
        btns.addView(give, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) give.getLayoutParams()).weight = 1;
        btns.addView(gap, lp(dp(12), 1));
        btns.addView(later);
        box.addView(btns);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(box)
                .setCancelable(true)
                .create();
        holder[0] = dlg;
        dlg.show();
        if (dlg.getWindow() != null)
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(0));
    }

    // ---------- reader ----------
    void openBook(Books.Book b) {
        if (missing(b)) {
            // progress/bookmarks stay; offer a rescan to relink the file
            new AlertDialog.Builder(this)
                    .setTitle(t("আসল ফাইল পাওয়া যাচ্ছে না", "Original file not found"))
                    .setMessage(t("“" + b.title + "”-এর আসল ফাইলটা ফোনে পাওয়া যাচ্ছে না। "
                                    + "ফাইলটা মুছে গেছে, অন্য জায়গায় সরে গেছে, বা অনুমতি বন্ধ আছে। "
                                    + "পড়ার অগ্রগতি আর বুকমার্ক ঠিক আছে। ফাইলটা ফিরিয়ে এনে "
                                    + "আবার স্ক্যান করলে বইটা আবার খুলবে।",
                            "The original file for “" + b.title + "” can't be found on the phone. "
                                    + "It may have been deleted, moved, or permission is off. "
                                    + "Your progress and bookmarks are safe. Bring the file back "
                                    + "and scan again to reopen it."))
                    .setNegativeButton(t("বন্ধ", "Close"), null)
                    .setPositiveButton(t("আবার স্ক্যান করুন", "Scan again"),
                            (d, w) -> startScan(true))
                    .show();
            return;
        }
        stopAutoScroll();
        stopAutoPageTurn();
        prevScreen = screen == SCREEN_READER ? prevScreen : screen;
        readerBook = b;
        markActivity();
        statsBaselinePending = true;
        statsMaxCountedY = 0;
        b.lastOpened = System.currentTimeMillis();
        Books.save(this, books);
        closePdf();
        show(SCREEN_READER);
    }

    private View readerHeader() {
        Pal p = readerPal();
        LinearLayout r = row();
        r.setPadding(dp(10), dp(12), dp(12), dp(8));
        TextView back = tv("←", 26, p.ink, false);
        back.setPadding(dp(10), dp(4), dp(12), dp(4));
        back.setOnClickListener(v -> onBackPressed());
        r.addView(back);
        LinearLayout mid = column();
        TextView title = tv(readerBook == null ? "" : readerBook.title, 18, p.ink, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(title);
        if (readerBook != null && !readerBook.author.isEmpty()) {
            TextView au = tv(readerBook.author, 13, p.mut, false);
            au.setMaxLines(1);
            au.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(au);
        }
        r.addView(mid, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) mid.getLayoutParams()).weight = 1;
        if (readerBook != null && isTextType(readerBook.type)) {
            TextView smaller = tv("A-", 17, p.ink, true);
            smaller.setPadding(dp(12), dp(8), dp(6), dp(8));
            smaller.setOnClickListener(v -> changeFont(-2));
            r.addView(smaller);
            TextView bigger = tv("A+", 19, p.ink, true);
            bigger.setPadding(dp(6), dp(8), dp(12), dp(8));
            bigger.setOnClickListener(v -> changeFont(2));
            r.addView(bigger);
        }
        // v1.11: ☀ ☾ ⚑ each get a full 48dp touch target with clear
        // gaps — the moon used to sit so close to ⚑ that tapping it
        // hit the bookmark instead (Krishna's phone test).
        TextView tools = tv("☀", 22, p.ink, false);
        tools.setMinWidth(dp(48));
        tools.setMinHeight(dp(48));
        tools.setGravity(Gravity.CENTER);
        tools.setOnClickListener(v -> {
            readerToolsOpen = !readerToolsOpen;
            if (readerToolsPanel != null)
                readerToolsPanel.setVisibility(
                        readerToolsOpen ? View.VISIBLE : View.GONE);
            markActivity();
        });
        r.addView(tools);
        // নাইট মোড: moon toggles light-warm night reading (remembered)
        TextView moon = tv("☾", 24, nightOn() ? NightMode.GOLD : p.ink, false);
        moon.setMinWidth(dp(48));
        moon.setMinHeight(dp(48));
        moon.setGravity(Gravity.CENTER);
        moon.setContentDescription(t("নাইট মোড", "Night Mode"));
        moon.setOnClickListener(v -> { stopAutoPageTurn(); toggleNightMode(); });
        r.addView(moon);
        TextView bm = tv("⚑", 22, p.acc, false);
        bm.setMinWidth(dp(48));
        bm.setMinHeight(dp(48));
        bm.setGravity(Gravity.CENTER);
        bm.setContentDescription(t("বুকমার্ক", "Bookmark"));
        bm.setOnClickListener(v -> { stopAutoPageTurn(); addBookmark(); });
        r.addView(bm);
        return r;
    }

    private void changeFont(float delta) {
        float next = Math.max(14f, Math.min(30f, fontSp() + delta));
        prefs.edit().putFloat("font_sp", next).apply();
        for (TextView v : readerTextViews) v.setTextSize(next);
    }

    // ---- v1.4: brightness, auto-scroll, reading stats ----
    private void markActivity() { lastActivityMs = System.currentTimeMillis(); }

    /** Window brightness only while reading; system brightness elsewhere. */
    private void applyBrightness(boolean inReader) {
        android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
        int slider = prefs.getInt("brightness_slider", -1);
        lp.screenBrightness = (inReader && slider >= 0)
                ? ReaderTools.brightnessForSlider(slider) : -1f;
        getWindow().setAttributes(lp);
    }

    // ---- নাইট মোড / Night Mode (v1.10, light-warm look v1.11) ----
    boolean nightOn() { return prefs.getBoolean("night_mode", false); }
    int nightStrength() {
        return NightMode.clampStrength(
                prefs.getInt("night_strength", NightMode.STRENGTH_DEFAULT));
    }

    /** Reader palette: theme colours blended toward warm night colours
     *  by the warmth strength; exactly the theme when Night Mode is off. */
    private Pal readerPal() {
        Pal p = pal();
        if (!nightOn()) return p;
        // chrome goes darker than the page tint so header/panel text
        // stays crisp against the light cream page
        float f = Math.min(1f, NightMode.factor(nightStrength()) + 0.3f);
        return new Pal(
                NightMode.lerpColor(p.bg, NightMode.CHROME_BG, f),
                NightMode.lerpColor(p.card, NightMode.CHROME_CARD, f),
                NightMode.lerpColor(p.ink, NightMode.CHROME_INK, f),
                NightMode.lerpColor(p.mut, NightMode.CHROME_MUT, f),
                NightMode.lerpColor(p.acc, NightMode.GOLD, f),
                NightMode.lerpColor(p.accInk, NightMode.CHROME_BG, f),
                NightMode.lerpColor(p.line, NightMode.CHROME_LINE, f),
                NightMode.lerpColor(p.chip, NightMode.CHROME_CARD, f));
    }

    /** Text-book page at night: light cream (white -> cream by
     *  warmth), whatever the theme; theme colour when off. */
    private int nightPageBg() {
        return nightOn() ? NightMode.pageBg(nightStrength()) : pal().bg;
    }

    /** Text-book ink at night: dark brown (black -> brown by warmth),
     *  never inverted; theme colour when off. */
    private int nightPageInk() {
        return nightOn() ? NightMode.pageInk(nightStrength()) : pal().ink;
    }

    /** Moon button / panel toggle: remembered across books and opens.
     *  Rebuilds the reader (page/scroll preserved) so chrome recolours. */
    void toggleNightMode() {
        saveReaderProgress();
        boolean on = !nightOn();
        prefs.edit().putBoolean("night_mode", on).apply();
        markActivity();
        toast(on ? t("নাইট মোড চালু", "Night Mode on")
                : t("নাইট মোড বন্ধ", "Night Mode off"));
        if (screen == SCREEN_READER) show(SCREEN_READER);
    }

    /** Live warmth preview while sliding: page/text/images only, no
     *  rebuild, touches untouched. Off (or strength 0) = identity. */
    void applyNightLive() {
        boolean on = nightOn();
        int strength = nightStrength();
        if (pdfImage != null && readerBook != null) {
            if (!on) pdfImage.setColorFilter(null);
            else if ("pdf".equals(readerBook.type))
                pdfImage.setColorFilter(new ColorMatrixColorFilter(
                        new ColorMatrix(NightMode.pageMatrix(strength))));
            else // cbz: warm tint, never inverted
                pdfImage.setColorFilter(new ColorMatrixColorFilter(
                        new ColorMatrix(NightMode.imageMatrix(strength))));
        }
        if (readerFrame != null)
            readerFrame.setBackgroundColor(on ? NightMode.lerpColor(
                    theme() == 0 ? 0xFF05080D : pal().bg, NightMode.CHROME_BG,
                    Math.min(1f, NightMode.factor(strength) + 0.3f))
                    : (theme() == 0 ? 0xFF05080D : pal().bg));
        for (TextView v : readerTextViews) v.setTextColor(nightPageInk());
        if (pageScroll != null) {
            // scroll mode: warm tint on every stacked page, dark gap
            pageScroll.setBackgroundColor(on ? NightMode.lerpColor(
                    theme() == 0 ? 0xFF05080D : pal().bg, NightMode.CHROME_BG,
                    Math.min(1f, NightMode.factor(strength) + 0.3f))
                    : (theme() == 0 ? 0xFF05080D : pal().bg));
            for (ImageView iv : pageViews) {
                iv.setBackgroundColor(on ? NightMode.pageBg(strength)
                        : 0xFFFFFFFF);
                iv.setColorFilter(pageNightFilter());
            }
        } else if (readerScroll != null)
            readerScroll.setBackgroundColor(nightPageBg());
        for (ImageView iv : readerImageViews)
            iv.setColorFilter(on ? new ColorMatrixColorFilter(
                    new ColorMatrix(NightMode.imageMatrix(strength))) : null);
        if (autoPageCountdown != null)
            autoPageCountdown.setTextColor(countdownColor());
    }

    /** Countdown colour: subtle gold-brown like the demo, readable
     *  on the light/night-cream page corner it sits on and still
     *  visible over theme A's dark page frame. */
    private int countdownColor() {
        return 0xFFA8741A;
    }

    /** Warm filter for a stacked page (PDF cream page / CBZ tint),
     *  null when Night Mode is off. Same matrices as page mode. */
    private ColorMatrixColorFilter pageNightFilter() {
        if (!nightOn() || readerBook == null) return null;
        return new ColorMatrixColorFilter(new ColorMatrix(
                "pdf".equals(readerBook.type)
                        ? NightMode.pageMatrix(nightStrength())
                        : NightMode.imageMatrix(nightStrength())));
    }

    // ---- স্ক্রল মোড / scroll mode (v1.14, PDF/CBZ) ----
    /** Remembered per app; default page mode, nothing changes
     *  until Krishna switches in the ☀ panel. */
    boolean scrollMode() {
        return prefs.getBoolean("paged_scroll_mode", false);
    }

    /** Panel toggle: same page (and offset) in the new mode. */
    void setReaderScrollMode(boolean scroll) {
        if (scroll == scrollMode()) return;
        saveReaderProgress(); // captures page + offset in scroll mode
        stopAutoScroll();
        stopAutoPageTurn();
        prefs.edit().putBoolean("paged_scroll_mode", scroll).apply();
        markActivity();
        if (screen == SCREEN_READER && readerBook != null
                && isPagedType(readerBook.type)) {
            closePdf(); // reopened by loadPageBook in the new body
            show(SCREEN_READER); // panel stays open, page preserved
        }
    }

    private View readerToolsPanel() {
        Pal p = readerPal();
        LinearLayout panel = column();
        panel.setBackground(rounded(p.card, p.line, 18));
        panel.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams pp = lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.leftMargin = dp(14); pp.rightMargin = dp(14); pp.bottomMargin = dp(8);
        panel.setLayoutParams(pp);

        // নাইট মোড row (all formats): toggle + warmth slider, live preview
        LinearLayout nrow = row();
        nrow.addView(tv("☾ " + t("নাইট মোড", "Night Mode"), 15, p.ink, true));
        View nspacer = new View(this);
        nrow.addView(nspacer, lp(0, 1));
        ((LinearLayout.LayoutParams) nspacer.getLayoutParams()).weight = 1;
        nrow.addView(pillButton(nightOn() ? t("চালু", "On") : t("বন্ধ", "Off"),
                nightOn(), v -> toggleNightMode()));
        panel.addView(nrow);
        LinearLayout wrow = row();
        wrow.addView(tv(t("উষ্ণতা", "Warmth"), 14, p.mut, false));
        SeekBar warmth = new SeekBar(this);
        warmth.setMax(100);
        warmth.setProgress(nightStrength());
        warmth.setEnabled(nightOn());
        LinearLayout.LayoutParams wp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        wp.weight = 1; wp.leftMargin = dp(8); wp.rightMargin = dp(8);
        wrow.addView(warmth, wp);
        nightWarmthLabel = tv(num(nightStrength()) + "%", 14, p.mut, true);
        wrow.addView(nightWarmthLabel);
        warmth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                prefs.edit().putInt("night_strength", progress).apply();
                if (nightWarmthLabel != null)
                    nightWarmthLabel.setText(num(progress) + "%");
                applyNightLive(); // live preview on the page below
                markActivity();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        panel.addView(wrow);
        panel.addView(spacer(8));

        // brightness row (all formats)
        LinearLayout brow = row();
        brow.addView(tv("☀ " + t("উজ্জ্বলতা", "Brightness"), 15, p.ink, true));
        SeekBar seek = new SeekBar(this);
        int saved = prefs.getInt("brightness_slider", -1);
        seek.setMax(100);
        seek.setProgress(saved >= 0 ? saved : 80);
        LinearLayout.LayoutParams sp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.weight = 1; sp.leftMargin = dp(8); sp.rightMargin = dp(8);
        brow.addView(seek, sp);
        brightnessLabel = tv(saved >= 0 ? num(saved) + "%" : t("সিস্টেম", "System"),
                14, p.mut, true);
        brow.addView(brightnessLabel);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                prefs.edit().putInt("brightness_slider", progress).apply();
                applyBrightness(true);
                if (brightnessLabel != null)
                    brightnessLabel.setText(num(progress) + "%");
                markActivity();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        panel.addView(brow);
        TextView reset = tv(t("সিস্টেমের আলোতে ফিরুন", "Use system brightness"),
                13, p.acc, true);
        reset.setPadding(0, dp(6), 0, dp(2));
        reset.setOnClickListener(v -> {
            prefs.edit().remove("brightness_slider").apply();
            applyBrightness(true);
            if (brightnessLabel != null)
                brightnessLabel.setText(t("সিস্টেম", "System"));
            markActivity();
        });
        panel.addView(reset);

        // mode + auto rows: text books auto-scroll; PDF/CBZ page mode
        // = auto page-turn (v1.12), scroll mode = auto-scroll (v1.14)
        panel.addView(spacer(8));
        if (readerBook != null && isTextType(readerBook.type)) {
            readerModePageBtn = null;
            readerModeScrollBtn = null;
            autoPageBtn = null;
            autoPageIntervalLabel = null;
            addAutoScrollRow(panel, p);
        } else {
            // পাতা মোড / স্ক্রল মোড toggle (remembered, default page)
            LinearLayout mrow = row();
            readerModePageBtn = pillButton(t("পাতা মোড", "Page mode"),
                    !scrollMode(), v -> setReaderScrollMode(false));
            mrow.addView(readerModePageBtn, lp(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams)
                    readerModePageBtn.getLayoutParams()).weight = 1;
            View mgap = new View(this);
            mrow.addView(mgap, lp(dp(10), 1));
            readerModeScrollBtn = pillButton(t("স্ক্রল মোড", "Scroll mode"),
                    scrollMode(), v -> setReaderScrollMode(true));
            mrow.addView(readerModeScrollBtn, lp(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams)
                    readerModeScrollBtn.getLayoutParams()).weight = 1;
            panel.addView(mrow);
            panel.addView(spacer(8));
            if (scrollMode()) {
                autoPageBtn = null;
                autoPageIntervalLabel = null;
                addAutoScrollRow(panel, p);
            } else {
                autoScrollBtn = null;
                autoSpeedLabel = null;
                addAutoPageRow(panel, p);
            }
        }
        return panel;
    }

    /** অটো-স্ক্রল row: text books and PDF/CBZ scroll mode (v1.14). */
    private void addAutoScrollRow(LinearLayout panel, Pal p) {
        LinearLayout arow = row();
        autoScrollBtn = pillButton(autoScrolling
                ? t("অটো-স্ক্রল বন্ধ", "Stop auto-scroll")
                : t("অটো-স্ক্রল চালু", "Start auto-scroll"), autoScrolling,
                v -> { if (autoScrolling) stopAutoScroll(); else startAutoScroll(); });
        arow.addView(autoScrollBtn);
        TextView slower = tv("−", 22, p.ink, true);
        slower.setPadding(dp(16), dp(6), dp(10), dp(6));
        slower.setOnClickListener(v -> changeAutoSpeed(-1));
        arow.addView(slower);
        autoSpeedLabel = tv(t("গতি ", "Speed ")
                + num(ReaderTools.clampSpeed(
                        prefs.getInt("autoscroll_speed", ReaderTools.SPEED_DEFAULT))),
                15, p.ink, true);
        arow.addView(autoSpeedLabel);
        TextView faster = tv("+", 22, p.ink, true);
        faster.setPadding(dp(10), dp(6), dp(6), dp(6));
        faster.setOnClickListener(v -> changeAutoSpeed(1));
        arow.addView(faster);
        panel.addView(arow);
        panel.addView(tv(t("স্ক্রিনে ছুঁলেই অটো-স্ক্রল থেমে যাবে।",
                "Touching the screen pauses auto-scroll."), 13, p.mut, false));
    }

    /** অটো পাতা বদল row: PDF/CBZ page mode only (v1.12). */
    private void addAutoPageRow(LinearLayout panel, Pal p) {
        LinearLayout prow = row();
        prow.addView(tv("⏱ " + t("অটো পাতা বদল", "Auto page turn"),
                15, p.ink, true));
        View pspacer = new View(this);
        prow.addView(pspacer, lp(0, 1));
        ((LinearLayout.LayoutParams) pspacer.getLayoutParams()).weight = 1;
        autoPageBtn = pillButton(autoPageTurning
                ? t("বন্ধ", "Off") : t("চালু", "On"), autoPageTurning,
                v -> { if (autoPageTurning) stopAutoPageTurn();
                       else startAutoPageTurn(); });
        prow.addView(autoPageBtn);
        panel.addView(prow);
        LinearLayout irow = row();
        irow.setGravity(Gravity.CENTER);
        TextView slower = tv("−", 24, p.ink, true);
        slower.setMinWidth(dp(48));
        slower.setMinHeight(dp(48));
        slower.setGravity(Gravity.CENTER);
        slower.setContentDescription(t("সময় কমাও", "Shorter interval"));
        slower.setOnClickListener(v -> changeAutoPageInterval(-1));
        irow.addView(slower);
        autoPageIntervalLabel = tv(autoPageIntervalText(), 15, p.ink, true);
        irow.addView(autoPageIntervalLabel);
        TextView faster = tv("+", 24, p.ink, true);
        faster.setMinWidth(dp(48));
        faster.setMinHeight(dp(48));
        faster.setGravity(Gravity.CENTER);
        faster.setContentDescription(t("সময় বাড়াও", "Longer interval"));
        faster.setOnClickListener(v -> changeAutoPageInterval(1));
        irow.addView(faster);
        panel.addView(irow);
        panel.addView(tv(t("স্ক্রিনে ছুঁলেই থেমে যাবে। শেষ পাতায় নিজে বন্ধ হবে।",
                "Touching the screen stops it. It stops by itself "
                        + "on the last page."), 13, p.mut, false));
    }

    private void changeAutoSpeed(int delta) {
        int next = ReaderTools.clampSpeed(
                prefs.getInt("autoscroll_speed", ReaderTools.SPEED_DEFAULT) + delta);
        prefs.edit().putInt("autoscroll_speed", next).apply();
        if (autoSpeedLabel != null)
            autoSpeedLabel.setText(t("গতি ", "Speed ") + num(next));
        markActivity();
    }

    private final Runnable autoTick = new Runnable() {
        @Override public void run() {
            if (!autoScrolling || readerScroll == null) return;
            long now = System.currentTimeMillis();
            long tickMs = Math.max(1, Math.min(200, now - autoLastTickMs));
            autoLastTickMs = now;
            int max = Math.max(0, readerContentHeight() - readerScroll.getHeight());
            if (readerScroll.getScrollY() >= max) {
                stopAutoScroll();
                saveReaderProgress();
                return;
            }
            double[] step = ReaderTools.autoStep(
                    prefs.getInt("autoscroll_speed", ReaderTools.SPEED_DEFAULT),
                    tickMs, getResources().getDisplayMetrics().density, autoRemainder);
            autoRemainder = step[1];
            if (step[0] >= 1)
                readerScroll.scrollBy(0, (int) step[0]);
            ui.postDelayed(this, 50);
        }
    };

    void startAutoScroll() {
        // text books always; PDF/CBZ only in scroll mode (v1.14)
        if (readerScroll == null || readerBook == null
                || !(isTextType(readerBook.type)
                        || (isPagedType(readerBook.type) && scrollMode()))) return;
        autoScrolling = true;
        autoRemainder = 0;
        autoLastTickMs = System.currentTimeMillis();
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (autoScrollBtn != null)
            autoScrollBtn.setText(t("অটো-স্ক্রল বন্ধ", "Stop auto-scroll"));
        markActivity();
        ui.removeCallbacks(autoTick);
        ui.postDelayed(autoTick, 50);
    }

    void stopAutoScroll() {
        if (!autoScrolling) return;
        autoScrolling = false;
        ui.removeCallbacks(autoTick);
        if (!autoPageTurning) getWindow().clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (autoScrollBtn != null)
            autoScrollBtn.setText(t("অটো-স্ক্রল চালু", "Start auto-scroll"));
        if (screen == SCREEN_READER) saveReaderProgress();
    }

    // ---- অটো পাতা বদল / auto page-turn (v1.12, PDF/CBZ) ----
    private boolean isPagedType(String type) {
        return "pdf".equals(type) || "cbz".equals(type);
    }

    int autoPageIntervalSec() {
        return ReaderTools.clampPageInterval(prefs.getInt(
                "autopage_interval_sec", ReaderTools.PAGE_INTERVAL_DEFAULT));
    }

    private String autoPageIntervalText() {
        return t("প্রতি ", "Every ") + num(autoPageIntervalSec())
                + t(" সেকেন্ডে", " sec");
    }

    private void refreshAutoPageBtn() {
        if (autoPageBtn != null)
            autoPageBtn.setText(autoPageTurning
                    ? t("বন্ধ", "Off") : t("চালু", "On"));
    }

    /** −/+ in the panel: remembered; while running the new interval
     *  counts from now, so the change is predictable. */
    void changeAutoPageInterval(int deltaSteps) {
        int next = ReaderTools.stepPageInterval(
                autoPageIntervalSec(), deltaSteps);
        prefs.edit().putInt("autopage_interval_sec", next).apply();
        if (autoPageIntervalLabel != null)
            autoPageIntervalLabel.setText(autoPageIntervalText());
        markActivity();
        if (autoPageTurning) {
            autoPageDeadlineMs = SystemClock.uptimeMillis() + next * 1000L;
            ui.removeCallbacks(autoPageTick);
            ui.postDelayed(autoPageTick, next * 1000L);
            refreshCountdown(); // resets to the new interval at once
            scheduleCountdownTick();
        }
    }

    /** Seconds left until the next auto turn (ceil, so it shows the
     *  full interval at start and ১ in the last second). */
    int autoPageRemainingSec() {
        if (!autoPageTurning) return 0;
        long leftMs = autoPageDeadlineMs - SystemClock.uptimeMillis();
        return (int) Math.max(0, (leftMs + 999) / 1000);
    }

    /** Show/hide + update the plain countdown number (BN numerals
     *  in BN mode via num()). Hidden whenever not running. */
    void refreshCountdown() {
        if (autoPageCountdown == null) return;
        if (!autoPageTurning) {
            autoPageCountdown.setVisibility(View.GONE);
            return;
        }
        autoPageCountdown.setText(num(autoPageRemainingSec()));
        autoPageCountdown.setContentDescription(
                t("পরের পাতা ", "Next page in ")
                        + num(autoPageRemainingSec())
                        + t(" সেকেন্ডে", " seconds"));
        autoPageCountdown.setVisibility(View.VISIBLE);
    }

    private void scheduleCountdownTick() {
        ui.removeCallbacks(autoPageCountTick);
        if (autoPageTurning) ui.postDelayed(autoPageCountTick, 1000);
    }

    private final Runnable autoPageCountTick = new Runnable() {
        @Override public void run() {
            if (!autoPageTurning) return;
            refreshCountdown();
            ui.postDelayed(this, 1000);
        }
    };

    private final Runnable autoPageTick = new Runnable() {
        @Override public void run() {
            if (!autoPageTurning) return;
            if (screen != SCREEN_READER || readerBook == null
                    || !isPagedType(readerBook.type) || scrollMode()) {
                stopAutoPageTurn();
                return;
            }
            if (!ReaderTools.hasNextPage(readerBook.page,
                    readerBook.pageCount)) {
                stopAutoPageTurn();
                return;
            }
            pendingPageAnimDir = 1; // same slide-in as swipe/tap
            turnPage(1); // saves position, counts stats page
            if (!ReaderTools.hasNextPage(readerBook.page,
                    readerBook.pageCount)) {
                stopAutoPageTurn(); // countdown hides with it
                toast(t("শেষ পাতা — অটো পাতা বদল বন্ধ হলো।",
                        "Last page — auto page turn stopped."));
                return;
            }
            autoPageDeadlineMs = SystemClock.uptimeMillis()
                    + autoPageIntervalSec() * 1000L;
            refreshCountdown(); // back to the full interval
            scheduleCountdownTick();
            ui.postDelayed(this, autoPageIntervalSec() * 1000L);
        }
    };

    void startAutoPageTurn() {
        // page mode only; scroll mode uses auto-scroll instead
        if (readerBook == null || !isPagedType(readerBook.type)
                || scrollMode()) return;
        if (readerBook.pageCount > 0 && !ReaderTools.hasNextPage(
                readerBook.page, readerBook.pageCount)) {
            toast(t("শেষ পাতায় আছো — আর পাতা নেই।",
                    "You are on the last page — no more pages."));
            refreshAutoPageBtn();
            return;
        }
        autoPageTurning = true;
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshAutoPageBtn();
        markActivity();
        autoPageDeadlineMs = SystemClock.uptimeMillis()
                + autoPageIntervalSec() * 1000L;
        refreshCountdown();
        scheduleCountdownTick();
        ui.removeCallbacks(autoPageTick);
        ui.postDelayed(autoPageTick, autoPageIntervalSec() * 1000L);
    }

    void stopAutoPageTurn() {
        if (!autoPageTurning) return;
        autoPageTurning = false;
        ui.removeCallbacks(autoPageTick);
        ui.removeCallbacks(autoPageCountTick);
        refreshCountdown(); // hides the number
        if (!autoScrolling) getWindow().clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshAutoPageBtn();
        if (screen == SCREEN_READER) saveReaderProgress();
    }

    // ---- reading stats storage ----
    private java.util.Map<String, long[]> statsMap() {
        return Stats.parse(prefs.getString("reading_stats", ""));
    }

    private void addStats(long seconds, long pages) {
        java.util.Map<String, long[]> map = statsMap();
        Stats.add(map, Stats.dayKey(System.currentTimeMillis(),
                java.util.TimeZone.getDefault()), seconds, pages);
        prefs.edit().putString("reading_stats", Stats.serialize(map)).apply();
    }

    /** Every 5s: count reading time only while reader is foreground and
     *  recently touched (or auto-scrolling) — overnight open book caps out. */
    private final Runnable statsTick = new Runnable() {
        @Override public void run() {
            if (screen == SCREEN_READER && Stats.tickCounts(foreground,
                    System.currentTimeMillis() - lastActivityMs,
                    autoScrolling || autoPageTurning)) {
                addStats(5, 0);
            }
            if (foreground) ui.postDelayed(this, 5000);
        }
    };

    /** Bengali numerals in BN mode, plain digits in EN. */
    private String num(long n) {
        String s = String.valueOf(n);
        if (en()) return s;
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray())
            sb.append(c >= '0' && c <= '9' ? (char) ('০' + (c - '0')) : c);
        return sb.toString();
    }

    private String fmtDuration(long seconds) {
        if (seconds < 60) return num(seconds) + t(" সেকেন্ড", " sec");
        long mins = seconds / 60;
        if (mins < 60) return num(mins) + t(" মিনিট", " min");
        long h = mins / 60, m = mins % 60;
        return num(h) + t(" ঘণ্টা ", " hr ") + num(m) + t(" মিনিট", " min");
    }

    private View statsCard() {
        Pal p = pal();
        java.util.Map<String, long[]> map = statsMap();
        java.util.TimeZone zone = java.util.TimeZone.getDefault();
        String today = Stats.dayKey(System.currentTimeMillis(), zone);
        LinearLayout c = card();
        c.addView(sectionHead(t("পড়ার হিসাব", "Reading stats"), null));
        c.addView(spacer(10));
        String[][] rows = {
            {t("আজ", "Today"), fmtDuration(Stats.secondsOn(map, today))},
            {t("এই সপ্তাহে (শেষ ৭ দিন)", "This week (last 7 days)"),
                fmtDuration(Stats.weekSeconds(map, today, zone))},
            {t("পাতা পড়েছো", "Pages read"), num(Stats.totalPages(map))},
            {t("টানা পড়া", "Reading streak"),
                num(Stats.streak(map, today, zone)) + t(" দিন", " days")},
        };
        for (String[] rowData : rows) {
            LinearLayout r = row();
            r.setPadding(0, dp(5), 0, dp(5));
            TextView k = tv(rowData[0], 15, p.mut, false);
            r.addView(k, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) k.getLayoutParams()).weight = 1;
            r.addView(tv(rowData[1], 16, p.ink, true));
            c.addView(r);
        }
        c.addView(spacer(6));
        c.addView(tv(t("হিসাব এই সংস্করণ (v1.4) থেকে শুরু হয়েছে।",
                "Counting started with this version (v1.4)."), 12, p.mut, false));
        return c;
    }

    static boolean isTextType(String type) {
        return "epub".equals(type) || "txt".equals(type) || "fb2".equals(type)
                || "html".equals(type) || "docx".equals(type) || "rtf".equals(type)
                || "mobi".equals(type);
    }

    private View readerBody() {
        Pal p = readerPal();
        readerScroll = null;
        readerContent = null;
        readerTextView = null;
        readerTextViews.clear();
        readerImageViews.clear();
        pdfImage = null;
        readerFrame = null;
        autoPageCountdown = null;
        pageScroll = null;
        pageStack = null;
        pageViews.clear();
        recyclePageBitmaps();
        pageTops = null;
        pageHeights = null;
        pendingScrollY = -1;
        renderingPages.clear();
        if (readerBook == null) return new View(this);
        if (isPagedType(readerBook.type) && scrollMode()) {
            // স্ক্রল মোড (v1.14): pages stacked, scroll up to read.
            // No tap zones / swipe turn here; 2s hold copies the
            // page under the finger; touch stops auto-scroll.
            PageScrollView scroll = new PageScrollView(this);
            pageScroll = scroll;
            readerScroll = scroll; // auto-scroll machinery reuses it
            scroll.setFillViewport(true);
            pageStack = column();
            pageStack.setPadding(dp(8), dp(12), dp(8), dp(12));
            readerContent = pageStack;
            scroll.addView(pageStack);
            scroll.setTouchDownListener(() -> {
                markActivity();
                stopAutoScroll(); // touching pauses auto-scroll
            });
            scroll.setHoldListener((x, y) -> {
                if (pageTops == null) return;
                int page = ReaderTools.pageAtY(
                        scroll.getScrollY() + (int) y, pageTops, pageHeights);
                longPressPage(page);
            });
            scroll.setOnScrollChangeListener((v, x, y, ox, oy) ->
                    onPageScrollChanged(y));
            scroll.addOnLayoutChangeListener((v, l, t, r, b,
                    ol, ot, orr, ob) -> applyPendingScroll());
            applyNightLive();
            loadPageBook();
            return scroll;
        }
        if ("pdf".equals(readerBook.type) || "cbz".equals(readerBook.type)) {
            SwipeFrameLayout frame = new SwipeFrameLayout(this);
            frame.setSwipeListener(dir -> turnPageSwipe(dir), dp(56));
            // v1.8: tap left/right side turns the page; copy needs a
            // full 2-second hold (no more slight-press copy popup)
            frame.setTapListener(dir -> turnPageSwipe(dir));
            frame.setHoldListener(() -> longPressPage());
            frame.setTouchDownListener(() -> {
                markActivity();
                boolean wasAutoPageTurning = autoPageTurning;
                stopAutoPageTurn(); // touching the screen stops it
                return wasAutoPageTurning; // that touch turns no page
            });
            readerFrame = frame;
            pdfImage = new ImageView(this);
            pdfImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frame.addView(pdfImage, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            // v1.13: countdown seconds, small plain number at the
            // top-right of the page area, NO background (Krishna's
            // demo), never blocks touches
            autoPageCountdown = tv("", 16, countdownColor(), true);
            autoPageCountdown.setBackground(null);
            autoPageCountdown.setClickable(false);
            autoPageCountdown.setFocusable(false);
            autoPageCountdown.setVisibility(View.GONE);
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.gravity = Gravity.TOP | Gravity.END;
            cp.topMargin = dp(6);
            cp.rightMargin = dp(14);
            frame.addView(autoPageCountdown, cp);
            applyNightLive();
            refreshCountdown();
            loadPageBook();
            return frame;
        }
        SwipeScrollView swipeScroll = new SwipeScrollView(this);
        swipeScroll.setSwipeListener(dir -> swipeTextPage(dir), dp(64));
        // v1.8: tap left/right side = screenful back/forward; copy
        // selection only after a full 2-second hold
        swipeScroll.setTapListener(dir -> swipeTextPage(dir));
        swipeScroll.setTouchDownListener(() -> {
            markActivity();
            boolean wasAutoScrolling = autoScrolling;
            stopAutoScroll(); // touching the screen pauses auto-scroll
            return wasAutoScrolling; // that tap stops scroll, no page turn
        });
        readerScroll = swipeScroll;
        readerScroll.setFillViewport(true);
        readerScroll.setBackgroundColor(nightPageBg());
        readerTextViews.clear();
        readerTextView = readerTextBlock(t("বই খুলছে…", "Opening book…"));
        readerContent = readerTextView;
        readerScroll.addView(readerContent);
        readerScroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            updateReaderProgressLabel();
            countTextPages(y);
        });
        loadTextBook();
        return readerScroll;
    }

    private View readerFooter() {
        Pal p = readerPal();
        LinearLayout r = row();
        r.setPadding(dp(16), dp(8), dp(16), dp(14));
        if (readerBook != null && ("pdf".equals(readerBook.type) || "cbz".equals(readerBook.type))) {
            TextView prev = pillButton(t("‹ আগের পাতা", "‹ Prev"), false,
                    v -> manualTurnPage(-1));
            r.addView(prev);
            pdfPageLabel = tv("", 15, p.mut, true);
            pdfPageLabel.setGravity(Gravity.CENTER);
            r.addView(pdfPageLabel, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) pdfPageLabel.getLayoutParams()).weight = 1;
            r.addView(pillButton(t("পরের পাতা ›", "Next ›"), false,
                    v -> manualTurnPage(1)));
        } else {
            readerProgressView = tv("", 14, p.mut, false);
            r.addView(readerProgressView, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) readerProgressView.getLayoutParams()).weight = 1;
            r.addView(pillButton(t("বুকমার্কগুলো", "Bookmarks"), false, v -> showBookmarks()));
        }
        return r;
    }

    private TextView readerTextBlock(String text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(fontSp());
        v.setTextColor(nightPageInk());
        v.setTypeface(Typeface.SERIF);
        v.setLineSpacing(0, 1.55f);
        v.setPadding(dp(22), dp(10), dp(22), dp(10));
        v.setTextIsSelectable(true);
        applySelectionActions(v);
        readerTextViews.add(v);
        return v;
    }

    private int readerContentHeight() {
        return readerContent == null ? 0 : readerContent.getHeight();
    }

    private void loadTextBook() {
        final Books.Book b = readerBook;
        final File file = Books.bookFile(this, b); // original for reference books
        new Thread(() -> {
            try {
                if ("epub".equals(b.type)) {
                    final List<Extract.Block> blocks = Extract.epubBlocks(file);
                    boolean hasImage = false;
                    for (Extract.Block bl : blocks) if (bl.image != null) hasImage = true;
                    if (hasImage) {
                        ui.post(() -> {
                            if (readerBook != b || readerScroll == null) return;
                            LinearLayout col = column();
                            col.setPadding(0, dp(6), 0, dp(34));
                            readerTextViews.clear();
                            int imgW = getResources().getDisplayMetrics().widthPixels - dp(44);
                            for (Extract.Block bl : blocks) {
                                if (bl.text != null) {
                                    col.addView(readerTextBlock(bl.text));
                                } else if (bl.image != null) {
                                    Bitmap bmp = Covers.decodeDownscaled(bl.image, 1080);
                                    if (bmp == null) continue;
                                    ImageView iv = new ImageView(this);
                                    readerImageViews.add(iv);
                                    iv.setImageBitmap(bmp);
                                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                                    int ih = Math.max(1, (int) ((long) imgW * bmp.getHeight()
                                            / Math.max(1, bmp.getWidth())));
                                    ih = Math.min(ih, dp(560));
                                    LinearLayout.LayoutParams ip = lp(imgW, ih);
                                    ip.leftMargin = dp(22);
                                    ip.topMargin = dp(10);
                                    ip.bottomMargin = dp(10);
                                    col.addView(iv, ip);
                                }
                            }
                            readerContent = col;
                            applyNightLive();
                            readerTextView = readerTextViews.isEmpty() ? null
                                    : readerTextViews.get(0);
                            readerScroll.removeAllViews();
                            readerScroll.addView(col);
                            readerScroll.post(() -> {
                                readerScroll.scrollTo(0, b.scrollY);
                                statsMaxCountedY = b.scrollY;
                                statsBaselinePending = false;
                                updateReaderProgressLabel();
                            });
                        });
                        return;
                    }
                }
                final String text = Extract.bookText(file, b.type);
                ui.post(() -> {
                    if (readerBook != b || readerTextView == null) return;
                    readerTextView.setText(text);
                    readerScroll.post(() -> {
                        readerScroll.scrollTo(0, b.scrollY);
                        statsMaxCountedY = b.scrollY;
                        statsBaselinePending = false;
                        updateReaderProgressLabel();
                    });
                });
            } catch (Extract.Unsupported e) {
                ui.post(() -> {
                    if (readerBook != b) return;
                    readerTextView.setText(t(e.bn, e.en));
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (readerBook != b || readerTextView == null) return;
                    readerTextView.setText(t(
                            "এই বইটা খোলা যায়নি। ফাইলটা নষ্ট হতে পারে, বা এই ধরনের ফাইল এখনো চলবে না।",
                            "This book could not be opened. The file may be damaged, or this kind of file is not supported yet."));
                });
            }
        }).start();
    }

    /** Text books: count whole screenfuls newly read (forward only). */
    private void countTextPages(int y) {
        if (readerScroll == null) return;
        if (statsBaselinePending) {
            statsBaselinePending = false;
            statsMaxCountedY = y;
            return;
        }
        int crossed = Stats.screenfulsCrossed(statsMaxCountedY, y,
                readerScroll.getHeight());
        if (y > statsMaxCountedY) statsMaxCountedY = y;
        if (crossed > 0) addStats(0, crossed);
    }

    private void updateReaderProgressLabel() {
        if (readerProgressView == null || readerScroll == null || readerContent == null) return;
        int max = Math.max(1, readerContentHeight() - readerScroll.getHeight());
        int pct = (int) Math.round(100.0 * Math.min(1.0,
                (double) readerScroll.getScrollY() / max));
        readerProgressView.setText(t("পড়া হয়েছে ", "Read ") + pct + "%");
    }

    private void saveReaderProgress() {
        if (readerBook == null || screen != SCREEN_READER) return;
        if (isTextType(readerBook.type) && readerScroll != null && readerContent != null
                && readerContentHeight() > 0) {
            readerBook.scrollY = readerScroll.getScrollY();
            int max = Math.max(1, readerContentHeight() - readerScroll.getHeight());
            readerBook.progress = Math.max(0, Math.min(1,
                    (double) readerScroll.getScrollY() / max));
        } else if (("pdf".equals(readerBook.type) || "cbz".equals(readerBook.type))
                && readerBook.pageCount > 0) {
            readerBook.progress = readerBook.pageCount <= 1 ? 1
                    : (double) readerBook.page / (readerBook.pageCount - 1);
            // scroll mode: remember how far into the page he was
            if (scrollMode() && pageScroll != null && pageTops != null
                    && readerBook.page >= 0
                    && readerBook.page < pageTops.length) {
                readerBook.pageOffset = ReaderTools.offsetFraction(
                        pageScroll.getScrollY(),
                        pageTops[readerBook.page],
                        pageHeights[readerBook.page]);
            }
        }
        Books.save(this, books);
    }

    // ---- PDF / CBZ page reader ----
    private List<String> cbzPages;
    private void loadPageBook() {
        final Books.Book b = readerBook;
        final int gen = ++readerLoadGen;
        final File file = Books.bookFile(this, b); // original for reference books
        new Thread(() -> {
            try {
                int aspectW = 1, aspectH = 1; // current page, for stack sizing
                if ("pdf".equals(b.type)) {
                    ParcelFileDescriptor fd = ParcelFileDescriptor.open(
                            file, ParcelFileDescriptor.MODE_READ_ONLY);
                    PdfRenderer renderer = new PdfRenderer(fd);
                    synchronized (MainActivity.this) {
                        pdfFd = fd;
                        pdfRenderer = renderer;
                        b.pageCount = renderer.getPageCount();
                        int cur = Math.max(0, Math.min(b.page, b.pageCount - 1));
                        PdfRenderer.Page page = renderer.openPage(cur);
                        aspectW = Math.max(1, page.getWidth());
                        aspectH = Math.max(1, page.getHeight());
                        page.close();
                    }
                } else {
                    cbzPages = Extract.cbzPageNames(file);
                    b.pageCount = cbzPages.size();
                    if (b.pageCount == 0) throw new Exception("empty cbz");
                    int cur = Math.max(0, Math.min(b.page, b.pageCount - 1));
                    byte[] bytes = Extract.cbzPageBytesRandom(
                            file, cbzPages.get(cur));
                    android.graphics.BitmapFactory.Options bounds =
                            new android.graphics.BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    android.graphics.BitmapFactory.decodeByteArray(
                            bytes, 0, bytes.length, bounds);
                    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                        aspectW = bounds.outWidth;
                        aspectH = bounds.outHeight;
                    }
                }
                if (b.page < 0) b.page = 0;
                if (b.page >= b.pageCount) b.page = Math.max(0, b.pageCount - 1);
                final int aw = aspectW, ah = aspectH;
                ui.post(() -> {
                    if (readerBook != b || gen != readerLoadGen) return;
                    if (scrollMode() && pageScroll != null)
                        buildPageStack(b, aw, ah);
                    else
                        renderPage();
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (readerBook != b || gen != readerLoadGen) return;
                    errorDialog("এই বইটা খোলা যায়নি। ফাইলটা নষ্ট হতে পারে।",
                            "This book could not be opened. The file may be damaged.");
                    show(prevScreen);
                });
            }
        }).start();
    }

    /** Scroll mode: one placeholder per page (uniform aspect from
     *  the current page, corrected per page as it renders), small
     *  gap between pages. Only nearby pages ever get bitmaps. */
    private void buildPageStack(Books.Book b, int aspectW, int aspectH) {
        if (pageStack == null || pageScroll == null) return;
        pageStack.removeAllViews();
        pageViews.clear();
        renderingPages.clear();
        int count = Math.max(0, b.pageCount);
        pageBitmaps = new Bitmap[count];
        pageTops = new int[count];
        pageHeights = new int[count];
        pageViewWidth = Math.max(200,
                getResources().getDisplayMetrics().widthPixels - dp(16));
        pageGapPx = dp(12);
        int h = ReaderTools.pageHeightForWidth(aspectW, aspectH, pageViewWidth);
        int top = dp(12); // stack top padding
        for (int i = 0; i < count; i++) {
            pageHeights[i] = h;
            pageTops[i] = top;
            top += h + pageGapPx;
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            iv.setBackgroundColor(nightOn()
                    ? NightMode.pageBg(nightStrength()) : 0xFFFFFFFF);
            iv.setColorFilter(pageNightFilter());
            iv.setContentDescription(t("পাতা ", "Page ") + (i + 1));
            LinearLayout.LayoutParams ip = lp(pageViewWidth, h);
            if (i > 0) ip.topMargin = pageGapPx;
            pageStack.addView(iv, ip);
            pageViews.add(iv);
        }
        lastStatsPage = b.page; // restoring position counts nothing
        updatePageLabel();
        int target = count == 0 ? 0 : pageTops[b.page]
                + Math.round(b.pageOffset * pageHeights[b.page]);
        pendingScrollY = Math.max(0, target);
        pageScroll.post(this::applyPendingScroll);
        saveReaderProgressSoon();
    }

    /** Apply the restored scroll position once layout has a height. */
    private void applyPendingScroll() {
        if (pendingScrollY < 0 || pageScroll == null || pageStack == null)
            return;
        if (pageScroll.getHeight() <= 0 || pageStack.getHeight() <= 0)
            return; // layout listener will call again
        int max = Math.max(0, pageStack.getHeight() - pageScroll.getHeight());
        int y = Math.min(pendingScrollY, max);
        pendingScrollY = -1;
        pageScroll.scrollTo(0, y);
        onPageScrollChanged(y);
    }

    private void updatePageLabel() {
        if (pdfPageLabel != null && readerBook != null) {
            pdfPageLabel.setText(t("পাতা ", "Page ")
                    + (readerBook.page + 1) + " / " + readerBook.pageCount);
        }
    }

    /** Scroll mode tracking: current page = mostly visible page;
     *  label, stats (forward pages), progress and the render
     *  window all follow it. */
    private void onPageScrollChanged(int y) {
        if (pageScroll == null || pageTops == null || readerBook == null)
            return;
        markActivity();
        int page = ReaderTools.mostlyVisiblePage(
                y, Math.max(1, pageScroll.getHeight()), pageTops, pageHeights);
        if (page != readerBook.page) {
            readerBook.page = page;
            updatePageLabel();
            if (page > lastStatsPage) addStats(0, page - lastStatsPage);
            lastStatsPage = page;
        }
        renderScrollWindow();
        ui.removeCallbacks(saveProgressDebounced);
        ui.postDelayed(saveProgressDebounced, 600);
    }

    /** Render pages touching the viewport ±1; recycle the rest, so
     *  a long book holds only a few page bitmaps at a time. */
    private void renderScrollWindow() {
        if (pageScroll == null || pageTops == null || readerBook == null)
            return;
        int[] range = ReaderTools.renderRange(pageScroll.getScrollY(),
                Math.max(1, pageScroll.getHeight()), pageTops, pageHeights, 1);
        for (int i = 0; i < pageViews.size(); i++) {
            if (i >= range[0] && i <= range[1]) {
                if (pageBitmaps[i] == null && !renderingPages.contains(i))
                    renderScrollPage(i);
            } else if (pageBitmaps[i] != null) {
                pageViews.get(i).setImageBitmap(null);
                pageBitmaps[i].recycle();
                pageBitmaps[i] = null;
            }
        }
    }

    private void renderScrollPage(final int index) {
        final Books.Book b = readerBook;
        final int gen = readerLoadGen;
        final int width = pageViewWidth;
        renderingPages.add(index);
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                if ("pdf".equals(b.type)) {
                    synchronized (MainActivity.this) {
                        if (pdfRenderer == null || index >= pdfRenderer.getPageCount())
                            throw new Exception("no renderer");
                        PdfRenderer.Page page = pdfRenderer.openPage(index);
                        int h = ReaderTools.pageHeightForWidth(
                                page.getWidth(), page.getHeight(), width);
                        bmp = Bitmap.createBitmap(width, h,
                                Bitmap.Config.RGB_565);
                        bmp.eraseColor(0xFFFFFFFF);
                        page.render(bmp, null, null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        page.close();
                    }
                } else {
                    byte[] bytes = Extract.cbzPageBytesRandom(
                            Books.bookFile(this, b), cbzPages.get(index));
                    bmp = decodePageBitmap(bytes, width);
                    if (bmp == null) throw new Exception("bad image");
                }
            } catch (Exception e) {
                if (bmp != null) { bmp.recycle(); bmp = null; }
            }
            final Bitmap showBmp = bmp;
            ui.post(() -> {
                renderingPages.remove(index);
                boolean stale = readerBook != b || gen != readerLoadGen
                        || pageScroll == null || pageTops == null
                        || index >= pageViews.size();
                if (stale) {
                    if (showBmp != null) showBmp.recycle();
                    return;
                }
                if (showBmp == null) return; // blank placeholder stays
                int[] range = ReaderTools.renderRange(
                        pageScroll.getScrollY(),
                        Math.max(1, pageScroll.getHeight()),
                        pageTops, pageHeights, 1);
                if (index < range[0] || index > range[1]) {
                    showBmp.recycle(); // scrolled away meanwhile
                    return;
                }
                if (pageBitmaps[index] != null) pageBitmaps[index].recycle();
                pageBitmaps[index] = showBmp;
                ImageView iv = pageViews.get(index);
                iv.setImageBitmap(showBmp);
                // correct the placeholder height if this page's real
                // aspect differs, keeping the reading position anchored
                int realH = ReaderTools.pageHeightForWidth(
                        showBmp.getWidth(), showBmp.getHeight(), width);
                int delta = realH - pageHeights[index];
                if (Math.abs(delta) > dp(2)) {
                    pageHeights[index] = realH;
                    for (int i = index + 1; i < pageTops.length; i++)
                        pageTops[i] += delta;
                    iv.getLayoutParams().height = realH;
                    iv.requestLayout();
                    if (pageTops[index] < pageScroll.getScrollY())
                        pageScroll.scrollBy(0, delta);
                }
            });
        }).start();
    }

    /** CBZ page decoded near view width, RGB_565 to stay light. */
    private Bitmap decodePageBitmap(byte[] bytes, int width) {
        android.graphics.BitmapFactory.Options bounds =
                new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeByteArray(
                bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / (sample * 2) >= width) sample *= 2;
        android.graphics.BitmapFactory.Options opts =
                new android.graphics.BitmapFactory.Options();
        opts.inSampleSize = sample;
        opts.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(
                bytes, 0, bytes.length, opts);
        if (bmp == null) return null;
        if (bmp.getWidth() != width) {
            int h = ReaderTools.pageHeightForWidth(
                    bmp.getWidth(), bmp.getHeight(), width);
            Bitmap scaled = Bitmap.createScaledBitmap(bmp, width, h, true);
            if (scaled != bmp) bmp.recycle();
            bmp = scaled;
        }
        return bmp;
    }

    /** Scroll mode: go to a page (footer buttons, bookmarks). */
    private void goToScrollPage(int page, float offset, boolean smooth) {
        if (pageScroll == null || pageTops == null || pageTops.length == 0)
            return;
        int target = Math.max(0, Math.min(page, pageTops.length - 1));
        lastStatsPage = target; // a jump is not pages read
        int y = pageTops[target]
                + Math.round(offset * pageHeights[target]);
        if (smooth) pageScroll.smoothScrollTo(0, y);
        else pageScroll.scrollTo(0, y);
        onPageScrollChanged(pageScroll.getScrollY());
    }

    private void renderPage() {
        if (readerBook == null || pdfImage == null) return;
        final Books.Book b = readerBook;
        if (pdfPageLabel != null) {
            pdfPageLabel.setText(t("পাতা ", "Page ") + (b.page + 1) + " / " + b.pageCount);
        }
        new Thread(() -> {
            try {
                Bitmap bmp;
                if ("pdf".equals(b.type)) {
                    if (pdfRenderer == null) return;
                    synchronized (this) {
                        PdfRenderer.Page page = pdfRenderer.openPage(b.page);
                        int w = Math.max(600, getResources().getDisplayMetrics().widthPixels);
                        int h = (int) ((long) w * page.getHeight() / Math.max(1, page.getWidth()));
                        bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                        bmp.eraseColor(0xFFFFFFFF);
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        page.close();
                    }
                } else {
                    byte[] bytes = Extract.cbzPageBytes(
                            Books.bookFile(this, b), cbzPages.get(b.page));
                    bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp == null) throw new Exception("bad image");
                }
                final Bitmap showBmp = bmp;
                ui.post(() -> {
                    if (readerBook != b || pdfImage == null) return;
                    pdfImage.setImageBitmap(showBmp);
                    if (pendingPageAnimDir != 0) {
                        // gentle slide-in from the swipe side
                        pdfImage.setTranslationX(pendingPageAnimDir > 0 ? dp(56) : -dp(56));
                        pdfImage.setAlpha(0.35f);
                        pdfImage.animate().translationX(0).alpha(1f).setDuration(240).start();
                        pendingPageAnimDir = 0;
                    }
                });
            } catch (Exception e) {
                ui.post(() -> toast(t("এই পাতাটা দেখানো যায়নি।", "This page could not be shown.")));
            }
        }).start();
        saveReaderProgressSoon();
    }

    private void saveReaderProgressSoon() {
        ui.postDelayed(this::saveReaderProgress, 300);
    }

    private void turnPage(int delta) {
        if (readerBook == null || readerBook.pageCount == 0) return;
        int next = Swipe.clampPage(readerBook.page, delta, readerBook.pageCount);
        if (next == readerBook.page) return;
        readerBook.page = next;
        markActivity();
        if (delta > 0) addStats(0, 1); // pages read: forward turns only
        renderPage();
    }

    /** Prev/Next button: while an auto mode runs, the first tap
     *  only stops it (no page turn from that same touch). In scroll
     *  mode the button smooth-scrolls to the neighbouring page. */
    private void manualTurnPage(int delta) {
        if (scrollMode() && pageScroll != null) {
            if (autoScrolling) {
                stopAutoScroll();
                toast(t("অটো-স্ক্রল বন্ধ হলো।", "Auto-scroll stopped."));
                return;
            }
            if (readerBook != null) {
                int target = readerBook.page + delta;
                if (delta > 0 && target < readerBook.pageCount)
                    addStats(0, 1); // forward button = a page read
                goToScrollPage(target, 0f, true);
            }
            markActivity();
            return;
        }
        if (autoPageTurning) {
            stopAutoPageTurn();
            toast(t("অটো পাতা বদল বন্ধ হলো।", "Auto page turn stopped."));
            return;
        }
        turnPage(delta);
    }

    /** Swipe left (+1) = next page, swipe right (-1) = previous page. */
    private void turnPageSwipe(int dir) {
        if (readerBook == null || readerBook.pageCount == 0) return;
        int next = Swipe.clampPage(readerBook.page, dir, readerBook.pageCount);
        if (next == readerBook.page) {
            // first/last page: small nudge, no wrap, no crash
            if (pdfImage != null) {
                pdfImage.animate().translationX(dir > 0 ? -dp(22) : dp(22))
                        .setDuration(110)
                        .withEndAction(() -> {
                            if (pdfImage != null)
                                pdfImage.animate().translationX(0).setDuration(140).start();
                        }).start();
            }
            return;
        }
        pendingPageAnimDir = dir;
        turnPage(dir);
    }

    /** Text reader: swipe/tap scrolls one screenful down (+1) or up (-1). */
    private void swipeTextPage(int dir) {
        markActivity();
        for (TextView v : readerTextViews) {
            if (v.getText() instanceof android.text.Spannable)
                android.text.Selection.removeSelection(
                        (android.text.Spannable) v.getText());
        }
        if (readerScroll == null) return;
        int amount = (int) (readerScroll.getHeight() * 0.9f);
        if (amount <= 0) return;
        final ScrollView sv = readerScroll;
        int max = Math.max(0, readerContentHeight() - sv.getHeight());
        int from = sv.getScrollY();
        int to = Math.max(0, Math.min(max, from + dir * amount));
        if (to == from) return;
        android.animation.ValueAnimator anim =
                android.animation.ValueAnimator.ofInt(from, to);
        anim.setDuration(280);
        anim.addUpdateListener(a -> sv.scrollTo(0, (Integer) a.getAnimatedValue()));
        anim.start();
        ui.postDelayed(this::saveReaderProgress, 500);
    }

    // ---- copy / share selection (v1.3) ----
    /** Yellow highlight + কপি করুন / শেয়ার popup on long-press selection. */
    private void applySelectionActions(TextView v) {
        v.setHighlightColor(0x8CFFD54F);
        v.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback() {
            @Override public boolean onCreateActionMode(
                    android.view.ActionMode mode, android.view.Menu menu) {
                menu.clear();
                menu.add(0, 1, 0, t("কপি করুন", "Copy"));
                menu.add(0, 2, 1, t("শেয়ার", "Share"));
                return true;
            }
            @Override public boolean onPrepareActionMode(
                    android.view.ActionMode mode, android.view.Menu menu) {
                return false;
            }
            @Override public boolean onActionItemClicked(
                    android.view.ActionMode mode, android.view.MenuItem item) {
                String selected = selectedText(v);
                if (selected.isEmpty()) return false;
                if (item.getItemId() == 1) copyText(selected);
                else if (item.getItemId() == 2) shareText(selected);
                else return false;
                mode.finish();
                return true;
            }
            @Override public void onDestroyActionMode(android.view.ActionMode mode) {}
        });
    }

    private String selectedText(TextView v) {
        int a = v.getSelectionStart(), b = v.getSelectionEnd();
        if (a < 0 || b < 0 || a == b || v.getText() == null) return "";
        int from = Math.min(a, b), to = Math.max(a, b);
        to = Math.min(to, v.getText().length());
        return v.getText().subSequence(from, to).toString();
    }

    private void copyText(String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(
                android.content.ClipData.newPlainText("PathokBondhu", text));
        toast(t("কপি হয়েছে", "Copied"));
    }

    private void shareText(String text) {
        String title = readerBook == null ? "পাঠকবন্ধু" : readerBook.title;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, title);
        send.putExtra(Intent.EXTRA_TEXT, text + "\n\n— " + title);
        startActivity(Intent.createChooser(send, t("শেয়ার", "Share")));
    }

    /** Long-press on PDF/CBZ page: copy/share the page's text layer. */
    private void longPressPage() {
        if (readerBook != null) longPressPage(readerBook.page);
    }

    /** Scroll mode hold: the page under the finger, not just current. */
    private void longPressPage(int pageIndex) {
        if (readerBook == null) return;
        if ("cbz".equals(readerBook.type)) {
            toast(t("ছবির বই থেকে লেখা কপি করা যায় না",
                    "Text can't be copied from a picture book"));
            return;
        }
        if (!"pdf".equals(readerBook.type)) return;
        final Books.Book b = readerBook;
        final int page = Math.max(0, Math.min(pageIndex, b.pageCount - 1));
        toast(t("পাতার লেখা খুঁজছি…", "Looking for page text…"));
        new Thread(() -> {
            String text = PdfText.extractPageText(
                    Books.bookFile(this, b), page);
            ui.post(() -> {
                if (readerBook != b) return;
                if (text == null) {
                    toast(t("এই PDF থেকে লেখা কপি করা যাচ্ছে না",
                            "Text can't be copied from this PDF"));
                    return;
                }
                showPageTextDialog(text, page);
            });
        }).start();
    }

    private void showPageTextDialog(String text, int page) {
        Pal p = pal();
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(17);
        tv.setTextColor(p.ink);
        tv.setTypeface(Typeface.SERIF);
        tv.setLineSpacing(0, 1.5f);
        tv.setPadding(dp(22), dp(14), dp(22), dp(14));
        tv.setTextIsSelectable(true);
        applySelectionActions(tv);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle(t("পাতা ", "Page ") + (page + 1)
                        + t("-এর লেখা", " text"))
                .setView(scroll)
                .setPositiveButton(t("কপি করুন", "Copy"), (d, w) -> {
                    String sel = selectedText(tv);
                    copyText(sel.isEmpty() ? text : sel);
                })
                .setNeutralButton(t("শেয়ার", "Share"), (d, w) -> {
                    String sel = selectedText(tv);
                    shareText(sel.isEmpty() ? text : sel);
                })
                .setNegativeButton(t("বন্ধ", "Close"), null)
                .show();
    }

    private void recyclePageBitmaps() {
        if (pageBitmaps != null) {
            for (int i = 0; i < pageBitmaps.length; i++) {
                if (pageBitmaps[i] != null) {
                    pageBitmaps[i].recycle();
                    pageBitmaps[i] = null;
                }
            }
        }
        pageBitmaps = null;
    }

    /** Synchronized with page renders, which hold the same lock
     *  while a PdfRenderer page is open. */
    private synchronized void closePdf() {
        recyclePageBitmaps();
        try { if (pdfRenderer != null) pdfRenderer.close(); } catch (Exception ignored) {}
        try { if (pdfFd != null) pdfFd.close(); } catch (Exception ignored) {}
        pdfRenderer = null;
        pdfFd = null;
        cbzPages = null;
    }

    // ---- bookmarks ----
    private void addBookmark() {
        if (readerBook == null) return;
        int pos;
        String label;
        if ("pdf".equals(readerBook.type) || "cbz".equals(readerBook.type)) {
            pos = readerBook.page;
            label = t("পাতা ", "Page ") + (pos + 1);
        } else {
            pos = readerScroll == null ? 0 : readerScroll.getScrollY();
            int max = readerContent == null ? 1
                    : Math.max(1, readerContentHeight() - readerScroll.getHeight());
            label = Math.round(100.0 * Math.min(1.0, (double) pos / max)) + "%";
        }
        readerBook.bookmarks.add(new int[]{pos});
        readerBook.bookmarkLabels.add(label);
        Books.save(this, books);
        toast(t("বুকমার্ক রাখা হয়েছে: ", "Bookmark saved: ") + label);
    }

    private void showBookmarks() {
        if (readerBook == null) return;
        if (readerBook.bookmarks.isEmpty()) {
            toast(t("এখনো বুকমার্ক নেই। উপরের ⚑ চাপ দিয়ে রাখো।",
                    "No bookmarks yet. Tap ⚑ above to add one."));
            return;
        }
        String[] labels = readerBook.bookmarkLabels.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle(t("বুকমার্কগুলো", "Bookmarks"))
                .setItems(labels, (d, which) -> {
                    int pos = readerBook.bookmarks.get(which)[0];
                    if ("pdf".equals(readerBook.type) || "cbz".equals(readerBook.type)) {
                        readerBook.page = Math.max(0, Math.min(pos, readerBook.pageCount - 1));
                        readerBook.pageOffset = 0;
                        if (scrollMode() && pageScroll != null)
                            goToScrollPage(readerBook.page, 0f, false);
                        else
                            renderPage();
                    } else if (readerScroll != null) {
                        readerScroll.post(() -> readerScroll.scrollTo(0, pos));
                    }
                })
                .setNegativeButton(t("বন্ধ", "Close"), null)
                .show();
    }

    // ---------- update ----------
    private void checkUpdate(final boolean manual) {
        new Thread(() -> {
            UpdateCheck.Result result = UpdateCheck.checkDetailed(Version.NAME);
            ui.post(() -> {
                if (result.newer != null) {
                    new AlertDialog.Builder(this)
                            .setTitle(t("নতুন আপডেট আছে", "Update available"))
                            .setMessage(t("পাঠকবন্ধু " + result.newer.version
                                            + " এসেছে। এখনই নামিয়ে ইনস্টল করবে?",
                                    "PathokBondhu " + result.newer.version
                                            + " is available. Download and install now?"))
                            .setNegativeButton(t("পরে", "Later"), null)
                            .setPositiveButton(t("আপডেট করো", "Update"),
                                    (d, w) -> downloadUpdate(result.newer.apkUrl))
                            .show();
                } else if (manual) {
                    toast(result.reached
                            ? t("তুমি সর্বশেষ সংস্করণেই আছো (" + Version.NAME + ")।",
                                "You are on the latest version (" + Version.NAME + ").")
                            : t("আপডেট দেখা যায়নি। ইন্টারনেট চেক করে আবার চেষ্টা করো।",
                                "Could not check for updates. Check internet and try again."));
                }
            });
        }).start();
    }

    private void downloadUpdate(String apkUrl) {
        progressDialog(t("আপডেট নামছে…", "Downloading update…"), null);
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "PathokBondhu/" + Version.NAME);
                if (conn.getResponseCode() != 200) throw new Exception("http");
                File dest = ApkProvider.updateFile(this);
                try (InputStream in = conn.getInputStream();
                     OutputStream out = new FileOutputStream(dest)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                conn.disconnect();
                ui.post(() -> {
                    dismissProgress();
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(ApkProvider.updateUri(),
                            "application/vnd.android.package-archive");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(i); }
                    catch (Exception e) {
                        errorDialog("ইনস্টল শুরু করা যায়নি।", "Could not start install.");
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    dismissProgress();
                    errorDialog("আপডেট নামানো যায়নি। ইন্টারনেট চেক করে আবার চেষ্টা করো।",
                            "Update download failed. Check internet and try again.");
                });
            }
        }).start();
    }
}
