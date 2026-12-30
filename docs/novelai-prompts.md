# NovelAI プロンプト(V5 Full、2026-12-30に全画像を生成済み)

末尾に共通で付ける(Quality Tagsの自動付加がオンなら不要): `very aesthetic, masterpiece, no text`

V5 FullにはUndesired Contentの欄がない。人物は`fully clothed`、全体は`no text`をプロンプト側に足す。

画像は`app/src/main/assets/img/`にWebPで置く(汎用の顔だけ`common/`の下)。

旧「なるみや」の絵はimg2imgや参照画像に使わない。

## ナレーヌ(旧なるみや、縦長、nal.webp)
`1girl, solo, adult woman, original character, knight, vice-captain, long blonde hair, blue eyes, white and gold armor, dark green cape, rose emblem, high collar, fully clothed, gentle smile, looking at viewer, cowboy shot, 1.5::transparent background::`

顔アイコン(nal_face.webp)はこの画像から切り抜く。

## 汎用の顔アイコン(正方形、CHA00〜14)
`1boy, solo, adult, fantasy knight, short spiky blue hair, blue eyes, red scarf, blue armor, portrait, face focus, looking at viewer, simple background`

- 00〜06: 髪と鎧を青、紫、赤、金、緑、銀、黒に変える
- 07〜10: `1girl, adult woman, witch, large witch hat, short blue hair, scarf`。帽子を赤、黄、紫、灰に変える
- 11〜14: `1girl, adult woman, knight, short bob hair`。髪をピンク、薄緑、水色、濃い紫に変える

## 固有キャラクター(正方形)
| 元画像 | 人物 | プロンプト |
|---|---|---|
| youko(旧PaintBBS0507230112_s) | 七日野ようこ | `1girl, adult woman, witch, blonde hair, blue eyes, black witch hat, grey coat, small round shield, portrait` |
| 001 | カーレ・イタシーバァ | `no humans, cute mascot character made of curry rice, 1.4::big smiling face, round eyes::, food with face, plate, chibi, kawaii, simple background` |
| 002 | ウィンター将軍 | `1boy, solo, old man, fantasy general, long white beard, bareheaded, white hair, thick white fur cloak, plain silver plate armor, snowflake brooch, snow, portrait`(軍帽や軍服は実在の徽章に似るので使わない) |
| 003 | オツ・さ〜ん | `no humans, surprised red horse mascot, exclamation mark, chibi` |
| 004 | オージ・サーマキーノ | `1boy, solo, adult, prince, long red hair, black high collar coat, buttoned up, fully clothed, black background, red glowing lines, portrait` |
| 005 | 老騎士 | `no humans, elderly brown horse, knight armor, monocle, portrait` |
| 006 | ユリグラント男爵 | `no humans, brown horse, halo, small white wings, noble clothes, portrait` |
| 007 | 視線の４８ | `no humans, cute yellow round slime mascot, 1.3::many small cartoon eyes::, simple dot eyes, smile, kawaii, chibi, flat color, simple background` |

## ミニイベント(横長)
| 用途 | プロンプト |
|---|---|
| attack | `2boys, adult, knights, sword fight, clashing swords, sparks, dynamic angle` |
| dead | `no humans, broken sword stuck in ground, torn cape, sunset, petals, melancholic` |
| get | `1boy, adult, knight, planting flag on hill, castle, triumphant, from below` |
| vote | `multiple people, fantasy town square, ballot box, raised hands, cheering` |
| create | `no humans, magic circle, pillar of light, glowing feathers, revival, night` |

## 背景とマップ(横長)
| 用途 | プロンプト |
|---|---|
| dai2 | `no humans, scenery, fantasy kingdom, castle, warm sunrise, pale orange sky` |
| dai3 | `no humans, scenery, fantasy kingdom, castle, night, dark blue sky, stars` |
| map2 | `no humans, fantasy world map, parchment, mountains, forests, rivers, sea, top-down view` |

タイトル文字はアプリ側で重ねる。「＞」「停止」などのボタンはMaterial Iconsを使う。

## じゃば娘
V5 Curated、参照画像なし。だいじゃばこの「箱」とバラノーラの「薔薇」にちなんだ、宝箱型の帽子を被っている。

### 立ち絵(縦長、docs/jabako.png、シード4205347697)
`1girl, solo, white background, vivid colors, high contrast, thick black outlines, cel shading, 1.3::close-up, portrait, big face::, medium blonde hair, short low twintails, bangs, bright sky blue eyes, blush, open mouth, smile, white lab coat, 1.3::bright sky blue hoodie::, dark blue drawstring, 1.3::wearing a small treasure chest shaped hat::, mint green box hat with gold trim and a gold lock, 1.2::one large red rose ornament on the hat::, green ribbon, hands touching hat, full hat visible, straight-on, looking at viewer, no text`

### 顔・アイコン用(正方形、docs/jabako_icon.png、シード4055308262)
`1girl, solo, white background, vivid colors, high contrast, thick black outlines, cel shading, chibi, big head, bust, head and shoulders, arms down, medium blonde hair, short low twintails, bangs, bright sky blue eyes, blush, open mouth, smile, white lab coat, 1.3::bright sky blue hoodie::, dark blue drawstring, 1.3::wearing a small treasure chest shaped hat::, mint green box hat with gold trim and a gold lock, 1.2::one large red rose ornament on the hat::, green ribbon, full hat visible, centered, straight-on, looking at viewer, no text`

顔アイコン(jabako_face.webp)はこの画像を縮小したもの。

Duke風の帽子を被った旧版(JavaCo.png)は使わない。プロジェクトにも入れない。

## アプリアイコン
`docs/jabako_icon.png`の白背景を抜いたもの。背景は`ic_launcher_background.xml`のミント色のグラデーション。Play Console用の512pxは`app/src/main/ic_launcher-playstore.png`。
