package com.wily.musemulti;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;

/**
 * DiskusiState — state bersama Ruangan Diskusi v3.7 yang dibaca
 * segar dari disk (model seed949 DiskusiPanelNames).
 *
 * Disimpan di SATU file JSON (diskusi_state.json di filesDir) dan
 * dibaca segar dari disk setiap kali dipakai — bukan
 * SharedPreferences — supaya tiap instance panel di proses :spaceN
 * yang berbeda selalu melihat nama/konteks/peran terbaru
 * (SharedPreferences di-cache per proses dan bisa basi antar-proses).
 * Semua proses aplikasi berbagi filesDir yang sama (satu UID).
 *
 * Isi: nama tampil tiap panel (default = nama profil) + nama
 * acak yang tersimpan. TIDAK berisi cookie/sesi/pesan chat —
 * hanya pengaturan ruangan.
 */
public final class DiskusiState {

    private DiskusiState() {}

    private static final String FILE_NAME = "diskusi_state.json";

    private static File file(Context ctx) {
        return new File(ctx.getFilesDir(), FILE_NAME);
    }

    private static synchronized JSONObject load(Context ctx) {
        File f = file(ctx);
        if (!f.exists()) return new JSONObject();
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                java.io.ByteArrayOutputStream out =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new JSONObject(
                        new String(out.toByteArray(), "UTF-8"));
            } finally {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static synchronized void save(Context ctx, JSONObject j) {
        try {
            File tmp = new File(ctx.getFilesDir(), FILE_NAME + ".tmp");
            java.io.FileOutputStream out =
                    new java.io.FileOutputStream(tmp);
            try {
                out.write(j.toString().getBytes("UTF-8"));
            } finally {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
            tmp.renameTo(file(ctx));
        } catch (Exception ignored) {
        }
    }

    /** Nama tampil panel (0..4) — nama ubahan, atau nama profil.
     *  v3.9: bila profil tidak punya nama asli (nama default
     *  "Akun Muse N" / "Akun Mu..." / kosong), dipakai nama ACAK
     *  yang tersimpan (ensurePanelNames) — stabil antar buka
     *  ruangan. Urutan: nama ubahan > nama profil asli > nama
     *  acak tersimpan > "Muse N" darurat (tidak pernah kosong). */
    public static String panelName(Context ctx, int panelIndex,
            String defaultName) {
        JSONObject j = load(ctx);
        JSONObject names = j.optJSONObject("panelNames");
        if (names != null) {
            String n = names.optString(String.valueOf(panelIndex), "");
            if (n != null && !n.trim().isEmpty()) return n;
        }
        if (!DiskusiLogic.isDefaultProfileName(defaultName)) {
            return defaultName;
        }
        JSONObject auto = j.optJSONObject("autoNames");
        if (auto != null) {
            String a = auto.optString(String.valueOf(panelIndex), "");
            if (a != null && !a.trim().isEmpty()) return a;
        }
        return "Muse " + (panelIndex + 1);
    }

    /** v3.9: nama acak panel yang tersimpan ("" bila belum ada). */
    public static String autoPanelName(Context ctx, int panelIndex) {
        JSONObject j = load(ctx);
        JSONObject auto = j.optJSONObject("autoNames");
        if (auto == null) return "";
        return auto.optString(String.valueOf(panelIndex), "");
    }

    /** v3.9: pastikan tiap panel punya nama — bila panel tidak
     *  punya nama ubahan dan nama profilnya default ("Akun Muse
     *  N" / "Akun Mu..." / kosong), beri nama RANDOM yang unik
     *  dari DiskusiLogic.RANDOM_PANEL_NAMES dan SIMPAN per panel
     *  (stabil antar buka ruangan, tidak berubah-ubah). Dipanggil
     *  saat ruangan dibuka, sebelum chip/kartu dibangun — nama
     *  langsung tampil. Nama tidak boleh sama dengan nama profil
     *  lain, nama ubahan lain, atau nama acak panel lain. */
    public static void ensurePanelNames(Context ctx,
            String[] profileNames) {
        if (profileNames == null) return;
        JSONObject j = load(ctx);
        JSONObject names = j.optJSONObject("panelNames");
        if (names == null) names = new JSONObject();
        JSONObject auto = j.optJSONObject("autoNames");
        if (auto == null) auto = new JSONObject();
        // Nama yang sudah dipakai: semua nama profil + nama ubahan
        // + nama acak yang sudah tersimpan.
        java.util.ArrayList<String> used =
                new java.util.ArrayList<String>();
        for (int i = 0; i < profileNames.length; i++) {
            String p = profileNames[i];
            if (p != null && !p.trim().isEmpty()) used.add(p.trim());
        }
        for (int i = 0; i < profileNames.length; i++) {
            String c = names.optString(String.valueOf(i), "");
            if (c != null && !c.trim().isEmpty()) used.add(c.trim());
        }
        for (int i = 0; i < profileNames.length; i++) {
            String a = auto.optString(String.valueOf(i), "");
            if (a != null && !a.trim().isEmpty()) used.add(a.trim());
        }
        boolean changed = false;
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < profileNames.length; i++) {
            String custom = names.optString(String.valueOf(i), "");
            if (custom != null && !custom.trim().isEmpty()) continue;
            if (!DiskusiLogic.isDefaultProfileName(profileNames[i])) {
                continue;
            }
            String existing = auto.optString(String.valueOf(i), "");
            if (existing != null && !existing.trim().isEmpty()) continue;
            String[] usedArr = used.toArray(new String[0]);
            String pick = DiskusiLogic.chooseAutoName(usedArr, rnd);
            if (pick == null) {
                // Daftar habis (tidak mungkin dengan 5 panel / 20
                // nama) — fallback "Nama N" yang tetap unik.
                String base = DiskusiLogic.RANDOM_PANEL_NAMES[
                        i % DiskusiLogic.RANDOM_PANEL_NAMES.length];
                pick = base + " " + (i + 1);
                int suffix = 2;
                while (DiskusiLogic.isNameTaken(pick, usedArr, -1)
                        && suffix <= 100) {
                    pick = base + " " + (i + 1) + "-" + suffix;
                    suffix++;
                }
            }
            try {
                auto.put(String.valueOf(i), pick);
                changed = true;
                used.add(pick);
            } catch (Exception ignored) {
            }
        }
        if (changed) {
            try {
                j.put("autoNames", auto);
            } catch (Exception ignored) {
            }
            save(ctx, j);
        }
    }

    /** Simpan nama tampil panel. False bila nama kosong. */
    public static boolean setPanelName(Context ctx, int panelIndex,
            String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String n = name.trim();
        if (n.length() > DiskusiLogic.MAX_CONTEXT_CHARS) {
            n = n.substring(0, DiskusiLogic.MAX_CONTEXT_CHARS);
        }
        if (n.length() > 24) n = n.substring(0, 24).trim();
        if (n.isEmpty()) return false;
        JSONObject j = load(ctx);
        JSONObject names = j.optJSONObject("panelNames");
        if (names == null) names = new JSONObject();
        try {
            names.put(String.valueOf(panelIndex), n);
            j.put("panelNames", names);
        } catch (Exception e) {
            return false;
        }
        save(ctx, j);
        return true;
    }

    /** v3.10: HAPUS nama tampil panel (kembali ke nama profil /
     *  nama acak dari ensurePanelNames). Dipakai dialog ganti nama
     *  bila pengguna menyimpan nama default ("Muse 4", "Akun Muse
     *  4") — nama fallback tidak boleh tersimpan sebagai nama
     *  pilihan, kalau tidak panel tidak pernah dapat nama acak
     *  (itu sebab chip ke-4 menampilkan "Muse 4" di v3.9). */
    public static void clearPanelName(Context ctx, int panelIndex) {
        JSONObject j = load(ctx);
        JSONObject names = j.optJSONObject("panelNames");
        if (names == null) return;
        names.remove(String.valueOf(panelIndex));
        try {
            j.put("panelNames", names);
        } catch (Exception ignored) {
        }
        save(ctx, j);
    }

}
