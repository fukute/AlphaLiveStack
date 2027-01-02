#!/usr/bin/env bash
# Runs the whole app (keys, shooting loop, files, engine, screens) on a desktop JVM against the stand-ins in tests/fake.
set -euo pipefail; cd "$(dirname "$0")/.."; . tools/env.sh; need_jdk
PY=${PYTHON:-python3}; rm -rf out/fake out/fakecls out/card out/host; mkdir -p out/fakecls out/card out/host
[ -f out/sim/truth.npy ] || "$PY" tests/make_arw.py out/sim 16
[ -f out/sim/livejpg/039.JPG ] || "$PY" tests/live_view.py make out/sim/livejpg 40
[ -f out/sim/even/low.ARW ] || "$PY" tests/even.py make out/sim/even
"$PY" tests/fake/gen.py out/fake; mkdir -p out/fake/com/sony/scalar/sysutil; cp stubs/com/sony/scalar/sysutil/*.java out/fake/com/sony/scalar/sysutil/
JM=$(dirname "$(ls "$JAVA_HOME"/include/*/jni_md.h | head -n 1)"); EXT=so; [ "$OS" = Darwin ] && EXT=dylib
${CC:-cc} -O2 -shared -fPIC -w -I"$JAVA_HOME/include" -I"$JM" jni/core.c jni/threads.c jni/jpeg.c jni/unjpeg.c jni/jni.c jni/crash.c -o out/host/liblivestack.$EXT
javac -nowarn -encoding UTF-8 -Xlint:none -d out/fakecls $(find out/fake src -name '*.java')
# every text the code asks for must exist
for k in $(grep -ohE 'Text\.get\([^)]*' src/com/junkski/livestack/*.java | grep -oE '"[a-z]+(\.[a-z0-9]+)*"' | tr -d '"' | sort -u) $(grep -ohE '"wifi\.[a-z0-9]+"' src/com/junkski/livestack/*.java | tr -d '"') $(grep -ohE '\{\{[a-z]+\.[a-z]+\}\}' assets/web/index.html | tr -d '{}'); do grep -qE "^$k=" assets/lang/en.txt || die "assets/lang/en.txt lacks $k"; done
mkdir -p out/bin; for p in logcat dmesg; do printf '#!/bin/sh\necho %s "$@"\n' $p > out/bin/$p; chmod +x out/bin/$p; done      # what Diag asks the camera
CARD=; [ "$OS" = Darwin ] || { ${CC:-cc} -O1 -w -shared -fPIC tests/card.c -o out/host/card.so -ldl; CARD=$PWD/out/host/card.so; }
PATH="$PWD/out/bin:$PATH" LD_PRELOAD="${LD_PRELOAD:-}${CARD:+ $CARD}" java -Duser.language=ja -Djava.awt.headless=true -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Djava.library.path=out/host -Dcard=out/card -Dsim=out/sim -cp out/fakecls com.junkski.livestack.Run
"$PY" tests/qr_check.py
"$PY" tests/film_check.py out/card/LIVESTK/TL*.MOV out/card/mend/TL*.MOV
