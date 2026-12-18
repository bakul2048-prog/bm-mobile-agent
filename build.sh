#!/bin/bash
set -e
export JAVA_HOME=$HOME/workspace/android-tooling/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$HOME/Android/Sdk/build-tools/34.0.0:$PATH
PROJ=$HOME/workspace/bm-mobile-agent
ANDROID_JAR=$HOME/Android/Sdk/platforms/android-34/android.jar

if [ ! -f "$PROJ/debug.keystore" ]; then
  keytool -genkeypair -keystore "$PROJ/debug.keystore" -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=BM Mobile Agent, O=BM Creators, C=IN"
fi

rm -rf "$PROJ/build"
mkdir -p "$PROJ/build/classes" "$PROJ/build/dex" "$PROJ/build/gen" "$PROJ/out"

aapt2 compile --dir "$PROJ/app/src/main/res" -o "$PROJ/build/compiled-res.zip"

aapt2 link -o "$PROJ/build/app-unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$PROJ/app/src/main/AndroidManifest.xml" \
  -R "$PROJ/build/compiled-res.zip" \
  --auto-add-overlay \
  --version-code 1 --version-name 1.0 \
  --java "$PROJ/build/gen"

find "$PROJ/app/src/main/java" "$PROJ/build/gen" -name "*.java" > "$PROJ/build/sources.txt"
javac -encoding UTF-8 -cp "$ANDROID_JAR" -d "$PROJ/build/classes" @"$PROJ/build/sources.txt"

d8 --lib "$ANDROID_JAR" --output "$PROJ/build/dex" $(find "$PROJ/build/classes" -name "*.class")

python3 - "$PROJ/build/app-unsigned.apk" "$PROJ/build/dex/classes.dex" <<'PY'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
print("dex added")
PY

zipalign -f -p 4 "$PROJ/build/app-unsigned.apk" "$PROJ/build/app-aligned.apk"

apksigner sign --ks "$PROJ/debug.keystore" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android \
  --out "$PROJ/out/BM-Mobile-Agent.apk" "$PROJ/build/app-aligned.apk"

echo "BUILD OK"
ls -la "$PROJ/out/BM-Mobile-Agent.apk"
apksigner verify --print-certs "$PROJ/out/BM-Mobile-Agent.apk" | head -5
aapt2 dump badging "$PROJ/out/BM-Mobile-Agent.apk" | head -5
