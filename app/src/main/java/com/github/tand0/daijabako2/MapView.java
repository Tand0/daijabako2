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
    enum Option { PERSON, MEMBER, COUNTRY, LOCATION, TECHNIC, NEAR, PICTURE }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float density = getResources().getDisplayMetrics().density;
    private final float touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final boolean[] options = new boolean[Option.values().length];

    private AssetImages images;
    private Listener listener;
    private MapData map;
    private boolean touchable;
    private int heightLimit = Integer.MAX_VALUE;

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
        Bitmap back = isOn(Option.PICTURE) ? images.load(GameConst.MAP_PICTURE, 1) : map.terrain;
        if (back != null) {
            paint.setAlpha(255);
            rect.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(back, null, rect, paint);
        }
        for (int[] road : map.roads) {
            drawRoad(canvas, road[0], road[1]);
        }
        for (int i = 0; i < map.places.size(); i++) {
            drawPlace(canvas, i);
        }
        for (int i = 0; i < map.places.size(); i++) {
            if (map.places.get(i).selected) {
                drawLabel(canvas, i);
            }
        }
        if (isOn(Option.PERSON) && 0 <= map.personPlace) {
            drawPerson(canvas);
        }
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
        setFill(R.color.white);
        canvas.drawCircle(x, y, 6 * density, paint);
        setFill(place.owner == MapData.Owner.MINE ? R.color.map_mine
                : place.owner == MapData.Owner.OTHER ? R.color.map_other : R.color.map_none);
        canvas.drawCircle(x, y, 4.5f * density, paint);
        if (0 < place.friends + place.enemies) {
            float size = 9 * density;
            int color = place.enemies == 0 ? R.color.map_mine
                    : place.friends == 0 ? R.color.map_other : R.color.map_battle;
            setStroke(getContext().getColor(R.color.white), 4);
            drawCross(canvas, x, y, size);
            setStroke(getContext().getColor(color), 2.5f);
            drawCross(canvas, x, y, size);
        }
    }

    private void drawCross(Canvas canvas, float x, float y, float size) {
        canvas.drawLine(x - size, y - size, x + size, y + size, paint);
        canvas.drawLine(x + size, y - size, x - size, y + size, paint);
    }

    private void drawLabel(Canvas canvas, int index) {
        MapData.Place place = map.places.get(index);
        List<String> parts = new ArrayList<>();
        if (isOn(Option.LOCATION)) {
            parts.add(place.title);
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
        if (parts.isEmpty()) {
            return;
        }
        String text = String.join(" / ", parts);
        paint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        float padding = 4 * density;
        float width = paint.measureText(text) + padding * 2;
        float height = paint.getFontSpacing() + padding;
        // 地域の上に出す。はみ出すときは内側に寄せる
        float left = Math.max(0, Math.min(viewX(index) - width / 2, getWidth() - width));
        float top = viewY(index) - 12 * density - height;
        if (top < 0) {
            top = viewY(index) + 12 * density;
        }
        rect.set(left, top, left + width, top + height);
        setFill(R.color.panel);
        canvas.drawRoundRect(rect, padding, padding, paint);
        setFill(R.color.message_narrator);
        canvas.drawText(text, left + padding, top + padding / 2 - paint.ascent(), paint);
    }

    private void drawPerson(Canvas canvas) {
        Bitmap icon = images.load(map.personIcon, 4);
        if (icon == null) {
            return;
        }
        float size = 40 * density;
        float left = Math.min(viewX(map.personPlace) + 8 * density, getWidth() - size);
        float top = Math.min(viewY(map.personPlace) + 8 * density, getHeight() - size);
        rect.set(left, top, left + size, top + size);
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
            double range = Math.hypot(viewX(i) - x, viewY(i) - y);
            if (range <= min) {
                min = range;
                nearest = i;
            }
        }
        return nearest;
    }
}
