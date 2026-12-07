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
import android.os.SystemClock;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.KeyEvent;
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
 * ~13:15 WIB): PEMANASAN PANEL otomatis sebelum kirim (status
 * "Menyiapkan…", Gagal baru sesudah 20 detik dengan alasan
 * benar); TEMA WEB panel pakai WebDarkMode; DIALOG pilihan pakai
 * DialogTheme (label radio terbaca); chip bisa digeser + BELUM
 * LOGIN; kartu hasil vertikal lebar penuh; komposer kosong
 * sesudah kirim; koreksi dipanaskan + baca ulang 2x.
 *
 * v3.9 (7 Des 2026, verdict HP Wily ~13:38 WIB: kartu cuma
 * "Menjawab" + "—", jawaban TIDAK tampil; Wily mau diskusi
 * BENAR-BENAR — jawaban terlihat + panel saling membaca dan
 * menanggapi; tambahan ~13:42 WIB: tiap panel harus punya nama
 * sendiri, kalau tidak ada nama beri nama RANDOM yang unik):
 *  - BACA JAWABAN DIPERKUAT: adapter baca kini punya fallback
 *    blok teks terdalam (DOM berubah sedikit tidak lagi membuat
 *    baca selalu ""); poll gagal-cepat bila jawaban kosong
 *    berulang saat AI tidak sedang menjawab (alasan jujur, bukan
 *    diam sampai 150 detik); poll selesai juga bila AI berhenti
 *    menjawab sesudah sempat menjawab (jawaban yang sama dengan
 *    sebelumnya TIDAK LAGI membuat poll macet).
 *  - TRANSKRIP RUANGAN: satu transkrip bersama di disk (model
 *    Agentic Atlas "Group Chat" / AutoGen GroupChat — satu
 *    thread bersama, tiap pesan diberi nama pembicara, semua
 *    agen melihat semuanya; HANYA polanya, tanpa server/protokol
 *    native) — tampil sebagai gelembung chat di ruangan (nama +
 *    jawaban, urutan), bisa disalin/dihapus, terlihat di semua
 *    instance panel.
 *  - JAWABAN MENGALIR ANTAR PANEL: Review kini BERANTAI (jawaban
 *    sumber dikoreksi panel berikut, lalu koreksi itu dikoreksi
 *    panel berikutnya — tiap panel menerima jawaban
 *    sebelumnya); estafet benar-benar meneruskan TEKS jawaban
 *    sebelumnya (bukan cuma pertanyaan awal); Parallel + tombol
 *    RINGKASAN (satu panel merangkum transkrip).
 *  - NAMA PANEL: profil tanpa nama ("Akun Muse N" / "Akun
 *    Mu..." / kosong) diberi nama RANDOM yang unik otomatis saat
 *    ruangan dibuka, disimpan per panel (stabil, tidak berubah
 *    tiap buka ruangan), tampil di chip/kartu/transkrip/
 *    @mentions/dialog; ganti nama dicek unik; ganti nama
 *    langsung tercermin di semua tempat tanpa buka-tutup ruangan.
 */
public class DiskusiActivity extends Activity {

    // ============ IPC antar-proses panel (broadcast eksplisit) ============
    static final String ACTION_CMD = "com.wily.musemulti.DISKUSI_CMD";
    static final String ACTION_RES = "com.wily.musemulti.DISKUSI_RES";
    static final String ACTION_NAMES = "com.wily.musemulti.DISKUSI_NAMES";
    static final String ACTION_EXIT = "com.wily.musemulti.DISKUSI_EXIT";
    static final String ACTION_RELAY_STATE = "com.wily.musemulti.DISKUSI_RELAY_STATE";
    /** v3.9: transkrip berubah — semua instance panel tampilkan
     *  ulang transkripnya (nama di-resolve saat tampil). */
    static final String ACTION_TRANSCRIPT = "com.wily.musemulti.DISKUSI_TRANSCRIPT";

    private static final String CMD_SEND = "send";
    private static final String CMD_READ = "read";
    /** v3.13: "read-count" -> jawab "jumlah\nteks" (jumlah pesan
     *  asisten + teks jawaban terakhir, lihat
     *  DiskusiAdapters.museAssistantBaselineScript) — dipakai poll
     *  jawaban supaya jawaban baru dikenali juga dari jumlah pesan
     *  yang naik, bukan hanya dari teks yang berubah. */
    private static final String CMD_READ_COUNT = "read-count";
    private static final String CMD_GENERATING = "generating";
    /** v3.8: "ping" -> jawab "pong" (tanpa WebView — proses hidup). */
    private static final String CMD_PING = "ping";
    /** v3.8: "ready" -> jawab "ready" (kotak input chat terlihat) /
     *  "not-ready" (halaman belum dimuat / belum login). */
    private static final String CMD_READY = "ready";
    /** v3.12: "stop-relay" -> pemilik rantai menghentikan estafet /
     *  review yang sedang jalan (STOP bisa ditekan dari panel mana
     *  pun, bukan hanya dari panel pemilik — dulu toast menyuruh
     *  buka tab pemilik). */
    private static final String CMD_STOP_RELAY = "stop-relay";

    private static final String EXTRA_TARGET = "target";
    private static final String EXTRA_FROM = "from";
    private static final String EXTRA_SEQ = "seq";
    private static final String EXTRA_CMD = "cmd";
    private static final String EXTRA_TEXT = "text";
    private static final String EXTRA_RESULT = "result";
    private static final String EXTRA_RUNNING = "running";
    /** v3.9: mode rantai di broadcast state (estafet/review). */
    private static final String EXTRA_MODE = "mode";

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
    /** v3.9: TRANSKRIP RUANGAN — gelembung chat bersama di bawah
     *  strip hasil (nama + jawaban, urutan). */
    private ScrollView transcriptScroll;
    private LinearLayout transcriptColumn;
    private boolean transcriptExpanded = true;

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

    // ---------- Antrean sekuensial antar-panel (v3.12) ----------
    //
    // AKAR BUG v3.11 (bukti HP 7 Des ~16:53 WIB): dispatchSend
    // menembakkan pemanasan SEMUA panel PARALEL — tiap wakePanel
    // membawa activity panel itu ke depan, jadi panel yang
    // dibangunkan DULUAN terdorong ke latar oleh panel BERIKUTNYA
    // sebelum halamannya selesai dimuat (WebView latar dibatasi
    // CPU + prosesnya bisa dimatikan lagi). Hasilnya: panel
    // tengah (Hintolgede) tidak pernah siap, 20 detik habis,
    // gagal "buka tab dulu". Perbaikan: SATU antrean — satu
    // operasi antar-panel dalam satu waktu, satu panel di depan
    // sampai siap + terkirim, baru panel berikut. Kirim
    // mendahului pemanasan yang masih antre (bukan yang sedang
    // jalan). Semua pemanggil lama (dispatchSend, retryPanel,
    // runTurn, runSummary, runReview, pollAnswer) masuk lewat
    // antrean ini — tidak ada lagi ensurePanelReady/sendCommand
    // langsung dari dua tempat sekaligus.
    private static final class PanelJob {
        static final int KIND_WARM = 0;
        static final int KIND_SEND = 1;
        final int kind;
        final int index;
        final String text;
        final ResultCallback sendCb;
        final ReadyCallback warmCb;
        final int attempt;
        PanelJob(int kind, int index, String text,
                ResultCallback sendCb, ReadyCallback warmCb,
                int attempt) {
            this.kind = kind;
            this.index = index;
            this.text = text;
            this.sendCb = sendCb;
            this.warmCb = warmCb;
            this.attempt = attempt;
        }
    }

    private final ArrayList<PanelJob> sendJobs =
            new ArrayList<PanelJob>();
    private final ArrayList<PanelJob> warmJobs =
            new ArrayList<PanelJob>();
    private boolean queueBusy;
    /** Index panel yang sedang dikerjakan antrean (-1 = kosong) —
     *  keep-alive melewati panel ini (jangan ganggu pekerjaan
     *  yang sedang jalan). */
    private int queueJobIndex = -1;

    // ---------- Status koneksi panel — strip "PANEL TERHUBUNG"
    // (v3.12, Ruangan Virtual) ----------
    private int[] connState = new int[DiskusiLogic.MAX_PANELS];
    private LinearLayout connRow;
    /** Pemanasan awal sudah dimulai instance ini (sekali per
     *  sesi ruangan). */
    private boolean prewarmStarted;
    /** Pemilik rantai yang sedang jalan di instance LAIN (-1 =
     *  tidak ada) — tombol STOP di instance ini menghentikan
     *  rantai itu dari jauh (CMD_STOP_RELAY). */
    private int remoteRelayOwner = -1;
    /** v3.12: Activity tidak punya isResumed() (itu milik
     *  Fragment) — lacak sendiri untuk keep-alive (hanya jalan
     *  saat ruangan tampil). */
    private boolean resumed = false;

    /** Poll jawaban per panel (index -> state poll). */
    private static final class PanelPoll {
        String baseline = "";
        boolean baselineSet = false;
        /** v3.13: jumlah pesan asisten saat baseline dibaca
         *  (pra-kirim) — jawaban baru dikenali juga dari jumlah
         *  yang naik, bukan hanya dari teks yang berubah. -1 =
         *  tidak diketahui (baseline dari jalan lama). */
        int baselineCount = -1;
        String lastSnapshot = "";
        int stableCount = 0;
        int pollCount = 0;
        long startMs = 0L;
        Runnable runnable;
        boolean active = false;
        /** v3.8: pemanasan sudah dicoba sekali saat panel hilang
         *  di tengah poll — jangan bangunkan berulang-ulang. */
        boolean warmupTried = false;
        /** v3.9: baca kosong berturut-turut saat AI TIDAK sedang
         *  menjawab (>= READ_EMPTY_FAIL_COUNT -> Gagal jujur). */
        int emptyCount = 0;
        /** v3.9: AI sempat menjawab di poll ini — bila AI lalu
         *  berhenti, jawaban selesai walau teksnya sama dengan
         *  jawaban sebelumnya ("Hi beb!" dua kali berturut-turut
         *  TIDAK LAGI membuat poll macet). */
        boolean wasGenerating = false;
        /** v3.10: baca berulang mengembalikan jawaban LAMA yang
         *  sama (bukan jawaban baru) saat AI TIDAK sedang menjawab
         *  (>= STALE_POLLS_TO_FAIL -> Gagal jujur). Tanpa ini,
         *  kartu "Menjawab" menggantung sampai timeout 150 detik
         *  bila pesan tidak masuk ke chat panel. */
        int staleCount = 0;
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
    /** v3.13: jumlah pesan asisten saat baseline giliran dibaca
     *  (pra-kirim) — lihat PanelPoll.baselineCount. */
    private int relayBaselineCount = -1;
    private String relayLastSnapshot = "";
    /** v3.9: transkrip estafet/review kini di DISK
     *  (DiskusiState) — bukan lagi daftar di memori instance ini
     *  (tiap instance panel prosesnya beda-beda). */
    private Runnable relayPollRunnable;
    /** v3.9: baca kosong berturut-turut di giliran estafet. */
    private int relayEmptyCount = 0;
    /** v3.9: AI sempat menjawab di giliran ini (lihat
     *  PanelPoll.wasGenerating). */
    private boolean relayWasGenerating = false;
    /** v3.10: baca berulang mengembalikan jawaban LAMA yang sama
     *  di giliran estafet/review saat AI tidak sedang menjawab
     *  (lihat PanelPoll.staleCount). */
    private int relayStaleCount = 0;
    /** v3.9: mode rantai yang sedang jalan — RELAY (estafet) atau
     *  REVIEW (koreksi berantai). */
    private static final int CHAIN_RELAY = 0;
    private static final int CHAIN_REVIEW = 1;
    private int chainMode = CHAIN_RELAY;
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

    /** v3.10: pastikan tiap panel punya nama (acak bila default) —
     *  dipakai ulang sesudah ganti nama, supaya panel yang nama
     *  ubahannya dihapus langsung dapat nama acak baru tanpa
     *  buka-tutup ruangan. */
    private void refreshPanelNames() {
        String[] profNames = new String[profileCount];
        for (int i = 0; i < profileCount; i++) {
            profNames[i] = MainActivity.getProfileName(this, i + 1);
        }
        DiskusiState.ensurePanelNames(this, profNames);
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

        // v3.9: tiap panel HARUS punya nama — profil tanpa nama
        // ("Akun Muse N" / "Akun Mu..." / kosong) diberi nama
        // RANDOM yang unik dan DISIMPAN per panel (stabil) —
        // SEBELUM chip/kartu dibangun, supaya nama langsung tampil
        // begitu ruangan dibuka.
        String[] profNames = new String[profileCount];
        for (int i = 0; i < profileCount; i++) {
            profNames[i] = MainActivity.getProfileName(this, i + 1);
        }
        DiskusiState.ensurePanelNames(this, profNames);

        buildUi();
        registerIpcReceiver();
        renderTranscript();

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
        // v3.12: status koneksi awal untuk strip "PANEL
        // TERHUBUNG" — panel sendiri sedang dimuat, panel lain
        // belum diketahui (pre-warm yang menentukan).
        for (int i = 0; i < profileCount; i++) {
            connState[i] = i == panelIndex
                    ? DiskusiLogic.CONN_WARMING
                    : (!isPanelLoggedIn(i)
                            ? DiskusiLogic.CONN_NOT_LOGGED_IN
                            : DiskusiLogic.CONN_UNKNOWN);
        }
        rebuildConnStrip();
        refreshTabs();
        // v3.12: pemanasan awal semua panel (instance 0 saja).
        schedulePrewarm();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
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
        // v3.12: strip koneksi ikut tampil segar + keep-alive
        // jalan lagi (instance 0 saja).
        rebuildConnStrip();
        startKeepalive();
        // v3.9: transkrip dibaca segar dari disk tiap kembali ke
        // ruangan (panel lain mungkin menambah jawaban + nama
        // panel mungkin baru diganti).
        renderTranscript();
        // v3.8: tema web ikut tema aplikasi (SYSTEM/MALAM/SIANG) —
        // terapkan ulang tiap kembali ke ruangan.
        if (webDarkMode != null) webDarkMode.apply();
    }

    @Override
    protected void onPause() {
        resumed = false;
        // v3.12: keep-alive berhenti saat ruangan tidak tampil.
        stopKeepalive();
        // v3.8: hentikan guard tema web saat dijeda (hemat baterai;
        // dinyalakan lagi di onResume/apply).
        if (webDarkMode != null) webDarkMode.cancel();
        LockStore.touchSession(this);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopRelayInternal();
        stopKeepalive();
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

        // Baris judul: ikon + "RUANGAN VIRTUAL" + tombol tutup.
        // v3.12: Ruangan Diskusi dipromosikan jadi halaman
        // "Ruangan Virtual" sendiri (masuk dari beranda) — nama
        // baru di judul + tombol beranda, kodenya tetap satu
        // ruangan yang sama (tidak ada dua ruangan berbeda).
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
        title.setText("RUANGAN VIRTUAL");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(19);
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
                dp(44), dp(44));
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
        hint.setText("Semua panel terhubung otomatis begitu ruangan "
                + "dibuka — tiap panel menjawab dengan akunnya sendiri. "
                + "@nama / @semua memilih panel.");
        hint.setTypeface(Typeface.MONOSPACE);
        hint.setTextSize(13);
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
            b.setTextSize(14);
            b.setSingleLine(false);
            b.setMaxLines(2);
            b.setGravity(Gravity.CENTER);
            styleButton(b, TEXT);
            b.setMinWidth(dp(88));
            b.setMaxWidth(dp(200));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(56));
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

        // v3.12: strip "PANEL TERHUBUNG" — semua panel terlihat
        // live dengan statusnya (Terhubung / Menyiapkan… / Mati /
        // Belum login), diperbarui pemanasan + keep-alive + hasil
        // kirim. Dipakai rebuildConnStrip() — dipanggil tiap status
        // koneksi berubah.
        TextView connLabel = new TextView(this);
        connLabel.setText("PANEL TERHUBUNG");
        connLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        connLabel.setTextSize(12);
        connLabel.setTextColor(GREEN);
        connLabel.setLetterSpacing(0.06f);
        connLabel.setPadding(dp(12), dp(2), dp(12), dp(2));
        root.addView(connLabel);
        HorizontalScrollView connScroll = new HorizontalScrollView(this);
        connScroll.setHorizontalScrollBarEnabled(false);
        connScroll.setPadding(dp(12), 0, dp(12), dp(6));
        connRow = new LinearLayout(this);
        connRow.setOrientation(LinearLayout.HORIZONTAL);
        connScroll.addView(connRow);
        root.addView(connScroll);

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

        // v3.9: TRANSKRIP RUANGAN — satu transkrip bersama (model
        // Agentic Atlas "Group Chat" / AutoGen GroupChat): tiap
        // pesan diberi nama pembicara, semua panel "melihat"
        // semuanya. Gelembung chat (nama + jawaban, urutan) di
        // bawah strip hasil; tersimpan di disk (DiskusiState)
        // supaya tiap instance panel melihat transkrip terbaru;
        // nama di-resolve saat tampil (ganti nama langsung
        // tercermin). Ketuk judul untuk melipat/membuka.
        LinearLayout transcriptHeader = new LinearLayout(this);
        transcriptHeader.setOrientation(LinearLayout.HORIZONTAL);
        transcriptHeader.setGravity(Gravity.CENTER_VERTICAL);
        transcriptHeader.setPadding(dp(12), dp(8), dp(12), dp(2));
        TextView transcriptTitle = new TextView(this);
        transcriptTitle.setText("TRANSKRIP DISKUSI");
        transcriptTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        transcriptTitle.setTextSize(14);
        transcriptTitle.setTextColor(GREEN);
        transcriptTitle.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams tTitleLp =
                new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        transcriptTitle.setLayoutParams(tTitleLp);
        transcriptHeader.addView(transcriptTitle);
        Button transcriptCopyBtn = new Button(this);
        transcriptCopyBtn.setText("SALIN");
        transcriptCopyBtn.setTextSize(12);
        transcriptCopyBtn.setBackground(outlineBtnBg(BORDER));
        styleButton(transcriptCopyBtn, TEXT);
        transcriptCopyBtn.setMinHeight(0);
        transcriptCopyBtn.setMinimumHeight(0);
        transcriptCopyBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        transcriptCopyBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyTranscript();
            }
        });
        transcriptHeader.addView(transcriptCopyBtn);
        Button transcriptClearBtn = new Button(this);
        transcriptClearBtn.setText("HAPUS");
        transcriptClearBtn.setTextSize(12);
        transcriptClearBtn.setBackground(outlineBtnBg(BORDER));
        styleButton(transcriptClearBtn, RED);
        transcriptClearBtn.setMinHeight(0);
        transcriptClearBtn.setMinimumHeight(0);
        transcriptClearBtn.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams tClearLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tClearLp.setMargins(dp(6), 0, 0, 0);
        transcriptClearBtn.setLayoutParams(tClearLp);
        transcriptClearBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearTranscriptDialog();
            }
        });
        transcriptHeader.addView(transcriptClearBtn);
        transcriptHeader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                transcriptExpanded = !transcriptExpanded;
                if (transcriptScroll != null) {
                    transcriptScroll.setVisibility(transcriptExpanded
                            ? View.VISIBLE : View.GONE);
                }
            }
        });
        root.addView(transcriptHeader);
        TextView transcriptNote = new TextView(this);
        transcriptNote.setText("Jawaban dibaca dengan heuristik (teks "
                + "stabil + tidak ada tombol Stop) — bukan sinyal "
                + "resmi. Jawaban yang diteruskan antar panel memakan "
                + "kuota panel itu.");
        transcriptNote.setTypeface(Typeface.MONOSPACE);
        transcriptNote.setTextSize(12);
        transcriptNote.setTextColor(MUTED);
        transcriptNote.setPadding(dp(12), 0, dp(12), dp(4));
        root.addView(transcriptNote);
        transcriptScroll = new ScrollView(this);
        transcriptScroll.setVerticalScrollBarEnabled(false);
        transcriptScroll.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout.LayoutParams tScrollLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
        transcriptScroll.setLayoutParams(tScrollLp);
        transcriptColumn = new LinearLayout(this);
        transcriptColumn.setOrientation(LinearLayout.VERTICAL);
        transcriptScroll.addView(transcriptColumn);
        root.addView(transcriptScroll);

        // Baris input + tombol kirim.
        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(dp(12), dp(8), dp(12), dp(6));
        inputText = new EditText(this);
        inputText.setHint("Tulis pesan untuk diskusi… (@nama / @semua)");
        inputText.setHintTextColor(MUTED);
        inputText.setTypeface(Typeface.MONOSPACE);
        inputText.setTextSize(15);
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
        sendBtn.setTextSize(15);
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
                // v3.12: STOP bisa dari panel mana pun — bila
                // rantai milik instance lain, kirim perintah
                // berhenti ke pemiliknya (CMD_STOP_RELAY).
                if (relayState == RELAY_RUNNING) {
                    stopRelay("Dihentikan manual.");
                } else if (remoteRelayOwner >= 0) {
                    sendCommand(remoteRelayOwner, CMD_STOP_RELAY,
                            null, DiskusiLogic.CMD_TIMEOUT_SEND_MS,
                            new ResultCallback() {
                                @Override
                                public void onResult(String result) {
                                    Toast.makeText(
                                            DiskusiActivity.this,
                                            "Permintaan berhenti "
                                                    + "dikirim ke panel "
                                                    + displayName(
                                                            remoteRelayOwner)
                                                    + ".",
                                            Toast.LENGTH_SHORT).show();
                                }
                            });
                }
            }
        });
        modes.addView(btnStop);
        root.addView(modes);

        setContentView(root);
    }

    private Button modeButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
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
                // v3.12: halaman panel sendiri selesai dimuat —
                // panel ini terhubung.
                setConnState(panelIndex, DiskusiLogic.CONN_LIVE);
                if (webDarkMode != null) webDarkMode.apply();
            }

            @Override
            public boolean onRenderProcessGone(WebView view,
                    RenderProcessGoneDetail detail) {
                // v3.12: renderer mati — muat ulang WebView panel
                // INI langsung (login tersimpan di cookie, aman),
                // bukan menyuruh pengguna buka tab mana pun.
                Toast.makeText(DiskusiActivity.this,
                        "Panel " + displayName(panelIndex)
                                + " crash — panel dimuat ulang. "
                                + "Login aman.",
                        Toast.LENGTH_LONG).show();
                setConnState(panelIndex, DiskusiLogic.CONN_WARMING);
                try {
                    view.reload();
                } catch (Exception ignored) {
                }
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
                                // v3.10: nama DEFAULT ("Muse 4",
                                // "Akun Muse 4", ...) TIDAK BOLEH
                                // tersimpan sebagai nama ubahan —
                                // itu sebab chip ke-4 menampilkan
                                // "Muse 4" di v3.9 (fallback
                                // panelName tersimpan sebagai nama
                                // pilihan, jadi tidak pernah dapat
                                // nama acak). Hapus nama ubahan,
                                // lalu beri nama acak baru.
                                if (DiskusiLogic.isDefaultProfileName(
                                        name)) {
                                    DiskusiState.clearPanelName(
                                            DiskusiActivity.this, index);
                                    refreshPanelNames();
                                    DiskusiState.setPanelRole(
                                            DiskusiActivity.this, index,
                                            roleInput.getText().toString());
                                    refreshTabs();
                                    renderTranscript();
                                    sendBroadcast(new Intent(ACTION_NAMES)
                                            .setPackage(getPackageName()));
                                    Toast.makeText(DiskusiActivity.this,
                                            "Nama default dihapus — panel "
                                                    + "diberi nama acak: "
                                                    + displayName(index),
                                            Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                // v3.9: nama panel HARUS unik — tidak
                                // boleh sama dengan panel lain (nama
                                // ubahan / nama profil / nama acak).
                                if (DiskusiLogic.isNameTaken(name,
                                        allPanelNames(), index)) {
                                    Toast.makeText(DiskusiActivity.this,
                                            "Nama \"" + name + "\" sudah "
                                                    + "dipakai panel lain — "
                                                    + "pilih nama lain.",
                                            Toast.LENGTH_LONG).show();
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
        info.setTextSize(14);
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
            pinLabel.setTextSize(14);
            pinLabel.setTextColor(AMBER);
            pinLabel.setPadding(0, dp(12), 0, dp(4));
            root.addView(pinLabel);
            TextView pinText = new TextView(this);
            pinText.setText(DiskusiLogic.preview(pinned));
            pinText.setTypeface(Typeface.MONOSPACE);
            pinText.setTextSize(14);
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
                    } else if (CMD_READ_COUNT.equals(cmd)) {
                        // v3.13: baca gabungan jumlah + teks untuk
                        // poll jawaban (lihat readLastWithCount).
                        readLastWithCountFromOwnPanel(
                                new ResultCallback() {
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
                    } else if (CMD_STOP_RELAY.equals(cmd)) {
                        // v3.12: instance lain minta rantai ini
                        // berhenti (tombol STOP bisa ditekan dari
                        // panel mana pun — tidak perlu buka tab
                        // pemilik rantai).
                        if (relayState == RELAY_RUNNING) {
                            stopRelay("Dihentikan dari panel "
                                    + displayName(from) + ".");
                        }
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
                    // v3.9: ganti nama panel langsung tercermin di
                    // transkrip (nama di-resolve saat tampil).
                    renderTranscript();
                } else if (ACTION_TRANSCRIPT.equals(action)) {
                    // v3.9: panel lain menambah jawaban — tampilkan
                    // ulang transkrip bersama.
                    renderTranscript();
                } else if (ACTION_EXIT.equals(action)) {
                    finish();
                } else if (ACTION_RELAY_STATE.equals(action)) {
                    boolean running = intent.getBooleanExtra(
                            EXTRA_RUNNING, false);
                    int owner = intent.getIntExtra(EXTRA_FROM, -1);
                    int mode = intent.getIntExtra(EXTRA_MODE, CHAIN_RELAY);
                    if (running && owner != panelIndex
                            && relayState == RELAY_IDLE) {
                        // v3.12: rantai jalan di instance lain —
                        // tombol STOP di instance INI pun bisa
                        // menghentikannya (CMD_STOP_RELAY). Tidak
                        // ada lagi perintah "buka tab X".
                        remoteRelayOwner = owner;
                        if (btnStop != null) {
                            btnStop.setVisibility(View.VISIBLE);
                        }
                        Toast.makeText(DiskusiActivity.this,
                                (mode == CHAIN_REVIEW ? "Review"
                                        : "Estafet")
                                        + " sedang jalan (dimulai dari panel "
                                        + displayName(owner)
                                        + ") — tekan STOP untuk "
                                        + "menghentikan.",
                                Toast.LENGTH_LONG).show();
                    } else if (!running) {
                        remoteRelayOwner = -1;
                        if (relayState == RELAY_IDLE
                                && btnStop != null) {
                            btnStop.setVisibility(View.GONE);
                        }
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
        filter.addAction(ACTION_TRANSCRIPT);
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
        it.putExtra(EXTRA_MODE, chainMode);
        sendBroadcast(it);
    }

    // ================= Kirim / baca via WebView SENDIRI =================

    /** v3.10: evaluateJavascript DENGAN batas waktu. Jalur panel
     *  sendiri di v3.7–v3.9 memanggil evaluateJavascript telanjang
     *  tanpa timeout — bila callback tidak pernah kembali (WebView
     *  sibuk / renderer mati / halaman dimuat ulang), alur
     *  menggantung selamanya dan kartu "Menjawab" tidak pernah
     *  berubah (itu panel akunzxc di ronde 1 video v3.9: satu-
     *  satunya panel yang jalurnya panel-sendiri, satu-satunya
     *  yang macet). Batas waktu di sini: callback dipanggil TEPAT
     *  SATU KALI — null bila timeout. Semua pemanggil
     *  panel-sendiri wajib lewat sini. */
    private void evalJsGuarded(final WebView wv, final String js,
            final long timeoutMs,
            final android.webkit.ValueCallback<String> cb) {
        if (wv == null) {
            cb.onReceiveValue(null);
            return;
        }
        final java.util.concurrent.atomic.AtomicBoolean done =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        final Runnable timeoutRun = new Runnable() {
            @Override
            public void run() {
                if (done.compareAndSet(false, true)) {
                    cb.onReceiveValue(null);
                }
            }
        };
        uiHandler.postDelayed(timeoutRun, timeoutMs);
        try {
            wv.evaluateJavascript(js,
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String raw) {
                            if (done.compareAndSet(false, true)) {
                                uiHandler.removeCallbacks(timeoutRun);
                                cb.onReceiveValue(raw);
                            }
                        }
                    });
        } catch (Exception e) {
            if (done.compareAndSet(false, true)) {
                uiHandler.removeCallbacks(timeoutRun);
                cb.onReceiveValue(null);
            }
        }
    }

    /** Kirim teks ke WebView panel instance ini. Hasil: "ok" |
     *  "no-input" | "no-webview" | "timeout" | "not-landed" |
     *  "type-failed" | "not-focused" | "error:<pesan>".
     *  v3.11 (riset GitHub — duclm1x1/Muse-Chat-MCP muse-driver.mjs
     *  + sunnycho100/ai-hub TEXT_INSERTION_RESEARCH.md + Kairo
     *  #28): komposer muse.ai adalah LEXICAL contenteditable, dan
     *  konfirmasi kirim v3.10 terbukti punya false positive (kotak
     *  kosong + ekor teks di body). Alur baru, DI DALAM proses
     *  panel ini (di sinilah WebView-nya hidup, jadi IME +
     *  KeyEvent asli bisa dipakai):
     *   1. WebView difokuskan (requestFocus) — IME commitText
     *      butuh fokus dokumen ("not-focused" bila gagal).
     *   2. Hitung pesan pengguna yang sama SEBELUM kirim.
     *   3. Fokus editor + kosongkan (museFocusEditorScript,
     *      kursor di akhir).
     *   4. Ketik dengan strategi percobaan ini (1=IME commitText,
     *      2=execCommand/setter menurut jenis komposer, 3=paste)
     *      lalu VERIFIKASI baca-balik isi komposer — harus sama
     *      dengan teks, kalau tidak "type-failed".
     *   5. Kirim dengan KeyEvent Enter ASLI (dispatchKeyEvent);
     *      bila tidak ditangani, klik tombol aksi terakhir lalu
     *      Control+Enter asli.
     *   6. "ok" HANYA bila pesan pengguna BARU dengan teks sama
     *      muncul di chat (jumlah sesudah > sebelum, poll maks
     *      3 detik) — kalau tidak "not-landed".
     *  Percobaan gagal ("type-failed"/"not-landed"/"timeout"/
     *  "not-focused") diulang sampai MAX_SEND_ATTEMPTS dengan
     *  STRATEGI BERBEDA tiap ulang (finishOwnAttempt) — baru lalu
     *  gagal jujur dengan sebab benar. */
    private void sendToOwnPanel(final String text,
            final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("no-webview");
            return;
        }
        // v3.11 (R5): panel HARUS fokus sebelum kirim — IME
        // commitText butuh WebView fokus + editor fokus. Ini
        // requestFocus di proses panel sendiri, BUKAN
        // bringSelfToFront (itu urusan ruangan, dan kini jalan
        // SESUDAH kirim selesai — lihat sendToPanelAttempt).
        if (!wv.requestFocus()) {
            onResult.onResult("not-focused");
            return;
        }
        sendOwnAttempt(text, onResult, 1);
    }

    /** Satu percobaan kirim ke panel sendiri (lihat sendToOwnPanel
     *  untuk alurnya). [attempt] 1-based; strategi ketik dipilih
     *  DiskusiLogic.sendStrategyForAttempt. */
    private void sendOwnAttempt(final String text,
            final ResultCallback onResult, final int attempt) {
        final WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("no-webview");
            return;
        }
        // Langkah 2: hitung pesan pengguna yang sama SEBELUM kirim.
        evalJsGuarded(wv,
                DiskusiAdapters.museUserMessageCountScript(text),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String rawBefore) {
                        String b = DiskusiAdapters.unquoteJs(rawBefore);
                        if (b == null) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "timeout");
                            return;
                        }
                        final int before = parseUserCount(b);
                        // v3.13: tangkap BASELINE PRA-KIRIM sebelum
                        // pesan diketik — jawaban terakhir + jumlah
                        // pesan asisten SEBELUM Enter. Ditulis ke
                        // disk (DiskusiState) supaya poll di ruangan
                        // (proses lain) memakai baseline ini, bukan
                        // membaca sesudah "ok" (baca sesudah kirim
                        // bisa terlambat melewati jawaban AI bila
                        // WebView panel sudah di latar — itu akar
                        // gagal sistemik v3.12). Bila baca baseline
                        // gagal, kirim TETAP jalan (poll memakai
                        // jalan lama).
                        evalJsGuarded(wv,
                                DiskusiAdapters
                                        .museAssistantBaselineScript(),
                                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                                new android.webkit.ValueCallback<String>() {
                                    @Override
                                    public void onReceiveValue(
                                            String rawBase) {
                                        String rb = DiskusiAdapters
                                                .unquoteJs(rawBase);
                                        if (rb != null) {
                                            DiskusiAdapters
                                                    .AssistantBaseline ab =
                                                    DiskusiAdapters
                                                    .parseAssistantBaseline(
                                                            rb);
                                            if (ab != null) {
                                                DiskusiState
                                                        .writeSendBaseline(
                                                                DiskusiActivity
                                                                        .this,
                                                                panelIndex,
                                                                ab.text,
                                                                ab.count);
                                            }
                                        }
                                        focusEditorAndType(wv, text,
                                                attempt, before, onResult);
                                    }
                                });
                    }
                });
    }

    /** Langkah 3: fokus editor + kosongkan, lalu lanjut ketik
     *  (typeOwnPanel). Dipisah dari sendOwnAttempt supaya langkah
     *  2 (tangkap baseline pra-kirim, v3.13) bisa disisipkan
     *  sebelumnya tanpa menumpuk callback. */
    private void focusEditorAndType(final WebView wv, final String text,
            final int attempt, final int before,
            final ResultCallback onResult) {
        evalJsGuarded(wv,
                DiskusiAdapters.museFocusEditorScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String rawFocus) {
                        String f = DiskusiAdapters.unquoteJs(rawFocus);
                        if (f == null) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "timeout");
                        } else if ("no-input".equals(f)) {
                            onResult.onResult("no-input");
                        } else if (!"ready".equals(f)) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "type-failed");
                        } else {
                            typeOwnPanel(wv, text, attempt, before,
                                    onResult);
                        }
                    }
                });
    }

    /** Langkah 4: ketik + verifikasi baca-balik isi komposer. */
    private void typeOwnPanel(final WebView wv, final String text,
            final int attempt, final int before,
            final ResultCallback onResult) {
        final String strategy =
                DiskusiLogic.sendStrategyForAttempt(attempt);
        if ("ime".equals(strategy)) {
            typeViaIme(wv, text, DiskusiLogic.IME_COMMIT_RETRIES,
                    new BoolCallback() {
                        @Override
                        public void onResult(boolean ok) {
                            if (!ok) {
                                finishOwnAttempt(text, onResult, attempt,
                                        "type-failed");
                                return;
                            }
                            verifyComposerText(wv, text, attempt, before,
                                    onResult);
                        }
                    });
            return;
        }
        // exec / paste: strategi JS — jenis komposer dicek dulu
        // supaya textarea memakai native setter eksplisit (strategi
        // "exec" di JS sendiri sudah element-aware).
        evalJsGuarded(wv, DiskusiAdapters.museComposerKindScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String rawKind) {
                        String kind = DiskusiAdapters.unquoteJs(rawKind);
                        String jsStrategy = strategy;
                        if ("exec".equals(strategy)
                                && "textarea".equals(kind)) {
                            jsStrategy = "setter";
                        }
                        evalJsGuarded(wv,
                                DiskusiAdapters.museTypeScript(text,
                                        jsStrategy),
                                DiskusiLogic.CMD_TIMEOUT_SEND_MS,
                                new android.webkit.ValueCallback<String>() {
                                    @Override
                                    public void onReceiveValue(
                                            String rawType) {
                                        String r = DiskusiAdapters
                                                .unquoteJs(rawType);
                                        if (r == null) {
                                            finishOwnAttempt(text,
                                                    onResult, attempt,
                                                    "timeout");
                                        } else if ("typed".equals(r)) {
                                            verifyComposerText(wv, text,
                                                    attempt, before,
                                                    onResult);
                                        } else if ("no-input".equals(r)) {
                                            onResult.onResult("no-input");
                                        } else {
                                            finishOwnAttempt(text,
                                                    onResult, attempt,
                                                    "type-failed");
                                        }
                                    }
                                });
                    }
                });
    }

    /** Verifikasi baca-balik: isi komposer HARUS sama dengan teks
     *  yang dikirim — kalau tidak, strategi ketik itu gagal
     *  (Lexical tidak memperbarui modelnya) dan percobaan
     *  dinyatakan "type-failed". Lalu lanjut langkah 5 (Enter). */
    private void verifyComposerText(final WebView wv, final String text,
            final int attempt, final int before,
            final ResultCallback onResult) {
        evalJsGuarded(wv, DiskusiAdapters.museComposerTextScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String got = DiskusiAdapters.unquoteJs(raw);
                        if (got == null) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "timeout");
                        } else if (!DiskusiAdapters.sameText(got, text)) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "type-failed");
                        } else {
                            sendEnterAndVerify(wv, text, attempt, before,
                                    onResult);
                        }
                    }
                });
    }

    /** Langkah 5+6: Enter ASLI lalu verifikasi pesan pengguna baru
     *  muncul. KeyEvent asli (dispatchKeyEvent) — BUKAN
     *  KeyboardEvent JS sintetis (diabaikan Lexical, R3). Bila
     *  Enter tidak ditangani WebView, klik tombol aksi terakhir
     *  lalu Control+Enter asli. */
    private void sendEnterAndVerify(final WebView wv, final String text,
            final int attempt, final int before,
            final ResultCallback onResult) {
        if (dispatchEnterKey(wv, false)) {
            pollUserMessageLanded(wv, text, attempt, before,
                    SystemClock.uptimeMillis()
                            + DiskusiLogic.SEND_VERIFY_TIMEOUT_MS,
                    onResult);
            return;
        }
        evalJsGuarded(wv, DiskusiAdapters.museSendActionScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        dispatchEnterKey(wv, true);
                        pollUserMessageLanded(wv, text, attempt, before,
                                SystemClock.uptimeMillis()
                                        + DiskusiLogic
                                        .SEND_VERIFY_TIMEOUT_MS,
                                onResult);
                    }
                });
    }

    /** Poll jumlah pesan pengguna: "ok" HANYA bila jumlah sesudah
     *  Enter LEBIH BESAR dari sebelum kirim. Batas 3 detik — lalu
     *  "not-landed" (pesan tidak pernah masuk ke chat). */
    private void pollUserMessageLanded(final WebView wv,
            final String text, final int attempt, final int before,
            final long deadlineMs, final ResultCallback onResult) {
        evalJsGuarded(wv,
                DiskusiAdapters.museUserMessageCountScript(text),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String c = DiskusiAdapters.unquoteJs(raw);
                        if (c != null && parseUserCount(c) > before) {
                            onResult.onResult("ok");
                            return;
                        }
                        if (c == null) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "timeout");
                            return;
                        }
                        if (SystemClock.uptimeMillis() >= deadlineMs) {
                            finishOwnAttempt(text, onResult, attempt,
                                    "not-landed");
                            return;
                        }
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (panelWebView == null) {
                                    onResult.onResult("no-webview");
                                    return;
                                }
                                pollUserMessageLanded(panelWebView, text,
                                        attempt, before, deadlineMs,
                                        onResult);
                            }
                        }, DiskusiLogic.SEND_VERIFY_POLL_MS);
                    }
                });
    }

    /** Akhiri satu percobaan kirim panel-sendiri: gagal yang bisa
     *  diulang ("type-failed"/"not-landed"/"timeout"/"not-focused")
     *  dicoba lagi sampai MAX_SEND_ATTEMPTS dengan STRATEGI KETIK
     *  BERBEDA (attempt+1); "no-input"/"no-webview"/"error:*"
     *  diteruskan langsung (mengulang tidak membantu). */
    private void finishOwnAttempt(final String text,
            final ResultCallback onResult, final int attempt,
            String result) {
        if (("not-landed".equals(result) || "timeout".equals(result)
                || "type-failed".equals(result)
                || "not-focused".equals(result))
                && attempt < DiskusiLogic.MAX_SEND_ATTEMPTS) {
            final int next = attempt + 1;
            uiHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    sendOwnAttempt(text, onResult, next);
                }
            }, DiskusiLogic.WARMUP_POLL_MS);
            return;
        }
        onResult.onResult(result);
    }

    /** v3.11: ketik lewat IME InputConnection — padanan WebView
     *  dari keyboard.insertText tepercaya di driver Playwright
     *  (jalur insertText CDP tidak tersedia di WebView Android).
     *  WebView harus fokus + editor harus fokus (museFocusEditor
     *  sudah jalan sebelum ini). commitText(text, 1) memasukkan
     *  teks lewat jalur IME yang DITERIMA Lexical (bukan cat DOM,
     *  bukan event sintetis). InputConnection bisa null bila
     *  WebView belum fokus — diulang beberapa kali. */
    private void typeViaIme(final WebView wv, final String text,
            final int triesLeft, final BoolCallback cb) {
        if (wv == null) {
            cb.onResult(false);
            return;
        }
        wv.requestFocus();
        android.view.inputmethod.InputConnection ic = null;
        try {
            ic = wv.onCreateInputConnection(
                    new android.view.inputmethod.EditorInfo());
        } catch (Exception e) {
            ic = null;
        }
        boolean ok = false;
        if (ic != null) {
            try {
                ok = ic.commitText(text, 1);
                try { ic.finishComposingText(); } catch (Exception e2) { /* abaikan */ }
            } catch (Exception e) {
                ok = false;
            }
        }
        if (ok) {
            cb.onResult(true);
            return;
        }
        if (triesLeft <= 1) {
            cb.onResult(false);
            return;
        }
        final int rest = triesLeft - 1;
        uiHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                typeViaIme(wv, text, rest, cb);
            }
        }, DiskusiLogic.IME_COMMIT_RETRY_MS);
    }

    /** v3.11: kirim KeyEvent Enter ASLI ke WebView (ACTION_DOWN +
     *  ACTION_UP) — tombol Enter tepercaya seperti penekanan
     *  keyboard fisik. Lexical menerima ini (driver memakai
     *  keyboard.press('Enter')); KeyboardEvent JS sintetis
     *  diabaikan (untrusted). [ctrl]=true = Control+Enter.
     *  Kembalikan true bila salah satu event ditangani. */
    private boolean dispatchEnterKey(WebView wv, boolean ctrl) {
        if (wv == null) return false;
        long now = SystemClock.uptimeMillis();
        int meta = ctrl ? KeyEvent.META_CTRL_ON : 0;
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN,
                KeyEvent.KEYCODE_ENTER, 0, meta);
        KeyEvent up = new KeyEvent(now, now, KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_ENTER, 0, meta);
        boolean d = false;
        boolean u = false;
        try { d = wv.dispatchKeyEvent(down); } catch (Exception e) { /* abaikan */ }
        try { u = wv.dispatchKeyEvent(up); } catch (Exception e) { /* abaikan */ }
        return d || u;
    }

    /** Parse hitungan "0"/"1"/... dari JS (aman: bukan angka -> 0). */
    private static int parseUserCount(String s) {
        if (s == null) return 0;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Baca pesan asisten terakhir dari WebView panel instance ini.
     *  v3.10: null = timeout (bukan ""), supaya pemanggil
     *  (pollAnswer / pollRelayAnswer) menjalankan jalur warm-up —
     *  sama seperti jalur broadcast yang memetakan "timeout" ke
     *  null. */
    private void readLastFromOwnPanel(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult(null);
            return;
        }
        evalJsGuarded(wv, DiskusiAdapters.museReadLastScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String r = DiskusiAdapters.unquoteJs(raw);
                        onResult.onResult(r == null ? null : r);
                    }
                });
    }

    /** "1" kalau panel instance ini sedang menjawab, "0" kalau tidak.
     *  v3.10: timeout = false (dulu callback bisa menggantung). */
    private void isGeneratingOwnPanel(final BoolCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult(false);
            return;
        }
        evalJsGuarded(wv, DiskusiAdapters.museIsGeneratingScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        onResult.onResult(
                                "1".equals(DiskusiAdapters.unquoteJs(raw)));
                    }
                });
    }

    /** v3.8: "ready" kalau kotak input chat panel ini terlihat
     *  (halaman sudah dimuat + bisa dikirimi), "not-ready" kalau
     *  tidak. Hanya membaca keberadaan elemen — bukan isi chat.
     *  v3.10: timeout = "not-ready" (dulu callback bisa
     *  menggantung). */
    private void isInputReadyOwnPanel(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("not-ready");
            return;
        }
        evalJsGuarded(wv, DiskusiAdapters.museInputReadyScript(),
                DiskusiLogic.CMD_TIMEOUT_READY_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String r = DiskusiAdapters.unquoteJs(raw);
                        onResult.onResult(
                                "1".equals(r) ? "ready" : "not-ready");
                    }
                });
    }

    /** v3.8: baca DRAF di kotak input chat panel ini — teks yang
     *  pengguna ketik sendiri tapi belum terkirim (maks 2000
     *  karakter), "" bila kosong. Hanya membaca KOTAK INPUT —
     *  bukan isi chat/pesan.
     *  v3.10: timeout = "" (dulu callback bisa menggantung). */
    private void readOwnComposerDraft(final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult("");
            return;
        }
        evalJsGuarded(wv, DiskusiAdapters.museComposerDraftScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String r = DiskusiAdapters.unquoteJs(raw);
                        onResult.onResult(r == null ? "" : r);
                    }
                });
    }

    // ================= Kirim / baca ke panel MANA PUN =================

    /** Kirim teks ke panel [index]. Hasil: "ok" | "ok-enter" |
     *  "no-input" | "error:<pesan>" | "no-webview" | "timeout" |
     *  "not-ready" (v3.8 — panel tidak bisa dihidupkan otomatis) |
     *  "not-landed" (v3.10 — pesan tidak masuk ke chat).
     *  v3.8: panel lain DIPANASKAN dulu (ensurePanelReady) sebelum
     *  perintah kirim dikirim — pengguna TIDAK PERNAH lagi disuruh
     *  buka tab panel itu manual. Selama pemanasan, kartu panel
     *  berstatus "Menyiapkan…".
     *  v3.10: "not-landed" / "timeout" diulang sampai
     *  MAX_SEND_ATTEMPTS percobaan total (1 kirim + 2 ulang) —
     *  tiap ulang memanaskan panel lagi (panel lain) sebelum
     *  mengirim. Baru sesudah itu gagal jujur dengan sebab benar
     *  ("not-landed"), bukan kartu "Menjawab" yang menggantung.
     *  v3.11: ulang "not-landed"/"type-failed" pindah KE DALAM
     *  proses panel (finishOwnAttempt, strategi ketik berbeda
     *  tiap ulang); ruangan hanya mengulang "timeout" IPC. */
    /** v3.12: antrean sekuensial — semua kirim/pemanasan
     *  antar-panel masuk lewat sini (lihat PanelJob di atas).
     *  sendToPanel HANYA mengantre; pekerja antrean (runQueue)
     *  menjalankan SATU pekerjaan dalam satu waktu. Pemanggil
     *  lama (dispatchSend, retryPanel, runTurn, runSummary)
     *  tidak berubah — mereka tetap memanggil sendToPanel. */
    private void sendToPanel(final int index, final String text,
            final ResultCallback onResult) {
        sendJobs.add(new PanelJob(PanelJob.KIND_SEND, index, text,
                onResult, null, 1));
        runQueue();
    }

    /** v3.12: antrekan pemanasan satu panel (dipakai pre-warm,
     *  keep-alive, review, poll jawaban, estafet) — dikerjakan
     *  pekerja antrean yang sama, sekuensial dengan kirim. */
    private void enqueueWarmJob(final int index,
            final ReadyCallback cb) {
        warmJobs.add(new PanelJob(PanelJob.KIND_WARM, index, null,
                null, cb, 0));
        runQueue();
    }

    /** Pekerja antrean: kirim didahulukan atas pemanasan yang
     *  masih antre (bukan yang sedang jalan). */
    private void runQueue() {
        if (queueBusy) return;
        PanelJob job = null;
        if (!sendJobs.isEmpty()) {
            job = sendJobs.remove(0);
        } else if (!warmJobs.isEmpty()) {
            job = warmJobs.remove(0);
        }
        if (job == null) return;
        queueBusy = true;
        queueJobIndex = job.index;
        if (job.kind == PanelJob.KIND_SEND) {
            executeSendJob(job);
        } else {
            executeWarmJob(job);
        }
    }

    /** Satu pekerjaan selesai — lanjutkan antrean. */
    private void finishJob() {
        queueBusy = false;
        queueJobIndex = -1;
        runQueue();
    }

    /** Kerjakan satu pekerjaan pemanasan: ensurePanelReady +
     *  laporkan ke pemanggil + perbarui strip koneksi. */
    private void executeWarmJob(final PanelJob job) {
        setConnState(job.index, DiskusiLogic.CONN_WARMING);
        ensurePanelReady(job.index, new ReadyCallback() {
            @Override
            public void onReady(boolean ready) {
                setConnState(job.index, ready
                        ? DiskusiLogic.CONN_LIVE
                        : DiskusiLogic.CONN_DEAD);
                if (job.warmCb != null) job.warmCb.onReady(ready);
                finishJob();
            }
        });
    }

    /** Kerjakan satu pekerjaan kirim (dulu sendToPanelAttempt).
     *  v3.12: panel sendiri HARUS di depan dulu (IME commitText
     *  butuh WebView fokus); panel lain dipanaskan dulu. Ruangan
     *  dibawa kembali ke depan HANYA bila antrean sudah kosong
     *  sesudah pekerjaan ini (finishSendJob) — pekerjaan berikut
     *  (bila ada) mengatur sendiri siapa yang di depan, jadi
     *  tidak ada kedipan pulang-pergi antar panel. */
    private void executeSendJob(final PanelJob job) {
        final int index = job.index;
        final String text = job.text;
        if (index == panelIndex) {
            bringSelfToFront();
            sendToOwnPanel(text, new ResultCallback() {
                @Override
                public void onResult(String result) {
                    maybeRetrySend(job, result);
                }
            });
            return;
        }
        final PanelResult r = resultFor(index);
        r.status = DiskusiLogic.STATUS_PREPARING;
        rebuildResultsStrip();
        setConnState(index, DiskusiLogic.CONN_WARMING);
        ensurePanelReady(index, new ReadyCallback() {
            @Override
            public void onReady(boolean ready) {
                if (!ready) {
                    setConnState(index, DiskusiLogic.CONN_DEAD);
                    finishSendJob(job, "not-ready");
                    return;
                }
                setConnState(index, DiskusiLogic.CONN_LIVE);
                // v3.11 (R5): JANGAN bawa ruangan ke depan di sini —
                // panel harus tetap di depan + FOKUS selama kirim
                // berjalan (IME commitText butuh fokus dokumen).
                PanelResult pr = resultFor(index);
                pr.status = DiskusiLogic.STATUS_SENDING;
                rebuildResultsStrip();
                sendCommand(index, CMD_SEND, text,
                        DiskusiLogic.CMD_TIMEOUT_SEND_MS,
                        new ResultCallback() {
                            @Override
                            public void onResult(String result) {
                                maybeRetrySend(job, result);
                            }
                        });
            }
        });
    }

    /** Hasil akhir satu pekerjaan kirim: perbarui strip koneksi,
     *  laporkan ke pemanggil, bawa ruangan ke depan bila antrean
     *  sudah kosong, lalu lanjutkan antrean. */
    private void finishSendJob(PanelJob job, String result) {
        if ("ok".equals(result) || "ok-enter".equals(result)) {
            setConnState(job.index, DiskusiLogic.CONN_LIVE);
        } else if ("not-ready".equals(result)
                || "timeout".equals(result)) {
            setConnState(job.index, DiskusiLogic.CONN_DEAD);
        }
        if (job.sendCb != null) job.sendCb.onResult(result);
        if (sendJobs.isEmpty() && warmJobs.isEmpty()) {
            bringSelfToFront();
        }
        finishJob();
    }

    /** v3.10: "timeout" = kirim belum terbukti — ulangi (maks
     *  MAX_SEND_ATTEMPTS) sesudah jeda singkat; hasil lain
     *  diteruskan apa adanya.
     *  v3.11: "not-landed" / "type-failed" TIDAK lagi diulang di
     *  sini — panel SUDAH mengulang 3x sendiri di dalam prosesnya
     *  (finishOwnAttempt) dengan STRATEGI KETIK BERBEDA tiap
     *  ulang (IME -> execCommand/setter -> paste). Mengulang lagi
     *  dari ruangan hanya mengulang cara yang sudah gagal.
     *  v3.12: ulang memakai pekerjaan yang sama (slot antrean
     *  tetap milik pekerjaan ini — tidak antre ulang dari
     *  belakang). */
    private void maybeRetrySend(final PanelJob job, String result) {
        if ("timeout".equals(result)
                && job.attempt < DiskusiLogic.MAX_SEND_ATTEMPTS) {
            final PanelJob retry = new PanelJob(PanelJob.KIND_SEND,
                    job.index, job.text, job.sendCb, null,
                    job.attempt + 1);
            warmupHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    executeSendJob(retry);
                }
            }, DiskusiLogic.WARMUP_POLL_MS);
            return;
        }
        finishSendJob(job, result);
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
     *  ke depan (bringSelfToFront di finishSendJob). Bila proses panel
     *  sudah hidup, ping langsung berbalas dan TIDAK ADA kedipan
     *  sama sekali. */
    private void wakePanel(final int index, final long deadline,
            final ReadyCallback cb) {
        if (!startPanelActivity(index)) {
            cb.onReady(false);
            return;
        }
        pollPingUntilReady(index, deadline, cb, 1,
                System.currentTimeMillis());
    }

    /** v3.12: satu-satunya tempat startActivity panel (dipakai
     *  wakePanel + re-wake) — false bila peluncuran gagal. */
    private boolean startPanelActivity(int index) {
        try {
            Intent it = new Intent(this, activityClassFor(index));
            it.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(it);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** v3.8: poll ping sampai "pong" (proses hidup) lalu cek siap;
     *  bila deadline lewat -> gagal.
     *  v3.12: bila sesudah WARMUP_REWAKE_AFTER_MS belum ada "pong"
     *  sama sekali, startActivity dikeluarkan LAGI (maks
     *  MAX_WAKE_ATTEMPTS) — peluncuran pertama bisa hilang saat
     *  sistem sibuk. */
    private void pollPingUntilReady(final int index,
            final long deadline, final ReadyCallback cb,
            final int wakeAttempts, final long wakeStartMs) {
        sendCommand(index, CMD_PING, null,
                DiskusiLogic.WARMUP_PING_TIMEOUT_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        if ("pong".equals(result)) {
                            checkPanelReady(index, deadline, cb);
                            return;
                        }
                        long now = System.currentTimeMillis();
                        if (now >= deadline) {
                            cb.onReady(false);
                            return;
                        }
                        if (wakeAttempts < DiskusiLogic.MAX_WAKE_ATTEMPTS
                                && now - wakeStartMs
                                        >= DiskusiLogic.WARMUP_REWAKE_AFTER_MS) {
                            startPanelActivity(index);
                            final int nextAttempts = wakeAttempts + 1;
                            warmupHandler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    pollPingUntilReady(index, deadline,
                                            cb, nextAttempts,
                                            System.currentTimeMillis());
                                }
                            }, DiskusiLogic.WARMUP_POLL_MS);
                            return;
                        }
                        final int sameAttempts = wakeAttempts;
                        final long sameWakeStart = wakeStartMs;
                        warmupHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                pollPingUntilReady(index, deadline, cb,
                                        sameAttempts, sameWakeStart);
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

    // ---------- Pemanasan awal + keep-alive (v3.12) ----------
    //
    // Hanya instance panel 0 (yang launchRoom tinggalkan di atas
    // = ruangan yang dilihat pengguna) yang memanaskan + menjaga
    // panel lain. Instance lain TIDAK memanaskan sendiri — bila
    // pengguna mengirim dari tab itu, kirimnya antre lewat
    // pekerja antrean instance itu sendiri.
    private final Runnable prewarmRunnable = new Runnable() {
        @Override
        public void run() {
            startPrewarmIfNeeded();
        }
    };

    /** v3.12: jadwalkan pemanasan awal 5 detik sesudah ruangan
     *  dibuka — memberi waktu peluncuran dingin launchRoom
     *  (semua proses panel baru mulai) selesai dulu, supaya
     *  ping pertama tidak langsung timeout + wake berulang yang
     *  tidak perlu. */
    private void schedulePrewarm() {
        if (panelIndex != 0) return;
        warmupHandler.removeCallbacks(prewarmRunnable);
        warmupHandler.postDelayed(prewarmRunnable, 5000L);
    }

    /** v3.12: pemanasan awal — panaskan semua panel lain yang
     *  LOGIN, satu per satu lewat antrean (tidak paralel — lihat
     *  PanelJob). Dipanggil sekali per sesi instance ini; kirim
     *  pengguna mendahului pemanasan yang masih antre. */
    private void startPrewarmIfNeeded() {
        if (panelIndex != 0 || prewarmStarted) return;
        prewarmStarted = true;
        for (int i = 0; i < profileCount; i++) {
            if (i == panelIndex) continue;
            if (!isPanelLoggedIn(i)) {
                setConnState(i, DiskusiLogic.CONN_NOT_LOGGED_IN);
                continue;
            }
            final int index = i;
            setConnState(index, DiskusiLogic.CONN_WARMING);
            enqueueWarmJob(index, new ReadyCallback() {
                @Override
                public void onReady(boolean ready) {
                    setConnState(index, ready
                            ? DiskusiLogic.CONN_LIVE
                            : DiskusiLogic.CONN_DEAD);
                }
            });
        }
        rebuildConnStrip();
    }

    /** v3.12: satu putaran keep-alive — ping semua panel lain
     *  yang login; yang tidak menjawab dipanaskan ulang lewat
     *  antrean. Hanya jalan bila instance ini sedang tampil
     *  (isResumed) — bila tidak, lewati putaran ini. Panel yang
     *  sedang dikerjakan antrean dilewati (jangan ganggu). */
    private void keepaliveTick() {
        if (panelIndex != 0 || !resumed) return;
        for (int i = 0; i < profileCount; i++) {
            if (i == panelIndex || !isPanelLoggedIn(i)) continue;
            if (i == queueJobIndex) continue;
            final int index = i;
            sendCommand(index, CMD_PING, null,
                    DiskusiLogic.WARMUP_PING_TIMEOUT_MS,
                    new ResultCallback() {
                        @Override
                        public void onResult(String result) {
                            if (!resumed) return;
                            if ("pong".equals(result)) {
                                setConnState(index,
                                        DiskusiLogic.CONN_LIVE);
                            } else {
                                setConnState(index,
                                        DiskusiLogic.CONN_DEAD);
                                enqueueWarmJob(index,
                                        new ReadyCallback() {
                                            @Override
                                            public void onReady(
                                                    boolean ready) {
                                                setConnState(index, ready
                                                        ? DiskusiLogic.CONN_LIVE
                                                        : DiskusiLogic.CONN_DEAD);
                                            }
                                        });
                            }
                        }
                    });
        }
    }

    private final Runnable keepaliveRunnable = new Runnable() {
        @Override
        public void run() {
            keepaliveTick();
            warmupHandler.postDelayed(this, DiskusiLogic.KEEPALIVE_MS);
        }
    };

    private void startKeepalive() {
        if (panelIndex != 0) return;
        warmupHandler.removeCallbacks(keepaliveRunnable);
        warmupHandler.postDelayed(keepaliveRunnable,
                DiskusiLogic.KEEPALIVE_MS);
    }

    private void stopKeepalive() {
        warmupHandler.removeCallbacks(keepaliveRunnable);
        warmupHandler.removeCallbacks(prewarmRunnable);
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

    /** v3.13: baca gabungan "jumlah\nteks" (jumlah pesan asisten +
     *  teks jawaban terakhir) dari panel [index] — dipakai poll
     *  jawaban supaya jawaban baru dikenali juga dari jumlah pesan
     *  yang naik walau teksnya sama persis dengan jawaban lama.
     *  null = panel tidak merespons (timeout). */
    private void readLastWithCountFromPanel(int index,
            final ResultCallback onResult) {
        if (index == panelIndex) {
            readLastWithCountFromOwnPanel(onResult);
            return;
        }
        sendCommand(index, CMD_READ_COUNT, null,
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new ResultCallback() {
                    @Override
                    public void onResult(String result) {
                        onResult.onResult(
                                "timeout".equals(result) ? null : result);
                    }
                });
    }

    /** v3.13: baca gabungan "jumlah\nteks" dari WebView panel
     *  instance ini. null = timeout (bukan ""), supaya pemanggil
     *  menjalankan jalur warm-up seperti readLastFromOwnPanel. */
    private void readLastWithCountFromOwnPanel(
            final ResultCallback onResult) {
        WebView wv = panelWebView;
        if (wv == null) {
            onResult.onResult(null);
            return;
        }
        evalJsGuarded(wv,
                DiskusiAdapters.museAssistantBaselineScript(),
                DiskusiLogic.CMD_TIMEOUT_READ_MS,
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String raw) {
                        String r = DiskusiAdapters.unquoteJs(raw);
                        onResult.onResult(r == null ? null : r);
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

    /** v3.12: gambar ulang strip "PANEL TERHUBUNG" dari
     *  connState[] — satu pil per panel: titik warna + nama +
     *  status (Terhubung / Menyiapkan… / Mati / Belum login).
     *  Warna ikut status, teks ikut tema (TEXT/MUTED). */
    private void rebuildConnStrip() {
        if (connRow == null) return;
        connRow.removeAllViews();
        for (int i = 0; i < profileCount; i++) {
            final int index = i;
            int conn = connState[i];
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(CARD2);
            bg.setStroke(dp(1), BORDER);
            bg.setCornerRadius(dp(16));
            pill.setBackground(bg);
            pill.setPadding(dp(10), dp(6), dp(10), dp(6));
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMargins(dp(6), 0, 0, 0);
            pill.setLayoutParams(lp);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    switchToPanel(index);
                }
            });
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(connColor(conn));
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp =
                    new LinearLayout.LayoutParams(dp(10), dp(10));
            dotLp.setMargins(0, 0, dp(6), 0);
            dot.setLayoutParams(dotLp);
            pill.addView(dot);
            TextView t = new TextView(this);
            t.setText(displayName(i) + " • "
                    + DiskusiLogic.connLabel(conn));
            t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            t.setTextSize(13);
            t.setTextColor(conn == DiskusiLogic.CONN_DEAD
                    ? RED : TEXT);
            t.setSingleLine(true);
            pill.addView(t);
            connRow.addView(pill);
        }
    }

    /** Warna titik status koneksi (ikut status, bukan tema). */
    private int connColor(int conn) {
        switch (conn) {
            case DiskusiLogic.CONN_LIVE: return GREEN;
            case DiskusiLogic.CONN_WARMING: return AMBER;
            case DiskusiLogic.CONN_DEAD: return RED;
            case DiskusiLogic.CONN_NOT_LOGGED_IN: return MUTED;
            default: return MUTED;
        }
    }

    /** v3.12: ubah status koneksi satu panel + gambar ulang
     *  strip (bila berubah). */
    private void setConnState(int index, int conn) {
        if (index < 0 || index >= connState.length) return;
        if (connState[index] != conn) {
            connState[index] = conn;
            rebuildConnStrip();
        }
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
            card.setPadding(dp(14), dp(10), dp(14), dp(10));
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
            name.setTextSize(15);
            name.setTextColor(TEXT);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(name);

            TextView status = new TextView(this);
            status.setText(DiskusiLogic.statusLabel(r.status));
            status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            status.setTextSize(14);
            status.setTextColor(statusColor(r.status));
            status.setPadding(0, dp(2), 0, dp(2));
            card.addView(status);

            TextView prev = new TextView(this);
            prev.setText(r.preview.isEmpty() ? "—" : r.preview);
            prev.setTypeface(Typeface.MONOSPACE);
            prev.setTextSize(14);
            prev.setTextColor(MUTED);
            // v3.8: cuplikan/alasan gagal membungkus sampai 4 baris,
            // BUKAN terpotong 2 baris di kartu sempit.
            prev.setMaxLines(4);
            prev.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(prev);

            if (r.status == DiskusiLogic.STATUS_FAILED) {
                Button retry = new Button(this);
                retry.setText("COBA LAGI");
                retry.setTextSize(12);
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
        // v3.9: RINGKASAN DISKUSI — bila minimal 2 panel sudah
        // menjawab, satu panel bisa diminta merangkum transkrip
        // (pola "Group Chat": ringkasan di akhir oleh satu agen).
        int answeredCount = 0;
        for (int i = 0; i < profileCount; i++) {
            PanelResult rr = resultFor(i);
            if (rr.fullAnswer != null
                    && !rr.fullAnswer.trim().isEmpty()) {
                answeredCount++;
            }
        }
        if (answeredCount >= 2) {
            Button summaryBtn = new Button(this);
            summaryBtn.setText("RINGKASAN DISKUSI");
            summaryBtn.setTextSize(14);
            summaryBtn.setBackground(outlineBtnBg(BLUE));
            summaryBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            summaryBtn.setAllCaps(false);
            summaryBtn.setTextColor(BLUE);
            summaryBtn.setMinHeight(0);
            summaryBtn.setMinimumHeight(0);
            summaryBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams sLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.setMargins(0, dp(2), 0, dp(6));
            summaryBtn.setLayoutParams(sLp);
            summaryBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSummaryDialog();
                }
            });
            resultsColumn.addView(summaryBtn);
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
                    int max = dp(260);
                    ViewGroup.LayoutParams lp =
                            resultsScroll.getLayoutParams();
                    lp.height = h > max ? max
                            : ViewGroup.LayoutParams.WRAP_CONTENT;
                    resultsScroll.setLayoutParams(lp);
                }
            });
        }
    }

    // ================= Transkrip bersama (v3.9) =================

    /** Tampilkan ulang transkrip bersama (gelembung chat: nama +
     *  jawaban, urutan). Nama panel di-resolve SAAT TAMPIL lewat
     *  displayName — ganti nama langsung tercermin tanpa
     *  buka-tutup ruangan. */
    private void renderTranscript() {
        if (transcriptColumn == null) return;
        transcriptColumn.removeAllViews();
        ArrayList<String[]> entries = DiskusiState.readTranscript(this);
        if (entries.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada diskusi — kirim pesan ke semua "
                    + "panel untuk memulai.");
            empty.setTypeface(Typeface.MONOSPACE);
            empty.setTextSize(13);
            empty.setTextColor(MUTED);
            empty.setPadding(dp(4), dp(4), dp(4), dp(4));
            transcriptColumn.addView(empty);
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            String[] e = entries.get(i);
            int p = -1;
            try {
                p = Integer.parseInt(e[0]);
            } catch (Exception ignored) {
            }
            String name = p < 0 ? "Kamu" : displayName(p);
            boolean isUser = p < 0;
            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(isUser ? CARD : CARD2);
            bg.setStroke(dp(1), isUser ? BLUE : BORDER);
            bg.setCornerRadius(dp(8));
            bubble.setBackground(bg);
            bubble.setPadding(dp(12), dp(8), dp(12), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(6));
            bubble.setLayoutParams(lp);
            TextView nameView = new TextView(this);
            nameView.setText(name);
            nameView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            nameView.setTextSize(13);
            nameView.setTextColor(isUser ? BLUE : GREEN);
            bubble.addView(nameView);
            TextView textView = new TextView(this);
            textView.setText(e[1]);
            textView.setTypeface(Typeface.MONOSPACE);
            textView.setTextSize(14);
            textView.setTextColor(TEXT);
            textView.setPadding(0, dp(2), 0, 0);
            bubble.addView(textView);
            transcriptColumn.addView(bubble);
        }
        // Gulir ke jawaban terbaru.
        if (transcriptScroll != null) {
            transcriptScroll.post(new Runnable() {
                @Override
                public void run() {
                    if (transcriptScroll != null) {
                        transcriptScroll.fullScroll(View.FOCUS_DOWN);
                    }
                }
            });
        }
    }

    /** Tambah satu entri ke transkrip bersama (simpan di disk +
     *  beri tahu semua instance panel supaya tampil ulang). */
    private void appendTranscriptEntry(int panelIndex, String text) {
        DiskusiState.appendTranscript(this, panelIndex, text);
        sendBroadcast(new Intent(ACTION_TRANSCRIPT)
                .setPackage(getPackageName()));
        renderTranscript();
    }

    /** Teks transkrip untuk disalin / diteruskan (nama di-resolve
     *  saat ini). */
    private String transcriptDisplayText() {
        ArrayList<String[]> entries = DiskusiState.readTranscript(this);
        String[] names = new String[entries.size()];
        String[] texts = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            int p = -1;
            try {
                p = Integer.parseInt(entries.get(i)[0]);
            } catch (Exception ignored) {
            }
            names[i] = p < 0 ? "Kamu" : displayName(p);
            texts[i] = entries.get(i)[1];
        }
        return DiskusiLogic.buildTranscriptText(names, texts);
    }

    private void copyTranscript() {
        String text = transcriptDisplayText();
        if (text.isEmpty()) {
            Toast.makeText(this, "Transkrip masih kosong.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(
                Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(
                    "Transkrip diskusi", text));
        }
        Toast.makeText(this, "Transkrip disalin.", Toast.LENGTH_SHORT)
                .show();
    }

    private void clearTranscriptDialog() {
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Hapus transkrip?")
                .setMessage("Seluruh transkrip ruangan dihapus. Mulai "
                        + "topik baru dari nol.")
                .setPositiveButton("Hapus",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                DiskusiState.clearTranscript(
                                        DiskusiActivity.this);
                                sendBroadcast(new Intent(ACTION_TRANSCRIPT)
                                        .setPackage(getPackageName()));
                                renderTranscript();
                                Toast.makeText(DiskusiActivity.this,
                                        "Transkrip dihapus.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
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
            Toast.makeText(this, chainName()
                            + " sedang jalan — hentikan dulu.",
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
                    "Semua panel yang dipilih belum login — "
                            + "login dulu, lalu coba lagi.",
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
        // v3.9: pesan pengguna masuk transkrip bersama (sebagai
        // "Kamu") supaya urutan diskusi lengkap.
        appendTranscriptEntry(-1, cleanText);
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
            // v3.10: reset poll ronde SEBELUMNYA dulu — ronde baru
            // harus mulai bersih (baseline/snapshot/staleCount
            // segar). Dulu stopAnswerPoll hanya dipanggil SESUDAH
            // kirim berhasil, jadi poll ronde 1 masih hidup dengan
            // baseline lama saat ronde 2 dikirim.
            stopAnswerPoll(index);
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
        // v3.10: reset poll lama dulu (lihat dispatchSend) — COBA
        // LAGI harus mengirim ulang bersih, bukan menumpuk poll.
        stopAnswerPoll(index);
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
        // v3.13: baseline PRA-KIRIM dari disk dulu — ditulis proses
        // panel sendiri SEBELUM Enter (lihat sendOwnAttempt langkah
        // 2). Baseline dari disk tidak mungkin berisi jawaban baru,
        // karena pesan belum dikirim saat baseline itu dibaca. Bila
        // tidak ada baseline di disk (kirim lama / jalur darurat),
        // pakai jalan lama: baca sesudah "ok".
        DiskusiState.SendBaseline diskBase =
                DiskusiState.readSendBaseline(this, index);
        if (diskBase.found) {
            poll.baseline = diskBase.text;
            poll.baselineCount = diskBase.count;
            poll.baselineSet = true;
            poll.lastSnapshot = poll.baseline;
            schedulePollTick(index, poll);
            return;
        }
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
            // v3.13: bila AI sempat terlihat menjawab, yang gagal
            // adalah PEMBACAAN (bukan kirimnya) — katakan begitu,
            // jangan "menunggu jawaban".
            r.failReason = poll.wasGenerating
                    ? DiskusiLogic.describeReadFailure(displayName(index))
                    : displayName(index)
                            + ": menunggu jawaban lebih dari 150 detik.";
            r.preview = r.failReason;
            rebuildResultsStrip();
            return;
        }
        // v3.13: baca gabungan "jumlah\nteks" — jawaban baru
        // dikenali juga dari jumlah pesan asisten yang naik walau
        // teksnya sama persis dengan jawaban lama (mis. AI menjawab
        // sapaan yang sama dua ronde berturut-turut).
        readLastWithCountFromPanel(index, new ResultCallback() {
            @Override
            public void onResult(String raw) {
                if (!poll.active) return;
                if (raw == null) {
                    // v3.8: panel tidak merespons di tengah poll —
                    // mungkin prosesnya dimatikan sistem. Coba
                    // PEMANASAN sekali (bukan gagal diam-diam):
                    // bila panel hidup lagi, lanjut poll di tick
                    // berikut (jawaban masih ada di riwayat chat).
                    // v3.12: pemanasan lewat antrean (bukan langsung)
                    // supaya tidak balapan dengan kirim/pemanasan
                    // lain yang sedang jalan.
                    if (!poll.warmupTried) {
                        poll.warmupTried = true;
                        enqueueWarmJob(index, new ReadyCallback() {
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
                DiskusiAdapters.AssistantBaseline ab =
                        DiskusiAdapters.parseAssistantBaseline(raw);
                final String snapshot = ab == null ? "" : ab.text;
                final int assistantCount = ab == null ? -1 : ab.count;
                if (snapshot.trim().isEmpty()) {
                    // v3.9: jawaban KOSONG — AI mungkin masih
                    // mengetik (cek tombol Stop) atau baca gagal.
                    // Jangan diam sampai 150 detik: bila AI tidak
                    // sedang menjawab dan kosong berulang, GAGAL
                    // dengan alasan jujur.
                    isGeneratingPanel(index, new BoolCallback() {
                        @Override
                        public void onResult(boolean generating) {
                            if (!poll.active) return;
                            if (generating) {
                                // v3.13: AI terbukti menjawab walau
                                // baca masih kosong — catat, supaya
                                // gagal-basi tidak menuduh kirimnya
                                // dan finishedByStop bisa jalan saat
                                // jawaban muncul lalu berhenti.
                                poll.wasGenerating = true;
                                poll.emptyCount = 0;
                                schedulePollTick(index, poll);
                            } else if (++poll.emptyCount
                                    >= DiskusiLogic.READ_EMPTY_FAIL_COUNT) {
                                stopAnswerPoll(index);
                                PanelResult r = resultFor(index);
                                r.status = DiskusiLogic.STATUS_FAILED;
                                r.failReason = DiskusiLogic
                                        .describeReadFailure(
                                                displayName(index));
                                r.preview = r.failReason;
                                rebuildResultsStrip();
                            } else {
                                schedulePollTick(index, poll);
                            }
                        }
                    });
                    return;
                }
                poll.emptyCount = 0;
                isGeneratingPanel(index, new BoolCallback() {
                    @Override
                    public void onResult(boolean generating) {
                        if (!poll.active) return;
                        poll.pollCount++;
                        if (generating) poll.wasGenerating = true;
                        // v3.13: jawaban BARU bila teksnya beda dari
                        // baseline pra-kirim, ATAU jumlah pesan
                        // asisten naik dari baseline (jumlah naik =
                        // pesan baru walau teksnya sama persis dengan
                        // jawaban lama — mis. dua sapaan identik
                        // berturut-turut).
                        boolean isNew = (!snapshot.trim().isEmpty()
                                && (!poll.baselineSet
                                        || !snapshot.equals(poll.baseline)))
                                || (poll.baselineCount >= 0
                                        && assistantCount >= 0
                                        && assistantCount
                                                > poll.baselineCount);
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
                        // v3.10: gagal CEPAT bila yang terbaca
                        // berulang adalah jawaban LAMA (bukan jawaban
                        // baru) dan AI tidak sedang menjawab — pesan
                        // hampir pasti tidak masuk ke chat panel.
                        // Tanpa ini, kartu "Menjawab" menggantung
                        // sampai timeout 150 detik (ronde 1-2 video
                        // v3.9: jawaban lama terbaca terus, AI diam).
                        // v3.13: dua pengaman — (a) masa tenggang
                        // STALE_GRACE_MS sejak poll dimulai: AI butuh
                        // waktu untuk mulai menjawab, jadi pengecekan
                        // basi sebelum itu tidak dihitung; (b) TIDAK
                        // PERNAH gagal-basi bila AI sempat terlihat
                        // menjawab di poll ini (wasGenerating) — AI
                        // terbukti merespons, jadi yang gagal adalah
                        // PEMBACAAN, bukan kirimnya (pesan sudah
                        // terverifikasi masuk di v3.11).
                        boolean pastGrace = System.currentTimeMillis()
                                - poll.startMs
                                >= DiskusiLogic.STALE_GRACE_MS;
                        if (!isNew && !generating && pastGrace
                                && !poll.wasGenerating) {
                            if (++poll.staleCount
                                    >= DiskusiLogic.STALE_POLLS_TO_FAIL) {
                                stopAnswerPoll(index);
                                PanelResult r = resultFor(index);
                                r.status = DiskusiLogic.STATUS_FAILED;
                                r.failReason = DiskusiLogic
                                        .describeStaleAnswer(
                                                displayName(index));
                                r.preview = r.failReason;
                                rebuildResultsStrip();
                                return;
                            }
                        } else {
                            poll.staleCount = 0;
                        }
                        // v3.9: selesai juga bila AI sempat menjawab
                        // lalu berhenti (finishedByStop) — jawaban
                        // yang sama dengan sebelumnya ("Hi beb!"
                        // dua kali) TIDAK LAGI membuat poll macet.
                        boolean finishedByStop = poll.pollCount >= 2
                                && !generating && poll.wasGenerating
                                && !snapshot.trim().isEmpty();
                        if ((poll.pollCount >= 2 && isNew
                                && poll.stableCount
                                        >= DiskusiLogic.STABLE_POLLS_TO_DONE)
                                || finishedByStop) {
                            stopAnswerPoll(index);
                            PanelResult r = resultFor(index);
                            r.status = DiskusiLogic.STATUS_DONE;
                            r.fullAnswer = snapshot;
                            r.preview = DiskusiLogic.preview(snapshot);
                            rebuildResultsStrip();
                            // v3.9: jawaban masuk transkrip bersama.
                            appendTranscriptEntry(index, snapshot);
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
            Toast.makeText(this, chainName()
                            + " sedang jalan — hentikan dulu.",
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
                .setPositiveButton("Lanjut",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                showReviewConfirmDialog(source[0]);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    /** v3.9: REVIEW BERANTAI — konfirmasi urutan pengoreksi.
     *  Jawaban sumber dikoreksi panel berikut, lalu koreksi itu
     *  dikoreksi panel berikutnya — tiap panel menerima jawaban
     *  sebelumnya (pola "Group Chat": semua melihat transkrip).
     *  Boros kuota: 1 jawaban penuh per panel pengoreksi. */
    private void showReviewConfirmDialog(final int source) {
        ArrayList<Integer> logged = loggedInIndices();
        int[] loggedArr = new int[logged.size()];
        for (int i = 0; i < loggedArr.length; i++) {
            loggedArr[i] = logged.get(i);
        }
        final int[] order = DiskusiLogic.reviewOrder(source, loggedArr);
        if (order.length == 0) {
            Toast.makeText(this,
                    "Butuh minimal 2 panel yang login untuk minta "
                            + "dikoreksi.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Jawaban ").append(displayName(source))
                .append(" akan dikoreksi berurutan oleh:\n");
        for (int i = 0; i < order.length; i++) {
            if (i > 0) sb.append(" → ");
            sb.append(displayName(order[i]));
        }
        sb.append("\n\nTiap panel menerima jawaban sebelumnya "
                + "untuk dikoreksi dan dibangun di atasnya. "
                + "Boros kuota: ").append(order.length)
                .append(" jawaban penuh (1 per panel).");
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Review berantai — jawaban "
                        + displayName(source) + "?")
                .setMessage(sb.toString())
                .setPositiveButton("Mulai review",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                runReview(source, order);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    /** v3.9: mulai review berantai — baca jawaban sumber, lalu
     *  jalankan rantai koreksi (1 ronde, urutan = semua panel
     *  login lain). */
    private void runReview(final int source, final int[] order) {
        if (!isPanelLoggedIn(source)) {
            Toast.makeText(DiskusiActivity.this,
                    "Panel " + displayName(source) + " belum login — "
                            + "login dulu, lalu coba lagi.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        // v3.8: panaskan panel sumber dulu (prosesnya mungkin mati),
        // lalu baca jawabannya — dengan ulangan bila belum ada.
        // v3.12: pemanasan lewat antrean (bukan langsung).
        enqueueWarmJob(source, new ReadyCallback() {
            @Override
            public void onReady(boolean ready) {
                if (!ready) {
                    Toast.makeText(DiskusiActivity.this,
                            "Tidak bisa membaca jawaban "
                                    + displayName(source)
                                    + " — panel tidak bisa dihidupkan. "
                                    + "Coba lagi — ruangan akan "
                                    + "memanaskan ulang panel ini.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                readReviewAnswer(source, order, 0);
            }
        });
    }

    /** v3.9: baca jawaban sumber untuk review — bila kosong, ulangi
     *  sampai 2x (4 detik sekali) sebelum gagal: AI mungkin masih
     *  menjawab, atau panel baru saja dihidupkan. */
    private void readReviewAnswer(final int source,
            final int[] order, final int attempt) {
        readLastFromPanel(source, new ResultCallback() {
            @Override
            public void onResult(String answer) {
                if (answer == null || answer.trim().isEmpty()) {
                    if (attempt < 2) {
                        uiHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                readReviewAnswer(source, order,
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
                String opening = DiskusiLogic.CORRECTION_PREFIX
                        + "\n\n" + forward;
                // Jawaban sumber juga masuk transkrip supaya urutan
                // diskusi lengkap (pengguna + sumber + koreksi).
                appendTranscriptEntry(source, answer);
                startChain(order, 1, opening, CHAIN_REVIEW);
            }
        });
    }

    // ================= Ringkasan diskusi (v3.9) =================
    //
    // Pola "Group Chat": sesudah semua panel menjawab (Parallel),
    // satu panel merangkum transkrip — poin utama, kesepakatan,
    // langkah berikutnya. Memakan 1 jawaban penuh panel yang
    // dipilih (peringatan di judul dialog).

    private void showSummaryDialog() {
        if (relayState == RELAY_RUNNING) {
            Toast.makeText(this, chainName()
                            + " sedang jalan — hentikan dulu.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final ArrayList<Integer> logged = loggedInIndices();
        if (logged.isEmpty()) {
            Toast.makeText(this,
                    "Tidak ada panel yang login untuk merangkum.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[logged.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = displayName(logged.get(i));
        }
        final int[] target = {logged.get(0)};
        AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Ringkasan diskusi (1 jawaban penuh) — "
                        + "dirangkum siapa?")
                .setSingleChoiceItems(names, 0,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                target[0] = logged.get(w);
                            }
                        })
                .setPositiveButton("Minta ringkasan",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                runSummary(target[0]);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    private void runSummary(final int target) {
        String transcriptText = transcriptDisplayText();
        if (transcriptText.isEmpty()) {
            Toast.makeText(this,
                    "Transkrip masih kosong — belum ada yang dirangkum.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String context = DiskusiState.sharedContext(this);
        String pinned = DiskusiState.pinnedConclusion(this);
        String role = DiskusiState.panelRole(this, target);
        String composed = DiskusiLogic.buildSendText(
                context, pinned, role,
                DiskusiLogic.buildSummaryRequest(transcriptText));
        PanelResult r = resultFor(target);
        r.status = DiskusiLogic.STATUS_SENDING;
        r.lastSentText = composed;
        showResultsStrip();
        // v3.10: reset poll lama dulu (lihat dispatchSend).
        stopAnswerPoll(target);
        sendToPanel(target, composed, new ResultCallback() {
            @Override
            public void onResult(String result) {
                PanelResult pr = resultFor(target);
                if ("ok".equals(result) || "ok-enter".equals(result)) {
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
            }
        });
    }

    // ================= Mode rantai: ESTAFET + REVIEW (v3.9) =================
    //
    // Mesin yang sama (startChain): pesan pembuka → panel pertama
    // di urutan → tunggu jawabannya selesai → teruskan TEKS jawaban
    // ke panel berikut (estafet: RELAY_PREFIX "lanjutkan/tanggapi";
    // review: REVIEW_PREFIX "koreksi dan bangun di atasnya") →
    // begitu sampai giliran habis (urutan × ronde). Berhenti
    // sendiri + tampilkan transkrip. STOP darurat kapan saja.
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
            Toast.makeText(this, chainName() + " sudah jalan.",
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
        warn.setTextSize(14);
        warn.setTextColor(RED);
        root.addView(warn);
        final TextView orderLabel = new TextView(this);
        orderLabel.setText("Urutan: (belum ada — ketuk nama panel di bawah)");
        orderLabel.setTypeface(Typeface.MONOSPACE);
        orderLabel.setTextSize(14);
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
            chip.setTextSize(13);
            chip.setBackground(outlineBtnBg(BORDER));
            chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            chip.setAllCaps(false);
            chip.setTextColor(logged ? TEXT : MUTED);
            chip.setMinHeight(0);
            chip.setMinimumHeight(0);
            chip.setMinWidth(dp(88));
            chip.setMaxWidth(dp(200));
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
        clearBtn.setTextSize(13);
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
        roundsLabel.setTextSize(14);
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
        totalHint.setTextSize(13);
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
                                startChain(orderArr, rounds[0], opening,
                                        CHAIN_RELAY);
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
    }

    /** v3.9: nama rantai yang sedang jalan (untuk pesan status). */
    private String chainName() {
        return chainMode == CHAIN_REVIEW ? "Review" : "Estafet";
    }

    /** v3.9: mulai satu RANTAI (estafet atau review berantai) —
     *  mesin yang sama: kirim pesan pembuka ke panel pertama,
     *  tunggu jawaban, teruskan TEKS jawaban ke panel berikut.
     *  Review = 1 ronde, pembuka = jawaban sumber yang
     *  dikoreksi; estafet = N ronde, pembuka = pesan pengguna. */
    private void startChain(int[] order, int rounds, String opening,
            int mode) {
        chainMode = mode;
        relayOrder.clear();
        for (int i = 0; i < order.length; i++) relayOrder.add(order[i]);
        relayRounds = rounds;
        relayTurnIndex = 0;
        relayTotalTurns = DiskusiLogic.relayTurns(order.length, rounds);
        relayPrevAnswer = "";
        relayState = RELAY_RUNNING;
        setRelayUiRunning(true);
        broadcastRelayState(true);
        StringBuilder sb = new StringBuilder(chainName() + " mulai: ");
        for (int i = 0; i < relayOrder.size(); i++) {
            if (i > 0) sb.append(" → ");
            sb.append(displayName(relayOrder.get(i)));
        }
        sb.append(", ").append(rounds).append(" ronde (")
                .append(relayTotalTurns).append(" giliran).");
        Toast.makeText(this, sb.toString(), Toast.LENGTH_LONG).show();
        // v3.8: komposer dikosongkan sesudah rantai dimulai (sama
        // seperti kirim paralel — pesan pembuka sudah dipakai).
        inputText.setText("");
        relayWarmupTried = false;
        relayEmptyCount = 0;
        relayWasGenerating = false;
        relayStaleCount = 0;
        runTurn(opening);
    }

    /** Satu giliran: kirim pesan ke panel urutan sekarang, lalu
     *  tunggu jawabannya. */
    private void runTurn(final String text) {
        if (relayState != RELAY_RUNNING) return;
        if (relayTurnIndex >= relayTotalTurns) {
            finishRelay(chainName() + " selesai — " + relayTotalTurns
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
        // v3.10: reset poll paralel panel ini dulu — giliran baru
        // tidak boleh tertukar dengan poll ronde sebelumnya.
        stopAnswerPoll(targetIndex);
        sendToPanel(targetIndex, composed, new ResultCallback() {
            @Override
            public void onResult(String result) {
                if (relayState != RELAY_RUNNING) return;
                if (!"ok".equals(result) && !"ok-enter".equals(result)) {
                    finishRelay(chainName() + " BERHENTI di giliran "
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
        // v3.13: baseline PRA-KIRIM dari disk dulu (lihat
        // startAnswerPoll) — bila ada, jangan baca lagi sesudah
        // "ok" (bisa terlambat melewati jawaban AI).
        DiskusiState.SendBaseline diskBase =
                DiskusiState.readSendBaseline(this, targetIndex);
        if (diskBase.found) {
            relayBaseline = diskBase.text;
            relayBaselineCount = diskBase.count;
            relayBaselineSet = true;
            relayLastSnapshot = diskBase.text;
            relayStableCount = 0;
            relayPollCount = 0;
            relayTurnStartMs = System.currentTimeMillis();
            relayWarmupTried = false;
            relayEmptyCount = 0;
            relayWasGenerating = false;
            relayStaleCount = 0;
            scheduleRelayPoll(targetIndex);
            return;
        }
        readLastFromPanel(targetIndex, new ResultCallback() {
            @Override
            public void onResult(String baseline) {
                if (relayState != RELAY_RUNNING) return;
                if (baseline == null) {
                    if (!relayWarmupTried) {
                        relayWarmupTried = true;
                        enqueueWarmJob(targetIndex,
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
                                            finishRelay(chainName()
                                                    + " BERHENTI di "
                                                    + "giliran "
                                                    + (relayTurnIndex + 1)
                                                    + " (" + targetName
                                                    + "): panel tidak "
                                                    + "merespons dan tidak "
                                                    + "bisa dihidupkan. "
                                                    + "Coba lagi — ruangan "
                                                    + "akan memanaskan ulang "
                                                    + "panel ini.");
                                        }
                                    }
                                });
                        return;
                    }
                    finishRelay(chainName() + " BERHENTI di giliran "
                            + (relayTurnIndex + 1) + " ("
                            + targetName + "): panel tidak "
                            + "merespons — mungkin prosesnya "
                            + "dimatikan sistem. Coba lagi — "
                            + "ruangan akan memanaskan ulang "
                            + "panel ini.");
                    return;
                }
                relayBaseline = baseline;
                relayBaselineSet = true;
                relayBaselineCount = -1;
                relayLastSnapshot = baseline;
                relayStableCount = 0;
                relayPollCount = 0;
                relayTurnStartMs = System.currentTimeMillis();
                relayWarmupTried = false;
                relayEmptyCount = 0;
                relayWasGenerating = false;
                relayStaleCount = 0;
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
            finishRelay(chainName() + " BERHENTI di giliran "
                    + (relayTurnIndex + 1) + " (" + targetName
                    + "): menunggu jawaban lebih dari 150 detik. "
                    + "Panel mungkin masih menjawab atau jawabannya "
                    + "tidak terbaca.");
            return;
        }
        // v3.13: baca gabungan "jumlah\nteks" (lihat pollAnswer) —
        // jawaban baru dikenali juga dari jumlah pesan asisten yang
        // naik walau teksnya sama persis dengan jawaban lama.
        readLastWithCountFromPanel(targetIndex, new ResultCallback() {
            @Override
            public void onResult(String raw) {
                if (relayState != RELAY_RUNNING) return;
                if (raw == null) {
                    // v3.8: panel hilang di tengah giliran — coba
                    // PEMANASAN sekali sebelum menghentikan estafet.
                    // v3.12: pemanasan lewat antrean (bukan langsung).
                    if (!relayWarmupTried) {
                        relayWarmupTried = true;
                        enqueueWarmJob(targetIndex,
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
                                            finishRelay(chainName()
                                                    + " BERHENTI di "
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
                    finishRelay(chainName() + " BERHENTI di giliran "
                            + (relayTurnIndex + 1) + " (" + targetName
                            + "): panel tidak merespons — mungkin "
                            + "prosesnya dimatikan sistem. Coba lagi — "
                            + "ruangan akan memanaskan ulang "
                            + "panel ini.");
                    return;
                }
                DiskusiAdapters.AssistantBaseline ab =
                        DiskusiAdapters.parseAssistantBaseline(raw);
                final String snapshot = ab == null ? "" : ab.text;
                final int assistantCount = ab == null ? -1 : ab.count;
                if (snapshot.trim().isEmpty()) {
                    // v3.9: jawaban KOSONG di tengah giliran —
                    // sama seperti poll paralel: bila AI tidak
                    // sedang menjawab dan kosong berulang, GAGAL
                    // dengan alasan jujur (bukan diam sampai
                    // 150 detik).
                    isGeneratingPanel(targetIndex, new BoolCallback() {
                        @Override
                        public void onResult(boolean generating) {
                            if (relayState != RELAY_RUNNING) return;
                            if (generating) {
                                // v3.13: AI terbukti menjawab walau
                                // baca masih kosong (lihat pollAnswer).
                                relayWasGenerating = true;
                                relayEmptyCount = 0;
                                relayHandler.postDelayed(self,
                                        DiskusiLogic.POLL_MS);
                            } else if (++relayEmptyCount
                                    >= DiskusiLogic.READ_EMPTY_FAIL_COUNT) {
                                finishRelay(chainName()
                                        + " BERHENTI di giliran "
                                        + (relayTurnIndex + 1) + " ("
                                        + targetName + "): jawaban tidak "
                                        + "terbaca sesudah "
                                        + DiskusiLogic.READ_EMPTY_FAIL_COUNT
                                        + "x baca ulang — mungkin DOM "
                                        + "halaman berubah. Tekan "
                                        + "COBA LAGI.");
                            } else {
                                relayHandler.postDelayed(self,
                                        DiskusiLogic.POLL_MS);
                            }
                        }
                    });
                    return;
                }
                relayEmptyCount = 0;
                isGeneratingPanel(targetIndex, new BoolCallback() {
                    @Override
                    public void onResult(boolean generating) {
                        if (relayState != RELAY_RUNNING) return;
                        relayPollCount++;
                        if (generating) relayWasGenerating = true;
                        // v3.13: jawaban BARU bila teksnya beda dari
                        // baseline pra-kirim, ATAU jumlah pesan
                        // asisten naik dari baseline (lihat pollAnswer).
                        boolean isNew = (!snapshot.trim().isEmpty()
                                && (!relayBaselineSet
                                        || !snapshot.equals(relayBaseline)))
                                || (relayBaselineCount >= 0
                                        && assistantCount >= 0
                                        && assistantCount
                                                > relayBaselineCount);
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
                        // v3.10: gagal CEPAT bila yang terbaca
                        // berulang adalah jawaban LAMA dan AI tidak
                        // sedang menjawab (lihat pollAnswer) — jangan
                        // biarkan giliran menggantung sampai 150 detik.
                        // v3.13: pengaman yang sama dengan poll
                        // paralel — masa tenggang STALE_GRACE_MS +
                        // TIDAK PERNAH gagal-basi bila AI sempat
                        // terlihat menjawab di giliran ini.
                        boolean pastGrace = System.currentTimeMillis()
                                - relayTurnStartMs
                                >= DiskusiLogic.STALE_GRACE_MS;
                        if (!isNew && !generating && pastGrace
                                && !relayWasGenerating) {
                            if (++relayStaleCount
                                    >= DiskusiLogic.STALE_POLLS_TO_FAIL) {
                                finishRelay(chainName()
                                        + " BERHENTI di giliran "
                                        + (relayTurnIndex + 1) + " ("
                                        + targetName + "): "
                                        + DiskusiLogic.describeStaleAnswer(
                                                targetName));
                                return;
                            }
                        } else {
                            relayStaleCount = 0;
                        }
                        // v3.9: selesai juga bila AI sempat menjawab
                        // lalu berhenti (lihat pollAnswer).
                        boolean finishedByStop = relayPollCount >= 2
                                && !generating && relayWasGenerating
                                && !snapshot.trim().isEmpty();
                        if ((relayPollCount >= 2 && isNew
                                && relayStableCount
                                        >= DiskusiLogic.STABLE_POLLS_TO_DONE)
                                || finishedByStop) {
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
        PanelResult r = resultFor(targetIndex);
        r.status = DiskusiLogic.STATUS_DONE;
        r.fullAnswer = answer;
        r.preview = DiskusiLogic.preview(answer);
        rebuildResultsStrip();
        // v3.9: jawaban giliran masuk transkrip bersama.
        appendTranscriptEntry(targetIndex, answer);
        relayPrevAnswer = answer;
        relayTurnIndex++;
        if (relayTurnIndex >= relayTotalTurns) {
            finishRelay(chainName() + " selesai — " + relayTotalTurns
                    + " giliran.");
            return;
        }
        // v3.9: jawaban sebelumnya diteruskan APA ADANYA ke panel
        // berikut — estafet: "lanjutkan/tanggapi"; review:
        // "koreksi dan bangun di atasnya".
        if (chainMode == CHAIN_REVIEW) {
            runTurn(DiskusiLogic.buildReviewTurnText(answer));
        } else {
            runTurn(DiskusiLogic.buildRelayTurnText(answer));
        }
    }

    /** STOP darurat (tombol) — berhenti kapan saja, tampilkan
     *  transkrip. */
    private void stopRelay(String reason) {
        if (relayState != RELAY_RUNNING) return;
        stopRelayInternal();
        relayState = RELAY_IDLE;
        setRelayUiRunning(false);
        broadcastRelayState(false);
        Toast.makeText(this, chainName() + " dihentikan. " + reason,
                Toast.LENGTH_LONG).show();
        showTranscriptDialog(chainName() + " dihentikan di giliran "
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

    /** Transkrip lengkap — tampil di dialog, bisa disalin.
     *  v3.9: dibaca dari DISK (DiskusiState) — lengkap dengan
     *  pesan pengguna + semua jawaban, nama di-resolve saat ini.
     *  Selesai review: bisa sematkan jawaban panel terakhir
     *  sebagai kesimpulan. */
    private void showTranscriptDialog(String status) {
        ArrayList<String[]> entries = DiskusiState.readTranscript(this);
        if (entries.isEmpty()) {
            AlertDialog d = DialogTheme.builder(this, isDarkTheme())
                    .setTitle("Transkrip diskusi")
                    .setMessage(status
                            + "\n\nBelum ada jawaban yang tercatat.")
                    .setPositiveButton("Tutup", null)
                    .show();
            DialogTheme.theme(d, BG, TEXT, GREEN, AMBER);
            return;
        }
        final String text = status + "\n\n" + transcriptDisplayText();
        ScrollView scroll = new ScrollView(this);
        TextView view = new TextView(this);
        view.setText(text);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(14);
        view.setTextColor(TEXT);
        view.setPadding(dp(16), dp(12), dp(16), dp(12));
        scroll.addView(view);
        AlertDialog.Builder b = DialogTheme.builder(this, isDarkTheme())
                .setTitle("Transkrip diskusi (" + entries.size()
                        + " pesan)")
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
                                            "Transkrip diskusi", text));
                                }
                                Toast.makeText(DiskusiActivity.this,
                                        "Transkrip disalin.",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                .setNegativeButton("Tutup", null);
        if (chainMode == CHAIN_REVIEW) {
            b.setNeutralButton("Sematkan kesimpulan",
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dlg, int w) {
                            // Jawaban panel TERAKHIR di transkrip.
                            ArrayList<String[]> e2 =
                                    DiskusiState.readTranscript(
                                            DiskusiActivity.this);
                            String last = "";
                            for (int i = e2.size() - 1; i >= 0; i--) {
                                int p = -1;
                                try {
                                    p = Integer.parseInt(e2.get(i)[0]);
                                } catch (Exception ignored) {
                                }
                                if (p >= 0 && e2.get(i)[1] != null
                                        && !e2.get(i)[1].trim().isEmpty()) {
                                    last = e2.get(i)[1];
                                    break;
                                }
                            }
                            if (last.isEmpty()) {
                                Toast.makeText(DiskusiActivity.this,
                                        "Belum ada jawaban panel untuk "
                                                + "disematkan.",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }
                            DiskusiState.setPinnedConclusion(
                                    DiskusiActivity.this, last);
                            Toast.makeText(DiskusiActivity.this,
                                    "Kesimpulan disematkan.",
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
        }
        DialogTheme.theme(b.show(), BG, TEXT, GREEN, AMBER);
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
