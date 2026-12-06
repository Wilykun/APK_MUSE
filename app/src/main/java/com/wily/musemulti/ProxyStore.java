package com.wily.musemulti;

/**
 * ProxyStore — model + logika MURNI (tanpa import Android) untuk halaman
 * Proxy v3.4.
 *
 * KONTEKS (pembalikan aturan Wily, 7 Des 2026 ~05:19 WIB): larangan
 * proxy/VPN/region lock 3 Des 2026 DIBALIK atas permintaan Wily sendiri
 * setelah diperingatkan risikonya (akun bisa kena flag Meta, proxy
 * gratis sering mati/lemot dan bisa mencuri sesi). Rujukan model
 * fitur: repo ldjx7/multi-agent-account-manager v0.5.0 (aplikasi
 * desktop Tauri + sing-box) — "proxy pool": tiap akun bisa pakai
 * HTTP/SOCKS5 sendiri, filter region, tes kecepatan. KUNCINYA di sana:
 * pengguna memasukkan SUBSCRIPTION/NODE MILIKNYA SENDIRI (langganan
 * berbayar) — TIDAK ADA server VPN USA gratis bawaan. Model itu yang
 * dicontoh di sini (BUKAN kodenya — stack beda: Tauri/Rust vs Java
 * manual): pool node + penetapan per-profil + tes kecepatan + label
 * region. TIDAK ADA daftar proxy gratis / node hardcode: proxy publik
 * gratis kebanyakan mati dan bisa mencuri cookie sesi.
 *
 * Aturan keamanan yang dijaga kelas ini + pemakainya:
 *  - Node HANYA dari input pengguna (tambah manual di halaman Proxy).
 *  - Kredensial (user/pass) hanya tersimpan lokal di HP (SharedPreferences
 *    privat, sama seperti cookie) — TIDAK PERNAH masuk git/repo/push,
 *    TIDAK PERNAH dikirim ke mana pun, TIDAK PERNAH di-log.
 *  - resolveNode() TIDAK PERNAH mengembalikan node yang tes terakhirnya
 *    GAGAL — sesi login pengguna tidak boleh diarahkan lewat node gagal.
 *  - Proxy hanya berlaku untuk WebView aplikasi (trafik muse.ai), bukan
 *    system-wide; matikan proxy = kembali direct.
 *  - SOCKS5 + user/pass: WebView (ProxyController) TIDAK mendukung auth
 *    SOCKS5 — isSocksAuthUnsupported() menandainya supaya UI memberi
 *    peringatan jujur (node tetap bisa dipakai tanpa auth).
 *  - TIDAK ADA parsing subscription (vmess/vless/clash) di v3.4.
 *
 * Kelas ini sengaja tanpa import Android supaya bisa dites standalone
 * dengan javac biasa (lihat TestV34.java). Semua method tidak pernah
 * throw pada input aneh (null, kosong, angka di luar nalar).
 */
public final class ProxyStore {

    private ProxyStore() {}

    /** Tipe node proxy. */
    public static final String TYPE_HTTP = "http";
    public static final String TYPE_SOCKS = "socks";

    /** Batas panjang field (karakter). */
    public static final int MAX_LABEL_LEN = 32;
    public static final int MAX_REGION_LEN = 24;
    public static final int MAX_HOST_LEN = 253;
    public static final int MAX_CRED_LEN = 128;

    /** Status tes kecepatan per node. */
    public static final int TEST_UNTESTED = 0;
    public static final int TEST_OK = 1;
    public static final int TEST_FAILED = 2;

    /** Satu node proxy milik pengguna. */
    public static final class Node {
        public long id;
        public String label = "";
        public String region = "";
        public String type = TYPE_HTTP;
        public String host = "";
        public int port = 0;
        public String user = "";
        public String pass = "";

        public Node() {}

        public Node(long id, String label, String region, String type,
                String host, int port, String user, String pass) {
            this.id = id;
            this.label = label == null ? "" : label;
            this.region = region == null ? "" : region;
            this.type = type == null ? TYPE_HTTP : type;
            this.host = host == null ? "" : host;
            this.port = port;
            this.user = user == null ? "" : user;
            this.pass = pass == null ? "" : pass;
        }
    }

    /** Hasil tes kecepatan satu node. */
    public static final class TestResult {
        public int status = TEST_UNTESTED;
        public long ms = -1;
        public long time = 0;

        public TestResult() {}

        public TestResult(int status, long ms, long time) {
            this.status = status;
            this.ms = ms;
            this.time = time;
        }
    }

    // ---------- Validasi ----------

    /** Port dari teks: 1..65535, hanya angka (spasi luar dibuang).
     *  -1 bila bukan angka / di luar rentang. */
    public static int parsePort(String s) {
        if (s == null) return -1;
        String t = s.trim();
        if (t.isEmpty()) return -1;
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) < '0' || t.charAt(i) > '9') return -1;
        }
        try {
            long n = Long.parseLong(t);
            if (n >= 1 && n <= 65535) return (int) n;
        } catch (NumberFormatException ignored) {}
        return -1;
    }

    /** Host valid: hostname (huruf/angka/hyphen/titik, label 1..63,
     *  total <= 253, tidak diawali/diakhiri hyphen/titik) atau IPv4.
     *  Menolak skema ("http://"), path ("/"), port (":"), spasi, dan
     *  IPv6 ("[") — pengguna mengisi host saja, tanpa skema. */
    public static boolean isValidHost(String host) {
        if (host == null) return false;
        String h = host.trim();
        if (h.isEmpty() || h.length() > MAX_HOST_LEN) return false;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '.';
            if (!ok) return false;
        }
        if (h.startsWith("-") || h.startsWith(".")
                || h.endsWith("-") || h.endsWith(".")) return false;
        if (h.contains("..") || h.contains("--")) return false;
        // Tiap label dipisah titik: 1..63 karakter, tidak diawali/diakhiri '-'.
        String[] labels = h.split("\\.", -1);
        for (int i = 0; i < labels.length; i++) {
            String lab = labels[i];
            if (lab.isEmpty() || lab.length() > 63) return false;
            if (lab.startsWith("-") || lab.endsWith("-")) return false;
        }
        return true;
    }

    /** Validasi satu node dari input form. Kembalikan pesan error
     *  (Indonesia, singkat) atau null bila semua valid. Label wajib
     *  1..32 karakter; region boleh kosong (maks 24); tipe harus
     *  http/socks; host harus valid; port 1..65535; user/pass boleh
     *  kosong (maks 128). */
    public static String validateNode(String label, String region,
            String type, String host, String portStr,
            String user, String pass) {
        String lab = label == null ? "" : label.trim();
        if (lab.isEmpty()) return "Label wajib diisi";
        if (lab.length() > MAX_LABEL_LEN) return "Label maks 32 karakter";
        String reg = region == null ? "" : region.trim();
        if (reg.length() > MAX_REGION_LEN) return "Region maks 24 karakter";
        if (!TYPE_HTTP.equals(type) && !TYPE_SOCKS.equals(type)) {
            return "Tipe harus HTTP atau SOCKS5";
        }
        if (!isValidHost(host)) {
            return "Host tidak valid (isi host saja, tanpa http:// dan tanpa port)";
        }
        if (parsePort(portStr) < 0) return "Port harus angka 1-65535";
        String u = user == null ? "" : user;
        String pw = pass == null ? "" : pass;
        if (u.length() > MAX_CRED_LEN || pw.length() > MAX_CRED_LEN) {
            return "Username/password maks 128 karakter";
        }
        return null;
    }

    // ---------- Serialisasi (satu string SharedPreferences) ----------

    // Pemisah field = char 31 (unit separator, tidak pernah ada di
    // input form yang valid); escape: '\' -> "\\", char 31 -> "\s".
    private static final char SEP = 31;

    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') b.append("\\\\");
            else if (c == SEP) b.append("\\s");
            else b.append(c);
        }
        return b.toString();
    }

    private static String unesc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == '\\') { b.append('\\'); i++; }
                else if (n == 's') { b.append(SEP); i++; }
                else b.append(c);
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    /** Node -> satu baris: id, label, region, type, host, port, user,
     *  pass (8 field, dipisah char 31). */
    public static String serializeNode(Node n) {
        if (n == null) return "";
        StringBuilder b = new StringBuilder();
        b.append(n.id).append(SEP);
        b.append(esc(n.label)).append(SEP);
        b.append(esc(n.region)).append(SEP);
        b.append(esc(n.type)).append(SEP);
        b.append(esc(n.host)).append(SEP);
        b.append(n.port).append(SEP);
        b.append(esc(n.user)).append(SEP);
        b.append(esc(n.pass));
        return b.toString();
    }

    /** Daftar node -> satu string (baris dipisah '\n'). */
    public static String serializeNodes(java.util.ArrayList<Node> nodes) {
        if (nodes == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            if (i > 0) b.append('\n');
            b.append(serializeNode(nodes.get(i)));
        }
        return b.toString();
    }

    /** Satu string -> daftar node. Baris rusak (field kurang / id /
     *  port bukan angka / tipe bukan http/socks / host tidak valid)
     *  DILEWATI, bukan throw — data lama yang rusak tidak boleh
     *  menghancurkan seluruh daftar. */
    public static java.util.ArrayList<Node> parseNodes(String raw) {
        java.util.ArrayList<Node> out = new java.util.ArrayList<Node>();
        if (raw == null) return out;
        String s = raw.trim();
        if (s.isEmpty()) return out;
        String[] lines = s.split("\n", -1);
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li];
            if (line.trim().isEmpty()) continue;
            String[] f = splitSep(line);
            if (f.length != 8) continue;
            try {
                long id = Long.parseLong(f[0].trim());
                int port = Integer.parseInt(f[5].trim());
                String type = unesc(f[3]);
                if (id <= 0 || port < 1 || port > 65535) continue;
                if (!TYPE_HTTP.equals(type) && !TYPE_SOCKS.equals(type)) {
                    continue;
                }
                String host = unesc(f[4]);
                if (!isValidHost(host)) continue;
                Node n = new Node(id, unesc(f[1]), unesc(f[2]), type,
                        host, port, unesc(f[6]), unesc(f[7]));
                out.add(n);
            } catch (NumberFormatException ignored) {
                // Baris rusak — lewati.
            }
        }
        return out;
    }

    /** Pecah baris serialisasi pada char 31 TANPA memakai String.split
     *  (split dengan char kontrol rawan di sebagian regex). */
    private static String[] splitSep(String line) {
        java.util.ArrayList<String> parts = new java.util.ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == SEP) {
                parts.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        parts.add(cur.toString());
        return parts.toArray(new String[parts.size()]);
    }

    /** Hasil tes -> satu string: "id:status:ms:time" per baris. */
    public static String serializeTestResults(
            java.util.HashMap<Long, TestResult> map) {
        if (map == null) return "";
        StringBuilder b = new StringBuilder();
        boolean first = true;
        for (java.util.Map.Entry<Long, TestResult> e : map.entrySet()) {
            if (!first) b.append('\n');
            first = false;
            TestResult r = e.getValue();
            b.append(e.getKey().longValue()).append(':')
                    .append(r == null ? TEST_UNTESTED : r.status).append(':')
                    .append(r == null ? -1 : r.ms).append(':')
                    .append(r == null ? 0 : r.time);
        }
        return b.toString();
    }

    /** Satu string -> peta hasil tes (id -> TestResult). Baris rusak
     *  dilewati. */
    public static java.util.HashMap<Long, TestResult> parseTestResults(
            String raw) {
        java.util.HashMap<Long, TestResult> out =
                new java.util.HashMap<Long, TestResult>();
        if (raw == null) return out;
        String s = raw.trim();
        if (s.isEmpty()) return out;
        String[] lines = s.split("\n", -1);
        for (int li = 0; li < lines.length; li++) {
            String line = lines[li].trim();
            if (line.isEmpty()) continue;
            String[] f = line.split(":", -1);
            if (f.length != 4) continue;
            try {
                long id = Long.parseLong(f[0].trim());
                int st = Integer.parseInt(f[1].trim());
                long ms = Long.parseLong(f[2].trim());
                long t = Long.parseLong(f[3].trim());
                if (id <= 0) continue;
                if (st != TEST_OK && st != TEST_FAILED) st = TEST_UNTESTED;
                out.put(Long.valueOf(id), new TestResult(st, ms, t));
            } catch (NumberFormatException ignored) {
                // Baris rusak — lewati.
            }
        }
        return out;
    }

    // ---------- Resolusi node efektif ----------

    /** Cari node berdasarkan id (string dari prefs per-profil).
     *  null bila id kosong / tidak ketemu. */
    public static Node findNode(java.util.ArrayList<Node> nodes, String idStr) {
        if (nodes == null || idStr == null) return null;
        String t = idStr.trim();
        if (t.isEmpty()) return null;
        try {
            long id = Long.parseLong(t);
            for (int i = 0; i < nodes.size(); i++) {
                if (nodes.get(i).id == id) return nodes.get(i);
            }
        } catch (NumberFormatException ignored) {}
        return null;
    }

    /** Node efektif untuk satu profil — SATU-SATUNYA jalan node
     *  dipakai untuk browsing:
     *   - proxy global mati -> null (direct),
     *   - profil "Langsung" (id kosong) -> null (direct),
     *   - node tidak ketemu (dihapus) -> null (direct),
     *   - tes terakhir node GAGAL -> null (JANGAN PERNAH arahkan sesi
     *     login lewat node gagal),
     *   - selain itu -> node itu.
     *  Tidak pernah throw. */
    public static Node resolveNode(boolean globalEnabled, String profileNodeId,
            java.util.ArrayList<Node> nodes,
            java.util.HashMap<Long, TestResult> tests) {
        if (!globalEnabled) return null;
        Node n = findNode(nodes, profileNodeId);
        if (n == null) return null;
        if (tests != null) {
            TestResult r = tests.get(Long.valueOf(n.id));
            if (r != null && r.status == TEST_FAILED) return null;
        }
        return n;
    }

    /** Aturan ProxyConfig untuk node ini: "http://host:port" atau
     *  "socks://host:port" (skema yang didukung ProxyController).
     *  null bila node null / host tidak valid / port tidak valid. */
    public static String proxyRule(Node n) {
        if (n == null) return null;
        if (!isValidHost(n.host)) return null;
        if (n.port < 1 || n.port > 65535) return null;
        String scheme = TYPE_SOCKS.equals(n.type) ? "socks" : "http";
        return scheme + "://" + n.host.trim() + ":" + n.port;
    }

    /** True bila node ini SOCKS5 + punya user/pass — WebView
     *  (ProxyController) TIDAK mendukung auth SOCKS5, jadi kredensial
     *  tidak bisa dipakai saat browsing (UI wajib memberi peringatan).
     *  HTTP + user/pass DIDUKUNG via onReceivedHttpAuthRequest. */
    public static boolean isSocksAuthUnsupported(Node n) {
        if (n == null) return false;
        if (!TYPE_SOCKS.equals(n.type)) return false;
        return (n.user != null && !n.user.isEmpty())
                || (n.pass != null && !n.pass.isEmpty());
    }

    /** Alamat tampil "host:port" untuk kartu node. "—" bila node null. */
    public static String displayAddress(Node n) {
        if (n == null) return "—";
        return n.host + ":" + n.port;
    }

    /** Label region tampil: region apa adanya, "—" bila kosong. */
    public static String displayRegion(Node n) {
        if (n == null) return "—";
        String r = n.region == null ? "" : n.region.trim();
        return r.isEmpty() ? "—" : r;
    }
}
