#!/usr/bin/env bash
# Gets the app's records off the camera, to see why it stopped.
#   tools/camera_debug.sh card             copy them from the memory card: in a card reader, or the camera connected with
#                                          "USB Connection: Mass Storage"
#   tools/camera_debug.sh sample           the same, and the newest RAW file and results: to check the processing on real data
#   tools/camera_debug.sh wifi 192.168.x.x watch the camera's own log live while the app runs, until Ctrl-C. Needs
#                                          OpenMemories: Tweak on the camera (tools/install_camera.sh tweak), with
#                                          Developer > Enable Wifi and Enable ADB ticked; it shows the address
# Everything goes to out/camera/<date>/, the newest also to out/camera/latest/
set -euo pipefail; cd "$(dirname "$0")/.."; . tools/env.sh
D=out/camera/$(date +%Y%m%d-%H%M%S)
finish() {
  rm -rf out/camera/latest; mkdir -p out/camera/latest; cp "$D"/* out/camera/latest/ 2>/dev/null || true
  # addresses in CRASH.TXT -> places in the source, as long as this is the build that is on the camera
  if [ -f "$D/CRASH.TXT" ] && [ -f out/native/liblivestack.sym.so ]; then cp out/native/liblivestack.sym.so out/camera/latest/; fi
  echo; echo "== end of LOG.TXT"; tail -n 25 "$D/LOG.TXT" 2>/dev/null || echo "(no LOG.TXT)"
  if [ -f "$D/LOGCAT-LIVE.TXT" ]; then echo "== the last the camera said"; tail -n 40 "$D/LOGCAT-LIVE.TXT"; fi
  if [ -f "$D/CRASH.TXT" ]; then echo "== CRASH.TXT"; cat "$D/CRASH.TXT"; fi
  echo; echo "saved in $PWD/out/camera/latest:"; ls out/camera/latest
}
case ${1:-} in
  card|sample)
    FOUND=
    for v in ${CAMERA_VOLUMES:-/Volumes/* /media/"${USER:-}"/* /run/media/"${USER:-}"/*}; do if [ -d "$v/LIVESTK" ]; then FOUND=$v; fi; done
    [ -n "$FOUND" ] || die "no card with a LIVESTK folder is mounted. Put the card in a reader, or set the camera to USB Connection: Mass Storage and connect it"
    mkdir -p "$D"; cp "$FOUND"/LIVESTK/*.TXT "$D"/; cp "$FOUND"/LIVESTK/LIVEVIEW.JPG "$D"/ 2>/dev/null || true; echo "card: $FOUND"
    if [ "$1" = sample ]; then
      for f in "$(ls "$FOUND"/DCIM/*/*.ARW 2>/dev/null | tail -n 1)" "$(ls "$FOUND"/LIVESTK/*.FIT 2>/dev/null | tail -n 1)" "$(ls "$FOUND"/LIVESTK/*.JPG 2>/dev/null | tail -n 1)"; do
        if [ -n "$f" ]; then cp "$f" "$D"/; echo "copied $(basename "$f")"; fi; done
    fi
    finish ;;
  wifi)
    IP=${2:-}; [ -n "$IP" ] || die "usage: $0 wifi <address shown in OpenMemories: Tweak>"
    ADB=$(command -v adb || true); if [ -z "$ADB" ] && [ -n "${ANDROID_HOME:-}" ]; then ADB=$ANDROID_HOME/platform-tools/adb; fi
    [ -n "$ADB" ] && [ -x "$ADB" ] || die "adb was not found: run tools/setup_mac.sh"
    S=$IP; case $S in *:*) ;; *) S=$S:5555 ;; esac
    "$ADB" connect "$S"; "$ADB" -s "$S" wait-for-device; mkdir -p "$D"
    "$ADB" -s "$S" shell 'cat /proc/meminfo; cat /proc/cpuinfo; cat /sys/module/lowmemorykiller/parameters/*; ps' > "$D/SYSTEM.TXT" 2>&1 || true
    echo "Now start Live Stack on the camera and let it fail. Ctrl-C here when it has."
    trap 'true' INT
    "$ADB" -s "$S" logcat -v threadtime | tee "$D/LOGCAT-LIVE.TXT" | grep --line-buffered -iE 'livestack|junkski|AndroidRuntime|DEBUG|ActivityManager|lowmem|FATAL|signal|CameraEx' || true
    trap - INT
    for f in LOG CRASH LOGCAT DMESG CLOSED1 CLOSED2; do "$ADB" -s "$S" pull /mnt/sdcard/LIVESTK/$f.TXT "$D/" >/dev/null 2>&1 || true; done
    "$ADB" -s "$S" shell dmesg > "$D/DMESG-LIVE.TXT" 2>&1 || true
    finish ;;
  *) sed -n '2,9s/^# \{0,1\}//p' "$0"; exit 2 ;;
esac
