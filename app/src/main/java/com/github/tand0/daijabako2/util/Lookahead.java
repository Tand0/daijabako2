package com.github.tand0.daijabako2.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 「おに」の先読み。手の候補をいくつか作り、数ターン先まで試し打ちして、一番良くなった手を選ぶ。
 * 公平にするため、ほかの国がこのターンに選んだ行動は見ずに、予想し直す。
 */
final class Lookahead {
	/** 候補の数 */
	private static final int CANDIDATES = 16;
	
	/** 試し打ちで進めるターン数 */
	private static final int DEPTH = 6;
	
	/** ゲームデータを新しく読み込む処理 */
	interface Loader {
		XMLData load() throws IOException;
	}
	
	private final Loader loader;
	private final int threads;
	private final long millis;
	private final ThreadPoolExecutor pool;
	/** 試し打ち用のゲーム。読み込みに時間がかかるので使い回す */
	private final List<State> games = new ArrayList<State>();
	
	/**
	 * @param loader ゲームデータの読み込み
	 * @param threads 同時に試し打ちする数
	 * @param millis 1つの国が考える時間(ミリ秒)
	 */
	Lookahead(Loader loader,int threads,long millis) {
		this.loader = loader;
		this.threads = threads;
		this.millis = millis;
		this.pool = new ThreadPoolExecutor(threads,threads,1,TimeUnit.SECONDS,new LinkedBlockingQueue<Runnable>());
		pool.allowCoreThreadTimeOut(true); // 考えていない間は、スレッドを残さない
	}
	
	/** 1つの手。全員の行動を番号で表す */
	private static final class Plan {
		final List<int[]> moves = new ArrayList<int[]>();
		double sum;
		int count;
		
		double average() {
			return count == 0 ? 0 : sum / count;
		}
	}
	
	/**
	 * 決まっている行動を、より良いものに変える。変えられないときは、そのままにする
	 * @param state 今のゲーム
	 * @param contry 考える国
	 */
	void improve(State state,EventContry contry) {
		try {
			while (games.size() < threads) {
				State game = new State(new NoView(),loader.load());
				game.startSimulation();
				games.add(game);
			}
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			state.save(new DataOutputStream(bytes));
			byte[] now = bytes.toByteArray();
			int number = contry.getContryNumber();
			//
			List<Plan> plans = new ArrayList<Plan>();
			plans.add(read(state,contry));
			long start = System.nanoTime();
			for (int i = 1 ; i < CANDIDATES ; i++) {
				plans.add(createPlan(games.get(0),now,number,i));
			}
			List<Future<?>> works = new ArrayList<Future<?>>();
			for (State game : games) {
				works.add(pool.submit(()->{
					work(game,now,number,plans,start);
					return null;
				}));
			}
			for (Future<?> work : works) {
				work.get();
			}
			Plan best = plans.get(0);
			for (Plan plan : plans) {
				if ((3 <= plan.count) && (best.average() < plan.average())) {
					best = plan;
				}
			}
			apply(state,best);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt(); // 画面側から終了を指示された
		} catch (IOException | ExecutionException e) {
			e.printStackTrace(); // 先読みしない手で続ける
			games.clear();
		}
	}
	
	/** いつもの考え方にばらつきを加えて、候補を作る */
	private static Plan createPlan(State game,byte[] now,int number,int index) throws IOException {
		load(game,now);
		Random rand = game.getRandom();
		EventContry contry = game.getData().getContryList().get(number);
		game.getBrain().noise = index % 2 == 0 ? 4 : 30;
		game.getBrain().decide(contry,State.LEVEL.ONI);
		game.getBrain().noise = 4;
		List<EventPerson> people = contry.getArivePersonList();
		if ((index % 3 != 0) && !people.isEmpty()) {
			// 1人だけ、思い切って違う行動にする
			EventPerson person = people.get(rand.nextInt(people.size()));
			SelectionData selection = SelectionData.DATA[rand.nextInt(SelectionData.DATA.length)];
			if (person.getShortage(selection) == EventPerson.Shortage.NONE) {
				List<EventLocation> next = new ArrayList<EventLocation>(person.getLocation().getLocationSet());
				next.removeIf(location->!game.getData().canEnter(person,selection,location));
				List<EventContry> others = new ArrayList<EventContry>(game.getData().getContryList());
				others.removeIf(other->(other == contry) || !other.isAlive());
				person.setSelection(selection);
				person.setToLocation(selection.canChooseLocation() && !next.isEmpty()
						? next.get(rand.nextInt(next.size())) : null);
				person.setToContry(selection.isDiplomacy() && !others.isEmpty()
						? others.get(rand.nextInt(others.size())) : null);
			}
		}
		return read(game,contry);
	}
	
	/** 時間いっぱいまで、試し打ちを繰り返す。見込みのない候補は途中で外す */
	private void work(State game,byte[] now,int number,List<Plan> plans,long start) throws IOException {
		while (!Thread.currentThread().isInterrupted()) {
			double time = (System.nanoTime() - start) / 1e6 / millis;
			if (1 <= time) {
				return;
			}
			Plan plan = next(plans,time < 0.4 ? plans.size() : time < 0.7 ? 5 : 2);
			load(game,now);
			EventContry contry = game.getData().getContryList().get(number);
			apply(game,plan);
			double score = game.simulate(contry,DEPTH);
			synchronized (plans) {
				plan.sum += score;
			}
		}
	}
	
	/** 上位の候補のうち、試した回数の一番少ないもの */
	private static Plan next(List<Plan> plans,int size) {
		synchronized (plans) {
			List<Plan> list = new ArrayList<Plan>(plans);
			list.sort((a,b)->Double.compare(b.average(),a.average()));
			Plan next = list.get(0);
			for (Plan plan : list.subList(0,size)) {
				if (plan.count < next.count) {
					next = plan;
				}
			}
			next.count++;
			return next;
		}
	}
	
	private static void load(State game,byte[] now) throws IOException {
		game.restore(new DataInputStream(new ByteArrayInputStream(now)),true);
	}
	
	private static Plan read(State state,EventContry contry) {
		Plan plan = new Plan();
		for (EventPerson person : contry.getArivePersonList()) {
			plan.moves.add(state.readOrder(person));
		}
		return plan;
	}
	
	private static void apply(State state,Plan plan) {
		for (int[] move : plan.moves) {
			state.writeOrder(move);
		}
	}
	
	/** 何も表示しない画面 */
	private static final class NoView implements GameView {
		@Override
		public void createFrame(State state) {
		}
		
		@Override
		public void addMessage(Message.TYPE type,String title,String message,String miniEvent,String bigEvent) {
		}
		
		@Override
		public void showBase(boolean bigEvent,boolean showTable,boolean showSelect) {
		}
		
		@Override
		public void updateTableValue() {
		}
		
		@Override
		public void changeMap() {
		}
		
		@Override
		public void showMap() {
		}
	}
}
