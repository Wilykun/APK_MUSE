<p align="center">
  <img src="https://img.shields.io/badge/Muse_Multi-v3.21-4ADE80?style=for-the-badge&logo=android" alt="Muse Multi v3.21">
  <img src="https://img.shields.io/badge/Android-21%2B-3DDC84?style=for-the-badge&logo=android" alt="Android 21+">
  <img src="https://img.shields.io/badge/Target_SDK-28-2563EB?style=for-the-badge" alt="Target SDK 28">
  <a href="https://github.com/Wilykun/APK_MUSE/actions/workflows/build-apk.yml"><img src="https://github.com/Wilykun/APK_MUSE/actions/workflows/build-apk.yml/badge.svg" alt="Build APK"></a>
</p>

<h1 align="center">Muse Multi</h1>

<p align="center"><b>Profil Muse tanpa batas, satu APK. Pindah akun tanpa logout-login ulang.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/Bukan_Aplikasi_Resmi_Meta%2FMuse-FF6B6B?style=flat-square" alt="Bukan aplikasi resmi Meta/Muse">
</p>

<p align="center">
  <a href="https://github.com/Wilykun/APK_MUSE/releases/download/v3.21/Muse-Multi-v3.21-release.apk"><img src="https://img.shields.io/badge/Download-APK_v3.21-4ADE80?style=for-the-badge&logo=android" alt="Download APK v3.21"></a>
  <a href="https://github.com/Wilykun/APK_MUSE/releases/latest"><img src="https://img.shields.io/badge/Releases-Lihat_Terbaru-2563EB?style=for-the-badge&logo=github" alt="Lihat Release Terbaru"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Token-Realtime-4ADE80?style=flat-square&logo=firebase" alt="Token Realtime">
  <img src="https://img.shields.io/badge/Voice_Call-Jalan-4ADE80?style=flat-square&logo=zoom" alt="Voice Call Jalan">
  <img src="https://img.shields.io/badge/Multi_Akun-Tanpa_Batas-4ADE80?style=flat-square&logo=android" alt="Multi Akun Tanpa Batas">
  <img src="https://img.shields.io/badge/Statistik-Realtime-4ADE80?style=flat-square&logo=grafana" alt="Statistik Realtime">
  <img src="https://img.shields.io/badge/Proxy-Per_Akun-4ADE80?style=flat-square&logo=cloudflare" alt="Proxy Per Akun">
  <img src="https://img.shields.io/badge/VPN-Gratis_USA-4ADE80?style=flat-square&logo=openvpn" alt="VPN Gratis USA">
  <img src="https://img.shields.io/badge/Diskusi-AI-4ADE80?style=flat-square&logo=threads" alt="Diskusi AI">
</p>

## Sekilas

|  |  |
|---|---|
| **Versi terbaru** | v3.21 |
| **Ukuran** | ±12 MB |
| **Android** | 21+ • Target SDK 28 |
| **Paket** | `com.wily.musemulti` |
| **SHA-256** | `fbe44799534da195125d1ef0ffa46e6d6018f8c7e3a9e624f59eef52351ebb56` |

## Fitur

| Fitur | Keterangan |
|---|---|
| ![Profil](https://img.shields.io/badge/Profil_Tanpa_Batas-4ADE80?style=flat-square&logo=android) | Mulai dari 5 profil, tambah sebanyak yang kamu mau, nama profil bisa diedit, profil bisa dihapus |
| ![Cookie](https://img.shields.io/badge/Cookie_Terpisah-4ADE80?style=flat-square&logo=android) | Cookie tiap profil tersimpan terpisah, lokal di HP — pindah akun tanpa logout-login ulang |
| ![Isolasi](https://img.shields.io/badge/Isolasi_Proses-4ADE80?style=flat-square&logo=docker) | Tiap profil (maks 7) jalan di proses Android sendiri + folder data WebView sendiri — cookie, localStorage, cache tidak dipakai bersama; sesi tidak bisa bocor antar akun |
| ![Diskusi](https://img.shields.io/badge/Ruangan_Diskusi-4ADE80?style=flat-square&logo=threads) | Ruangan Diskusi AI: kirim satu pesan ke sampai 5 panel Muse sekaligus (Parallel), Review (saling koreksi sampai kesimpulan), Relay/estafet (maks 3 ronde), @mentions, konteks bersama 8000 karakter + peran per panel, sematkan kesimpulan, ganti nama panel |
| ![Kunci](https://img.shields.io/badge/Kunci_PIN-4ADE80?style=flat-square&logo=signal) | Kunci aplikasi PIN/biometrik, kunci ulang setelah 3 menit diam; lupa PIN = hapus data aplikasi |
| ![Cadangkan](https://img.shields.io/badge/Cadangkan-4ADE80?style=flat-square&logo=googledrive) | Cadangkan/pulihkan metadata profil saja (tanpa cookie/sesi/token); pulihkan = tambah profil kosong, login ulang |
| ![Shortcut](https://img.shields.io/badge/Shortcut-4ADE80?style=flat-square&logo=android) | Shortcut dinamis per profil (tekan lama ikon aplikasi) + buka tautan muse.ai dari aplikasi lain ke profil pilihan |
| ![Login](https://img.shields.io/badge/Deteksi_Login-4ADE80?style=flat-square&logo=googlechrome) | Akurat, dari halaman muse.ai + cookie sesi, bukan tebak-tebakan |
| ![Telepon](https://img.shields.io/badge/Tombol_Telepon-4ADE80?style=flat-square&logo=zoom) | User-agent Chrome (tanpa penanda WebView) + izin mic proaktif — tombol call asli muse.ai muncul di chat |
| ![Token](https://img.shields.io/badge/Token_Realtime-4ADE80?style=flat-square&logo=firebase) | Dibaca ulang habis balasan Muse selesai, langsung dari halaman Penggunaan + jalur JSON subscription |
| ![Proxy](https://img.shields.io/badge/Proxy_Per_Akun-4ADE80?style=flat-square&logo=cloudflare) | Halaman Proxy baru (tombol globe di header): tambah/edit/hapus node — label, region (mis. USA), HTTP/SOCKS5, host, port, user/pass opsional; toggle global + penetapan per-profil; tes kecepatan per node; proxy hanya untuk WebView aplikasi, bukan system-wide |
| ![VPN](https://img.shields.io/badge/VPN_Gratis_USA-4ADE80?style=flat-square&logo=openvpn) | Halaman VPN baru (tombol perisai di header): pilih negara termasuk USA, daftar server gratis dari VPNGate (proyek Univ. Tsukuba, server relawan), hubungkan/putuskan, failover cepat bila server mati (server mati dilewati dalam hitungan detik, server ber-uptime didahulukan); engine OpenVPN asli; VPN system-wide (semua trafik HP) |
| ![Tutorial](https://img.shields.io/badge/Tutorial_Proxy_Gratis-4ADE80?style=flat-square&logo=googledrive) | Tutorial di halaman Proxy: cara membuat proxy sendiri (gratis) — daftar proxy gratis + VPS gratis + cara tambah node di aplikasi |
| ![Statistik](https://img.shields.io/badge/STATISTIK_Baru-4ADE80?style=flat-square&logo=grafana) | Kartu dashboard modern: chip ikon bertint per box, sudut membulat, nilai lebih besar; data ikut berubah realtime |
| ![Refresh](https://img.shields.io/badge/Token_+_Reset_Realtime-4ADE80?style=flat-square&logo=git) | Auto-refresh tiap 60 detik di halaman awal + sync latar ~15 menit (batas Android), per akun, tanpa buka browser; kartu profil menampilkan stempel "Terakhir diperbarui" |
| ![Mic](https://img.shields.io/badge/Mikrofon-4ADE80?style=flat-square&logo=discord) | Penjelasan izin dulu saat dipakai, tombol Buka Pengaturan bila ditolak permanen |
| ![File](https://img.shields.io/badge/Unggah_File-4ADE80?style=flat-square&logo=googledrive) | Menu `+` di chat (Kamera / Foto / Video / File) membuka pemilih file, ikon telepon meminta izin mic/kamera |
| ![Loading](https://img.shields.io/badge/Loading_Mulus-4ADE80?style=flat-square&logo=cloudflare) | Cache dipertahankan saat buka/ganti akun, layar loading turun hanya setelah konten tampil |
| ![Riwayat](https://img.shields.io/badge/Riwayat_Login-4ADE80?style=flat-square&logo=github) | Baris `RIWAYAT LOGIN` di kartu profil: waktu login sesi ini, tanggal + jam:menit tanpa detik |
| ![Tema](https://img.shields.io/badge/Tema-4ADE80?style=flat-square&logo=brave) | Malam / Siang / System — di halaman awal dan di dalam browser, halaman web ikut gelap |
| ![Avatar](https://img.shields.io/badge/Avatar_Akun-4ADE80?style=flat-square&logo=instagram) | Otomatis dari muse.ai atau pilih manual dengan ketuk avatar |
| ![Token Akun](https://img.shields.io/badge/Token_Per_Akun-4ADE80?style=flat-square&logo=bitcoin) | Token Gratis dan Token Tambahan dipisah, jumlah K/M/B + % **digunakan** + bar limit (hijau 0–49%, kuning 50–89%, merah 90–100% kena limit); info reset tampil bila ada di halaman, hanya untuk Token Gratis |
| ![Statistik Total](https://img.shields.io/badge/Statistik_Realtime-4ADE80?style=flat-square&logo=grafana) | Profil Login, Sesi Aktif, Total Cookie, Token Muse, Token Gratis (total semua akun), Total Token Tambahan, Login Hari Ini, Terakhir Login, Total Waktu Login — semua rata tengah dengan ikon |
| ![Aktif](https://img.shields.io/badge/Akun_Aktif-4ADE80?style=flat-square&logo=signal) | `(aktif)` + titik hijau di toolbar, baris akun aktif menonjol + centang di dialog pindah profil |
| ![Pindah](https://img.shields.io/badge/Pindah_Akun_Cepat-4ADE80?style=flat-square&logo=threads) | Hanya sesi (cookie) yang dibersihkan, halaman dimuat cepat, ada loading `Beralih ke...` |
| ![Tampilan](https://img.shields.io/badge/Background_Anime-4ADE80?style=flat-square&logo=youtube) | Background anime kiriman Wily + logo Muse asli di header |
| ![Back](https://img.shields.io/badge/Back_WebView-4ADE80?style=flat-square&logo=firefox) | Tombol Back mengikuti riwayat WebView dulu |

## Cara install

1. Download APK v3.21 di atas
2. Izinkan "Install dari sumber tak dikenal" di HP
3. Ketuk APK → Install
4. Update ke versi baru: install langsung menimpa versi lama, **login tidak hilang** (jangan uninstall dulu)

## Cara login

1. Buka **Muse Multi** → ketuk **LOGIN** di profil yang belum login (atau **BUKA** kalau sudah login)
2. Login manual di muse.ai — tanpa password tersimpan
3. Kembali ke daftar — cookie tersimpan otomatis, timer login mulai berjalan
4. Ulangi untuk profil lainnya

## Ganti profil

Ketuk tombol menu (☰) di kanan atas browser → **Pindah Akun** → pilih profil. Aplikasi menyimpan sesi profil aktif, membersihkan sesi WebView, lalu memulihkan sesi profil tujuan. Akun yang sedang dipakai ditandai `(aktif)` + titik hijau.

## Token & Statistik

% token adalah **% digunakan**, dibaca dari indikator pemakaian di halaman yang sedang dimuat — tidak pernah angka palsu, tampil `—` kalau tidak ketemu.

|  | Token Gratis | Token Tambahan |
|---|---|---|
| **Tampilan** | % digunakan saja | jumlah + % digunakan |
| **Reset** | Ada — baris `Reset:` (mis. `Reset: 11 Des`) | Tidak ada, tidak pernah kedaluwarsa |
| **100% digunakan** | Kena limit (bar merah) | — |
| **0% digunakan** | Belum dipakai (bar hijau) | Belum dipakai (bar hijau) |

Box **Token Gratis** di Statistik = total semua akun login; box **Total Token Tambahan** = total token tambahan semua akun login.

<details>
<summary><b>Batasan</b></summary>

- Bukan aplikasi resmi Meta/Muse
- Tanpa password tersimpan — login selalu manual
- Cookie hanya lokal di HP, jangan bagikan APK + data aplikasi ke orang lain
- Penyimpanan WebView (localStorage/cache) dipakai bersama semua profil — yang dipisah per profil hanya cookie + halaman terakhir
- Deteksi token &amp; avatar bersifat heuristik dari halaman yang dimuat; kalau indikatornya tidak ada di halaman, tampil `—`
- Proxy diisi dari node/langganan milikmu sendiri — tidak ada daftar proxy gratis / server bawaan; kredensial proxy hanya tersimpan lokal di HP
- VPN gratis dari VPNGate (server relawan) — banyak mati/lemot, kecepatan tidak dijamin; daftar server selalu dari API live, tidak ada server bawaan; VPN system-wide (semua trafik HP), berbeda dari Proxy yang hanya untuk WebView aplikasi
- Isolasi proses maks 7 profil (profil ke-8+ jalan cara lama, badge BERSAMA); Android di bawah 9 tanpa isolasi sama sekali
- Diskusi: "selesai menjawab" adalah heuristik (teks stabil + tidak ada tombol Stop), bukan sinyal resmi; mode estafet boros kuota

</details>

<details>
<summary><b>Build</b></summary>

- GitHub Actions membangun APK otomatis tiap push ke `main` (debug-signed, kecuali repo secrets signing sudah diisi)
- Release APK dibangun dan ditandatangani dengan keystore yang sama, jadi update menimpa tanpa uninstall dan login tetap tersimpan
- Build lokal: `build-manual.sh` (butuh JDK 17 + Android SDK, compileSdk 34, targetSdk 28)

</details>

<details>
<summary><b>Riwayat versi</b></summary>

| Versi | Tanggal | Yang baru |
|---|---|---|
| **v3.21** | 29 Des 2026 | Kartu horizontal 2 kolom + kategori token + menu lampiran + simbol telepon + data aman ditimpa |
| **v3.20** | 28 Des 2026 | Token realtime + harian teramati + fix terpental ke browser |
| **v3.19** | 28 Des 2026 | Audit semua + perbagus UI + cari profil + hardening keamanan |
| **v3.18** | 19 Des 2026 | Fix logout sendiri sesudah beberapa hari (vonis terjaga + cookie persisten + koroborasi auth/check) |
| **v3.17** | 12 Des 2026 | Status login akurat + realtime (hatch_sess + StateStore + auth/check) + auto-token realtime |
| **v3.16** | 7 Des 2026 | TRANSKRIP DISKUSI + input/KIRIM + MINTA DIKOREKSI/ESTAFET/KONTEKS dihapus; chip tab tetap |
| **v3.15** | 7 Des 2026 | Terminal log hacker di halaman VPN + semua server VPNGate tampil |
| **v3.14** | 7 Des 2026 | Halaman Ruangan Virtual dihapus, kembali ke Ruangan Diskusi; chip pindah tab tetap |
| **v3.13** | 7 Des 2026 | Pembanding jawaban dibaca sebelum kirim + jawaban pendek terbaca + gagal-basi pintar |
| **v3.12** | 7 Des 2026 | Halaman baru Ruangan Virtual + pemanasan panel satu per satu (bukan bersamaan) + tanpa lagi "buka tab X dulu" |
| **v3.11** | 7 Des 2026 | Akar "AI tidak mau balas" ketemu: komposer muse.ai editor Lexical — ketik kini lewat IME commitText + Enter asli + verifikasi pesan pengguna muncul |
| **v3.10** | 7 Des 2026 | Diskusi tidak lagi nyangkut 'Menjawab': konfirmasi kirim per panel + ulang kirim + gagal-cepat jawaban basi + timeout jalur panel sendiri + desain dibesarkan + chip 'Muse 4' jadi nama acak |
| **v3.9** | 7 Des 2026 | Diskusi beneran: jawaban tampil di kartu + transkrip + jawaban mengalir antar panel (Review/Estafet/Ringkasan) + nama panel random unik |
| **v3.8** | 7 Des 2026 | Diskusi diperbaiki: panel dipanaskan otomatis sebelum kirim + tema WebView ikut mode aplikasi + dialog pilihan terbaca + komposer kosong setelah kirim + kartu hasil tampil penuh + stempel sync token |
| **v3.7** | 7 Des 2026 | Isolasi proses per profil + Ruangan Diskusi AI + kunci PIN + cadangan + shortcut + buka tautan |
| **v3.6** | 7 Des 2026 | Fix VPN tidak konek (failover cepat + server mati dilewati) + halaman ikut tema + tutorial proxy gratis |
| **v3.5** | 7 Des 2026 | VPN gratis USA (VPNGate + pilih negara + failover) + token auto-sync latar belakang ~15 menit |
| **v3.4** | 7 Des 2026 | Halaman Proxy baru (pool proxy + per-akun + tes kecepatan); VPN sistem belum tersedia di build ini |
| **v3.3** | 6 Des 2026 | Fix tombol telepon / voice call di chat (user-agent Chrome + izin mic proaktif) |
| **v3.2** | 6 Des 2026 | Token auto-detect realtime mengikuti chat, baca dari halaman Penggunaan + jalur JSON subscription |
| **v3.1** | 5 Des 2026 | Redesain besar STATISTIK + data realtime, semua kode dicek penuh |
| **v3.0** | 5 Des 2026 | Token + Reset realtime 60 detik, mikrofon jalan, Token Gratis hanya persen, cookie duplikat dibersihkan, footer baru |
| **v2.9** | 4 Des 2026 | Unggah file + telepon jalan, loading mulus seperti muse.ai asli |
| **v2.8** | 4 Des 2026 | Baris LOGIN/UPTIME diganti RIWAYAT LOGIN (tanggal + jam:menit tanpa detik) |
| **v2.7** | 4 Des 2026 | Deteksi token dari halaman Penggunaan (kata 'digunakan'), reset 'diatur ulang pada 11 Des', nilai lama yang salah tertimpa |
| **v2.6** | 4 Des 2026 | Header STATISTIK berikon + kotak, penanda akun aktif lebih jelas, LOGIN/UPTIME horizontal realtime |
| **v2.5** | 4 Des 2026 | % token = digunakan (bukan tersisa), reset hanya untuk Token Gratis |
| **v2.4** | 4 Des 2026 | Judul STATISTIK rata tengah, bar limit = pemakaian, info reset token |
| **v2.3** | 4 Des 2026 | Perbaiki layar hitam/error saat pindah akun, penanda `(aktif)` di toolbar |
| **v2.2** | 4 Des 2026 | Token Gratis vs Token Tambahan dipisah, Total Token Tambahan, statistik berikon rata tengah |
| **v2.1** | 4 Des 2026 | Mode gelap halaman web menetap, token per akun, fix sesi bocor |
| **v2.0** | 4 Des 2026 | Logo Muse asli, edit nama profil, kartu Token Gratis |
| **v1.9** | 3 Des 2026 | Avatar manual, tema di toolbar browser, seksi STATISTIK |
| **v1.8** | 3 Des 2026 | Avatar akun otomatis |
| **v1.7** | 3 Des 2026 | Background anime, retry otomatis saat DNS gagal |
| **v1.6** | 3 Des 2026 | Perbaiki hapus akun |
| **v1.5** | 3 Des 2026 | Profil tanpa batas, timer login, tema, HAPUS AKUN |

</details>

---

<p align="center">
  <b>Owner: Bang Wily</b><br>
  <a href="https://wa.me/6289688206739"><img src="https://img.shields.io/badge/WhatsApp-Chat_Owner-25D366?style=for-the-badge&logo=whatsapp" alt="WhatsApp Bang Wily"></a>
  <a href="https://t.me/Wilykun1994"><img src="https://img.shields.io/badge/Telegram-@Wilykun1994-26A5E4?style=for-the-badge&logo=telegram" alt="Telegram Bang Wily"></a>
</p>
