package com.wily.musemulti;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

/**
 * TokenRestClient — sinkronisasi token TANPA WebView (v3.5).
 *
 * MEMBACA `usage.percent_used`, `resets_at`, `topup_balance` /
 * `topup_total` dari endpoint REST muse.ai dengan cookie sesi
 * profil yang tersimpan, lewat HttpURLConnection biasa.
 *
 * Endpoint dicoba BERURUTAN (daftar dari qybaihe/botark quota.ts,
 * didukung vutranHS/muse-cli `account_quota(cookies)` dan decompile
 * resmi csr0403p-bit/muse-aura-reverse — `GET /hatch/subscription`
 * + field `percent_used` / `topup_balance` / `topup_total`):
 *   /api/subscription
 *   /api/hatch/subscription
 *   /api/billing/subscription
 *   /api/hatch/usage
 *   /api/usage
 * Semua RELATIF ke origin muse.ai — TIDAK ADA host lain. Header
 * Cookie dibangun dari cookie profil tersimpan (KEY_COOKIES), dan
 * User-Agent adalah Chrome mobile (sama seperti WebView v3.3).
 *
 * KEJUJURAN: apakah sesi web (cookie browser) diterima endpoint
 * ini BELUM TERBUKTI di HP — dari VM, muse.ai mengembalikan 403
 * untuk request tanpa sesi. Bila SEMUA endpoint gagal/403, fungsi
 * ini mengembalikan null dan pemanggil (JobService / refresh
 * foreground) HARUS mempertahankan nilai lama + jalur DOM hidden
 * WebView (v3.0/v3.2). JANGAN PERNAH menampilkan angka palsu.
 *
 * Aturan akurasi (sama seperti DOM):
 *  - Token Gratis: % SAJA dari `usage.percent_used` (integer
 *    0–100; di luar itu ditolak). TIDAK ADA jumlah B/M/K.
 *  - Token Tambahan: `topup_balance` (sisa) + `topup_total`
 *    (total) -> % digunakan = (total - sisa) / total; hanya bila
 *    total > 0 dan sisa <= total.
 *  - Reset: `resets_at` (bila ada, format tanggal) — bila kosong,
 *    reset lama dipertahankan (bukan dihapus).
 *  - Nilai hanya ditulis bila respons JSON valid dan mengandung
 *    minimal satu field token; respons HTML / 4xx / 5xx / kosong
 *    -> null.
 */
public final class TokenRestClient {

    private TokenRestClient() {
    }

    /** Endpoint REST yang dicoba berurutan (relatif muse.ai). */
    public static final String[] REST_PATHS = {
            "/api/subscription",
            "/api/hatch/subscription",
            "/api/billing/subscription",
            "/api/hatch/usage",
            "/api/usage"
    };

    /** Hasil fetch yang valid (semua field boleh -1 = tidak ada). */
    public static final class Result {
        public int freePct = -1;
        public long topupRemaining = -1;
        public long topupTotal = -1;
        public String resetText = null;
        /** Endpoint yang akhirnya berhasil (untuk log/debug). */
        public String pathUsed = null;
    }

    /** Ambil token satu profil via REST. Mengembalikan null bila
     *  semua endpoint gagal / respons tidak valid. */
    public static Result fetchForProfile(Context ctx, int profileId) {
        SharedPreferences prefs = MainActivity.profilePrefs(ctx, profileId);
        String cookies = prefs.getString(MainActivity.KEY_COOKIES, "");
        if (cookies == null || cookies.trim().isEmpty()) return null;
        for (String path : REST_PATHS) {
            Result r = fetchPath(cookies, path);
            if (r != null) {
                r.pathUsed = path;
                return r;
            }
        }
        return null;
    }

    /** Satu percobaan GET ke satu path. null = gagal/tidak valid. */
    static Result fetchPath(String cookies, String path) {
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://muse.ai" + path);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    ProfileStats.chromeUserAgent(null));
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Cookie", cookies);
            c.setInstanceFollowRedirects(false);
            int code = c.getResponseCode();
            if (code != 200) return null;
            String contentType = c.getContentType();
            if (contentType != null
                    && contentType.contains("text/html")) {
                return null;
            }
            InputStream in = c.getInputStream();
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, "UTF-8"));
                if (sb.length() > 256 * 1024) return null;
            }
            String json = sb.toString().trim();
            if (json.isEmpty() || !json.startsWith("{")) return null;
            return parseSubscriptionJson(json);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Parse JSON respons subscription. null bila tidak ada satu pun
     *  field token yang valid. Parser ringan (tanpa library JSON):
     *  mencari field dengan pencocokan string yang toleran spasi.
     *  Mendukung bentuk:
     *    {"usage":{"percent_used":42,"resets_at":"2026-12-11"},
     *     "topup_balance":31000000,"topup_total":31000000}
     *  dan varian datar {"percent_used":42} maupun bentuk bersarang
     *  lain — parser mencari kemunculan PERTAMA tiap field. */
    public static Result parseSubscriptionJson(String json) {
        if (json == null || json.isEmpty()) return null;
        Result r = new Result();
        Long pct = findLong(json, "percent_used");
        if (pct != null && pct >= 0 && pct <= 100) {
            r.freePct = pct.intValue();
        }
        Long bal = findLong(json, "topup_balance");
        if (bal != null && bal >= 0) r.topupRemaining = bal;
        Long tot = findLong(json, "topup_total");
        if (tot != null && tot >= 0) r.topupTotal = tot;
        String resets = findString(json, "resets_at");
        if (resets == null) resets = findString(json, "reset_at");
        if (resets == null) resets = findString(json, "resetDate");
        if (resets != null && !resets.trim().isEmpty()) {
            r.resetText = resets.trim();
        }
        boolean anyToken = r.freePct >= 0
                || (r.topupRemaining >= 0 && r.topupTotal > 0);
        if (!anyToken) return null;
        return r;
    }

    /** Cari angka (long) sesudah "namaField": — null bila tidak ada
     *  / bukan angka. Nilai string ("42") juga diterima. */
    static Long findLong(String json, String field) {
        int idx = json.indexOf("\"" + field + "\"");
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + field.length() + 2);
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length()
                && (json.charAt(i) == ' ' || json.charAt(i) == '\t'
                || json.charAt(i) == '\n' || json.charAt(i) == '\r')) {
            i++;
        }
        if (i >= json.length()) return null;
        if (json.charAt(i) == '"') {
            int end = json.indexOf('"', i + 1);
            if (end < 0) return null;
            try {
                return Long.parseLong(json.substring(i + 1, end).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        int start = i;
        if (i < json.length() && json.charAt(i) == '-') i++;
        while (i < json.length() && json.charAt(i) >= '0'
                && json.charAt(i) <= '9') {
            i++;
        }
        if (i == start) return null;
        try {
            return Long.parseLong(json.substring(start, i));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** Cari string sesudah "namaField": "..." — null bila tidak ada
     *  / bukan string. */
    static String findString(String json, String field) {
        int idx = json.indexOf("\"" + field + "\"");
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + field.length() + 2);
        if (colon < 0) return null;
        int i = colon + 1;
        while (i < json.length()
                && (json.charAt(i) == ' ' || json.charAt(i) == '\t'
                || json.charAt(i) == '\n' || json.charAt(i) == '\r')) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') return null;
        int end = json.indexOf('"', i + 1);
        if (end < 0) return null;
        return json.substring(i + 1, end);
    }

    /** Tulis hasil REST ke prefs profil. Aturan sama seperti DOM:
     *  Token Gratis % saja; Tambahan sisa+total; Reset hanya bila
     *  ada teks reset baru (format "Reset: <teks>" bila belum
     *  berawalan "Reset"). Mengembalikan true bila ada yang
     *  ditulis. */
    public static boolean applyResult(Context ctx, int profileId,
            Result r) {
        if (r == null) return false;
        SharedPreferences prefs = MainActivity.profilePrefs(ctx, profileId);
        SharedPreferences.Editor ed = prefs.edit();
        boolean changed = false;
        long now = System.currentTimeMillis();
        if (r.freePct >= 0) {
            ed.putInt(MainActivity.KEY_TOKEN_PCT, r.freePct);
            ed.putLong(MainActivity.KEY_TOKEN_TIME, now);
            changed = true;
        }
        if (r.topupRemaining >= 0 && r.topupTotal > 0
                && r.topupRemaining <= r.topupTotal) {
            long used = r.topupTotal - r.topupRemaining;
            int pct = (int) Math.round(used * 100.0 / r.topupTotal);
            if (pct < 0) pct = 0;
            if (pct > 100) pct = 100;
            ed.putString(MainActivity.KEY_TOKEN_X_COUNT,
                    ProfileStats.formatCompact(r.topupRemaining));
            ed.putInt(MainActivity.KEY_TOKEN_X_PCT, pct);
            ed.putLong(MainActivity.KEY_TOKEN_X_TIME, now);
            changed = true;
        }
        if (r.resetText != null) {
            String t = r.resetText;
            if (!t.startsWith("Reset")) t = "Reset: " + t;
            ed.putString(MainActivity.KEY_TOKEN_RESET, t);
            changed = true;
        }
        if (changed) {
            ed.putLong(MainActivity.KEY_TOKEN_SYNC_TIME, now);
            ed.apply();
        }
        return changed;
    }

    /** Daftar id profil yang login (untuk JobService). */
    public static ArrayList<Integer> loggedInProfileIds(Context ctx) {
        ArrayList<Integer> ids = new ArrayList<Integer>();
        int count = MainActivity.getProfileCount(ctx);
        for (int i = 1; i <= count; i++) {
            SharedPreferences prefs = MainActivity.profilePrefs(ctx, i);
            if (prefs.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED,
                    false)) {
                ids.add(i);
            }
        }
        return ids;
    }
}
