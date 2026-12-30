#!/usr/bin/env bash
set -euo pipefail
SDK="$ANDROID_HOME"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
if [[ ! -x "$BT/aapt2" || ! -f "$JAR" ]]; then
  sdkmanager "build-tools;35.0.0" "platforms;android-35"
fi
mkdir -p build/{classes,gen,dex}
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/base.apk build/res.zip
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes src/*.java build/gen/il/simplebt/R.java
jar cf build/code.jar -C build/classes .
"$BT/d8" --lib "$JAR" --min-api 28 --output build/dex build/code.jar
zip -j -q build/base.apk build/dex/classes*.dex
"$BT/zipalign" -f 4 build/base.apk build/SimpleBluetooth-unsigned.apk
"$BT/aapt2" dump badging build/SimpleBluetooth-unsigned.apk
sha256sum build/SimpleBluetooth-unsigned.apk
