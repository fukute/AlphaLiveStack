# 開発者向けメモ

[English](en/DEVELOPMENT.md) | **日本語**

## 構成

| 場所 | 内容 |
|---|---|
| `jni/core.c` | 画像エンジン（C）。ARW の解凍、星検出、位置合わせ、スタック、表示用の処理、FITS |
| `jni/softfp.c` | 浮動小数点と割り算の補助関数（VFP を使わないため） |
| `jni/crash.c` | ネイティブコードが落ちたときに `CRASH.TXT` を書く |
| `src/` | カメラ側のアプリ（Java、Android 2.3.7）。`Cam` = ソニー API、`Engine` = 裏の処理、`Osd` = 画面、`MainActivity` = 操作と撮影、`Diag` = 異常終了の記録 |
| `stubs/` | ソニーのクラスの宣言（コンパイル用。APK には入らない） |
| `tools/` | Mac の準備・ビルド環境の検出・カメラへの転送。`tools/dev` は生成済みファイルを作り直すもの |
| `tests/` | 下の「テスト」 |

## ビルド環境

| 道具 | 用途 | `setup_mac.sh` が入れる版 |
|---|---|---|
| JDK 17 か 21 | javac | openjdk@21（ビルドだけなら Android Studio 付属でも可。テストには openjdk@21 が必要） |
| Android SDK | aapt・d8・zipalign・apksigner・adb | platforms;android-34、build-tools;35.0.0、platform-tools |
| Android NDK | clang と ld.lld（ARM 用） | 27.2.12479018 |

自動で見つからないときは `JAVA_HOME`・`ANDROID_HOME`・`ANDROID_NDK_HOME`（または `CLANG` と `LLD`）を指定します。

Linux では SDK・NDK を入れるか、Ubuntu 24.04 のパッケージだけでもビルドできます：

```bash
sudo apt install openjdk-21-jdk-headless aapt dalvik-exchange apksigner zipalign libandroid-23-java clang lld
./build.sh
```

NDK の ndk-build や Gradle は使いません。いまの NDK は Android 2.3 と armeabi（VFP なし）に対応していないので、clang で
直接コンパイルし、C ライブラリは名前だけの代用品（`jni/libcstub.c`）にリンクします。使う関数は 9 個だけです。

## 画面の言語

文言は `assets/lang/<言語コード>.txt` にあります（`キー=文言`、UTF-8）。`en.txt` を写して訳し、`it.txt` のように置けば、メニューの
「言語 / Language」に加わり、カメラがその言語のときは自動で選ばれます。Java の変更は要りません。

* `%d` `%s` は数や文字が入る所で、順番と種類を `en.txt` と同じにする。`%%` は「%」
* 足りない文言は英語で出る
* `tests/app.sh` が、文言の過不足、`%` の並び、フォントにない文字、画面からのはみ出しと重なりを全言語で調べ、画面を
  `out/screen_menu_<言語>.png` などに書き出す
* フォントは、使う文字だけを抜き出した VL ゴシック。ラテン文字（アクセント付きを含む）は入っている。日本語の文言に新しい漢字を
  使ったら `python3 tools/dev/assets.py`（Linux、VL ゴシックと fonttools・pillow・numpy が必要）で作り直す。
  中国語・韓国語・キリル文字などは、VL ゴシックにない文字があれば別のフォントが必要

## 処理の流れ

1. アプリが 1 枚撮り、カードに ARW が現れるのを待つ（RAW のデータをアプリが直接受け取る方法は使っていない）
2. cRAW を 14 ビットに解凍 → 孤立したホットピクセルを除去 → 4×4 ビニングで RGB 1060×708 → ダーク減算
3. 64 画素ごとの背景とノイズを測り、星を最大 80 個検出（軌跡は除く）
4. 前の枚の変換から星を対応づけ、だめなら三角形照合。回転と平行移動だけを最小二乗で求める
5. 星の明るさが基準の 35% 未満なら雲として除外。背景の明るさを基準に合わせ、外れ値を除いて加算
6. 表示：背景に 2 次曲面を当てて引く（明るい側を除くので星雲は残る）→ ホワイトバランス → 色行列 → 自動ストレッチ → レベル。
   ストレッチ・ゲイン・レベルは 1 つの表にまとめる。スタックが変わらない間は背景と色の計算を使い回し、スライダーを動かしている間は
   縦横とも 1 画素おきに描く

メモリは約 20MB です。足りないときは 8×8 ビニングに落とします。

ライブスタックビューでは 1〜2 の代わりに次の処理をします。3 以降は同じです（画像がすでに sRGB なので色行列は使わない）。

1. `CameraSequence` のプレビュー（`Live.java`）から JPEG を受け取る。同じ画像が続けて返るので、CRC で新しいものだけを選ぶ
2. Android の機能で展開し、sRGB をリニアに直して（`jni/srgb.inc`）、約 0.9 秒分・最大 8 枚を平均したものを 1 枚として扱う
3. 加算が 4096 回になったら、それまでの重みを半分にして続ける

プレビューの設定値は機種によって違うおそれがあるので、3 通りを順に試します。値は α7 で使われている
[SonyEyeFocus](https://github.com/muzsielod/SonyEyeFocus) と、
[sony-pmca-webcontrol](https://github.com/hhb/sony-pmca-webcontrol) を参考にしました。ライブビューを開いた直後にカメラが再起動したときは、
次の起動からその設定を使いません。ライブビューを受け取っている間は撮影しません。最初の 1 枚は `LIVESTK/LIVEVIEW.JPG` に残します。

## テスト

```bash
python3 -m pip install numpy rawpy pillow qrcode
tests/run.sh     # エンジン
tests/app.sh     # アプリ全体を模擬カメラで通し運転
```

* `tests/run.sh`：衛星・雲・子午線反転・ホットピクセル・光害を入れた模擬 ARW で、位置合わせと除外を正解と比べます。解凍は
  LibRaw と比べます。Linux に `qemu-user`・`gcc-arm-linux-gnueabi` があれば、APK に入れるライブラリそのものも実行します
* `tests/check_apk.py`：できた APK が Android 2.3.7 で読める形か（dex の版、ELF のセグメント・再配置・依存）を調べます
* `tests/live_view.py`：日周運動と淡い星雲を入れた 8 ビットの模擬ライブビューで、位置合わせ・ノイズの減り方・星雲の明るさを
  正解と比べます（`run.sh` から実行）
* `tests/app.sh`：Android とソニー API の代用品（`tests/fake`）の上でアプリを動かし、撮影の失敗・フォルダの繰り上がり・ダーク・
  保存・3 つのモード・Wi-Fi（ページは実際に HTTP で取りに行く）・HDMI の抜き差し・保存した画像の表示・設定の復元まで確かめます。画面は `out/screen_*.png` に出ます

GitHub Actions では Linux・Apple silicon の Mac・Intel の Mac で、準備からビルドとテストまで毎回行います。

## 実機で分かったこと

α7S（Android 2.3.7、4 コアの ARMv7、メモリ 204MB のうち空きとキャッシュで約 100MB、アプリの Java ヒープは 24MB）：

* 0.3 で、撮影から保存まで動いた（室内、1/20 秒、サイレント撮影、APS-C の範囲、7 枚）。1 枚ごとに、読み込み 1.2〜2.0 秒・
  位置合わせと加算 0.3 秒・表示 1.2〜1.4 秒。撮影完了の通知は約 0.1 秒後、保存完了の通知（拡張子のない名前で 1 枚に 1 回）は約 1 秒後
* 0.4 では解凍と表示を、エミュレーター上で 2 倍強速くした。実機での時間は `LOG.TXT` の `frame` の行に出る
* 0.1 と 0.2 では、撮影するとカメラ本体が再起動した（記録は `shoot: shutter 0` のあとで途切れ、写真は保存されていない）。
  このとき **RAW のみ**の設定で `Camera.takePicture` を使い、保存を待たずに次の撮影を命令していた。
  α6000 と α5000 では、RAW のみでアプリから撮ると落ちるという報告がある
  （[Recipe Lab の FAQ](https://github.com/voxivoid/recipe-lab-sony-pmca/blob/main/docs/FAQ.md)、
  [BetterManual #8](https://github.com/obs1dium/BetterManual/issues/8)）
* 0.3 で再起動しなくなった。変えたのは、RAW+JPEG で撮ること、ほかの撮影アプリと同じ `burstableTakePicture` を使い、通知の中で
  すぐ `cancelTakePicture` を呼ぶこと、カメラが保存を終えたと知らせるまで次を撮らずカードも読まないこと。**どれが効いたのかは
  確かめていない**。撮影中に再起動した次の起動では、サイレント撮影と「RAW のみ」を切にする

* 0.4 以降の RAW（フルサイズの範囲、12.9MB、撮影と並行）：1 枚ごとに読み込み 3.0 秒（カードから 1.8 秒、解凍 1.2 秒）・
  位置合わせと加算 0.8 秒・表示 1.1 秒（数枚に 1 回）。約 4 秒に 1 枚なので、4 秒以上の露出なら待ちなしで続く。空きは 70MB 以上
* 0.6 で、ライブビューを 1 通り目の設定で受け取れた：640×360（カメラの横縦比が 16:9 のとき）、約 80KB。取り込みは 1 秒に 6 枚ほどで、
  受け取りと JPEG の展開に時間がかかっている。位置合わせと加算 0.1 秒、表示 0.6 秒。α7S には長秒ライブビューの API がない
  （`isSupportedSlowShutterLiveviewMode` が `NoSuchMethodError`）
* 0.6 までは白飛びした所が赤・ピンク・青・黒になった。加算のときに背景の差を足した値が 16 ビットを超えて 0 に戻っていたことと、
  ホワイトバランスの倍率の違いで G だけが先に頭打ちになっていたことが原因。0.7 で直し、`tests/live_view.py burnt` で調べる

Wi-Fi（0.8）：`Wifi.java` がソニーの `DirectManager`（カメラが親機）か、登録済みのアクセスポイントで電波を使い、`Web.java` が
`assets/web/index.html` と画像を 8080 番で配ります。画像は誰かが見ている間だけ、時間の 4 分の 1 までで作ります。配るのは画像と
`LIVESTK` の `ST*.JPG`・`ST*.FIT`・`LOG.TXT` だけで、カメラを操作する口はありません。QR コードは `Qr.java` です。接続の手順は
[PMCADemo](https://github.com/ma1co/PMCADemo) を参考にしました。名前とパスワードは `LOG.TXT` に書きません。

まだ分からないこと：Wi-Fi で実際につながるか、そのときの処理時間（`wifi`・`web` の行に出る）、HDMI をつないだときの画面（`screen` の行に出る）、追尾した星空での精度、長時間露出、高階調表示の可否、連続撮影のときの発熱と電池。
