#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
APP_DIR="$PROJECT_DIR/app/src/main"
BUILD_DIR="$PROJECT_DIR/build"
SDK_DIR="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="$SDK_DIR/build-tools/35.0.0"
ANDROID_JAR="$SDK_DIR/platforms/android-35/android.jar"

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

echo "==> Cleaning build directory..."
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/res_compiled" "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$BUILD_DIR/apk"

echo "==> Generating launcher icon if missing..."
if [ ! -f "$APP_DIR/res/drawable/ic_launcher_liquid.png" ]; then
    python3 "$PROJECT_DIR/tools/gen_icon.py"
fi

echo "==> Step 1: Compiling resources with aapt2..."
"$AAPT2" compile --dir "$APP_DIR/res" -o "$BUILD_DIR/res_compiled/resources.zip"

echo "==> Step 2: Linking resources & generating R.java..."
"$AAPT2" link \
    -o "$BUILD_DIR/apk/base.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$APP_DIR/AndroidManifest.xml" \
    --java "$BUILD_DIR/gen" \
    --min-sdk-version 21 \
    --target-sdk-version 35 \
    --version-code 3 \
    --version-name "1.2.0" \
    "$BUILD_DIR/res_compiled/resources.zip"

echo "==> Step 3: Compiling Java sources (API 21-36 compatible, universal bytecode)..."
mapfile -t JAVA_FILES < <(find "$APP_DIR/java" "$BUILD_DIR/gen" -name '*.java' | sort)
javac \
    --release 8 \
    -Xlint:-options \
    -encoding UTF-8 \
    -classpath "$ANDROID_JAR" \
    -d "$BUILD_DIR/classes" \
    "${JAVA_FILES[@]}"

echo "==> Step 4: Dexing bytecode with d8 (min-api 21)..."
mapfile -t CLASS_FILES < <(find "$BUILD_DIR/classes" -name '*.class' | sort)
"$D8" \
    --min-api 21 \
    --lib "$ANDROID_JAR" \
    --release \
    --output "$BUILD_DIR/dex" \
    "${CLASS_FILES[@]}"

echo "==> Step 5: Packaging classes.dex into APK..."
cp "$BUILD_DIR/apk/base.apk" "$BUILD_DIR/apk/unsigned.apk"
(cd "$BUILD_DIR/dex" && zip -q -j "$BUILD_DIR/apk/unsigned.apk" classes*.dex)

echo "==> Step 6: Aligning APK (4-byte page alignment)..."
"$ZIPALIGN" -f -p 4 "$BUILD_DIR/apk/unsigned.apk" "$BUILD_DIR/apk/aligned.apk"

KEYSTORE="$PROJECT_DIR/signing/liquid_glass_release.jks"
mkdir -p "$PROJECT_DIR/signing"
if [ ! -f "$KEYSTORE" ]; then
    echo "==> Generating release signing keystore..."
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass "liquidglass5d" \
        -keypass "liquidglass5d" \
        -alias "liquidglass" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -dname "CN=Liquid Glass Launcher,OU=Mobile,O=LiquidGlass,L=IN,ST=IN,C=IN" >/dev/null 2>&1
fi

OUT_APK="$PROJECT_DIR/LiquidGlassLauncher-Universal-32-64bit-v1.2.apk"
echo "==> Step 7: Signing APK (v1 + v2 + v3 schemes for Android 5.0–16)..."
"$APKSIGNER" sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "liquidglass" \
    --ks-pass "pass:liquidglass5d" \
    --key-pass "pass:liquidglass5d" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$OUT_APK" \
    "$BUILD_DIR/apk/aligned.apk"

echo "==> Step 8: Verifying APK signature & structure..."
"$APKSIGNER" verify --print-certs --verbose "$OUT_APK"
ls -lh "$OUT_APK"
echo "==> SUCCESS: $OUT_APK"
