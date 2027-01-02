#!/usr/bin/env bash
# liblivestack.so for the camera: Android 2.3 (bionic), ARMv7, soft-float. Needs a clang with ld.lld (the NDK's, or any other).
set -euo pipefail; cd "$(dirname "$0")"; . ../tools/env.sh
OUT=${1:-../out/native}; mkdir -p "$OUT/stub"
[ -x "$CLANG" ] && [ -x "$LLD" ] || die "clang and ld.lld for ARM are missing: run tools/setup_mac.sh (or install the Android NDK)"
# jni.h: the NDK's (the Java inside Android Studio comes without one), else the JDK's
NJ=; [ -z "$NDK_BIN" ] || NJ=$NDK_BIN/../sysroot/usr/include
if [ -n "$NJ" ] && [ -f "$NJ/jni.h" ]; then JNI=(-idirafter "$NJ")        # after clang's own stdint.h and stdarg.h
elif [ -f "$JAVA_HOME/include/jni.h" ]; then JNI=(-isystem "$JAVA_HOME/include" -isystem "$(dirname "$(ls "$JAVA_HOME"/include/*/jni_md.h | head -n 1)")")
else die "no jni.h found: run tools/setup_mac.sh"; fi
CF="--target=armv7a-none-linux-gnueabi -mcpu=cortex-a5 -mfloat-abi=soft -marm -std=gnu11 -O3 -fPIC -ffreestanding -mno-unaligned-access -nostdlibinc -fno-stack-protector
 -fvisibility=hidden -fno-unwind-tables -fno-asynchronous-unwind-tables -ffunction-sections -Wall -Wextra -Wno-unused-parameter -Werror=implicit-function-declaration"
$CLANG $CF -fvisibility=default -Wno-incompatible-library-redeclaration -c libcstub.c -o "$OUT/stub/libc.o"
"$LLD" -m armelf_linux_eabi -shared -soname libc.so -o "$OUT/stub/libc.so" "$OUT/stub/libc.o"
for f in core threads jpeg unjpeg jni crash softfp; do $CLANG $CF -isystem include "${JNI[@]}" -c $f.c -o "$OUT/$f.o"; done
# Android 2.3's linker knows only the old hash table, plain relocations and 4 KB pages
link() { "$LLD" -m armelf_linux_eabi -shared -soname liblivestack.so -Bsymbolic --hash-style=sysv --pack-dyn-relocs=none --no-rosegment -z norelro \
  -z max-page-size=4096 --gc-sections --no-undefined --build-id=none "$@" "$OUT/core.o" "$OUT/threads.o" "$OUT/jpeg.o" "$OUT/unjpeg.o" "$OUT/jni.o" "$OUT/crash.o" "$OUT/softfp.o" "$OUT/stub/libc.so"; }
link -s -o "$OUT/liblivestack.so"
link -o "$OUT/liblivestack.sym.so"      # the same code with names, to read the addresses in CRASH.TXT
