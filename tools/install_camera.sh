#!/usr/bin/env bash
# Puts AlphaLiveStack.apk on the camera over USB, with Sony-PMCA-RE run from source (native on Apple silicon and Intel).
#   tools/install_camera.sh            install AlphaLiveStack.apk
#   tools/install_camera.sh tweak      install OpenMemories: Tweak (Wi-Fi and adb, for tools/camera_debug.sh wifi)
#   tools/install_camera.sh info       show the camera that is connected
#   tools/install_camera.sh setup      only prepare the tool
# macOS lets only root take a camera away from its own photo import, so on a Mac sudo asks for your password.
# SUDO=0 never uses sudo, SUDO=1 always does (Linux without a udev rule).
set -euo pipefail; cd "$(dirname "$0")/.."
PMCA_COMMIT=a82f5baaa8e9c3d9f28f94699e860fb2e48cc8e0
T=out/pmca; PY=${PYTHON:-python3}
command -v git >/dev/null || { echo "git is needed" >&2; exit 1; }
if [ "$(uname -s)" = Darwin ]; then
  command -v brew >/dev/null || { echo "Homebrew is needed for libusb: https://brew.sh" >&2; exit 1; }
  brew list libusb >/dev/null 2>&1 || brew install libusb
  LIB=$(brew --prefix)/lib
else LIB=; fi
if [ ! -f $T/.ready ]; then
  rm -rf $T; git init -q $T; git -C $T fetch -q --depth 1 https://github.com/ma1co/Sony-PMCA-RE $PMCA_COMMIT; git -C $T checkout -q FETCH_HEAD
  "$PY" -m venv $T/.venv
  grep -v pyinstaller $T/requirements.txt > $T/req.txt        # only needed to package their GUI
  $T/.venv/bin/python -m pip install -q --disable-pip-version-check -r $T/req.txt
  touch $T/.ready
fi
run() { env PYTHONDONTWRITEBYTECODE=1 ${LIB:+DYLD_FALLBACK_LIBRARY_PATH="$LIB:/usr/local/lib:/usr/lib"} "$PWD/$T/.venv/bin/python" -W ignore "$@"; }
usb() {
  local root=${SUDO:-}; if [ -z "$root" ]; then if [ "$(uname -s)" = Darwin ]; then root=1; else root=0; fi; fi
  if [ "$(uname -s)" = Darwin ]; then killall ptpcamerad 2>/dev/null || true; fi    # Photos / Image Capture's helper
  if [ "$root" = 1 ] && [ "$(id -u)" != 0 ]; then
    echo "sudo: the password of this Mac / PC is needed to open the USB device"
    sudo env PYTHONDONTWRITEBYTECODE=1 ${LIB:+DYLD_FALLBACK_LIBRARY_PATH="$LIB:/usr/local/lib:/usr/lib"} "$PWD/$T/.venv/bin/python" -W ignore "$@"
  else run "$@"; fi
}
run -c 'import usb.backend.libusb1 as b, sys; sys.exit(0 if b.get_backend() else "libusb was not found")'
case ${1:-install} in
  setup) run $T/pmca-console.py -h >/dev/null; echo "Ready: connect the camera and run tools/install_camera.sh" ;;
  info) usb $T/pmca-console.py info ;;
  tweak) usb $T/pmca-console.py install -a com.github.ma1co.openmemories.tweak ;;
  install)
    [ -f AlphaLiveStack.apk ] || { echo "no AlphaLiveStack.apk: run ./build.sh first" >&2; exit 1; }
    usb $T/pmca-console.py install -f AlphaLiveStack.apk ;;
  *) echo "usage: $0 [install|tweak|info|setup]" >&2; exit 2 ;;
esac
