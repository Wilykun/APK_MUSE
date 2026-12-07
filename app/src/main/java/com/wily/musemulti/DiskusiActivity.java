package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;

/**
 * DiskusiActivity — Ruangan Diskusi v3.7 (port DiskusiActivity.kt
 * seed949/muse-multi-hp, HANYA 5 panel Muse — tanpa panel Claude).
 *
 * Satu ruangan, lima panel (profil Muse 1..5 yang login terpisah):
 * tiap panel satu tab, satu bar input bersama di bawah, tombol
 * "Kirim ke semua", alur "Minta dikoreksi", dan Mode Estafet
 * (AI saling menanggapi berantai). Panel bisa diganti namanya
 * (tekan lama tab) + diberi peran.
 *
 * ISOLASI — SATU PROSES PER PANEL: lima panel login ke situs yang
 * sama (muse.ai), dan cookie WebView dipakai bersama dalam satu
 * proses — lima panel dalam satu proses berarti satu login yang
 * sama. Jadi tiap panel adalah subclass Activity sendiri di
 * prosesnya sendiri (:space1..:space5, lihat manifest) dengan
 * folder data WebView sendiri. Pindah tab = startActivity ke
 * Activity panel tujuan dengan FLAG_ACTIVITY_REORDER_TO_FRONT.
 *
 * Komunikasi antar-panel lewat broadcast EKSPLISIT (setPackage,
 * aksi DISKUSI_CMD / DISKUSI_RES): perintah "send" / "read" /
 * "generating" + seq unik, jawaban dibalas lewat broadcast dengan
 * seq yang sama. Kalau proses panel tujuan sudah dimatikan sistem,
 * perintah tidak berbalas → timeout jujur ("timeout") — tidak
 * pernah pura-pura terkirim. Buka lagi tab panel itu dan panel
 * hidup lagi (login tersimpan di cookie).
 *
 * Keluar ruangan (Back tanpa history WebView): broadcast
 * DISKUSI_EXIT → SEMUA instance panel finish → kembali ke
 * dashboard.
 *
 * KEJUJURAN (ditampilkan juga di UI ruangan):
 *  - "Kirim" = mengetik pesan pengguna sendiri ke kotak input
 *    panel itu lewat JS lalu menekan tombol kirim — hanya atas
 *    ketukan pengguna, hanya pesan pengguna sendiri.
 *  - "Selesai menjawab" = HEURISTIK (teks jawaban stabil + tidak
 *    ada tombol Stop), bukan sinyal resmi situs.
 *  - Relay/Review meneruskan TEKS jawaban panel sebagai input
 *    panel berikut.
 *  - Panel HANYA untuk chat teks. Tidak ada upload file / izin
 *    kamera-mik seperti BrowserActivity.
 *  - Adapter JS FRAGILE (DOM situs bisa berubah). Kalau tombol
 *    kirim tidak bekerja di satu panel, ketik manual di panel itu.
 *
 * Mode (model SantuyBosque/AI-Office — HANYA modelnya, kodenya
 * Rust/TypeScript dan TIDAK dipakai; protokol native AI-Office
 * TIDAK diimplementasi):
 *  - PARALEL: satu pesan ke semua panel terpilih, tiap jawaban
 *    kembali sebagai kartu sendiri (Antri/Mengirim/Menjawab/
 *    Selesai/Gagal).
 *  - REVIEW ("Minta dikoreksi"): panel menjawab berurutan dan
 *    meninjau draf panel lain, diakhiri kesimpulan yang bisa
 *    disematkan ke konteks bersama.
 *  - RELAY (estafet): panel pertama menjawab, jawabannya
 *    diteruskan ke panel berikut dengan awalan, maks 3 ronde.
 *  - @mentions (@nama / @semua) memilih panel yang menjawab;
 *    mention dibuang sebelum dikirim.
 *  - Konteks bersama (maks 8000 karakter) + peran per panel
 *    disisipkan ke tiap kiriman.
 *
 * v3.8 (7 Des 2026, bukti HP Wily ~13:12 WIB + video 38 detik
 * ~13:15 WIB):
 *  - PEMANASAN PANEL: kirim ke panel yang prosesnya dimatikan
 *    sistem TIDAK LAGI gagal langsung — panel dipanaskan dulu
 *    otomatis (ping -> cek siap -> bangunkan activity bila mati
 *    -> tunggu sampai kotak input terlihat, maks 20 detik) dengan
 *    status "Menyiapkan…"; Gagal baru sesudah batas lewat dengan
 *    alasan benar ("not-ready"). Berlaku untuk kirim paralel,
 *    COBA LAGI, koreksi, dan estafet; poll jawaban yang kehilangan
 *    panel di tengah jalan mencoba pemanasan sekali sebelum gagal.
 *  - TEMA WEB: panel WebView memakai WebDarkMode (mesin yang SAMA
 *    dengan BrowserActivity v2.2 — string JS tidak diduplikasi) —
 *    SYSTEM ikut sistem, MALAM gelap, SIANG terang.
 *  - DIALOG: semua dialog pilihan memakai DialogTheme (tema
 *    dialog Material yang sesuai + recolor sesudah layout) — label
 *    radio "gelap-di-atas-gelap" teratasi.
 *  - Chip panel: baris bisa digeser, nama lengkap, panel belum
 *    login berlabel BELUM LOGIN dan TIDAK dikirimi diam-diam.
 *  - Kartu hasil: daftar vertikal lebar penuh — nama + status
 *    tidak terpotong di 390px.
 *  - Komposer dikosongkan sesudah kirim; KIRIM kosong memindah
 *    draf dari kotak chat panel ke kolom diskusi (bukan menegur).
 *  - Koreksi: baca jawaban dipanaskan dulu + diulang 2x sebelum
 *    gagal.
 */
public class DiskusiActivity extends Activity {

    /** Awalan pesan koreksi (alur "Minta dikoreksi"). */
    private static final String CORRECTION_PREFIX =
            "Koreksi jawaban berikut ini, beri masukan dan perbaiki kalau ada yang salah:";

    /** Awalan tiap giliran estafet. */
    private static final String RELAY_PREFIX = "Lanjutkan / tanggapi jawaban ini:";

    // ============ IPC antar-proses panel (broadcast eksplisit) ============
    static final String ACTION_CMD = "com.wily.musemulti.DISKUSI_CMD";
    static final String ACTION_RES = "com.wily.musemulti.DISKUSI_RES";
    static final String ACTION_NAMES = "com.wily.musemulti.DISKUSI_NAMES";
    static final String ACTION_EXIT = "com.wily.musemulti.DISKUSI_EXIT";
    static final String ACTION_RELAY_STATE = "com.wily.musemulti.DISKUSI_RELAY_STATE";

    private static final String CMD_SEND = "send";
    private static final String CMD_READ = "read";
    private static final String CMD_GENERATING = "generating";
    /** v3.8: "ping" -> jawab "pong" (tanpa WebView — proses hidup). */
    private static final String CMD_PING = "ping";
    /** v3.8: "ready" -> jawab "ready" (kotak input chat terlihat) /
     *  "not-ready" (halaman belum dimuat / belum login). */
    private static final String CMD_READY = "ready";

    private static final String EXTRA_TARGET = "target";
    private static final String EXTRA_FROM = "from";
    private static final String EXTRA_SEQ = "seq";
    private static final String EXTRA_CMD = "cmd";
    private static final String EXTRA_TEXT = "text";
    private static final String EXTRA_RESULT = "result";
    private static final String EXTRA_RUNNING = "running";

    /** Activity per panel, seurutan dengan index panel 0..4. */
    private static Class<? extends DiskusiActivity> activityClassFor(int index) {
        switch (index) {
            case 0: return DiskusiPanel1.class;
            case 1: return DiskusiPanel2.class;
            case 2: return DiskusiPanel3.class;
            case 3: return DiskusiPanel4.class;
            default: return DiskusiPanel5.class;
        }
    }

    /**
     * Buka ruangan: luncurkan panel yang profilnya ada (urutan
     * terbalik supaya panel 1 berakhir di atas) — semua proses +
     * WebView mulai jalan supaya "Kirim ke semua" langsung bisa
     * ke semua panel.
     */
    public static void launchRoom(Context ctx) {
        int count = MainActivity.getProfileCount(ctx);
        int n = Math.min(count, DiskusiLogic.MAX_PANELS);
        for (int i = n - 1; i >= 0; i--) {
            Intent it = new Intent(ctx, activityClassFor(i));
            it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            ctx.startActivity(it);
        }
    }

    // ---------- Tema (palet SAMA seperti ProxyActivity) ----------

    private int BG;
    private int CARD;
    private int CARD2;
    private int BORDER;
    private int GREEN;
    private int GREEN_DARK;
    private int GREEN_DEEP;
    private int TEXT;
    private int MUTED;
    private int RED;
    private int AMBER;
    private int BLUE;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(MainActivity.wrapNightContext(newBase));
    }

    private boolean isDarkTheme() {
        return ProfileStats.resolveDark(themeMode(),
                MainActivity.isSystemDark(this));
    }

    private String themeMode() {
        return MainActivity.settingsPrefs(this)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private void resolveTheme() {
        if (isDarkTheme()) {
            BG = 0xFF0B1210;
            CARD = 0xCC121E19; CARD2 = 0xCC0F1A15;
            BORDER = 0xFF2A4A3A; GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            GREEN_DEEP = 0xFF0F2A1E; TEXT = 0xFFEAFFF3; MUTED = 0xFFA9C6B4;
            RED = 0xFFF87171; AMBER = 0xFFFBBF24; BLUE = 0xFF60A5FA;
        } else {
            BG = 0xFFF2F5F2;
            CARD = 0xCCFFFFFF; CARD2 = 0xCCE8EFEA;
            BORDER = 0xFFC8D8CE; GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            GREEN_DEEP = 0xFFDCFCE7; TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            RED = 0xFFDC2626; AMBER = 0xFFD97706; BLUE = 0xFF2563EB;
        }
    }

    // ---------- State ----------

    /** Index panel yang ditampilkan instance ini (0..4). Diisi
     *  subclass — JANGAN pernah membuat instance DiskusiActivity
     *  langsung (tidak ada di manifest). */
    protected int panelIndex = 0;

    /** Profil id panel ini = panelIndex + 1. */
    protected int profileId() {
        return panelIndex + 1;
    }

    private WebView panelWebView;
    /** v3.8: penerapan tema gelap/terang ke panel WebView (mesin
     *  yang sama dengan BrowserActivity — lihat WebDarkMode). */
    private WebDarkMode webDarkMode;
    private FrameLayout webContainer;
    private ProgressBar progressBar;
    private Button[] tabButtons;
    private EditText inputText;
    private Button btnSendAll;
    private Button btnCorrect;
    private Button btnRelay;
    private Button btnStop;
    private Button btnContext;
    private LinearLayout resultsColumn;
    private ScrollView resultsScroll;
    private boolean resultsVisible = false;

    private int profileCount = 1;

    /** v3.7: generasi daftar profil saat panel ini dibuat (-1 =
     *  belum diisi). Berubah = id profil bergeser -> panel menutup
     *  sendiri di onResume. */
    private int createdGeneration = -1;

    /** Hasil per panel (index -> hasil terakhir). */
    private static final class PanelResult {
        int status = DiskusiLogic.STATUS_QUEUE;
        String preview = "";
        String fullAnswer = "";
        String failReason = "";
        String lastSentText = "";
    }

    private HashMap<Integer, PanelResult> results =
            new HashMap<Integer, PanelResult>();

    /** Poll jawaban per panel (index -> state poll). */
    private static final class PanelPoll {
        String baseline = "";
        boolean baselineSet = false;
        String lastSnapshot = "";
        int stableCount = 0;
        int pollCount = 0;
        long startMs = 0L;
        Runnable runnable;
        boolean active = false;
        /** v3.8: pemanasan sudah dicoba sekali saat panel hilang
         *  di tengah poll — jangan bangunkan berulang-ulang. */
        boolean warmupTried = false;
    }

    private HashMap<Integer, PanelPoll> polls =
            new HashMap<Integer, PanelPoll>();

    // ---------- IPC ----------

    private long cmdSeq = System.currentTimeMillis();
    private Handler ipcHandler = new Handler(Looper.getMainLooper());

    private static final class PendingCmd {
        Runnable timeoutRunnable;
        ResultCallback onResult;
    }

    private interface ResultCallback {
        void onResult(String result);
    }

    private interface BoolCallback {
        void onResult(boolean value);
    }

    private HashMap<Long, PendingCmd> pendingCmds =
            new HashMap<Long, PendingCmd>();
    private BroadcastReceiver ipcReceiver;

    // ---------- Estafet ----------

    private static final int RELAY_IDLE = 0;
    private static final int RELAY_RUNNING = 1;
    private int relayState = RELAY_IDLE;
    private Handler relayHandler = new Handler(Looper.getMainLooper());
    private ArrayList<Integer> relayOrder = new ArrayList<Integer>();
    private int relayRounds = 2;
    private int relayTurnIndex = 0;
    private int relayTotalTurns = 0;
    private String relayPrevAnswer = "";
    private long relayTurnStartMs = 0L;
    private int relayPollCount = 0;
    private int relayStableCount = 0;
    private String relayBaseline = "";
    private boolean relayBaselineSet = false;
    private String relayLastSnapshot = "";
    private ArrayList<String[]> transcript = new ArrayList<String[]>();
    private Runnable relayPollRunnable;
    /** v3.8: pemanasan sudah dicoba sekali saat panel estafet
     *  hilang di tengah giliran (lihat pollRelayAnswer). */
    private boolean relayWarmupTried = false;

    private Handler uiHandler = new Handler(Looper.getMainLooper());

    /** v3.8: Handler pemanasan panel (poll ping / cek siap). */
    private Handler warmupHandler = new Handler(Looper.getMainLooper());

    /** v3.8: callback pemanasan panel selesai. */
    private interface ReadyCallback {
        void onReady(boolean ready);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Nama tampil panel — nama ubahan, atau nama profil. */
    protected String displayName(int index) {
        String def = MainActivity.getProfileName(
                this, index + 1);
        return DiskusiState.panelName(this, index, def);
    }

    /** Nama semua panel (untuk @mentions). */
    private String[] allPanelNames() {
        String[] names = new String[profileCount];
        for (int i = 0; i < names.length; i++) {
            names[i] = displayName(i);
        }
        return names;
    }

    /** v3.8: true bila panel [index] LOGIN — sinyal definitif v1.5
     *  (flag halaman DAN cookie penanda login, lihat
     *  LoginStatus.isProfileLoggedIn). Dipakai untuk: label BELUM
     *  LOGIN di chip, menyaring target kirim, menonaktifkan chip
     *  estafet panel yang belum login. */
    private boolean isPanelLoggedIn(int index) {
        if (index < 0 || index >= profileCount) return false;
        try {
            SharedPreferences pr = MainActivity.profilePrefs(
                    this, index + 1);
            return LoginStatus.isProfileLoggedIn(
                    pr.getString(MainActivity.KEY_COOKIES, ""),
                    pr.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED,
                            false));
        } catch (Exception ignored) {
            return false;
        }
    }

    /** v3.8: index panel yang LOGIN (untuk dialog koreksi). */
    private ArrayList<Integer> loggedInIndices() {
        ArrayList<Integer> out = new ArrayList<Integer>();
        for (int i = 0; i < profileCount; i++) {
            if (isPanelLoggedIn(i)) out.add(i);
        }
        return out;
    }

    /** v3.8: label chip panel — nama lengkap + baris kedua
     *  "BELUM LOGIN" (kecil, amber) bila panel belum login, supaya
     *  keadaannya jelas dan namanya tidak ambigu ("Akun Mu..." redup
     *  tanpa label — bukti video HP Wily 7 Des 2026). */
    private CharSequence chipLabel(int index) {
        String name = displayName(index);
        if (isPanelLoggedIn(index) || index >= profileCount) {
            return name;
        }
        String label = "BELUM LOGIN";
        android.text.SpannableString ss =
                new android.text.SpannableString(name + "\n" + label);
        int start = name.length() + 1;
        ss.setSpan(new android.text.style.RelativeSizeSpan(0.7f),
                start, ss.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new android.text.style.ForegroundColorSpan(AMBER),
                start, ss.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return ss;
    }

    private PanelResult resultFor(int index) {
        PanelResult r = results.get(index);
        if (r == null) {
            r = new PanelResult();
            results.put(index, r);
        }
        return r;
    }

    // ================= Siklus hidup =================

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();

        if (!MuseMultiApp.isIsolationSupported()
                || MuseMultiApp.isolationFailed) {
            AlertDialog isoDlg = DialogTheme.builder(this, isDarkTheme())
                    .setTitle("Isolasi tidak didukung")
                    .setMessage("HP ini tidak mendukung isolasi Ruangan Diskusi "
                            + "(butuh Android 9+). Ruangan tidak dibuka supaya sesi "
                            + "akun tidak bocor ke panel lain.")
                    .setPositiveButton("OK",
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    finish();
                                }
                            })
                    .setCancelable(false)
                    .show();
            DialogTheme.theme(isoDlg, BG, TEXT, GREEN, AMBER);
            return;
        }

        // Gerbang kunci — sebelum WebView dibuat (sama seperti
        // BrowserActivity).
        if (checkLock()) return;

        // v3.7: generasi daftar profil saat panel ini dibuat (lihat
        // onResume — bila berubah, panel menutup sendiri).
        createdGeneration = getSharedPreferences(
                MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                .getInt(MainActivity.KEY_PROFILE_GEN, 0);

        profileCount = Math.min(MainActivity.getProfileCount(this),
                DiskusiLogic.MAX_PANELS);
        if (profileCount < 1) profileCount = 1;

        buildUi();
        registerIpcReceiver();

        // Instance ini HANYA membuat WebView panelnya sendiri —
        // panel lain hidup di prosesnya masing-masing.
        final WebView wv = createPanelWebView();
        panelWebView = wv;
        webContainer.addView(wv);
        // v3.4: terapkan proxy profil ini dulu, lalu muat.
        ProxyApply.applyForProfile(this, profileId(), new Runnable() {
            @Override
            public void run() {
                try {
                    wv.loadUrl(MainActivity.HOME_URL);
                } catch (Exception ignored) {
                }
            }
        });
        refreshTabs();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        if (checkLock()) return;
        LockStore.touchSession(this);
        // v3.7: daftar profil berubah saat dijeda (hapus profil, id
        // bergeser) -> tutup panel ini, jangan kirim ke profil yang
        // salah.
        int gen = getSharedPreferences(MainActivity.PREF_SETTINGS,
                MODE_PRIVATE).getInt(MainActivity.KEY_PROFILE_GEN, 0);
        if (createdGeneration >= 0 && gen != createdGeneration) {
            Toast.makeText(this,
                    "Daftar profil berubah — Ruangan Diskusi ditutup "
                            + "supaya panel tidak tertukar.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (tabButtons != null) refreshTabs();
        // v3.8: tema web ikut tema aplikasi (SYSTEM/MALAM/SIANG) —
        // terapkan ulang tiap kembali ke ruangan.
        if (webDarkMode != null) webDarkMode.apply();
    }

    @Override
    protected void onPause() {
        // v3.8: hentikan guard tema web saat dijeda (hemat baterai;
        // dinyalakan lagi di onResume/apply).
        if (webDarkMode != null) webDarkMode.cancel();
        LockStore.touchSession(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopRelayInternal();
        if (ipcReceiver != null) {
            try {
                unregisterReceiver(ipcReceiver);
            } catch (Exception ignored) {
            }
            ipcReceiver = null;
        }
        // v3.8: hentikan guard tema web sebelum WebView dihancurkan.
        if (webDarkMode != null) webDarkMode.cancel();
        if (panelWebView != null) {
            try {
                if (webContainer != null) {
                    webContainer.removeView(panelWebView);
                }
                panelWebView.destroy();
            } catch (Exception ignored) {
            }
            panelWebView = null;
        }
        super.onDestroy();
    }

    /** Gerbang kunci — True = instance ini ditutup. */
    private boolean checkLock() {
        if (LockStore.needsLock(this)) {
            Intent it = new Intent(this, LockActivity.class);
            it.putExtra(LockActivity.EXTRA_TARGET,
                    LockActivity.TARGET_DISKUSI);
            startActivity(it);
            finish();
            return true;
        }
        LockStore.touchSession(this);
        return false;
    }

    // ================= UI =================

    private GradientDrawable cardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), BORDER);
        d.setCornerRadius(dp(8));
        return d;
    }

    private GradientDrawable chipBg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor((color & 0x00FFFFFF) | 0x26000000);
        d.setStroke(dp(1), color);
        d.setCornerRadius(dp(8));
        return d;
    }

    private GradientDrawable outlineBtnBg(int borderColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), borderColor);
        d.setCornerRadius(0);
        return d;
    }

    private GradientDrawable primaryBtnBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GREEN);
        d.setStroke(dp(2), GREEN_DARK);
        d.setCornerRadius(0);
        return d;
    }

    private void styleButton(Button b, int textColor) {
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // Baris judul: ikon + "RUANGAN DISKUSI" + tombol tutup.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(10), dp(12), dp(6));
        android.widget.ImageView ic =
                new android.widget.ImageView(this);
        ic.setImageResource(R.drawable.ic_group);
        ic.setColorFilter(GREEN);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                dp(24), dp(24));
        icLp.setMargins(0, 0, dp(8), 0);
        ic.setLayoutParams(icLp);
        header.addView(ic);
        TextView title = new TextView(this);
        title.setText("RUANGAN DISKUSI");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(16);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.06f);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleLp);
        header.addView(title);
        ImageButton closeBtn = new ImageButton(this);
        closeBtn.setImageResource(R.drawable.ic_back);
        closeBtn.setColorFilter(GREEN);
        closeBtn.setBackground(outlineBtnBg(BORDER));
        closeBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        closeBtn.setContentDescription("Keluar ruangan");
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                dp(40), dp(40));
        closeBtn.setLayoutParams(closeLp);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        header.addView(closeBtn);
        root.addView(header);

        TextView hint = new TextView(this);
        hint.setText("Satu pesan ke semua panel — tiap panel menjawab "
                + "dengan akunnya sendiri. @nama / @semua memilih panel.");
        hint.setTypeface(Typeface.MONOSPACE);
        hint.setTextSize(11);
        hint.setTextColor(MUTED);
        hint.setPadding(dp(12), 0, dp(12), dp(6));
        root.addView(hint);

        // Strip tab (5 panel) — v3.8: baris BISA DIGESER
        // (HorizontalScrollView) dengan chip lebar isi, supaya nama
        // panel tampil LENGKAP ("Hintolge...", "akunbar..." di v3.7
        // karena 5 chip dipaksa sama lebar di 390px). Chip 2 baris:
        // nama + "BELUM LOGIN" bila panel belum login (chipLabel).
        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setPadding(dp(12), 0, dp(12), dp(6));
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabButtons = new Button[DiskusiLogic.MAX_PANELS];
        for (int i = 0; i < DiskusiLogic.MAX_PANELS; i++) {
            final int index = i;
            Button b = new Button(this);
            b.setTextSize(11);
            b.setSingleLine(false);
            b.setMaxLines(2);
            b.setGravity(Gravity.CENTER);
            styleButton(b, TEXT);
            b.setMinWidth(dp(72));
            b.setMaxWidth(dp(170));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            if (i > 0) lp.setMargins(dp(4), 0, 0, 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchToPanel(index);
                }
            });
            b.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showRenameDialog(index);
                    return true;
                }
            });
            tabButtons[i] = b;
            tabRow.addView(b);
        }
        tabScroll.addView(tabRow);
        root.addView(tabScroll);

        // Wadah WebView panel ini + progress.
        FrameLayout frame = new FrameLayout(this);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1f);
        frame.setLayoutParams(frameLp);
        webContainer = new FrameLayout(this);
        frame.addView(webContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        progressBar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        FrameLayout.LayoutParams pbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        pbLp.gravity = Gravity.TOP;
        progressBar.setLayoutParams(pbLp);
        progressBar.setVisibility(View.GONE);
        frame.addView(progressBar);
        root.addView(frame);

        // Strip hasil per panel (muncul sesudah kirim pertama) —
        // v3.8: DAFTAR VERTIKAL lebar penuh (bukan lagi gulir
        // horizontal kartu 132dp) — nama + status + alasan gagal
        // tidak lagi terpotong di tepi 390px; tinggi dibatasi 220dp
        // (lihat rebuildResultsStrip) supaya WebView tetap kebagian
        // ruang.
        resultsScroll = new ScrollView(this);
        resultsScroll.setVerticalScrollBarEnabled(false);
        resultsScroll.setVisibility(View.GONE);
        resultsScroll.setPadding(dp(12), dp(6), dp(12), 0);
        resultsColumn = new LinearLayout(this);
        resultsColumn.setOrientation(LinearLayout.VERTICAL);
        resultsScroll.addView(resultsColumn);
        root.addView(resultsScroll);

        // Baris input + tombol kirim.
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(dp(12), dp(8), dp(12), dp(6));
        inputText = new EditText(this);
        inputText.setHint("Tulis pesan untuk diskusi… (@nama / @semua)");
        inputText.setHintTextColor(MUTED);
        inputText.setTypeface(Typeface.MONOSPACE);
        inputText.setTextSize(13);
        inputText.setTextColor(TEXT);
        inputText.setBackground(cardBg());
        inputText.setPadding(dp(10), dp(10), dp(10), dp(10));
        inputText.setMaxLines(4);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inLp.setMargins(0, 0, dp(8), 0);
        inputText.setLayoutParams(inLp);
        composer.addView(inputText);
        Button sendBtn = new Button(this);
        sendBtn.setText("KIRIM");
        sendBtn.setTextSize(13);
        sendBtn.setBackground(primaryBtnBg());
        styleButton(sendBtn, 0xFF052E16);
        sendBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        sendBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendToAll();
            }
        });
        btnSendAll = sendBtn;
        composer.addView(sendBtn);
        root.addView(composer);

        // Baris mode: KOREKSI / ESTAFET / KONTEKS / STOP.
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        modes.setPadding(dp(12), 0, dp(12), dp(10));
        btnCorrect = modeButton("MINTA DIKOREKSI", BLUE);
        btnCorrect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCorrectionDialog();
            }
        });
        modes.addView(btnCorrect);
        btnRelay = modeButton("ESTAFET", GREEN);
        btnRelay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRelayDialog();
            }
        });
        modes.addView(btnRelay);
        btnContext = modeButton("KONTEKS", GREEN);
        btnContext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showContextDialog();
            }
        });
        modes.addView(btnContext);
        btnStop = modeButton("STOP", RED);
        btnStop.setVisibility(View.GONE);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopRelay("Dihentikan manual.");
            }
        });
        modes.addView(btnStop);
        root.addView(modes);

        setContentView(root);
    }

    private Button modeButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(11);
        b.setBackground(outlineBtnBg(color));
        styleButton(b, color);
        b.setPadding(dp(8), dp(10), dp(8), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), 0, dp(4), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private WebView createPanelWebView() {
        WebView wv = new WebView(this);
        wv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        wv.setBackgroundColor(BG);
        WebSettings st = wv.getSettings();
        st.setJavaScriptEnabled(true);
        st.setDomStorageEnabled(true);
        try {
            String defUa = WebSettings.getDefaultUserAgent(this);
            st.setUserAgentString(ProfileStats.chromeUserAgent(defUa));
        } catch (Exception ignored) {
        }
        // v3.8: TEMA WEB — mesin yang SAMA dengan BrowserActivity
        // (WebDarkMode): SYSTEM ikut sistem, MALAM gelap, SIANG
        // terang. Terapkan saat halaman selesai dimuat + tiap kembali
        // (onResume); batalkan guard saat halaman mulai dimuat /
        // dijeda / dihancurkan.
        webDarkMode = new WebDarkMode(wv, new WebDarkMode.DarkCheck() {
            @Override
            public boolean isDark() {
                return isDarkTheme();
            }
        });
        webDarkMode.apply();
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url,
                    android.graphics.Bitmap favicon) {
                if (webDarkMode != null) webDarkMode.cancel();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                if (webDarkMode != null) webDarkMode.apply();
            }

            @Override
            public boolean onRenderProcessGone(WebView view,
                    RenderProcessGoneDetail detail) {
                Toast.makeText(DiskusiActivity.this,
                        "Panel " + displayName(panelIndex)
                                + " crash — muat ulang dari tabnya. Login aman.",
                        Toast.LENGTH_LONG).show();
                return true;
            }
        });
        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(
                        newProgress < 100 ? View.VISIBLE : View.GONE);
            }
        });
        return wv;
    }

    /** Sorot tab instance ini + perbarui semua label tab. v3.8:
     *  chip terpilih = hijau; chip panel belum login = nama MUTED +
     *  baris "BELUM LOGIN" amber (chipLabel) — keadaan terbaca di
     *  KEDUA tema (dulu "bug gelap pas milih": teks tidak terbaca
     *  saat dipilih). */
    private void refreshTabs() {
        for (int i = 0; i < tabButtons.length; i++) {
            Button b = tabButtons[i];
            b.setText(chipLabel(i));
            boolean exists = i < profileCount;
            boolean selected = i == panelIndex;
            boolean logged = isPanelLoggedIn(i);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(selected ? GREEN_DEEP : CARD);
            bg.setStroke(dp(2), selected ? GREEN : BORDER);
            bg.setCornerRadius(dp(8));
            b.setBackground(bg);
            b.setTextColor(selected ? GREEN
                    : (logged ? TEXT : MUTED));
            b.setEnabled(exists);
            b.setAlpha(exists ? 1f : 0.35f);
        }
    }

    /** Pindah ke panel lain: bawa Activity panel itu ke depan. */
    private void switchToPanel(int index) {
        if (index == panelIndex || index >= profileCount) return;
        Intent it = new Intent(this, activityClassFor(index));
        it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(it);
    }

    /** Tekan lama tab → ganti nama + peran panel. */
    private void showRenameDialog(final int index) {
        if (index >= profileCount) return;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        final EditText nameInput = new EditText(this);
        nameInput.setText(displayName(index));
        nameInput.setSelection(nameInput.getText().length());
        nameInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(24)});
        nameInput.setHint("Nama panel");
        nameInput.setTextColor(TEXT);
        root.addView(nameInput);
        final EditText roleInput = new EditText(this);
        roleInput.setText(DiskusiState.panelRole(this, index));
        roleInput.setHint("Peran panel ini (mis. kritikus, perangkum) — kosong = tanpa peran");
        roleInput.setTextColor(TEXT);
        roleInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(500)});
        LinearLayout.LayoutParams roleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        roleLp.setMargins(0, dp(12), 0, 0);
        roleInput.setLayoutParams(roleLp);
        root.addView(roleInput);
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Panel " + displayName(index))
                .setView(root)
                .setPositiveButton("Simpan",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                String name = nameInput.getText()
                                        .toString().trim();
                                if (name.isEmpty()) {
                                    Toast.makeText(DiskusiActivity.this,
                                            "Nama tidak boleh kosong.",
                                            Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                if (DiskusiState.setPanelName(
                                        DiskusiActivity.this, index, name)) {
                                    DiskusiState.setPanelRole(
                                            DiskusiActivity.this, index,
                                            roleInput.getText().toString());
                                    refreshTabs();
                                    sendBroadcast(new Intent(ACTION_NAMES)
                                            .setPackage(getPackageName()));
                                } else {
                                    Toast.makeText(DiskusiActivity.this,
                                            "Nama panel gagal disimpan.",
                                            Toast.LENGTH_LONG).show();
                                }
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    /** Dialog konteks bersama + kesimpulan yang disematkan. */
    private void showContextDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView info = new TextView(this);
        info.setText("Konteks ini disisipkan ke SETIAP kiriman di ruangan "
                + "(maks 8000 karakter). Dipakai untuk latar, aturan, atau "
                + "data yang harus diketahui semua panel.");
        info.setTypeface(Typeface.MONOSPACE);
        info.setTextSize(12);
        info.setTextColor(MUTED);
        root.addView(info);
        final EditText ctxInput = new EditText(this);
        ctxInput.setText(DiskusiState.sharedContext(this));
        ctxInput.setHint("Konteks bersama…");
        ctxInput.setTextColor(TEXT);
        ctxInput.setMinLines(4);
        ctxInput.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(
                        DiskusiLogic.MAX_CONTEXT_CHARS)});
        LinearLayout.LayoutParams ctxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ctxLp.setMargins(0, dp(10), 0, 0);
        ctxInput.setLayoutParams(ctxLp);
        root.addView(ctxInput);
        String pinned = DiskusiState.pinnedConclusion(this);
        if (!pinned.isEmpty()) {
            TextView pinLabel = new TextView(this);
            pinLabel.setText("KESIMPULAN YANG DISEMATKAN:");
            pinLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            pinLabel.setTextSize(12);
            pinLabel.setTextColor(AMBER);
            pinLabel.setPadding(0, dp(12), 0, dp(4));
            root.addView(pinLabel);
            TextView pinText = new TextView(this);
            pinText.setText(DiskusiLogic.preview(pinned));
            pinText.setTypeface(Typeface.MONOSPACE);
            pinText.setTextSize(12);
            pinText.setTextColor(TEXT);
            root.addView(pinText);
        }
        AlertDialog.Builder b = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Konteks bersama")
                .setView(root)
                .setPositiveButton("Simpan",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                DiskusiState.setSharedContext(
                                        DiskusiActivity.this,
                                        ctxInput.getText().toString());
                                Toast.makeText(DiskusiActivity.this,
                                        "Konteks bersama disimpan.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .setNegativeButton("Batal", null);
        if (!pinned.isEmpty()) {
            b.setNeutralButton("Hapus kesimpulan",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dlg, int w) {
                            DiskusiState.clearPinnedConclusion(
                                    DiskusiActivity.this);
                            Toast.makeText(DiskusiActivity.this,
                                    "Kesimpulan yang disematkan dihapus.",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
        }
        DialogTheme.theme(b.show(), BG, TEXT, GREEN, AMBER);
    }

    // ================= IPC antar-proses =================

    private void registerIpcReceiver() {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (ACTION_CMD.equals(action)) {
                    int target = intent.getIntExtra(EXTRA_TARGET, -1);
                    if (target != panelIndex) return;
                    final long seq = intent.getLongExtra(EXTRA_SEQ, -1L);
                    final int from = intent.getIntExtra(EXTRA_FROM, -1);
                    String cmd = intent.getStringExtra(EXTRA_CMD);
                    if (CMD_SEND.equals(cmd)) {
                        String text = intent.getStringExtra(EXTRA_TEXT);
                        if (text == null) text = "";
                        sendToOwnPanel(text, new ResultCallback() {
                            @Override
                            public void onResult(String result) {
                                sendResult(seq, from, result);
                            }
                        });
                    } else if (CMD_READ.equals(cmd)) {
                        readLastFromOwnPanel(new ResultCallback() {
                            @Override
                            public void onResult(String result) {
                                sendResult(seq, from, result);
                            }
                        });
                    } else if (CMD_GENERATING.equals(cmd)) {
                        isGeneratingOwnPanel(new BoolCallback() {
                            @Override
                            public void onResult(boolean generating) {
                                sendResult(seq, from, generating ? "1" : "0");
                            }
                        });
                    } else if (CMD_PING.equals(cmd)) {
                        // v3.8: jawab langsung — tanpa WebView.
                        // "pong" = proses panel ini HIDUP.
                        sendResult(seq, from, "pong");
                    } else if (CMD_READY.equals(cmd)) {
                        // v3.8: "ready" = kotak input chat terlihat
                        // (halaman sudah dimuat + bisa dikirimi),
                        // "not-ready" = belum. Hanya membaca
                        // keberadaan elemen — bukan isi chat.
                        isInputReadyOwnPanel(new ResultCallback() {
                            @Override
                            public void onResult(String result) {
                                sendResult(seq, from, result);
                            }
                        });
                    }
                } else if (ACTION_RES.equals(action)) {
                    if (intent.getIntExtra(EXTRA_FROM, -1) != panelIndex) {
                        return;
                    }
                    long seq = intent.getLongExtra(EXTRA_SEQ, -1L);
                    PendingCmd pending = pendingCmds.remove(seq);
                    if (pending == null) return;
                    ipcHandler.removeCallbacks(pending.timeoutRunnable);
                    String result = intent.getStringExtra(EXTRA_RESULT);
                    pending.onResult.onResult(result == null ? "" : result);
                } else if (ACTION_NAMES.equals(action)) {
                    refreshTabs();
                    rebuildResultsStrip();
                } else if (ACTION_EXIT.equals(action)) {
                    finish();
                } else if (ACTION_RELAY_STATE.equals(action)) {
                    boolean running = intent.getBooleanExtra(
                            EXTRA_RUNNING, false);
                    int owner = intent.getIntExtra(EXTRA_FROM, -1);
                    if (running && owner != panelIndex
                            && relayState == RELAY_IDLE) {
                        Toast.makeText(DiskusiActivity.this,
                                "Estafet sedang jalan (dimulai dari panel "
                                        + displayName(owner) + "). Buka tab "
                                        + displayName(owner)
                                        + " untuk menghentikan.",
                                Toast.LENGTH_LONG).show();
                    }
                }
            }
        };
        ipcReceiver = receiver;
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_CMD);
        filter.addAction(ACTION_RES);
        filter.addAction(ACTION_NAMES);
        filter.addAction(ACTION_EXIT);
        filter.addAction(ACTION_RELAY_STATE);
        registerReceiver(receiver, filter);
    }

    /** Kirim perintah ke panel lain. Timeout → onResult("timeout"). */
    private void sendCommand(final int target, String cmd, String text,
            long timeoutMs, final ResultCallback onResult) {
        final long seq = cmdSeq++;
        Runnable timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                pendingCmds.remove(seq);
                onResult.onResult("timeout");
            }
        };
        PendingCmd pending = new PendingCmd();
        pending.timeoutRunnable = timeoutRunnable;
        pending.onResult = onResult;
        pendingCmds.put(seq, pending);
        ipcHandler.postDelayed(timeoutRunnable, timeoutMs);
        Intent it = new Intent(ACTION_CMD);
        it.setPackage(getPackageName());
        it.putExtra(EXTRA_TARGET, target);
        it.putExtra(EXTRA_FROM, panelIndex);
        it.putExtra(EXTRA_SEQ, seq);
        it.putExtra(EXTRA_CMD, cmd);
        if (text != null) it.putExtra(EXTRA_TEXT, text);
        sendBroadcast(it);
    }

    private void sendResult(long seq, int requester, String result) {
        Intent it = new Intent(ACTION_RES);
        it.setPackage(getPackageName());
        it.putExtra(EXTRA_SEQ, seq);
        it.putExtra(EXTRA_FROM, requester);
        it.putExtra(EXTRA_RESULT, result);
        sendBroadcast(it);
    }

    private void broadcastRelayState(boolean running) {
        Intent it = new Intent(ACTION_RELAY_STATE);
        it.setPackage(getPackageName());
        it.putExtra(EXTRA_RUNNING, running);
        it.putExtra(EXTRA_FROM, panelIndex);
        sendBroadcast(it);
    }

    // ================= Kirim / baca via WebView SENDIRI =================

    /** Kirim teks ke WebView panel instance ini. Hasil: "ok" |
     *  "ok-enter" | "no-input" | "error:<pesan>" | "no-webview".
     *  ("no-send" hanya ditangani describeSendResult sebagai
     *  pertahanan — JS tidak pernah menghasilkannya.) */
    private void sendToOwnPanel(String text, final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("no-webview");
            return;
        }
        try {
            wv.evaluateJavascript(DiskusiAdapters.museSendScript(text),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            String r = DiskusiAdapters.unquoteJs(raw);
                            onResult.onResult(
                                    r == null ? "error:tanpa jawaban" : r);
                        }
                    });
        } catch (Exception e) {
            onResult.onResult("error:" + e.getMessage());
        }
    }

    /** Baca pesan asisten terakhir dari WebView panel instance ini. */
    private void readLastFromOwnPanel(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("");
            return;
        }
        try {
            wv.evaluateJavascript(DiskusiAdapters.museReadLastScript(),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            String r = DiskusiAdapters.unquoteJs(raw);
                            onResult.onResult(r == null ? "" : r);
                        }
                    });
        } catch (Exception e) {
            onResult.onResult("");
        }
    }

    /** "1" kalau panel instance ini sedang menjawab, "0" kalau tidak. */
    private void isGeneratingOwnPanel(final BoolCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult(false);
            return;
        }
        try {
            wv.evaluateJavascript(DiskusiAdapters.museIsGeneratingScript(),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            onResult.onResult(
                                    "1".equals(DiskusiAdapters.unquoteJs(raw)));
                        }
                    });
        } catch (Exception e) {
            onResult.onResult(false);
        }
    }

    /** v3.8: "ready" kalau kotak input chat panel ini terlihat
     *  (halaman sudah dimuat + bisa dikirimi), "not-ready" kalau
     *  tidak. Hanya membaca keberadaan elemen — bukan isi chat. */
    private void isInputReadyOwnPanel(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("not-ready");
            return;
        }
        try {
            wv.evaluateJavascript(
                    DiskusiAdapters.museInputReadyScript(),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            String r = DiskusiAdapters.unquoteJs(raw);
                            onResult.onResult(
                                    "1".equals(r) ? "ready" : "not-ready");
                        }
                    });
        } catch (Exception e) {
            onResult.onResult("not-ready");
        }
    }

    /** v3.8: baca DRAF di kotak input chat panel ini — teks yang
     *  pengguna ketik sendiri tapi belum terkirim (maks 2000
     *  karakter), "" bila kosong. Hanya membaca KOTAK INPUT —
     *  bukan isi chat/pesan. */
    private void readOwnComposerDraft(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("");
            return;
        }
        try {
            wv.evaluateJavascript(
                    DiskusiAdapters.museComposerDraftScript(),
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            String r = DiskusiAdapters.unquoteJs(raw);
                            onResult.onResult(r == null ? "" : r);
                        }
                    });
        } catch (Exception e) {
            onResult.onResult("");
        }
    }

    // ================= Kirim / baca ke panel MANA PUN =================

    /** Kirim teks ke panel [index]. Hasil: "ok" | "ok-enter" |
     *  "no-input" | "error:<pesan>" | "no-webview" | "timeout" |
     *  "not-ready" (v3.8 — panel tidak bisa dihidupkan otomatis).
     *  v3.8: panel lain DIPANASKAN dulu (ensurePanelReady) sebelum
     *  perintah kirim dikirim — pengguna TIDAK PERNAH lagi disuruh
     *  buka tab panel itu manual. Selama pemanasan, kartu panel
     *  berstatus "Menyiapkan…". */
    private void sendToPanel(final int index, final String text,
            final ResultCallback onResult) {
        if (index == panelIndex) {
            sendToOwnPanel(text, onResult);
            return;
        }
        final PanelResult r = resultFor(index);
        r.status = DiskusiLogic.STATUS_PREPARING;
        rebuildResultsStrip();
        ensurePanelReady(index, new ReadyCallback() {
            @Override
            public void onReady(boolean ready) {
                if (!ready) {
                    onResult.onResult("not-ready");
                    return;
                }
                // Panel sempat dibangunkan (activity-nya ke depan) —
                // kembalikan ruangan ini ke depan sebelum mengirim.
                bringSelfToFront();
                PanelResult pr = resultFor(index);
                pr.status = DiskusiLogic.STATUS_SENDING;
                rebuildResultsStrip();
                sendCommand(index, CMD_SEND, text,
                        DiskusiLogic.CMD_TIMEOUT_SEND_MS, onResult);
            }
        });
    }

    /** v3.8: pastikan panel [index] hidup + siap dikirimi SEBELUM
     *  kirim. Panel sendiri = langsung siap. Panel lain: ping dulu
     *  (proses hidup?) -> cek siap (kotak input terlihat?) -> bila
     *  ping tidak berbalas, bangunkan activity-nya lalu poll ping
     *  sampai "pong" + cek siap. Gagal hanya sesudah batas total
     *  WARMUP_TOTAL_MS lewat. */
    private void ensurePanelReady(final int index,
            final ReadyCallback cb) {
        if (index == panelIndex) {
            cb.onReady(true);
            return;
        }
        final long deadline = System.currentTimeMillis()
                + DiskusiLogic.WARMUP_TOTAL_MS;
        sendCommand(index, CMD_PING, null,
                DiskusiLogic.WARMUP_PING_TIMEOUT_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        if ("pong".equals(result)) {
                            checkPanelReady(index, deadline, cb);
                        } else {
                            wakePanel(index, deadline, cb);
                        }
                    }
                });
    }

    /** v3.8: cek "siap" (kotak input terlihat) sampai deadline —
     *  ulangi tiap WARMUP_POLL_MS bila belum siap. */
    private void checkPanelReady(final int index, final long deadline,
            final ReadyCallback cb) {
        sendCommand(index, CMD_READY, null,
                DiskusiLogic.CMD_TIMEOUT_READY_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        if ("ready".equals(result)) {
                            cb.onReady(true);
                            return;
                        }
                        if (System.currentTimeMillis() >= deadline) {
                            cb.onReady(false);
                            return;
                        }
                        warmupHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                checkPanelReady(index, deadline, cb);
                            }
                        }, DiskusiLogic.WARMUP_POLL_MS);
                    }
                });
    }

    /** v3.8: bangunkan panel yang prosesnya mati — bawa activity-nya
     *  ke depan (startActivity), lalu poll ping sampai "pong" atau
     *  deadline. CATATAN JUJUR: membangunkan panel MEMANG membawa
     *  activity-nya ke depan sebentar (Android tidak bisa membuka
     *  Activity di latar); sesudah siap, ruangan asal dibawa kembali
     *  ke depan (bringSelfToFront di sendToPanel). Bila proses panel
     *  sudah hidup, ping langsung berbalas dan TIDAK ADA kedipan
     *  sama sekali. */
    private void wakePanel(final int index, final long deadline,
            final ReadyCallback cb) {
        try {
            Intent it = new Intent(this, activityClassFor(index));
            it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(it);
        } catch (Exception e) {
            cb.onReady(false);
            return;
        }
        pollPingUntilReady(index, deadline, cb);
    }

    /** v3.8: poll ping sampai "pong" (proses hidup) lalu cek siap;
     *  bila deadline lewat -> gagal. */
    private void pollPingUntilReady(final int index,
            final long deadline, final ReadyCallback cb) {
        sendCommand(index, CMD_PING, null,
                DiskusiLogic.WARMUP_PING_TIMEOUT_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        if ("pong".equals(result)) {
                            checkPanelReady(index, deadline, cb);
                            return;
                        }
                        if (System.currentTimeMillis() >= deadline) {
                            cb.onReady(false);
                            return;
                        }
                        warmupHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                pollPingUntilReady(index, deadline, cb);
                            }
                        }, DiskusiLogic.WARMUP_POLL_MS);
                    }
                });
    }

    /** v3.8: bawa instance ruangan INI kembali ke depan (sesudah
     *  panel lain dibangunkan). */
    private void bringSelfToFront() {
        try {
            Intent it = new Intent(this, activityClassFor(panelIndex));
            it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(it);
        } catch (Exception ignored) {
        }
    }

    /** Baca pesan asisten terakhir dari panel [index]. null = panel
     *  tidak merespons (timeout). */
    private void readLastFromPanel(int index,
            final ResultCallback onResult) {
        if (index == panelIndex) {
            readLastFromOwnPanel(onResult);
            return;
        }
        sendCommand(index, CMD_READ, null,
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        onResult.onResult(
                                "timeout".equals(result) ? null : result);
                    }
                });
    }

    /** True kalau panel [index] sedang menjawab. Timeout = false. */
    private void isGeneratingPanel(int index, final BoolCallback onResult) {
        if (index == panelIndex) {
            isGeneratingOwnPanel(onResult);
            return;
        }
        sendCommand(index, CMD_GENERATING, null,
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        onResult.onResult("1".equals(result));
                    }
                });
    }

    private int statusColor(int status) {
        switch (status) {
            case DiskusiLogic.STATUS_DONE: return GREEN;
            case DiskusiLogic.STATUS_FAILED: return RED;
            case DiskusiLogic.STATUS_ANSWERING:
            case DiskusiLogic.STATUS_SENDING:
            case DiskusiLogic.STATUS_PREPARING: return AMBER;
            default: return MUTED;
        }
    }

    // ================= Strip hasil per panel =================

    private void showResultsStrip() {
        if (!resultsVisible) {
            resultsVisible = true;
            resultsScroll.setVisibility(View.VISIBLE);
        }
        rebuildResultsStrip();
    }

    private void rebuildResultsStrip() {
        if (resultsColumn == null) return;
        resultsColumn.removeAllViews();
        for (int i = 0; i < profileCount; i++) {
            final int index = i;
            PanelResult r = resultFor(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(CARD2);
            bg.setStroke(dp(1), BORDER);
            bg.setCornerRadius(dp(8));
            card.setBackground(bg);
            card.setPadding(dp(12), dp(8), dp(12), dp(8));
            // v3.8: kartu LEBAR PENUH (bukan 132dp) — nama + status +
            // alasan gagal terbaca penuh di 390px.
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(6));
            card.setLayoutParams(lp);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchToPanel(index);
                }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    pinResultDialog(index);
                    return true;
                }
            });

            TextView name = new TextView(this);
            name.setText(displayName(i));
            name.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            name.setTextSize(12);
            name.setTextColor(TEXT);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(name);

            TextView status = new TextView(this);
            status.setText(DiskusiLogic.statusLabel(r.status));
            status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            status.setTextSize(11);
            status.setTextColor(statusColor(r.status));
            status.setPadding(0, dp(2), 0, dp(2));
            card.addView(status);

            TextView prev = new TextView(this);
            prev.setText(r.preview.isEmpty() ? "—" : r.preview);
            prev.setTypeface(Typeface.MONOSPACE);
            prev.setTextSize(11);
            prev.setTextColor(MUTED);
            // v3.8: cuplikan/alasan gagal membungkus sampai 4 baris,
            // BUKAN terpotong 2 baris di kartu sempit.
            prev.setMaxLines(4);
            prev.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(prev);

            if (r.status == DiskusiLogic.STATUS_FAILED) {
                Button retry = new Button(this);
                retry.setText("COBA LAGI");
                retry.setTextSize(10);
                retry.setBackground(outlineBtnBg(AMBER));
                retry.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                retry.setAllCaps(false);
                retry.setTextColor(AMBER);
                retry.setMinHeight(0);
                retry.setMinimumHeight(0);
                retry.setPadding(dp(8), dp(6), dp(8), dp(6));
                LinearLayout.LayoutParams rlp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.setMargins(0, dp(6), 0, 0);
                retry.setLayoutParams(rlp);
                retry.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        retryPanel(index);
                    }
                });
                card.addView(retry);
            }
            resultsColumn.addView(card);
        }
        // v3.8: batasi tinggi strip hasil 220dp (bisa digeser bila
        // isinya lebih) supaya WebView tetap kebagian ruang; bila
        // isinya lebih pendek, strip mengecil mengikuti isi.
        if (resultsScroll != null) {
            resultsScroll.post(new Runnable() {
                @Override
                public void run() {
                    if (resultsScroll == null || resultsColumn == null) {
                        return;
                    }
                    int w = resultsScroll.getWidth();
                    if (w <= 0) return;
                    resultsColumn.measure(
                            View.MeasureSpec.makeMeasureSpec(w,
                                    View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0,
                                    View.MeasureSpec.UNSPECIFIED));
                    int h = resultsColumn.getMeasuredHeight();
                    int max = dp(220);
                    ViewGroup.LayoutParams lp =
                            resultsScroll.getLayoutParams();
                    lp.height = h > max ? max
                            : ViewGroup.LayoutParams.WRAP_CONTENT;
                    resultsScroll.setLayoutParams(lp);
                }
            });
        }
    }

    /** Tekan lama kartu hasil → sematkan jawaban sebagai kesimpulan. */
    private void pinResultDialog(final int index) {
        final PanelResult r = resultFor(index);
        if (r.fullAnswer == null || r.fullAnswer.trim().isEmpty()) {
            Toast.makeText(this,
                    "Belum ada jawaban " + displayName(index)
                            + " untuk disematkan.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Sematkan kesimpulan?")
                .setMessage("Jawaban " + displayName(index)
                        + " akan disematkan sebagai kesimpulan dan "
                        + "disisipkan ke kiriman berikutnya (mengganti "
                        + "kesimpulan lama bila ada).")
                .setPositiveButton("Sematkan",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                DiskusiState.setPinnedConclusion(
                                        DiskusiActivity.this, r.fullAnswer);
                                Toast.makeText(DiskusiActivity.this,
                                        "Kesimpulan disematkan.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    // ================= Kirim ke semua (PARALEL) =================

    private void sendToAll() {
        if (relayState == RELAY_RUNNING) {
            Toast.makeText(this, "Estafet sedang jalan — hentikan dulu.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String rawText = inputText.getText().toString().trim();
        if (rawText.isEmpty()) {
            // v3.8: kolom diskusi kosong — mungkin pengguna mengetik
            // di KOTAK CHAT panel (bukti video HP Wily 7 Des 2026:
            // ketik di panel lalu ditegur toast "Tulis dulu pesannya
            // di bawah."). Jangan menegur: cek draf di kotak chat
            // panel ini — bila ada, PINDAH ke kolom diskusi supaya
            // pengguna tinggal tekan KIRIM lagi; bila tidak ada,
            // arahkan dengan jelas ke kolom bawah.
            readOwnComposerDraft(new ResultCallback() {
                @Override
                public void onResult(String draft) {
                    if (draft != null && !draft.trim().isEmpty()) {
                        inputText.setText(draft.trim());
                        inputText.setSelection(
                                inputText.getText().length());
                        Toast.makeText(DiskusiActivity.this,
                                "Pesan dari kotak chat panel dipindah ke "
                                        + "kolom diskusi — tekan KIRIM lagi.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(DiskusiActivity.this,
                                "Tulis dulu pesannya di kolom bawah "
                                        + "(bukan di kotak chat panel).",
                                Toast.LENGTH_SHORT).show();
                    }
                }
            });
            return;
        }
        dispatchSend(rawText);
    }

    /** Kirim [rawText] ke panel target (sesudah validasi). */
    private void dispatchSend(String rawText) {
        String[] names = allPanelNames();
        int[] mentions = DiskusiLogic.parseMentions(rawText, names);
        final ArrayList<Integer> requested = new ArrayList<Integer>();
        if (mentions.length == 0) {
            for (int i = 0; i < profileCount; i++) requested.add(i);
        } else {
            for (int i = 0; i < mentions.length; i++) {
                if (mentions[i] < profileCount
                        && !requested.contains(mentions[i])) {
                    requested.add(mentions[i]);
                }
            }
        }
        if (requested.isEmpty()) {
            Toast.makeText(this,
                    "Panel yang di-@ tidak ada. Pakai @semua atau nama panel.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // v3.8: panel yang BELUM LOGIN tidak dikirimi diam-diam —
        // saring ke yang login saja + beri tahu yang dilewati.
        boolean[] loggedIn = new boolean[profileCount];
        for (int i = 0; i < profileCount; i++) {
            loggedIn[i] = isPanelLoggedIn(i);
        }
        int[] reqArr = new int[requested.size()];
        for (int i = 0; i < reqArr.length; i++) reqArr[i] = requested.get(i);
        int[] filtered = DiskusiLogic.loggedInTargets(reqArr, loggedIn);
        StringBuilder skipped = new StringBuilder();
        for (int i = 0; i < reqArr.length; i++) {
            if (reqArr[i] < 0 || reqArr[i] >= profileCount) continue;
            if (!loggedIn[reqArr[i]]) {
                if (skipped.length() > 0) skipped.append(", ");
                skipped.append(displayName(reqArr[i]));
            }
        }
        if (filtered.length == 0) {
            Toast.makeText(this,
                    "Semua panel yang dipilih belum login — buka tab "
                            + "panel dan login dulu.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (skipped.length() > 0) {
            Toast.makeText(this,
                    "Dilewati (belum login): " + skipped.toString(),
                    Toast.LENGTH_LONG).show();
        }
        final ArrayList<Integer> targets = new ArrayList<Integer>();
        for (int i = 0; i < filtered.length; i++) targets.add(filtered[i]);
        String cleanText = DiskusiLogic.stripMentions(rawText, names);
        if (cleanText.isEmpty()) {
            Toast.makeText(this,
                    "Pesan kosong sesudah @mention dibuang.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String context = DiskusiState.sharedContext(this);
        String pinned = DiskusiState.pinnedConclusion(this);
        showResultsStrip();
        for (int i = 0; i < targets.size(); i++) {
            final int index = targets.get(i);
            String role = DiskusiState.panelRole(this, index);
            String composed = DiskusiLogic.buildSendText(
                    context, pinned, role, cleanText);
            PanelResult r = resultFor(index);
            r.status = DiskusiLogic.STATUS_SENDING;
            r.preview = "";
            r.failReason = "";
            r.lastSentText = composed;
            rebuildResultsStrip();
            sendToPanel(index, composed, new ResultCallback() {
                @Override
                public void onResult(String result) {
                    PanelResult pr = resultFor(index);
                    if ("ok".equals(result) || "ok-enter".equals(result)) {
                        pr.status = DiskusiLogic.STATUS_ANSWERING;
                        rebuildResultsStrip();
                        startAnswerPoll(index);
                    } else {
                        stopAnswerPoll(index);
                        pr.status = DiskusiLogic.STATUS_FAILED;
                        pr.failReason = DiskusiLogic.describeSendResult(
                                displayName(index), result);
                        pr.preview = pr.failReason;
                        rebuildResultsStrip();
                        // v3.8: TIDAK ADA lagi toast gagal per panel
                        // di sini — toast LONG berulang menutupi
                        // komposer (bukti video). Alasan gagal sudah
                        // tampil di kartu panel + tombol COBA LAGI.
                    }
                }
            });
        }
        // v3.8: komposer DIKOSONGKAN sesudah pesan terkirim ke semua
        // panel (bukti video: teks "hai" tetap tertinggal sesudah
        // KIRIM). Pesan tersimpan per panel (lastSentText) untuk
        // COBA LAGI — tidak hilang.
        inputText.setText("");
    }

    /** Kirim ulang ke satu panel yang gagal (tombol COBA LAGI). */
    private void retryPanel(final int index) {
        PanelResult r = resultFor(index);
        if (r.lastSentText == null || r.lastSentText.isEmpty()) {
            Toast.makeText(this, "Belum ada pesan untuk dikirim ulang.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        r.status = DiskusiLogic.STATUS_SENDING;
        r.preview = "";
        r.failReason = "";
        rebuildResultsStrip();
        sendToPanel(index, r.lastSentText, new ResultCallback() {
            @Override
            public void onResult(String result) {
                PanelResult pr = resultFor(index);
                if ("ok".equals(result) || "ok-enter".equals(result)) {
                    pr.status = DiskusiLogic.STATUS_ANSWERING;
                    rebuildResultsStrip();
                    startAnswerPoll(index);
                } else {
                    stopAnswerPoll(index);
                    pr.status = DiskusiLogic.STATUS_FAILED;
                    pr.failReason = DiskusiLogic.describeSendResult(
                            displayName(index), result);
                    pr.preview = pr.failReason;
                    rebuildResultsStrip();
                }
            }
        });
    }

    // ================= Poll jawaban (HEURISTIK selesai) =================

    /** Mulai polling jawaban panel sesudah kirim berhasil. */
    private void startAnswerPoll(final int index) {
        stopAnswerPoll(index);
        final PanelPoll poll = new PanelPoll();
        poll.startMs = System.currentTimeMillis();
        poll.active = true;
        polls.put(index, poll);
        // Baseline = jawaban terakhir SEBELUM giliran ini — supaya
        // jawaban lama tidak dikira jawaban baru.
        readLastFromPanel(index, new ResultCallback() {
            @Override
            public void onResult(String baseline) {
                if (!poll.active) return;
                poll.baseline = baseline == null ? "" : baseline;
                poll.baselineSet = true;
                poll.lastSnapshot = poll.baseline;
                schedulePollTick(index, poll);
            }
        });
    }

    private void schedulePollTick(final int index, final PanelPoll poll) {
        Runnable r = new Runnable() {
            @Override
            public void run() {
                pollAnswer(index, poll);
            }
        };
        poll.runnable = r;
        uiHandler.postDelayed(r, DiskusiLogic.POLL_MS);
    }

    private void stopAnswerPoll(int index) {
        PanelPoll poll = polls.remove(index);
        if (poll != null) {
            poll.active = false;
            if (poll.runnable != null) {
                uiHandler.removeCallbacks(poll.runnable);
            }
        }
    }

    /** Satu pengecekan: apakah jawaban panel ini sudah selesai? */
    private void pollAnswer(final int index, final PanelPoll poll) {
        if (!poll.active) return;
        if (System.currentTimeMillis() - poll.startMs
                > DiskusiLogic.ANSWER_TIMEOUT_MS) {
            stopAnswerPoll(index);
            PanelResult r = resultFor(index);
            r.status = DiskusiLogic.STATUS_FAILED;
            r.failReason = displayName(index)
                    + ": menunggu jawaban lebih dari 150 detik.";
            r.preview = r.failReason;
            rebuildResultsStrip();
            return;
        }
        readLastFromPanel(index, new ResultCallback() {
            @Override
            public void onResult(String text) {
                if (!poll.active) return;
                if (text == null) {
                    // v3.8: panel tidak merespons di tengah poll —
                    // mungkin prosesnya dimatikan sistem. Coba
                    // PEMANASAN sekali (bukan gagal diam-diam):
                    // bila panel hidup lagi, lanjut poll di tick
                    // berikut (jawaban masih ada di riwayat chat).
                    if (!poll.warmupTried) {
                        poll.warmupTried = true;
                        ensurePanelReady(index, new ReadyCallback() {
                            @Override
                            public void onReady(boolean ready) {
                                if (!poll.active) return;
                                if (ready) {
                                    schedulePollTick(index, poll);
                                } else {
                                    stopAnswerPoll(index);
                                    PanelResult r = resultFor(index);
                                    r.status = DiskusiLogic.STATUS_FAILED;
                                    r.failReason = displayName(index)
                                            + ": panel tidak merespons "
                                            + "dan tidak bisa dihidupkan.";
                                    r.preview = r.failReason;
                                    rebuildResultsStrip();
                                }
                            }
                        });
                        return;
                    }
                    stopAnswerPoll(index);
                    PanelResult r = resultFor(index);
                    r.status = DiskusiLogic.STATUS_FAILED;
                    r.failReason = displayName(index)
                            + ": panel tidak merespons.";
                    r.preview = r.failReason;
                    rebuildResultsStrip();
                    return;
                }
                final String snapshot = text;
                isGeneratingPanel(index, new BoolCallback() {
                    @Override
                    public void onResult(boolean generating) {
                        if (!poll.active) return;
                        poll.pollCount++;
                        boolean isNew = !snapshot.trim().isEmpty()
                                && (!poll.baselineSet
                                        || !snapshot.equals(poll.baseline));
                        if (!isNew) {
                            poll.stableCount = 0;
                        } else if (generating) {
                            poll.lastSnapshot = snapshot;
                            poll.stableCount = 0;
                        } else if (snapshot.equals(poll.lastSnapshot)) {
                            poll.stableCount++;
                        } else {
                            poll.lastSnapshot = snapshot;
                            poll.stableCount = 0;
                        }
                        if (poll.pollCount >= 2 && isNew
                                && poll.stableCount
                                        >= DiskusiLogic.STABLE_POLLS_TO_DONE) {
                            stopAnswerPoll(index);
                            PanelResult r = resultFor(index);
                            r.status = DiskusiLogic.STATUS_DONE;
                            r.fullAnswer = snapshot;
                            r.preview = DiskusiLogic.preview(snapshot);
                            rebuildResultsStrip();
                        } else {
                            schedulePollTick(index, poll);
                        }
                    }
                });
            }
        });
    }

    // ================= Minta dikoreksi (REVIEW) =================

    private void showCorrectionDialog() {
        if (relayState == RELAY_RUNNING) {
            Toast.makeText(this, "Estafet sedang jalan — hentikan dulu.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // v3.8: HANYA panel yang LOGIN yang bisa jadi sumber koreksi
        // (jawabannya harus bisa dibaca) — panel belum login tidak
        // ditampilkan di daftar pilihan.
        final ArrayList<Integer> logged = loggedInIndices();
        if (logged.size() < 2) {
            Toast.makeText(this,
                    "Butuh minimal 2 panel yang login untuk minta "
                            + "dikoreksi.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[logged.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = displayName(logged.get(i));
        }
        final int[] source = {logged.get(0)};
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Minta dikoreksi — jawaban siapa?")
                .setSingleChoiceItems(names, 0,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                source[0] = logged.get(w);
                            }
                        })
                .setPositiveButton("Pilih yang mengoreksi",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                showCorrectionTargetDialog(source[0]);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    private void showCorrectionTargetDialog(final int source) {
        // v3.8: HANYA panel yang LOGIN (selain sumber) yang bisa
        // mengoreksi.
        ArrayList<String> others = new ArrayList<String>();
        final ArrayList<Integer> otherIdx = new ArrayList<Integer>();
        for (int i = 0; i < profileCount; i++) {
            if (i != source && isPanelLoggedIn(i)) {
                others.add(displayName(i));
                otherIdx.add(i);
            }
        }
        if (others.isEmpty()) {
            Toast.makeText(this,
                    "Butuh minimal 2 panel untuk minta dikoreksi.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        final String[] names = others.toArray(new String[0]);
        final int[] target = {otherIdx.get(0)};
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Dikoreksi oleh siapa?")
                .setSingleChoiceItems(names, 0,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                target[0] = otherIdx.get(w);
                            }
                        })
                .setPositiveButton("Minta dikoreksi",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                runCorrection(source, target[0]);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    private void runCorrection(final int source, final int target) {
        if (!isPanelLoggedIn(source)) {
            Toast.makeText(DiskusiActivity.this,
                    "Panel " + displayName(source) + " belum login — "
                            + "buka tab " + displayName(source)
                            + " dan login dulu.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // v3.8: panaskan panel sumber dulu (prosesnya mungkin mati),
        // lalu baca jawabannya — dengan ulangan bila belum ada.
        ensurePanelReady(source, new ReadyCallback() {
            @Override
            public void onReady(boolean ready) {
                if (!ready) {
                    Toast.makeText(DiskusiActivity.this,
                            "Tidak bisa membaca jawaban "
                                    + displayName(source)
                                    + " — panel tidak bisa dihidupkan. "
                                    + "Buka tab " + displayName(source)
                                    + " dulu, lalu coba lagi.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                readCorrectionAnswer(source, target, 0);
            }
        });
    }

    /** v3.8: baca jawaban sumber untuk koreksi — bila kosong, ulangi
     *  sampai 2x (4 detik sekali) sebelum gagal: AI mungkin masih
     *  menjawab, atau panel baru saja dihidupkan. */
    private void readCorrectionAnswer(final int source,
            final int target, final int attempt) {
        readLastFromPanel(source, new ResultCallback() {
            @Override
            public void onResult(String answer) {
                if (answer == null || answer.trim().isEmpty()) {
                    if (attempt < 2) {
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                readCorrectionAnswer(source, target,
                                        attempt + 1);
                            }
                        }, DiskusiLogic.POLL_MS);
                        return;
                    }
                    Toast.makeText(DiskusiActivity.this,
                            "Tidak bisa membaca jawaban "
                                    + displayName(source)
                                    + " — mungkin belum ada jawaban, atau "
                                    + "panel belum login. Coba lagi setelah "
                                    + "AI selesai menjawab.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                String forward = DiskusiLogic.truncateForward(answer);
                String message = CORRECTION_PREFIX + "\n\n" + forward;
                String context = DiskusiState.sharedContext(
                        DiskusiActivity.this);
                String pinned = DiskusiState.pinnedConclusion(
                        DiskusiActivity.this);
                String role = DiskusiState.panelRole(
                        DiskusiActivity.this, target);
                String composed = DiskusiLogic.buildSendText(
                        context, pinned, role, message);
                PanelResult r = resultFor(target);
                r.status = DiskusiLogic.STATUS_SENDING;
                r.lastSentText = composed;
                showResultsStrip();
                sendToPanel(target, composed, new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        PanelResult pr = resultFor(target);
                        if ("ok".equals(result)
                                || "ok-enter".equals(result)) {
                            pr.status = DiskusiLogic.STATUS_ANSWERING;
                            rebuildResultsStrip();
                            startAnswerPoll(target);
                            switchToPanel(target);
                        } else {
                            pr.status = DiskusiLogic.STATUS_FAILED;
                            pr.failReason = DiskusiLogic.describeSendResult(
                                    displayName(target), result);
                            pr.preview = pr.failReason;
                            rebuildResultsStrip();
                        }
                        Toast.makeText(DiskusiActivity.this,
                                DiskusiLogic.describeSendResult(
                                        displayName(target), result),
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    // ================= Mode estafet (RELAY) =================
    //
    // Alur: pesan pembuka (dari bar input) → panel pertama di urutan →
    // tunggu jawabannya selesai → teruskan ke panel berikut dengan
    // awalan RELAY_PREFIX → begitu sampai giliran habis (urutan ×
    // ronde). Berhenti sendiri + tampilkan transkrip. STOP darurat
    // kapan saja.
    //
    // "Selesai menjawab" = HEURISTIK (teks jawaban terakhir tidak
    // berubah selama 3 pengecekan berturut-turut, 4 detik sekali, DAN
    // tidak ada tombol Stop yang terlihat). Bukan sinyal resmi dari
    // situs — kalau situsnya tidak menampilkan tombol Stop, yang
    // menentukan hanya kestabilan teks. Timeout 150 detik per giliran.
    //
    // BIAYA KUOTA: tiap giliran = 1x kirim + 1x jawaban penuh di AI
    // yang bersangkutan. Estafet 2 ronde × urutan 3 panel = 6 jawaban
    // penuh. Ini fitur BOROS KUOTA — dipakai seperlunya saja.
    // Peringatan yang sama tampil di dialog sebelum mulai.

    private void showRelayDialog() {
        if (relayState == RELAY_RUNNING) {
            Toast.makeText(this, "Estafet sudah jalan.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final String opening = inputText.getText().toString().trim();
        if (opening.isEmpty()) {
            Toast.makeText(this, "Tulis dulu pesan pembuka di bawah.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<Integer> order = new ArrayList<Integer>();
        final int[] rounds = {2};

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView warn = new TextView(this);
        warn.setText("Tiap giliran memakan 1 jawaban penuh dari AI yang "
                + "bersangkutan — estafet ini BOROS KUOTA. Pakai "
                + "seperlunya saja.");
        warn.setTypeface(Typeface.MONOSPACE);
        warn.setTextSize(13);
        warn.setTextColor(RED);
        root.addView(warn);
        final TextView orderLabel = new TextView(this);
        orderLabel.setText("Urutan: (belum ada — ketuk nama panel di bawah)");
        orderLabel.setTypeface(Typeface.MONOSPACE);
        orderLabel.setTextSize(13);
        orderLabel.setTextColor(TEXT);
        orderLabel.setPadding(0, dp(12), 0, dp(6));
        root.addView(orderLabel);
        // v3.8: chip urutan BISA DIGESER (nama lengkap, bukan
        // terpotong sama rata) + panel BELUM LOGIN dinonaktifkan
        // (tidak bisa masuk urutan — tidak akan bisa menjawab).
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < profileCount; i++) {
            final int index = i;
            final boolean logged = isPanelLoggedIn(i);
            Button chip = new Button(this);
            chip.setText(logged ? displayName(i) : chipLabel(i));
            chip.setTextSize(11);
            chip.setBackground(outlineBtnBg(BORDER));
            chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            chip.setAllCaps(false);
            chip.setTextColor(logged ? TEXT : MUTED);
            chip.setMinHeight(0);
            chip.setMinimumHeight(0);
            chip.setMinWidth(dp(72));
            chip.setMaxWidth(dp(170));
            chip.setSingleLine(false);
            chip.setMaxLines(2);
            chip.setGravity(Gravity.CENTER);
            chip.setEnabled(logged);
            chip.setAlpha(logged ? 1f : 0.55f);
            chip.setPadding(dp(8), dp(10), dp(8), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), 0, dp(2), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!logged) return;
                    if (order.size()
                            >= DiskusiLogic.MAX_ORDER_SIZE) {
                        Toast.makeText(DiskusiActivity.this,
                                "Urutan maksimal "
                                        + DiskusiLogic.MAX_ORDER_SIZE
                                        + " panel.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    order.add(index);
                    StringBuilder sb = new StringBuilder("Urutan: ");
                    for (int k = 0; k < order.size(); k++) {
                        if (k > 0) sb.append(" → ");
                        sb.append(displayName(order.get(k)));
                    }
                    orderLabel.setText(sb.toString());
                }
            });
            chipRow.addView(chip);
        }
        chipScroll.addView(chipRow);
        root.addView(chipScroll);
        Button clearBtn = new Button(this);
        clearBtn.setText("Hapus urutan");
        clearBtn.setTextSize(12);
        clearBtn.setBackground(outlineBtnBg(BORDER));
        clearBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        clearBtn.setAllCaps(false);
        clearBtn.setTextColor(TEXT);
        clearBtn.setMinHeight(0);
        clearBtn.setMinimumHeight(0);
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.setMargins(0, dp(8), 0, 0);
        clearBtn.setLayoutParams(clearLp);
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                order.clear();
                orderLabel.setText(
                        "Urutan: (belum ada — ketuk nama panel di bawah)");
            }
        });
        root.addView(clearBtn);
        LinearLayout roundsRow = new LinearLayout(this);
        roundsRow.setOrientation(LinearLayout.HORIZONTAL);
        roundsRow.setGravity(Gravity.CENTER_VERTICAL);
        roundsRow.setPadding(0, dp(12), 0, 0);
        final TextView roundsLabel = new TextView(this);
        roundsLabel.setText("Ronde: 2 (maks "
                + DiskusiLogic.MAX_RELAY_ROUNDS + ")");
        roundsLabel.setTypeface(Typeface.MONOSPACE);
        roundsLabel.setTextSize(13);
        roundsLabel.setTextColor(TEXT);
        roundsLabel.setPadding(0, 0, dp(12), 0);
        roundsRow.addView(roundsLabel);
        Button minusBtn = new Button(this);
        minusBtn.setText("−");
        minusBtn.setBackground(outlineBtnBg(BORDER));
        minusBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        minusBtn.setTextColor(TEXT);
        minusBtn.setMinHeight(0);
        minusBtn.setMinimumHeight(0);
        minusBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (rounds[0] > 1) {
                    rounds[0]--;
                    roundsLabel.setText("Ronde: " + rounds[0] + " (maks "
                            + DiskusiLogic.MAX_RELAY_ROUNDS + ")");
                }
            }
        });
        roundsRow.addView(minusBtn);
        Button plusBtn = new Button(this);
        plusBtn.setText("+");
        plusBtn.setBackground(outlineBtnBg(BORDER));
        plusBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        plusBtn.setTextColor(TEXT);
        plusBtn.setMinHeight(0);
        plusBtn.setMinimumHeight(0);
        plusBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (rounds[0] < DiskusiLogic.MAX_RELAY_ROUNDS) {
                    rounds[0]++;
                    roundsLabel.setText("Ronde: " + rounds[0] + " (maks "
                            + DiskusiLogic.MAX_RELAY_ROUNDS + ")");
                }
            }
        });
        roundsRow.addView(plusBtn);
        root.addView(roundsRow);
        TextView totalHint = new TextView(this);
        totalHint.setText("Contoh: panel 1 → panel 2 → panel 1, 2 ronde "
                + "= 6 giliran.");
        totalHint.setTypeface(Typeface.MONOSPACE);
        totalHint.setTextSize(12);
        totalHint.setTextColor(MUTED);
        totalHint.setPadding(0, dp(10), 0, 0);
        root.addView(totalHint);

        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Mode estafet")
                .setView(root)
                .setPositiveButton("Mulai estafet",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                int[] orderArr = new int[order.size()];
                                for (int k = 0; k < order.size(); k++) {
                                    orderArr[k] = order.get(k);
                                }
                                if (!DiskusiLogic.validRelayOrder(
                                        orderArr, profileCount)) {
                                    Toast.makeText(DiskusiActivity.this,
                                            "Pilih minimal "
                                                    + DiskusiLogic.MIN_ORDER_SIZE
                                                    + " panel untuk urutan.",
                                            Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                startRelay(orderArr, rounds[0], opening);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    private void startRelay(int[] order, int rounds, String opening) {
        relayOrder.clear();
        for (int i = 0; i < order.length; i++) relayOrder.add(order[i]);
        relayRounds = rounds;
        relayTurnIndex = 0;
        relayTotalTurns = DiskusiLogic.relayTurns(order.length, rounds);
        relayPrevAnswer = "";
        transcript.clear();
        relayState = RELAY_RUNNING;
        setRelayUiRunning(true);
        broadcastRelayState(true);
        StringBuilder sb = new StringBuilder("Estafet mulai: ");
        for (int i = 0; i < relayOrder.size(); i++) {
            if (i > 0) sb.append(" → ");
            sb.append(displayName(relayOrder.get(i)));
        }
        sb.append(", ").append(rounds).append(" ronde (")
                .append(relayTotalTurns).append(" giliran).");
        Toast.makeText(this, sb.toString(), Toast.LENGTH_LONG).show();
        // v3.8: komposer dikosongkan sesudah estafet dimulai (sama
        // seperti kirim paralel — pesan pembuka sudah dipakai).
        inputText.setText("");
        relayWarmupTried = false;
        runTurn(opening);
    }

    /** Satu giliran: kirim pesan ke panel urutan sekarang, lalu
     *  tunggu jawabannya. */
    private void runTurn(final String text) {
        if (relayState != RELAY_RUNNING) return;
        if (relayTurnIndex >= relayTotalTurns) {
            finishRelay("Estafet selesai — " + relayTotalTurns
                    + " giliran.");
            return;
        }
        final int targetIndex = relayOrder.get(
                relayTurnIndex % relayOrder.size());
        final String targetName = displayName(targetIndex);
        String context = DiskusiState.sharedContext(this);
        String pinned = DiskusiState.pinnedConclusion(this);
        String role = DiskusiState.panelRole(this, targetIndex);
        String composed = DiskusiLogic.buildSendText(
                context, pinned, role, text);
        PanelResult r = resultFor(targetIndex);
        r.status = DiskusiLogic.STATUS_SENDING;
        r.lastSentText = composed;
        showResultsStrip();
        sendToPanel(targetIndex, composed, new ResultCallback() {
            @Override
            public void onResult(String result) {
                if (relayState != RELAY_RUNNING) return;
                if (!"ok".equals(result) && !"ok-enter".equals(result)) {
                    finishRelay("Estafet BERHENTI di giliran "
                            + (relayTurnIndex + 1) + " (" + targetName
                            + "): " + DiskusiLogic.describeSendResult(targetName, result));
                    return;
                }
                PanelResult pr = resultFor(targetIndex);
                pr.status = DiskusiLogic.STATUS_ANSWERING;
                rebuildResultsStrip();
                // Baseline = jawaban terakhir SEBELUM giliran ini.
                readRelayBaseline(targetIndex, targetName);
            }
        });
    }

    /** v3.8: baca baseline giliran estafet — bila panel tidak
     *  merespons, coba PEMANASAN sekali sebelum menghentikan
     *  estafet (panel mungkin dimatikan sistem di tengah jalan). */
    private void readRelayBaseline(final int targetIndex,
            final String targetName) {
        readLastFromPanel(targetIndex, new ResultCallback() {
            @Override
            public void onResult(String baseline) {
                if (relayState != RELAY_RUNNING) return;
                if (baseline == null) {
                    if (!relayWarmupTried) {
                        relayWarmupTried = true;
                        ensurePanelReady(targetIndex,
                                new ReadyCallback() {
                                    @Override
                                    public void onReady(boolean ready) {
                                        if (relayState != RELAY_RUNNING) {
                                            return;
                                        }
                                        if (ready) {
                                            readRelayBaseline(targetIndex,
                                                    targetName);
                                        } else {
                                            finishRelay("Estafet BERHENTI di "
                                                    + "giliran "
                                                    + (relayTurnIndex + 1)
                                                    + " (" + targetName
                                                    + "): panel tidak "
                                                    + "merespons dan tidak "
                                                    + "bisa dihidupkan. "
                                                    + "Buka tab "
                                                    + targetName
                                                    + " lalu ulangi "
                                                    + "estafet.");
                                        }
                                    }
                                });
                        return;
                    }
                    finishRelay("Estafet BERHENTI di giliran "
                            + (relayTurnIndex + 1) + " ("
                            + targetName + "): panel tidak "
                            + "merespons — mungkin prosesnya "
                            + "dimatikan sistem. Buka tab "
                            + targetName
                            + " lalu ulangi estafet.");
                    return;
                }
                relayBaseline = baseline;
                relayBaselineSet = true;
                relayLastSnapshot = baseline;
                relayStableCount = 0;
                relayPollCount = 0;
                relayTurnStartMs = System.currentTimeMillis();
                relayWarmupTried = false;
                scheduleRelayPoll(targetIndex);
            }
        });
    }

    private void scheduleRelayPoll(final int targetIndex) {
        Runnable r = new Runnable() {
            @Override
            public void run() {
                pollRelayAnswer(targetIndex, this);
            }
        };
        relayPollRunnable = r;
        relayHandler.postDelayed(r, DiskusiLogic.POLL_MS);
    }

    /** Satu pengecekan estafet: apakah jawaban sudah selesai? */
    private void pollRelayAnswer(final int targetIndex,
            final Runnable self) {
        if (relayState != RELAY_RUNNING) return;
        final String targetName = displayName(targetIndex);
        if (System.currentTimeMillis() - relayTurnStartMs
                > DiskusiLogic.ANSWER_TIMEOUT_MS) {
            finishRelay("Estafet BERHENTI di giliran "
                    + (relayTurnIndex + 1) + " (" + targetName
                    + "): menunggu jawaban lebih dari 150 detik. "
                    + "Panel mungkin masih menjawab atau jawabannya "
                    + "tidak terbaca.");
            return;
        }
        readLastFromPanel(targetIndex, new ResultCallback() {
            @Override
            public void onResult(String text) {
                if (relayState != RELAY_RUNNING) return;
                if (text == null) {
                    // v3.8: panel hilang di tengah giliran — coba
                    // PEMANASAN sekali sebelum menghentikan estafet.
                    if (!relayWarmupTried) {
                        relayWarmupTried = true;
                        ensurePanelReady(targetIndex,
                                new ReadyCallback() {
                                    @Override
                                    public void onReady(boolean ready) {
                                        if (relayState != RELAY_RUNNING) {
                                            return;
                                        }
                                        if (ready) {
                                            relayHandler.postDelayed(self,
                                                    DiskusiLogic.POLL_MS);
                                        } else {
                                            finishRelay("Estafet BERHENTI di "
                                                    + "giliran "
                                                    + (relayTurnIndex + 1)
                                                    + " (" + targetName
                                                    + "): panel tidak "
                                                    + "merespons dan tidak "
                                                    + "bisa dihidupkan.");
                                        }
                                    }
                                });
                        return;
                    }
                    finishRelay("Estafet BERHENTI di giliran "
                            + (relayTurnIndex + 1) + " (" + targetName
                            + "): panel tidak merespons — mungkin "
                            + "prosesnya dimatikan sistem. Buka tab "
                            + targetName + " lalu ulangi estafet.");
                    return;
                }
                final String snapshot = text;
                isGeneratingPanel(targetIndex, new BoolCallback() {
                    @Override
                    public void onResult(boolean generating) {
                        if (relayState != RELAY_RUNNING) return;
                        relayPollCount++;
                        boolean isNew = !snapshot.trim().isEmpty()
                                && (!relayBaselineSet
                                        || !snapshot.equals(relayBaseline));
                        if (!isNew) {
                            relayStableCount = 0;
                        } else if (generating) {
                            relayLastSnapshot = snapshot;
                            relayStableCount = 0;
                        } else if (snapshot.equals(relayLastSnapshot)) {
                            relayStableCount++;
                        } else {
                            relayLastSnapshot = snapshot;
                            relayStableCount = 0;
                        }
                        if (relayPollCount >= 2 && isNew
                                && relayStableCount
                                        >= DiskusiLogic.STABLE_POLLS_TO_DONE) {
                            onTurnAnswered(targetIndex, snapshot);
                        } else {
                            relayHandler.postDelayed(self,
                                    DiskusiLogic.POLL_MS);
                        }
                    }
                });
            }
        });
    }

    /** Jawaban giliran ini selesai — catat, teruskan ke giliran
     *  berikut. */
    private void onTurnAnswered(int targetIndex, String answer) {
        if (relayState != RELAY_RUNNING) return;
        String targetName = displayName(targetIndex);
        transcript.add(new String[]{targetName, answer});
        PanelResult r = resultFor(targetIndex);
        r.status = DiskusiLogic.STATUS_DONE;
        r.fullAnswer = answer;
        r.preview = DiskusiLogic.preview(answer);
        rebuildResultsStrip();
        relayPrevAnswer = answer;
        relayTurnIndex++;
        if (relayTurnIndex >= relayTotalTurns) {
            finishRelay("Estafet selesai — " + relayTotalTurns
                    + " giliran.");
            return;
        }
        String forward = DiskusiLogic.truncateForward(answer);
        runTurn(RELAY_PREFIX + "\n\n" + forward);
    }

    /** STOP darurat (tombol) — berhenti kapan saja, tampilkan
     *  transkrip. */
    private void stopRelay(String reason) {
        if (relayState != RELAY_RUNNING) return;
        stopRelayInternal();
        relayState = RELAY_IDLE;
        setRelayUiRunning(false);
        broadcastRelayState(false);
        Toast.makeText(this, "Estafet dihentikan. " + reason,
                Toast.LENGTH_LONG).show();
        showTranscriptDialog("Estafet dihentikan di giliran "
                + (relayTurnIndex + 1) + " dari " + relayTotalTurns + ".");
    }

    /** Berhenti tanpa transkrip (dipakai finishRelay + onDestroy). */
    private void stopRelayInternal() {
        if (relayPollRunnable != null) {
            relayHandler.removeCallbacks(relayPollRunnable);
            relayPollRunnable = null;
        }
    }

    private void finishRelay(String status) {
        stopRelayInternal();
        relayState = RELAY_IDLE;
        setRelayUiRunning(false);
        broadcastRelayState(false);
        Toast.makeText(this, status, Toast.LENGTH_LONG).show();
        showTranscriptDialog(status);
    }

    private void setRelayUiRunning(boolean running) {
        btnStop.setVisibility(running ? View.VISIBLE : View.GONE);
        btnSendAll.setEnabled(!running);
        btnCorrect.setEnabled(!running);
        btnRelay.setEnabled(!running);
        btnContext.setEnabled(!running);
    }

    /** Transkrip lengkap estafet — tampil di dialog, bisa disalin. */
    private void showTranscriptDialog(String status) {
        if (transcript.isEmpty()) {
            AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                    .setTitle("Transkrip estafet")
                    .setMessage(status
                            + "\n\nBelum ada jawaban yang tercatat.")
                    .setPositiveButton("Tutup", null)
                    .show();
            DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(status).append("\n\n");
        for (int i = 0; i < transcript.size(); i++) {
            sb.append("Giliran ").append(i + 1).append(" — ")
                    .append(transcript.get(i)[0]).append(":\n")
                    .append(transcript.get(i)[1]).append("\n\n");
        }
        final String text = sb.toString();
        ScrollView scroll = new ScrollView(this);
        TextView view = new TextView(this);
        view.setText(text);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(13);
        view.setTextColor(TEXT);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        scroll.addView(view);
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Transkrip estafet (" + transcript.size()
                        + " giliran)")
                .setView(scroll)
                .setPositiveButton("Salin transkrip",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                ClipboardManager cm =
                                        (ClipboardManager) getSystemService(
                                                Context.CLIPBOARD_SERVICE);
                                if (cm != null) {
                                    cm.setPrimaryClip(ClipData.newPlainText(
                                            "Transkrip estafet", text));
                                }
                                Toast.makeText(DiskusiActivity.this,
                                        "Transkrip disalin.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .setNegativeButton("Tutup", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    // ================= Back =================

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (relayState == RELAY_RUNNING) {
            // Back pertama saat estafet jalan = STOP (bukan keluar).
            stopRelay("Dihentikan dengan tombol Back.");
            return;
        }
        WebView wv = panelWebView;
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
        } else {
            // Keluar ruangan: tutup SEMUA instance panel (broadcast),
            // bukan cuma yang ini — kalau tidak, Back hanya membuka
            // panel di bawahnya di tumpukan.
            sendBroadcast(new Intent(ACTION_EXIT)
                    .setPackage(getPackageName()));
            finish();
        }
    }
}
