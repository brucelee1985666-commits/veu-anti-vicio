#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
PLATFORM_JAR="$SDK/platforms/android-35/android.jar"
OUT_DIR="$PROJECT_DIR/build"
APK_NAME="veu-anti-vicio-v2.1.apk"
KEYSTORE="$PROJECT_DIR/veu-release.keystore"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR/compiled_res" "$OUT_DIR/gen" "$OUT_DIR/classes" "$OUT_DIR/dex"

echo "1/6 Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$OUT_DIR/compiled_res.zip"

echo "2/6 Linking resources and generating R.java..."
"$BUILD_TOOLS/aapt2" link \
  -I "$PLATFORM_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --java "$OUT_DIR/gen" \
  --auto-add-overlay \
  -o "$OUT_DIR/app-unaligned.apk" \
  "$OUT_DIR/compiled_res.zip"

echo "3/6 Compiling Java sources..."
javac -source 11 -target 11 \
  -classpath "$PLATFORM_JAR" \
  -d "$OUT_DIR/classes" \
  $(find "$PROJECT_DIR/src" "$OUT_DIR/gen" -name "*.java")

echo "4/6 Dexing bytecode with d8..."
"$SDK/cmdline-tools/latest/bin/d8" \
  --lib "$PLATFORM_JAR" \
  --min-api 26 \
  --output "$OUT_DIR/dex" \
  $(find "$OUT_DIR/classes" -name "*.class")

echo "5/6 Packaging classes.dex & zipalign..."
cp "$OUT_DIR/app-unaligned.apk" "$OUT_DIR/app-with-dex.apk"
(cd "$OUT_DIR/dex" && zip -q "$OUT_DIR/app-with-dex.apk" classes.dex)
"$BUILD_TOOLS/zipalign" -f -p 4 "$OUT_DIR/app-with-dex.apk" "$OUT_DIR/app-aligned.apk"

echo "6/6 Signing APK with persistent release keystore..."
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -alias veu \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Veu Anti-Vicio, O=Veu, C=BR" >/dev/null 2>&1
fi

"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias veu \
  --out "$OUT_DIR/$APK_NAME" \
  "$OUT_DIR/app-aligned.apk"

"$BUILD_TOOLS/apksigner" verify --print-certs "$OUT_DIR/$APK_NAME" | head -n 5
ls -lh "$OUT_DIR/$APK_NAME"
echo "SUCCESS: $OUT_DIR/$APK_NAME"
