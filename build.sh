#!/bin/bash
set -e
export JAVA_HOME=$(ls -d ~/sdk/jdk-17*); export PATH=$JAVA_HOME/bin:$PATH
SDK=~/sdk; BT=$SDK/build-tools/34.0.0; AJ=$SDK/platforms/android-34/android.jar
cd ~/f1nowbar; rm -rf out; mkdir -p out/{res,gen,cls}
$BT/aapt2 compile --dir res -o out/res
$BT/aapt2 link -o out/base.apk -I $AJ --manifest AndroidManifest.xml --java out/gen --min-sdk-version 26 --target-sdk-version 34 out/res/*.flat
javac -source 8 -target 8 -Xlint:-options -cp $AJ -d out/cls $(find src out/gen -name '*.java')
$BT/d8 --min-api 26 --lib $AJ --output out $(find out/cls -name '*.class')
cp out/base.apk out/unsigned.apk; (cd out && zip -q unsigned.apk classes.dex)
$BT/zipalign -f 4 out/unsigned.apk out/aligned.apk
[ -f ~/f1nowbar/test.keystore ] || keytool -genkeypair -keystore ~/f1nowbar/test.keystore -storepass f1nowbar-test -keypass f1nowbar-test -alias t -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=F1 Now Bar test"
$BT/apksigner sign --ks ~/f1nowbar/test.keystore --ks-pass pass:f1nowbar-test --key-pass pass:f1nowbar-test --out out/f1-now-bar-test.apk out/aligned.apk
$BT/apksigner verify --verbose out/f1-now-bar-test.apk | head -5
$BT/aapt2 dump badging out/f1-now-bar-test.apk | head -8
ls -l out/f1-now-bar-test.apk
