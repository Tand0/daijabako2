package com.github.tand0.daijabako2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.github.tand0.daijabako2.util.EventContry;
import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.Message;
import com.github.tand0.daijabako2.util.State;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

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
            pressUntilMessage(scenario, "終わり");
            assertFalse(hasMiniEvent(scenario));
        }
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
