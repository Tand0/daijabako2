package com.github.tand0.daijabako2;

import com.github.tand0.daijabako2.util.Message;

import java.util.Collections;
import java.util.List;

/** ある時点の画面の内容。作ったあとは変わらない */
final class Screen {

    /** 進行の段階。押せるボタンが変わる */
    enum Phase {
        /** 読み込み中 */
        LOADING,
        /** タイトル */
        TITLE,
        /** シナリオの進行中 */
        STORY,
        /** 自分のターンの終了待ち */
        MY_TURN,
        /** ゲーム終了 */
        END,
        /** データを読み込めなかった */
        ERROR
    }

    /** メッセージの1行 */
    static final class Line {
        final Message.TYPE type;
        final String text;

        Line(Message.TYPE type, String text) {
            this.type = type;
            this.text = text;
        }
    }

    static final Screen LOADING =
            new Screen(Phase.LOADING, null, null, null, null, null, null, "", Collections.emptyList(), 0, false, null, false);
    static final Screen ERROR =
            new Screen(Phase.ERROR, null, null, null, null, null, null, "", Collections.emptyList(), 0, false, null, false);

    final Phase phase;
    /** 背景の画像(ないときはnull) */
    final String background;
    /** 立ち絵か、でかいイベントの画像(ないときはnull) */
    final String figure;
    /** ミニイベントの画像(ないときはnull) */
    final String miniEvent;
    /** マップ(表示しないときはnull) */
    final MapData map;
    /** 行動方針(自分のターンでないときはnull) */
    final OrderData order;
    /** 一覧(開けないときはnull) */
    final TableData tables;
    final String title;
    final List<Line> lines;
    /** 早送りの段階(0は早送りなし) */
    final int speed;
    /** 自動でターンを進めているか */
    final boolean auto;
    /** タイトルで選べる、続きの説明(続きがないときはnull) */
    final String saved;
    /** 天下が統一され、スタッフロールを流すか */
    final boolean credits;

    Screen(Phase phase, String background, String figure, String miniEvent,
           MapData map, OrderData order, TableData tables, String title,
           List<Line> lines, int speed, boolean auto, String saved, boolean credits) {
        this.phase = phase;
        this.background = background;
        this.figure = figure;
        this.miniEvent = miniEvent;
        this.map = map;
        this.order = order;
        this.tables = tables;
        this.title = title;
        this.lines = lines;
        this.speed = speed;
        this.auto = auto;
        this.saved = saved;
        this.credits = credits;
    }
}
