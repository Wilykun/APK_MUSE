package com.wily.musemulti;

/**
 * BrowserActivity7 — browser profil 7 di prosesnya sendiri
 * (android:process=":space7", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space7 memakai
 * folder data WebView sendiri (app_webview_space7 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity7 extends BrowserActivity {
}
