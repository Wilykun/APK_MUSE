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
     * v2.2: urai hasil TOKEN_JS berbentuk "FC|FP|XC|XP" (Token Gratis:
     * jumlah+% ; Token Tambahan: jumlah+%) — masing-masing boleh kosong.
     * Kembalikan long[4] = {freeCount, freePct, extraCount, extraPct};
     * -1 berarti tidak diketahui. Validasi sama seperti parseTokenResult
     * (count 0..1 triliun, pct 0..100). Format lama 2 kolom "C|P"
     * (v2.0–v2.1) tetap diterima dan dibaca sebagai Token Gratis saja
     * (extra -1). Input null/kosong/rusak -> {-1,-1,-1,-1}. Tidak
     * pernah throw.
     */
    public static long[] parseTokenResult2(String raw) {
        long[] out = new long[] { UNKNOWN_COUNT, UNKNOWN_PCT,
                UNKNOWN_COUNT, UNKNOWN_PCT };
        if (raw == null) return out;
        String v = AvatarPick.unescapeJsString(raw).trim();
        if (v.isEmpty()) return out;
        String[] parts = v.split("\\|", -1);
        out[0] = parseTokenPart(parts, 0);
        out[1] = parseTokenPart(parts, 1);
        out[2] = parseTokenPart(parts, 2);
        out[3] = parseTokenPart(parts, 3);
        return out;
    }

    /** Satu kolom angka hasil TOKEN_JS: -1 bila kosong / bukan angka /
     *  di luar rentang (count 0..1 triliun, pct 0..100 — kolom 0 dan 2
     *  adalah count, kolom 1 dan 3 adalah pct). */
    private static long parseTokenPart(String[] parts, int idx) {
        if (idx >= parts.length) return -1;
        try {
            long n = Long.parseLong(parts[idx].trim());
            if (idx == 0 || idx == 2) {
                if (n >= 0 && n <= 1000000000000L) return n;
            } else {
                if (n >= 0 && n <= 100) return n;
            }
        } catch (NumberFormatException ignored) {}
        return -1;
    }

    /**
     * v2.2: jumlahkan token SEMUA akun untuk box STATISTIK (total Token
     * Gratis / total Token Tambahan). counts[i] = jumlah tersisa akun
     * ke-i (-1 = tidak diketahui), pcts[i] = % tersisa (-1 = tidak
     * diketahui), kedua array sama panjang (akun tanpa data dilewati).
     * Kembalikan long[2] = {totalCount, overallPct}:
     *  - totalCount = jumlah semua count yang diketahui (0 bila tidak
     *    ada yang diketahui).
     *  - overallPct = % tersisa KESELURUHAN dari data nyata: tiap akun
     *    yang count DAN pct-nya diketahui (1..100) punya total implisit
     *    = count*100/pct; overall = round(100 * totalTersisa /
     *    totalImplisit). pct 0 (habis) tidak punya total implisit
     *    hingga — akun itu masuk totalCount tapi tidak ke penyebut.
     *    -1 bila tidak ada akun yang bisa dihitung persennya.
     * Tidak pernah throw, tidak pernah mengarang angka.
     */
    public static long[] sumTokenTotals(long[] counts, int[] pcts) {
        long[] out = new long[] { 0, UNKNOWN_PCT };
        if (counts == null || pcts == null) return out;
        int n = Math.min(counts.length, pcts.length);
        long totalRemaining = 0;
        double totalImplied = 0;
        boolean anyPct = false;
        for (int i = 0; i < n; i++) {
            long c = counts[i];
            int p = pcts[i];
            if (c >= 0) totalRemaining += c;
            if (c >= 0 && p >= 1 && p <= 100) {
                totalImplied += (double) c * 100.0 / (double) p;
                anyPct = true;
            }
        }
        out[0] = totalRemaining;
        if (anyPct && totalImplied > 0) {
            out[1] = Math.round(100.0 * (double) totalRemaining / totalImplied);
            if (out[1] < 0) out[1] = 0;
            if (out[1] > 100) out[1] = 100;
        }
        return out;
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
