#!/bin/bash
# Build manual Muse Multi v1.3 tanpa Gradle (Gradle daemon tidak bisa jalan di
# VM pembuat awal: IPC daemon lewat socket 127.0.0.1 rusak oleh injeksi
# loopback — terbukti lewat tes socket Java; semua versi Gradle memakai jalur
# IPC yang sama).
# Toolchain: aapt2 + d8 + zipalign + apksigner dari Android SDK build-tools
# 34.0.0, compile terhadap android.jar API 34, minSdk 21, targetSdk 28.
#
# Cara pakai (dari root checkout ini):
#   1. Pasang JDK 17 dan Android SDK cmdline-tools (platform android-34 +
#      build-tools 34.0.0), lalu set ANDROID_HOME ke folder SDK.
#      (Di VM pembuat awal SDK ada di tools/android-sdk di repo ini.)
#   2. Siapkan keystore release SENDIRI di keystore/musemulti-release.keystore
#      + keystore/keystore-pass.env berisi KS_PASS dan KEY_PASS.
#      Keystore TIDAK PERNAH ikut ke git (lihat .gitignore) — update APK
#      berikutnya WAJIB memakai keystore yang sama, kalau tidak Android
#      menolak update. Buat dengan:
#        keytool -genkeypair -v -keystore keystore/musemulti-release.keystore \
#          -alias musemulti -keyalg RSA -keysize 2048 -validity 10000
#   3. Jalankan:  ./build-manual.sh
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"

# --- JDK 17 ---
if [ -z "$JAVA_HOME" ]; then
  for d in "$ROOT"/tools/jdk-*; do
    [ -x "$d/bin/java" ] && JAVA_HOME="$d" && break
  done
fi
if [ -n "$JAVA_HOME" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
command -v java >/dev/null || { echo "ERROR: java tidak ditemukan (butuh JDK 17)"; exit 1; }

# --- Android SDK ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$ROOT/tools/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
[ -x "$BT/aapt2" ] || { echo "ERROR: build-tools 34.0.0 tidak ditemukan di $SDK (set ANDROID_HOME)"; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "ERROR: android.jar API 34 tidak ditemukan di $SDK"; exit 1; }

BUILD_DIR="$ROOT/build-manual"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

echo "== 0. generate launcher icons (bila belum ada) =="
if [ ! -f "$ROOT/app/src/main/res/mipmap-mdpi/ic_launcher.png" ]; then
  python3 "$ROOT/generate-icons.py" "$ROOT/app/src/main/res"
fi

echo "== 1. aapt2 compile resources =="
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD_DIR/compiled.zip"

echo "== 2. aapt2 link (minSdk 21, targetSdk 28) =="
"$BT/aapt2" link -o "$BUILD_DIR/app-unaligned.apk" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$BUILD_DIR/gen" \
  --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 4 --version-name 1.3 \
  "$BUILD_DIR/compiled.zip"

echo "== 3. javac (Java 8 target, android.jar API 34) =="
find "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -cp "$ANDROID_JAR" -d "$BUILD_DIR/classes" \
  @"$BUILD_DIR/sources.txt" \
  "$ROOT/app/src/main/java/com/wily/musemulti/MainActivity.java" \
  "$ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity.java" \
  "$ROOT/app/src/main/java/com/wily/musemulti/LoginStatus.java"

echo "== 4. d8 -> classes.dex =="
cd "$BUILD_DIR/classes" && jar cf "$BUILD_DIR/classes.jar" . && cd "$BUILD_DIR"
"$BT/d8" --release --lib "$ANDROID_JAR" --output "$BUILD_DIR/dex" "$BUILD_DIR/classes.jar"
ls -lh "$BUILD_DIR/dex/"

echo "== 5. tambah classes.dex ke APK (aapt2 tidak punya subcommand add; pakai zipfile) =="
python3 - "$BUILD_DIR/app-unaligned.apk" "$BUILD_DIR/dex/classes.dex" <<'EOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex', compress_type=zipfile.ZIP_STORED)
print("classes.dex ditambahkan ke", apk)
EOF

echo "== 6. zipalign =="
"$BT/zipalign" -f 4 "$BUILD_DIR/app-unaligned.apk" "$BUILD_DIR/app-aligned.apk"

echo "== 7. apksigner sign =="
KS="$ROOT/keystore/musemulti-release.keystore"
if [ ! -f "$KS" ]; then
  echo "ERROR: keystore belum ada: $KS (lihat langkah 2 di atas)"
  exit 1
fi
[ -f "$ROOT/keystore/keystore-pass.env" ] || { echo "ERROR: $ROOT/keystore/keystore-pass.env belum ada"; exit 1; }
source "$ROOT/keystore/keystore-pass.env"
mkdir -p "$ROOT/output"
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --ks-key-alias musemulti \
  --out "$ROOT/output/Muse-Multi-v1.3-release.apk" "$BUILD_DIR/app-aligned.apk"

echo "== 8. verifikasi =="
"$BT/apksigner" verify --verbose --print-certs "$ROOT/output/Muse-Multi-v1.3-release.apk"
"$BT/aapt2" dump badging "$ROOT/output/Muse-Multi-v1.3-release.apk"
ls -lh "$ROOT/output/"
sha256sum "$ROOT/output/Muse-Multi-v1.3-release.apk"
echo "BUILD OK"
