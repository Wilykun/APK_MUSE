package com.wily.musemulti;

/**
 * BrowserActivity3 — browser profil 3 di prosesnya sendiri
 * (android:process=":space3", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space3 memakai
 * folder data WebView sendiri (app_webview_space3 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity3 extends BrowserActivity {
}
