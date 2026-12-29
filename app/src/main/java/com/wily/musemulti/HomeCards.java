package com.wily.musemulti;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * HomeCards — logika MURNI (tanpa import Android) untuk daftar
 * akun beranda v3.21 (permintaan Wily 29 Des 2026 dari video HP:
 * kartu akun horizontal kecil pas mobile, yang baru login di atas
 * realtime; lalu kategori di atas daftar akun sesuai token /
 * custom + pencarian, rapi, bisa diatur, token tiap akun kelihatan
 * realtime).
 *
 * Kategori (chip di atas grid, pilihan tersimpan):
 *  - SEMUA: semua profil, yang LOGIN di atas (login paling baru
 *    duluan), sisanya terakhir dibuka paling baru duluan.
 *  - LOGIN: hanya yang login, login paling baru duluan.
 *  - BELUM_LOGIN: hanya yang belum login, terakhir dibuka
 *    paling baru duluan.
 *  - TOKEN_TERBANYAK: Token Tambahan terbanyak duluan (31M di
 *    atas 19M); jumlah belum diketahui paling bawah.
 *  - GRATIS_PENUH: Token Gratis % digunakan terbesar duluan
 *    (100% = kena limit di paling atas); belum diketahui bawah.
 *  - CUSTOM: hanya profil dengan Token Tambahan >= ambang
 *    pilihan Wily (bisa diatur, tersimpan), terbanyak duluan.
 *
 * Semantik token TIDAK berubah: % = % digunakan, Token Gratis
 * persen saja, Token Tambahan jumlah + persen. Logika ini hanya
 * mengurutkan/menyaring dari nilai yang sudah terbaca — tidak
 * pernah mengarang angka. Dites standalone di TestV321.
 */
public final class HomeCards {

    private HomeCards() {
    }

    public static final int CAT_SEMUA = 0;
    public static final int CAT_LOGIN = 1;
    public static final int CAT_BELUM_LOGIN = 2;
    public static final int CAT_TOKEN_TERBANYAK = 3;
    public static final int CAT_GRATIS_PENUH = 4;
    public static final int CAT_CUSTOM = 5;
    public static final int CAT_COUNT = 6;

    /** Label chip kategori (urutan = konstanta CAT_*). */
    public static final String[] CATEGORY_LABELS = {
            "Semua", "Login", "Belum Login",
            "Token Terbanyak", "Gratis Penuh", "Custom"
    };

    /** Kategori tersimpan yang tidak dikenal -> SEMUA (aman). */
    public static int normalizeCategory(int cat) {
        return (cat >= 0 && cat < CAT_COUNT) ? cat : CAT_SEMUA;
    }

    /**
     * Jumlah kolom grid kartu dari lebar layar (dp). HP Wily
     * (~392dp) = 2 kolom horizontal; layar sangat sempit = 1;
     * landscape/tablet = 3-4. Kartu tidak pernah lebih sempit
     * dari ~150dp supaya teks token tetap terbaca.
     */
    public static int columnsForWidthDp(int widthDp) {
        if (widthDp < 300) return 1;
        if (widthDp < 600) return 2;
        if (widthDp < 900) return 3;
        return 4;
    }

    /**
     * Urutan tampil profil untuk kategori ini (sudah tersaring).
     * Semua array 0-based sepanjang count (indeks i = profil i+1):
     * loggedIn, loginRecency (login_since / last_login_millis,
     * 0 = tidak tahu), lastOpened, extraCount (Token Tambahan,
     * -1 = belum diketahui), freePct (Token Gratis % digunakan,
     * -1 = belum diketahui). customMinCount = ambang CUSTOM
     * (jumlah token, mis. 10_000_000). Array null/pendek aman:
     * nilai hilang dianggap belum diketahui. Stabil: seri penuh
     * -> id terkecil duluan (urutan tidak melompat-lompat).
     */
    public static int[] displayOrder(final int count, final int category,
            final boolean[] loggedIn, final long[] loginRecency,
            final long[] lastOpened, final long[] extraCount,
            final int[] freePct, final long customMinCount) {
        final int cat = normalizeCategory(category);
        List<Integer> ids = new ArrayList<Integer>();
        for (int i = 0; i < count; i++) {
            boolean login = loggedIn != null && i < loggedIn.length
                    && loggedIn[i];
            if (cat == CAT_LOGIN && !login) continue;
            if (cat == CAT_BELUM_LOGIN && login) continue;
            if (cat == CAT_CUSTOM) {
                long x = longAt(extraCount, i, -1);
                if (x < Math.max(0, customMinCount)) continue;
            }
            ids.add(Integer.valueOf(i + 1));
        }
        Collections.sort(ids, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int ia = a.intValue() - 1;
                int ib = b.intValue() - 1;
                int c = 0;
                if (cat == CAT_TOKEN_TERBANYAK || cat == CAT_CUSTOM) {
                    c = compareDescKnown(longAt(extraCount, ia, -1),
                            longAt(extraCount, ib, -1));
                    if (c != 0) return c;
                    c = compareLoginFirst(ia, ib, loggedIn);
                    if (c != 0) return c;
                } else if (cat == CAT_GRATIS_PENUH) {
                    c = compareDescKnown(intAt(freePct, ia, -1),
                            intAt(freePct, ib, -1));
                    if (c != 0) return c;
                    c = compareLoginFirst(ia, ib, loggedIn);
                    if (c != 0) return c;
                } else {
                    // SEMUA / LOGIN / BELUM_LOGIN: login di atas,
                    // yang baru login paling atas.
                    c = compareLoginFirst(ia, ib, loggedIn);
                    if (c != 0) return c;
                    boolean la = loggedIn != null && ia < loggedIn.length
                            && loggedIn[ia];
                    boolean lb = loggedIn != null && ib < loggedIn.length
                            && loggedIn[ib];
                    if (la && lb) {
                        c = Long.compare(longAt(loginRecency, ib, 0),
                                longAt(loginRecency, ia, 0));
                        if (c != 0) return c;
                    }
                }
                c = Long.compare(longAt(lastOpened, ib, 0),
                        longAt(lastOpened, ia, 0));
                if (c != 0) return c;
                return Integer.compare(a.intValue(), b.intValue());
            }
        });
        int[] out = new int[ids.size()];
        for (int i = 0; i < ids.size(); i++) out[i] = ids.get(i).intValue();
        return out;
    }

    private static int compareLoginFirst(int ia, int ib,
            boolean[] loggedIn) {
        boolean la = loggedIn != null && ia < loggedIn.length
                && loggedIn[ia];
        boolean lb = loggedIn != null && ib < loggedIn.length
                && loggedIn[ib];
        if (la == lb) return 0;
        return la ? -1 : 1;
    }

    /** Besar duluan; -1 (belum diketahui) selalu paling bawah. */
    private static int compareDescKnown(long a, long b) {
        boolean ka = a >= 0;
        boolean kb = b >= 0;
        if (ka != kb) return ka ? -1 : 1;
        if (!ka) return 0;
        return Long.compare(b, a);
    }

    private static long longAt(long[] arr, int i, long def) {
        return (arr != null && i >= 0 && i < arr.length) ? arr[i] : def;
    }

    private static int intAt(int[] arr, int i, int def) {
        return (arr != null && i >= 0 && i < arr.length) ? arr[i] : def;
    }

    /**
     * Teks token ringkas untuk kartu kecil (setengah lebar HP):
     * "Gratis: 12% digunakan" / "Tambahan: 31M • 0% digunakan" /
     * "Gratis: —" bila belum terbaca. Aturan tetap: Gratis TIDAK
     * PERNAH menampilkan jumlah, % selalu "% digunakan".
     */
    public static String compactTokenLine(boolean extra, long count,
            int pct) {
        if (!extra) {
            return pct >= 0 ? "Gratis: " + pct + "% digunakan"
                    : "Gratis: —";
        }
        if (count < 0 && pct < 0) return "Tambahan: —";
        if (count >= 0 && pct >= 0) {
            return "Tambahan: " + ProfileStats.formatCompact(count)
                    + " • " + pct + "% digunakan";
        }
        if (pct >= 0) return "Tambahan: " + pct + "% digunakan";
        return "Tambahan: " + ProfileStats.formatCompact(count);
    }
}
