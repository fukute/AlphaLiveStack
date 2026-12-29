#!/usr/bin/env bash
# Puts AlphaLiveStack.apk on the camera over USB, with Sony-PMCA-RE run from source (native on Apple silicon and Intel).
#   tools/install_camera.sh            install AlphaLiveStack.apk
#   tools/install_camera.sh info       show the camera that is connected
#   tools/install_camera.sh setup      only prepare the tool
# SUDO=1 runs it as root, when macOS refuses access to the USB device.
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
run() { ${SUDO:+sudo} env ${LIB:+DYLD_FALLBACK_LIBRARY_PATH="$LIB:/usr/local/lib:/usr/lib"} "$PWD/$T/.venv/bin/python" -W ignore "$@"; }
run -c 'import usb.backend.libusb1 as b, sys; sys.exit(0 if b.get_backend() else "libusb was not found")'
case ${1:-install} in
  setup) run $T/pmca-console.py -h >/dev/null; echo "Ready: connect the camera and run tools/install_camera.sh" ;;
  info) run $T/pmca-console.py info ;;
  install)
    [ -f AlphaLiveStack.apk ] || { echo "no AlphaLiveStack.apk: run ./build.sh first" >&2; exit 1; }
    # macOS opens cameras for Photos / Image Capture; that has to let go of the USB interface
    if [ "$(uname -s)" = Darwin ]; then killall ptpcamerad 2>/dev/null || true; fi
    run $T/pmca-console.py install -f AlphaLiveStack.apk ;;
  *) echo "usage: $0 [install|info|setup]" >&2; exit 2 ;;
esac
