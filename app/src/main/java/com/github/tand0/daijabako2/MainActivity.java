package com.github.tand0.daijabako2;

import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;

import com.github.tand0.daijabako2.util.State;
import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Objects;

public class MainActivity extends AppCompatActivity {

    /** 早送りの段階ごとのボタンの文字 */
    private static final int[] SPEED_LABELS = {
            R.string.speed_0, R.string.speed_1, R.string.speed_2, R.string.speed_3};

    private final LruCache<String, Bitmap> images = new LruCache<>(6);

    private GameViewModel game;
    private NestedScrollView messageScroll;
    private TextView titleView;
    private TextView messageView;
    private TextView noticeView;
    private MaterialButton nextButton;
    private MaterialButton speedButton;
    private MaterialButton turnButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.content), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            arrangeSideBySide();
        }

        messageScroll = findViewById(R.id.message_scroll);
        titleView = findViewById(R.id.title);
        messageView = findViewById(R.id.message);
        noticeView = findViewById(R.id.notice);
        nextButton = findViewById(R.id.next);
        speedButton = findViewById(R.id.speed);
        turnButton = findViewById(R.id.turn_end);

        game = new ViewModelProvider(this).get(GameViewModel.class);
        nextButton.setOnClickListener(v -> game.action(State.ACTION_TYPE.IGNRE));
        speedButton.setOnClickListener(v -> game.action(State.ACTION_TYPE.SPEED_UP));
        game.getScreen().observe(this, this::show);
    }

    /** 横向きでは、絵を左、メッセージを右に並べる */
    private void arrangeSideBySide() {
        LinearLayout content = findViewById(R.id.content);
        content.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < content.getChildCount(); i++) {
            content.getChildAt(i).setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1));
        }
    }

    private void show(Screen screen) {
        setImage(R.id.background, screen.background);
        setImage(R.id.figure, screen.figure);
        setImage(R.id.mini_event, screen.miniEvent);

        boolean playing = screen.phase == Screen.Phase.STORY || screen.phase == Screen.Phase.MY_TURN;
        nextButton.setEnabled(playing || screen.phase == Screen.Phase.TITLE);
        speedButton.setEnabled(playing);
        speedButton.setText(SPEED_LABELS[Math.min(screen.speed, SPEED_LABELS.length - 1)]);

        if (screen.phase == Screen.Phase.END) {
            turnButton.setVisibility(View.VISIBLE);
            turnButton.setText(R.string.restart);
            turnButton.setOnClickListener(v -> game.restart());
        } else {
            turnButton.setVisibility(
                    screen.phase == Screen.Phase.MY_TURN ? View.VISIBLE : View.INVISIBLE);
            turnButton.setText(R.string.turn_end);
            turnButton.setOnClickListener(v -> game.action(State.ACTION_TYPE.TURN_END));
        }

        if (screen.phase == Screen.Phase.TITLE) {
            noticeView.setText(R.string.press_next);
        } else if (screen.phase == Screen.Phase.ERROR) {
            noticeView.setText(R.string.load_error);
        } else {
            noticeView.setText("");
        }
        noticeView.setVisibility(noticeView.length() == 0 ? View.GONE : View.VISIBLE);

        titleView.setText(screen.title);
        CharSequence text = toText(screen.lines);
        if (!text.toString().contentEquals(messageView.getText())) {
            messageView.setText(text);
            messageScroll.post(() -> messageScroll.scrollTo(0, messageView.getHeight()));
        }
    }

    private CharSequence toText(List<Screen.Line> lines) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (Screen.Line line : lines) {
            if (text.length() != 0) {
                text.append('\n');
            }
            int start = text.length();
            text.append(line.text);
            int color;
            switch (line.type) {
                case FRIEND:
                    color = R.color.message_friend;
                    break;
                case ENEMY:
                    color = R.color.message_enemy;
                    break;
                default:
                    color = R.color.message_narrator;
            }
            text.setSpan(new ForegroundColorSpan(getColor(color)),
                    start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            // いま読むべき最後の行だけ太字にする
            if (line == lines.get(lines.size() - 1)) {
                text.setSpan(new StyleSpan(Typeface.BOLD),
                        start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return text;
    }

    /** assetsの画像を表示する。nameがnullなら消す */
    private void setImage(int viewId, String name) {
        ImageView view = findViewById(viewId);
        if (Objects.equals(name, view.getTag())) {
            return;
        }
        view.setTag(name);
        view.setImageBitmap(name == null ? null : loadImage(name));
    }

    private Bitmap loadImage(String name) {
        Bitmap image = images.get(name);
        if (image == null) {
            try (InputStream in = getAssets().open(name)) {
                image = BitmapFactory.decodeStream(in);
            } catch (IOException e) {
                Log.w("MainActivity", "画像を読み込めません: " + name, e);
            }
            if (image != null) {
                images.put(name, image);
            }
        }
        return image;
    }
}
