package com.wily.musemulti;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashSet;

/**
 * VpnStore — penyimpanan lokal halaman VPN v3.5 (SharedPreferences
 * privat + cache CSV di filesDir aplikasi).
 *
 * Yang disimpan:
 *  - Negara terpilih (kode, mis. "US") + server terakhir yang dipilih.
 *  - Server mati (hostname yang gagal konek) + kapan gagalnya —
 *    kedaluwarsa 1 jam supaya server yang sempat mati bisa dicoba
 *    lagi nanti (server relawan naik-turun).
 *  - Waktu fetch daftar terakhir (supaya UI bisa bilang "daftar
 *    dari HH:MM" bila offline dan memakai cache).
 *
 * TIDAK ADA server hardcode di sini — daftar server HANYA dari API
 * VPNGate (cache mentah filesDir/vpngate.csv, ditulis ulang tiap
 * fetch berhasil). Tidak ada kredensial apa pun yang disimpan
 * (user/pass server VPNGate adalah "vpn"/"vpn" publik, lihat
 * VpnGateApi + MuseVpnService).
 */
public final class VpnStore {

    private VpnStore() {}

    /** Nama file cache CSV mentah di filesDir aplikasi. */
    public static final String CACHE_FILE = "vpngate.csv";

    /** Server mati kedaluwarsa sesudah 1 jam (server relawan bisa
     *  hidup lagi). */
    public static final long DEAD_TTL_MS = 60L * 60L * 1000L;

    /** Kunci di settingsPrefs (MainActivity.PREF_SETTINGS). */
    public static final String KEY_VPN_COUNTRY = "vpn_country";
    public static final String KEY_VPN_LAST_SERVER = "vpn_last_server";
    public static final String KEY_VPN_DEAD = "vpn_dead";
    public static final String KEY_VPN_LIST_TIME = "vpn_list_time";

    public static String getCountry(Context ctx) {
        try {
            return MainActivity.settingsPrefs(ctx)
                    .getString(KEY_VPN_COUNTRY, "US");
        } catch (Exception ignored) {
            return "US";
        }
    }

    public static void setCountry(Context ctx, String country) {
        if (country == null || country.isEmpty()) return;
        try {
            MainActivity.settingsPrefs(ctx).edit()
                    .putString(KEY_VPN_COUNTRY, country).apply();
        } catch (Exception ignored) {
        }
    }

    public static String getLastServer(Context ctx) {
        try {
            return MainActivity.settingsPrefs(ctx)
                    .getString(KEY_VPN_LAST_SERVER, "");
        } catch (Exception ignored) {
            return "";
        }
    }

    public static void setLastServer(Context ctx, String hostName) {
        try {
            MainActivity.settingsPrefs(ctx).edit()
                    .putString(KEY_VPN_LAST_SERVER,
                            hostName == null ? "" : hostName).apply();
        } catch (Exception ignored) {
        }
    }

    public static long getListTime(Context ctx) {
        try {
            return MainActivity.settingsPrefs(ctx)
                    .getLong(KEY_VPN_LIST_TIME, 0);
        } catch (Exception ignored) {
            return 0;
        }
    }

    public static void setListTime(Context ctx, long millis) {
        try {
            MainActivity.settingsPrefs(ctx).edit()
                    .putLong(KEY_VPN_LIST_TIME, millis).apply();
        } catch (Exception ignored) {
        }
    }

    /** Tandai satu hostname sebagai mati (sekarang) — entri lama
     *  hostname yang sama diganti (bukan ditumpuk). */
    public static void markDead(Context ctx, String hostName) {
        if (hostName == null || hostName.isEmpty()) return;
        try {
            SharedPreferences sp = MainActivity.settingsPrefs(ctx);
            String raw = sp.getString(KEY_VPN_DEAD, "");
            StringBuilder sb = new StringBuilder();
            for (String e : raw.split(";")) {
                String t = e.trim();
                if (t.isEmpty()) continue;
                int at = t.lastIndexOf('@');
                String h = at > 0 ? t.substring(0, at) : t;
                if (h.equals(hostName)) continue;
                if (sb.length() > 0) sb.append(";");
                sb.append(t);
            }
            if (sb.length() > 0) sb.append(";");
            sb.append(hostName).append("@")
                    .append(System.currentTimeMillis());
            sp.edit().putString(KEY_VPN_DEAD, sb.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Hostname mati yang masih dalam TTL (kedaluwarsa dibuang +
     *  dibersihkan dari penyimpanan). */
    public static java.util.Set<String> getDeadHosts(Context ctx) {
        try {
            SharedPreferences sp = MainActivity.settingsPrefs(ctx);
            String raw = sp.getString(KEY_VPN_DEAD, "");
            java.util.Set<String> live = parseDead(raw);
            // Tulis balik versi bersih (buang yang kedaluwarsa).
            StringBuilder sb = new StringBuilder();
            long now = System.currentTimeMillis();
            for (String e : raw.split(";")) {
                String t = e.trim();
                if (t.isEmpty()) continue;
                int at = t.lastIndexOf('@');
                long ts = 0;
                if (at > 0) {
                    try {
                        ts = Long.parseLong(t.substring(at + 1));
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (now - ts < DEAD_TTL_MS) {
                    if (sb.length() > 0) sb.append(";");
                    sb.append(t);
                }
            }
            sp.edit().putString(KEY_VPN_DEAD, sb.toString()).apply();
            return live;
        } catch (Exception ignored) {
            return new HashSet<String>();
        }
    }

    /** Urai "host@millis;host@millis" -> hostname yang masih dalam
     *  TTL saja. */
    private static java.util.Set<String> parseDead(String raw) {
        java.util.Set<String> out = new HashSet<String>();
        if (raw == null || raw.isEmpty()) return out;
        long now = System.currentTimeMillis();
        for (String e : raw.split(";")) {
            String t = e.trim();
            if (t.isEmpty()) continue;
            int at = t.lastIndexOf('@');
            String host = at > 0 ? t.substring(0, at) : t;
            long ts = 0;
            if (at > 0) {
                try {
                    ts = Long.parseLong(t.substring(at + 1));
                } catch (NumberFormatException ignored) {
                }
            }
            if (now - ts < DEAD_TTL_MS) {
                if (!host.isEmpty()) out.add(host);
            }
        }
        return out;
    }

    /** Tulis CSV mentah ke cache (filesDir/vpngate.csv). */
    public static boolean saveCache(Context ctx, String csv) {
        if (csv == null || csv.isEmpty()) return false;
        try {
            File f = new File(ctx.getFilesDir(), CACHE_FILE);
            FileOutputStream out = new FileOutputStream(f);
            out.write(csv.getBytes("UTF-8"));
            out.close();
            setListTime(ctx, System.currentTimeMillis());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Baca CSV mentah dari cache ("" bila belum pernah fetch). */
    public static String loadCache(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), CACHE_FILE);
            if (!f.exists()) return "";
            FileInputStream in = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int read = 0;
            while (read < buf.length) {
                int n = in.read(buf, read, buf.length - read);
                if (n < 0) break;
                read += n;
            }
            in.close();
            return new String(buf, 0, read, "UTF-8");
        } catch (Exception ignored) {
            return "";
        }
    }
}
