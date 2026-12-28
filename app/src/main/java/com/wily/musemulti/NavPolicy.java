package com.wily.musemulti;

/**
 * NavPolicy — kebijakan navigasi panel v3.20.
 *
 * Laporan Wily 28 Des 2026 16:25 WIB (tes v3.19 di HP):
 * "kok di apknya terpental ke browser sih enggak di web hadeh" —
 * perubahan v3.19 yang melempar tautan eksternal non-auth ke
 * browser sistem (adopsi fjrspl99/muse-king) membuat Wily keluar
 * dari panel. Itu DIBALIK: http/https SELALU tetap di panel
 * (perilaku sebelum v3.19), termasuk tautan yang diketuk di
 * muse.ai dan alur login Google/Meta/Apple/Microsoft.
 * Hanya skema non-web (tel:, mailto:, sms:, intent:, market:,
 * whatsapp:, dll.) yang boleh keluar aplikasi — WebView memang
 * tidak bisa memuatnya. file:// tetap mati di pengaturan
 * WebView (setAllowFileAccess false), bukan di sini.
 */
public final class NavPolicy {

    private NavPolicy() {
    }

    /** true = muat di panel; false = serahkan ke aplikasi lain. */
    public static boolean staysInPanel(String url) {
        if (url == null || url.isEmpty()) return true;
        String u = url.trim().toLowerCase(java.util.Locale.US);
        return u.startsWith("http://") || u.startsWith("https://")
                || u.startsWith("about:") || u.startsWith("data:")
                || u.startsWith("blob:");
    }
}
