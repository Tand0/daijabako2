# だいじゃばこ2

<img src="docs/jabako_icon.png" width="200" alt="宝箱型の帽子を被った女の子、じゃば娘">

Android向けの戦略シミュレーションゲームです。
2016年に公開したPC(Swing)版を、Androidに移植しています。

> **開発中です。** マップを見て、国全体や1人ずつの行動を決め、最後まで遊べます。途中でアプリを終了しても、続きから遊べます。

## どんなゲーム?

薔薇騎士団の国「バラノーラ」を率いて、個性的な国々と領土を争います。

- **方針を決めて、あとは仲間におまかせ**: ターンの始めに、どの行動をどのくらいの割合で行うかを決めます。仲間はその方針に沿って、それぞれランダムに動きます。
- **戦うだけではない**: 「たたかう」「ぼうえい」のほか、仲間を増やす内政や、友愛・要求・告げ口といった外交もあります。
- **地域の特色**: 守りの固い「砦」、お金の多い「豊かな土地」、仲間が増えやすい「都」、「はっする」(休憩)でよく回復する「森」があります。
- **同盟と裏切り**: 仲良くなった国とは同盟を結び、攻め合わなくなります。裏切ることもできますが、どの国からも嫌われます。
- **敵の強さ**: 「やさしい」「ふつう」「むずかしい」から選べます。
- **ナレーヌがご案内**: 遊び方は、ナレーション役の「ナレーヌ」が会話で教えてくれます。
- **勝敗**: 天下を統一すれば勝ち、自分の国に誰もいなくなると負けです。

### 登場する国

| 国 | 語尾 |
|---|---|
| バラノーラ(主人公の国) | ですわ |
| グンマー帝国 | ヒヒン |
| ルーピー鯖 | ですサー |
| イバラニア王国 | だっぺ |
| エクスカリバー王国 | のだ |

登場する国、人物、地名はすべて架空のものです。

## 開発状況

- [x] ゲームの進行処理の移植
- [x] 画像とアプリアイコンの作り直し
- [x] アプリ内でのデータの読み込み
- [x] シナリオを進める最小限の画面
- [x] マップ、行動選択、人物情報、各種の表、自動でターンを進めるボタン
- [x] バックグラウンド移行、途中保存

## ビルド方法

Android Studioでこのフォルダーを開くか、次のコマンドを実行します。Android SDKが必要です。

```
./gradlew :app:assembleDebug
```

対応OSはAndroid 8.0(API 26)以降です。

### 公開用ファイル(AAB)

```
./gradlew :app:bundleRelease
```

`app/build/outputs/bundle/release/app-release.aab`ができます。署名するには、プロジェクトの直下に`keystore.properties`を作り、自分の鍵を指定します。鍵とこのファイルはコミットしないでください(`.gitignore`に入れてあります)。

```
storeFile=鍵ファイルの場所(区切りは / )
storePassword=...
keyAlias=...
keyPassword=...
```

## 音楽について

音楽のファイルは、このリポジトリには入れていません。なくてもビルドでき、その場合は音楽が鳴らないだけです。
鳴らすには、次の曲をダウンロードし、`app/src/main/assets/bgm/`に下のファイル名で置いてからビルドします。

| 場面 | ファイル名 | 曲と入手先 | 元のファイル |
|---|---|---|---|
| タイトル | `title.mp3` | [Medieval: The Bard's Tale](https://opengameart.org/content/medieval-the-bards-tale) | `The_Bards_Tale.mp3` |
| 行動を決める | `turn.mp3` | [Medieval: The Old Tower Inn](https://opengameart.org/content/medieval-the-old-tower-inn) | `The_Old_Tower_Inn.mp3` |
| 移動と戦闘 | `move.mp3` | [Medieval: Battle](https://opengameart.org/content/medieval-battle) | `battle_8.mp3` |
| 勝ち | `win.mp3` | [Medieval: Rejoicing](https://opengameart.org/content/medieval-rejoicing) | `Rejoicing_0.mp3` |
| 負け | `lose.mp3` | [Fantasy: Lament for a Warrior's Soul](https://opengameart.org/content/fantasy-lament-for-a-warriors-soul) | `Lament_for_a_Warriors_Soul_REUPLOAD.mp3` |

ボタンの操作音(`app/src/main/res/raw/`)は自作で、ほかのソースと同じライセンスです。

上の曲はどれもRandomMind氏の作品で、ライセンスは[CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/deed.ja)です。

## 画像について

ゲーム内の画像とアプリアイコンは、画像生成AIのNovelAIで作りました。使ったプロンプトは[docs/novelai-prompts.md](docs/novelai-prompts.md)にあります。

## 旧版

PC(Swing)版は[Tand0/DaiJavaCo2](https://github.com/Tand0/DaiJavaCo2)にあります。更新は終了しています。

## ライセンス

GNU General Public License v3.0 (GPL-3.0)です。全文は[LICENSE](LICENSE)をご覧ください。

本アプリはOracle社とは関係ありません。JavaはOracleおよびその関連会社の商標です。
