package com.github.tand0.daijabako2;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;

import com.github.tand0.daijabako2.util.EventLocation;
import com.github.tand0.daijabako2.util.State;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Objects;

public class MainActivity extends AppCompatActivity {

    /** 早送りの段階ごとのボタンの文字 */
    private static final int[] SPEED_LABELS = {
            R.string.speed_0, R.string.speed_1, R.string.speed_2, R.string.speed_3};

    private AssetImages images;
    private GameViewModel game;
    private MapView mapView;
    private View mapPanel;
    private NestedScrollView messageScroll;
    private TextView titleView;
    private TextView messageView;
    private TextView noticeView;
    private MaterialButton nextButton;
    private MaterialButton speedButton;
    private MaterialButton turnButton;
    private MaterialButton orderButton;
    private MaterialButton peopleButton;
    private MaterialButton tablesButton;
    private MaterialButton autoButton;
    private CreditsView creditsView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.content), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            Insets gestures = insets.getInsets(WindowInsetsCompat.Type.systemGestures());
            setMapFrame(gestures.left - bars.left, gestures.right - bars.right);
            return insets;
        });

        if (isLandscape()) {
            arrangeSideBySide();
        }

        messageScroll = findViewById(R.id.message_scroll);
        titleView = findViewById(R.id.title);
        messageView = findViewById(R.id.message);
        noticeView = findViewById(R.id.notice);
        nextButton = findViewById(R.id.next);
        speedButton = findViewById(R.id.speed);
        turnButton = findViewById(R.id.turn_end);
        orderButton = findViewById(R.id.order);

        game = new ViewModelProvider(this).get(GameViewModel.class);
        game.sounds.onClick(nextButton, Sounds.Kind.OK, v -> game.action(State.ACTION_TYPE.IGNRE));
        game.sounds.onClick(speedButton, Sounds.Kind.OK, v -> game.action(State.ACTION_TYPE.SPEED_UP));
        game.sounds.onClick(orderButton, Sounds.Kind.OK, v -> new OrderSheet().open(getSupportFragmentManager()));
        tablesButton = findViewById(R.id.tables);
        game.sounds.onClick(tablesButton, Sounds.Kind.OK, v -> new TablesSheet().open(getSupportFragmentManager()));
        autoButton = findViewById(R.id.auto);
        peopleButton = findViewById(R.id.people);
        game.sounds.onClick(peopleButton, Sounds.Kind.OK, v -> new PeopleSheet().open(getSupportFragmentManager()));
        game.sounds.onClick(findViewById(R.id.start_continue), Sounds.Kind.OK, v -> game.continueGame());
        game.sounds.onClick(findViewById(R.id.start_new), Sounds.Kind.OK, v -> chooseLevel());
        game.sounds.onClick(findViewById(R.id.privacy), Sounds.Kind.OK, v -> openPrivacyPolicy());
        game.sounds.onClick(findViewById(R.id.sound), Sounds.Kind.OK, this::chooseSound);
        // 音量ボタンで、いつも音楽の大きさが変わるようにする
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        setUpMap();
        creditsView = findViewById(R.id.credits);
        creditsView.setPosition(game.creditsPosition);
        creditsView.setOnFinish(() -> {
            game.sounds.play(Sounds.Kind.OK);
            game.finishCredits();
        });
        game.getScreen().observe(this, this::show);
    }

    /** プライバシーポリシーをブラウザーで開く。アプリ自身は通信しない */
    private void openPrivacyPolicy() {
        String url = getString(R.string.privacy_url);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            new MaterialAlertDialogBuilder(this)
                    .setMessage(getString(R.string.privacy_error, url))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        game.resume();
    }

    @Override
    protected void onStop() {
        // 画面の回転では止めない
        if (!isChangingConfigurations()) {
            game.pause();
        }
        game.creditsPosition = creditsView.getPosition();
        super.onStop();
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

    /** 端からなぞると「戻る」と判定される幅を避けて、マップの左右に枠を空ける */
    private void setMapFrame(int left, int right) {
        int min = dp(8);
        ViewGroup.MarginLayoutParams params =
                (ViewGroup.MarginLayoutParams) findViewById(R.id.map).getLayoutParams();
        params.leftMargin = Math.max(min, left + dp(4));
        // 横向きでは右隣にメッセージ欄があるので、広い枠はいらない
        params.rightMargin = isLandscape() ? min : Math.max(min, right + dp(4));
        findViewById(R.id.map).setLayoutParams(params);
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** 音楽と操作音の、あり/なしを切り替える */
    private void chooseSound(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        // 曲のファイルを入れずに作ったアプリでは、音楽は選べない
        if (game.bgm.isAvailable()) {
            menu.getMenu().add(0, 0, 0, R.string.sound_bgm).setCheckable(true).setChecked(game.bgm.isEnabled());
        }
        menu.getMenu().add(0, 1, 1, R.string.sound_click).setCheckable(true).setChecked(game.sounds.isEnabled());
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 0) {
                game.bgm.setEnabled(!game.bgm.isEnabled());
            } else {
                game.sounds.setEnabled(!game.sounds.isEnabled());
            }
            game.sounds.play(item.isChecked() ? Sounds.Kind.CANCEL : Sounds.Kind.OK);
            return true;
        });
        menu.show();
    }

    /** 敵の強さを選んで、新しいゲームを始める */
    private void chooseLevel() {
        boolean saved = game.getScreen().getValue().saved != null;
        TextView title = new TextView(this);
        title.setText(saved ? R.string.new_game_message : R.string.choose_level);
        title.setTextSize(16);
        title.setPadding(dp(24), dp(20), dp(24), dp(4));
        int[] chosen = {State.LEVEL.NORMAL.ordinal()};
        new MaterialAlertDialogBuilder(this)
                .setCustomTitle(title)
                .setSingleChoiceItems(R.array.levels, chosen[0], (dialog, which) -> {
                    game.sounds.play(Sounds.Kind.OK);
                    chosen[0] = which;
                })
                .setPositiveButton(R.string.start_level, (dialog, which) -> {
                    game.sounds.play(Sounds.Kind.OK);
                    game.startNew(State.LEVEL.values()[chosen[0]]);
                })
                .setNegativeButton(R.string.new_game_cancel, (dialog, which) -> dialog.cancel())
                .setOnCancelListener(dialog -> game.sounds.play(Sounds.Kind.CANCEL))
                .show();
    }

    private void setUpMap() {
        images = game.images;
        mapView = findViewById(R.id.map);
        mapPanel = findViewById(R.id.map_panel);
        mapView.setUp(images, new MapView.Listener() {
            @Override
            public void onSelect(List<EventLocation> locations) {
                State state = game.getState();
                if (state != null) {
                    state.action(locations, null);
                }
            }

            @Override
            public void onMove(EventLocation location, int x, int y) {
                State state = game.getState();
                if (state != null) {
                    state.moveLocation(location, x, y);
                }
            }
        });
        // 凡例と切り替えボタンを含めて7割までにし、残りに立ち絵と場面の絵を出す
        findViewById(R.id.scene).addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) {
                int limit = Math.max(dp(80), (b - t) * 7 / 10 - dp(80));
                v.post(() -> mapView.setHeightLimit(limit));
            }
        });
        setUpOption(R.id.map_person, MapView.Option.PERSON);
        setUpOption(R.id.map_location, MapView.Option.LOCATION);
        setUpOption(R.id.map_country, MapView.Option.COUNTRY);
        setUpOption(R.id.map_member, MapView.Option.MEMBER);
        setUpOption(R.id.map_technic, MapView.Option.TECHNIC);
        setUpOption(R.id.map_near, MapView.Option.NEAR);
        setUpOption(R.id.map_all, MapView.Option.ALL);
    }

    /** 画面の回転後に選択が復元されたときも、リスナー経由でマップに伝わる */
    private void setUpOption(int chipId, MapView.Option option) {
        Chip chip = findViewById(chipId);
        mapView.setOption(option, chip.isChecked());
        game.sounds.onClick(chip, Sounds.Kind.OK, v -> { });
        chip.setOnCheckedChangeListener((view, checked) -> mapView.setOption(option, checked));
    }

    private void show(Screen screen) {
        setImage(R.id.background, screen.background);
        setImage(R.id.figure, screen.figure);
        setImage(R.id.mini_event, screen.miniEvent);

        mapPanel.setVisibility(screen.map == null ? View.GONE : View.VISIBLE);
        mapView.show(screen.map, screen.phase == Screen.Phase.MY_TURN);

        if (screen.credits != (creditsView.getVisibility() == View.VISIBLE)) {
            creditsView.setPosition(game.creditsPosition);
            creditsView.setVisibility(screen.credits ? View.VISIBLE : View.GONE);
            // 流れる間は触らないので、画面が消えないようにする
            creditsView.setKeepScreenOn(screen.credits);
            // 隠れているボタンが読み上げられたり、選ばれたりしないようにする
            findViewById(R.id.content).setVisibility(screen.credits ? View.INVISIBLE : View.VISIBLE);
        }

        boolean playing = screen.phase == Screen.Phase.STORY || screen.phase == Screen.Phase.MY_TURN;
        nextButton.setEnabled(playing);
        speedButton.setEnabled(playing);
        speedButton.setText(SPEED_LABELS[Math.min(screen.speed, SPEED_LABELS.length - 1)]);

        orderButton.setVisibility(screen.order == null ? View.GONE : View.VISIBLE);
        tablesButton.setVisibility(screen.tables == null ? View.GONE : View.VISIBLE);
        autoButton.setEnabled(playing);
        autoButton.setText(screen.auto ? R.string.auto_on : R.string.auto_off);
        game.sounds.onClick(autoButton, screen.auto ? Sounds.Kind.CANCEL : Sounds.Kind.OK, v -> game.action(screen.auto
                ? State.ACTION_TYPE.EXTRNAL_TURNSTART : State.ACTION_TYPE.EXTRNAL_TURNEND));
        // 自動の間は触らなくても進むので、画面が消えないようにする
        autoButton.setKeepScreenOn(screen.auto && playing);
        peopleButton.setVisibility(screen.order == null ? View.GONE : View.VISIBLE);
        if (screen.phase == Screen.Phase.END) {
            turnButton.setVisibility(View.VISIBLE);
            turnButton.setText(R.string.restart);
            game.sounds.onClick(turnButton, Sounds.Kind.OK, v -> game.restart());
        } else {
            turnButton.setVisibility(
                    screen.phase == Screen.Phase.MY_TURN ? View.VISIBLE : View.INVISIBLE);
            turnButton.setText(R.string.turn_end);
            game.sounds.onClick(turnButton, Sounds.Kind.OK, v -> game.action(State.ACTION_TYPE.TURN_END));
        }

        if (screen.phase == Screen.Phase.TITLE) {
            noticeView.setText(screen.saved == null
                    ? getString(R.string.press_start) : getString(R.string.choose_start, screen.saved));
        } else if (screen.phase == Screen.Phase.ERROR) {
            noticeView.setText(R.string.load_error);
        } else {
            noticeView.setText("");
        }
        noticeView.setVisibility(noticeView.length() == 0 ? View.GONE : View.VISIBLE);

        findViewById(R.id.start_buttons).setVisibility(
                screen.phase == Screen.Phase.TITLE ? View.VISIBLE : View.GONE);
        findViewById(R.id.privacy).setVisibility(
                screen.phase == Screen.Phase.TITLE ? View.VISIBLE : View.GONE);
        findViewById(R.id.start_continue).setVisibility(screen.saved != null ? View.VISIBLE : View.GONE);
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
        view.setImageBitmap(images.load(name, 1));
    }
}
