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
# Hasil: output/Muse-Multi-v1.9-unsigned.apk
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

echo "== 1. aapt2 compile resources =="
"$BT/aapt2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD_DIR/compiled.zip"

echo "== 2. aapt2 link (minSdk 21, targetSdk 28) =="
"$BT/aapt2" link -o "$BUILD_DIR/app-unaligned.apk" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --java "$BUILD_DIR/gen" \
  --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 15 --version-name 2.4 \
  "$BUILD_DIR/compiled.zip"

echo "== 3. javac (Java 8 target, android.jar API 34) =="
find "$BUILD_DIR/gen" -name '*.java' > "$BUILD_DIR/sources.txt"
# Semua file Java ikut dikompilasi otomatis — jangan daftar manual satu per
# satu: file baru (mis. ProfileStats.java di v2.0) terlewat dari daftar
# manual dan bikin build CI gagal "cannot find symbol", padahal build
# manual lokal jalan karena daftarnya sudah diperbarui.
find "$ROOT/app/src/main/java" -name '*.java' >> "$BUILD_DIR/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -cp "$ANDROID_JAR" -d "$BUILD_DIR/classes" \
  @"$BUILD_DIR/sources.txt"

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

echo "== 6. zipalign -> APK unsigned =="
"$BT/zipalign" -f 4 "$BUILD_DIR/app-unaligned.apk" "$ROOT/output/Muse-Multi-v1.9-unsigned.apk"

echo "== 7. verifikasi (unsigned: hanya badging, belum ada tanda tangan) =="
"$BT/aapt2" dump badging "$ROOT/output/Muse-Multi-v1.9-unsigned.apk"
ls -lh "$ROOT/output/"
sha256sum "$ROOT/output/Muse-Multi-v1.9-unsigned.apk"
echo "BUILD CI OK (unsigned)"
