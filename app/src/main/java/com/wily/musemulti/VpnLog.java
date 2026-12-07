package com.wily.musemulti;

/**
 * VpnLog — log hacker terminal halaman VPN v3.15 (murni Java, tanpa
 * Android — supaya bisa dites standalone dengan javac biasa).
 *
 * Tiap baris log punya LEVEL + jam (HH:MM:SS) + teks. Level
 * menentukan WARNA di terminal (lihat VpnActivity):
 *  - INFO  (cyan  0xFF22D3EE): informasi biasa (daftar dimuat,
 *    server dipilih, DNS, rute).
 *  - OK    (hijau 0xFF4ADE80): berhasil (terhubung, pre-flight OK,
 *    "Initialization Sequence Completed").
 *  - WARN  (kuning 0xFFFACC15): peringatan / putus / failover
 *    (VPN diputuskan, OpenVPN berhenti sendiri).
 *  - ERROR (merah  0xFFF87171): gagal dengan alasan BENAR (server
 *    tidak terjangkau, "No route to host", timeout, auth gagal).
 *  - STEP  (putih  0xFFE2E8F0): langkah yang sedang berjalan
 *    (memuat daftar, menjalankan OpenVPN, handshake TLS).
 *
 * KEJUJURAN (aturan v3.5/v3.6, diteruskan v3.15):
 *  - TIDAK ADA baris palsu — tiap entri ditulis dari kejadian
 *    nyata (lihat MuseVpnService: fetch daftar, pre-flight,
 *    STATE management, BYTECOUNT, LOG openvpn). "OK" hanya bila
 *    OpenVPN sendiri melaporkan CONNECTED.
 *  - Baris log OpenVPN mentah diklasifikasi lewat classify()
 *    (pesan kegagalan keras v3.6 -> ERROR), bukan ditampilkan
 *    polos tanpa warna seperti v3.5/v3.6.
 *  - Format simpan "LEVEL|HH:MM:SS|teks" (lihat encode/decode)
 *    dipakai VpnStore supaya log sesi terakhir bisa dimuat lagi
 *    saat halaman dibuka ulang.
 *  - Maks 200 baris (MAX_LINES) — yang lama dibuang, supaya file
 *    simpan + tampilan tidak membengkak.
 */
public final class VpnLog {

    private VpnLog() {}

    public static final int INFO = 0;
    public static final int OK = 1;
    public static final int WARN = 2;
    public static final int ERROR = 3;
    public static final int STEP = 4;

    /** Warna teks terminal per level (ARGB, latar terminal hitam). */
    public static final int COLOR_INFO = 0xFF22D3EE;
    public static final int COLOR_OK = 0xFF4ADE80;
    public static final int COLOR_WARN = 0xFFFACC15;
    public static final int COLOR_ERROR = 0xFFF87171;
    public static final int COLOR_STEP = 0xFFE2E8F0;
    /** Warna jam (abu-abu, sama untuk semua level). */
    public static final int COLOR_TIME = 0xFF64748B;

    /** Maks baris log yang disimpan/ditampilkan. */
    public static final int MAX_LINES = 200;

    /** Satu baris log terminal. */
    public static final class Entry {
        public final int level;
        public final String time;
        public final String text;

        public Entry(int level, String time, String text) {
            this.level = level;
            this.time = time == null ? "" : time;
            this.text = text == null ? "" : text;
        }
    }

    /** Jam sekarang "HH:MM:SS" (waktu lokal HP). */
    public static String nowTime() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                "HH:mm:ss", java.util.Locale.US);
        return f.format(new java.util.Date());
    }

    /** Entri baru dengan jam sekarang. */
    public static Entry entry(int level, String text) {
        return new Entry(level, nowTime(), text);
    }

    /** Warna untuk satu level (INFO bila level tidak dikenal). */
    public static int colorFor(int level) {
        switch (level) {
            case OK: return COLOR_OK;
            case WARN: return COLOR_WARN;
            case ERROR: return COLOR_ERROR;
            case STEP: return COLOR_STEP;
            default: return COLOR_INFO;
        }
    }

    /** Nama level ("INFO"/"OK"/"WARN"/"ERROR"/"STEP"). */
    public static String levelName(int level) {
        switch (level) {
            case OK: return "OK";
            case WARN: return "WARN";
            case ERROR: return "ERROR";
            case STEP: return "STEP";
            default: return "INFO";
        }
    }

    /** Nama -> level (-1 bila tidak dikenal). */
    public static int levelFromName(String name) {
        if (name == null) return -1;
        if ("OK".equals(name)) return OK;
        if ("WARN".equals(name)) return WARN;
        if ("ERROR".equals(name)) return ERROR;
        if ("STEP".equals(name)) return STEP;
        if ("INFO".equals(name)) return INFO;
        return -1;
    }

    /** Klasifikasi satu baris log OpenVPN mentah -> level.
     *  Kegagalan keras v3.6 (isHardFailureMessage) -> ERROR;
     *  "Initialization Sequence Completed" / CONNECTED -> OK;
     *  handshake/progress -> STEP; sisanya INFO. Tidak pernah
     *  throw (null/kosong -> INFO). */
    public static int classify(String line) {
        if (line == null || line.trim().isEmpty()) return INFO;
        String m = line.toLowerCase(java.util.Locale.US);
        if (MuseVpnService.isHardFailureMessage(line)) return ERROR;
        if (m.contains("initialization sequence completed")
                || m.contains("connected")
                || m.contains("terhubung")) {
            return OK;
        }
        if (m.contains("exiting due to fatal error")
                || m.contains("auth failed")
                || m.contains("authentication failed")
                || m.contains("failed")
                || m.contains("error")) {
            return ERROR;
        }
        if (m.contains("tcp: connect")
                || m.contains("udp link")
                || m.contains("tls:")
                || m.contains("control channel")
                || m.contains("push:")
                || m.contains("sending")
                || m.contains("attempting")
                || m.contains("resolving")
                || m.contains("waiting")
                || m.contains("hold")) {
            return STEP;
        }
        return INFO;
    }

    /** Level untuk nama STATE management OpenVPN (CONNECTING /
     *  WAIT / ASSIGN_IP / ADD_ROUTES / AUTH / GET_CONFIG -> STEP;
     *  CONNECTED -> OK; RECONNECTING -> ERROR; lain -> INFO). */
    public static int classifyState(String stateName) {
        if (stateName == null) return INFO;
        String n = stateName.trim();
        if ("CONNECTED".equals(n)) return OK;
        if ("RECONNECTING".equals(n)) return ERROR;
        if ("CONNECTING".equals(n) || "WAIT".equals(n)
                || "ASSIGN_IP".equals(n) || "ADD_ROUTES".equals(n)
                || "AUTH".equals(n) || "GET_CONFIG".equals(n)
                || "RESOLVE".equals(n) || "TCP_CONNECT".equals(n)) {
            return STEP;
        }
        return INFO;
    }

    /** "LEVEL|HH:MM:SS|teks" (teks tanpa \n — baris baru diganti
     *  spasi supaya satu entri = satu baris file). */
    public static String encode(Entry e) {
        if (e == null) return "";
        String t = e.text.replace("\n", " ").replace("\r", " ")
                .replace("|", "/");
        return levelName(e.level) + "|" + e.time + "|" + t;
    }

    /** Kebalikan encode — null bila baris rusak. */
    public static Entry decode(String line) {
        if (line == null) return null;
        String[] p = line.split("\\|", 3);
        if (p.length < 3) return null;
        int level = levelFromName(p[0].trim());
        if (level < 0) return null;
        String time = p[1].trim();
        if (time.isEmpty()) return null;
        return new Entry(level, time, p[2]);
    }

    /** "[HH:MM:SS] teks" — teks polos untuk SALIN clipboard. */
    public static String formatPlain(Entry e) {
        if (e == null) return "";
        return "[" + e.time + "] " + e.text;
    }

    /** Buang entri lama supaya daftar tinggal MAX_LINES terakhir
     *  (mengembalikan daftar BARU, daftar asal tidak diubah). */
    public static java.util.ArrayList<Entry> trim(
            java.util.ArrayList<Entry> in) {
        java.util.ArrayList<Entry> out = new java.util.ArrayList<Entry>();
        if (in == null) return out;
        int start = in.size() > MAX_LINES ? in.size() - MAX_LINES : 0;
        for (int i = start; i < in.size(); i++) {
            out.add(in.get(i));
        }
        return out;
    }
}
