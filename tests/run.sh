#!/usr/bin/env bash
# Engine tests. Everywhere: the engine compiled for this computer, with sanitizers. On Linux with qemu-user and
# gcc-arm-linux-gnueabi: also the very library that goes into the APK. Python: numpy, rawpy
set -euo pipefail; cd "$(dirname "$0")/.."; . tools/env.sh; need_jdk
PY=${PYTHON:-python3}; mkdir -p out; CCH=${CC:-cc}
JM=$(dirname "$(ls "$JAVA_HOME"/include/*/jni_md.h | head -n 1)"); I="-I$JAVA_HOME/include -I$JM"
echo "== soft-float helpers"; $CCH -O2 -w tests/softfp_test.c -o out/softfp_test; out/softfp_test
echo "== quick arithmetic"; $CCH -O2 -w tests/parts_test.c jni/jpeg.c jni/unjpeg.c jni/threads.c jni/crash.c -o out/parts_test -lpthread; out/parts_test
[ -f out/sim/truth.npy ] || { echo "== simulated ARW files"; "$PY" tests/make_arw.py out/sim 16; }
SAN="-fsanitize=undefined,address"
$CCH -O2 -w -g -shared -fPIC $SAN $I jni/core.c jni/threads.c jni/jpeg.c jni/unjpeg.c jni/jni.c jni/crash.c -o out/host.so
$CCH -w -g $SAN $I tests/harness.c -o out/harness.host -ldl
expect() { "$PY" tests/expect.py "$@"; }
for m in "0 4" "1 4" "0 8" "0 2"; do echo "== this computer: fast read, bin = $m"; out/harness.host "$PWD/out/host.so" out/sim 16 $m > out/log.txt; expect out/log.txt; done
live() { "$PY" tests/live_view.py check "$1"; }
[ -f out/sim/live/063.rgba ] || "$PY" tests/live_view.py make out/sim/live
echo "== this computer: live view"; out/harness.host "$PWD/out/host.so" live out/sim/live 16 4 1 > out/log.txt; live out/log.txt
out/harness.host "$PWD/out/host.so" live out/sim/live 64 1 2 > out/log.txt; grep -c "stack 0 render 0" out/log.txt | grep -qx 64 && echo "without alignment: every picture is in"
"$PY" -c "import re;n=float(re.findall(r'noise 1/([0-9.]+)',open('out/log.txt').read())[-1]);print('64 pictures: noise measured 1/%s, expected 1/8'%n);assert 6.8<n<9.2"
[ -f out/sim/focus/empty.rgba ] || "$PY" tests/focus.py make out/sim/focus
echo "== this computer: RAWs and live view in turn"; out/harness.host "$PWD/out/host.so" mix out/sim out/sim/live 6
echo "== this computer: focus"; out/harness.host "$PWD/out/host.so" focus 640 360 8 out/sim/focus/star*.rgba out/sim/focus/page*.rgba out/sim/focus/empty.rgba > out/log.txt; "$PY" tests/focus.py check out/sim/focus out/log.txt
"$PY" tests/live_view.py burnt out/sim/burnt make; out/harness.host "$PWD/out/host.so" live out/sim/burnt 4 1 2 > /dev/null; "$PY" tests/live_view.py burnt out/sim/burnt check
$CCH -O2 -w -g -shared -fPIC $SAN -DMAXFRAMES=16 $I jni/core.c jni/threads.c jni/jpeg.c jni/unjpeg.c jni/jni.c jni/crash.c -o out/host16.so       # a stack that is full goes on
out/harness.host "$PWD/out/host16.so" live out/sim/live 64 1 1 > out/log.txt; live out/log.txt
# whoever of the crew does which part: the stack, the picture and the JPEGs are the same to the last bit
same() { local w=$1 b t a; shift; for b in 8 4 2; do a=; for t in 1 3 4; do THREADS=$t BIN=$b JPEG=out/same.jpg "$@" files 5 out/same.ppm 640 480 "6 5 4 100 100 2 0 0 512 512 0 1 0 0 50 100 0 1 2" out/sim/DSC0000[1-3].ARW > /dev/null
  t=$(cat out/files.fit out/same.jpg out/same.jpg.half.jpg out/same.ppm | cksum); [ -z "$a" ] || [ "$a" = "$t" ] || die "another result with more cores, at ${b}x$b"; a=$t; done; eval "$w$b='$a'"; done; }
echo "== one core or four"; same host out/harness.host "$PWD/out/host.so"; echo "the same with one, three and four"
case $($CCH -fsanitize=thread -x c -shared -fPIC -o out/tsan.test - <<< 'int x;' 2>&1 && uname -s) in Linux)
  $CCH -O1 -w -g -shared -fPIC -fsanitize=thread $I jni/core.c jni/threads.c jni/jpeg.c jni/unjpeg.c jni/jni.c jni/crash.c -o out/tsan.so; $CCH -O1 -w -g -fsanitize=thread $I tests/harness.c -o out/harness.tsan -ldl
  JPEG=out/same.jpg setarch "$(uname -m)" -R out/harness.tsan "$PWD/out/tsan.so" files 5 out/same.ppm 640 480 "6 5 4 100 100 2 0 0 512 512 0 1 0 0 50 100 0 1 2" out/sim/DSC0000[1-3].ARW > out/log.txt 2>&1 || die "$(head -n 40 out/log.txt)"
  setarch "$(uname -m)" -R out/harness.tsan "$PWD/out/tsan.so" mix out/sim out/sim/live 1 > out/log.txt 2>&1 || die "$(head -n 40 out/log.txt)"; echo "no two of them at the same data";; esac
echo "== colour of small things"; [ -f out/sim/colour.ARW ] || "$PY" tests/colour.py make out/sim/colour.ARW
for b in 4 2; do BIN=$b JPEG=out/colour.jpg out/harness.host "$PWD/out/host.so" files 2 out/colour.ppm 0 0 "6 5 4 100 100 2 0 1 512 512 0 0 0 0 50 100 0 1 2" out/sim/colour.ARW > out/log.txt; "$PY" tests/colour.py check out/files.fit out/colour.ppm; "$PY" tests/colour.py check out/files.fit out/colour.jpg; done
echo "== a bright sky"; [ -f out/sim/tone.ARW ] || "$PY" tests/tone.py make out/sim/tone.ARW; "$PY" tests/tone.py check out/harness.host "$PWD/out/host.so" out/sim/tone.ARW
echo "== dark corners"; [ -f out/sim/even/sky.ARW ] || "$PY" tests/even.py make out/sim/even; "$PY" tests/even.py check out/harness.host "$PWD/out/host.so" out/sim/even
echo "== the JPEGs of the live view"; "$PY" tests/unjpeg.py out/harness.host "$PWD/out/host.so"
echo "== pictures given up half way, and coarse ones"; for s in "" 1; do P="6 5 4 100 100 2 0 0 512 512 0 1 0 0 50 100 0 1 2"; ${s:+env STOP=1} out/harness.host "$PWD/out/host.so" files 5 out/stop$s.ppm 640 480 "$P" out/sim/DSC0000[1-3].ARW > out/log.txt; ! grep FAIL out/log.txt || die "a picture was not given up, or not drawn"; done; cmp out/stop.ppm out/stop1.ppm; echo "the next one is as if there had been none"
echo "== a shot for a computer"; "$PY" tests/send_check.py out/sim/DSC00001.ARW out/harness.host "$PWD/out/host.so"
echo "== decoder against LibRaw"; rm -f out/bin.dat; out/harness.host "$PWD/out/host.so" out/sim 0 0 4 >/dev/null; "$PY" tests/libraw_check.py; "$PY" tests/check.py
command -v qemu-arm >/dev/null && command -v arm-linux-gnueabi-gcc >/dev/null || { echo "(no qemu-arm: the camera's library was not run)"; exit 0; }
bash jni/build.sh; arm-linux-gnueabi-gcc $I -O1 -w tests/harness.c -o out/harness.arm -ldl
arm-linux-gnueabi-gcc -O2 -w -marm -mcpu=cortex-a5 tests/parts_test.c jni/jpeg.c jni/unjpeg.c jni/threads.c jni/crash.c -o out/parts_test.arm -lpthread; qemu-arm -L /usr/arm-linux-gnueabi out/parts_test.arm
ARM="qemu-arm -L /usr/arm-linux-gnueabi -E LD_LIBRARY_PATH=$PWD/out/native/stub out/harness.arm $PWD/out/native/liblivestack.so"
echo "== the camera's library, on an emulated ARM"; $ARM out/sim 16 0 4 > out/log.txt; expect out/log.txt
$ARM live out/sim/live 16 4 1 > out/log.txt; live out/log.txt; tail -n 2 out/log.txt | head -n 1
$ARM mix out/sim out/sim/live 3
"$PY" tests/even.py check qemu "$ARM" out/sim/even
same arm $ARM; for b in 8 4 2; do eval "[ \"\$host$b\" = \"\$arm$b\" ]" || die "the camera's library gives another result than this computer's, at ${b}x$b"; done; echo "the same to the last bit as on this computer"
$ARM focus 640 360 8 out/sim/focus/star*.rgba out/sim/focus/page*.rgba out/sim/focus/empty.rgba > out/log.txt; "$PY" tests/focus.py check out/sim/focus out/log.txt | tail -n 1
rm -f out/bin.dat; $ARM out/sim 0 0 4 >/dev/null; "$PY" tests/check.py
"$PY" tests/send_check.py out/sim/DSC00001.ARW "qemu-arm -L /usr/arm-linux-gnueabi -E LD_LIBRARY_PATH=$PWD/out/native/stub out/harness.arm" "$PWD/out/native/liblivestack.so"
rm -f out/CRASH.TXT; (CRASH=out/CRASH.TXT $ARM out/sim 1 0 4 >/dev/null 2>&1) || true
grep -q "signal 0000000b phase render" out/CRASH.TXT || die "no report of a native crash"
echo "a native crash is reported: $(head -n 1 out/CRASH.TXT | tr -d '\r')"
if arm-linux-gnueabi-objdump -d out/native/liblivestack.so | grep -E '[[:space:]]v(ldr|str|mov|add|mul|push)'; then die "VFP/NEON code in the library"; fi
echo "no VFP/NEON instructions"
