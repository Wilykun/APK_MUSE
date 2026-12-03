# Muse Multi

Versi terbaru: v1.4

[Download APK v1.4](https://github.com/Wilykun/APK_MUSE/releases/download/v1.4/Muse-Multi-v1.4-release.apk)

# Muse Multi — README

**Muse Multi v1.3** — satu APK Android untuk berpindah di antara 5 akun Muse
milik sendiri tanpa logout-login ulang.

> **Bukan aplikasi resmi Meta/Muse.** Aplikasi ini hanya membungkus situs
> https://muse.ai di WebView Android. Tidak ada hubungan dengan Meta/Muse,
> dan nama "Muse Multi" bukan nama resmi.

- Paket: `com.wily.musemulti`
- Versi: 1.3 (versionCode 4)
- minSdk 21 (Android 5.0+), targetSdk 28, compileSdk 34
- Ukuran APK: ±102 KB
- SHA-256 APK:
  `00a616af00aa336b021381697f9f129e369ea9edceda14b51861126b7950484a`
- Tanda tangan: 1 signer, RSA 2048, CN=Wily (self-signed, keystore lokal —
  keystore SAMA dengan v1.0/v1.1/v1.2, sertifikat SHA-256
  `54f0487b0a88b01d7da6dbef8b032562513eb9985230858363eda66ad29bc544`).
  Verifikasi `apksigner verify`: v1, v2, dan v3 = true.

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

## Cara install / update dari v1.0 / v1.1 / v1.2

1. Salin file `Muse-Multi-v1.3-release.apk` ke HP.
2. Di HP, izinkan **"Install dari sumber tak dikenal"** / "Install unknown apps"
   untuk aplikasi yang membuka file APK (mis. File Manager / Chrome).
3. Ketuk APK → Install. Karena v1.3 memakai keystore yang SAMA dengan v1.0/v1.1/v1.2,
   APK ini bisa **menimpa/update tanpa uninstall** — data profil dan
   cookie yang sudah login tetap tersimpan. Ikon "Muse Multi"
   (M hijau) muncul di launcher, bukan tanda tanya lagi.
4. Saat v1.3 pertama dibuka, migrasi otomatis membersihkan status palsu:
   profil yang belum login akan kembali tampil "○ BELUM LOGIN" walaupun
   sebelumnya tampil "COOKIE TERSIMPAN (9)". Itu perbaikan bug, bukan
   kehilangan data login — profil yang memang sudah login tetap login.
4. Update berikutnya HARUS memakai APK yang ditandatangani keystore yang sama,
   kalau tidak Android menolak update.

## Cara login tiap profil

1. Buka **Muse Multi** → daftar 5 profil muncul ("Akun Muse 1" s.d. "Akun Muse 5").
2. Ketuk **BUKA** pada **Akun Muse 1** → halaman muse.ai terbuka.
3. **Login manual** di muse.ai dengan akun pertama. Jangan berikan password ke
   siapa pun; password tidak pernah disimpan aplikasi ini.
4. Setelah login, kembali ke daftar (tombol **SELESAI** atau Back sampai keluar
   dari WebView) — cookie profil 1 otomatis tersimpan.
5. Ulangi untuk Akun Muse 2 s.d. 5: Buka → login manual dengan akun itu.
6. Sesudahnya, pindah profil tidak perlu login ulang: status kartu berubah
   menjadi "■ COOKIE TERSIMPAN (N cookie)".

## Cara ganti profil (di dalam WebView)

- Ketuk tombol kecil **"⇄ AKUN"** (default di kanan atas, di bawah toolbar).
  Pilih profil 1–5 dari daftar.
- Urutan yang dijalankan aplikasi: simpan cookie profil aktif → hapus semua
  cookie/storage WebView → pulihkan cookie profil tujuan → buka halaman
  terakhir profil tujuan.
- Tombol "⇄ AKUN" **bisa digeser**: tekan-tahan lalu seret ke posisi lain.
  Ketukan biasa (tanpa geser) membuka pemilih profil. Posisi default sengaja
  di kanan atas supaya tidak menutupi tombol kirim di muse.ai.
- Tombol **Back HP**: kembali mengikuti riwayat WebView dulu; kalau sudah di
  halaman pertama, cookie+URL disimpan lalu kembali ke daftar profil.

## Mode HP / PC

- Di daftar profil, tombol **"MODE: HP / PC"** di tiap kartu mengganti mode
  profil itu (tersimpan per profil).
- Mode PC memakai User-Agent desktop + viewport lebar; Mode HP memakai
  User-Agent bawaan WebView. Perubahan berlaku saat profil itu dibuka
  berikutnya (atau saat pindah ke profil itu).

## Reset cookie per profil

- Di daftar profil, ketuk **RESET COOKIE** → konfirmasi → cookie tersimpan
  profil itu dihapus dan status kembali "BELUM LOGIN".
- Setelah reset, profil itu harus login ulang secara manual.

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
