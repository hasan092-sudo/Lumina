#!/usr/bin/env bash
# Lumina build: compile -> tests (manual runner; VM blocks Gradle test sockets)
# -> release APK -> sign v1+v2+v3 -> verify. Sole APK in ~/workspace/your_files.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/toolchain/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/workspace/toolchain/android-sdk}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$PWD/.gradle-home}"
export GRADLE_OPTS="-Xmx1400m"
export PATH="$JAVA_HOME/bin:$PATH"
GRADLE="${GRADLE:-$HOME/workspace/toolchain/gradle-8.9/bin/gradle}"
BT="$ANDROID_HOME/build-tools/35.0.0"
echo "== compile + assemble debug + release =="
"$GRADLE" :app:assembleDebug :app:assembleRelease :app:compileDebugUnitTestKotlin \
  :app:packageDebugUnitTestForUnitTest :app:generateDebugUnitTestConfig \
  :app:mergeDebugResources :app:processDebugResources --no-daemon
echo "== unit + robolectric + screenshot tests =="
mkdir -p .tmp
python3 tools/run-tests.py com.shahriar.lumina.CoreTest com.shahriar.lumina.TiltAndMaskTest com.shahriar.lumina.WiggleEffectsTest com.shahriar.lumina.UiTest com.shahriar.lumina.NavTest com.shahriar.lumina.WallpaperTest com.shahriar.lumina.OneUiTest
KEYDIR="$HOME/.lumina-keys"; KEYSTORE="$KEYDIR/lumina-release.keystore"
mkdir -p "$KEYDIR"; chmod 700 "$KEYDIR"
if [ ! -f "$KEYSTORE" ]; then
  openssl rand -base64 32 | tr -d '\n' > "$KEYDIR/keystore-password.txt"
  chmod 600 "$KEYDIR/keystore-password.txt"
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -storepass "$(cat "$KEYDIR/keystore-password.txt")" \
    -keypass "$(cat "$KEYDIR/keystore-password.txt")" \
    -alias lumina -keyalg RSA -keysize 4096 -validity 10950 \
    -dname "CN=Lumina,O=Shahriar Hasan,C=BD"
  chmod 600 "$KEYSTORE"
fi
UNSIGNED=$(ls app/build/outputs/apk/release/*unsigned*.apk)
"$BT/zipalign" -P 16 -f 4 "$UNSIGNED" /tmp/lumina-aligned.apk
"$BT/zipalign" -c -P 16 4 /tmp/lumina-aligned.apk
mkdir -p "$HOME/workspace/your_files"
rm -f "$HOME/workspace/your_files"/Lumina-*.apk
"$BT/apksigner" sign --ks "$KEYSTORE" \
  --ks-pass "pass:$(cat "$KEYDIR/keystore-password.txt")" \
  --key-pass "pass:$(cat "$KEYDIR/keystore-password.txt")" \
  --min-sdk-version 21 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$HOME/workspace/your_files/Lumina-2.4.0.apk" /tmp/lumina-aligned.apk
VERIFY_OUT=$("$BT/apksigner" verify --verbose --min-sdk-version 21 \
  "$HOME/workspace/your_files/Lumina-2.4.0.apk" 2>/dev/null)
echo "$VERIFY_OUT"
for scheme in v1 v2 v3; do
  echo "$VERIFY_OUT" | grep -q "Verified using $scheme scheme.*: true" || {
    echo "SIGNING GATE FAILED: $scheme scheme not verified"; exit 1; }
done
echo "SIGNING GATE OK: v1+v2+v3 all verified"
"$BT/aapt" dump badging "$HOME/workspace/your_files/Lumina-2.4.0.apk"
"$BT/aapt" dump permissions "$HOME/workspace/your_files/Lumina-2.4.0.apk"
ls -lh "$HOME/workspace/your_files/Lumina-2.4.0.apk"
sha256sum "$HOME/workspace/your_files/Lumina-2.4.0.apk"
