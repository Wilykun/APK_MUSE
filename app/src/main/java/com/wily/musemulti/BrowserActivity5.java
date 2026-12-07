package com.wily.musemulti;

/**
 * BrowserActivity5 — browser profil 5 di prosesnya sendiri
 * (android:process=":space5", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space5 memakai
 * folder data WebView sendiri (app_webview_space5 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity5 extends BrowserActivity {
}
