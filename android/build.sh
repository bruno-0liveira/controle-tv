#!/usr/bin/env bash
# Compila e assina o APK sem Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requer: JDK 17 e Android SDK com platform android-34 e build-tools 34.0.0.
# Variáveis: JAVA_HOME, ANDROID_SDK_ROOT (ou ANDROID_HOME).
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/workspace/toolchains/android-sdk}}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="../controle-tv-bruno.apk"
BUILD="build"

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$ANDROID_JAR"; do
  [ -e "$f" ] || { echo "Falta: $f (instale platform android-34 e build-tools 34.0.0)"; exit 1; }
done
command -v javac >/dev/null || { echo "Falta javac (JDK 17)"; exit 1; }
command -v keytool >/dev/null || { echo "Falta keytool (JDK 17)"; exit 1; }

rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "== aapt2 compile/link =="
"$BT/aapt2" compile --dir res -o "$BUILD/res.zip"
"$BT/aapt2" link -o "$BUILD/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java "$BUILD/gen" \
  "$BUILD/res.zip"

echo "== javac =="
find src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac --release 11 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8 =="
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "== empacota classes.dex =="
cp "$BUILD/unsigned.apk" "$BUILD/with-dex.apk"
(cd "$BUILD/dex" && zip -q ../with-dex.apk classes.dex)

echo "== zipalign + assinatura (debug) =="
"$BT/zipalign" -f 4 "$BUILD/with-dex.apk" "$BUILD/aligned.apk"
KEYSTORE="debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=ControleTVBruno,C=BR" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$BUILD/aligned.apk"
"$BT/apksigner" verify "$OUT"
rm -f "$OUT.idsig"
echo "APK pronto: $OUT ($(stat -c%s "$OUT") bytes)"
