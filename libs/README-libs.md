# libs/ — dependensi androidx.webkit (v3.4, ProxyController)

Halaman Proxy v3.4 memakai `androidx.webkit.ProxyController`
(`setProxyOverride` / `clearProxyOverride`) untuk menerapkan override
proxy pada WebView aplikasi. Toolchain manual ini tidak memakai Gradle,
jadi artefak diambil langsung dari Google Maven.

## File

| File | Asal | Isi |
|---|---|---|
| `webkit-slim.jar` (119.735 B) | `webkit-1.12.0.aar` (162.424 B) dari https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/1.12.0/webkit-1.12.0.aar | 121 kelas — closure dari `ProxyController`, `ProxyConfig`, `ProxyConfig$Builder`, `ProxyConfig$ProxyRule`, `ProxyConfig$ProxyScheme`, `WebViewFeature` |
| `annotation.jar` (29.520 B) | `annotation-1.2.0.jar` dari https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.2.0/annotation-1.2.0.jar | `androidx.annotation.RestrictTo` (+ `RestrictTo$Scope`) — dipakai anotasi di kelas webkit |

## Kenapa "slim" (bukan classes.jar utuh dari AAR)?

`classes.jar` utuh webkit 1.12.0 berisi `WebViewAssetLoader$Builder` yang
mereferensikan `androidx/core/util/Pair` (dependensi POM webkit:
annotation 1.2.0 + core 1.1.0). Tanpa core di classpath, javac/d8 gagal
atau memberi peringatan referensi hilang. Slim jar dibangun dengan
mem-parse constant pool semua `.class` di AAR (skrip Python murni):
hanya kelas yang terjangkau dari closure ProxyController yang
dipertahankan — **0 referensi ke androidx/core** (dicek lewat
constant pool). Dua kelas anotasi yang hilang dari closure
(`RestrictTo`, `RestrictTo$Scope`) dipenuhi `annotation.jar`.

## Build lokal

`build-manual.sh` memakai kedua jar ini di `-cp` javac dan sebagai
input d8 (kelas webkit ikut ter-dex ke dalam APK).

## Build CI (GitHub Actions)

Binary jar TIDAK disimpan di repo git (push-files menolak binary).
`github-push/build-ci.sh` mengunduh sendiri saat build: webkit 1.12.0
AAR + annotation 1.2.0 JAR + **core 1.1.0 AAR** (untuk referensi Pair
di jar utuh) dari Google Maven, mengekstrak `classes.jar`, lalu
memakainya di javac/d8.

## Verifikasi API (javap, 7 Des 2026)

`ProxyController.getInstance()`, `setProxyOverride(ProxyConfig,
Executor, Runnable)`, `clearProxyOverride(Executor, Runnable)`,
`ProxyConfig.Builder.addProxyRule(String)` (+ bentuk 2-argumen,
`addBypassRule`, `addDirect`, `bypassSimpleHostnames`,
`removeImplicitRules`, `setReverseBypassEnabled`), konstanta
`MATCH_HTTP` / `MATCH_HTTPS` / `MATCH_ALL_SCHEMES`,
`WebViewFeature.PROXY_OVERRIDE` + `PROXY_OVERRIDE_REVERSE_BYPASS` —
semua ada di 1.12.0.

## Batasan yang terbukti

- `ProxyController` adalah per-aplikasi/proses (bukan per-WebView) —
  penetapan per-profil diterapkan dengan mengganti override saat
  browser profil dibuka / pindah profil (lihat `ProxyApply.java`).
- SOCKS5 + user/pass TIDAK didukung WebView (lihat
  `ProxyStore.isSocksAuthUnsupported`).
- VPN sistem (VpnService) TIDAK ADA di build ini: butuh NDK + tunnel
  native (mis. sing-box) — tidak ada NDK di `tools/`.

## v3.5: binary OpenVPN prebuilt (ics-openvpn v0.7.69)

Halaman VPN GRATIS memakai binary OpenVPN prebuilt dari release resmi
ics-openvpn v0.7.69 (schwabe/ics-openvpn, GitHub Releases):

- APK resmi: https://github.com/schwabe/ics-openvpn/releases/download/v0.7.69/ics-openvpn-0.7.69.apk
- SHA-256 APK: `883b90c4640c94ed3fc1fb6e078341d85276fb66cecb277cb8cd4c3ba4426efb`
- Yang dipakai (diekstrak dari APK, dikemas sebagai native lib APK):
  `lib/arm64-v8a/libovpnexec.so` (SHA-256 `617735ab801356133c23a3ac4ad4b2a203b5a7aa402da8898cebc1b983335bff`,
  launcher kecil yang memuat `libopenvpn.so`) + `lib/arm64-v8a/libopenvpn.so`
  (SHA-256 `4c5ddcc23021293bcc868057ab946f311822fdabc0f8ed2138b9c835331e6ccb`,
  binary OpenVPN, OpenSSL static — tidak butuh .so lain) + pasangan
  `lib/armeabi-v7a/` (`libopenvpn.so` SHA-256
  `62f35bc0a62dc04e97c6656dfe7f321a0ed17aee2ab254f0fc5f9226ee65e93f`,
  `libovpnexec.so` SHA-256
  `5321435e6ee0cc18f9d7b3d5096c9ecdfdd0d0a5b129d0eb31f7a03217f3197`).
- Binary TIDAK disimpan di repo git (push-files menolak binary):
  `build-manual.sh` memakai `native-libs/` lokal (bukan bagian repo),
  `github-push/build-ci.sh` mengunduh APK resmi saat build + cek SHA-256
  (berhenti bila tidak cocok).
- TIDAK ADA compile native (tidak ada NDK di toolchain ini) — binary
  prebuilt dipakai apa adanya, dijalankan `<binary> --config stdin`
  dari `MuseVpnService` (lihat komentar kelas itu untuk protokol
  management interface).
