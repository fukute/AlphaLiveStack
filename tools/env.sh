# Finds the build tools on macOS (Apple silicon and Intel) and Linux. Sourced by the other scripts (bash 3.2 is enough).
# Anything found wrongly can be set beforehand: JAVA_HOME ANDROID_HOME ANDROID_NDK_HOME CLANG LLD
die() { echo "error: $*" >&2; exit 1; }
OS=$(uname -s)

find_java() {
  [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ] && return 0
  local j p=/opt/homebrew; [ -d /opt/homebrew/opt ] || p=/usr/local
  for j in "$p"/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home "$p"/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
           "/Applications/Android Studio.app/Contents/jbr/Contents/Home" "$HOME/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
           /usr/lib/jvm/java-21-openjdk-* /usr/lib/jvm/java-17-openjdk-*; do
    [ -x "$j/bin/javac" ] && { JAVA_HOME=$j; return 0; }
  done
  if [ "$OS" = Darwin ] && j=$(/usr/libexec/java_home -v 17+ 2>/dev/null) && [ -x "$j/bin/javac" ]; then JAVA_HOME=$j; return 0; fi
  return 1
}
find_sdk() {
  local s
  for s in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" /opt/homebrew/share/android-commandlinetools \
           /usr/local/share/android-commandlinetools "$HOME/Android/Sdk"; do
    [ -n "$s" ] && [ -d "$s/build-tools" ] && { ANDROID_HOME=$s; return 0; }
  done
  return 1
}
# the versions tools/setup_mac.sh installs and CI uses; when they are missing, whatever is there
SDK_PLATFORM=android-34 SDK_BUILD_TOOLS=35.0.0 SDK_NDK=27.2.12479018
pick() { if [ -d "$1/$2" ]; then echo "$1/$2"; else ls -d "$1"/*[0-9] 2>/dev/null | sort -V | tail -n 1 || true; fi; }

need_jdk() { [ -f "$JAVA_HOME/include/jni.h" ] || die "the tests need a full JDK (Android Studio's has no jni.h): brew install openjdk@21"; }
find_java || JAVA_HOME=
if [ -n "$JAVA_HOME" ]; then export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"; fi
BUILD_TOOLS= PLATFORM_JAR=
if find_sdk; then
  export ANDROID_HOME
  BUILD_TOOLS=$(pick "$ANDROID_HOME/build-tools" $SDK_BUILD_TOOLS)
  p=$(pick "$ANDROID_HOME/platforms" $SDK_PLATFORM); if [ -n "$p" ]; then PLATFORM_JAR=$p/android.jar; fi
  if [ -z "${ANDROID_NDK_HOME:-}" ]; then ANDROID_NDK_HOME=$(pick "$ANDROID_HOME/ndk" $SDK_NDK); fi
fi
NDK_BIN=; NDK_BIN=$(ls -d "${ANDROID_NDK_HOME:-/none}"/toolchains/llvm/prebuilt/*/bin 2>/dev/null | head -n 1) || true
if [ -z "${CLANG:-}" ]; then if [ -n "$NDK_BIN" ]; then CLANG=$NDK_BIN/clang; else CLANG=$(command -v clang || true); fi; fi
if [ -z "${LLD:-}" ]; then if [ -n "$NDK_BIN" ]; then LLD=$NDK_BIN/ld.lld; else LLD=$(command -v ld.lld || true); fi; fi
