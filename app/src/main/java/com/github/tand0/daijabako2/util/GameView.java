package com.github.tand0.daijabako2.util;

/**
 * 画面側の窓口。
 * State Threadと画面との間で処理の仲介を行います。
 * どのメソッドもState Threadから呼ばれます。
 * 画面側はUIスレッドで処理を行い、終わるまで呼び出し元を待たせてください。
 * (待たせないと、表示中にStateの内容が変わってしまいます)
 * @author 安藤
 *
 */
public interface GameView {
	/**
	 * 画面の生成。
	 * 他のメソッドより先に1度だけ呼ばれます。
	 * @param state 状態定義
	 */
	void createFrame(State state);

	/**
	 * メッセージの表示。
	 * @param type メッセージ種別
	 * @param title タイトル
	 * @param message メッセージ
	 * @param miniEvent ミニイベントのファイル名(ないときはnull)
	 * @param bigEvent でかいイベントのファイル名(ないときはnullか空文字)
	 */
	void addMessage(Message.TYPE type,String title,String message,String miniEvent,String bigEvent);

	/**
	 * 強制再表示。
	 * @param bigEvent でかいイベントが発生しているか？
	 * @param showTable テーブル情報を表示するか？
	 * @param showSelect 選択情報を表示するか？
	 */
	void showBase(boolean bigEvent,boolean showTable,boolean showSelect);

	/** テーブルを更新する */
	void updateTableValue();

	/** 地殻変動を起こす */
	void changeMap();

	/** マップ表示 */
	void showMap();
}
