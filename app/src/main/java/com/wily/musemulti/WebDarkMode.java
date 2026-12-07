package com.wily.musemulti;

import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * WebDarkMode — penerapan tema gelap/terang ke SATU WebView (v3.8).
 *
 * Dipakai DiskusiActivity (panel WebView) — BUG v3.7 (bukti HP Wily
 * 7 Des 2026 ~13:12 WIB + video 38 detik ~13:15 WIB): halaman
 * muse.ai di panel Diskusi tampil PUTIH padahal aplikasi mode
 * gelap. BrowserActivity punya mesin yang sama (v2.0–v2.2, TERBUKTI
 * di HP) tapi DiskusiActivity tidak memakainya sama sekali.
 *
 * SATU SUMBER KEBENARAN: string JS (DARK_MODE_JS / LIGHT_MODE_JS /
 * DARK_STATE_JS) TIDAK diduplikasi di sini — dipakai langsung dari
 * BrowserActivity (dibuat package-visible di v3.8). Logika apply di
 * sini adalah cerminan setia applyWebTheme() BrowserActivity:
 *  - GELAP: cek state dulu (injeksi HANYA bila state '0' — jangan
 *    menumpuk invert di atas native darkening), guard periodik
 *    1 detik menjaga gelap tetap menempel.
 *  - TERANG: hapus filter/observer + guard terang 0,5/1,5 detik
 *    yang membersihkan filter gelap yang telat masuk.
 *  - Native darkening: API 33+ setAlgorithmicDarkeningAllowed,
 *    API 29–32 setForceDark (diabaikan di Android 13+).
 *  - Semua diserialisasi lewat seq — apply() baru membatalkan
 *    semua guard/callback lama.
 *
 * CSS yang diinjeksikan HANYA berisi properti `filter` +
 * `background` (lihat BrowserActivity) — TIDAK ADA aturan layout
 * (position/margin/padding/display/transform/width/height/top/
 * left) — jadi tidak bisa menggeser layout halaman (penyelidikan
 * v3.0 tombol "...").
 */
public final class WebDarkMode {

    /** Pemasok jawaban "apakah tema aplikasi saat ini gelap". */
    public interface DarkCheck {
        boolean isDark();
    }

    private final WebView webView;
    private final DarkCheck check;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int seq = 0;

    private final Runnable darkGuard = new Runnable() {
        @Override
        public void run() {
            if (webView == null) return;
            final int s = seq;
            if (!check.isDark()) return;
            String url = null;
            try {
                url = webView.getUrl();
            } catch (Exception ignored) {
            }
            if (url == null || !(url.startsWith("http://")
                    || url.startsWith("https://"))) return;
            checkStateAndFix(s);
            if (check.isDark() && seq == s) {
                handler.postDelayed(this, 1000);
            }
        }
    };

    private final Runnable lightGuard = new Runnable() {
        @Override
        public void run() {
            if (webView == null) return;
            final int s = seq;
            if (check.isDark()) return;
            String url = null;
            try {
                url = webView.getUrl();
            } catch (Exception ignored) {
            }
            if (url == null || !(url.startsWith("http://")
                    || url.startsWith("https://"))) return;
            try {
                webView.evaluateJavascript(BrowserActivity.DARK_STATE_JS,
                        new ValueCallback<String>() {
                            @Override
                            public void onReceiveValue(String value) {
                                if (webView == null) return;
                                if (s != seq) return;
                                if (check.isDark()) return;
                                String v = value == null ? ""
                                        : value.replace("\"", "").trim();
                                // Filter invert kita masih menempel
                                // (injeksi gelap yang telat) -> bersihkan
                                // lagi. State '1' (native/tema situs)
                                // dibiarkan — LIGHT_MODE_JS hanya
                                // menghapus filter/observer kita.
                                if ("2".equals(v)) {
                                    try {
                                        webView.evaluateJavascript(
                                                BrowserActivity.LIGHT_MODE_JS,
                                                null);
                                    } catch (Exception ignored) {
                                    }
                                }
                            }
                        });
            } catch (Exception ignored) {
            }
        }
    };

    public WebDarkMode(WebView webView, DarkCheck check) {
        this.webView = webView;
        this.check = check;
    }

    /** Terapkan tema saat ini ke WebView (panggil di onPageFinished,
     *  onResume, dan sekali sesudah WebView dibuat). */
    public void apply() {
        if (webView == null) return;
        seq++;
        final int s = seq;
        cancelGuards();
        boolean dark = false;
        try {
            dark = check.isDark();
        } catch (Exception ignored) {
        }
        applyNativeDarkSetting(dark);
        if (dark) {
            checkStateAndFix(s);
            handler.postDelayed(darkGuard, 1000);
        } else {
            try {
                webView.evaluateJavascript(BrowserActivity.LIGHT_MODE_JS,
                        null);
            } catch (Exception ignored) {
            }
            handler.postDelayed(lightGuard, 500);
            handler.postDelayed(lightGuard, 1500);
        }
    }

    /** Batalkan semua guard/callback yang tertunda (onPageStarted,
     *  onPause, onDestroy). apply() berikutnya memulai dari nol. */
    public void cancel() {
        seq++;
        cancelGuards();
    }

    private void cancelGuards() {
        handler.removeCallbacks(darkGuard);
        handler.removeCallbacks(lightGuard);
    }

    /** Cek state gelap; bila '0' (tidak ada gelap yang terlihat)
     *  injeksikan DARK_MODE_JS sebagai fallback. */
    private void checkStateAndFix(final int s) {
        if (webView == null) return;
        try {
            webView.evaluateJavascript(BrowserActivity.DARK_STATE_JS,
                    new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if (webView == null) return;
                            if (s != seq) return;
                            boolean dark = false;
                            try {
                                dark = check.isDark();
                            } catch (Exception ignored) {
                            }
                            if (!dark) return;
                            String v = value == null ? ""
                                    : value.replace("\"", "").trim();
                            if ("0".equals(v)) {
                                try {
                                    webView.evaluateJavascript(
                                            BrowserActivity.DARK_MODE_JS,
                                            null);
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    /** Native darkening WebView sesuai API perangkat (sama seperti
     *  BrowserActivity.applyNativeDarkSetting). */
    private void applyNativeDarkSetting(boolean dark) {
        if (webView == null) return;
        try {
            WebSettings st = webView.getSettings();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                st.setAlgorithmicDarkeningAllowed(dark);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                st.setForceDark(dark
                        ? WebSettings.FORCE_DARK_ON
                        : WebSettings.FORCE_DARK_OFF);
            }
        } catch (Exception ignored) {
            // Perangkat/WebView lama tanpa API ini — injeksi CSS saja.
        }
    }

    // ---------- Akses tes (TestV38, tanpa Android) ----------

    /** String JS gelap (dari BrowserActivity — satu sumber). */
    public static String darkJs() {
        return BrowserActivity.DARK_MODE_JS;
    }

    /** String JS terang (dari BrowserActivity — satu sumber). */
    public static String lightJs() {
        return BrowserActivity.LIGHT_MODE_JS;
    }

    /** String JS cek state gelap (dari BrowserActivity). */
    public static String stateJs() {
        return BrowserActivity.DARK_STATE_JS;
    }

    /**
     * True bila string JS injeksi gelap mengandung aturan LAYOUT
     * (position/margin/padding/display/transform/width/height/
     * top/left/float) — aturan seperti itu bisa menggeser layout
     * halaman dan DILARANG (penyelidikan v3.0 tombol "...").
     * CSS injeksi yang sah hanya berisi `filter` + `background`.
     */
    public static boolean jsHasLayoutRules(String js) {
        if (js == null) return false;
        String s = js.toLowerCase(java.util.Locale.US);
        String[] bad = {
                "position:", "margin:", "padding:", "display:",
                "transform:", "width:", "height:", "top:", "left:",
                "float:", "right:", "bottom:"
        };
        for (int i = 0; i < bad.length; i++) {
            if (s.contains(bad[i])) return true;
        }
        return false;
    }
}
