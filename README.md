<p align="center">
  <img src="https://img.shields.io/badge/Muse_Multi-v3.3-4ADE80?style=for-the-badge&logo=android" alt="Muse Multi v3.3">
  <img src="https://img.shields.io/badge/Android-21%2B-3DDC84?style=for-the-badge&logo=android" alt="Android 21+">
  <img src="https://img.shields.io/badge/Target_SDK-28-2563EB?style=for-the-badge" alt="Target SDK 28">
  <a href="https://github.com/Wilykun/APK_MUSE/actions/workflows/build-apk.yml"><img src="https://github.com/Wilykun/APK_MUSE/actions/workflows/build-apk.yml/badge.svg" alt="Build APK"></a>
</p>

<h1 align="center">Muse Multi</h1>

<p align="center"><b>Profil Muse tanpa batas, satu APK. Pindah akun tanpa logout-login ulang.</b></p>

<p align="center">Bukan aplikasi resmi Meta/Muse.</p>

<p align="center">
  <a href="https://github.com/Wilykun/APK_MUSE/releases/download/v3.3/Muse-Multi-v3.3-release.apk"><img src="https://img.shields.io/badge/Download-APK_v3.3-4ADE80?style=for-the-badge&logo=android" alt="Download APK v3.3"></a>
  <a href="https://github.com/Wilykun/APK_MUSE/releases/latest"><img src="https://img.shields.io/badge/Releases-Lihat_Terbaru-2563EB?style=for-the-badge&logo=github" alt="Lihat Release Terbaru"></a>
</p>

<p align="center">
  <b>Versi terbaru: v3.3</b> • Paket <code>com.wily.musemulti</code> • minSdk 21 • targetSdk 28 • ±408 KB<br>
  SHA-256: <code>84f58e2c5317f20b30aa44bb84b6971f4065215ad5e036765343ba94ce81234d</code>
</p>

---

<details>
<summary><b>Fitur</b></summary>

- **Profil tanpa batas** — mulai dari 5 profil, tambah sebanyak yang kamu mau, nama profil bisa diedit, profil bisa dihapus
- **Cookie tiap profil tersimpan terpisah**, lokal di HP — pindah akun tanpa logout-login ulang
- **Deteksi login akurat** — dari halaman muse.ai + cookie sesi, bukan tebak-tebakan
- **Tombol telepon muncul** — user-agent Chrome (tanpa penanda WebView) + izin mic proaktif sebelum halaman dimuat
- **Token realtime mengikuti chat** — dibaca ulang habis balasan Muse selesai, langsung dari halaman Penggunaan + jalur JSON subscription (fallback halaman bila JSON tidak bisa)
- **STATISTIK baru** — kartu dashboard modern: chip ikon bertint per box, sudut membulat, nilai lebih besar; data ikut berubah realtime
- **Token + Reset realtime** — auto-refresh tiap 60 detik di halaman awal, per akun, tanpa buka browser
- **Mikrofon jalan** — penjelasan izin dulu saat dipakai, tombol Buka Pengaturan bila ditolak permanen
- **Footer** — "Powered by Muse Multi" + Privasi/Ketentuan/DMCA di paling bawah halaman awal
- **Unggah file & panggilan** — menu `+` di chat (Kamera / Foto / Video / File) membuka pemilih file, ikon telepon meminta izin mic/kamera
- **Loading mulus** — cache dipertahankan saat buka/ganti akun, layar loading turun hanya setelah konten tampil
- **Riwayat login** — baris `RIWAYAT LOGIN` di kartu profil: waktu login sesi ini, tanggal + jam:menit tanpa detik
- **Tema Malam / Siang / System** — di halaman awal dan di dalam browser, halaman web ikut gelap
- **Avatar akun** — otomatis dari muse.ai atau pilih manual dengan ketuk avatar
- **Token per akun** — Token Gratis dan Token Tambahan dipisah, jumlah K/M/B + % **digunakan** + bar limit (hijau 0–49%, kuning 50–89%, merah 90–100% kena limit); info reset tampil bila ada di halaman, hanya untuk Token Gratis
- **Statistik realtime** — Profil Login, Sesi Aktif, Total Cookie, Token Muse, Token Gratis (total semua akun), Total Token Tambahan, Login Hari Ini, Terakhir Login, Total Waktu Login — semua rata tengah dengan ikon
- **Penanda akun aktif** — `(aktif)` + titik hijau di toolbar, baris akun aktif menonjol + centang di dialog pindah profil
- **Pindah akun cepat** — hanya sesi (cookie) yang dibersihkan, halaman dimuat cepat, ada loading `Beralih ke...`
- **Background anime** + logo Muse asli di header
- **Back** mengikuti riwayat WebView dulu

</details>

<details>
<summary><b>Cara install</b></summary>

1. Download APK v3.3 di atas
2. Izinkan "Install dari sumber tak dikenal" di HP
3. Ketuk APK → Install
4. Update ke versi baru: install langsung menimpa versi lama, **login tidak hilang** (jangan uninstall dulu)

</details>

<details>
<summary><b>Cara login</b></summary>

1. Buka **Muse Multi** → ketuk **LOGIN** di profil yang belum login (atau **BUKA** kalau sudah login)
2. Login manual di muse.ai — tanpa password tersimpan
3. Kembali ke daftar — cookie tersimpan otomatis, timer login mulai berjalan
4. Ulangi untuk profil lainnya

</details>

<details>
<summary><b>Ganti profil</b></summary>

Ketuk tombol menu (☰) di kanan atas browser → **Pindah Akun** → pilih profil. Aplikasi menyimpan sesi profil aktif, membersihkan sesi WebView, lalu memulihkan sesi profil tujuan. Akun yang sedang dipakai ditandai `(aktif)` + titik hijau.

</details>

<details>
<summary><b>Token &amp; Statistik</b></summary>

- % token adalah **% digunakan**, dibaca dari indikator pemakaian di halaman yang sedang dimuat — tidak pernah angka palsu, tampil `—` kalau tidak ketemu
- **Token Gratis**: 100% digunakan berarti kena limit, menunggu reset sesuai tanggal di halaman (baris `Reset:` hanya ada di Token Gratis)
- **Token Tambahan**: tidak punya reset
- Box **Token Gratis** di Statistik = total semua akun login; box **Total Token Tambahan** = total token tambahan semua akun login

</details>

<details>
<summary><b>Batasan</b></summary>

- Bukan aplikasi resmi Meta/Muse
- Tanpa password tersimpan — login selalu manual
- Cookie hanya lokal di HP, jangan bagikan APK + data aplikasi ke orang lain
- Penyimpanan WebView (localStorage/cache) dipakai bersama semua profil — yang dipisah per profil hanya cookie + halaman terakhir
- Deteksi token &amp; avatar bersifat heuristik dari halaman yang dimuat; kalau indikatornya tidak ada di halaman, tampil `—`

</details>

<details>
<summary><b>Build</b></summary>

- GitHub Actions membangun APK otomatis tiap push ke `main` (debug-signed, kecuali repo secrets signing sudah diisi)
- Release APK dibangun dan ditandatangani dengan keystore yang sama, jadi update menimpa tanpa uninstall dan login tetap tersimpan
- Build lokal: `build-manual.sh` (butuh JDK 17 + Android SDK, compileSdk 34, targetSdk 28)

</details>

<details>
<summary><b>Riwayat versi</b></summary>

- **v3.3** — Fix tombol telepon / voice call di chat (user-agent Chrome + izin mic proaktif)
- **v3.2** — Token auto-detect realtime mengikuti chat, baca dari halaman Penggunaan + jalur JSON subscription
- **v3.1** — Redesain besar STATISTIK + data realtime, semua kode dicek penuh
- **v3.0** — Token + Reset realtime 60 detik, mikrofon jalan, Token Gratis hanya persen, cookie duplikat dibersihkan, footer baru
- **v2.9** — Unggah file + telepon jalan, loading mulus seperti muse.ai asli
- **v2.8** — Baris LOGIN/UPTIME diganti RIWAYAT LOGIN (tanggal + jam:menit tanpa detik)
- **v2.7** — Deteksi token dari halaman Penggunaan (kata 'digunakan'), reset 'diatur ulang pada 11 Des', nilai lama yang salah tertimpa
- **v2.6** — Header STATISTIK berikon + kotak, penanda akun aktif lebih jelas, LOGIN/UPTIME horizontal realtime
- **v2.5** — % token = digunakan (bukan tersisa), reset hanya untuk Token Gratis
- **v2.4** — Judul STATISTIK rata tengah, bar limit = pemakaian, info reset token
- **v2.3** — Perbaiki layar hitam/error saat pindah akun, penanda `(aktif)` di toolbar
- **v2.2** — Token Gratis vs Token Tambahan dipisah, Total Token Tambahan, statistik berikon rata tengah
- **v2.1** — Mode gelap halaman web menetap, token per akun, fix sesi bocor
- **v2.0** — Logo Muse asli, edit nama profil, kartu Token Gratis
- **v1.9** — Avatar manual, tema di toolbar browser, seksi STATISTIK
- **v1.8** — Avatar akun otomatis
- **v1.7** — Background anime, retry otomatis saat DNS gagal
- **v1.6** — Perbaiki hapus akun
- **v1.5** — Profil tanpa batas, timer login, tema, HAPUS AKUN

</details>

---

<p align="center">
  <b>Owner: Bang Wily</b><br>
  <a href="https://wa.me/6289688206739"><img src="https://img.shields.io/badge/WhatsApp-Chat_Owner-25D366?style=for-the-badge&logo=whatsapp" alt="WhatsApp Bang Wily"></a>
  <a href="https://t.me/Wilykun1994"><img src="https://img.shields.io/badge/Telegram-@Wilykun1994-26A5E4?style=for-the-badge&logo=telegram" alt="Telegram Bang Wily"></a>
</p>
