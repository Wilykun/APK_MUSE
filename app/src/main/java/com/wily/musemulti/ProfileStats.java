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
 *    1500000 -> "1.5M", 2300000000 -> "2.3B") + % digunakan. Hasil deteksi
 *    JS (TOKEN_JS di BrowserActivity) berbentuk "COUNT|PCT" dan diurai
 *    parseTokenResult — "-1" berarti tidak diketahui (kartu tampil "—",
 *    BUKAN angka palsu). KOREKSI v2.5 (Wily, 4 Des 2026 ~11:10 WIB):
 *    % yang dibaca dari halaman muse.ai adalah % TERPAKAI
 *    — 100% berarti sudah kena limit, 0% berarti belum dipakai.
 *  - "Terakhir Login" + "Login Hari Ini" dibaca dari riwayat login
 *    (entri "dd MMM yyyy HH:mm", terbaru dulu): parseHistoryTime
 *    mengubah satu entri menjadi milidetik (atau -1 bila tidak bisa
 *    diurai — mis. locale HP berubah), isToday memeriksa apakah
 *    milidetik itu hari ini.
 */
public final class ProfileStats {

    private ProfileStats() {}

    /** Nilai "tidak diketahui" untuk jumlah token / persen digunakan. */
    public static final long UNKNOWN_COUNT = -1;
    public static final int UNKNOWN_PCT = -1;

    // v3.2: kandidat URL halaman Penggunaan (Settings > Umum >
    // Penggunaan) — sumber data token satu-satunya. Bukti dari kode
    // v3.0/v3.1: refresh 60 detik memuat "halaman terakhir" (biasanya
    // halaman chat) atau beranda — seksi Penggunaan TIDAK ADA di dua
    // halaman itu, dan TOKEN_JS melewati elemen di dalam wadah
    // chat/pesan — jadi pindaian hampir selalu kosong dan nilai lama
    // dipertahankan walau Wily sudah chat lama. Karena itu kandidat
    // settings didahulukan; halaman terakhir + beranda hanya cadangan.
    // TIDAK ADA API resmi gratis untuk kuota ini (riset GitHub 6 Des
    // 2026: tidak ada kode APK Muse resmi; aiuse memakai token
    // device-login Muse Code, bukan sesi web; useapi.net berbayar dan
    // mengirim sesi ke pihak ketiga; wrapper otomasi dilarang) — jadi
    // halaman Penggunaan tetap satu-satunya sumber, dibaca lokal.
    public static final String[] USAGE_URL_CANDIDATES = {
            "https://muse.ai/settings",
            "https://muse.ai/settings/general",
            "https://muse.ai/settings/usage"
    };

    /** v3.2: daftar URL yang dicoba untuk membaca token SATU profil,
     *  urut: halaman Penggunaan dulu, lalu halaman terakhir profil
     *  bila berbeda, lalu beranda. Tanpa duplikat; beranda selalu
     *  terakhir. Murni Java — dites TestV32. */
    public static java.util.ArrayList<String> refreshUrlCandidates(
            String lastUrl, String homeUrl) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (String u : USAGE_URL_CANDIDATES) {
            if (!out.contains(u)) out.add(u);
        }
        if (lastUrl != null) {
            String last = lastUrl.trim();
            if (!last.isEmpty() && !out.contains(last)
                    && !last.equals(homeUrl)) {
                out.add(last);
            }
        }
        if (homeUrl != null && !homeUrl.trim().isEmpty()
                && !out.contains(homeUrl)) {
            out.add(homeUrl);
        }
        return out;
    }

    /** v3.2: true bila URL ini halaman settings muse.ai (persis
     *  /settings atau di bawahnya — bukan sekadar berawalan sama). */
    public static boolean isSettingsUrl(String url) {
        if (url == null) return false;
        String u = url.trim();
        for (String base : new String[]{"https://muse.ai/settings",
                "https://www.muse.ai/settings"}) {
            if (u.equals(base)) return true;
            if (u.startsWith(base + "/") || u.startsWith(base + "?")
                    || u.startsWith(base + "#")) return true;
        }
        return false;
    }

    // v3.3 (BUG: tombol telepon/panggilan suara tidak muncul di chat
    // dalam APK, padahal akun yang sama menampilkannya di web resmi
    // muse.ai — laporan Wily 6 Des 2026 ~21:34 WIB): User-Agent
    // bawaan WebView mengandung penanda in-app `; wv` dan
    // `Version/4.0` — situs bisa mendeteksi WebView dari token itu
    // (UA tab Chrome biasa TIDAK mengandung `wv`) dan menyembunyikan
    // UI panggilan suara / menyajikan pengalaman terbatas. Akun yang
    // sama + halaman yang sama + UA yang berbeda adalah satu-satunya
    // perbedaan klien antara web dan APK, jadi ini tersangka utama.
    // chromeUserAgent mengubah UA WebView bawaan menjadi UA Chrome
    // mobile biasa: buang `; wv` dan `Version/4.0`, sisanya
    // (Chrome/<versi>, Mobile, Safari) dipertahankan apa adanya.
    // Ini HANYA string User-Agent — bukan bypass: login tetap manual,
    // sesi tetap milik pengguna, tanpa otomasi/scraping/proxy/VPN.
    // Null/kosong/bukan UA WebView -> dikembalikan apa adanya.
    // Murni Java — dites TestV33.
    /** UA Chrome mobile eksplisit untuk request HTTP non-WebView
     *  (v3.19: chromeUserAgent(null) mengembalikan null sehingga
     *  REST token/auth-check jalan tanpa UA Chrome yang dimaksud). */
    public static final String DEFAULT_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    public static String chromeUserAgent(String defaultUa) {
        if (defaultUa == null) return DEFAULT_CHROME_UA;
        String ua = defaultUa.trim();
        // v3.21: UA kosong TIDAK boleh diteruskan apa adanya —
        // setUserAgentString("") membuat muse.ai menyajikan
        // varian halaman tanpa UI panggilan/lampiran lengkap
        // (simbol telepon + menu "+" hilang, laporan Wily
        // 29 Des 2026). Pakai UA Chrome mobile eksplisit.
        if (ua.isEmpty()) return DEFAULT_CHROME_UA;
        // "; wv" di dalam kurung, mis. "(Linux; Android 13; Pixel 7; wv)"
        // dan bentuk ringkas Android 17+ "(Linux; Android 10; K; wv)".
        ua = ua.replace("; wv", "");
        // Penanda WebView lain: "Version/4.0" (versi WebView, bukan
        // versi Chrome — Chrome asli tidak pernah memakainya).
        ua = ua.replace("Version/4.0 ", "");
        ua = ua.replace("Version/4.0", "");
        // Rapikan spasi ganda yang mungkin tersisa.
        while (ua.indexOf("  ") >= 0) ua = ua.replace("  ", " ");
        return ua.trim();
    }

    // v3.2: JALUR DETEKSI KEDUA — JSON subscription aplikasi resmi
    // (temuan GitHub 6 Des 2026: repo csr0403p-bit/muse-aura-reverse,
    // decompile jadx com.facebook.aura v16.0.0.11.159): endpoint
    // GET /hatch/subscription?include=agreement,offers, respons
    // ViewerSubscriptionResponseJson (usage.percent_used,
    // quota_status, state; topup_balance, topup_total, ...).
    // PERINGATAN: auth aplikasi Android (gateway + VM token) TIDAK
    // SAMA dengan sesi web — apakah sesi web muse.ai bisa memanggil
    // path ini BELUM terverifikasi. Karena itu jalur ini HANYA dicoba
    // dari WebView tersembunyi dengan cookie sesi profil itu sendiri
    // (origin muse.ai saja, credentials include) dan HANYA dipakai
    // bila responsnya JSON valid; gagal/kosong -> fallback ke pindaian
    // DOM (TOKEN_JS) seperti biasa. Tidak pernah angka palsu.
    public static final String[] SUBSCRIPTION_JSON_PATHS = {
            "/hatch/subscription?include=agreement,offers",
            "/api/hatch/subscription?include=agreement,offers"
    };

    /** v3.2: urai JSON ViewerSubscriptionResponse mentah -> long[]
     *  { freePct, extraCount, extraPct } (-1 = tidak diketahui).
     *  freePct = usage.percent_used (0-100); extraCount =
     *  topup_balance (sisa token tambahan) — hanya bila topup_total
     *  > 0 (ada topup); extraPct = % tambahan yang sudah dipakai =
     *  (total - sisa) / total. Bukan JSON (HTML/error) atau kunci
     *  tidak ada -> semua -1. */
    public static long[] parseSubscriptionJson(String raw) {
        long[] out = new long[]{-1, -1, -1};
        if (raw == null) return out;
        String s = raw.trim();
        // 123 = kode karakter kurung kurawal buka (ditulis angka
        // supaya tidak ada literal kurung di string).
        if (s.isEmpty() || s.charAt(0) != 123) return out;
        long pct = parseJsonLong(s, "percent_used");
        if (pct >= 0 && pct <= 100) out[0] = pct;
        long bal = parseJsonLong(s, "topup_balance");
        long tot = parseJsonLong(s, "topup_total");
        if (tot > 0 && bal >= 0 && bal <= tot) {
            out[1] = bal;
            out[2] = Math.round(100.0 * (tot - bal) / tot);
        }
        return out;
    }

    /**
     * v3.20: urai respons Server Action fetchSubscriptionAction
     * (RSC text/x-component — jalur TERBUKTI untuk sesi web dari
     * riset GitHub 28 Des 2026: peraja/muse-multi, ldjx7,
     * seekstars306, CodexBar). Bentuk field camelCase:
     * usage.percentUsed (integer %), usage.resetsAt (detik Unix),
     * topupBalance/topupTotal (satuan INTERNAL, BUKAN jumlah
     * token — tidak pernah dikonversi), topupRowValueLabel mis.
     * "25% used (1.5B tokens left)".
     * Kembalikan long[] {freePct, extraCount, extraPct,
     * resetsAtSec}; extra hanya dari label teks server (jumlah +
     * % apa adanya), bukan dari topupBalance. Tidak ketemu = -1.
     */
    public static long[] parseSubscriptionAction(String raw) {
        long[] out = new long[]{-1, -1, -1, -1};
        if (raw == null || raw.isEmpty()) return out;
        long pct = parseJsonLong(raw, "percentUsed");
        if (pct >= 0 && pct <= 100) out[0] = pct;
        long resets = parseJsonLong(raw, "resetsAt");
        if (resets > 1000000000L) out[3] = resets;
        String label = parseJsonString(raw, "topupRowValueLabel");
        if (label != null) {
            java.util.regex.Matcher pm = java.util.regex.Pattern
                    .compile("(\\d+(?:[.,]\\d+)?)\\s*%")
                    .matcher(label);
            if (pm.find()) {
                try {
                    double v = Double.parseDouble(
                            pm.group(1).replace(',', '.'));
                    if (v >= 0 && v <= 100) out[2] = Math.round(v);
                } catch (NumberFormatException ignored) {}
            }
            java.util.regex.Matcher cm = java.util.regex.Pattern
                    .compile("([\\d.,]+)\\s*([KMBkmb])?\\s*tokens?\\s+left",
                            java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(label);
            if (cm.find()) {
                try {
                    double v = Double.parseDouble(
                            cm.group(1).replace(",", ""));
                    String suf = cm.group(2);
                    if (suf != null) {
                        char c = Character.toLowerCase(suf.charAt(0));
                        if (c == 'k') v *= 1000;
                        else if (c == 'm') v *= 1000000;
                        else if (c == 'b') v *= 1000000000;
                    }
                    long n = Math.round(v);
                    if (n >= 0 && n <= 1000000000000L) out[1] = n;
                } catch (NumberFormatException ignored) {}
            }
        }
        return out;
    }

    /** Cari string sesudah "key":"..." (escape sederhana). */
    private static String parseJsonString(String s, String key) {
        String pat = "\"" + key + "\"";
        int i = s.indexOf(pat);
        if (i < 0) return null;
        int c = s.indexOf(':', i + pat.length());
        if (c < 0) return null;
        int q = s.indexOf('"', c + 1);
        if (q < 0) return null;
        StringBuilder sb = new StringBuilder();
        for (int j = q + 1; j < s.length(); j++) {
            char ch = s.charAt(j);
            if (ch == '\\' && j + 1 < s.length()) {
                sb.append(s.charAt(j + 1));
                j++;
            } else if (ch == '"') {
                return sb.toString();
            } else {
                sb.append(ch);
            }
        }
        return null;
    }

    /** v3.2: cari angka bulat sesudah "key": di JSON mentah (tanpa
     *  org.json — kelas ini murni Java, dites standalone). -1 bila
     *  kunci tidak ada / nilainya bukan angka. */
    private static long parseJsonLong(String s, String key) {
        String pat = "\"" + key + "\"";
        int i = s.indexOf(pat);
        if (i < 0) return -1;
        int c = s.indexOf(':', i + pat.length());
        if (c < 0) return -1;
        int j = c + 1;
        while (j < s.length()
                && (s.charAt(j) == ' ' || s.charAt(j) == '\t')) j++;
        int k = j;
        if (k < s.length() && s.charAt(k) == '-') k++;
        while (k < s.length()
                && s.charAt(k) >= '0' && s.charAt(k) <= '9') k++;
        if (k == j || (k == j + 1 && s.charAt(j) == '-')) return -1;
        try {
            return Long.parseLong(s.substring(j, k));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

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
        // v3.19: 999999 -> v=999.999K membulat jadi "1000K"; naikkan
        // satuan bila hasil bulat mencapai 1000 (999999 -> "1M").
        if (Math.round(v) >= 1000 && !"B".equals(suffix)) {
            return formatCompact(Math.round(v / 1000.0)
                    * ("K".equals(suffix) ? 1000000L : 1000000000L));
        }
        if (v >= 10) return String.valueOf(Math.round(v)) + suffix;
        String s = String.format(Locale.US, "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + suffix;
    }

    /**
     * v2.4: urai hasil TOKEN_JS — format baru 6 kolom
     * "FC|FP|FR|XC|XP|XR" (kolom 2 dan 5 = teks reset, BUKAN angka —
     * diurai parseTokenReset). Angka: gratis di kolom 0–1, tambahan di
     * kolom 3–4. Format lama tetap diterima: 4 kolom v2.2
     * "FC|FP|XC|XP" dan 2 kolom v2.0 "C|P". Kembalikan long[4] =
     * {freeCount, freePct, extraCount, extraPct}; -1 berarti tidak
     * diketahui. FP/XP adalah % TERPAKAI (v2.5: % dari halaman
     * muse.ai memang % pemakaian — 100% = kena limit, 0% = belum
     * dipakai). Input null/kosong/rusak -> {-1,-1,-1,-1}. Validasi
     * sama seperti parseTokenResult (count 0..1 triliun, pct 0..100).
     * Tidak pernah throw.
     */
    public static long[] parseTokenResult2(String raw) {
        long[] out = new long[] { UNKNOWN_COUNT, UNKNOWN_PCT,
                UNKNOWN_COUNT, UNKNOWN_PCT };
        if (raw == null) return out;
        String v = AvatarPick.unescapeJsString(raw).trim();
        if (v.isEmpty()) return out;
        String[] parts = v.split("\\|", -1);
        out[0] = parseTokenPart(parts, 0, true);
        out[1] = parseTokenPart(parts, 1, false);
        if (parts.length >= 6) {
            // v2.4: kolom 2 = teks reset gratis, kolom 5 = teks reset
            // tambahan — angka tambahan ada di kolom 3 dan 4.
            out[2] = parseTokenPart(parts, 3, true);
            out[3] = parseTokenPart(parts, 4, false);
        } else {
            out[2] = parseTokenPart(parts, 2, true);
            out[3] = parseTokenPart(parts, 3, false);
        }
        return out;
    }

    /**
     * v2.4: ambil teks info reset dari hasil TOKEN_JS 6 kolom
     * "FC|FP|FR|XC|XP|XR" — kolom 2 = reset Token Gratis, kolom 5 =
     * reset Token Tambahan. Teks dibersihkan: spasi luar dibuang,
     * karakter '|' (pemisah kolom) dibuang, maks 48 karakter. ""
     * bila tidak ada / format lama / rusak — pemanggil menampilkan
     * "Reset: —". Tidak pernah throw, tidak pernah mengarang tanggal.
     */
    public static String parseTokenReset(String raw, boolean extra) {
        if (raw == null) return "";
        String v = AvatarPick.unescapeJsString(raw).trim();
        if (v.isEmpty()) return "";
        String[] parts = v.split("\\|", -1);
        if (parts.length < 6) return "";
        String s = parts[extra ? 5 : 2].trim().replace("|", " ").trim();
        if (s.length() > 48) s = s.substring(0, 48).trim();
        return s;
    }

    /**
     * v2.4: baris "Reset: ..." di bawah bar limit tiap jenis token.
     * Teks reset apa adanya dari halaman; bila teksnya sendiri sudah
     * berawalan "Reset" (mis. "Reset 5 Des") tidak ditambah awalan
     * lagi. "" / null -> "Reset: —" (JANGAN mengarang tanggal reset).
     */
    public static String resetLineText(String reset) {
        if (reset == null) return "Reset: —";
        String s = reset.trim();
        if (s.isEmpty()) return "Reset: —";
        if (s.length() > 48) s = s.substring(0, 48).trim();
        if (s.toLowerCase(Locale.US).startsWith("reset")) {
            return s.substring(0, 1).toUpperCase(Locale.US) + s.substring(1);
        }
        return "Reset: " + s;
    }

    /**
     * v2.5: kategori warna bar limit token — bar = % TERPAKAI langsung
     * (v2.4 menghitungnya dari % yang disimpan sebagai sisa via usedPct
     * — DIHAPUS v2.5 karena % dari halaman memang sudah % digunakan). Aturan Wily:
     * hijau = pemakaian rendah, merah = pemakaian 90%+ (kena limit,
     * lalu menunggu reset). used di luar 0..100 -> -1 (bar kosong, "—").
     */
    public static final int BAR_GREEN = 0;
    public static final int BAR_AMBER = 1;
    public static final int BAR_RED = 2;

    /** Kategori warna bar dari % digunakan: 0–49 hijau, 50–89 kuning,
     *  90–100 merah; -1 bila % digunakan tidak diketahui. */
    public static int barCategory(int used) {
        if (used < 0 || used > 100) return -1;
        if (used < 50) return BAR_GREEN;
        if (used < 90) return BAR_AMBER;
        return BAR_RED;
    }

    /** Satu kolom angka hasil TOKEN_JS: -1 bila kosong / bukan angka /
     *  di luar rentang (count 0..1 triliun, pct 0..100). isCount=true
     *  untuk kolom jumlah, false untuk kolom %. */
    private static long parseTokenPart(String[] parts, int idx, boolean isCount) {
        if (idx >= parts.length) return -1;
        try {
            long n = Long.parseLong(parts[idx].trim());
            if (isCount) {
                if (n >= 0 && n <= 1000000000000L) return n;
            } else {
                if (n >= 0 && n <= 100) return n;
            }
        } catch (NumberFormatException ignored) {}
        return -1;
    }

    /**
     * v2.2: jumlahkan token SEMUA akun untuk box STATISTIK (total Token
     * Gratis / total Token Tambahan). counts[i] = jumlah token akun
     * ke-i yang tertera di indikator (-1 = tidak diketahui), pcts[i]
     * = % TERPAKAI akun itu (-1 = tidak diketahui), kedua array sama
     * panjang (akun tanpa data dilewati). Kembalikan long[2] =
     * {totalCount, overallUsedPct}:
     *  - totalCount = jumlah semua count yang diketahui (0 bila tidak
     *    ada yang diketahui).
     *  - overallUsedPct = % TERPAKAI KESELURUHAN dari data nyata.
     *    Asumsi (sesuai deteksi v2.0–v2.4): count adalah jumlah yang
     *    tertera di indikator, jadi tiap akun yang count DAN %-
     *    digunakannya diketahui (digunakan 0..99) punya total implisit
     *    = count*100/(100-digunakan) dan jumlah digunakan =
     *    totalImplisit - count; overall = round(100 * totalTerpakai
     *    / totalImplisit). Akun yang 100% digunakan TIDAK masuk
     *    penyebut — totalnya tidak bisa disimpulkan dari count yang
     *    tertera (seharusnya 0 bila memang habis). -1 bila tidak ada
     *    akun yang bisa dihitung persennya.
     * Tidak pernah throw, tidak pernah mengarang angka.
     */
    public static long[] sumTokenTotals(long[] counts, int[] pcts) {
        long[] out = new long[] { 0, UNKNOWN_PCT };
        if (counts == null || pcts == null) return out;
        int n = Math.min(counts.length, pcts.length);
        long totalCount = 0;
        double totalImplied = 0;
        double totalUsed = 0;
        boolean anyPct = false;
        for (int i = 0; i < n; i++) {
            long c = counts[i];
            int p = pcts[i];
            if (c >= 0) totalCount += c;
            if (c >= 0 && p >= 0 && p < 100) {
                double implied = (double) c * 100.0 / (double) (100 - p);
                totalImplied += implied;
                totalUsed += implied - (double) c;
                anyPct = true;
            }
        }
        out[0] = totalCount;
        if (anyPct && totalImplied > 0) {
            out[1] = Math.round(100.0 * totalUsed / totalImplied);
            if (out[1] < 0) out[1] = 0;
            if (out[1] > 100) out[1] = 100;
        }
        return out;
    }

    /**
     * v3.0 (BUG B): Token Gratis TIDAK PERNAH menampilkan jumlah — box
     * STATISTIK "TOKEN GRATIS" hanya menampilkan % keseluruhan.
     * Tanpa jumlah, % keseluruhan tidak bisa dihitung dari total implisit
     * (sumTokenTotals butuh count), jadi dipakai RATA-RATA % digunakan
     * semua akun yang % -nya diketahui (bobot sama tiap akun), dibulatkan.
     * -1 bila tidak ada satu pun % diketahui ("—"). Tidak pernah throw.
     */
    public static int avgUsedPct(int[] pcts) {
        if (pcts == null) return UNKNOWN_PCT;
        int sum = 0;
        int n = 0;
        for (int i = 0; i < pcts.length; i++) {
            int p = pcts[i];
            if (p >= 0 && p <= 100) {
                sum += p;
                n++;
            }
        }
        if (n == 0) return UNKNOWN_PCT;
        return Math.round((float) sum / (float) n);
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

    /** Singkatan bulan Indonesia untuk format tanggal ("04 Des 2026
     *  05:17") — array eksplisit supaya tidak tergantung locale HP
     *  (SimpleDateFormat "MMM" dengan Locale.getDefault() bisa
     *  menghasilkan singkatan bahasa lain bila locale HP bukan
     *  Indonesia). */
    private static final String[] MONTH_ID = {
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des" };

    /**
     * v2.8: format waktu login sesi ini untuk baris RIWAYAT LOGIN di
     * kartu profil — "04 Des 2026 05:17" (tanggal + jam:menit, TANPA
     * detik), zona waktu HP. Tanpa timestamp (<= 0) -> "—".
     */
    public static String formatLoginHistory(long millis) {
        if (millis <= 0) return "—";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.getDefault(), "%02d %s %04d %02d:%02d",
                c.get(Calendar.DAY_OF_MONTH),
                MONTH_ID[c.get(Calendar.MONTH)],
                c.get(Calendar.YEAR),
                c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE));
    }

    /**
     * v3.5: format stempel sinkronisasi token — "HH:MM" (jam:menit,
     * TANPA detik, zona waktu HP) untuk baris "Terakhir diperbarui"
     * di kartu profil + catatan STATISTIK. 0 / negatif -> "—"
     * (belum pernah disinkronkan). Tidak pernah throw.
     */
    public static String formatSyncTime(long millis) {
        if (millis <= 0) return "—";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return String.format(Locale.getDefault(), "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE));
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
