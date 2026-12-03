package com.wily.musemulti;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * ProfileStats - logika MURNI (tanpa dependensi Android) untuk statistik
 * profil + nama profil + token gratis.
 *
 * Sengaja tanpa import Android supaya bisa dites standalone dengan javac
 * biasa (lihat TestV20.java). Semua method di sini tidak pernah throw
 * pada input aneh (null, kosong, angka di luar nalar) — hasilnya selalu
 * nilai aman ("—", -1, atau nama default).
 *
 * v2.0 (permintaan Wily, 4 Des 2026 ~05:41 + klarifikasi ~05:45 WIB):
 *  - Nama profil bisa diedit (normalizeProfileName): kosong -> default,
 *    maks 24 karakter (dipotong).
 *  - Kartu "Token Gratis": jumlah token format ringkas K/M/B
 *    (formatCompact: 850 -> "850", 1500 -> "1.5K", 850000 -> "850K",
 *    1500000 -> "1.5M", 2300000000 -> "2.3B") + % tersisa. Hasil deteksi
 *    JS (TOKEN_JS di BrowserActivity) berbentuk "COUNT|PCT" dan diurai
 *    parseTokenResult — "-1" berarti tidak diketahui (kartu tampil "—",
 *    BUKAN angka palsu).
 *  - "Terakhir Login" + "Login Hari Ini" dibaca dari riwayat login
 *    (entri "dd MMM yyyy HH:mm", terbaru dulu): parseHistoryTime
 *    mengubah satu entri menjadi milidetik (atau -1 bila tidak bisa
 *    diurai — mis. locale HP berubah), isToday memeriksa apakah
 *    milidetik itu hari ini.
 */
public final class ProfileStats {

    private ProfileStats() {}

    /** Nilai "tidak diketahui" untuk jumlah token / persen tersisa. */
    public static final long UNKNOWN_COUNT = -1;
    public static final int UNKNOWN_PCT = -1;

    /** Panjang maksimal nama profil (karakter). */
    public static final int MAX_NAME_LEN = 24;

    /**
     * Format ringkas jumlah token: K = ribu, M = juta, B = miliar.
     * Desimal 1 angka HANYA bila hasil bagi < 10 ("1.5M", "2.3B",
     * "9.9K"); bila >= 10 dibulatkan ke bilangan bulat ("850K",
     * "12K", "150M"). Di bawah 1000 tampil apa adanya ("850").
     * Titik desimal selalu "." (Locale.US) supaya tidak jadi "1,5M"
     * di HP berlokal Indonesia. n <= 0 -> "0".
     */
    public static String formatCompact(long n) {
        if (n <= 0) return "0";
        double v;
        String suffix;
        if (n >= 1000000000L) { v = n / 1000000000.0; suffix = "B"; }
        else if (n >= 1000000L) { v = n / 1000000.0; suffix = "M"; }
        else if (n >= 1000L) { v = n / 1000.0; suffix = "K"; }
        else return String.valueOf(n);
        if (v >= 100) return String.valueOf(Math.round(v)) + suffix;
        if (v >= 10) return String.valueOf(Math.round(v)) + suffix;
        String s = String.format(Locale.US, "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + suffix;
    }

    /**
     * Urai hasil TOKEN_JS berbentuk "COUNT|PCT" (keduanya boleh kosong).
     * Kembalikan long[2] = {count, pct}; -1 berarti tidak diketahui.
     * Validasi: count 0..1.000.000.000.000 (1 triliun — di atas itu
     * dianggap sampah deteksi), pct 0..100. Input null/kosong/rusak
     * -> {-1, -1}. Tidak pernah throw.
     */
    public static long[] parseTokenResult(String raw) {
        long[] out = new long[] { UNKNOWN_COUNT, UNKNOWN_PCT };
        if (raw == null) return out;
        String v = AvatarPick.unescapeJsString(raw).trim();
        if (v.isEmpty()) return out;
        String[] parts = v.split("\\|", -1);
        if (parts.length > 0) {
            try {
                long c = Long.parseLong(parts[0].trim());
                if (c >= 0 && c <= 1000000000000L) out[0] = c;
            } catch (NumberFormatException ignored) {}
        }
        if (parts.length > 1) {
            try {
                long p = Long.parseLong(parts[1].trim());
                if (p >= 0 && p <= 100) out[1] = p;
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    /**
     * v2.1: putuskan apakah tema yang berlaku adalah GELAP — logika murni
     * supaya bisa dites standalone (TestV21). mode "dark" -> selalu
     * gelap, "light" -> selalu terang, lainnya ("system") -> ikut
     * perangkat (systemDark). Dipakai wrapNightContext + isDarkTheme.
     */
    public static boolean resolveDark(String mode, boolean systemDark) {
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        return systemDark;
    }

    /**
     * Normalkan nama profil hasil edit pengguna: spasi luar dibuang;
     * kosong (atau hanya spasi) -> nama default ("Akun Muse N");
     * lebih dari 24 karakter -> dipotong 24 karakter (tanpa spasi
     * menggantung di ujung). Tidak pernah kembalikan null/kosong.
     */
    public static String normalizeProfileName(String raw, String def) {
        if (def == null || def.isEmpty()) def = "Akun Muse";
        if (raw == null) return def;
        String t = raw.trim();
        if (t.isEmpty()) return def;
        if (t.length() > MAX_NAME_LEN) {
            t = t.substring(0, MAX_NAME_LEN).trim();
            if (t.isEmpty()) return def;
        }
        return t;
    }

    /**
     * Urai satu entri riwayat login ("dd MMM yyyy HH:mm", mis.
     * "04 Des 2026 05:17") menjadi milidetik epoch, atau -1 bila
     * tidak bisa diurai. Locale yang dipakai sama dengan saat entri
     * dicatat (Locale.getDefault di recordLoginEvent) — bila locale
     * HP berubah di tengah jalan, entri lama itu dilewati saja.
     */
    public static long parseHistoryTime(String entry, Locale locale) {
        if (entry == null) return -1;
        String t = entry.trim();
        if (t.isEmpty()) return -1;
        try {
            SimpleDateFormat f = new SimpleDateFormat(
                    "dd MMM yyyy HH:mm", locale);
            f.setLenient(false);
            Date d = f.parse(t);
            return (d == null) ? -1 : d.getTime();
        } catch (ParseException e) {
            return -1;
        }
    }

    /** True bila milidetik itu jatuh pada hari ini (zona waktu HP). */
    public static boolean isToday(long millis) {
        if (millis <= 0) return false;
        Calendar a = Calendar.getInstance();
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(millis);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}
