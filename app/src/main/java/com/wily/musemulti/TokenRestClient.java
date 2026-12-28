package com.wily.musemulti;

import android.content.Context;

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
 * v3.17 (riset GitHub 12 Des 2026 — dragonked2/alphacode
 * docs/muse-provider.md): API muse.ai MENOLAK request tanpa
 * header browser Sec-Fetch-* dengan 403 Forbidden. Request REST
 * lama tidak mengirim header itu, jadi jalur REST praktis selalu
 * mati dan token hanya hidup dari pindaian DOM. Sekarang semua
 * request ke muse.ai dari kelas ini mengirim Sec-Fetch-Dest/
 * Mode/Site seperti fetch same-origin browser sungguhan. Cookie
 * dibaca segar dari StateStore (v3.17) — bukan lagi cache
 * SharedPreferences proses utama yang basi terhadap tulisan
 * proses :spaceN. Tetap jujur: berhasil/tidaknya di HP Wily
 * hanya bisa dibuktikan di HP-nya; DOM fallback tidak dihapus.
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
        StateStore prefs = MainActivity.profilePrefs(ctx, profileId);
        String cookies = prefs.getString(MainActivity.KEY_COOKIES, "");
        if (cookies == null || cookies.trim().isEmpty()) return null;
        // v3.20: backoff kegagalan — REST yang terus ditolak tidak
        // dicoba tiap siklus (baterai/kuota/spam ke server); jalur
        // DOM panel tetap jalan. Path terakhir yang berhasil
        // dicoba duluan (satu request, bukan lima).
        long now = System.currentTimeMillis();
        int streak = prefs.getInt(
                MainActivity.KEY_TOKEN_REST_FAIL_STREAK, 0);
        if (!TokenRealtime.shouldTryRest(now, prefs.getLong(
                MainActivity.KEY_TOKEN_REST_FAIL_TIME, 0), streak)) {
            return null;
        }
        String[] paths = TokenRealtime.orderedPaths(REST_PATHS,
                prefs.getString(MainActivity.KEY_TOKEN_REST_PATH, ""));
        for (String path : paths) {
            Result r = fetchPath(cookies, path);
            if (r != null) {
                r.pathUsed = path;
                prefs.edit()
                        .putString(MainActivity.KEY_TOKEN_REST_PATH, path)
                        .remove(MainActivity.KEY_TOKEN_REST_FAIL_TIME)
                        .remove(MainActivity.KEY_TOKEN_REST_FAIL_STREAK)
                        .apply();
                return r;
            }
        }
        prefs.edit()
                .putLong(MainActivity.KEY_TOKEN_REST_FAIL_TIME, now)
                .putInt(MainActivity.KEY_TOKEN_REST_FAIL_STREAK, streak + 1)
                .apply();
        return null;
    }

    /** Satu percobaan GET ke satu path. null = gagal/tidak valid. */
    static Result fetchPath(String cookies, String path) {
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://muse.ai" + path);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("User-Agent",
                    ProfileStats.chromeUserAgent(null));
            c.setRequestProperty("Accept", "application/json");
            // v3.17: header fetch same-origin browser — tanpa ini
            // API muse.ai menjawab 403 (alphacode muse-provider).
            c.setRequestProperty("Sec-Fetch-Dest", "empty");
            c.setRequestProperty("Sec-Fetch-Mode", "cors");
            c.setRequestProperty("Sec-Fetch-Site", "same-origin");
            // v3.18: fetch same-origin browser sungguhan juga
            // mengirim Referer — samakan supaya request tidak
            // terlihat asing bagi pemeriksa server.
            c.setRequestProperty("Referer", "https://muse.ai/");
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
        StateStore prefs = MainActivity.profilePrefs(ctx, profileId);
        StateStore.Editor ed = prefs.edit();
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
            // v3.17: WAJIB Long — semua pembaca getLong. Dulu
            // ditulis String ringkas ("31M"): ClassCastException
            // begitu REST pertama kali berhasil (belum pernah
            // terjadi karena REST selalu gagal, lihat Sec-Fetch).
            ed.putLong(MainActivity.KEY_TOKEN_X_COUNT,
                    r.topupRemaining);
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
            TokenRealtime.recordDaily(prefs, ed, r.freePct,
                    r.topupRemaining, now);
            ed.putLong(MainActivity.KEY_TOKEN_SYNC_TIME, now);
            ed.apply();
        }
        return changed;
    }

    /** Daftar id profil yang login (untuk JobService). v3.17:
     *  membaca StateStore segar — profil terisolasi yang baru
     *  login di proses :spaceN langsung terlihat di sini (dulu
     *  cache SharedPreferences proses utama bisa melewatkannya). */
    public static ArrayList<Integer> loggedInProfileIds(Context ctx) {
        ArrayList<Integer> ids = new ArrayList<Integer>();
        int count = MainActivity.getProfileCount(ctx);
        for (int i = 1; i <= count; i++) {
            StateStore prefs = MainActivity.profilePrefs(ctx, i);
            if (prefs.getBoolean(MainActivity.KEY_LOGIN_CONFIRMED,
                    false)) {
                ids.add(i);
            }
        }
        return ids;
    }

    // ---- Validasi sesi ke server (v3.17) ----
    // Pola dari ekosistem Muse yang dicek 12 Des 2026:
    // museai-acp/muse-cli memverifikasi cookie hatch_sess lewat
    // POST https://muse.ai/api/auth/check (+ GET /api/session)
    // sebelum menyimpan login; alphacode mendokumentasikan
    // endpoint yang sama. ldjx7/multi-agent-account-manager juga
    // memvalidasi keadaan login dan membersihkan sesi kedaluwarsa.
    // Yang diadopsi HANYA pola validasinya (cookie sesi milik
    // pengguna sendiri, origin muse.ai saja) — bukan protokol
    // native/relay/sync mereka.
    //
    // Vonis SANGAT konservatif, karena bentuk respons persisnya
    // belum terverifikasi di HP Wily:
    //   VALID   = HTTP 200 + body JSON object (sesi diterima).
    //   INVALID = HTTP 401 (server tegas menolak sesi).
    //   UNKNOWN = semua yang lain (404/403/5xx/HTML/jaringan) —
    //             vonis lama dipertahankan, TIDAK menebak.
    public static final int SESSION_UNKNOWN = 0;
    public static final int SESSION_VALID = 1;
    public static final int SESSION_INVALID = 2;

    /** Vonis murni dari kode HTTP + body (dites standalone). */
    public static int authCheckVerdict(int httpCode, String body) {
        if (httpCode == 401) return SESSION_INVALID;
        if (httpCode == 200 && body != null
                && body.trim().startsWith("{")) {
            return SESSION_VALID;
        }
        return SESSION_UNKNOWN;
    }

    /** Validasi sesi satu profil ke POST /api/auth/check dengan
     *  cookie tersimpan segar. Hanya jalan bila cookie sesi
     *  hatch_sess ada (tanpa itu UNKNOWN — tidak ada yang bisa
     *  divalidasi). TIDAK menulis apa pun; pemanggil yang
     *  memutuskan membalik flag (dan hanya pada vonis tegas). */
    public static int validateSession(Context ctx, int profileId) {
        StateStore prefs = MainActivity.profilePrefs(ctx, profileId);
        String cookies = prefs.getString(MainActivity.KEY_COOKIES, "");
        if (!LoginStatus.hasSessionCookie(cookies)) {
            return SESSION_UNKNOWN;
        }
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://muse.ai/api/auth/check");
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("User-Agent",
                    ProfileStats.chromeUserAgent(null));
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Sec-Fetch-Dest", "empty");
            c.setRequestProperty("Sec-Fetch-Mode", "cors");
            c.setRequestProperty("Sec-Fetch-Site", "same-origin");
            // v3.18: POST same-origin browser sungguhan mengirim
            // Origin + Referer; tanpa Origin, pemeriksa CSRF
            // server bisa menolak (401/403) sesi yang sebenarnya
            // sah — satu 401 palsu dulu cukup membalik kartu
            // jadi BELUM LOGIN ("logout sendiri", laporan Wily
            // 19 Des 2026). Koroborasi streak di MainActivity
            // adalah penjaga keduanya.
            c.setRequestProperty("Origin", "https://muse.ai");
            c.setRequestProperty("Referer", "https://muse.ai/");
            c.setRequestProperty("Cookie", cookies);
            c.setInstanceFollowRedirects(false);
            java.io.OutputStream out = c.getOutputStream();
            out.write("{}".getBytes("UTF-8"));
            out.close();
            int code = c.getResponseCode();
            String body = "";
            if (code == 200) {
                InputStream in = c.getInputStream();
                StringBuilder sb = new StringBuilder();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    sb.append(new String(buf, 0, n, "UTF-8"));
                    if (sb.length() > 64 * 1024) break;
                }
                body = sb.toString();
            }
            return authCheckVerdict(code, body);
        } catch (Exception ignored) {
            return SESSION_UNKNOWN;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
