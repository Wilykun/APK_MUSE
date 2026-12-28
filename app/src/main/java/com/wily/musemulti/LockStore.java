package com.wily.musemulti;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;

/**
 * LockStore — kunci aplikasi v3.7: PIN + biometrik (model seed949
 * LockStore.kt).
 *
 * State disimpan di SATU file JSON (lock.json di filesDir) dan dibaca
 * segar dari disk setiap kali dicek — bukan SharedPreferences —
 * supaya cek kunci di proses :spaceN selalu melihat state terbaru
 * (SharedPreferences di-cache per proses dan bisa basi antar-proses).
 * Semua proses aplikasi berbagi filesDir yang sama (satu UID), jadi
 * file ini terlihat dari proses dashboard maupun proses Space.
 *
 * PIN TIDAK PERNAH disimpan mentah: yang disimpan hanya garam acak +
 * hash SHA-256(garam + PIN) — lihat LockCrypto. PIN tidak pernah
 * ditulis ke log.
 *
 * Aturan kunci: kunci muncul lagi kalau aplikasi tidak dipakai
 * selama 3 menit (IDLE_TIMEOUT_MS). Setiap Activity yang dibuka
 * atau ditutup sambil terbuka memperbarui "terakhir dipakai"
 * (touchSession) — jadi pindah dashboard <-> browser tidak pernah
 * mengunci di tengah jalan, dan kunci hanya muncul setelah aplikasi
 * benar-benar didiamkan 3 menit.
 *
 * Kalau lupa PIN: tidak ada jalan pintas — satu-satunya cara masuk
 * lagi adalah hapus data aplikasi (semua login profil ikut hilang).
 * Peringatan ini ditulis di layar kunci dan di pengaturan.
 */
public final class LockStore {

    private LockStore() {}

    private static final String FILE_NAME = "lock.json";

    /** Kunci muncul lagi setelah aplikasi tidak dipakai selama ini. */
    public static final long IDLE_TIMEOUT_MS = 3 * 60 * 1000L; // 3 menit
    public static final int MIN_PIN_LEN = 4;
    public static final int MAX_PIN_LEN = 6;
    private static final int MAX_FAILED = 5;
    private static final long LOCKOUT_MS = 30_000L; // 30 detik

    private static final class State {
        boolean enabled = false;
        String pinSaltHex = "";
        String pinHashHex = "";
        boolean biometricEnabled = false;
        boolean unlocked = false;
        long unlockedAt = 0L;
        int failedAttempts = 0;
        long lockoutUntil = 0L;
    }

    private static File file(Context ctx) {
        return new File(ctx.getFilesDir(), FILE_NAME);
    }

    private static synchronized State load(Context ctx) {
        File f = file(ctx);
        if (!f.exists()) return new State();
        try {
            String text = readFile(f);
            JSONObject j = new JSONObject(text);
            State s = new State();
            s.enabled = j.optBoolean("enabled", false);
            s.pinSaltHex = j.optString("pinSaltHex", "");
            s.pinHashHex = j.optString("pinHashHex", "");
            s.biometricEnabled = j.optBoolean("biometricEnabled", false);
            s.unlocked = j.optBoolean("unlocked", false);
            s.unlockedAt = j.optLong("unlockedAt", 0L);
            s.failedAttempts = j.optInt("failedAttempts", 0);
            s.lockoutUntil = j.optLong("lockoutUntil", 0L);
            return s;
        } catch (Exception e) {
            // File ada tapi tidak bisa dibaca — fail-CLOSED: anggap
            // kunci aktif supaya tidak ada jalan masuk tanpa PIN.
            State s = new State();
            s.enabled = true;
            return s;
        }
    }

    private static String readFile(File f) throws Exception {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream out =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static synchronized void save(Context ctx, State s) {
        try {
            JSONObject j = new JSONObject();
            j.put("enabled", s.enabled);
            j.put("pinSaltHex", s.pinSaltHex);
            j.put("pinHashHex", s.pinHashHex);
            j.put("biometricEnabled", s.biometricEnabled);
            j.put("unlocked", s.unlocked);
            j.put("unlockedAt", s.unlockedAt);
            j.put("failedAttempts", s.failedAttempts);
            j.put("lockoutUntil", s.lockoutUntil);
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
            if (!tmp.renameTo(file(ctx))) {
                // Rename gagal (mis. lintas filesystem): tulis langsung
                // supaya state kunci tidak diam-diam hilang.
                java.io.FileOutputStream out2 =
                        new java.io.FileOutputStream(file(ctx));
                try {
                    out2.write(j.toString().getBytes("UTF-8"));
                    out2.getFD().sync();
                } finally {
                    try { out2.close(); } catch (Exception ignored) {}
                }
                tmp.delete();
            }
        } catch (Exception ignored) {
            // Gagal simpan — state lama tetap di disk; cek berikutnya
            // tetap fail-closed (terkunci) karena unlocked tidak ikut
            // tersimpan.
        }
    }

    private static boolean isUnlockedState(State s) {
        return s.unlocked
                && (System.currentTimeMillis() - s.unlockedAt)
                        < IDLE_TIMEOUT_MS;
    }

    public static boolean isEnabled(Context ctx) {
        return load(ctx).enabled;
    }

    public static boolean isBiometricEnabled(Context ctx) {
        State s = load(ctx);
        return s.enabled && s.biometricEnabled;
    }

    /** True kalau layar kunci harus tampil di titik masuk ini. */
    public static boolean needsLock(Context ctx) {
        State s = load(ctx);
        if (!s.enabled) return false;
        return !isUnlockedState(s);
    }

    public static boolean isUnlocked(Context ctx) {
        State s = load(ctx);
        return !s.enabled || isUnlockedState(s);
    }

    /** Dipanggil setelah PIN / biometrik benar. */
    public static void unlock(Context ctx) {
        State s = load(ctx);
        s.unlocked = true;
        s.unlockedAt = System.currentTimeMillis();
        s.failedAttempts = 0;
        s.lockoutUntil = 0L;
        save(ctx, s);
    }

    /**
     * Perbarui "terakhir dipakai" selama aplikasi masih dipakai —
     * supaya sesi tidak kedaluwarsa di tengah pemakaian. Tidak
     * berpengaruh kalau kunci nonaktif atau sesi sudah terkunci.
     */
    public static void touchSession(Context ctx) {
        State s = load(ctx);
        // v3.19 (bug audit): sesi yang SUDAH kedaluwarsa tidak boleh
        // dihidupkan lagi oleh interaksi berikutnya tanpa PIN.
        if (s.enabled && isUnlockedState(s)) {
            s.unlockedAt = System.currentTimeMillis();
            save(ctx, s);
        }
    }

    public static boolean isLockedOut(Context ctx) {
        return System.currentTimeMillis() < load(ctx).lockoutUntil;
    }

    public static long lockoutRemainingSec(Context ctx) {
        long left = load(ctx).lockoutUntil - System.currentTimeMillis();
        return left > 0 ? (left + 999) / 1000 : 0;
    }

    /**
     * Cek PIN; salah dicatat (5x salah = kunci 30 detik). PIN tidak
     * pernah ditulis ke log.
     */
    public static boolean verifyPin(Context ctx, String pin) {
        State s = load(ctx);
        if (s.pinHashHex.isEmpty() || s.pinSaltHex.isEmpty()) {
            return false;
        }
        if (System.currentTimeMillis() < s.lockoutUntil) return false;
        boolean ok = LockCrypto.verifyPin(s.pinSaltHex, s.pinHashHex, pin);
        if (ok) {
            s.failedAttempts = 0;
            s.lockoutUntil = 0L;
        } else {
            s.failedAttempts += 1;
            if (s.failedAttempts >= MAX_FAILED) {
                s.lockoutUntil = System.currentTimeMillis() + LOCKOUT_MS;
                s.failedAttempts = 0;
            }
        }
        save(ctx, s);
        return ok;
    }

    /** Simpan PIN baru (hash + garam baru). Tidak mengubah status aktif. */
    public static void setPin(Context ctx, String pin) {
        State s = load(ctx);
        byte[] salt = LockCrypto.newSalt();
        s.pinSaltHex = LockCrypto.hex(salt);
        s.pinHashHex = LockCrypto.hex(LockCrypto.hashPin(salt, pin));
        save(ctx, s);
    }

    /**
     * Aktifkan kunci dengan PIN pertama (langsung terbuka — pengguna
     * baru saja membuatnya, jangan langsung dikunci keluar).
     */
    public static void enable(Context ctx, String pin, boolean biometric) {
        setPin(ctx, pin);
        State s = load(ctx);
        s.enabled = true;
        s.biometricEnabled = biometric;
        s.unlocked = true;
        s.unlockedAt = System.currentTimeMillis();
        s.failedAttempts = 0;
        s.lockoutUntil = 0L;
        save(ctx, s);
    }

    /** Matikan kunci — hash + garam PIN ikut dihapus. */
    public static void disable(Context ctx) {
        State s = load(ctx);
        s.enabled = false;
        s.pinSaltHex = "";
        s.pinHashHex = "";
        s.biometricEnabled = false;
        s.unlocked = false;
        s.unlockedAt = 0L;
        s.failedAttempts = 0;
        s.lockoutUntil = 0L;
        save(ctx, s);
    }

    public static void setBiometricEnabled(Context ctx, boolean on) {
        State s = load(ctx);
        if (s.enabled) {
            s.biometricEnabled = on;
            save(ctx, s);
        }
    }
}
