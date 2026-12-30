package com.github.tand0.daijabako2;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * 音楽を鳴らす。UIスレッドからだけ使う。
 * 曲のファイルはリポジトリに入れていないので、ないときは鳴らさない(置き方はREADMEを参照)。
 */
final class Bgm {

    enum Track {
        TITLE("title.mp3"),
        /** 行動を決める間 */
        TURN("turn.mp3"),
        /** 移動と戦闘の間 */
        MOVE("move.mp3"),
        WIN("win.mp3"),
        LOSE("lose.mp3");

        private final String path;

        Track(String name) {
            path = "bgm/" + name;
        }
    }

    /** 早送りで曲が細かく入れ替わらないよう、場面がこの時間続いてから切り替える */
    private static final long SWITCH_DELAY = 1000;
    private static final String KEY_ENABLED = "bgm";
    private static final AudioAttributes ATTRIBUTES = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build();

    private final Context context;
    private final SharedPreferences settings;
    private final AudioManager audioManager;
    private final AudioFocusRequest focusRequest;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** 途中で切り替えた曲の、次に始める位置 */
    private final Map<Track, Integer> positions = new EnumMap<>(Track.class);

    private boolean enabled;
    private boolean visible;
    private boolean focused;
    /** 次に鳴らす曲 */
    private Track next;
    /** 今の曲 */
    private Track track;
    private MediaPlayer player;
    private boolean prepared;

    Bgm(Context context) {
        this.context = context;
        settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        enabled = settings.getBoolean(KEY_ENABLED, true);
        audioManager = context.getSystemService(AudioManager.class);
        focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(ATTRIBUTES)
                .setOnAudioFocusChangeListener(this::onFocusChange, handler)
                .build();
    }

    /** 曲のファイルが1つでも入っているか */
    boolean isAvailable() {
        try {
            String[] files = context.getAssets().list("bgm");
            return files != null && 0 < files.length;
        } catch (IOException e) {
            return false;
        }
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        settings.edit().putBoolean(KEY_ENABLED, enabled).apply();
        update();
    }

    /** 画面が見えている間だけ鳴らす */
    void setVisible(boolean visible) {
        this.visible = visible;
        update();
    }

    /** 場面に合う曲を伝える */
    void play(Track wanted) {
        if (wanted == next) {
            return;
        }
        next = wanted;
        handler.removeCallbacksAndMessages(this);
        handler.postAtTime(this::switchTrack, this,
                SystemClock.uptimeMillis() + (track == null ? 0 : SWITCH_DELAY));
    }

    void release() {
        handler.removeCallbacksAndMessages(null);
        closePlayer();
        track = null;
        next = null;
        abandonFocus();
    }

    /** 鳴っているか(テスト用) */
    boolean isPlaying() {
        return player != null && prepared && player.isPlaying();
    }

    /** 今の曲(テスト用) */
    Track getTrack() {
        return track;
    }

    private void switchTrack() {
        if (next != track) {
            closePlayer();
            track = next;
            update();
        }
    }

    private void update() {
        if (!enabled || !visible || track == null) {
            pausePlayer();
            abandonFocus();
            return;
        }
        if (player == null && !openPlayer()) {
            return;
        }
        if (!focused) {
            focused = audioManager.requestAudioFocus(focusRequest)
                    == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        if (focused && prepared) {
            player.start();
        }
    }

    private void onFocusChange(int change) {
        focused = change == AudioManager.AUDIOFOCUS_GAIN;
        if (focused) {
            update();
        } else {
            // 電話や他のアプリの音が鳴っている間は止める
            pausePlayer();
        }
    }

    private void abandonFocus() {
        if (focused) {
            focused = false;
            audioManager.abandonAudioFocusRequest(focusRequest);
        }
    }

    private boolean openPlayer() {
        MediaPlayer opened = new MediaPlayer();
        try (AssetFileDescriptor file = context.getAssets().openFd(track.path)) {
            opened.setAudioAttributes(ATTRIBUTES);
            opened.setDataSource(file);
        } catch (IOException e) {
            Log.i("Bgm", "曲がありません: " + track.path);
            opened.release();
            return false;
        }
        Integer position = positions.get(track);
        opened.setLooping(true);
        opened.setOnPreparedListener(p -> {
            if (p == player) {
                prepared = true;
                if (position != null) {
                    p.seekTo(position);
                }
                update();
            }
        });
        opened.setOnErrorListener((p, what, extra) -> {
            Log.w("Bgm", "再生できません: " + what + "," + extra);
            if (p == player) {
                closePlayer();
            }
            return true;
        });
        player = opened;
        prepared = false;
        opened.prepareAsync();
        return true;
    }

    private void pausePlayer() {
        if (isPlaying()) {
            player.pause();
        }
    }

    private void closePlayer() {
        if (player != null) {
            if (prepared) {
                positions.put(track, player.getCurrentPosition());
            }
            player.release();
            player = null;
            prepared = false;
        }
    }
}
