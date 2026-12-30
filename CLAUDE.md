# DaiJabako2(だいじゃばこ2)

- 常に日本語で応答する。
- Swing製の戦略シミュレーションゲームをAndroidに移植中。最終目標はGoogle Play Consoleへの投稿。
- ライセンスはGPLv3。ブランチは分けず`master`で作業する。
- Android側はJava、minSdk 26 / targetSdk 37、パッケージ名`com.github.tand0.daijabako2`。
- ソースはUTF-8。ロジック(`com.github.tand0.daijabako2.util`)と`data.xml`の改行はCRLF。

## 移植元
Swing版の全ソースは、旧リポジトリの履歴(プロジェクトの外の`../DaiJavaCo2-old.git`)のコミット`dd9ff13`にある。旧画像を含むので、この履歴は新リポジトリに取り込まない。
例: `git --git-dir=../DaiJavaCo2-old.git show dd9ff13:src/main/java/jp/ne/ruru/park/ando/diejavaco2/State.java`

## 済み
- UTF-8化、Androidプロジェクトへの移行、`State`以外のロジックと`data.xml`の配置
- 「お隣の国」を「グンマー帝国」に、「ユキグニア」を「イバラニア王国」に変更。この2国は`rival`で、友好度が低い状態から始まる

## 残作業(この順)
1. (済)`State.java`を移植する。画面側の窓口は`GameView`、マップサイズとミニイベント画像名の定数は`GameConst`。
2. (済)`XMLData`は`InputStream`を受け取る。アプリでは`GameData.load(context)`で`assets/xml/data.xml`を読み、`new State(view, data)`に渡す。データはゲーム中に書き換わるので、新しいゲームごとに読み直す。
3. (済)最小限の画面でシナリオを進められる。`GameViewModel`がゲームを別スレッドで動かし(`GameView`の実装もここ)、画面の内容を`Screen`として`MainActivity`に渡す。
4. (済)マップ、行動選択、人物情報、各種の表、自動でターンを進めるボタンを移植した。マップは`MapView`で、`MapData`(ゲームの状態の写し)を描く。画面からゲームの状態を直接読み書きせず、写しと`State`の`action`などを使う。自分のターンだけ開ける画面は`TurnSheet`を継承する。行動選択は`OrderSheet`(写しは`OrderData`)、人物情報は`PeopleSheet`(一覧)と`PersonSheet`(1人、写しは`PersonData`)、各種の表は`TablesSheet`(写しは`TableData`)。
5. (済)裏に回ると`State.setPaused`で進行を止め、途中経過を保存する。中身は`State.save`/`restore`、ファイルは`SaveFile`(端末内だけ。バックアップ対象外)。`State`などに状態を足したら、保存と読み込みにも足して`GameViewModel.SAVE_VERSION`を増やす。`data.xml`の国、人、地域、シナリオの名前や並びが変わると、古い保存は使われない。

`State.run()`は無限ループなので、UIスレッドとは別のスレッドで動かす。

## マップ
- 地域は`data.xml`の39か所から、新しいゲームごとに`GameConst.LOCATION_COUNT`(20)か所を選ぶ(`State.createMap`)。
- 地形は`MapTerrain`が多角形(ボロノイ図)で作る。地域のある場所は必ず陸にする。
- 各地域の「治安」は、プログラムの中では`tecnic`/`technic`(旧名は技術力)。
- マップを見ながら使う画面(一覧、仲間、人物)は`MapSheet`を継承する。マップに重ならない位置に出て、開いたままマップを操作できる。

## イベント
- 台詞は`data.xml`の`sinario`に書く。条件(`if`)の種類は`State.isMatch`にある。
- `milestone="true"`は国の節目のイベント。誰かの行動のあとに調べ、国ごとに1回だけ起きる。5か国とも同じ種類をそろえ、国ごとの口調で書く。
- 台詞の`%a`は話す人、`%b`は語尾、`%e`は関係する国の名前になる。
- `wanderer="true"`の人(じゃば娘)は、どの国の仲間にもなる。

## 敵の思考と同盟
- 自分で動かさない国の行動は`Brain`が決める。行動に点数を付け、一番高いものを選ぶ。`State.LEVEL`(難しさ)は、こうして考える人の割合。残りの人は国の割合に従ってくじ引きで決める。
- 「おに」(`LEVEL.ONI`)は、自動対戦で調整した点数(`Brain.ONI_SCORES`)を使い、さらに`Lookahead`が別の`State`で数ターン先まで試し打ちして手を選ぶ。`State`の計算式や行動の値を変えたら、点数の調整もやり直すとよい。勝率だけで選ぶと、仲間を増やしすぎて決着しなくなるので、5国とも「おに」のときの長さも測る。プレイヤーがそのターンに選んだ行動は見ない。
- 難しさは「最初から」を選んだときだけ`MainActivity.chooseLevel`で選ぶ。
- 同盟は`EventContry.getAlly`。結ぶ、終わる、裏切る条件は`State`の`makeAlly`、`checkAlly`、`breakAlly`。
- 最後の1か所に追い込まれた国からは、10ターン目以降、ターンごとに1人去る(`State.leaveCornered`)。
- 地域の特色は`data.xml`の`location`の`kind`。種類は`EventLocation.KIND`で、並びは`strings.xml`の`kinds`、`kind_marks`と同じ。
- 「ぼうえい」「にげる」では、敵(同盟国以外の国の人)がいる地域に入れない。「ぼうえい」では自国の地域にしか移動できない(`XMLData.canEnter`)。
- 画面に出す行動の予想は`State.getForecast`。戦闘などの計算式を変えたら、予想も合わせる。

## スタッフロール
- 領土を持つ国が1つだけになって終わると(`State.getUnifier`)、`CreditsView`が流れる。文は英語で、`res/values/credits.xml`に書く。ライブラリや曲を変えたら、ここも直す。
- 最後まで流れてから押すと、保存を消してタイトルに戻る(`GameViewModel.finishCredits`)。

## 音楽
- 曲のファイルは公開リポジトリに入れない。`app/src/main/assets/bgm/`(`.gitignore`済み)に置く。曲名と入手先は`README.md`。
- 鳴らすのは`Bgm`。場面に合う曲は`GameViewModel`の`chooseMusic`が選ぶ。ファイルがなければ鳴らさない。

## 操作音
- ボタンは`game.sounds.onClick`で登録し、決定は`OK`、取り消しや閉じるは`CANCEL`の音にする。音は自作の`res/raw/click_*.wav`。
- ログが1行増えると`Sounds.playLine`が小さい音を鳴らす。ほかの音の直後は鳴らさない。

## 画像
- 旧画像は使わない。特に旧「なるみや」(現「ナレーヌ」)の画像(`nal.png`、`nal.jpg`)はGPL対象外なので入れない。
- (済)NovelAIで全画像とアプリアイコンを作り直し、`app/src/main/assets/img/`に置いた。プロンプトは`docs/novelai-prompts.md`。
- `data.xml`の`img`属性と`GameConst`の画像名は`assets`からの相対パス。
- `img`のない人物の顔は、`GameData.load`が`img/common/`からランダムに割り当てる。
