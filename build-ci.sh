#!/bin/bash
# Build CI Muse Multi v1.9 untuk GitHub Actions (tanpa Gradle, tanpa keystore).
#
# Jalur yang sama dengan build-manual.sh lokal (aapt2 + javac + d8 +
# zipalign), tapi BERHENTI di APK unsigned — signing dilakukan di workflow
# (.github/workflows/build-apk.yml), bukan di sini:
#   - bila secrets release tersedia -> ditandatangani sebagai release APK
#   - bila tidak ada secrets -> ditandatangani dengan debug keystore
#     sekali pakai (hasilnya APK debug, BISA diinstall, tapi TIDAK BISA
#     update menimpa APK release karena sertifikatnya beda).
#
# Cara pakai di CI:  ./build-ci.sh
# Hasil: output/Muse-Multi-v3.16-unsigned.apk
#
# v3.5: binary OpenVPN prebuilt (ics-openvpn v0.7.69) TIDAK disimpan di
# repo (push-files menolak binary) — skrip ini mengunduh APK resmi
# ics-openvpn dari GitHub Releases saat build, lalu mengekstrak
# libovpnexec.so + libopenvpn.so (arm64-v8a + armeabi-v7a) ke APK.
#
# v3.4: ProxyController butuh androidx.webkit. Binary jar TIDAK disimpan di
# repo (push-files menolak binary) — skrip ini mengunduhnya dari Google
# Maven saat build: webkit 1.12.0 (AAR) + annotation 1.2.0 (JAR) +
# core 1.1.0 (AAR, dependensi POM webkit — dibutuhkan kelas
# androidx/core/util/Pair yang dipakai WebViewAssetLoader$Builder).
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"

# --- JDK 17 (disediakan actions/setup-java di CI) ---
command -v java >/dev/null || { echo "ERROR: java tidak ditemukan (butuh JDK 17)"; exit 1; }

# --- Android SDK (disediakan android-actions/setup-android di CI) ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$ROOT/tools/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
[ -x "$BT/aapt2" ] || { echo "ERROR: build-tools 34.0.0 tidak ditemukan di $SDK (set ANDROID_HOME)"; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "ERROR: android.jar API 34 tidak ditemukan di $SDK"; exit 1; }

BUILD_DIR="$ROOT/build-ci"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$ROOT/output"

echo "== 0. generate launcher icons (bila belum ada) =="
if [ ! -f "$ROOT/app/src/main/res/mipmap-mdpi/ic_launcher.png" ]; then
  python3 "$ROOT/generate-icons.py" "$ROOT/app/src/main/res"
fi

echo "== 0.5 unduh libs androidx.webkit (v3.4, Google Maven) =="
mkdir -p "$BUILD_DIR/libs"
cd "$BUILD_DIR/libs"
curl -fsSL -o webkit-1.12.0.aar "https://dl.google.com/dl/android/maven2/androidx/webkit/webkit/1.12.0/webkit-1.12.0.aar"
curl -fsSL -o annotation-1.2.0.jar "https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.2.0/annotation-1.2.0.jar"
curl -fsSL -o core-1.1.0.aar "https://dl.google.com/dl/android/maven2/androidx/core/core/1.1.0/core-1.1.0.aar"
mkdir -p webkit core
unzip -qo webkit-1.12.0.aar classes.jar -d webkit
unzip -qo core-1.1.0.aar classes.jar -d core
WEBKIT_JAR="$BUILD_DIR/libs/webkit/classes.jar"
ANNOT_JAR="$BUILD_DIR/libs/annotation-1.2.0.jar"
CORE_JAR="$BUILD_DIR/libs/core/classes.jar"
ls -lh "$WEBKIT_JAR" "$ANNOT_JAR" "$CORE_JAR"
cd "$ROOT"

echo "== 0.6 unduh binary OpenVPN prebuilt (v3.5, ics-openvpn) =="
# APK resmi ics-openvpn v0.7.69 dari GitHub Releases (schwabe/
# ics-openvpn). SHA-256 dicatat di libs/README-libs.md; bila hash
# tidak cocok, build BERHENTI (jangan pakai binary tak dikenal).
mkdir -p "$BUILD_DIR/openvpn"
cd "$BUILD_DIR/openvpn"
curl -fsSL -o ics-openvpn-0.7.69.apk "https://github.com/schwabe/ics-openvpn/releases/download/v0.7.69/ics-openvpn-0.7.69.apk"
echo "883b90c4640c94ed3fc1fb6e078341d85276fb66cecb277cb8cd4c3ba4426efb  ics-openvpn-0.7.69.apk" | sha256sum -c -
mkdir -p native-libs
unzip -qo ics-openvpn-0.7.69.apk "lib/arm64-v8a/libovpnexec.so" "lib/arm64-v8a/libopenvpn.so" "lib/armeabi-v7a/libovpnexec.so" "lib/armeabi-v7a/libopenvpn.so" -d native-libs
ls -lh native-libs/lib/arm64-v8a/ native-libs/lib/armeabi-v7a/
cd "$ROOT"

echo "== 1. aapt2 compile resources =="
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD_DIR/compiled.zip"

echo "== 2. aapt2 link (minSdk 21, targetSdk 28) =="
"$BT/aapt2" link -o "$BUILD_DIR/app-unaligned.apk" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$BUILD_DIR/gen" \
  --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 38 --version-name 3.17 \
  "$BUILD_DIR/compiled.zip"

echo "== 3. javac (Java 8 target, android.jar API 34) =="
find "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
# Semua file Java ikut dikompilasi otomatis — jangan daftar manual satu per
# satu: file baru (mis. ProfileStats.java di v2.0) terlewat dari daftar
# manual dan bikin build CI gagal "cannot find symbol", padahal build
# manual lokal jalan karena daftarnya sudah diperbarui.
find "$ROOT/app/src/main/java" -name '*.java' >> "$BUILD_DIR/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -cp "$ANDROID_JAR:$WEBKIT_JAR:$ANNOT_JAR:$CORE_JAR" -d "$BUILD_DIR/classes" \
  @"$BUILD_DIR/sources.txt"

echo "== 4. d8 -> classes.dex =="
cd "$BUILD_DIR/classes" && jar cf "$BUILD_DIR/classes.jar" . && cd "$BUILD_DIR"
"$BT/d8" --release --lib "$ANDROID_JAR" --output "$BUILD_DIR/dex" "$BUILD_DIR/classes.jar" \
  "$WEBKIT_JAR" "$ANNOT_JAR" "$CORE_JAR"
ls -lh "$BUILD_DIR/dex/"

echo "== 5. tambah classes.dex ke APK (aapt2 tidak punya subcommand add; pakai zipfile) =="
python3 - "$BUILD_DIR/app-unaligned.apk" "$BUILD_DIR/dex/classes.dex" <<'EOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex', compress_type=zipfile.ZIP_STORED)
print("classes.dex ditambahkan ke", apk)
EOF

echo "== 5b. tambah native libs OpenVPN (v3.5) =="
python3 - "$BUILD_DIR/app-unaligned.apk" "$BUILD_DIR/openvpn/native-libs" <<'EOF'
import sys, zipfile, os
apk, libs = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    for abi in ("arm64-v8a", "armeabi-v7a"):
        for name in ("libovpnexec.so", "libopenvpn.so"):
            path = os.path.join(libs, "lib", abi, name)
            arc = "lib/%s/%s" % (abi, name)
            z.write(path, arc, compress_type=zipfile.ZIP_STORED)
            print("ditambahkan:", arc)
EOF

echo "== 5c. tambah aset daftar cadangan VPN (v3.15) =="
python3 - "$BUILD_DIR/app-unaligned.apk" "$ROOT/app/src/main/assets/vpngate-fallback.csv" <<'EOF'
import sys, zipfile
apk, asset = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(asset, 'assets/vpngate-fallback.csv')
print("ditambahkan: assets/vpngate-fallback.csv")
EOF

echo "== 6. zipalign -> APK unsigned =="
"$BT/zipalign" -f 4 "$BUILD_DIR/app-unaligned.apk" "$ROOT/output/Muse-Multi-v3.16-unsigned.apk"

echo "== 7. verifikasi (unsigned: hanya badging, belum ada tanda tangan) =="
"$BT/aapt2" dump badging "$ROOT/output/Muse-Multi-v3.16-unsigned.apk"
ls -lh "$ROOT/output/"
sha256sum "$ROOT/output/Muse-Multi-v3.16-unsigned.apk"
echo "BUILD CI OK (unsigned)"
