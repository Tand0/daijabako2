package com.github.tand0.daijabako2;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.view.View;

/** ボタンを押したときの音。UIスレッドからだけ使う */
final class Sounds {

    enum Kind {
        /** 決定、実行 */
        OK,
        /** 取り消し、閉じる、戻る */
        CANCEL
    }

    private static final String KEY_ENABLED = "click";
    private static final float VOLUME = 0.6f;
    /** ログの音は、長く聞いても疲れないように小さくする */
    private static final float LINE_VOLUME = 0.35f;
    /** ほかの音の直後は、ログの音を鳴らさない時間(ミリ秒)。速く進むときに鳴りすぎるのも防ぐ */
    private static final long LINE_INTERVAL = 90;

    private final SharedPreferences settings;
    private final SoundPool pool;
    /** 音の番号。並びはKindと同じ */
    private final int[] ids;
    private boolean enabled;
    private final int lineId;
    /** 最後に音を鳴らした時刻 */
    private long lastTime;
    /** ログの音を鳴らした回数(テスト用) */
    int lineCount;
    /** 最後に鳴らした音(テスト用) */
    Kind last;

    Sounds(Context context) {
        settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        enabled = settings.getBoolean(KEY_ENABLED, true);
        pool = new SoundPool.Builder().setMaxStreams(2)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        ids = new int[]{pool.load(context, R.raw.click_ok, 1), pool.load(context, R.raw.click_cancel, 1)};
        lineId = pool.load(context, R.raw.click_line, 1);
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
        settings.edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    void play(Kind kind) {
        last = kind;
        lastTime = SystemClock.uptimeMillis();
        if (enabled) {
            pool.play(ids[kind.ordinal()], VOLUME, VOLUME, 1, 0, 1);
        }
    }

    /** ログが1行増えたときの音 */
    void playLine() {
        long now = SystemClock.uptimeMillis();
        if (now - lastTime < LINE_INTERVAL) {
            return;
        }
        lastTime = now;
        lineCount++;
        if (enabled) {
            pool.play(lineId, LINE_VOLUME, LINE_VOLUME, 0, 0, 1);
        }
    }

    /** 押すと音が鳴るようにする */
    void onClick(View view, Kind kind, View.OnClickListener listener) {
        // Androidの標準の音と重ならないようにする
        view.setSoundEffectsEnabled(false);
        view.setOnClickListener(v -> {
            play(kind);
            listener.onClick(v);
        });
    }

    void release() {
        pool.release();
    }
}
