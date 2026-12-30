package com.github.tand0.daijabako2;

import android.app.Application;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.github.tand0.daijabako2.util.GameConst;
import com.github.tand0.daijabako2.util.GameView;
import com.github.tand0.daijabako2.util.Message;
import com.github.tand0.daijabako2.util.State;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/**
 * ゲームを別スレッドで動かし、画面の内容を知らせる。
 * 画面が回転して作り直されても、ゲームは続く。
 */
public class GameViewModel extends AndroidViewModel {

    private static final int MAX_LINES = 50;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Screen> screen = new MutableLiveData<>(Screen.LOADING);
    private Session session;
    /** 画面どうしで使い回す画像 */
    final AssetImages images;

    public GameViewModel(@NonNull Application application) {
        super(application);
        images = new AssetImages(application);
        restart();
    }

    LiveData<Screen> getScreen() {
        return screen;
    }

    /** 進行中のゲーム(読み込み中はnull) */
    State getState() {
        return session == null ? null : session.state;
    }

    /** 最初から始める */
    void restart() {
        stop();
        screen.setValue(Screen.LOADING);
        session = new Session();
        session.thread.start();
    }

    /** ボタンの操作をゲームに伝える */
    void action(State.ACTION_TYPE type) {
        State state = getState();
        if (state != null) {
            state.action(type);
        }
    }

    @Override
    protected void onCleared() {
        stop();
    }

    private void stop() {
        if (session != null) {
            session.thread.interrupt();
            session = null;
        }
    }

    /** ゲーム1回分。GameViewのメソッドはゲームのスレッドから呼ばれる */
    private final class Session implements GameView {

        final Thread thread = new Thread(this::play, "State");
        /** UIスレッドでだけ読み書きする */
        State state;

        // 以下はゲームのスレッドでだけ使う
        private State game;
        private final Deque<Screen.Line> lines = new ArrayDeque<>();
        private String title = "";
        private String miniEvent;
        private String bigEvent;
        private final MapTerrain mapTerrain = new MapTerrain();
        private Bitmap terrain;
        private boolean mapVisible;

        private void play() {
            try {
                game = new State(this, GameData.load(getApplication()));
            } catch (IOException e) {
                Log.e("GameViewModel", "ゲームデータを読み込めません", e);
                onUi(() -> screen.setValue(Screen.ERROR));
                return;
            }
            game.run();
        }

        @Override
        public void createFrame(State state) {
            onUi(() -> this.state = state);
        }

        @Override
        public void addMessage(Message.TYPE type, String title, String message,
                               String miniEvent, String bigEvent) {
            lines.addLast(new Screen.Line(type, message));
            if (MAX_LINES < lines.size()) {
                lines.removeFirst();
            }
            this.title = title;
            this.miniEvent = emptyToNull(miniEvent);
            this.bigEvent = emptyToNull(bigEvent);
            // この直後に必ずshowBaseが呼ばれるので、表示はそこで行う
        }

        @Override
        public void showBase(boolean bigEvent, boolean showTable, boolean showSelect) {
            Screen next = createScreen();
            onUi(() -> screen.setValue(next));
        }

        @Override
        public void updateTableValue() {
            // 一覧はshowBaseのたびに作るので、ここですることはない
        }

        @Override
        public void changeMap() {
            mapTerrain.change();
            terrain = Bitmap.createBitmap(mapTerrain.getPixels(),
                    MapTerrain.WIDTH, MapTerrain.HEIGHT, Bitmap.Config.ARGB_8888);
        }

        @Override
        public void showMap() {
            // この直後に必ずaddMessageとshowBaseが呼ばれるので、表示はそこで行う
            mapVisible = true;
        }

        private Screen createScreen() {
            Screen.Phase phase = Screen.Phase.STORY;
            String background = GameConst.BACK_NORMAL;
            String figure = bigEvent != null ? bigEvent : GameConst.NARRATOR;
            MapData map = mapVisible && bigEvent == null ? MapData.of(game, terrain) : null;
            OrderData order = null;
            switch (game.getNow()) {
                case START_PRE:
                case START:
                case START_POST:
                    phase = Screen.Phase.TITLE;
                    figure = null;
                    break;
                case MAP_MOVE:
                    map = MapData.terrainOnly(terrain);
                    break;
                case SELECT_CONT_WAIT:
                    phase = Screen.Phase.MY_TURN;
                    order = OrderData.of(game.getMyContry());
                    break;
                case MOVE_PRE:
                case MOVE_PERSOPN_PRE:
                case MOVE_PERSON:
                case MOVE_PERSON_POST:
                case MOVE_POST:
                    background = GameConst.BACK_MOVE;
                    break;
                case END:
                    phase = Screen.Phase.END;
                    break;
                default:
            }
            TableData tables = null;
            if (phase == Screen.Phase.MY_TURN || phase == Screen.Phase.END) {
                tables = TableData.of(game, map != null ? map : MapData.of(game, terrain));
            }
            return new Screen(phase, background, figure, miniEvent, map, order, tables, title,
                    new ArrayList<>(lines), game.getSpeedUpFlag(), game.isAuto());
        }

        private String emptyToNull(String text) {
            return text == null || text.isEmpty() ? null : text;
        }

        /** UIスレッドで実行し、終わるまで待つ。終了済みのゲームからの呼び出しは無視する */
        private void onUi(Runnable action) {
            FutureTask<Void> task = new FutureTask<>(() -> {
                if (session == this) {
                    action.run();
                }
            }, null);
            mainHandler.post(task);
            try {
                task.get();
            } catch (InterruptedException e) {
                // State.run()が次の待ちで終われるように、割り込みを残す
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                throw new IllegalStateException(e.getCause());
            }
        }
    }
}
