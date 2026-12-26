#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
: "${JAVA_HOME:?Set JAVA_HOME to your JDK 17 or 21 directory}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="${BT:-$SDK/build-tools/35.0.0}"
PLATFORM="${PLATFORM:-$SDK/platforms/android-35/android.jar}"
export PATH="$JAVA_HOME/bin:$PATH"
export LC_ALL=C.UTF-8
OUT="${OUT:-$PWD/dist}"
mkdir -p "$OUT"
OUT="$(cd -- "$OUT" && pwd)"
KEYSTORE="${KEYSTORE:-$HOME/.android/bigfish-plus.p12}"
: "${BIGFISH_STOREPASS:?Set BIGFISH_STOREPASS before building}"
if [ ! -f "$KEYSTORE" ]; then
  (umask 077; mkdir -p "$(dirname -- "$KEYSTORE")"
   keytool -genkeypair -storetype PKCS12 -keystore "$KEYSTORE" -alias bigfish -storepass:env BIGFISH_STOREPASS -keypass:env BIGFISH_STOREPASS -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=BigFish Android, O=Personal Build" -noprompt)
fi
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/classes" "$TMP/dex"
"$BT/aapt2" compile --dir res -o "$TMP/res.zip"
"$BT/aapt2" link -I "$PLATFORM" -o "$TMP/base.apk" --manifest AndroidManifest.xml -A assets "$TMP/res.zip"
javac -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$BT/core-lambda-stubs.jar:$PLATFORM" -d "$TMP/classes" src/net/sky/fish/*.java
jar cf "$TMP/code.jar" -C "$TMP/classes" .
"$BT/d8" --release --min-api 26 --lib "$PLATFORM" --output "$TMP/dex" "$TMP/code.jar"
(cd "$TMP/dex"; zip -jq "$TMP/base.apk" classes*.dex)
(cd jni && zip -q -0 "$TMP/base.apk" lib/arm64-v8a/libfish.so)
"$BT/zipalign" -f -P 16 4 "$TMP/base.apk" "$TMP/aligned.apk"
apk="$OUT/BigFish-1.3.0.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias bigfish --ks-pass env:BIGFISH_STOREPASS --key-pass env:BIGFISH_STOREPASS --v4-signing-enabled false --out "$apk" "$TMP/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$apk"
"$BT/zipalign" -c -P 16 4 "$apk"
"$BT/aapt2" dump badging "$apk" | grep -E '^(package:|minSdkVersion|targetSdkVersion|uses-permission|application-label:|launchable-activity:)'
