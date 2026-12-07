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
 * Isi: nama tampil tiap panel (default = nama profil), konteks
 * bersama (maks 8000 karakter), peran tiap panel, kesimpulan yang
 * disematkan. TIDAK berisi cookie/sesi/pesan chat — hanya
 * pengaturan ruangan.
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

    /** Nama tampil panel (0..4) — nama ubahan, atau nama profil. */
    public static String panelName(Context ctx, int panelIndex,
            String defaultName) {
        JSONObject j = load(ctx);
        JSONObject names = j.optJSONObject("panelNames");
        if (names != null) {
            String n = names.optString(String.valueOf(panelIndex), "");
            if (n != null && !n.trim().isEmpty()) return n;
        }
        return defaultName == null || defaultName.isEmpty()
                ? "Muse " + (panelIndex + 1) : defaultName;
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

    /** Konteks bersama ("" bila belum diisi). */
    public static String sharedContext(Context ctx) {
        return load(ctx).optString("context", "");
    }

    /** Simpan konteks bersama (dipotong 8000 karakter). */
    public static void setSharedContext(Context ctx, String context) {
        String c = context == null ? "" : context;
        if (c.length() > DiskusiLogic.MAX_CONTEXT_CHARS) {
            c = c.substring(0, DiskusiLogic.MAX_CONTEXT_CHARS);
        }
        JSONObject j = load(ctx);
        try {
            j.put("context", c);
        } catch (Exception ignored) {
        }
        save(ctx, j);
    }

    /** Peran panel ("" bila belum diisi). */
    public static String panelRole(Context ctx, int panelIndex) {
        JSONObject j = load(ctx);
        JSONObject roles = j.optJSONObject("roles");
        if (roles == null) return "";
        return roles.optString(String.valueOf(panelIndex), "");
    }

    /** Simpan peran panel. */
    public static void setPanelRole(Context ctx, int panelIndex,
            String role) {
        String r = role == null ? "" : role.trim();
        if (r.length() > 500) r = r.substring(0, 500);
        JSONObject j = load(ctx);
        JSONObject roles = j.optJSONObject("roles");
        if (roles == null) roles = new JSONObject();
        try {
            roles.put(String.valueOf(panelIndex), r);
            j.put("roles", roles);
        } catch (Exception ignored) {
        }
        save(ctx, j);
    }

    /** Kesimpulan yang disematkan ("" bila belum ada). */
    public static String pinnedConclusion(Context ctx) {
        return load(ctx).optString("pinned", "");
    }

    /** Sematkan jawaban sebagai kesimpulan (menimpa yang lama). */
    public static void setPinnedConclusion(Context ctx, String text) {
        String t = text == null ? "" : text.trim();
        if (t.length() > DiskusiLogic.MAX_FORWARD_CHARS) {
            t = t.substring(0, DiskusiLogic.MAX_FORWARD_CHARS);
        }
        JSONObject j = load(ctx);
        try {
            j.put("pinned", t);
        } catch (Exception ignored) {
        }
        save(ctx, j);
    }

    /** Hapus kesimpulan yang disematkan. */
    public static void clearPinnedConclusion(Context ctx) {
        JSONObject j = load(ctx);
        try {
            j.put("pinned", "");
        } catch (Exception ignored) {
        }
        save(ctx, j);
    }
}
