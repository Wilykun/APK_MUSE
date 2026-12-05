package com.wily.musemulti;

import java.util.ArrayList;
import java.util.List;

/**
 * FileChooserHelper — logika MURNI Java (tanpa import Android) untuk
 * file chooser + izin media WebView (v2.9). Sengaja tanpa import Android
 * supaya bisa dites standalone dengan javac seperti ProfileStats
 * (lihat TestV29.java).
 *
 * Dipakai BrowserActivity (onShowFileChooser / onPermissionRequest) dan
 * MuseFileProvider (nama file + MIME).
 *
 * v2.9 (bukti HP Wily, screenshot 4 Des 2026 ~13:46-13:47 WIB, akun
 * "Akun Muse 3" / M3): menu "+" di chat muse.ai menampilkan Kamera /
 * Foto / Video / File tapi mengetuknya TIDAK TERJADI APA-APA — WebView
 * Android TIDAK mendukung <input type=file> tanpa onShowFileChooser
 * di aplikasi. Ikon telepon di header chat juga tidak jalan — WebView
 * butuh onPermissionRequest (grant RESOURCE_AUDIO_CAPTURE /
 * RESOURCE_VIDEO_CAPTURE) + izin Android CAMERA/RECORD_AUDIO.
 */
public final class FileChooserHelper {

    private FileChooserHelper() {
    }

    // ---------- MIME dari accept types <input> ----------

    /**
     * Ubah accept types FileChooserParams jadi daftar MIME untuk
     * ACTION_GET_CONTENT: buang null/kosong/duplikat (case-insensitive).
     * [] bila tidak ada (pemanggil memakai "*\/*" — semua file boleh).
     */
    public static String[] mimeTypesForAccept(String[] acceptTypes) {
        List<String> out = new ArrayList<String>();
        if (acceptTypes == null) return new String[0];
        for (int i = 0; i < acceptTypes.length; i++) {
            String a = acceptTypes[i];
            if (a == null) continue;
            a = a.trim().toLowerCase();
            if (a.isEmpty()) continue;
            boolean dup = false;
            for (int j = 0; j < out.size(); j++) {
                if (out.get(j).equals(a)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) out.add(a);
        }
        return out.toArray(new String[0]);
    }

    /** True bila accept types mengizinkan gambar (kosong = semua boleh). */
    public static boolean wantsImage(String[] acceptTypes) {
        String[] m = mimeTypesForAccept(acceptTypes);
        if (m.length == 0) return true;
        for (int i = 0; i < m.length; i++) {
            if (m[i].equals("image/*") || m[i].startsWith("image/")) return true;
        }
        return false;
    }

    /** True bila accept types mengizinkan video (kosong = semua boleh). */
    public static boolean wantsVideo(String[] acceptTypes) {
        String[] m = mimeTypesForAccept(acceptTypes);
        if (m.length == 0) return true;
        for (int i = 0; i < m.length; i++) {
            if (m[i].equals("video/*") || m[i].startsWith("video/")) return true;
        }
        return false;
    }

    // ---------- Nama file + MIME untuk MuseFileProvider ----------

    /**
     * Bersihkan nama file jadi satu segmen aman untuk Uri provider:
     * hanya huruf/angka/titik/underscore/dash yang dipertahankan,
     * sisanya jadi '_'; ".." / "/" / "\" tidak pernah lolos; kosong
     * -> "file". Dipakai saat membuat file kamera DAN saat memetakan
     * Uri -> file (cegah path traversal).
     */
    public static String sanitizeFileName(String name) {
        if (name == null) return "file";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        String out = sb.toString();
        // Buang titik di depan/belakang berulang (".", "..", ".jpg").
        while (out.startsWith(".")) out = out.substring(1);
        while (out.endsWith(".")) out = out.substring(0, out.length() - 1);
        if (out.isEmpty()) return "file";
        return out;
    }

    /** True bila nama file aman dipakai sebagai satu segmen path Uri. */
    public static boolean isSafeFileName(String name) {
        if (name == null || name.isEmpty()) return false;
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) return false;
        if (name.equals(".") || name.equals("..")) return false;
        if (name.indexOf("..") >= 0) return false;
        return name.equals(sanitizeFileName(name));
    }

    /** MIME dari ekstensi nama file (untuk getType provider). */
    public static String mimeForName(String name) {
        if (name == null) return "application/octet-stream";
        String n = name.toLowerCase();
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt")) return "text/plain";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    /** Path Uri provider untuk satu file: "uploads/<nama>". */
    public static String uriPathForFile(String fileName) {
        return "uploads/" + sanitizeFileName(fileName);
    }

    // ---------- Pemetaan izin WebView -> izin Android ----------

    /**
     * Dari resources yang diminta halaman (RESOURCE_AUDIO_CAPTURE /
     * RESOURCE_VIDEO_CAPTURE / lainnya), kembalikan HANYA yang izin
     * Android-nya sudah diberikan. Resource lain (mis. MIDI, protected
     * media id) TIDAK PERNAH diberikan — bukan kebutuhan muse.ai.
     * [] = tidak ada yang bisa diberikan -> pemanggil memanggil deny().
     */
    public static String[] grantedWebResources(String[] requested,
                                               boolean audioGranted,
                                               boolean videoGranted) {
        List<String> out = new ArrayList<String>();
        if (requested == null) return new String[0];
        for (int i = 0; i < requested.length; i++) {
            String r = requested[i];
            if (r == null) continue;
            if (r.equals("android.webkit.resource.AUDIO_CAPTURE") && audioGranted) {
                out.add(r);
            } else if (r.equals("android.webkit.resource.VIDEO_CAPTURE") && videoGranted) {
                out.add(r);
            }
        }
        return out.toArray(new String[0]);
    }

    /** True bila SEMUA resource yang diminta butuh izin Android yang belum ada. */
    public static boolean needsAndroidPermission(String[] requested,
                                                 boolean audioGranted,
                                                 boolean videoGranted) {
        if (requested == null) return false;
        for (int i = 0; i < requested.length; i++) {
            String r = requested[i];
            if (r == null) continue;
            if (r.equals("android.webkit.resource.AUDIO_CAPTURE") && !audioGranted) return true;
            if (r.equals("android.webkit.resource.VIDEO_CAPTURE") && !videoGranted) return true;
        }
        return false;
    }

    // ---------- Alur izin media v3.0 (mikrofon) ----------

    /**
     * v3.0 (MIKROFON tidak jalan, bukti HP Wily 5 Des 2026): izin
     * RECORD_AUDIO/CAMERA kemungkinan DITOLAK Wily saat dialog muncul
     * di awal browser tanpa penjelasan — lalu semua permintaan mic
     * ditolak diam-diam. Aturan putusan (logika murni, dites TestV30):
     *  - shouldShowRequestPermissionRationale == false ADA DUA arti:
     *    belum pernah ditanya, ATAU ditolak permanen ("jangan tanya
     *    lagi"). Bedakan dengan flag askedBefore (disimpan sesudah
     *    permintaan pertama).
     *  - shouldRequestAgain: boleh minta (lagi) bila belum diberikan
     *    DAN (belum pernah ditanya ATAU sistem masih mengizinkan
     *    penjelasan — rationale true).
     *  - shouldOfferSettings: tawarkan "Buka Pengaturan" HANYA bila
     *    sudah pernah ditanya, belum diberikan, DAN rationale false
     *    (= ditolak permanen). Jangan tawarkan ini sebelum pernah
     *    ditanya, dan jangan minta izin berulang bila sudah permanen.
     */
    public static boolean shouldRequestAgain(boolean askedBefore,
                                             boolean shouldShowRationale,
                                             boolean granted) {
        if (granted) return false;
        if (!askedBefore) return true;
        return shouldShowRationale;
    }

    /** True bila izin ini ditolak permanen — satu-satunya jalan adalah
     *  halaman Pengaturan aplikasi (tombol "Buka Pengaturan"). */
    public static boolean shouldOfferSettings(boolean askedBefore,
                                              boolean shouldShowRationale,
                                              boolean granted) {
        return askedBefore && !granted && !shouldShowRationale;
    }
}
