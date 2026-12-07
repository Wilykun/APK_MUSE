package com.wily.musemulti;

import android.content.Context;

import org.json.JSONArray;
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

    // ---------- Transkrip bersama (v3.9) ----------
    //
    // Satu transkrip bersama yang dilihat semua panel (model
    // Agentic Atlas "Group Chat" / AutoGen GroupChat: satu thread
    // bersama, tiap pesan diberi nama pembicara, semua agen
    // melihat semuanya). Disimpan di SATU file JSON
    // (diskusi_transcript.json) dan dibaca segar dari disk —
    // sama seperti DiskusiState — supaya tiap instance panel di
    // proses :spaceN yang berbeda selalu melihat transkrip
    // terbaru. Isi: panel index (-1 = pesan pengguna "Kamu") +
    // teks. TIDAK berisi cookie/sesi — hanya teks diskusi.
    // Nama panel TIDAK disimpan di entri (di-resolve saat tampil
    // lewat panelName — ganti nama langsung tercermin di
    // transkrip). Maks MAX_TRANSCRIPT_ENTRIES entri (yang lama
    // dibuang); tiap teks dipotong TRANSCRIPT_TEXT_MAX karakter.

    private static final String TRANSCRIPT_FILE =
            "diskusi_transcript.json";
    private static final int TRANSCRIPT_TEXT_MAX = 2000;

    private static File transcriptFile(Context ctx) {
        return new File(ctx.getFilesDir(), TRANSCRIPT_FILE);
    }

    private static synchronized JSONObject loadTranscript(Context ctx) {
        File f = transcriptFile(ctx);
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

    private static synchronized void saveTranscript(Context ctx,
            JSONObject j) {
        try {
            File tmp = new File(ctx.getFilesDir(),
                    TRANSCRIPT_FILE + ".tmp");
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
            tmp.renameTo(transcriptFile(ctx));
        } catch (Exception ignored) {
        }
    }

    /** Tambah satu entri transkrip (panelIndex -1 = pesan
     *  pengguna). Teks kosong dilewati; entri lama dibuang bila
     *  sudah MAX_TRANSCRIPT_ENTRIES. */
    public static void appendTranscript(Context ctx, int panelIndex,
            String text) {
        if (text == null) return;
        String t = text.trim();
        if (t.isEmpty()) return;
        if (t.length() > TRANSCRIPT_TEXT_MAX) {
            t = t.substring(0, TRANSCRIPT_TEXT_MAX) + "\n[…dipotong…]";
        }
        JSONObject j = loadTranscript(ctx);
        JSONArray entries = j.optJSONArray("entries");
        if (entries == null) entries = new JSONArray();
        try {
            JSONObject e = new JSONObject();
            e.put("p", panelIndex);
            e.put("t", t);
            entries.put(e);
            while (entries.length()
                    > DiskusiLogic.MAX_TRANSCRIPT_ENTRIES) {
                entries.remove(0);
            }
            j.put("entries", entries);
        } catch (Exception ignored) {
        }
        saveTranscript(ctx, j);
    }

    /** Baca transkrip: daftar [panelIndex-sebagai-string, teks],
     *  urutan tetap (yang lama dulu). Tidak pernah null. */
    public static java.util.ArrayList<String[]> readTranscript(
            Context ctx) {
        java.util.ArrayList<String[]> out =
                new java.util.ArrayList<String[]>();
        JSONObject j = loadTranscript(ctx);
        JSONArray entries = j.optJSONArray("entries");
        if (entries == null) return out;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject e = entries.optJSONObject(i);
            if (e == null) continue;
            out.add(new String[]{
                    String.valueOf(e.optInt("p", -1)),
                    e.optString("t", "")});
        }
        return out;
    }

    /** Hapus seluruh transkrip ruangan (mulai topik baru). */
    public static void clearTranscript(Context ctx) {
        try {
            File f = transcriptFile(ctx);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {
        }
    }

    // ---------- Baseline kirim (v3.13) ----------
    //
    // Jawaban terakhir + jumlah pesan asisten SEBELUM sebuah pesan
    // dikirim — ditulis proses panel SEBELUM Enter (di
    // sendOwnAttempt langkah 2) dan dibaca ruangan saat poll
    // dimulai. Satu file kecil per panel
    // (diskusi_baseline_<index>.txt, baris 1 = jumlah pesan
    // asisten, sisanya = teks jawaban terakhir). Disimpan di disk
    // (bukan SharedPreferences — di-cache per proses dan bisa basi
    // antar-proses) supaya ruangan di proses lain melihat baseline
    // yang ditulis proses panel — pola yang sama dengan transkrip
    // (diskusi_transcript.json). TIDAK berisi cookie/sesi — hanya
    // teks jawaban + jumlah.
    //
    // KENAPA HARUS SEBELUM KIRIM (akar gagal sistemik v3.12):
    // baseline yang dibaca SESUDAH "ok" bisa dieksekusi TERLAMBAT
    // (WebView panel sudah di latar saat antrean v3.12 membangunkan
    // panel berikut — renderer di-throttle/dibekukan), sehingga
    // baseline sudah berisi jawaban BARU; poll lalu membandingkan
    // jawaban baru dengan dirinya sendiri (= "basi") dan gagal
    // sesudah 3x cek di SEMUA panel. Baseline pra-kirim tidak
    // mungkin berisi jawaban baru — pesan belum dikirim saat
    // baseline dibaca.

    private static final String BASELINE_FILE_PREFIX =
            "diskusi_baseline_";

    /** Hasil baca baseline kirim. found=false bila file tidak ada
     *  / rusak (poll memakai jalan lama: baca sesudah "ok"). */
    public static final class SendBaseline {
        public final String text;
        public final int count;
        public final boolean found;
        public SendBaseline(String text, int count, boolean found) {
            this.text = text == null ? "" : text;
            this.count = count;
            this.found = found;
        }
    }

    private static File baselineFile(Context ctx, int panelIndex) {
        return new File(ctx.getFilesDir(),
                BASELINE_FILE_PREFIX + panelIndex + ".txt");
    }

    /** Tulis baseline pra-kirim panel ini (dipanggil proses panel
     *  sendiri, sebelum Enter). Menimpa baseline kirim sebelumnya. */
    public static synchronized void writeSendBaseline(Context ctx,
            int panelIndex, String text, int count) {
        try {
            File tmp = new File(ctx.getFilesDir(),
                    BASELINE_FILE_PREFIX + panelIndex + ".tmp");
            java.io.FileOutputStream out =
                    new java.io.FileOutputStream(tmp);
            try {
                String body = count + "\n" + (text == null ? "" : text);
                out.write(body.getBytes("UTF-8"));
            } finally {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
            tmp.renameTo(baselineFile(ctx, panelIndex));
        } catch (Exception ignored) {
        }
    }

    /** Baca baseline pra-kirim panel ini (dipanggil ruangan saat
     *  poll dimulai). */
    public static synchronized SendBaseline readSendBaseline(
            Context ctx, int panelIndex) {
        File f = baselineFile(ctx, panelIndex);
        if (!f.exists()) return new SendBaseline("", -1, false);
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                java.io.ByteArrayOutputStream out =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                String body = new String(out.toByteArray(), "UTF-8");
                int nl = body.indexOf('\n');
                if (nl < 0) return new SendBaseline("", -1, false);
                int c;
                try {
                    c = Integer.parseInt(body.substring(0, nl).trim());
                } catch (NumberFormatException e) {
                    c = -1;
                }
                return new SendBaseline(body.substring(nl + 1), c, true);
            } finally {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            return new SendBaseline("", -1, false);
        }
    }
}
