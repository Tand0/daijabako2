package com.github.tand0.daijabako2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Random;

/** スタッフロール。文字が手前の下から奥の上へ流れ、最後の行で止まる */
public class CreditsView extends View {

    /** 1秒に流れる量。文字の行の高さが単位 */
    private static final float SPEED = 1.3f;
    /** 奥の幅。手前の幅を1とする */
    private static final float FAR_WIDTH = 0.28f;
    /** 奥の端の高さ。画面の上からの割合 */
    private static final float FAR_TOP = 0.12f;
    private static final int STARS = 140;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fade = new Paint();
    private final Matrix matrix = new Matrix();
    private final String[] lines = getResources().getStringArray(R.array.credits);
    /** 流れた行数 */
    private float position;
    /** 前に描いた時刻(止まっていたときは0) */
    private long lastTime;
    private Runnable onFinish;

    public CreditsView(Context context, @Nullable AttributeSet attributes) {
        super(context, attributes);
        paint.setTextAlign(Paint.Align.CENTER);
        setContentDescription(String.join("\n", lines).replaceAll("[#*]", ""));
        setOnClickListener(v -> {
            // 途中で押しても飛ばさない
            if (isFinished() && onFinish != null) {
                onFinish.run();
            }
        });
    }

    /** 最後まで流れたあとに押されたときの処理 */
    void setOnFinish(Runnable onFinish) {
        this.onFinish = onFinish;
    }

    float getPosition() {
        return position;
    }

    /** 流れた行数を変える。画面を作り直したときに、続きから流すため */
    void setPosition(float position) {
        this.position = Math.min(position, getEnd());
        lastTime = 0;
        invalidate();
    }

    /** 最後の行が、読みやすい高さで止まる位置 */
    float getEnd() {
        return lines.length + 5;
    }

    boolean isFinished() {
        return getEnd() <= position;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        fade.setShader(new LinearGradient(0, height * FAR_TOP, 0, height * 0.4f,
                Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        advance();
        int width = getWidth();
        int height = getHeight();
        canvas.drawColor(Color.BLACK);

        // 文字を平らな紙に描き、奥へ傾けて見せる
        float paper = Math.min(width, height);
        float depth = height * 2.2f;
        float line = paper * 0.115f;
        float left = (width - paper) / 2;
        float far = paper * FAR_WIDTH / 2;
        matrix.setPolyToPoly(new float[]{0, 0, paper, 0, paper, depth, 0, depth}, 0,
                new float[]{width / 2f - far, height * FAR_TOP, width / 2f + far, height * FAR_TOP,
                        left + paper, height, left, height}, 0, 4);
        canvas.save();
        canvas.clipRect(0, height * FAR_TOP, width, height);
        canvas.concat(matrix);
        for (int i = 0; i < lines.length; i++) {
            float y = depth + (i + 1 - position) * line;
            if (0 < y && y < depth + line) {
                drawLine(canvas, lines[i], paper, y, line);
            }
        }
        canvas.restore();
        canvas.drawRect(0, height * FAR_TOP, width, height * 0.4f, fade);
        drawStars(canvas, height * FAR_TOP);

        if (isFinished()) {
            paint.setTypeface(Typeface.DEFAULT);
            paint.setColor(Color.WHITE);
            paint.setTextSize(paper * 0.04f);
            canvas.drawText(getContext().getString(R.string.credits_tap),
                    width / 2f, height - paper * 0.12f, paint);
        } else {
            postInvalidateOnAnimation();
        }
    }

    private void advance() {
        long now = System.nanoTime();
        if (lastTime != 0) {
            // 裏に回っていた間の分は進めない
            position = Math.min(getEnd(), position + Math.min((now - lastTime) / 1e9f, 0.1f) * SPEED);
        }
        lastTime = now;
    }

    private void drawLine(Canvas canvas, String text, float paper, float y, float line) {
        boolean title = text.startsWith("#");
        boolean heading = text.startsWith("*");
        String shown = title || heading ? text.substring(1) : text;
        paint.setColor(getContext().getColor(R.color.credits));
        paint.setTypeface(title || heading ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextSize(line * (title ? 1.1f : heading ? 0.7f : 0.6f));
        // 長い行は、紙からはみ出さない大きさにする
        float size = paint.measureText(shown);
        if (paper * 0.94f < size) {
            paint.setTextSize(paint.getTextSize() * paper * 0.94f / size);
        }
        canvas.drawText(shown, paper / 2, y, paint);
    }

    /** 文字の流れない上の方に、星空を描く */
    private void drawStars(Canvas canvas, float bottom) {
        Random random = new Random(2);
        paint.setColor(Color.WHITE);
        for (int i = 0; i < STARS; i++) {
            float x = random.nextFloat() * getWidth();
            float y = random.nextFloat() * getHeight();
            float radius = (0.4f + random.nextFloat() * 0.8f) * getResources().getDisplayMetrics().density;
            // 文字の流れる台形の中には描かない
            float down = (y - bottom) / (getHeight() - bottom);
            float paper = Math.min(getWidth(), getHeight());
            float half = paper / 2 * (FAR_WIDTH + (1 - FAR_WIDTH) * Math.max(0, down));
            if (down < 0 || half < Math.abs(x - getWidth() / 2f)) {
                paint.setAlpha(90 + random.nextInt(166));
                canvas.drawCircle(x, y, radius, paint);
            }
        }
        paint.setAlpha(255);
    }
}
