#!/bin/bash
#
# Builds a debug-signed Headlamp Theme APK with no Gradle — just the Android
# build-tools. Override any of the env vars below if your toolchain lives
# elsewhere.
#
#   JAVA_HOME            path to a JDK (17 works; 11+ should be fine)
#   ANDROID_SDK_ROOT     path to the Android SDK
#   BUILD_TOOLS_VERSION  build-tools version to use (default 34.0.0)
#   PLATFORM_VERSION     compile SDK platform, e.g. android-34
#
set -e

JAVA_HOME="${JAVA_HOME:-$(/usr/libexec/java_home 2>/dev/null || true)}"
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-34.0.0}"
PLATFORM_VERSION="${PLATFORM_VERSION:-android-34}"

[ -n "$JAVA_HOME" ] && PATH="$JAVA_HOME/bin:$PATH"

PROJ="$(cd "$(dirname "$0")" && pwd)"
BT="$ANDROID_SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION"
AJAR="$ANDROID_SDK_ROOT/platforms/$PLATFORM_VERSION/android.jar"
OUT="$PROJ/out"

for f in "$BT/aapt2" "$BT/d8" "$BT/zipalign" "$BT/apksigner" "$AJAR"; do
    [ -e "$f" ] || { echo "Missing: $f
Set ANDROID_SDK_ROOT / BUILD_TOOLS_VERSION / PLATFORM_VERSION to match your SDK."; exit 1; }
done

rm -rf "$OUT"; mkdir -p "$OUT/classes"

echo "== javac =="
javac -source 8 -target 8 -bootclasspath "$AJAR" -d "$OUT/classes" \
    $(find "$PROJ/src" -name '*.java')

echo "== d8 -> classes.dex =="
"$BT/d8" --lib "$AJAR" --min-api 21 --output "$OUT" \
    $(find "$OUT/classes" -name '*.class')

echo "== aapt2 link (manifest only, no resources) =="
"$BT/aapt2" link -o "$OUT/base.apk" -I "$AJAR" \
    --manifest "$PROJ/AndroidManifest.xml" \
    --min-sdk-version 21 --target-sdk-version 27

echo "== add classes.dex =="
( cd "$OUT" && zip -j -X base.apk classes.dex >/dev/null )

echo "== zipalign =="
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "== debug keystore + sign =="
KS="$PROJ/debug.keystore"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
        -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" \
        -keyalg RSA -keysize 2048 -validity 10000 >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --out "$OUT/HeadlampTheme.apk" "$OUT/aligned.apk"

echo "== done =="
ls -la "$OUT/HeadlampTheme.apk"
