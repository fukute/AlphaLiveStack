#!/usr/bin/env bash
# liblivestack.so for the camera: Android 2.3 (bionic), ARMv7, soft-float. Needs a clang with ld.lld (the NDK's, or any other).
set -euo pipefail; cd "$(dirname "$0")"; . ../tools/env.sh
OUT=${1:-../out/native}; mkdir -p "$OUT/stub"
[ -x "$CLANG" ] && [ -x "$LLD" ] || die "clang and ld.lld for ARM are missing: run tools/setup_mac.sh (or install the Android NDK)"
JH=$JAVA_HOME/include; [ -f "$JH/jni.h" ] || die "no jni.h in $JH (a JDK is needed, not only a JRE)"
JM=$(dirname "$(ls "$JH"/*/jni_md.h | head -n 1)")
CF="--target=armv7a-none-linux-gnueabi -mcpu=cortex-a5 -mfloat-abi=soft -marm -std=gnu11 -O3 -fPIC -ffreestanding -nostdlibinc -fno-stack-protector
 -fvisibility=hidden -fno-unwind-tables -fno-asynchronous-unwind-tables -ffunction-sections -Wall -Wextra -Wno-unused-parameter -Werror=implicit-function-declaration"
$CLANG $CF -fvisibility=default -Wno-incompatible-library-redeclaration -c libcstub.c -o "$OUT/stub/libc.o"
"$LLD" -m armelf_linux_eabi -shared -soname libc.so -o "$OUT/stub/libc.so" "$OUT/stub/libc.o"
for f in core jni softfp; do $CLANG $CF -isystem include -isystem "$JH" -isystem "$JM" -c $f.c -o "$OUT/$f.o"; done
# Android 2.3's linker knows only the old hash table, plain relocations and 4 KB pages
"$LLD" -m armelf_linux_eabi -shared -soname liblivestack.so -Bsymbolic --hash-style=sysv --pack-dyn-relocs=none --no-rosegment -z norelro \
  -z max-page-size=4096 --gc-sections --no-undefined --build-id=none -s -o "$OUT/liblivestack.so" "$OUT/core.o" "$OUT/jni.o" "$OUT/softfp.o" "$OUT/stub/libc.so"
