package com.wily.musemulti;

/**
 * VpnGateApi — logika MURNI (tanpa dependensi Android) untuk VPN gratis
 * via VPNGate (proyek Univ. Tsukuba, Jepang — server relawan, jalan
 * sejak 2013).
 *
 * SUMBER DATA (terverifikasi live 7 Des 2026 — format dibaca langsung
 * dari https://www.vpngate.net/api/iphone/; curl dari VM ini TIDAK
 * BISA mencapai vpngate.net (HTTP 000), tapi formatnya terverifikasi
 * lewat fetch browser):
 *  - GET https://www.vpngate.net/api/iphone/ — API publik TANPA key,
 *    tanpa akun. Respons: CSV teks (~1,3 MB, 100–400 server, ~20
 *    negara termasuk US).
 *  - Baris pertama `*vpn_servers`, header diawali `#`, footer
 *    diawali `*`.
 *  - 15 kolom: HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,
 *    NumVpnSessions,Uptime,TotalUsers,TotalTraffic,LogType,Operator,
 *    Message,OpenVPN_ConfigData_Base64.
 *  - Config ada di kolom TERAKHIR (index 14) — base64 TIDAK PERNAH
 *    mengandung koma, jadi parse yang benar: ambil config sesudah
 *    koma TERAKHIR, lalu split sisa baris dengan limit 14 (Message
 *    kolom 13 BOLEH mengandung koma dan BOLEH kosong — baris asli
 *    punya `,,` untuk Message kosong). JANGAN split(",", 15) mentah:
 *    koma di dalam Message akan memotong config.
 *  - Config hasil decode (contoh server JP asli): `dev tun`,
 *    `proto tcp` (ada juga `proto udp`), `remote <IP> <port>`,
 *    `cipher AES-128-CBC`, `data-ciphers AES-128-CBC`, `auth SHA1`,
 *    `resolv-retry infinite`, `nobind`, `persist-key`, `persist-tun`,
 *    `client`, `verb 3`, `#auth-user-pass` (DIKOMENTARI — tidak
 *    aktif), blok `<ca>/<cert>/<key>`. TANPA `<tls-crypt>`.
 *  - Username/password server: `vpn` / `vpn` (dokumen resmi VPNGate)
 *    — dikirim lewat management interface bila server memintanya
 *    (lihat MuseVpnService), bukan dari config.
 *
 * KEJUJURAN (aturan v3.5):
 *  - TIDAK ADA server bawaan / hardcode — daftar SELALU dari API
 *    live. Server yang sehat: score>0 && ping>0 && config ada.
 *  - Server relawan = LOTRE: banyak yang mati/penuh/lemot. Urutan
 *    coba (v3.6): TCP dulu (UDP sering diblokir), lalu uptime>0 dulu
 *    (server tanpa uptime — "—" di UI — sering baru/mati; ini
 *    pelajaran dari verdict HP 7 Des 2026: server top-score dengan
 *    Uptime "—" ternyata mati "No route to host"), lalu score desc,
 *    lalu ping kecil dulu. Failover otomatis ke server berikutnya
 *    (lihat pickFailoverCandidates).
 *  - UDP (v3.6, riset 7 Des 2026): OpenVPN sendiri default-nya UDP
 *    (lebih cepat, tanpa handshake) dan VPNGate menyediakan config
 *    UDP per server di situsnya — TAPI API /api/iphone/ HANYA
 *    mengirim config TCP (contoh live: "proto tcp", "remote
 *    219.100.37.211 443"). Jadi aplikasi memakai TCP dari API (port
 *    443 menembus firewall paling andal); server UDP tetap ada di
 *    pool failover bila config-nya UDP, tapi TCP dicoba dulu karena
 *    server TCP yang mati terdeteksi CEPAT (pre-flight + error
 *    langsung), sementara server UDP yang mati hanya ketahuan lewat
 *    timeout.
 *  - Pre-flight (v3.6): sebelum OpenVPN dijalankan, aplikasi
 *    mencoba TCP connect biasa ke IP:port server (timeout 3 detik).
 *    Gagal = server dilewati TANPA menjalankan OpenVPN — ini yang
 *    menangkap "No route to host" dalam hitungan detik, bukan 45
 *    detik.
 *  - connect-retry-max (v3.6): OpenVPN default mengulang server
 *    yang sama TANPA BATAS (manual OpenVPN 2.5: connect-retry-max
 *    default unlimited; connect-retry 5 detik, berlipat sesudah 5
 *    kali) — itu sebabnya log HP 7 Des 2026 mengulang server mati
 *    yang sama berkali-kali. buildConfig kini menambah
 *    "connect-retry-max 1" (coba tiap remote tepat sekali) supaya
 *    OpenVPN keluar sendiri begitu percobaan gagal dan aplikasi
 *    langsung failover ke server berikut.
 *  - Base64 decoder ditulis manual (murni Java) supaya kelas ini
 *    tetap bisa dites standalone dengan javac biasa — java.util.Base64
 *    baru ada API 26, android.util.Base64 tidak ada di JDK.
 *  - Semua method tidak pernah throw pada input aneh — hasilnya
 *    selalu nilai aman (list kosong, -1, atau "").
 */
public final class VpnGateApi {

    private VpnGateApi() {}

    /** API daftar server VPNGate (publik, tanpa key). */
    public static final String API_URL = "https://www.vpngate.net/api/iphone/";

    /** Daftar cadangan BUNDLED (aset vpngate-fallback.csv) — dipakai
     *  HANYA bila fetch API gagal DAN cache kosong (mis. instal
     *  baru tanpa internet). Isinya potret API 7 Des 2026 (16
     *  server, 10 negara, semua server US yang ada saat itu) dan
     *  BISA BASI — UI menandainya "DAFTAR CADANGAN" + tanggal.
     *  Bukan daftar buatan tangan: server dipilih otomatis dari
     *  CSV live (top 2 per negara, urutan v3.6). */
    public static final String FALLBACK_ASSET = "vpngate-fallback.csv";
    public static final String FALLBACK_DATE = "2026-12-07";

    /** Timeout pre-flight TCP connect per server (ms) — v3.6. */
    public static final int PREFLIGHT_TIMEOUT_MS = 3000;

    /** Kredensial standar server VPNGate (dokumen resmi mereka). */
    public static final String VPN_USER = "vpn";
    public static final String VPN_PASS = "vpn";

    /** Satu server VPNGate dari CSV. */
    public static final class Server {
        public final String hostName;
        public final String ip;
        public final long score;
        public final long ping;
        public final long speed;
        public final String countryLong;
        public final String countryShort;
        public final long sessions;
        public final long uptime;
        public final String operator;
        public final String message;
        /** Config OpenVPN mentah (base64) — kolom terakhir CSV. */
        public final String configB64;
        /** Config hasil decode ("" bila base64 rusak). */
        public final String configText;
        /** True bila config memakai TCP (lebih andal menembus NAT). */
        public final boolean tcp;

        Server(String hostName, String ip, long score, long ping,
                long speed, String countryLong, String countryShort,
                long sessions, long uptime, String operator,
                String message, String configB64) {
            this.hostName = hostName;
            this.ip = ip;
            this.score = score;
            this.ping = ping;
            this.speed = speed;
            this.countryLong = countryLong;
            this.countryShort = countryShort;
            this.sessions = sessions;
            this.uptime = uptime;
            this.operator = operator;
            this.message = message;
            this.configB64 = configB64;
            this.configText = decodeBase64(configB64);
            this.tcp = configText.contains("proto tcp");
        }
    }

    /** Urai CSV VPNGate mentah -> daftar Server (baris rusak dilewati).
     *  Config diambil sesudah koma TERAKHIR; 14 kolom pertama di-split
     *  dengan limit 14 supaya koma di dalam Message tidak merusak. */
    public static java.util.ArrayList<Server> parseCsv(String csv) {
        java.util.ArrayList<Server> out = new java.util.ArrayList<Server>();
        if (csv == null) return out;
        String[] lines = csv.split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("*") || line.startsWith("#")) continue;
            int lastComma = line.lastIndexOf(',');
            if (lastComma < 0) continue;
            String configB64 = line.substring(lastComma + 1).trim();
            String head = line.substring(0, lastComma);
            String[] p = head.split(",", 14);
            if (p.length < 14) continue;
            String host = p[0].trim();
            String ip = p[1].trim();
            if (host.isEmpty() || ip.isEmpty()) continue;
            if (configB64.isEmpty()) continue;
            out.add(new Server(host, ip,
                    parseLong(p[2]), parseLong(p[3]), parseLong(p[4]),
                    p[5].trim(), p[6].trim(),
                    parseLong(p[7]), parseLong(p[8]),
                    p[12].trim(), p[13].trim(), configB64));
        }
        return out;
    }

    /** Sehat = punya score + ping + config (belum tentu bisa konek —
     *  server relawan bisa mati kapan saja; failover yang menangani). */
    public static boolean isHealthy(Server s) {
        return s != null && s.score > 0 && s.ping > 0
                && s.configB64 != null && !s.configB64.isEmpty()
                && s.configText != null && !s.configText.isEmpty();
    }

    /** Daftar kode negara distinct, terurut A–Z ("US" ada bila API
     *  sedang punya server US). */
    public static java.util.ArrayList<String> countries(
            java.util.ArrayList<Server> servers) {
        java.util.TreeSet<String> set = new java.util.TreeSet<String>();
        if (servers != null) {
            for (Server s : servers) {
                if (s.countryShort != null && !s.countryShort.isEmpty()) {
                    set.add(s.countryShort);
                }
            }
        }
        return new java.util.ArrayList<String>(set);
    }

    /** Nama panjang negara untuk satu kode ("" bila tidak ketemu). */
    public static String countryLongFor(
            java.util.ArrayList<Server> servers, String shortCode) {
        if (servers == null || shortCode == null) return "";
        for (Server s : servers) {
            if (shortCode.equals(s.countryShort)) return s.countryLong;
        }
        return "";
    }

    /** Jumlah server SEHAT satu negara (yang tampil di daftar —
     *  v3.15 menampilkan SEMUA server sehat, tanpa batas 20). */
    public static int countryCount(
            java.util.ArrayList<Server> servers, String shortCode) {
        if (servers == null || shortCode == null) return 0;
        int n = 0;
        for (Server s : servers) {
            if (!isHealthy(s)) continue;
            if (shortCode.equals(s.countryShort)) n++;
        }
        return n;
    }

    /** Label negara untuk spinner: "United States (US) • 4 server"
     *  (nama panjang + kode + jumlah server sehat). v3.15 — Wily
     *  minta region lengkap + jumlah IP terlihat, bukan cuma nama. */
    public static String countryLabel(
            java.util.ArrayList<Server> servers, String shortCode) {
        if (shortCode == null) return "";
        String longName = countryLongFor(servers, shortCode);
        int n = countryCount(servers, shortCode);
        String base = longName.isEmpty()
                ? shortCode : longName + " (" + shortCode + ")";
        return base + " • " + n + " server";
    }

    /** Server terbaik per negara (urutan v3.6 yang sama dengan
     *  serversForCountry) — dipakai membangun daftar cadangan
     *  bundled: top N per negara, SEMUA server bila negara itu
     *  punya <= N (US selalu lengkap). Tidak pernah throw. */
    public static java.util.ArrayList<Server> topPerCountry(
            java.util.ArrayList<Server> servers, int perCountry) {
        java.util.ArrayList<Server> out = new java.util.ArrayList<Server>();
        if (servers == null) return out;
        if (perCountry <= 0) perCountry = 2;
        for (String code : countries(servers)) {
            java.util.ArrayList<Server> list =
                    serversForCountry(servers, code);
            int take = Math.min(perCountry, list.size());
            for (int i = 0; i < take; i++) out.add(list.get(i));
        }
        return out;
    }

    /** Server sehat satu negara, terurut (v3.6): TCP dulu, lalu
     *  uptime>0 dulu (server tanpa uptime sering baru/mati — lihat
     *  komentar kelas), lalu score desc, lalu ping kecil dulu. */
    public static java.util.ArrayList<Server> serversForCountry(
            java.util.ArrayList<Server> servers, String countryShort) {
        java.util.ArrayList<Server> out = new java.util.ArrayList<Server>();
        if (servers == null || countryShort == null) return out;
        for (Server s : servers) {
            if (!isHealthy(s)) continue;
            if (!countryShort.equals(s.countryShort)) continue;
            out.add(s);
        }
        java.util.Collections.sort(out, new java.util.Comparator<Server>() {
            @Override public int compare(Server a, Server b) {
                if (a.tcp != b.tcp) return a.tcp ? -1 : 1;
                boolean aUp = a.uptime > 0;
                boolean bUp = b.uptime > 0;
                if (aUp != bUp) return aUp ? -1 : 1;
                if (a.score != b.score) return a.score > b.score ? -1 : 1;
                if (a.ping != b.ping) return a.ping < b.ping ? -1 : 1;
                return 0;
            }
        });
        return out;
    }

    /** Daftar coba failover untuk satu negara: server pilihan dulu
     *  (bila sehat + tidak mati), lalu server sehat lain yang tidak
     *  ada di daftar mati, maksimal maxN. Daftar mati = hostname
     *  yang sudah dicoba dan gagal di sesi ini. */
    public static java.util.ArrayList<Server> pickFailoverCandidates(
            java.util.ArrayList<Server> servers, String countryShort,
            String selectedHost, java.util.Set<String> deadHosts,
            int maxN) {
        java.util.ArrayList<Server> pool =
                serversForCountry(servers, countryShort);
        java.util.ArrayList<Server> out = new java.util.ArrayList<Server>();
        if (maxN <= 0) maxN = 5;
        for (Server s : pool) {
            if (out.size() >= maxN) break;
            if (selectedHost != null && selectedHost.equals(s.hostName)) {
                if (deadHosts == null || !deadHosts.contains(s.hostName)) {
                    out.add(0, s);
                }
            }
        }
        for (Server s : pool) {
            if (out.size() >= maxN) break;
            if (selectedHost != null && selectedHost.equals(s.hostName)) {
                continue;
            }
            if (deadHosts != null && deadHosts.contains(s.hostName)) {
                continue;
            }
            out.add(s);
        }
        return out;
    }

    /** Bersihkan config hasil decode: buang baris yang bisa merusak
     *  alur management / mengeksekusi script / memakai perangkat
     *  tap (hanya tun yang didukung VpnService). Komentar (#) dan
     *  blok <ca>/<cert>/<key> dipertahankan. */
    public static String sanitizeConfig(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        String[] lines = raw.split("\n");
        for (String rawLine : lines) {
            String line = rawLine.replace("\r", "");
            String t = line.trim().toLowerCase(java.util.Locale.US);
            // v3.19 (audit): token pertama direktif (tab/spasi sama
            // saja — "up\t/script" dulu lolos). Blokir direktif
            // script/file/proxy/log yang tidak pernah dibutuhkan
            // config VPNGate inline (<ca>/<cert>/<key> tetap lolos
            // karena tokennya "<ca>" dsb, bukan "ca").
            String dir = t.split("[\\s=?]", 2)[0];
            if (dir.startsWith("management") || dir.equals("up")
                    || dir.equals("down") || dir.equals("route-up")
                    || dir.equals("route-pre-up")
                    || dir.equals("ipchange")
                    || dir.equals("client-connect")
                    || dir.equals("client-disconnect")
                    || dir.equals("plugin")
                    || dir.equals("script-security")
                    || dir.equals("user") || dir.equals("group")
                    || dir.equals("comp-lzo") || dir.equals("compress")
                    || dir.equals("auth-user-pass")
                    || dir.equals("auth-user-pass-verify")
                    || dir.equals("tls-verify") || dir.equals("iproute")
                    || dir.equals("dev-node") || dir.equals("log")
                    || dir.equals("log-append") || dir.equals("status")
                    || dir.equals("writepid") || dir.equals("http-proxy")
                    || dir.equals("socks-proxy") || dir.equals("ca")
                    || dir.equals("cert") || dir.equals("key")
                    || dir.equals("pkcs12") || dir.equals("crl-verify")
                    || dir.equals("daemon") || dir.equals("chroot")
                    || dir.equals("cd") || dir.equals("tmp-dir")) {
                continue;
            }
            if (t.startsWith("dev tap") || t.startsWith("dev\ttap")) continue;
            if (t.equals("cipher none") || t.equals("auth none")) continue;
            sb.append(line).append("\n");
        }
        return sb.toString();
    }

    /** Config lengkap yang ditulis ke stdin proses openvpn: config
     *  VPNGate yang sudah dibersihkan + baris management interface
     *  (socket unix di cacheDir aplikasi, protokol ics-openvpn).
     *  v3.6: + "connect-retry-max 1" — OpenVPN default mengulang
     *  remote yang sama tanpa batas; dengan 1, OpenVPN keluar
     *  sendiri begitu satu percobaan gagal dan aplikasi langsung
     *  failover (lihat komentar kelas). "" bila server/config
     *  tidak valid. */
    public static String buildConfig(Server s, String mgmtSocketPath) {
        if (s == null || s.configText == null || s.configText.isEmpty()) {
            return "";
        }
        if (mgmtSocketPath == null || mgmtSocketPath.isEmpty()) return "";
        String clean = sanitizeConfig(s.configText);
        StringBuilder sb = new StringBuilder(clean);
        if (!clean.endsWith("\n")) sb.append("\n");
        sb.append("connect-retry-max 1\n");
        sb.append("management ").append(mgmtSocketPath).append(" unix\n");
        sb.append("management-client\n");
        sb.append("management-query-passwords\n");
        sb.append("management-hold\n");
        return sb.toString();
    }

    /** Host dari baris "remote <host> <port>" di config ("" bila
     *  tidak ada / rusak). */
    public static String parseRemoteHost(String configText) {
        String[] rp = parseRemote(configText);
        return rp == null ? "" : rp[0];
    }

    /** Port dari baris "remote <host> <port>" di config (-1 bila
     *  tidak ada / bukan angka). */
    public static int parseRemotePort(String configText) {
        String[] rp = parseRemote(configText);
        if (rp == null) return -1;
        try {
            int p = Integer.parseInt(rp[1]);
            return (p > 0 && p <= 65535) ? p : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /** Urai baris remote pertama ("remote", host, port) atau null.
     *  Baris komentar (#) dilewati. */
    private static String[] parseRemote(String configText) {
        if (configText == null) return null;
        for (String rawLine : configText.split("\n")) {
            String line = rawLine.replace("\r", "").trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String lower = line.toLowerCase(java.util.Locale.US);
            if (!lower.startsWith("remote ")) continue;
            String[] parts = line.split("\\s+");
            if (parts.length >= 3) {
                return new String[]{parts[1], parts[2]};
            }
        }
        return null;
    }

    /** Pre-flight (v3.6): TCP connect biasa ke ip:port dengan
     *  timeout — true bila port menjawab (server hidup di jaringan
     *  ini), false bila ditolak/timeout/tidak terjangkau. Dipakai
     *  SEBELUM OpenVPN dijalankan supaya server mati dilewati dalam
     *  hitungan detik. Tidak pernah throw. UDP tidak bisa dites
     *  begini (tanpa handshake) — server UDP dilewati pre-flight
     *  dan mengandalkan timeout percobaan. */
    public static boolean isReachable(String ip, int port,
            int timeoutMs) {
        if (ip == null || ip.trim().isEmpty()) return false;
        if (port <= 0 || port > 65535) return false;
        if (timeoutMs <= 0) timeoutMs = PREFLIGHT_TIMEOUT_MS;
        java.net.Socket sock = null;
        try {
            sock = new java.net.Socket();
            sock.connect(new java.net.InetSocketAddress(
                    ip.trim(), port), timeoutMs);
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (sock != null) {
                try {
                    sock.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Kecepatan server: "395 MB/dtk", "850 KB/dtk", "120 B/dtk",
     *  "—" bila 0/tidak diketahui. */
    public static String formatSpeed(long bytesPerSec) {
        if (bytesPerSec <= 0) return "—";
        if (bytesPerSec >= 1000000L) {
            double v = bytesPerSec / 1000000.0;
            String s = String.format(java.util.Locale.US, "%.1f", v);
            if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
            return s + " MB/dtk";
        }
        if (bytesPerSec >= 1000L) {
            return (bytesPerSec / 1000L) + " KB/dtk";
        }
        return bytesPerSec + " B/dtk";
    }

    /** Uptime server (detik): "12 hari", "3 jam", "25 mnt", "40 dtk",
     *  "—" bila 0/tidak diketahui. */
    public static String formatUptime(long seconds) {
        if (seconds <= 0) return "—";
        if (seconds >= 86400L) return (seconds / 86400L) + " hari";
        if (seconds >= 3600L) return (seconds / 3600L) + " jam";
        if (seconds >= 60L) return (seconds / 60L) + " mnt";
        return seconds + " dtk";
    }

    /** Durasi (ms) -> "HH:MM:SS" (dipakai durasi koneksi VPN). */
    public static String formatDuration(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return String.format(java.util.Locale.US, "%02d:%02d:%02d",
                h, m, sec);
    }

    private static long parseLong(String s) {
        if (s == null) return -1;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /** Ambil CSV mentah dari API VPNGate (dipakai VpnActivity saat
     *  tombol MUAT ULANG ditekan; MuseVpnService punya salinannya
     *  sendiri fetchApiCsv). null bila gagal / bukan 200 / terlalu
     *  besar (>4 MB). Murni Java (java.net) — tanpa Android. */
    public static String fetchCsv(int readTimeoutMs) {
        java.net.HttpURLConnection c = null;
        try {
            java.net.URL url = new java.net.URL(API_URL);
            c = (java.net.HttpURLConnection) url.openConnection();
            c.setConnectTimeout(30000);
            c.setReadTimeout(readTimeoutMs > 0 ? readTimeoutMs : 60000);
            c.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) MuseMulti/3.6");
            c.setInstanceFollowRedirects(true);
            if (c.getResponseCode() != 200) return null;
            java.io.InputStream in = c.getInputStream();
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, "UTF-8"));
                if (sb.length() > 4 * 1024 * 1024) return null;
            }
            return sb.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // --- Base64 decode manual (murni Java; lihat komentar kelas) ---

    private static final String B64 =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

    /** Decode base64 -> String UTF-8 ("" bila rusak/kosong). Abaikan
     *  whitespace dan karakter di luar alfabet base64. */
    public static String decodeBase64(String b64) {
        if (b64 == null) return "";
        byte[] bytes = decodeBase64Bytes(b64);
        if (bytes == null) return "";
        try {
            return new String(bytes, "UTF-8");
        } catch (Exception ignored) {
            return "";
        }
    }

    private static byte[] decodeBase64Bytes(String b64) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < b64.length(); i++) {
            char c = b64.charAt(i);
            if (B64.indexOf(c) >= 0 || c == '=') clean.append(c);
        }
        String s = clean.toString();
        if (s.isEmpty()) return null;
        int pad = 0;
        while (s.endsWith("=")) {
            pad++;
            s = s.substring(0, s.length() - 1);
        }
        if (pad > 2) return null;
        int outLen = s.length() * 6 / 8;
        byte[] out = new byte[outLen];
        int outPos = 0;
        int acc = 0;
        int bits = 0;
        for (int i = 0; i < s.length(); i++) {
            int v = B64.indexOf(s.charAt(i));
            if (v < 0) return null;
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                if (outPos < outLen) {
                    out[outPos++] = (byte) ((acc >> bits) & 0xFF);
                }
            }
        }
        if (outPos != outLen) {
            byte[] trimmed = new byte[outPos];
            System.arraycopy(out, 0, trimmed, 0, outPos);
            return trimmed;
        }
        return out;
    }
}
