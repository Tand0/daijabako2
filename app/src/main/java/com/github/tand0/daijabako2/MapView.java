package com.github.tand0.daijabako2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.GameConst;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * マップの表示と操作。
 * タップで地域を選び、なぞって囲むとまとめて選ぶ。
 * 選んだ地域が1つのときは、それをなぞって動かせる。
 */
public class MapView extends View {

    /** マップの操作の通知先 */
    interface Listener {
        /** 地域が選ばれた(空のときは選択の解除) */
        void onSelect(List<EventLocation> locations);

        /** 地域が動かされた */
        void onMove(EventLocation location, int x, int y);
    }

    /** 表示の切り替え */
    enum Option { PERSON, MEMBER, COUNTRY, LOCATION, TECHNIC, NEAR, ALL }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float density = getResources().getDisplayMetrics().density;
    private final float touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    /** マップに出す人物名の長さ */
    private static final int MAX_NAME = 9;

    private final boolean[] options = new boolean[Option.values().length];

    private AssetImages images;
    private Listener listener;
    private MapData map;
    private boolean touchable;
    private int heightLimit = Integer.MAX_VALUE;

    /** 人物の顔を描いた範囲 */
    private final RectF face = new RectF();
    /** 移動先の候補(選んでいないときはnull) */
    private List<EventLocation> targets;
    private EventLocation from;
    private EventLocation chosen;
    private Consumer<EventLocation> onTarget;

    /** 指を置いた位置 */
    private float downX;
    private float downY;
    private float nowX;
    private float nowY;
    private boolean dragging;
    /** 動かしている地域の番号(動かしていないときは-1) */
    private int moving = -1;

    public MapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    void setUp(AssetImages images, Listener listener) {
        this.images = images;
        this.listener = listener;
    }

    /** @param touchable 自分のターンで、操作できるときtrue */
    void show(MapData map, boolean touchable) {
        if (this.map == map && this.touchable == touchable) {
            return;
        }
        this.map = map;
        this.touchable = touchable;
        dragging = false;
        moving = -1;
        invalidate();
    }

    /**
     * 移動先を選ぶ間、候補を目立たせる。その間は、候補を押すこと以外の操作はできない
     * @param from 今いる地域
     * @param targets 候補
     * @param chosen 決まっている移動先(移動しないときはnull)
     */
    void setTargets(EventLocation from, List<EventLocation> targets, EventLocation chosen,
                    Consumer<EventLocation> onTarget) {
        this.from = from;
        this.targets = targets;
        this.chosen = chosen;
        this.onTarget = onTarget;
        dragging = false;
        moving = -1;
        invalidate();
    }

    void clearTargets() {
        targets = null;
        invalidate();
    }

    private boolean isTarget(int index) {
        return targets != null && targets.contains(map.places.get(index).location);
    }

    void setOption(Option option, boolean on) {
        options[option.ordinal()] = on;
        invalidate();
    }

    private boolean isOn(Option option) {
        return options[option.ordinal()];
    }

    /** 下に絵を出す場所を残すための、高さの上限 */
    void setHeightLimit(int limit) {
        if (heightLimit != limit) {
            heightLimit = limit;
            requestLayout();
        }
    }

    /** マップの縦横比を保ち、使える範囲いっぱいに広げる */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = width * GameConst.WINDOW_MAP_Y / GameConst.WINDOW_MAP_X;
        int limit = heightLimit;
        if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
            limit = Math.min(limit, MeasureSpec.getSize(heightSpec));
        }
        if (limit < height) {
            height = limit;
            width = height * GameConst.WINDOW_MAP_X / GameConst.WINDOW_MAP_Y;
        }
        setMeasuredDimension(width, height);
    }

    // ---- 表示 ----

    @Override
    protected void onDraw(Canvas canvas) {
        if (map == null) {
            return;
        }
        if (map.terrain != null) {
            paint.setAlpha(255);
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(map.terrain, null, rect, paint);
        }
        for (int[] road : map.roads) {
            drawRoad(canvas, road[0], road[1]);
        }
        drawMove(canvas);
        for (int i = 0; i < map.places.size(); i++) {
            drawPlace(canvas, i);
        }
        // 顔が地域名を隠さないように、地域名をあとから描く
        face.setEmpty();
        if (isOn(Option.PERSON) && 0 <= map.personPlace) {
            drawPerson(canvas);
        }
        drawLabels(canvas);
        if (dragging && moving < 0) {
            setStroke(getContext().getColor(R.color.map_mine), 2);
            rect.set(Math.min(downX, nowX), Math.min(downY, nowY),
                    Math.max(downX, nowX), Math.max(downY, nowY));
            canvas.drawRect(rect, paint);
        }
        setStroke(getContext().getColor(R.color.map_frame), 3);
        rect.set(0, 0, getWidth(), getHeight());
        rect.inset(1.5f * density, 1.5f * density);
        canvas.drawRect(rect, paint);
    }

    /** 決まっている移動先へ、太い線を引く */
    private void drawMove(Canvas canvas) {
        if (targets == null || chosen == null) {
            return;
        }
        int start = -1;
        int end = -1;
        for (int i = 0; i < map.places.size(); i++) {
            start = map.places.get(i).location == from ? i : start;
            end = map.places.get(i).location == chosen ? i : end;
        }
        if (0 <= start && 0 <= end) {
            setStroke(getContext().getColor(R.color.white), 8);
            canvas.drawLine(viewX(start), viewY(start), viewX(end), viewY(end), paint);
            setStroke(getContext().getColor(R.color.map_target), 5);
            canvas.drawLine(viewX(start), viewY(start), viewX(end), viewY(end), paint);
        }
    }

    private void drawRoad(Canvas canvas, int from, int to) {
        int color = roadColor(map.places.get(from), map.places.get(to));
        setStroke(getContext().getColor(R.color.map_edge), 3.5f);
        canvas.drawLine(viewX(from), viewY(from), viewX(to), viewY(to), paint);
        setStroke(getContext().getColor(color), 2);
        canvas.drawLine(viewX(from), viewY(from), viewX(to), viewY(to), paint);
    }

    private int roadColor(MapData.Place a, MapData.Place b) {
        boolean mineA = a.owner == MapData.Owner.MINE;
        boolean mineB = b.owner == MapData.Owner.MINE;
        boolean otherA = a.owner == MapData.Owner.OTHER;
        boolean otherB = b.owner == MapData.Owner.OTHER;
        if (isOn(Option.NEAR)) {
            // どちらか一方でも当てはまれば色を付ける
            return a.selected || b.selected ? R.color.map_selected
                    : mineA || mineB ? R.color.map_mine
                    : otherA || otherB ? R.color.map_other : R.color.map_none;
        }
        // 両方が当てはまるときだけ色を付ける
        if ((a.selected && b.selected) || (a.selected && mineB) || (mineA && b.selected)) {
            return R.color.map_selected;
        }
        return mineA && mineB ? R.color.map_mine
                : otherA && otherB ? R.color.map_other : R.color.map_none;
    }

    private void drawPlace(Canvas canvas, int index) {
        MapData.Place place = map.places.get(index);
        float x = viewX(index);
        float y = viewY(index);
        if (place.selected) {
            setFill(R.color.map_edge);
            canvas.drawCircle(x, y, 9.5f * density, paint);
            setFill(R.color.map_selected);
            canvas.drawCircle(x, y, 8.5f * density, paint);
        }
        if (isTarget(index)) {
            setFill(R.color.white);
            canvas.drawCircle(x, y, 13 * density, paint);
            setFill(R.color.map_target);
            canvas.drawCircle(x, y, 11 * density, paint);
        }
        setFill(R.color.white);
        canvas.drawCircle(x, y, 6 * density, paint);
        setFill(place.owner == MapData.Owner.MINE ? R.color.map_mine
                : place.owner == MapData.Owner.OTHER ? R.color.map_other : R.color.map_none);
        canvas.drawCircle(x, y, 4.5f * density, paint);
        String mark = markOf(place);
        if (!mark.isEmpty()) {
            // 地域の特色は、点の左下に1文字で出す
            paint.setTextSize(9 * density);
            float width = paint.measureText(mark);
            float left = x - 6 * density - width;
            float base = y + 13 * density;
            setFill(R.color.panel);
            rect.set(left - density, base + paint.ascent(), left + width + density, base + paint.descent());
            canvas.drawRoundRect(rect, 2 * density, 2 * density, paint);
            setFill(R.color.message_narrator);
            canvas.drawText(mark, left, base, paint);
        }
        if (place.battle) {
            float size = 9 * density;
            setStroke(getContext().getColor(R.color.white), 4);
            drawCross(canvas, x, y, size);
            setStroke(getContext().getColor(R.color.map_battle), 2.5f);
            drawCross(canvas, x, y, size);
        } else if (0 < place.friends + place.enemies) {
            // 人がいる印は、領土の色が見えるように点の右上に出す
            setFill(R.color.white);
            drawTriangle(canvas, x + 9 * density, y - 6 * density, 8 * density);
            setFill(place.enemies == 0 ? R.color.map_mine : R.color.map_other);
            drawTriangle(canvas, x + 9 * density, y - 6 * density, 5.5f * density);
        }
    }

    private void drawTriangle(Canvas canvas, float x, float y, float size) {
        clip.reset();
        clip.moveTo(x, y - size);
        clip.lineTo(x + size * 0.9f, y + size * 0.65f);
        clip.lineTo(x - size * 0.9f, y + size * 0.65f);
        clip.close();
        canvas.drawPath(clip, paint);
    }

    private void drawCross(Canvas canvas, float x, float y, float size) {
        canvas.drawLine(x - size, y - size, x + size, y + size, paint);
        canvas.drawLine(x + size, y - size, x - size, y + size, paint);
    }

    /** 地域の情報を出す。普段は選んだ地域だけ、「全表示」ならすべての地域 */
    private void drawLabels(Canvas canvas) {
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < map.places.size(); i++) {
            if (map.places.get(i).selected || isTarget(i)) {
                indexes.add(0, i);
            } else if (isOn(Option.ALL)
                    || (isOn(Option.PERSON) && map.places.get(i).person != null)) {
                indexes.add(i);
            }
        }
        paint.setTextSize((isOn(Option.ALL) ? 10 : 12) * getResources().getDisplayMetrics().scaledDensity);
        List<String> texts = new ArrayList<>();
        List<RectF> frames = new ArrayList<>();
        for (int index : indexes) {
            String text = isTarget(index) ? targetLabelOf(map.places.get(index))
                    : labelOf(map.places.get(index));
            if (!text.isEmpty()) {
                texts.add(text);
                frames.add(findFrame(index, text, frames));
            }
        }
        // 選んだ地域の情報が一番上になるよう、後ろから描く
        float padding = 3 * density;
        for (int i = texts.size() - 1; 0 <= i; i--) {
            RectF frame = frames.get(i);
            setFill(R.color.panel);
            canvas.drawRoundRect(frame, padding, padding, paint);
            setFill(R.color.message_narrator);
            canvas.drawText(texts.get(i), frame.left + padding, frame.top + padding / 2 - paint.ascent(), paint);
        }
    }

    /** 地域の特色を表す1文字(ないときは空) */
    private String markOf(MapData.Place place) {
        return getResources().getStringArray(R.array.kind_marks)[place.location.getKind().ordinal()];
    }

    /** 地域名。マップを隠さないように、特色は1文字だけ付ける */
    private String nameWithMark(MapData.Place place) {
        String mark = markOf(place);
        return mark.isEmpty() ? place.title
                : getContext().getString(R.string.place_kind, place.title, mark);
    }

    private String targetLabelOf(MapData.Place place) {
        return place.country == null ? nameWithMark(place)
                : getContext().getString(R.string.place_country, nameWithMark(place), place.country);
    }

    private String labelOf(MapData.Place place) {
        List<String> parts = new ArrayList<>();
        if (isOn(Option.PERSON) && place.person != null) {
            String name = place.person.length() <= MAX_NAME
                    ? place.person : place.person.substring(0, MAX_NAME) + "…";
            parts.add(place.friends + place.enemies == 1
                    ? name : getContext().getString(R.string.map_people, name));
        }
        if (!place.selected && !isOn(Option.ALL)) {
            return String.join("", parts);
        }
        if (isOn(Option.LOCATION)) {
            parts.add(nameWithMark(place));
        }
        if (isOn(Option.COUNTRY) && place.country != null) {
            parts.add(place.country);
        }
        if (isOn(Option.MEMBER) && 0 < place.friends + place.enemies) {
            parts.add(getContext().getString(R.string.map_member, place.friends, place.enemies));
        }
        if (isOn(Option.TECHNIC)) {
            parts.add(getContext().getString(R.string.map_technic, place.technic));
        }
        return String.join(" / ", parts);
    }

    /** 地域の上、下、右、左のうち、ほかの情報や地域と一番重ならない場所を探す */
    private RectF findFrame(int index, String text, List<RectF> others) {
        float padding = 3 * density;
        float gap = (isTarget(index) ? 14 : map.places.get(index).selected ? 12 : 8) * density;
        float width = paint.measureText(text) + padding * 2;
        float height = paint.getFontSpacing() + padding;
        float x = viewX(index);
        float y = viewY(index);
        float[][] corners = {{x - width / 2, y - gap - height}, {x - width / 2, y + gap},
                {x + gap, y - height / 2}, {x - gap - width, y - height / 2}};
        RectF best = null;
        float min = Float.MAX_VALUE;
        for (float[] corner : corners) {
            // はみ出すときは内側に寄せる
            float left = Math.max(0, Math.min(corner[0], getWidth() - width));
            float top = Math.max(0, Math.min(corner[1], getHeight() - height));
            RectF frame = new RectF(left, top, left + width, top + height);
            float overlap = overlapOf(frame, face);
            for (RectF other : others) {
                overlap += overlapOf(frame, other);
            }
            float mark = 6 * density;
            for (int i = 0; i < map.places.size(); i++) {
                rect.set(viewX(i) - mark, viewY(i) - mark, viewX(i) + mark, viewY(i) + mark);
                overlap += overlapOf(frame, rect);
            }
            if (overlap < min) {
                min = overlap;
                best = frame;
            }
        }
        return best;
    }

    private static float overlapOf(RectF a, RectF b) {
        return Math.max(0, Math.min(a.right, b.right) - Math.max(a.left, b.left))
                * Math.max(0, Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top));
    }

    private void drawPerson(Canvas canvas) {
        Bitmap icon = images.load(map.personIcon, 4);
        if (icon == null) {
            return;
        }
        // 移動先を選ぶ間は、候補を隠さないように小さくする
        float size = (targets == null ? 40 : 28) * density;
        float left = Math.min(viewX(map.personPlace) + 8 * density, getWidth() - size);
        float top = Math.min(viewY(map.personPlace) + 8 * density, getHeight() - size);
        rect.set(left, top, left + size, top + size);
        face.set(rect);
        clip.reset();
        clip.addRoundRect(rect, 6 * density, 6 * density, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        paint.setAlpha(255);
        canvas.drawBitmap(icon, null, rect, paint);
        canvas.restore();
        setStroke(getContext().getColor(R.color.white), 1.5f);
        canvas.drawRoundRect(rect, 6 * density, 6 * density, paint);
    }

    private void setFill(int colorId) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(getContext().getColor(colorId));
    }

    private void setStroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * density);
        paint.setColor(color);
    }

    // ---- 座標 ----

    float viewX(int index) {
        return index == moving && dragging ? viewOf(mapX(nowX), GameConst.WINDOW_MAP_X, getWidth())
                : viewOf(map.places.get(index).x, GameConst.WINDOW_MAP_X, getWidth());
    }

    float viewY(int index) {
        return index == moving && dragging ? viewOf(mapY(nowY), GameConst.WINDOW_MAP_Y, getHeight())
                : viewOf(map.places.get(index).y, GameConst.WINDOW_MAP_Y, getHeight());
    }

    private static float viewOf(int value, int mapSize, int viewSize) {
        return (float) value * viewSize / mapSize;
    }

    private int mapX(float x) {
        return clamp(Math.round(x * GameConst.WINDOW_MAP_X / getWidth()), GameConst.WINDOW_MAP_X);
    }

    private int mapY(float y) {
        return clamp(Math.round(y * GameConst.WINDOW_MAP_Y / getHeight()), GameConst.WINDOW_MAP_Y);
    }

    /** 端の地域が押しにくくならないよう、マップ作成時と同じ余白を残す */
    private static int clamp(int value, int size) {
        return Math.max(3, Math.min(value, size - 4));
    }

    // ---- 操作 ----

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!touchable || map == null) {
            return false;
        }
        if (targets != null) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                int nearest = findNearest(event.getX(), event.getY());
                if (0 <= nearest && isTarget(nearest)) {
                    onTarget.accept(map.places.get(nearest).location);
                }
            }
            return true;
        }
        nowX = event.getX();
        nowY = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = nowX;
                downY = nowY;
                dragging = false;
                moving = findSelected();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (touchSlop < Math.hypot(nowX - downX, nowY - downY)) {
                    dragging = true;
                }
                if (dragging) {
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                finishTouch();
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                moving = -1;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void finishTouch() {
        if (dragging && 0 <= moving) {
            // 写しが届くまで元の位置に戻って見えないよう、ここではまだ離さない
            listener.onMove(map.places.get(moving).location, mapX(nowX), mapY(nowY));
            return;
        }
        List<EventLocation> found = new ArrayList<>();
        if (dragging) {
            for (int i = 0; i < map.places.size(); i++) {
                float x = viewX(i);
                float y = viewY(i);
                if (Math.min(downX, nowX) <= x && x <= Math.max(downX, nowX)
                        && Math.min(downY, nowY) <= y && y <= Math.max(downY, nowY)) {
                    found.add(map.places.get(i).location);
                }
            }
        } else {
            int nearest = findNearest(downX, downY);
            if (0 <= nearest) {
                found.add(map.places.get(nearest).location);
            }
        }
        dragging = false;
        moving = -1;
        invalidate();
        listener.onSelect(found);
    }

    /** 1つだけ選ばれている地域に指を置いたなら、その番号を返す */
    private int findSelected() {
        long count = map.places.stream().filter(place -> place.selected).count();
        int nearest = findNearest(downX, downY);
        return count == 1 && 0 <= nearest && map.places.get(nearest).selected ? nearest : -1;
    }

    /** 指の届く範囲で、一番近い地域の番号(なければ-1) */
    private int findNearest(float x, float y) {
        int nearest = -1;
        double min = 24 * density;
        for (int i = 0; i < map.places.size(); i++) {
            if (targets != null && !isTarget(i)) {
                continue;
            }
            double range = Math.hypot(viewX(i) - x, viewY(i) - y);
            if (range <= min) {
                min = range;
                nearest = i;
            }
        }
        return nearest;
    }
}
