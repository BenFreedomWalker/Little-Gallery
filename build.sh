#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="$HOME/android-sdk"
if [[ -v ANDROID_HOME ]]; then SDK="$ANDROID_HOME"; fi
if [[ -v ANDROID_SDK_ROOT ]]; then SDK="$ANDROID_SDK_ROOT"; fi

PLATFORM="$SDK/platforms/android-35/android.jar"
TOOLS="$SDK/build-tools/35.0.0"
AAPT2="$TOOLS/aapt2"
D8="$TOOLS/d8"
ZIPALIGN="$TOOLS/zipalign"
APKSIGNER="$TOOLS/apksigner"

for tool in "$PLATFORM" "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER"; do
    if [[ ! -f "$tool" ]]; then echo "Missing required Android tool: $tool" >&2; exit 1; fi
done
for tool in javac java jar keytool; do
    if ! command -v "$tool" >/dev/null 2>&1; then echo "Missing required tool: $tool" >&2; exit 1; fi
done

BUILD="$ROOT/build"
GEN="$BUILD/generated"
CLASSES="$BUILD/classes"
DEX="$BUILD/dex"
mkdir -p "$GEN" "$CLASSES" "$DEX"
rm -rf "$GEN"/* "$CLASSES"/* "$DEX"/*

echo "[1/5] Compiling resources..."
"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/resources.zip"

echo "[2/6] Linking manifest and resources..."
"$AAPT2" link -I "$PLATFORM" -R "$BUILD/resources.zip" \
    --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
    --java "$GEN" --min-sdk-version 23 --target-sdk-version 35 -o "$BUILD/base.apk"

echo "[3/6] Compiling Java..."
find "$ROOT/app/src/main/java" -name '*.java' -print0 |
    xargs -0 javac -encoding UTF-8 -source 8 -target 8 -classpath "$PLATFORM" -d "$CLASSES"

echo "[4/6] Converting to DEX..."
jar --create --file "$BUILD/classes.jar" -C "$CLASSES" .
"$D8" --min-api 23 --lib "$PLATFORM" --output "$DEX" "$BUILD/classes.jar"

echo "[5/6] Packaging and aligning..."
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$DEX" && zip -q -j "$BUILD/unsigned.apk" classes.dex)
"$ZIPALIGN" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[6/6] Signing..."
if [[ ! -f "$BUILD/debug.keystore" ]]; then
    keytool -genkeypair -keystore "$BUILD/debug.keystore" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Little Gallery, OU=Development, O=Local, L=Local, S=Local, C=US" >/dev/null 2>&1
fi
"$APKSIGNER" sign --ks "$BUILD/debug.keystore" --ks-key-alias androiddebugkey \
    --ks-pass pass:android --key-pass pass:android --out "$BUILD/LittleGallery.apk" "$BUILD/aligned.apk"
"$APKSIGNER" verify --verbose "$BUILD/LittleGallery.apk"
echo "Built: $BUILD/LittleGallery.apk"
