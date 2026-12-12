#!/bin/bash
set -e
export JAVA_HOME=$HOME/android/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
BT=$HOME/android/sdk/build-tools/34.0.0
AJ=$HOME/android/sdk/platforms/android-34/android.jar
cd /tmp/src/android
rm -rf obj gen build
mkdir -p obj gen build
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml --java gen -A assets \
  --min-sdk-version 23 --target-sdk-version 34 --version-code 22 --version-name 3.1 build/res.zip
javac -source 8 -target 8 -nowarn -encoding UTF-8 -bootclasspath $AJ -classpath $AJ -d obj \
  $(find gen java -name '*.java')
$BT/d8 --lib $AJ --min-api 23 --output build $(find obj -name '*.class')
cd build
cp base.apk app.apk
zip -q app.apk classes.dex
cd ..
$BT/zipalign -f -p 4 build/app.apk build/app-aligned.apk
KS=/downloads/wird/wird-release.jks
if [ ! -f $KS ]; then
  keytool -genkeypair -keystore $KS -alias wird -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass wirdwird -keypass wirdwird -dname "CN=Wird, O=Wird, C=EG"
fi
$BT/apksigner sign --ks $KS --ks-pass pass:wirdwird --key-pass pass:wirdwird \
  --out /downloads/wird/wird-1.0.apk build/app-aligned.apk
$BT/apksigner verify --print-certs /downloads/wird/wird-1.0.apk
ls -la /downloads/wird/wird-1.0.apk
