package com.github.tand0.daijabako2.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * コンピューターの国の思考。
 * 国の方針を決めてから、1人ずつ、できる行動に点数を付けて一番高いものを選ぶ。
 * 先に決めた仲間の行動も見るので、集中攻撃や手分けができる。
 */
final class Brain {
	/** 行動の点数。「むずかしい」までで使う。並びはwの使う場所を参照 */
	static final double[] NORMAL_SCORES = {
			60,28,45,85,45,25,6,20,10,68,58,72,78,50,38,18,12,24,14,26,34,75,30};
	
	/** 「おに」で使う点数。自動対戦を繰り返して、勝ちやすく、にらみ合いで長引かない値に調整した */
	static final double[] ONI_SCORES = {
			137,74,32,57,28,25,2,18,11,34,72,38,137,76,54,15,15,15,22,23,59,44,31};
	
	/** 今使っている点数 */
	private double[] w = NORMAL_SCORES;
	
	/** 「おに」のときの点数。調整のために入れ替えられる */
	double[] oniScores = ONI_SCORES;
	
	/** 点数に加えるばらつき。大きいほど、いつもと違う手を選ぶ */
	double noise = 4;
	
	private final State state;
	private final XMLData d;
	private final Random rand;
	
	// 以下は1つの国の1ターンの間だけ使う
	private EventContry mine;
	/** 力を入れて攻める国。いなければnull */
	private EventContry target;
	/** 人と領土を増やす時期か */
	private boolean early;
	/** 領土が半分を超え、一気に攻める時期か */
	private boolean strong;
	/** 同盟国を裏切るか */
	private boolean betray;
	/** 使ってよいお金の残り */
	private int budget;
	/** 仲間が与える予定のダメージ */
	private final Map<EventPerson,Integer> damages = new HashMap<EventPerson,Integer>();
	/** 仲間が向かう予定の地域 */
	private final Set<EventLocation> reserved = new HashSet<EventLocation>();
	/** 仲間に加える予定の人数 */
	private int growing;
	
	// 選んでいる途中の、一番よい行動
	private double bestScore;
	private SelectionData bestSelection;
	private EventLocation bestLocation;
	private EventContry bestContry;
	
	Brain(State state,Random rand) {
		this.state = state;
		this.d = state.getData();
		this.rand = rand;
	}
	
	/**
	 * 国の全員の行動を決める
	 * @param contry 国
	 * @param level 難しさ。よく考える人の割合が変わる
	 */
	void decide(EventContry contry,State.LEVEL level) {
		w = level == State.LEVEL.ONI ? oniScores : NORMAL_SCORES;
		mine = contry;
		budget = contry.getMoney();
		damages.clear();
		reserved.clear();
		growing = 0;
		makePlan(level);
		for (EventPerson person : contry.getArivePersonList()) {
			if (level.skill <= rand.nextInt(100)) {
				state.thinkingTimeOne(person); // 国の割合に従って、くじ引きで決める
			} else {
				decideOne(person);
			}
		}
	}
	
	/** 国の方針。序盤は人と領土を増やし、中盤は弱い国を、終盤は首位の国を狙う */
	private void makePlan(State.LEVEL level) {
		int all = d.getLocationSet().size();
		int owned = d.getContryList().stream().mapToInt(c->c.getLocationSet().size()).sum();
		EventContry leader = mine;
		for (EventContry contry : d.getContryList()) {
			if (leader.getLocationSet().size() < contry.getLocationSet().size()) {
				leader = contry;
			}
		}
		boolean late = all * 2 <= leader.getLocationSet().size() * 5;
		strong = all < mine.getLocationSet().size() * 2;
		early = !late && (owned * 10 < all * 7);
		//
		// 首位の同盟国をこのまま勝たせないために、裏切ることがある
		betray = late && (leader == mine.getAlly()) && (rand.nextInt(1000) < level.skill);
		target = null;
		if (late && (leader != mine) && isRival(leader)) {
			target = leader;
		} else if (!early) {
			int min = Integer.MAX_VALUE;
			for (EventContry contry : d.getContryList()) {
				if (isRival(contry) && !contry.getLocationSet().isEmpty()) {
					int power = contry.getArivePersonList().stream()
							.mapToInt(p->p.getHp() + p.getStr() * 3).sum() + (isNeighbor(contry) ? 0 : 200);
					if (power < min) {
						min = power;
						target = contry;
					}
				}
			}
		}
	}
	
	private boolean isRival(EventContry contry) {
		return (contry != mine) && (betray || (contry != mine.getAlly()));
	}
	
	private boolean isNeighbor(EventContry contry) {
		return mine.getLocationSet().stream().flatMap(l->l.getLocationSet().stream())
				.anyMatch(l->contry.getLocationSet().contains(l));
	}
	
	private void decideOne(EventPerson person) {
		bestScore = -1000;
		bestSelection = SelectionData.getSignatureToSelectionData(SelectionData.SG.SL);
		bestLocation = null;
		bestContry = null;
		//
		EventLocation here = person.getLocation();
		boolean danger = !state.getFoes(mine,here).isEmpty();
		int hp = person.getHp();
		add(SelectionData.SG.SL,null,null,(hp <= 30 ? w[0] : hp <= 60 ? w[1] : 0) + (person.getMp() < 25 ? w[2] : 5)
				+ (here.getKind() == EventLocation.KIND.FOREST && (hp <= 60) ? 10 : 0) - (danger ? 25 : 0));
		addFight(person,here,true);
		for (EventLocation next : here.getLocationSet()) {
			addFight(person,next,false);
			if (danger && (hp <= 40) && state.getFoes(mine,next).isEmpty() && mine.getLocationSet().contains(next)) {
				add(SelectionData.SG.RA,next,null,w[21]); // 自国の安全な地域へ逃げる
			}
		}
		addMarch(here);
		addHome(person,here);
		//
		person.setSelection(bestSelection);
		person.setToLocation(bestLocation);
		person.setToContry(bestContry);
		remember(person);
	}
	
	/** お金とMPを見て、行動の候補に加える */
	private void add(SelectionData.SG signature,EventLocation location,EventContry contry,double score) {
		SelectionData data = SelectionData.getSignatureToSelectionData(signature);
		int cost = Math.min(data.moneyA,data.moneyB);
		if ((cost < 0) && (budget <= 0)) {
			return; // お金がないと実行できない
		}
		if ((cost < 0) && (budget + cost < 20)) {
			score -= 20;
		}
		// お国柄。割合の大きい行動を少し好む
		int rate = 0;
		for (int i = 0 ; i < SelectionData.DATA.length ; i++) {
			if (SelectionData.DATA[i] == data) {
				rate = Math.min(mine.selectRate[i],4);
			}
		}
		score += rate * 2 + rand.nextDouble() * noise;
		if (bestScore < score) {
			bestScore = score;
			bestSelection = data;
			bestLocation = location;
			bestContry = contry;
		}
	}
	
	/** 攻める、守りに行く、空き地を取る */
	private void addFight(EventPerson person,EventLocation place,boolean stay) {
		if (!person.hasEnoughMp(SelectionData.getSignatureToSelectionData(SelectionData.SG.FT))) {
			return;
		}
		EventContry owner = d.getLocationToContry(place);
		boolean allied = (owner != null) && (owner != mine) && !isRival(owner);
		if (allied && !stay) {
			return; // 同盟国の領土へ攻めこむと、裏切りになる
		}
		List<EventPerson> foes = new ArrayList<EventPerson>(state.getFoes(mine,place));
		EventPerson foe = null;
		int left = 0;
		int others = 0;
		for (EventPerson now : foes) {
			int nowLeft = now.getHp() - damages.getOrDefault(now,0);
			if (0 < nowLeft) {
				others++;
				if ((foe == null) || (nowLeft < left)) {
					foe = now;
					left = nowLeft;
				}
			}
		}
		double score;
		if (foe != null) {
			int[] range = state.getDamageRange(person,foe,place);
			double damage = (range[0] + range[1]) / 2.0;
			score = left <= damage ? w[3] : w[4] + w[5] * damage / left;
			score -= Math.min(others - 1,strong ? 2 : 5) * w[6];
			score += strong ? 10 : 0;
			score -= person.getHp() <= 40 ? w[22] : 0;
			score += owner == mine ? w[7] : 0; // 攻められた地域を助ける
			score += foe.getContry() == target ? w[8] : 0;
		} else if ((owner != mine) && !allied) {
			score = owner == null ? (early ? w[9] : w[10]) : w[11];
			score += owner == target && (owner != null) ? 10 : 0;
			score += place.getKind() == EventLocation.KIND.NONE ? 0 : 5;
			score -= reserved.contains(place) ? 60 : 0;
			score -= person.getHp() <= 30 ? 25 : 0;
		} else {
			return; // 自国の平和な地域では、戦う相手がいない
		}
		add(SelectionData.SG.FT,stay ? null : place,null,score);
	}
	
	/** 近くにすることがなければ、自国の中を通って前線へ進む */
	private void addMarch(EventLocation here) {
		int now = distance(here);
		for (EventLocation next : here.getLocationSet()) {
			if (mine.getLocationSet().contains(next) && (distance(next) < now)
					&& state.getFoes(mine,next).isEmpty()) {
				add(SelectionData.SG.HK,next,null,(strong ? 56 : w[20]) - Math.min(now,8) * 2);
			}
		}
	}
	
	/** 一番近い、敵のいる地域か自国以外の地域までの距離 */
	private int distance(EventLocation start) {
		Map<EventLocation,Integer> steps = new HashMap<EventLocation,Integer>();
		Deque<EventLocation> queue = new ArrayDeque<EventLocation>();
		steps.put(start,0);
		queue.add(start);
		while (!queue.isEmpty()) {
			EventLocation now = queue.poll();
			EventContry owner = d.getLocationToContry(now);
			boolean friend = (owner == mine) || ((owner != null) && !isRival(owner));
			if (!friend || !state.getFoes(mine,now).isEmpty()) {
				return steps.get(now);
			}
			for (EventLocation next : now.getLocationSet()) {
				if (!steps.containsKey(next)) {
					steps.put(next,steps.get(now) + 1);
					queue.add(next);
				}
			}
		}
		return 99;
	}
	
	/** 仲間を増やす、お金を集める、外交をする */
	private void addHome(EventPerson person,EventLocation here) {
		int people = mine.getArivePersonList().size();
		boolean candidate = growing < state.getFriendCandidates(mine).size();
		boolean wantTecnic = false;
		if (candidate) {
			if (person.getShortage(SelectionData.getSignatureToSelectionData(SelectionData.SG.AD))
					== EventPerson.Shortage.NONE) {
				if (!reserved.contains(here)) {
					add(SelectionData.SG.AD,null,null,w[12] - Math.max(0,people - 8) * 2);
				}
			} else {
				wantTecnic = person.hasEnoughMp(SelectionData.getSignatureToSelectionData(SelectionData.SG.AD));
			}
		}
		if (wantTecnic && person.hasEnoughMp(SelectionData.getSignatureToSelectionData(SelectionData.SG.HK))) {
			add(SelectionData.SG.HK,null,null,w[13]); // 守りを固めて治安を上げる
		}
		double poor = budget < 60 ? w[14] : budget < 150 ? w[15] : 0;
		if (person.hasEnoughMp(SelectionData.getSignatureToSelectionData(SelectionData.SG.HM))) {
			add(SelectionData.SG.HM,null,null,w[16] + poor);
		}
		if (!person.hasEnoughMp(SelectionData.getSignatureToSelectionData(SelectionData.SG.HN))) {
			return;
		}
		for (EventContry contry : d.getContryList()) {
			if ((contry == mine) || !contry.isAlive()) {
				continue;
			}
			int like = contry.getLike()[mine.getContryNumber()];
			int sum = like + mine.getLike()[contry.getContryNumber()];
			boolean rival = isRival(contry);
			// 同盟を結べそうな国とは仲良くする。攻める国とは結ばない
			double friend = (mine.getAlly() == null) && (contry.getAlly() == null) && (contry != target)
					&& (100 < sum) && (2 < state.countContry()) ? 14 : 0;
			friend += (contry == mine.getAlly()) && (sum < 140) ? 25 : 0;
			// もう十分に仲が良ければ、続けても得るものは少ない
			add(SelectionData.SG.HN,null,contry,(like < 150 ? 16 : 0) + friend + (0 < like && wantTecnic ? w[17] : 0));
			if (rival) {
				add(SelectionData.SG.SB,null,contry,0 < like ? w[18] + poor + (wantTecnic ? w[19] : 0) - friend / 2 : 0);
				add(SelectionData.SG.HG,null,contry,8);
			}
		}
	}
	
	/** 決めた行動を、次の人が考えるときの材料にする */
	private void remember(EventPerson person) {
		budget += Math.min(bestSelection.moneyA,bestSelection.moneyB) < 0
				? Math.min(bestSelection.moneyA,bestSelection.moneyB) : 0;
		if (bestSelection.signature == SelectionData.SG.AD) {
			growing++;
			reserved.add(person.getLocation()); // 続けて増やすと治安が足りなくなる
		} else if (bestSelection.signature == SelectionData.SG.FT) {
			EventLocation place = bestLocation == null ? person.getLocation() : bestLocation;
			EventPerson foe = null;
			for (EventPerson now : state.getFoes(mine,place)) {
				if ((damages.getOrDefault(now,0) < now.getHp())
						&& ((foe == null) || (now.getHp() - damages.getOrDefault(now,0)
								< foe.getHp() - damages.getOrDefault(foe,0)))) {
					foe = now;
				}
			}
			if (foe == null) {
				reserved.add(place);
			} else {
				int[] range = state.getDamageRange(person,foe,place);
				damages.merge(foe,(range[0] + range[1]) / 2,Integer::sum);
			}
		}
	}
}
