package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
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
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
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
 */
public class BrowserActivity extends Activity {

    private static final String UA_DESKTOP =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final int BG = 0xFF0B1210;
    private static final int TOOLBAR_BG = 0xFF0F1A15;
    private static final int BORDER = 0xFF2A4A3A;
    private static final int GREEN = 0xFF4ADE80;
    private static final int GREEN_DARK = 0xFF16A34A;
    private static final int TEXT = 0xFFEAFFF3;
    private static final int MUTED = 0xFF8AA696;

    private WebView webView;
    private String defaultUa;
    private int profileId;
    private String profileName;
    private Button floatBtn;
    private FrameLayout root;
    private TextView toolbarTitle;
    private TextView toolbarSub;
    private TextView toolbarLogo;
    private TextView bottomStatus;
    private boolean switching = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        profileId = getIntent().getIntExtra("profileId", 1);
        profileName = getIntent().getStringExtra("profileName");
        if (profileName == null) profileName = "Akun Muse " + profileId;

        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Toolbar pixel v1.2: logo M kotak + judul + tombol SELESAI 48dp.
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

        Button doneBtn = new Button(this);
        doneBtn.setText("◀ SELESAI");
        doneBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        doneBtn.setAllCaps(false);
        doneBtn.setTextSize(12);
        doneBtn.setTextColor(GREEN);
        GradientDrawable doneBg = new GradientDrawable();
        doneBg.setColor(TOOLBAR_BG);
        doneBg.setStroke(dp(2), GREEN);
        doneBg.setCornerRadius(0);
        doneBtn.setBackground(doneBg);
        doneBtn.setMinHeight(0);
        doneBtn.setMinimumHeight(0);
        LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        doneLp.setMargins(dp(10), 0, 0, 0);
        doneBtn.setLayoutParams(doneLp);
        doneBtn.setPadding(dp(12), 0, dp(12), 0);
        doneBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveCurrentAndFinish();
            }
        });
        toolbar.addView(doneBtn);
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
        bottomStatus = new TextView(this);
        bottomStatus.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bottomStatus.setTextSize(11);
        bottomStatus.setTextColor(GREEN);
        bottomStatus.setSingleLine(true);
        bottomStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bottomBar.addView(bottomStatus, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(bottomBar);

        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Tombol ganti profil mengambang, gaya pixel: kotak tajam (bukan bulat),
        // hijau solid, teks hitam tebal, bayangan halus via elevation.
        // Kecil 48dp, bisa digeser. Posisi default: kanan atas, di bawah toolbar
        // (bukan kanan bawah, supaya tidak menutupi tombol kirim di muse.ai).
        floatBtn = new Button(this);
        floatBtn.setText("⇄ AKUN");
        floatBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        floatBtn.setAllCaps(false);
        floatBtn.setTextSize(13);
        floatBtn.setTextColor(0xFF052E16);
        GradientDrawable floatBg = new GradientDrawable();
        floatBg.setColor(GREEN);
        floatBg.setStroke(dp(2), GREEN_DARK);
        floatBg.setCornerRadius(0);
        floatBtn.setBackground(floatBg);
        floatBtn.setMinHeight(0);
        floatBtn.setMinimumHeight(0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            floatBtn.setElevation(dp(4));
        }
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        flp.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        flp.topMargin = dp(64);
        flp.rightMargin = dp(12);
        floatBtn.setLayoutParams(flp);
        floatBtn.setPadding(dp(14), 0, dp(14), 0);
        attachDragAndTap(floatBtn);
        root.addView(floatBtn);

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

    private void updateToolbar() {
        if (toolbarLogo != null) toolbarLogo.setText("M" + profileId);
        if (toolbarTitle != null) toolbarTitle.setText(profileName);
        String mode = prefs(profileId).getString(MainActivity.KEY_MODE, "hp");
        if (toolbarSub != null) {
            toolbarSub.setText("M" + profileId + "  •  muse.ai  •  MODE " + ("pc".equals(mode) ? "PC" : "HP"));
        }
        if (bottomStatus != null) {
            String stored = prefs(profileId).getString(MainActivity.KEY_COOKIES, "");
            // v1.3: hitung cookie PENANDA LOGIN saja, bukan semua cookie.
            int c = LoginStatus.authCookieCount(stored);
            bottomStatus.setText("M" + profileId + "  •  muse.ai  •  MODE "
                    + ("pc".equals(mode) ? "PC" : "HP") + "  •  "
                    + (c > 0 ? "■ SESI TERSIMPAN (" + c + ")" : "○ BELUM LOGIN"));
        }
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
                }
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
    }

    /** Terapkan mode HP/PC profil ini: User-Agent + viewport. */
    private void applyMode() {
        String mode = prefs(profileId).getString(MainActivity.KEY_MODE, "hp");
        WebSettings s = webView.getSettings();
        if ("pc".equals(mode)) {
            s.setUserAgentString(UA_DESKTOP);
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(true);
        } else {
            s.setUserAgentString(defaultUa);
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(false);
        }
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
        final String[] items = new String[5];
        for (int i = 1; i <= 5; i++) {
            String mark = (i == profileId) ? "  (aktif)" : "";
            // v1.3: hitung cookie PENANDA LOGIN saja, bukan semua cookie.
            int c = LoginStatus.authCookieCount(
                    prefs(i).getString(MainActivity.KEY_COOKIES, ""));
            items[i - 1] = "Akun Muse " + i + (c > 0 ? " \u2022 " + c + " cookie sesi" : " \u2022 belum login") + mark;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pindah profil Muse")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switchProfile(which + 1);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------- Tombol mengambang: tap = pilih profil, drag = geser ----------

    private void attachDragAndTap(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int downLeft, downTop;
            boolean dragging = false;
            final int threshold = dp(10);

            @Override
            public boolean onTouch(View view, MotionEvent ev) {
                FrameLayout.LayoutParams lp =
                        (FrameLayout.LayoutParams) view.getLayoutParams();
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = ev.getRawX();
                        downY = ev.getRawY();
                        downLeft = lp.leftMargin;
                        downTop = lp.topMargin;
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = ev.getRawX() - downX;
                        float dy = ev.getRawY() - downY;
                        if (!dragging && (Math.abs(dx) > threshold || Math.abs(dy) > threshold)) {
                            dragging = true;
                        }
                        if (dragging) {
                            // Konversi margin kanan -> margin kiri agar bisa digeser bebas.
                            int parentW = root.getWidth();
                            int newLeft = downLeft + (int) dx;
                            // Saat pertama drag, leftMargin masih 0 karena gravity END.
                            if (lp.gravity == (android.view.Gravity.TOP | android.view.Gravity.END)) {
                                newLeft = parentW - view.getWidth() - dp(12) + (int) dx;
                                lp.gravity = android.view.Gravity.TOP | android.view.Gravity.START;
                                lp.rightMargin = 0;
                            }
                            int newTop = downTop + (int) dy;
                            newTop = Math.max(0, Math.min(newTop,
                                    Math.max(0, root.getHeight() - view.getHeight())));
                            newLeft = Math.max(0, Math.min(newLeft,
                                    Math.max(0, parentW - view.getWidth())));
                            lp.leftMargin = newLeft;
                            lp.topMargin = newTop;
                            view.setLayoutParams(lp);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!dragging) {
                            view.performClick();
                            showProfilePicker();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    // ---------- Lifecycle / Back ----------

    @Override
    protected void onPause() {
        super.onPause();
        saveCookies(profileId);
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    public void onBackPressed() {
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
