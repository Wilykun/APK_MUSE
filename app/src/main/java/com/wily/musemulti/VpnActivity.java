package com.wily.musemulti;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * VpnActivity — halaman VPN GRATIS v3.5 (VPNGate).
 *
 * Layout dibuat di kode (bukan XML layout) mengikuti gaya
 * ProxyActivity/MainActivity: tema hijau, font pixel, rapi 390px.
 *
 * Isi:
 *  - Peringatan jujur (server relawan — banyak mati/lemot,
 *    kecepatan tidak dijamin; VPN system-wide; muse.ai tetap
 *    HTTPS; bila VPN aktif dan Proxy profil juga aktif, trafik
 *    WebView lewat proxy dulu lalu tunnel VPN).
 *  - Dropdown NEGARA (semua negara distinct dari API, terurut;
 *    default US bila ada) + tombol MUAT ULANG DAFTAR.
 *  - Daftar server negara terpilih (maks 20, urut score desc):
 *    nama + IP + score + ping + kecepatan + uptime + sesi.
 *    Ketuk baris -> pilih (tepi hijau); tombol HUBUNGKAN.
 *  - Status koneksi: server aktif, negara, IP keluar, durasi,
 *    data masuk/keluar, tombol PUTUSKAN.
 *  - Terminal hacker (v3.15) — log berwarna gaya terminal:
 *    hijau OK, kuning WARN, merah ERROR, cyan INFO, putih STEP;
 *    baris muncul satu per satu saat konek (streaming dari
 *    MuseVpnService.logLines), kursor berkedip, auto-scroll ke
 *    bawah; SALIN + BERSIHKAN; log sesi terakhir tersimpan di
 *    filesDir dan dimuat lagi saat halaman dibuka ulang.
 *  - Status dimuat ulang tiap 1 detik (polling field statis
 *    MuseVpnService) — sederhana dan cukup untuk halaman ini.
 *  - Daftar server menampilkan SEMUA server sehat negara terpilih
 *    (v3.15: batas 20 dihapus — USA kini menampilkan semua IP
 *    yang ada di API, tanpa potong); spinner negara menampilkan
 *    jumlah server per negara.
 *  - Daftar cadangan bundled (v3.15): bila API gagal DAN cache
 *    kosong, dipakai potret 7 Des 2026 (aset vpngate-fallback.csv)
 *    dan UI menandainya "DAFTAR CADANGAN" + tanggal — bisa basi,
 *    muat ulang bila online.
 *
 * v3.6 (7 Des 2026, dari verdict HP Wily): (1) FIX KONEK — pre-flight
 * + connect-retry-max 1 + deteksi kegagalan keras di MuseVpnService
 * (server mati tidak lagi diulang 45 detik); (2) FIX TEMA — halaman
 * ini dulu PUTIH di tema gelap karena ScrollView tidak diberi warna
 * latar (tema aplikasi di manifest adalah Light, MainActivity +
 * ProxyActivity memberi warna latar sendiri — halaman ini lupa);
 * kini scroll.setBackgroundColor(BG) + spinner memakai adapter
 * kustom (warna teks + latar dropdown mengikuti tema, seperti
 * ProxyActivity); (3) MESIN STATUS — saat menghubungkan tombol
 * "BATALKAN" (bukan "MEMUTUSKAN…" yang nyangkut), tampil "Server
 * N/M" + catatan percobaan ("Server 1 gagal, coba server 2…");
 * PUTUSKAN hanya saat terhubung; MEMUTUSKAN…/MEMBATALKAN… hanya
 * label sementara sesudah ketuk (tombol nonaktif sampai polling
 * 1 detik menampilkan status benar).
 *
 * Izin sistem VPN: VpnService.prepare() — bila mengembalikan
 * Intent, tampilkan dialog persetujuan sistem sekali
 * (startActivityForResult; RESULT_OK -> mulai service).
 */
public class VpnActivity extends Activity {

    private static final int REQ_VPN_PERMISSION = 9001;

    private ArrayList<VpnGateApi.Server> servers = new ArrayList<VpnGateApi.Server>();
    private ArrayList<String> countries = new ArrayList<String>();
    private String selectedCountry;
    private String selectedHost = "";
    private VpnGateApi.Server connectingServer;

    private TextView statusBox;
    private ScrollView logScroll;
    private TextView logView;
    private TextView listInfo;
    private TextView listSource;
    private LinearLayout listBox;
    private Button connectBtn;
    private Button refreshBtn;
    private Spinner countrySpinner;
    private ArrayAdapter<String> countryAdapter;
    private boolean spinnerReady = false;
    /** True bila daftar yang tampil berasal dari cadangan bundled
     *  (bukan API live / cache) — v3.15. */
    private boolean usingFallback = false;
    /** Log sesi terakhir yang tersimpan (ditampilkan bila service
     *  belum punya baris log) — v3.15. */
    private ArrayList<VpnLog.Entry> persistedLog =
            new ArrayList<VpnLog.Entry>();
    /** Jumlah baris log yang terakhir dirender (auto-scroll hanya
     *  bila ada baris baru) + status kursor berkedip. */
    private int lastRenderedLogSize = -1;
    private boolean logCursorOn = true;

    private final Handler uiHandler = new Handler();
    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            refreshStatus();
            uiHandler.postDelayed(this, 1000);
        }
    };

    // Palet tema — nilai SAMA PERSIS dengan MainActivity.resolveTheme()
    // (pola yang sama seperti ProxyActivity).
    private int BG;
    private int CARD;
    private int GREEN;
    private int GREEN_DARK;
    private int TEXT;
    private int MUTED;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(MainActivity.wrapNightContext(newBase));
    }

    private boolean isDarkTheme() {
        return ProfileStats.resolveDark(themeMode(),
                MainActivity.isSystemDark(this));
    }

    private String themeMode() {
        return MainActivity.settingsPrefs(this)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private void resolveTheme() {
        if (isDarkTheme()) {
            BG = 0xFF0B1210;
            CARD = 0xE6121E19;
            GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            TEXT = 0xFFEAFFF3; MUTED = 0xFFA9C6B4;
        } else {
            BG = 0xFFF2F5F2;
            CARD = 0xE6FFFFFF;
            GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        setContentView(buildLayout(isDarkTheme()));
        loadCache();
        uiHandler.post(pollRunnable);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // v3.19: halaman VPN ikut kunci PIN (dulu bisa diakses
        // sesudah timeout) + poll hanya saat tampil.
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        uiHandler.removeCallbacks(pollRunnable);
        uiHandler.post(pollRunnable);
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(pollRunnable);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(pollRunnable);
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode,
            Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_VPN_PERMISSION
                && resultCode == RESULT_OK
                && connectingServer != null) {
            doStartVpn(connectingServer);
        }
    }


    private View buildLayout(final boolean dark) {
        ScrollView scroll = new ScrollView(this);
        // v3.6 FIX TEMA: halaman ini dulu PUTIH di tema gelap —
        // ScrollView tidak diberi warna latar (tema aplikasi di
        // manifest adalah Light; MainActivity + ProxyActivity
        // memberi warna latar sendiri, halaman ini lupa).
        scroll.setBackgroundColor(BG);
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        int pad = dp(16);
        root.setPadding(pad, dp(12), pad, dp(24));
        scroll.addView(root);

        // Judul.
        TextView title = new TextView(this);
        title.setText("VPN GRATIS");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(20);
        title.setTextColor(TEXT);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(title);
        TextView sub = new TextView(this);
        sub.setText("VPNGate • pilih negara • server relawan");
        sub.setTextSize(12);
        sub.setTextColor(MUTED);
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(sub);
        root.addView(spacer(dp(10)));

        // Peringatan jujur.
        TextView warn = new TextView(this);
        warn.setText("PERHATIAN — JUJUR:\n"
                + "• Server VPNGate dijalankan relawan — banyak yang "
                + "mati / penuh / lemot, kecepatan TIDAK dijamin. "
                + "Jangan harap stabil seperti VPN berbayar.\n"
                + "• Jumlah server per negara BERUBAH tiap jam "
                + "(relawan naik-turun) — daftar menampilkan SEMUA "
                + "server yang sedang ada di API, tanpa batas. "
                + "Bila USA hanya tampil sedikit, itu karena API "
                + "saat itu memang hanya punya segitu — bukan "
                + "aplikasi yang menyembunyikan.\n"
                + "• VPN ini SYSTEM-WIDE: semua trafik HP lewat server "
                + "VPN, BEDA dari Proxy (hanya WebView aplikasi).\n"
                + "• Bila VPN aktif dan Proxy profil juga aktif, "
                + "trafik WebView lewat proxy dulu, lalu tunnel VPN "
                + "(VPN lapis luar).\n"
                + "• Trafik muse.ai tetap HTTPS — server VPN tidak bisa "
                + "membaca isi chat / sesi kamu.\n"
                + "• Daftar server SELALU dari API VPNGate, bukan "
                + "daftar bawaan aplikasi — kecuali bila offline "
                + "total, dipakai DAFTAR CADANGAN 7 Des 2026 "
                + "(ditandai jelas di bawah).");
        warn.setTextSize(12);
        warn.setTextColor(dark ? 0xFFFDE68A : 0xFF92400E);
        warn.setBackgroundColor(dark ? 0xFF3A2E00 : 0xFFFEF3C7);
        int wp = dp(10);
        warn.setPadding(wp, wp, wp, wp);
        root.addView(warn);
        root.addView(spacer(dp(12)));

        // Status koneksi.
        statusBox = new TextView(this);
        statusBox.setTextSize(13);
        statusBox.setTextColor(TEXT);
        statusBox.setBackgroundColor(CARD);
        statusBox.setPadding(wp, wp, wp, wp);
        root.addView(statusBox);
        root.addView(spacer(dp(12)));

        // Pemilih negara + muat ulang.
        TextView countryLabel = new TextView(this);
        countryLabel.setText("NEGARA / REGION");
        countryLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        countryLabel.setTextSize(13);
        countryLabel.setTextColor(TEXT);
        root.addView(countryLabel);
        countrySpinner = new Spinner(this);
        // v3.6: adapter kustom supaya teks + latar dropdown mengikuti
        // tema aplikasi (seperti spinner ProxyActivity) — layout
        // sistem mentah bisa tidak terbaca di tema gelap.
        countryAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item,
                new ArrayList<String>()) {
            @Override
            public View getView(int position, View convertView,
                    ViewGroup parent) {
                TextView v = (TextView) super.getView(position,
                        convertView, parent);
                v.setTextColor(TEXT);
                v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                v.setTextSize(13);
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView,
                    ViewGroup parent) {
                TextView v = (TextView) super.getDropDownView(position,
                        convertView, parent);
                v.setTextColor(TEXT);
                v.setBackgroundColor(CARD);
                v.setTypeface(Typeface.MONOSPACE);
                v.setTextSize(13);
                return v;
            }
        };
        countryAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        countrySpinner.setAdapter(countryAdapter);
        countrySpinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(
                            AdapterView<?> parent, View view,
                            int position, long id) {
                        if (!spinnerReady) return;
                        if (position >= 0
                                && position < countries.size()) {
                            selectedCountry = countries.get(position);
                            VpnStore.setCountry(
                                    VpnActivity.this, selectedCountry);
                            selectedHost = "";
                            rebuildList();
                        }
                    }
                    @Override public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });
        root.addView(countrySpinner);
        root.addView(spacer(dp(8)));
        refreshBtn = new Button(this);
        refreshBtn.setText("MUAT ULANG DAFTAR");
        refreshBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        refreshBtn.setTextColor(0xFFFFFFFF);
        refreshBtn.setBackgroundColor(GREEN_DARK);
        refreshBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                refreshFromApi();
            }
        });
        root.addView(refreshBtn);
        root.addView(spacer(dp(12)));

        // Daftar server.
        listInfo = new TextView(this);
        listInfo.setTextSize(12);
        listInfo.setTextColor(MUTED);
        root.addView(listInfo);
        root.addView(spacer(dp(4)));
        listSource = new TextView(this);
        listSource.setTextSize(11);
        listSource.setTextColor(MUTED);
        root.addView(listSource);
        root.addView(spacer(dp(6)));
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);
        root.addView(spacer(dp(12)));

        // Tombol hubungkan.
        connectBtn = new Button(this);
        connectBtn.setText("HUBUNGKAN");
        connectBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        connectBtn.setTextSize(15);
        connectBtn.setTextColor(0xFFFFFFFF);
        connectBtn.setBackgroundColor(GREEN_DARK);
        connectBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                onConnectClicked();
            }
        });
        root.addView(connectBtn);
        root.addView(spacer(dp(12)));

        // Terminal hacker (v3.15) — log berwarna gaya terminal:
        // latar hitam, font monospace, tiap baris berwarna menurut
        // level (hijau OK, kuning WARN, merah ERROR, cyan INFO,
        // putih STEP), kursor berkedip, auto-scroll. SALIN menyalin
        // teks polos log; BERSIHKAN mengosongkan log service +
        // simpanan sesi.
        TextView logLabel = new TextView(this);
        logLabel.setText("▸ TERMINAL VPN — LOG HACKER");
        logLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logLabel.setTextSize(13);
        logLabel.setTextColor(TEXT);
        root.addView(logLabel);
        root.addView(spacer(dp(6)));
        LinearLayout logBtnRow = new LinearLayout(this);
        logBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button copyBtn = new Button(this);
        copyBtn.setText("SALIN LOG");
        copyBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        copyBtn.setTextSize(12);
        copyBtn.setTextColor(TEXT);
        copyBtn.setBackgroundColor(CARD);
        copyBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                copyLogToClipboard();
            }
        });
        logBtnRow.addView(copyBtn,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearBtn = new Button(this);
        clearBtn.setText("BERSIHKAN");
        clearBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        clearBtn.setTextSize(12);
        clearBtn.setTextColor(TEXT);
        clearBtn.setBackgroundColor(CARD);
        clearBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                clearLog();
            }
        });
        logBtnRow.addView(clearBtn,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(logBtnRow);
        root.addView(spacer(dp(6)));
        logScroll = new ScrollView(this);
        logScroll.setBackgroundColor(0xFF050807);
        logScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));
        logView = new TextView(this);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(11);
        logView.setTextColor(0xFFE2E8F0);
        logView.setPadding(dp(10), dp(10), dp(10), dp(10));
        logScroll.addView(logView);
        root.addView(logScroll);

        // Tombol kembali.
        root.addView(spacer(dp(16)));
        Button back = new Button(this);
        back.setText("KEMBALI");
        back.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        back.setTextColor(TEXT);
        back.setBackgroundColor(CARD);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                finish();
            }
        });
        root.addView(back);
        return scroll;
    }

    private View spacer(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, h));
        return v;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density
                + 0.5f);
    }

    // ---------- Data ----------

    private void loadCache() {
        persistedLog = VpnStore.loadLog(this);
        servers = VpnGateApi.parseCsv(VpnStore.loadCache(this));
        if (servers.isEmpty()) {
            // Cache kosong (instal baru / belum pernah fetch) —
            // daftar cadangan bundled (potret 7 Des 2026, bisa
            // basi; UI menandainya). Bila aset pun kosong, API
            // dicoba di bawah.
            servers = VpnGateApi.parseCsv(
                    VpnStore.loadFallbackAsset(this));
            usingFallback = !servers.isEmpty();
        }
        countries = VpnGateApi.countries(servers);
        selectedCountry = pickDefaultCountry();
        refreshCountrySpinner();
        rebuildList();
        if (servers.isEmpty()) refreshFromApi();
    }

    /** Negara awal: tersimpan (kode, mis. "US") bila masih ada di
     *  daftar; bila tidak, "US" bila ada; bila tidak, negara pertama;
     *  bila daftar kosong, null. Kode dipakai apa adanya di semua
     *  panggilan VpnGateApi (countries/serversForCountry memakai
     *  kode singkat, bukan nama panjang). */
    private String pickDefaultCountry() {
        String stored = VpnStore.getCountry(this);
        if (stored != null && countries.contains(stored)) return stored;
        if (countries.contains("US")) return "US";
        if (!countries.isEmpty()) return countries.get(0);
        return null;
    }

    private void refreshCountrySpinner() {
        countryAdapter.clear();
        for (String code : countries) {
            // v3.15: label negara menampilkan jumlah server sehat
            // ("United States (US) • 4 server") — region lengkap
            // + jumlah IP terlihat, bukan cuma nama.
            countryAdapter.add(VpnGateApi.countryLabel(servers, code));
        }
        countryAdapter.notifyDataSetChanged();
        spinnerReady = false;
        if (selectedCountry != null) {
            int idx = countries.indexOf(selectedCountry);
            if (idx >= 0) countrySpinner.setSelection(idx);
        }
        spinnerReady = true;
    }

    /** Fetch API di thread latar; daftar + negara diperbarui di UI. */
    private void refreshFromApi() {
        refreshBtn.setEnabled(false);
        listInfo.setText("Memuat daftar dari VPNGate…");
        new Thread(new Runnable() {
            @Override public void run() {
                final String csv = VpnGateApi.fetchCsv(60000);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        refreshBtn.setEnabled(true);
                        if (csv == null || csv.isEmpty()) {
                            listInfo.setText("Gagal memuat dari "
                                    + "VPNGate. Daftar lama tetap "
                                    + "dipakai bila ada.");
                            return;
                        }
                        VpnStore.saveCache(VpnActivity.this, csv);
                        servers = VpnGateApi.parseCsv(csv);
                        usingFallback = false;
                        countries = VpnGateApi.countries(servers);
                        if (selectedCountry == null
                                || !countries.contains(
                                selectedCountry)) {
                            selectedCountry = pickDefaultCountry();
                        }
                        refreshCountrySpinner();
                        rebuildList();
                    }
                });
            }
        }).start();
    }

    private void rebuildList() {
        listBox.removeAllViews();
        if (selectedCountry == null) {
            listInfo.setText("Belum ada daftar server.");
            listSource.setText("");
            connectBtn.setEnabled(false);
            return;
        }
        List<VpnGateApi.Server> list = VpnGateApi
                .serversForCountry(servers, selectedCountry);
        if (list.isEmpty()) {
            listInfo.setText("Tidak ada server sehat di "
                    + selectedCountry + " saat ini.");
            updateListSource();
            connectBtn.setEnabled(false);
            return;
        }
        // v3.15: SEMUA server sehat ditampilkan — batas 20 dihapus
        // (USA menampilkan semua IP yang ada di API; JP/KR yang
        // puluhan juga tampil semua, bukan 20 pertama saja).
        listInfo.setText(list.size() + " server di " + selectedCountry
                + " (semua ditampilkan, urut score)");
        updateListSource();
        for (final VpnGateApi.Server s : list) {
            TextView row = new TextView(this);
            row.setText(s.hostName + "  •  " + s.ip + "\n"
                    + "Score " + s.score + "  •  Ping " + s.ping
                    + " ms  •  " + VpnGateApi.formatSpeed(s.speed)
                    + "\nUptime " + VpnGateApi.formatUptime(s.uptime)
                    + "  •  Sesi " + s.sessions);
            row.setTextSize(12);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setTextColor(TEXT);
            row.setBackgroundColor(CARD);
            final boolean sel = s.hostName.equals(selectedHost);
            if (sel) {
                row.setBackgroundColor(
                        isDarkTheme() ? 0xFF1E3A2A : 0xFFDCFCE7);
            }
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectedHost = s.hostName;
                    rebuildList();
                }
            });
            listBox.addView(row);
            listBox.addView(spacer(dp(6)));
        }
        connectBtn.setEnabled(true);
        refreshStatus();
    }

    /** Label sumber daftar di bawah jumlah server — jujur: API
     *  live + jam cache, atau DAFTAR CADANGAN + tanggal (bisa
     *  basi). */
    private void updateListSource() {
        if (listSource == null) return;
        if (usingFallback) {
            listSource.setText("Sumber: DAFTAR CADANGAN "
                    + VpnGateApi.FALLBACK_DATE
                    + " (offline — bisa basi, ketuk MUAT ULANG "
                    + "bila online).");
            return;
        }
        long t = VpnStore.getListTime(this);
        if (t > 0) {
            java.text.SimpleDateFormat f =
                    new java.text.SimpleDateFormat("HH:mm",
                            java.util.Locale.US);
            listSource.setText("Sumber: API VPNGate live • dimuat "
                    + f.format(new java.util.Date(t)) + ".");
        } else {
            listSource.setText("Sumber: API VPNGate live.");
        }
    }

    // ---------- Koneksi ----------

    private void onConnectClicked() {
        if (MuseVpnService.state == MuseVpnService.STATE_CONNECTED) {
            // v3.6: label sementara yang JUJUR (tombol nonaktif
            // sampai polling 1 detik menampilkan status benar) —
            // dulu label "MEMUTUSKAN…" dipakai juga saat masih
            // menghubungkan, sehingga tampak nyangkut.
            connectBtn.setText("MEMUTUSKAN…");
            connectBtn.setEnabled(false);
            MuseVpnService.stopVpn(this);
            return;
        }
        if (MuseVpnService.state == MuseVpnService.STATE_CONNECTING) {
            connectBtn.setText("MEMBATALKAN…");
            connectBtn.setEnabled(false);
            MuseVpnService.stopVpn(this);
            return;
        }
        VpnGateApi.Server s = null;
        for (VpnGateApi.Server cand : servers) {
            if (cand.hostName.equals(selectedHost)) {
                s = cand;
                break;
            }
        }
        if (s == null) {
            List<VpnGateApi.Server> list = VpnGateApi
                    .serversForCountry(servers, selectedCountry);
            if (!list.isEmpty()) {
                s = list.get(0);
                selectedHost = s.hostName;
            }
        }
        if (s == null) {
            Toast.makeText(this,
                    "Pilih server dulu (atau muat ulang daftar).",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!MuseVpnService.isAbiSupported()) {
            Toast.makeText(this,
                    "HP ini tidak didukung binary OpenVPN (butuh "
                            + "arm64 / ARM 32-bit).",
                    Toast.LENGTH_LONG).show();
            return;
        }
        connectingServer = s;
        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            startActivityForResult(prep, REQ_VPN_PERMISSION);
        } else {
            doStartVpn(s);
        }
    }

    private void doStartVpn(VpnGateApi.Server s) {
        MuseVpnService.startVpn(this, selectedCountry, s.hostName);
    }

    private void refreshStatus() {
        if (statusBox == null) return;
        int st = MuseVpnService.state;
        StringBuilder sb = new StringBuilder();
        if (st == MuseVpnService.STATE_CONNECTED) {
            long dur = System.currentTimeMillis()
                    - MuseVpnService.connectedSince;
            sb.append("STATUS: TERHUBUNG\n");
            sb.append("Server: ").append(MuseVpnService.currentHost)
                    .append("\n");
            sb.append("Negara: ").append(MuseVpnService.currentCountry)
                    .append("\n");
            sb.append("Server: ").append(MuseVpnService.remoteIp)
                    .append("  •  IP lokal: ")
                    .append(MuseVpnService.currentIp).append("\n");
            sb.append("Durasi: ")
                    .append(VpnGateApi.formatDuration(dur)).append("\n");
            sb.append("Data: \u2193 ")
                    .append(formatBytes(MuseVpnService.bytesIn))
                    .append("  \u2191 ")
                    .append(formatBytes(MuseVpnService.bytesOut));
            connectBtn.setText("PUTUSKAN");
            connectBtn.setEnabled(true);
        } else if (st == MuseVpnService.STATE_CONNECTING) {
            // v3.6: tombol "BATALKAN" (bukan "MEMUTUSKAN…" — dulu
            // label itu yang nyangkut di layar HP 7 Des 2026) +
            // nomor percobaan + catatan per server.
            sb.append("STATUS: MENGHUBUNGKAN…\n");
            if (MuseVpnService.attemptTotal > 0) {
                sb.append("Server ").append(MuseVpnService.attemptIndex)
                        .append("/").append(MuseVpnService.attemptTotal)
                        .append(": ").append(MuseVpnService.currentHost)
                        .append("\n");
            }
            String note = MuseVpnService.attemptNote;
            if (note != null && !note.isEmpty()) {
                sb.append(note);
            } else {
                sb.append(MuseVpnService.stateText);
            }
            connectBtn.setText("BATALKAN");
            connectBtn.setEnabled(true);
        } else if (st == MuseVpnService.STATE_FAILED) {
            sb.append("STATUS: GAGAL\n");
            sb.append(MuseVpnService.lastError);
            connectBtn.setText("HUBUNGKAN");
            connectBtn.setEnabled(true);
        } else {
            sb.append("STATUS: MATI (direct)\n");
            sb.append("Tidak ada VPN aktif. Pilih negara + server, "
                    + "lalu HUBUNGKAN.");
            connectBtn.setText("HUBUNGKAN");
            connectBtn.setEnabled(true);
        }
        statusBox.setText(sb.toString());
        // v3.15: terminal hacker — kursor berkedip tiap polling
        // (1 detik) + render ulang bila ada baris log baru.
        logCursorOn = !logCursorOn;
        renderLog();
    }

    /** Baris log yang dirender: log service bila ada, bila kosong
     *  log sesi terakhir yang tersimpan (halaman dibuka ulang). */
    private ArrayList<VpnLog.Entry> currentLogEntries() {
        ArrayList<VpnLog.Entry> live =
                MuseVpnService.getLogSnapshot();
        if (!live.isEmpty()) return live;
        return persistedLog;
    }

    /** Render terminal: "[HH:MM:SS] teks" per baris — jam abu-abu,
     *  teks berwarna menurut level — + kursor "▌" hijau berkedip
     *  di akhir. Auto-scroll ke bawah hanya bila ada baris baru
     *  (supaya pengguna bisa membaca log lama tanpa ditarik paksa). */
    private void renderLog() {
        if (logView == null || logScroll == null) return;
        ArrayList<VpnLog.Entry> entries = currentLogEntries();
        boolean hasNew = entries.size() != lastRenderedLogSize;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (entries.isEmpty()) {
            sb.append("(belum ada log — ketuk HUBUNGKAN untuk "
                    + "melihat log koneksi di sini)");
        } else {
            for (VpnLog.Entry e : entries) {
                int start = sb.length();
                sb.append("[").append(e.time).append("] ");
                sb.setSpan(new ForegroundColorSpan(
                        VpnLog.COLOR_TIME), start, sb.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int ts = sb.length();
                sb.append(e.text).append("\n");
                sb.setSpan(new ForegroundColorSpan(
                        VpnLog.colorFor(e.level)), ts, sb.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        int cs = sb.length();
        sb.append("▌");
        sb.setSpan(new ForegroundColorSpan(logCursorOn
                ? 0xFF4ADE80 : 0xFF050807), cs, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        logView.setText(sb);
        if (hasNew) {
            lastRenderedLogSize = entries.size();
            logScroll.post(new Runnable() {
                @Override public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    /** SALIN LOG — teks polos "[HH:MM:SS] teks" ke clipboard. */
    private void copyLogToClipboard() {
        ArrayList<VpnLog.Entry> entries = currentLogEntries();
        StringBuilder sb = new StringBuilder();
        for (VpnLog.Entry e : entries) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(VpnLog.formatPlain(e));
        }
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(
                        "Log VPN Muse Multi", sb.toString()));
                Toast.makeText(this,
                        "Log disalin (" + entries.size()
                                + " baris).", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Gagal menyalin log.",
                Toast.LENGTH_SHORT).show();
    }

    /** BERSIHKAN — kosongkan log service + simpanan sesi + render
     *  ulang (terminal kembali "(belum ada log)"). */
    private void clearLog() {
        MuseVpnService.clearLogLines();
        VpnStore.clearLog(this);
        persistedLog = new ArrayList<VpnLog.Entry>();
        lastRenderedLogSize = -1;
        renderLog();
        Toast.makeText(this, "Log dibersihkan.",
                Toast.LENGTH_SHORT).show();
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f KB",
                    bytes / 1024.0);
        }
        if (bytes < 1024 * 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f MB",
                    bytes / 1048576.0);
        }
        return String.format(java.util.Locale.US, "%.2f GB",
                bytes / 1073741824.0);
    }
}
