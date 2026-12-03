# Muse Multi — README

**Muse Multi v1.7** — satu APK Android untuk berpindah di antara akun-akun Muse
milik sendiri tanpa logout-login ulang. Profil TANPA BATAS: awal 5 profil,
bisa tambah terus.

> **Bukan aplikasi resmi Meta/Muse.** Aplikasi ini hanya membungkus situs
> https://muse.ai di WebView Android. Tidak ada hubungan dengan Meta/Muse,
> dan nama "Muse Multi" bukan nama resmi.

- Paket: `com.wily.musemulti`
- Versi: 1.7 (versionCode 8)
- minSdk 21 (Android 5.0+), targetSdk 28, compileSdk 34
- Ukuran APK: ±287 KB (naik dari 127 KB karena background gambar 155 KB)
- SHA-256 APK:
  `da5e61101c623bc6cb8dd21609a09687fde502546df76e2d25f4d1222e9487d8`
- Tanda tangan: 1 signer, RSA 2048, CN=Wily (self-signed, keystore lokal —
  keystore SAMA dengan v1.0/v1.1/v1.2/v1.3/v1.4/v1.5/v1.6, sertifikat SHA-256
  `54f0487b0a88b01d7da6dbef8b032562513eb9985230858363eda66ad29bc544`).
  Verifikasi `apksigner verify`: v1, v2, dan v3 = true.

## Yang baru di v1.7 (background anime + tampilan error koneksi rapi + retry otomatis)

**1. Background gambar di layar utama (permintaan Wily, screenshot HP
3 Des 2026 20:44 WIB + wallpaper anime kiriman):** layar daftar profil kini
memakai wallpaper anime kiriman Wily sebagai latar — cewek berseragam sekolah
pegang kamera, langit biru + awan (file asli 828x1792, 173 KB, dipakai persis
tanpa gambar lain; dioptimasi JPEG kualitas 80 → 155 KB, lebar sudah ≤1080
jadi tidak perlu di-downscale). Gambar dipasang sebagai ImageView CENTER_CROP
di dasar FrameLayout (memenuhi layar tanpa gepeng/distorsi), di BELAKANG
konten. Keterbacaan dijaga dengan scrim di atas gambar, di bawah konten:
hitam 60% di tema MALAM, putih 60% di tema SIANG — teks hijau/putih (malam)
dan teks gelap (siang) tetap terbaca jelas di kedua tema walau gambar
langitnya terang. Kartu profil memakai latar CARD semi-transparan (alpha
~90%) supaya sedikit latar terlihat tapi teks di kartu tetap kontras penuh.
Bitmap di-decode sekali di onCreate sebagai RGB_565 (~3 MB) dan di-recycle
di onDestroy, jadi scroll tetap halus dan tidak OOM. Layar browser
(BrowserActivity/WebView) TIDAK diubah — WebView menutupi layar penuh.

**2. Tampilan error koneksi rapi (bug dilaporkan Wily, screenshot HP
3 Des 2026 20:47 WIB, BrowserActivity Akun Muse 1):** WebView menampilkan
halaman error mentah Android — "Halaman web tidak tersedia ... karena:
net::ERR_NAME_NOT_RESOLVED", teks gelap di atas latar gelap, HAMPIR TIDAK
TERBACA — DAN bar bawah tetap menampilkan avatar M1 + centang + "M1 •
muse.ai • SESI TERSIMPAN (2)" + "LOGIN 00:00:44" yang BERJALAN, padahal
halamannya tidak termuat sama sekali.

**KOREKSI Wily (20:49 WIB): koneksi HP-nya NORMAL — YouTube dibuka lancar.**
Jadi tebakan mode pesawat SALAH dan tidak dijadikan penyebab. Pengecekan kode:
BrowserActivity TIDAK memakai proxy, DNS custom, atau pemblokiran domain apa
pun (hanya WebSettings standar + User-Agent bawaan + shouldOverrideUrlLoading
yang mengembalikan false) — tidak ada setting di kode yang bisa merusak DNS
muse.ai. Kegagalan ini diperlakukan sebagai kegagalan DNS sesaat.

**Perbaikan di v1.7:**
1. **Retry otomatis:** saat onReceivedError ERR_NAME_NOT_RESOLVED /
   ERR_INTERNET_DISCONNECTED / timeout / gagal konek, aplikasi mencoba muat
   ulang otomatis sampai 3x dengan jeda 1,5 detik — baru setelah 3x gagal
   tampilan error dimunculkan. Hitungan retry direset tiap load sukses dan
   tiap percobaan manual (tombol MUAT ULANG / ganti profil).
2. **Tampilan error DALAM APLIKASI** (menggantikan halaman error mentah):
   gaya pixel, latar BG tidak transparan, ikon refresh vector, judul
   "GAGAL MEMUAT" / "TIDAK ADA KONEKSI", teks "muse.ai tidak dapat dimuat,
   coba lagi." — TANPA menyalahkan mode pesawat/WiFi pengguna. Tombol
   "MUAT ULANG" (hijau, coba lagi) + "KEMBALI KE DAFTAR". Terbaca di tema
   malam DAN siang. Error HTTP server (mis. 502) juga tampil rapi di sini.
3. **Status + uptime JANGAN klaim login saat gagal muat:** saat halaman
   gagal dimuat, bar bawah menampilkan "M1 • muse.ai • TIDAK ADA KONEKSI"
   (bukan "SESI TERSIMPAN"), avatar + "LOGIN HH:MM:SS" disembunyikan dan
   timer uptime TIDAK dijalankan — flag login-confirmed dari sesi sebelumnya
   tidak membuat aplikasi mengklaim sedang login. Timer hanya berjalan saat
   halaman berhasil dimuat DAN login terkonfirmasi. onPageFinished yang
   tetap dipanggil sesudah error juga diabaikan (tidak menyimpan URL/cookie
   dan tidak mengecek status login dari halaman yang gagal).
4. **Deteksi koneksi sebelum load:** kalau tidak ada jaringan aktif saat
   membuka profil / ganti profil, langsung tampilkan error rapi di atas
   tanpa membiarkan WebView menampilkan error mentah.
5. v1.7 TIDAK me-reset profil saat pertama dibuka (tidak ada migrasi baru)
   — data, jumlah profil (1 profil di HP Wily, terverifikasi 20:44 WIB),
   dan status login v1.6 tetap seperti semula.

**Catatan build dari source:** file `res/drawable/app_background.jpg`
(wallpaper anime di atas) TIDAK ada di repo GitHub karena GitHub snapshot
push menolak file biner — repo hanya berisi kode. Untuk build dari source,
salin dulu file wallpaper aslinya ke `app/src/main/res/drawable/` dengan
nama `app_background.jpg` (JPEG, lebar maks ~1080px); tanpa file itu,
build gagal di aapt2 (resource tidak ditemukan). APK release sudah
mengandung gambarnya, jadi install biasa tidak terpengaruh.

## Yang baru di v1.6 (HAPUS AKUN benar-benar menghapus + uptime/avatar di browser)

**Bug yang dilaporkan Wily (VIDEO HP, 3 Des 2026 20:08 WIB, sesudah
install v1.5):** ketuk HAPUS AKUN M1 → dialog konfirmasi → HAPUS →
toast "Akun Muse 1 dihapus" → TAPI M1 MASIH ADA di daftar, jumlah profil
TETAP 5, ringkasan tetap "5 PROFIL / 0/5". Diulang untuk M2 dan M1 lagi —
tetap tidak hilang. Wily: "nggak bisa dihapus, lihat video, dan kenapa
0/5 jangan gitu, cuma 1 sisakan".

**Penyebab pasti (satu baris):** `MainActivity.getProfileCount()` memakai
`Math.max(5, n)` dengan komentar "tidak pernah < 5". `shiftProfilesDown()`
sudah benar menyimpan total-1 (mis. 4), TAPI jumlah kartu selalu di-clamp
balik ke 5, jadi slot terakhir yang sudah dikosongkan muncul lagi sebagai
profil kosong. Toast "dihapus" muncul karena datanya memang terhapus —
kartunya saja yang tidak pernah berkurang.

**Perbaikan di v1.6:**
1. `getProfileCount()` kini `Math.max(1, n)` — minimal 1 profil harus
   tersisa (sesuai aturan deleteProfile), dan tidak ada lagi clamp 5 di
   mana pun (grep: satu-satunya `Math.max` di seluruh kode). Hapus M1 dari
   5 → 4 kartu, M2 lama jadi M1 (data ikut geser), ringkasan "4 PROFIL" +
   "n/4 LOGIN" + bar 4 kotak. Hapus terus sampai tersisa 1 → tombol HAPUS
   AKUN nonaktif, jumlah tidak pernah 0. Logika ini dites 17 kasus,
   semua lolos (hapus awal/tengah/akhir, blokir saat tersisa 1).
2. Bonus perbaikan terkait: sel ringkasan LOGIN dulu hardcode "/5"
   ("0/5" sesudah hapus ke 4 profil) — sekarang penyebut dinamis "n/N".
3. **Uptime + avatar di layar browser:** saat profil SUDAH LOGIN (sinyal
   v1.5 yang sama: flag halaman DAN cookie token), bar status bawah WebView
   menampilkan avatar kotak profil (M1..Mn, sama seperti di daftar) +
   "LOGIN HH:MM:SS" yang berdetik tiap 1 detik (dari `loginSince` yang
   sama dengan timer kartu). Saat BELUM login, avatar + uptime TIDAK tampil
   (bukan 00:00:00). Timer ikut ganti profil, berhenti saat keluar dari
   browser / logout / reset, dan Handler dihentikan di onPause/onDestroy
   (tidak ada timer yang bocor). Letak di bar bawah (bukan overlay) supaya
   tidak menutupi konten muse.ai, tombol kirim, atau menu hamburger.
4. v1.6 TIDAK me-reset profil saat pertama dibuka (tidak ada migrasi baru)
   — data, jumlah profil, dan status login v1.5 tetap seperti semula.

## Yang baru di v1.5 (perbaikan DEFINITIF login palsu + profil tanpa batas + tema + menu hamburger)

**Bug yang dilaporkan Wily (screenshot HP, 3 Des 2026 19:31 WIB, sesudah
install v1.4):** Info aplikasi TERBUKTI "Muse Multi versi 1.4", tapi
ringkasan MASIH "1/5 LOGIN" + "1 DARI 5 PROFIL SUDAH LOGIN" + kotak ke-5
terisi, padahal Akun Muse 1 "belum pernah dibuka" + "BELUM LOGIN" dan
Akun Muse 2 "Terakhir dibuka 03 Des 2026 18:46" + "BELUM LOGIN". Wily:
belum ada yang login, harus 0/5.

**Penyebab pasti:** di v1.4 semua hitungan sudah lewat
`LoginStatus.authCookieCount()` — jadi 1/5 itu BUKAN hitungan lama. Satu
profil (kotak ke-5 = M5) menyimpan cookie bernama session/auth/token yang
LOLOS penanda v1.4 yang sudah diperketat. Artinya muse.ai menetapkan
cookie bernama session/auth/token untuk pengunjung BELUM LOGIN juga (atau
nilainya kosong/anonim). Heuristik NAMA cookie saja TIDAK BISA
membedakannya — ini risiko yang sudah ditulis di laporan v1.4.

**Perbaikan di v1.5 — deteksi login DUA SINYAL (bukan nama cookie saja):**
1. **Sinyal halaman (definitif):** setelah muse.ai selesai dimuat,
   `BrowserActivity` menjalankan `evaluateJavascript` yang memeriksa
   apakah halaman menampilkan tombol login yang terlihat ("Log in" /
   "Sign in" / "Masuk" pada button/a/[role=button]/submit). Hasilnya
   disimpan sebagai flag `KEY_LOGIN_CONFIRMED` per profil. Flag ini
   HANYA true bila halaman TIDAK menampilkan tombol login DAN ada cookie
   penanda login bernilai token. Hanya boolean sudah-login/belum yang
   dibaca — TIDAK mengambil isi chat/pesan apa pun, bukan scraping.
2. **Nilai cookie diperiksa:** `authCookieCount()` mengabaikan cookie
   yang nilainya kosong, <8 karakter, atau "0"/"false"/"guest"/"anon"/
   diawali "null" — nilai anonim, bukan token sesi.
3. **Status = flag halaman DAN cookie token.** Chip kartu, ringkasan n/N,
   bar kemajuan, status browser, dan pemilih profil semuanya memakai
   `LoginStatus.isProfileLoggedIn()` — bila salah satu sinyal tidak ada
   → BELUM LOGIN, hitungan 0.
4. **Migrasi v1.5** (flag `migrated_v15_login_fix`, sekali jalan): RESET
   SEMUA profil ke BELUM LOGIN — hapus cookie tersimpan + flag lama
   semua profil, karena semua hitungan v1.1–v1.4 sudah terbukti tidak
   bisa dipercaya. "Terakhir dibuka"/URL terakhir dipertahankan. Profil
   yang memang sudah login tinggal login ulang sekali.
5. **Profil TANPA BATAS:** awal tetap 5, tombol "+ TAMBAH PROFIL" di
   bawah daftar menambah satu profil baru tiap ketuk (Akun Muse 6, 7, 8,
   dst). Jumlah disimpan di `KEY_PROFILE_COUNT`. Ringkasan: "N PROFIL",
   "n/N LOGIN", "n DARI N PROFIL SUDAH LOGIN" / "BELUM ADA PROFIL
   LOGIN"; kotak bar mengecil mengikuti jumlah (18dp ≤5, 12dp ≤10,
   8dp >10). Pemilih profil menampilkan semua profil (scroll bila banyak).
6. **Timer login realtime + riwayat:** begitu profil terkonfirmasi login,
   `KEY_LOGIN_SINCE` disimpan. Kartu menampilkan "LOGIN HH:MM:SS" yang
   berdetik tiap 1 detik (hanya TextView timer yang di-update, daftar
   tidak di-rebuild — tidak kedip/reset scroll). Di bawahnya: "Terakhir
   login: 03 Des 2026 19:40" (riwayat, maks 10 entri per profil, terbaru
   dulu). Timer hilang bila belum login; logout/reset menghapus timestamp
   (riwayat tetap tersimpan).
7. **Tema MALAM/SIANG/SYSTEM + ikon vector:** tombol tema di pojok kanan
   atas header, siklus SYSTEM → MALAM → SIANG → SYSTEM, tersimpan
   (`KEY_THEME`, default "system"). SYSTEM auto-detect dari sistem HP
   saat dibuka DAN `onResume`. MALAM = palet lama (BG #0B1210, hijau
   #4ADE80); SIANG = terang (BG #F2F5F2, kartu putih, hijau #16A34A).
   Semua warna ikut tema. Ikon = VectorDrawable Android (bukan emoji):
   ic_moon, ic_sun, ic_auto, ic_play, ic_phone, ic_desktop, ic_trash,
   ic_plus, ic_switch, ic_check, ic_circle, ic_back, ic_refresh, ic_menu
   (14 file). Karakter unicode ▶ ✕ ⇄ ○ ■ dihapus dari tombol/chip,
   diganti vector + teks polos.
8. **HAPUS AKUN + MODE HP/PC DIHAPUS:** tombol MODE HP/PC dihapus dari
   kartu (Wily: "itu apaan dah"); WebView selalu mode HP (User-Agent
   bawaan). Di tempatnya ada tombol HAPUS AKUN (ikon trash, merah).
   Ketuk → dialog konfirmasi → hapus SEMUA data profil itu, profil
   setelahnya GESER NAIK (M3 jadi M2, dst.) supaya tidak ada nomor
   bolong; minimal 1 profil tersisa. Ringkasan n/N + bar langsung
   dihitung ulang. Dites: hapus tengah, hapus terakhir, blokir saat
   tersisa 1 — semua lolos.
9. **Menu hamburger di browser (menggantikan tombol SELESAI di toolbar +
   tombol melayang "AKUN"):** satu tombol hamburger (ikon 3 garis, vector)
   di pojok kanan atas toolbar. Ketuk → menu turun rapi berisi SELESAI,
   PINDAH AKUN, dan Tema: System/Malam/Siang. Menu tertutup saat ketuk
   di luar, pilih item, atau tombol Back. TIDAK ADA lagi tombol melayang
   yang menutupi konten muse.ai. Bar status bawah browser tetap ada.
10. **Waktu login di dialog "Pindah profil Muse":** tiap baris kini
    menampilkan durasi login realtime ("LOGIN 00:12:34 • N cookie",
    berdetik selama dialog terbuka) + "Login sejak HH:mm" untuk profil
    login; untuk yang belum login: "Belum login" + "Terakhir login: ..."
    bila ada riwayatnya. Baris tetap pas di lebar HP 360px, dialog
    scroll mengikuti jumlah profil tanpa batas.
11. **Tes:** `LoginStatus` standalone 29/29 lolos (cookie anonim 9 →
    0; session kosong/pendek/guest/false → 0; session/Supabase/Clerk/
    muse_session/__Secure/auth token panjang → 1; flag false → belum
    login walau ada token). Logika geser-hapus dites (simulasi Map):
    hapus tengah, hapus terakhir, blokir saat 1 — semua lolos.
12. **Catatan jujur:** nama cookie login muse.ai yang sebenarnya tetap
    belum bisa dipastikan (curl ditolak 403); DOM login muse.ai belum
    terverifikasi di perangkat nyata — pengecekan tombol login via JS
    adalah asumsi terbaik (hanya elemen klik button/a/[role=button]/
    submit yang diperiksa, bukan teks halaman mentah, supaya isi chat
    tidak memicu false negative). Bila muse.ai memakai elemen login di
    luar selector itu, flag tetap false (false negative yang aman).
    Belum ada pengujian di HP fisik/emulator — verdict install + login
    di HP Wily tetap diperlukan, terutama: ringkasan harus 0/5 setelah
    install v1.5, timer berdetik, tambah profil, hapus akun geser, dan
    tema system mengikuti HP.

## Yang baru di v1.4 (perbaikan ringkasan login palsu — PENTING)

**Bug yang dilaporkan Wily (screenshot HP, 3 Des 2026 18:51 WIB, sesudah
install v1.3):** Akun Muse 1 dan 2 sudah benar "○ BELUM LOGIN" (migrasi
v1.3 berhasil untuk mereka), TAPI ringkasan di atas masih "1/5 LOGIN" /
"1 DARI 5 PROFIL SUDAH LOGIN" dan bar kemajuan justru mengisi kotak KE-5.

**Penyebab pasti:** semua titik hitungan (ringkasan, bar, chip kartu,
status browser, pemilih profil) di v1.3 sudah lewat
`LoginStatus.authCookieCount()` — tidak ada hitungan lama yang tersisa.
Jadi yang salah adalah penanda v1.3 sendiri: penanda "muse", "user",
"access", "refresh" terlalu longgar. Satu profil yang tidak terlihat di
screenshot (M5, sesuai kotak ke-5 yang terisi) menyimpan cookie anonim
pengenal perangkat/pengunjung (mis. "muse_device_id", "muse_visitor_id",
"user_id"/"userId", "device_id") yang mengandung "muse"/"user"/"access"
tapi tidak mengandung satu pun pengecualian anonim v1.3. Ditambah migrasi
v1.3 hanya sekali jalan: profil yang sekali dinilai login (palsu) tidak
pernah dievaluasi ulang lagi.

**Perbaikan di v1.4:**
1. Penanda longgar "muse", "user", "access", "refresh" DIHAPUS.
   Tidak ada yang hilang: "access_token"/"refresh_token" sudah mengandung
   "token"; "muse_session"/"muse_auth" sudah mengandung "session"/"auth".
   Penanda yang tersisa: session, auth, token, login, logged_in,
   loggedin, clerk, supabase, sb-, __secure.
2. Pengecualian anonim diperluas (dicek DULUAN, sebelum penanda): device,
   visitor, distinct, fingerprint, cfuvid, cf_, user_id, userid, user-id,
   user_type, useragent, user_agent, authenticity_token (token CSRF,
   bukan token login), is_anonymous, logged_out, loggedout, not_logged,
   visitor_id, device_id.
3. **Migrasi baru v1.4** (flag terpisah `migrated_v14_login_fix`):
   mengevaluasi ulang SEMUA profil dengan LoginStatus yang diperketat,
   walau migrasi v1.3 sudah jalan. Profil yang tidak punya cookie penanda
   login akan dihapus cookie tersimpannya dan kembali "○ BELUM LOGIN".
   "Terakhir dibuka" dan URL terakhir tetap dipertahankan.
4. **Ringkasan dihitung sekali jalan dari satu array yang sama:**
   angka "n/5", teks "n DARI 5 PROFIL SUDAH LOGIN", dan bar kemajuan
   5 kotak semuanya berasal dari satu array boolean per profil — kotak
   ke-i terisi HANYA kalau profil ke-i login, berurutan dari kiri
   (kotak 1 = M1, ..., kotak 5 = M5). Kalau tidak ada yang login:
   "0/5" + semua kotak kosong + teks "BELUM ADA PROFIL LOGIN".
5. Logika dites standalone 39 kasus, semua lolos: 9 cookie anonim → 0,
   muse_device_id / user_id / _cfuvid / device_id / authenticity_token
   → 0, session/supabase/clerk/muse_session/__Secure/auth token → login,
   ringkasan 0/5, hanya-M5 → 1/5 + hanya kotak 5 terisi, hanya-M1 →
   hanya kotak 1 terisi.
6. Catatan jujur: nama cookie login muse.ai yang sebenarnya tetap belum
   bisa dipastikan (curl ditolak 403), jadi deteksi ini heuristik nama
   cookie. Kalau muse.ai memakai nama cookie sesi yang tidak mengandung
   satu pun penanda di atas, status bisa tampil BELUM LOGIN padahal sudah
   login (false negative yang aman).

## Yang baru di v1.3 (perbaikan bug status cookie — PENTING)

**Bug yang dilaporkan Wily (screenshot HP, 3 Des 2026 18:36 WIB):**
Akun Muse 1 tampil "COOKIE TERSIMPAN (9)" + "Terakhir dibuka 03 Des 2026
18:36" padahal belum login sama sekali. Penyebabnya: status dihitung dari
JUMLAH SEMUA cookie muse.ai, dan sekadar membuka muse.ai sudah menyimpan
9 cookie anonim situs (Cloudflare, analytics, consent, dll).

**Perbaikan di v1.3:**
1. Profil HANYA dianggap login kalau ada **cookie penanda login**
   (auth/session). Cookie anonim tidak pernah dihitung lagi.
   Penanda yang dipakai (nama cookie, case-insensitive): session, auth,
   token, login, muse, clerk, supabase, sb-, __secure, access, refresh,
   user. Cookie anonim yang eksplisit dikecualikan dulu (jadi tidak bisa
   lolos lewat penanda): cf_clearance/cf_bm/cf_chl, _ga/_gid/_gat/_gcl,
   _fbp, consent/pref/theme/locale/analytics/tracking, csrftoken/xsrf,
   anon/guest. Logika ini dites dengan 10 kasus (9 cookie anonim → 0,
   csrftoken → 0, session/supabase/clerk/muse/__Secure/auth token → login).
2. **Migrasi otomatis saat v1.3 pertama dibuka:** cookie tersimpan lama
   yang hanya berisi cookie anonim dihapus, status profil kembali
   "○ BELUM LOGIN" (hitungan 0). "Terakhir dibuka" dan URL terakhir
   tetap dipertahankan. Profil yang memang sudah login beneran (ada cookie
   penanda login) tidak disentuh.
3. Kartu ringkasan "LOGIN n/5" dan bar kemajuan pixel kini memakai hitungan
   login beneran ini. Status di toolbar browser dan pemilih profil juga
   sudah memakai hitungan yang sama.
4. Catatan jujur: nama cookie login muse.ai yang sebenarnya belum bisa
   dipastikan (curl ke muse.ai ditolak 403, DOM login tidak terverifikasi),
   jadi deteksi ini **heuristik nama cookie**. Kalau muse.ai memakai nama
   cookie sesi yang tidak mengandung satu pun penanda di atas, status bisa
   tampil BELUM LOGIN padahal sudah login — itu false negative yang aman
   (pengguna tetap bisa login dan memakai WebView seperti biasa, tidak ada
   data yang hilang). Pengecekan halaman via JS tidak ditambahkan karena
   DOM muse.ai tidak terverifikasi dan heuristik teks tombol login berisiko
   salah.

## Yang baru di v1.2 (UI lebih bagus, gaya pixel tetap)

Fungsi TIDAK berubah — tetap 5 profil, cookie per profil, ganti profil
simpan-bersihkan-pulihkan, Back ikut riwayat WebView, reset per profil.
Yang berubah hanya tampilan, masih gaya PIXEL / 8-bit (sudut kotak tajam,
border blocky, hijau di atas latar gelap):

1. **Header baru.** Logo "M" kotak di kiri + "MUSE MULTI" monospace tebal +
   sub "5 PROFIL • MUSE.AI" + garis hijau pixel.
2. **Kartu ringkasan di atas daftar.** Menampilkan PROFIL 5, LOGIN n/5
   (dihitung beneran dari cookie tersimpan, bukan angka palsu), status
   MUSE.AI "SIAP", plus bar kemajuan pixel 5 kotak yang terisi hijau
   sesuai profil yang sudah login.
3. **Kartu profil lebih tegas.** Strip aksen hijau 4dp di tepi atas kartu
   (hijau kalau sudah login), avatar kotak 56dp, nama 18sp, teks sekunder
   dibuat lebih terang supaya tetap terbaca.
4. **Tombol lebih rapi.** BUKA kini selebar kartu (48dp, lebih menonjol);
   MODE HP/PC + RESET COOKIE kini sebaris (masing-masing 48dp) tanpa
   berdempetan dan tanpa kepotong di lebar HP 360–400px.
5. **Toolbar browser.** Logo "M1"–"M5" kotak di kiri toolbar yang ikut
   berubah saat ganti profil, judul 16sp, tombol SELESAI 48dp.
6. **Bar status bawah di browser.** Di bawah WebView (bukan overlay, jadi
   tidak menutupi konten): "M1 • muse.ai • MODE HP • ■ SESI TERSIMPAN (N)"
   yang ikut update saat ganti profil.

## Yang baru di v1.1

1. **Ikon diperbaiki (tanda tanya hilang).** v1.0 memakai ikon sistem
   `@android:drawable/sym_def_app_icon` yang tidak ikut terbawa ke APK,
   jadi launcher/file manager menampilkan tanda tanya. v1.1 memakai ikon
   sendiri: huruf "M" hijau di atas latar hijau tua, tersedia di semua
   densitas (mdpi s.d. xxxhdpi, biasa + bulat). Terverifikasi:
   `aapt2 dump badging` menunjukkan `application-icon-160` s.d. `-640`
   ke `res/mipmap-*/ic_launcher.png`, dan `unzip -l` menampilkan 10 file
   ikon di dalam APK.
2. **UI baru gaya PIXEL / 8-bit.** Tema gelap elegan + aksen hijau Muse,
   sudut kotak tajam (bukan membulat), border blocky, tombol chunky,
   judul monospace tebal. Daftar profil: kartu gelap ber-border hijau,
   avatar kotak M1–M5, chip status "■ COOKIE TERSIMPAN (N)" /
   "○ BELUM LOGIN", tombol BUKA hijau besar + MODE HP/PC + RESET COOKIE
   yang terpisah rapi (tidak berdempetan). Toolbar browser: nama profil +
   "M1 • muse.ai • MODE HP/PC" + tombol SELESAI kotak. Tombol mengambang
   "⇄ AKUN" kini kotak hijau solid dengan teks hitam tebal, tetap 48dp
   dan bisa digeser, default kanan atas di bawah toolbar.
   Font pixel eksternal tidak di-bundle (supaya build tetap ringan dan
   tidak gagal) — gaya pixel didapat dari monospace tebal + border,
   sudut, dan warna. Fungsi TIDAK berubah: tetap 5 profil, cookie per
   profil, ganti profil simpan-bersihkan-pulihkan, Back ikut riwayat
   WebView, reset per profil.

## Cara install / update dari v1.0 / v1.1 / v1.2 / v1.3 / v1.4 / v1.5 / v1.6

1. Salin file `Muse-Multi-v1.7-release.apk` ke HP.
2. Di HP, izinkan **"Install dari sumber tak dikenal"** / "Install unknown apps"
   untuk aplikasi yang membuka file APK (mis. File Manager / Chrome).
3. Ketuk APK → Install. Karena v1.7 memakai keystore yang SAMA dengan v1.0/v1.1/v1.2/v1.3/v1.4/v1.5/v1.6,
   APK ini bisa **menimpa/update tanpa uninstall** — data profil tetap
   tersimpan. Ikon "Muse Multi" (M hijau) muncul di launcher, bukan tanda
   tanya lagi.
4. v1.7 tidak me-reset apa pun saat pertama dibuka: jumlah profil, data,
   dan status login dari v1.6 tetap seperti semula.
4. Update berikutnya HARUS memakai APK yang ditandatangani keystore yang sama,
   kalau tidak Android menolak update.

## Cara login tiap profil

1. Buka **Muse Multi** → daftar profil muncul ("Akun Muse 1" s.d. "Akun Muse 5";
   tambah lagi dengan tombol "+ TAMBAH PROFIL" bila perlu).
2. Ketuk **BUKA** pada **Akun Muse 1** → halaman muse.ai terbuka.
3. **Login manual** di muse.ai dengan akun pertama. Jangan berikan password ke
   siapa pun; password tidak pernah disimpan aplikasi ini.
4. Setelah login, kembali ke daftar (menu hamburger → **SELESAI**, atau Back
   sampai keluar dari WebView) — cookie profil 1 otomatis tersimpan dan
   status kartu berubah menjadi "LOGIN" + timer "LOGIN HH:MM:SS" berdetik.
5. Ulangi untuk Akun Muse 2 dst.: Buka → login manual dengan akun itu.
6. Sesudahnya, pindah profil tidak perlu login ulang: status login
   terkonfirmasi dari halaman muse.ai + cookie token tersimpan.

## Cara ganti profil (di dalam WebView)

- Ketuk tombol **hamburger (3 garis)** di pojok kanan atas toolbar → menu
  turun → **PINDAH AKUN**. Pilih profil dari daftar (scroll bila banyak).
  Tiap baris menampilkan durasi login realtime ("LOGIN 00:12:34") atau
  "Belum login" + "Terakhir login: ..." bila ada riwayatnya.
- TIDAK ADA lagi tombol melayang "AKUN" — menu hamburger menggantikannya
  supaya tidak ada tombol yang menutupi konten muse.ai.
- Urutan yang dijalankan aplikasi: simpan cookie profil aktif → hapus semua
  cookie/storage WebView → pulihkan cookie profil tujuan → buka halaman
  terakhir profil tujuan.
- Tombol **Back HP**: kalau menu hamburger sedang terbuka, Back menutup menu
  dulu. Kalau tidak, Back mengikuti riwayat WebView; kalau sudah di halaman
  pertama, cookie+URL disimpan lalu kembali ke daftar profil.

## Mode HP saja (MODE HP/PC DIHAPUS di v1.5) + HAPUS AKUN

- Tombol MODE HP/PC dihapus dari kartu profil (v1.5). WebView selalu mode HP
  (User-Agent bawaan WebView) — tidak ada lagi mode PC.
- Di baris kedua kartu, sebelah RESET COOKIE, ada tombol **HAPUS AKUN**
  (ikon trash, merah). Ketuk → dialog konfirmasi → SEMUA data profil itu
  dihapus (cookie, status login, timer, riwayat, URL terakhir) dan profil
  setelahnya GESER NAIK supaya nomor tidak bolong. Minimal 1 profil harus
  tersisa; bila hanya 1 profil, tombol hapus nonaktif.
- HAPUS AKUN tidak menyentuh data profil lain dan tidak menghapus cookie
  WebView yang sedang aktif di luar profil itu. Ringkasan n/N + bar kemajuan
  langsung dihitung ulang setelah hapus.

## Tema malam / siang / system

- Tombol tema di pojok kanan atas header (ikon bulan/matahari/otomatis).
  Ketuk untuk siklus: SYSTEM → MALAM → SIANG → SYSTEM. Pilihan tersimpan.
- SYSTEM mengikuti sistem HP (gelap bila HP malam, terang bila HP siang),
  dicek saat aplikasi dibuka dan saat kembali dari browser.
- Tema di menu hamburger browser juga bisa diganti (item "Tema: ...").

## Timer login + riwayat

- Begitu profil terkonfirmasi login, kartu menampilkan timer
  "LOGIN HH:MM:SS" yang berdetik realtime di bawah chip status, plus baris
  "Terakhir login: 03 Des 2026 19:40" (entri riwayat terbaru, maks 10).
- Timer dihitung dari waktu login terkonfirmasi (bukan "Terakhir dibuka").
  Logout / reset cookie / halaman menunjukkan belum login → timer berhenti
  dan timestamp dihapus (riwayat tetap tersimpan).

## Reset cookie per profil

- Di daftar profil, ketuk **RESET COOKIE** → konfirmasi → cookie tersimpan
  profil itu dihapus dan status kembali "BELUM LOGIN".
- Setelah reset, profil itu harus login ulang secara manual. Timer login
  profil itu ikut dihapus (riwayat terakhir login tetap tersimpan).

## Batasan & keamanan — baca dulu

1. **Bukan resmi.** Jangan mengatasnamakan Meta/Muse; jangan pakai untuk
   menipu orang lain.
2. **Tanpa password tersimpan.** Aplikasi tidak pernah meminta atau menyimpan
   password. Login selalu manual oleh pemilik akun.
3. **Cookie/sesi hanya lokal di HP.** Cookie tiap profil disimpan di
   SharedPreferences privat aplikasi ini saja. Tidak ada server, tidak ada
   pengiriman data ke mana pun.
4. **Jangan bagikan APK + data aplikasi ke orang lain.** Siapa pun yang
   mendapat salinan data aplikasi bisa memakai sesi login kamu.
5. **Isolasi antar profil (jujur):** yang dipisah per profil adalah **cookie**
   (disimpan/dipulihkan tiap pindah profil) dan URL terakhir. Android tidak
   menyediakan WebView dengan localStorage / IndexedDB / cache terpisah per
   profil, jadi saat pindah profil semua storage WebView **dibersihkan**.
   Sesi login Muse berbasis cookie, jadi tetap login per profil — tapi data
   non-cookie (mis. preferensi lokal situs) tidak ikut tersimpan per profil.
6. **Login Google di WebView kemungkinan gagal.** Google umumnya menolak login
   dari WebView (error `403 disallowed_useragent`). Itu batasan dari Google,
   bukan bug APK, dan aplikasi ini **tidak** mengakali/membypass-nya. Kalau
   login Google ditolak: pakai metode login lain di muse.ai yang tidak butuh
   Google (bila tersedia). Login dengan akun Google yang sama di semua profil
   tetap butuh login Google berhasil di WebView — kalau ditolak, profil itu
   tidak bisa dipakai lewat APK ini.
7. **Tanpa proxy/VPN/region lock/otomasi.** Aplikasi tidak memakai proxy,
   VPN, region lock, scraping, atau otomasi apa pun. Semua trafik langsung
   ke muse.ai dari HP.
8. **TargetSdk 28 (Android 9).** Sengaja mengikuti permintaan; di Android
   baru, WebView tetap mengikuti keamanan sistem. Izin yang diminta hanya
   INTERNET dan ACCESS_NETWORK_STATE.
