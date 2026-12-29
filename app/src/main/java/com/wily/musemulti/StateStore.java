package com.wily.musemulti;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * StateStore — penyimpanan key-value AMAN ANTAR-PROSES (v3.17).
 *
 * BUG YANG DIPERBAIKI (laporan Wily 12 Des 2026 ~11:59 WIB: akun 3
 * SUDAH login tapi bacaan status masih "login"/BELUM LOGIN):
 * profil 1-7 jalan di proses terisolasi (:space1..:space7, v3.7),
 * sedangkan halaman awal/STATISTIK/JobScheduler jalan di proses
 * utama. SharedPreferences di-cache PER PROSES: tiap proses memuat
 * file XML sekali ke memori, lalu membaca dari cache-nya sendiri
 * dan menulis ULANG SELURUH map dari cache itu. Akibatnya:
 *  - :space3 menulis login_confirmed=true + cookie + token segar,
 *    tapi proses utama tetap membaca cache lamanya -> kartu akun 3
 *    tetap BELUM LOGIN walau sudah login (persis laporan Wily).
 *  - Proses utama yang menulis (mis. hasil token REST) menimpa
 *    file dengan map basi -> tulisan :spaceN yang lebih baru
 *    (flag login, cookie) bisa TERHAPUS.
 *  - TokenRestClient/JobService di proses utama membaca cookie
 *    basi/kosong -> auto-token ikut telat/salah.
 * DiskusiState + LockStore sudah mendokumentasikan bahaya yang
 * sama sejak v3.7 dan memakai file JSON yang dibaca segar dari
 * disk; state profil + settings belum pernah dapat perlakuan itu.
 * v3.17 menyelesaikannya untuk SEMUA state profil + settings.
 *
 * Cara kerja (model DiskusiState, diperkuat):
 *  - Satu file JSON per store di filesDir: state_<nama>.json
 *    (nama sama dengan nama SharedPreferences lama, mis.
 *    "muse_profile_3" / "muse_settings"). Semua proses satu UID
 *    berbagi filesDir yang sama.
 *  - BACA selalu segar dari disk (parse file kecil tiap baca) —
 *    tidak ada cache per proses yang bisa basi.
 *  - TULIS = kunci file (FileLock antar-proses + kunci statis
 *    antar-thread) -> baca ulang keadaan disk TERBARU -> terapkan
 *    perubahan (merge, bukan timpa map basi) -> tulis file
 *    sementara unik per proses -> rename atomik. Dua proses yang
 *    menulis key BERBEDA tidak saling menghapus.
 *  - MIGRASI sekali: bila file JSON belum ada tapi XML
 *    SharedPreferences lama (shared_prefs/<nama>.xml) ada, isinya
 *    disemai ke JSON (XML dibaca langsung dari disk — kebenaran
 *    di disk, bukan cache proses mana pun). XML lama TIDAK
 *    dihapus (cadangan); sesudah migrasi XML tidak dibaca lagi.
 *  - Getter toleran tipe: nilai angka yang tersimpan sebagai
 *    string (atau sebaliknya) tetap terbaca benar. Ini menutup
 *    ranjau lama: TokenRestClient dulu menulis token_extra_count
 *    sebagai String padahal semua pembaca getLong (ClassCast-
 *    Exception begitu REST pertama kali berhasil).
 *  - JSON datar ditulis/dibaca parser tangan (encode/decode
 *    statis, murni Java, dites standalone di TestV317) — tanpa
 *    org.json supaya tidak kena stub android.jar di tes JVM dan
 *    tipe angka terkendali (integral = Long).
 *
 * API sengaja meniru SharedPreferences (getString/getBoolean/
 * getInt/getLong/contains/getAll + Editor put/remove/clear/
 * apply/commit) supaya konversi titik panggil mekanis. apply()
 * di sini SINKRON (file kecil, merge terkunci) — lebih aman
 * daripada apply SharedPreferences yang async per proses.
 * Semua kegagalan IO ditelan dengan jujur: baca gagal -> nilai
 * default; tulis gagal -> commit() false, tidak crash, tidak
 * mengarang nilai.
 */
public final class StateStore {

    private final File dir;
    private final String name;

    /** Konstruktor langsung (filesDir + nama) — dipakai of() dan
     *  tes standalone yang mensimulasikan dua proses pada folder
     *  yang sama. */
    public StateStore(File dir, String name) {
        this.dir = dir;
        this.name = name;
    }

    /** Handle store untuk nama tertentu (mis. "muse_profile_3"). */
    public static StateStore of(Context ctx, String name) {
        return new StateStore(ctx.getFilesDir(), name);
    }

    // Kunci antar-thread per nama store (FileLock melempar
    // OverlappingFileLockException untuk thread seproses).
    private static final ConcurrentHashMap<String, Object> LOCKS =
            new ConcurrentHashMap<String, Object>();

    private Object threadLock() {
        Object lock = LOCKS.get(name);
        if (lock == null) {
            Object fresh = new Object();
            lock = LOCKS.putIfAbsent(name, fresh);
            if (lock == null) lock = fresh;
        }
        return lock;
    }

    private File stateFile() {
        return new File(dir, "state_" + name + ".json");
    }

    private File lockFile() {
        return new File(dir, "state_" + name + ".lock");
    }

    /** v3.21: salinan cadangan keadaan terakhir yang berhasil
     *  ditulis (state_<nama>.json.bak) — jaring pengaman data
     *  saat install timpa / file utama rusak: baca jatuh ke
     *  salinan ini, bukan ke map kosong yang terlihat seperti
     *  semua profil/logout hilang (permintaan Wily 29 Des 2026:
     *  "data awas hilang kalau ditimpa"). */
    private File backupFile() {
        return new File(dir, "state_" + name + ".json.bak");
    }

    /** Isi salinan cadangan bila ada dan sah, null bila tidak. */
    private Map<String, Object> loadBackup() {
        File bak = backupFile();
        if (!bak.exists()) return null;
        String text = readFile(bak);
        if (text == null) return null;
        Map<String, Object> map = decode(text);
        if (map.isEmpty() && text.trim().length() > 2) return null;
        return map;
    }

    private File legacyXmlFile() {
        // shared_prefs/<nama>.xml relatif terhadap filesDir:
        // filesDir = <data>/files, shared_prefs = <data>/shared_prefs.
        File dataDir = dir.getParentFile();
        if (dataDir == null) return null;
        return new File(new File(dataDir, "shared_prefs"), name + ".xml");
    }

    // ---------- Baca segar ----------

    /** Seluruh isi store, dibaca SEGAR dari disk sekarang juga. */
    public Map<String, Object> getAll() {
        synchronized (threadLock()) {
            return loadLocked();
        }
    }

    public boolean contains(String key) {
        return getAll().containsKey(key);
    }

    public String getString(String key, String def) {
        Object v = getAll().get(key);
        if (v == null) return def;
        if (v instanceof String) return (String) v;
        // Toleran tipe: angka/boolean lama terbaca sebagai teksnya.
        return String.valueOf(v);
    }

    public boolean getBoolean(String key, boolean def) {
        Object v = getAll().get(key);
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) {
            if ("true".equalsIgnoreCase(((String) v).trim())) return true;
            if ("false".equalsIgnoreCase(((String) v).trim())) return false;
        }
        return def;
    }

    public int getInt(String key, int def) {
        long v = getLong(key, Long.MIN_VALUE);
        if (v == Long.MIN_VALUE) return def;
        return (int) v;
    }

    public long getLong(String key, long def) {
        Object v = getAll().get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) {
            String s = ((String) v).trim();
            try {
                return Long.parseLong(s);
            } catch (Exception ignored) {
            }
            // String ringkas lama ("31M") tidak bisa jadi angka —
            // kembalikan default, jangan mengarang.
            return def;
        }
        return def;
    }

    public float getFloat(String key, float def) {
        Object v = getAll().get(key);
        if (v instanceof Number) return ((Number) v).floatValue();
        if (v instanceof String) {
            try {
                return Float.parseFloat(((String) v).trim());
            } catch (Exception ignored) {
            }
        }
        return def;
    }

    // ---------- Tulis merge terkunci ----------

    public Editor edit() {
        return new Editor();
    }

    public final class Editor {
        private final LinkedHashMap<String, Object> puts =
                new LinkedHashMap<String, Object>();
        private final LinkedHashSet<String> removes =
                new LinkedHashSet<String>();
        private boolean clearAll = false;

        public Editor putString(String key, String value) {
            if (value == null) return remove(key);
            puts.put(key, value);
            removes.remove(key);
            return this;
        }

        public Editor putBoolean(String key, boolean value) {
            puts.put(key, Boolean.valueOf(value));
            removes.remove(key);
            return this;
        }

        public Editor putInt(String key, int value) {
            puts.put(key, Long.valueOf(value));
            removes.remove(key);
            return this;
        }

        public Editor putLong(String key, long value) {
            puts.put(key, Long.valueOf(value));
            removes.remove(key);
            return this;
        }

        public Editor putFloat(String key, float value) {
            puts.put(key, Double.valueOf(value));
            removes.remove(key);
            return this;
        }

        public Editor remove(String key) {
            puts.remove(key);
            removes.add(key);
            return this;
        }

        public Editor clear() {
            clearAll = true;
            puts.clear();
            removes.clear();
            return this;
        }

        /** Sinkron + merge terkunci (lihat javadoc kelas). */
        public void apply() {
            commit();
        }

        public boolean commit() {
            synchronized (threadLock()) {
                return commitLocked(clearAll, puts, removes);
            }
        }
    }

    /** Baca keadaan disk terbaru (JSON, atau semai dari XML lama
     *  bila JSON belum ada). Pemanggil memegang kunci thread. */
    private Map<String, Object> loadLocked() {
        File f = stateFile();
        if (f.exists()) {
            String text = readFile(f);
            if (text != null) {
                Map<String, Object> map = decode(text);
                // v3.21: file utama rusak (decode kosong padahal
                // isi tidak kosong) -> pakai salinan cadangan,
                // JANGAN map kosong (terlihat seperti data hilang).
                if (map.isEmpty() && text.trim().length() > 2) {
                    Map<String, Object> bak = loadBackup();
                    if (bak != null) return bak;
                }
                return map;
            }
            Map<String, Object> bak = loadBackup();
            return bak != null ? bak
                    : new LinkedHashMap<String, Object>();
        }
        // Migrasi sekali jalan: semai dari XML SharedPreferences
        // lama, dibaca LANGSUNG dari disk (bukan cache proses).
        Map<String, Object> seeded = new LinkedHashMap<String, Object>();
        File xml = legacyXmlFile();
        if (xml != null && xml.exists()) {
            String text = readFile(xml);
            if (text != null) seeded = parseLegacyXml(text);
        }
        // Simpan hasil semai supaya migrasi tidak berulang dan
        // proses lain melihat file yang sama. Di bawah kunci file
        // supaya dua proses yang migrasi bersamaan tidak bertabrakan:
        // yang kalah membaca ulang file pemenang.
        commitLocked(false, seeded, new LinkedHashSet<String>());
        File after = stateFile();
        if (after.exists()) {
            String text = readFile(after);
            if (text != null) return decode(text);
        }
        return seeded;
    }

    /** Merge terkunci antar-proses: kunci file -> baca ulang ->
     *  terapkan -> tulis tmp unik -> rename atomik -> lepas kunci.
     *  Pemanggil memegang kunci thread. */
    private boolean commitLocked(boolean clearAll,
            Map<String, Object> puts, Set<String> removes) {
        RandomAccessFile raf = null;
        FileLock lock = null;
        try {
            if (!dir.exists()) dir.mkdirs();
            raf = new RandomAccessFile(lockFile(), "rw");
            FileChannel channel = raf.getChannel();
            try {
                lock = channel.lock();
            } catch (Exception ignored) {
                // Kunci file tidak tersedia di FS ini — lanjut tanpa
                // kunci antar-proses (tetap merge dari disk terbaru,
                // jauh lebih baik daripada map cache basi).
                lock = null;
            }
            Map<String, Object> current;
            File f = stateFile();
            if (f.exists()) {
                String text = readFile(f);
                // v3.18: file ADA tapi tidak terbaca / rusak —
                // JANGAN lanjut menulis dari map kosong: itu
                // menimpa seluruh state profil (cookie sesi +
                // flag login) hanya karena satu bacaan gagal
                // sesaat (kelas "logout sendiri"). Batalkan
                // tulisan ini; tulisan berikutnya membaca ulang.
                boolean corrupt = (text == null && f.length() > 0)
                        || (text != null && text.trim().length() > 2
                                && decode(text).isEmpty());
                if (corrupt) {
                    // v3.21: pulih dari salinan cadangan bila ada
                    // (tulisan ini menyembuhkan file utama);
                    // tanpa cadangan tetap batalkan — jangan
                    // menimpa state dari map kosong.
                    Map<String, Object> bak = loadBackup();
                    if (bak == null) return false;
                    current = bak;
                } else {
                    current = (text != null)
                            ? decode(text)
                            : new LinkedHashMap<String, Object>();
                }
            } else {
                // Belum ada JSON: mulai dari semai XML lama supaya
                // tulisan pertama tidak menghapus data lama.
                current = new LinkedHashMap<String, Object>();
                File xml = legacyXmlFile();
                if (xml != null && xml.exists()) {
                    String text = readFile(xml);
                    if (text != null) current = parseLegacyXml(text);
                }
            }
            if (clearAll) current.clear();
            for (String k : removes) current.remove(k);
            current.putAll(puts);
            File tmp = new File(dir, "state_" + name + ".json.tmp."
                    + pidSuffix());
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(encode(current).getBytes("UTF-8"));
                out.flush();
                // v3.18: fsync sebelum rename — state (cookie
                // sesi + flag login) harus selamat dari mati
                // daya/reboot mendadak, bukan hanya proses mati.
                try {
                    out.getFD().sync();
                } catch (Exception ignored) {
                }
            } finally {
                out.close();
            }
            if (!tmp.renameTo(f)) {
                // Rename gagal (jarang): tulis langsung sebagai
                // upaya terakhir, lalu bersihkan tmp.
                FileOutputStream direct = new FileOutputStream(f);
                try {
                    direct.write(encode(current).getBytes("UTF-8"));
                    direct.flush();
                } finally {
                    direct.close();
                }
                tmp.delete();
            }
            // v3.21: segarkan salinan cadangan dari keadaan yang
            // baru saja berhasil ditulis (best-effort; gagal di
            // sini tidak menggagalkan tulisan utama).
            try {
                FileOutputStream bakOut =
                        new FileOutputStream(backupFile());
                try {
                    bakOut.write(encode(current).getBytes("UTF-8"));
                    bakOut.flush();
                    try {
                        bakOut.getFD().sync();
                    } catch (Exception ignored) {
                    }
                } finally {
                    bakOut.close();
                }
            } catch (Exception ignored) {
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (lock != null) {
                try {
                    lock.release();
                } catch (Exception ignored) {
                }
            }
            if (raf != null) {
                try {
                    raf.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** Akhiran unik per proses untuk file sementara. */
    private static String pidSuffix() {
        try {
            return String.valueOf(android.os.Process.myPid());
        } catch (Throwable t) {
            return String.valueOf(System.nanoTime());
        }
    }

    private static String readFile(File f) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            java.io.ByteArrayOutputStream out =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ---------- JSON datar (murni Java, dites standalone) ----------

    /** Encode map datar (String/Boolean/Number) jadi JSON object.
     *  Key diurutkan supaya file stabil/diff-able. */
    public static String encode(Map<String, Object> map) {
        List<String> keys = new ArrayList<String>(map.keySet());
        java.util.Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        boolean first = true;
        for (String key : keys) {
            Object v = map.get(key);
            if (v == null) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escapeJson(key)).append("\":");
            if (v instanceof Boolean) {
                sb.append(((Boolean) v).booleanValue() ? "true" : "false");
            } else if (v instanceof Number) {
                Number num = (Number) v;
                if (v instanceof Double || v instanceof Float) {
                    sb.append(Double.toString(num.doubleValue()));
                } else {
                    sb.append(Long.toString(num.longValue()));
                }
            } else {
                sb.append('"').append(escapeJson(String.valueOf(v)))
                        .append('"');
            }
        }
        sb.append('}');
        return sb.toString();
    }

    static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /** Decode JSON object datar. Rusak/kosong -> map kosong
     *  (tidak pernah throw, tidak mengarang nilai). Angka integral
     *  -> Long, desimal -> Double. */
    public static Map<String, Object> decode(String text) {
        LinkedHashMap<String, Object> out =
                new LinkedHashMap<String, Object>();
        if (text == null) return out;
        try {
            int[] pos = new int[]{0};
            skipWs(text, pos);
            if (!consume(text, pos, '{')) return out;
            skipWs(text, pos);
            if (consume(text, pos, '}')) return out;
            while (true) {
                skipWs(text, pos);
                String key = parseJsonString(text, pos);
                if (key == null) return new LinkedHashMap<String, Object>();
                skipWs(text, pos);
                if (!consume(text, pos, ':')) {
                    return new LinkedHashMap<String, Object>();
                }
                skipWs(text, pos);
                Object value = parseJsonValue(text, pos);
                if (value == PARSE_FAIL) {
                    return new LinkedHashMap<String, Object>();
                }
                if (value != null) out.put(key, value);
                skipWs(text, pos);
                if (consume(text, pos, ',')) continue;
                if (consume(text, pos, '}')) break;
                return new LinkedHashMap<String, Object>();
            }
            return out;
        } catch (Exception e) {
            return new LinkedHashMap<String, Object>();
        }
    }

    private static final Object PARSE_FAIL = new Object();

    private static void skipWs(String s, int[] pos) {
        while (pos[0] < s.length()) {
            char c = s.charAt(pos[0]);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos[0]++;
            else break;
        }
    }

    private static boolean consume(String s, int[] pos, char want) {
        if (pos[0] < s.length() && s.charAt(pos[0]) == want) {
            pos[0]++;
            return true;
        }
        return false;
    }

    private static String parseJsonString(String s, int[] pos) {
        if (!consume(s, pos, '"')) return null;
        StringBuilder sb = new StringBuilder();
        while (pos[0] < s.length()) {
            char c = s.charAt(pos[0]++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (pos[0] >= s.length()) return null;
                char e = s.charAt(pos[0]++);
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'u':
                        if (pos[0] + 4 > s.length()) return null;
                        try {
                            sb.append((char) Integer.parseInt(
                                    s.substring(pos[0], pos[0] + 4), 16));
                        } catch (Exception ex) {
                            return null;
                        }
                        pos[0] += 4;
                        break;
                    default: return null;
                }
            } else {
                sb.append(c);
            }
        }
        return null;
    }

    private static Object parseJsonValue(String s, int[] pos) {
        if (pos[0] >= s.length()) return PARSE_FAIL;
        char c = s.charAt(pos[0]);
        if (c == '"') {
            String v = parseJsonString(s, pos);
            return (v == null) ? PARSE_FAIL : v;
        }
        if (s.startsWith("true", pos[0])) {
            pos[0] += 4;
            return Boolean.TRUE;
        }
        if (s.startsWith("false", pos[0])) {
            pos[0] += 5;
            return Boolean.FALSE;
        }
        if (s.startsWith("null", pos[0])) {
            pos[0] += 4;
            return null;
        }
        int start = pos[0];
        while (pos[0] < s.length()) {
            char d = s.charAt(pos[0]);
            if ((d >= '0' && d <= '9') || d == '-' || d == '+'
                    || d == '.' || d == 'e' || d == 'E') {
                pos[0]++;
            } else break;
        }
        if (pos[0] == start) return PARSE_FAIL;
        String num = s.substring(start, pos[0]);
        try {
            if (num.indexOf('.') >= 0 || num.indexOf('e') >= 0
                    || num.indexOf('E') >= 0) {
                return Double.valueOf(num);
            }
            return Long.valueOf(num);
        } catch (Exception e) {
            return PARSE_FAIL;
        }
    }

    // ---------- Semai XML SharedPreferences lama (murni Java) ----------

    /**
     * Parse format XML SharedPreferences Android:
     *   <map>
     *     <string name="k">nilai</string>
     *     <boolean name="k" value="true"/>
     *     <int name="k" value="3"/><long .../><float .../>
     *   </map>
     * Entitas XML di-unescape. Set string (<set>) tidak dipakai
     * aplikasi ini dan dilewati. Rusak -> map kosong/sebagian yang
     * berhasil terbaca; tidak pernah throw.
     */
    public static Map<String, Object> parseLegacyXml(String xml) {
        LinkedHashMap<String, Object> out =
                new LinkedHashMap<String, Object>();
        if (xml == null) return out;
        try {
            int i = 0;
            while (i < xml.length()) {
                int lt = xml.indexOf('<', i);
                if (lt < 0) break;
                int gt = xml.indexOf('>', lt);
                if (gt < 0) break;
                String tag = xml.substring(lt + 1, gt).trim();
                i = gt + 1;
                if (tag.startsWith("?") || tag.startsWith("!")
                        || tag.startsWith("/") || tag.equals("map")
                        || tag.startsWith("map ")) {
                    continue;
                }
                boolean selfClosing = tag.endsWith("/");
                if (selfClosing) tag = tag.substring(0, tag.length() - 1).trim();
                int sp = tag.indexOf(' ');
                String kind = (sp < 0) ? tag : tag.substring(0, sp);
                String attrs = (sp < 0) ? "" : tag.substring(sp + 1);
                String name = xmlAttr(attrs, "name");
                if (name == null) continue;
                if (kind.equals("string")) {
                    if (selfClosing) {
                        out.put(name, "");
                    } else {
                        int close = xml.indexOf("</string>", i);
                        if (close < 0) break;
                        out.put(name, unescapeXml(xml.substring(i, close)));
                        i = close + "</string>".length();
                    }
                } else if (kind.equals("boolean")) {
                    String v = xmlAttr(attrs, "value");
                    if (v != null) out.put(name, Boolean.valueOf(
                            "true".equalsIgnoreCase(v.trim())));
                } else if (kind.equals("int") || kind.equals("long")) {
                    String v = xmlAttr(attrs, "value");
                    if (v != null) {
                        try {
                            out.put(name, Long.valueOf(v.trim()));
                        } catch (Exception ignored) {
                        }
                    }
                } else if (kind.equals("float")) {
                    String v = xmlAttr(attrs, "value");
                    if (v != null) {
                        try {
                            out.put(name, Double.valueOf(v.trim()));
                        } catch (Exception ignored) {
                        }
                    }
                }
                // <set> dan tag lain: dilewati (tidak dipakai app ini).
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static String xmlAttr(String attrs, String attr) {
        String needle = attr + "=\"";
        int at = attrs.indexOf(needle);
        if (at < 0) return null;
        int start = at + needle.length();
        int end = attrs.indexOf('"', start);
        if (end < 0) return null;
        return unescapeXml(attrs.substring(start, end));
    }

    static String unescapeXml(String s) {
        if (s == null || s.indexOf('&') < 0) return s;
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '&') {
                int semi = s.indexOf(';', i);
                if (semi > i && semi - i <= 10) {
                    String ent = s.substring(i + 1, semi);
                    String rep = null;
                    if (ent.equals("amp")) rep = "&";
                    else if (ent.equals("lt")) rep = "<";
                    else if (ent.equals("gt")) rep = ">";
                    else if (ent.equals("quot")) rep = "\"";
                    else if (ent.equals("apos")) rep = "'";
                    else if (ent.startsWith("#x") || ent.startsWith("#X")) {
                        try {
                            rep = String.valueOf((char) Integer.parseInt(
                                    ent.substring(2), 16));
                        } catch (Exception ignored) {
                        }
                    } else if (ent.startsWith("#")) {
                        try {
                            rep = String.valueOf((char) Integer.parseInt(
                                    ent.substring(1)));
                        } catch (Exception ignored) {
                        }
                    }
                    if (rep != null) {
                        sb.append(rep);
                        i = semi + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }
}
