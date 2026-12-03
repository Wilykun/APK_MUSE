package com.wily.musemulti;

/**
 * AvatarPick - logika MURNI (tanpa dependensi Android) untuk avatar akun.
 *
 * Dipakai BrowserActivity untuk memvalidasi URL avatar yang ditemukan
 * JavaScript di halaman muse.ai, dan untuk menghitung downscale gambar.
 * Sengaja tanpa import Android supaya bisa dites standalone dengan javac
 * biasa (lihat TestAvatarPick.java) — DOM muse.ai belum terverifikasi,
 * jadi validasi di sini harus ketat dan tidak pernah crash pada input
 * aneh (null, kosong, URL bukan gambar, data: URI, javascript: URI).
 */
public final class AvatarPick {

    private AvatarPick() {}

    /** Ukuran maksimal avatar yang disimpan (px, sisi terpanjang). */
    public static final int MAX_AVATAR_PX = 128;

    /** Host asal muse.ai — dipakai untuk menormalkan URL relatif "/...". */
    private static final String MUSE_ORIGIN = "https://muse.ai";

    /**
     * Normalkan URL mentah dari halaman menjadi URL https/http absolut,
     * atau null bila bukan URL gambar yang boleh diunduh.
     * Aturan:
     *  - null / kosong / hanya spasi -> null
     *  - "data:..." -> null (bukan file gambar, bisa sangat besar)
     *  - "javascript:..." / "blob:..." / "about:..." -> null
     *  - "//cdn..." (protocol-relative) -> "https://cdn..."
     *  - "/path/..." (relatif ke root) -> "https://muse.ai/path/..."
     *  - "http://..." / "https://..." -> dipakai apa adanya
     *  - yang lain (relatif tanpa slash, dll.) -> null
     */
    public static String normalizeUrl(String raw) {
        if (raw == null) return null;
        String u = raw.trim();
        if (u.isEmpty()) return null;
        String lower = u.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("data:") || lower.startsWith("javascript:")
                || lower.startsWith("blob:") || lower.startsWith("about:")
                || lower.startsWith("vbscript:")) return null;
        if (u.startsWith("//")) return "https:" + u;
        if (u.startsWith("/")) return MUSE_ORIGIN + u;
        if (lower.startsWith("http://") || lower.startsWith("https://")) return u;
        return null;
    }

    /**
     * True bila URL ini boleh diunduh sebagai avatar.
     * Syarat: hasil normalizeUrl tidak null, panjang wajar (< 2048),
     * tanpa spasi/kontrol, dan bukan URL halaman (".html"/".php" dsb.
     * tanpa penanda gambar — URL CDN modern sering tanpa ekstensi, jadi
     * ekstensi TIDAK diwajibkan; yang ditolak hanya yang jelas-jelas
     * bukan gambar: berakhiran .html/.htm/.php/.js/.css/.json/.xml).
     */
    public static boolean isUsableAvatarUrl(String url) {
        if (url == null) return false;
        String u = url.trim();
        if (u.isEmpty() || u.length() > 2048) return false;
        for (int i = 0; i < u.length(); i++) {
            char c = u.charAt(i);
            if (c <= ' ' || c == 127) return false;
        }
        String lower = u.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
        String path = lower.split("[?#]")[0];
        if (path.endsWith(".html") || path.endsWith(".htm") || path.endsWith(".php")
                || path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".json")
                || path.endsWith(".xml") || path.endsWith(".svg")) return false;
        return true;
    }

    /**
     * inSampleSize (pangkat 2) terbesar supaya hasil decode masih >= max
     * di kedua sisi — dipakai BitmapFactory.Options.inSampleSize agar
     * gambar besar tidak dimuat penuh ke memori. Selalu >= 1.
     */
    public static int sampleSizeFor(int width, int height, int max) {
        if (width <= 0 || height <= 0 || max <= 0) return 1;
        int sample = 1;
        while (width / (sample * 2) >= max && height / (sample * 2) >= max) {
            sample *= 2;
        }
        return sample;
    }

    /**
     * Buka escape string JSON hasil WebView.evaluateJavascript (hasil
     * JavaScript berupa string dikembalikan dalam keadaan JSON-encoded,
     * mis. "\"https://...\"" atau dengan garis miring dan uXXXX yang
     * di-escape). Kembalikan
     * string aslinya; input null/kosong -> "".
     */
    public static String unescapeJsString(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length() - 1);
        }
        if (v.indexOf('\\') < 0) return v;
        StringBuilder sb = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c != '\\' || i + 1 >= v.length()) {
                sb.append(c);
                continue;
            }
            char next = v.charAt(++i);
            switch (next) {
                case 'n': sb.append('\n'); break;
                case 't': sb.append('\t'); break;
                case 'r': sb.append('\r'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'u':
                    if (i + 4 < v.length()) {
                        try {
                            sb.append((char) Integer.parseInt(v.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            sb.append('u');
                        }
                    } else {
                        sb.append('u');
                    }
                    break;
                default: sb.append(next); break;
            }
        }
        return sb.toString();
    }
}
