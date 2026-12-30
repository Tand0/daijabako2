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

import java.io.DataInputStream;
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
    /** 保存する内容の並びを変えたら増やす */
    private static final int SAVE_VERSION = 5;
    /** 難しさと同盟国がなかった版。足りない分は初めの値にして読む */
    private static final int OLD_SAVE_VERSION = 4;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Screen> screen = new MutableLiveData<>(Screen.LOADING);
    private final SaveFile saveFile;
    private Session session;
    /** スタッフロールの流れた行数。画面が作り直されても、続きから流す */
    float creditsPosition;
    /** 画面どうしで使い回す画像 */
    final AssetImages images;
    /** 音楽。画面が作り直されても鳴り続ける */
    final Bgm bgm;
    /** ボタンの音 */
    final Sounds sounds;

    public GameViewModel(@NonNull Application application) {
        super(application);
        images = new AssetImages(application);
        bgm = new Bgm(application);
        sounds = new Sounds(application);
        saveFile = new SaveFile(application);
        restart();
    }

    LiveData<Screen> getScreen() {
        return screen;
    }

    /** 進行中のゲーム(読み込み中はnull) */
    State getState() {
        return session == null ? null : session.state;
    }

    /** タイトルから始める */
    void restart() {
        start(false);
    }

    /** スタッフロールが終わったら、保存を消してタイトルに戻る */
    void finishCredits() {
        saveFile.delete();
        restart();
    }

    /** 保存した続きから始める */
    void continueGame() {
        start(true);
    }

    private void start(boolean fromSave) {
        stop();
        creditsPosition = 0;
        screen.setValue(Screen.LOADING);
        session = new Session(fromSave);
        session.thread.start();
    }

    /** 画面が裏に回ったら、進行を止めて保存する */
    void pause() {
        bgm.setVisible(false);
        if (getState() != null) {
            getState().setPaused(true, session::save);
        }
    }

    /** 画面が戻ったら、進行を再開する */
    void resume() {
        bgm.setVisible(true);
        if (getState() != null) {
            getState().setPaused(false, () -> { });
        }
    }

    /** 難しさを決めて、新しいゲームを始める */
    void startNew(State.LEVEL level) {
        State state = getState();
        if (state != null) {
            state.setLevel(level);
            state.action(State.ACTION_TYPE.IGNRE);
        }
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
        bgm.release();
        sounds.release();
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
        /** 表示を待っている、増えたログがあるか */
        private boolean lineAdded;
        private final boolean fromSave;
        /** 続きの説明(続きがないときはnull) */
        private String saved;
        /** 最後に自動で保存したターン。自分の番が来た後なら符号を負にする */
        private int savedTurn;
        /** 読んでいる保存の版 */
        private int loadedVersion;

        Session(boolean fromSave) {
            this.fromSave = fromSave;
        }

        private void play() {
            try {
                game = new State(this, GameData.load(getApplication()));
                game.setLoader(() -> GameData.load(getApplication()));
            } catch (IOException e) {
                Log.e("GameViewModel", "ゲームデータを読み込めません", e);
                onUi(() -> screen.setValue(Screen.ERROR));
                return;
            }
            if (fromSave) {
                try {
                    restore();
                } catch (IOException e) {
                    Log.w("GameViewModel", "途中経過を読み込めません", e);
                    saveFile.delete();
                    onUi(GameViewModel.this::restart);
                    return;
                }
            } else {
                saved = findSaved();
            }
            game.run();
            // アプリが終わるとき。裏に回ったときの保存が間に合わなかった場合に備える
            save();
        }

        /** 保存された続きの説明を作る。このアプリで読めない保存ならnull */
        private String findSaved() {
            if (!saveFile.exists()) {
                return null;
            }
            try (DataInputStream in = saveFile.load()) {
                return readHeader(in);
            } catch (IOException e) {
                Log.w("GameViewModel", "使えない途中経過です", e);
                return null;
            }
        }

        private String readHeader(DataInputStream in) throws IOException {
            loadedVersion = in.readInt();
            if ((loadedVersion != SAVE_VERSION && loadedVersion != OLD_SAVE_VERSION) || in.readInt() != game.getDataId()) {
                throw new IOException("ゲームデータが変わっています");
            }
            return in.readUTF();
        }

        /** 途中経過を保存する。保存できない場面では何もしない */
        void save() {
            if (!game.canSave()) {
                return;
            }
            try {
                saveFile.save(out -> {
                    out.writeInt(SAVE_VERSION);
                    out.writeInt(game.getDataId());
                    out.writeUTF(getApplication().getString(R.string.saved_turn, game.getTurn()));
                    game.save(out);
                    mapTerrain.save(out);
                    out.writeBoolean(mapVisible);
                    out.writeUTF(title);
                    out.writeUTF(miniEvent == null ? "" : miniEvent);
                    out.writeUTF(bigEvent == null ? "" : bigEvent);
                    out.writeInt(lines.size());
                    for (Screen.Line line : lines) {
                        out.writeUTF(line.type.name());
                        out.writeUTF(line.text);
                    }
                });
            } catch (IOException e) {
                // 保存できなくても、遊び続けることはできる
                Log.e("GameViewModel", "途中経過を保存できません", e);
            }
        }

        private void restore() throws IOException {
            try (DataInputStream in = saveFile.load()) {
                readHeader(in);
                game.restore(in, loadedVersion != OLD_SAVE_VERSION);
                mapTerrain.restore(in);
                createTerrain();
                mapVisible = in.readBoolean();
                title = in.readUTF();
                miniEvent = emptyToNull(in.readUTF());
                bigEvent = emptyToNull(in.readUTF());
                int size = in.readInt();
                for (int i = 0; i < size; i++) {
                    lines.addLast(new Screen.Line(Message.TYPE.valueOf(in.readUTF()), in.readUTF()));
                }
            } catch (IllegalArgumentException e) {
                throw new IOException(e);
            }
        }

        /** ターンが変わったときと、自分の番が来たときに保存する。決着がついたら消す */
        private void saveIfNeeded() {
            if (game.getNow() == State.NOW.END) {
                saveFile.delete();
                return;
            }
            boolean myTurn = game.getNow() == State.NOW.SELECT_CONT_WAIT;
            int turn = myTurn ? -game.getTurn() : game.getTurn();
            if (turn != savedTurn && (myTurn || Math.abs(savedTurn) != turn) && game.canSave()) {
                savedTurn = turn;
                save();
            }
        }

        @Override
        public void createFrame(State state) {
            onUi(() -> this.state = state);
        }

        @Override
        public void addMessage(Message.TYPE type, String title, String message,
                               String miniEvent, String bigEvent) {
            lines.addLast(new Screen.Line(type, message));
            lineAdded = true;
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
            saveIfNeeded();
            Screen next = createScreen();
            Bgm.Track music = chooseMusic();
            boolean line = lineAdded;
            lineAdded = false;
            onUi(() -> {
                screen.setValue(next);
                if (line) {
                    sounds.playLine();
                }
                bgm.play(music);
            });
        }

        private Bgm.Track chooseMusic() {
            String now = game.getNow().name();
            if (now.startsWith("END")) {
                boolean alive = game.getData().getContryList().stream()
                        .anyMatch(country -> country.isPc() && !country.getLocationSet().isEmpty());
                return alive ? Bgm.Track.WIN : Bgm.Track.LOSE;
            } else if (now.startsWith("MOVE")) {
                return Bgm.Track.MOVE;
            }
            return game.getTurn() == 0 ? Bgm.Track.TITLE : Bgm.Track.TURN;
        }

        @Override
        public void updateTableValue() {
            // 一覧はshowBaseのたびに作るので、ここですることはない
        }

        @Override
        public void changeMap() {
            mapTerrain.change(game.getData().getLocationSet());
            createTerrain();
        }

        private void createTerrain() {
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
                    order = OrderData.of(game, game.getMyContry());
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
                    new ArrayList<>(lines), game.getSpeedUpFlag(), game.isAuto(), saved,
                    phase == Screen.Phase.END && game.getUnifier() != null);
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
