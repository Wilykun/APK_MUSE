package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * BrowserActivity - satu WebView per profil, cookie di-swap saat ganti profil.
 * Gaya: PIXEL / 8-bit - sudut kotak tajam, border blocky, tombol chunky,
 * aksen hijau di atas latar gelap, judul monospace tebal.
 *
 * Urutan ganti profil (WAJIB, tidak berubah):
 *  1. simpan cookie profil aktif,
 *  2. hapus semua cookie + storage WebView, tunggu callback selesai,
 *  3. pulihkan cookie profil tujuan, flush,
 *  4. baru load URL terakhir profil tujuan.
 *
 * Isolasi yang dijamin di sini: cookie per profil. localStorage / IndexedDB /
 * cache WebView TIDAK bisa dipisah per profil oleh API Android, jadi semuanya
 * dibersihkan saat pindah profil (lihat README). Sesi login Muse sendiri
 * berbasis cookie, jadi swap cookie sudah cukup untuk tetap login per profil.
 *
 * v1.5: status login DEFINITIF memakai sinyal halaman
 * (checkPageLoginStatus): setelah halaman selesai load, JavaScript memeriksa
 * tombol login yang terlihat (button/a/[role=button] berisi "Log in" /
 * "Sign in" / "Masuk"). Hanya boolean sudah-login/belum yang dibaca —
 * TIDAK ada isi chat/pesan yang diambil (bukan scraping, bukan otomasi).
 * Flag true hanya bila halaman TIDAK menampilkan tombol login DAN ada cookie
 * penanda login bernilai token. Transisi false->true mencatat waktu login +
 * riwayat (MainActivity.recordLoginEvent); true->false menghapus timestamp.
 * Pemilih profil menampilkan SEMUA profil (jumlah dinamis, tanpa batas).
 */
public class BrowserActivity extends Activity {

    // Palet tema v1.5 — field instance supaya bisa ganti MALAM/SIANG/SYSTEM
    // (MALAM = palet pixel lama; SIANG = terang). Diisi resolveTheme().
    private int BG;
    private int TOOLBAR_BG;
    private int BORDER;
    private int GREEN;
    private int GREEN_DARK;
    private int TEXT;
    private int MUTED;
    private int PRIMARY_BTN_TEXT;
    private boolean appliedDark;

    private WebView webView;
    private String defaultUa;
    private int profileId;
    private String profileName;
    private FrameLayout root;
    // Menu hamburger v1.5: panel turun + overlay penutup + item tema.
    private LinearLayout menuPanel;
    private View menuOverlay;
    private ImageView menuThemeIcon;
    private TextView menuThemeText;
    private boolean menuVisible = false;
    private AlertDialog pickerDialog;
    // Timer durasi login di dialog pindah profil (update tiap 1 detik).
    private android.os.Handler pickerTimerHandler = new android.os.Handler();
    private final java.util.Map<Integer, TextView> pickerTimerViews =
            new java.util.LinkedHashMap<Integer, TextView>();
    private final Runnable pickerTimerRunnable = new Runnable() {
        @Override public void run() {
            updatePickerTimers();
            pickerTimerHandler.postDelayed(this, 1000);
        }
    };
    private TextView toolbarTitle;
    private TextView toolbarSub;
    private TextView toolbarLogo;
    private TextView bottomStatus;
    // v1.6: avatar + uptime login realtime di bar status bawah (hanya
    // tampil saat profil SUDAH LOGIN; GONE saat belum login).
    private TextView bottomAvatar;
    private TextView bottomUptime;
    private android.os.Handler uptimeHandler = new android.os.Handler();
    private final Runnable uptimeRunnable = new Runnable() {
        @Override public void run() {
            updateBottomUptime();
            uptimeHandler.postDelayed(this, 1000);
        }
    };
    private boolean switching = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        profileId = getIntent().getIntExtra("profileId", 1);
        profileName = getIntent().getStringExtra("profileName");
        if (profileName == null) profileName = "Akun Muse " + profileId;

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Toolbar pixel v1.2/v1.5: logo M kotak + judul + tombol hamburger 48dp.
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        toolbar.setBackgroundColor(TOOLBAR_BG);
        toolbar.setPadding(dp(12), dp(10), dp(12), dp(10));

        TextView logo = new TextView(this);
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(14);
        logo.setTextColor(GREEN);
        logo.setGravity(android.view.Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(0xFF0F2A1E);
        logoBg.setStroke(dp(2), GREEN);
        logoBg.setCornerRadius(0);
        logo.setBackground(logoBg);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        logoLp.setMargins(0, 0, dp(10), 0);
        logo.setLayoutParams(logoLp);
        // Teks logo diisi di updateToolbar() (M1..M5, ikut ganti profil).
        logo.setId(View.generateViewId());
        toolbar.addView(logo);
        toolbarLogo = logo;

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleColLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleCol.setLayoutParams(titleColLp);

        toolbarTitle = new TextView(this);
        toolbarTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toolbarTitle.setTextSize(16);
        toolbarTitle.setTextColor(TEXT);
        toolbarTitle.setSingleLine(true);
        toolbarTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(toolbarTitle);

        toolbarSub = new TextView(this);
        toolbarSub.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toolbarSub.setTextSize(11);
        toolbarSub.setTextColor(GREEN);
        toolbarSub.setSingleLine(true);
        toolbarSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbarSub.setPadding(0, dp(2), 0, 0);
        titleCol.addView(toolbarSub);
        toolbar.addView(titleCol);
        updateToolbar();

        // v1.5: SATU tombol hamburger (3 garis) di pojok kanan atas toolbar.
        // Menggantikan tombol SELESAI di toolbar + tombol melayang AKUN
        // (keduanya kini jadi item di menu turun). Tidak menutupi konten.
        ImageButton menuBtn = new ImageButton(this);
        menuBtn.setImageResource(R.drawable.ic_menu);
        menuBtn.setColorFilter(GREEN);
        GradientDrawable menuBtnBg = new GradientDrawable();
        menuBtnBg.setColor(TOOLBAR_BG);
        menuBtnBg.setStroke(dp(2), GREEN);
        menuBtnBg.setCornerRadius(0);
        menuBtn.setBackground(menuBtnBg);
        menuBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams menuBtnLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        menuBtnLp.setMargins(dp(10), 0, 0, 0);
        menuBtn.setLayoutParams(menuBtnLp);
        menuBtn.setContentDescription("Menu");
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleMenu(); }
        });
        toolbar.addView(menuBtn);
        col.addView(toolbar);

        // Garis bawah toolbar: hijau, 2dp, tegas gaya pixel.
        View toolbarLine = new View(this);
        toolbarLine.setBackgroundColor(GREEN_DARK);
        toolbarLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        col.addView(toolbarLine);

        webView = new WebView(this);
        webView.setBackgroundColor(BG);
        LinearLayout.LayoutParams webLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        webView.setLayoutParams(webLp);
        col.addView(webView);

        // Bar status bawah v1.2 (bukan overlay): profil + mode + status sesi,
        // di bawah WebView supaya tidak menutupi konten apa pun.
        View bottomLine = new View(this);
        bottomLine.setBackgroundColor(GREEN_DARK);
        bottomLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2)));
        col.addView(bottomLine);

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(TOOLBAR_BG);
        bottomBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        // v1.6: avatar profil (kotak M1..Mn, sama seperti di daftar) +
        // uptime login realtime — keduanya GONE saat belum login, jadi
        // bar tetap persis seperti v1.5 untuk profil yang belum login.
        bottomAvatar = new TextView(this);
        bottomAvatar.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomAvatar.setTextSize(11);
        bottomAvatar.setTextColor(GREEN);
        bottomAvatar.setGravity(android.view.Gravity.CENTER);
        GradientDrawable bottomAvBg = new GradientDrawable();
        bottomAvBg.setColor(0xFF0F2A1E);
        bottomAvBg.setStroke(dp(2), GREEN);
        bottomAvBg.setCornerRadius(0);
        bottomAvatar.setBackground(bottomAvBg);
        bottomAvatar.setVisibility(View.GONE);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        avLp.setMargins(0, 0, dp(8), 0);
        bottomAvatar.setLayoutParams(avLp);
        bottomBar.addView(bottomAvatar);
        bottomStatus = new TextView(this);
        bottomStatus.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomStatus.setTextSize(11);
        bottomStatus.setTextColor(GREEN);
        bottomStatus.setSingleLine(true);
        bottomStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bottomBar.addView(bottomStatus, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottomUptime = new TextView(this);
        bottomUptime.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomUptime.setTextSize(11);
        bottomUptime.setTextColor(GREEN);
        bottomUptime.setSingleLine(true);
        bottomUptime.setVisibility(View.GONE);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        upLp.setMargins(dp(8), 0, 0, 0);
        bottomUptime.setLayoutParams(upLp);
        bottomBar.addView(bottomUptime);
        col.addView(bottomBar);

        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Menu turun hamburger v1.5 (menggantikan tombol melayang AKUN yang
        // DIHAPUS — tidak ada lagi tombol melayang yang menutupi konten).
        // Overlay di bawah toolbar: ketuk di luar panel menutup menu.
        menuOverlay = new View(this);
        menuOverlay.setBackgroundColor(0x40000000);
        menuOverlay.setVisibility(View.GONE);
        menuOverlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideMenu(); }
        });
        FrameLayout.LayoutParams ovLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ovLp.topMargin = dp(64);
        menuOverlay.setLayoutParams(ovLp);
        root.addView(menuOverlay);

        menuPanel = new LinearLayout(this);
        menuPanel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable menuBg = new GradientDrawable();
        menuBg.setColor(TOOLBAR_BG);
        menuBg.setStroke(dp(2), GREEN);
        menuBg.setCornerRadius(0);
        menuPanel.setBackground(menuBg);
        menuPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams menuLp = new FrameLayout.LayoutParams(
                dp(248), ViewGroup.LayoutParams.WRAP_CONTENT);
        menuLp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        menuLp.topMargin = dp(64);
        menuLp.rightMargin = dp(12);
        menuPanel.setLayoutParams(menuLp);
        buildMenuItems();
        root.addView(menuPanel);

        setContentView(root);

        setupWebView();
        applyMode();
        updateToolbar();
        // Pulihkan cookie profil ini, lalu buka URL terakhirnya.
        restoreCookies(profileId, new Runnable() {
            @Override
            public void run() {
                String url = prefs(profileId).getString(MainActivity.KEY_LAST_URL, MainActivity.HOME_URL);
                if (url == null || url.isEmpty()) url = MainActivity.HOME_URL;
                webView.loadUrl(url);
            }
        });
    }

    // ---------- Tema MALAM/SIANG/SYSTEM (v1.5) ----------

    private String themeMode() {
        return getSharedPreferences(MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private boolean isDarkTheme() {
        String m = themeMode();
        if ("dark".equals(m)) return true;
        if ("light".equals(m)) return false;
        int night = getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    private void resolveTheme() {
        appliedDark = isDarkTheme();
        if (appliedDark) {
            BG = 0xFF0B1210; TOOLBAR_BG = 0xFF0F1A15; BORDER = 0xFF2A4A3A;
            GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            TEXT = 0xFFEAFFF3; MUTED = 0xFF8AA696;
            PRIMARY_BTN_TEXT = 0xFF052E16;
        } else {
            BG = 0xFFF2F5F2; TOOLBAR_BG = 0xFFFFFFFF; BORDER = 0xFFC8D8CE;
            GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            PRIMARY_BTN_TEXT = 0xFFFFFFFF;
        }
    }

    private int themeIconRes() {
        String m = themeMode();
        if ("dark".equals(m)) return R.drawable.ic_moon;
        if ("light".equals(m)) return R.drawable.ic_sun;
        return R.drawable.ic_auto;
    }

    private void cycleTheme() {
        String cur = themeMode();
        String next = "system".equals(cur) ? "dark"
                : "dark".equals(cur) ? "light" : "system";
        getSharedPreferences(MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                .edit().putString(MainActivity.KEY_THEME, next).apply();
        recreate();
    }

    private void updateThemeIcon() {
        updateThemeMenuItem();
    }

    private void updateThemeMenuItem() {
        if (menuThemeIcon != null) {
            menuThemeIcon.setImageResource(themeIconRes());
            menuThemeIcon.setColorFilter(GREEN);
        }
        if (menuThemeText != null) {
            menuThemeText.setText("Tema: " + themeModeLabel());
        }
    }

    private String themeModeLabel() {
        String m = themeMode();
        if ("dark".equals(m)) return "Malam";
        if ("light".equals(m)) return "Siang";
        return "System";
    }

    private android.graphics.drawable.Drawable icon(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(20), dp(20));
        return d;
    }

    private android.graphics.drawable.Drawable iconSmall(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(16), dp(16));
        return d;
    }

    private void updateToolbar() {
        updateThemeIcon();
        if (toolbarLogo != null) toolbarLogo.setText("M" + profileId);
        if (toolbarTitle != null) toolbarTitle.setText(profileName);
        // v1.5: MODE HP/PC dihapus — WebView selalu mode HP.
        if (toolbarSub != null) {
            toolbarSub.setText("M" + profileId + "  •  muse.ai");
        }
        if (bottomStatus != null) {
            String stored = prefs(profileId).getString(MainActivity.KEY_COOKIES, "");
            boolean confirmed = prefs(profileId).getBoolean(
                    MainActivity.KEY_LOGIN_CONFIRMED, false);
            // v1.5: login = flag halaman DAN cookie penanda login bernilai token.
            int c = LoginStatus.isProfileLoggedIn(stored, confirmed)
                    ? LoginStatus.authCookieCount(stored) : 0;
            bottomStatus.setText("M" + profileId + "  •  muse.ai  •  "
                    + (c > 0 ? "SESI TERSIMPAN (" + c + ")" : "BELUM LOGIN"));
            bottomStatus.setCompoundDrawablesWithIntrinsicBounds(
                    iconSmall(c > 0 ? R.drawable.ic_check : R.drawable.ic_circle, GREEN),
                    null, null, null);
            bottomStatus.setCompoundDrawablePadding(dp(6));
        }
        // v1.6: avatar + uptime ikut status login terbaru (dipanggil juga
        // dari checkPageLoginStatus setiap kali flag berubah).
        updateBottomUptime();
    }

    /** v1.6: avatar + uptime login realtime di bar status bawah.
     *  Hanya tampil saat profil SUDAH LOGIN (flag halaman DAN cookie
     *  token, sinyal yang sama dengan status kartu). Saat BELUM login
     *  keduanya GONE — tidak pernah tampil 00:00:00. Dihitung dari
     *  KEY_LOGIN_SINCE yang sama dengan timer kartu profil. */
    private void updateBottomUptime() {
        if (bottomAvatar == null || bottomUptime == null) return;
        boolean logged = LoginStatus.isProfileLoggedIn(
                prefs(profileId).getString(MainActivity.KEY_COOKIES, ""),
                prefs(profileId).getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false));
        long since = prefs(profileId).getLong(MainActivity.KEY_LOGIN_SINCE, 0);
        if (!logged || since <= 0) {
            bottomAvatar.setVisibility(View.GONE);
            bottomUptime.setVisibility(View.GONE);
            return;
        }
        bottomAvatar.setText("M" + profileId);
        bottomAvatar.setVisibility(View.VISIBLE);
        bottomUptime.setVisibility(View.VISIBLE);
        bottomUptime.setText("LOGIN " + formatElapsed(System.currentTimeMillis() - since));
    }

    /** Timer uptime: update HANYA teks uptime tiap 1 detik. */
    private void startUptimeTimer() {
        uptimeHandler.removeCallbacks(uptimeRunnable);
        updateBottomUptime();
        uptimeHandler.postDelayed(uptimeRunnable, 1000);
    }

    private void stopUptimeTimer() {
        uptimeHandler.removeCallbacks(uptimeRunnable);
    }

    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        defaultUa = s.getUserAgentString();

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cm.setAcceptThirdPartyCookies(webView, true);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // Semua navigasi (termasuk login Google) tetap di dalam WebView.
                return false;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                    prefs(profileId).edit()
                            .putString(MainActivity.KEY_LAST_URL, url)
                            .putLong(MainActivity.KEY_LAST_OPENED, System.currentTimeMillis())
                            .apply();
                    saveCookies(profileId);
                    checkPageLoginStatus();
                }
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
    }

    // ---------- Menu hamburger (v1.5) ----------

    private LinearLayout menuItem(int iconRes, String text, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setOnClickListener(onClick);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(GREEN);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        ivLp.setMargins(0, 0, dp(12), 0);
        iv.setLayoutParams(ivLp);
        row.addView(iv);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(13);
        tv.setTextColor(TEXT);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View menuDivider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private void buildMenuItems() {
        menuPanel.removeAllViews();
        menuPanel.addView(menuItem(R.drawable.ic_back, "SELESAI",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        hideMenu();
                        saveCurrentAndFinish();
                    }
                }));
        menuPanel.addView(menuDivider());
        menuPanel.addView(menuItem(R.drawable.ic_switch, "PINDAH AKUN",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        hideMenu();
                        showProfilePicker();
                    }
                }));
        menuPanel.addView(menuDivider());
        // Item tema: ikon + teks ikut mode aktif (System/Malam/Siang).
        LinearLayout themeRow = menuItem(themeIconRes(),
                "Tema: " + themeModeLabel(),
                new View.OnClickListener() {
                    @Override public void onClick(View v) { cycleTheme(); }
                });
        menuThemeIcon = (ImageView) themeRow.getChildAt(0);
        menuThemeText = (TextView) themeRow.getChildAt(1);
        menuPanel.addView(themeRow);
    }

    private void toggleMenu() {
        if (menuVisible) hideMenu(); else showMenu();
    }

    private void showMenu() {
        if (menuPanel == null) return;
        updateThemeMenuItem();
        menuOverlay.setVisibility(View.VISIBLE);
        menuPanel.setVisibility(View.VISIBLE);
        menuVisible = true;
    }

    private void hideMenu() {
        if (menuPanel == null) return;
        menuOverlay.setVisibility(View.GONE);
        menuPanel.setVisibility(View.GONE);
        menuVisible = false;
    }

    /**
     * v1.5 — sinyal login KEDUA dari halaman (bukan nama cookie saja).
     * Dijalankan tiap halaman selesai load. JavaScript hanya memeriksa
     * tombol login yang TERLIHAT (button/a/[role=button]/submit berisi
     * "Log in"/"Sign in"/"Masuk") — isi chat/pesan TIDAK dibaca sama
     * sekali. Isi halaman chat yang kebetulan mengandung kata "masuk"
     * tidak ikut terhitung karena yang diperiksa hanya elemen klik,
     * bukan teks halaman mentah.
     * Flag true hanya bila halaman TIDAK menampilkan tombol login DAN ada
     * cookie penanda login bernilai token. Kalau DOM muse.ai ternyata
     * memakai elemen login yang tidak tertangkap selector ini, flag tetap
     * false (aman: status tampil BELUM LOGIN, pengguna tetap bisa memakai
     * WebView seperti biasa).
     */
    private void checkPageLoginStatus() {
        if (webView == null) return;
        String js = "(function(){var els=document.querySelectorAll('button,a,[role=button],input[type=submit]');"
                + "for(var i=0;i<els.length;i++){var t=((els[i].innerText||els[i].value||'').toLowerCase()).trim();"
                + "if(/log\\s*in|sign\\s*in|^masuk$/.test(t))return '0';}return '1';})()";
        webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String value) {
                if (value == null) return;
                String v = value.replace("\"", "").trim();
                boolean pageShowsLoggedOut = "0".equals(v);
                boolean wasConfirmed = prefs(profileId).getBoolean(
                        MainActivity.KEY_LOGIN_CONFIRMED, false);
                boolean confirmed = !pageShowsLoggedOut
                        && LoginStatus.authCookieCount(prefs(profileId)
                                .getString(MainActivity.KEY_COOKIES, "")) > 0;
                if (confirmed == wasConfirmed) {
                    updateToolbar();
                    return;
                }
                SharedPreferences.Editor e = prefs(profileId).edit()
                        .putBoolean(MainActivity.KEY_LOGIN_CONFIRMED, confirmed);
                if (confirmed) {
                    e.putLong(MainActivity.KEY_LOGIN_SINCE, System.currentTimeMillis());
                    e.apply();
                    MainActivity.recordLoginEvent(BrowserActivity.this, profileId);
                } else {
                    e.remove(MainActivity.KEY_LOGIN_SINCE).apply();
                }
                updateToolbar();
            }
        });
    }

    /** v1.5: WebView SELALU mode HP (User-Agent bawaan). Tombol MODE
     *  dihapus dari kartu atas permintaan Wily ("itu apaan dah"). */
    private void applyMode() {
        WebSettings s = webView.getSettings();
        s.setUserAgentString(defaultUa);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
    }

    private SharedPreferences prefs(int id) {
        return getSharedPreferences(MainActivity.PREF_PREFIX + id, MODE_PRIVATE);
    }

    // ---------- Cookie save / restore / clear ----------

    /** Simpan cookie muse.ai profil ini ke SharedPreferences privat. */
    private void saveCookies(int id) {
        CookieManager cm = CookieManager.getInstance();
        Map<String, String> byName = new LinkedHashMap<String, String>();
        for (String domain : new String[]{"https://muse.ai", "https://www.muse.ai"}) {
            String raw = cm.getCookie(domain);
            if (raw == null) continue;
            for (String part : raw.split(";")) {
                String t = part.trim();
                int eq = t.indexOf('=');
                if (eq > 0) byName.put(t.substring(0, eq).trim(), t);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String v : byName.values()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(v);
        }
        prefs(id).edit().putString(MainActivity.KEY_COOKIES, sb.toString()).apply();
        cm.flush();
    }

    /** Pulihkan cookie tersimpan profil ini ke WebView, lalu jalankan `after`. */
    private void restoreCookies(int id, final Runnable after) {
        String stored = prefs(id).getString(MainActivity.KEY_COOKIES, "");
        CookieManager cm = CookieManager.getInstance();
        if (stored == null || stored.trim().isEmpty()) {
            if (after != null) after.run();
            return;
        }
        // setCookie per cookie; tunggu yang terakhir selesai, lalu flush + lanjut.
        // Guard: callback bisa jalan sinkron di sebagian perangkat, jadi `after`
        // tidak boleh dieksekusi dua kali.
        final String[] parts = stored.split(";");
        final int[] done = {0};
        final boolean[] afterDone = {false};
        final Runnable runAfterOnce = new Runnable() {
            @Override
            public void run() {
                if (afterDone[0]) return;
                afterDone[0] = true;
                CookieManager.getInstance().flush();
                if (after != null) after.run();
            }
        };
        for (String rawPart : parts) {
            final String cookie = rawPart.trim();
            if (!cookie.contains("=")) {
                done[0]++;
                continue;
            }
            cm.setCookie("https://muse.ai", cookie, new ValueCallback<Boolean>() {
                @Override
                public void onReceiveValue(Boolean value) {
                    CookieManager.getInstance().setCookie(
                            "https://www.muse.ai", cookie, null);
                    done[0]++;
                    if (done[0] >= parts.length) runAfterOnce.run();
                }
            });
        }
        if (done[0] >= parts.length) runAfterOnce.run();
    }

    /** Hapus semua cookie + storage WebView, jalankan `after` setelah callback selesai. */
    private void clearWebViewData(final Runnable after) {
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(new ValueCallback<Boolean>() {
            @Override
            public void onReceiveValue(Boolean value) {
                WebStorage.getInstance().deleteAllData();
                if (webView != null) {
                    webView.clearCache(true);
                    webView.clearHistory();
                    webView.clearFormData();
                }
                CookieManager.getInstance().flush();
                if (after != null) after.run();
            }
        });
    }

    /** Ganti profil: simpan -> bersihkan (tunggu) -> pulihkan -> load URL tujuan. */
    private void switchProfile(final int targetId) {
        if (switching || targetId == profileId) return;
        switching = true;
        Toast.makeText(this, "Menyimpan sesi " + profileName + "...", Toast.LENGTH_SHORT).show();
        saveCookies(profileId);
        final String targetName = "Akun Muse " + targetId;
        clearWebViewData(new Runnable() {
            @Override
            public void run() {
                restoreCookies(targetId, new Runnable() {
                    @Override
                    public void run() {
                        profileId = targetId;
                        profileName = targetName;
                        applyMode();
                        updateToolbar();
                        String url = prefs(profileId).getString(
                                MainActivity.KEY_LAST_URL, MainActivity.HOME_URL);
                        if (url == null || url.isEmpty()) url = MainActivity.HOME_URL;
                        webView.loadUrl(url);
                        Toast.makeText(BrowserActivity.this,
                                "Beralih ke " + targetName, Toast.LENGTH_SHORT).show();
                        switching = false;
                    }
                });
            }
        });
    }

    private void showProfilePicker() {
        if (switching) return;
        // v1.5: tampilkan SEMUA profil (jumlah dinamis, tanpa batas) dengan
        // waktu login per baris. Dialog custom (bukan setItems) supaya
        // durasi login bisa berdetik realtime dan baris tidak kepotong.
        final int total = MainActivity.getProfileCount(this);
        pickerTimerViews.clear();

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 1; i <= total; i++) {
            list.addView(buildPickerRow(i));
            if (i < total) {
                View div = new View(this);
                div.setBackgroundColor(BORDER);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                dlp.setMargins(dp(8), dp(4), dp(8), dp(4));
                div.setLayoutParams(dlp);
                list.addView(div);
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);

        pickerDialog = new AlertDialog.Builder(this)
                .setTitle("Pindah profil Muse")
                .setView(scroll)
                .setNegativeButton("Batal", null)
                .create();
        pickerDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) {
                pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
            }
        });
        pickerDialog.show();
        startPickerTimer();
    }

    /** Satu baris dialog: nama + durasi login realtime / belum login +
     *  "Login sejak HH:mm" atau "Terakhir login: ...". Rapi di 360px:
     *  monospace 12sp/11sp, single-line + ellipsize, tidak bertumpuk. */
    private LinearLayout buildPickerRow(final int pid) {
        final SharedPreferences p = prefs(pid);
        final String stored = p.getString(MainActivity.KEY_COOKIES, "");
        final boolean confirmed = p.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED, false);
        final boolean loggedIn = LoginStatus.isProfileLoggedIn(stored, confirmed);
        final int c = loggedIn ? LoginStatus.authCookieCount(stored) : 0;
        final long since = p.getLong(MainActivity.KEY_LOGIN_SINCE, 0);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (pickerDialog != null) pickerDialog.dismiss();
                switchProfile(pid);
            }
        });

        TextView nameView = new TextView(this);
        nameView.setText("Akun Muse " + pid + (pid == profileId ? "  (aktif)" : ""));
        nameView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        nameView.setTextSize(14);
        nameView.setTextColor(pid == profileId ? GREEN : TEXT);
        nameView.setSingleLine(true);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(nameView);

        TextView statusView = new TextView(this);
        statusView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusView.setTextSize(12);
        statusView.setSingleLine(true);
        statusView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusView.setPadding(0, dp(2), 0, 0);
        if (loggedIn) {
            statusView.setTextColor(GREEN);
            statusView.setText(since > 0
                    ? "LOGIN " + formatElapsed(System.currentTimeMillis() - since)
                            + "  •  " + c + " cookie"
                    : "LOGIN --:--:--  •  " + c + " cookie");
            pickerTimerViews.put(pid, statusView);
        } else {
            statusView.setTextColor(MUTED);
            statusView.setText("Belum login");
        }
        row.addView(statusView);

        TextView subView = new TextView(this);
        subView.setTypeface(Typeface.MONOSPACE);
        subView.setTextSize(11);
        subView.setTextColor(MUTED);
        subView.setSingleLine(true);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subView.setPadding(0, dp(2), 0, 0);
        if (loggedIn && since > 0) {
            subView.setText("Login sejak " + new SimpleDateFormat("HH:mm",
                    Locale.getDefault()).format(new Date(since)));
            row.addView(subView);
        } else if (!loggedIn) {
            String hist = p.getString(MainActivity.KEY_LOGIN_HISTORY, "");
            if (hist != null && !hist.isEmpty()) {
                subView.setText("Terakhir login: " + hist.split("\\|")[0]);
                row.addView(subView);
            }
        }
        return row;
    }

    private void startPickerTimer() {
        pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
        updatePickerTimers();
        pickerTimerHandler.postDelayed(pickerTimerRunnable, 1000);
    }

    /** Update HANYA teks durasi di dialog (tiap 1 detik). */
    private void updatePickerTimers() {
        long now = System.currentTimeMillis();
        for (java.util.Map.Entry<Integer, TextView> e : pickerTimerViews.entrySet()) {
            long since = prefs(e.getKey()).getLong(MainActivity.KEY_LOGIN_SINCE, 0);
            TextView tv = e.getValue();
            if (since <= 0) {
                tv.setText("LOGIN --:--:--");
                continue;
            }
            String stored = prefs(e.getKey()).getString(MainActivity.KEY_COOKIES, "");
            boolean confirmed = prefs(e.getKey()).getBoolean(
                    MainActivity.KEY_LOGIN_CONFIRMED, false);
            int cc = LoginStatus.isProfileLoggedIn(stored, confirmed)
                    ? LoginStatus.authCookieCount(stored) : 0;
            tv.setText("LOGIN " + formatElapsed(now - since) + "  •  " + cc + " cookie");
        }
    }

    /** Format konsisten HH:MM:SS — sama dengan timer di kartu profil. */
    private static String formatElapsed(long ms) {
        long s = ms / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }



    // ---------- Lifecycle / Back ----------

    @Override
    protected void onPause() {
        super.onPause();
        stopUptimeTimer();
        saveCookies(profileId);
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedDark != isDarkTheme()) {
            recreate();
            return;
        }
        if (webView != null) webView.onResume();
        // v1.6: nyalakan lagi timer uptime saat kembali ke browser.
        startUptimeTimer();
    }

    @Override
    public void onBackPressed() {
        if (menuVisible) {
            hideMenu();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        saveCurrentAndFinish();
    }

    private void saveCurrentAndFinish() {
        saveCookies(profileId);
        if (webView != null) {
            String url = webView.getUrl();
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                prefs(profileId).edit()
                        .putString(MainActivity.KEY_LAST_URL, url)
                        .putLong(MainActivity.KEY_LAST_OPENED, System.currentTimeMillis())
                        .apply();
            }
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        pickerTimerHandler.removeCallbacks(pickerTimerRunnable);
        uptimeHandler.removeCallbacks(uptimeRunnable);
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
