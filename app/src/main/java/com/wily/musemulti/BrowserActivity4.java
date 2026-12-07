package com.wily.musemulti;

/**
 * BrowserActivity4 — browser profil 4 di prosesnya sendiri
 * (android:process=":space4", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space4 memakai
 * folder data WebView sendiri (app_webview_space4 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity4 extends BrowserActivity {
}
