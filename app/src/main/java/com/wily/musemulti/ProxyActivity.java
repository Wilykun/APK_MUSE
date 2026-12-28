package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Authenticator;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * ProxyActivity — HALAMAN PROXY v3.4 (halaman baru, dibuka dari tombol
 * proxy di header halaman awal).
 *
 * Model fitur (contoh dari repo ldjx7/multi-agent-account-manager
 * v0.5.0 — aplikasi desktop Tauri + sing-box, "proxy pool": tiap akun
 * HTTP/SOCKS5 sendiri, filter region, tes kecepatan; pengguna memakai
 * node MILIKNYA SENDIRI — TIDAK ADA server VPN USA gratis bawaan):
 *  - Pool node manual: label, region (mis. "USA"), tipe HTTP/SOCKS5,
 *    host, port, username/password opsional.
 *  - Toggle global on/off + penetapan per-profil ("Langsung" = direct).
 *  - Tes kecepatan/status per node (muat https://muse.ai/ lewat node
 *    itu, timeout 8 detik; respons HTTP apa pun = OK).
 *
 * KEJUJURAN / KEAMANAN (aturan v3.4):
 *  - TIDAK ADA daftar proxy gratis / node hardcode — node HANYA dari
 *    input pengguna. Proxy publik gratis kebanyakan mati dan bisa
 *    mencuri cookie sesi.
 *  - Kredensial hanya tersimpan lokal di HP (StateStore privat,
 *    sama seperti cookie) — TIDAK PERNAH masuk git/repo/push, TIDAK
 *    PERNAH dikirim ke mana pun, TIDAK PERNAH di-log.
 *  - Node yang tes terakhirnya GAGAL tidak bisa dipakai (resolveNode
 *    mengembalikan null; tombol penetapan tetap bisa dipilih tapi
 *    browsing-nya direct + toast peringatan).
 *  - Proxy hanya berlaku untuk WebView aplikasi (trafik muse.ai),
 *    bukan system-wide; matikan proxy = kembali direct.
 *  - SOCKS5 + user/pass: WebView TIDAK mendukung auth SOCKS5 —
 *    peringatan ditampilkan di kartu node (node tetap bisa dipakai
 *    tanpa auth; tes kecepatan sendiri memakai Authenticator Java
 *    sehingga bisa lolos walau browsing tidak bisa auth).
 *  - VPN sistem TIDAK ADA di halaman ini: VpnService butuh tunnel
 *    native (NDK + sing-box/dsb) yang tidak tersedia di toolchain ini
 *    (tidak ada NDK di tools/) — TIDAK ADA toggle VPN palsu; baris
 *    jujur di kartu status menjelaskannya.
 *  - Tes kecepatan ANONIM: HttpURLConnection tanpa cookie WebView
 *    (CookieHandler default null) — sesi login TIDAK PERNAH lewat node
 *    saat tes.
 *
 * Desain: tema hijau + font pixel + ikon SVG, konsisten dengan
 * STATISTIK v3.1 (statCardBg sudut membulat 8dp, chip ikon bertint);
 * rapi di layar HP 390px (tidak ada baris yang overflow — teks panjang
 * ellipsize / wrap).
 *
 * v3.6: kartu lipat "TUTORIAL: CARA MEMBUAT PROXY SENDIRI (GRATIS)"
 * (isi dari ProxyTutorial.java — semua URL diverifikasi hidup 7 Des
 * 2026): Cara 1 daftar proxy gratis, Cara 2 proxy sendiri di VPS
 * gratis Oracle (dengan peringatan jujur: daftar minta kartu untuk
 * verifikasi — tanpa kartu tidak bisa), cara tambah node, peringatan
 * keamanan (HTTPS, jangan password di non-HTTPS, jangan untuk bank).
 */
public class ProxyActivity extends Activity {

    // Palet tema — nilai SAMA PERSIS dengan MainActivity.resolveTheme().
    private int BG;
    private int CARD;
    private int CARD2;
    private int BORDER;
    private int GREEN;
    private int GREEN_DARK;
    private int GREEN_DEEP;
    private int TEXT;
    private int MUTED;
    private int RED;
    private int AMBER;
    // v3.7: BIRU untuk langkah-langkah tutorial (KIND_STEPS) — gelap
    // 0xFF60A5FA / terang 0xFF2563EB (kontras terbaca di dua tema).
    private int BLUE;
    private int RED_BORDER;
    private int RED_BG;
    private int PRIMARY_BTN_TEXT;

    private LinearLayout nodeListContainer;
    private LinearLayout assignContainer;
    private LinearLayout formCard;
    private LinearLayout tutorialContent;
    private TextView tutorialArrow;
    private TextView statusText;
    private TextView supportText;
    private Button toggleBtn;
    private TextView formError;

    private EditText etLabel;
    private EditText etRegion;
    private EditText etHost;
    private EditText etPort;
    private EditText etUser;
    private EditText etPass;
    private Button typeHttpBtn;
    private Button typeSocksBtn;
    private String formType = ProxyStore.TYPE_HTTP;
    private long editingId = -1;

    private ArrayList<ProxyStore.Node> nodes = new ArrayList<ProxyStore.Node>();
    private HashMap<Long, ProxyStore.TestResult> tests =
            new HashMap<Long, ProxyStore.TestResult>();

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(MainActivity.wrapNightContext(newBase));
    }

    private boolean isDarkTheme() {
        return ProfileStats.resolveDark(themeMode(), MainActivity.isSystemDark(this));
    }

    private String themeMode() {
        return MainActivity.settingsPrefs(this)
                .getString(MainActivity.KEY_THEME, "system");
    }

    private void resolveTheme() {
        if (isDarkTheme()) {
            BG = 0xFF0B1210;
            CARD = 0xE6121E19; CARD2 = 0xE60F1A15;
            BORDER = 0xFF2A4A3A; GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            GREEN_DEEP = 0xFF0F2A1E; TEXT = 0xFFEAFFF3; MUTED = 0xFFA9C6B4;
            RED = 0xFFF87171; RED_BORDER = 0xFF7A3A3A; RED_BG = 0xFF3A0F0F;
            AMBER = 0xFFFBBF24;
            BLUE = 0xFF60A5FA;
            PRIMARY_BTN_TEXT = 0xFF052E16;
        } else {
            BG = 0xFFF2F5F2;
            CARD = 0xE6FFFFFF; CARD2 = 0xE6E8EFEA;
            BORDER = 0xFFC8D8CE; GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            GREEN_DEEP = 0xFFDCFCE7; TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            RED = 0xFFDC2626; RED_BORDER = 0xFFE5A3A3; RED_BG = 0xFFFEE2E2;
            AMBER = 0xFFD97706;
            BLUE = 0xFF2563EB;
            PRIMARY_BTN_TEXT = 0xFFFFFFFF;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(24));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        // Header: tombol kembali + judul + sub.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton backBtn = new ImageButton(this);
        backBtn.setImageResource(R.drawable.ic_back);
        backBtn.setColorFilter(GREEN);
        backBtn.setBackground(outlineBtnBg(BORDER));
        backBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        backLp.setMargins(0, 0, dp(12), 0);
        backBtn.setLayoutParams(backLp);
        backBtn.setContentDescription("Kembali");
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        header.addView(backBtn);
        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headerText.setLayoutParams(htLp);
        TextView title = new TextView(this);
        title.setText("PROXY");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(24);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.06f);
        title.setSingleLine(true);
        headerText.addView(title);
        TextView titleSub = new TextView(this);
        titleSub.setText("POOL PROXY PER AKUN  •  NODE MILIKMU SENDIRI");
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

        TextView intro = new TextView(this);
        intro.setText("Tiap profil bisa memakai node proxy sendiri (HTTP / SOCKS5). "
                + "Isi node dari langganan proxymu sendiri — tidak ada proxy gratis bawaan.");
        intro.setTextSize(13);
        intro.setTextColor(MUTED);
        intro.setPadding(0, 0, 0, dp(14));
        root.addView(intro);

        // Kartu status global.
        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setBackground(statCardBg());
        statusCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.setMargins(0, 0, 0, dp(14));
        statusCard.setLayoutParams(scLp);
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView statusLabel = new TextView(this);
        statusLabel.setText("PROXY");
        statusLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusLabel.setTextSize(16);
        statusLabel.setTextColor(TEXT);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        statusLabel.setLayoutParams(slLp);
        statusRow.addView(statusLabel);
        toggleBtn = new Button(this);
        toggleBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        toggleBtn.setAllCaps(false);
        toggleBtn.setTextSize(14);
        toggleBtn.setMinHeight(0);
        toggleBtn.setMinimumHeight(0);
        toggleBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        toggleBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onToggleGlobal(); }
        });
        statusRow.addView(toggleBtn);
        statusCard.addView(statusRow);
        statusText = new TextView(this);
        statusText.setTextSize(13);
        statusText.setTextColor(MUTED);
        statusText.setPadding(0, dp(10), 0, 0);
        statusCard.addView(statusText);
        supportText = new TextView(this);
        supportText.setTextSize(12);
        supportText.setTextColor(MUTED);
        supportText.setPadding(0, dp(6), 0, 0);
        statusCard.addView(supportText);
        TextView vpnNote = new TextView(this);
        vpnNote.setText("VPN GRATIS (VPNGate) sudah ada di v3.5: tombol perisai "
                + "di halaman awal. VPN itu SYSTEM-WIDE (semua trafik HP); "
                + "halaman ini hanya proxy WebView. Bila VPN aktif dan Proxy "
                + "juga aktif, trafik WebView lewat proxy dulu lalu tunnel "
                + "VPN (VPN lapis luar).");
        vpnNote.setTextSize(12);
        vpnNote.setTextColor(MUTED);
        vpnNote.setPadding(0, dp(6), 0, 0);
        statusCard.addView(vpnNote);
        root.addView(statusCard);

        // Tombol tambah node.
        Button addBtn = new Button(this);
        addBtn.setText("TAMBAH NODE");
        addBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_plus, GREEN), null, null, null);
        addBtn.setCompoundDrawablePadding(dp(8));
        addBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        addBtn.setAllCaps(false);
        addBtn.setTextSize(14);
        addBtn.setTextColor(GREEN);
        addBtn.setBackground(outlineBtnBg(GREEN));
        addBtn.setMinHeight(0);
        addBtn.setMinimumHeight(0);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        addLp.setMargins(0, 0, 0, dp(14));
        addBtn.setLayoutParams(addLp);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showForm(null); }
        });
        root.addView(addBtn);

        // Kartu form tambah/edit (tersembunyi sampai dibuka).
        formCard = buildFormCard();
        formCard.setVisibility(View.GONE);
        root.addView(formCard);

        // Daftar node.
        TextView listTitle = new TextView(this);
        listTitle.setText("DAFTAR NODE");
        listTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        listTitle.setTextSize(14);
        listTitle.setTextColor(GREEN);
        listTitle.setLetterSpacing(0.08f);
        listTitle.setPadding(0, dp(2), 0, dp(8));
        root.addView(listTitle);
        nodeListContainer = new LinearLayout(this);
        nodeListContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(nodeListContainer);

        // Penetapan per profil.
        TextView assignTitle = new TextView(this);
        assignTitle.setText("PROXY PER PROFIL");
        assignTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        assignTitle.setTextSize(14);
        assignTitle.setTextColor(GREEN);
        assignTitle.setLetterSpacing(0.08f);
        assignTitle.setPadding(0, dp(16), 0, dp(8));
        root.addView(assignTitle);
        assignContainer = new LinearLayout(this);
        assignContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(assignContainer);
        TextView assignNote = new TextView(this);
        assignNote.setText("Berlaku saat browser profil dibuka / pindah profil. "
                + "Matikan proxy global = semua profil kembali direct.");
        assignNote.setTextSize(12);
        assignNote.setTextColor(MUTED);
        assignNote.setPadding(0, dp(8), 0, 0);
        root.addView(assignNote);

        // v3.6: kartu lipat tutorial buat proxy sendiri (gratis).
        View tutGap = new View(this);
        tutGap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(16)));
        root.addView(tutGap);
        root.addView(buildTutorialCard());

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.setMargins(0, dp(16), 0, dp(12));
        divider.setLayoutParams(divLp);
        root.addView(divider);

        TextView warn = new TextView(this);
        warn.setText("Jangan pakai proxy gratis sembarangan — pemilik proxy bisa "
                + "melihat dan mencuri sesi loginmu. Kredensial node hanya "
                + "tersimpan lokal di HP ini, tidak pernah dikirim ke mana pun.");
        warn.setTextSize(11);
        warn.setTextColor(MUTED);
        root.addView(warn);

        loadData();
        rebuildAll();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (LockStore.needsLock(this)) {
            android.content.Intent lock = new android.content.Intent(
                    this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        loadData();
        rebuildAll();
    }

    // ---------- Data ----------

    private void loadData() {
        StateStore sp = MainActivity.settingsPrefs(this);
        nodes = ProxyStore.parseNodes(sp.getString(MainActivity.KEY_PROXY_NODES, ""));
        tests = ProxyStore.parseTestResults(sp.getString(MainActivity.KEY_PROXY_TESTS, ""));
    }

    private void saveNodes() {
        MainActivity.settingsPrefs(this).edit()
                .putString(MainActivity.KEY_PROXY_NODES,
                        ProxyStore.serializeNodes(nodes))
                .apply();
    }

    private void saveTests() {
        MainActivity.settingsPrefs(this).edit()
                .putString(MainActivity.KEY_PROXY_TESTS,
                        ProxyStore.serializeTestResults(tests))
                .apply();
    }

    private boolean isGlobalEnabled() {
        return MainActivity.settingsPrefs(this)
                .getBoolean(MainActivity.KEY_PROXY_ENABLED, false);
    }

    // ---------- Rebuild UI ----------

    private void rebuildAll() {
        rebuildStatus();
        rebuildNodeList();
        rebuildAssign();
    }

    private void rebuildStatus() {
        boolean on = isGlobalEnabled();
        boolean supported = ProxyApply.isSupported();
        toggleBtn.setText(on ? "AKTIF" : "NONAKTIF");
        toggleBtn.setTextColor(on ? PRIMARY_BTN_TEXT : GREEN);
        toggleBtn.setBackground(on ? primaryBtnBg() : outlineBtnBg(GREEN));
        if (!supported) {
            supportText.setText("WebView HP ini TIDAK mendukung override proxy "
                    + "— toggle tidak bisa diterapkan di perangkat ini.");
            supportText.setTextColor(RED);
        } else {
            supportText.setText("WebView HP ini mendukung override proxy.");
            supportText.setTextColor(MUTED);
        }
        if (!on) {
            statusText.setText("Nonaktif — semua lalu lintas direct (tanpa proxy).");
            statusText.setTextColor(MUTED);
            return;
        }
        int active = MainActivity.settingsPrefs(this)
                .getInt(MainActivity.KEY_ACTIVE_PROFILE, -1);
        int using = 0;
        for (int i = 1; i <= MainActivity.getProfileCount(this); i++) {
            if (ProxyApply.effectiveNode(this, i) != null) using++;
        }
        StringBuilder b = new StringBuilder();
        b.append("Aktif — ").append(using).append(" profil memakai proxy.");
        if (active > 0) {
            ProxyStore.Node n = ProxyApply.effectiveNode(this, active);
            b.append(" Profil aktif (").append(MainActivity.getProfileName(this, active))
                    .append("): ");
            b.append(n == null ? "direct" : n.label + " (" + ProxyStore.displayRegion(n) + ")");
        }
        statusText.setText(b.toString());
        statusText.setTextColor(TEXT);
    }

    private void rebuildNodeList() {
        nodeListContainer.removeAllViews();
        if (nodes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada node. Ketuk TAMBAH NODE untuk memasukkan "
                    + "node proxymu sendiri (HTTP / SOCKS5).");
            empty.setTextSize(13);
            empty.setTextColor(MUTED);
            empty.setPadding(dp(2), dp(4), dp(2), dp(4));
            nodeListContainer.addView(empty);
            return;
        }
        for (int i = 0; i < nodes.size(); i++) {
            nodeListContainer.addView(buildNodeCard(nodes.get(i)));
            if (i < nodes.size() - 1) {
                View sp = new View(this);
                sp.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
                nodeListContainer.addView(sp);
            }
        }
    }

    private LinearLayout buildNodeCard(final ProxyStore.Node n) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(statCardBg());
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText(n.label);
        label.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        label.setTextSize(15);
        label.setTextColor(TEXT);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        label.setLayoutParams(labLp);
        row1.addView(label);
        TextView regionChip = new TextView(this);
        regionChip.setText(ProxyStore.displayRegion(n));
        regionChip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        regionChip.setTextSize(11);
        regionChip.setTextColor(GREEN);
        regionChip.setBackground(chipBg(true));
        regionChip.setPadding(dp(8), dp(4), dp(8), dp(4));
        row1.addView(regionChip);
        card.addView(row1);

        TextView addr = new TextView(this);
        addr.setText((ProxyStore.TYPE_SOCKS.equals(n.type) ? "SOCKS5  •  " : "HTTP  •  ")
                + ProxyStore.displayAddress(n));
        addr.setTypeface(Typeface.MONOSPACE);
        addr.setTextSize(13);
        addr.setTextColor(MUTED);
        addr.setSingleLine(true);
        addr.setEllipsize(TextUtils.TruncateAt.END);
        addr.setPadding(0, dp(6), 0, 0);
        card.addView(addr);

        ProxyStore.TestResult r = tests.get(Long.valueOf(n.id));
        TextView testLine = new TextView(this);
        if (r == null || r.status == ProxyStore.TEST_UNTESTED) {
            testLine.setText("Status: belum dites");
            testLine.setTextColor(MUTED);
        } else if (r.status == ProxyStore.TEST_OK) {
            testLine.setText("Status: OK  •  " + r.ms + " ms");
            testLine.setTextColor(GREEN);
        } else {
            testLine.setText("Status: GAGAL — node ini tidak akan dipakai browsing");
            testLine.setTextColor(RED);
        }
        testLine.setTextSize(12);
        testLine.setPadding(0, dp(4), 0, 0);
        card.addView(testLine);

        if (ProxyStore.isSocksAuthUnsupported(n)) {
            TextView warnSocks = new TextView(this);
            warnSocks.setText("Perhatian: user/pass SOCKS5 tidak bisa dipakai "
                    + "WebView — node dipakai tanpa auth saat browsing.");
            warnSocks.setTextSize(12);
            warnSocks.setTextColor(AMBER);
            warnSocks.setPadding(0, dp(4), 0, 0);
            card.addView(warnSocks);
        }

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.setMargins(0, dp(10), 0, 0);
        btnRow.setLayoutParams(brLp);
        final Button testBtn = smallButton("TES", GREEN);
        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                runSpeedTest(n, testBtn);
            }
        });
        btnRow.addView(testBtn);
        Button editBtn = smallButton("EDIT", GREEN);
        editBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showForm(n); }
        });
        btnRow.addView(editBtn);
        Button delBtn = smallButton("HAPUS", RED);
        delBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(n); }
        });
        btnRow.addView(delBtn);
        card.addView(btnRow);
        return card;
    }

    private void rebuildAssign() {
        assignContainer.removeAllViews();
        int total = MainActivity.getProfileCount(this);
        for (int i = 1; i <= total; i++) {
            assignContainer.addView(buildAssignRow(i));
            if (i < total) {
                View div = new View(this);
                div.setBackgroundColor(BORDER);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                dlp.setMargins(dp(8), dp(6), dp(8), dp(6));
                div.setLayoutParams(dlp);
                assignContainer.addView(div);
            }
        }
    }

    private LinearLayout buildAssignRow(final int profileId) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(MainActivity.getProfileName(this, profileId));
        name.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        name.setTextSize(14);
        name.setTextColor(TEXT);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        name.setLayoutParams(nameLp);
        row.addView(name);

        final ArrayList<String> options = new ArrayList<String>();
        options.add("Langsung (tanpa proxy)");
        for (int i = 0; i < nodes.size(); i++) {
            ProxyStore.Node n = nodes.get(i);
            options.add(n.label + " (" + ProxyStore.displayRegion(n) + " • "
                    + (ProxyStore.TYPE_SOCKS.equals(n.type) ? "SOCKS5" : "HTTP") + ")");
        }
        final Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, options) {
            @Override
            public android.view.View getView(int position, android.view.View convertView,
                    ViewGroup parent) {
                TextView v = (TextView) super.getView(position, convertView, parent);
                v.setTextColor(TEXT);
                v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                v.setTextSize(13);
                return v;
            }

            @Override
            public android.view.View getDropDownView(int position,
                    android.view.View convertView, ViewGroup parent) {
                TextView v = (TextView) super.getDropDownView(position, convertView, parent);
                v.setTextColor(TEXT);
                v.setBackgroundColor(CARD);
                v.setTypeface(Typeface.MONOSPACE);
                v.setTextSize(13);
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                dp(190), ViewGroup.LayoutParams.WRAP_CONTENT);
        spinner.setLayoutParams(spLp);
        String assigned = MainActivity.profilePrefs(this, profileId)
                .getString(MainActivity.KEY_PROXY_NODE, "");
        int sel = 0;
        if (assigned != null && !assigned.trim().isEmpty()) {
            for (int i = 0; i < nodes.size(); i++) {
                if (String.valueOf(nodes.get(i).id).equals(assigned.trim())) {
                    sel = i + 1;
                    break;
                }
            }
        }
        spinner.setSelection(sel, false);
        final boolean[] armed = {false};
        spinner.post(new Runnable() {
            @Override public void run() { armed[0] = true; }
        });
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view,
                    int position, long id) {
                if (!armed[0]) return;
                String nodeId = "";
                if (position > 0 && position - 1 < nodes.size()) {
                    nodeId = String.valueOf(nodes.get(position - 1).id);
                }
                MainActivity.profilePrefs(ProxyActivity.this, profileId)
                        .edit().putString(MainActivity.KEY_PROXY_NODE, nodeId)
                        .apply();
                if (!nodeId.isEmpty()) {
                    ProxyStore.TestResult r = tests.get(Long.valueOf(
                            Long.parseLong(nodeId)));
                    if (r != null && r.status == ProxyStore.TEST_FAILED) {
                        Toast.makeText(ProxyActivity.this,
                                "Node itu gagal tes terakhir — browsing profil ini "
                                + "tetap direct sampai tesnya OK",
                                Toast.LENGTH_LONG).show();
                    }
                }
                rebuildStatus();
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        row.addView(spinner);
        return row;
    }

    // ---------- Toggle global ----------

    private void onToggleGlobal() {
        boolean next = !isGlobalEnabled();
        if (next && !ProxyApply.isSupported()) {
            Toast.makeText(this,
                    "WebView HP ini tidak mendukung override proxy — "
                    + "proxy tidak bisa dinyalakan",
                    Toast.LENGTH_LONG).show();
            return;
        }
        MainActivity.settingsPrefs(this).edit()
                .putBoolean(MainActivity.KEY_PROXY_ENABLED, next).apply();
        toggleBtn.setEnabled(false);
        ProxyApply.applyGlobalState(this, new Runnable() {
            @Override public void run() {
                toggleBtn.setEnabled(true);
                rebuildStatus();
            }
        });
        rebuildStatus();
    }

    // ---------- Form tambah / edit ----------

    private LinearLayout buildFormCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(statCardBg());
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(14));
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText("NODE PROXY");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(14);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.08f);
        card.addView(title);

        etLabel = formField(card, "Label (mis. USA 1)", false);
        etRegion = formField(card, "Region (mis. USA — boleh kosong)", false);
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setPadding(0, dp(10), 0, 0);
        typeHttpBtn = typeButton("HTTP");
        typeHttpBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setFormType(ProxyStore.TYPE_HTTP); }
        });
        typeRow.addView(typeHttpBtn);
        typeSocksBtn = typeButton("SOCKS5");
        typeSocksBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { setFormType(ProxyStore.TYPE_SOCKS); }
        });
        typeRow.addView(typeSocksBtn);
        card.addView(typeRow);
        etHost = formField(card, "Host (mis. proxy.example.com — tanpa http://)", false);
        etPort = formField(card, "Port (mis. 8080)", true);
        etUser = formField(card, "Username (opsional)", false);
        etPass = formField(card, "Password (opsional)", false);
        etPass.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        formError = new TextView(this);
        formError.setTextSize(12);
        formError.setTextColor(RED);
        formError.setPadding(0, dp(8), 0, 0);
        formError.setVisibility(View.GONE);
        card.addView(formError);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(12), 0, 0);
        Button saveBtn = new Button(this);
        saveBtn.setText("SIMPAN");
        saveBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        saveBtn.setAllCaps(false);
        saveBtn.setTextSize(14);
        saveBtn.setTextColor(PRIMARY_BTN_TEXT);
        saveBtn.setBackground(primaryBtnBg());
        saveBtn.setMinHeight(0);
        saveBtn.setMinimumHeight(0);
        saveBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveLp.setMargins(0, 0, dp(8), 0);
        saveBtn.setLayoutParams(saveLp);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onSaveForm(); }
        });
        btnRow.addView(saveBtn);
        Button cancelBtn = new Button(this);
        cancelBtn.setText("BATAL");
        cancelBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        cancelBtn.setAllCaps(false);
        cancelBtn.setTextSize(14);
        cancelBtn.setTextColor(GREEN);
        cancelBtn.setBackground(outlineBtnBg(GREEN));
        cancelBtn.setMinHeight(0);
        cancelBtn.setMinimumHeight(0);
        cancelBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cancelBtn.setLayoutParams(cancelLp);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                formCard.setVisibility(View.GONE);
                editingId = -1;
            }
        });
        btnRow.addView(cancelBtn);
        card.addView(btnRow);
        return card;
    }

    private EditText formField(LinearLayout parent, String hint, boolean numeric) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTypeface(Typeface.MONOSPACE);
        et.setTextSize(14);
        et.setTextColor(TEXT);
        et.setHintTextColor(MUTED);
        et.setBackgroundColor(CARD2);
        int pad = dp(12);
        et.setPadding(pad, pad, pad, pad);
        if (numeric) {
            et.setInputType(InputType.TYPE_CLASS_NUMBER);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(10), 0, 0);
        et.setLayoutParams(lp);
        parent.addView(et);
        return et;
    }

    private Button typeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b.setLayoutParams(lp);
        return b;
    }

    private void setFormType(String type) {
        formType = type;
        refreshTypeButtons();
    }

    private void refreshTypeButtons() {
        boolean http = ProxyStore.TYPE_HTTP.equals(formType);
        typeHttpBtn.setTextColor(http ? PRIMARY_BTN_TEXT : GREEN);
        typeHttpBtn.setBackground(http ? primaryBtnBg() : outlineBtnBg(GREEN));
        typeSocksBtn.setTextColor(!http ? PRIMARY_BTN_TEXT : GREEN);
        typeSocksBtn.setBackground(!http ? primaryBtnBg() : outlineBtnBg(GREEN));
    }

    private void showForm(ProxyStore.Node n) {
        editingId = n == null ? -1 : n.id;
        etLabel.setText(n == null ? "" : n.label);
        etRegion.setText(n == null ? "" : n.region);
        etHost.setText(n == null ? "" : n.host);
        etPort.setText(n == null ? "" : String.valueOf(n.port));
        etUser.setText(n == null ? "" : n.user);
        etPass.setText(n == null ? "" : n.pass);
        formType = n == null ? ProxyStore.TYPE_HTTP : n.type;
        refreshTypeButtons();
        formError.setVisibility(View.GONE);
        formCard.setVisibility(View.VISIBLE);
    }

    private void onSaveForm() {
        String label = etLabel.getText().toString();
        String region = etRegion.getText().toString();
        String host = etHost.getText().toString();
        String portStr = etPort.getText().toString();
        String user = etUser.getText().toString();
        String pass = etPass.getText().toString();
        String err = ProxyStore.validateNode(label, region, formType,
                host, portStr, user, pass);
        if (err != null) {
            formError.setText(err);
            formError.setVisibility(View.VISIBLE);
            return;
        }
        int port = ProxyStore.parsePort(portStr);
        if (editingId < 0) {
            long id = System.currentTimeMillis();
            boolean clash = true;
            while (clash) {
                clash = false;
                for (int i = 0; i < nodes.size(); i++) {
                    if (nodes.get(i).id == id) { clash = true; id++; break; }
                }
            }
            nodes.add(new ProxyStore.Node(id, label.trim(), region.trim(),
                    formType, host.trim(), port, user, pass));
            Toast.makeText(this, "Node ditambah — jangan lupa tes dulu",
                    Toast.LENGTH_SHORT).show();
        } else {
            for (int i = 0; i < nodes.size(); i++) {
                if (nodes.get(i).id == editingId) {
                    ProxyStore.Node n = nodes.get(i);
                    n.label = label.trim();
                    n.region = region.trim();
                    n.type = formType;
                    n.host = host.trim();
                    n.port = port;
                    n.user = user;
                    n.pass = pass;
                    // Edit node = hasil tes lama tidak lagi berlaku.
                    tests.remove(Long.valueOf(n.id));
                    saveTests();
                    break;
                }
            }
            Toast.makeText(this, "Node diubah — tes lagi sebelum dipakai",
                    Toast.LENGTH_SHORT).show();
        }
        saveNodes();
        editingId = -1;
        formCard.setVisibility(View.GONE);
        rebuildAll();
    }

    // ---------- Hapus ----------

    private void confirmDelete(final ProxyStore.Node n) {
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Hapus node proxy?")
                .setMessage(n.label + " (" + ProxyStore.displayAddress(n) + ") "
                        + "akan dihapus. Profil yang memakai node ini kembali direct.")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        for (int i = 0; i < nodes.size(); i++) {
                            if (nodes.get(i).id == n.id) {
                                nodes.remove(i);
                                break;
                            }
                        }
                        tests.remove(Long.valueOf(n.id));
                        saveNodes();
                        saveTests();
                        // Profil yang menunjuk node ini -> Langsung.
                        String gone = String.valueOf(n.id);
                        for (int p = 1; p <= MainActivity.getProfileCount(
                                ProxyActivity.this); p++) {
                            StateStore pp =
                                    MainActivity.profilePrefs(ProxyActivity.this, p);
                            if (gone.equals(pp.getString(
                                    MainActivity.KEY_PROXY_NODE, ""))) {
                                pp.edit().remove(MainActivity.KEY_PROXY_NODE)
                                        .apply();
                            }
                        }
                        rebuildAll();
                        Toast.makeText(ProxyActivity.this, "Node dihapus",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .create();
        dlg.show();
        themeDialog(dlg);
    }

    // ---------- Tes kecepatan ----------

    /** Tes satu node di thread latar: GET https://muse.ai/ lewat node
     *  itu (timeout 8 detik). Respons HTTP apa pun = OK (proxy + TLS
     *  jalan, muse.ai menjawab); exception/timeout = GAGAL. ANONIM:
     *  HttpURLConnection tanpa cookie WebView — sesi login TIDAK
     *  PERNAH lewat node saat tes. Kredensial node dipakai HANYA di
     *  thread tes ini (Authenticator dipulihkan di finally). */
    private void runSpeedTest(final ProxyStore.Node n, final Button testBtn) {
        testBtn.setEnabled(false);
        testBtn.setText("MENGETES...");
        new Thread(new Runnable() {
            @Override public void run() {
                final long t0 = android.os.SystemClock.elapsedRealtime();
                int status = ProxyStore.TEST_FAILED;
                long ms = -1;
                HttpURLConnection conn = null;
                try {
                    final String u = n.user == null ? "" : n.user;
                    final String pw = n.pass == null ? "" : n.pass;
                    final String nodeHost = n.host == null ? "" : n.host.trim();
                    if (!u.isEmpty() || !pw.isEmpty()) {
                        // Authenticator HANYA menjawab tantangan auth dari
                        // host node ini (getRequestingHost dicek) — host
                        // lain mendapat null (perilaku default, tanpa
                        // kredensial). java.net.Authenticator tidak punya
                        // getDefault(), jadi "pulihkan" = setDefault(null)
                        // di finally: aplikasi tidak pernah memasang
                        // Authenticator lain, jadi null = keadaan semula.
                        Authenticator.setDefault(new Authenticator() {
                            @Override
                            protected PasswordAuthentication
                            getPasswordAuthentication() {
                                if (getRequestingHost() == null
                                        || !getRequestingHost()
                                        .equalsIgnoreCase(nodeHost)) {
                                    return null;
                                }
                                return new PasswordAuthentication(u,
                                        pw.toCharArray());
                            }
                        });
                    }
                    Proxy.Type pt = ProxyStore.TYPE_SOCKS.equals(n.type)
                            ? Proxy.Type.SOCKS : Proxy.Type.HTTP;
                    Proxy proxy = new Proxy(pt, new InetSocketAddress(
                            n.host.trim(), n.port));
                    conn = (HttpURLConnection) new URL("https://muse.ai/")
                            .openConnection(proxy);
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestMethod("GET");
                    conn.setInstanceFollowRedirects(false);
                    conn.setRequestProperty("User-Agent",
                            "MuseMulti-ProxyTest/3.6");
                    int code = conn.getResponseCode();
                    ms = android.os.SystemClock.elapsedRealtime() - t0;
                    // v3.19: 407/403/502 BUKAN OK — hanya 2xx/3xx.
                    if (code >= 200 && code < 400) {
                        status = ProxyStore.TEST_OK;
                    }
                } catch (Exception ignored) {
                    status = ProxyStore.TEST_FAILED;
                    ms = -1;
                } finally {
                    // Kembalikan ke "tanpa Authenticator" (keadaan semula
                    // aplikasi — lihat komentar di atas).
                    Authenticator.setDefault(null);
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Exception ignored) {}
                    }
                }
                final int fStatus = status;
                final long fMs = ms;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        tests.put(Long.valueOf(n.id),
                                new ProxyStore.TestResult(fStatus, fMs,
                                        System.currentTimeMillis()));
                        saveTests();
                        rebuildAll();
                        Toast.makeText(ProxyActivity.this,
                                fStatus == ProxyStore.TEST_OK
                                        ? "Tes OK — " + fMs + " ms"
                                        : "Tes GAGAL — node tidak bisa dipakai",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    // ---------- Tutorial buat proxy sendiri (v3.6) ----------

    /** Kartu lipat tutorial (isi dari ProxyTutorial.java). Judul
     *  diketuk untuk buka/tutup; link URL diketuk membuka browser.
     *  Rapi 390px: teks wrap, ukuran 12–13sp. */
    /**
     * v3.7 (permintaan Wily, 7 Des 2026 ~11:07 WIB): TATA LETAK
     * tutorial DIRAPIKAN supaya nyaman dibaca di HP 390px — pola kartu
     * lipat TETAP, ISI TIDAK DIUBAH, hanya tampilan:
     *  - Tiap bagian punya IKON SVG + WARNA sesuai konteks: HIJAU =
     *    daftar gratis / langkah aman (Cara 1), BIRU = langkah-langkah
     *    (Cara 2, Cara Tambah Node), AMBER = peringatan.
     *  - Judul bagian jelas (ikon chip 32dp + judul warna konteks),
     *    pemisah antar-bagian (garis + jarak 16dp) supaya tidak
     *    menumpuk.
     *  - Isi: tiap paragraf TextView sendiri, warna TEXT (bukan
     *    MUTED), jarak baris 4dp, jarak antar-paragraf 6dp.
     *  - Baris "• Jangan..." (dilarang/berisiko) = strip kiri MERAH
     *    + teks merah; "PENTING:..." = strip kiri AMBER + teks amber;
     *    baris perintah terminal = latar CARD2 (seperti kode).
     *  - Tautan: baris sendiri dengan ikon tautan + area ketuk lega.
     */
    private LinearLayout buildTutorialCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(statCardBg());
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView headerIcon = new ImageView(this);
        headerIcon.setImageResource(R.drawable.ic_proxy);
        headerIcon.setColorFilter(GREEN);
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(
                dp(24), dp(24));
        hiLp.setMargins(0, 0, dp(8), 0);
        headerIcon.setLayoutParams(hiLp);
        header.addView(headerIcon);
        TextView title = new TextView(this);
        title.setText(ProxyTutorial.TITLE);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(13);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleLp);
        header.addView(title);
        tutorialArrow = new TextView(this);
        tutorialArrow.setText("▸");
        tutorialArrow.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tutorialArrow.setTextSize(16);
        tutorialArrow.setTextColor(GREEN);
        tutorialArrow.setPadding(dp(8), 0, 0, 0);
        header.addView(tutorialArrow);
        header.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = tutorialContent.getVisibility()
                        != View.VISIBLE;
                tutorialContent.setVisibility(show
                        ? View.VISIBLE : View.GONE);
                tutorialArrow.setText(show ? "▾" : "▸");
            }
        });
        card.addView(header);

        tutorialContent = new LinearLayout(this);
        tutorialContent.setOrientation(LinearLayout.VERTICAL);
        tutorialContent.setVisibility(View.GONE);
        tutorialContent.setPadding(0, dp(10), 0, 0);
        ProxyTutorial.Section[] sections = ProxyTutorial.sections();
        for (int i = 0; i < sections.length; i++) {
            ProxyTutorial.Section s = sections[i];
            if (i > 0) {
                // Pemisah antar-bagian: garis + jarak lega (16dp).
                View div = new View(this);
                div.setBackgroundColor(BORDER);
                LinearLayout.LayoutParams divLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                divLp.setMargins(0, dp(4), 0, dp(16));
                div.setLayoutParams(divLp);
                tutorialContent.addView(div);
            }
            tutorialContent.addView(buildTutorialSectionHeader(s));
            // Isi: tiap paragraf TextView sendiri (tidak menumpuk).
            String[] paras = ProxyTutorial.paragraphs(s.body);
            for (int p = 0; p < paras.length; p++) {
                tutorialContent.addView(buildTutorialLine(paras[p]));
            }
            for (int j = 0; j < s.links.length; j++) {
                tutorialContent.addView(buildTutorialLinkRow(s.links[j]));
            }
        }
        card.addView(tutorialContent);
        return card;
    }

    /** Warna konteks bagian tutorial (lihat ProxyTutorial.kind). */
    private int tutorialKindColor(int kind) {
        if (kind == ProxyTutorial.KIND_FREE) return GREEN;
        if (kind == ProxyTutorial.KIND_WARNING) return AMBER;
        return BLUE; // KIND_STEPS
    }

    /** Ikon SVG konteks bagian tutorial. */
    private int tutorialKindIcon(ProxyTutorial.Section s) {
        if (s.kind == ProxyTutorial.KIND_FREE) return R.drawable.ic_check;
        if (s.kind == ProxyTutorial.KIND_WARNING) {
            return R.drawable.ic_warning;
        }
        if (s.title != null && s.title.contains("TAMBAH")) {
            return R.drawable.ic_plus;
        }
        return R.drawable.ic_desktop;
    }

    /** Baris judul bagian: chip ikon 32dp + judul warna konteks. */
    private LinearLayout buildTutorialSectionHeader(
            ProxyTutorial.Section s) {
        int color = tutorialKindColor(s.kind);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, 0, 0, dp(10));
        row.setLayoutParams(rowLp);

        ImageView chip = new ImageView(this);
        chip.setImageResource(tutorialKindIcon(s));
        chip.setColorFilter(color);
        chip.setPadding(dp(5), dp(5), dp(5), dp(5));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor((color & 0x00FFFFFF) | 0x26000000);
        chipBg.setStroke(dp(1), color);
        chipBg.setCornerRadius(dp(8));
        chip.setBackground(chipBg);
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                dp(32), dp(32));
        chipLp.setMargins(0, 0, dp(10), 0);
        chip.setLayoutParams(chipLp);
        row.addView(chip);

        TextView st = new TextView(this);
        st.setText(s.title);
        st.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        st.setTextSize(13);
        st.setTextColor(color);
        st.setLineSpacing(dp(2), 1f);
        st.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(st);
        return row;
    }

    /** Satu baris isi tutorial — gaya ikut klasifikasinya. */
    private View buildTutorialLine(String line) {
        int kind = ProxyTutorial.lineKind(line);
        if (kind == ProxyTutorial.LINE_COMMAND) {
            // Baris perintah terminal: latar CARD2 seperti kode.
            TextView cmd = new TextView(this);
            cmd.setText(line);
            cmd.setTypeface(Typeface.MONOSPACE);
            cmd.setTextSize(12);
            cmd.setTextColor(TEXT);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(CARD2);
            bg.setCornerRadius(dp(4));
            cmd.setBackground(bg);
            cmd.setPadding(dp(8), dp(6), dp(8), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(6));
            cmd.setLayoutParams(lp);
            return cmd;
        }
        if (kind == ProxyTutorial.LINE_FORBIDDEN
                || kind == ProxyTutorial.LINE_IMPORTANT) {
            // Dilarang (merah) / penting (amber): strip kiri warna +
            // teks warna konteks — langsung terlihat tanpa dibaca penuh.
            int color = kind == ProxyTutorial.LINE_FORBIDDEN
                    ? RED : AMBER;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            View strip = new View(this);
            strip.setBackgroundColor(color);
            LinearLayout.LayoutParams stripLp =
                    new LinearLayout.LayoutParams(dp(4),
                            ViewGroup.LayoutParams.MATCH_PARENT);
            strip.setLayoutParams(stripLp);
            row.addView(strip);
            TextView tv = new TextView(this);
            tv.setText(line);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(12);
            tv.setTextColor(color);
            tv.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tvLp.setMargins(dp(8), 0, 0, 0);
            tv.setLayoutParams(tvLp);
            row.addView(tv);
            LinearLayout.LayoutParams rowLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, 0, 0, dp(6));
            row.setLayoutParams(rowLp);
            return row;
        }
        // Normal: teks warna TEXT (terbaca), jarak baris lega.
        TextView tv = new TextView(this);
        tv.setText(line);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(12);
        tv.setTextColor(TEXT);
        tv.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        tv.setLayoutParams(lp);
        return tv;
    }

    /** Satu tautan: ikon tautan + URL, area ketuk lega (10dp). */
    private LinearLayout buildTutorialLinkRow(String url) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_link);
        ic.setColorFilter(GREEN);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                dp(16), dp(16));
        icLp.setMargins(0, 0, dp(8), 0);
        ic.setLayoutParams(icLp);
        row.addView(ic);
        TextView link = new TextView(this);
        link.setText(url);
        link.setTypeface(Typeface.MONOSPACE);
        link.setTextSize(12);
        link.setTextColor(GREEN);
        link.setLinkTextColor(GREEN);
        link.setAutoLinkMask(Linkify.WEB_URLS);
        link.setMovementMethod(LinkMovementMethod.getInstance());
        link.setPadding(0, dp(10), 0, dp(10));
        link.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(link);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, dp(2), 0, 0);
        row.setLayoutParams(rowLp);
        return row;
    }

    // ---------- Helper UI (gaya sama seperti MainActivity) ----------

    private android.graphics.drawable.Drawable icon(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(20), dp(20));
        return d;
    }

    private GradientDrawable statCardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), BORDER);
        d.setCornerRadius(dp(8));
        return d;
    }

    private GradientDrawable chipBg(boolean active) {
        GradientDrawable d = new GradientDrawable();
        if (active) {
            d.setColor((GREEN & 0x00FFFFFF) | 0x33000000);
            d.setStroke(dp(2), GREEN);
        } else {
            d.setColor(CARD2);
            d.setStroke(dp(1), BORDER);
        }
        d.setCornerRadius(dp(8));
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

    private Button smallButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(color);
        b.setBackground(outlineBtnBg(color));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (text.equals("TES")) lp.setMargins(0, 0, dp(8), 0);
        else if (text.equals("EDIT")) lp.setMargins(0, 0, dp(8), 0);
        b.setLayoutParams(lp);
        return b;
    }

    /** Samakan dialog dengan tema aplikasi (salinan pola
     *  MainActivity.themeDialog). */
    private void themeDialog(AlertDialog d) {
        if (d == null) return;
        try {
            if (d.getWindow() != null) {
                d.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(BG));
            }
            android.view.View decor = d.getWindow() != null
                    ? d.getWindow().getDecorView() : null;
            if (decor != null) recolorDialogText(decor);
            android.widget.Button pb = d.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pb != null) pb.setTextColor(GREEN);
            android.widget.Button nb = d.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (nb != null) nb.setTextColor(GREEN);
        } catch (Exception ignored) {
        }
    }

    private void recolorDialogText(android.view.View v) {
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(TEXT);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                recolorDialogText(g.getChildAt(i));
            }
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
