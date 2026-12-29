#!/bin/bash
# Build manual Muse Multi tanpa Gradle (Gradle daemon tidak bisa jalan di VM ini:
# IPC daemon lewat socket 127.0.0.1 rusak oleh injeksi loopback — terbukti lewat
# tes socket Java; semua versi Gradle memakai jalur IPC yang sama).
# Toolchain: aapt2 + d8 + zipalign + apksigner dari Android SDK build-tools 34.0.0,
# compile terhadap android.jar API 34, minSdk 21, targetSdk 28.
set -e
ROOT=~/workspace/muse-multi
SDK=$ROOT/tools/android-sdk
BT=$SDK/build-tools/34.0.0
JAVA_HOME=$ROOT/tools/jdk-17.0.21.1+2
export JAVA_HOME PATH=$JAVA_HOME/bin:$PATH
ANDROID_JAR=$SDK/platforms/android-34/android.jar
BUILD_DIR=$ROOT/build-manual
rm -rf $BUILD_DIR
mkdir -p $BUILD_DIR/gen $BUILD_DIR/classes $BUILD_DIR/dex

echo "== 1. aapt2 compile resources =="
$BT/aapt2 compile --dir $ROOT/app/src/main/res -o $BUILD_DIR/compiled.zip

echo "== 2. aapt2 link (minSdk 21, targetSdk 28) =="
$BT/aapt2 link -o $BUILD_DIR/app-unaligned.apk \
  --manifest $ROOT/app/src/main/AndroidManifest.xml \
  -I $ANDROID_JAR \
  --java $BUILD_DIR/gen \
  --auto-add-overlay \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 42 --version-name 3.21 \
  $BUILD_DIR/compiled.zip

echo "== 3. javac (Java 8 target, android.jar API 34) =="
# v3.4: androidx.webkit (ProxyController) masuk lewat libs/webkit-slim.jar
# + libs/annotation.jar (diunduh dari Google Maven; slim jar berisi 121
# kelas closure ProxyController/ProxyConfig/WebViewFeature, TANPA
# androidx.core — lihat libs/README-libs.md).
find $BUILD_DIR/gen -name '*.java' > $BUILD_DIR/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $ANDROID_JAR \
  -cp $ANDROID_JAR:$ROOT/libs/webkit-slim.jar:$ROOT/libs/annotation.jar \
  -d $BUILD_DIR/classes \
  @$BUILD_DIR/sources.txt \
  $ROOT/app/src/main/java/com/wily/musemulti/MainActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/LoginStatus.java \
  $ROOT/app/src/main/java/com/wily/musemulti/StateStore.java \
  $ROOT/app/src/main/java/com/wily/musemulti/AvatarPick.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProfileAvatar.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProfileStats.java \
  $ROOT/app/src/main/java/com/wily/musemulti/FileChooserHelper.java \
  $ROOT/app/src/main/java/com/wily/musemulti/HomeCards.java \
  $ROOT/app/src/main/java/com/wily/musemulti/MuseFileProvider.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProxyStore.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProxyApply.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProxyActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProxyTutorial.java \
  $ROOT/app/src/main/java/com/wily/musemulti/VpnGateApi.java \
  $ROOT/app/src/main/java/com/wily/musemulti/VpnLog.java \
  $ROOT/app/src/main/java/com/wily/musemulti/VpnStore.java \
  $ROOT/app/src/main/java/com/wily/musemulti/MuseVpnService.java \
  $ROOT/app/src/main/java/com/wily/musemulti/VpnActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/NavPolicy.java \
  $ROOT/app/src/main/java/com/wily/musemulti/TokenRealtime.java \
  $ROOT/app/src/main/java/com/wily/musemulti/TokenRestClient.java \
  $ROOT/app/src/main/java/com/wily/musemulti/TokenSyncJobService.java \
  $ROOT/app/src/main/java/com/wily/musemulti/TokenSyncScheduler.java \
  $ROOT/app/src/main/java/com/wily/musemulti/Isolation.java \
  $ROOT/app/src/main/java/com/wily/musemulti/LockCrypto.java \
  $ROOT/app/src/main/java/com/wily/musemulti/LockStore.java \
  $ROOT/app/src/main/java/com/wily/musemulti/LockActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiLogic.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiState.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiPanel1.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiPanel2.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiPanel3.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiPanel4.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DiskusiPanel5.java \
  $ROOT/app/src/main/java/com/wily/musemulti/WebDarkMode.java \
  $ROOT/app/src/main/java/com/wily/musemulti/DialogTheme.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProfileBackup.java \
  $ROOT/app/src/main/java/com/wily/musemulti/ProfileShortcuts.java \
  $ROOT/app/src/main/java/com/wily/musemulti/OpenLinkActivity.java \
  $ROOT/app/src/main/java/com/wily/musemulti/MuseMultiApp.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity1.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity2.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity3.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity4.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity5.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity6.java \
  $ROOT/app/src/main/java/com/wily/musemulti/BrowserActivity7.java

echo "== 4. d8 -> classes.dex =="
cd $BUILD_DIR/classes && jar cf $BUILD_DIR/classes.jar . && cd $BUILD_DIR
$BT/d8 --release --lib $ANDROID_JAR --output $BUILD_DIR/dex $BUILD_DIR/classes.jar \
  $ROOT/libs/webkit-slim.jar $ROOT/libs/annotation.jar
ls -lh $BUILD_DIR/dex/

echo "== 5. tambah classes.dex ke APK (aapt2 tidak punya subcommand add; pakai zipfile) =="
python3 - "$BUILD_DIR/app-unaligned.apk" "$BUILD_DIR/dex/classes.dex" <<'EOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex', compress_type=zipfile.ZIP_STORED)
print("classes.dex ditambahkan ke", apk)
EOF

echo "== 5b. tambah native libs OpenVPN (v3.5) =="
# Binary OpenVPN prebuilt ics-openvpn v0.7.69 (libovpnexec.so launcher +
# libopenvpn.so) — dikemas sebagai native lib APK supaya PackageManager
# mengekstraknya ke nativeLibraryDir saat install (persis cara
# ics-openvpn sendiri). .so TIDAK dikompres (STORED, alignment 4KB
# dijaga zipalign) supaya bisa dieksekusi langsung dari APK path.
# ABI: arm64-v8a (wajib) + armeabi-v7a (ukuran masih wajar).
python3 - "$BUILD_DIR/app-unaligned.apk" "$ROOT/native-libs" <<'EOF'
import sys, zipfile, os
apk, libs = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    for abi in ("arm64-v8a", "armeabi-v7a"):
        for name in ("libovpnexec.so", "libopenvpn.so"):
            path = os.path.join(libs, abi, name)
            arc = "lib/%s/%s" % (abi, name)
            z.write(path, arc, compress_type=zipfile.ZIP_STORED)
            print("ditambahkan:", arc)
EOF

echo "== 5c. tambah aset daftar cadangan VPN (v3.15) =="
# Potret CSV VPNGate 7 Des 2026 (16 server, 10 negara) — dipakai
# HANYA bila fetch API gagal DAN cache kosong; UI menandainya
# "DAFTAR CADANGAN". Aset dikemas apa adanya (DEFLATED).
python3 - "$BUILD_DIR/app-unaligned.apk" "$ROOT/app/src/main/assets/vpngate-fallback.csv" <<'EOF'
import sys, zipfile
apk, asset = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(asset, 'assets/vpngate-fallback.csv')
print("ditambahkan: assets/vpngate-fallback.csv")
EOF

echo "== 6. zipalign =="
$BT/zipalign -f 4 $BUILD_DIR/app-unaligned.apk $BUILD_DIR/app-aligned.apk

echo "== 7. apksigner sign =="
KS=$ROOT/keystore/musemulti-release.keystore
if [ ! -f "$KS" ]; then
  echo "ERROR: keystore belum ada: $KS"
  exit 1
fi
source $ROOT/keystore/keystore-pass.env
$BT/apksigner sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --ks-key-alias musemulti \
  --out $ROOT/output/Muse-Multi-v3.21-release.apk $BUILD_DIR/app-aligned.apk

echo "== 8. verifikasi =="
$BT/apksigner verify --verbose --print-certs $ROOT/output/Muse-Multi-v3.21-release.apk
$BT/aapt2 dump badging $ROOT/output/Muse-Multi-v3.21-release.apk
ls -lh $ROOT/output/
sha256sum $ROOT/output/Muse-Multi-v3.21-release.apk
echo "BUILD OK"
