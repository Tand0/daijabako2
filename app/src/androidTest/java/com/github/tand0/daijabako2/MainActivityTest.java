package com.github.tand0.daijabako2;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

import android.app.ActivityManager;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.Message;
import com.github.tand0.daijabako2.util.SelectionData;
import com.github.tand0.daijabako2.util.State;

import com.google.android.material.tabs.TabLayout;

import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.file.Files;
import java.io.IOException;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** ボタンの操作だけでシナリオを進められることを確かめる */
@RunWith(AndroidJUnit4.class)
public class MainActivityTest {

    private static final long TIMEOUT_MS = 40_000;

    /** テストの前に、遊んでいる途中の保存をよけておく */
    @Before
    public void keepSave() {
        // 前のテストが途中で落ちて戻せていないときは、よけてある方を残す
        if (saveFile().exists() && !keptFile().exists()) {
            assertTrue(saveFile().renameTo(keptFile()));
        }
        assertTrue(!saveFile().exists() || saveFile().delete());
    }

    @After
    public void restoreSave() {
        waitForGameThreads();
        assertTrue(!saveFile().exists() || saveFile().delete());
        if (keptFile().exists()) {
            assertTrue(keptFile().renameTo(saveFile()));
        }
    }

    private static File saveFile() {
        return new File(ApplicationProvider.getApplicationContext().getNoBackupFilesDir(), SaveFile.NAME);
    }

    private static File keptFile() {
        return new File(saveFile().getPath() + ".kept");
    }

    /** 終わったゲームが保存を書き終えるまで待つ */
    private static void waitForGameThreads() {
        for (int i = 0; i < 100; i++) {
            if (Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.getName().equals("State"))) {
                return;
            }
            SystemClock.sleep(50);
        }
        fail("ゲームのスレッドが終わらない");
    }

    @Test
    public void 初期画面からプライバシーポリシーを開ける() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addDataScheme("https");
        filter.addDataAuthority("github.com", null);
        // ブラウザーは実際には開かず、開こうとしたことだけを確かめる
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(filter, null, true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPhase(scenario, Screen.Phase.TITLE);
            scenario.onActivity(a -> {
                View button = a.findViewById(R.id.privacy);
                assertEquals(View.VISIBLE, button.getVisibility());
                assertTrue("ボタン全体が画面に見えている", button.getGlobalVisibleRect(new Rect()));
                button.performClick();
            });
            assertEquals(1, monitor.getHits());
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> assertEquals(View.GONE, a.findViewById(R.id.privacy).getVisibility()));
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void アプリを終了しても続きから遊べる() {
        OrderData[] order = new OrderData[1];
        List<String> places = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            int[] rates = {0, 0, 7, 0, 0, 0, 0, 0, 0, 2};
            scenario.onActivity(a -> state(a).action(rates));
            waitForOrder(scenario, now -> Arrays.equals(now.getRates(), rates));
            scenario.onActivity(a -> {
                Screen screen = game(a).getScreen().getValue();
                order[0] = screen.order;
                screen.map.places.forEach(p -> places.add(p.title + p.x + "," + p.y + p.technic + p.country));
                screen.lines.forEach(line -> lines.add(line.text));
            });
        }
        waitForGameThreads();

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPhase(scenario, Screen.Phase.TITLE);
            scenario.onActivity(a -> {
                assertEquals("ターン1", game(a).getScreen().getValue().saved);
                assertEquals(View.VISIBLE, a.findViewById(R.id.start_buttons).getVisibility());
                a.findViewById(R.id.start_continue).performClick();
            });
            waitForPhase(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                Screen screen = game(a).getScreen().getValue();
                assertArrayEquals(order[0].getRates(), screen.order.getRates());
                assertEquals(order[0].money, screen.order.money);
                assertEquals(order[0].people.get(0).selection, screen.order.people.get(0).selection);
                assertEquals(order[0].people.get(0).icon, screen.order.people.get(0).icon);
                assertEquals(places, screen.map.places.stream()
                        .map(p -> p.title + p.x + "," + p.y + p.technic + p.country).collect(Collectors.toList()));
                assertEquals(lines, screen.lines.stream().map(line -> line.text).collect(Collectors.toList()));
                a.findViewById(R.id.turn_end).performClick();
            });
            pressUntilMessage(scenario, "ナレーヌ「すべての国の行動方針が決定されました」");
        }
    }

    @Test
    public void 裏に回すと自動でも止まり_戻ると続く() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                a.findViewById(R.id.auto).performClick();
                game(a).action(State.ACTION_TYPE.SPEED_UP);
            });
            waitForActions(scenario);
            scenario.onActivity(a -> assertEquals(3, game(a).getState().getSpeedUpFlag()));
            GameViewModel[] game = new GameViewModel[1];
            scenario.onActivity(a -> game[0] = game(a));
            // moveToStateは、ウィンドウ表示の端末では裏に回らないので使わない
            MainActivity[] activity = new MainActivity[1];
            scenario.onActivity(a -> {
                activity[0] = a;
                a.moveTaskToBack(true);
            });
            waitForStarted(activity[0], false);
            SystemClock.sleep(500);
            Screen stopped = game[0].getScreen().getValue();
            assertTrue(saveFile().exists());
            SystemClock.sleep(1000);
            assertSame(stopped, game[0].getScreen().getValue());

            ActivityManager manager = activity[0].getSystemService(ActivityManager.class);
            manager.getAppTasks().stream()
                    .filter(task -> task.getTaskInfo().id == activity[0].getTaskId())
                    .forEach(ActivityManager.AppTask::moveToFront);
            waitForStarted(activity[0], true);
            SystemClock.sleep(1500);
            assertNotSame(stopped, game[0].getScreen().getValue());
        }
    }

    @Test
    public void 壊れた保存では最初からになる() throws IOException {
        Files.write(saveFile().toPath(), new byte[]{1, 2, 3});
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPhase(scenario, Screen.Phase.TITLE);
            scenario.onActivity(a -> {
                assertNull(game(a).getScreen().getValue().saved);
                assertEquals(View.VISIBLE, a.findViewById(R.id.start_new).getVisibility());
                assertEquals(View.GONE, a.findViewById(R.id.start_continue).getVisibility());
            });
        }
    }

    @Test
    public void 場面に合う音楽が鳴り_止めることもできる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Bgm[] bgm = new Bgm[1];
            boolean[] enabled = new boolean[1];
            scenario.onActivity(a -> {
                bgm[0] = game(a).bgm;
                enabled[0] = bgm[0].isEnabled();
            });
            assumeTrue("曲のファイルがない", bgm[0].isAvailable());
            try {
                scenario.onActivity(a -> bgm[0].setEnabled(true));
                waitForMusic(bgm[0], Bgm.Track.TITLE, true);
                pressUntil(scenario, Screen.Phase.MY_TURN);
                waitForMusic(bgm[0], Bgm.Track.TURN, true);
                scenario.onActivity(a -> bgm[0].setEnabled(false));
                waitForMusic(bgm[0], Bgm.Track.TURN, false);
                scenario.onActivity(a -> bgm[0].setEnabled(true));
                waitForMusic(bgm[0], Bgm.Track.TURN, true);

                MainActivity[] activity = new MainActivity[1];
                scenario.onActivity(a -> {
                    activity[0] = a;
                    a.moveTaskToBack(true);
                });
                waitForStarted(activity[0], false);
                waitForMusic(bgm[0], Bgm.Track.TURN, false);
                activity[0].getSystemService(ActivityManager.class).getAppTasks().stream()
                        .filter(task -> task.getTaskInfo().id == activity[0].getTaskId())
                        .forEach(ActivityManager.AppTask::moveToFront);
                waitForStarted(activity[0], true);
                waitForMusic(bgm[0], Bgm.Track.TURN, true);

                scenario.onActivity(a -> a.findViewById(R.id.turn_end).performClick());
                pressUntilMessage(scenario, "ナレーヌ「すべての国の行動方針が決定されました」");
                waitForMusic(bgm[0], Bgm.Track.MOVE, true);
            } finally {
                InstrumentationRegistry.getInstrumentation()
                        .runOnMainSync(() -> bgm[0].setEnabled(enabled[0]));
            }
        }
    }

    @Test
    public void 決着がつくと勝ち負けに合う音楽になる() {
        for (boolean win : new boolean[]{true, false}) {
            try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
                Bgm[] bgm = new Bgm[1];
                boolean[] enabled = new boolean[1];
                scenario.onActivity(a -> {
                    bgm[0] = game(a).bgm;
                    enabled[0] = bgm[0].isEnabled();
                });
                assumeTrue("曲のファイルがない", bgm[0].isAvailable());
                try {
                    scenario.onActivity(a -> bgm[0].setEnabled(true));
                    pressUntil(scenario, Screen.Phase.MY_TURN);
                    // 自分のターンの間は、ゲームのスレッドは待っている
                    for (EventContry country : state(scenario).getData().getContryList()) {
                        if (country.isPc() != win) {
                            new ArrayList<>(country.getLocationSet()).forEach(country::removeLocation);
                        }
                    }
                    scenario.onActivity(a -> a.findViewById(R.id.turn_end).performClick());
                    pressUntil(scenario, Screen.Phase.END);
                    waitForMusic(bgm[0], win ? Bgm.Track.WIN : Bgm.Track.LOSE, true);
                } finally {
                    InstrumentationRegistry.getInstrumentation()
                            .runOnMainSync(() -> bgm[0].setEnabled(enabled[0]));
                }
            }
        }
    }

    private static void waitForMusic(Bgm bgm, Bgm.Track track, boolean playing) {
        boolean[] done = new boolean[1];
        String[] now = new String[1];
        for (int i = 0; i < 100 && !done[0]; i++) {
            SystemClock.sleep(50);
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                done[0] = bgm.getTrack() == track && bgm.isPlaying() == playing;
                now[0] = bgm.getTrack() + " " + bgm.isPlaying();
            });
        }
        assertTrue(track + " " + playing + "にならない: " + now[0], done[0]);
    }

    private static void waitForStarted(MainActivity activity, boolean started) {
        for (int i = 0; i < 100; i++) {
            if (activity.getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED) == started) {
                return;
            }
            SystemClock.sleep(50);
        }
        fail(started ? "画面が戻らない" : "裏に回らない");
    }

    private static void waitForPhase(ActivityScenario<MainActivity> scenario, Screen.Phase goal) {
        AtomicReference<Screen.Phase> phase = new AtomicReference<>();
        for (int i = 0; i < 200 && phase.get() != goal; i++) {
            SystemClock.sleep(50);
            scenario.onActivity(a -> phase.set(game(a).getScreen().getValue().phase));
        }
        assertEquals(goal, phase.get());
    }

    @Test
    public void ターンを終了でき_画面を作り直しても続く() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            State before = state(scenario);
            CharSequence message = message(scenario);

            scenario.recreate();
            assertSame(before, state(scenario));
            assertEquals(message.toString(), message(scenario).toString());

            // 連打しても、次の自分のターンは飛ばされない
            scenario.onActivity(a -> {
                a.findViewById(R.id.turn_end).performClick();
                a.findViewById(R.id.turn_end).performClick();
            });
            pressUntil(scenario, Screen.Phase.STORY);
            pressUntil(scenario, Screen.Phase.MY_TURN);
        }
    }

    @Test
    public void 天下が統一されるとスタッフロールが流れ_押すと最初の画面に戻る() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            State before = state(scenario);
            // 2つ目の国が、すべての地域を手に入れた状態にする
            List<EventContry> countries = before.getData().getContryList();
            countries.forEach(country -> new ArrayList<>(country.getLocationSet()).forEach(country::removeLocation));
            before.getData().getLocationSet().forEach(countries.get(1)::addLocation);
            scenario.onActivity(a -> a.findViewById(R.id.turn_end).performClick());
            pressUntil(scenario, Screen.Phase.END);
            SystemClock.sleep(1500);
            float[] position = new float[1];
            scenario.onActivity(a -> {
                CreditsView credits = a.findViewById(R.id.credits);
                assertTrue(credits.isShown());
                position[0] = credits.getPosition();
                assertTrue(0 < position[0]);
                // 途中で押しても終わらない
                credits.performClick();
                assertTrue(game(a).getScreen().getValue().credits);
                credits.setPosition(20);
            });

            // 画面を作り直しても、続きから流れる
            scenario.recreate();
            scenario.onActivity(a -> {
                CreditsView credits = a.findViewById(R.id.credits);
                assertTrue(20 <= credits.getPosition());
                credits.setPosition(credits.getEnd() - 0.5f);
            });
            SystemClock.sleep(1500);
            scenario.onActivity(a -> {
                CreditsView credits = a.findViewById(R.id.credits);
                assertTrue(credits.isFinished());
                assertTrue(credits.isShown());
                // 最後に止まるまで、曲が鳴り続ける
                Bgm bgm = game(a).bgm;
                assertEquals(Bgm.Track.LOSE, bgm.getTrack());
                assertEquals(bgm.isEnabled() && bgm.isAvailable(), bgm.isPlaying());
                credits.performClick();
            });
            waitForPhase(scenario, Screen.Phase.TITLE);
            assertNotSame(before, state(scenario));
            assertFalse(saveFile().exists());
            scenario.onActivity(a -> {
                assertNull(game(a).getScreen().getValue().saved);
                assertEquals(View.GONE, a.findViewById(R.id.credits).getVisibility());
                assertTrue(a.findViewById(R.id.start_new).isShown());
            });
        }
    }

    @Test
    public void おにで始めると_ログの音を鳴らしながら次のターンまで進む() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPhase(scenario, Screen.Phase.TITLE);
            scenario.onActivity(a -> game(a).startNew(State.LEVEL.ONI));
            SystemClock.sleep(500);
            // 最初の説明の間も、自動が効く
            scenario.onActivity(a -> {
                a.findViewById(R.id.auto).performClick();
                game(a).action(State.ACTION_TYPE.SPEED_UP);
            });
            waitForPhase(scenario, Screen.Phase.STORY);
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                assertEquals(State.LEVEL.ONI, game(a).getState().getLevel());
                assertTrue(0 < game(a).sounds.lineCount);
                a.findViewById(R.id.turn_end).performClick();
            });
            pressUntil(scenario, Screen.Phase.STORY);
            pressUntil(scenario, Screen.Phase.MY_TURN);
        }
    }

    @Test
    public void 敗戦したら最初から遊べる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            State before = state(scenario);
            // 自国の領土をなくして、敗戦の条件を満たす
            EventContry mine = before.getData().getContryList().get(0);
            for (EventLocation location : new ArrayList<>(mine.getLocationSet())) {
                mine.removeLocation(location);
            }
            scenario.onActivity(a -> a.findViewById(R.id.turn_end).performClick());
            pressUntil(scenario, Screen.Phase.END);

            scenario.onActivity(a -> a.findViewById(R.id.turn_end).performClick());
            pressUntil(scenario, Screen.Phase.TITLE);
            assertNotSame(before, state(scenario));
            pressUntil(scenario, Screen.Phase.STORY);
        }
    }

    @Test
    public void ミニイベントの画像が出て_次のメッセージで消える() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                State state = game(a).getState();
                state.addMessage(Message.TYPE.FRIEND, "攻撃", GameConst.EVENT_ATTACK, null);
                state.addMessage(Message.TYPE.FRIEND, "終わり", null, null);
            });
            pressUntilMessage(scenario, "攻撃");
            assertTrue(hasMiniEvent(scenario));
            waitForLayout(scenario);
            // 絵はマップに重ならず、見える大きさで下に出る
            scenario.onActivity(a -> {
                Rect map = new Rect();
                Rect event = new Rect();
                assertTrue(a.findViewById(R.id.map_panel).getGlobalVisibleRect(map));
                assertTrue(a.findViewById(R.id.mini_event).getGlobalVisibleRect(event));
                assertTrue(map.bottom <= event.top);
                assertTrue(80 * a.getResources().getDisplayMetrics().density <= event.height());
            });
            pressUntilMessage(scenario, "終わり");
            assertFalse(hasMiniEvent(scenario));
        }
    }

    @Test
    public void マップで地域を選んで動かせる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            waitForLayout(scenario);

            // 全体を囲むと、すべて選ばれる
            scenario.onActivity(a -> {
                View map = a.findViewById(R.id.map);
                drag(map, 1, 1, map.getWidth() - 1, map.getHeight() - 1);
            });
            waitForMap(scenario, map -> selected(map).size() == map.places.size());

            // タップすると、その1つだけが選ばれる
            scenario.onActivity(a -> {
                MapView map = a.findViewById(R.id.map);
                drag(map, map.viewX(0), map.viewY(0), map.viewX(0), map.viewY(0));
            });
            waitForMap(scenario, map -> selected(map).size() == 1);

            // 選んだ地域をなぞると、指を離した位置に動く。端では余白が残る
            AtomicReference<EventLocation> target = new AtomicReference<>();
            scenario.onActivity(a -> {
                MapView map = a.findViewById(R.id.map);
                List<MapData.Place> places = game(a).getScreen().getValue().map.places;
                MapData.Place place = selected(game(a).getScreen().getValue().map).get(0);
                target.set(place.location);
                int index = places.indexOf(place);
                drag(map, map.viewX(index), map.viewY(index), map.getWidth(), map.getHeight() / 2f);
            });
            waitForMap(scenario, map -> selected(map).size() == 1
                    && selected(map).get(0).location == target.get()
                    && selected(map).get(0).x == GameConst.WINDOW_MAP_X - 4
                    && Math.abs(selected(map).get(0).y - GameConst.WINDOW_MAP_Y / 2) <= 1);
        }
    }

    @Test
    public void 行動の割合を決めて反映できる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            AtomicReference<OrderData> before = new AtomicReference<>();
            int fight = 2;
            scenario.onActivity(a -> {
                before.set(game(a).getScreen().getValue().order);
                a.findViewById(R.id.order).performClick();
                for (int i = 0; i < before.get().getRates().length; i++) {
                    press(a, i, R.id.order_minus, 10);
                }
                press(a, fight, R.id.order_plus, 4);
            });
            // 画面を作り直しても、編集中の割合が残る
            scenario.recreate();
            scenario.onActivity(a -> sheet(a).findViewById(R.id.order_apply).performClick());
            waitForOrder(scenario, order -> order.getRates()[fight] == 4
                    && Arrays.stream(order.getRates()).sum() == 4);
            // 何度反映しても、収入は増えない
            for (int i = 0; i < 3; i++) {
                scenario.onActivity(a -> sheet(a).findViewById(R.id.order_apply).performClick());
            }
            SystemClock.sleep(500);
            waitForOrder(scenario, order -> order.money == before.get().money);

            // すべて0なら、おまかせの割合になる
            scenario.onActivity(a -> {
                press(a, fight, R.id.order_minus, 4);
                sheet(a).findViewById(R.id.order_apply).performClick();
            });
            waitForOrder(scenario, order -> 1 < Arrays.stream(order.getRates()).filter(r -> 0 < r).count());

            // ターンが終わると閉じる
            scenario.onActivity(a -> game(a).action(State.ACTION_TYPE.TURN_END));
            AtomicReference<Boolean> closed = new AtomicReference<>(false);
            for (int i = 0; i < 60 && !closed.get(); i++) {
                SystemClock.sleep(50);
                scenario.onActivity(a -> closed.set(
                        a.getSupportFragmentManager().findFragmentByTag("OrderSheet") == null));
            }
            assertTrue(closed.get());
        }
    }

    @Test
    public void 仲間を選んで行動と移動先を決められる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> a.findViewById(R.id.people).performClick());
            waitForLayout(scenario);
            AtomicReference<PersonData> person = new AtomicReference<>();
            scenario.onActivity(a -> {
                person.set(game(a).getScreen().getValue().order.people.get(0));
                RecyclerView list = a.getSupportFragmentManager().findFragmentByTag("PeopleSheet")
                        .requireView().findViewById(R.id.people_list);
                list.findViewHolderForAdapterPosition(0).itemView.performClick();
            });
            // 選んだ人の顔が、マップにも出る
            waitForMap(scenario, map -> 0 <= map.personPlace
                    && map.places.get(map.personPlace).location == person.get().location);

            // 1人の画面と一覧は、画面を作り直しても残る
            scenario.recreate();
            scenario.onActivity(a -> {
                assertNotNull(a.getSupportFragmentManager().findFragmentByTag("PeopleSheet"));
                assertNotNull(a.getSupportFragmentManager().findFragmentByTag("PersonSheet"));
            });

            State[] state = new State[1];
            SelectionData fight = SelectionData.getSignatureToSelectionData(SelectionData.SG.FT);
            SelectionData rest = SelectionData.getSignatureToSelectionData(SelectionData.SG.SL);
            List<EventLocation> around = new ArrayList<>(person.get().location.getLocationSet());
            EventLocation next = around.get(0);
            scenario.onActivity(a -> {
                state[0] = game(a).getState();
                state[0].setSelection(person.get().person, fight);
                state[0].setToLocation(person.get().person, next);
            });
            waitForOrder(scenario, order -> order.people.get(0).selection == fight
                    && order.people.get(0).toLocation == next);
            scenario.onActivity(a -> {
                View view = a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView();
                assertTrue(checked(view).startsWith(next.getTitle()));
                assertEquals(around.size() + 1,
                        ((Spinner) view.findViewById(R.id.person_choices)).getCount());
                // 移動先を選ぶ間も、マップは見えている
                assertFalse(Rect.intersects(screenRect(a.findViewById(R.id.map_panel)), screenRect(view)));
            });

            // マップの印を押しても選べる。候補でない地域は選べない
            EventLocation last = around.get(around.size() - 1);
            state[0].setToLocation(person.get().person, null);
            waitForOrder(scenario, order -> order.people.get(0).toLocation == null);
            tapMap(scenario, person.get().location);
            tapMap(scenario, last);
            waitForOrder(scenario, order -> order.people.get(0).toLocation == last);
            assertEquals(Sounds.Kind.OK, sounds(scenario).last);

            // 「にげる」では、敵がいる地域は選べない
            com.github.tand0.daijabako2.util.EventPerson foe = state[0].getData().getContryList().get(1).getArivePersonList().get(0);
            EventLocation foePlace = foe.getLocation();
            foe.setLocation(last);
            SelectionData run = SelectionData.getSignatureToSelectionData(SelectionData.SG.RA);
            state[0].setSelection(person.get().person, run);
            waitForOrder(scenario, order -> order.people.get(0).selection == run);
            scenario.onActivity(a -> {
                PersonData now = game(a).getScreen().getValue().order.people.get(0);
                assertFalse(now.nextLocations.contains(last));
                assertEquals(now.nextLocations.size() + 1, ((Spinner) a.getSupportFragmentManager()
                        .findFragmentByTag("PersonSheet").requireView().findViewById(R.id.person_choices)).getCount());
            });
            foe.setLocation(foePlace);

            // 外交では、相手の国を選べる
            SelectionData friend = SelectionData.getSignatureToSelectionData(SelectionData.SG.HN);
            state[0].setSelection(person.get().person, friend);
            waitForOrder(scenario, order -> order.people.get(0).selection == friend);
            EventContry partner = state[0].getData().getContryList().get(2);
            scenario.onActivity(a -> {
                Spinner choices = a.getSupportFragmentManager().findFragmentByTag("PersonSheet")
                        .requireView().findViewById(R.id.person_choices);
                assertEquals(5, choices.getCount());
                choices.setSelection(2);
            });
            waitForOrder(scenario, order -> order.people.get(0).toContry == partner);
            scenario.onActivity(a -> assertTrue(checked(a.getSupportFragmentManager()
                    .findFragmentByTag("PersonSheet").requireView()).startsWith(partner.getTitle())));

            // 足りないものがある行動には、それが書いてある
            SelectionData grow = SelectionData.getSignatureToSelectionData(SelectionData.SG.AD);
            state[0].setSelection(person.get().person, grow);
            waitForOrder(scenario, order -> order.people.get(0).selection == grow);
            scenario.onActivity(a -> {
                PersonData now = game(a).getScreen().getValue().order.people.get(0);
                View view = a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView();
                boolean lack = now.technic < now.person.getNeedTecnic();
                assertEquals(lack, ((TextView) view.findViewById(R.id.person_select)).getText().toString()
                        .contains("(治安不足)"));
                assertEquals(lack ? View.VISIBLE : View.GONE,
                        view.findViewById(R.id.person_warning).getVisibility());
            });

            // 休憩では移動しない。移動先も選べない
            state[0].setSelection(person.get().person, rest);
            state[0].setToLocation(person.get().person, next);
            SystemClock.sleep(300);
            waitForOrder(scenario, order -> order.people.get(0).selection == rest
                    && order.people.get(0).toLocation == null);
            waitForOrder(scenario, order -> order.people.get(0).toContry == null);
            scenario.onActivity(a -> {
                View view = a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView();
                assertEquals(View.GONE, view.findViewById(R.id.person_choices).getVisibility());
                view.findViewById(R.id.person_close).performClick();
            });
            assertEquals(Sounds.Kind.CANCEL, sounds(scenario).last);
        }
    }

    @Test
    public void 一覧を見て_動かす国を増やせる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            AtomicReference<EventLocation> home = new AtomicReference<>();
            scenario.onActivity(a -> {
                home.set(game(a).getScreen().getValue().order.people.get(0).location);
                state(a).action(Collections.singletonList(home.get()), null);
            });
            waitForMap(scenario, map -> selected(map).size() == 1);
            scenario.onActivity(a -> a.findViewById(R.id.tables).performClick());
            // 最初は選択人の一覧が開く
            SystemClock.sleep(300);
            scenario.onActivity(a -> assertEquals(TablesSheet.Table.PEOPLE.ordinal(),
                    ((TabLayout) tables(a).findViewById(R.id.table_tabs)).getSelectedTabPosition()));

            TableData[] data = new TableData[1];
            scenario.onActivity(a -> data[0] = game(a).getScreen().getValue().tables);
            int[] counts = {data[0].countries.size(), 1, data[0].places.size(), 1,
                    home.get().getLocationSet().size(), 1};
            for (int i = 0; i < counts.length; i++) {
                int tab = i;
                scenario.onActivity(a -> {
                    TabLayout tabs = tables(a).findViewById(R.id.table_tabs);
                    tabs.selectTab(tabs.getTabAt(tab));
                    RecyclerView list = tables(a).findViewById(R.id.table_list);
                    assertEquals("表" + tab, counts[tab], list.getAdapter().getItemCount());
                });
            }

            // 表を切り替えても、タブの位置は動かない
            Set<Integer> tops = new HashSet<>();
            for (int i = 0; i < counts.length; i++) {
                int tab = i;
                scenario.onActivity(a -> {
                    TabLayout tabs = tables(a).findViewById(R.id.table_tabs);
                    tabs.selectTab(tabs.getTabAt(tab));
                });
                SystemClock.sleep(700);
                scenario.onActivity(a -> {
                    int[] position = new int[2];
                    tables(a).findViewById(R.id.table_tabs).getLocationOnScreen(position);
                    tops.add(position[1]);
                });
            }
            assertEquals(tops.toString(), 1, tops.size());

            // 開いていた表は、画面を作り直しても変わらない
            scenario.recreate();
            scenario.onActivity(a -> assertEquals(counts.length - 1,
                    ((TabLayout) tables(a).findViewById(R.id.table_tabs)).getSelectedTabPosition()));

            // 1つ目の国も切り替えられるが、自分で動かす国がなくなる切り替えはできない
            scenario.onActivity(a -> {
                state(a).setPc(data[0].countries.get(1).contry, true);
                state(a).setPc(data[0].countries.get(0).contry, false);
                state(a).setPc(data[0].countries.get(1).contry, false);
            });
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            for (int i = 0; i < 60 && !done.get(); i++) {
                SystemClock.sleep(50);
                scenario.onActivity(a -> {
                    List<TableData.Country> now = game(a).getScreen().getValue().tables.countries;
                    done.set(!now.get(0).mine && now.get(1).mine);
                });
            }
            assertTrue(done.get());
        }
    }

    @Test
    public void 自動にすると次の自分のターンまで進んで止まる() {
        boolean[] marked = new boolean[1];
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                a.findViewById(R.id.auto).performClick();
                game(a).action(State.ACTION_TYPE.SPEED_UP);
            });
            waitForActions(scenario);
            scenario.onActivity(a -> assertEquals(3, game(a).getState().getSpeedUpFlag()));
            scenario.onActivity(a -> {
                // 自動の間は、ボタンに印が付く
                game(a).getScreen().observe(a, screen -> marked[0] |= screen.auto
                        && ((TextView) a.findViewById(R.id.auto)).getText().toString().startsWith("✓"));
            });
            // 何も押さずに、次の自分のターンまで進んで止まる(先に決着がつくこともある)
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            for (int i = 0; i < 400 && !done.get(); i++) {
                SystemClock.sleep(100);
                scenario.onActivity(a -> {
                    Screen screen = game(a).getScreen().getValue();
                    done.set((screen.phase == Screen.Phase.MY_TURN && screen.title.startsWith("ターン2"))
                            || screen.phase == Screen.Phase.END);
                });
            }
            assertTrue(done.get());
            assertTrue(marked[0]);
            SystemClock.sleep(500);
            scenario.onActivity(a -> {
                Screen screen = game(a).getScreen().getValue();
                if (screen.phase != Screen.Phase.END) {
                    assertEquals(Screen.Phase.MY_TURN, screen.phase);
                    assertFalse(screen.auto);
                    assertEquals(0, screen.speed);
                    assertEquals("自動", ((TextView) a.findViewById(R.id.auto)).getText().toString());
                    // だれかがいる地域には、人の名前がある
                    assertTrue(screen.map.places.stream().allMatch(place ->
                            (place.person != null) == (0 < place.friends + place.enemies)));
                }
            });
        }
    }

    private static State state(MainActivity a) {
        return game(a).getState();
    }

    private static View tables(MainActivity a) {
        return a.getSupportFragmentManager().findFragmentByTag("TablesSheet").requireView();
    }

    private static View sheet(MainActivity a) {
        return a.getSupportFragmentManager().findFragmentByTag("OrderSheet").requireView();
    }

    private static void press(MainActivity a, int row, int buttonId, int times) {
        View button = ((ViewGroup) sheet(a).findViewById(R.id.order_rows))
                .getChildAt(row).findViewById(buttonId);
        for (int i = 0; i < times && button.isEnabled(); i++) {
            button.performClick();
        }
    }

    private static void waitForOrder(ActivityScenario<MainActivity> scenario, Predicate<OrderData> goal) {
        AtomicReference<Boolean> done = new AtomicReference<>(false);
        for (int i = 0; i < 60 && !done.get(); i++) {
            SystemClock.sleep(50);
            scenario.onActivity(a -> done.set(goal.test(game(a).getScreen().getValue().order)));
        }
        assertTrue("行動方針が期待した状態にならない", done.get());
    }

    private static List<MapData.Place> selected(MapData map) {
        return map.places.stream().filter(place -> place.selected).collect(Collectors.toList());
    }

    private static void drag(View view, float x1, float y1, float x2, float y2) {
        long time = SystemClock.uptimeMillis();
        float[][] steps = {{x1, y1}, {(x1 + x2) / 2, (y1 + y2) / 2}, {x2, y2}, {x2, y2}};
        int[] actions = {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP};
        for (int i = 0; i < steps.length; i++) {
            MotionEvent event = MotionEvent.obtain(
                    time, time + i * 10, actions[i], steps[i][0], steps[i][1], 0);
            view.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    private static void waitForLayout(ActivityScenario<MainActivity> scenario) {
        AtomicReference<Integer> width = new AtomicReference<>(0);
        for (int i = 0; i < 100 && width.get() == 0; i++) {
            SystemClock.sleep(50);
            scenario.onActivity(a -> width.set(a.findViewById(R.id.map).getWidth()));
        }
        assertTrue(0 < width.get());
    }

    private static void waitForMap(ActivityScenario<MainActivity> scenario, Predicate<MapData> goal) {
        AtomicReference<Boolean> done = new AtomicReference<>(false);
        for (int i = 0; i < 60 && !done.get(); i++) {
            SystemClock.sleep(50);
            scenario.onActivity(a -> done.set(goal.test(game(a).getScreen().getValue().map)));
        }
        assertTrue("マップが期待した状態にならない", done.get());
    }

    /** 押したボタンがすべて処理されるまで待つ。溜まった「＞」で、先まで進んでしまうのを防ぐ */
    private static void waitForActions(ActivityScenario<MainActivity> scenario) {
        State state = state(scenario);
        if (state == null) {
            SystemClock.sleep(20); // 読み込み中
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        state.setPaused(false, latch::countDown);
        try {
            assertTrue("操作が処理されない", latch.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void 一覧を開いたままマップを見て選べる() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            waitForLayout(scenario);
            scenario.onActivity(a -> {
                state(a).action(Collections.emptyList(), null);
                a.findViewById(R.id.tables).performClick();
            });
            SystemClock.sleep(1000);
            scenario.onActivity(a -> {
                // 一覧は、マップと切り替えボタンに重ならない
                Rect map = screenRect(a.findViewById(R.id.map_panel));
                Rect sheet = screenRect(tables(a));
                assertFalse(map + " " + sheet, Rect.intersects(map, sheet));
                assertTrue(200 * a.getResources().getDisplayMetrics().density < sheet.height());

                // 一覧の外側を押すと、マップに伝わる
                MapView view = a.findViewById(R.id.map);
                Rect place = screenRect(view);
                View outside = tables(a).getRootView()
                        .findViewById(com.google.android.material.R.id.touch_outside);
                long now = SystemClock.uptimeMillis();
                for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                    MotionEvent event = MotionEvent.obtain(now, now, action,
                            place.left + view.viewX(3), place.top + view.viewY(3), 0);
                    outside.dispatchTouchEvent(event);
                    event.recycle();
                }
            });
            waitForMap(scenario, map -> selected(map).size() == 1 && map.places.get(3).selected);

            // 行を押しても一覧は開いたままで、マップの選択が変わる
            scenario.onActivity(a -> {
                TabLayout tabs = tables(a).findViewById(R.id.table_tabs);
                tabs.selectTab(tabs.getTabAt(TablesSheet.Table.ALL.ordinal()));
            });
            SystemClock.sleep(500);
            scenario.onActivity(a -> ((RecyclerView) tables(a).findViewById(R.id.table_list))
                    .getChildAt(0).performClick());
            waitForMap(scenario, map -> selected(map).size() == 1 && map.places.get(0).selected);
            scenario.onActivity(a -> assertTrue(tables(a).isShown()));
        }
    }

    private static String checked(View view) {
        return ((Spinner) view.findViewById(R.id.person_choices)).getSelectedItem().toString();
    }

    private static Sounds sounds(ActivityScenario<MainActivity> scenario) {
        Sounds[] sounds = new Sounds[1];
        scenario.onActivity(a -> sounds[0] = game(a).sounds);
        return sounds[0];
    }

    /** 人物の画面を開いたまま、マップの地域を押す */
    private static void tapMap(ActivityScenario<MainActivity> scenario, EventLocation location) {
        scenario.onActivity(a -> {
            MapView view = a.findViewById(R.id.map);
            Rect rect = screenRect(view);
            List<MapData.Place> places = game(a).getScreen().getValue().map.places;
            int index = 0;
            while (places.get(index).location != location) {
                index++;
            }
            View outside = a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView()
                    .getRootView().findViewById(com.google.android.material.R.id.touch_outside);
            long now = SystemClock.uptimeMillis();
            for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                MotionEvent event = MotionEvent.obtain(now, now, action,
                        rect.left + view.viewX(index), rect.top + view.viewY(index), 0);
                outside.dispatchTouchEvent(event);
                event.recycle();
            }
        });
        SystemClock.sleep(200);
    }

    private static Rect screenRect(View view) {
        int[] position = new int[2];
        view.getLocationOnScreen(position);
        return new Rect(position[0], position[1],
                position[0] + view.getWidth(), position[1] + view.getHeight());
    }

    /** 最後のメッセージが指定の文になるまで「＞」を押す */
    private static void pressUntilMessage(ActivityScenario<MainActivity> scenario, String goal) {
        for (int i = 0; i < 100; i++) {
            if (message(scenario).toString().endsWith("\n" + goal)) {
                return;
            }
            scenario.onActivity(a -> a.findViewById(R.id.next).performClick());
            waitForActions(scenario);
        }
        fail(goal + "が表示されない");
    }

    private static boolean hasMiniEvent(ActivityScenario<MainActivity> scenario) {
        AtomicReference<Boolean> shown = new AtomicReference<>();
        scenario.onActivity(a -> shown.set(
                game(a).getScreen().getValue().miniEvent != null
                        && ((ImageView) a.findViewById(R.id.mini_event)).getDrawable()
                                instanceof BitmapDrawable
                        && ((BitmapDrawable) ((ImageView) a.findViewById(R.id.mini_event))
                                .getDrawable()).getBitmap() != null));
        return shown.get();
    }

    /** 指定の段階になるまで「＞」を押し続ける */
    private static void pressUntil(ActivityScenario<MainActivity> scenario, Screen.Phase goal) {
        long limit = System.currentTimeMillis() + TIMEOUT_MS;
        AtomicReference<Screen.Phase> phase = new AtomicReference<>();
        while (System.currentTimeMillis() < limit) {
            scenario.onActivity(a -> {
                phase.set(game(a).getScreen().getValue().phase);
                View next = a.findViewById(R.id.next);
                if (phase.get() != goal && phase.get() == Screen.Phase.TITLE) {
                    game(a).startNew(State.LEVEL.NORMAL);
                } else if (phase.get() != goal && next.isEnabled()) {
                    next.performClick();
                }
            });
            if (phase.get() == goal) {
                return;
            }
            waitForActions(scenario);
        }
        fail(goal + "にならない。現在は" + phase.get());
    }

    private static State state(ActivityScenario<MainActivity> scenario) {
        AtomicReference<State> state = new AtomicReference<>();
        scenario.onActivity(a -> state.set(game(a).getState()));
        return state.get();
    }

    private static CharSequence message(ActivityScenario<MainActivity> scenario) {
        AtomicReference<CharSequence> text = new AtomicReference<>();
        scenario.onActivity(a -> text.set(((TextView) a.findViewById(R.id.message)).getText()));
        return text.get();
    }

    private static GameViewModel game(MainActivity activity) {
        return new ViewModelProvider(activity).get(GameViewModel.class);
    }
}
