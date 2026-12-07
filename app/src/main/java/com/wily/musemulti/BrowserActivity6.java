package com.wily.musemulti;

/**
 * BrowserActivity6 — browser profil 6 di prosesnya sendiri
 * (android:process=":space6", v3.7 isolasi proses).
 *
 * TIDAK ADA kode di sini: semua logika di BrowserActivity. Proses
 * ditentukan manifest, bukan kode. Karena proses :space6 memakai
 * folder data WebView sendiri (app_webview_space6 — lihat
 * MuseMultiApp), sesi profil ini tidak bisa bocor ke profil lain
 * dan tidak perlu lagi cookie swap saat dibuka.
 */
public class BrowserActivity6 extends BrowserActivity {
}
