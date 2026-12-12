package com.wily.musemulti;

/**
 * LoginStatus - penentu status login profil dari cookie tersimpan.
 *
 * BUG v1.1/v1.2 (dilaporkan Wily dari screenshot HP, 3 Des 2026 18:36 WIB):
 * status dihitung dari JUMLAH SEMUA cookie muse.ai. Sekadar membuka muse.ai
 * tanpa login sudah menyimpan 9 cookie anonim situs (Cloudflare, analytics,
 * consent, preferensi, dll), sehingga Akun Muse 1 tampil
 * "COOKIE TERSIMPAN (9)" padahal belum login sama sekali.
 *
 * PERBAIKAN v1.3: profil HANYA dianggap login kalau ada cookie penanda
 * login (auth/session). Cookie anonim tidak pernah dihitung sebagai login.
 *
 * BUG v1.3 (dilaporkan Wily dari screenshot HP, 3 Des 2026 18:51 WIB,
 * SETELAH install v1.3): Akun Muse 1 dan 2 sudah benar "BELUM LOGIN"
 * (migrasi v1.3 berhasil untuk mereka), TAPI ringkasan di atas masih
 * "1/5 LOGIN" / "1 DARI 5 PROFIL SUDAH LOGIN" dan bar kemajuan justru
 * mengisi kotak KE-5. Semua titik hitungan (ringkasan, bar, chip kartu,
 * status browser, pemilih profil) sudah lewat LoginStatus.authCookieCount(),
 * jadi tidak ada hitungan lama yang tersisa — artinya SATU profil yang
 * tidak terlihat di screenshot (M5, sesuai kotak ke-5 yang terisi)
 * menyimpan cookie anonim yang namanya LOLOS penanda v1.3: penanda
 * "muse", "user", "access", "refresh" terlalu longgar. Contoh: cookie
 * pengenal perangkat/pengunjung anonim seperti "muse_device_id",
 * "muse_visitor_id", "user_id"/"userId" atau "device_id" mengandung
 * "muse"/"user"/"access" tapi TIDAK mengandung satu pun pengecualian
 * anonim v1.3 ("device", "visitor", "user_id" memang belum dikecualikan).
 * Ditambah migrasi v1.3 hanya sekali jalan: profil yang sekali dinilai
 * login (palsu) tidak pernah dievaluasi ulang, dan cookie anonim baru
 * yang disimpan BrowserActivity sesudahnya juga tidak pernah dibersihkan.
 *
 * PERBAIKAN v1.4:
 *  - Penanda longgar "muse", "user", "access", "refresh" DIHAPUS.
 *    Tidak ada yang hilang: "access_token"/"refresh_token" sudah
 *    mengandung "token"; "muse_session"/"muse_auth" sudah mengandung
 *    "session"/"auth". Yang tersisa hanya penanda yang memang khas
 *    sesi login: "session", "auth", "token", "login", "clerk",
 *    "supabase", "sb-", "__secure".
 *  - Daftar pengecualian anonim diperluas: "device", "visitor",
 *    "distinct", "fingerprint", "cfuvid", "cf_", "user_id", "userid",
 *    "user-id", "user_type", "useragent", "user_agent", "authenticity",
 *    "is_anonymous", "logged_out", "loggedout", "not_logged",
 *    "visitor_id", "device_id" (dicek DULUAN, sebelum penanda).
 *  - Migrasi baru v1.4 (flag terpisah) mengevaluasi ulang SEMUA profil
 *    dengan LoginStatus yang diperketat, walau migrasi v1.3 sudah jalan.
 *
 * Nama cookie login muse.ai yang sebenarnya belum bisa dipastikan (curl
 * ke muse.ai ditolak 403, DOM login tidak terverifikasi), jadi ini
 * HEURISTIK berbasis nama cookie. Kalau muse.ai memakai nama cookie sesi
 * yang tidak mengandung satu pun penanda di atas, status akan tampil
 * BELUM LOGIN padahal sudah login (false negative, aman: pengguna
 * tinggal tetap login di WebView, tidak ada data yang hilang).
 *
 * PERBAIKAN v1.5 (DEFINITIF — bukti screenshot 3 Des 2026 19:31 WIB,
 * Info aplikasi TERBUKTI "Muse Multi versi 1.4"): ringkasan MASIH
 * "1/5 LOGIN" + kotak ke-5 terisi padahal M1 "belum pernah dibuka" +
 * BELUM LOGIN dan M2 BELUM LOGIN, dan Wily memastikan belum ada yang
 * login. Jadi muse.ai menetapkan cookie bernama session/auth/token
 * untuk pengunjung BELUM LOGIN juga (atau cookie bernama itu yang
 * nilainya kosong/anonim). Heuristik NAMA cookie saja TIDAK BISA
 * membedakannya. Maka v1.5 memakai DUA sinyal:
 *  1. Nilai cookie ikut diperiksa (isAuthCookieValue): nilai kosong,
 *     sangat pendek (<8 karakter — token sesi asli panjang), atau
 *     berisi "0"/"false"/"guest"/"anon"/"null" TIDAK dihitung.
 *  2. Sinyal halaman (BrowserActivity.checkPageLoginStatus): setelah
 *     halaman muse.ai selesai load, JavaScript memeriksa apakah halaman
 *     menampilkan tombol login ("Log in"/"Sign in"/"Masuk"). Flag
 *     login-confirmed per profil hanya true bila halaman TIDAK
 *     menampilkan tombol login DAN ada cookie penanda login bernilai
 *     token. Status login = flag halaman DAN authCookieCount > 0.
 *     Pengecekan ini hanya membaca status halaman (boolean), BUKAN
 *     scraping isi chat/pesan apa pun.
 *  3. Migrasi v1.5: reset SEMUA profil ke BELUM LOGIN (hapus cookie
 *     tersimpan + flag lama), karena hitungan login v1.1-v1.4 terbukti
 *     tidak bisa dipercaya dan Wily memastikan belum ada yang login.
 *
 * PERBAIKAN v3.17 (laporan Wily 12 Des 2026 ~11:59 WIB: akun 3 SUDAH
 * login tapi bacaan masih "login"/BELUM LOGIN) — kelas false-negative
 * yang sudah diramalkan javadoc v1.4 di atas BENAR-BENAR terjadi:
 * nama cookie sesi muse.ai yang sebenarnya adalah "hatch_sess"
 * (token sesi HttpOnly), ditemani "hatch_gw" (routing gateway),
 * "hatch_native_auth_device" (UUID perangkat) dan "datr" (verifikasi
 * perangkat Meta). Bukti dari proyek Muse lain yang dicek 12 Des
 * 2026: seekstars306/muse-launcher (indikator status login via
 * cookie hatch_sess "without false positives"), Nbill27/
 * muse-opencode + ninhpn1337/MuseAI_Gateway (daftar cookie sesi
 * yang sama), dragonked2/alphacode (hatch_sess HttpOnly, validasi
 * POST /api/auth/check). Heuristik lama MELESETKAN semuanya:
 * "hatch_sess" mengandung "sess" bukan "session" (tidak cocok
 * penanda mana pun), "hatch_native_auth_device" mengandung "auth"
 * tapi ditolak duluan oleh pengecualian "device". Jadi
 * authCookieCount bisa 0 untuk sesi yang BENAR-BENAR login dan
 * isProfileLoggedIn false walau flag halaman true. Perbaikan:
 * penanda eksplisit "hatch_sess" (cookie sesi definitif). Dua
 * sinyal AND v1.5 TETAP dipertahankan (flag halaman + cookie) —
 * hatch_sess saja tidak membalik status tanpa bukti halaman,
 * supaya false-positive v1.5 tidak kembali. "hatch_gw"/
 * "hatch_native_auth_device"/"datr" SENGAJA tidak dihitung:
 * routing/UUID perangkat bukan bukti login.
 */
public final class LoginStatus {

    private LoginStatus() {}

    // Penanda nama cookie login (case-insensitive, substring).
    // Sengaja SEMPIT (v1.4): "muse"/"user"/"access"/"refresh" dihapus
    // karena cookie anonim pengenal perangkat/pengunjung juga mengandungnya.
    // "clerk"/"supabase"/"sb-" = penyedia auth aplikasi web modern;
    // "__secure" = cookie auth berkode __Secure-...;
    // "session"/"auth"/"token"/"login" = nama sesi login pada umumnya;
    // "logged_in" = cookie penanda "sudah login" (ejaan double-g, tidak
    // mengandung substring "login" — "logged_out" tetap dikecualikan
    // duluan di daftar anonim di bawah, jadi tidak akan lolos);
    // "hatch_sess" (v3.17) = cookie sesi muse.ai yang SEBENARNYA
    // (HttpOnly) — tanpa penanda ini sesi login asli terhitung 0.
    private static final String[] AUTH_MARKERS = {
            "hatch_sess",
            "session", "auth", "token", "login", "logged_in", "loggedin",
            "clerk", "supabase", "sb-", "__secure"
    };

    // Nama cookie yang JELAS-JELAS anonim — dicek DULUAN, sebelum penanda,
    // supaya mis. "csrftoken" (mengandung "token"), "user_prefs"
    // (mengandung "user"), "muse_device_id" (mengandung "muse"),
    // "user_id" (mengandung "user") atau "authenticity_token"
    // (token CSRF, bukan token login) tidak pernah dihitung sebagai login.
    private static final String[] ANON_SUBSTRINGS = {
            "anon", "guest", "consent", "pref", "theme", "locale",
            "lang", "timezone", "tz", "analytics", "tracking",
            "ab_test", "experiment", "csrf", "xsrf", "authenticity",
            "device", "visitor", "distinct", "fingerprint",
            "cf_clearance", "cf_chl", "cf_bm", "cf_use_ob", "cfuid",
            "cfuvid", "cf_",
            "user_id", "userid", "user-id", "user_type",
            "useragent", "user_agent",
            "is_anonymous", "logged_out", "loggedout", "not_logged",
            "visitor_id", "device_id",
            "_ga", "_gid", "_gat", "_gac", "_gcl", "_fbp", "_fbc",
            "optanon", "onetrust", "amplitude", "intercom",
            "_hj", "mp_", "ajs_", "sentry", "datadog"
    };

    /** True kalau nama cookie ini menandai sesi login (bukan cookie anonim). */
    public static boolean isAuthCookie(String rawName) {
        if (rawName == null) return false;
        String name = rawName.trim().toLowerCase(java.util.Locale.ROOT);
        if (name.isEmpty()) return false;
        for (String anon : ANON_SUBSTRINGS) {
            if (name.contains(anon)) return false;
        }
        for (String marker : AUTH_MARKERS) {
            if (name.contains(marker)) return true;
        }
        return false;
    }

    // Nilai cookie yang JELAS-JELAS bukan token sesi login — dicek sebelum
    // nama dihitung. muse.ai (dan situs pada umumnya) menetapkan cookie
    // bernama session/auth/token untuk pengunjung BELUM LOGIN juga, dengan
    // nilai kosong, "0", "false", "guest" atau string sangat pendek.
    // Token sesi asli selalu panjang (biasanya puluhan karakter).
    private static final String[] ANON_VALUES = {
            "", "0", "1", "false", "true", "no", "off", "none", "null",
            "undefined", "guest", "anon", "anonymous", "logged_out",
            "loggedout", "not_logged", "loggedout"
    };

    /** True kalau nilai cookie ini terlihat seperti token sesi sungguhan. */
    public static boolean isAuthCookieValue(String rawValue) {
        if (rawValue == null) return false;
        String v = rawValue.trim();
        if (v.isEmpty()) return false;
        // Nilai yang di-encode URL tetap dihitung dari panjang mentahnya.
        if (v.length() < 8) return false;
        String lower = v.toLowerCase(java.util.Locale.ROOT);
        for (String anon : ANON_VALUES) {
            if (lower.equals(anon)) return false;
        }
        // Nilai yang diawali kata anonim juga bukan token ("guest…", "anon…",
        // "false…", "null…") — token sesi asli tidak pernah diawali kata itu.
        if (lower.startsWith("guest") || lower.startsWith("anon")
                || lower.startsWith("false") || lower.startsWith("null")) return false;
        return true;
    }

    /** Jumlah cookie penanda login di dalam string cookie tersimpan ("a=b; c=d").
     *  v1.5: NAMA dan NILAI harus sama-sama lolos — cookie bernama
     *  "session"/"auth"/"token" dengan nilai kosong/anonim TIDAK dihitung.
     *  v3.0 (BUG A, bukti HP Wily 5 Des 2026 ~06:17 WIB): akunzxc tampil
     *  "COOKIE TERSIMPAN (2)" padahal seharusnya 1 — cookie SESI YANG
     *  SAMA tersimpan dua kali (mis. varian "__Secure-..." + varian polos
     *  dengan NILAI sesi yang sama, atau domain/path berbeda). Maka yang
     *  dihitung adalah NILAI sesi yang BERBEDA: dua cookie penanda login
     *  dengan nilai yang sama persis = SATU sesi = dihitung 1. Nilai
     *  dibedakan persis (case-sensitive); nilai yang lolos
     *  isAuthCookieValue selalu token panjang, jadi tabrakan kebetulan
     *  praktis tidak mungkin. Status login (>0) tidak berubah oleh ini. */
    public static int authCookieCount(String stored) {
        if (stored == null || stored.trim().isEmpty()) return 0;
        java.util.HashSet<String> seenValues = new java.util.HashSet<String>();
        int n = 0;
        for (String part : stored.split(";")) {
            String t = part.trim();
            int eq = t.indexOf('=');
            if (eq <= 0) continue;
            String value = t.substring(eq + 1).trim();
            if (!isAuthCookie(t.substring(0, eq).trim())
                    || !isAuthCookieValue(value)) continue;
            if (seenValues.add(value)) n++;
        }
        return n;
    }

    /**
     * v3.0 (BUG A): bersihkan string cookie tersimpan dari entri DUPLIKAT
     * persis (nama + nilai yang sama muncul dua kali — mis. tersimpan
     * ganda saat login/ganti akun, atau domain/path berbeda). Entri
     * pertama dipertahankan, urutan dipertahankan, entri lain tidak
     * disentuh (nama sama nilai beda, atau nilai sama nama beda, tetap
     * dipertahankan — yang terakhir itu urusan hitungan authCookieCount,
     * bukan penyimpanan: kedua varian nama bisa dibutuhkan saat restore).
     * null/kosong -> "" (bukan null). Tidak pernah throw.
     */
    public static String dedupeCookieString(String stored) {
        if (stored == null || stored.trim().isEmpty()) return "";
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        StringBuilder sb = new StringBuilder();
        for (String part : stored.split(";")) {
            String t = part.trim();
            if (t.isEmpty() || t.indexOf('=') <= 0) continue;
            if (!seen.add(t)) continue;
            if (sb.length() > 0) sb.append("; ");
            sb.append(t);
        }
        return sb.toString();
    }

    /**
     * v1.9: jumlah SEMUA cookie tersimpan (apa pun namanya, termasuk
     * cookie anonim situs) — dipakai seksi STATISTIK halaman awal
     * ("Total Cookie"). Berbeda dengan authCookieCount yang hanya
     * menghitung cookie penanda login bernilai token ("Token Muse").
     * v3.0 (BUG A): entri duplikat persis (nama + nilai sama) dihitung
     * SATU — string yang sama tersimpan dua kali bukan dua cookie.
     * Keduanya angka nyata dari data lokal, bukan contoh.
     */
    public static int totalCookieCount(String stored) {
        if (stored == null || stored.trim().isEmpty()) return 0;
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int n = 0;
        for (String part : stored.split(";")) {
            String t = part.trim();
            if (!t.isEmpty() && t.indexOf('=') > 0 && seen.add(t)) n++;
        }
        return n;
    }

    /** True hanya kalau ada minimal satu cookie penanda login bernilai token. */
    public static boolean isLoggedIn(String stored) {
        return authCookieCount(stored) > 0;
    }

    /** Status login DEFINITIF v1.5: butuh DUA sinyal sekaligus —
     *  halaman muse.ai menyatakan sudah login (flag login-confirmed dari
     *  BrowserActivity.checkPageLoginStatus) DAN ada cookie penanda login
     *  bernilai token. Salah satu tidak terpenuhi = BELUM LOGIN. */
    public static boolean isProfileLoggedIn(String stored, boolean loginConfirmed) {
        return loginConfirmed && authCookieCount(stored) > 0;
    }

    /** True bila string cookie mengandung cookie sesi muse.ai
     *  "hatch_sess" bernilai token. Dipakai gerbang validasi server
     *  (POST /api/auth/check): tanpa cookie sesi, tidak ada yang
     *  bisa divalidasi — jangan menebak. */
    public static boolean hasSessionCookie(String stored) {
        if (stored == null || stored.trim().isEmpty()) return false;
        for (String part : stored.split(";")) {
            String t = part.trim();
            int eq = t.indexOf('=');
            if (eq <= 0) continue;
            String name = t.substring(0, eq).trim()
                    .toLowerCase(java.util.Locale.ROOT);
            if (name.equals("hatch_sess")
                    && isAuthCookieValue(t.substring(eq + 1).trim())) {
                return true;
            }
        }
        return false;
    }

    // ---- Sinyal halaman TIGA keadaan (v3.17) ----
    // JS di BrowserActivity mengembalikan:
    //   "2" = komposer chat terlihat ([data-lexical-editor] /
    //         [data-hatch-composer-root]) -> bukti POSITIF login.
    //   "0" = tombol login terlihat DAN tidak ada komposer ->
    //         bukti POSITIF belum login / sudah logout.
    //   "1" = tidak ada keduanya (SPA masih me-render / halaman
    //         transisi) -> TIDAK TAHU: pertahankan vonis lama,
    //         coba lagi sebentar lagi. JANGAN menebak.
    // Cara lama (v1.5-v3.16) hanya dua keadaan: tidak ada tombol
    // login = dianggap login — halaman yang belum ter-render ikut
    // terhitung login, dan tombol login yang masih tampil sesaat
    // sesudah login SPA mengunci vonis BELUM LOGIN sampai load
    // penuh berikutnya (tidak pernah ada cek ulang).
    public static final int DOM_LOGGED_OUT = 0;
    public static final int DOM_UNKNOWN = 1;
    public static final int DOM_LOGGED_IN = 2;

    /** Petakan hasil JS sinyal halaman ke vonis tiga keadaan.
     *  Nilai aneh/null/kosong -> DOM_UNKNOWN (jujur, tidak menebak). */
    public static int domVerdict(String jsResult) {
        if (jsResult == null) return DOM_UNKNOWN;
        String v = jsResult.replace("\"", "").trim();
        if ("2".equals(v)) return DOM_LOGGED_IN;
        if ("0".equals(v)) return DOM_LOGGED_OUT;
        return DOM_UNKNOWN;
    }

    /** Vonis login akhir dari sinyal halaman + cookie:
     *  - halaman bukti logout -> false (logout membalik status).
     *  - halaman bukti login DAN cookie sesi ada -> true.
     *  - halaman bukti login tapi cookie belum ada (cookie bisa
     *    ditetapkan sesaat sesudah render) -> pertahankan vonis
     *    lama, cek periodik berikutnya yang memutuskan.
     *  - halaman tidak tahu -> pertahankan vonis lama.
     *  Murni + dites standalone (TestV317). */
    public static boolean resolveLoginVerdict(int dom, String storedCookies,
            boolean wasConfirmed) {
        if (dom == DOM_LOGGED_OUT) return false;
        if (dom == DOM_LOGGED_IN) {
            return authCookieCount(storedCookies) > 0
                    ? true : wasConfirmed;
        }
        return wasConfirmed;
    }
}
