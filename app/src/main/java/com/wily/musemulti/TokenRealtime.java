package com.wily.musemulti;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * TokenRealtime — logika murni token realtime v3.20 (permintaan
 * Wily 28 Des 2026 sore: token harian + perubahan sewaktu-waktu
 * realtime, akurat, no bug).
 *
 * FAKTA JUJUR: muse.ai hanya mengekspos Token Gratis mingguan
 * (% digunakan + reset) dan Token Tambahan (sisa + %). Tidak ada
 * token harian dari server yang diketahui. "Hari ini" di aplikasi
 * ini adalah DELTA TERAMATI di HP ini: baseline = bacaan pertama
 * hari ini (waktu lokal HP), delta = bacaan terakhir - baseline.
 * Tidak pernah angka karangan; label UI menyebut "teramati".
 *
 * Realtime yang jujur: tidak ada push/websocket kuota dari
 * muse.ai yang diketahui aman dipakai. Yang bisa: baca ulang
 * cepat saat foreground (REST 15 detik di beranda dengan path
 * teringat + backoff kegagalan, DOM panel 5 detik, baca sesudah
 * balasan selesai), kartu beranda ikut berubah <=1 detik sesudah
 * proses panel menulis nilai baru (sidik jari token dicek timer
 * 1 detik yang sudah ada), dan latar tetap JobScheduler ~15
 * menit (batas Android). Polling REST yang gagal TIDAK diulang
 * membabi buta: backoff 1->2->4->5 menit supaya tidak membakar
 * baterai/kuota dan tidak terlihat seperti spam ke server.
 */
public final class TokenRealtime {

    private TokenRealtime() {
    }

    /** Siklus refresh token beranda saat foreground. */
    public static final long HOME_INTERVAL_MS = 15000;
    /** Data token lebih tua dari ini = basi, refresh sekarang. */
    public static final long STALE_MS = 8000;
    /** Jeda minimum baca token sesudah balasan chat selesai. */
    public static final long CHAT_READ_MIN_GAP_MS = 8000;
    /** Debounce MutationObserver: diam sekian ms = balasan selesai. */
    public static final long REPLY_SETTLE_MS = 2500;

    /** Path REST diurutkan: path terakhir yang BERHASIL duluan
     *  (satu request, bukan lima), sisanya menyusul urutan asli.
     *  preferred tidak dikenal/kosong = urutan asli. */
    public static String[] orderedPaths(String[] all, String preferred) {
        if (all == null || all.length == 0) return new String[0];
        ArrayList<String> out = new ArrayList<String>();
        if (preferred != null) {
            for (String p : all) {
                if (preferred.equals(p)) out.add(p);
            }
        }
        for (String p : all) {
            if (!out.contains(p)) out.add(p);
        }
        return out.toArray(new String[out.size()]);
    }

    /** Backoff sesudah REST gagal beruntun: 1,2,4,5,5,... menit.
     *  streak<=0 = 0 (belum pernah gagal, boleh coba sekarang). */
    public static long restBackoffMs(int failStreak) {
        if (failStreak <= 0) return 0;
        long[] steps = {60000, 120000, 240000, 300000};
        return steps[Math.min(failStreak - 1, steps.length - 1)];
    }

    /** Boleh coba REST sekarang? Gagal terakhir + backoff lewat,
     *  atau belum pernah gagal. Jam mundur (now<lastFail) = boleh
     *  (jangan terkunci selamanya oleh jam HP yang berubah). */
    public static boolean shouldTryRest(long now, long lastFailMs,
            int failStreak) {
        if (failStreak <= 0 || lastFailMs <= 0) return true;
        if (now < lastFailMs) return true;
        return now - lastFailMs >= restBackoffMs(failStreak);
    }

    /** Kunci hari lokal "yyyy-MM-dd" untuk baseline harian. */
    public static String dayKey(long nowMs, TimeZone tz) {
        Calendar c = Calendar.getInstance(
                tz == null ? TimeZone.getDefault() : tz);
        c.setTimeInMillis(nowMs);
        return c.get(Calendar.YEAR) + "-"
                + pad2(c.get(Calendar.MONTH) + 1) + "-"
                + pad2(c.get(Calendar.DAY_OF_MONTH));
    }

    private static String pad2(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    /**
     * Catat bacaan token ke baseline harian (dipanggil SEMUA jalur
     * tulis token: REST, DOM beranda, JSON, DOM panel — satu
     * aturan, tidak ada jalur yang tertinggal).
     * freePct/xCount -1 = jenis itu tidak terbaca kali ini.
     * Hari berganti: baseline = bacaan ini. % Gratis turun dari
     * baseline (reset mingguan) atau sisa Tambahan naik dari
     * baseline (topup masuk): baseline digeser ke bacaan ini
     * supaya delta hari ini tidak negatif/menyesatkan.
     */
    public static void recordDaily(StateStore p, StateStore.Editor e,
            int freePct, long xCount, long nowMs) {
        if (p == null || e == null) return;
        String today = dayKey(nowMs, null);
        String stored = p.getString(MainActivity.KEY_TOKEN_DAY_DATE, "");
        if (!today.equals(stored)) {
            e.putString(MainActivity.KEY_TOKEN_DAY_DATE, today);
            if (freePct >= 0) {
                e.putInt(MainActivity.KEY_TOKEN_DAY_FREE_BASE, freePct);
            } else {
                e.remove(MainActivity.KEY_TOKEN_DAY_FREE_BASE);
            }
            if (xCount >= 0) {
                e.putLong(MainActivity.KEY_TOKEN_DAY_X_BASE, xCount);
            } else {
                e.remove(MainActivity.KEY_TOKEN_DAY_X_BASE);
            }
            return;
        }
        if (freePct >= 0) {
            int base = p.getInt(MainActivity.KEY_TOKEN_DAY_FREE_BASE, -1);
            if (base < 0 || freePct < base) {
                e.putInt(MainActivity.KEY_TOKEN_DAY_FREE_BASE, freePct);
            }
        }
        if (xCount >= 0) {
            long base = p.getLong(MainActivity.KEY_TOKEN_DAY_X_BASE, -1);
            if (base < 0 || xCount > base) {
                e.putLong(MainActivity.KEY_TOKEN_DAY_X_BASE, xCount);
            }
        }
    }

    /**
     * Teks delta hari ini untuk kartu, mis.
     * "Hari ini teramati: Gratis +3% • Tambahan -1.2M".
     * "" bila belum ada delta yang bisa dinyatakan jujur (baseline
     * belum ada / hari sudah berganti / delta nol semua — nol
     * ditampilkan sebagai "belum berubah" hanya bila baseline ada
     * dan bacaan sekarang ada, supaya Wily tahu bacaan hidup).
     */
    public static String dailyDeltaText(String storedDay, long nowMs,
            int baseFree, int curFree, long baseX, long curX) {
        if (storedDay == null || !storedDay.equals(dayKey(nowMs, null))) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        boolean anyBase = false;
        if (baseFree >= 0 && curFree >= 0) {
            anyBase = true;
            int d = curFree - baseFree;
            if (d > 0) sb.append("Gratis +").append(d).append('%');
        }
        if (baseX >= 0 && curX >= 0) {
            anyBase = true;
            long used = baseX - curX;
            if (used > 0) {
                if (sb.length() > 0) sb.append(" • ");
                sb.append("Tambahan -")
                        .append(ProfileStats.formatCompact(used));
            }
        }
        if (sb.length() == 0) {
            return anyBase ? "Hari ini teramati: belum berubah" : "";
        }
        return "Hari ini teramati: " + sb.toString();
    }

    /** "baru saja" / "12 dtk lalu" / "3 mnt lalu" / "2 jam lalu" /
     *  "3 hari lalu" dari stempel sinkronisasi. "" bila belum
     *  pernah. Jam mundur diperlakukan "baru saja" (bukan negatif). */
    public static String relativeSyncText(long syncMs, long nowMs) {
        if (syncMs <= 0) return "";
        long diff = nowMs - syncMs;
        if (diff < 5000) return "baru saja";
        long sec = diff / 1000;
        if (sec < 60) return sec + " dtk lalu";
        long min = sec / 60;
        if (min < 60) return min + " mnt lalu";
        long hour = min / 60;
        if (hour < 24) return hour + " jam lalu";
        return (hour / 24) + " hari lalu";
    }
}
