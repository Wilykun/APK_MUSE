package com.wily.musemulti;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ProxyApply — menerapkan node proxy ke WebView aplikasi (v3.4).
 *
 * Mekanisme: androidx.webkit ProxyController (library androidx.webkit
 * 1.12.0, classes.jar ringkas di libs/webkit-slim.jar — hanya 121
 * kelas yang dipakai ProxyController/ProxyConfig/WebViewFeature, tanpa
 * androidx.core). setProxyOverride/clearProxyOverride bersifat
 * ASYNC (callback via Executor) dan PROSES-WIDE — SAMA seperti
 * CookieManager yang juga singleton se-proses. Karena itu penetapan
 * PER-PROFIL diterapkan dengan MENGGANTI override tiap kali browser
 * profil dibuka / pindah profil (BrowserActivity), dan tiap profil
 * di siklus refresh token tersembunyi (MainActivity). Ini JUJUR di
 * kode: tidak ada isolasi proxy per-WebView di Android — yang ada
 * hanya satu override aktif per proses.
 *
 * Keamanan / kejujuran:
 *  - applyForProfile HANYA memakai ProxyStore.resolveNode: global
 *    mati / "Langsung" / node hilang / tes terakhir GAGAL -> clear
 *    (direct). Sesi login TIDAK PERNAH diarahkan lewat node gagal.
 *  - Tidak ada node hardcode / proxy gratis bawaan — node HANYA dari
 *    input pengguna di halaman Proxy.
 *  - Proxy hanya berlaku untuk WebView aplikasi ini (bukan
 *    system-wide); clearProxy mengembalikan direct.
 *  - Callback onDone SELALU dipanggil (timeout 2 detik bila
 *    ProxyController tidak menjawab) supaya alur buka browser /
 *    refresh token tidak pernah menggantung.
 *  - Semua kegagalan (fitur tidak didukung WebView HP ini, exception)
 *    ditelan aman -> onDone tetap jalan, browsing lanjut direct.
 *    TIDAK ADA toggle palsu: bila PROXY_OVERRIDE tidak didukung,
 *    isSupported() false dan UI halaman Proxy menampilkannya.
 */
public final class ProxyApply {

    private ProxyApply() {}

    /** Timeout callback ProxyController (ms) — bila tidak menjawab,
     *  onDone tetap dipanggil supaya alur tidak menggantung. */
    private static final long APPLY_TIMEOUT_MS = 2000;

    /** Executor yang menjalankan callback di thread utama (aman di
     *  semua API level — Context.getMainExecutor() baru ada API 28). */
    private static Executor mainExecutor() {
        final Handler h = new Handler(Looper.getMainLooper());
        return new Executor() {
            @Override public void execute(Runnable r) {
                h.post(r);
            }
        };
    }

    /** True bila WebView di HP ini mendukung override proxy
     *  (PROXY_OVERRIDE). False bila tidak didukung / pengecekan
     *  gagal — pemanggil WAJIB menampilkan keadaan itu di UI, bukan
     *  berpura-pura proxy jalan. */
    public static boolean isSupported() {
        try {
            return WebViewFeature.isFeatureSupported(
                    WebViewFeature.PROXY_OVERRIDE);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Terapkan SATU node (atau null = direct) ke WebView proses ini.
     *  onDone selalu dipanggil (guard AtomicBoolean + timeout 2 detik
     *  bila callback ProxyController tidak pernah datang). */
    public static void applyNode(final Context ctx,
            final ProxyStore.Node node, final Runnable onDone) {
        final AtomicBoolean done = new AtomicBoolean(false);
        final Handler h = new Handler(Looper.getMainLooper());
        final Runnable once = new Runnable() {
            @Override public void run() {
                if (done.compareAndSet(false, true) && onDone != null) {
                    onDone.run();
                }
            }
        };
        h.postDelayed(once, APPLY_TIMEOUT_MS);
        try {
            if (!isSupported()) {
                h.post(once);
                return;
            }
            if (node == null) {
                ProxyController.getInstance().clearProxyOverride(
                        mainExecutor(), once);
                return;
            }
            String rule = ProxyStore.proxyRule(node);
            if (rule == null) {
                ProxyController.getInstance().clearProxyOverride(
                        mainExecutor(), once);
                return;
            }
            ProxyConfig config = new ProxyConfig.Builder()
                    .addProxyRule(rule)
                    .build();
            ProxyController.getInstance().setProxyOverride(
                    config, mainExecutor(), once);
        } catch (Exception ignored) {
            // ProxyController gagal (WebView tidak terpasang / rusak) —
            // browsing lanjut direct, onDone tetap jalan via timeout.
            h.post(once);
        }
    }

    /** Hapus override proxy (kembali direct). onDone selalu dipanggil. */
    public static void clearProxy(final Context ctx, final Runnable onDone) {
        applyNode(ctx, null, onDone);
    }

    /** Node efektif untuk satu profil (baca prefs, lewat
     *  ProxyStore.resolveNode — node gagal tes TIDAK PERNAH dipakai).
     *  null = direct. */
    public static ProxyStore.Node effectiveNode(Context ctx, int profileId) {
        try {
            SharedPreferences sp = MainActivity.settingsPrefs(ctx);
            boolean enabled = sp.getBoolean(MainActivity.KEY_PROXY_ENABLED, false);
            String nodesRaw = sp.getString(MainActivity.KEY_PROXY_NODES, "");
            String testsRaw = sp.getString(MainActivity.KEY_PROXY_TESTS, "");
            ArrayList<ProxyStore.Node> nodes = ProxyStore.parseNodes(nodesRaw);
            HashMap<Long, ProxyStore.TestResult> tests =
                    ProxyStore.parseTestResults(testsRaw);
            String assigned = MainActivity.profilePrefs(ctx, profileId)
                    .getString(MainActivity.KEY_PROXY_NODE, "");
            return ProxyStore.resolveNode(enabled, assigned, nodes, tests);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Terapkan node efektif satu profil (lihat effectiveNode).
     *  Dipakai BrowserActivity saat buka / pindah profil dan
     *  MainActivity saat refresh token tersembunyi. onDone selalu
     *  dipanggil — pemanggil lanjut memuat URL sesudahnya. */
    public static void applyForProfile(Context ctx, int profileId,
            Runnable onDone) {
        applyNode(ctx, effectiveNode(ctx, profileId), onDone);
    }

    /** Terapkan keadaan global SAAT INI (untuk toggle on/off di halaman
     *  Proxy): nyala -> pakai node profil yang sedang AKTIF di browser
     *  (KEY_ACTIVE_PROFILE; bila tidak ada browser terbuka, clear);
     *  mati -> clear (direct). onDone selalu dipanggil. */
    public static void applyGlobalState(Context ctx, Runnable onDone) {
        try {
            SharedPreferences sp = MainActivity.settingsPrefs(ctx);
            boolean enabled = sp.getBoolean(MainActivity.KEY_PROXY_ENABLED, false);
            if (!enabled) {
                clearProxy(ctx, onDone);
                return;
            }
            int active = sp.getInt(MainActivity.KEY_ACTIVE_PROFILE, -1);
            if (active <= 0) {
                clearProxy(ctx, onDone);
                return;
            }
            applyForProfile(ctx, active, onDone);
        } catch (Exception ignored) {
            clearProxy(ctx, onDone);
        }
    }
}
