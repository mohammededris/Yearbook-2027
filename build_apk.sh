#!/usr/bin/env bash
set -euo pipefail

if [ -z "${JAVA_HOME:-}" ]; then
  if [ -d "$HOME/.local/jdk" ]; then
    JAVA_HOME="$HOME/.local/jdk"
  elif [ -d "$HOME/.local.old/jdk" ]; then
    JAVA_HOME="$HOME/.local.old/jdk"
  fi
fi
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/jdk}"
export PATH="$HOME/.blood/bin:$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.2.12479018}"

BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
PLATFORM_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
BLOOD_JAVA_DIR="$HOME/Projects/blood/pkg/ui/android/java"
OUT_DIR="build/android"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR/lib/arm64-v8a" "$OUT_DIR/classes" "$OUT_DIR/dex"

echo "==> Building Blood cdylib for android-arm64 (BloodView)..."
blood build yearbook2027.main --emit cdylib --target android-arm64 -o "$OUT_DIR/lib/arm64-v8a/libapp.so"

echo "==> Compiling Java (BloodView + MainActivity)..."
"$JAVA_HOME/bin/javac" \
  --release 11 \
  -cp "$PLATFORM_JAR" \
  -d "$OUT_DIR/classes" \
  "$BLOOD_JAVA_DIR"/org/bloodlang/ui/*.java \
  java/com/edris/yearbook2027/*.java

echo "==> Converting bytecode to DEX..."
CLASS_FILES=()
while IFS= read -r -d '' f; do
  CLASS_FILES+=("$f")
done < <(find "$OUT_DIR/classes" -name '*.class' -print0)

"$BUILD_TOOLS/d8" \
  --min-api 28 \
  --lib "$PLATFORM_JAR" \
  --output "$OUT_DIR/dex" \
  "${CLASS_FILES[@]}"

echo "==> Packaging APK with aapt2..."
MANIFEST_FILE="AndroidManifest.xml"
if [ -n "${APP_PKG:-}" ]; then
  MANIFEST_FILE="$OUT_DIR/AndroidManifest.xml"
  APP_LABEL="${APP_LABEL:-Yearbook 2027 (Test)}"
  python3 - "$MANIFEST_FILE" "$APP_PKG" "$APP_LABEL" <<'PY'
import re, sys
out_path, pkg, label = sys.argv[1], sys.argv[2], sys.argv[3]
with open("AndroidManifest.xml", "r", encoding="utf-8") as f:
    xml = f.read()
xml = re.sub(r'package="[^"]+"', f'package="{pkg}"', xml, count=1)
xml = re.sub(r'android:label="Yearbook 2027"', f'android:label="{label}"', xml)
with open(out_path, "w", encoding="utf-8") as f:
    f.write(xml)
PY
fi
"$BUILD_TOOLS/aapt2" compile --dir res -o "$OUT_DIR/res.zip"
"$BUILD_TOOLS/aapt2" link \
  -I "$PLATFORM_JAR" \
  --manifest "$MANIFEST_FILE" \
  "$OUT_DIR/res.zip" \
  -o "$OUT_DIR/yearbook2027-unaligned.apk"

python3 - "$OUT_DIR" <<'PY'
import os, sys, zipfile
out_dir = sys.argv[1]
apk_path = os.path.join(out_dir, "yearbook2027-unaligned.apk")
with zipfile.ZipFile(apk_path, "a", compression=zipfile.ZIP_STORED) as zf:
    dex_dir = os.path.join(out_dir, "dex")
    for f in os.listdir(dex_dir):
        if f.endswith(".dex"):
            zf.write(os.path.join(dex_dir, f), f)
    lib_dir = os.path.join(out_dir, "lib")
    for root, _, files in os.walk(lib_dir):
        for f in files:
            full = os.path.join(root, f)
            arc = os.path.relpath(full, out_dir)
            zf.write(full, arc)
PY

echo "==> Aligning APK..."
"$BUILD_TOOLS/zipalign" -f -p 4 \
  "$OUT_DIR/yearbook2027-unaligned.apk" \
  "$OUT_DIR/yearbook2027-aligned.apk"

KEYSTORE="build/debug.keystore"
mkdir -p build
if [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Yearbook 2027,O=Local,C=EG" >/dev/null 2>&1
fi

echo "==> Signing APK..."
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT_DIR/yearbook2027.apk" \
  "$OUT_DIR/yearbook2027-aligned.apk"

ls -lh "$OUT_DIR/yearbook2027.apk"
echo "Built: $OUT_DIR/yearbook2027.apk"
