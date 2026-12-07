package com.wily.musemulti;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * LockActivity — layar kunci PIN + biometrik v3.7 (model seed949
 * LockActivity.kt / LockStore.kt).
 *
 * Mode (extra "mode"): "setup" = buat PIN baru (masukkan 2x),
 * "unlock" = masukkan PIN untuk membuka. PIN 4–6 digit, hash
 * garam SHA-256 di lock.json (LockStore/LockCrypto) — PIN tidak
 * pernah disimpan polos, tidak pernah masuk log.
 *
 * Kunci ulang otomatis sesudah 3 menit tidak dipakai (LockStore
 * IDLE_TIMEOUT_MS); 5x PIN salah = kunci 30 detik. Biometrik
 * (sidik jari/wajah, API 28+) hanya jalan bila diaktifkan saat
 * setup — sebagai jalan pintas, bukan pengganti PIN.
 *
 * TIDAK ADA JALAN KEMBALI bila PIN lupa: satu-satunya cara adalah
 * hapus data aplikasi (itu yang dikatakan jujur di layar setup).
 * Activity ini TIDAK PERNAH membuat WebView.
 */
public class LockActivity extends Activity {

    public static final String EXTRA_MODE = "mode";
    public static final String MODE_SETUP = "setup";
    public static final String MODE_UNLOCK = "unlock";
    /** URL tertunda dari OpenLinkActivity — dibuka sesudah buka kunci. */
    public static final String EXTRA_PENDING_URL = "pending_url";
    /** Tujuan sesudah buka kunci — "diskusi" = kembali ke Ruangan
     *  Diskusi (dipakai DiskusiActivity.checkLock). */
    public static final String EXTRA_TARGET = "target";
    public static final String TARGET_DISKUSI = "diskusi";

    private boolean setupMode;
    private String pendingUrl;
    private String target;

    private int BG;
    private int CARD;
    private int BORDER;
    private int GREEN;
    private int TEXT;
    private int MUTED;
    private int RED;
    private int AMBER;

    private String pin = "";
    private String firstPin = "";
    private boolean confirming = false;
    private TextView titleView;
    private TextView hintView;
    private TextView dotsView;
    private Button confirmBtn;
    private CheckBox biometricBox;
    private android.os.Handler lockoutHandler = new android.os.Handler();
    private Runnable lockoutRunnable;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(MainActivity.wrapNightContext(newBase));
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        String mode = getIntent().getStringExtra(EXTRA_MODE);
        setupMode = MODE_SETUP.equals(mode);
        pendingUrl = getIntent().getStringExtra(EXTRA_PENDING_URL);
        target = getIntent().getStringExtra(EXTRA_TARGET);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(24), dp(48), dp(24), dp(24));
        setContentView(root);

        TextView logo = new TextView(this);
        logo.setText("M");
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(32);
        logo.setTextColor(GREEN);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(CARD);
        logoBg.setStroke(dp(2), GREEN);
        logo.setBackground(logoBg);
        logo.setPadding(dp(16), dp(8), dp(16), dp(8));
        root.addView(logo);

        titleView = new TextView(this);
        titleView.setText(setupMode ? "Buat PIN Kunci" : "Muse Multi Terkunci");
        titleView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        titleView.setTextSize(20);
        titleView.setTextColor(TEXT);
        titleView.setGravity(Gravity.CENTER);
        titleView.setPadding(0, dp(20), 0, dp(8));
        root.addView(titleView);

        hintView = new TextView(this);
        hintView.setTypeface(Typeface.MONOSPACE);
        hintView.setTextSize(13);
        hintView.setTextColor(MUTED);
        hintView.setGravity(Gravity.CENTER);
        hintView.setPadding(0, 0, 0, dp(24));
        root.addView(hintView);

        dotsView = new TextView(this);
        dotsView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        dotsView.setTextSize(28);
        dotsView.setTextColor(GREEN);
        dotsView.setGravity(Gravity.CENTER);
        dotsView.setPadding(0, 0, 0, dp(24));
        root.addView(dotsView);

        // Pad angka 4x3: 1-9, lalu hapus / 0 / centang.
        String[][] keys = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"},
                {"⌫", "0", "✓"},
        };
        for (int r = 0; r < keys.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < keys[r].length; c++) {
                final String key = keys[r][c];
                Button b = new Button(this);
                b.setText(key);
                b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                b.setTextSize(20);
                b.setTextColor(TEXT);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(CARD);
                bg.setStroke(dp(1), BORDER);
                bg.setCornerRadius(dp(8));
                b.setBackground(bg);
                b.setMinHeight(0);
                b.setMinimumHeight(0);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        dp(72), dp(56));
                lp.setMargins(dp(6), dp(6), dp(6), dp(6));
                b.setLayoutParams(lp);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onPadKey(key);
                    }
                });
                row.addView(b);
            }
            root.addView(row);
        }

        confirmBtn = new Button(this);
        confirmBtn.setText("BUKA KUNCI");
        confirmBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        confirmBtn.setTextSize(14);
        confirmBtn.setTextColor(0xFF052E16);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(GREEN);
        cb.setCornerRadius(dp(8));
        confirmBtn.setBackground(cb);
        confirmBtn.setMinHeight(0);
        confirmBtn.setMinimumHeight(0);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        clp.setMargins(0, dp(20), 0, 0);
        confirmBtn.setLayoutParams(clp);
        confirmBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submitPin();
            }
        });
        root.addView(confirmBtn);

        // Biometrik: setup = centang "aktifkan juga"; unlock = tombol
        // terpisah bila biometrik memang diaktifkan (API 28+ saja).
        if (setupMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            biometricBox = new CheckBox(this);
            biometricBox.setText("Aktifkan sidik jari / wajah juga");
            biometricBox.setTypeface(Typeface.MONOSPACE);
            biometricBox.setTextSize(13);
            biometricBox.setTextColor(TEXT);
            biometricBox.setPadding(0, dp(16), 0, 0);
            root.addView(biometricBox);
        }
        if (!setupMode && LockStore.isBiometricEnabled(this)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Button bioBtn = new Button(this);
            bioBtn.setText("PAKAI SIDIK JARI / WAJAH");
            bioBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            bioBtn.setTextSize(13);
            bioBtn.setTextColor(GREEN);
            GradientDrawable bb = new GradientDrawable();
            bb.setColor(CARD);
            bb.setStroke(dp(2), GREEN);
            bb.setCornerRadius(dp(8));
            bioBtn.setBackground(bb);
            bioBtn.setMinHeight(0);
            bioBtn.setMinimumHeight(0);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
            blp.setMargins(0, dp(12), 0, 0);
            bioBtn.setLayoutParams(blp);
            bioBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startBiometric();
                }
            });
            root.addView(bioBtn);
        }

        if (setupMode) {
            TextView warn = new TextView(this);
            warn.setText("PENTING: kalau PIN lupa, tidak ada jalan kembali — "
                    + "satu-satunya cara adalah hapus data aplikasi "
                    + "(semua profil + sesi ikut terhapus).");
            warn.setTypeface(Typeface.MONOSPACE);
            warn.setTextSize(12);
            warn.setTextColor(RED);
            warn.setGravity(Gravity.CENTER);
            warn.setPadding(0, dp(20), 0, 0);
            root.addView(warn);
        }
        refreshState();
    }

    private void resolveTheme() {
        boolean dark = ProfileStats.resolveDark(
                getSharedPreferences(MainActivity.PREF_SETTINGS, MODE_PRIVATE)
                        .getString(MainActivity.KEY_THEME, "system"),
                MainActivity.isSystemDark(this));
        if (dark) {
            BG = 0xFF0B1210; CARD = 0xFF121E19; BORDER = 0xFF2A4A3A;
            GREEN = 0xFF4ADE80; TEXT = 0xFFEAFFF3; MUTED = 0xFF8AA696;
            RED = 0xFFF87171; AMBER = 0xFFFBBF24;
        } else {
            BG = 0xFFF2F5F2; CARD = 0xFFFFFFFF; BORDER = 0xFFC8D8CE;
            GREEN = 0xFF16A34A; TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            RED = 0xFFDC2626; AMBER = 0xFFD97706;
        }
    }

    private void refreshState() {
        if (LockStore.isLockedOut(this)) {
            long sec = LockStore.lockoutRemainingSec(this);
            hintView.setText("Terlalu banyak PIN salah — coba lagi dalam "
                    + sec + " detik.");
            hintView.setTextColor(RED);
            confirmBtn.setEnabled(false);
            confirmBtn.setAlpha(0.4f);
            if (lockoutRunnable != null) {
                lockoutHandler.removeCallbacks(lockoutRunnable);
            }
            lockoutRunnable = new Runnable() {
                @Override
                public void run() {
                    refreshState();
                }
            };
            lockoutHandler.postDelayed(lockoutRunnable, 1000);
            return;
        }
        confirmBtn.setEnabled(true);
        confirmBtn.setAlpha(1f);
        if (setupMode) {
            hintView.setText(confirming
                    ? "Masukkan lagi PIN yang sama"
                    : "PIN 4–6 angka — dipakai tiap aplikasi dibuka "
                            + "sesudah 3 menit tidak dipakai.");
            hintView.setTextColor(MUTED);
            confirmBtn.setText(confirming ? "SIMPAN PIN" : "LANJUT");
        } else {
            hintView.setText("Masukkan PIN untuk membuka Muse Multi.");
            hintView.setTextColor(MUTED);
            confirmBtn.setText("BUKA KUNCI");
        }
        updateDots();
    }

    private void updateDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < LockStore.MAX_PIN_LEN; i++) {
            sb.append(i < pin.length() ? "●" : "○");
            if (i < LockStore.MAX_PIN_LEN - 1) sb.append(" ");
        }
        dotsView.setText(sb.toString());
    }

    private void onPadKey(String key) {
        if (LockStore.isLockedOut(this)) return;
        if ("⌫".equals(key)) {
            if (!pin.isEmpty()) pin = pin.substring(0, pin.length() - 1);
        } else if ("✓".equals(key)) {
            submitPin();
            return;
        } else if (pin.length() < LockStore.MAX_PIN_LEN) {
            pin += key;
        }
        updateDots();
        if (pin.length() == LockStore.MAX_PIN_LEN) submitPin();
    }

    private void submitPin() {
        if (LockStore.isLockedOut(this)) {
            refreshState();
            return;
        }
        if (pin.length() < LockStore.MIN_PIN_LEN) {
            Toast.makeText(this, "PIN minimal "
                    + LockStore.MIN_PIN_LEN + " angka.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (setupMode) {
            if (!confirming) {
                firstPin = pin;
                pin = "";
                confirming = true;
                refreshState();
                return;
            }
            if (!pin.equals(firstPin)) {
                pin = "";
                firstPin = "";
                confirming = false;
                refreshState();
                Toast.makeText(this, "PIN tidak sama — ulangi dari awal.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            boolean bio = biometricBox != null && biometricBox.isChecked();
            LockStore.enable(this, pin, bio);
            Toast.makeText(this, "Kunci PIN aktif.",
                    Toast.LENGTH_SHORT).show();
            goNext();
            return;
        }
        if (LockStore.verifyPin(this, pin)) {
            LockStore.unlock(this);
            goNext();
        } else {
            pin = "";
            updateDots();
            if (LockStore.isLockedOut(this)) {
                refreshState();
                Toast.makeText(this,
                        "5x PIN salah — terkunci 30 detik.",
                        Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "PIN salah.",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void startBiometric() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                .setTitle("Buka kunci Muse Multi")
                .setDescription("Pakai sidik jari / wajah untuk membuka.")
                .setNegativeButton("Pakai PIN", getMainExecutor(),
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d, int w) {
                            }
                        })
                .build();
        prompt.authenticate(new CancellationSignal(), getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(
                            BiometricPrompt.AuthenticationResult result) {
                        LockStore.unlock(LockActivity.this);
                        goNext();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode,
                            CharSequence errString) {
                        Toast.makeText(LockActivity.this,
                                "Biometrik gagal: " + errString,
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /** Sukses buka kunci: lanjut ke tujuan semula. */
    private void goNext() {
        Intent it;
        if (pendingUrl != null && !pendingUrl.isEmpty()) {
            it = OpenLinkActivity.intentFor(this, pendingUrl);
        } else if (TARGET_DISKUSI.equals(target)) {
            DiskusiActivity.launchRoom(this);
            finish();
            return;
        } else {
            it = new Intent(this, MainActivity.class);
        }
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(it);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (lockoutRunnable != null) {
            lockoutHandler.removeCallbacks(lockoutRunnable);
        }
    }
}
