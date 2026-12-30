package com.github.tand0.daijabako2.util;

import java.util.Set;
import java.util.TreeSet;

import org.w3c.dom.Element;
/**
 * 地域情報
 * @author 安藤
 *
 */
public class EventLocation extends Event {
	/**
	 * イベントコンストラクタ
	 * @param element XMLのエレメント
	 * @param sameNameChek 同じ名前をチェックする用です
	 */
	public EventLocation(Element element,Set<String> sameNameChek) {
		super(element,sameNameChek);
		String kind = element.getAttribute("kind");
		this.kind = kind.equals("") ? KIND.NONE : KIND.valueOf(kind);
	}
	
	/**
	 * getter x
	 * @return x
	 */
	public int getX() {
		return x;
	}
	/**
	 * setter x
	 * @param x x
	 */
	public void setX(int x) {
		this.x = x;
	}
	/**
	 * getter y
	 * @return y
	 */
	public int getY() {
		return y;
	}
	/**
	 * setter y
	 * @param y y
	 */
	public void setY(int y) {
		this.y = y;
	}
	
	/**
	 * 地域情報のリスト
	 * @return 地域情報
	 */
	public Set<EventLocation> getLocationSet() {
		return locationList;
	}
	/**
	 * ロケーションの距離を返す 
	 * @param target 相手ロケーション
	 * @return 距離
	 */
	public int getRange(EventLocation target) {
		return (int)Math.sqrt(
				   (this.getX() - target.getX()) * (this.getX() - target.getX())
				+  (this.getY() - target.getY()) * (this.getY() - target.getY()));
	}
	/**
	 * ロケーションを接続する 
	 * @param target 接続先ロケーション
	 */
	public void addLocation(EventLocation target) {
		if (target == this) {
			return;
		}
		locationList.add(target);
	}

	/**
	 * 治安の所得
	 * @return 治安
	 */
	public int getTecnic() {
		return tecnic;
	}

	/**
	 * 治安の設定
	 * @param tecnic 治安
	 */
	public void setTecnic(int tecnic) {
		this.tecnic = tecnic;
		if (this.tecnic < 0) {
			this.tecnic = 0;
		} else if (100 < this.tecnic) {
			this.tecnic = 100;
		}
	}
	
	/** 地域の特色 */
	public enum KIND {
		/** なし */
		NONE,
		/** 砦。持ち主の国の人が受けるダメージが半分になる */
		FORT,
		/** 豊かな土地。ターンごとのお金が多い */
		RICH,
		/** 都。仲間を増やすために必要な治安が低い */
		CITY,
		/** 森。休憩での回復が多い */
		FOREST
	}
	
	/**
	 * 地域の特色の取得
	 * @return 特色
	 */
	public KIND getKind() {
		return kind;
	}
	
	/** 地域の特色 */
	private final KIND kind;
	
	/** x */
	protected int x;
	
	/** y */
	protected int y;
	
	/** ロケーション情報 */
	protected final Set<EventLocation> locationList = new TreeSet<EventLocation>();

	/** 治安 */
	protected int tecnic;
}

