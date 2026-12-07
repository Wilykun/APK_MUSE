package com.wily.musemulti;

import android.app.Application;
import android.os.Build;
import android.webkit.WebView;

/**
 * MuseMultiApp — Application v3.7: isolasi proses (model seed949
 * MuseMultiApp.kt).
 *
 * Dashboard (proses default) TIDAK PERNAH memanggil suffix apa pun.
 *
 * Proses :spaceN (N = 1..7) memanggil
 * WebView.setDataDirectorySuffix("spaceN") SEBELUM WebView pertama
 * dibuat di proses itu — tiap proses punya folder data WebView
 * sendiri (app_webview_spaceN): cookie, localStorage, IndexedDB,
 * cache terpisah total.
 *
 * PENTING: jangan panggil method android.webkit / androidx.webkit
 * apa pun sebelum setDataDirectorySuffix — method itu me-load
 * WebView duluan, lalu setDataDirectorySuffix melempar
 * IllegalStateException ("WebView already initialized"). Karena
 * itu tidak ada feature check di sini; panggilan dibungkus
 * try/catch. Kalau gagal di proses Space, flag isolationFailed
 * diset — BrowserActivity/DiskusiActivity menolak membuka WebView
 * dan menampilkan "HP tidak mendukung isolasi" (jangan pura-pura
 * terisolasi).
 *
 * setDataDirectorySuffix HANYA ada di API 28+ (Android 9). Di API
 * 21–27, suffix tidak bisa diterapkan — isolationSupported() false
 * dan SEMUA profil jalan legacy (BrowserActivity lama, cookie swap
 * seperti v3.6) dengan penjelasan jujur di UI.
 */
public class MuseMultiApp extends Application {

    /** True kalau setDataDirectorySuffix gagal di proses Space ini. */
    public static volatile boolean isolationFailed = false;

    /** True bila perangkat ini BISA isolasi (API 28+). */
    public static boolean isIsolationSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
    }

    /**
     * Slot proses ini (1..7) dari nama proses, atau -1 bila proses
     * utama / bukan proses space. Dipakai BrowserActivity untuk
     * tahu apakah ia jalan terisolasi (tanpa andalkan intent extra).
     */
    public static int slotForThisProcess(Application app) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return -1;
        try {
            String processName = Application.getProcessName();
            return Isolation.slotFromProcessName(
                    processName, app.getPackageName());
        } catch (Exception e) {
            return -1;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        String processName;
        try {
            processName = Application.getProcessName();
        } catch (Exception e) {
            return;
        }
        if (processName == null) return;
        String pkg = getPackageName();
        if (processName.equals(pkg)) return; // proses default: tanpa suffix
        int slot = Isolation.slotFromProcessName(processName, pkg);
        if (slot < 1) return;
        try {
            // API framework: setDataDirectorySuffix(String) — satu
            // argumen (suffix saja, tanpa Context). Dipanggil di sini
            // SEBELUM WebView pertama dibuat di proses ini.
            WebView.setDataDirectorySuffix(Isolation.suffixForSlot(slot));
        } catch (Exception e) {
            isolationFailed = true;
        }
    }
}
