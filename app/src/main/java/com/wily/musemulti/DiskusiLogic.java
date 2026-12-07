package com.wily.musemulti;

/**
 * DiskusiLogic — logika MURNI (tanpa import Android) untuk Ruangan
 * Diskusi (model seed949 DiskusiActivity + SantuyBosque/AI-Office).
 *
 * v3.16 (7 Des 2026, permintaan Wily): ruangan kini HANYA tab +
 * panel — kirim ke semua panel, Review berantai, Estafet,
 * RINGKASAN DISKUSI, transkrip bersama, dan konteks bersama
 * DIHAPUS. Yang tersisa di sini: jumlah panel + nama panel
 * (nama acak unik bila profil tidak punya nama — verdict HP
 * Wily 7 Des 2026 ~13:42 WIB). Semua konstanta + fungsi
 * kirim/poll/pemanasan/relay/review/transkrip/mentions dihapus
 * bersama fiturnya — jangan dipakai lagi.
 *
 * Semua konstanta + parsing di sini supaya bisa dites standalone
 * (TestV37). DiskusiActivity hanya memakai hasil fungsi ini.
 */
public final class DiskusiLogic {

    private DiskusiLogic() {}

    /** Jumlah panel Muse di ruangan (tanpa panel Claude di v3.7). */
    public static final int MAX_PANELS = 5;

    /** Batas panjang nama panel saat disimpan (DiskusiState). */
    public static final int MAX_CONTEXT_CHARS = 8000;

    // ---------- Nama panel (v3.9) ----------
    //
    // Tiap panel Muse HARUS punya nama sendiri (verdict HP Wily
    // 7 Des 2026 ~13:42 WIB: profil tanpa nama tampil "Akun
    // Mu..." dan membingungkan di chip). Bila profil tidak punya
    // nama (isDefaultProfileName), aplikasi memberi nama RANDOM
    // yang unik dari daftar ini — disimpan per panel di
    // DiskusiState supaya STABIL (nama yang sama selalu menunjuk
    // panel yang sama, tidak berubah tiap buka ruangan) dan bisa
    // diganti manual (ganti nama panel v3.7).

    /** Daftar nama panel acak — sopan, jelas beda satu sama lain,
     *  tidak ada yang sama dengan nama profil default. */
    public static final String[] RANDOM_PANEL_NAMES = {
            "Alya", "Miku", "Sakura", "Luna", "Aria", "Nova", "Kira",
            "Yuki", "Rei", "Sora", "Nia", "Mira", "Emi", "Rin", "Hana",
            "Yuna", "Zara", "Lila", "Suki", "Cici"
    };

    /** v3.9: true bila nama profil adalah nama DEFAULT (bukan nama
     *  pilihan pengguna): kosong, "Akun Muse", "Akun Muse N",
     *  atau awalan "Akun Mu" (tampilan terpotong "Akun Mu..."). */
    public static boolean isDefaultProfileName(String name) {
        if (name == null) return true;
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if (n.isEmpty()) return true;
        if (n.equals("akun muse")) return true;
        if (n.matches("akun muse \\d+")) return true;
        if (n.startsWith("akun mu")) return true;
        // v3.10: "Muse" / "Muse N" juga nama default — itu fallback
        // panelName() di DiskusiState, bukan nama yang dipilih
        // pengguna. Kalau nama seperti ini pernah tersimpan sebagai
        // nama profil (mis. disimpan dari dialog ganti nama yang
        // terisi fallback), panel harus tetap dapat nama acak.
        if ("muse".equals(n)) return true;
        if (n.matches("muse \\d+")) return true;
        return false;
    }

    /** v3.9: true bila [name] sudah dipakai di usedNames (tidak
     *  peka huruf besar/kecil), kecuali index excludeIndex
     *  (pakai -1 bila tidak ada yang dikecualikan). */
    public static boolean isNameTaken(String name, String[] usedNames,
            int excludeIndex) {
        if (name == null || usedNames == null) return false;
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if (n.isEmpty()) return false;
        for (int i = 0; i < usedNames.length; i++) {
            if (i == excludeIndex) continue;
            String u = usedNames[i];
            if (u != null && n.equals(
                    u.trim().toLowerCase(java.util.Locale.US))) {
                return true;
            }
        }
        return false;
    }

    /** v3.9: pilih satu nama acak dari RANDOM_PANEL_NAMES yang
     *  belum dipakai di usedNames (tidak peka huruf). null bila
     *  semua nama sudah dipakai (pemanggil memakai fallback
     *  "Nama N"). Deterministik bila rnd diberi seed yang sama
     *  (untuk tes). */
    public static String chooseAutoName(String[] usedNames,
            java.util.Random rnd) {
        java.util.ArrayList<String> pool =
                new java.util.ArrayList<String>();
        for (int i = 0; i < RANDOM_PANEL_NAMES.length; i++) {
            pool.add(RANDOM_PANEL_NAMES[i]);
        }
        java.util.Random r = rnd == null ? new java.util.Random() : rnd;
        while (!pool.isEmpty()) {
            int pick = r.nextInt(pool.size());
            String cand = pool.remove(pick);
            if (!isNameTaken(cand, usedNames, -1)) return cand;
        }
        return null;
    }
}
