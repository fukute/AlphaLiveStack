#!/usr/bin/env bash
# Builds AlphaLiveStack.apk on macOS (Apple silicon, Intel) or Linux. First time on a Mac: tools/setup_mac.sh
set -euo pipefail; cd "$(dirname "$0")"; . tools/env.sh
[ -n "$JAVA_HOME" ] || die "no JDK 17 or 21 found: run tools/setup_mac.sh"
if [ -n "$BUILD_TOOLS" ]; then
  [ -f "$PLATFORM_JAR" ] || die "no Android platform in $ANDROID_HOME: run tools/setup_mac.sh"
  AAPT=$BUILD_TOOLS/aapt ZIPALIGN=$BUILD_TOOLS/zipalign APKSIGNER=$BUILD_TOOLS/apksigner
  dex() { find out/classes -name '*.class' > out/classes.txt; java -cp "$BUILD_TOOLS/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 10 --lib "$PLATFORM_JAR" --output out/apk @out/classes.txt; }
elif command -v dalvik-exchange >/dev/null; then        # Debian / Ubuntu packages instead of the Android SDK
  AAPT=aapt ZIPALIGN=zipalign APKSIGNER=apksigner PLATFORM_JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
  dex() { dalvik-exchange --dex --output=out/apk/classes.dex out/classes; }
else die "no Android SDK found: run tools/setup_mac.sh (or set ANDROID_HOME)"; fi

rm -rf out/classes out/stubs out/apk; mkdir -p out/classes out/stubs out/apk/lib/armeabi
bash jni/build.sh; cp out/native/liblivestack.so out/apk/lib/armeabi/
JC="javac -encoding UTF-8 --release 8 -nowarn -Xlint:none"
$JC -cp "$PLATFORM_JAR" -d out/stubs $(find stubs -name '*.java')
$JC -cp "$PLATFORM_JAR:out/stubs" -d out/classes src/com/junkski/livestack/*.java
dex
"$AAPT" package -f -M AndroidManifest.xml -S res -A assets -I "$PLATFORM_JAR" -F out/unsigned.apk
(cd out/apk && "$AAPT" add ../unsigned.apk classes.dex lib/armeabi/liblivestack.so >/dev/null)
"$ZIPALIGN" -f 4 out/unsigned.apk out/aligned.apk
# The camera takes any self-signed key, but an update must carry the same one: keep debug.keystore (it is not in git)
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storetype PKCS12 -alias livestack -keyalg RSA -keysize 2048 \
  -validity 10000 -storepass android -keypass android -dname CN=AlphaLiveStack 2>/dev/null
"$APKSIGNER" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --min-sdk-version 10 \
  --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false --v4-signing-enabled false --out AlphaLiveStack.apk out/aligned.apk
"$APKSIGNER" verify --min-sdk-version 10 --max-sdk-version 10 AlphaLiveStack.apk
echo "OK: $PWD/AlphaLiveStack.apk"
