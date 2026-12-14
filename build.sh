#!/bin/bash
# Build manual Kaleido VPN: aapt2 + javac + d8 + zipalign + apksigner (tanpa gradle)
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$HOME/Android/Sdk/build-tools/34.0.0"
ANDROID_JAR="$HOME/Android/Sdk/platforms/android-34/android.jar"
mkdir -p out/classes out/dex

# keystore (sekali buat; password di kaleido-vpn.pass mode 600)
if [ ! -f kaleido-vpn.keystore ]; then
  head -c 24 /dev/urandom | base64 | tr -d '\n' > kaleido-vpn.pass
  chmod 600 kaleido-vpn.pass
  keytool -genkeypair -keystore kaleido-vpn.keystore -alias kaleido \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Kaleido VPN, O=Kaleido, C=ID" \
    -storepass "$(cat kaleido-vpn.pass)" -keypass "$(cat kaleido-vpn.pass)"
fi

OUT_APK="out/kaleido-vpn-1.1.apk"

"$BT/aapt2" compile --dir res -o out/compiled-res.zip
"$BT/aapt2" link -o out/unsigned.apk -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 30 \
  out/compiled-res.zip

javac -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" -d out/classes \
  src/id/nyanpo/kaleidovpn/*.java

"$BT/d8" --lib "$ANDROID_JAR" --min-api 29 --output out/dex \
  out/classes/id/nyanpo/kaleidovpn/*.class

cp out/unsigned.apk out/with-dex.apk
(cd out/dex && zip -q ../with-dex.apk classes.dex)

"$BT/zipalign" -f 4 out/with-dex.apk out/aligned.apk
"$BT/apksigner" sign --ks kaleido-vpn.keystore \
  --ks-pass "pass:$(cat kaleido-vpn.pass)" \
  --key-pass "pass:$(cat kaleido-vpn.pass)" \
  --out "$OUT_APK" out/aligned.apk

echo "OK: $OUT_APK"
