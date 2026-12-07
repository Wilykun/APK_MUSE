package com.wily.musemulti;

/**
 * BrowserActivity2 — browser profil 2 di prosesnya sendiri
 * (android:process=":space2", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space2 memakai
 * folder data WebView sendiri (app_webview_space2 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity2 extends BrowserActivity {
}
