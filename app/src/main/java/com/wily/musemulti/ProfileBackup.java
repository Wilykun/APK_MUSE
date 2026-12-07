package com.wily.musemulti;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

/**
 * ProfileBackup — cadangkan + pulihkan METADATA profil v3.7
 * (model seed949 SpaceBackup).
 *
 * File backup HANYA berisi metadata biasa per profil: id + nama —
 * plus nama aplikasi, versi format, dan tanggal backup. TIDAK berisi
 * cookie, password, sesi login, token, URL terakhir, avatar, atau
 * data WebView apa pun. Siapa pun yang memegang file backup tidak
 * bisa masuk ke akun Muse pengguna — file ini aman disimpan di mana
 * saja.
 *
 * Pulihkan HANYA mengganti daftar profil (nama + jumlah). Pulihkan
 * TIDAK menghapus folder data WebView (app_webview_spaceN) milik
 * slot mana pun dan TIDAK menyentuh kunci PIN. Akibatnya:
 *  - Profil hasil pulihkan yang slotnya BARU (atau slot yang folder
 *    datanya sudah dihapus) mulai BELUM LOGIN — pengguna login lagi
 *    sendiri.
 *  - Profil hasil pulihkan yang slotnya SAMA dengan profil yang
 *    sekarang tetap login seperti sekarang, karena sesi tersimpan
 *    per slot, bukan per nama.
 */
public final class ProfileBackup {

    private ProfileBackup() {}

    public static final int BACKUP_VERSION = 1;
    public static final String BACKUP_APP = "Muse Multi";
    public static final String DEFAULT_FILE_NAME = "muse-multi-backup.json";

    /** File backup tidak bisa dipakai — pesan sudah Bahasa Indonesia. */
    public static final class BackupException extends Exception {
        public BackupException(String message) {
            super(message);
        }
    }

    /** Satu entri profil di backup (metadata saja). */
    public static final class Entry {
        public final int id;
        public final String name;

        public Entry(int id, String name) {
            this.id = id;
            this.name = name == null ? "" : name;
        }
    }

    /** Bangun JSON backup dari daftar profil. Hanya metadata. */
    public static JSONObject buildJson(ArrayList<Entry> entries) {
        JSONArray arr = new JSONArray();
        if (entries != null) {
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                if (e == null) continue;
                JSONObject o = new JSONObject();
                try {
                    o.put("id", e.id);
                    o.put("name", e.name);
                } catch (Exception ignored) {
                }
                arr.put(o);
            }
        }
        JSONObject root = new JSONObject();
        try {
            root.put("app", BACKUP_APP);
            root.put("version", BACKUP_VERSION);
            root.put("backedUpAt", new SimpleDateFormat(
                    "yyyy-MM-dd HH:mm", new Locale("id", "ID"))
                    .format(new Date()));
            root.put("profiles", arr);
        } catch (Exception ignored) {
        }
        return root;
    }

    /**
     * Parse + validasi isi file backup. Mengembalikan daftar profil
     * baru (id dari file, nama dinormalkan maks 24 karakter).
     * File yang tidak valid ditolak SELURUHNYA — tidak ada yang
     * diubah. Duplikat id ditolak. Id di luar 1..100 ditolak.
     */
    public static ArrayList<Entry> parse(String text)
            throws BackupException {
        if (text == null || text.trim().isEmpty()) {
            throw new BackupException("File backup kosong.");
        }
        JSONObject root;
        try {
            root = new JSONObject(text);
        } catch (Exception e) {
            throw new BackupException("File bukan JSON yang valid.");
        }
        if (root.has("app")
                && !BACKUP_APP.equals(root.optString("app", ""))) {
            throw new BackupException("File ini bukan backup Muse Multi.");
        }
        if (root.has("version")
                && root.optInt("version", BACKUP_VERSION)
                        != BACKUP_VERSION) {
            throw new BackupException(
                    "Versi file backup tidak didukung.");
        }
        JSONArray arr = root.optJSONArray("profiles");
        if (arr == null || arr.length() == 0) {
            throw new BackupException(
                    "File backup tidak berisi profil.");
        }
        ArrayList<Entry> out = new ArrayList<Entry>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                throw new BackupException(
                        "File backup rusak (entri profil tidak valid).");
            }
            int id = o.optInt("id", -1);
            if (id < 1 || id > 100) {
                throw new BackupException(
                        "File backup rusak (id profil tidak valid).");
            }
            for (int j = 0; j < out.size(); j++) {
                if (out.get(j).id == id) {
                    throw new BackupException(
                            "File backup rusak (id profil ganda).");
                }
            }
            String name = ProfileStats.normalizeProfileName(
                    o.optString("name", ""),
                    "Akun Muse " + id);
            out.add(new Entry(id, name));
        }
        return out;
    }
}
