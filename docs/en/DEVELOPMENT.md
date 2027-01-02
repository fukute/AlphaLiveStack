# Developer notes

**English** | [日本語](../DEVELOPMENT.md)

## Structure

| Place | Contents |
|---|---|
| `jni/core.c` | the image engine (C): ARW decoding, star detection, alignment, stacking, display processing, FITS |
| `jni/jpeg.c`, `jni/unjpeg.c` | the JPEG writer, and the reader for the live view's JPEGs |
| `jni/threads.c` | shares work among the cores |
| `jni/softfp.c` | floating point and division helpers (no VFP is used) |
| `jni/crash.c` | writes `CRASH.TXT` when the native code crashes |
| `src/` | the app on the camera (Java, Android 2.3.7). `Cam` = Sony's API, `Engine` = background work, `Osd` = screen, `MainActivity` = keys and shooting, `Movie` = films, `Indi` = the INDI device, `Diag` = records of abnormal ends |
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
calls the functions listed in `tests/check_apk.py`, and no others.

## Languages

The texts are in `assets/lang/<language code>.txt` (`key=text`, UTF-8). Copy `en.txt`, translate it and save it as, say,
`it.txt`: the language then appears under "言語 / Language" in the menu and is chosen by itself when the camera is set to it.
No Java needs changing.

* `%d` and `%s` stand for numbers and words: keep their kinds and order as in `en.txt`. `%%` is a percent sign
* A missing text is shown in English
* The keyboard for names is made of texts, too: `keys.0` is the list of names (27 of them with `|` between, up to 24 characters each, shown in three
  columns), `keys.1` to `keys.3` are characters, rows with a space between (an ideographic space, U+3000, leaves a place empty). Change them to suit the language
* `tests/app.sh` checks every language for missing or unknown texts, the order of the `%` places, characters the font lacks,
  and lines that overlap or leave the screen. It writes the screens to `out/screen_menu_<language>.png` and so on
* The font is VL Gothic cut down to the characters in use. Latin letters, accented ones included, are in it. After using new
  kanji, remake it with `python3 tools/dev/assets.py` (Linux, with VL Gothic, fonttools, pillow and numpy). Chinese, Korean,
  Cyrillic and others need another font where VL Gothic lacks the characters

## Processing

1. The app takes a shot and waits for its ARW on the card (it does not use any way of being handed RAW data directly)
2. cRAW to 14 bits → isolated hot pixels out → 2×2, 4×4 or 8×8 pixels to one of RGB, by the picture size → dark subtraction → red and blue moved onto the middle of green
3. Background and noise are measured in cells of 64 pixels; up to 80 stars are found, trails left out
4. Stars are matched from the previous frame's transform, else by triangles. Least squares for rotation and shift only
5. Stars below 35% of the reference's brightness mean cloud: rejected. The background is levelled, outliers are left out, the rest is added
6. Display: a quadratic surface is fitted to the background and subtracted (the bright side is rejected, so nebulae stay) → white
   balance → colour matrix → automatic stretch → levels. The stretch goes by the noise of now, by that of the first frame, or by what is
   between them (`P_HOLD`). How hard it stretches depends on the noise and on how much the background differs over the picture
   (the medians of the cells of 64 pixels, `spread_of`). By the noise alone it got harder with every frame, and a sky with city light or
   vignetting fell apart into white and black (until 0.13; `tests/tone.py`). Levels work on the brightness; red, green and blue get the same
   factor, and what would overflow gets paler but keeps its hue. Stretch and gain are one table, levels another. While the stack stays the same,
   background and colour are reused, and while a slider moves only every second pixel is drawn each way

How much noise has gone (`noise_step`): at 4096 places the difference of two pixels, two apart, is added up in two halves, one frame to
each in turn. What the halves do not agree on is noise, which gives that of the whole; it is compared with the noise of one frame, from
the first two. Differences of pixels are used so that flickering lamps and thin cloud do not count.

Focus assist (`ls_focus`, `Focus.java`): measures each JPEG of the live view. For stars, up to 24 bright points that stand alone are
taken; the size is the middle one of their half-flux diameters (twice the mean distance of the light from its centre). For a scene it is
the mean square of the gradients above the noise in the middle half of the picture, over its brightness.

Colour noise (0.12): a stack made on the camera (43 frames of 15 s at ISO 3200) was made again from the same RAW files. Four causes were found that no number of
frames removes.

* Within a binned pixel the middle of the red pixels and that of the blue ones lie half a pixel of the sensor to opposite sides of the green ones' (0.125 of a 4×4
  pixel). Stars get a red and a blue edge, and the Milky Way looks like grains of colour. On real stars 0.07 to 0.12 was measured. `centre` reads both
  between two blocks, where the middle is
* The colour of the dark sky came from a map of 4×4 means, in which a bright star coloured a square of 12 pixels around it. Stars are left out of the map now,
  and it is interpolated (`build_chroma`)
* At the edge of a burnt-out star only the green pixels are saturated, and binned the sum is pink. Where the green ones between them saturate, red and blue stop
  at what matches it (`toneCut`)
* Android's JPEG writer worked from 5 and 6 bits a colour and halved the resolution of colour. `jni/jpeg.c` writes 8 bits, 4:4:4, in the size and quality of libjpeg

Besides, a star takes its colour from the 3×3 pixels around, in proportion to its brightness (`P_COLOUR` 2 and up). On the same files the blotches of colour
(standard deviation of Cb and Cr) went down 2.8 times in one frame and 1.7 times in 24, with the detail in brightness unchanged. `tests/colour.py` checks the
middles and the colour around burnt-out white stars.

Films (`Movie.java`): QuickTime, Photo-JPEG. The camera's pictures are copied out of the ARW files as they are, without decoding. **The file system of the camera's card refuses to change the
length of an open file** (`ftruncate`, Java's `setLength`) with `Device or resource busy`, and 0.12 could not save a single film for it. 0.13 only ever adds at the end: an `mdat` for each
picture, and the index (`moov`) when the film is closed. A film without one, after a flat battery, gets it from `repair` at the next start. `tests/card.c` stands in for a card that refuses.

INDI (`Indi.java`): server and driver in one, with the property names of the INDI library's CCD class. A FITS file does not fit into the memory Java has, so `ls_send_*`
makes base64 while it reads the RAW file, and sends it in pieces of 48 KB. **`oneBLOB` must not have the attribute `enclen`**: clients built with the INDI library
1.9.9 then take the picture for twice as long, and KStars drops it (indiserver leaves it out as well). For ASCOM, Alpaca (HTTP) on top of the same `Body` would be the
short way.

How the stack is kept (0.13): for each pixel the means of the three colours, in sixteenths, 20 bits each in two words, and the number of frames in 16 bits. That is smaller than sums, and
showing it needs no division. What is lost when a mean moves is rounded by chance, so thousands of frames do not drift (`toward`; less than 1 of 65535 at 4096 frames). A pixel takes
16 bytes: about 51 MB at 2×2 and 14 MB at 4×4. With less memory the app goes one step coarser. Large pieces from `malloc` all begin at the same place of a page, and rows of ten of them
fought for the same lines of the small cache; each has a place of its own now (`grab`).

Four cores (0.13, `threads.c`): long work is cut into groups of rows, and whoever is free takes the next (`par`). One reads the card while the other three decode the piece before
(`load_job`).
**Sony's Android keeps an app on one of the four cores**, CPU3 (`Application process ... cpumask=0x8` in logcat). From 0.13 to 0.15 the four threads shared that one, and with the screen and the keys too: nothing
got faster, and the keys had to wait (0.15 on the camera: 4 MB of memory read in 53 ms by one and 68 ms by four). 0.16 moves the work to the other three with `sched_setaffinity` and leaves CPU3 to the screen and the
keys (`ls_threads`); `engine: 4 of 4 cores` in the log tells what was allowed. After a restart during a shot it goes back to one, unless the battery was at 10% or less, which explains it (`Diag.flatBattery`).
Besides, a picture being drawn is given up when a newer one is asked for (`ls_stop`), and while a slider moves the last background and colour map are used again.
Whoever does which part, the result is the same to the last bit (`tests/run.sh` compares one, three and four, on the PC and on ARM). A JPEG has a restart marker after each
row of blocks, so the rows are packed separately and then put in order. Besides, candidates for stars are compared in whole numbers, the decoder takes the places of its pixels from
a table, and red and blue are centred two pixels at a time. Milliseconds with one core on an emulator that runs the ARM instructions, means of frames 2 to 8 of a night sky:

| | load | align and add | display |
|---|---|---|---|
| 4×4, 0.12 → 0.13 | 84 → 53 | 93 → 21 | 92 → 73 |
| 2×2, 0.12 → 0.13 | 150 → 87 | 324 → 82 | 248 → 192 |

On the camera 0.12 took 1.1 s to decode, 1.0 s to add and 1.2 s to display at 4×4. The times of 0.13 are not known yet; the log has them in the `frame` lines.

Dark corners (0.16): nodes every 16 pixels hold a factor for each colour (4096 is 1, up to 8 times), which each row is multiplied by after decoding and dark subtraction (`even_row`).

* A flat (`ls_flat_end`): the mean of eight shots around each node, against the value that only 2% are brighter than. Each colour for itself, so the colour of the light leaves no trace. It is kept as
  `LIVESTK/FL......DAT`, named after the lens, focal length and aperture (`Names.flatTag`). Shooting (`startFlat` and `onFlat` in `MainActivity`) begins at 1/30 s and changes the speed until the bright part of green is at 25 to 70% of
  what the sensor takes
* Automatic (`even_out`): from the background of the first frame alone, in cells of 64 pixels. The sky is taken to be a slope times a curve that falls off from the middle. At each distance from the middle the value that 30% are brighter
  than counts, as trees and hills are only ever darker. The curve is a sum of r², r⁴, r⁸ and r¹⁶ with no negative parts (`fall_of`): smooth enough to pass under a nebula in the middle, and rings that do not fit count for little

Live stack view has these in place of steps 1 and 2; the rest is the same, without the colour matrix, as the pictures are sRGB already:

1. JPEGs come from the preview of `CameraSequence` (`Live.java`). The same picture is returned again and again, so a CRC picks out new ones
2. A reader of its own (`jni/unjpeg.c`, 0.16) adds the values up in linear light before they are rounded to 8 bits, and about 0.9 s of them, eight at most, are averaged into one frame. Android's took
   0.46 s for each (one a second was all there was time for) and cut off what is below black, which lifts the mean of a dark sky and buries faint light
3. After 4096 additions, what is there counts half and stacking goes on
4. The stretch has a limit (`step` in `build_lut`): the blocks of 8×8 that the rounding in the JPEGs leaves do not go away by stacking

The JPEGs are 1024×576, 4:2:2, compressed as with quality 50, 31 to 55 KB each (0.15 on the camera). 0.16 first asks once for less compression, and never again if no picture comes within 3 seconds (`way 3`).

Bodies may differ in the preview settings they take, so three sets are tried in turn. The values come from
[SonyEyeFocus](https://github.com/muzsielod/SonyEyeFocus), used on the α7, and
[sony-pmca-webcontrol](https://github.com/hhb/sony-pmca-webcontrol). A set during which the camera restarted is not used again. No
shots are taken while the live view is being read. The first picture is kept as `LIVESTK/LIVEVIEW.JPG`.

## Tests

```bash
python3 -m pip install numpy rawpy pillow qrcode
tests/run.sh     # the engine
tests/app.sh     # the whole app on a simulated camera
```

* `tests/run.sh`: simulated ARW files with a satellite, cloud, a meridian flip, hot pixels and light pollution; alignment and
  rejection are compared with the truth, decoding with LibRaw. On Linux with `qemu-user` and `gcc-arm-linux-gnueabi`, the very
  library of the APK is run too
* `tests/parts_test.c`: the tables that stand in for divisions and the sums of two pixels at a time, against the plain way (run by `run.sh`)
* `tests/check_apk.py`: whether the APK is in a form Android 2.3.7 can load (dex version, ELF segments, relocations, imports)
* `tests/live_view.py`: a simulated 8-bit live view with a drifting sky and a faint nebula; alignment, the drop in noise and the
  nebula's brightness are compared with the truth (run by `run.sh`)
* `tests/even.py`: simulated RAW files of a lens that leaves a third of the light in the corners, with a shadow of dust: flats and the automatic correction against the truth (run by `run.sh`)
* `tests/unjpeg.py`: the reader for the live view's JPEGs against Pillow, and 300 damaged files that must do no harm (run by `run.sh`)
* `tests/colour.py`: white stars in a simulated RAW file: the middles of red and blue, and the colour around burnt-out ones (run by `run.sh`)
* `tests/send_check.py`: FITS and RAW as sent to a computer, pixel by pixel against LibRaw (run by `run.sh`)
* `tests/focus.py`: simulated stars and a page, from blurred to sharp and back: the focus numbers must be best where the picture is
  sharpest (run by `run.sh`)
* `tests/app.sh`: runs the app on stand-ins for Android and Sony's API (`tests/fake`), including failed shots, a new folder, darks,
  saving, the five modes, Wi-Fi (the page is really fetched over HTTP), INDI (over a real connection), films (`tests/film_check.py` looks at them, and at some that were cut short), HDMI coming and going, the saved pictures and putting settings back. Screens are written to `out/screen_*.png`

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

* RAW since 0.4 (full-frame area, 12.9 MB, while shooting goes on), per frame: reading 3.0 s (1.8 s from the card, 1.2 s decoding),
  aligning and adding 0.8 s, drawing 1.1 s (once every few frames). That is a frame every 4 s or so: exposures of 4 s and more go on
  without waiting. More than 70 MB stay available
* With 0.6 the live view came with the first set of settings: 640×360 (the camera was set to 16:9), about 80 KB. Some 6 pictures a second
  are taken in, limited by fetching and decoding the JPEGs. Aligning and adding 0.1 s, drawing 0.6 s. The α7S has no API for a
  slow-shutter live view (`isSupportedSlowShutterLiveviewMode` is a `NoSuchMethodError`)
* Until 0.6 burnt-out parts came out red, pink, blue and black. Adding the difference in background could take a sum past 16 bits and back
  to 0, and with the white balance G ran out before R and B. Fixed in 0.7; `tests/live_view.py burnt` checks it

Wi-Fi (0.8): `Wifi.java` gets the radio going, with Sony's `DirectManager` (the camera as access point) or on a registered access point,
and `Web.java` serves `assets/web/index.html` and the picture on port 8080. Pictures are made only while somebody is looking, in at most
a quarter of the time. It gives out the picture and `ST*.JPG`, `ST*.FIT` and `LOG.TXT` of `LIVESTK`, nothing else, and has no way to operate the
camera. `Qr.java` makes the QR codes. The order of steps follows [PMCADemo](https://github.com/ma1co/PMCADemo). Name and password are not
written to `LOG.TXT`.
* The Wi-Fi of 0.8 brought the page to a phone, and its text kept up, but **the picture of the stack did not**. When a frame takes longer to
  work off than to shoot, the making of the browser's picture was put back to the end of the queue with every new frame and never had its
  turn; that is the likely cause (the simulated camera shows the same, the real one's log has not been seen). 0.9 makes it between two
  frames; `busyWeb` in `tests/app.sh` checks it. The page also gives up a download that is stuck after 20 seconds
* **Open**: once with 0.6 and once with 0.7 the app was closed through `onPause` 1.1 s after the shutter of the first shot, before the camera
  reported it as stored, and the camera had restarted by the next run. Its user had not switched it off; the photo was there. Both times the
  camera had been up for long (95 minutes, 3.7 hours); it has not happened right after a restart. When closed in the middle of a shot, 0.9.1
  writes logcat (events too) and dmesg to `CLOSED1.TXT` at once and to `CLOSED2.TXT` 3 s later, and the time since the shutter and the
  battery level to `LOG.TXT`
* Why 0.9.1 crashed (`CRASH.TXT`: address 0 in `ls_render`): started again 4 seconds after it was left, it had the `Engine` of before still
  saving, and `Native.init` of the new one freed its memory. The native side has only one state. In 0.11 a new `Engine` waits for the
  thread of the one before (`again` in `tests/app.sh`)
* High colour depth (trial) of 0.10, `Gpelibrary.changeFrameBufferPixel(ABGR8888)`, froze the screen. The app itself went on, and its
  closing is in the log. The other apps looked at also go back to RGBA4444 where they use the camera. Removed in 0.11
* After a report that 0.9 stopped when the mode was changed while shooting, the app on the simulated camera turned out to restart the preview, change settings and open the live view while the camera exposed or wrote a shot. 0.10
  tells from the shutter's and the card's events whether the camera is free (`Cam.busy()`) and holds its orders until then (`settle`,
  `liveSoon` and `shootSoon` in `MainActivity`). Closing the app in the middle of a shot also gives it up to 2.2 s to write. The simulated
  camera fails when it gets an order at such a time (`midShot` in `tests/app.sh`)
* With 0.9 and short exposures the histogram vanished while shooting and could not be used (cause not established; the screen probably goes
  dark for each shot). Besides, a new picture for a slider had to queue behind the frames that waited. 0.10 takes no short shots while it is
  open (`resting`) and also draws between frames (`attend`)

* With 0.11, 43 of 563 pictures of the sky on the card were stacked (15 s, ISO 3200; then stopped). 24 to 72 of 80 stars were matched although the field turned, and the
  noise was measured at 1/8.5 (1/6.6 from the number alone; the interpolation of the alignment probably takes some too). Per frame 2.1 s to load, 1.05 s to align and add, 0.1 s to draw.
  The histogram's key, newer pictures on the Wi-Fi page and changing modes worked as well

* In 0.11, leaving the choice of pictures quickly could end the app (found by the tests on a slow Mac, not reported from a camera). Put right in 0.12

* With 0.12, 52 pictures of the sky on the card were stacked at 4×4. Per frame 2.25 s to load (1.1 s from the card, 1.1 s to decode), 1.0 s to align and add and 1.2 s to display (once in 12 s, as more frames
  were waiting). Not one film could be saved (see Films above). INDI failed with `group failed 1008` when it was started with the Wi-Fi already on for a browser: the app connected again right after it had asked
  for the radio to go off, which takes more than half a second. 0.13 keeps the Wi-Fi that is there, waits until it is off where it has to begin anew, and tries twice more when refused (`Wifi.java`)

* With 0.13 a film (8 shots, 1920×1080) was saved and INDI got ready to be connected to. At 2×2 (2144×1424) up to 16 frames were stacked. Per frame 1.5 to 2.0 s to load, 2.4 to 2.8 s to align and add,
  2.6 to 2.8 s to display. Free memory went from 86 MB to about 35 MB, and `waits` hardly went up
* Until 0.13 there was next to nothing to see with long exposures: the camera turns its screen off while it exposes, and the next shot came about 1 s after the last one. 0.14 leaves about 4 s after each shot
  (`looks`, `looking`) and takes none while the sliders or the menu are open, whatever the exposure (`resting`). No way is known to keep the screen on during an exposure. Setup → Screen in a shot
  (`Screen.light`) tries `DisplayManager.setOSDOutput` and `controlGraphicsOutputAll`
* `onShutter 0` tells that the shutter has **opened**, 0.2 to 0.5 s after the order. For exposures of a second and longer nothing tells the end. Until 0.13 that was taken for the end of the exposure, and with 10 s the
  next shot was ordered before it. Since 0.14, what comes before 3/4 of the exposure time is ignored, and the word that the file is on the card ends the shot (`Cam.listen`). It may also be why the app was closed after 1.1 s (above)

Saved settings (0.15, `Sets.java`, `Typing.java`, and `present`, `load` and `reach` in `MainActivity`) are text in the app's `SharedPreferences`, a line for each. The app orders the shutter speed and
the aperture one step up or down at a time, so it watches the values the camera tells and goes towards the wanted one (`Cam.Ladder`, as for shots over INDI). Which order makes a value larger is seen from
the first step. When nothing moves or the value is out of reach it stops, and the screen tells what could not be set. Silent shooting and RAW alone are not in a set, as the app turns them off after a restart during a shot

0.15 on the camera (all five modes in one run, without a crash):

* Live stack, large (2144×1424, 10 s at ISO 1000, 8 frames): 1.45 s to read a file, 2.2 s to align and add it, 2.5 s to draw, 11.5 s to save. About 34 MB of memory left
* 590 files from the card (15 s at ISO 3200, a wide lens on a fixed tripod): **52 went into the stack and all the others were left out, as their stars did not fit**. The number of stars that match the first frame fell from 80 to 12
  on the way. With a wide lens the turning of the sky is not a shift and a rotation of the picture: the corners are distorted. As the app aligns now, about 13 minutes are the limit
* It took two minutes of key presses to get from 590 files to 100. Hence the digits in 0.16 (`Edit.java`)

How long keys wait and how long the screen takes to draw is in a `keys:` line after every 50 keys (0.16).

Not known yet: whether work may move to the other cores (`engine: 4 of 4 cores`), how well the exposure for flats is found, whether the live view can be had with less compression, a program connected over INDI, where the time goes at 2×2 (`frame` lines; once for each version the speed of memory and arithmetic goes into a `speed` line), whether Screen in a shot does anything
(`screen: light` lines), what the Wi-Fi costs in time (`web` lines of `LOG.TXT`), how focus assist does on the camera (whether its magnifier also
reaches the pictures an app gets: `focus` lines), the screen with HDMI connected (`screen` lines of `LOG.TXT`), accuracy with a tracking mount, long exposures,
heat and battery life in continuous shooting.
