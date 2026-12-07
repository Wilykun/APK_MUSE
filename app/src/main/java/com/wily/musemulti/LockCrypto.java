package com.wily.musemulti;

/**
 * LockCrypto — kriptografi MURNI (tanpa import Android) untuk kunci
 * aplikasi v3.7 (model seed949 LockStore).
 *
 * PIN TIDAK PERNAH disimpan mentah: yang disimpan hanya garam acak
 * 16 byte + hash SHA-256(garam + PIN UTF-8). Verifikasi memakai
 * MessageDigest.isEqual (perbandingan waktu-konstan).
 */
public final class LockCrypto {

    private LockCrypto() {}

    /** Panjang garam acak (byte). */
    public static final int SALT_BYTES = 16;

    /** Garam acak baru (16 byte). */
    public static byte[] newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        new java.security.SecureRandom().nextBytes(salt);
        return salt;
    }

    /** SHA-256(garam + PIN UTF-8). */
    public static byte[] hashPin(byte[] salt, String pin) {
        try {
            java.security.MessageDigest md =
                    java.security.MessageDigest.getInstance("SHA-256");
            if (salt != null) md.update(salt);
            md.update(pin == null ? new byte[0]
                    : pin.getBytes("UTF-8"));
            return md.digest();
        } catch (Exception e) {
            return new byte[0];
        }
    }

    /** True bila PIN cocok dengan garam+hash tersimpan. */
    public static boolean verifyPin(
            String saltHex, String hashHex, String pin) {
        try {
            if (saltHex == null || hashHex == null) return false;
            byte[] salt = unhex(saltHex);
            byte[] expect = unhex(hashHex);
            if (salt.length == 0 || expect.length == 0) return false;
            byte[] actual = hashPin(salt, pin);
            return java.security.MessageDigest.isEqual(expect, actual);
        } catch (Exception e) {
            return false;
        }
    }

    /** Byte -> hex huruf kecil ("0a1f..."). */
    public static String hex(byte[] bytes) {
        if (bytes == null) return "";
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        return sb.toString();
    }

    /** Hex -> byte. "" / ganjil / bukan hex -> byte[0]. */
    public static byte[] unhex(String hexStr) {
        if (hexStr == null) return new byte[0];
        String s = hexStr.trim();
        if (s.length() == 0 || s.length() % 2 != 0) {
            return new byte[0];
        }
        byte[] out = new byte[s.length() / 2];
        try {
            for (int i = 0; i < out.length; i++) {
                out[i] = (byte) Integer.parseInt(
                        s.substring(i * 2, i * 2 + 2), 16);
            }
        } catch (NumberFormatException e) {
            return new byte[0];
        }
        return out;
    }
}
