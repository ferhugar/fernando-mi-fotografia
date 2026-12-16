#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${SDK:?Configura ANDROID_HOME o ANDROID_SDK_ROOT}"
PLATFORM="$SDK/platforms/android-35/android.jar"
BT="$SDK/build-tools/35.0.0"
test -f "$PLATFORM"
test -x "$BT/aapt2"
mkdir -p build/classes build/dex
javac --release 8 -cp "$PLATFORM" -d build/classes $(find src -name '*.java' -print)
jar cf build/classes.jar -C build/classes .
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output build/dex build/classes.jar
"$BT/aapt2" compile --dir res -o build/resources.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml -A assets -o build/unsigned.apk build/resources.zip
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
KEYSTORE="${ANDROID_TEST_KEYSTORE:-$PWD/build/test-keystore.jks}"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android -alias test -keyalg RSA -keysize 2048 -validity 3650 -dname "CN=Mi Fotografia Premium Android" -storetype JKS
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --ks-key-alias test --out build/Mi-Fotografia-Premium-Android-1.1.apk build/aligned.apk
"$BT/apksigner" verify --verbose build/Mi-Fotografia-Premium-Android-1.1.apk
"$BT/aapt2" dump badging build/Mi-Fotografia-Premium-Android-1.1.apk
