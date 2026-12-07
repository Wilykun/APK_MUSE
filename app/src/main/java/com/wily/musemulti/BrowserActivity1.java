package com.wily.musemulti;

/**
 * BrowserActivity1 — browser profil 1 di prosesnya sendiri
 * (android:process=":space1", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space1 memakai
 * folder data WebView sendiri (app_webview_space1 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity1 extends BrowserActivity {
}
