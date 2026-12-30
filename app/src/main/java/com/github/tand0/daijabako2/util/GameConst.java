package com.github.tand0.daijabako2.util;

/**
 * ロジックと画面で共通に使う定数
 * @author 安藤
 *
 */
public final class GameConst {

	/** マップの幅(地域の座標の範囲) */
	public static final int WINDOW_MAP_X = 220;

	/** マップの高さ(地域の座標の範囲) */
	public static final int WINDOW_MAP_Y = 145;

	/** マップに置く地域の数。data.xmlの地域から、ゲームごとにランダムに選ぶ */
	public static final int LOCATION_COUNT = 20;

	/** ゲームデータ(assetsからの相対パス) */
	public static final String DATA_XML = "xml/data.xml";

	/** 背景／通常 */
	public static final String BACK_NORMAL = "img/dai2.webp";

	/** 背景／移動フェーズ */
	public static final String BACK_MOVE = "img/dai3.webp";

	/** マップの絵(自動生成の地形の代わりに表示できる) */
	public static final String MAP_PICTURE = "img/map2.webp";

	/** 汎用の顔が入ったフォルダー */
	public static final String COMMON_FACES = "img/common";

	/** ナレーヌの立ち絵 */
	public static final String NARRATOR = "img/nal.webp";

	/** ミニイベント／死んだ */
	public static final String EVENT_DEAD = "img/dead.webp";

	/** ミニイベント／攻撃 */
	public static final String EVENT_ATTACK = "img/attack.webp";

	/** ミニイベント／奪取 */
	public static final String EVENT_GET = "img/get.webp";

	/** ミニイベント／選挙 */
	public static final String EVENT_VOTE = "img/vote.webp";

	/** ミニイベント／復活 */
	public static final String EVENT_CREATE = "img/create.webp";

	/** コンストラクタ(生成しない) */
	private GameConst() {
	}
}
