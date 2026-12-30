package com.github.tand0.daijabako2.util;

import java.util.Random;
import java.util.Set;

import org.w3c.dom.Element;

/**
 * 人データ
 * @author 安藤
 *
 */
public class EventPerson extends Event {
	/**
	 * イベントコンストラクタ
	 * @param element XMLのエレメント
	 * @param sameNameChek 同じ名前をチェックする用です
	 */
	public EventPerson(Element element,Set<String> sameNameChek) {
		super(element,sameNameChek);
		mp = 100;
		location = null;
		toLocation = null;
		
		if (element == null) {
			hp = -1;
			str = 0;
			wanderer = false;
			gobi = "";
		} else {
			String priorityString = element.getAttribute("priority");
			if ((priorityString != null) && priorityString.equals("0")) {
				hp = 100;
			} else {
				hp = -1;
			}
			String img = element.getAttribute("img");
			if ((img == null) || (img.length() <= 0)) {
				this.iconName = null; // 汎用の顔アイコンを使う
			} else {
				this.iconName = img;
			}
			gobi = element.getAttribute("gobi");
			wanderer = element.getAttribute("wanderer").equals("true");
			String strString = element.getAttribute("str");
			if ((strString != null) && (!strString.equals(""))) {
				str = Integer.parseInt(strString);
			} else {
				str = ((new Random()).nextInt(5));
			}
		}
	}

	/**
	 * ロケーションの取得
	 * @return ロケーション
	 */
	public EventLocation getLocation() {
		return location;
	}

	/**
	 * この人は生きているか？
	 * @return 生きているときtrue
	 */
	public boolean isAlive() {
		return 0 < hp;
	}
	/**
	 * ロケーションの設定
	 * @param location ロケーション
	 */
	public void setLocation(EventLocation location) {
		this.location = location;
	}
	
	/**
	 * 移動先のロケーションの取得
	 * @return 移動先ロケーション
	 */
	public EventLocation getToLocation() {
		return toLocation;
	}

	/** 移動先ロケーションの設定
	 * @param toLocation 移動先ロケーション
	 */
	public void setToLocation(EventLocation toLocation) {
		this.toLocation = toLocation;
	}
	
	/**
	 * HPの取得
	 * @return HP
	 */
	public int getHp() {
		return hp;
	}

	/**
	 * HPの設定
	 * @param hp HP
	 */
	public void setHp(int hp) {
		if (100 < hp) {
			hp = 100;
		}
		this.hp = hp;
	}

	/**
	 * MPの取得
	 * @return MP
	 */
	public int getMp() {
		return mp;
	}

	/**
	 * MPの設定
	 * @param mp MP
	 */
	public void setMp(int mp) {
		if (100 < mp) {
			mp = 100;
		}
		this.mp = mp;
	}
	
	/**
	 * 行動によるMPの増減。STRによる補正を含む
	 * @param selection 行動内容
	 * @return MPの増加量
	 */
	public int getMpChange(SelectionData selection) {
		return Math.min(str, 5) + selection.mp;
	}
	
	/** 行動に足りないもの */
	public enum Shortage {
		/** 足りている */
		NONE,
		/** MPが足りない */
		MP,
		/** いる地域の治安が足りない */
		TECNIC
	}
	
	/**
	 * 行動に足りないものを調べる。足りないときは、行動の代わりに休憩する
	 * @param selection 行動内容
	 * @return 足りないもの
	 */
	public Shortage getShortage(SelectionData selection) {
		if (!hasEnoughMp(selection)) {
			return Shortage.MP;
		}
		if ((selection.signature == SelectionData.SG.AD) && (location != null)
				&& (location.getTecnic() < getNeedTecnic())) {
			return Shortage.TECNIC;
		}
		return Shortage.NONE;
	}
	
	/**
	 * 仲間を増やすために必要な治安。強い人ほど低くてよい
	 * @return 治安
	 */
	public int getNeedTecnic() {
		int need = 80 - str + 1;
		return (location != null) && (location.getKind() == EventLocation.KIND.CITY) ? need - 20 : need;
	}
	
	/**
	 * 行動するためのMPがあるか？
	 * MPが増える行動は、MPがなくても実行できる
	 * @param selection 行動内容
	 * @return 行動できるならtrue
	 */
	public boolean hasEnoughMp(SelectionData selection) {
		int change = getMpChange(selection);
		return (0 < mp + change) || (0 <= change);
	}
	
	/**
	 * 所属国の設定
	 * @param contry 所属国
	 */
	public void setContry(EventContry contry) {
		this.contry = contry;
	}
	/**
	 * 所属国の取得
	 * @return 所属国
	 */
	public EventContry getContry() {
		return this.contry;
	}
	
	/**
	 * icon nameの設定
	 * @param iconName icon name
	 */
	public void setIconName(String iconName) {
		this.iconName = iconName;
	}
	
	/**
	 * icon nameの取得
	 * @return icon name
	 */
	public String getIconName() {
		return this.iconName;
	}
	
	/**
	 * 行動内容の取得
	 * @return 行動内容
	 */
	public SelectionData getSelection() {
		return this.selection;
	}
	
	/**
	 * 行動内容の設定
	 * @param selection 行動内容
	 */
	public void setSelection(SelectionData selection) {
		this.selection = selection;
	}
	
	/**
	 * STRの取得。高いほどつおい
	 * @return STR
	 */
	public int getStr() {
		return this.str;
	}
	
	/**
	 * どの国の仲間にもなれる人か？
	 * @return なれるならtrue
	 */
	public boolean isWanderer() {
		return wanderer;
	}
	
	/**
	 * 仲間になったあとのイベントが起きるターンの取得
	 * @return ターン番号
	 */
	public int getEventTurn() {
		return eventTurn;
	}
	
	/**
	 * 仲間になったあとのイベントが起きるターンの設定
	 * @param eventTurn ターン番号
	 */
	void setEventTurn(int eventTurn) {
		this.eventTurn = eventTurn;
	}
	
	/**
	 * 外交の相手の国の取得
	 * @return 国。おまかせのときはnull
	 */
	public EventContry getToContry() {
		return toContry;
	}
	
	/**
	 * 外交の相手の国の設定
	 * @param toContry 国。おまかせのときはnull
	 */
	void setToContry(EventContry toContry) {
		this.toContry = toContry;
	}
	
	/**
	 * STRの設定
	 * @param str STR
	 */
	void setStr(int str) {
		this.str = str;
	}
	
	/**
	 * 語尾の取得。
	 * 個人の語尾がないときは所属国の語尾を返す
	 * @return 語尾
	 */
	public String getGobi() {
		if ((gobi == null) || gobi.equals("")) {
			return (contry == null) ? "" : contry.getGobi();
		}
		return gobi;
	}
	
	/** 個人の語尾(ないときは空文字) */
	private final String gobi;
	
	/** 現在地*/
	private EventLocation location;
	
	/** 所属国 */
	private EventContry contry;
	
	/** HP */
	private int hp;
	
	/** MP */
	private int mp;
	
	/** STR */
	private int str;
	
	/** アイコン(assetsからの相対パス) */
	private String iconName;
	
	/** 行動内容 */
	private SelectionData selection;
	
	/** 移動先 */
	private EventLocation toLocation;
	
	/** どの国の仲間にもなれる人か？ */
	private final boolean wanderer;
	
	/** 仲間になったあとのイベントが起きるターン */
	private int eventTurn;
	
	/** 外交の相手の国。おまかせのときはnull */
	private EventContry toContry;
}

