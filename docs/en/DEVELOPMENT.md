# Developer notes

**English** | [日本語](../DEVELOPMENT.md)

## Structure

| Place | Contents |
|---|---|
| `jni/core.c` | the image engine (C): ARW decoding, star detection, alignment, stacking, display processing, FITS |
| `jni/softfp.c` | floating point and division helpers (no VFP is used) |
| `jni/crash.c` | writes `CRASH.TXT` when the native code crashes |
| `src/` | the app on the camera (Java, Android 2.3.7). `Cam` = Sony's API, `Engine` = background work, `Osd` = screen, `MainActivity` = keys and shooting, `Diag` = records of abnormal ends |
| `stubs/` | declarations of Sony's classes (to compile only, not in the APK) |
| `tools/` | setting up a Mac, finding the build tools, installing on the camera; `tools/dev` remakes generated files |
| `tests/` | see Tests |

## Build environment

| Tool | For | Version `setup_mac.sh` installs |
|---|---|---|
| JDK 17 or 21 | javac | openjdk@21 (Android Studio's own will do for building; the tests need openjdk@21) |
| Android SDK | aapt, d8, zipalign, apksigner, adb | platforms;android-34, build-tools;35.0.0, platform-tools |
| Android NDK | clang and ld.lld for ARM | 27.2.12479018 |

When they are not found, set `JAVA_HOME`, `ANDROID_HOME` and `ANDROID_NDK_HOME` (or `CLANG` and `LLD`).

On Linux, install the SDK and NDK, or build with the packages of Ubuntu 24.04 alone:

```bash
sudo apt install openjdk-21-jdk-headless aapt dalvik-exchange apksigner zipalign libandroid-23-java clang lld
./build.sh
```

Neither ndk-build nor Gradle is used. Today's NDK no longer supports Android 2.3 or armeabi (without VFP), so the engine is
compiled with clang directly and linked against a stand-in for the C library that only has the names (`jni/libcstub.c`). It
calls nine functions.

## Languages

The texts are in `assets/lang/<language code>.txt` (`key=text`, UTF-8). Copy `en.txt`, translate it and save it as, say,
`it.txt`: the language then appears under "言語 / Language" in the menu and is chosen by itself when the camera is set to it.
No Java needs changing.

* `%d` and `%s` stand for numbers and words: keep their kinds and order as in `en.txt`. `%%` is a percent sign
* A missing text is shown in English
* `tests/app.sh` checks every language for missing or unknown texts, the order of the `%` places, characters the font lacks,
  and lines that overlap or leave the screen. It writes the screens to `out/screen_menu_<language>.png` and so on
* The font is VL Gothic cut down to the characters in use. Latin letters, accented ones included, are in it. After using new
  kanji, remake it with `python3 tools/dev/assets.py` (Linux, with VL Gothic, fonttools, pillow and numpy). Chinese, Korean,
  Cyrillic and others need another font where VL Gothic lacks the characters

## Processing

1. The app takes a shot and waits for its ARW on the card (apps cannot get the live view's pixels)
2. cRAW to 14 bits → isolated hot pixels out → 4×4 binning to RGB 1060×708 → dark subtraction
3. Background and noise are measured in cells of 64 pixels; up to 80 stars are found, trails left out
4. Stars are matched from the previous frame's transform, else by triangles. Least squares for rotation and shift only
5. Stars below 35% of the reference's brightness mean cloud: rejected. The background is levelled, outliers are left out, the rest is added
6. Display: a quadratic surface is fitted to the background and subtracted (the bright side is rejected, so nebulae stay) → white
   balance → colour matrix → automatic stretch

It uses about 20 MB of memory, and falls back to 8×8 binning when there is less.

## Tests

```bash
python3 -m pip install numpy rawpy
tests/run.sh     # the engine
tests/app.sh     # the whole app on a simulated camera
```

* `tests/run.sh`: simulated ARW files with a satellite, cloud, a meridian flip, hot pixels and light pollution; alignment and
  rejection are compared with the truth, decoding with LibRaw. On Linux with `qemu-user` and `gcc-arm-linux-gnueabi`, the very
  library of the APK is run too
* `tests/check_apk.py`: whether the APK is in a form Android 2.3.7 can load (dex version, ELF segments, relocations, imports)
* `tests/app.sh`: runs the app on stand-ins for Android and Sony's API (`tests/fake`), including failed shots, a new folder, darks,
  saving and putting settings back. Screens are written to `out/screen_*.png`

GitHub Actions does all of this, from setting up to testing, on Linux, an Apple silicon Mac and an Intel Mac.

## What the real camera taught us

α7S (Android 2.3.7, four ARMv7 cores, 204 MB of memory with about 100 MB free or cached, a 24 MB Java heap per app):

* With 0.3 everything from shooting to saving worked (indoors, 1/20 s, silent shutter, APS-C area, 7 frames). Per frame: reading
  1.2–2.0 s, aligning and adding 0.3 s, drawing 1.2–1.4 s. The end of a shot is reported after about 0.1 s, its saving (once per
  shot, a name without extension) after about 1 s
* 0.4 decodes and draws a little over twice as fast on an emulator. The times on the camera are in the `frame` lines of `LOG.TXT`
* With 0.1 and 0.2 the camera itself restarted on shooting (the log stops after `shoot: shutter 0`, no picture was saved). They
  used `Camera.takePicture` with **RAW alone** and ordered the next shot without waiting for the last one to be saved. Crashes
  when an app shoots RAW alone are reported for the α6000 and α5000
  ([Recipe Lab's FAQ](https://github.com/voxivoid/recipe-lab-sony-pmca/blob/main/docs/FAQ.md),
  [BetterManual #8](https://github.com/obs1dium/BetterManual/issues/8))
* 0.3 ended the restarts. What changed: it shoots RAW+JPEG, uses `burstableTakePicture` like other camera apps, calls
  `cancelTakePicture` at once in the callback, and neither shoots again nor reads the card until the camera reports the shot as
  saved. **Which of these matters has not been established.** On the start after a restart during a shot, silent shooting and RAW
  alone are turned off

Not known yet: accuracy under the stars, time and memory with the full-frame area, long exposures, the high colour depth display, HDMI
output, heat and battery life in continuous shooting.
