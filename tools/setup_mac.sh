#!/usr/bin/env bash
# Prepares a Mac (Apple silicon or Intel) for building AlphaLiveStack. Safe to run again: only what is missing is installed.
set -euo pipefail; cd "$(dirname "$0")/.."
[ "$(uname -s)" = Darwin ] || { echo "this script is for macOS; on Linux see docs/DEVELOPMENT.md" >&2; exit 1; }
. tools/env.sh
need_brew() { command -v brew >/dev/null || die "Homebrew is needed for this step: https://brew.sh"; }
echo "Mac: $(uname -m), macOS $(sw_vers -productVersion)"

if [ -z "$JAVA_HOME" ]; then need_brew; echo "== JDK 21"; brew install openjdk@21; . tools/env.sh; fi
[ -n "$JAVA_HOME" ] || die "still no JDK"
echo "JDK: $JAVA_HOME"

# an SDK of Android Studio is used as it is; otherwise Google's command line tools go into Homebrew's folder
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
MGR=
for m in "$SDK/cmdline-tools/latest/bin/sdkmanager" "$(command -v sdkmanager || true)" /opt/homebrew/bin/sdkmanager /usr/local/bin/sdkmanager; do
  if [ -n "$m" ] && [ -x "$m" ]; then MGR=$m; break; fi
done
if [ ! -d "$SDK/platforms/$SDK_PLATFORM" ] || [ ! -d "$SDK/build-tools/$SDK_BUILD_TOOLS" ] || [ ! -d "$SDK/ndk/$SDK_NDK" ] || [ ! -x "$SDK/platform-tools/adb" ]; then
  if [ -z "$MGR" ]; then need_brew; echo "== Android command line tools"; brew install --cask android-commandlinetools; MGR=$(brew --prefix)/bin/sdkmanager; fi
  echo "== Android SDK and NDK into $SDK (about 1 GB to download; Google's licences have to be accepted)"
  mkdir -p "$SDK"
  "$MGR" --sdk_root="$SDK" "platforms;$SDK_PLATFORM" "build-tools;$SDK_BUILD_TOOLS" "ndk;$SDK_NDK" platform-tools
fi
export ANDROID_HOME=$SDK; ANDROID_NDK_HOME= CLANG= LLD=; . tools/env.sh
[ -f "$PLATFORM_JAR" ] && [ -x "$CLANG" ] && [ -x "$LLD" ] || die "the SDK in $SDK is incomplete"
echo "SDK: $ANDROID_HOME"; echo "NDK: $ANDROID_NDK_HOME"
echo "Ready. Build with ./build.sh, put it on the camera with tools/install_camera.sh"
