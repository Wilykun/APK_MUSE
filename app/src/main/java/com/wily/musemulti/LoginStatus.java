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
 * Cookie anonim tetap boleh tersimpan untuk persistensi teknis WebView,
 * tapi status tampil tetap "BELUM LOGIN" sampai cookie penanda login ada.
 *
 * Nama cookie login muse.ai yang sebenarnya belum bisa dipastikan (curl ke
 * muse.ai ditolak 403, DOM login tidak terverifikasi), jadi ini HEURISTIK
 * berbasis nama cookie — daftar penanda di bawah ini. Kalau muse.ai memakai
 * nama cookie sesi yang tidak mengandung satu pun penanda ini, status akan
 * tampil BELUM LOGIN padahal sudah login (false negative, aman: pengguna
 * tinggal tetap login di WebView, tidak ada data yang hilang).
 */
public final class LoginStatus {

    private LoginStatus() {}

    // Penanda nama cookie login (case-insensitive, substring).
    // "muse" = cookie sesi aplikasi Muse sendiri; "clerk"/"supabase"/"sb-" =
    // penyedia auth yang umum dipakai aplikasi web modern; "__secure" =
    // cookie auth berkode __Secure-...; "access"/"refresh" = token JWT.
    private static final String[] AUTH_MARKERS = {
            "session", "auth", "token", "login", "muse",
            "clerk", "supabase", "sb-", "__secure",
            "access", "refresh", "user"
    };

    // Nama cookie yang JELAS-JELAS anonim — dicek DULUAN, sebelum penanda,
    // supaya mis. "csrftoken" (mengandung "token") atau "user_prefs"
    // (mengandung "user") tidak pernah dihitung sebagai login.
    private static final String[] ANON_SUBSTRINGS = {
            "anon", "guest", "consent", "pref", "theme", "locale",
            "lang", "timezone", "tz", "analytics", "tracking",
            "ab_test", "experiment", "csrf", "xsrf",
            "cf_clearance", "cf_chl", "cf_bm", "cf_use_ob", "cfuid",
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

    /** Jumlah cookie penanda login di dalam string cookie tersimpan ("a=b; c=d"). */
    public static int authCookieCount(String stored) {
        if (stored == null || stored.trim().isEmpty()) return 0;
        int n = 0;
        for (String part : stored.split(";")) {
            String t = part.trim();
            int eq = t.indexOf('=');
            if (eq > 0 && isAuthCookie(t.substring(0, eq).trim())) n++;
        }
        return n;
    }

    /** True hanya kalau ada minimal satu cookie penanda login. */
    public static boolean isLoggedIn(String stored) {
        return authCookieCount(stored) > 0;
    }
}
