package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Muse Multi - daftar 5 profil Muse.
 * Gaya: PIXEL / 8-bit - sudut kotak tajam, border blocky, tombol chunky,
 * aksen hijau di atas latar gelap, judul monospace tebal.
 * v1.2: header logo M kotak, kartu ringkasan login (angka dihitung beneran
 * dari cookie tersimpan), kartu profil dengan strip aksen + tombol BUKA
 * penuh, MODE + RESET sebaris, kontras teks diperbaiki.
 * v1.3: status login HANYA dari cookie penanda login (LoginStatus) + migrasi
 * sekali jalan yang menghapus cookie tersimpan lama berisi cookie anonim
 * saja — perbaikan bug "COOKIE TERSIMPAN (9) padahal belum login".
 * Bukan aplikasi resmi Meta/Muse. Login manual oleh pengguna,
 * cookie/sesi hanya disimpan lokal di HP ini (SharedPreferences privat).
 */
public class MainActivity extends Activity {

    public static final String PREF_PREFIX = "muse_profile_";
    public static final String KEY_COOKIES = "cookies";
    public static final String KEY_LAST_URL = "last_url";
    public static final String KEY_MODE = "mode"; // "hp" atau "pc"
    public static final String KEY_LAST_OPENED = "last_opened";
    // Sekali jalan di v1.3: bersihkan cookie tersimpan lama yang hanya
    // berisi cookie anonim (lihat migrateLegacyCookieStatus).
    public static final String KEY_MIGRATED_V13 = "migrated_v13_login_fix";
    public static final String HOME_URL = "https://muse.ai";

    // Palet pixel gelap + hijau Muse. MUTED dibuat lebih terang di v1.2
    // supaya teks sekunder tetap terbaca di HP.
    private static final int BG = 0xFF0B1210;
    private static final int CARD = 0xFF121E19;
    private static final int CARD2 = 0xFF0F1A15;
    private static final int BORDER = 0xFF2A4A3A;
    private static final int GREEN = 0xFF4ADE80;
    private static final int GREEN_DARK = 0xFF16A34A;
    private static final int GREEN_DEEP = 0xFF0F2A1E;
    private static final int TEXT = 0xFFEAFFF3;
    private static final int MUTED = 0xFFA9C6B4;
    private static final int RED = 0xFFF87171;
    private static final int RED_BORDER = 0xFF7A3A3A;

    private LinearLayout listContainer;
    private LinearLayout summaryContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        // Header pixel v1.2: logo M kotak + judul + sub, sebaris dan rapi.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = new TextView(this);
        logo.setText("M");
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(24);
        logo.setTextColor(GREEN);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(avatarBg());
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        logoLp.setMargins(0, 0, dp(12), 0);
        logo.setLayoutParams(logoLp);
        header.addView(logo);

        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headerText.setLayoutParams(htLp);

        TextView title = new TextView(this);
        title.setText("MUSE MULTI");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(24);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.06f);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        headerText.addView(title);

        TextView titleSub = new TextView(this);
        titleSub.setText("5 PROFIL  •  MUSE.AI");
        titleSub.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        titleSub.setTextSize(11);
        titleSub.setTextColor(MUTED);
        titleSub.setLetterSpacing(0.12f);
        titleSub.setPadding(0, dp(3), 0, 0);
        titleSub.setSingleLine(true);
        titleSub.setEllipsize(TextUtils.TruncateAt.END);
        headerText.addView(titleSub);
        header.addView(headerText);
        root.addView(header);

        View bar = new View(this);
        bar.setBackgroundColor(GREEN);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(64), dp(4));
        barLp.setMargins(0, dp(12), 0, dp(12));
        bar.setLayoutParams(barLp);
        root.addView(bar);

        TextView sub = new TextView(this);
        sub.setText("5 profil Muse, satu APK. Pindah akun tanpa logout-login ulang.");
        sub.setTextSize(13);
        sub.setTextColor(MUTED);
        sub.setPadding(0, 0, 0, dp(14));
        root.addView(sub);

        // Kartu ringkasan — diisi ulang di buildProfileCards().
        summaryContainer = new LinearLayout(this);
        summaryContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(summaryContainer);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.setMargins(0, dp(6), 0, dp(12));
        divider.setLayoutParams(divLp);
        root.addView(divider);

        TextView disclaimer = new TextView(this);
        disclaimer.setText("■  Bukan aplikasi resmi Meta/Muse. Login manual, " +
                "tanpa password tersimpan. Sesi hanya tersimpan lokal di HP ini. " +
                "Jangan bagikan APK ini beserta datanya ke orang lain.");
        disclaimer.setTextSize(11);
        disclaimer.setTextColor(MUTED);
        root.addView(disclaimer);

        migrateLegacyCookieStatus();
        buildProfileCards();
    }

    /**
     * Migrasi v1.3 (sekali jalan): HP Wily sudah terlanjur menyimpan cookie
     * anonim muse.ai di Akun Muse 1 (9 cookie, tampil "COOKIE TERSIMPAN (9)"
     * padahal belum login). Untuk tiap profil, kalau cookie tersimpannya
     * TIDAK mengandung satu pun cookie penanda login, hapus cookie
     * tersimpan itu supaya status kembali "BELUM LOGIN" dengan hitungan 0.
     * "Terakhir dibuka" dan URL terakhir TIDAK dihapus (boleh tetap).
     * Profil yang memang sudah login beneran (ada cookie penanda login)
     * tidak disentuh sama sekali.
     */
    private void migrateLegacyCookieStatus() {
        for (int i = 1; i <= 5; i++) {
            SharedPreferences p = prefs(i);
            if (p.getBoolean(KEY_MIGRATED_V13, false)) continue;
            String stored = p.getString(KEY_COOKIES, "");
            if (stored != null && !stored.trim().isEmpty()
                    && !LoginStatus.isLoggedIn(stored)) {
                p.edit().remove(KEY_COOKIES).apply();
            }
            p.edit().putBoolean(KEY_MIGRATED_V13, true).apply();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildProfileCards();
    }

    private void buildProfileCards() {
        updateSummary();
        listContainer.removeAllViews();
        for (int i = 1; i <= 5; i++) {
            listContainer.addView(buildCard(i));
        }
    }

    /** Kartu ringkasan: angka login dihitung dari cookie PENANDA LOGIN saja (v1.3). */
    private void updateSummary() {
        summaryContainer.removeAllViews();
        int loggedIn = 0;
        for (int i = 1; i <= 5; i++) {
            if (cookieCount(i) > 0) loggedIn++;
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg());
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(14));
        card.setLayoutParams(lp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(row);

        row.addView(summaryCell(String.valueOf(5), "PROFIL"));
        row.addView(summaryDivider());
        row.addView(summaryCell(loggedIn + "/5", "LOGIN"));
        row.addView(summaryDivider());
        row.addView(summaryCell("SIAP", "MUSE.AI"));

        // Bar kemajuan pixel: 5 kotak, terisi hijau sesuai profil yang login.
        LinearLayout barRow = new LinearLayout(this);
        barRow.setOrientation(LinearLayout.HORIZONTAL);
        barRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barRowLp.setMargins(0, dp(12), 0, 0);
        barRow.setLayoutParams(barRowLp);
        for (int i = 1; i <= 5; i++) {
            View block = new View(this);
            boolean on = cookieCount(i) > 0;
            GradientDrawable d = new GradientDrawable();
            d.setColor(on ? GREEN : CARD2);
            d.setStroke(dp(1), on ? GREEN_DARK : BORDER);
            d.setCornerRadius(0);
            block.setBackground(d);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(18), dp(10));
            bLp.setMargins(0, 0, dp(6), 0);
            block.setLayoutParams(bLp);
            barRow.addView(block);
        }
        TextView barLabel = new TextView(this);
        barLabel.setText(loggedIn == 0 ? "BELUM ADA PROFIL LOGIN"
                : loggedIn + " DARI 5 PROFIL SUDAH LOGIN");
        barLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        barLabel.setTextSize(11);
        barLabel.setTextColor(loggedIn == 0 ? MUTED : GREEN);
        barLabel.setSingleLine(true);
        barLabel.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams blLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blLp.setMargins(dp(6), 0, 0, 0);
        barLabel.setLayoutParams(blLp);
        barRow.addView(barLabel);
        card.addView(barRow);

        summaryContainer.addView(card);
    }

    private LinearLayout summaryCell(String value, String label) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cell.setLayoutParams(lp);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setTextSize(20);
        v.setTextColor("SIAP".equals(value) ? GREEN : TEXT);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        cell.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        l.setTextSize(10);
        l.setTextColor(MUTED);
        l.setLetterSpacing(0.12f);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(2), 0, 0);
        l.setSingleLine(true);
        cell.addView(l);
        return cell;
    }

    private View summaryDivider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(1), dp(36));
        lp.setMargins(dp(4), 0, dp(4), 0);
        v.setLayoutParams(lp);
        return v;
    }

    private SharedPreferences prefs(int profileId) {
        return getSharedPreferences(PREF_PREFIX + profileId, MODE_PRIVATE);
    }

    /**
     * v1.3: jumlah cookie PENANDA LOGIN saja (LoginStatus). Cookie anonim
     * situs (Cloudflare, analytics, consent, dst) TIDAK dihitung — dulu
     * semua cookie dihitung sehingga profil yang belum login tampil
     * "COOKIE TERSIMPAN (9)".
     */
    private int cookieCount(int profileId) {
        return LoginStatus.authCookieCount(
                prefs(profileId).getString(KEY_COOKIES, ""));
    }

    // ---------- Latar pixel: kotak tajam, border blocky ----------

    private GradientDrawable cardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), BORDER);
        d.setCornerRadius(0);
        return d;
    }

    private GradientDrawable avatarBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GREEN_DEEP);
        d.setStroke(dp(2), GREEN);
        d.setCornerRadius(0);
        return d;
    }

    private GradientDrawable chipBg(boolean active) {
        GradientDrawable d = new GradientDrawable();
        if (active) {
            d.setColor(0xFF14382A);
            d.setStroke(dp(1), GREEN);
        } else {
            d.setColor(0xFF1A1F1C);
            d.setStroke(dp(1), 0xFF4A5A50);
        }
        d.setCornerRadius(0);
        return d;
    }

    private GradientDrawable primaryBtnBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GREEN);
        d.setStroke(dp(2), GREEN_DARK);
        d.setCornerRadius(0);
        return d;
    }

    private GradientDrawable outlineBtnBg(int borderColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), borderColor);
        d.setCornerRadius(0);
        return d;
    }

    private void styleButton(Button b, int textColor) {
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
    }

    private LinearLayout buildCard(final int profileId) {
        final SharedPreferences p = prefs(profileId);
        final String name = "Akun Muse " + profileId;
        final int count = cookieCount(profileId);
        final long lastOpened = p.getLong(KEY_LAST_OPENED, 0);
        final boolean active = count > 0;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg());
        // Padding atas 0 supaya strip aksen menempel di tepi atas kartu.
        card.setPadding(dp(14), 0, dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(lp);

        // Strip aksen pixel di tepi atas kartu: hijau kalau sudah login.
        View strip = new View(this);
        strip.setBackgroundColor(active ? GREEN : BORDER);
        LinearLayout.LayoutParams stripLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        stripLp.setMargins(0, 0, 0, dp(12));
        strip.setLayoutParams(stripLp);
        card.addView(strip);

        // Baris atas: avatar kotak M1-M5 + nama + status.
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView avatar = new TextView(this);
        avatar.setText("M" + profileId);
        avatar.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        avatar.setTextSize(18);
        avatar.setTextColor(GREEN);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(avatarBg());
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        avLp.setMargins(0, 0, dp(12), 0);
        avatar.setLayoutParams(avLp);
        topRow.addView(avatar);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        info.setLayoutParams(infoLp);

        TextView nameView = new TextView(this);
        nameView.setText(name);
        nameView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        nameView.setTextSize(18);
        nameView.setTextColor(TEXT);
        nameView.setSingleLine(true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(nameView);

        TextView subView = new TextView(this);
        String lastText = lastOpened > 0
                ? "Terakhir dibuka " + new SimpleDateFormat(
                        "dd MMM yyyy HH:mm", Locale.getDefault()).format(new Date(lastOpened))
                : "muse.ai  •  belum pernah dibuka";
        subView.setText(lastText);
        subView.setTextSize(12);
        subView.setTextColor(MUTED);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        subView.setPadding(0, dp(3), 0, 0);
        info.addView(subView);
        topRow.addView(info);
        card.addView(topRow);

        // Chip status kotak.
        TextView chip = new TextView(this);
        chip.setText(active
                ? "■  COOKIE TERSIMPAN  (" + count + ")"
                : "○  BELUM LOGIN");
        chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        chip.setTextSize(11);
        chip.setTextColor(active ? GREEN : MUTED);
        chip.setBackground(chipBg(active));
        chip.setPadding(dp(10), dp(6), dp(10), dp(6));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(0, dp(12), 0, dp(12));
        chip.setLayoutParams(chipLp);
        card.addView(chip);

        // Baris tombol 1 (v1.2): BUKA selebar kartu, lebih menonjol.
        Button openBtn = new Button(this);
        openBtn.setText("▶  BUKA");
        openBtn.setTextSize(14);
        openBtn.setBackground(primaryBtnBg());
        styleButton(openBtn, 0xFF052E16);
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        openBtn.setLayoutParams(openLp);
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent it = new Intent(MainActivity.this, BrowserActivity.class);
                it.putExtra("profileId", profileId);
                it.putExtra("profileName", name);
                startActivity(it);
            }
        });
        card.addView(openBtn);

        // Baris tombol 2 (v1.2): MODE HP/PC + RESET COOKIE sebaris, 48dp.
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.setMargins(0, dp(10), 0, 0);
        row2.setLayoutParams(row2Lp);

        final String mode = p.getString(KEY_MODE, "hp");
        final Button modeBtn = new Button(this);
        modeBtn.setText("MODE: " + ("pc".equals(mode) ? "PC" : "HP"));
        modeBtn.setTextSize(12);
        modeBtn.setBackground(outlineBtnBg(GREEN));
        styleButton(modeBtn, GREEN);
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        modeLp.setMargins(0, 0, dp(8), 0);
        modeBtn.setLayoutParams(modeLp);
        modeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cur = prefs(profileId).getString(KEY_MODE, "hp");
                String next = "pc".equals(cur) ? "hp" : "pc";
                prefs(profileId).edit().putString(KEY_MODE, next).apply();
                modeBtn.setText("MODE: " + ("pc".equals(next) ? "PC" : "HP"));
                Toast.makeText(MainActivity.this,
                        name + " mode " + ("pc".equals(next) ? "PC" : "HP"),
                        Toast.LENGTH_SHORT).show();
            }
        });
        row2.addView(modeBtn);

        Button resetBtn = new Button(this);
        resetBtn.setText("✕  RESET COOKIE");
        resetBtn.setTextSize(12);
        resetBtn.setBackground(outlineBtnBg(RED_BORDER));
        styleButton(resetBtn, RED);
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        resetBtn.setLayoutParams(resetLp);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Reset Cookie")
                        .setMessage("Hapus cookie tersimpan " + name + "? " +
                                "Kamu harus login ulang di profil ini.")
                        .setPositiveButton("Hapus", new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                prefs(profileId).edit()
                                        .remove(KEY_COOKIES)
                                        .remove(KEY_LAST_URL)
                                        .remove(KEY_LAST_OPENED)
                                        .apply();
                                // Bersihkan juga cookie WebView yang masih hidup.
                                CookieManager cm = CookieManager.getInstance();
                                cm.removeAllCookies(null);
                                cm.flush();
                                Toast.makeText(MainActivity.this,
                                        name + " direset", Toast.LENGTH_SHORT).show();
                                buildProfileCards();
                            }
                        })
                        .setNegativeButton("Batal", null)
                        .show();
            }
        });
        row2.addView(resetBtn);
        card.addView(row2);

        return card;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
