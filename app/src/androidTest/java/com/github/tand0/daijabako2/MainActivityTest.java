package com.github.tand0.daijabako2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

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

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** ボタンの操作だけでシナリオを進められることを確かめる */
@RunWith(AndroidJUnit4.class)
public class MainActivityTest {

    private static final long TIMEOUT_MS = 40_000;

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
            EventLocation next = person.get().nextLocations.get(0);
            scenario.onActivity(a -> {
                state[0] = game(a).getState();
                state[0].setSelection(person.get().person, fight);
                state[0].setToLocation(person.get().person, next);
            });
            waitForOrder(scenario, order -> order.people.get(0).selection == fight
                    && order.people.get(0).toLocation == next);
            scenario.onActivity(a -> {
                View view = a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView();
                assertTrue(((TextView) view.findViewById(R.id.person_to)).getText().toString()
                        .contains(next.getTitle()));
            });

            // 休憩では移動しない。移動先も選べない
            state[0].setSelection(person.get().person, rest);
            state[0].setToLocation(person.get().person, next);
            SystemClock.sleep(300);
            waitForOrder(scenario, order -> order.people.get(0).selection == rest
                    && order.people.get(0).toLocation == null);
            scenario.onActivity(a -> assertEquals(View.GONE,
                    a.getSupportFragmentManager().findFragmentByTag("PersonSheet").requireView()
                            .findViewById(R.id.person_to).getVisibility()));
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

            // 2つ目の国は切り替えられ、1つ目の国は必ず自分で動かす
            scenario.onActivity(a -> {
                state(a).setPc(data[0].countries.get(1).contry, true);
                state(a).setPc(data[0].countries.get(0).contry, false);
            });
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            for (int i = 0; i < 60 && !done.get(); i++) {
                SystemClock.sleep(50);
                scenario.onActivity(a -> {
                    List<TableData.Country> now = game(a).getScreen().getValue().tables.countries;
                    done.set(now.get(0).mine && now.get(1).mine);
                });
            }
            assertTrue(done.get());
        }
    }

    @Test
    public void 自動にすると触らなくても進む() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            pressUntil(scenario, Screen.Phase.MY_TURN);
            scenario.onActivity(a -> {
                a.findViewById(R.id.auto).performClick();
                game(a).action(State.ACTION_TYPE.SPEED_UP);
                game(a).action(State.ACTION_TYPE.SPEED_UP);
            });
            // 何も押さずに、次のターンが終わって3ターン目に入る(先に決着がつくこともある)
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            for (int i = 0; i < 400 && !done.get(); i++) {
                SystemClock.sleep(100);
                scenario.onActivity(a -> {
                    Screen screen = game(a).getScreen().getValue();
                    assertTrue(screen.auto || screen.phase == Screen.Phase.END);
                    done.set(screen.title.startsWith("ターン3") || screen.phase == Screen.Phase.END);
                });
            }
            assertTrue(done.get());

            // 止めると、次の自分のターンで待つ
            scenario.onActivity(a -> {
                if (game(a).getScreen().getValue().phase != Screen.Phase.END) {
                    a.findViewById(R.id.auto).performClick();
                }
            });
            SystemClock.sleep(300);
            scenario.onActivity(a -> {
                Screen screen = game(a).getScreen().getValue();
                assertTrue(screen.phase == Screen.Phase.END || (!screen.auto && screen.speed == 0));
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

    /** 最後のメッセージが指定の文になるまで「＞」を押す */
    private static void pressUntilMessage(ActivityScenario<MainActivity> scenario, String goal) {
        for (int i = 0; i < 100; i++) {
            if (message(scenario).toString().endsWith("\n" + goal)) {
                return;
            }
            scenario.onActivity(a -> a.findViewById(R.id.next).performClick());
            SystemClock.sleep(200);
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
                if (phase.get() != goal && next.isEnabled()) {
                    next.performClick();
                }
            });
            if (phase.get() == goal) {
                return;
            }
            SystemClock.sleep(20);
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
