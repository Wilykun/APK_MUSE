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
