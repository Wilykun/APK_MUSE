package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * OpenLinkActivity — buka tautan muse.ai dari aplikasi lain v3.7
 * (model seed949 OpenLinkActivity.kt).
 *
 * Activity ini yang didaftarkan di manifest sebagai penerima tautan
 * web (ACTION_VIEW http/https + ACTION_SEND teks): saat Wily mengetuk
 * tautan di WhatsApp/Telegram/browser lalu memilih "Muse Multi",
 * activity ini yang dibuka Android.
 *
 * Alur: terima tautan → (kalau kunci PIN aktif dan sesi sudah lewat
 * 3 menit, lempar dulu ke LockActivity — tidak ada jalan masuk tanpa
 * kunci) → tampilkan pemilih profil (nama tiap profil) → tautan
 * dimuat di WebView profil yang dipilih, di proses :spaceN milik
 * slot itu (sesi/login profil itu tetap terisolasi). KEY_LAST_URL
 * profil itu ikut terbarui ke tautan tersebut.
 *
 * Activity ini TIDAK PERNAH membuat WebView — hanya dialog pemilih
 * profil. Berjalan di proses utama (tanpa android:process),
 * launchMode singleTask supaya satu tautan tidak menumpuk beberapa
 * pemilih. Hanya tautan http/https dengan host muse.ai yang
 * diterima; tautan lain ditolak dengan pesan jelas, bukan crash.
 */
public class OpenLinkActivity extends Activity {

    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s\"'<>]+");

    /** Intent eksplisit ke activity ini dengan satu URL (dipakai
     *  LockActivity sesudah buka kunci berhasil). */
    public static Intent intentFor(Context ctx, String url) {
        Intent it = new Intent(ctx, OpenLinkActivity.class);
        it.setAction(Intent.ACTION_VIEW);
        it.setData(Uri.parse(url));
        it.putExtra(LockActivity.EXTRA_PENDING_URL, url);
        return it;
    }

    /** Ambil URL web (http/https) dari intent masuk — ACTION_VIEW
     *  (data Uri / extra), atau ACTION_SEND (cari URL pertama di
     *  teks yang dibagikan). Null kalau tidak ada URL web. */
    public static String extractUrl(Intent intent) {
        if (intent == null) return null;
        String direct = intent.getStringExtra(
                LockActivity.EXTRA_PENDING_URL);
        if (direct != null) {
            direct = direct.trim();
            if (isWebUrl(direct)) return direct;
        }
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            String data = intent.getDataString();
            if (data != null) {
                data = data.trim();
                if (isWebUrl(data)) return data;
            }
        }
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                Matcher m = URL_PATTERN.matcher(text);
                if (m.find()) {
                    String found = m.group();
                    while (found.length() > 0
                            && ".,;:!?)]}".indexOf(
                                    found.charAt(found.length() - 1)) >= 0) {
                        found = found.substring(0, found.length() - 1);
                    }
                    if (isWebUrl(found)) return found;
                }
            }
        }
        return null;
    }

    /** Hanya http/https yang boleh dibuka di WebView profil. Skema
     *  lain (aplikasi lain, ftp, dsb.) ditolak. */
    public static boolean isWebUrl(String url) {
        if (url == null) return false;
        String t = url.trim();
        return t.startsWith("http://") || t.startsWith("https://");
    }

    /** Hanya host muse.ai (dan subdomain-nya) yang dimuat — tautan
     *  ke situs lain bukan urusan aplikasi ini. */
    public static boolean isMuseAiUrl(String url) {
        // v3.19: HTTPS saja — http://muse.ai membuka risiko
        // downgrade/MITM sebelum redirect.
        if (url == null || !url.trim().startsWith("https://")) return false;
        try {
            String host = Uri.parse(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(java.util.Locale.US);
            return "muse.ai".equals(host) || host.endsWith(".muse.ai");
        } catch (Exception e) {
            return false;
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Placeholder gelap (bukan WebView) selama dialog pemilih tampil.
        View placeholder = new View(this);
        placeholder.setBackgroundColor(0xFF0B1210);
        setContentView(placeholder);
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        final String url = extractUrl(intent);
        if (url == null) {
            Toast.makeText(this, "Tidak ada tautan web di pesan ini.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (!isMuseAiUrl(url)) {
            Toast.makeText(this,
                    "Tautan ini bukan muse.ai — hanya tautan muse.ai "
                            + "yang bisa dibuka di Muse Multi.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        // Kunci aktif + sesi sudah lewat 3 menit: buka kunci dulu.
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            lock.putExtra(LockActivity.EXTRA_PENDING_URL, url);
            startActivity(lock);
            finish();
            return;
        }
        showProfilePicker(url);
    }

    private void showProfilePicker(final String url) {
        final int total = MainActivity.getProfileCount(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 1; i <= total; i++) {
            final int pid = i;
            TextView row = new TextView(this);
            row.setText(MainActivity.getProfileName(this, pid));
            row.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            row.setTextSize(15);
            row.setTextColor(0xFFEAFFF3);
            row.setPadding(dp(16), dp(14), dp(16), dp(14));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openInProfile(pid, url);
                }
            });
            list.addView(row);
            if (i < total) {
                View div = new View(this);
                div.setBackgroundColor(0xFF2A4A3A);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                dlp.setMargins(dp(8), dp(2), dp(8), dp(2));
                div.setLayoutParams(dlp);
                list.addView(div);
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        new AlertDialog.Builder(this)
                .setTitle("Buka tautan di profil mana?")
                .setMessage(url)
                .setView(scroll)
                .setNegativeButton("Batal",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                finish();
                            }
                        })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(DialogInterface d) {
                        finish();
                    }
                })
                .show();
    }

    private void openInProfile(int profileId, String url) {
        Class<?> cls;
        try {
            cls = Class.forName(
                    Isolation.browserActivityClassName(profileId,
                        MuseMultiApp.isIsolationSupported()));
        } catch (ClassNotFoundException e) {
            cls = BrowserActivity.class;
        }
        Intent it = new Intent(this, cls);
        it.putExtra("profileId", profileId);
        it.putExtra("profileName",
                MainActivity.getProfileName(this, profileId));
        it.putExtra("open_url", url);
        startActivity(it);
        finish();
    }
}
