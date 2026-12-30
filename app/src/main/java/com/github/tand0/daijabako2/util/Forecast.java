package com.github.tand0.daijabako2.util;

import java.util.Arrays;

/**
 * 1人の行動の結果の予想。作ったあとは変わらない。
 * ほかの人が先に動くと、実際の結果は変わることがある
 */
public final class Forecast {
	/** 行動ごとの、治安の増減の最小。並びはSelectionData.DATAと同じ */
	private final int[] tecnicMin;
	
	/** 行動ごとの、治安の増減の最大 */
	private final int[] tecnicMax;
	
	/** 行動ごとの、お金の増減の最小 */
	private final int[] moneyMin;
	
	/** 行動ごとの、お金の増減の最大 */
	private final int[] moneyMax;
	
	/** 「ふえる」で仲間が増えるか */
	public final boolean canGrow;
	
	/** 攻撃する相手の名前。いなければnull */
	public final String foeName;
	
	/** 攻撃する相手のHP */
	public final int foeHp;
	
	/** 与えるダメージの最小 */
	public final int damageMin;
	
	/** 与えるダメージの最大 */
	public final int damageMax;
	
	/** 砦に守られているか */
	public final boolean guarded;
	
	/** 領土にできる地域の名前。できなければnull */
	public final String capture;
	
	/** 裏切る同盟国の名前。裏切らなければnull */
	public final String betrayed;
	
	/** 外交のあとの、国ごとの自国への友好度。並びは国の番号と同じ。外交でなければnull */
	private final int[] likes;
	
	Forecast(int[] tecnicMin,int[] tecnicMax,int[] moneyMin,int[] moneyMax,boolean canGrow,EventPerson foe,int[] damage,
			boolean guarded,String capture,String betrayed,int[] likes) {
		this.tecnicMin = tecnicMin;
		this.tecnicMax = tecnicMax;
		this.moneyMin = moneyMin;
		this.moneyMax = moneyMax;
		this.canGrow = canGrow;
		this.foeName = foe == null ? null : foe.getTitle();
		this.foeHp = foe == null ? 0 : foe.getHp();
		this.damageMin = damage[0];
		this.damageMax = damage[1];
		this.guarded = guarded;
		this.capture = capture;
		this.betrayed = betrayed;
		this.likes = likes;
	}
	
	/**
	 * 治安の増減の最小
	 * @param selection 行動内容
	 * @return 増減
	 */
	public int getTecnicMin(SelectionData selection) {
		return tecnicMin[Arrays.asList(SelectionData.DATA).indexOf(selection)];
	}
	
	/**
	 * 治安の増減の最大
	 * @param selection 行動内容
	 * @return 増減
	 */
	public int getTecnicMax(SelectionData selection) {
		return tecnicMax[Arrays.asList(SelectionData.DATA).indexOf(selection)];
	}
	
	/**
	 * お金の増減の最小
	 * @param selection 行動内容
	 * @return 増減
	 */
	public int getMoneyMin(SelectionData selection) {
		return moneyMin[Arrays.asList(SelectionData.DATA).indexOf(selection)];
	}
	
	/**
	 * お金の増減の最大
	 * @param selection 行動内容
	 * @return 増減
	 */
	public int getMoneyMax(SelectionData selection) {
		return moneyMax[Arrays.asList(SelectionData.DATA).indexOf(selection)];
	}
	
	/**
	 * 外交のあとの、自国への友好度
	 * @param contryNumber 相手の国の番号
	 * @return 友好度
	 */
	public int getLike(int contryNumber) {
		return likes[contryNumber];
	}
}
