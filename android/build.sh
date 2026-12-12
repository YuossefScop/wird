#!/bin/bash
set -e
export JAVA_HOME="${JAVA_HOME:-$HOME/android/jdk-17.0.21.1+2}"
export PATH=$JAVA_HOME/bin:$PATH
BT="${ANDROID_BUILD_TOOLS:-$HOME/android/sdk/build-tools/34.0.0}"
AJ="${ANDROID_JAR:-$HOME/android/sdk/platforms/android-34/android.jar}"
cd "$(dirname "$0")"
rm -rf obj gen build
mkdir -p obj gen build
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml --java gen -A assets \
  --min-sdk-version 23 --target-sdk-version 34 --version-code 19 --version-name 2.8 build/res.zip
javac -source 8 -target 8 -nowarn -encoding UTF-8 -bootclasspath $AJ -classpath $AJ -d obj \
  $(find gen java -name '*.java')
$BT/d8 --lib $AJ --min-api 23 --output build $(find obj -name '*.class')
cd build
cp base.apk app.apk
zip -q app.apk classes.dex
cd ..
$BT/zipalign -f -p 4 build/app.apk build/app-aligned.apk
KS="${WIRD_KEYSTORE:?set WIRD_KEYSTORE to your keystore path}"
if [ ! -f "$KS" ]; then
  echo "keystore not found: $KS"
  exit 1
fi
$BT/apksigner sign --ks "$KS" --ks-pass env:WIRD_KS_PASS --key-pass env:WIRD_KS_PASS \
  --out /downloads/wird/wird-1.0.apk build/app-aligned.apk
$BT/apksigner verify --print-certs "${OUT_APK:-wird.apk}"
ls -la "${OUT_APK:-wird.apk}"
