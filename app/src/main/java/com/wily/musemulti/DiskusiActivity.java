package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.TextView;
import android.widget.Toast;

/**
 * DiskusiActivity — Ruangan Diskusi.
 *
 * v3.16 (7 Des 2026, permintaan Wily): ruangan kini HANYA tab +
 * panel — transkrip diskusi, kolom kirim ke semua panel, tombol
 * MINTA DIKOREKSI / ESTAFET / KONTEKS, Review berantai, Estafet,
 * RINGKASAN DISKUSI, dan konteks bersama DIHAPUS. Yang tersisa:
 * lima panel (profil Muse 1..5 yang login terpisah), tiap panel
 * satu tab dengan WebView chat akunnya sendiri; ketuk chip untuk
 * pindah ke panel lain (cepat, mulus, tanpa animasi); tekan lama
 * tab untuk ganti nama panel.
 *
 * ISOLASI — SATU PROSES PER PANEL: lima panel login ke situs yang
 * sama (muse.ai), dan cookie WebView dipakai bersama dalam satu
 * proses — lima panel dalam satu proses berarti satu login yang
 * sama. Jadi tiap panel adalah subclass Activity sendiri di
 * prosesnya sendiri (:space1..:space5, lihat manifest) dengan
 * folder data WebView sendiri. Pindah tab = startActivity ke
 * Activity panel tujuan dengan FLAG_ACTIVITY_REORDER_TO_FRONT.
 *
 * Komunikasi antar-instance panel kini hanya broadcast EKSPLISIT
 * (setPackage): DISKUSI_NAMES (ganti nama — semua instance
 * perbarui chip) dan DISKUSI_EXIT (Back — semua instance panel
 * finish, kembali ke dashboard). TIDAK ADA lagi perintah kirim /
 * baca / pemanasan antar-panel.
 *
 * KEJUJURAN: tiap panel menampilkan chat akunnya sendiri lewat
 * WebView-nya (tema web ikut tema aplikasi via WebDarkMode);
 * pengguna mengetik langsung di komposer muse.ai panel itu.
 * Tidak ada lagi kirim ke semua panel, jadi tidak ada lagi
 * "selesai menjawab" / kartu hasil / transkrip di ruangan ini.
 */
public class DiskusiActivity extends Activity {

    // ============ Broadcast antar-instance panel ============
    // v3.16: ruangan tidak lagi mengirim perintah antar-panel
    // (kirim ke semua / review / estafet / ringkasan dihapus atas
    // permintaan Wily) — yang tersisa hanya dua aksi: ganti nama
    // (semua instance perbarui chip) + keluar ruangan (semua
    // instance finish).
    static final String ACTION_NAMES = "com.wily.musemulti.DISKUSI_NAMES";
    static final String ACTION_EXIT = "com.wily.musemulti.DISKUSI_EXIT";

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
     * terbalik supaya panel 1 berakhir di atas) — tiap panel
     * menampilkan chat akunnya sendiri; pindah antar panel
     * lewat chip di ruangan.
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
    private int BORDER;
    private int GREEN;
    private int GREEN_DARK;
    private int GREEN_DEEP;
    private int TEXT;
    private int MUTED;
    private int AMBER;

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
            CARD = 0xE6121E19;
            BORDER = 0xFF2A4A3A; GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            GREEN_DEEP = 0xFF0F2A1E; TEXT = 0xFFEAFFF3; MUTED = 0xFFA9C6B4;
            AMBER = 0xFFFBBF24;
        } else {
            BG = 0xFFF2F5F2;
            CARD = 0xE6FFFFFF;
            BORDER = 0xFFC8D8CE; GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            GREEN_DEEP = 0xFFDCFCE7; TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            AMBER = 0xFFD97706;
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

    private int profileCount = 1;

    /** v3.7: generasi daftar profil saat panel ini dibuat (-1 =
     *  belum diisi). Berubah = id profil bergeser -> panel menutup
     *  sendiri di onResume. */
    private int createdGeneration = -1;








    // ---------- IPC ----------



    private BroadcastReceiver ipcReceiver;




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

    /** Nama semua panel (untuk cek nama ganda saat ganti nama). */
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
     *  LOGIN di chip. */
    private boolean isPanelLoggedIn(int index) {
        if (index < 0 || index >= profileCount) return false;
        try {
            StateStore pr = MainActivity.profilePrefs(
                    this, index + 1);
            return LoginStatus.isProfileLoggedIn(
                    pr.getString(MainActivity.KEY_COOKIES, ""),
                    pr.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED,
                            false));
        } catch (Exception ignored) {
            return false;
        }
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
        createdGeneration = MainActivity.settingsPrefs(this)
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
        // bergeser) -> tutup panel ini, jangan tampilkan profil
        // yang salah.
        int gen = MainActivity.settingsPrefs(this).getInt(MainActivity.KEY_PROFILE_GEN, 0);
        if (createdGeneration >= 0 && gen != createdGeneration) {
            Toast.makeText(this,
                    "Daftar profil berubah — Ruangan Diskusi ditutup "
                            + "supaya panel tidak tertukar.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (panelWebView != null) panelWebView.onResume();
        profileCount = Math.min(MainActivity.getProfileCount(this),
                DiskusiLogic.MAX_PANELS);
        if (profileCount < 1) profileCount = 1;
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
        if (panelWebView != null) panelWebView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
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



    private GradientDrawable outlineBtnBg(int borderColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), borderColor);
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
        // v3.14: kembali ke nama Ruangan Diskusi (halaman
        // Ruangan Virtual v3.12 dihapus atas permintaan Wily) —
        // ruangan + semua perbaikannya tetap sama.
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
                dp(48), dp(48));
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
        hint.setText("Ketuk chip untuk pindah ke panel akun lain.");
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


        setContentView(root);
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
        st.setAllowFileAccess(false);
        st.setAllowContentAccess(false);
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
                // v3.12: renderer mati — muat ulang WebView panel
                // INI langsung (login tersimpan di cookie, aman),
                // bukan menyuruh pengguna buka tab mana pun.
                Toast.makeText(DiskusiActivity.this,
                        "Panel " + displayName(panelIndex)
                                + " crash — panel dimuat ulang. "
                                + "Login aman.",
                        Toast.LENGTH_LONG).show();
                recreate(); // WebView renderer mati harus dibuat ulang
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

    /** Tekan lama tab → ganti nama panel. */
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
                                    refreshTabs();
                                    sendBroadcast(new Intent(ACTION_NAMES)
                                            .setPackage(getPackageName()),
                                            "com.wily.musemulti.permission.INTERNAL");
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
                                    refreshTabs();
                                    sendBroadcast(new Intent(ACTION_NAMES)
                                            .setPackage(getPackageName()),
                                            "com.wily.musemulti.permission.INTERNAL");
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


    // ================= IPC antar-proses =================

    private void registerIpcReceiver() {
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (ACTION_NAMES.equals(action)) {
                    // v3.16: ganti nama panel — semua instance
                    // perbarui chipnya.
                    refreshTabs();
                } else if (ACTION_EXIT.equals(action)) {
                    finish();
                }
            }
        };
        ipcReceiver = receiver;
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION_NAMES);
        filter.addAction(ACTION_EXIT);
        registerReceiver(receiver, filter,
                "com.wily.musemulti.permission.INTERNAL", null);
    }




    // ================= Back =================

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        WebView wv = panelWebView;
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
        } else {
            // Keluar ruangan: tutup SEMUA instance panel (broadcast),
            // bukan cuma yang ini — kalau tidak, Back hanya membuka
            // panel di bawahnya di tumpukan.
            sendBroadcast(new Intent(ACTION_EXIT)
                    .setPackage(getPackageName()),
                    "com.wily.musemulti.permission.INTERNAL");
            finish();
        }
    }
}
