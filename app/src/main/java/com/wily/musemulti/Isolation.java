package com.wily.musemulti;

/**
 * Isolation — helper MURNI (tanpa import Android) untuk isolasi
 * proses v3.7 (model seed949/muse-multi-hp).
 *
 * Aturan:
 *  - Profil 1..7 = TERISOLASI: tiap profil jalan di proses Android
 *    sendiri (:space1..:space7) dengan folder data WebView sendiri
 *    (app_webview_spaceN) lewat
 *    WebView.setDataDirectorySuffix (API 28+) yang dipanggil
 *    MuseMultiApp.onCreate SEBELUM WebView pertama dibuat di
 *    proses itu. CookieManager adalah singleton SE-PROSES, jadi
 *    sesi tidak bisa bocor antar profil — kelas bug v2.0 (sesi
 *    bocor lewat cookie swap) hilang karena tidak ada lagi cookie
 *    swap untuk profil terisolasi.
 *  - Profil id > 7 (hanya mungkin dari versi lama sebelum v3.7)
 *    = LEGACY / BERSAMA: tetap jalan di proses utama dengan
 *    BrowserActivity lama (cookie swap seperti v3.6). Kartu
 *    profilnya menandai "BERSAMA" supaya jujur.
 *  - Isolasi HANYA di Android 9+ (API 28+): setDataDirectorySuffix
 *    tidak ada di API 21–27. Di HP lama, SEMUA profil jalan
 *    legacy dan UI bilang begitu — jangan pura-pura terisolasi.
 */
public final class Isolation {

    private Isolation() {}

    /** Batas profil terisolasi (model seed949: 7 slot proses). */
    public static final int MAX_ISOLATED_PROFILES = 7;

    /** Awalan nama proses Android untuk slot terisolasi. */
    public static final String PROCESS_PREFIX = ":space";

    /** Awalan suffix folder data WebView untuk slot terisolasi. */
    public static final String SUFFIX_PREFIX = "space";

    /** True bila profil ini slot terisolasi (id 1..7). */
    public static boolean isIsolatedSlot(int profileId) {
        return profileId >= 1 && profileId <= MAX_ISOLATED_PROFILES;
    }

    /** Suffix folder data WebView untuk slot ("space1".."space7"). */
    public static String suffixForSlot(int slot) {
        return SUFFIX_PREFIX + slot;
    }

    /** Nama folder data WebView untuk slot ("app_webview_space1"). */
    public static String webViewDataDirName(int slot) {
        return "app_webview_" + suffixForSlot(slot);
    }

    /**
     * Slot (1..7) dari nama proses penuh ("com.wily.musemulti:space3"),
     * atau -1 bila bukan proses space. Murni string — dites TestV37.
     */
    public static int slotFromProcessName(String processName, String pkg) {
        if (processName == null || pkg == null) return -1;
        String prefix = pkg + PROCESS_PREFIX;
        if (!processName.startsWith(prefix)) return -1;
        String rest = processName.substring(prefix.length());
        if (rest.isEmpty()) return -1;
        try {
            int n = Integer.parseInt(rest);
            if (n >= 1 && n <= MAX_ISOLATED_PROFILES) return n;
        } catch (NumberFormatException ignored) {
        }
        return -1;
    }

    /** True bila nama proses ini proses space terisolasi. */
    public static boolean isSpaceProcess(String processName, String pkg) {
        return slotFromProcessName(processName, pkg) >= 1;
    }

    /**
     * Nama kelas BrowserActivity untuk profil: slot terisolasi memakai
     * subclass per proses (BrowserActivity1..7), legacy memakai
     * BrowserActivity biasa. Dipakai MainActivity / Shortcuts /
     * OpenLinkActivity — nama kelas sebagai string supaya kelas ini
     * tetap murni (tanpa import Android).
     */
    public static String browserActivityClassName(int profileId) {
        return browserActivityClassName(profileId, true);
    }

    /** v3.19 (bug audit): di API <28 subclass :spaceN TETAP jalan di
     *  proses terpisah (android:process selalu berlaku) tetapi tanpa
     *  setDataDirectorySuffix — beberapa proses berbagi folder data
     *  WebView yang sama = kontaminasi sesi. Jadi tanpa dukungan
     *  isolasi, SEMUA profil memakai BrowserActivity proses utama
     *  (legacy cookie-swap yang benar-benar satu proses). */
    public static String browserActivityClassName(int profileId,
            boolean isolationSupported) {
        if (isolationSupported && isIsolatedSlot(profileId)) {
            return "com.wily.musemulti.BrowserActivity" + profileId;
        }
        return "com.wily.musemulti.BrowserActivity";
    }

    /** True bila id profil sah (1..jumlah profil) — shortcut basi
     *  sesudah profil dihapus tidak boleh membuka slot hantu. */
    public static boolean isValidProfileId(int profileId, int count) {
        return profileId >= 1 && profileId <= Math.max(1, count);
    }

    /** Nama kelas panel Diskusi untuk panel (0..4) -> slot 1..5. */
    public static String diskusiPanelClassName(int panelIndex) {
        return "com.wily.musemulti.DiskusiPanel" + (panelIndex + 1);
    }
}
