package com.wily.musemulti;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.system.Os;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Locale;

/**
 * MuseVpnService — VPN SISTEM (system-wide) v3.5 via VPNGate +
 * binary OpenVPN prebuilt.
 *
 * CARA KERJA (protokol management interface OpenVPN 2.x, sesuai
 * ics-openvpn schwabe/ics-openvpn v0.7.69 — OpenVPNThread +
 * OpenVpnManagementThread + VPNLaunchHelper + VpnProfile.getConfigFile;
 * kode ini ditulis ulang dari nol untuk aplikasi ini, BUKAN salinan
 * kode mereka):
 *  - Binary OpenVPN (`libovpnexec.so`, launcher kecil yang memuat
 *    `libopenvpn.so`) diambil prebuilt dari release resmi ics-openvpn
 *    v0.7.69 — TIDAK ADA compile native (tidak ada NDK di toolchain
 *    ini). Binary dikemas sebagai native lib APK (lib/arm64-v8a/
 *    dan lib/armeabi-v7a/), jadi diekstrak PackageManager ke
 *    nativeLibraryDir saat install — persis cara ics-openvpn sendiri
 *    menjalankannya di Android 9+ (API 28+).
 *  - Proses: `<binary> --config stdin`; config (VPNGate + baris
 *    management) ditulis ke stdin lalu ditutup (EOF).
 *  - Management interface: LocalServerSocket di
 *    `<cacheDir>/mgmtsocket` (namespace FILESYSTEM). Sesudah accept,
 *    kirim `version 3`. Pesan yang ditangani: HOLD (tunggu lalu
 *    `hold release` + `bytecount 3` + `state on`), NEED-OK (OPENTUN
 *    -> establish() TUN lalu kirim fd-nya via SCM_RIGHTS;
 *    PROTECTFD -> lindungi socket openvpn supaya tidak masuk tunnel;
 *    IFCONFIG/ROUTE/DNS/DNSDOMAIN/ROUTE6/IFCONFIG6 -> kumpulkan
 *    konfigurasi TUN; PERSIST_TUN_ACTION -> NOACTION/
 *    OPEN_BEFORE_CLOSE), PASSWORD 'Auth' -> jawab `vpn`/`vpn`,
 *    STATE (CONNECTED dst), BYTECOUNT, LOG (ekor log 15 baris).
 *  - TIDAK ADA refleksi di jalur utama: fd TUN dikirim lewat
 *    ParcelFileDescriptor.getFileDescriptor() (API publik), fd socket
 *    dilindungi lewat ParcelFileDescriptor.dup(fd).getFd() (API
 *    publik) + protect(int). Bila dup() tidak tersedia di runtime,
 *    fallback: catat peringatan dan lanjut (koneksi kemungkinan
 *    gagal -> failover).
 *  - Failover: kandidat diurutkan VpnGateApi (TCP dulu, score desc);
 *    tiap percobaan dibatasi 45 detik sampai CONNECTED; gagal ->
 *    tandai mati (VpnStore, TTL 1 jam) -> server berikut (maks 5).
 *    Semua gagal -> state FAILED + pesan jujur.
 *  - Failover CEPAT v3.6 (pelajaran dari verdict HP 7 Des 2026 —
 *    server top-score mati "No route to host" tapi diulang terus
 *    45 detik): (1) PRE-FLIGHT — sebelum OpenVPN dijalankan, TCP
 *    connect biasa ke IP:port server (timeout 3 detik); gagal =
 *    server dilewati tanpa menjalankan OpenVPN. (2) buildConfig
 *    menambah "connect-retry-max 1" (manual OpenVPN: default
 *    unlimited) supaya OpenVPN keluar sendiri begitu satu percobaan
 *    gagal, bukan mengulang server yang sama selamanya. (3)
 *    Deteksi kegagalan keras dari management interface (STATE
 *    RECONNECTING / LOG "No route to host", "Connection refused",
 *    "Network is unreachable", "connection failed") — percobaan
 *    dibatalkan dalam ~1 detik. Nomor percobaan (attemptIndex /
 *    attemptTotal) + catatan (attemptNote) dibaca VpnActivity
 *    supaya UI menampilkan "Server N/M" dan "Server 1 gagal, coba
 *    server 2…".
 *
 * KEJUJURAN / KEAMANAN:
 *  - VPN ini SYSTEM-WIDE (semua trafik HP lewat server VPN), BEDA
 *    dari Proxy v3.4 (hanya WebView aplikasi). Bila VPN aktif dan
 *    Proxy profil juga aktif, trafik WebView tetap lewat proxy dulu
 *    lalu lewat tunnel VPN (VPN lapis luar) — dijelaskan di UI.
 *  - TIDAK ADA server hardcode — daftar SELALU dari API VPNGate
 *    (cache filesDir bila offline). Server relawan: banyak mati/
 *    lemot, kecepatan tidak dijamin.
 *  - Sesi login TIDAK PERNAH diarahkan lewat server yang gagal konek:
 *    status CONNECTED hanya sesudah openvpn sendiri melaporkan
 *    STATE CONNECTED; sebelum itu trafik tetap direct.
 *  - Notifikasi foreground wajib (API 26+) selama VPN jalan, dengan
 *    tombol kembali ke halaman VPN.
 */
public class MuseVpnService extends VpnService {

    public static final int STATE_OFF = 0;
    public static final int STATE_CONNECTING = 1;
    public static final int STATE_CONNECTED = 2;
    public static final int STATE_FAILED = 3;

    public static final String ACTION_START =
            "com.wily.musemulti.START_VPN";
    public static final String ACTION_STOP =
            "com.wily.musemulti.STOP_VPN";
    public static final String EXTRA_COUNTRY = "country";
    public static final String EXTRA_HOST = "host";

    /** Timeout satu percobaan server sampai CONNECTED (ms). */
    public static final long CONNECT_TIMEOUT_MS = 45000;
    /** Maksimal server dicoba per koneksi (failover). */
    public static final int MAX_ATTEMPTS = 5;

    // --- State statis (dibaca VpnActivity via polling 1 detik) ---
    public static volatile int state = STATE_OFF;
    public static volatile String stateText = "Mati";
    public static volatile String currentHost = "";
    public static volatile String currentCountry = "";
    public static volatile String currentIp = "";
    public static volatile String remoteIp = "";
    public static volatile long connectedSince = 0;
    public static volatile long bytesIn = 0;
    public static volatile long bytesOut = 0;
    public static volatile String lastError = "";
    /** Ekor log openvpn (maks 15 baris, dipisah \n) — format LAMA
     *  (teks polos, dipakai tes lama + kompatibilitas). */
    public static volatile String logTail = "";
    /** Log terminal TERSTRUKTUR v3.15 (VpnLog.Entry: level + jam +
     *  teks, maks VpnLog.MAX_LINES) — sumber render terminal
     *  hacker di VpnActivity. Diakses sinkron pada kelas ini;
     *  VpnActivity memakai getLogSnapshot(). logTail di atas
     *  diturunkan dari daftar ini (15 baris terakhir, teks polos)
     *  supaya kode lama tetap jalan. */
    public static final ArrayList<VpnLog.Entry> logLines =
            new ArrayList<VpnLog.Entry>();
    /** Sumber daftar server terakhir ("API"/"cache"/"cadangan"/
     *  "gagal") — dipakai log + label sumber di UI. */
    public static volatile String lastListSource = "";
    /** Percobaan failover berjalan (v3.6, 1-based; 0 = belum ada). */
    public static volatile int attemptIndex = 0;
    /** Jumlah kandidat failover untuk koneksi ini (v3.6). */
    public static volatile int attemptTotal = 0;
    /** Catatan percobaan terakhir untuk UI (v3.6), mis. "Server 1
     *  gagal (tidak terjangkau) — coba server 2…". */
    public static volatile String attemptNote = "";

    private static final String CHANNEL_ID = "muse_vpn";
    private static final int NOTIF_ID = 1;

    private volatile boolean stopRequested = false;
    private volatile boolean workerRunning = false;
    private Thread workerThread;
    /** Kegagalan keras terdeteksi dari management interface (v3.6)
     *  — percobaan berjalan dibatalkan segera, bukan menunggu
     *  timeout 45 detik. */
    private volatile boolean hardFailSeen = false;

    private Process openvpnProcess;
    private ParcelFileDescriptor tunPfd;
    private LocalServerSocket mgmtServer;
    private LocalSocket mgmtSocket;
    private volatile boolean mgmtRunning = false;
    private final LinkedList<java.io.FileDescriptor> fdList =
            new LinkedList<java.io.FileDescriptor>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Konfigurasi TUN yang dikumpulkan dari NEED (sebelum OPENTUN).
    private String tunLocalIp;
    private int tunPrefix = 32;
    private String tunLocalIpv6;
    private int tunMtu = 1500;
    private final ArrayList<String> tunDns = new ArrayList<String>();
    private final ArrayList<String> tunSearch = new ArrayList<String>();
    private final ArrayList<Route> tunRoutes = new ArrayList<Route>();
    private final ArrayList<Route> tunRoutes6 = new ArrayList<Route>();
    private String tunConfigSnapshot = "";
    private String lastTunConfigSnapshot = "";

    private static final class Route {
        final String network;
        final int prefix;
        Route(String network, int prefix) {
            this.network = network;
            this.prefix = prefix;
        }
    }

    /** True bila HP ini punya ABI yang binary-nya dikemas
     *  (arm64-v8a / armeabi-v7a). */
    public static boolean isAbiSupported() {
        try {
            for (String abi : Build.SUPPORTED_ABIS) {
                if ("arm64-v8a".equals(abi)
                        || "armeabi-v7a".equals(abi)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** Path binary launcher OpenVPN di nativeLibraryDir ("" bila
     *  tidak ada / tidak bisa dieksekusi). */
    public static String nativeBinaryPath(Context ctx) {
        try {
            File f = new File(ctx.getApplicationInfo().nativeLibraryDir,
                    "libovpnexec.so");
            if (f.exists() && f.canExecute()) return f.getAbsolutePath();
        } catch (Exception ignored) {
        }
        return "";
    }

    /** Mulai VPN (dipanggil VpnActivity sesudah izin sistem OK). */
    public static void startVpn(Context ctx, String country,
            String host) {
        Intent i = new Intent(ctx, MuseVpnService.class);
        i.setAction(ACTION_START);
        i.putExtra(EXTRA_COUNTRY, country == null ? "US" : country);
        i.putExtra(EXTRA_HOST, host == null ? "" : host);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    /** Putuskan VPN. */
    public static void stopVpn(Context ctx) {
        Intent i = new Intent(ctx, MuseVpnService.class);
        i.setAction(ACTION_STOP);
        ctx.startService(i);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            requestStop();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(action)) return START_NOT_STICKY;
        if (workerRunning) return START_STICKY;
        final String country = intent.getStringExtra(EXTRA_COUNTRY);
        final String host = intent.getStringExtra(EXTRA_HOST);
        stopRequested = false;
        startForeground(NOTIF_ID, buildNotification(
                "Menghubungkan VPN…"));
        workerRunning = true;
        workerThread = new Thread(new Runnable() {
            @Override public void run() {
                connectLoop(country == null ? "US" : country,
                        host == null ? "" : host);
            }
        }, "MuseVpnWorker");
        workerThread.start();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        requestStop();
        super.onDestroy();
    }

    @Override
    public void onRevoke() {
        // Sistem mencabut VPN (VPN lain mengambil alih / dimatikan
        // dari Pengaturan) — bersihkan seperti stop biasa.
        lastError = "VPN dicabut sistem (VPN lain / Pengaturan).";
        appendLog(VpnLog.ERROR, lastError);
        requestStop();
        super.onRevoke();
    }

    private void requestStop() {
        if (state == STATE_CONNECTED || state == STATE_CONNECTING) {
            appendLog(VpnLog.WARN, "VPN diputuskan.");
        }
        stopRequested = true;
        try {
            if (mgmtSocket != null) mgmtSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (mgmtServer != null) mgmtServer.close();
        } catch (Exception ignored) {
        }
        try {
            if (openvpnProcess != null) openvpnProcess.destroy();
        } catch (Exception ignored) {
        }
        closeTun();
        setState(STATE_OFF, "Mati");
        currentHost = "";
        currentCountry = "";
        currentIp = "";
        remoteIp = "";
        connectedSince = 0;
        try {
            stopForeground(true);
        } catch (Exception ignored) {
        }
        try {
            stopSelf();
        } catch (Exception ignored) {
        }
    }

    private void closeTun() {
        try {
            if (tunPfd != null) tunPfd.close();
        } catch (Exception ignored) {
        }
        tunPfd = null;
    }

    private void setState(int s, String text) {
        state = s;
        stateText = text;
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIF_ID, buildNotification(text));
            }
        } catch (Exception ignored) {
        }
    }

    private void appendLog(String line) {
        if (line == null) return;
        String t = line.trim();
        if (t.isEmpty()) return;
        appendLog(VpnLog.classify(t), t);
    }

    /** Tambah satu baris terminal dengan level eksplisit (v3.15).
     *  Level dari kejadian NYATA (bukan tebakan): OK hanya bila
     *  OpenVPN melaporkan CONNECTED, ERROR hanya bila ada alasan
     *  gagal yang benar. Baris disimpan ke logLines (maks 200),
     *  logTail diturunkan (15 terakhir, teks polos), dan simpanan
     *  sesi ditulis ke filesDir (best effort). */
    private void appendLog(int level, String text) {
        if (text == null) return;
        String t = text.trim();
        if (t.isEmpty()) return;
        synchronized (MuseVpnService.class) {
            logLines.add(VpnLog.entry(level, t));
            java.util.ArrayList<VpnLog.Entry> trimmed =
                    VpnLog.trim(logLines);
            logLines.clear();
            logLines.addAll(trimmed);
            StringBuilder sb = new StringBuilder();
            int start = logLines.size() > 15
                    ? logLines.size() - 15 : 0;
            for (int i = start; i < logLines.size(); i++) {
                if (sb.length() > 0) sb.append("\n");
                sb.append(VpnLog.formatPlain(logLines.get(i)));
            }
            logTail = sb.toString();
        }
        try {
            VpnStore.saveLog(this, logLines);
        } catch (Exception ignored) {
        }
    }

    /** Salinan logLines (aman dibaca dari UI thread). */
    public static ArrayList<VpnLog.Entry> getLogSnapshot() {
        synchronized (MuseVpnService.class) {
            return new ArrayList<VpnLog.Entry>(logLines);
        }
    }

    /** Kosongkan log terminal (tombol BERSIHKAN di VpnActivity). */
    public static void clearLogLines() {
        synchronized (MuseVpnService.class) {
            logLines.clear();
            logTail = "";
        }
    }

    private Notification buildNotification(String text) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                NotificationManager nm = (NotificationManager)
                        getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && nm.getNotificationChannel(CHANNEL_ID)
                        == null) {
                    NotificationChannel ch = new NotificationChannel(
                            CHANNEL_ID, "VPN Muse Multi",
                            NotificationManager.IMPORTANCE_LOW);
                    ch.setDescription("Status koneksi VPN Muse Multi");
                    nm.createNotificationChannel(ch);
                }
            } catch (Exception ignored) {
            }
        }
        Intent open = new Intent(this, VpnActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, open, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(R.drawable.ic_vpn);
        b.setContentTitle("Muse Multi VPN");
        b.setContentText(text);
        b.setContentIntent(pi);
        b.setOngoing(state == STATE_CONNECTED
                || state == STATE_CONNECTING);
        return b.build();
    }

    // ---------- Loop koneksi + failover ----------

    private void connectLoop(String country, String selectedHost) {
        setState(STATE_CONNECTING, "Memuat daftar server…");
        appendLog(VpnLog.STEP, "Memuat daftar server VPNGate…");
        currentCountry = country;
        java.util.ArrayList<VpnGateApi.Server> servers = loadServers();
        if (servers == null || servers.isEmpty()) {
            appendLog(VpnLog.ERROR,
                    "Daftar server tidak bisa dimuat (API + cache + "
                    + "cadangan gagal).");
            fail("Tidak bisa memuat daftar server VPNGate. "
                    + "Periksa internet, lalu coba lagi.");
            finishWorker();
            return;
        }
        appendLog(VpnLog.OK, "Daftar dimuat: " + servers.size()
                + " server, "
                + VpnGateApi.countries(servers).size()
                + " negara (sumber: " + lastListSource + ").");
        java.util.Set<String> dead = VpnStore.getDeadHosts(this);
        java.util.ArrayList<VpnGateApi.Server> candidates =
                VpnGateApi.pickFailoverCandidates(servers, country,
                        selectedHost, dead, MAX_ATTEMPTS);
        if (candidates.isEmpty()) {
            appendLog(VpnLog.ERROR, "Tidak ada server sehat di "
                    + country + " saat ini.");
            fail("Tidak ada server sehat di negara " + country
                    + " saat ini. Coba negara lain.");
            finishWorker();
            return;
        }
        appendLog(VpnLog.INFO, "Negara " + country + " — "
                + candidates.size() + " kandidat failover.");
        attemptTotal = candidates.size();
        attemptIndex = 0;
        attemptNote = "";
        for (int ci = 0; ci < candidates.size(); ci++) {
            VpnGateApi.Server s = candidates.get(ci);
            if (stopRequested) break;
            attemptIndex = ci + 1;
            currentHost = s.hostName;
            VpnStore.setLastServer(this, s.hostName);
            // v3.6 PRE-FLIGHT: TCP connect biasa ke IP:port server
            // (timeout 3 detik) SEBELUM OpenVPN dijalankan. Server
            // mati ("No route to host" di verdict HP 7 Des 2026)
            // dilewati dalam hitungan detik, bukan 45 detik.
            // Server UDP tidak bisa dites begini (tanpa handshake)
            // — pre-flight dilewati, mengandalkan timeout percobaan.
            if (s.tcp) {
                int port = VpnGateApi.parseRemotePort(s.configText);
                if (port > 0 && !VpnGateApi.isReachable(s.ip, port,
                        VpnGateApi.PREFLIGHT_TIMEOUT_MS)) {
                    String note = "Server " + attemptIndex + "/"
                            + attemptTotal + " " + s.hostName
                            + " tidak terjangkau (" + s.ip + ":"
                            + port + ") — coba server berikut…";
                    attemptNote = note;
                    appendLog(VpnLog.ERROR, "Pre-flight: " + note);
                    VpnStore.markDead(this, s.hostName);
                    setState(STATE_CONNECTING, note);
                    continue;
                }
                appendLog(VpnLog.OK, "Pre-flight OK: " + s.ip + ":"
                        + port + " menjawab.");
            }
            setState(STATE_CONNECTING,
                    "Menghubungkan ke " + s.hostName + " (" + country
                            + ")…");
            appendLog(VpnLog.STEP, "Percobaan " + attemptIndex + "/"
                    + attemptTotal + ": " + s.hostName + " (" + s.ip
                    + ", " + country + ")…");
            boolean ok = connectAttempt(s);
            if (ok) {
                // Terhubung — pantau sampai stop / proses mati.
                monitorConnected();
                if (stopRequested) break;
                // Proses mati sendiri -> failover ke server berikut.
                appendLog(VpnLog.WARN,
                        "OpenVPN berhenti sendiri — failover.");
                attemptNote = "Server " + attemptIndex + "/"
                        + attemptTotal + " putus sendiri — coba server "
                        + "berikut…";
                VpnStore.markDead(this, s.hostName);
                closeTun();
                continue;
            }
            attemptNote = "Server " + attemptIndex + "/"
                    + attemptTotal + " " + s.hostName
                    + " gagal — coba server berikut…";
            VpnStore.markDead(this, s.hostName);
            closeTun();
        }
        if (!stopRequested) {
            fail("Semua server gagal. Coba negara lain atau coba "
                    + "lagi nanti.");
        }
        finishWorker();
    }

    private void fail(String msg) {
        lastError = msg;
        appendLog(VpnLog.ERROR, msg);
        setState(STATE_FAILED, msg);
    }

    private void finishWorker() {
        workerRunning = false;
        if (!stopRequested && state != STATE_CONNECTED) {
            // Biarkan notifikasi gagal terlihat; service berhenti
            // sendiri sesudah ini (tidak ada lagi yang jalan).
            try {
                stopForeground(false);
            } catch (Exception ignored) {
            }
            try {
                stopSelf();
            } catch (Exception ignored) {
            }
        }
    }

    /** Pantau proses yang sudah CONNECTED sampai stop / mati. */
    private void monitorConnected() {
        while (!stopRequested) {
            try {
                if (openvpnProcess == null) return;
                openvpnProcess.exitValue();
                return; // proses sudah keluar
            } catch (IllegalThreadStateException e) {
                // Masih jalan — tunggu.
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException ignored) {
                return;
            }
        }
    }

    /** Muat daftar server: cache dulu, bila kosong fetch API, bila
     *  gagal pakai daftar cadangan bundled. lastListSource mencatat
     *  sumbernya ("cache"/"API"/"cadangan"/"gagal") untuk log + UI. */
    private java.util.ArrayList<VpnGateApi.Server> loadServers() {
        String cached = VpnStore.loadCache(this);
        java.util.ArrayList<VpnGateApi.Server> list =
                VpnGateApi.parseCsv(cached);
        if (!list.isEmpty()) {
            lastListSource = "cache";
            return list;
        }
        // Cache kosong/rusak — fetch API (60 detik, di thread worker).
        String csv = fetchApiCsv();
        if (csv != null && !csv.isEmpty()) {
            VpnStore.saveCache(this, csv);
            lastListSource = "API";
            return VpnGateApi.parseCsv(csv);
        }
        // API gagal — daftar cadangan bundled (potret 7 Des 2026,
        // bisa basi; UI menandainya).
        String fb = VpnStore.loadFallbackAsset(this);
        java.util.ArrayList<VpnGateApi.Server> fbList =
                VpnGateApi.parseCsv(fb);
        if (!fbList.isEmpty()) {
            lastListSource = "cadangan";
            return fbList;
        }
        lastListSource = "gagal";
        return list;
    }

    private String fetchApiCsv() {
        HttpURLConnection c = null;
        try {
            URL url = new URL(VpnGateApi.API_URL);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(30000);
            c.setReadTimeout(60000);
            c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) MuseMulti/3.6");
            c.setInstanceFollowRedirects(true);
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, "UTF-8"));
                if (sb.length() > 4 * 1024 * 1024) break;
            }
            return sb.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---------- Satu percobaan koneksi ----------
    // v3.6: hardFailSeen direset di awal; bila management interface
    // melaporkan kegagalan keras (RECONNECTING / "No route to host"
    // dst), percobaan dibatalkan segera — tidak menunggu timeout
    // 45 detik.

    private boolean connectAttempt(VpnGateApi.Server server) {
        resetTunConfig();
        hardFailSeen = false;
        String binary = nativeBinaryPath(this);
        if (binary.isEmpty()) {
            lastError = "Binary OpenVPN tidak ada di HP ini "
                    + "(butuh prosesor arm64 / ARM 32-bit).";
            appendLog(VpnLog.ERROR, lastError);
            return false;
        }
        String mgmtPath = getCacheDir().getAbsolutePath()
                + "/mgmtsocket";
        String config = VpnGateApi.buildConfig(server, mgmtPath);
        if (config.isEmpty()) {
            lastError = "Config server rusak (base64 tidak bisa dibaca).";
            appendLog(VpnLog.ERROR, lastError);
            return false;
        }
        appendLog(VpnLog.STEP, "Menjalankan OpenVPN → "
                + server.hostName + " (" + server.ip + ")…");
        // Socket management: hapus file basi, bind, listen.
        try {
            File stale = new File(mgmtPath);
            if (stale.exists()) stale.delete();
            LocalSocket ls = new LocalSocket();
            ls.bind(new LocalSocketAddress(mgmtPath,
                    LocalSocketAddress.Namespace.FILESYSTEM));
            mgmtServer = new LocalServerSocket(ls.getFileDescriptor());
        } catch (Exception e) {
            lastError = "Gagal membuka socket management: "
                    + e.getMessage();
            return false;
        }
        // Jalankan binary openvpn.
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    binary, "--config", "stdin");
            pb.environment().put("LD_LIBRARY_PATH",
                    getApplicationInfo().nativeLibraryDir);
            pb.environment().put("TMPDIR",
                    getCacheDir().getAbsolutePath());
            pb.redirectErrorStream(true);
            openvpnProcess = pb.start();
        } catch (Exception e) {
            lastError = "Gagal menjalankan OpenVPN: " + e.getMessage();
            return false;
        }
        // Tulis config ke stdin, lalu tutup (EOF).
        try {
            OutputStream out = openvpnProcess.getOutputStream();
            OutputStreamWriter w = new OutputStreamWriter(out, "UTF-8");
            w.write(config);
            w.flush();
            w.close();
        } catch (Exception e) {
            lastError = "Gagal menulis config: " + e.getMessage();
            destroyProcess();
            return false;
        }
        // Baca stdout proses (log startup) di thread sendiri.
        startProcessLogReader();
        // Thread management interface.
        mgmtRunning = true;
        Thread mt = new Thread(mgmtRunnable, "MuseVpnMgmt");
        mt.start();
        // Tunggu CONNECTED / proses keluar / timeout / kegagalan
        // keras (v3.6: batal cepat, bukan 45 detik).
        long deadline = System.currentTimeMillis() + CONNECT_TIMEOUT_MS;
        while (!stopRequested
                && System.currentTimeMillis() < deadline) {
            if (state == STATE_CONNECTED) return true;
            if (hardFailSeen) {
                lastError = "Server gagal konek (jaringan menolak) "
                        + "— pindah ke server berikut.";
                destroyProcess();
                return false;
            }
            try {
                openvpnProcess.exitValue();
                lastError = "OpenVPN berhenti sebelum terhubung. "
                        + "Lihat log di bawah.";
                return false;
            } catch (IllegalThreadStateException ignored) {
                // Masih jalan.
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException ignored) {
                return false;
            }
        }
        if (state == STATE_CONNECTED) return true;
        lastError = "Timeout 45 detik — server tidak menjawab.";
        destroyProcess();
        return false;
    }

    private void destroyProcess() {
        mgmtRunning = false;
        try {
            if (mgmtSocket != null) mgmtSocket.close();
        } catch (Exception ignored) {
        }
        try {
            if (mgmtServer != null) mgmtServer.close();
        } catch (Exception ignored) {
        }
        try {
            if (openvpnProcess != null) openvpnProcess.destroy();
        } catch (Exception ignored) {
        }
        openvpnProcess = null;
    }

    private void startProcessLogReader() {
        final Process p = openvpnProcess;
        if (p == null) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    InputStream in = p.getInputStream();
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        String chunk = new String(buf, 0, n, "UTF-8");
                        for (String line : chunk.split("\n")) {
                            String t = line.trim();
                            if (!t.isEmpty()) appendLog("P: " + t);
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }, "MuseVpnProcLog").start();
    }

    // ---------- Management interface ----------

    private final Runnable mgmtRunnable = new Runnable() {
        @Override public void run() {
            try {
                mgmtSocket = mgmtServer.accept();
                try {
                    mgmtServer.close();
                } catch (Exception ignored) {
                }
                mgmtCommand("version 3\n");
                InputStream in = mgmtSocket.getInputStream();
                byte[] buffer = new byte[2048];
                String pending = "";
                while (mgmtRunning && !stopRequested) {
                    int n = in.read(buffer);
                    if (n < 0) return;
                    try {
                        java.io.FileDescriptor[] fds =
                                mgmtSocket.getAncillaryFileDescriptors();
                        if (fds != null) {
                            for (java.io.FileDescriptor fd : fds) {
                                if (fd != null) fdList.add(fd);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    pending += new String(buffer, 0, n, "UTF-8");
                    int idx;
                    while ((idx = pending.indexOf('\n')) >= 0) {
                        String line = pending.substring(0, idx).trim();
                        pending = pending.substring(idx + 1);
                        if (!line.isEmpty()) processMgmtLine(line);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    };

    private boolean mgmtCommand(String cmd) {
        try {
            if (mgmtSocket != null
                    && mgmtSocket.getOutputStream() != null) {
                mgmtSocket.getOutputStream().write(cmd.getBytes("UTF-8"));
                mgmtSocket.getOutputStream().flush();
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void processMgmtLine(String line) {
        if (!line.startsWith(">") || !line.contains(":")) return;
        String[] parts = line.split(":", 2);
        String cmd = parts[0].substring(1);
        String arg = parts.length > 1 ? parts[1] : "";
        if ("INFO".equals(cmd)) return;
        if ("HOLD".equals(cmd)) {
            handleHold(arg);
            return;
        }
        if ("NEED-OK".equals(cmd)) {
            processNeedCommand(arg);
            return;
        }
        if ("BYTECOUNT".equals(cmd)) {
            int comma = arg.indexOf(',');
            if (comma > 0) {
                try {
                    bytesIn = Long.parseLong(arg.substring(0, comma));
                    bytesOut = Long.parseLong(
                            arg.substring(comma + 1));
                } catch (NumberFormatException ignored) {
                }
            }
            return;
        }
        if ("STATE".equals(cmd)) {
            String[] sp = arg.split(",");
            if (sp.length >= 2) {
                String name = sp[1].trim();
                if ("CONNECTED".equals(name)) {
                    if (sp.length >= 4) remoteIp = sp[3].trim();
                    if (sp.length >= 5) currentIp = sp[4].trim();
                    connectedSince = System.currentTimeMillis();
                    appendLog(VpnLog.OK, "TERHUBUNG — IP keluar "
                            + remoteIp + " • IP lokal " + currentIp
                            + " • " + currentCountry);
                    setState(STATE_CONNECTED,
                            "Terhubung — " + currentHost);
                } else {
                    // v3.6: RECONNECTING = satu percobaan gagal dan
                    // OpenVPN mau mengulang server yang SAMA — jangan
                    // tunggu: batalkan percobaan ini, failover ke
                    // server berikut.
                    if ("RECONNECTING".equals(name)) {
                        hardFailSeen = true;
                    }
                    appendLog(VpnLog.classifyState(name),
                            "OpenVPN: " + name);
                    setState(STATE_CONNECTING, "OpenVPN: " + name);
                }
            }
            return;
        }
        if ("LOG".equals(cmd)) {
            // Format: timestamp,flag,pesan
            String[] sp = arg.split(",", 3);
            String msg = sp.length >= 3 ? sp[2] : arg;
            appendLog(msg);
            if (msg.contains("Exiting due to fatal error")) {
                lastError = msg;
            }
            // v3.6: kegagalan jaringan keras — batalkan percobaan
            // ini segera (failover), bukan menunggu timeout.
            if (isHardFailureMessage(msg)) {
                hardFailSeen = true;
            }
            return;
        }
        if ("PASSWORD".equals(cmd)) {
            processPwCommand(arg);
            return;
        }
        // PROXY / PK_SIGN / INFOMSG / ACC: diabaikan.
    }

    /** True bila pesan log OpenVPN menandakan kegagalan jaringan
     *  keras (server mati / diblokir) — v3.6. Dipakai processMgmtLine
     *  untuk membatalkan percobaan segera. Murni (tanpa Android)
     *  supaya bisa dites standalone. */
    public static boolean isHardFailureMessage(String msg) {
        if (msg == null) return false;
        String m = msg.toLowerCase(java.util.Locale.US);
        return m.contains("no route to host")
                || m.contains("connection refused")
                || m.contains("network is unreachable")
                || m.contains("connection failed")
                || m.contains("connection timed out")
                || m.contains("connection reset");
    }

    private boolean waitingForRelease = false;
    private long lastHoldRelease = 0;

    private void handleHold(String arg) {
        waitingForRelease = true;
        int waitSec = 0;
        try {
            int lastColon = arg.lastIndexOf(':');
            if (lastColon >= 0) {
                waitSec = Integer.parseInt(
                        arg.substring(lastColon + 1).trim());
            }
        } catch (NumberFormatException ignored) {
        }
        if (waitSec < 0) waitSec = 0;
        if (waitSec > 30) waitSec = 30;
        final int wait = waitSec;
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() {
                releaseHoldCmd();
            }
        }, wait * 1000L);
    }

    private void releaseHoldCmd() {
        if (!waitingForRelease) return;
        long now = System.currentTimeMillis();
        if (now - lastHoldRelease < 5000) {
            try {
                Thread.sleep(3000);
            } catch (InterruptedException ignored) {
            }
        }
        waitingForRelease = false;
        lastHoldRelease = System.currentTimeMillis();
        mgmtCommand("hold release\n");
        mgmtCommand("bytecount 3\n");
        mgmtCommand("state on\n");
    }

    private void processPwCommand(String arg) {
        if (arg.startsWith("Verification Failed")) {
            lastError = "Auth gagal — server menolak vpn/vpn.";
            setState(STATE_CONNECTING, "Auth gagal");
            return;
        }
        int p1 = arg.indexOf('\'');
        int p2 = p1 >= 0 ? arg.indexOf('\'', p1 + 1) : -1;
        if (p1 < 0 || p2 < 0) return;
        String needed = arg.substring(p1 + 1, p2);
        if (!"Auth".equals(needed)) return;
        mgmtCommand("username 'Auth' " + VpnGateApi.VPN_USER + "\n");
        mgmtCommand("password 'Auth' " + VpnGateApi.VPN_PASS + "\n");
    }

    private void processNeedCommand(String arg) {
        int p1 = arg.indexOf('\'');
        int p2 = p1 >= 0 ? arg.indexOf('\'', p1 + 1) : -1;
        if (p1 < 0 || p2 < 0) return;
        String needed = arg.substring(p1 + 1, p2);
        String extra = "";
        // Sisa sesudah kutip penutup + ':' — kutip di sekeliling
        // extra (bila ada) dibuang supaya format apapun jalan.
        int rest = arg.indexOf(':', p2 + 1);
        if (rest >= 0) extra = stripQuotes(arg.substring(rest + 1).trim());
        String status = "ok";
        if ("PROTECTFD".equals(needed)) {
            java.io.FileDescriptor fd = fdList.pollFirst();
            protectFd(fd);
        } else if ("DNSSERVER".equals(needed)
                || "DNS6SERVER".equals(needed)) {
            addDns(extra);
        } else if ("DNSDOMAIN".equals(needed)) {
            addSearchDomain(extra);
        } else if ("ROUTE".equals(needed)) {
            String[] rp = extra.split(" ");
            if (rp.length >= 3) {
                addRoute(stripQuotes(rp[0]), stripQuotes(rp[1]),
                        rp.length >= 5 ? stripQuotes(rp[4]) : null);
            }
        } else if ("ROUTE6".equals(needed)) {
            String[] rp = extra.split(" ");
            if (rp.length >= 1) addRoute6(stripQuotes(rp[0]));
        } else if ("IFCONFIG".equals(needed)) {
            String[] ip = extra.split(" ");
            if (ip.length >= 4) {
                try {
                    int mtu = Integer.parseInt(stripQuotes(ip[2]));
                    setLocalIp(stripQuotes(ip[0]), stripQuotes(ip[1]),
                            mtu, stripQuotes(ip[3]));
                } catch (NumberFormatException ignored) {
                }
            }
        } else if ("IFCONFIG6".equals(needed)) {
            String[] ip = extra.split(" ");
            if (ip.length >= 2) {
                try {
                    tunMtu = Integer.parseInt(stripQuotes(ip[1]));
                } catch (NumberFormatException ignored) {
                }
                tunLocalIpv6 = stripQuotes(ip[0]);
            }
        } else if ("PERSIST_TUN_ACTION".equals(needed)) {
            status = tunConfigSnapshot().equals(lastTunConfigSnapshot)
                    ? "NOACTION" : "OPEN_BEFORE_CLOSE";
        } else if ("OPENTUN".equals(needed)) {
            if (sendTunFd()) return;
            status = "cancel";
        } else if ("HTTPPROXY".equals(needed)) {
            // Tidak dipakai (config VPNGate tidak memakai http-proxy).
        } else {
            appendLog("NEED tidak dikenal: " + needed);
        }
        mgmtCommand("needok '" + needed + "' " + status + "\n");
    }

    private static String stripQuotes(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.length() >= 2 && t.startsWith("'") && t.endsWith("'")) {
            return t.substring(1, t.length() - 1);
        }
        return t;
    }

    private void protectFd(java.io.FileDescriptor fd) {
        if (fd == null) return;
        try {
            ParcelFileDescriptor dup = ParcelFileDescriptor.dup(fd);
            try {
                int fdInt = dup.getFd();
                boolean ok = protect(fdInt);
                if (!ok) appendLog("protect() socket gagal.");
            } finally {
                dup.close();
            }
            try {
                Os.close(fd);
            } catch (Exception ignored) {
            }
        } catch (Exception e) {
            appendLog("protect fd gagal: " + e.getMessage());
        }
    }

    // ---------- Konfigurasi TUN ----------

    private void resetTunConfig() {
        tunLocalIp = null;
        tunPrefix = 32;
        tunLocalIpv6 = null;
        tunMtu = 1500;
        tunDns.clear();
        tunSearch.clear();
        tunRoutes.clear();
        tunRoutes6.clear();
        tunConfigSnapshot = "";
        fdList.clear();
    }

    private void addDns(String dns) {
        if (dns == null) return;
        String d = dns.trim();
        if (!d.isEmpty() && !tunDns.contains(d)) tunDns.add(d);
    }

    private void addSearchDomain(String domain) {
        if (domain == null) return;
        String d = domain.trim();
        if (!d.isEmpty() && !tunSearch.contains(d)) tunSearch.add(d);
    }

    /** Rute IPv4: network + netmask -> prefix. Multicast dilewati
     *  (seperti ics-openvpn). Gateway diabaikan — socket openvpn
     *  sudah dilindungi (PROTECTFD) supaya tidak masuk tunnel. */
    private void addRoute(String network, String netmask, String device) {
        if (network == null || netmask == null) return;
        try {
            int prefix = netmaskToPrefix(netmask.trim());
            if (prefix < 0) return;
            String net = network.trim();
            int firstOctet = Integer.parseInt(
                    net.split("\\.")[0]);
            if (firstOctet >= 224 && firstOctet <= 239) return;
            tunRoutes.add(new Route(net, prefix));
        } catch (Exception ignored) {
        }
    }

    private void addRoute6(String network) {
        if (network == null) return;
        try {
            String[] parts = network.trim().split("/");
            if (parts.length != 2) return;
            int prefix = Integer.parseInt(parts[1]);
            tunRoutes6.add(new Route(parts[0], prefix));
        } catch (Exception ignored) {
        }
    }

    /** local + netmask + mtu + mode ("tun"/"net30"/"topology").
     *  Kasus /32 (netmask bukan 255.255.255.255): net30 -> /30,
     *  selain itu /31 — sama seperti ics-openvpn. */
    private void setLocalIp(String local, String netmask, int mtu,
            String mode) {
        tunLocalIp = local;
        tunMtu = mtu;
        int prefix = netmaskToPrefix(netmask);
        if (prefix == 32 && !"255.255.255.255".equals(netmask)) {
            prefix = "net30".equals(mode) ? 30 : 31;
        }
        tunPrefix = prefix < 0 ? 32 : prefix;
    }

    /** Netmask "255.255.255.0" -> 24; "255.255.255.255" -> 32;
     *  bukan netmask valid -> -1. */
    static int netmaskToPrefix(String netmask) {
        if (netmask == null) return -1;
        try {
            String[] p = netmask.trim().split("\\.");
            if (p.length != 4) return -1;
            long mask = 0;
            for (int i = 0; i < 4; i++) {
                int o = Integer.parseInt(p[i]);
                if (o < 0 || o > 255) return -1;
                mask = (mask << 8) | o;
            }
            int prefix = 0;
            boolean seenZero = false;
            for (int i = 31; i >= 0; i--) {
                boolean bit = ((mask >> i) & 1L) == 1L;
                if (bit) {
                    if (seenZero) return -1;
                    prefix++;
                } else {
                    seenZero = true;
                }
            }
            return prefix;
        } catch (Exception ignored) {
            return -1;
        }
    }

    private String tunConfigSnapshot() {
        StringBuilder sb = new StringBuilder();
        sb.append(tunLocalIp).append("/").append(tunPrefix)
                .append("|").append(tunLocalIpv6)
                .append("|").append(tunMtu).append("|");
        for (String d : tunDns) sb.append(d).append(",");
        sb.append("|");
        for (Route r : tunRoutes) {
            sb.append(r.network).append("/").append(r.prefix)
                    .append(",");
        }
        sb.append("|");
        for (Route r : tunRoutes6) {
            sb.append(r.network).append("/").append(r.prefix)
                    .append(",");
        }
        return sb.toString();
    }

    /** Establish TUN dari konfigurasi yang dikumpulkan, lalu kirim
     *  fd-nya ke openvpn lewat management socket (SCM_RIGHTS). */
    private boolean sendTunFd() {
        ParcelFileDescriptor pfd = openTun();
        if (pfd == null) return false;
        try {
            java.io.FileDescriptor fd = pfd.getFileDescriptor();
            java.io.FileDescriptor[] fds = new java.io.FileDescriptor[]{fd};
            mgmtSocket.setFileDescriptorsForSend(fds);
            mgmtCommand("needok 'OPENTUN' ok\n");
            mgmtSocket.setFileDescriptorsForSend(null);
            pfd.close();
            return true;
        } catch (Exception e) {
            appendLog("Kirim fd TUN gagal: " + e.getMessage());
            try {
                pfd.close();
            } catch (Exception ignored) {
            }
            return false;
        }
    }

    private ParcelFileDescriptor openTun() {
        if (tunLocalIp == null && tunLocalIpv6 == null) {
            appendLog("OpenVPN minta TUN tapi IP lokal belum ada.");
            return null;
        }
        lastTunConfigSnapshot = tunConfigSnapshot;
        Builder b = new Builder();
        b.setSession("Muse Multi VPN • " + currentHost);
        try {
            if (tunLocalIp != null) {
                b.addAddress(
                        InetAddress.getByName(tunLocalIp), tunPrefix);
            }
        } catch (Exception e) {
            appendLog("Alamat lokal tidak valid: " + e.getMessage());
            return null;
        }
        try {
            if (tunLocalIpv6 != null) {
                String[] parts = tunLocalIpv6.split("/");
                if (parts.length == 2) {
                    b.addAddress(InetAddress.getByName(parts[0]),
                            Integer.parseInt(parts[1]));
                }
            }
        } catch (Exception ignored) {
        }
        // DNS: dari server; bila server tidak mendorong DNS apa pun,
        // pakai 1.1.1.1 + 8.8.8.8 lewat tunnel (standar).
        if (tunDns.isEmpty()) {
            tunDns.add("1.1.1.1");
            tunDns.add("8.8.8.8");
        }
        for (String dns : tunDns) {
            try {
                b.addDnsServer(dns);
            } catch (Exception ignored) {
            }
        }
        if (tunMtu > 0) b.setMtu(tunMtu);
        for (Route r : tunRoutes) {
            try {
                b.addRoute(InetAddress.getByName(r.network), r.prefix);
            } catch (Exception ignored) {
            }
        }
        for (Route r : tunRoutes6) {
            try {
                b.addRoute(InetAddress.getByName(r.network), r.prefix);
            } catch (Exception ignored) {
            }
        }
        for (String d : tunSearch) {
            try {
                b.addSearchDomain(d);
            } catch (Exception ignored) {
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            b.setUnderlyingNetworks(null);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            b.setMetered(false);
        }
        try {
            ParcelFileDescriptor tun = b.establish();
            if (tun == null) {
                appendLog("establish() mengembalikan null.");
                return null;
            }
            tunPfd = tun;
            return tun;
        } catch (Exception e) {
            appendLog("establish() gagal: " + e.getMessage());
            return null;
        }
    }
}
