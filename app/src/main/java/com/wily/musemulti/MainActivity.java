package com.wily.musemulti;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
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
 * v1.4: penanda LoginStatus diperketat (hapus "muse"/"user"/"access"/
 * "refresh" yang longgar) + migrasi baru yang mengevaluasi ulang SEMUA
 * profil + ringkasan/bar kemajuan dihitung sekali jalan dari satu array
 * yang sama — perbaikan bug "1/5 LOGIN padahal M1 dan M2 BELUM LOGIN"
 * (penyebab: cookie anonim M5 lolos penanda v1.3; lihat LoginStatus).
 * v1.5: login DEFINITIF = flag halaman (BrowserActivity memeriksa tombol
 * login lewat JavaScript) DAN cookie penanda login bernilai token; migrasi
 * v1.5 reset SEMUA profil ke BELUM LOGIN; profil TANPA BATAS (tombol
 * + TAMBAH PROFIL, jumlah disimpan); timer login realtime per profil +
 * riwayat login terakhir di kartu.
 * v1.6: HAPUS AKUN benar-benar menghapus (Math.max(1, n), dulu Math.max(5,
 * n) meng-clamp jumlah balik ke 5); penyebut ringkasan dinamis n/N; uptime
 * + avatar di bar bawah BrowserActivity saat sudah login.
 * v1.7: BACKGROUND GAMBAR di layar utama — wallpaper anime kiriman Wily
 * (cewek berseragam pegang kamera, langit biru + awan, 828x1792, file
 * res/drawable/app_background.jpg) sebagai latar di belakang konten
 * (ImageView CENTER_CROP di dasar FrameLayout) + scrim di atas gambar,
 * di bawah konten: hitam 33% di MALAM, putih 28% di SIANG (v2.2, dulu
 * 60% — gambar anime kini jelas kelihatan). Kartu memakai CARD
 * semi-transparan (alpha CC, 80% — dulu E6 ~90%) supaya latar terlihat
 * tapi teks di kartu tetap kontras penuh. Bitmap di-decode
 * sekali di onCreate sebagai RGB_565 (828x1792, ~3 MB) dan di-recycle
 * di onDestroy — scroll tetap halus, tidak OOM. BrowserActivity TIDAK
 * diubah (WebView menutupi layar penuh).
 * v1.8: AVATAR AKUN ASLI (permintaan Wily, 4 Des 2026 ~04:42 WIB):
 * sebelum login avatar tetap logo "M" aplikasi; sesudah login avatar
 * BERUBAH jadi foto avatar akun Muse pengguna yang sebenarnya, diambil
 * realtime dari halaman muse.ai oleh BrowserActivity dan disimpan lokal
 * per profil (files/avatar_<id>.png, maks 128px — lihat ProfileAvatar).
 * Kalau avatar tidak ketemu / gagal diunduh / file rusak, tampilan tetap
 * logo "M" (fallback aman, tidak pernah ada gambar rusak). Logout /
 * reset / hapus akun menghapus file avatar dan kembali ke logo "M".
 * v1.9 (BUKTI HP Wily, screenshot 4 Des 2026 05:16-05:17 WIB): avatar
 * v1.8 GAGAL — tetap kotak "M1" walau sudah login (1/1 LOGIN, timer
 * jalan); selector v1.8 tidak kena DOM muse.ai yang sebenarnya. Maka
 * avatar kini DUA JALUR: (a) deteksi otomatis diperluas di BrowserActivity
 * (AVATAR_JS v1.9: semua img + semua elemen background-image, host avatar
 * umum, area header/nav/menu profil, ulang 1/3/5 detik), dan (b) PILIH
 * MANUAL — ketuk avatar/logo di kartu profil untuk memilih foto dari
 * galeri (ACTION_GET_CONTENT, tanpa permission tambahan), di-center-crop
 * kotak + downscale maks 128px, disimpan files/avatar_<id>.png dan
 * DIPRIORITASKAN atas hasil deteksi otomatis. Ditambah seksi STATISTIK
 * di halaman awal (angka nyata dari data lokal saja: profil login,
 * sesi aktif, total cookie, token Muse, total waktu login, tugas) dan
 * uptime DIHAPUS dari bar bawah browser (hanya di kartu halaman awal).
 * v2.0 (BUKTI HP Wily, screenshot 4 Des 2026 05:34-05:36 WIB, v1.9):
 * avatar manual BEKERJA, tombol tema tampil di toolbar, uptime hilang
 * dari bar bawah, STATISTIK tampil — tapi MODE GELAP WEB GAGAL (ikon
 * bulan hijau tapi halaman muse.ai tetap putih). v2.0: (a) nama profil
 * BISA DIEDIT (ketuk nama / ikon pensil, tersimpan per profil, ikut
 * geser saat hapus akun); (b) logo header = IKON MUSE ASLI dari situs
 * (diunduh lokal files/muse_icon.png, fallback huruf "M"); (c) STATISTIK
 * dilengkapi (Terakhir Login, Login Hari Ini, kartu Token Gratis %
 * + jumlah K/M/B per akun — deteksi dari halaman yang sedang dimuat,
 * "—" bila tidak ketemu, TIDAK PERNAH angka palsu) dengan label
 * Total Cookie vs Token Muse diperjelas; (d) mode gelap web diperbaiki
 * di BrowserActivity (diterapkan ulang saat ganti tema + dijaga
 * MutationObserver + colorScheme + verifikasi baca-balik).
 * v2.1 (BUKTI HP Wily, video + screenshot 4 Des 2026 ~06:09 dan
 * ~06:18-06:19 WIB, v2.0): (a) mode gelap web MASIH GAGAL (halaman gelap
 * hanya 1 frame, selebihnya putih) + Token Gratis TIDAK terdeteksi —
 * diperbaiki di BrowserActivity: Activity melaporkan night mode
 * sungguhan (attachBaseContext + recreate saat nilai gelap berubah),
 * guard gelap periodik 1 detik yang diserialisasi (tanpa reload), TOKEN_JS
 * diperluas + pindai periodik 5 detik; (b) BUG SESI BOCOR — buka profil
 * kosong malah login sebagai profil lain: onCreate BrowserActivity
 * sekarang clear dulu baru restore cookie target, DITAMBAH migrasi
 * sekali jalan yang membersihkan cookie kontaminasi + dedup sesi yang
 * sama di dua profil (migrateV21SessionLeak); (c) logo header ikut tema
 * (latar kotak + piksel putih ikon jadi transparan); (d) SEMUA dialog
 * ikut tema aplikasi (themeDialog) — dulu dialog "Ubah Nama Profil"
 * putih di mode gelap dan teks inputnya hilang; (e) kartu Token Gratis
 * tampil juga di KARTU PROFIL dekat avatar (tokenRowsBlock).
 * v2.2 (permintaan Wily, 4 Des 2026 ~07:53–07:57 WIB): (a) Token Gratis
 * vs Token Tambahan DIPISAH per akun (TOKEN_JS "FC|FP|XC|XP", dibedakan
 * kata gratis/free vs tambahan/additional/extra/bonus/topup), masing-
 * masing jumlah K/M/B + % + bar limit 0–100% di kartu profil;
 * STATISTIK: box Token Gratis kini TOTAL semua akun (dulu satu akun —
 * Wily bilang "salah") + box baru TOTAL TOKEN TAMBAHAN (total semua
 * akun), sub "% digunakan keseluruhan"; (b) STATISTIK rata tengah +
 * ikon SVG konteks (VectorDrawable, bukan emoji) di tiap box +
 * baris token kartu profil; (c) tombol kartu akurat per state —
 * sudah login "BUKA" + play, belum login "LOGIN" + ikon login;
 * (d) background anime lebih kelihatan (scrim 33%/28%, kartu 80%).
 * v2.4 (permintaan Wily, 4 Des 2026 ~10:40 WIB): (a) judul STATISTIK
 * rata TENGAH + divider (dulu rata kiri dan terpotong di tepi layar);
 * (b) bar limit token = % TERPAKAI (bukan sisa): 0–49% hijau, 50–89%
 * kuning, 90–100% merah (kena limit, lalu menunggu reset); (c) INFO
 * RESET per jenis token ("Reset: ..." dari halaman, "Reset: —" bila
 * tidak ada — tanpa tanggal karangan), TOKEN_JS kini
 * "FC|FP|FR|XC|XP|XR".
 * v2.6 (permintaan Wily, 4 Des 2026 ~11:28–11:29 WIB): (a) header
 * STATISTIK didesain ulang jadi HEADER BOX full-width (cardBg() +
 * border hijau, gaya sama dengan box statistik): garis pendek hijau
 * — ikon chart SVG (ic_chart baru, tint GREEN) — teks "STATISTIK"
 * — garis pendek hijau, semua rata tengah (judul polos + divider
 * v2.4 masih dinilai tidak rapi); (b) penanda akun AKTIF lebih jelas
 * (lihat BrowserActivity): baris aktif di dialog "Pindah profil Muse"
 * ber-border hijau + tint hijau + ikon centang di ujung kanan, dan
 * titik hijau di avatar toolbar diperbesar (14dp + ring 2dp); (c) area
 * login kartu HORIZONTAL — "LOGIN HH:MM:SS" kiri + "UPTIME HH:MM:SS"
 * kanan (durasi sesi yang sama), keduanya berdetak realtime tiap
 * detik (siklus Handler terverifikasi: stop hanya di onPause/onDestroy,
 * jadi tidak pernah stuck setelah kembali dari browser/pindah akun);
 * baris "Terakhir login: <tanggal>" dihapus dari kartu — tanggal tetap
 * ada di box TERAKHIR LOGIN seksi STATISTIK.
 * v2.8 (permintaan Wily, 4 Des 2026 ~13:14 WIB): baris LOGIN/UPTIME
 * HORIZONTAL di kartu DIHAPUS (timerViews/uptimeViews + update tiap
 * detik kartu) — diganti baris RIWAYAT LOGIN statis di bawah chip
 * COOKIE TERSIMPAN: label "RIWAYAT LOGIN" kiri + waktu login sesi
 * ini kanan ("04 Des 2026 05:17", tanggal + jam:menit TANPA detik,
 * bulan singkatan Indonesia — ProfileStats.formatLoginHistory);
 * tanpa timestamp tampil "—". Timer per-detik TETAP jalan untuk box
 * "Total Waktu Login" STATISTIK (updateLoginTimers kini hanya
 * meng-update itu). Tombol LOGIN/BUKA per profil TETAP ADA.
 * v3.0 (permintaan Wily, 5 Des 2026): (a) AUTO-REFRESH TOKEN + RESET
 * 60 DETIK di halaman awal — WebView tersembunyi 1x1 INVISIBLE
 * memindai tiap profil yang login satu per satu dengan TOKEN_JS
 * yang sama, tanpa buka browser; cookie aktif dipulihkan di finally,
 * batal saat browser dibuka; hanya nilai token yang ditulis, per
 * profil (reset 11 Des vs 7 Des tidak tertukar). (b) BUG A: cookie
 * duplikat — authCookieCount kini menghitung NILAI sesi yang beda
 * (nilai sama = 1) + migrasi bersihkan duplikat. (c) BUG B: Token
 * Gratis TIDAK PERNAH jumlah — kartu + STATISTIK hanya % digunakan
 * (box STATISTIK: rata-rata % semua akun). (d) POLES UI: chip COOKIE
 * TERSIMPAN berikon cookie + tint hijau + sudut membulat. (e) FOOTER
 * "Powered by Muse Multi" + versi runtime + Privasi/Ketentuan/DMCA
 * (dialog teks jujur). (f) "..." menu aksi pesan diselidiki: BUKAN
 * dari aplikasi (CSS injeksi bebas aturan layout — lihat
 * BrowserActivity) — tidak di-hack. Izin mikrofon diperbaiki di
 * BrowserActivity (penjelasan dulu, tangguhkan keputusan web,
 * "Buka Pengaturan" bila ditolak permanen).
 * v3.1 (permintaan Wily, 5 Des 2026 ~06:25 WIB): REDESAIN BESAR seksi
 * STATISTIK — 9 box + urutan + grid 2 kolom TETAP, tapi tiap box kini
 * kartu dashboard modern: chip ikon bertint (ikon SVG konteks di dalam
 * kotak tint hijau membulat, bukan telanjang), nilai lebih besar,
 * sudut kartu membulat 8dp (konsisten dengan chip cookie v3.0).
 * Data REALTIME: seksi STATISTIK di-re-render tiap akhir siklus
 * refresh token 60 detik (refreshStatsSection) + tiap ada perubahan
 * data (buildProfileCards) — tanpa buka-tutup halaman / restart.
 * Aturan tetap: TOKEN GRATIS hanya % (tanpa jumlah B/M/K).
 * Bukan aplikasi resmi Meta/Muse. Login manual oleh pengguna,
 * cookie/sesi hanya disimpan lokal di HP ini (StateStore privat).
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
    // Sekali jalan di v1.4: evaluasi ulang SEMUA profil dengan LoginStatus
    // yang diperketat — v1.3 hanya jalan sekali dan profil yang sekali
    // dinilai login (palsu) tidak pernah dievaluasi ulang. Flag terpisah
    // supaya migrasi ini jalan walau migrasi v1.3 sudah selesai.
    public static final String KEY_MIGRATED_V14 = "migrated_v14_login_fix";
    // v1.5: flag konfirmasi login dari halaman (BrowserActivity) — lihat
    // LoginStatus.isProfileLoggedIn(). Tanpa flag ini profil TIDAK dihitung
    // login, walau ada cookie bernama session/auth/token (cookie itu juga
    // ditetapkan muse.ai untuk pengunjung belum login).
    public static final String KEY_LOGIN_CONFIRMED = "login_confirmed";
    // v1.5: timestamp (milis) saat profil terkonfirmasi login — v2.8:
    // dipakai baris RIWAYAT LOGIN kartu ("04 Des 2026 05:17").
    // Dihapus saat logout/reset/flag jadi false.
    public static final String KEY_LOGIN_SINCE = "login_since";
    // v1.5: riwayat login, entri "dd MMM yyyy HH:mm" dipisah "|", maks 10,
    // terbaru dulu. Dipakai box TERAKHIR LOGIN di STATISTIK + sub dialog
    // Pindah Profil; v2.6 kartu profil tidak lagi menampilkan baris
    // "Terakhir login: ..." (diganti baris RIWAYAT LOGIN v2.8).
    public static final String KEY_LOGIN_HISTORY = "login_history";
    // v1.8: URL avatar akun Muse yang terakhir berhasil diunduh (dipakai
    // untuk melewati unduhan ulang bila URL tidak berubah). File gambarnya
    // ada di files/avatar_<id>.png (lihat ProfileAvatar).
    public static final String KEY_AVATAR_URL = "avatar_url";
    // v1.9: avatar DIPILIH MANUAL oleh pengguna (ketuk avatar di kartu
    // profil -> pilih foto dari galeri). True = avatar ini lebih
    // diutamakan dari hasil deteksi otomatis BrowserActivity (fetch
    // otomatis dilewati supaya foto pilihan tidak tertimpa). Dihapus
    // saat logout/reset (bersama file avatarnya).
    public static final String KEY_AVATAR_MANUAL = "avatar_manual";
    // v2.0: NAMA PROFIL custom (diubah pengguna lewat ketuk nama /
    // ikon pensil di kartu). Kosong = default "Akun Muse N".
    // Disalin copyProfilePrefs apa adanya, jadi ikut geser saat hapus
    // akun (tidak tertukar antar profil). Maks 24 karakter (lihat
    // ProfileStats.normalizeProfileName).
    public static final String KEY_PROFILE_NAME = "profile_name";
    // v2.0: milidetik login TERAKHIR profil ini (dicatat recordLoginEvent
    // bersamaan dengan riwayat string) — dipakai seksi STATISTIK
    // "Terakhir Login" tanpa harus mengurai string riwayat lama.
    public static final String KEY_LAST_LOGIN_MILLIS = "last_login_millis";
    // v2.0: TOKEN GRATIS per profil (dideteksi BrowserActivity dari
    // indikator pemakaian di halaman yang sedang dimuat — BUKAN dari
    // halaman settings, BUKAN scraping isi chat). count = jumlah token
    // yang tertera di indikator (-1 = tidak diketahui), pct = persen
    // digunakan 0..100 (-1 = tidak diketahui), time = milidetik saat
    // terdeteksi. v2.5: pct adalah % TERPAKAI (koreksi Wily: 100% =
    // kena limit, 0% = belum dipakai).
    // "—" ditampilkan bila keduanya -1 (TIDAK PERNAH angka palsu).
    public static final String KEY_TOKEN_COUNT = "token_free_count";
    public static final String KEY_TOKEN_PCT = "token_free_pct";
    public static final String KEY_TOKEN_TIME = "token_free_time";
    // v2.2: TOKEN TAMBAHAN per profil — sama seperti Token Gratis tapi
    // untuk token tambahan (additional/extra/bonus/topup). Dipisah
    // karena akun Muse punya dua jenis token (Wily, 4 Des 2026 ~07:53
    // WIB): "gratis"/"free" -> Token Gratis, "tambahan"/"additional"/
    // "extra"/"bonus"/"topup" -> Token Tambahan (lihat TOKEN_JS).
    public static final String KEY_TOKEN_X_COUNT = "token_extra_count";
    public static final String KEY_TOKEN_X_PCT = "token_extra_pct";
    public static final String KEY_TOKEN_X_TIME = "token_extra_time";
    // v2.4: INFO RESET TOKEN per profil per jenis — teks apa adanya dari
    // halaman muse.ai (mis. "Reset 5 Des", "dalam 3 hari", "until Dec 5").
    // Hanya diisi bila TOKEN_JS menemukannya; TIDAK PERNAH tanggal karangan.
    // "" / tidak ada -> kartu tampil "Reset: —".
    public static final String KEY_TOKEN_RESET = "token_free_reset";
    public static final String KEY_TOKEN_X_RESET = "token_extra_reset";
    // v3.5: stempel sinkronisasi token TERAKHIR (milis) per profil —
    // ditulis TokenRestClient.applyResult + applyTokenScanResult
    // (foreground) maupun JobService latar belakang; kartu + STATISTIK
    // menampilkan "Terakhir diperbarui HH:MM" dari nilai ini. 0 = belum
    // pernah. BUKAN angka token — hanya kapan terakhir diperbarui.
    public static final String KEY_TOKEN_SYNC_TIME = "token_sync_time";
    // v3.20: token realtime — path REST terakhir yang berhasil
    // (dicoba duluan, satu request), backoff kegagalan REST, dan
    // baseline delta harian TERAMATI di HP ini (muse.ai tidak
    // mengekspos token harian; lihat TokenRealtime).
    public static final String KEY_TOKEN_REST_PATH = "token_rest_path";
    public static final String KEY_TOKEN_REST_FAIL_TIME = "token_rest_fail_time";
    public static final String KEY_TOKEN_REST_FAIL_STREAK = "token_rest_fail_streak";
    public static final String KEY_TOKEN_DAY_DATE = "token_day_date";
    public static final String KEY_TOKEN_DAY_FREE_BASE = "token_day_free_base";
    public static final String KEY_TOKEN_DAY_X_BASE = "token_day_x_base";
    // v2.0: URL ikon situs muse.ai yang terakhir berhasil diunduh
    // (disimpan di PREF_SETTINGS, bukan per profil — satu situs, satu
    // ikon). File gambarnya files/muse_icon.png (lihat ProfileAvatar).
    public static final String KEY_MUSE_ICON_URL = "muse_icon_url";
    // Sekali jalan di v1.5: reset SEMUA profil ke BELUM LOGIN (hapus cookie
    // tersimpan + flag + timestamp + riwayat) — hitungan login v1.1-v1.4
    // terbukti tidak bisa dipercaya dan Wily memastikan belum ada yang login.
    public static final String KEY_MIGRATED_V15 = "migrated_v15_login_fix";
    // Sekali jalan di v2.1 (disimpan di PREF_SETTINGS, bukan per profil):
    // bersihkan kontaminasi SESI BOCOR antar profil (lihat
    // migrateV21SessionLeak) — cookie profil lain yang tersimpan di
    // profil yang salah + duplikat sesi yang sama di dua profil.
    public static final String KEY_MIGRATED_V21_SESSION_LEAK = "migrated_v21_session_leak";
    // Sekali jalan di v3.0 (disimpan di PREF_SETTINGS): bersihkan
    // duplikat persis dari string cookie tersimpan tiap profil
    // (migrateV30CookieDedup, BUG A) + hapus jumlah Token Gratis yang
    // tersimpan (migrateV30FreeTokenCount, BUG B — gratis tidak pernah
    // punya jumlah). Keduanya idempotent.
    public static final String KEY_MIGRATED_V30_COOKIE_DEDUP = "migrated_v30_cookie_dedup";
    public static final String KEY_MIGRATED_V30_FREE_TOKEN_COUNT = "migrated_v30_free_token_count";
    // v3.7 (ISOLASI): true sesudah cookie tersimpan profil ini
    // diimpor SEKALI ke folder data WebView prosesnya sendiri
    // (:spaceN). Sesudah itu BrowserActivity terisolasi TIDAK LAGI
    // menukar cookie — sesi hidup di foldernya sendiri.
    // JANGAN disalin copyProfilePrefs (slot yang dipakai ulang
    // harus impor ulang cookie profilnya sendiri, bukan mewarisi
    // sesi profil yang dihapus).
    public static final String KEY_V37_MIGRATED = "v37_isolated_migrated";
    // v3.7 (RESET COOKIE profil terisolasi): MainActivity hanya
    // menulis flag ini + broadcast hapus — CookieManager proses
    // utama TIDAK BOLEH disentuh (bukan cookie profil itu).
    // BrowserActivity terisolasi mengonsumsi flag ini saat dibuka
    // (hapus cookie di prosesnya sendiri) atau langsung bila hidup.
    public static final String KEY_RESET_REQUESTED = "reset_requested";
    // v3.18 (laporan Wily 19 Des 2026: login beberapa hari lalu
    // logout sendiri): stempel kapan snapshot cookie terakhir
    // disimpan dari panel + streak vonis INVALID auth/check +
    // penanda sesi berakhir. Satu 401 atas snapshot basi TIDAK
    // lagi membalik kartu (lihat LoginStatus.authCheckShould-
    // FlipInvalid); sesi yang benar-benar berakhir tampil jujur
    // "SESI BERAKHIR" di chip kartu, bukan diam-diam BELUM LOGIN.
    public static final String KEY_COOKIES_SAVED_AT = "cookies_saved_at";
    public static final String KEY_AUTH_INVALID_STREAK =
            "auth_invalid_streak";
    public static final String KEY_AUTH_INVALID_FIRST =
            "auth_invalid_first";
    public static final String KEY_SESSION_EXPIRED = "session_expired";
    // v3.7: broadcast hapus sesi profil (dipakai reset + hapus akun).
    public static final String ACTION_WIPE_PROFILE =
            "com.wily.musemulti.ACTION_WIPE_PROFILE";
    public static final String EXTRA_WIPE_PROFILE_ID = "wipe_profile_id";
    // v3.7: generasi daftar profil (PREF_SETTINGS, naik 1 tiap hapus
    // profil) — BrowserActivity/DiskusiActivity yang masih hidup
    // membandingkan generasi saat dibuat vs sekarang di onResume;
    // bila berubah (id profil bergeser sesudah hapus), browser itu
    // menutup sendiri supaya tidak menulis cookie ke profil yang
    // salah (sesi profil k+1 tidak boleh menimpa profil k+2).
    public static final String KEY_PROFILE_GEN = "profile_generation";
    // v3.7: request code SAF cadangan/pulihkan profil.
    private static final int REQ_BACKUP_CREATE = 2001;
    private static final int REQ_BACKUP_OPEN = 2002;
    // v3.0 (MIKROFON): true sesudah permintaan izin runtime media
    // PERTAMA — dipakai BrowserActivity untuk membedakan "belum pernah
    // ditanya" dari "ditolak permanen" (lihat FileChooserHelper).
    public static final String KEY_MEDIA_PERM_ASKED = "media_perm_asked";
    // Pengaturan global (bukan per profil): jumlah profil saat ini.
    public static final String PREF_SETTINGS = "muse_multi_settings";
    // v1.5: jumlah profil, default 5 (data lama tetap kebawa). Tiap ketuk
    // "+ TAMBAH PROFIL" menambah 1, tanpa batas.
    public static final String KEY_PROFILE_COUNT = "profile_count";
    // v1.5 tema: "system" (default, ikuti sistem HP) / "dark" / "light".
    public static final String KEY_THEME = "theme";
    // v3.4: kunci proxy — node + tes di prefs pengaturan; penetapan
    // per-profil di prefs profil; kredensial node HANYA lokal di HP.
    public static final String KEY_PROXY_ENABLED = "proxy_enabled";
    public static final String KEY_PROXY_NODES = "proxy_nodes";
    public static final String KEY_PROXY_TESTS = "proxy_tests";
    public static final String KEY_PROXY_NODE = "proxy_node";
    // v2.3: id profil yang sedang dibuka di browser (ditulis
    // BrowserActivity.onCreate + switchProfile, dihapus di onDestroy) —
    // kartu profil itu menampilkan "(aktif)" realtime di halaman awal.
    public static final String KEY_ACTIVE_PROFILE = "active_profile";
    // v3.21: kategori daftar akun beranda (chip Semua/Login/Belum
    // Login/Token Terbanyak/Gratis Penuh/Custom) + ambang Custom
    // dalam juta token Tambahan — pilihan Wily tersimpan di
    // pengaturan, selamat install timpa (StateStore yang sama).
    public static final String KEY_HOME_CATEGORY = "home_category";
    public static final String KEY_HOME_CUSTOM_MIN_M =
            "home_custom_min_m";
    public static final String HOME_URL = "https://muse.ai";

    // Palet tema v1.5 — field instance (bukan static final) supaya bisa
    // ganti MALAM/SIANG/SYSTEM. MALAM = palet pixel lama; SIANG = terang
    // (latar putih/abu muda, kartu putih, teks gelap, hijau tua #16A34A
    // supaya kontras tetap terbaca). Diisi resolveTheme() di onCreate.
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
    private int RED_BORDER;
    private int RED_BG;
    private int PRIMARY_BTN_TEXT;
    // v2.2: scrim di atas background gambar, di bawah konten — hitam 33%
    // di MALAM, putih 28% di SIANG (lihat resolveTheme). Diisi resolveTheme().
    private int SCRIM;
    private boolean appliedDark;
    private ImageButton themeBtn;
    // v2.0: logo header = IKON MUSE ASLI (ImageView) bila file
    // files/muse_icon.png ada, huruf "M" (TextView) bila tidak ada.
    private ImageView headerLogoImg;
    private TextView headerLogoText;
    // v2.1: wadah logo header — latarnya diterapkan ulang di
    // refreshHeaderLogo() supaya ikut tema (gelap di MALAM/SYSTEM-gelap,
    // terang di SIANG); ikon di dalamnya dibuat transparan di bagian
    // putihnya (whiteToTransparent) supaya tidak menutupi kotak.
    private android.widget.FrameLayout headerLogoBox;
    // v1.7: background gambar (wallpaper anime) + scrim. Bitmap di-decode
    // sekali di onCreate dan di-recycle di onDestroy.
    private Bitmap bgBitmap;

    private LinearLayout listContainer;
    private ScrollView homeScroll; // v3.21: jaga posisi scroll rebuild
    private LinearLayout categoryContainer; // v3.21: chip kategori
    private String searchQuery = ""; // v3.19: filter cari profil
    private Button lockBtnRef; // v3.19: label kunci disegarkan
    private LinearLayout summaryContainer;
    private TextView titleSub;
    // v1.9: seksi STATISTIK di bawah daftar profil — wadah + teks total
    // waktu login yang ikut berdetak tiap 1 detik (lihat buildStatsSection
    // dan updateLoginTimers). Angka lainnya dihitung ulang tiap
    // buildProfileCards dari data lokal nyata (bukan contoh).
    private LinearLayout statsContainer;
    private TextView statsTotalLoginTime;
    // v1.9: pilih avatar manual — kode request pemilih gambar sistem
    // + profil yang avatarnya sedang dipilih (disimpan karena
    // onActivityResult tidak membawa id profil).
    private static final int REQ_PICK_AVATAR = 1001;
    private int pendingAvatarProfile = -1;
    // v3.0: AUTO-REFRESH TOKEN + RESET 60 DETIK di halaman awal —
    // WebView tersembunyi 1x1 INVISIBLE yang memuat halaman Penggunaan
    // tiap profil yang login dengan cookie tersimpannya, lalu memakai
    // TOKEN_JS yang SAMA dengan BrowserActivity. Satu executor
    // berurutan (Handler + antrean), dibatalkan bila browser dibuka /
    // activity dijeda, cookie aktif dipulihkan di finally.
    // Lihat startTokenRefreshCycle / scheduleTokenRefresh.
    private FrameLayout rootFrame;
    private WebView refreshWebView;
    private final Handler refreshHandler = new Handler();
    private boolean refreshRunning = false;
    private boolean refreshCancelled = false;
    private long refreshLastTime = 0;
    private final java.util.ArrayList<Integer> refreshQueue =
            new java.util.ArrayList<Integer>();
    private int refreshSeq = 0;
    private String refreshSavedCookies = "";
    private static final long TOKEN_REFRESH_INTERVAL_MS = TokenRealtime.HOME_INTERVAL_MS; // v3.20: 15 detik foreground
    private static final long TOKEN_REFRESH_TIMEOUT_MS = 15000;
    private static final long TOKEN_REFRESH_SCAN_DELAY_MS = 1500;
    private static final int TOKEN_REFRESH_MAX_SCANS = 2;
    private int refreshScans = 0;
    // v3.2: data token dianggap BASI bila lebih tua dari 15 detik —
    // kembali dari chat langsung refresh sekali, jangan tunggu tick
    // 60 detik (lihat isAnyTokenDataStale).
    private static final long TOKEN_DATA_STALE_MS = TokenRealtime.STALE_MS; // v3.20: 8 detik
    // v3.2: batas waktu SATU profil dalam satu siklus (semua kandidat
    // URL) — watchdog tidak boleh menyeret satu profil berlama-lama.
    private static final long REFRESH_PROFILE_MAX_MS = 45000;
    private final Runnable refreshTickRunnable = new Runnable() {
        @Override public void run() {
            startTokenRefreshCycle();
        }
    };
    // Timer login realtime v1.5: Handler 1 detik untuk box "Total Waktu
    // Login" STATISTIK (updateLoginTimers) — daftar kartu TIDAK di-rebuild
    // supaya tidak kedip dan scroll tidak reset.
    // v2.8: map timerViews/uptimeViews DIHAPUS bersama baris LOGIN/UPTIME
    // kartu — timer per-detik kini hanya untuk STATISTIK, bukan kartu.
    private final Handler timerHandler = new Handler();
    private String lastTokenFingerprint = "";
    private final Runnable timerRunnable = new Runnable() {
        @Override public void run() {
            updateLoginTimers();
            // v3.20: kartu token LIVE — proses panel (:spaceN) bisa
            // menulis nilai token baru kapan saja (sesudah balasan
            // chat); sidik jari dicek tiap detik, berubah = kartu +
            // STATISTIK langsung ikut tanpa buka ulang halaman.
            String fp = tokenFingerprint();
            if (!fp.equals(lastTokenFingerprint)) {
                boolean first = lastTokenFingerprint.isEmpty();
                lastTokenFingerprint = fp;
                if (!first && refreshForeground) {
                    buildProfileCards();
                    refreshStatsSection();
                }
            }
            timerHandler.postDelayed(this, 1000);
        }
    };

    /** Sidik jari nilai tampil semua profil (deteksi berubah
     *  antar-proses). v3.21: bukan token saja — status login,
     *  waktu login, sesi berakhir, nama, dan jumlah profil ikut,
     *  supaya urutan "yang baru login di atas" + kategori token
     *  berubah REALTIME saat panel (:spaceN) menulis perubahan,
     *  tanpa refresh manual. */
    private String tokenFingerprint() {
        StringBuilder sb = new StringBuilder();
        sb.append(getProfileCount()).append('#');
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            sb.append(isProfileLoggedIn(i) ? 1 : 0).append(',')
              .append(p.getLong(KEY_LOGIN_SINCE, 0)).append(',')
              .append(p.getLong(KEY_LAST_LOGIN_MILLIS, 0)).append(',')
              .append(p.getBoolean(KEY_SESSION_EXPIRED, false)
                      ? 1 : 0).append(',')
              .append(getProfileName(i)).append(',')
              .append(p.getInt(KEY_TOKEN_PCT, -1)).append(',')
              .append(p.getLong(KEY_TOKEN_X_COUNT, -1)).append(',')
              .append(p.getInt(KEY_TOKEN_X_PCT, -1)).append(',')
              .append(p.getLong(KEY_TOKEN_SYNC_TIME, 0)).append(';');
        }
        return sb.toString();
    }

    /**
     * v2.1: BUNGKUS base context supaya Activity MELAPORKAN uiMode night
     * SUNGGUHAN ke Resources/WebView. Bukti HP Wily (video 4 Des 2026
     * ~06:09 WIB, v2.0): chrome aplikasi ikut tema dengan benar, tapi
     * halaman web hanya gelap 1 frame lalu putih lagi — native darkening
     * TIDAK PERNAH aktif karena aplikasi hanya mengganti warna manual,
     * bukan night mode sungguhan. Dengan wrap ini, uiMode yang dilihat
     * WebView (dan Resources Activity) adalah hasil keputusan tema:
     * MALAM -> NIGHT_YES, SIANG -> NIGHT_NO, SYSTEM -> ikut perangkat.
     * Dipanggil dari attachBaseContext (sebelum onCreate) — WebView yang
     * dibuat di onCreate langsung melihat config yang benar, jadi
     * setAlgorithmicDarkeningAllowed(true) di API 33+ BENAR-BENAR
     * menggelapkan halaman sejak awal load.
     */
    public static Context wrapNightContext(Context base) {
        try {
            String m = settingsPrefs(base)
                    .getString(KEY_THEME, "system");
            Configuration config = new Configuration(
                    base.getResources().getConfiguration());
            int sysNight = config.uiMode & Configuration.UI_MODE_NIGHT_MASK;
            boolean wantDark = ProfileStats.resolveDark(
                    m, sysNight == Configuration.UI_MODE_NIGHT_YES);
            int newNight = wantDark ? Configuration.UI_MODE_NIGHT_YES
                    : Configuration.UI_MODE_NIGHT_NO;
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                    | newNight;
            return base.createConfigurationContext(config);
        } catch (Exception e) {
            return base; // gagal membungkus — lanjut tanpa night mode.
        }
    }

    /** v2.1: True bila PERANGKAT sedang mode gelap — dibaca dari konteks
     *  aplikasi yang TIDAK dibungkus (nilai sistem yang hidup, bukan
     *  salinan beku dari attachBaseContext). Dipakai cabang SYSTEM di
     *  isDarkTheme() supaya perubahan tema sistem saat dijeda tetap
     *  terdeteksi di onResume. */
    public static boolean isSystemDark(Context ctx) {
        try {
            int night = ctx.getApplicationContext().getResources()
                    .getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            return night == Configuration.UI_MODE_NIGHT_YES;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(wrapNightContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resolveTheme();
        // v3.7: kunci PIN aktif + sesi sudah lewat 3 menit tidak
        // dipakai -> layar kunci dulu. MainActivity ditutup supaya
        // tidak ada jalan masuk tanpa kunci; LockActivity membuka
        // MainActivity lagi sesudah PIN benar.
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        // v3.5: jadwalkan sinkronisasi token latar belakang
        // (JobScheduler, minimum Android ~15 menit — JUJUR di UI,
        // ini batas Android bukan bug). Idempotent.
        TokenSyncScheduler.schedule(this);
        // v2.3: proses baru = tidak ada browser yang terbuka — hapus
        // penanda aktif basi (mis. proses mati saat browser terbuka).
        // BrowserActivity yang masih hidup menulis ulang penandanya
        // sendiri di onCreate.
        // v3.19: penanda aktif TIDAK dihapus di sini — Browser :spaceN
        // bisa masih hidup saat Main dibuat ulang (audit). Browser
        // hanya menghapus penandanya sendiri saat ditutup.

        // v1.7: FrameLayout — background gambar di DASAR, scrim di atasnya,
        // ScrollView (konten) paling atas. Urutan addView menentukan
        // z-order: yang ditambahkan belakangan tampil di depan.
        FrameLayout frame = new FrameLayout(this);
        rootFrame = frame; // v3.0: wadah WebView refresh tersembunyi
        ImageView bgView = new ImageView(this);
        bgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgBitmap = loadBackgroundBitmap();
        if (bgBitmap != null) bgView.setImageBitmap(bgBitmap);
        frame.addView(bgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        View scrimView = new View(this);
        scrimView.setBackgroundColor(SCRIM);
        frame.addView(scrimView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        homeScroll = scroll;
        // Transparan (bukan BG lagi) supaya gambar + scrim terlihat.
        scroll.setBackgroundColor(0x00000000);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(16), dp(12), dp(24)); // v3.21: ramping, grid 2 kolom
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(frame);

        // Header pixel v1.2: logo M kotak + judul + sub, sebaris dan rapi.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        // v2.0: logo header = IKON MUSE ASLI (foto ikon situs, 56x56)
        // bila files/muse_icon.png ada; huruf "M" bila belum ada / gagal
        // unduh. Wadah FrameLayout supaya gambar + fallback "M" menempati
        // posisi yang sama (seperti avatarContainer ProfileAvatar).
        FrameLayout logoBox = new FrameLayout(this);
        logoBox.setBackground(avatarBg());
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        logoLp.setMargins(0, 0, dp(12), 0);
        logoBox.setLayoutParams(logoLp);
        ImageView logoImg = new ImageView(this);
        logoImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logoImg.setVisibility(View.GONE);
        FrameLayout.LayoutParams logoImgLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        int logoMargin = dp(2);
        logoImgLp.setMargins(logoMargin, logoMargin, logoMargin, logoMargin);
        logoImg.setLayoutParams(logoImgLp);
        logoBox.addView(logoImg);
        headerLogoImg = logoImg;
        TextView logo = new TextView(this);
        logo.setText("M");
        logo.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        logo.setTextSize(24);
        logo.setTextColor(GREEN);
        logo.setGravity(Gravity.CENTER);
        logo.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        logoBox.addView(logo);
        headerLogoText = logo;
        headerLogoBox = logoBox;
        header.addView(logoBox);
        refreshHeaderLogo();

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

        titleSub = new TextView(this);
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

        // Tombol proxy v3.4 di header, di kiri tombol tema: 48dp, ikon
        // globe; membuka halaman Proxy (pool node + penetapan per-profil).
        // Judul tetap weight 1, tidak tertutup tombol (dua tombol 48dp
        // + margin muat di 390px: judul ~200dp + 104dp tombol).
        ImageButton proxyButton = new ImageButton(this);
        proxyButton.setImageResource(R.drawable.ic_proxy);
        proxyButton.setColorFilter(GREEN);
        proxyButton.setBackground(outlineBtnBg(BORDER));
        proxyButton.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams proxyLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        proxyLp.setMargins(dp(8), 0, 0, 0);
        proxyButton.setLayoutParams(proxyLp);
        proxyButton.setContentDescription("Proxy");
        proxyButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ProxyActivity.class));
            }
        });
        header.addView(proxyButton);

        // Tombol VPN v3.5 di header, di kiri tombol tema (di kanan
        // tombol proxy): 48dp, ikon perisai; membuka halaman VPN
        // GRATIS (VPNGate, pilih negara). Tiga tombol 48dp + logo
        // 56dp muat di 390px (judul weight 1 + ellipsize sebagai
        // pengaman bila mepet).
        ImageButton vpnButton = new ImageButton(this);
        vpnButton.setImageResource(R.drawable.ic_vpn);
        vpnButton.setColorFilter(GREEN);
        vpnButton.setBackground(outlineBtnBg(BORDER));
        vpnButton.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams vpnLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        vpnLp.setMargins(dp(8), 0, 0, 0);
        vpnButton.setLayoutParams(vpnLp);
        vpnButton.setContentDescription("VPN Gratis");
        vpnButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, VpnActivity.class));
            }
        });
        header.addView(vpnButton);

        // Tombol tema v1.5 di pojok kanan atas header: 48dp, ikon vector
        // (bulan/matahari/otomatis), tidak menutupi judul (judul weight 1).
        ImageButton themeButton = new ImageButton(this);
        themeButton.setImageResource(themeIconRes());
        themeButton.setColorFilter(GREEN);
        themeButton.setBackground(outlineBtnBg(BORDER));
        themeButton.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        themeLp.setMargins(dp(8), 0, 0, 0);
        themeButton.setLayoutParams(themeLp);
        themeButton.setContentDescription("Tema: " + themeMode());
        themeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleTheme(); }
        });
        themeBtn = themeButton;
        header.addView(themeButton);
        root.addView(header);

        View bar = new View(this);
        bar.setBackgroundColor(GREEN);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(64), dp(4));
        barLp.setMargins(0, dp(12), 0, dp(12));
        bar.setLayoutParams(barLp);
        root.addView(bar);

        TextView sub = new TextView(this);
        // v3.7: jujur soal isolasi — profil 1–7 terisolasi per proses
        // (sesi tidak bisa bocor); profil 8+ jalan bersama seperti
        // dulu. HP Android < 9 tidak mendukung isolasi sama sekali.
        sub.setText(MuseMultiApp.isIsolationSupported()
                ? "Profil 1–7 terisolasi per proses — sesi tidak bisa bocor antar profil. Profil 8+ jalan bersama seperti dulu."
                : "HP ini (Android di bawah 9) tidak mendukung isolasi proses — semua profil jalan bersama seperti dulu.");
        sub.setTextSize(13);
        sub.setTextColor(MUTED);
        sub.setPadding(0, 0, 0, dp(14));
        root.addView(sub);

        // v3.7: baris aksi cepat di bawah header — Ruangan Diskusi +
        // Kunci. Tombol ke-4 di header (390px) TIDAK muat (logo 56dp
        // + judul + 4 tombol 48dp), jadi di sini: dua tombol 48dp
        // sebaris, lebar penuh, ikon SVG + warna sesuai konteks.
        // v3.14: kembali ke nama Ruangan Diskusi (halaman Ruangan
        // Virtual v3.12 dihapus atas permintaan Wily).
        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams quickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        quickLp.setMargins(0, 0, 0, dp(14));
        quickRow.setLayoutParams(quickLp);

        Button diskusiBtn = new Button(this);
        diskusiBtn.setText("RUANGAN DISKUSI");
        diskusiBtn.setTextSize(12);
        diskusiBtn.setBackground(outlineBtnBg(GREEN));
        styleButton(diskusiBtn, GREEN);
        diskusiBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_group, GREEN), null, null, null);
        diskusiBtn.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams diskusiLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        diskusiLp.setMargins(0, 0, dp(8), 0);
        diskusiBtn.setLayoutParams(diskusiLp);
        diskusiBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                DiskusiActivity.launchRoom(MainActivity.this);
            }
        });
        quickRow.addView(diskusiBtn);

        final Button lockBtn = new Button(this);
        lockBtnRef = lockBtn;
        lockBtn.setText(LockStore.isEnabled(this) ? "KUNCI: AKTIF" : "KUNCI");
        lockBtn.setTextSize(12);
        lockBtn.setBackground(outlineBtnBg(
                LockStore.isEnabled(this) ? AMBER : BORDER));
        styleButton(lockBtn, LockStore.isEnabled(this) ? AMBER : TEXT);
        lockBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_lock,
                        LockStore.isEnabled(this) ? AMBER : TEXT),
                null, null, null);
        lockBtn.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        lockBtn.setLayoutParams(lockLp);
        lockBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLockDialog();
            }
        });
        quickRow.addView(lockBtn);
        root.addView(quickRow);

        // Kartu ringkasan — diisi ulang di buildProfileCards().
        summaryContainer = new LinearLayout(this);
        summaryContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(summaryContainer);

        // v3.19: cari profil (nama) — berguna saat akun sudah banyak.
        EditText searchBox = new EditText(this);
        searchBox.setHint("Cari profil…");
        searchBox.setTextSize(14);
        searchBox.setTextColor(TEXT);
        searchBox.setHintTextColor(MUTED);
        searchBox.setSingleLine(true);
        searchBox.setBackground(outlineBtnBg(BORDER));
        searchBox.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        searchLp.setMargins(0, 0, 0, dp(12));
        searchBox.setLayoutParams(searchLp);
        searchBox.setContentDescription("Cari profil");
        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {
                searchQuery = c == null ? "" : c.toString().trim()
                        .toLowerCase(Locale.US);
                buildProfileCards();
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });
        root.addView(searchBox);

        // v3.21: chip kategori di atas daftar akun (permintaan
        // Wily 29 Des 2026) — Semua/Login/Belum Login/Token
        // Terbanyak/Gratis Penuh/Custom, bisa digeser horizontal,
        // pilihan tersimpan + realtime mengikuti token/login.
        HorizontalScrollView catScroll = new HorizontalScrollView(this);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams catScrollLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        catScrollLp.setMargins(0, 0, 0, dp(12));
        catScroll.setLayoutParams(catScrollLp);
        categoryContainer = new LinearLayout(this);
        categoryContainer.setOrientation(LinearLayout.HORIZONTAL);
        catScroll.addView(categoryContainer);
        root.addView(catScroll);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        // Tombol tambah profil (v1.5, tanpa batas): di bawah daftar, gaya pixel.
        Button addBtn = new Button(this);
        addBtn.setText("TAMBAH PROFIL");
        addBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_plus, GREEN), null, null, null);
        addBtn.setCompoundDrawablePadding(dp(8));
        addBtn.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        addBtn.setAllCaps(false);
        addBtn.setTextSize(14);
        addBtn.setTextColor(GREEN);
        GradientDrawable addBg = new GradientDrawable();
        addBg.setColor(CARD);
        addBg.setStroke(dp(2), GREEN);
        addBg.setCornerRadius(dp(12));
        addBtn.setBackground(addBg);
        addBtn.setMinHeight(0);
        addBtn.setMinimumHeight(0);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        addLp.setMargins(0, dp(2), 0, 0);
        addBtn.setLayoutParams(addLp);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (getProfileCount() >= 50) {
                    Toast.makeText(MainActivity.this,
                            "Batas 50 profil tercapai.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                int n = getProfileCount() + 1;
                settingsPrefs(MainActivity.this)
                        .edit().putInt(KEY_PROFILE_COUNT, n).apply();
                markMigrated(n); // v3.19: profil baru jangan kena migrasi lama
                Toast.makeText(MainActivity.this,
                        "Akun Muse " + n + " ditambah", Toast.LENGTH_SHORT).show();
                buildProfileCards();
            }
        });
        root.addView(addBtn);

        // v3.7: baris cadangan — di bawah TAMBAH PROFIL. Cadangan HANYA
        // metadata profil (nama + urutan), TIDAK PERNAH cookie/sesi
        // (ditulis jelas di dialog + nama file). Pulihkan = tambah
        // profil dengan nama dari cadangan (sesi tetap kosong — login
        // ulang per profil).
        LinearLayout backupRow = new LinearLayout(this);
        backupRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams backupLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        backupLp.setMargins(0, dp(10), 0, 0);
        backupRow.setLayoutParams(backupLp);

        Button backupBtn = new Button(this);
        backupBtn.setText("CADANGKAN");
        backupBtn.setTextSize(12);
        backupBtn.setBackground(outlineBtnBg(BORDER));
        styleButton(backupBtn, TEXT);
        backupBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_refresh, TEXT), null, null, null);
        backupBtn.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams backupBtnLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        backupBtnLp.setMargins(0, 0, dp(8), 0);
        backupBtn.setLayoutParams(backupBtnLp);
        backupBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exportBackup();
            }
        });
        backupRow.addView(backupBtn);

        Button restoreBtn = new Button(this);
        restoreBtn.setText("PULIHKAN");
        restoreBtn.setTextSize(12);
        restoreBtn.setBackground(outlineBtnBg(BORDER));
        styleButton(restoreBtn, TEXT);
        restoreBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(R.drawable.ic_refresh, TEXT), null, null, null);
        restoreBtn.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams restoreBtnLp = new LinearLayout.LayoutParams(
                0, dp(48), 1f);
        restoreBtn.setLayoutParams(restoreBtnLp);
        restoreBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                importBackup();
            }
        });
        backupRow.addView(restoreBtn);
        root.addView(backupRow);

        // v1.9: seksi STATISTIK — di bawah daftar profil + tombol TAMBAH
        // PROFIL, di atas footer disclaimer. Diisi buildStatsSection().
        statsContainer = new LinearLayout(this);
        statsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(statsContainer);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.setMargins(0, dp(6), 0, dp(12));
        divider.setLayoutParams(divLp);
        root.addView(divider);

        TextView disclaimer = new TextView(this);
        disclaimer.setText("Bukan aplikasi resmi Meta/Muse. Login manual, " +
                "tanpa password tersimpan. Sesi hanya tersimpan lokal di HP ini. " +
                "Jangan bagikan APK ini beserta datanya ke orang lain.");
        disclaimer.setTextSize(12);
        disclaimer.setTextColor(MUTED);
        root.addView(disclaimer);

        // v3.0: footer aplikasi di PALING BAWAH konten scroll — di bawah
        // disclaimer, di atas segalanya tidak ada lagi. Lihat buildFooter.
        buildFooter(root);

        migrateLegacyCookieStatus();
        migrateV14LoginStatus();
        migrateV15LoginStatus();
        migrateV21SessionLeak();
        migrateV30CookieDedup();
        migrateV30FreeTokenCount();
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
    // v3.21 (permintaan Wily 29 Des 2026: "data awas hilang
    // kalau ditimpa"): migrasi destruktif lama DIPENSIUNKAN.
    // Migrasi v1.3/v1.4/v1.5/v2.1 dulu menghapus cookie/flag/
    // riwayat profil yang flag migrasinya belum terpasang —
    // jalur yang bisa menghapus login sungguhan saat install
    // timpa (mis. profil ditambah di versi lama lalu login
    // sebelum flag terpasang). Sekarang hanya flag yang
    // dipasang; data profil TIDAK PERNAH dihapus migrasi.
    // Deteksi login dua sinyal + vonis terjaga v3.18 yang
    // menentukan status, bukan penghapusan data.
    private void migrateLegacyCookieStatus() {
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            if (!p.getBoolean(KEY_MIGRATED_V13, false)) {
                p.edit().putBoolean(KEY_MIGRATED_V13, true).apply();
            }
        }
    }

    /**
     * Migrasi v1.4 (sekali jalan, flag TERPISAH dari v1.3): DIPENSIUNKAN v3.21 — hanya memasang flag, tidak menghapus data (lihat migrateLegacyCookieStatus). evaluasi ulang
     * SEMUA profil dengan LoginStatus yang diperketat. Penyebab bug v1.3:
     * profil M5 menyimpan cookie anonim yang lolos penanda longgar v1.3
     * ("muse"/"user"/"access"), jadi migrasi v1.3 menilainya login dan
     * tidak menghapusnya — dan karena flag v1.3 sudah terlanjur true,
     * profil itu tidak pernah dievaluasi ulang lagi. Migrasi ini jalan
     * walau migrasi v1.3 sudah selesai. "Terakhir dibuka" dan URL terakhir
     * TIDAK dihapus (boleh tetap). Profil yang memang sudah login beneran
     * (ada cookie penanda login menurut LoginStatus v1.4) tidak disentuh.
     */
    private void migrateV14LoginStatus() {
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            if (!p.getBoolean(KEY_MIGRATED_V14, false)) {
                p.edit().putBoolean(KEY_MIGRATED_V14, true).apply();
            }
        }
    }

    /**
     * Migrasi v1.5 (sekali jalan, flag TERPISAH): RESET TOTAL ke BELUM LOGIN. DIPENSIUNKAN v3.21 — hanya memasang flag, tidak menghapus data (lihat migrateLegacyCookieStatus).
     * Hitungan login v1.1-v1.4 terbukti tidak bisa dipercaya (screenshot
     * 19:31 WIB: v1.4 masih "1/5 LOGIN" padahal Wily memastikan belum ada
     * yang login), jadi cookie tersimpan + flag + timestamp + riwayat SEMUA
     * profil dihapus. "Terakhir dibuka" dan URL terakhir dipertahankan.
     * Profil yang memang sudah login tinggal login ulang sekali.
     */
    private void migrateV15LoginStatus() {
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            if (!p.getBoolean(KEY_MIGRATED_V15, false)) {
                p.edit().putBoolean(KEY_MIGRATED_V15, true).apply();
            }
        }
    }

    /**
     * Migrasi v2.1 (sekali jalan, flag di PREF_SETTINGS): DIPENSIUNKAN v3.21 — hanya memasang flag, tidak menghapus data (lihat migrateLegacyCookieStatus). bersihkan
     * kontaminasi BUG SESI BOCOR (bukti HP Wily 4 Des 2026 ~06:18 WIB —
     * buka "Akun Muse 2" yang kosong malah langsung login sebagai
     * Muse 1; Total Cookie jadi dobel 15+15=30). Penyebab: onCreate
     * BrowserActivity dulu langsung restoreCookies -> load TANPA
     * clearWebViewData dulu, padahal CookieManager adalah singleton
     * se-proses — WebView baru mewarisi cookie profil sebelumnya, lalu
     * saveCookies menyimpan sesi bocor itu ke profil yang salah.
     * Dua langkah (KEDUANYA perlu — langkah (a) saja TIDAK cukup karena
     * kebocoran itu sudah terlanjur membalik flag login Muse 2 jadi
     * confirmed=true):
     * (a) Profil yang BELUM login-confirmed tapi punya KEY_COOKIES:
     *     hapus KEY_COOKIES-nya (itu kontaminasi atau cookie anonim
     *     pengunjung; login asli berstatus confirmed jadi aman).
     * (b) DEDUP sesi identik: dua profil atau lebih yang KEY_COOKIES-nya
     *     SAMA PERSIS (sesi yang sama bocor ke profil lain — cookie sesi
     *     itu unik per akun, jadi kesamaan persis = kontaminasi):
     *     pertahankan profil dengan login paling AWAL (KEY_LOGIN_SINCE /
     *     KEY_LAST_LOGIN_MILLIS terkecil, lalu id terkecil); profil lain
     *     dibersihkan (cookie + flag login + timestamp + riwayat + data
     *     token + avatar OTOMATIS). Avatar MANUAL milik pengguna TIDAK
     *     dihapus. Nama custom + URL terakhir + "terakhir dibuka"
     *     dipertahankan. Sesudah migrasi ini + perbaikan onCreate,
     *     kebocoran tidak bisa terjadi lagi.
     */
    private void migrateV21SessionLeak() {
        StateStore sp = settingsPrefs(this);
        if (!sp.getBoolean(KEY_MIGRATED_V21_SESSION_LEAK, false)) {
            sp.edit().putBoolean(KEY_MIGRATED_V21_SESSION_LEAK,
                    true).apply();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // v3.7: kunci ulang sesudah 3 menit tidak dipakai — cek di
        // onResume (kembali dari browser / aplikasi lain). touchSession
        // di bawah memperbarui "terakhir dipakai" supaya sesi tidak
        // kedaluwarsa di tengah pemakaian.
        if (LockStore.needsLock(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_UNLOCK);
            startActivity(lock);
            finish();
            return;
        }
        LockStore.touchSession(this);
        // SYSTEM auto-detect: kalau tema sistem berubah saat aplikasi
        // dijeda, terapkan ulang dengan recreate().
        if (appliedDark != isDarkTheme()) {
            recreate();
            return;
        }
        // v2.0: ikon header bisa saja baru selesai diunduh saat pengguna
        // kembali dari browser — segarkan tampilannya.
        refreshHeaderLogo();
        buildProfileCards();
        startLoginTimer();
        // v3.0: refresh token + reset sekali bila sudah >60 detik sejak
        // refresh terakhir (atau belum pernah) — lalu tiap 60 detik
        // selama halaman awal tampil (lihat scheduleTokenRefresh).
        // v3.2: kembali dari chat juga langsung refresh bila data token
        // sudah lebih tua dari 15 detik (isAnyTokenDataStale).
        scheduleTokenRefresh();
        // v3.17: validasi sesi ke server (POST /api/auth/check) —
        // bacaan login halaman awal akurat + realtime walau panel
        // belum dibuka lagi (lihat validateSessionsOnResume).
        validateSessionsOnResume();
    }

    // v3.17: throttle validasi sesi per profil (statis supaya
    // recreate ganti tema tidak mengulang request).
    private static final java.util.Map<Integer, Long> lastSessionValidate =
            new java.util.concurrent.ConcurrentHashMap<Integer, Long>();
    private static final long SESSION_VALIDATE_MIN_GAP_MS = 60000;

    /**
     * v3.17 — VALIDASI SESI SERVER di halaman awal (akurasi login
     * realtime, laporan Wily 12 Des 2026: akun 3 sudah login tapi
     * bacaan masih BELUM LOGIN).
     *
     * Untuk tiap profil yang punya cookie sesi hatch_sess, tanya
     * server (TokenRestClient.validateSession, POST
     * /api/auth/check, pola museai-acp/alphacode) di thread latar,
     * maks sekali per 60 detik per profil. HANYA vonis tegas yang
     * membalik flag:
     *  - VALID + flag false -> login_confirmed=true + login_since
     *    + catat riwayat (login memang terjadi; panel mungkin
     *    melewatkannya karena login SPA tanpa load penuh).
     *  - INVALID (401) + flag true -> login_confirmed=false +
     *    hapus login_since (sesi kedaluwarsa/dicabut).
     *  - UNKNOWN (jaringan/404/5xx/HTML) -> TIDAK berubah.
     * v3.18 (laporan Wily 19 Des 2026: logout sendiri sesudah
     * beberapa hari): SATU 401 TIDAK LAGI membalik kartu.
     * Snapshot cookie profil yang tidak dibuka berhari-hari bisa
     * basi (hatch_sess terotasi di folder panelnya sendiri) —
     * 401 atas snapshot basi bukan bukti sesi panel mati.
     * INVALID kini dihitung streak-nya (KEY_AUTH_INVALID_*) dan
     * hanya membalik sesudah koroborasi LoginStatus.authCheck-
     * ShouldFlipInvalid (snapshot segar: 2x berjarak >=5 menit;
     * snapshot basi: 3x membentang >=24 jam). VALID mereset
     * streak + penanda sesi berakhir. Flip INVALID yang lolos
     * koroborasi menyetel KEY_SESSION_EXPIRED supaya chip kartu
     * jujur "SESI BERAKHIR — LOGIN LAGI". Bukti halaman panel
     * tetap membalik status realtime seperti v3.17.
     * Sesudah ada yang berubah: kartu dibangun ulang + refresh
     * token dijadwalkan (profil yang baru terkonfirmasi langsung
     * ikut auto-token). State dibaca/ditulis segar lewat
     * StateStore, jadi tidak ada cache proses yang basi.
     */
    private void validateSessionsOnResume() {
        final int total = getProfileCount();
        final long now = System.currentTimeMillis();
        final java.util.ArrayList<Integer> due =
                new java.util.ArrayList<Integer>();
        for (int i = 1; i <= total; i++) {
            String cookies = prefs(i).getString(KEY_COOKIES, "");
            if (!LoginStatus.hasSessionCookie(cookies)) continue;
            Long last = lastSessionValidate.get(i);
            if (last != null && now - last < SESSION_VALIDATE_MIN_GAP_MS) {
                continue;
            }
            lastSessionValidate.put(i, now);
            due.add(i);
        }
        if (due.isEmpty()) return;
        new Thread(new Runnable() {
            @Override public void run() {
                boolean changed = false;
                for (int id : due) {
                    int verdict = TokenRestClient.validateSession(
                            MainActivity.this, id);
                    if (verdict == TokenRestClient.SESSION_UNKNOWN) {
                        continue;
                    }
                    StateStore p = prefs(id);
                    boolean was = p.getBoolean(KEY_LOGIN_CONFIRMED, false);
                    long nowMs = System.currentTimeMillis();
                    if (verdict == TokenRestClient.SESSION_VALID) {
                        // Sesi sah: streak INVALID + penanda sesi
                        // berakhir selalu direset (v3.18).
                        StateStore.Editor e = p.edit()
                                .remove(KEY_AUTH_INVALID_STREAK)
                                .remove(KEY_AUTH_INVALID_FIRST)
                                .remove(KEY_SESSION_EXPIRED);
                        if (!was) {
                            e.putBoolean(KEY_LOGIN_CONFIRMED, true)
                                    .putLong(KEY_LOGIN_SINCE, nowMs);
                            recordLoginEvent(MainActivity.this, id);
                            changed = true;
                        }
                        e.apply();
                    } else if (verdict
                            == TokenRestClient.SESSION_INVALID && was) {
                        // v3.18: satu 401 tidak membalik kartu —
                        // hitung streak, balik hanya sesudah
                        // koroborasi (snapshot basi berhari-hari
                        // bisa 401 padahal sesi panel sehat).
                        int streak = p.getInt(KEY_AUTH_INVALID_STREAK, 0);
                        long first = p.getLong(KEY_AUTH_INVALID_FIRST, 0);
                        if (streak <= 0 || first <= 0) {
                            streak = 1;
                            first = nowMs;
                        } else {
                            streak++;
                        }
                        long savedAt = p.getLong(KEY_COOKIES_SAVED_AT, 0);
                        if (LoginStatus.authCheckShouldFlipInvalid(
                                streak, first, nowMs, savedAt)) {
                            p.edit().putBoolean(KEY_LOGIN_CONFIRMED,
                                            false)
                                    .remove(KEY_LOGIN_SINCE)
                                    .remove(KEY_AUTH_INVALID_STREAK)
                                    .remove(KEY_AUTH_INVALID_FIRST)
                                    .putBoolean(KEY_SESSION_EXPIRED, true)
                                    .apply();
                            changed = true;
                        } else {
                            p.edit().putInt(KEY_AUTH_INVALID_STREAK,
                                            streak)
                                    .putLong(KEY_AUTH_INVALID_FIRST, first)
                                    .apply();
                        }
                    }
                }
                if (changed) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (isFinishing() || isDestroyed()) return;
                            buildProfileCards();
                            scheduleTokenRefresh();
                        }
                    });
                }
            }
        }, "MuseSessionValidate").start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopLoginTimer();
        // v3.0: berhenti refresh saat halaman awal tidak tampil —
        // siklus yang sedang jalan dibatalkan (cookie aktif tetap
        // dipulihkan di finally-nya).
        cancelTokenRefresh();
    }

    // v3.7: tiap sentuhan memperbarui "terakhir dipakai" kunci —
    // supaya tidak terkunci di tengah pemakaian (batas 3 menit idle).
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        LockStore.touchSession(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLoginTimer();
        cancelTokenRefresh();
        // v3.0: hancurkan WebView refresh tersembunyi (jangan bocor).
        if (refreshWebView != null) {
            try {
                refreshWebView.stopLoading();
                refreshWebView.destroy();
            } catch (Exception ignored) {
            }
            refreshWebView = null;
        }
        // v1.7: bebaskan memori background gambar (recreate() saat ganti
        // tema membuat activity baru; bitmap lama harus di-recycle).
        if (bgBitmap != null && !bgBitmap.isRecycled()) {
            bgBitmap.recycle();
            bgBitmap = null;
        }
    }

    // v3.0: status siklus refresh (field tambahan, lihat blok refresh
    // di atas — refreshForeground: true antara onResume dan onPause;
    // refreshCurrentPid: profil yang sedang dipindai;
    // refreshCandidates/refreshUrlIndex (v3.2): daftar URL yang dicoba
    // untuk profil ini — settings dulu, lalu halaman terakhir, lalu
    // beranda; refreshTabTried: tab Umum sudah dicoba diklik di
    // kandidat settings ini; refreshProfileStartMs: awal pindai profil
    // ini (batas 45 detik)).
    private boolean refreshForeground = false;
    private int refreshCurrentPid = -1;
    private java.util.ArrayList<String> refreshCandidates =
            new java.util.ArrayList<String>();
    private int refreshUrlIndex = 0;
    private boolean refreshTabTried = false;
    private long refreshProfileStartMs = 0;
    private boolean refreshScanScheduled = false;
    // v3.2: JSON subscription sudah dicoba untuk profil ini (sekali
    // per profil — endpoint itu origin-level, tidak tergantung halaman
    // yang dimuat; gagal -> fallback pindaian DOM di semua kandidat).
    private boolean refreshJsonTried = false;
    private boolean refreshActionTried = false;

    /**
     * v3.0: AUTO-REFRESH TOKEN + RESET 60 DETIK di halaman awal
     * (permintaan Wily 5 Des 2026 ~06:14 + ~06:23 WIB — token Gratis
     * + Tambahan DAN tanggal Reset harus realtime per akun, tanpa
     * buka browser / tanpa login ulang).
     *
     * CARA KERJA: selagi halaman awal tampil (foreground) dan tidak
     * ada BrowserActivity aktif, tiap 60 detik semua profil yang
     * LOGIN dipindai SATU PER SATU lewat WebView tersembunyi 1x1
     * INVISIBLE (ensureRefreshWebView) yang memuat halaman profil
     * itu dengan cookie tersimpannya, lalu menjalankan TOKEN_JS yang
     * SAMA dengan BrowserActivity (bukan detektor kedua). Bila ada
     * nilai yang berubah (jumlah/%/reset), kartu + STATISTIK
     * diperbarui langsung di UI thread.
     *
     * ATURAN KEAMANAN (wajib — CookieManager itu singleton proses):
     *  - SATU executor berurutan: satu siklus, satu antrean, satu
     *    profil dalam satu waktu; tidak ada dua pemindaian bersamaan.
     *  - SETIAP langkah async cek flag batal (refreshCancelled) dan
     *    nomor urutan (refreshSeq): bila pengguna membuka browser di
     *    tengah refresh, refresh DIBATALKAN segera — tidak ada lagi
     *    tulis cookie sesudah titik itu.
     *  - Cookie profil AKTIF (keadaan CookieManager sebelum siklus)
     *    disimpan dulu (refreshSavedCookies) dan DIPULIHKAN di
     *    finishTokenRefreshCycle BILA siklus berakhir normal di
     *    halaman awal; bila dibatalkan karena browser dibuka/dijeda,
     *    cookie TIDAK disentuh sama sekali — BrowserActivity selalu
     *    mulai dari clear + restore profil target (v2.1/v2.3), jadi
     *    tidak ada kontaminasi sesi.
     *  - Refresh HANYA menulis nilai token (jumlah/%/reset, lihat
     *    applyTokenScanResult) — TIDAK PERNAH mengubah status login,
     *    terakhir dibuka, riwayat, atau cookie tersimpan profil mana
     *    pun. Tiap profil menulis HANYA ke pref-nya sendiri (pid
     *    ditangkap di callback) — tanggal reset 11 Des vs 7 Des
     *    TIDAK PERNAH tertukar antar akun.
     *  - Pemuatan/pindaian gagal atau tidak menemukan nilai = nilai
     *    LAMA dipertahankan (tidak pernah angka palsu).
     *
     * v3.2 (permintaan Wily 6 Des 2026 ~21:16 WIB — token tidak
     * bertambah walau sudah chat lama): PENYEBABNYA dari kode v3.0 —
     * refresh memuat "halaman terakhir" (biasanya halaman chat) atau
     * beranda, padahal seksi Penggunaan HANYA ADA di halaman Settings
     * > Umum > Penggunaan, dan TOKEN_JS melewati elemen di dalam wadah
     * chat/pesan — jadi pindaian hampir selalu kosong. Perbaikan:
     *  - Tiap profil kini dicoba lewat DAFTAR KANDIDAT URL
     *    (ProfileStats.refreshUrlCandidates): halaman Penggunaan dulu
     *    (https://muse.ai/settings, /settings/general,
     *    /settings/usage), lalu halaman terakhir, lalu beranda.
     *    Pindaian kosong di halaman settings -> sekali per kandidat
     *    coba klik tab "Umum" (USAGE_TAB_JS, WebView tersembunyi saja)
     *    lalu pindai ulang; masih kosong -> kandidat berikut.
     *  - Kembali ke halaman awal: bila data token ada profil login
     *    yang lebih tua dari 15 detik (atau belum pernah ada),
     *    siklus langsung jalan — jangan tunggu tick 60 detik
     *    (isAnyTokenDataStale). Siklus 60 detik tetap sebagai fallback.
     *  - Batas JUJUR: % itu bilangan bulat — pemakaian kecil mungkin
     *    tidak menggeser %; angka "sisa ...M" Token Tambahan lebih
     *    sensitif. Seberapa cepat angka di halaman Penggunaan berubah
     *    sesudah balasan selesai tergantung server muse.ai — aplikasi
     *    hanya bisa membaca ulang, bukan memaksa server. "Realtime"
     *    di sini = beberapa detik sesudah balasan selesai.
     */
    private void scheduleTokenRefresh() {
        refreshForeground = true;
        refreshHandler.removeCallbacks(refreshTickRunnable);
        if (refreshLastTime == 0
                || System.currentTimeMillis() - refreshLastTime
                        >= TOKEN_REFRESH_INTERVAL_MS
                || isAnyTokenDataStale()) {
            startTokenRefreshCycle();
        } else {
            refreshHandler.postDelayed(refreshTickRunnable,
                    TOKEN_REFRESH_INTERVAL_MS
                            - (System.currentTimeMillis() - refreshLastTime));
        }
    }

    /** v3.2: true bila ada profil LOGIN yang data tokennya lebih tua
     *  dari 15 detik (TOKEN_DATA_STALE_MS) atau belum pernah ada —
     *  dipakai scheduleTokenRefresh supaya kembali dari chat langsung
     *  refresh sekali (token baru dipakai saat chat, data lama sudah
     *  basi). Profil yang tidak login dilewati. */
    private boolean isAnyTokenDataStale() {
        long now = System.currentTimeMillis();
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            if (!LoginStatus.isProfileLoggedIn(
                    p.getString(KEY_COOKIES, ""),
                    p.getBoolean(KEY_LOGIN_CONFIRMED, false))) {
                continue;
            }
            long t = Math.max(p.getLong(KEY_TOKEN_TIME, 0),
                    p.getLong(KEY_TOKEN_X_TIME, 0));
            if (t == 0 || now - t > TOKEN_DATA_STALE_MS) return true;
        }
        return false;
    }

    /** Batalkan refresh (browser dibuka / activity dijeda / destroy).
     *  Siklus yang sedang jalan melihat flag ini di batas async
     *  berikutnya dan masuk finishTokenRefreshCycle. */
    private void cancelTokenRefresh() {
        refreshForeground = false;
        refreshCancelled = true;
        refreshHandler.removeCallbacks(refreshTickRunnable);
        if (refreshWebView != null) {
            try {
                refreshWebView.stopLoading();
            } catch (Exception ignored) {
            }
        }
    }

    private void startTokenRefreshCycle() {
        if (refreshRunning || !refreshForeground) return;
        ensureRefreshWebView();
        if (refreshWebView == null) {
            // WebView tidak bisa dibuat di perangkat ini — jangan crash,
            // jangan tampilkan angka palsu; coba lagi siklus berikutnya.
            refreshLastTime = System.currentTimeMillis();
            if (refreshForeground) {
                refreshHandler.postDelayed(refreshTickRunnable,
                        TOKEN_REFRESH_INTERVAL_MS);
            }
            return;
        }
        refreshQueue.clear();
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            String stored = p.getString(KEY_COOKIES, "");
            boolean confirmed = p.getBoolean(KEY_LOGIN_CONFIRMED, false);
            if (LoginStatus.isProfileLoggedIn(stored, confirmed)) {
                refreshQueue.add(i);
            }
        }
        if (refreshQueue.isEmpty()) {
            refreshLastTime = System.currentTimeMillis();
            if (refreshForeground) {
                refreshHandler.postDelayed(refreshTickRunnable,
                        TOKEN_REFRESH_INTERVAL_MS);
            }
            return;
        }
        refreshRunning = true;
        refreshCancelled = false;
        refreshSavedCookies = snapshotCurrentCookies();
        processNextRefreshProfile();
    }

    /**
     * Akhir siklus (normal / batal / gagal): hentikan pemuatan,
     * kosongkan antrean, pulihkan cookie aktif BILA siklus berakhir
     * normal di halaman awal, catat waktu refresh, dan jadwalkan
     * siklus berikutnya 60 detik lagi (hanya bila masih foreground).
     * Idempotent — panggilan kedua dari callback basi tidak berbuat
     * apa-apa.
     */
    private void finishTokenRefreshCycle() {
        if (!refreshRunning) return;
        refreshRunning = false;
        refreshQueue.clear();
        refreshHandler.removeCallbacks(refreshTickRunnable);
        if (refreshWebView != null) {
            try {
                refreshWebView.stopLoading();
            } catch (Exception ignored) {
            }
        }
        if (refreshForeground && !refreshCancelled) {
            // Siklus normal di halaman awal: kembalikan keadaan
            // CookieManager seperti sebelum siklus (finally).
            final String saved = refreshSavedCookies;
            clearCookiesOnly(new Runnable() {
                @Override public void run() {
                    restoreCookieString(saved, null);
                }
            });
        }
        // Dibatalkan (browser dibuka / dijeda): JANGAN sentuh cookie —
        // BrowserActivity mengatur cookienya sendiri mulai dari clear.
        if (refreshForeground && !refreshCancelled) {
            // v3.1: re-render STATISTIK tiap akhir siklus refresh
            // normal — semua box ikut berubah langsung saat datanya
            // berubah (walau tidak ada nilai token yang berubah di
            // siklus ini, mis. hitungan cookie/sesi ikut segar).
            refreshStatsSection();
        }
        refreshLastTime = System.currentTimeMillis();
        if (refreshForeground) {
            refreshHandler.postDelayed(refreshTickRunnable,
                    TOKEN_REFRESH_INTERVAL_MS);
        }
    }

    private void processNextRefreshProfile() {
        if (refreshCancelled || refreshQueue.isEmpty()) {
            finishTokenRefreshCycle();
            return;
        }
        loadRefreshProfile(refreshQueue.remove(0));
    }

    /** Muat halaman satu profil di WebView tersembunyi: bersihkan
     *  cookie -> pulihkan cookie profil itu -> muat kandidat URL
     *  pertama (halaman Penggunaan, lihat refreshUrlCandidates).
     *  Tiap langkah cek flag batal + nomor urutan; watchdog 15 detik
     *  lanjut ke kandidat berikut (atau profil berikut bila batas
     *  45 detik per profil lewat). */
    /** v3.5: jalur foreground REST dulu — coba endpoint subscription
     *  muse.ai dengan cookie sesi profil tersimpan lewat HTTP biasa
     *  (TokenRestClient, TANPA WebView). Berhasil -> nilai ditulis +
     *  lanjut profil berikut (lebih ringan dari hidden WebView).
     *  Gagal/403 -> lanjut ke jalur lama (hidden WebView: JSON v3.2
     *  lalu pindaian DOM TOKEN_JS). Nilai lama dipertahankan bila
     *  keduanya gagal. */
    private void loadRefreshProfile(final int pid) {
        if (refreshWebView == null) {
            processNextRefreshProfile();
            return;
        }
        final int seq = ++refreshSeq;
        refreshCurrentPid = pid;
        refreshScanScheduled = false;
        refreshTabTried = false;
        refreshJsonTried = false;
        refreshActionTried = false;
        refreshScans = 0;
        refreshProfileStartMs = System.currentTimeMillis();
        refreshCandidates = ProfileStats.refreshUrlCandidates(
                prefs(pid).getString(KEY_LAST_URL, ""), HOME_URL);
        refreshUrlIndex = 0;
        new Thread(new Runnable() {
            @Override public void run() {
                final TokenRestClient.Result rest =
                        TokenRestClient.fetchForProfile(
                                MainActivity.this, pid);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (refreshCancelled || seq != refreshSeq) {
                            finishTokenRefreshCycle();
                            return;
                        }
                        if (rest != null) {
                            boolean changed = TokenRestClient
                                    .applyResult(MainActivity.this,
                                            pid, rest);
                            if (changed) buildProfileCards();
                            processNextRefreshProfile();
                            return;
                        }
                        // v3.7: profil TERISOLASI = REST saja. Hidden
                        // WebView proses utama TIDAK BOLEH dipakai untuk
                        // profil terisolasi — cookie profil itu hidup di
                        // proses :spaceN-nya, bukan di proses utama, dan
                        // memulihkan snapshot cookie ke proses utama
                        // akan menghidupkan kembali kelas bug v2.0
                        // (sesi bocor lewat cookie swap). REST gagal =
                        // nilai lama dipertahankan, lanjut profil berikut.
                        if (Isolation.isIsolatedSlot(pid)
                                && MuseMultiApp.isIsolationSupported()) {
                            processNextRefreshProfile();
                            return;
                        }
                        loadRefreshProfileWebView(pid, seq);
                    }
                });
            }
        }, "MuseTokenRest").start();
    }

    /** Jalur lama refresh foreground: hidden WebView (v3.0/v3.2). */
    private void loadRefreshProfileWebView(final int pid,
            final int seq) {
        clearCookiesOnly(new Runnable() {
            @Override public void run() {
                if (refreshCancelled || seq != refreshSeq) {
                    finishTokenRefreshCycle();
                    return;
                }
                restoreProfileCookies(pid, new Runnable() {
                    @Override public void run() {
                        if (refreshCancelled || seq != refreshSeq) {
                            finishTokenRefreshCycle();
                            return;
                        }
                        // v3.4: terapkan proxy profil ini sebelum muat
                        // (best-effort; callback ProxyApply selalu jalan
                        // <= 2 detik, jadi siklus tidak macet bila WebView
                        // tidak mendukung override).
                        ProxyApply.applyForProfile(MainActivity.this, pid,
                                new Runnable() {
                            @Override public void run() {
                                if (refreshCancelled || seq != refreshSeq) {
                                    finishTokenRefreshCycle();
                                    return;
                                }
                                try {
                                    refreshWebView.loadUrl(
                                            refreshCandidates.get(refreshUrlIndex));
                                } catch (Exception e) {
                                    processNextRefreshProfile();
                                    return;
                                }
                                final int seq2 = seq;
                                refreshHandler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (refreshRunning && seq2 == refreshSeq
                                                && !refreshCancelled) {
                                            onRefreshLoadTimeout();
                                        }
                                    }
                                }, TOKEN_REFRESH_TIMEOUT_MS);
                            }
                        });
                    }
                });
            }
        });
    }

    /** v3.2: pemuatan kandidat URL tak kunjung selesai (watchdog
     *  15 detik) — lanjut ke kandidat berikut bila masih ada dan
     *  batas 45 detik per profil belum lewat; kalau tidak, lanjut
     *  profil berikut. */
    private void onRefreshLoadTimeout() {
        if (!refreshRunning || refreshCancelled) return;
        if (refreshUrlIndex + 1 < refreshCandidates.size()
                && System.currentTimeMillis() - refreshProfileStartMs
                        < REFRESH_PROFILE_MAX_MS) {
            loadNextRefreshCandidate();
            return;
        }
        processNextRefreshProfile();
    }

    /** v3.2: muat kandidat URL berikut untuk profil yang sedang
     *  dipindai (dipakai sesudah pindaian kosong maupun timeout) —
     *  watchdog 15 detik dipasang ulang untuk kandidat ini. */
    private void loadNextRefreshCandidate() {
        refreshUrlIndex++;
        refreshScans = 0;
        refreshScanScheduled = false;
        refreshTabTried = false;
        final int seq = refreshSeq;
        try {
            refreshWebView.loadUrl(refreshCandidates.get(refreshUrlIndex));
        } catch (Exception e) {
            processNextRefreshProfile();
            return;
        }
        refreshHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (refreshRunning && seq == refreshSeq
                        && !refreshCancelled) {
                    onRefreshLoadTimeout();
                }
            }
        }, TOKEN_REFRESH_TIMEOUT_MS);
    }

    /** Jalankan TOKEN_JS di WebView tersembunyi untuk profil ini.
     *  Hasil kosong -> pindai ulang sekali sesudah 3 detik (SPA
     *  mungkin masih render); masih kosong di halaman settings ->
     *  coba klik tab Umum sekali lalu pindai ulang; masih kosong ->
     *  coba kandidat URL berikut; masih kosong di semua kandidat ->
     *  lanjut profil berikut (nilai lama dipertahankan). */
    private void runRefreshScan(final int pid, final int seq) {
        if (refreshWebView == null) {
            processNextRefreshProfile();
            return;
        }
        try {
            refreshWebView.evaluateJavascript(BrowserActivity.TOKEN_JS,
                    new ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            if (!refreshRunning || refreshCancelled
                                    || seq != refreshSeq
                                    || pid != refreshCurrentPid) {
                                finishTokenRefreshCycle();
                                return;
                            }
                            if (!isTokenScanEmpty(value)) {
                                boolean changed =
                                        applyTokenScanResult(pid, value);
                                if (changed) buildProfileCards();
                                processNextRefreshProfile();
                                return;
                            }
                            refreshScans++;
                            if (refreshScans < TOKEN_REFRESH_MAX_SCANS) {
                                final int seq2 = seq;
                                refreshHandler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (refreshRunning && !refreshCancelled
                                                && seq2 == refreshSeq
                                                && pid == refreshCurrentPid) {
                                            runRefreshScan(pid, seq2);
                                        }
                                    }
                                }, 3000);
                                return;
                            }
                            // v3.2: pindaian kosong di halaman settings —
                            // sekali per kandidat, coba buka tab "Umum"
                            // (seksi Penggunaan ada di tab itu), lalu
                            // pindai ulang 2,5 detik kemudian.
                            String cur = refreshUrlIndex
                                    < refreshCandidates.size()
                                    ? refreshCandidates.get(refreshUrlIndex)
                                    : "";
                            if (!refreshTabTried
                                    && ProfileStats.isSettingsUrl(cur)) {
                                refreshTabTried = true;
                                refreshScans = 0;
                                try {
                                    refreshWebView.evaluateJavascript(
                                            BrowserActivity.USAGE_TAB_JS,
                                            null);
                                } catch (Exception ignored) {
                                }
                                final int seq4 = seq;
                                refreshHandler.postDelayed(new Runnable() {
                                    @Override public void run() {
                                        if (refreshRunning && !refreshCancelled
                                                && seq4 == refreshSeq
                                                && pid == refreshCurrentPid) {
                                            runRefreshScan(pid, seq4);
                                        }
                                    }
                                }, 2500);
                                return;
                            }
                            if (refreshUrlIndex + 1
                                    < refreshCandidates.size()) {
                                loadNextRefreshCandidate();
                                return;
                            }
                            processNextRefreshProfile();
                        }
                    });
        } catch (Exception e) {
            processNextRefreshProfile();
        }
    }

    /** True bila pindaian TOKEN_JS tidak menemukan satu pun nilai
     *  (semua kolom kosong) — nilai lama harus dipertahankan. */
    private boolean isTokenScanEmpty(String value) {
        if (value == null) return true;
        long[] r = ProfileStats.parseTokenResult2(value);
        if (r[1] >= 0 || r[2] >= 0 || r[3] >= 0) return false;
        String fr = ProfileStats.parseTokenReset(value, false);
        String xr = ProfileStats.parseTokenReset(value, true);
        return fr.isEmpty() && xr.isEmpty();
    }

    /**
     * Tulis hasil pindaian TOKEN_JS ke pref SATU profil (pid) — aturan
     * tulis SAMA PERSIS dengan BrowserActivity.fetchTokenUsage:
     *  - HANYA nilai token (jumlah/%/reset) — tidak pernah status
     *    login, terakhir dibuka, riwayat, atau cookie.
     *  - Jenis yang tidak ketemu tidak menghapus data jenis itu.
     *  - Di dalam satu jenis, nilai yang hilang menghapus pasangan
     *    lamanya (supaya tidak tampil angka basi).
     *  - v3.0 (BUG B): jumlah Token Gratis TIDAK PERNAH ditulis —
     *    bila pindaian menemukan % gratis, jumlah gratis lama (mis.
     *    "20B" liar) DIHAPUS dari penyimpanan.
     *  - Reset (gratis + tambahan) hanya ditimpa bila pindaian ini
     *    menemukannya — tanggal reset tiap akun ditulis ke pref akun
     *    itu sendiri, tidak pernah tertukar (tambahan kelima v3.0).
     *  Kembalikan true bila ada nilai yang BENAR-BENAR berubah
     *  (kartu perlu di-rebuild).
     */
    private boolean applyTokenScanResult(int pid, String value) {
        if (value == null) return false;
        long[] r = ProfileStats.parseTokenResult2(value);
        String fr = ProfileStats.parseTokenReset(value, false);
        String xr = ProfileStats.parseTokenReset(value, true);
        if (r[0] < 0 && r[1] < 0 && r[2] < 0 && r[3] < 0
                && fr.isEmpty() && xr.isEmpty()) return false;
        StateStore p = prefs(pid);
        StateStore.Editor e = p.edit();
        long now = System.currentTimeMillis();
        boolean changed = false;
        // Token Gratis: % + reset (jumlah TIDAK PERNAH ditulis).
        if (r[1] >= 0) {
            if (p.getInt(KEY_TOKEN_PCT, -1) != (int) r[1]) changed = true;
            e.putInt(KEY_TOKEN_PCT, (int) r[1]);
            e.putLong(KEY_TOKEN_TIME, now);
            if (p.contains(KEY_TOKEN_COUNT)) {
                e.remove(KEY_TOKEN_COUNT);
                changed = true;
            }
        }
        if (!fr.isEmpty()) {
            if (!fr.equals(p.getString(KEY_TOKEN_RESET, ""))) changed = true;
            e.putString(KEY_TOKEN_RESET, fr);
        }
        // Token Tambahan: jumlah + % + reset.
        if (r[2] >= 0 || r[3] >= 0) {
            if (r[2] >= 0) {
                if (p.getLong(KEY_TOKEN_X_COUNT, -1) != r[2]) changed = true;
                e.putLong(KEY_TOKEN_X_COUNT, r[2]);
            } else if (p.contains(KEY_TOKEN_X_COUNT)) {
                e.remove(KEY_TOKEN_X_COUNT);
                changed = true;
            }
            if (r[3] >= 0) {
                if (p.getInt(KEY_TOKEN_X_PCT, -1) != (int) r[3]) changed = true;
                e.putInt(KEY_TOKEN_X_PCT, (int) r[3]);
            } else if (p.contains(KEY_TOKEN_X_PCT)) {
                e.remove(KEY_TOKEN_X_PCT);
                changed = true;
            }
            e.putLong(KEY_TOKEN_X_TIME, now);
        }
        if (!xr.isEmpty()) {
            if (!xr.equals(p.getString(KEY_TOKEN_X_RESET, ""))) changed = true;
            e.putString(KEY_TOKEN_X_RESET, xr);
        }
        // v3.20: baseline/delta harian teramati (satu aturan semua jalur).
        TokenRealtime.recordDaily(p, e, r[1] >= 0 ? (int) r[1] : -1,
                r[2], now);
        // v3.5: stempel sinkronisasi — ditulis tiap pindaian DOM yang
        // menemukan nilai (bukan bila pindaian kosong).
        e.putLong(KEY_TOKEN_SYNC_TIME, now);
        e.apply();
        return changed;
    }

    /** v3.2: tulis hasil JSON subscription (ProfileStats.
     *  parseSubscriptionJson) ke pref SATU profil — aturan tulis SAMA
     *  dengan applyTokenScanResult: hanya nilai token; % Gratis saja
     *  (jumlah gratis TIDAK PERNAH ditulis, jumlah lama dihapus bila
     *  % ketemu); jenis yang tidak ketemu tidak menghapus data jenis
     *  itu; reset TIDAK disentuh (tetap dari DOM "diatur ulang pada").
     *  Dipakai MainActivity (refresh) dan BrowserActivity (baca
     *  sesudah balasan chat). Kembalikan true bila ada nilai yang
     *  BENAR-BENAR berubah. */
    static boolean applySubscriptionJson(StateStore p, long[] r) {
        if (p == null || r == null || r.length < 3) return false;
        StateStore.Editor e = p.edit();
        long now = System.currentTimeMillis();
        boolean changed = false;
        if (r[0] >= 0) {
            if (p.getInt(KEY_TOKEN_PCT, -1) != (int) r[0]) changed = true;
            e.putInt(KEY_TOKEN_PCT, (int) r[0]);
            e.putLong(KEY_TOKEN_TIME, now);
            if (p.contains(KEY_TOKEN_COUNT)) {
                e.remove(KEY_TOKEN_COUNT);
                changed = true;
            }
        }
        if (r[1] >= 0 || r[2] >= 0) {
            if (r[1] >= 0) {
                if (p.getLong(KEY_TOKEN_X_COUNT, -1) != r[1]) changed = true;
                e.putLong(KEY_TOKEN_X_COUNT, r[1]);
            } else if (p.contains(KEY_TOKEN_X_COUNT)) {
                e.remove(KEY_TOKEN_X_COUNT);
                changed = true;
            }
            if (r[2] >= 0) {
                if (p.getInt(KEY_TOKEN_X_PCT, -1) != (int) r[2]) changed = true;
                e.putInt(KEY_TOKEN_X_PCT, (int) r[2]);
            } else if (p.contains(KEY_TOKEN_X_PCT)) {
                e.remove(KEY_TOKEN_X_PCT);
                changed = true;
            }
            e.putLong(KEY_TOKEN_X_TIME, now);
        }
        // v3.5: stempel sinkronisasi — ditulis bila JSON valid dan
        // menulis sesuatu (changed dihitung pemanggil; stempel
        // ditulis di sini supaya nilai yang sama pun tercatat segar).
        if (r[0] >= 0 || r[1] >= 0 || r[2] >= 0) {
            TokenRealtime.recordDaily(p, e,
                    r[0] >= 0 ? (int) r[0] : -1, r[1], now);
            e.putLong(KEY_TOKEN_SYNC_TIME, now);
        }
        e.apply();
        return changed;
    }

    /** v3.20: tulis hasil Server Action fetchSubscriptionAction
     *  (ProfileStats.parseSubscriptionAction long[4]) — aturan sama
     *  applySubscriptionJson + reset dari resetsAt (detik Unix)
     *  diformat tanggal lokal. Jumlah Tambahan hanya dari label
     *  teks server, bukan topupBalance (satuan internal). */
    static boolean applySubscriptionAction(StateStore p, long[] r) {
        if (p == null || r == null || r.length < 4) return false;
        if (r[0] < 0 && r[1] < 0 && r[2] < 0) return false;
        boolean changed = applySubscriptionJson(p,
                new long[]{r[0], r[1], r[2]});
        if (r[3] > 0) {
            String reset = "Reset: " + new java.text.SimpleDateFormat(
                    "d MMM", new java.util.Locale("id", "ID"))
                    .format(new java.util.Date(r[3] * 1000L));
            if (!reset.equals(p.getString(KEY_TOKEN_RESET, ""))) {
                p.edit().putString(KEY_TOKEN_RESET, reset).apply();
                changed = true;
            }
        }
        return changed;
    }

    /** v3.2: coba baca JSON subscription (jalur deteksi kedua) di
     *  WebView tersembunyi — sekali per profil, path dicoba urut
     *  (SUBSCRIPTION_JSON_PATHS). JSON valid (ada % gratis dan/atau
     *  topup) -> tulis + lanjut profil berikut (pindaian DOM tidak
     *  perlu). Semua path gagal/kosong -> fallback runRefreshScan
     *  (pindaian DOM di semua kandidat URL). */
    private void runRefreshJson(final int pid, final int seq,
            final int pathIdx) {
        if (refreshWebView == null) {
            processNextRefreshProfile();
            return;
        }
        if (pathIdx >= ProfileStats.SUBSCRIPTION_JSON_PATHS.length) {
            runRefreshScan(pid, seq);
            return;
        }
        try {
            refreshWebView.evaluateJavascript(
                    BrowserActivity.subscriptionJsonJs(
                            ProfileStats.SUBSCRIPTION_JSON_PATHS[pathIdx]),
                    new ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            if (!refreshRunning || refreshCancelled
                                    || seq != refreshSeq
                                    || pid != refreshCurrentPid) {
                                finishTokenRefreshCycle();
                                return;
                            }
                            String text = value == null ? ""
                                    : AvatarPick.unescapeJsString(value);
                            if (text.startsWith("SUBJSON|")) {
                                long[] r = ProfileStats.parseSubscriptionJson(
                                        text.substring(8));
                                if (r[0] >= 0 || r[1] >= 0 || r[2] >= 0) {
                                    boolean changed =
                                            applySubscriptionJson(
                                                    prefs(pid), r);
                                    if (changed) buildProfileCards();
                                    processNextRefreshProfile();
                                    return;
                                }
                            }
                            runRefreshJson(pid, seq, pathIdx + 1);
                        }
                    });
        } catch (Exception e) {
            runRefreshScan(pid, seq);
        }
    }

    /** v3.2: pintu masuk pindaian sesudah halaman selesai dimuat —
     *  JSON subscription dulu (sekali per profil), lalu pindaian DOM. */
    private void runRefreshJsonOrScan(final int pid, final int seq) {
        // v3.20: Server Action dulu (jalur terbukti sesi web),
        // gagal -> JSON lama -> DOM.
        if (!refreshActionTried) {
            refreshActionTried = true;
            try {
                refreshWebView.evaluateJavascript(
                        BrowserActivity.SUBSCRIPTION_ACTION_JS,
                        new ValueCallback<String>() {
                            @Override public void onReceiveValue(
                                    String value) {
                                if (!refreshRunning || refreshCancelled
                                        || seq != refreshSeq
                                        || pid != refreshCurrentPid) {
                                    finishTokenRefreshCycle();
                                    return;
                                }
                                String text = value == null ? ""
                                        : AvatarPick.unescapeJsString(value);
                                if (text.startsWith("SUBACT|")) {
                                    long[] r = ProfileStats
                                            .parseSubscriptionAction(
                                                    text.substring(7));
                                    if (r[0] >= 0 || r[1] >= 0
                                            || r[2] >= 0) {
                                        if (applySubscriptionAction(
                                                prefs(pid), r)) {
                                            buildProfileCards();
                                        }
                                        processNextRefreshProfile();
                                        return;
                                    }
                                }
                                runRefreshJsonOrScan(pid, seq);
                            }
                        });
                return;
            } catch (Exception e) {
                // lanjut jalur lama di bawah
            }
        }
        if (!refreshJsonTried) {
            refreshJsonTried = true;
            runRefreshJson(pid, seq, 0);
        } else {
            runRefreshScan(pid, seq);
        }
    }

    /** Buat WebView tersembunyi 1x1 INVISIBLE untuk refresh token —
     *  menempel ke rootFrame (bukan ke ScrollView) supaya tidak
     *  menggeser konten apa pun. Hanya JavaScript + DOM storage yang
     *  diaktifkan; tidak ada akses file, tidak ada media. onPageFinished
     *  menjadwalkan pindaian 1,5 detik sesudah halaman selesai;
     *  onReceivedError (frame utama) langsung lanjut profil berikut. */
    private void ensureRefreshWebView() {
        if (refreshWebView != null) return;
        try {
            WebView wv = new WebView(this);
            wv.setVisibility(View.INVISIBLE);
            WebSettings s = wv.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setMediaPlaybackRequiresUserGesture(true);
            // v3.3: UA Chrome mobile juga untuk WebView tersembunyi —
            // halaman Penggunaan dibaca sebagai Chrome biasa.
            s.setUserAgentString(ProfileStats.chromeUserAgent(
                    s.getUserAgentString()));
            wv.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    if (!refreshRunning || refreshCancelled) return;
                    if (refreshScanScheduled) return;
                    refreshScanScheduled = true;
                    final int seq = refreshSeq;
                    final int pid = refreshCurrentPid;
                    refreshHandler.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (refreshRunning && !refreshCancelled
                                    && seq == refreshSeq
                                    && pid == refreshCurrentPid) {
                                // v3.2: JSON subscription dulu, lalu DOM.
                                runRefreshJsonOrScan(pid, seq);
                            }
                        }
                    }, TOKEN_REFRESH_SCAN_DELAY_MS);
                }

                @Override
                public void onReceivedError(WebView view,
                        android.webkit.WebResourceRequest request,
                        android.webkit.WebResourceError error) {
                    if (!refreshRunning || refreshCancelled) return;
                    if (request != null && !request.isForMainFrame()) return;
                    processNextRefreshProfile();
                }

                @SuppressWarnings("deprecation")
                @Override
                public void onReceivedError(WebView view, int errorCode,
                        String description, String failingUrl) {
                    if (!refreshRunning || refreshCancelled) return;
                    processNextRefreshProfile();
                }
            });
            if (rootFrame != null) {
                rootFrame.addView(wv, new FrameLayout.LayoutParams(1, 1));
            }
            refreshWebView = wv;
        } catch (Exception ignored) {
            refreshWebView = null;
        }
    }

    // ---------- Helper cookie (cermin BrowserActivity, v3.0) ----------

    /** Foto keadaan CookieManager sekarang (dua domain muse.ai,
     *  dedupe per nama) — disimpan sebelum siklus refresh supaya
     *  bisa dipulihkan di finally. */
    private String snapshotCurrentCookies() {
        try {
            CookieManager cm = CookieManager.getInstance();
            java.util.LinkedHashMap<String, String> byName =
                    new java.util.LinkedHashMap<String, String>();
            for (String host : new String[]{"https://muse.ai",
                    "https://www.muse.ai"}) {
                String all = cm.getCookie(host);
                if (all == null) continue;
                for (String part : all.split(";")) {
                    String t = part.trim();
                    int eq = t.indexOf('=');
                    if (eq > 0) byName.put(t.substring(0, eq).trim(), t);
                }
            }
            StringBuilder sb = new StringBuilder();
            for (String v : byName.values()) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(v);
            }
            return LoginStatus.dedupeCookieString(sb.toString());
        } catch (Exception e) {
            return "";
        }
    }

    /** Pulihkan string cookie ke CookieManager (dua domain). Callback
     *  after DIJAMIN jalan tepat sekali (guard AtomicBoolean +
     *  fallback 5 detik bila callback WebView tidak kunjung datang). */
    private void restoreCookieString(final String stored, final Runnable after) {
        if (stored == null || stored.trim().isEmpty()) {
            if (after != null) after.run();
            return;
        }
        try {
            CookieManager cm = CookieManager.getInstance();
            String[] parts = stored.split(";");
            final java.util.concurrent.atomic.AtomicInteger pending =
                    new java.util.concurrent.atomic.AtomicInteger(0);
            final java.util.concurrent.atomic.AtomicBoolean done =
                    new java.util.concurrent.atomic.AtomicBoolean(false);
            final Runnable finish = new Runnable() {
                @Override public void run() {
                    if (done.compareAndSet(false, true) && after != null) {
                        after.run();
                    }
                }
            };
            for (String raw : parts) {
                String part = raw.trim();
                if (part.isEmpty() || part.indexOf('=') <= 0) continue;
                // v3.18: pasang sebagai cookie PERSISTEN (Path/
                // Secure/Expires) — tanpa itu cookie turun kelas
                // jadi session cookie yang bisa hilang saat
                // proses mati ("logout sendiri" sesudah hari).
                final String persistent = LoginStatus.persistentCookie(
                        part, System.currentTimeMillis());
                for (String host : new String[]{"https://muse.ai",
                        "https://www.muse.ai"}) {
                    pending.incrementAndGet();
                    cm.setCookie(host, persistent, new ValueCallback<Boolean>() {
                        @Override public void onReceiveValue(Boolean ok) {
                            if (pending.decrementAndGet() == 0) finish.run();
                        }
                    });
                }
            }
            if (pending.get() == 0) {
                finish.run();
            } else {
                refreshHandler.postDelayed(finish, 5000);
            }
            cm.flush();
        } catch (Exception e) {
            if (after != null) after.run();
        }
    }

    /** Hapus SEMUA cookie WebView (hanya cookie — bukan WebStorage /
     *  cache, sama seperti v2.3/v2.9). Callback after DIJAMIN jalan
     *  (guard + fallback 5 detik). */
    private void clearCookiesOnly(final Runnable after) {
        try {
            CookieManager cm = CookieManager.getInstance();
            final java.util.concurrent.atomic.AtomicBoolean done =
                    new java.util.concurrent.atomic.AtomicBoolean(false);
            final Runnable finish = new Runnable() {
                @Override public void run() {
                    if (done.compareAndSet(false, true) && after != null) {
                        after.run();
                    }
                }
            };
            cm.removeAllCookies(new ValueCallback<Boolean>() {
                @Override public void onReceiveValue(Boolean ok) {
                    try {
                        CookieManager.getInstance().flush();
                    } catch (Exception ignored) {
                    }
                    finish.run();
                }
            });
            refreshHandler.postDelayed(finish, 5000);
        } catch (Exception e) {
            if (after != null) after.run();
        }
    }

    /** Pulihkan cookie tersimpan satu profil ke CookieManager. */
    private void restoreProfileCookies(int id, Runnable after) {
        restoreCookieString(prefs(id).getString(KEY_COOKIES, ""), after);
    }

    // ---------- Migrasi v3.0 ----------

    /**
     * Migrasi v3.0 BUG A (sekali jalan): bersihkan duplikat persis dari
     * string cookie tersimpan tiap profil (LoginStatus
     * .dedupeCookieString) — entri yang sama dua kali kini tersimpan
     * sekali, jadi "COOKIE TERSIMPAN (2)" yang duplikat kembali (1)
     * pada refresh kartu berikutnya (hitungan sendiri sudah didedupe
     * per nilai di LoginStatus.authCookieCount).
     */
    private void migrateV30CookieDedup() {
        StateStore s = settingsPrefs(this);
        if (s.getBoolean(KEY_MIGRATED_V30_COOKIE_DEDUP, false)) return;
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            String stored = p.getString(KEY_COOKIES, "");
            String clean = LoginStatus.dedupeCookieString(stored);
            if (!clean.equals(stored == null ? "" : stored)) {
                p.edit().putString(KEY_COOKIES, clean).apply();
            }
        }
        s.edit().putBoolean(KEY_MIGRATED_V30_COOKIE_DEDUP, true).apply();
    }

    /**
     * Migrasi v3.0 BUG B (sekali jalan): hapus jumlah Token Gratis yang
     * tersimpan (KEY_TOKEN_COUNT) dari semua profil — Token Gratis
     * TIDAK PERNAH punya jumlah; detektor v3.0 juga tidak lagi
     * mengembalikannya, jadi tidak akan tersimpan lagi. Kartu +
     * STATISTIK sesudah ini hanya menampilkan % digunakan.
     */
    private void migrateV30FreeTokenCount() {
        StateStore s = settingsPrefs(this);
        if (s.getBoolean(KEY_MIGRATED_V30_FREE_TOKEN_COUNT, false)) return;
        for (int i = 1; i <= getProfileCount(); i++) {
            StateStore p = prefs(i);
            if (p.contains(KEY_TOKEN_COUNT)) {
                p.edit().remove(KEY_TOKEN_COUNT).apply();
            }
        }
        s.edit().putBoolean(KEY_MIGRATED_V30_FREE_TOKEN_COUNT, true).apply();
    }

    // ---------- Footer halaman awal (v3.0) ----------

    /**
     * v3.0: FOOTER di PALING BAWAH konten scroll halaman awal (di
     * bawah disclaimer) — rata tengah, tema hijau + font pixel yang
     * sama: garis hijau tipis, "Powered by Muse Multi" (logo M kecil),
     * "vX.Y • Bukan aplikasi resmi Meta/Muse" (versi dibaca runtime
     * lewat PackageManager — JANGAN hardcode), dan baris "Privasi •
     * Ketentuan • DMCA" yang masing-masing membuka dialog teks jujur
     * (bukan tautan palsu — tidak ada halaman web-nya). Semua baris
     * dihitung muat satu baris di lebar 390px (lihat test-v30.py).
     */
    private void buildFooter(LinearLayout root) {
        View div = new View(this);
        div.setBackgroundColor(GREEN);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        divLp.setMargins(0, dp(16), 0, dp(12));
        div.setLayoutParams(divLp);
        root.addView(div);

        // "Powered by Muse Multi" + logo M kecil, rata tengah.
        LinearLayout powered = new LinearLayout(this);
        powered.setOrientation(LinearLayout.HORIZONTAL);
        powered.setGravity(Gravity.CENTER);
        TextView mBox = new TextView(this);
        mBox.setText("M");
        mBox.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        mBox.setTextSize(12);
        mBox.setTextColor(BG);
        mBox.setBackgroundColor(GREEN);
        mBox.setGravity(Gravity.CENTER);
        mBox.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
        powered.addView(mBox);
        TextView poweredText = new TextView(this);
        poweredText.setText("Powered by Muse Multi");
        poweredText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        poweredText.setTextSize(12);
        poweredText.setTextColor(GREEN);
        LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ptLp.setMargins(dp(8), 0, 0, 0);
        poweredText.setLayoutParams(ptLp);
        powered.addView(poweredText);
        root.addView(powered);

        // Versi runtime + disclaimer singkat, rata tengah.
        TextView verLine = new TextView(this);
        verLine.setText("v" + appVersionName()
                + "  •  Bukan aplikasi resmi Meta/Muse");
        verLine.setTypeface(Typeface.MONOSPACE);
        verLine.setTextSize(11);
        verLine.setTextColor(MUTED);
        verLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.setMargins(0, dp(8), 0, 0);
        verLine.setLayoutParams(verLp);
        root.addView(verLine);

        // "Privasi • Ketentuan • DMCA" — bisa diketuk, buka dialog.
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams linksLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        linksLp.setMargins(0, dp(8), 0, 0);
        links.setLayoutParams(linksLp);
        links.addView(footerLink("Privasi",
                "Muse Multi menyimpan semua data (profil, cookie, "
                + "pengaturan) hanya di HP kamu. Tidak ada kata sandi "
                + "yang disimpan. Aplikasi hanya berkomunikasi dengan "
                + "muse.ai, VPNGate (saat VPN dipakai), dan proxy "
                + "pilihanmu sendiri."));
        links.addView(footerDot());
        links.addView(footerLink("Ketentuan",
                "Muse Multi adalah aplikasi pribadi untuk memakai akun "
                + "Muse kamu sendiri. Bukan aplikasi resmi Meta/Muse. "
                + "Login selalu manual."));
        links.addView(footerDot());
        links.addView(footerLink("DMCA",
                "Muse Multi tidak menghosting konten apa pun. Semua "
                + "konten berasal dari muse.ai dan tetap milik "
                + "pemiliknya."));
        root.addView(links);
    }

    /** Satu item tautan footer: teks hijau kecil yang bisa diketuk. */
    private TextView footerLink(final String title, final String message) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(12);
        tv.setTextColor(GREEN);
        tv.setPadding(dp(12), dp(14), dp(12), dp(14)); // target sentuh 48dp
        tv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showInfoDialog(title, message);
            }
        });
        return tv;
    }

    /** Pemisah "•" di antara tautan footer. */
    private TextView footerDot() {
        TextView tv = new TextView(this);
        tv.setText("•");
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11);
        tv.setTextColor(MUTED);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    /** Dialog info kecil (footer): judul + teks jujur, ikut tema. */
    private void showInfoDialog(String title, String message) {
        try {
            AlertDialog dlg = new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .create();
            dlg.show();
            themeDialog(dlg);
        } catch (Exception ignored) {
        }
    }

    /** Nama versi aplikasi saat runtime (PackageManager) — dipakai
     *  footer supaya selalu benar tiap rilis (jangan hardcode). */
    private String appVersionName() {
        try {
            return getPackageManager().getPackageInfo(
                    getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void buildProfileCards() {
        updateThemeIcon();
        updateSummary();
        buildStatsSection();
        if (titleSub != null) {
            int loginN = 0;
            for (int i = 1; i <= getProfileCount(); i++) {
                if (isProfileLoggedIn(i)) loginN++;
            }
            titleSub.setText(getProfileCount() + " PROFIL  \u2022  "
                    + loginN + " LOGIN  \u2022  MUSE.AI");
        }
        if (lockBtnRef != null) {
            boolean on = LockStore.isEnabled(this);
            lockBtnRef.setText(on ? "KUNCI: AKTIF" : "KUNCI");
        }
        // v3.21: grid horizontal kartu kecil + kategori + urutan
        // login-di-atas (HomeCards). Posisi scroll dijaga supaya
        // sortir ulang realtime tidak melompatkan halaman.
        refreshCategoryChips();
        final int keepScrollY = homeScroll != null
                ? homeScroll.getScrollY() : 0;
        listContainer.removeAllViews();
        int count = getProfileCount();
        boolean[] loggedIn = new boolean[count];
        long[] loginRecency = new long[count];
        long[] lastOpened = new long[count];
        long[] extraCount = new long[count];
        int[] freePct = new int[count];
        for (int i = 1; i <= count; i++) {
            StateStore p = prefs(i);
            loggedIn[i - 1] = isProfileLoggedIn(i);
            loginRecency[i - 1] = Math.max(
                    p.getLong(KEY_LOGIN_SINCE, 0),
                    p.getLong(KEY_LAST_LOGIN_MILLIS, 0));
            lastOpened[i - 1] = p.getLong(KEY_LAST_OPENED, 0);
            extraCount[i - 1] = p.getLong(KEY_TOKEN_X_COUNT, -1);
            freePct[i - 1] = p.getInt(KEY_TOKEN_PCT, -1);
        }
        int category = HomeCards.normalizeCategory(
                settingsPrefs(this).getInt(KEY_HOME_CATEGORY,
                        HomeCards.CAT_SEMUA));
        long customMin = (long) Math.max(0, settingsPrefs(this)
                .getInt(KEY_HOME_CUSTOM_MIN_M, 10)) * 1000000L;
        int[] order = HomeCards.displayOrder(count, category,
                loggedIn, loginRecency, lastOpened, extraCount,
                freePct, customMin);
        int widthDp = (int) (getResources().getDisplayMetrics()
                .widthPixels
                / getResources().getDisplayMetrics().density);
        int columns = HomeCards.columnsForWidthDp(widthDp);
        int shown = 0;
        LinearLayout gridRow = null;
        for (int idx = 0; idx < order.length; idx++) {
            int i = order[idx];
            if (!searchQuery.isEmpty()
                    && !getProfileName(i).toLowerCase(Locale.US)
                            .contains(searchQuery)) {
                continue;
            }
            if (shown % columns == 0) {
                gridRow = new LinearLayout(this);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                gridRow.setLayoutParams(rowLp);
                listContainer.addView(gridRow);
            } else {
                View gap = new View(this);
                gap.setLayoutParams(new LinearLayout.LayoutParams(
                        dp(8), ViewGroup.LayoutParams.WRAP_CONTENT));
                gridRow.addView(gap);
            }
            LinearLayout card = buildCard(i);
            card.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            gridRow.addView(card);
            shown++;
        }
        // Baris terakhir yang tidak penuh: penyeimbang kosong
        // supaya kartu terakhir tetap setengah lebar, bukan
        // melebar selebar layar.
        if (shown > 0 && shown % columns != 0 && gridRow != null) {
            for (int k = shown % columns; k < columns; k++) {
                View gap = new View(this);
                gap.setLayoutParams(new LinearLayout.LayoutParams(
                        dp(8), ViewGroup.LayoutParams.WRAP_CONTENT));
                gridRow.addView(gap);
                View filler = new View(this);
                filler.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                gridRow.addView(filler);
            }
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText(!searchQuery.isEmpty()
                    ? "Tidak ada profil yang cocok dengan pencarian."
                    : category == HomeCards.CAT_CUSTOM
                            ? "Tidak ada profil dengan Token Tambahan "
                                    + ">= ambang Custom. Ketuk chip "
                                    + "Custom lagi untuk mengatur ambang."
                            : "Tidak ada profil di kategori ini.");
            empty.setTextSize(13);
            empty.setTextColor(MUTED);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(24), dp(16), dp(24));
            listContainer.addView(empty);
        }
        if (homeScroll != null && keepScrollY > 0) {
            homeScroll.post(new Runnable() {
                @Override public void run() {
                    homeScroll.scrollTo(0, keepScrollY);
                }
            });
        }
        // v3.7: segarkan shortcut dinamis tiap daftar profil berubah
        // (tekan lama ikon aplikasi → buka profil langsung).
        ProfileShortcuts.refresh(this);
    }

    /**
     * v3.21: chip kategori di atas daftar akun — Semua / Login /
     * Belum Login / Token Terbanyak / Gratis Penuh / Custom
     * (permintaan Wily 29 Des 2026: kategori sesuai token/custom,
     * rapi, bisa diatur, token tiap akun ketahuan realtime).
     * Pilihan + ambang Custom tersimpan di pengaturan (selamat
     * install timpa). Chip Custom menampilkan ambangnya; ketuk
     * chip Custom saat sudah aktif (atau tekan lama) untuk
     * mengatur ambang juta Token Tambahan.
     */
    private void refreshCategoryChips() {
        if (categoryContainer == null) return;
        categoryContainer.removeAllViews();
        final int active = HomeCards.normalizeCategory(
                settingsPrefs(this).getInt(KEY_HOME_CATEGORY,
                        HomeCards.CAT_SEMUA));
        final int customMinM = Math.max(0, settingsPrefs(this)
                .getInt(KEY_HOME_CUSTOM_MIN_M, 10));
        for (int c = 0; c < HomeCards.CAT_COUNT; c++) {
            final int cat = c;
            Button chip = new Button(this);
            String label = HomeCards.CATEGORY_LABELS[c];
            if (cat == HomeCards.CAT_CUSTOM) {
                label = label + " >=" + customMinM + "M";
            }
            chip.setText(label);
            chip.setTextSize(12);
            chip.setSingleLine(true);
            boolean selected = cat == active;
            chip.setBackground(selected
                    ? primaryBtnBg() : outlineBtnBg(BORDER));
            styleButton(chip, selected ? PRIMARY_BTN_TEXT : TEXT);
            chip.setPadding(dp(14), 0, dp(14), 0);
            LinearLayout.LayoutParams chipLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            dp(44));
            chipLp.setMargins(0, 0, dp(8), 0);
            chip.setLayoutParams(chipLp);
            chip.setContentDescription("Kategori " + label);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (cat == HomeCards.CAT_CUSTOM
                            && active == HomeCards.CAT_CUSTOM) {
                        showCustomCategoryDialog();
                        return;
                    }
                    settingsPrefs(MainActivity.this).edit()
                            .putInt(KEY_HOME_CATEGORY, cat).apply();
                    buildProfileCards();
                }
            });
            if (cat == HomeCards.CAT_CUSTOM) {
                chip.setOnLongClickListener(
                        new View.OnLongClickListener() {
                            @Override
                            public boolean onLongClick(View v) {
                                showCustomCategoryDialog();
                                return true;
                            }
                        });
            }
            categoryContainer.addView(chip);
        }
    }

    /** Dialog ambang Custom: minimal Token Tambahan (juta). */
    private void showCustomCategoryDialog() {
        final EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(Math.max(0, settingsPrefs(this)
                .getInt(KEY_HOME_CUSTOM_MIN_M, 10))));
        input.setSelection(input.getText().length());
        input.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        input.setTextSize(16);
        input.setTextColor(TEXT);
        input.setHint("10");
        input.setHintTextColor(MUTED);
        input.setBackgroundColor(CARD2);
        int pad = dp(16);
        input.setPadding(pad, pad, pad, pad);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Kategori Custom")
                .setMessage("Tampilkan akun dengan Token Tambahan "
                        + "minimal (juta token), terbanyak di atas. "
                        + "Contoh: 10 = minimal 10M.")
                .setView(input)
                .setPositiveButton("Simpan",
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int which) {
                                int minM = 10;
                                try {
                                    minM = Integer.parseInt(input
                                            .getText().toString()
                                            .trim());
                                } catch (Exception ignored) {
                                }
                                if (minM < 0) minM = 0;
                                if (minM > 100000) minM = 100000;
                                settingsPrefs(MainActivity.this)
                                        .edit()
                                        .putInt(KEY_HOME_CUSTOM_MIN_M,
                                                minM)
                                        .putInt(KEY_HOME_CATEGORY,
                                                HomeCards.CAT_CUSTOM)
                                        .apply();
                                buildProfileCards();
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
        themeDialog(dlg);
    }

    /**
     * v1.9: seksi STATISTIK di halaman awal — SEMUA angka dari data lokal
     * nyata (StateStore + cookie tersimpan), TIDAK ADA angka
     * palsu/contoh:
     *  - Profil Login n/N: profil yang lolos isProfileLoggedIn.
     *  - Sesi Aktif: profil yang menyimpan >= 1 cookie penanda login
     *    (sesi tersimpan, walau flag halaman belum terkonfirmasi).
     *  - Total Cookie: SEMUA cookie tersimpan di semua profil
     *    (LoginStatus.totalCookieCount) — sub-label "semua cookie".
     *  - Token Muse: cookie sesi/auth tersimpan di semua profil
     *    (LoginStatus.authCookieCount) — itulah token sesi Muse di HP
     *    ini, sub-label "cookie sesi/auth". TIDAK diambil dari halaman
     *    muse.ai, TIDAK scraping.
     *  - Total Waktu Login: jumlah timer login aktif (berdetak 1 detik
     *    lewat updateLoginTimers, tanpa rebuild seksi ini).
     *  - Tugas: "X profil belum login" atau "Semua profil sudah login".
     * v2.0 (tambahan, permintaan Wily 4 Des 2026 ~05:41 + ~05:45 WIB):
     *  - Token Gratis: jumlah token paket gratis yang tertera (format
     *    K/M/B) + % digunakan, PER AKUN — yang ditampilkan adalah profil
     *    yang TERAKHIR DIBUKA di antara profil yang punya data deteksi
     *    (jadi sesudah pindah profil, kartu menampilkan token akun itu).
     *    "—" bila tidak ada data (TIDAK PERNAH angka palsu).
     *  - Login Hari Ini: jumlah kejadian login hari ini (dari riwayat).
     *  - Terakhir Login: waktu login terakhir di semua profil.
     * Grid 2 kolom kotak pixel sesuai tema; lebar pas HP, tidak overflow
     * (kotak weight 1, teks single-line + ellipsize).
     * v3.1 (REDESAIN, permintaan Wily 5 Des 2026 ~06:25 WIB): 9 box +
     * urutan + grid 2 kolom TETAP, tapi tiap box kini kartu dashboard
     * modern — chip ikon bertint (statIconChip), nilai 22sp, sudut
     * membulat 8dp (statCardBg, konsisten dengan chip cookie v3.0);
     * header STATISTIK ikut membulat (isi tetap). Data REALTIME:
     * seksi ini di-re-render tiap akhir siklus refresh 60 detik
     * (refreshStatsSection) + tiap perubahan data (buildProfileCards).
     */
    private void buildStatsSection() {
        if (statsContainer == null) return;
        statsContainer.removeAllViews();
        int total = getProfileCount();
        int loggedIn = 0;
        int sesiAktif = 0;
        int totalCookie = 0;
        int tokenMuse = 0;
        for (int i = 1; i <= total; i++) {
            StateStore p = prefs(i);
            String stored = p.getString(KEY_COOKIES, "");
            if (isProfileLoggedIn(i)) loggedIn++;
            if (LoginStatus.authCookieCount(stored) > 0) sesiAktif++;
            totalCookie += LoginStatus.totalCookieCount(stored);
            tokenMuse += LoginStatus.authCookieCount(stored);
        }
        int belumLogin = total - loggedIn;

        // v2.6 (permintaan Wily, 4 Des 2026 ~11:28 WIB): header STATISTIK
        // didesain ulang jadi HEADER BOX full-width — teks polos + divider
        // v2.4 MASIH dinilai tidak rapi ("harusnya ada simbol kok polos
        // itu"). Kotak header sendiri (cardBg() + border hijau, gaya sama
        // dengan box statistik): di dalamnya rata tengah, garis pendek
        // hijau — ikon chart SVG (ic_chart, tint GREEN) — teks
        // "STATISTIK" font pixel — garis pendek hijau. Ikon + teks satu
        // baris, vertikal center; lebar pas HP 390px (isi ~209dp dari
        // ~358dp lebar konten, tidak terpotong, tidak overflow).
        LinearLayout statHeader = new LinearLayout(this);
        statHeader.setOrientation(LinearLayout.HORIZONTAL);
        statHeader.setGravity(Gravity.CENTER);
        statHeader.setBackground(statCardBg());
        statHeader.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.setMargins(0, 0, 0, dp(8));
        statHeader.setLayoutParams(headerLp);
        View lineL = new View(this);
        lineL.setBackgroundColor(GREEN);
        lineL.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(2)));
        statHeader.addView(lineL);
        View gap1 = new View(this);
        gap1.setLayoutParams(new LinearLayout.LayoutParams(dp(8),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        statHeader.addView(gap1);
        android.widget.ImageView chartIc = new android.widget.ImageView(this);
        chartIc.setImageResource(R.drawable.ic_chart);
        chartIc.setColorFilter(GREEN);
        LinearLayout.LayoutParams chartLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        chartLp.setMargins(0, 0, dp(8), 0);
        chartIc.setLayoutParams(chartLp);
        statHeader.addView(chartIc);
        TextView title = new TextView(this);
        title.setText("STATISTIK");
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setTextSize(14);
        title.setTextColor(GREEN);
        title.setLetterSpacing(0.12f);
        title.setSingleLine(true);
        statHeader.addView(title);
        View gap2 = new View(this);
        gap2.setLayoutParams(new LinearLayout.LayoutParams(dp(8),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        statHeader.addView(gap2);
        View lineR = new View(this);
        lineR.setBackgroundColor(GREEN);
        lineR.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(2)));
        statHeader.addView(lineR);
        statsContainer.addView(statHeader);

        statsContainer.addView(statsGridRow(
                statCell(R.drawable.ic_user, String.valueOf(loggedIn) + "/" + total, "PROFIL LOGIN", null, 22),
                statCell(R.drawable.ic_bolt, String.valueOf(sesiAktif), "SESI AKTIF", null, 22)));
        // v2.0: sub-label memperjelas bedanya Total Cookie (SEMUA cookie)
        // dengan Token Muse (hanya cookie sesi/auth) — dulu dua angka ini
        // membingungkan karena 13 vs 2 tanpa penjelasan.
        statsContainer.addView(statsGridRow(
                statCell(R.drawable.ic_cookie, String.valueOf(totalCookie), "TOTAL COOKIE", "semua cookie", 22),
                statCell(R.drawable.ic_key, String.valueOf(tokenMuse), "TOKEN MUSE", "cookie sesi/auth", 22)));
        // v2.2: Token Gratis (TOTAL semua akun) + Total Token Tambahan
        // (TOTAL semua akun) sebaris; Login Hari Ini jadi kotak
        // selebar penuh di bawahnya (tidak ada pasangan yang cocok).
        statsContainer.addView(statsGridRow(
                tokenFreeCell(),
                tokenExtraCell()));
        statsContainer.addView(fullWidthStatCell(R.drawable.ic_calendar,
                String.valueOf(loginsToday()), "LOGIN HARI INI",
                "kali login hari ini", 20));
        // v2.0: Terakhir Login — kotak selebar penuh (tanggal + jam tidak
        // muat di setengah lebar HP).
        statsContainer.addView(lastLoginBox());

        // Total waktu login — kotak selebar penuh, nilainya berdetak
        // tiap 1 detik (statsTotalLoginTime di-update updateLoginTimers).
        LinearLayout timeBox = fullWidthStatCell(R.drawable.ic_timer,
                formatElapsed(totalLoginMillis()), "TOTAL WAKTU LOGIN", null, 20);
        statsTotalLoginTime = (TextView) timeBox.getTag();
        statsContainer.addView(timeBox);

        // Baris tugas — ikon centang vector + satu kalimat nyata.
        // v2.2: isi rata TENGAH (ikon + teks di tengah kotak).
        LinearLayout taskRow = new LinearLayout(this);
        taskRow.setOrientation(LinearLayout.HORIZONTAL);
        taskRow.setGravity(Gravity.CENTER);
        taskRow.setBackground(cardBg());
        taskRow.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams taskLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        taskLp.setMargins(0, dp(8), 0, dp(12));
        taskRow.setLayoutParams(taskLp);
        android.widget.ImageView taskIcon = new android.widget.ImageView(this);
        taskIcon.setImageResource(R.drawable.ic_check);
        taskIcon.setColorFilter(belumLogin == 0 ? GREEN : MUTED);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        iconLp.setMargins(0, 0, dp(8), 0);
        taskIcon.setLayoutParams(iconLp);
        taskRow.addView(taskIcon);
        TextView taskText = new TextView(this);
        taskText.setText(belumLogin == 0
                ? "Semua profil sudah login"
                : belumLogin + " profil belum login");
        taskText.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        taskText.setTextSize(12);
        taskText.setTextColor(belumLogin == 0 ? GREEN : TEXT);
        taskText.setSingleLine(true);
        taskText.setEllipsize(TextUtils.TruncateAt.END);
        taskRow.addView(taskText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statsContainer.addView(taskRow);
        // v3.5: catatan sinkronisasi token latar belakang — stempel
        // terakhir dari SEMUA profil login (yang terbaru) + JUJUR:
        // job latar belakang jalan minimum tiap ~15 menit (batas
        // Android, bukan bug); refresh foreground 60 detik + habis
        // balasan tetap jalan saat aplikasi dibuka.
        long latestSync = 0;
        for (int i = 1; i <= total; i++) {
            long t = prefs(i).getLong(KEY_TOKEN_SYNC_TIME, 0);
            if (t > latestSync) latestSync = t;
        }
        TextView syncNote = new TextView(this);
        syncNote.setText("Token diperbarui: "
                + ProfileStats.formatSyncTime(latestSync)
                + "  •  Sync latar ~15 mnt (batas Android)");
        syncNote.setTextSize(11);
        syncNote.setTextColor(MUTED);
        syncNote.setGravity(Gravity.CENTER_HORIZONTAL);
        syncNote.setSingleLine(true);
        syncNote.setEllipsize(TextUtils.TruncateAt.END);
        syncNote.setPadding(0, dp(4), 0, 0);
        statsContainer.addView(syncNote);
    }

    /** Satu baris grid statistik: dua kotak bersebelahan (weight 1). */
    private LinearLayout statsGridRow(LinearLayout left, LinearLayout right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        row.setLayoutParams(lp);
        // LayoutParams TIDAK BOLEH dipakai bersama dua view — masing-masing
        // kotak punya instans sendiri (berbagi satu objek bisa merusak layout).
        left.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(left);
        View gap = new View(this);
        gap.setLayoutParams(new LinearLayout.LayoutParams(dp(8),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(gap);
        right.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(right);
        return row;
    }

    /** v3.1: satu kotak statistik — REDESAIN ala kartu dashboard
     *  modern: latar statCardBg() (sudut membulat 8dp), ikon SVG
     *  konteks di dalam CHIP bertint 40x40dp (statIconChip, bukan
     *  telanjang), nilai besar hijau + label kecil (+ sub-label kecil
     *  bila ada, mis. "semua cookie" — null berarti tanpa sub).
     *  SEMUA isi rata tengah, padding dp(12) vertikal / dp(8)
     *  horizontal, supaya grid 2 kolom rapi pas lebar HP 390px
     *  (nilai + label single-line + ellipsize sebagai pengaman).
     *  iconRes 0 = tanpa chip. valueSp = ukuran nilai (grid: 22). */
    private LinearLayout statCell(int iconRes, String value, String label, String sub, int valueSp) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setBackground(statCardBg());
        cell.setPadding(dp(8), dp(12), dp(8), dp(12));
        if (iconRes != 0) {
            cell.addView(statIconChip(iconRes));
        }
        TextView v = new TextView(this);
        v.setText(value);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setTextSize(valueSp);
        v.setTextColor(GREEN);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        cell.addView(v);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        l.setTextSize(11);
        l.setTextColor(MUTED);
        l.setLetterSpacing(0.12f);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(2), 0, 0);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        cell.addView(l);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTypeface(Typeface.MONOSPACE);
            s.setTextSize(11);
            s.setTextColor(MUTED);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(1), 0, 0);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(s);
        }
        return cell;
    }

    /** v3.1: kotak statistik selebar penuh — REDESAIN yang sama
     *  dengan statCell (latar statCardBg() sudut membulat 8dp, ikon
     *  SVG konteks di dalam CHIP bertint 40x40dp, semua rata tengah).
     *  Nilai TextView disimpan di tag kotak supaya bisa di-update
     *  tanpa rebuild (dipakai Total Waktu Login yang berdetak tiap
     *  1 detik). iconRes 0 = tanpa chip. */
    private LinearLayout fullWidthStatCell(int iconRes, String value, String label, String sub, int valueSp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(statCardBg());
        box.setPadding(dp(8), dp(12), dp(8), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, 0);
        box.setLayoutParams(lp);
        if (iconRes != 0) {
            box.addView(statIconChip(iconRes));
        }
        TextView v = new TextView(this);
        v.setText(value);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setTextSize(valueSp);
        v.setTextColor(GREEN);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(v);
        box.setTag(v);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        l.setTextSize(11);
        l.setTextColor(MUTED);
        l.setLetterSpacing(0.12f);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, dp(2), 0, 0);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(l);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTypeface(Typeface.MONOSPACE);
            s.setTextSize(11);
            s.setTextColor(MUTED);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(1), 0, 0);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(s);
        }
        return box;
    }

    /** v2.2: True bila profil ini punya data token hasil deteksi untuk
     *  jenis itu (jumlah ATAU % diketahui). extra=false -> Token Gratis,
     *  extra=true -> Token Tambahan. Dipakai warna baris token di kartu. */
    private boolean tokenKindDetected(int pid, boolean extra) {
        StateStore pr = prefs(pid);
        if (extra) {
            return pr.getLong(KEY_TOKEN_X_COUNT, -1) >= 0
                    || pr.getInt(KEY_TOKEN_X_PCT, -1) >= 0;
        }
        return pr.getLong(KEY_TOKEN_COUNT, -1) >= 0
                || pr.getInt(KEY_TOKEN_PCT, -1) >= 0;
    }

    /** v2.2: teks satu baris token di kartu profil (per akun, per jenis):
     *  "Token Gratis: 1.5M • 75% digunakan" / "Token Tambahan: 75% digunakan" /
     *  "Token Gratis: 850K" / "Token Tambahan: —" bila belum terdeteksi.
     *  v2.5: % adalah % TERPAKAI (koreksi Wily — 100% = kena limit,
     *  0% = belum dipakai). TIDAK PERNAH angka palsu — "—" berarti
     *  deteksi belum menemukan indikatornya. */
    private String tokenKindLineText(int pid, boolean extra) {
        StateStore pr = prefs(pid);
        long c = pr.getLong(extra ? KEY_TOKEN_X_COUNT : KEY_TOKEN_COUNT, -1);
        int pc = pr.getInt(extra ? KEY_TOKEN_X_PCT : KEY_TOKEN_PCT, -1);
        String label = extra ? "Token Tambahan" : "Token Gratis";
        // v3.0 (BUG B, ATURAN TETAP): Token Gratis TIDAK PERNAH
        // menampilkan jumlah (B/M/K) — HANYA persen ("Token Gratis:
        // 0% digunakan"). Jumlah yang tersimpan (mis. "20B" liar)
        // DIABAIKAN di sini (dan dihapus oleh migrasi v3.0 +
        // fetchTokenUsage/applyTokenScanResult). Token Tambahan tetap
        // menampilkan jumlah + persen ("31M • 0% digunakan").
        if (!extra) {
            if (pc >= 0) return label + ": " + pc + "% digunakan";
            return label + ": —";
        }
        if (c < 0 && pc < 0) return label + ": —";
        if (c >= 0 && pc >= 0) {
            return label + ": " + ProfileStats.formatCompact(c)
                    + " • " + pc + "% digunakan";
        }
        if (pc >= 0) return label + ": " + pc + "% digunakan";
        return label + ": " + ProfileStats.formatCompact(c);
    }

    /** v2.2: blok DUA BARIS TOKEN di kartu profil, dekat avatar — satu
     *  baris Token Gratis + satu baris Token Tambahan. Tiap baris:
     *  [ikon koin 16dp] teks + bar limit tipis di bawahnya. v2.5: bar =
     *  % TERPAKAI langsung: 0–49% hijau, 50–89% kuning, 90–100% merah
     *  (kena limit); bar kosong bila % belum terdeteksi; digunakan 0%
     *  tetap kelihatan hijau (segmen minimal). Baris "Reset: ..." HANYA
     *  di bawah Token Gratis (v2.5: Token Tambahan tidak ada reset).
     *  Data per akun, diperbarui tiap rebuild kartu (onResume). */
    private LinearLayout tokenRowsBlock(int pid) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(4), 0, 0);
        block.addView(tokenRow(pid, false));
        block.addView(tokenRow(pid, true));
        // v3.5: stempel sinkronisasi token terakhir — "Terakhir
        // diperbarui HH:MM" (atau "—" bila belum pernah). Data dari
        // KEY_TOKEN_SYNC_TIME (ditulis tiap refresh foreground yang
        // berhasil maupun job latar belakang). BUKAN angka token.
        TextView syncTv = new TextView(this);
        long syncTime = prefs(pid).getLong(KEY_TOKEN_SYNC_TIME, 0);
        // v3.8: bila belum pernah sinkron, katakan dengan jujur
        // ("belum disinkronkan") — bukan "—" diam-diam (bukti video
        // HP Wily 7 Des 2026: "Terakhir diperbarui —" di kartu
        // akunzxc padahal tokennya terbaca). Akar masalahnya sudah
        // diperbaiki di BrowserActivity.storeTokenScanResult (dulu
        // pindaian DOM saat browsing tidak menulis stempel ini).
        // v3.20: jam + relatif ("16:24:10 • baru saja") — perubahan
        // realtime kelihatan hidup, bukan jam basi tanpa konteks.
        syncTv.setText(syncTime > 0
                ? "Diperbarui "
                        + ProfileStats.formatSyncTime(syncTime)
                        + " • " + TokenRealtime.relativeSyncText(
                                syncTime, System.currentTimeMillis())
                : "Diperbarui: belum disinkronkan");
        syncTv.setTextSize(11);
        syncTv.setTextColor(MUTED);
        syncTv.setMaxLines(2);
        syncTv.setEllipsize(TextUtils.TruncateAt.END);
        syncTv.setPadding(0, dp(2), 0, 0);
        block.addView(syncTv);
        // v3.20: delta token hari ini TERAMATI di HP ini (server
        // tidak mengekspos token harian — label jujur "teramati").
        StateStore pr = prefs(pid);
        String daily = TokenRealtime.dailyDeltaText(
                pr.getString(KEY_TOKEN_DAY_DATE, ""),
                System.currentTimeMillis(),
                pr.getInt(KEY_TOKEN_DAY_FREE_BASE, -1),
                pr.getInt(KEY_TOKEN_PCT, -1),
                pr.getLong(KEY_TOKEN_DAY_X_BASE, -1),
                pr.getLong(KEY_TOKEN_X_COUNT, -1));
        if (!daily.isEmpty()) {
            TextView dailyTv = new TextView(this);
            dailyTv.setText(daily);
            dailyTv.setTextSize(11);
            dailyTv.setTextColor(MUTED);
            dailyTv.setMaxLines(2);
            dailyTv.setEllipsize(TextUtils.TruncateAt.END);
            dailyTv.setPadding(0, dp(1), 0, 0);
            block.addView(dailyTv);
        }
        return block;
    }

    /** Satu baris token + bar limit-nya (dipakai tokenRowsBlock). */
    private LinearLayout tokenRow(int pid, boolean extra) {
        StateStore pr = prefs(pid);
        long c = pr.getLong(extra ? KEY_TOKEN_X_COUNT : KEY_TOKEN_COUNT, -1);
        int pc = pr.getInt(extra ? KEY_TOKEN_X_PCT : KEY_TOKEN_PCT, -1);
        // v3.0 (BUG B): baris Gratis "terdeteksi" HANYA dari % — jumlah
        // gratis (bila masih tersimpan) tidak boleh membuatnya hijau.
        boolean detected = extra ? (c >= 0 || pc >= 0) : (pc >= 0);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageResource(extra ? R.drawable.ic_token_plus : R.drawable.ic_token);
        ic.setColorFilter(detected ? GREEN : MUTED);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(14), dp(14));
        icLp.setMargins(0, 0, dp(5), 0);
        ic.setLayoutParams(icLp);
        line.addView(ic);
        TextView tv = new TextView(this);
        // v3.21: teks ringkas kartu kecil ("Tambahan: 31M • 0%
        // digunakan") — jumlah token tetap jelas terbaca.
        tv.setText(HomeCards.compactTokenLine(extra, c, pc));
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setTextSize(11);
        tv.setTextColor(detected ? GREEN : MUTED);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        line.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(line);
        // v2.5: BAR LIMIT = % TERPAKAI langsung (bukan 100 - %): % dari
        // halaman memang % pemakaian (Wily: 100% = kena limit, 0% =
        // belum dipakai). Warna: 0–49% hijau, 50–89% kuning, 90–100%
        // merah. % belum diketahui -> bar kosong. Terpakai 0% tetap
        // kelihatan hijau: segmen isi minimal 8dp (bukan 0dp).
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        trackLp.setMargins(0, dp(3), 0, dp(2));
        track.setLayoutParams(trackLp);
        int used = pc;
        int fillColor = GREEN;
        int cat = ProfileStats.barCategory(used);
        if (cat == ProfileStats.BAR_AMBER) fillColor = AMBER;
        else if (cat == ProfileStats.BAR_RED) fillColor = RED;
        int fillW = used >= 0 ? used : 0;
        View fill = new View(this);
        fill.setBackgroundColor(fillColor);
        if (used == 0) {
            // 0% digunakan: isi bar 0dp tidak kelihatan — beri segmen
            // hijau minimal 8dp supaya "garis hijau" tetap terlihat.
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(8), ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            fill.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, fillW));
        }
        track.addView(fill);
        if (fillW < 100) {
            View rest = new View(this);
            rest.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 100 - fillW));
            track.addView(rest);
        }
        row.addView(track);
        // v2.5: INFO RESET HANYA untuk Token Gratis (Wily: Token
        // Tambahan tidak ada reset — barisnya dihapus di bawah
        // tambahan). Teks apa adanya dari halaman ("Reset: 5 Des",
        // "Reset: dalam 3 hari"); "Reset: —" bila halaman tidak
        // menyebut reset (TIDAK PERNAH tanggal karangan).
        if (!extra) {
            TextView resetTv = new TextView(this);
            resetTv.setText(ProfileStats.resetLineText(pr.getString(
                    KEY_TOKEN_RESET, "")));
            resetTv.setTypeface(Typeface.MONOSPACE);
            resetTv.setTextSize(11);
            resetTv.setTextColor(MUTED);
            resetTv.setSingleLine(true);
            resetTv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            resetLp.setMargins(0, dp(1), 0, dp(5));
            resetTv.setLayoutParams(resetLp);
            row.addView(resetTv);
        }
        return row;
    }

    /**
     * v2.2: box TOTAL token (gratis/tambahan) di STATISTIK — JUMLAH dari
     * SEMUA akun yang login di APK (ProfileStats.sumTokenTotals), BUKAN
     * satu akun (itu yang Wily sebut "salah" di v2.1 — box Token Gratis
     * dulu menampilkan profil yang terakhir dibuka). Tampilan:
     *  - jumlah + % diketahui: nilai "36M", sub "88% digunakan keseluruhan"
     *  - hanya jumlah diketahui: nilai "850K", sub noPctSub
     *  - hanya % diketahui: nilai "75%", sub "jumlah —"
     *  - jumlah 0 diketahui: nilai "0", sub noPctSub
     *  - tidak ada data: nilai "—", sub "buka halaman akun untuk deteksi"
     * TIDAK PERNAH angka palsu/tebakan.
     */
    private LinearLayout tokenTotalCell(int iconRes, String label,
            long[] counts, int[] pcts, String noPctSub) {
        boolean any = false;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] >= 0 || pcts[i] >= 0) { any = true; break; }
        }
        if (!any) {
            // v2.3: sub dipendekkan ("buka halaman akun") supaya muat
            // penuh di setengah lebar HP 390px tanpa terpotong elipsis.
            return statCell(iconRes, "—", label,
                    "buka halaman akun", 22);
        }
        long[] t = ProfileStats.sumTokenTotals(counts, pcts);
        if (t[0] > 0 && t[1] >= 0) {
            return statCell(iconRes, ProfileStats.formatCompact(t[0]), label,
                    t[1] + "% digunakan keseluruhan", 22);
        }
        if (t[0] > 0) {
            return statCell(iconRes, ProfileStats.formatCompact(t[0]), label,
                    noPctSub, 22);
        }
        if (t[1] >= 0) {
            return statCell(iconRes, t[1] + "%", label, "jumlah —", 22);
        }
        return statCell(iconRes, "0", label, noPctSub, 22);
    }

    /** v2.2: box TOTAL TOKEN GRATIS di STATISTIK — total semua akun.
     *  v3.0 (BUG B, ATURAN TETAP): box ini TIDAK PERNAH menampilkan
     *  jumlah — hanya % digunakan keseluruhan (rata-rata % semua akun
     *  yang % -nya diketahui, lihat ProfileStats.avgUsedPct). Tanpa
     *  jumlah, % keseluruhan tidak bisa dihitung dari total implisit,
     *  jadi rata-rata dipakai; "—" bila tidak ada % yang diketahui. */
    private LinearLayout tokenFreeCell() {
        int n = getProfileCount();
        int[] pcts = new int[n];
        for (int i = 1; i <= n; i++) {
            // v3.19: total hanya akun yang login (dulu akun logout
            // ikut terhitung, labelnya menyesatkan).
            pcts[i - 1] = isProfileLoggedIn(i)
                    ? prefs(i).getInt(KEY_TOKEN_PCT, -1) : -1;
        }
        int avg = ProfileStats.avgUsedPct(pcts);
        if (avg < 0) {
            return statCell(R.drawable.ic_token, "—", "TOKEN GRATIS",
                    "buka halaman akun", 22);
        }
        return statCell(R.drawable.ic_token, avg + "%", "TOKEN GRATIS",
                "% digunakan keseluruhan", 22);
    }

    /** v2.2: box TOTAL TOKEN TAMBAHAN di STATISTIK — total semua akun. */
    private LinearLayout tokenExtraCell() {
        int n = getProfileCount();
        long[] counts = new long[n];
        int[] pcts = new int[n];
        for (int i = 1; i <= n; i++) {
            StateStore p = prefs(i);
            boolean li = isProfileLoggedIn(i);
            counts[i - 1] = li ? p.getLong(KEY_TOKEN_X_COUNT, -1) : -1;
            pcts[i - 1] = li ? p.getInt(KEY_TOKEN_X_PCT, -1) : -1;
        }
        return tokenTotalCell(R.drawable.ic_token_plus, "TOTAL TOKEN TAMBAHAN",
                counts, pcts, "token tambahan");
    }

    /**
     * v2.0: kotak TERAKHIR LOGIN (selebar penuh). Login terakhir di
     * SEMUA profil: milidetik terbesar (KEY_LAST_LOGIN_MILLIS, v2.0+),
     * jatuh kembali ke penguraian string riwayat untuk login lama
     * (sebelum v2.0). "—" bila belum ada yang pernah login.
     */
    private LinearLayout lastLoginBox() {
        long best = -1;
        int bestPid = -1;
        for (int i = 1; i <= getProfileCount(); i++) {
            long t = prefs(i).getLong(KEY_LAST_LOGIN_MILLIS, 0);
            if (t <= 0) {
                String hist = prefs(i).getString(KEY_LOGIN_HISTORY, "");
                if (hist != null && !hist.isEmpty()) {
                    t = ProfileStats.parseHistoryTime(hist.split("\\|")[0],
                            Locale.getDefault());
                }
            }
            if (t > best) {
                best = t;
                bestPid = i;
            }
        }
        String value = best > 0
                ? new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
                        .format(new Date(best))
                : "—";
        String sub = bestPid > 0 ? getProfileName(bestPid) : null;
        return fullWidthStatCell(R.drawable.ic_clock, value, "TERAKHIR LOGIN", sub, 16);
    }

    /** v2.0: jumlah kejadian login HARI INI di semua profil (dari riwayat
     *  login, maks 10 entri per profil). Entri yang tidak bisa diurai
     *  tanggalnya dilewati (tidak dihitung, tidak crash). */
    private int loginsToday() {
        int n = 0;
        for (int i = 1; i <= getProfileCount(); i++) {
            String hist = prefs(i).getString(KEY_LOGIN_HISTORY, "");
            if (hist == null || hist.isEmpty()) continue;
            for (String e : hist.split("\\|")) {
                long t = ProfileStats.parseHistoryTime(e, Locale.getDefault());
                if (t > 0 && ProfileStats.isToday(t)) n++;
            }
        }
        return n;
    }

    /** Jumlah milidetik semua timer login yang sedang berjalan. */
    private long totalLoginMillis() {
        long now = System.currentTimeMillis();
        long sum = 0;
        for (int i = 1; i <= getProfileCount(); i++) {
            if (!isProfileLoggedIn(i)) continue;
            long since = prefs(i).getLong(KEY_LOGIN_SINCE, 0);
            if (since > 0 && since <= now) sum += now - since;
        }
        return sum;
    }

    /**
     * Kartu ringkasan: angka login dihitung dari cookie PENANDA LOGIN saja (v1.3).
     * v1.4: SEMUA tampilan ringkasan (angka "n/N", teks "n DARI N PROFIL
     * SUDAH LOGIN", dan bar kemajuan N kotak) dihitung SEKALI JALAN dari
     * satu array boolean yang sama — kotak ke-i terisi HANYA kalau profil
     * ke-i login, berurutan dari kiri (kotak 1 = M1, ..., kotak 5 = M5).
     * Sebelumnya angka dan bar dihitung dari dua loop terpisah; walau
     * hasilnya sama, satu sumber ini menjamin ketiganya tidak akan pernah
     * berbeda lagi. Kalau tidak ada yang login: "0/5" + semua kotak kosong
     * + teks "BELUM ADA PROFIL LOGIN".
     */
    private void updateSummary() {
        summaryContainer.removeAllViews();
        // Satu-satunya sumber kebenaran ringkasan: array per profil.
        int total = getProfileCount();
        boolean[] logged = new boolean[total];
        int loggedIn = 0;
        for (int i = 1; i <= total; i++) {
            logged[i - 1] = isProfileLoggedIn(i);
            if (logged[i - 1]) loggedIn++;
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

        row.addView(summaryCell(String.valueOf(total), "PROFIL"));
        row.addView(summaryDivider());
        // v1.6: penyebut dinamis (dulu hardcode "/5", jadi sesudah hapus
        // ke 4 profil ringkasan tetap "0/5" — sekarang "n/4").
        row.addView(summaryCell(loggedIn + "/" + total, "LOGIN"));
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
        // Kotak mengecil kalau profil banyak, supaya tetap muat di HP.
        int boxDp = total <= 5 ? 18 : total <= 10 ? 12 : 8;
        for (int i = 1; i <= total; i++) {
            View block = new View(this);
            boolean on = logged[i - 1]; // kotak ke-i = profil ke-i, dari kiri.
            GradientDrawable d = new GradientDrawable();
            d.setColor(on ? GREEN : CARD2);
            d.setStroke(dp(1), on ? GREEN_DARK : BORDER);
            d.setCornerRadius(0);
            block.setBackground(d);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(boxDp), dp(10));
            bLp.setMargins(0, 0, dp(4), 0);
            block.setLayoutParams(bLp);
            barRow.addView(block);
        }
        TextView barLabel = new TextView(this);
        barLabel.setText(loggedIn == 0 ? "BELUM ADA PROFIL LOGIN"
                : loggedIn + " DARI " + total + " PROFIL SUDAH LOGIN");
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
        l.setTextSize(11);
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

    /** v2.0: tampilkan ikon Muse asli di header bila file lokal ada,
     *  huruf "M" bila tidak ada / file rusak. Dipanggil di onCreate
     *  (sekali, sesudah header dibangun) dan onResume (ikon bisa saja
     *  baru selesai diunduh BrowserActivity saat pengguna kembali). */
    private void refreshHeaderLogo() {
        if (headerLogoImg == null || headerLogoText == null) return;
        // v2.1: latar kotak logo ikut tema (gelap di MALAM/SYSTEM-gelap,
        // terang di SIANG) — diterapkan ulang tiap refresh (onCreate +
        // onResume + sesudah ganti tema) supaya tidak tertinggal putih.
        if (headerLogoBox != null) headerLogoBox.setBackground(avatarBg());
        Bitmap bmp = ProfileAvatar.loadMuseIcon(this);
        if (bmp != null) {
            // v2.1: piksel hampir-putih (latar favicon) jadi transparan
            // supaya tanda "M" biru duduk langsung di atas kotak bertema
            // (bukan kotak putih di tengah mode gelap).
            Bitmap shown = ProfileAvatar.whiteToTransparent(bmp);
            headerLogoImg.setImageBitmap(shown != null ? shown : bmp);
            headerLogoImg.setVisibility(View.VISIBLE);
            headerLogoText.setVisibility(View.GONE);
        } else {
            headerLogoImg.setImageBitmap(null);
            headerLogoImg.setVisibility(View.GONE);
            headerLogoText.setVisibility(View.VISIBLE);
        }
    }

    /** v2.0: nama tampil profil ini — nama custom bila pernah diubah
     *  pengguna, "Akun Muse N" bila belum. Dipakai kartu, toolbar
     *  browser, dialog Pindah Profil, dan pesan dialog/toast. */
    public static String getProfileName(Context ctx, int profileId) {
        String def = "Akun Muse " + profileId;
        StateStore p = profilePrefs(ctx, profileId);
        String custom = p.getString(KEY_PROFILE_NAME, "");
        if (custom == null || custom.trim().isEmpty()) return def;
        return ProfileStats.normalizeProfileName(custom, def);
    }

    private String getProfileName(int profileId) {
        return getProfileName(this, profileId);
    }

    private StateStore prefs(int profileId) {
        return profilePrefs(this, profileId);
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

    /** Jumlah profil saat ini (v1.5, tanpa batas). Default 5, minimal 1.
     *  v1.6 — BUG HAPUS AKUN (dilaporkan Wily dari video HP, 3 Des 2026
     *  20:08 WIB): dulu Math.max(5, n), jadi shiftProfilesDown() sudah
     *  benar menyimpan total-1 tapi jumlah kartu selalu di-clamp balik
     *  ke 5 dan profil yang dihapus muncul lagi sebagai slot kosong
     *  (toast "dihapus" muncul, kartu tetap 5). Sekarang Math.max(1, n):
     *  hapus benar-benar mengurangi jumlah, dan minimal 1 profil tetap
     *  tersisa (sesuai aturan deleteProfile). */
    public static int getProfileCount(Context ctx) {
        int n = settingsPrefs(ctx)
                .getInt(KEY_PROFILE_COUNT, 5);
        return Math.min(50, Math.max(1, n));
    }

    /** v3.19 (bug audit): profil yang baru ditambah/dipulihkan belum
     *  punya flag migrasi v1.3–v1.5; migrasi per-profil yang jalan
     *  tiap onCreate bisa menghapus login profil baru itu. Tandai
     *  sudah termigrasi sejak dibuat. */
    private void markMigrated(int profileId) {
        prefs(profileId).edit()
                .putBoolean(KEY_MIGRATED_V13, true)
                .putBoolean(KEY_MIGRATED_V14, true)
                .putBoolean(KEY_MIGRATED_V15, true)
                .apply();
    }

    private int getProfileCount() {
        return getProfileCount(this);
    }

    /** v3.4: akses prefs pengaturan dari ProxyActivity/ProxyApply
     *  (pengaturan global + pool node + hasil tes). v3.17: lewat
     *  StateStore (segar dari disk, aman antar-proses :spaceN) —
     *  bukan lagi SharedPreferences yang di-cache per proses. */
    public static StateStore settingsPrefs(Context ctx) {
        return StateStore.of(ctx, PREF_SETTINGS);
    }

    /** v3.4: akses prefs satu profil dari ProxyActivity/ProxyApply
     *  (penetapan node per-profil KEY_PROXY_NODE). */
    public static StateStore profilePrefs(Context ctx, int profileId) {
        return StateStore.of(ctx, PREF_PREFIX + profileId);
    }

    /** Status login DEFINITIF v1.5: flag halaman DAN cookie penanda
     *  login. v3.17: dibaca segar dari StateStore — tulisan proses
     *  :spaceN (login di panel) langsung terlihat di halaman awal
     *  tanpa restart (bug akun 3, 12 Des 2026). */
    private boolean isProfileLoggedIn(int profileId) {
        StateStore p = prefs(profileId);
        return LoginStatus.isProfileLoggedIn(
                p.getString(KEY_COOKIES, ""),
                p.getBoolean(KEY_LOGIN_CONFIRMED, false));
    }

    /** Catat satu kejadian login ke riwayat profil (maks 10, terbaru dulu).
     *  Dipanggil BrowserActivity hanya saat flag berubah false -> true.
     *  v2.0: sekalian simpan KEY_LAST_LOGIN_MILLIS (angka, bukan string)
     *  supaya seksi STATISTIK "Terakhir Login" tidak perlu mengurai
     *  string riwayat. */
    public static void recordLoginEvent(Context ctx, int profileId) {
        StateStore p = profilePrefs(ctx, profileId);
        String now = new SimpleDateFormat("dd MMM yyyy HH:mm",
                Locale.getDefault()).format(new Date());
        String hist = p.getString(KEY_LOGIN_HISTORY, "");
        String updated = now + ((hist == null || hist.isEmpty()) ? "" : "|" + hist);
        String[] parts = updated.split("\\|");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length && i < 10; i++) {
            if (sb.length() > 0) sb.append("|");
            sb.append(parts[i]);
        }
        p.edit().putString(KEY_LOGIN_HISTORY, sb.toString())
                .putLong(KEY_LAST_LOGIN_MILLIS, System.currentTimeMillis())
                .apply();
    }

    // ---------- Tema MALAM/SIANG/SYSTEM (v1.5) ----------

    private String themeMode() {
        return settingsPrefs(this)
                .getString(KEY_THEME, "system");
    }

    /** True bila tema yang berlaku sekarang adalah gelap. SYSTEM membaca
     *  uiMode HIDUP dari konteks aplikasi (isSystemDark), bukan salinan
     *  beku attachBaseContext — supaya auto-detect tetap benar. */
    private boolean isDarkTheme() {
        return ProfileStats.resolveDark(themeMode(), isSystemDark(this));
    }

    private void resolveTheme() {
        appliedDark = isDarkTheme();
        if (appliedDark) {
            BG = 0xFF0B1210;
            // v2.2: kartu lebih tembus (alpha CC, 80% — dulu E6 ~90%) +
            // SCRIM hitam 33% (dulu 60%) supaya gambar anime JELAS
            // kelihatan di sela-sela dan di balik kartu, teks tetap
            // terbaca (TEXT near-white di atas kartu gelap).
            CARD = 0xE6121E19; CARD2 = 0xE60F1A15;
            SCRIM = 0x54000000;
            BORDER = 0xFF2A4A3A; GREEN = 0xFF4ADE80; GREEN_DARK = 0xFF16A34A;
            GREEN_DEEP = 0xFF0F2A1E; TEXT = 0xFFEAFFF3; MUTED = 0xFFA9C6B4;
            RED = 0xFFF87171; RED_BORDER = 0xFF7A3A3A; RED_BG = 0xFF3A0F0F;
            AMBER = 0xFFFBBF24;
            PRIMARY_BTN_TEXT = 0xFF052E16;
        } else {
            BG = 0xFFF2F5F2;
            // v2.2: kartu putih 80% (dulu 90%) + SCRIM putih 28% (dulu
            // 60%) — gambar anime kelihatan, teks gelap tetap terbaca
            // jelas di tema SIANG.
            CARD = 0xE6FFFFFF; CARD2 = 0xE6E8EFEA;
            SCRIM = 0x47FFFFFF;
            BORDER = 0xFFC8D8CE; GREEN = 0xFF16A34A; GREEN_DARK = 0xFF15803D;
            GREEN_DEEP = 0xFFDCFCE7; TEXT = 0xFF0F1F16; MUTED = 0xFF4B6355;
            RED = 0xFFDC2626; RED_BORDER = 0xFFE5A3A3; RED_BG = 0xFFFEE2E2;
            AMBER = 0xFFD97706;
            PRIMARY_BTN_TEXT = 0xFFFFFFFF;
        }
    }

    /**
     * v1.7: decode background gambar sekali, sebagai RGB_565 (2 byte/px)
     * dan tanpa scaling otomatis sistem (inScaled=false) — file aslinya
     * sudah ukuran HP (828x1792), jadi tidak perlu downscale lagi dan
     * tidak membebani memori (~3 MB). CENTER_CROP di ImageView yang
     * mengatur penyesuaian ke layar tanpa distorsi (tidak gepeng).
     */
    private Bitmap loadBackgroundBitmap() {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            o.inScaled = false;
            return BitmapFactory.decodeResource(
                    getResources(), R.drawable.app_background, o);
        } catch (OutOfMemoryError e) {
            return null; // tanpa background, aplikasi tetap jalan normal.
        }
    }

    private int themeIconRes() {
        String m = themeMode();
        if ("dark".equals(m)) return R.drawable.ic_moon;
        if ("light".equals(m)) return R.drawable.ic_sun;
        return R.drawable.ic_auto;
    }

    /** Siklus tombol tema: SYSTEM -> MALAM -> SIANG -> SYSTEM. recreate()
     *  menerapkan tema langsung tanpa restart aplikasi penuh dan tanpa
     *  reset data profil/cookie (semua tersimpan di SharedPreferences). */
    private void cycleTheme() {
        String cur = themeMode();
        String next = "system".equals(cur) ? "dark"
                : "dark".equals(cur) ? "light" : "system";
        settingsPrefs(this)
                .edit().putString(KEY_THEME, next).apply();
        recreate();
    }

    private void updateThemeIcon() {
        if (themeBtn != null) {
            themeBtn.setImageResource(themeIconRes());
            themeBtn.setColorFilter(GREEN);
            themeBtn.setContentDescription("Tema: " + themeMode());
        }
    }

    /** Vector drawable (res/drawable, SVG Android) dengan tint + ukuran.
     *  Dipakai sebagai compound drawable tombol/chip — BUKAN emoji. */
    private android.graphics.drawable.Drawable icon(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(20), dp(20));
        return d;
    }

    private android.graphics.drawable.Drawable iconSmall(int resId, int tint) {
        android.graphics.drawable.Drawable d = getResources().getDrawable(resId);
        d = d.mutate();
        d.setTint(tint);
        d.setBounds(0, 0, dp(16), dp(16));
        return d;
    }

    private GradientDrawable deleteBtnBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(RED_BG);
        d.setStroke(dp(2), RED_BORDER);
        d.setCornerRadius(0);
        return d;
    }

    // ---------- Timer login realtime (v1.5) ----------

    private void startLoginTimer() {
        timerHandler.removeCallbacks(timerRunnable);
        updateLoginTimers();
        timerHandler.postDelayed(timerRunnable, 1000);
    }

    private void stopLoginTimer() {
        timerHandler.removeCallbacks(timerRunnable);
    }

    /** Update HANYA teks timer STATISTIK (tiap 1 detik) — daftar tidak
     *  di-rebuild. v2.8: baris LOGIN/UPTIME kartu DIHAPUS, jadi
     *  updateLoginTimers kini HANYA meng-update box "Total Waktu Login"
     *  STATISTIK. Siklus Handler terverifikasi: onResume ->
     *  buildProfileCards -> startLoginTimer (update langsung +
     *  postDelayed 1 detik); timerRunnable memanggil updateLoginTimers
     *  lalu me-repost dirinya sendiri; stop HANYA di onPause/onDestroy. */
    /** v3.1: re-render HANYA seksi STATISTIK (tanpa rebuild kartu
     *  profil) — dipanggil tiap akhir siklus refresh token 60 detik
     *  yang normal (lihat finishTokenRefreshCycle) supaya SEMUA box
     *  ikut berubah LANGSUNG saat datanya berubah (token, reset,
     *  cookie, sesi, ...) tanpa buka-tutup halaman / restart.
     *  Perubahan data lain (login/logout, tambah/hapus profil, reset
     *  cookie, rename, avatar) sudah memanggil buildProfileCards()
     *  yang me-rebuild seksi ini juga; "Total Waktu Login" tetap
     *  di-update tiap 1 detik oleh updateLoginTimers. */
    private void refreshStatsSection() {
        buildStatsSection();
    }

    private void updateLoginTimers() {
        // v1.9: total waktu login di seksi STATISTIK ikut berdetak.
        if (statsTotalLoginTime != null) {
            statsTotalLoginTime.setText(formatElapsed(totalLoginMillis()));
        }
    }

    /** Format konsisten HH:MM:SS, mis. "LOGIN 00:12:34". */
    private static String formatElapsed(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, sec);
    }

    // ---------- Latar pixel: kotak tajam, border blocky ----------

    private GradientDrawable cardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(1), BORDER);
        d.setCornerRadius(dp(16)); // v3.19 desain modern
        return d;
    }

    private GradientDrawable avatarBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GREEN_DEEP);
        d.setStroke(dp(2), GREEN);
        d.setCornerRadius(dp(16));
        return d;
    }

    // v1.5: chip ikut tema — aktif hijau muda di siang / hijau gelap di
    // malam; nonaktif memakai CARD2 supaya teks MUTED tetap terbaca.
    /**
     * v3.0 (POLES UI, permintaan Wily 5 Des 2026 ~06:17 WIB): chip
     * status COOKIE TERSIMPAN kini chip yang DIRANCANG, bukan kotak
     * outline polos — latar hijau REDUP (tint ~20% GREEN di atas
     * kartu) + border hijau 2dp + sudut MEMBULAT 8dp (pengecualian
     * dari gaya pixel kotak di tempat lain — diminta Wily). Keadaan
     * nonaktif bentuknya sama dengan warna redup (CARD2 + BORDER).
     * Hanya dipakai chip cookie (satu-satunya pemanggil chipBg).
     */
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

    /**
     * v3.1 (REDESAIN STATISTIK, permintaan Wily 5 Des 2026 ~06:25 WIB):
     * latar kotak statistik ala kartu dashboard modern — sama seperti
     * cardBg() (CARD + border 2dp) tapi sudut MEMBULAT 8dp (bukan
     * kotak pixel), konsisten dengan chip cookie v3.0. Dipakai semua
     * box statistik + header STATISTIK (satu zona dashboard yang
     * koheren, inspirasi kartu statistik GitHub/mobile dashboard).
     */
    private GradientDrawable statCardBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(2), BORDER);
        d.setCornerRadius(dp(8));
        return d;
    }

    /** Latar chip ikon statistik: tint hijau ~15% di atas kartu +
     *  sudut membulat 10dp (chip 40x40dp, ikon 22dp di tengah). */
    private GradientDrawable statIconChipBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor((GREEN & 0x00FFFFFF) | 0x26000000);
        d.setCornerRadius(dp(10));
        return d;
    }

    /** Chip ikon statistik 40x40dp: ikon SVG konteks (22dp, tint
     *  GREEN) duduk di dalam kotak bertint membulat — gaya kartu
     *  dashboard modern: ikon tidak lagi telanjang di atas kartu.
     *  iconRes 0 = tanpa chip. Margin bawah 6dp sebelum nilai. */
    private android.widget.FrameLayout statIconChip(int iconRes) {
        android.widget.FrameLayout chip = new android.widget.FrameLayout(this);
        chip.setBackground(statIconChipBg());
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                dp(40), dp(40));
        chipLp.gravity = Gravity.CENTER_HORIZONTAL;
        chipLp.setMargins(0, 0, 0, dp(6));
        chip.setLayoutParams(chipLp);
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageResource(iconRes);
        ic.setColorFilter(GREEN);
        android.widget.FrameLayout.LayoutParams icLp =
                new android.widget.FrameLayout.LayoutParams(
                        dp(22), dp(22), Gravity.CENTER);
        ic.setLayoutParams(icLp);
        chip.addView(ic);
        return chip;
    }

    private GradientDrawable primaryBtnBg() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(GREEN);
        d.setStroke(dp(1), GREEN_DARK);
        d.setCornerRadius(dp(12));
        return d;
    }

    private GradientDrawable outlineBtnBg(int borderColor) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(CARD);
        d.setStroke(dp(1), borderColor);
        d.setCornerRadius(dp(12));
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
        final StateStore p = prefs(profileId);
        // v2.0: nama custom bila pernah diubah pengguna, "Akun Muse N"
        // bila belum. Dipakai kartu, toolbar browser (via intent),
        // dialog Pindah Profil, dan pesan dialog/toast.
        final String name = getProfileName(profileId);
        final int count = cookieCount(profileId);
        final long lastOpened = p.getLong(KEY_LAST_OPENED, 0);
        // v1.5: login = flag halaman DAN cookie penanda login bernilai token.
        final boolean active = isProfileLoggedIn(profileId);

        // v3.21: kartu KECIL horizontal (grid 2 kolom di HP,
        // permintaan Wily 29 Des 2026 dari video) — padding,
        // avatar, teks, dan tombol dirampingkan; semua info +
        // fungsi lama tetap ada.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg());
        // Padding atas 0 supaya strip aksen menempel di tepi atas kartu.
        card.setPadding(dp(10), 0, dp(10), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);

        // Strip aksen pixel di tepi atas kartu: hijau kalau sudah login.
        View strip = new View(this);
        strip.setBackgroundColor(active ? GREEN : BORDER);
        LinearLayout.LayoutParams stripLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        stripLp.setMargins(0, 0, 0, dp(8));
        strip.setLayoutParams(stripLp);
        card.addView(strip);

        // Baris atas: avatar kotak + nama + status.
        // v1.8: avatar = foto akun Muse asli bila sudah login (file lokal
        // files/avatar_<id>.png), logo "M" bila belum login / avatar tidak
        // ada. ProfileAvatar.refreshAvatarContainer memilih tampilannya.
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout avatarBox = ProfileAvatar.avatarContainer(
                this, profileId, 44, avatarBg(), 15, GREEN);
        avatarBox.setContentDescription(
                "Avatar " + name + " — ketuk untuk ganti foto");
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        avLp.setMargins(0, 0, dp(8), 0);
        avatarBox.setLayoutParams(avLp);
        ProfileAvatar.refreshAvatarContainer(this, profileId, active, avatarBox);
        // v1.9: ketuk avatar/logo untuk PILIH FOTO MANUAL dari galeri
        // (jaminan bila deteksi otomatis tetap tidak menemukan avatar
        // akun Muse). Foto pilihan disimpan lokal dan lebih diutamakan
        // dari hasil deteksi otomatis.
        avatarBox.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickAvatar(profileId);
            }
        });
        topRow.addView(avatarBox);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        info.setLayoutParams(infoLp);

        // v2.0: NAMA PROFIL BISA DIEDIT — ketuk nama ATAU ikon pensil
        // kecil di sebelahnya untuk mengubah nama (dialog edit teks,
        // tersimpan per profil, maks 24 karakter, kosong = kembali ke
        // default "Akun Muse N"). Nama tampil di kartu, toolbar browser,
        // dan dialog Pindah Profil.
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView nameView = new TextView(this);
        // v2.3: kartu profil yang sedang dibuka di browser ditandai
        // "(aktif)" hijau di samping nama (realtime, dari
        // KEY_ACTIVE_PROFILE yang ditulis BrowserActivity).
        boolean isOpen = settingsPrefs(this)
                .getInt(KEY_ACTIVE_PROFILE, -1) == profileId;
        if (isOpen) {
            String full = name + "  (aktif)";
            android.text.SpannableString ss =
                    new android.text.SpannableString(full);
            ss.setSpan(new android.text.style.ForegroundColorSpan(GREEN),
                    name.length(), full.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            nameView.setText(ss);
        } else {
            nameView.setText(name);
        }
        nameView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        nameView.setTextSize(15);
        nameView.setTextColor(TEXT);
        nameView.setMaxLines(2);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameRow.addView(nameView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageButton editBtn = new ImageButton(this);
        editBtn.setImageResource(R.drawable.ic_edit);
        editBtn.setColorFilter(MUTED);
        editBtn.setBackgroundColor(0x00000000);
        editBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        editBtn.setContentDescription("Ubah nama profil");
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(dp(36), dp(44));
        editLp.setMargins(dp(2), 0, 0, 0);
        editBtn.setLayoutParams(editLp);
        View.OnClickListener renameClick = new View.OnClickListener() {
            @Override public void onClick(View v) {
                showRenameDialog(profileId);
            }
        };
        nameView.setOnClickListener(renameClick);
        editBtn.setOnClickListener(renameClick);
        nameRow.addView(editBtn);
        info.addView(nameRow);

        topRow.addView(info);
        card.addView(topRow);

        // v3.21: terakhir dibuka selebar kartu (di kartu setengah
        // lebar, di samping avatar teks ini terpotong). Petunjuk
        // "ketuk avatar" jadi contentDescription avatar saja.
        TextView subView = new TextView(this);
        String lastText = lastOpened > 0
                ? "Dibuka " + new SimpleDateFormat(
                        "dd MMM yyyy HH:mm", Locale.getDefault()).format(new Date(lastOpened))
                : "muse.ai  •  belum pernah dibuka";
        subView.setText(lastText);
        subView.setTextSize(11);
        subView.setTextColor(MUTED);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        subView.setPadding(0, dp(6), 0, 0);
        card.addView(subView);

        // v2.2: DUA BARIS TOKEN di kartu profil, dekat avatar — Token
        // Gratis + Token Tambahan, masing-masing dengan bar limit 0–100%
        // (lihat tokenRowsBlock). Data PER AKUN. Diperbarui tiap rebuild
        // kartu (onResume).
        card.addView(tokenRowsBlock(profileId));

        // v3.0 (POLES UI): chip status cookie yang dirancang — ikon
        // cookie SVG yang proper (ic_cookie, ada sejak v2.2) BUKAN
        // centang polos; padding lebih lega (12dp/8dp) + jarak ikon
        // 8dp. Teks + posisi + fungsi TIDAK berubah.
        TextView chip = new TextView(this);
        // v3.18: sesi yang berakhir terkoroborasi tampil jujur
        // "SESI BERAKHIR — LOGIN LAGI" (amber), dibedakan dari
        // profil yang memang belum pernah login.
        boolean expired = !active
                && p.getBoolean(KEY_SESSION_EXPIRED, false);
        chip.setText(active
                ? "COOKIE TERSIMPAN  (" + count + ")"
                : expired ? "SESI BERAKHIR — LOGIN LAGI"
                : "BELUM LOGIN");
        chip.setCompoundDrawablesWithIntrinsicBounds(
                iconSmall(active ? R.drawable.ic_cookie : R.drawable.ic_circle,
                        active ? GREEN : expired ? AMBER : MUTED), null, null, null);
        chip.setCompoundDrawablePadding(dp(6));
        chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        chip.setTextSize(11);
        chip.setGravity(Gravity.CENTER);
        chip.setMaxLines(2);
        chip.setTextColor(active ? GREEN : expired ? AMBER : MUTED);
        chip.setBackground(chipBg(active));
        chip.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.setMargins(0, dp(8), 0, dp(8));
        chip.setLayoutParams(chipLp);
        card.addView(chip);

        // v3.7: penanda isolasi — jujur di kartu. TERISOLASI: proses
        // :spaceN, cookie tidak dibagikan antar profil. BERSAMA
        // (id > 7): berbagi proses utama seperti sebelum v3.7. HP
        // Android < 9: semua BERSAMA (isolasi tidak didukung).
        TextView isoView = new TextView(this);
        if (Isolation.isIsolatedSlot(profileId)
                && MuseMultiApp.isIsolationSupported()) {
            isoView.setText("TERISOLASI  •  :space" + profileId);
            isoView.setTextColor(GREEN);
        } else if (Isolation.isIsolatedSlot(profileId)) {
            isoView.setText("BERSAMA  •  Android di bawah 9");
            isoView.setTextColor(AMBER);
        } else {
            isoView.setText("BERSAMA  •  proses bersama");
            isoView.setTextColor(AMBER);
        }
        isoView.setTypeface(Typeface.MONOSPACE);
        isoView.setTextSize(11);
        isoView.setSingleLine(true);
        isoView.setEllipsize(TextUtils.TruncateAt.END);
        isoView.setPadding(0, 0, 0, dp(8));
        card.addView(isoView);

        // v2.8 (permintaan Wily, 4 Des 2026 ~13:14 WIB): baris LOGIN/
        // UPTIME HORIZONTAL DIHAPUS dari kartu — diganti baris RIWAYAT
        // LOGIN statis di tempat yang sama (di bawah chip, dekat cookie):
        // label "RIWAYAT LOGIN" kiri + waktu login sesi ini kanan
        // ("04 Des 2026 05:17" — tanggal + jam:menit, TANPA detik, bulan
        // singkatan Indonesia). Statis, tidak berdetak; berubah hanya
        // bila profil login ulang. Tanpa timestamp tampil "—" (bukan
        // angka palsu). Muat di HP: "RIWAYAT LOGIN" (13 char) + "04 Des
        // 2026 05:17" (17 char) monospace 12sp (~7.2dp/char) = ~216dp,
        // jauh di bawah ~358dp lebar konten.
        // v3.21: kartu setengah lebar — label + nilai bertumpuk
        // vertikal (sebaris tidak muat, nilai terpotong).
        LinearLayout historyRow = new LinearLayout(this);
        historyRow.setOrientation(LinearLayout.VERTICAL);
        TextView historyLabel = new TextView(this);
        historyLabel.setText("RIWAYAT LOGIN");
        historyLabel.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        historyLabel.setTextSize(11);
        historyLabel.setTextColor(MUTED);
        historyLabel.setSingleLine(true);
        historyLabel.setGravity(Gravity.LEFT);
        TextView historyValue = new TextView(this);
        historyValue.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        historyValue.setTextSize(11);
        historyValue.setTextColor(GREEN);
        historyValue.setSingleLine(true);
        historyValue.setEllipsize(TextUtils.TruncateAt.END);
        historyValue.setGravity(Gravity.LEFT);
        long since = p.getLong(KEY_LOGIN_SINCE, 0);
        historyValue.setText(ProfileStats.formatLoginHistory(since));
        historyRow.addView(historyLabel);
        historyRow.addView(historyValue);
        card.addView(historyRow);

        // Baris tombol 1 (v1.2): BUKA/LOGIN selebar kartu, lebih menonjol.
        // v2.2: tombol AKURAT per state — SUDAH LOGIN: "BUKA" + ikon play
        // (buka sesi yang tersimpan); BELUM LOGIN: "LOGIN" + ikon login
        // (panah masuk pintu), BUKAN play — simbol play itu untuk profil
        // yang sudah login (Wily, 4 Des 2026 ~07:56 WIB).
        Button openBtn = new Button(this);
        openBtn.setText(active ? "BUKA" : "LOGIN");
        openBtn.setTextSize(14);
        openBtn.setBackground(primaryBtnBg());
        styleButton(openBtn, PRIMARY_BTN_TEXT);
        openBtn.setCompoundDrawablesWithIntrinsicBounds(
                icon(active ? R.drawable.ic_play : R.drawable.ic_login,
                        PRIMARY_BTN_TEXT), null, null, null);
        openBtn.setCompoundDrawablePadding(dp(8));
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        openLp.setMargins(0, dp(10), 0, 0);
        openBtn.setLayoutParams(openLp);
        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v3.0: batalkan refresh token SEBELUM browser dibuka —
                // refresh tidak boleh lagi menyentuh cookie sesudah ini.
                cancelTokenRefresh();
                // v3.7: profil terisolasi dibuka di activity prosesnya
                // sendiri (BrowserActivity1..7, :spaceN); legacy tetap
                // BrowserActivity biasa di proses utama.
                Class<?> browserCls;
                try {
                    browserCls = Class.forName(
                            Isolation.browserActivityClassName(profileId,
                                    MuseMultiApp.isIsolationSupported()));
                } catch (ClassNotFoundException e) {
                    browserCls = BrowserActivity.class;
                }
                Intent it = new Intent(MainActivity.this, browserCls);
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
        row2Lp.setMargins(0, dp(8), 0, 0);
        row2.setLayoutParams(row2Lp);

        // v1.5: tombol MODE HP/PC DIHAPUS atas permintaan Wily ("itu apaan
        // dah") — WebView selalu mode HP (User-Agent bawaan). Di tempatnya
        // ada tombol HAPUS AKUN (ikon trash vector, merah).
        final Button deleteBtn = new Button(this);
        deleteBtn.setText("HAPUS AKUN");
        deleteBtn.setTextSize(11);
        deleteBtn.setMaxLines(2);
        deleteBtn.setContentDescription("Hapus akun");
        deleteBtn.setBackground(deleteBtnBg());
        styleButton(deleteBtn, RED);
        // v3.21: ikon di atas label — muat di kartu setengah lebar.
        deleteBtn.setCompoundDrawablesWithIntrinsicBounds(
                null, icon(R.drawable.ic_trash, RED), null, null);
        deleteBtn.setCompoundDrawablePadding(dp(2));
        deleteBtn.setPadding(dp(2), dp(6), dp(2), dp(6));
        LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                0, dp(56), 1f);
        delLp.setMargins(0, 0, dp(8), 0);
        deleteBtn.setLayoutParams(delLp);
        // Minimal 1 profil harus tersisa: bila hanya 1, tombol nonaktif.
        final boolean onlyOne = getProfileCount() <= 1;
        deleteBtn.setEnabled(!onlyOne);
        deleteBtn.setAlpha(onlyOne ? 0.4f : 1f);
        deleteBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                deleteProfile(profileId);
            }
        });
        row2.addView(deleteBtn);

        Button resetBtn = new Button(this);
        resetBtn.setText("RESET COOKIE");
        resetBtn.setMaxLines(2);
        resetBtn.setContentDescription("Reset cookie");
        resetBtn.setCompoundDrawablesWithIntrinsicBounds(
                null, icon(R.drawable.ic_refresh, RED), null, null);
        resetBtn.setCompoundDrawablePadding(dp(2));
        resetBtn.setPadding(dp(2), dp(6), dp(2), dp(6));
        resetBtn.setTextSize(11);
        resetBtn.setBackground(outlineBtnBg(RED_BORDER));
        styleButton(resetBtn, RED);
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(
                0, dp(56), 1f);
        resetBtn.setLayoutParams(resetLp);
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                AlertDialog dlg = new AlertDialog.Builder(MainActivity.this)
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
                                        .remove(KEY_LOGIN_CONFIRMED)
                                        .remove(KEY_LOGIN_SINCE)
                                        .remove(KEY_AVATAR_URL)
                                        .remove(KEY_AVATAR_MANUAL)
                                        .remove(KEY_V37_MIGRATED)
                                        .remove(KEY_COOKIES_SAVED_AT)
                                        .remove(KEY_AUTH_INVALID_STREAK)
                                        .remove(KEY_AUTH_INVALID_FIRST)
                                        .remove(KEY_SESSION_EXPIRED)
                                        .remove(KEY_TOKEN_COUNT)
                                        .remove(KEY_TOKEN_PCT)
                                        .remove(KEY_TOKEN_TIME)
                                        .remove(KEY_TOKEN_RESET)
                                        .remove(KEY_TOKEN_X_COUNT)
                                        .remove(KEY_TOKEN_X_PCT)
                                        .remove(KEY_TOKEN_X_TIME)
                                        .remove(KEY_TOKEN_X_RESET)
                                        .remove(KEY_TOKEN_SYNC_TIME)
                                        .remove(KEY_TOKEN_REST_PATH)
                                        .remove(KEY_TOKEN_REST_FAIL_TIME)
                                        .remove(KEY_TOKEN_REST_FAIL_STREAK)
                                        .remove(KEY_TOKEN_DAY_DATE)
                                        .remove(KEY_TOKEN_DAY_FREE_BASE)
                                        .remove(KEY_TOKEN_DAY_X_BASE)
                                        .apply();
                                // v1.8: hapus juga file avatar — tampilan
                                // kembali ke logo "M" (bukan foto akun lama).
                                ProfileAvatar.deleteAvatar(MainActivity.this, profileId);
                                // v3.7: profil TERISOLASI — CookieManager
                                // proses utama TIDAK BOLEH disentuh (bukan
                                // cookie profil itu). Tandai reset + kirim
                                // broadcast hapus: browser terisolasi yang
                                // masih hidup menghapus cookienya sendiri
                                // dan menutup; kalau tidak hidup, flag
                                // dikonsumsi saat profil dibuka lagi.
                                if (Isolation.isIsolatedSlot(profileId)
                                        && MuseMultiApp.isIsolationSupported()) {
                                    prefs(profileId).edit()
                                            .putBoolean(KEY_RESET_REQUESTED, true)
                                            .apply();
                                    Intent wipe = new Intent(ACTION_WIPE_PROFILE);
                                    wipe.setPackage(getPackageName());
                                    wipe.putExtra(EXTRA_WIPE_PROFILE_ID, profileId);
                                    sendBroadcast(wipe, "com.wily.musemulti.permission.INTERNAL");
                                } else {
                                    // Legacy (proses utama): bersihkan juga
                                    // cookie WebView yang masih hidup.
                                    CookieManager cm = CookieManager.getInstance();
                                    cm.removeAllCookies(null);
                                    cm.flush();
                                }
                                Toast.makeText(MainActivity.this,
                                        name + " direset", Toast.LENGTH_SHORT).show();
                                buildProfileCards();
                            }
                        })
                        .setNegativeButton("Batal", null)
                        .show();
                        themeDialog(dlg);
            }
        });
        row2.addView(resetBtn);
        card.addView(row2);

        return card;
    }

    /**
     * v2.1: SAMAKAN DIALOG DENGAN TEMA APLIKASI. AlertDialog.Builder
     * bawaan memakai tema Light dari manifest, sehingga di mode gelap
     * dialog tampil PUTIH dan teks yang disetel warna TEXT (terang)
     * jadi HILANG — bukti HP Wily 4 Des 2026 ~06:19 WIB: dialog "Ubah
     * Nama Profil" putih dan "Akun Muse 1" di kolom input tidak terbaca.
     * Dipanggil SETELAH dialog.show(): latar window = BG aplikasi, SEMUA
     * TextView (judul, pesan, kolom input) = TEXT, hint = MUTED, tombol
     * (Batal/Simpan/Hapus) = GREEN. Judul/pesan dicari lewat traversal
     * view (bukan id internal) supaya tidak bergantung pada id framework.
     * Berlaku untuk SEMUA dialog: Ubah Nama Profil, Reset Cookie,
     * Hapus Akun, dan Pindah Profil (BrowserActivity).
     */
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
            android.widget.Button zb = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (zb != null) zb.setTextColor(GREEN);
        } catch (Exception ignored) {
        }
    }

    /** Traversal view dialog: semua TextView -> TEXT; EditText -> TEXT +
     *  hint MUTED (tombol diwarnai GREEN sesudah traversal oleh
     *  themeDialog, karena Button juga turunan TextView). */
    private void recolorDialogText(android.view.View v) {
        if (v instanceof android.widget.EditText) {
            android.widget.EditText et = (android.widget.EditText) v;
            et.setTextColor(TEXT);
            et.setHintTextColor(MUTED);
            return;
        }
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(TEXT);
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                recolorDialogText(g.getChildAt(i));
            }
        }
    }

    /**
     * v2.0: DIALOG EDIT NAMA PROFIL. EditText sudah terisi nama sekarang;
     * Simpan -> normalkan (ProfileStats.normalizeProfileName: spasi luar
     * dibuang, kosong = kembali ke default "Akun Muse N", maks 24 karakter
     * dipotong) -> simpan KEY_PROFILE_NAME -> rebuild kartu. Nama ikut
     * geser saat hapus akun (copyProfilePrefs menyalin semua data profil).
     * Tidak pernah crash pada input kosong/aneh. Dialog ikut tema
     * aplikasi (v2.1: themeDialog) supaya teks terbaca di kedua tema.
     */
    private void showRenameDialog(final int profileId) {
        final String def = "Akun Muse " + profileId;
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setText(getProfileName(profileId));
        input.setSingleLine(true);
        input.setSelection(input.getText().length());
        input.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        input.setTextSize(16);
        input.setTextColor(TEXT);
        input.setHint(def);
        // v2.1: hint = MUTED + latar kolom = CARD2 supaya teks/hint
        // terbaca di KEDUA tema (dialog gelap + teks terang; dialog
        // terang + teks gelap) — dulu teks terang di atas dialog putih.
        input.setHintTextColor(MUTED);
        input.setBackgroundColor(CARD2);
        int pad = dp(16);
        input.setPadding(pad, pad, pad, pad);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Ubah Nama Profil")
                .setView(input)
                .setPositiveButton("Simpan",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                String raw = input.getText() == null
                                        ? "" : input.getText().toString();
                                String saved = ProfileStats.normalizeProfileName(raw, def);
                                prefs(profileId).edit()
                                        .putString(KEY_PROFILE_NAME, saved).apply();
                                Toast.makeText(MainActivity.this,
                                        "Nama diubah jadi \"" + saved + "\"",
                                        Toast.LENGTH_SHORT).show();
                                buildProfileCards();
                            }
                        })
                .setNegativeButton("Batal", null)
                .show();
                themeDialog(dlg);
    }

    /**
     * HAPUS AKUN v1.5: dialog konfirmasi dulu, lalu hapus SEMUA data profil
     * itu dan GESER NAIK profil setelahnya (M3 jadi M2, dst.) supaya tidak
     * ada nomor yang bolong. Data profil lain TIDAK ikut terhapus, dan
     * cookie WebView yang sedang aktif tidak disentuh (penghapusan jalan
     * di daftar, bukan di dalam WebView). Minimal 1 profil harus tersisa.
     */
    private void deleteProfile(final int deletedId) {
        final int total = getProfileCount();
        if (total <= 1) {
            Toast.makeText(this, "Minimal 1 profil harus tersisa",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final String delName = getProfileName(deletedId);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Hapus Akun")
                .setMessage("Hapus " + delName + "? Cookie, status "
                        + "login, timer login, riwayat, dan URL terakhir profil "
                        + "ini akan dihapus. Profil lain tidak ikut terhapus.")
                .setPositiveButton("Hapus", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        // v3.7: hapus sesi proses terisolasi profil ini
                        // — broadcast (browser yang hidup menghapus
                        // cookie di prosesnya sendiri lalu menutup) +
                        // naikkan generasi (browser profil lain yang
                        // masih hidup menutup sendiri di onResume
                        // supaya id yang bergeser tidak tertukar).
                        if (Isolation.isIsolatedSlot(deletedId)
                                && MuseMultiApp.isIsolationSupported()) {
                            Intent wipe = new Intent(ACTION_WIPE_PROFILE);
                            wipe.setPackage(getPackageName());
                            wipe.putExtra(EXTRA_WIPE_PROFILE_ID, deletedId);
                            sendBroadcast(wipe, "com.wily.musemulti.permission.INTERNAL");
                            // Slot terakhir jadi yatim sesudah geser —
                            // hapus folder data WebView-nya (best-effort,
                            // sesudah jeda supaya proses sempat mati).
                            deleteIsolatedWebViewDir(total);
                        }
                        settingsPrefs(MainActivity.this)
                                .edit().putInt(KEY_PROFILE_GEN,
                                        settingsPrefs(MainActivity.this).getInt(
                                                KEY_PROFILE_GEN, 0) + 1)
                                .apply();
                        shiftProfilesDown(deletedId, total);
                        Toast.makeText(MainActivity.this,
                                delName + " dihapus",
                                Toast.LENGTH_SHORT).show();
                        buildProfileCards();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
                themeDialog(dlg);
    }

    /** Geser profil i+1..total ke i, hapus slot terakhir, kurangi jumlah.
     *  v1.8: file avatar ikut geser (avatar_<i+1>.png -> avatar_<i>.png)
     *  supaya foto tidak tertukar antar profil sesudah penghapusan. */
    private void shiftProfilesDown(int deletedId, int total) {
        for (int i = deletedId; i < total; i++) {
            copyProfilePrefs(i + 1, i);
        }
        // v1.8: file avatar ikut digeser (avatar_<i+1>.png pindah ke
        // avatar_<i>.png, file slot terakhir dihapus) — sinkron dengan
        // copyProfilePrefs di atas yang menggeser KEY_AVATAR_URL.
        ProfileAvatar.shiftAvatarFiles(this, deletedId, total);
        prefs(total).edit().clear().apply();
        settingsPrefs(this)
                .edit().putInt(KEY_PROFILE_COUNT, total - 1).apply();
    }

    /** Salin SEMUA data satu profil (cookie, flag, timer, riwayat, URL,
     *  mode lama, flag migrasi) ke slot profil lain, apa adanya.
     *  v3.7: KEY_V37_MIGRATED TIDAK disalin — slot yang dipakai ulang
     *  harus impor ulang cookie profilnya sendiri, bukan mewarisi
     *  sesi profil yang dihapus / bergeser. */
    private void copyProfilePrefs(int fromId, int toId) {
        StateStore from = prefs(fromId);
        StateStore.Editor e = prefs(toId).edit();
        e.clear();
        for (java.util.Map.Entry<String, ?> en : from.getAll().entrySet()) {
            if (KEY_V37_MIGRATED.equals(en.getKey())) continue;
            Object v = en.getValue();
            if (v instanceof String) e.putString(en.getKey(), (String) v);
            else if (v instanceof Long) e.putLong(en.getKey(), (Long) v);
            else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
            else if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
            else if (v instanceof Float) e.putFloat(en.getKey(), (Float) v);
            // v3.21: StateStore.decode mengembalikan Double untuk
            // angka desimal — dulu nilai Double TIDAK disalin saat
            // profil bergeser (data hilang diam-diam).
            else if (v instanceof Double) {
                e.putFloat(en.getKey(),
                        ((Double) v).floatValue());
            } else if (v instanceof Number) {
                e.putLong(en.getKey(), ((Number) v).longValue());
            }
        }
        e.apply();
    }

    /**
     * v3.7: hapus folder data WebView slot terisolasi (best-effort,
     * sesudah jeda 3 detik supaya proses :spaceN sempat mati sesudah
     * broadcast wipe). Dipakai hapus profil — slot terakhir jadi
     * yatim sesudah profil digeser.
     */
    private void deleteIsolatedWebViewDir(final int slot) {
        if (!Isolation.isIsolatedSlot(slot)) return;
        final java.io.File dir = new java.io.File(getFilesDir().getParent(),
                Isolation.webViewDataDirName(slot));
        new android.os.Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                // v3.19: slot dipakai lagi (tambah/buka cepat) ->
                // jangan hapus folder WebView yang sedang aktif.
                if (slot <= getProfileCount()) return;
                deleteRecursively(dir);
            }
        }, 3000);
    }

    private static void deleteRecursively(java.io.File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            java.io.File[] kids = f.listFiles();
            if (kids != null) {
                for (java.io.File k : kids) deleteRecursively(k);
            }
        }
        f.delete();
    }

    /**
     * v1.9: PILIH AVATAR MANUAL — jaminan bila deteksi otomatis tetap
     * tidak menemukan foto avatar akun Muse (yang terjadi di HP Wily
     * pada v1.8). Ketuk avatar di kartu profil membuka pemilih gambar
     * sistem (ACTION_GET_CONTENT image/*, TANPA permission tambahan —
     * pengguna yang memilih filenya sendiri). Gambar di-center-crop
     * kotak, di-downscale maks 128px, disimpan files/avatar_<id>.png
     * dan ditandai KEY_AVATAR_MANUAL supaya deteksi otomatis tidak
     * menimpanya. Foto ini tampil di kartu, toolbar, bar bawah, dan
     * dialog Pindah Profil. Logout/reset menghapusnya (kembali logo M).
     */
    private void pickAvatar(int profileId) {
        pendingAvatarProfile = profileId;
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("image/*");
        it.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(it, "Pilih foto avatar"),
                    REQ_PICK_AVATAR);
        } catch (Exception e) {
            pendingAvatarProfile = -1;
            Toast.makeText(this, "Tidak ada pemilih gambar di HP ini",
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // v3.7: hasil pemilih file SAF (cadangan / pulihkan).
        if (requestCode == REQ_BACKUP_CREATE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                writeBackupToUri(data.getData());
            }
            return;
        }
        if (requestCode == REQ_BACKUP_OPEN) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                readBackupFromUri(data.getData());
            }
            return;
        }
        if (requestCode != REQ_PICK_AVATAR) return;
        final int pid = pendingAvatarProfile;
        pendingAvatarProfile = -1;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (pid < 1 || pid > getProfileCount()) return;
        final Uri uri = data.getData();
        // Decode di thread background — foto galeri bisa besar (MB-an)
        // dan decode di UI thread akan membuat daftar tersendat.
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = savePickedAvatar(pid, uri);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        if (ok) {
                            Toast.makeText(MainActivity.this,
                                    "Avatar " + getProfileName(pid) + " diganti",
                                    Toast.LENGTH_SHORT).show();
                            buildProfileCards();
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "Gambar tidak bisa dipakai",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * v3.7: dialog Kunci (PIN/biometrik, model seed949 LockActivity).
     * Kunci AKTIF -> tanya: ubah PIN / matikan kunci (minta PIN dulu
     * lewat LockActivity mode unlock? TIDAK — matikan/ubah langsung
     * dari sini sesudah PIN lama benar di dialog ini). Sederhana dan
     * jujur: ubah PIN = buka LockActivity mode setup (PIN lama TIDAK
     * ditanya — kunci sudah terbuka karena pengguna ada di dalam
     * aplikasi); matikan = hapus hash PIN (LockStore.disable).
     * Kunci NONAKTIF -> buka LockActivity mode setup.
     */
    private void showLockDialog() {
        if (!LockStore.isEnabled(this)) {
            Intent lock = new Intent(this, LockActivity.class);
            lock.putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SETUP);
            startActivity(lock);
            return;
        }
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Kunci aplikasi aktif")
                .setMessage("PIN + kunci ulang otomatis sesudah 3 menit "
                        + "tidak dipakai. Biometrik: "
                        + (LockStore.isBiometricEnabled(this)
                                ? "aktif" : "nonaktif")
                        + ".\n\nLupa PIN = hapus data aplikasi "
                        + "(tidak ada jalan kembali).")
                .setPositiveButton("Ubah PIN",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d, int w) {
                                Intent lock = new Intent(MainActivity.this,
                                        LockActivity.class);
                                lock.putExtra(LockActivity.EXTRA_MODE,
                                        LockActivity.MODE_SETUP);
                                startActivity(lock);
                            }
                        })
                .setNeutralButton("Matikan kunci",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d, int w) {
                                LockStore.disable(MainActivity.this);
                                Toast.makeText(MainActivity.this,
                                        "Kunci dimatikan.",
                                        Toast.LENGTH_SHORT).show();
                                buildProfileCards();
                            }
                        })
                .setNegativeButton("Tutup", null)
                .show();
        themeDialog(dlg);
    }

    /**
     * v3.7: CADANGKAN profil — HANYA metadata (id + nama), TIDAK
     * PERNAH cookie/sesi (ProfileBackup). File dipilih pengguna
     * lewat pemilih dokumen sistem (SAF, tanpa izin storage).
     */
    private void exportBackup() {
        java.util.ArrayList<ProfileBackup.Entry> entries =
                new java.util.ArrayList<ProfileBackup.Entry>();
        for (int i = 1; i <= getProfileCount(); i++) {
            entries.add(new ProfileBackup.Entry(i, getProfileName(i)));
        }
        pendingBackupText = ProfileBackup.buildJson(entries).toString();
        Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("application/json");
        it.putExtra(Intent.EXTRA_TITLE,
                ProfileBackup.DEFAULT_FILE_NAME);
        try {
            startActivityForResult(it, REQ_BACKUP_CREATE);
        } catch (Exception e) {
            Toast.makeText(this, "Pemilih dokumen tidak tersedia.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private String pendingBackupText = "";

    private void writeBackupToUri(final Uri uri) {
        final String text = pendingBackupText;
        pendingBackupText = "";
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    java.io.OutputStream out = getContentResolver()
                            .openOutputStream(uri);
                    if (out != null) {
                        out.write(text.getBytes("UTF-8"));
                        out.close();
                        ok = true;
                    }
                } catch (Exception ignored) {
                }
                final boolean done = ok;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(MainActivity.this,
                                done ? "Cadangan tersimpan (hanya nama "
                                        + "profil — tanpa sesi)."
                                        : "Gagal menyimpan cadangan.",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    /**
     * v3.7: PULIHKAN profil dari file cadangan — tambah profil baru
     * untuk tiap entri (nama ikut, sesi tetap kosong — login ulang
     * per profil). Entri yang namanya sama dengan profil yang sudah
     * ada dilewati (tidak didobel).
     */
    private void importBackup() {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("application/json");
        try {
            startActivityForResult(it, REQ_BACKUP_OPEN);
        } catch (Exception e) {
            Toast.makeText(this, "Pemilih dokumen tidak tersedia.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void readBackupFromUri(final Uri uri) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text = "";
                try {
                    java.io.InputStream in = getContentResolver()
                            .openInputStream(uri);
                    if (in != null) {
                        java.io.ByteArrayOutputStream bos =
                                new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bos.write(buf, 0, n);
                            if (bos.size() > 1024 * 1024) break; // v3.19 cap 1MB
                        }
                        in.close();
                        text = bos.toString("UTF-8");
                    }
                } catch (Exception ignored) {
                }
                final String content = text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        applyBackupText(content);
                    }
                });
            }
        }).start();
    }

    private void applyBackupText(String text) {
        java.util.ArrayList<ProfileBackup.Entry> entries;
        try {
            entries = ProfileBackup.parse(text);
        } catch (ProfileBackup.BackupException e) {
            Toast.makeText(this, "File cadangan tidak valid: "
                    + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        int added = 0;
        for (ProfileBackup.Entry en : entries) {
            boolean exists = false;
            for (int i = 1; i <= getProfileCount(); i++) {
                if (getProfileName(i).equals(en.name)) {
                    exists = true;
                    break;
                }
            }
            if (exists) continue;
            if (getProfileCount() >= 50) break;
            int n = getProfileCount() + 1;
            settingsPrefs(this)
                    .edit().putInt(KEY_PROFILE_COUNT, n).apply();
            markMigrated(n);
            if (en.name != null && !en.name.trim().isEmpty()
                    && !en.name.equals("Akun Muse " + n)) {
                prefs(n).edit().putString(KEY_PROFILE_NAME,
                        en.name.trim()).apply();
            }
            added++;
        }
        Toast.makeText(this,
                added > 0
                        ? added + " profil dipulihkan (tanpa sesi — "
                                + "login ulang per profil)."
                        : "Tidak ada profil baru — semua nama sudah ada.",
                Toast.LENGTH_LONG).show();
        buildProfileCards();
    }

    /**
     * Baca gambar dari Uri, center-crop kotak, downscale maks 128px,
     * simpan sebagai avatar profil. False bila apa pun gagal (file
     * bukan gambar, decode gagal, simpan gagal) — tidak pernah crash.
     */
    private boolean savePickedAvatar(int profileId, Uri uri) {
        Bitmap decoded = null;
        Bitmap cropped = null;
        Bitmap scaled = null;
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) return false;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            try { in.close(); } catch (Exception ignored) {}
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;
            InputStream in2 = getContentResolver().openInputStream(uri);
            if (in2 == null) return false;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = AvatarPick.sampleSizeFor(
                    bounds.outWidth, bounds.outHeight, 1024);
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            decoded = BitmapFactory.decodeStream(in2, null, o);
            try { in2.close(); } catch (Exception ignored) {}
            if (decoded == null || decoded.isRecycled()) return false;
            // Center-crop kotak dari tengah gambar.
            int side = Math.min(decoded.getWidth(), decoded.getHeight());
            int x = (decoded.getWidth() - side) / 2;
            int y = (decoded.getHeight() - side) / 2;
            cropped = Bitmap.createBitmap(decoded, x, y, side, side);
            if (cropped == null) return false;
            if (side > ProfileAvatar.MAX_PX) {
                scaled = Bitmap.createScaledBitmap(cropped,
                        ProfileAvatar.MAX_PX, ProfileAvatar.MAX_PX, true);
                if (scaled == null) return false;
            } else {
                scaled = cropped;
                cropped = null; // jangan recycle bitmap yang dipakai.
            }
            if (!ProfileAvatar.saveAvatar(this, profileId, scaled)) return false;
            prefs(profileId).edit()
                    .putBoolean(KEY_AVATAR_MANUAL, true)
                    .remove(KEY_AVATAR_URL)
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        } catch (OutOfMemoryError e) {
            return false;
        } finally {
            if (decoded != null && !decoded.isRecycled()) decoded.recycle();
            if (cropped != null && !cropped.isRecycled()) cropped.recycle();
            if (scaled != null && scaled != cropped && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
