package com.github.tand0.daijabako2.util;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;


/** 動作状態を監視するクラス
 * 実質上のプログラム本体です。
 * 状態関連の管理を担当します。
 * @author 安藤
 *
 */
public class State {
	
	/** 現在の状態 */
	public enum NOW {
		
		/** 始まる前処理 */
		START_PRE(    "START_PRE"),
		
		/** 始まる処理 */
		START(        "START"),
		
		/** 始まる処理の後処理 */
		START_POST(   "START_POST"),
		
		/** マップ生成の前処理 */
		MAP_PRE(   "MAP_PRE"),
		
		/** マップ生成の後処理 */
		MAP_CREATE("MAP_CREATE"),
		
		/** 地殻変動 */
		MAP_MOVE(  "MAP_MOVE"),
		
		/** マップ生成の後処理 */
		MAP_POST(  "MAP_POST"),

		/** 国フェーズの前処理 */
		SELECT_PRE(     "SELECT_PRE"),
		
		/** 1国単位処理の前処理 */
		SELECT_CONT_PRE("SELECT_CONT_PRE"),
		
		/** 1濃く単位の処理 */
		SELECT_CONT(    "SELECT_CONT"),
		
		/** ユーザ処理の処理 */
		SELECT_CONT_WAIT_PRE( "SELECT_CONT_WAIT_PRE"),
		
		/** ユーザ処理(終了ボタンを押されるまで動かない) */
		SELECT_CONT_WAIT(     "SELECT_CONT_WAIT"),
		
		/** ユーザ処理の後処理 */
		SELECT_CONT_WAIT_POST("SELECT_CONT_WAIT_POST"),
		
		/** 1国単位処理の後処理 */
		SELECT_CONT_POST(     "SELECT_CONT_POST"),
		
		/** 選択の前処理 */
		SELECT_POST("SELECT_POST"),
		
		/** 移動の前処理 */
		MOVE_PRE(        "MOVE_PRE"),
		
		/** 個人単位移動の前処理 */
		MOVE_PERSOPN_PRE("MOVE_PERSON_PRE"),

		/** 個人単位移動 */
		MOVE_PERSON(     "MOVE_PERSON"),
		
		/** 個人単位移動の後処理 */
		MOVE_PERSON_POST("MOVE_PERSON_POST"),

		/** 移動の後処理 */
		MOVE_POST("MOVE_POST"),
		
		/** プレーヤーが死んだ */
		END_GAME_OVER("END_GAME_OVER"),
		
		/** 世界制覇が達成された */
		END_ONE("END_ONE"),
		
		/** 終了 */
		END("END");

		/**
		 * コンストラクタ 
		 * @param name 名前
		 */
		private NOW(String name) {
			this.name = name;
		}
		/** 文字情報（イベント用） */
		public final String name;
	}
	
	/** ボタン選択処理の種別 */ 
	public enum ACTION_TYPE {
		/** 停止処理 */
		IGNRE,
		
		/** 終了ボタンを押したとき */
		TURN_END,
		
		/** stopボタンを押したとき */
		EXTRNAL_TURNEND,
		
		/** autoボタンを押したとき */
		EXTRNAL_TURNSTART,
		
		/** スピードアップボタンを押したとき */
		SPEED_UP
	}

	/**
	 * コンストラクタ
	 * @param view 画面
	 * @param data 読み込み済みのゲームデータ。ゲーム中に書き換わるので使い回さないこと
	 */
	public State(GameView view,XMLData data) {
		this.view = view;
		this.d = data;
		this.allLocationList = new ArrayList<EventLocation>(data.getLocationSet());
		this.allPersonList = data.getContryList().stream()
				.flatMap(contry->contry.getPersonList().stream())
				.collect(Collectors.toList());
		this.dataId = createDataId();
		this.brain = new Brain(this,rand);
		this.targetLocationList = new ArrayList<EventLocation>();
		this.personMoveList =  new ArrayList<EventPerson>();
		this.contryMoveList = new ArrayList<EventContry>();
		this.messageList = new ArrayList<Message>();
		this.bQueue = new LinkedBlockingDeque<Runnable>();
	}
	
	/**
	 * 実処理部分。
	 * 無限ループなので、UIスレッドとは別のスレッドで動かすこと。
	 * 終わらせるときは、そのスレッドに割り込み(interrupt)をかける。
	 */
	public void run() {
		//
		// 共通状態設定
		if (!restored) {
			now = NOW.START_PRE;
			turn = 0;
		}
		turnEndFlag = false;
		skipTurnFlag = false;
		speedUpFlag = 0;
		//
	    view.createFrame(this);
		//
		// 強制描画
	    view.showBase(this.bigEvent,false,false);
		//
		// 続きから始めたときは、先に進めずに操作を待つ
		boolean waitFirst = restored;
		//
		while (true) {
			long speed = 100;
			//
			if (waitFirst) {
				waitFirst = false;
				speed = Integer.MAX_VALUE;
			} else if (!messageList.isEmpty()) {
				// イベント発生
				speed = 3000;
				startEvent();
			} else {
				//
				/// イベント以外の処理
				mainLoop();
				//
				//イベントのチェック
				findEvent();
				if (now == NOW.MOVE_PERSON_POST) {
					findMilestones();
				}
				//
				if ((now == NOW.SELECT_CONT_WAIT)
						|| (now == NOW.START)
						|| (now == NOW.END)) {
					speed = Integer.MAX_VALUE;
				}
			}
			
			// 速度の変更
			if ((200 < speed) && (now != NOW.END)) {
				if (speedUpFlag <= 0) {
					speed = Integer.MAX_VALUE;
				} else if (speedUpFlag <= 1) {
					speed = 3000;
				} else if (speedUpFlag <= 2) {
					speed = 1000;
				} else if (speedUpFlag <= 3) {
					speed = 100;
				} else if (speedUpFlag <= 4) {
					speed = 10;
				}
			}
			try {
				//
				// 待ちを入れる処理
				do {
					stay = false;
					Runnable data = paused ? bQueue.take() : bQueue.poll(speed,TimeUnit.MILLISECONDS);
					if (data != null) {
						data.run();
						if (!stay) {
							boolean showTableEtc = this.getNow() == NOW.SELECT_CONT_WAIT;
							view.showBase(this.bigEvent,showTableEtc,showTableEtc);
						}
					}
				} while (paused || stay);
			} catch (InterruptedException e) {
				return; // 画面側から終了を指示された
			}
    	}
	}
	
	/**
	 * メインループ
	 */
	public void mainLoop() {
		// その他のチェック
		switch (this.getNow()) {
		case START_PRE:
			now = NOW.START; 
			break;
		case START:
			now = NOW.START_POST; 
			break;
		case START_POST:
			now = NOW.MAP_PRE; 
			break;
		case MAP_PRE:
			now = NOW.MAP_CREATE; 
			break;
		case MAP_CREATE:
			createMap();
			timer = 0;
			now = NOW.MAP_MOVE; 
			break;
		case MAP_MOVE:
			timer++;
			view.changeMap();
			view.showBase(this.bigEvent,false,false);
			if (50 < timer) {
				now = NOW.MAP_POST;
			}
			break;
		case MAP_POST: // イベントで引っ掛ける用
			now = NOW.SELECT_PRE; 
			break;
		case SELECT_PRE:
			turn++;
			addMessage(Message.TYPE.NAL,"ナレーヌ「ターン " + turn + " 開始します」");
			this.contryMoveList.addAll(d.getContryList());
			myContry = null;
			checkAlly();
			leaveCornered();
			now = NOW.SELECT_CONT_PRE; 
			break;
		case SELECT_CONT_PRE:
			// 死人チェック
			if (!this.contryMoveList.isEmpty()) {
				myContry = this.contryMoveList.remove(rand.nextInt(this.contryMoveList.size()));
				myPerson = null;
				if (!myContry.isAlive()) {
					// 生存者がいない
					if (createSecondLife()) {
						// 復活できた
						now = NOW.SELECT_CONT;
					} else {
						// 復活できない
						now = NOW.SELECT_CONT_POST;
					}
				} else {
					now = NOW.SELECT_CONT;
				}
			} else {
				// 全ての国をチェックした
				this.now = NOW.SELECT_POST;
			}
			break;
		case SELECT_CONT:
			// ターン先頭
			view.showMap();
			if (myContry.isPc()) {
				addMessage(Message.TYPE.FRIEND,"ナレーヌ「" + myContry.getTitle() + "のターンだよ」");
			} else {
				addMessage(Message.TYPE.ENEMY,"ナレーヌ「" + myContry.getTitle() + "のターンを開始します」");
			}
			//
			// 行動処理本体
			thinkingTime();
			//
			if (myContry.isPc()) {
				now = NOW.SELECT_CONT_WAIT_PRE;
			} else {
				this.targetLocationList.clear();
				this.targetLocationList.addAll(myContry.getLocationSet());
				now = NOW.SELECT_CONT_POST;
			}
			break;
		case SELECT_CONT_WAIT_PRE:
			// 表データの更新
			view.updateTableValue();
			now = NOW.SELECT_CONT_WAIT;
			// 自動は、自分のターンが来たら止める。速さは次に自動にするときのために覚えておく
			if (skipTurnFlag) {
				skipTurnFlag = false;
				autoSpeed = speedUpFlag;
				speedUpFlag = 0;
			}
			// 前のターンで終了ボタンが連打されていても、このターンは飛ばさない
			turnEndFlag = false;
			// 状態表示
			view.showBase(this.bigEvent,true,true);
			break;
		case SELECT_CONT_WAIT:
			if (turnEndFlag || skipTurnFlag) {
				turnEndFlag = false;
				now = NOW.SELECT_CONT_WAIT_POST;
			}
			break;
		case SELECT_CONT_WAIT_POST:
			if (myContry.isPc()) {
				addMessage(Message.TYPE.FRIEND,"ナレーヌ「" + myContry.getTitle() + "のターンを終えました」");
			} else {
				addMessage(Message.TYPE.ENEMY,"ナレーヌ「" + myContry.getTitle() + "のターンが終わりました」");
			}
			this.now = NOW.SELECT_CONT_POST;
			break;
		case SELECT_CONT_POST:
			if (!simulating && this.d.getContryList().stream()
					.filter(cont->cont.isPc())
					.mapToInt(cont->cont.getLocationSet().size()).sum()
					<= 0){
				// 担当国家で支配地域が１つもない
				this.now = NOW.END_GAME_OVER;
			} else if (this.d.getContryList().stream()
					.filter(cont-> 0 < cont.getLocationSet().size())
					.mapToInt(cont->1).sum() <= 1) {
				// 残国が１つしかいないのなら世界征服終了！
				this.now = NOW.END_ONE;
			} else {
				// 国の最初に戻る
				this.now = NOW.SELECT_CONT_PRE;
			}
			break;
		case SELECT_POST:
			this.now = NOW.MOVE_PRE;
			break;
		case MOVE_PRE:
			now = NOW.MOVE_PERSOPN_PRE;
			List<EventPerson> personList = this.d.getContryList().stream()
			.flatMap(contry->contry.getPersonList().stream())
			.filter(e->e.isAlive())
			.collect(Collectors.toList());
			this.personMoveList.addAll(personList);
			//
			addMessage(Message.TYPE.NAL,"ナレーヌ「すべての国の行動方針が決定されました」");
			break;
		case MOVE_PERSOPN_PRE:
			myPerson = personMoveList.remove(rand.nextInt(personMoveList.size()));
			now = NOW.MOVE_PERSON;
			break;
		case MOVE_PERSON:
			invokePerson();
			now = NOW.MOVE_PERSON_POST;
			break;
		case MOVE_PERSON_POST:
			this.targetLocationList.clear();
			if (personMoveList.isEmpty()) {
				now = NOW.SELECT_PRE;
			} else {
				now = NOW.MOVE_PERSOPN_PRE;
			}
			break;
		case MOVE_POST:
			addMessage(Message.TYPE.NAL,"ナレーヌ「全員の行動が終わりました」");
			this.now = NOW.SELECT_PRE;
			break;
		case END_GAME_OVER:
		case END_ONE: // ここでイベントを引っ掛ける
			this.now = NOW.END;
			// 次の操作を待たずに、続けて決着の画面を出す
			// fall through
		case END:
			// 表データの更新
			view.updateTableValue();
			// 結果表示(自国にして表示)
			myContry = this.d.getContryList().stream()
					.filter(contry->contry.isPc()).findFirst().orElse(this.d.getContryList().get(0));
			view.showBase(this.bigEvent,true,false);
			break;
		default:
		}
		//
	}
	
	/**
	 * イベントメッセージを表示させる
	 */
	public void startEvent() {
		Message messageClass = messageList.remove(0);
		String message = messageClass.getMessage();
		//
		String title = "ターン" + turn;
		EventPerson selectPerson = myPerson;
		if (myPerson == null) {
			if ((myContry != null) && (!myContry.getArivePersonList().isEmpty())) {
				selectPerson = myContry.getArivePersonList().get(0);
			}
		}
		if (selectPerson != null) {
			title = title + "/" + selectPerson.getTitle();
			message = message.replace("%a",selectPerson.getTitle());
			message = message.replace("%b",selectPerson.getGobi());
			if (selectPerson.getSelection() != null) {
				title = title + "/" + selectPerson.getSelection().title;
				message = message.replace("%d",selectPerson.getSelection().title);
			}
		}
		if (myContry != null) {
			title = title + "/" + myContry.getTitle();
			message = message.replace("%b",myContry.getGobi());
			message = message.replace("%c",myContry.getTitle());
		}
		//
		this.bigEvent = (messageClass.getBigEventFileName() != null)
				&& (!messageClass.getBigEventFileName().equals(""));
		view.addMessage(
				messageClass.getType(),
				title,
				message,
				messageClass.getMiniEventFileName(),
				messageClass.getBigEventFileName());
		view.showBase(this.bigEvent,false,false);
	}
	
	/** 現状の取得
	 * @return 現状
	 */
	public State.NOW getNow() {
		return this.now;
	}
	/**
	 * マウスがクリックされた 
	 * @param type クリックされたマウスイベントの内容
	 */
	public void action(ACTION_TYPE type) {
		try {
			bQueue.put(()->{
				if (type == ACTION_TYPE.SPEED_UP) {
					// 自動のときは、止まってしまう0にはしない
					speedUpFlag = speedUpFlag < 3 ? speedUpFlag + 1: (skipTurnFlag ? 1 : 0);
				} else if (type == ACTION_TYPE.IGNRE) {
					if (!skipTurnFlag) {
						speedUpFlag = 0;
					}
				} else if (type == ACTION_TYPE.EXTRNAL_TURNSTART) {
					this.skipTurnFlag = false;
					speedUpFlag = 0;
				} else if (type == ACTION_TYPE.EXTRNAL_TURNEND) {
					this.skipTurnFlag = true;
					speedUpFlag = Math.max(speedUpFlag,autoSpeed);
				} else {
					this.turnEndFlag = true;
				}
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 進行を止める、または再開する。メッセージは進まない
	 * @param paused 止めるときtrue
	 * @param after 切り替えたあとにState Threadで行う処理
	 */
	public void setPaused(boolean paused,Runnable after) {
		try {
			bQueue.put(()->{
				this.paused = paused;
				this.stay = true;
				after.run();
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 途中経過を保存できる場面か？ State Threadから呼ぶこと。
	 * @return マップができてから決着がつくまでの間はtrue
	 */
	public boolean canSave() {
		return (0 < turn) && (now != NOW.END);
	}
	
	/**
	 * ターン番号の取得
	 * @return ターン番号
	 */
	public int getTurn() {
		return turn;
	}
	
	/**
	 * ゲームデータの構成を表す値。
	 * data.xmlの国や人などが変わると別の値になり、古い保存は読めなくなる。
	 * @return 構成を表す値
	 */
	public int getDataId() {
		return dataId;
	}
	
	private int createDataId() {
		List<String> names = new ArrayList<String>();
		for (EventContry contry : d.getContryList()) {
			names.add("contry:" + contry.getTitle());
			contry.getPersonList().forEach(person->names.add("person:" + person.getTitle()));
		}
		allLocationList.forEach(location->names.add("location:" + location.getTitle()));
		d.getSinarioList().forEach(sinario->names.add("sinario:" + sinario.getTitle()));
		for (SelectionData data : SelectionData.DATA) {
			names.add("selection:" + data.signature.name);
		}
		// 名前だけが変わった国は前の名前で計算し、前の版の保存も読めるようにする
		names.replaceAll(name->name.replace("グンマー帝国","ウマーズ公国").replace("イバラニア王国","ユキグニア"));
		return names.hashCode();
	}
	
	/**
	 * 途中経過の書き出し。State Threadから呼ぶこと。
	 * 自動と早送りは保存しない。
	 * @param out 書き出し先
	 * @throws IOException 書き出せない場合
	 */
	public void save(DataOutputStream out) throws IOException {
		writeIndexes(out,allLocationList,d.getLocationSet());
		List<EventLocation> locations = new ArrayList<EventLocation>(d.getLocationSet());
		List<EventPerson> persons = allPersonList;
		//
		for (EventLocation location : locations) {
			out.writeInt(location.getX());
			out.writeInt(location.getY());
			out.writeInt(location.getTecnic());
			writeIndexes(out,locations,location.getLocationSet());
		}
		for (EventContry contry : d.getContryList()) {
			out.writeBoolean(contry.isPc());
			out.writeInt(contry.getMoney());
			writeInts(out,contry.getLike());
			writeInts(out,contry.selectRate);
			writeIndexes(out,locations,contry.getLocationSet());
		}
		for (EventPerson person : persons) {
			out.writeInt(person.getHp());
			out.writeInt(person.getMp());
			out.writeInt(person.getStr());
			writeText(out,person.getIconName());
			out.writeInt(Arrays.asList(SelectionData.DATA).indexOf(person.getSelection()));
			out.writeInt(locations.indexOf(person.getLocation()));
			out.writeInt(locations.indexOf(person.getToLocation()));
		}
		for (EventSinario sinario : d.getSinarioList()) {
			out.writeInt(sinario.getCount());
		}
		//
		out.writeUTF(now.name());
		out.writeInt(turn);
		out.writeBoolean(bigEvent);
		out.writeInt(d.getContryList().indexOf(myContry));
		out.writeInt(persons.indexOf(myPerson));
		writeIndexes(out,locations,targetLocationList);
		writeIndexes(out,persons,personMoveList);
		writeIndexes(out,d.getContryList(),contryMoveList);
		out.writeInt(messageList.size());
		for (Message message : messageList) {
			out.writeUTF(message.getType().name());
			writeText(out,message.getMessage());
			writeText(out,message.getMiniEventFileName());
			writeText(out,message.getBigEventFileName());
		}
		for (EventPerson person : persons) {
			out.writeInt(d.getContryList().indexOf(person.getToContry()));
			out.writeInt(d.getContryList().indexOf(person.getContry()));
			out.writeInt(person.getEventTurn());
		}
		out.writeUTF(level.name());
		for (EventContry contry : d.getContryList()) {
			out.writeInt(d.getContryList().indexOf(contry.getAlly()));
			out.writeBoolean(contry.expanded);
		}
	}
	
	/**
	 * 途中経過の読み込み。run()より前に呼ぶこと。
	 * 失敗したときは中途半端な状態になっているので、このオブジェクトは使わないこと。
	 * @param in 読み込み元
	 * @param hasLevel 難しさと同盟国が書かれているか。前の版の保存にはない
	 * @throws IOException 読み込めない場合
	 */
	public void restore(DataInputStream in,boolean hasLevel) throws IOException {
		try {
			restoreAll(in,hasLevel);
		} catch (RuntimeException e) {
			throw new IOException("途中経過の内容が正しくありません",e);
		}
	}
	
	private void restoreAll(DataInputStream in,boolean hasLevel) throws IOException {
		readIndexes(in,allLocationList,d.getLocationSet());
		List<EventLocation> locations = new ArrayList<EventLocation>(d.getLocationSet());
		List<EventPerson> persons = allPersonList;
		//
		for (EventLocation location : locations) {
			location.setX(in.readInt());
			location.setY(in.readInt());
			location.setTecnic(in.readInt());
			readIndexes(in,locations,location.getLocationSet());
		}
		for (EventContry contry : d.getContryList()) {
			contry.setPc(in.readBoolean());
			contry.setMoney(in.readInt());
			contry.setLike(readInts(in));
			int[] rate = readInts(in);
			System.arraycopy(rate,0,contry.selectRate,0,contry.selectRate.length);
			readIndexes(in,locations,contry.getLocationSet());
		}
		for (EventPerson person : persons) {
			person.setHp(in.readInt());
			person.setMp(in.readInt());
			person.setStr(in.readInt());
			person.setIconName(readText(in));
			person.setSelection(readItem(in,Arrays.asList(SelectionData.DATA)));
			person.setLocation(readItem(in,locations));
			person.setToLocation(readItem(in,locations));
		}
		for (EventSinario sinario : d.getSinarioList()) {
			sinario.setCount(in.readInt());
		}
		//
		now = NOW.valueOf(in.readUTF());
		turn = in.readInt();
		bigEvent = in.readBoolean();
		myContry = readItem(in,d.getContryList());
		myPerson = readItem(in,persons);
		readIndexes(in,locations,targetLocationList);
		readIndexes(in,persons,personMoveList);
		readIndexes(in,d.getContryList(),contryMoveList);
		messageList.clear();
		int size = in.readInt();
		for (int i = 0 ; i < size ; i++) {
			messageList.add(new Message(
					Message.TYPE.valueOf(in.readUTF()),readText(in),readText(in),readText(in)));
		}
		for (EventPerson person : persons) {
			person.setToContry(readItem(in,d.getContryList()));
			moveContry(person,d.getContryList().get(in.readInt()));
			person.setEventTurn(in.readInt());
		}
		if (hasLevel) {
			level = LEVEL.valueOf(in.readUTF());
			for (EventContry contry : d.getContryList()) {
				contry.setAlly(readItem(in,d.getContryList()));
				contry.expanded = in.readBoolean();
			}
		}
		restored = true;
	}
	
	/** 人の所属する国を変える */
	private void moveContry(EventPerson person,EventContry contry) {
		if (person.getContry() != contry) {
			person.getContry().getPersonList().remove(person);
			contry.getPersonList().add(person);
			person.setContry(contry);
		}
	}
	
	private static void writeInts(DataOutputStream out,int[] values) throws IOException {
		out.writeInt(values.length);
		for (int value : values) {
			out.writeInt(value);
		}
	}
	
	private static int[] readInts(DataInputStream in) throws IOException {
		int[] values = new int[in.readInt()];
		for (int i = 0 ; i < values.length ; i++) {
			values[i] = in.readInt();
		}
		return values;
	}
	
	/** nullも書ける文字列 */
	private static void writeText(DataOutputStream out,String text) throws IOException {
		out.writeBoolean(text != null);
		if (text != null) {
			out.writeUTF(text);
		}
	}
	
	private static String readText(DataInputStream in) throws IOException {
		return in.readBoolean() ? in.readUTF() : null;
	}
	
	/** targetsを、allの中の番号で書く */
	private static <T> void writeIndexes(
			DataOutputStream out,List<T> all,Collection<T> targets) throws IOException {
		out.writeInt(targets.size());
		for (T target : targets) {
			out.writeInt(all.indexOf(target));
		}
	}
	
	private static <T> void readIndexes(
			DataInputStream in,List<T> all,Collection<T> targets) throws IOException {
		targets.clear();
		int size = in.readInt();
		for (int i = 0 ; i < size ; i++) {
			targets.add(readItem(in,all));
		}
	}
	
	/** 番号から元のものを探す。番号が-1ならnull */
	private static <T> T readItem(DataInputStream in,List<T> all) throws IOException {
		int index = in.readInt();
		return index == -1 ? null : all.get(index);
	}
	
	/**
	 * 選択肢の反映ボタンが押された
	 * @param selectRate レート情報
	 */
	public void action(int[] selectRate) {
		try {
			bQueue.put(()->{
				if (now != NOW.SELECT_CONT_WAIT) {
					return; // 他の国の割合を書き換えないようにする
				}
				for (int j = 0 ; j < selectRate.length ; j++) {
					myContry.selectRate[j] = selectRate[j];
				}
				//
				// 行動を決め直す(収入はターンの先頭で済んでいるので増やさない)
				myContry.getArivePersonList().forEach(person->thinkingTimeOne(person));
				//
				// テーブルに反映
				view.updateTableValue();
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}

	/**
	 * 標的地域が選択された 
	 * @param targetLocationList 標的地域
	 * @param person 人
	 */
	public void action(List<EventLocation> targetLocationList,EventPerson person) {
		try {
			bQueue.put(()->{
				if (targetLocationList != null) {
					this.targetLocationList.clear();
					this.targetLocationList.addAll(targetLocationList);
				}
				this.myPerson = person;
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 1人の行動を決める。移動先も、行動に合わせて選び直される
	 * @param person 自国の人
	 * @param selection 行動内容
	 */
	public void setSelection(EventPerson person,SelectionData selection) {
		try {
			bQueue.put(()->{
				if (canOrder(person)) {
					person.setSelection(selection);
					if (!selection.isDiplomacy()) {
						person.setToContry(null);
					}
					d.invokeMovePersion(person);
				}
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 1人の移動先を決める
	 * @param person 自国の人
	 * @param toLocation 隣の地域(移動しないときはnull)
	 */
	public void setToLocation(EventPerson person,EventLocation toLocation) {
		try {
			bQueue.put(()->{
				if (canOrder(person)
						&& (person.getSelection() != null)
						&& person.getSelection().canChooseLocation()
						&& ((toLocation == null)
							|| d.canEnter(person,person.getSelection(),toLocation))) {
					person.setToLocation(toLocation);
				}
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 1人の外交の相手を決める
	 * @param person 自国の人
	 * @param contry 相手の国(おまかせのときはnull)
	 */
	public void setToContry(EventPerson person,EventContry contry) {
		try {
			bQueue.put(()->{
				if (canOrder(person)
						&& (person.getSelection() != null)
						&& person.getSelection().isDiplomacy()
						&& ((contry == null)
							|| ((contry != person.getContry()) && contry.isAlive()))) {
					person.setToContry(contry);
				}
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 自分で動かす国かどうかを切り替える
	 * @param contry 国。自分で動かす国がなくなる切り替えはできない
	 * @param pcFlag 自分で動かすときtrue
	 */
	public void setPc(EventContry contry,boolean pcFlag) {
		try {
			bQueue.put(()->{
				if ((now == NOW.SELECT_CONT_WAIT) && (pcFlag || d.getContryList().stream()
						.anyMatch(other->(other != contry) && other.isPc()))) {
					contry.setPc(pcFlag);
				}
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * いま命令できる人か？
	 * @param person 人
	 * @return 自分のターンの、生きている自国の人ならtrue
	 */
	private boolean canOrder(EventPerson person) {
		return (now == NOW.SELECT_CONT_WAIT)
				&& (person.getContry() == myContry)
				&& person.isAlive()
				&& (person.getLocation() != null);
	}
	
	/**
	 * マップ上の地域の表示位置を動かす
	 * @param location 地域
	 * @param x x
	 * @param y y
	 */
	public void moveLocation(EventLocation location,int x,int y) {
		try {
			bQueue.put(()->{
				location.setX(x);
				location.setY(y);
			});
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/**
	 * 現在のカ国情報 
	 * @return 現在の国情報
	 */
	public EventContry getMyContry() {
		return myContry;
	}
	/**
	 * イベントの検索 
	 * @return マッチしたイベント
	 */
	protected EventSinario findEvent() {
		if (now == NOW.MAP_MOVE) {
			return null; // ここではイベントは絶対に起きない
		}
		if (now == NOW.SELECT_CONT_WAIT) {
			// 人物を選ぶとmyPersonが変わるので、行動前にその人のイベントが起きないようにする
			return null;
		}
		int priority = Integer.MAX_VALUE;
		EventSinario sinario = null;
		for (EventSinario child : d.getSinarioList()) {
			if (!child.isMilestone() && isMatch(child)) {
				int priNow = child.getPriority();
				if (priNow < priority) {
					priority = priNow;
					sinario = child;
				}
			}
		}
		//
		// シナリオの実行
		if (sinario != null) {
			runSinario(sinario);
		}
		return sinario;
	}
	
	/**
	 * 国の節目のイベントを探して、起きたものをすべて実行する。
	 * 条件は、いま行動した人の国について調べる
	 */
	void findMilestones() {
		if ((myPerson == null) || !myPerson.isAlive()) {
			return; // 話す人がいない
		}
		for (EventSinario child : d.getSinarioList()) {
			if (child.isMilestone() && (child.getCount() == 0) && isMatch(child)) {
				runSinario(child);
			}
		}
	}
	
	private void runSinario(EventSinario sinario) {
		sinario.setCount(sinario.getCount()+1);
		String img = sinario.getImage();
		String partner = eventContry == null ? "" : eventContry.getTitle();
		sinario.getMessage().stream().forEachOrdered(
				message->addMessage(message.replace("%e",partner),null,img));
		if (sinario.selectRate != null) {
			for (int i = 0 ; i < myContry.selectRate.length ; i++) {
				myContry.selectRate[i] = sinario.selectRate[i];
			}
		}
	}
	
	/** いま、イベントの条件がそろっているか？ */
	private boolean isMatch(EventSinario child) {
		eventContry = null;
		boolean sinarioNow = true;
		//
		// 親チェック
		Event parent = child.getParentEvent();
		if (parent != null) {
			if ((parent instanceof EventContry) &&
					((myContry == null) || (parent != myContry))) {
				sinarioNow = false;
			} else if ((parent instanceof EventPerson) &&
					((now != NOW.MOVE_PERSON_POST) || (myPerson == null) || (parent != myPerson)
							|| (!myPerson.isAlive()))) {
				sinarioNow = false;					
			} else if (parent instanceof EventLocation) {
				if  ((this.myPerson == null)
						|| (this.myPerson.getToLocation() == null)
						|| (this.myPerson.getToLocation() != parent)) {
					sinarioNow = false;	
				}
			} else if ((parent instanceof EventSinario)
						&& (((EventSinario)parent).getCount() <= 0)) {
				// 親のシナリオがまだ実行されていない
				sinarioNow = false;
			}
			// 入れ子のシナリオは大元の国もチェックする
			Event root = parent;
			while (root instanceof EventSinario) {
				root = ((EventSinario)root).getParentEvent();
			}
			if ((root instanceof EventContry) && (root != myContry)) {
				sinarioNow = false;
			}
		}
		//
		// 条件チェック
		for (IFData ifData : child.getIfDataList()) {
			if (!sinarioNow) {
				break;
			}
			switch (ifData.getName()) {
			case "1ST":
				// 条件：実行回数（０のときしかありえないはず)
				if (child.getCount() != 0) {
					sinarioNow = false;
				}
				break;
			case "CONT_PRI":
				// 国チェック
				if ((myContry != null)
					&& (!myContry.isPc())) {
					sinarioNow = false;
				}
				break;
			case "TURN":
				if (ifData.getValueInt() != this.turn) {
					sinarioNow = false;
				}
				break;
			case "NOW":
				// 実行処理
				String target = this.getNow().name;
				if (!ifData.getValue().equals(target)) {
					sinarioNow = false;
				}
				break;
			case "SELECT":
				// 条件に従ってイベントが発生する
				if (now == NOW.MOVE_PERSON_POST) {
					if ((!myPerson.isAlive())
							|| (myPerson.getSelection() == null)
							|| (!ifData.getValue().equals(myPerson.getSelection().signature.name))) {
						sinarioNow = false;
					}
				} else {
					// 人の行動が終わった時以外はfalse
					sinarioNow = false;
				}
				break;
			case "PERSON_MIN": // 仲間がこの人数以上
				sinarioNow = ifData.getValueInt() <= myContry.getArivePersonList().size();
				break;
			case "PERSON_MAX": // 仲間がこの人数以下
				sinarioNow = myContry.getArivePersonList().size() <= ifData.getValueInt();
				break;
			case "LOCATION_MIN": // 領土がこの数以上
				sinarioNow = ifData.getValueInt() <= myContry.getLocationSet().size();
				break;
			case "LOCATION_MAX": // 領土がこの数以下
				sinarioNow = myContry.getLocationSet().size() <= ifData.getValueInt();
				break;
			case "LOCATION_RATE": // 領土が全体のこの割合(%)以上
				sinarioNow = ifData.getValueInt() * d.getLocationSet().size()
						<= myContry.getLocationSet().size() * 100;
				break;
			case "MONEY_MIN": // お金がこの額以上
				sinarioNow = ifData.getValueInt() <= myContry.getMoney();
				break;
			case "MONEY_MAX": // お金がこの額以下
				sinarioNow = myContry.getMoney() <= ifData.getValueInt();
				break;
			case "LIKE_UNDER": // 自国への友好度がこれより低い国がある
				eventContry = findLike(like->like < ifData.getValueInt());
				sinarioNow = eventContry != null;
				break;
			case "LIKE_OVER": // 自国への友好度がこれより高い国がある
				eventContry = findLike(like->ifData.getValueInt() < like);
				sinarioNow = eventContry != null;
				break;
			case "CONTRY_MAX": // 人のいる国がこの数以下
				sinarioNow = d.getContryList().stream()
						.filter(contry->contry.isAlive()).count() <= ifData.getValueInt();
				break;
			case "MEMBER": // この人が仲間にいる
				sinarioNow = findMember(ifData.getValue()) != null;
				break;
			case "NO_MEMBER": // この人が仲間にいない
				sinarioNow = findMember(ifData.getValue()) == null;
				break;
			case "MEMBER_TURN": // この人が仲間になってから、ランダムなターンがたった
				EventPerson member = findMember(ifData.getValue());
				sinarioNow = (member != null) && (member.getEventTurn() <= turn);
				break;
			default:
				System.out.println("unkown if name=" + ifData.getName());
			}
		}
		return sinarioNow;
	}
	
	/** 自国に対する友好度が、範囲に入っている国を探す */
	private EventContry findLike(IntPredicate range) {
		return d.getContryList().stream()
				.filter(contry->(contry != myContry) && contry.isAlive())
				.filter(contry->range.test(contry.getLike()[myContry.getContryNumber()]))
				.findFirst().orElse(null);
	}
	
	/** 自国の仲間を名前で探す。いなければnull */
	private EventPerson findMember(String name) {
		return myContry.getArivePersonList().stream()
				.filter(person->person.getTitle().equals(name))
				.findFirst().orElse(null);
	}
	
	/** 初期マップの生成 */
	protected void createMap() {
		// 今回のマップに置く地域を選ぶ
		List<EventLocation> selectList = new ArrayList<EventLocation>(allLocationList);
		Collections.shuffle(selectList,rand);
		d.getLocationSet().clear();
		d.getLocationSet().addAll(
				selectList.subList(0,Math.min(GameConst.LOCATION_COUNT,selectList.size())));
		//
		// 近づきすぎないように置く。場所が見つからなければ、少しずつ間隔を狭める
		List<EventLocation> putList = new ArrayList<EventLocation>();
		double space = 28;
		for (EventLocation location : d.getLocationSet()) {
			boolean near;
			do {
				location.setX(rand.nextInt(GameConst.WINDOW_MAP_X - MAP_MARGIN * 2) + MAP_MARGIN);
				location.setY(rand.nextInt(GameConst.WINDOW_MAP_Y - MAP_MARGIN * 2) + MAP_MARGIN);
				near = false;
				for (EventLocation other : putList) {
					near |= location.getRange(other) < space;
				}
				space -= near ? 0.02 : 0;
			} while (near);
			putList.add(location);
		}
		//
		// 必ず地域を接続する
		Set<EventLocation> toEventList = new TreeSet<EventLocation>();
		List<EventLocation> fromEventList = new LinkedList<EventLocation>(d.getLocationSet());
		while (!fromEventList.isEmpty()) {
			if (toEventList.isEmpty()) {
				EventLocation fromTarget = fromEventList.remove(0);
				toEventList.add(fromTarget);
				fromEventList.remove(fromTarget);
			} else {
				EventLocation fromTarget = null;
				EventLocation toTarge = null;
				int range = Integer.MAX_VALUE;
				for (EventLocation fromEvent : fromEventList) {
					for (EventLocation toEvent : toEventList) {
						int nowRange = fromEvent.getRange(toEvent);
						if (nowRange < range) {
							range = nowRange;
							fromTarget = fromEvent;
							toTarge = toEvent;
						}
					}
				}
				fromTarget.addLocation(toTarge);
				toTarge.addLocation(fromTarget);
				toEventList.add(toTarge);
				toEventList.add(fromTarget);
				fromEventList.remove(toTarge);
				fromEventList.remove(fromTarget);
			}
		}
		//地域に治安を配布する
		for (EventLocation fromEvent : d.getLocationSet()) {
			fromEvent.setTecnic(rand.nextInt(80) + 20);
		}
		//１か所接続する
		for (EventLocation fromEvent : d.getLocationSet()) {
			//if (3 <= fromEvent.getLocationList().size()) {
			//	continue;
			//}
			EventLocation fromTarget = null;
			EventLocation toTarge = null;
			int range = Integer.MAX_VALUE;
			for (EventLocation toEvent : d.getLocationSet()) {
				if ((fromEvent == toEvent)
						|| fromEvent.getLocationSet().contains(toEvent)) {
					continue;
				}
				int nowRange = fromEvent.getRange(toEvent);
				if (nowRange < range) {
					range = nowRange;
					fromTarget = fromEvent;
					toTarge = toEvent;
				}
			}
			if (fromTarget != null) {
				fromTarget.addLocation(toTarge);
				toTarge.addLocation(fromTarget);
			}
		}
		//
		// 国家を適当に配置する
		List<EventContry> contryList = new ArrayList<EventContry>(this.d.getContryList());
		List<EventLocation> locationList  = new ArrayList<EventLocation>(this.d.getLocationSet());
		while ((!contryList.isEmpty()) && (!locationList.isEmpty())) {
			EventLocation location = locationList.remove(rand.nextInt(locationList.size()));
			EventContry contry = contryList.remove(0);
			//
			// 国に適当な地域を配置する
			contry.addLocation(location);
			//
			// 人に地域を配布する
			contry.getPersonList().stream().forEach(ev->ev.setLocation(location));
		}
		//
		// 友好値を適当に配布する
		this.d.getContryList().stream().forEachOrdered(cont->{
			cont.setLike(new int[this.d.getContryList().size()]);
			for (int i= 0 ; i < cont.getLike().length ; i++) {
				cont.getLike()[i] = rand.nextInt(80) + 20;
			}
		});
		// 仲の悪い国どうしは、たがいに低い値から始める
		for (EventContry contry : d.getContryList()) {
			for (EventContry other : d.getContryList()) {
				if (other.getTitle().equals(contry.getRival())) {
					contry.getLike()[other.getContryNumber()] = rand.nextInt(10) + 1;
					other.getLike()[contry.getContryNumber()] = rand.nextInt(10) + 1;
				}
			}
		}
	}
	
	/** 国家思考時間 */
	protected void thinkingTime() {
		//
		//支配地域の国の数に技術を足した分だけお金を増やす
		int money = myContry.getMoney()
				+ (int)myContry.getLocationSet().stream()
						.filter(e->e.getKind() == EventLocation.KIND.RICH).count() * RICH_MONEY
				+ (myContry.getLocationSet().stream().mapToInt(e->e.getTecnic()).sum()/10);//補正付き
		myContry.setMoney(money);
		//
		decideSelection();
	}
	
	/**
	 * 「おに」の先読みを使えるようにする
	 * @param loader ゲームデータを新しく読み込む処理
	 */
	public void setLoader(Callable<XMLData> loader) {
		setLookahead(new Lookahead(()->{
			try {
				return loader.call();
			} catch (IOException | RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new IOException(e);
			}
		},THINK_THREADS,THINK_MILLIS));
	}
	
	void setLookahead(Lookahead lookahead) {
		this.lookahead = lookahead;
	}
	
	/** 先読みの試し打ちに使うゲームにする */
	void startSimulation() {
		simulating = true;
	}
	
	Random getRandom() {
		return rand;
	}
	
	Brain getBrain() {
		return brain;
	}
	
	/** 1人の行動を番号で表す */
	int[] readOrder(EventPerson person) {
		return new int[] {allPersonList.indexOf(person),
				Arrays.asList(SelectionData.DATA).indexOf(person.getSelection()),
				allLocationList.indexOf(person.getToLocation()),
				d.getContryList().indexOf(person.getToContry())};
	}
	
	/** 番号で表した行動を設定する */
	void writeOrder(int[] order) {
		EventPerson person = allPersonList.get(order[0]);
		person.setSelection(order[1] < 0 ? null : SelectionData.DATA[order[1]]);
		person.setToLocation(order[2] < 0 ? null : allLocationList.get(order[2]));
		person.setToContry(order[3] < 0 ? null : d.getContryList().get(order[3]));
	}
	
	/**
	 * 全員の行動が決まったことにして、先まで進める
	 * @param mine 評価する国。この国の行動だけは決まっている
	 * @param depth 進めるターン数
	 * @return 国の良さ。0から1
	 */
	double simulate(EventContry mine,int depth) {
		for (EventContry contry : d.getContryList()) {
			contry.setPc(false);
			if ((contry != mine) && contry.isAlive()) {
				myContry = contry;
				brain.decide(contry,LEVEL.ONI);
			}
		}
		level = LEVEL.ONI;
		contryMoveList.clear();
		personMoveList.clear();
		messageList.clear();
		now = NOW.SELECT_POST;
		int end = turn + depth;
		while ((now != NOW.END) && (turn < end)) {
			mainLoop();
			messageList.clear();
		}
		if (getUnifier() == mine) {
			return 1;
		}
		double all = 0;
		double own = 0;
		for (EventContry contry : d.getContryList()) {
			int lands = contry.getLocationSet().size();
			double power = lands == 0 ? 0 : lands + contry.getArivePersonList().stream()
					.mapToDouble(person->0.3 + person.getHp() * 0.003).sum();
			all += power;
			own = contry == mine ? power : own;
		}
		return all == 0 ? 0 : own / all;
	}
	
	/** 生きている人の行動を決める。自分で動かす国は割合に従い、ほかの国は状況を見て決める */
	protected void decideSelection() {
		if (!myContry.isPc()) {
			brain.decide(myContry,level);
			if ((level == LEVEL.ONI) && (lookahead != null) && !simulating) {
				lookahead.improve(this,myContry);
			}
			return;
		}
		this.myContry.getArivePersonList().stream().forEachOrdered(person->thinkingTimeOne(person));
	}
	
	/**
	 * 人ひとりの行動決定 
	 * @param person 対象となる人
	 */
	protected void thinkingTimeOne(EventPerson person) {
		//
		// 選択肢の決定
		int sum = 0;
		for (int i = 0 ; i < myContry.selectRate.length ; i++) {
			sum += myContry.selectRate[i];
		}
		// 選択肢の合計が0の場合、数値を配布しなおし
		if (sum <= 0) {
			sum = 0;
			for (int i = 0 ; i < myContry.selectRate.length ; i++) {
				int plus = rand.nextInt(9) + 1;
				myContry.selectRate[i] = plus;
				sum += plus;
			}
		}
		// 合計値が決定
		final int fSum = sum;
		//
		int randInt = rand.nextInt(fSum);
		int targetSelect = 0;
		int randIntSum = 0;
		for (int i = 0 ; i < myContry.selectRate.length ; i++) {
			randIntSum += myContry.selectRate[i];
			if (randInt < randIntSum) {
				targetSelect = i;
				break;
			}
		}
		//
		SelectionData sd = SelectionData.DATA[targetSelect];
		//
		// 特殊条件の設定
		if ((person.getMp() + sd.mp <= 0) && (sd.mp < 0)) {
			// mpが足りるかチェック
			// 増える方向のものは実行できる
			// MPがない場合は休憩する
			sd = SelectionData.getSignatureToSelectionData(SelectionData.SG.SL);
		} else if (!person.getContry().getLocationSet().contains(person.getLocation())
				&& ((person.getContry().getAlly() == null)
					|| !person.getContry().getAlly().getLocationSet().contains(person.getLocation()))) {
			// 敵国にいるなら
			// 自動的に戦うを選択
			sd = SelectionData.getSignatureToSelectionData(SelectionData.SG.FT);
		} else if (person.getContry().getMoney() - (50 * person.getContry().getArivePersonList().size()) <= 0) {
			// お金が足りるかチェック(国家予算が人数の100を切ったら非常事態だろう)
			sd = SelectionData.getSignatureToSelectionData(SelectionData.SG.HM);
		}
		//
		// 動作内容
		person.setSelection(sd);
		person.setToContry(null);
		//
		// 移動先決定
		d.invokeMovePersion(person);

	}
	
	
	/**
	 * 人ひとりの実際の行動
	 * @param person
	 */
	protected void invokePerson() {
		// 国情報を設定
		this.myContry = myPerson.getContry();
		this.targetLocationList.clear();
		this.targetLocationList.add(myPerson.getLocation());
		//
		if (!myPerson.isAlive()) {
			addMessage("%aはもう力尽きている。",null,null);
			return;
		}
		// 足りないものがあるときは、休憩を選んだことにする
		EventPerson.Shortage shortage = myPerson.getSelection() == null
				? EventPerson.Shortage.NONE : myPerson.getShortage(myPerson.getSelection());
		if (shortage != EventPerson.Shortage.NONE) {
			String title = myPerson.getSelection().title;
			addMessage(shortage == EventPerson.Shortage.MP
					? "%aはMPが足りないので、「" + title + "」をやめて「はっする」"
					: "%aは治安が足りないので、「" + title + "」をやめて「はっする」(治安"
							+ myPerson.getLocation().getTecnic()
							+ "/必要" + myPerson.getNeedTecnic() + ")");
			if (shortage == EventPerson.Shortage.TECNIC) {
				addMessage("%aははっするしながら見回りをした。" + myPerson.getLocation() + "の治安が上がった");
				myPerson.getLocation().setTecnic(myPerson.getLocation().getTecnic() + PATROL_TECNIC);
			}
			myPerson.setSelection(SelectionData.getSignatureToSelectionData(SelectionData.SG.SL));
			myPerson.setToLocation(null);
			myPerson.setToContry(null);
		}
		//
		// ↑までで行動決定
		//
		// 仮想敵国の設定。外交では、選んだ国を相手にする
		boolean diplomacy = myPerson.getSelection().isDiplomacy();
		EventContry enemyContry = diplomacy ? myPerson.getToContry() : null;
		if (diplomacy && ((enemyContry == null) || !enemyContry.isAlive())) {
			// おまかせのときや、選んだ国に人がいなくなったときは、ランダムに選ぶ
			List<EventContry> others = d.getContryList().stream()
					.filter(contry->(contry != myContry) && contry.isAlive())
					.collect(Collectors.toList());
			enemyContry = others.isEmpty() ? null : others.get(rand.nextInt(others.size()));
		} else if (!diplomacy) {
			enemyContry = this.d.getEnemyContry(myContry);
		}
		//
		// 行動内容をイベントに追加
		addMessage(
				myPerson.getContry().getTitle() + "所属:"
				+ myPerson.getTitle() + "は"
				+ (diplomacy && (enemyContry != null) ? enemyContry.getTitle() + "に" : "") + "「"
				+ myPerson.getSelection().title + "」した%b");
		//
		// mpの消費
		int mp = myPerson.getMpChange(myPerson.getSelection());
		//
		if (enemyContry == null) {
			addMessage("%aに敵はいなかった%b");// もう世界征服してまんがな
			return;
		}
		//
		// enemyの友好度は？
		int enemyLike = enemyContry.getLike()[myContry.getContryNumber()];
		//
		// パラメータ更新フェーズ
		int yuukou;
		int tekiTekiYukou;
		int tec;
		int money;
		if (0 < enemyLike) {
			// 友好的なとき
			yuukou = this.myPerson.getSelection().yuukouA;
			tekiTekiYukou = this.myPerson.getSelection().tekiTekiYukouA;
			tec = this.myPerson.getSelection().tecA;
			money = this.myPerson.getSelection().moneyA;
		} else {
			// 親しみを持っていないとき
			yuukou = this.myPerson.getSelection().yuukouB;
			tekiTekiYukou = this.myPerson.getSelection().tekiTekiYukouB;
			tec = this.myPerson.getSelection().tecB;
			money = this.myPerson.getSelection().moneyB;
		}
		if (shortage == EventPerson.Shortage.TECNIC) {
			tec = 0; // 見回りで上がった分だけにする
		}
		// お金があるかチェック
		if ((myContry.getMoney() <= 0) && (money < 0)) {
			// お金が減る方向で、かつ、お金がマイナスになる方向のときはNG
			addMessage("%aには行動するお金がなかった%b");
			return;
		}
		//
		// まずは移動
		EventLocation toLocation = this.myPerson.getToLocation();
		if ((toLocation != null) && myPerson.getSelection().avoidsEnemy()
				&& !d.canEnter(myPerson,myPerson.getSelection(),toLocation)) {
			// 行動を決めたあとに、敵が入ってきたか、領土を奪われた
			addMessage("%aは " + toLocation + " へ行けなくなったので、その場に残った");
			toLocation = null;
			myPerson.setToLocation(null);
		}
		if (isBetraying(myPerson)) {
			breakAlly(myContry);
		}
		if (toLocation != null) {
			addMessage("%aは " + this.myPerson.getLocation() + " から " + toLocation + " へ移動した");
			this.myPerson.setLocation(toLocation);
			this.targetLocationList.add(toLocation);
		}
		//
		//攻撃フェーズ
		// まず敵を探す
		List<EventPerson> vsPersonList = getFoes(myContry,myPerson.getLocation());
		if ( ! vsPersonList.isEmpty()) {
			// 敵の人からもっとも弱いやつを探す
			EventPerson vsPerson = getWeakest(vsPersonList);
			boolean guarded = isGuarded(vsPerson,myPerson.getLocation());
			// 敵の自国の友好度を-2減らす
			vsPerson.getContry().getLike()[myPerson.getContry().getContryNumber()]
					+= - 2;

			// その地域の技術を 減らす
			myPerson.getLocation().setTecnic(myPerson.getLocation().getTecnic()-20);
			
			// 他国でその場所に人がいるか確認
			int dummage = rand.nextInt(30) + 10 + myPerson.getStr();
			if (guarded) {
				addMessage(vsPerson + "は砦に守られている");
				dummage /= 2;
			}
			vsPerson.setHp(vsPerson.getHp() - dummage);
			//
			addMessage("%aは" + vsPerson + "に" + dummage + "のダメージを与えた!残("
					+ vsPerson.getHp() + ")",GameConst.EVENT_ATTACK,null);
			int tuika = myPerson.getSelection().move;
			if ((1 <= tuika) && (tuika <= 4)) {
				tuika = (rand.nextInt(20) + 1 + myPerson.getStr()*2) / (guarded ? 2 : 1);
				// とどめのときは残HPを超えるダメージもそのまま表示する(演出)
				vsPerson.setHp(vsPerson.getHp() - tuika);
				addMessage("攻撃選択による追加" + tuika + "のダメージを与えた!残("
						+ vsPerson.getHp() + ")",GameConst.EVENT_ATTACK,null);
			}
			// 死んだ判定
			if (!vsPerson.isAlive()) {
				addMessage(
						vsPerson.getContry() + "所属:"
								+ vsPerson + "は力尽きた",GameConst.EVENT_DEAD,null);
				//
				// もう一度敵を探す(その土地の敵が全滅しているか確認)
				vsPersonList = getFoes(myContry,myPerson.getLocation());
			}
		}
		if (vsPersonList.isEmpty()) {
			//もしいなければ
			if (!myPerson.getContry().getLocationSet().contains(myPerson.getLocation())
					&& ((myContry.getAlly() == null)
						|| !myContry.getAlly().getLocationSet().contains(myPerson.getLocation()))) {
				// 自国にその土地を含んでいないなら以下を実行
				//
				List<EventContry> enemyContryList = d.getContryList().stream()
						.filter(contry->contry != myPerson.getContry()) // 自国は除く
						.filter(cont->cont.getLocationSet().contains(myPerson.getLocation()))
						.collect(Collectors.toList());
				if (enemyContryList.isEmpty()) {
					// だれもいない
					addMessage(myPerson.getTitle() + "は" + myPerson.getLocation() + "を領土と宣言した%b",GameConst.EVENT_VOTE,null);
					myPerson.getContry().addLocation(myPerson.getLocation());
				} else {
					enemyContryList.stream().forEachOrdered(toContry->{
						// だれもいない
						addMessage("%aは" + myPerson.getLocation() + "を" + toContry + "から奪取した",GameConst.EVENT_GET,null);
						myPerson.getContry().getLocationSet().add(myPerson.getLocation());
						toContry.getLocationSet().remove(myPerson.getLocation());
					});
				}
			}
		}
		//
		// 生産フェーズ(増える)
		// 戦闘で治安が下がって、足りなくなることもある
		int needTecnic = myPerson.getNeedTecnic();
		if ((myPerson.getSelection().move == 5)
				&& (myPerson.getLocation().getTecnic() < needTecnic)) {
			addMessage("治安が低いので、仲間は増えなかった(治安"
					+ myPerson.getLocation().getTecnic() + "/必要" + needTecnic + ")");
		} else if (myPerson.getSelection().move == 5) {
			// 治安が低いと仲間は増えません
			List<EventPerson> friendList = getFriendCandidates(myContry);
			if (friendList.isEmpty()) {
				addMessage("仲間にできる人が、もう残っていなかった");
			} else {
				EventPerson vsPerson = friendList.get(rand.nextInt(friendList.size()));
				moveContry(vsPerson,myContry);
				vsPerson.setEventTurn(turn + 3 + rand.nextInt(8));
				vsPerson.setHp(50);
				vsPerson.setMp(30);
				vsPerson.setLocation(myPerson.getLocation());
				addMessage("%aは" + vsPerson + "を" + myPerson.getLocation() + "で仲間にした");
				//
				// 治安は人が引っこ抜かれるので減ります
				// その地域の技術を減らす
				myPerson.getLocation().setTecnic(myPerson.getLocation().getTecnic()-GROW_TECNIC);
			}
		}
		
		//
		// ステータス変更
		// ここでHP消費
		myPerson.setHp(myPerson.getHp() + this.myPerson.getSelection().hp
				+ ((myPerson.getSelection().signature == SelectionData.SG.SL)
						&& (myPerson.getLocation().getKind() == EventLocation.KIND.FOREST) ? FOREST_HP : 0));
		//
		// ここでMP消費
		myPerson.setMp(myPerson.getMp() + mp); 
		// お金
		myContry.setMoney(myContry.getMoney() + money);
		//
		// 治安
		myPerson.getLocation().setTecnic(myPerson.getLocation().getTecnic() + tec);
		//
		// 友好度調整
		// // 敵の友好度の調整
		// // 他国から見た状況
		for (EventContry targetContry: d.getContryList()) {
			if (targetContry == myPerson.getContry()) {
				// 敵の敵国＝自国を調整（半分を加算)
				targetContry.getLike()[enemyContry.getContryNumber()]
						+= (yuukou / 2);
			} else if (targetContry == enemyContry){
				targetContry.getLike()[myPerson.getContry().getContryNumber()]
						+= yuukou;
			} else {
				// 他国から見て、敵国が友好度に応じて自国を調整
				// 他国の敵国の友好度
				int yuuko = targetContry.getLike()[enemyContry.getContryNumber()];
				if (0 < yuuko) {
					// 敵国が好きな国(敵国の味方)
					targetContry.getLike()[myPerson.getContry().getContryNumber()]
							-= tekiTekiYukou;
				} else {
					// 敵国の敵
					targetContry.getLike()[myPerson.getContry().getContryNumber()]
							+= tekiTekiYukou;
				}
			}
		}
		if (diplomacy) {
			makeAlly(myContry,enemyContry);
		}
	}
	
	/**
	 * その地域にいる、戦う相手
	 * @param contry 自国
	 * @param location 地域
	 * @return 自国と同盟国以外の、生きている人
	 */
	List<EventPerson> getFoes(EventContry contry,EventLocation location) {
		return d.getContryList().stream()
				.filter(other->(other != contry) && (other != contry.getAlly()))
				.flatMap(other->other.getArivePersonList().stream())
				.filter(person->person.getLocation() == location)
				.collect(Collectors.toList());
	}
	
	/** 最もHPの低い人。いなければnull */
	private static EventPerson getWeakest(List<EventPerson> list) {
		EventPerson weakest = null;
		for (EventPerson person : list) {
			if ((weakest == null) || (person.getHp() <= weakest.getHp())) {
				weakest = person;
			}
		}
		return weakest;
	}
	
	/** 自国の砦にいて、受けるダメージが半分になるか？ */
	private boolean isGuarded(EventPerson person,EventLocation location) {
		return (location.getKind() == EventLocation.KIND.FORT)
				&& person.getContry().getLocationSet().contains(location);
	}
	
	/**
	 * 「移動」の行動で攻撃したときのダメージ
	 * @return 最小と最大
	 */
	int[] getDamageRange(EventPerson person,EventPerson foe,EventLocation location) {
		int half = isGuarded(foe,location) ? 2 : 1;
		return new int[] {
				(10 + person.getStr()) / half + (1 + person.getStr() * 2) / half,
				(39 + person.getStr()) / half + (20 + person.getStr() * 2) / half};
	}
	
	/** 新しく仲間にできる人 */
	List<EventPerson> getFriendCandidates(EventContry contry) {
		return allPersonList.stream()
				.filter(person->!person.isAlive()
						&& ((person.getContry() == contry) || person.isWanderer()))
				.collect(Collectors.toList());
	}
	
	/** 同盟国の領土を選んで攻めようとしているか？ */
	private boolean isBetraying(EventPerson person) {
		EventContry ally = person.getContry().getAlly();
		return (ally != null) && (person.getSelection() != null)
				&& (person.getSelection().signature == SelectionData.SG.FT)
				&& (person.getToLocation() != null)
				&& ally.getLocationSet().contains(person.getToLocation());
	}
	
	/** たがいの友好度の合計 */
	private static int getLikeSum(EventContry a,EventContry b) {
		return a.getLike()[b.getContryNumber()] + b.getLike()[a.getContryNumber()];
	}
	
	/** 領土のある国の数。1国になると決着がつく */
	long countContry() {
		return d.getContryList().stream()
				.filter(contry->!contry.getLocationSet().isEmpty()).count();
	}
	
	/** たがいの友好度の平均が100を超えたら、同盟を結ぶ。結べるのは1国だけ */
	private void makeAlly(EventContry a,EventContry b) {
		if ((a.getAlly() == null) && (b.getAlly() == null) && a.isAlive() && b.isAlive()
				&& (ALLY_LIKE * 2 < getLikeSum(a,b)) && (2 < countContry())) {
			a.setAlly(b);
			b.setAlly(a);
			addMessage(Message.TYPE.NAL,"ナレーヌ「" + a.getTitle() + "と" + b.getTitle() + "が同盟を結びました！」");
			addMessage(Message.TYPE.NAL,"ナレーヌ「これで、おたがいに攻めることはありません」");
		}
	}
	
	/** 同盟国を裏切る。どの国からも嫌われる */
	private void breakAlly(EventContry traitor) {
		EventContry ally = traitor.getAlly();
		traitor.setAlly(null);
		ally.setAlly(null);
		for (EventContry contry : d.getContryList()) {
			if (contry != traitor) {
				contry.getLike()[traitor.getContryNumber()] -= contry == ally ? 100 : 30;
			}
		}
		traitor.getLike()[ally.getContryNumber()] -= 50;
		addMessage(Message.TYPE.NAL,"ナレーヌ「" + traitor.getTitle() + "が、同盟国の" + ally.getTitle() + "を裏切りました！」");
		addMessage(Message.TYPE.NAL,"ナレーヌ「どの国からも、冷たい目で見られています……」");
	}
	
	/**
	 * 最後の1か所に追い込まれているか？
	 * 始めはどの国も1か所なので、2か所以上から減ったか、空き地がなくなったときだけ
	 * @param contry 国
	 * @return 追い込まれているならtrue
	 */
	boolean isCornered(EventContry contry) {
		return (contry.getLocationSet().size() == 1) && (contry.expanded
				|| d.getLocationSet().stream().allMatch(l->d.getLocationToContry(l) != null));
	}
	
	/**
	 * 天下を統一した国
	 * @return 領土を持つただ1つの国。2国以上あるときはnull
	 */
	public EventContry getUnifier() {
		List<EventContry> list = d.getContryList().stream()
				.filter(contry->!contry.getLocationSet().isEmpty()).collect(Collectors.toList());
		return list.size() == 1 ? list.get(0) : null;
	}
	
	/** ターンの始めに、最後の1か所に追い込まれた国から1人ずつ去る。最後の1人は残る */
	void leaveCornered() {
		for (EventContry contry : d.getContryList()) {
			// 序盤に人が減りすぎないように、始めのうちは記録だけする
			contry.expanded |= 2 <= contry.getLocationSet().size();
			List<EventPerson> people = contry.getArivePersonList();
			if ((LEAVE_TURN <= turn) && isCornered(contry) && (1 < people.size())) {
				EventPerson person = people.get(rand.nextInt(people.size()));
				person.setHp(-1);
				addMessage(Message.TYPE.NAL,"ナレーヌ「" + contry.getTitle() + "は最後の1か所に追い込まれ、"
						+ person.getTitle() + "が去っていきました」");
			}
		}
	}
	
	/** ターンの始めに、続けられない同盟を終わらせる */
	private void checkAlly() {
		for (EventContry contry : d.getContryList()) {
			EventContry ally = contry.getAlly();
			if (ally == null) {
				continue;
			}
			String reason = null;
			if (!contry.isAlive() || !ally.isAlive()) {
				reason = "国に人がいなくなったので";
			} else if (countContry() <= 2) {
				reason = "残りが2国になったので";
			} else if (getLikeSum(contry,ally) < ALLY_LIKE) {
				reason = "仲が悪くなったので";
			}
			if (reason != null) {
				contry.setAlly(null);
				ally.setAlly(null);
				addMessage(Message.TYPE.NAL,"ナレーヌ「" + reason + "、" + contry.getTitle() + "と"
						+ ally.getTitle() + "の同盟は終わりました」");
			}
		}
	}
	
	/**
	 * 1人の行動の結果を予想する。State Threadから呼ぶこと。
	 * @param person 人
	 * @return 予想
	 */
	public Forecast getForecast(EventPerson person) {
		EventContry contry = person.getContry();
		int number = contry.getContryNumber();
		boolean candidate = !getFriendCandidates(contry).isEmpty();
		int[] min = new int[SelectionData.DATA.length];
		int[] max = new int[SelectionData.DATA.length];
		int[] moneyMin = new int[SelectionData.DATA.length];
		int[] moneyMax = new int[SelectionData.DATA.length];
		for (int i = 0 ; i < min.length ; i++) {
			SelectionData data = SelectionData.DATA[i];
			List<EventContry> partners = new ArrayList<EventContry>();
			if (!data.isDiplomacy()) {
				EventContry enemy = d.getEnemyContry(contry);
				if (enemy != null) {
					partners.add(enemy);
				}
			} else if ((person.getToContry() != null) && person.getToContry().isAlive()) {
				partners.add(person.getToContry());
			} else {
				d.getContryList().stream()
						.filter(other->(other != contry) && other.isAlive()).forEach(partners::add);
			}
			int extra = 0;
			if (data.signature == SelectionData.SG.AD) {
				if (person.getShortage(data) == EventPerson.Shortage.TECNIC) {
					min[i] = PATROL_TECNIC;
					max[i] = PATROL_TECNIC;
					continue;
				}
				extra = candidate ? -GROW_TECNIC : 0;
			}
			for (int j = 0 ; j < partners.size() ; j++) {
				boolean friendly = 0 < partners.get(j).getLike()[number];
				int tec = extra + (friendly ? data.tecA : data.tecB);
				int money = friendly ? data.moneyA : data.moneyB;
				moneyMin[i] = j == 0 ? money : Math.min(moneyMin[i],money);
				moneyMax[i] = j == 0 ? money : Math.max(moneyMax[i],money);
				min[i] = j == 0 ? tec : Math.min(min[i],tec);
				max[i] = j == 0 ? tec : Math.max(max[i],tec);
			}
		}
		//
		SelectionData now = person.getSelection();
		EventPerson foe = null;
		int[] damage = new int[2];
		boolean guarded = false;
		String capture = null;
		String betrayed = null;
		int[] likes = null;
		if ((now != null) && now.canChooseLocation() && (person.getLocation() != null)) {
			EventLocation place = (person.getToLocation() == null)
					|| (now.avoidsEnemy() && !d.canEnter(person,now,person.getToLocation()))
							? person.getLocation() : person.getToLocation();
			EventContry owner = d.getLocationToContry(place);
			boolean traitor = isBetraying(person);
			betrayed = traitor ? contry.getAlly().getTitle() : null;
			foe = getWeakest(getFoes(contry,place));
			if (traitor) {
				List<EventPerson> list = getFoes(contry,place);
				contry.getAlly().getArivePersonList().stream()
						.filter(p->p.getLocation() == place).forEach(list::add);
				foe = getWeakest(list);
			}
			if (foe != null) {
				damage = getDamageRange(person,foe,place);
				guarded = isGuarded(foe,place);
			} else if ((owner != contry) && ((owner == null) || traitor || (owner != contry.getAlly()))) {
				capture = place.getTitle();
			}
		} else if ((now != null) && now.isDiplomacy()) {
			likes = new int[d.getContryList().size()];
			for (EventContry other : d.getContryList()) {
				int like = other.getLike()[number];
				likes[other.getContryNumber()] = like + (0 < like ? now.yuukouA : now.yuukouB);
			}
		}
		return new Forecast(min,max,moneyMin,moneyMax,candidate && (person.getShortage(
				SelectionData.getSignatureToSelectionData(SelectionData.SG.AD)) == EventPerson.Shortage.NONE),
				foe,damage,guarded,capture,betrayed,likes);
	}

	/**
	 * セカンドライフのチェック 
	 * @return 復活させることができたのであれば true
	 */
	protected boolean createSecondLife() {
		if (!myContry.getLocationSet().isEmpty()) {
			// まだ領地がある
			EventLocation location =
					myContry.getLocationSet().stream()
					.collect(Collectors.toList()).get(0);
			addMessage(Message.TYPE.NAL,"ナレーヌ「" + myContry.getTitle() + "が全滅しましので"
					+ location + "で復活させました」",
					GameConst.EVENT_CREATE,null);
			addMessage(Message.TYPE.NAL,"ナレーヌ「まだまだいきますよー」",GameConst.EVENT_CREATE,null);
			EventPerson person = myContry.getPersonList().get(0);
			person.setHp(1);
			person.setMp(1);
			person.setLocation(location);
			return true;
		} else {
			// 空いている土地を探す
			List<EventLocation> contryLocationList =
					this.getData().getContryList().stream()
					.flatMap(cont->cont.getLocationSet().stream())
					.collect(Collectors.toList());
			List<EventLocation> nonContryLocationList =
					new ArrayList<EventLocation>(this.getData().getLocationSet());
			nonContryLocationList.removeAll(contryLocationList);
			if (!nonContryLocationList.isEmpty()) {
				EventLocation location = nonContryLocationList.get(rand.nextInt(nonContryLocationList.size()));
				addMessage(Message.TYPE.NAL,
						"ナレーヌ「" + myContry.getTitle() + "が全滅しましので新たに"
						+ location.getTitle()
						+ "で復活させました」",
						GameConst.EVENT_CREATE,null);
				addMessage(Message.TYPE.NAL,"ナレーヌ「土地の有効利用ですね」",GameConst.EVENT_CREATE,null);
				myContry.getLocationSet().add(location);
				EventPerson person = myContry.getPersonList().get(0);
				person.setHp(1);
				person.setMp(1);
				person.setLocation(location);
				return true;
			}
		}
		return false;
	}

    /**
     * 標的の地域。
     * マップ表示で主に使われる
     * @return 地域情報
     */
    public List<EventLocation> getTargetLocationList() {
    	return this.targetLocationList;
    }
    /**
     * 人の情報  
     * @return 現在作業中の人の情報
     */
    public EventPerson getMyPerson() {
    	return this.myPerson;
    }
    
	/**
	 * XMLデータの取得 
	 * @return 地域情報
	 */
    public XMLData getData() {
    	return d;
    }
    
	/**
	 * 自動でターンを進めているか？
	 * @return 自動のときtrue
	 */
	public boolean isAuto() {
		return this.skipTurnFlag;
	}
	
    /**
     * スピードアップフラグの取得 
     * @return 結果
     */
    public int getSpeedUpFlag() {
    	return this.speedUpFlag;
    }
    /**
     * 通常メッセージの設定 
     * @param message メッセージ 
     */
    public void addMessage(String message) {
    	addMessage(message,null,null);
    }
    /**
     * 通常メッセージの設定 
     * @param type メッセージ種別
     * @param message メッセージ
     */
    public void addMessage(Message.TYPE type,String message) {
    	addMessage(type,message,null,null);
    }
    /**
     * 通常メッセージの設定 
     * @param message メッセージ
     * @param miniEventFile ミニイベント画像
     * @param bigEvent でかいイベント画像
     */
    public void addMessage(String message,String miniEventFile,String bigEvent) {
    	addMessage(getMessageType(),message,miniEventFile,bigEvent);
    }
    /**
     * 通常メッセージの設定 
     * @return メッセージ色
     */
    public Message.TYPE getMessageType() {
    	Message.TYPE type;
    	if (this.myPerson == null) {
    		if (this.myContry == null) {
    			type = Message.TYPE.NAL;
    		} else if (this.myContry.isPc()) {
        		type = Message.TYPE.FRIEND;
        	} else {
        		type = Message.TYPE.ENEMY;
        	}
    	} else if (this.myPerson.getContry().isPc()) {
    		type = Message.TYPE.FRIEND;
    	} else {
    		type = Message.TYPE.ENEMY;
    	}
    	return type;
    }
    /**
     * 通常メッセージの設定 
     * @param type 種別
     * @param message メッセージ
     * @param miniEventFile ミニイベント画像
     * @param bigEvent でかいイベント画像
     */
    public void addMessage(Message.TYPE type,String message,String miniEventFile,String bigEvent) {
    	messageList.add(new Message(type,message,miniEventFile,bigEvent));
    }
	
	/** タイマー */
	private int timer = 0;

    /** 乱数発生用 */
    private final Random rand = new Random();
    
	/** 画面 */
	private final GameView view;

	/** 待ち用 */
	private final BlockingQueue<Runnable> bQueue;

	/** 現在の状態 */
	private NOW now;
	
	/** XMLデータ */
	private XMLData d;

	/** 標的国家の表示(表示用) */
	private final List<EventLocation> targetLocationList;
	
	/** 現在のメッセージ */
	private final List<Message> messageList;
	
	/** 人の行動リスト(残っている人) */
	private final List<EventPerson> personMoveList;
	
	/** ターンエンドフラグ */
	private boolean turnEndFlag;
	
	/** 全体のターン番号 */
	int turn;
	
	/** 国のターン番号 */
	private final List<EventContry> contryMoveList;
	
	/** 国情報 */
	EventContry myContry;
	
	/** 起きたイベントに関係する、ほかの国。台詞の%eになる */
	private EventContry eventContry;

	/** 人物情報 */
	EventPerson myPerson;
	
	/** スピードアップ */
	private int speedUpFlag;
	
	/** 自動にしたときの速さ */
	private int autoSpeed = 2;

	/** スキップフラグ */
	private boolean skipTurnFlag;
	
	/** data.xmlにあるすべての地域。マップに置くのは、この中から選んだもの */
	private final List<EventLocation> allLocationList;
	
	/** すべての人。国を移っても並びは変わらない */
	private final List<EventPerson> allPersonList;
	
	/** ゲームデータの構成を表す値 */
	private final int dataId;
	
	/** コンピューターの国の思考 */
	private final Brain brain;
	
	/** 「おに」の先読み。使えないときはnull */
	private Lookahead lookahead;
	
	/** 先読みの試し打ちに使うゲームか */
	private boolean simulating;
	
	/** 先読みで、同時に試し打ちする数 */
	private static final int THINK_THREADS = Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors() - 2));
	
	/** 先読みで、1つの国が考える時間(ミリ秒) */
	private static final long THINK_MILLIS = 350;
	
	/** 敵の強さ */
	private LEVEL level = LEVEL.NORMAL;
	
	/** 豊かな土地で、ターンごとに増えるお金 */
	public static final int RICH_MONEY = 10;
	
	/** 森で休憩したとき、余分に回復するHP */
	public static final int FOREST_HP = 40;
	
	/** 治安不足で休憩したときに上がる治安 */
	private static final int PATROL_TECNIC = 10;
	
	/** 仲間を増やしたときに下がる治安 */
	private static final int GROW_TECNIC = 40;
	
	/** 追い込まれた国から人が去り始めるターン */
	static final int LEAVE_TURN = 10;
	
	/** 同盟を結ぶ友好度 */
	private static final int ALLY_LIKE = 100;
	
	/** 難しさ */
	public enum LEVEL {
		/** やさしい */
		EASY(25),
		/** ふつう */
		NORMAL(60),
		/** むずかしい */
		HARD(100),
		/** おに。点数を調整し、先読みもする */
		ONI(100);
		
		private LEVEL(int skill) {
			this.skill = skill;
		}
		
		/** コンピューターの国で、状況を見て行動を選ぶ人の割合(%) */
		final int skill;
	}
	
	/**
	 * 難しさの取得
	 * @return 難しさ
	 */
	public LEVEL getLevel() {
		return level;
	}
	
	/**
	 * 難しさを決める
	 * @param level 難しさ
	 */
	public void setLevel(LEVEL level) {
		try {
			bQueue.put(()->this.level = level);
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}
	
	/** ビッグイベント開始フラグ */
	private boolean bigEvent;
	
	/** 地域を置かない、マップの端の幅 */
	private static final int MAP_MARGIN = 10;
	
	/** 途中経過から始めたか */
	private boolean restored;
	
	/** 画面が裏に回っていて、進行を止めているか */
	private boolean paused;
	
	/** いまの操作では、メッセージを進めずに待ち続けるか */
	private boolean stay;
	
}
