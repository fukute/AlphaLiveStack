# AlphaLiveStack

[English](README.en.md) | **日本語**

ソニー α7S（ILCE-7S）の**カメラ本体の中で動く**、ライブスタック（電視観望）アプリです。撮影した RAW をカメラの中で読み、
星で位置合わせして重ね、仕上げた画像を背面モニターに出します。撮影中にパソコンやスマートフォンは要りません。

> **AI による生成について**　このリポジトリのソースコード・テスト・ドキュメントは、AI（Anthropic の Claude）が
> 生成したものです。作者は機能の指示と、実際の機材での動作確認を行います。

> **開発中です**　α7S の実機で、撮影・位置合わせ・合成・表示・保存まで動くことを確かめました（室内、1/20 秒）。星空での確認は
> これからです（[実機で分かったこと](docs/DEVELOPMENT.md#実機で分かったこと)）。

![画面（模擬データ）](docs/images/screens.png)

## 主な機能

| 機能 | 内容 |
|---|---|
| ライブスタック | 1〜30 秒の露出を続けて撮り、星で位置合わせ（平行移動・回転・子午線反転）して平均 |
| 自動除外 | 雲で暗くなった枚・位置合わせできない枚を使わない。衛星や飛行機の軌跡は画素ごとに除外 |
| 画像処理 | 光害の勾配補正、自動ストレッチ、彩度・赤・青、ノイズ低減、ホットピクセル除去、ダーク減算 |
| 表示 | 全体・等倍・2 倍、赤色の夜間表示、星の数・星像・ずれ・回転の表示 |
| 保存 | リニアの FITS（16 ビット・RGB）と JPEG。撮影は RAW+JPEG で、すべてカードに残る（1 枚約 20MB） |
| カード内 RAW の合成 | 撮影済みの ARW を合成。昼間の動作確認に |

画面は日本語・英語・ドイツ語・フランス語・スペイン語です。カメラの言語設定に合わせて切り替わり（ほかの言語なら英語）、メニューの
「言語 / Language」でも選べます。ドイツ語・フランス語・スペイン語は母語話者の確認を受けていません。直しや言語の追加は
[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md#画面の言語) を見てください。

合成画像は 4×4 画素をまとめた 1060×708 です。

## 動作環境

* カメラ：α7S（ILCE-7S）。PlayMemories Camera Apps に対応したほかの機種では試していません
* ビルド：macOS（Apple silicon・Intel）または Linux

## ビルド（macOS）

```bash
git clone https://github.com/fukute/AlphaLiveStack.git
cd AlphaLiveStack
tools/setup_mac.sh      # 初回だけ。JDK・Android SDK・NDK のうち足りないものを入れる
./build.sh              # AlphaLiveStack.apk ができる
```

`tools/setup_mac.sh` は、Android Studio の SDK（`~/Library/Android/sdk`）があればそれを使います。足りないものを入れるのに
[Homebrew](https://brew.sh) を使い、途中で Google のライセンスへの同意を求められます。Apple silicon でも Intel でも手順は同じです。

Linux や、手で用意する方法は[開発者向けメモ](docs/DEVELOPMENT.md)にあります。

## カメラに入れる

1. カメラの USB 接続を「MTP」にして Mac につなぎ、写真・イメージキャプチャを閉じます
2. `tools/install_camera.sh info` でカメラが見えることを確かめます
3. `tools/install_camera.sh` で入ります（macOS では USB を開くために管理者権限が要るので、`info` でもここでも Mac のパスワードを聞かれます）
4. カメラの MENU → アプリケーション → アプリケーション一覧 → **Live Stack**

中では [Sony-PMCA-RE](https://github.com/ma1co/Sony-PMCA-RE) を使っています（`out/pmca` に取得します）。
ファームウェアは書き換えません。消すときはカメラの「アプリ管理」から削除します。

別の Mac でビルドした APK は署名が違うので、上書きできません。先に「アプリ管理」で削除するか、最初に使った
`debug.keystore` をこのフォルダに置いてビルドします（`debug.keystore` は git に入りません）。

## 使い方

先に、望遠鏡や電子接点のないレンズではカメラの「レンズなしレリーズ」を「許可」にします。

| | ピント合わせ画面 | スタック画面 | メニュー |
|---|---|---|---|
| シャッター | スタック開始 | 停止・再開 | 閉じて開始・停止 |
| 中央 | 拡大の切替 | 全体 → 等倍 → 2 倍 | 決定 |
| 十字 | 拡大位置の移動 | 上下：明るさ、左右：黒（拡大中は移動） | 選択・変更 |
| 前ダイヤル | シャッター速度 | 明るさ | 変更 |
| 後ダイヤル | ISO | 黒レベル | 変更 |
| ホイール | ISO | 彩度 | 選択 |
| 削除 | 終了 | 停止 → 保存してピント画面へ | 閉じる |
| 再生・C1 | | FITS と JPEG で保存 | |
| Fn | 文字の表示・非表示 | 同左 | |

最初の試し方：

1. 昼間に、星を撮った ARW の入ったカードでメニューの「カード内RAWを合成」を実行します
2. 夜に、2〜5 秒・ISO 12800〜25600 から始めます
3. ダークは、シャッター速度と ISO を変えずにキャップをして「ダーク撮影」。同じ設定のとき自動で使います

保存先はカードの `LIVESTK` フォルダです。

### 途中で終了するとき

もう一度アプリを起動してから、カードの記録を Mac に取り込みます。カードリーダーか、カメラの USB 接続を
「マスストレージ」にしてつなぎます。

```bash
tools/camera_debug.sh card      # out/camera/latest に LOG.TXT・CRASH.TXT・LOGCAT.TXT などを集める
tools/camera_debug.sh sample    # 加えて、最新の RAW・FITS・JPEG を 1 枚ずつ（画像処理の確認用）
```

動かしながら見るときは Wi-Fi を使います（USB でつないでいる間はカメラのアプリは動きません）：

1. `tools/install_camera.sh tweak` で OpenMemories: Tweak を入れます
2. カメラの Tweak → Developer で Enable Wifi と Enable ADB を入れます（アドレスが出ます）。カメラのパワーセーブ開始時間は長めにします
3. `tools/camera_debug.sh wifi 192.168.x.x` を実行してから、カメラで Live Stack を動かします

メモリ不足が疑わしいときは、メニューの「解像度」を「軽量(1/2)」にするとメモリが約 1/4 で済みます。

## ドキュメント

* [開発者向けメモ](docs/DEVELOPMENT.md)（構成・処理の流れ・テスト・確認の状況）
* 英語版：[README](README.en.md)・[Developer notes](docs/en/DEVELOPMENT.md)（ドキュメントを直すときは両方を直します）

## ライセンス

[MIT License](LICENSE)。使っているほかのソフトウェアは [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) を見てください。
ソニーとは関係のない非公式のアプリです。自己責任でお使いください。
