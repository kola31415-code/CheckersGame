package com.checkersgame;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final String PREFS = "checkers_local_game";
    private static final int BG = 0xff030604;
    private static final int PANEL = 0xff101512;
    private static final int ACCENT = 0xff39ff14;
    private static final int SECONDARY_GREEN = 0xff39ff14;
    private static final int TEXT = 0xffffffff;
    private static final int MUTED = 0xffa6a6a6;
    private static boolean sessionCountersInitialized = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Snapshot> history = new ArrayList<>();
    private SharedPreferences preferences;
    private GameEngine game;
    private BoardView boardView;
    private TextView statusView;
    private TextView leftScoreView;
    private TextView rightScoreView;
    private Button undoButton;
    private Button hintButton;
    private GameEngine.Move hintMove;
    private boolean hintThinking = false;
    private int boardTheme = 0;
    private ArrayList<GameEngine.Move> selectedMoves;
    private int selectedRow = -1, selectedCol = -1, selectedStep = 0;
    private boolean vsComputer = true;
    private int humanSide = 1;
    private int difficulty = 1;
    private boolean computerThinking = false;
    private boolean gameFinished = false;
    private ValueAnimator pieceAnimator;
    private ArrayList<GameEngine.Cell> animatedPath;
    private int animatedFromRow;
    private int animatedFromCol;
    private int animatedPiece;
    private float animationProgress;
    private boolean moveAnimating;
    private long inputAllowedAt;
    private ToneGenerator moveToneGenerator;
    private boolean soundsEnabled = true;

    private static final class Snapshot {
        final String board;
        final int turn;
        final String moveLabel;
        Snapshot(String board, int turn, String moveLabel) {
            this.board = board; this.turn = turn; this.moveLabel = moveLabel;
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        boardTheme = preferences.getInt("boardTheme", 0);
        soundsEnabled = preferences.getBoolean("soundEnabled", true);
        try {
            moveToneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 35);
        } catch (RuntimeException ignored) {
            moveToneGenerator = null;
        }
        migrateStatisticsToComputerOnly();
        migrateStatisticsByDifficulty();
        if (!sessionCountersInitialized) {
            resetVictoryCounters();
            sessionCountersInitialized = true;
        }
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        showMainMenu();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private Button makeButton(String title, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTextColor(primary ? 0xff030604 : TEXT);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(54));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? 0xff39ff14 : PANEL);
        shape.setCornerRadius(dp(16));
        button.setBackground(shape);
        button.setOnClickListener(v -> action.run());
        button.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) { v.animate().scaleX(0.985f).scaleY(0.985f).setDuration(75L).start(); }
            else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) { v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start(); }
            return false;
        });
        return button;
    }

    private void showMainMenu() {
        handler.removeCallbacksAndMessages(null);
        cancelMoveAnimation();
        boardView = null;
        statusView = null;
        leftScoreView = null;
        rightScoreView = null;
        undoButton = null;
        hintButton = null;
        computerThinking = false;
        game = null;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(root);

        ImageView logo = new ImageView(this);
        logo.setImageResource(com.checkersgame.R.drawable.ic_launcher_art);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(dp(176), dp(176));
        logoParams.bottomMargin = dp(18);
        root.addView(logo, logoParams);

        TextView title = label("ШАШКИ", 39, TEXT, false);
        title.setLetterSpacing(0.10f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, dp(100));
        titleParams.bottomMargin = dp(20);
        root.addView(title, titleParams);

        boolean saved = preferences.getBoolean("active", false)
                && !preferences.getString("board", "").isEmpty();
        if (saved) addMenuButton(root, "Продолжить", "↻", this::continueSavedGame, 0);
        addMenuButton(root, "Играть", "♟", this::chooseSide, 0);
        addMenuButton(root, "Игра вдвоём", "♟", () -> { resetVictoryCounters(); startGame(false, 1, 5); }, 0);
        addMenuButton(root, "Статистика", "▥", this::showStatistics, 0);
        addMenuButton(root, "Настройки", "⚙", this::showSettings, 0);

        TextView footer = label("РУССКИЕ ШАШКИ  ·  OFFLINE", 11, MUTED, true);
        footer.setLetterSpacing(0.13f);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, dp(52));
        footerParams.topMargin = dp(18);
        root.addView(footer, footerParams);
        setContentView(scroll);
    }

    private void addMenuButton(LinearLayout root, String text, String symbol, Runnable action, int ignored) {
        LinearLayout button = new LinearLayout(this);
        button.setOrientation(LinearLayout.HORIZONTAL);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(25), dp(8), dp(24), dp(8));

        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff202820, 0xff111811, 0xff090d0a, 0xff050705});
        background.setCornerRadius(dp(28));
        background.setStroke(dp(1), 0xff39ff14);
        button.setBackground(background);
        button.setElevation(dp(8));
        button.setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        TextView caption = label(text, 21, TEXT, false);
        caption.setGravity(Gravity.CENTER);
        caption.setSingleLine(true);
        button.addView(caption, new LinearLayout.LayoutParams(0, -1, 1f));

        TextView icon = label(symbol, 38, TEXT, false);
        icon.setGravity(Gravity.CENTER);
        button.addView(icon, new LinearLayout.LayoutParams(dp(66), -1));
        button.setOnClickListener(v -> action.run());

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(88));
        params.topMargin = dp(18);
        params.bottomMargin = dp(8);
        root.addView(button, params);
    }

    private void showSettings() {
        String soundLabel = soundsEnabled ? "Звуки ходов: включены" : "Звуки ходов: выключены";
        new AlertDialog.Builder(this).setTitle("Настройки")
                .setItems(new String[]{"Оформление доски", soundLabel, "Правила игры"}, (dialog, which) -> {
                    if (which == 0) {
                        chooseBoardTheme();
                    } else if (which == 1) {
                        soundsEnabled = !soundsEnabled;
                        preferences.edit().putBoolean("soundEnabled", soundsEnabled).apply();
                        Toast.makeText(this, soundsEnabled ? "Звук включён" : "Звук выключен", Toast.LENGTH_SHORT).show();
                    } else {
                        showRules();
                    }
                }).show();
    }

    private void migrateStatisticsToComputerOnly() {
        if (preferences.getBoolean("statsComputerOnly_v1", false)) return;
        // Older versions mixed local two-player results with computer games,
        // so their totals cannot be separated reliably.
        preferences.edit().putInt("statsPlayed", 0).putInt("statsWhite", 0)
                .putInt("statsBlack", 0).putInt("statsDraws", 0)
                .putBoolean("statsComputerOnly_v1", true).apply();
    }

    private void migrateStatisticsByDifficulty() {
        if (preferences.getBoolean("statsByDifficulty_v1", false)) return;
        // The previous aggregate counters did not record a difficulty, so they cannot
        // be redistributed accurately. Start clean level-specific counters once.
        preferences.edit().remove("statsPlayed").remove("statsWhite")
                .remove("statsBlack").remove("statsDraws")
                .putBoolean("statsByDifficulty_v1", true).apply();
    }

    private RulesConfig loadRules(String prefix, RulesConfig fallback) {
        RulesConfig base = fallback == null ? RulesConfig.defaults() : fallback.copy();
        base.mandatoryCapture = preferences.getBoolean(prefix + "mandatoryCapture", base.mandatoryCapture);
        base.menCaptureBackward = preferences.getBoolean(prefix + "menCaptureBackward", base.menCaptureBackward);
        base.turkishStrike = preferences.getBoolean(prefix + "turkishStrike", base.turkishStrike);
        base.promotionContinuesAsKing = preferences.getBoolean(prefix + "promotionContinuesAsKing", base.promotionContinuesAsKing);
        base.majorityCapture = preferences.getBoolean(prefix + "majorityCapture", base.majorityCapture);
        return base;
    }

    private RulesConfig loadGlobalRules() {
        return loadRules("rule_", RulesConfig.defaults());
    }

    private void saveRules(SharedPreferences.Editor editor, String prefix, RulesConfig rules) {
        editor.putBoolean(prefix + "mandatoryCapture", rules.mandatoryCapture);
        editor.putBoolean(prefix + "menCaptureBackward", rules.menCaptureBackward);
        editor.putBoolean(prefix + "turkishStrike", rules.turkishStrike);
        editor.putBoolean(prefix + "promotionContinuesAsKing", rules.promotionContinuesAsKing);
        editor.putBoolean(prefix + "majorityCapture", rules.majorityCapture);
    }

    private Switch addRuleSwitch(LinearLayout content, String title, String description, boolean checked) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(8), dp(10));

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        TextView heading = label(title, 15, TEXT, true);
        heading.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        TextView detail = label(description, 12, MUTED, false);
        detail.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        detail.setPadding(0, dp(3), dp(8), 0);
        textColumn.addView(heading);
        textColumn.addView(detail);
        row.addView(textColumn, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch toggle = new Switch(this);
        toggle.setChecked(checked);
        row.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));

        View divider = new View(this);
        divider.setBackgroundColor(0xff333333);
        content.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        return toggle;
    }

    private void showRuleSettings() {
        RulesConfig current = loadGlobalRules();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable panelBackground = new GradientDrawable();
        panelBackground.setColor(PANEL);
        panelBackground.setCornerRadius(dp(18));
        panelBackground.setStroke(dp(1), 0xff3b3b3b);
        panel.setBackground(panelBackground);

        TextView note = label("Эти параметры применяются к новым партиям. Уже сохранённая партия продолжит играть по прежним правилам.",
                12, MUTED, false);
        note.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        note.setPadding(dp(12), dp(10), dp(12), dp(12));
        panel.addView(note);

        Switch mandatory = addRuleSwitch(panel, "Обязательное взятие",
                "Нужно брать шашку, если есть такая возможность.", current.mandatoryCapture);
        Switch backward = addRuleSwitch(panel, "Взятие назад простой шашкой",
                "Разрешает простой шашке брать по диагонали назад.", current.menCaptureBackward);
        Switch turkish = addRuleSwitch(panel, "Турецкий удар",
                "Побитые шашки остаются преградой для дамки до конца хода.", current.turkishStrike);
        Switch promotion = addRuleSwitch(panel, "Продолжать бой после превращения",
                "Достигнув края доски во время взятия, шашка продолжает как дамка.", current.promotionContinuesAsKing);
        Switch majority = addRuleSwitch(panel, "Максимальное взятие",
                "Нужно выбирать вариант, в котором берётся больше всего шашек.", current.majorityCapture);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(panel);
        int dialogHeight = Math.min(dp(420), getResources().getDisplayMetrics().heightPixels * 2 / 3);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(-1, dialogHeight));

        new AlertDialog.Builder(this).setTitle("Правила игры")
                .setView(scroll)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    RulesConfig updated = new RulesConfig();
                    updated.mandatoryCapture = mandatory.isChecked();
                    updated.menCaptureBackward = backward.isChecked();
                    updated.turkishStrike = turkish.isChecked();
                    updated.promotionContinuesAsKing = promotion.isChecked();
                    updated.majorityCapture = majority.isChecked();
                    SharedPreferences.Editor editor = preferences.edit();
                    saveRules(editor, "rule_", updated);
                    editor.apply();
                    Toast.makeText(this, "Правила сохранены для новых партий", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private String statisticsKey(int level, String metric) {
        return "stats_level_" + level + "_" + metric;
    }

    // Счётчик побед относится к текущему сеансу и сбрасывается при входе в игру
    // или явном начале новой партии. Автоматический переход к следующему раунду
    // после победы этот счётчик не сбрасывает.
    private void resetVictoryCounters() {
        preferences.edit().putInt("wins_human", 0).putInt("wins_ai", 0)
                .putInt("wins_white", 0).putInt("wins_black", 0).apply();
    }

    private void resetStatistics() {
        SharedPreferences.Editor editor = preferences.edit();
        for (int level = 1; level <= 9; level++) {
            editor.remove(statisticsKey(level, "played"));
            editor.remove(statisticsKey(level, "white"));
            editor.remove(statisticsKey(level, "black"));
            editor.remove(statisticsKey(level, "draws"));
            editor.remove(statisticsKey(level, "player_white"));
            editor.remove(statisticsKey(level, "player_black"));
            editor.remove(statisticsKey(level, "ai_white"));
            editor.remove(statisticsKey(level, "ai_black"));
        }
        editor.remove("wins_human").remove("wins_ai")
                .remove("wins_white").remove("wins_black");
        editor.apply();
    }

    private void showStatistics() {
        StringBuilder text = new StringBuilder();
        for (int level = 1; level <= 9; level++) {
            text.append("Уровень ").append(level).append("\n")
                    .append("Ничьи: ").append(preferences.getInt(statisticsKey(level, "draws"), 0)).append("\n")
                    .append("Игрок:\n")
                    .append("  Победа за белых — ").append(preferences.getInt(statisticsKey(level, "player_white"), 0)).append("\n")
                    .append("  Победа за чёрных — ").append(preferences.getInt(statisticsKey(level, "player_black"), 0)).append("\n")
                    .append("ИИ:\n")
                    .append("  Победа за белых — ").append(preferences.getInt(statisticsKey(level, "ai_white"), 0)).append("\n")
                    .append("  Победа за чёрных — ").append(preferences.getInt(statisticsKey(level, "ai_black"), 0)).append("\n\n");
        }

        TextView content = new TextView(this);
        content.setText(text.toString());
        content.setTextColor(TEXT);
        content.setTextSize(15);
        content.setTypeface(android.graphics.Typeface.MONOSPACE);
        content.setPadding(dp(18), dp(12), dp(18), dp(12));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);

        new AlertDialog.Builder(this).setTitle("Статистика")
                .setView(scroll)
                .setPositiveButton("Закрыть", null)
                .setNeutralButton("Сбросить", (dialog, which) ->
                        new AlertDialog.Builder(this).setTitle("Сбросить статистику?")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Сбросить", (d, w) -> resetStatistics())
                                .show())
                .show();
    }

    private void recordWin(int winner) {
        SharedPreferences.Editor editor = preferences.edit();
        if (vsComputer) {
            String key = winner == humanSide ? "wins_human" : "wins_ai";
            editor.putInt(key, preferences.getInt(key, 0) + 1);
        } else {
            String key = winner == 1 ? "wins_white" : "wins_black";
            editor.putInt(key, preferences.getInt(key, 0) + 1);
        }
        editor.apply();
    }

    private void recordResult(int result) {
        if (!vsComputer) return;
        int level = Math.max(1, Math.min(9, difficulty));
        SharedPreferences.Editor editor = preferences.edit();
        String metric;
        if (result == 0) {
            metric = "draws";
        } else {
            boolean playerWon = result == humanSide;
            int winningSide = result;
            String actor = playerWon ? "player" : "ai";
            String color = winningSide == 1 ? "white" : "black";
            metric = actor + "_" + color;
        }
        editor.putInt(statisticsKey(level, "played"),
                preferences.getInt(statisticsKey(level, "played"), 0) + 1);
        editor.putInt(statisticsKey(level, metric),
                preferences.getInt(statisticsKey(level, metric), 0) + 1);
        editor.apply();
    }

    private void chooseBoardTheme() {
        new AlertDialog.Builder(this).setTitle("Оформление доски")
                .setSingleChoiceItems(new String[]{"Лесная", "Классическая", "Синяя", "Как на иконке"}, boardTheme,
                        (dialog, which) -> {
                            boardTheme = which;
                            preferences.edit().putInt("boardTheme", boardTheme).apply();
                            if (boardView != null) boardView.invalidate();
                            dialog.dismiss();
                        }).setNegativeButton("Закрыть", null).show();
    }

    private void showRules() {
        showRuleSettings();
    }

    private void chooseSide() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("За кого играть?")
                .create();

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(8), dp(14), dp(14));
        TextView hint = label("Выбери цвет своих шашек", 14, MUTED, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, dp(38));
        content.addView(hint, hintParams);

        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        choices.setGravity(Gravity.CENTER);
        choices.addView(createSideChoice("Белые", true, () -> {
            dialog.dismiss();
            chooseDifficulty(1);
        }), new LinearLayout.LayoutParams(0, dp(166), 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(dp(10), 1);
        choices.addView(new View(this), gap);
        choices.addView(createSideChoice("Чёрные", false, () -> {
            dialog.dismiss();
            chooseDifficulty(-1);
        }), new LinearLayout.LayoutParams(0, dp(166), 1f));
        content.addView(choices);
        dialog.setView(content);
        dialog.show();
    }

    private LinearLayout createSideChoice(String title, boolean white, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable background = new GradientDrawable();
        background.setColor(PANEL);
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), 0xff3b3b3b);
        card.setBackground(background);
        card.setClickable(true);
        card.setFocusable(true);

        ImageView image = checkerImage(white);
        card.addView(image, new LinearLayout.LayoutParams(dp(88), dp(88)));
        TextView caption = label(title, 18, TEXT, true);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(-1, dp(44));
        captionParams.topMargin = dp(4);
        card.addView(caption, captionParams);
        card.setOnClickListener(v -> action.run());
        return card;
    }

    private ImageView checkerImage(boolean white) {
        int size = dp(88);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = size / 2f;
        float cy = size / 2f;
        float radius = size * 0.39f;

        p.setColor(0x88000000);
        canvas.drawCircle(cx, cy + dp(3), radius + dp(2), p);
        p.setColor(white ? 0xffe6e6e6 : 0xff111111);
        canvas.drawCircle(cx, cy, radius, p);
        p.setColor(white ? 0xffffffff : 0xff171717);
        canvas.drawCircle(cx, cy - dp(2), radius * 0.88f, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(dp(1), size * 0.025f));
        p.setColor(white ? 0xffd0d0d0 : 0xff555555);
        canvas.drawCircle(cx, cy - dp(2), radius * 0.68f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(white ? 0x99ffffff : 0x66789b83);
        canvas.drawCircle(cx - radius * 0.23f, cy - radius * 0.30f, radius * 0.13f, p);

        ImageView image = new ImageView(this);
        image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(white ? "Белая шашка" : "Чёрная шашка");
        return image;
    }

    private void chooseDifficulty(int side) {
        new AlertDialog.Builder(this)
                .setTitle("Сложность компьютера")
                .setItems(new String[]{"1 · Новичок", "2 · Очень лёгкая", "3 · Лёгкая",
                        "4 · Ниже средней", "5 · Средняя", "6 · Выше средней",
                        "7 · Сильная", "8 · Мастер", "9 · Чемпион"}, (dialog, which) -> {
                    resetVictoryCounters();
                    startGame(true, side, which + 1);
                }).show();
    }

    private void startGame(boolean againstComputer, int side, int level) {
        handler.removeCallbacksAndMessages(null);
        cancelMoveAnimation();
        inputAllowedAt = 0L;
        vsComputer = againstComputer;
        humanSide = side;
        difficulty = level;
        game = new GameEngine(loadGlobalRules());
        history.clear();
        appendHistorySnapshot("Начало партии");
        clearSelection();
        hintMove = null;
        hintThinking = false;
        computerThinking = false;
        gameFinished = false;
        saveGame(true);
        showGameScreen();
        refreshGameScreen();
        runComputerIfNeeded();
    }

    private void showGameScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(8), dp(14), dp(12));
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("CHECKERS", 19, TEXT, true);
        title.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        title.setLetterSpacing(0.08f);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button menu = makeButton("Выход", false, this::requestExitGame);
        menu.setTextSize(13);
        menu.setMinHeight(dp(40));
        header.addView(menu, new LinearLayout.LayoutParams(dp(88), dp(40)));
        root.addView(header);

        statusView = label("", 16, TEXT, true);
        GradientDrawable statusBg = new GradientDrawable();
        statusBg.setColor(PANEL);
        statusBg.setCornerRadius(dp(14));
        statusView.setBackground(statusBg);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, dp(48));
        statusParams.topMargin = dp(6);
        statusParams.bottomMargin = dp(8);
        root.addView(statusView, statusParams);

        LinearLayout counters = new LinearLayout(this);
        counters.setOrientation(LinearLayout.HORIZONTAL);
        counters.setGravity(Gravity.CENTER_VERTICAL);
        leftScoreView = label("", 14, TEXT, true);
        rightScoreView = label("", 14, TEXT, true);
        styleScoreCounter(leftScoreView);
        styleScoreCounter(rightScoreView);
        LinearLayout.LayoutParams leftCounterParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        leftCounterParams.rightMargin = dp(5);
        LinearLayout.LayoutParams rightCounterParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
        rightCounterParams.leftMargin = dp(5);
        counters.addView(leftScoreView, leftCounterParams);
        counters.addView(rightScoreView, rightCounterParams);
        root.addView(counters, new LinearLayout.LayoutParams(-1, dp(46)));

        boardView = new BoardView();
        LinearLayout.LayoutParams boardParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        boardParams.topMargin = dp(2);
        boardParams.bottomMargin = dp(8);
        root.addView(boardView, boardParams);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        undoButton = makeButton("↶ Отмена", false, this::undoMove);
        hintButton = makeButton("Подсказка", false, this::showHint);
        Button history = makeButton("История", false, this::showHistory);
        Button restart = makeButton("Новая", false, this::confirmNewGame);
        addControl(controls, undoButton);
        addControl(controls, hintButton);
        addControl(controls, history);
        addControl(controls, restart);
        root.addView(controls, new LinearLayout.LayoutParams(-1, dp(52)));
        setContentView(root);
    }

    private void styleScoreCounter(TextView view) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(PANEL);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1), 0xff333333);
        view.setBackground(background);
        view.setPadding(dp(7), 0, dp(7), 0);
        view.setSingleLine(true);
        view.setGravity(Gravity.CENTER);
        view.setTextSize(13);
    }

    private int countPieces(int side) {
        if (game == null) return 0;
        int count = 0;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                if (game.board[row][col] * side > 0) count++;
            }
        }
        return count;
    }

    private void updatePieceCounters() {
        if (game == null || leftScoreView == null || rightScoreView == null) return;
        if (vsComputer) {
            leftScoreView.setText("Игрок: " + preferences.getInt("wins_human", 0) + " побед");
            rightScoreView.setText("ИИ: " + preferences.getInt("wins_ai", 0) + " побед");
        } else {
            leftScoreView.setText("⚪ Белые: " + preferences.getInt("wins_white", 0) + " побед");
            rightScoreView.setText("⚫ Чёрные: " + preferences.getInt("wins_black", 0) + " побед");
        }
    }

    private void requestExitGame() {
        if (game != null && !gameFinished) saveGame(true);
        showMainMenu();
    }

    private void discardSavedGame() {
        if (preferences == null) return;
        preferences.edit().putBoolean("active", false)
                .remove("board").remove("turn").remove("history")
                .remove("vsComputer").remove("humanSide").remove("difficulty")
                .apply();
    }

    private void cancelMoveAnimation() {
        ValueAnimator current = pieceAnimator;
        pieceAnimator = null;
        if (current != null) current.cancel();
        moveAnimating = false;
        animatedPath = null;
        animationProgress = 0f;
    }

    private void startMoveAnimation(GameEngine.Move move) {
        if (boardView == null || game == null || move == null || move.path.isEmpty()) return;
        cancelMoveAnimation();
        playMoveSound(move.isCapture());
        animatedFromRow = move.fromRow;
        animatedFromCol = move.fromCol;
        animatedPath = new ArrayList<>(move.path);
        GameEngine.Cell last = move.path.get(move.path.size() - 1);
        animatedPiece = game.board[last.row][last.col];
        animationProgress = 0f;
        moveAnimating = true;

        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        pieceAnimator = animator;
        animator.setDuration(move.isCapture() ? 285L : 245L);
        animator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        animator.addUpdateListener(value -> {
            animationProgress = (Float) value.getAnimatedValue();
            if (boardView != null) boardView.invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (pieceAnimator != animation) return;
                pieceAnimator = null;
                moveAnimating = false;
                animatedPath = null;
                inputAllowedAt = SystemClock.uptimeMillis() + 90L;
                refreshGameScreen();
                handler.postDelayed(() -> {
                    if (game != null) {
                        refreshGameScreen();
                        runComputerIfNeeded();
                    }
                }, 90L);
            }
        });
        animator.start();
    }

    private void playMoveSound(boolean capture) {
        if (!soundsEnabled || moveToneGenerator == null) return;
        try {
            if (capture) {
                moveToneGenerator.startTone(ToneGenerator.TONE_PROP_NACK, 105);
                handler.postDelayed(() -> {
                    if (soundsEnabled && moveToneGenerator != null) {
                        try { moveToneGenerator.startTone(ToneGenerator.TONE_PROP_ACK, 70); }
                        catch (RuntimeException ignored) { }
                    }
                }, 75L);
            } else {
                moveToneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP2, 78);
            }
        } catch (RuntimeException ignored) { }
    }

    private void addControl(LinearLayout row, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1f);
        params.leftMargin = dp(3);
        params.rightMargin = dp(3);
        row.addView(button, params);
        button.setTextSize(13);
        button.setPadding(dp(4), dp(4), dp(4), dp(4));
    }

    private void refreshGameScreen() {
        if (game == null || statusView == null) return;
        String sideName = game.turn == 1 ? "белые" : "чёрные";
        if (gameFinished) statusView.setText("Партия завершена");
        else if (hintThinking) statusView.setText("Ищу подходящий ход…");
        else if (computerThinking) statusView.setText("Компьютер думает…");
        else if (vsComputer && game.turn != humanSide) statusView.setText("Ход компьютера · " + sideName);
        else if (vsComputer) statusView.setText("Ваш ход · " + sideName);
        else statusView.setText("Ход: " + sideName);
        if (undoButton != null) {
            undoButton.setEnabled(canUndo());
            undoButton.setAlpha(canUndo() ? 1f : 0.42f);
        }
        if (hintButton != null) {
            boolean available = !gameFinished && !computerThinking && !hintThinking
                    && !moveAnimating && SystemClock.uptimeMillis() >= inputAllowedAt
                    && !isComputerTurn();
            hintButton.setEnabled(available);
            hintButton.setAlpha(available ? 1f : 0.45f);
        }
        updatePieceCounters();
        if (boardView != null) boardView.invalidate();
    }

    private String cellName(int row, int col) {
        return "" + (char) ('a' + col) + (8 - row);
    }

    private String moveNotation(GameEngine.Move move) {
        StringBuilder text = new StringBuilder(cellName(move.fromRow, move.fromCol));
        String separator = move.isCapture() ? " × " : " – ";
        for (GameEngine.Cell cell : move.path) text.append(separator).append(cellName(cell.row, cell.col));
        return text.toString();
    }

    private void showHistory() {
        StringBuilder text = new StringBuilder();
        for (int i = 1; i < history.size(); i++) {
            Snapshot item = history.get(i);
            text.append(i).append(". ").append(item.moveLabel).append('\n');
        }
        if (text.length() == 0) text.append("В этой партии ещё нет ходов.");
        TextView content = new TextView(this);
        content.setText(text.toString());
        content.setTextColor(TEXT);
        content.setTextSize(16);
        content.setPadding(dp(18), dp(12), dp(18), dp(12));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        new AlertDialog.Builder(this).setTitle("История ходов")
                .setView(scroll).setPositiveButton("Закрыть", null).show();
    }

    private void showHint() {
        if (game == null || gameFinished || computerThinking || hintThinking || moveAnimating
                || SystemClock.uptimeMillis() < inputAllowedAt || isComputerTurn()) return;
        final GameEngine expected = game;
        final GameEngine position = game.copy();
        hintThinking = true;
        hintMove = null;
        refreshGameScreen();
        Thread worker = new Thread(() -> {
            GameEngine.Move suggestion = CheckersAI.chooseMove(position, 9);
            handler.post(() -> {
                if (game != expected || gameFinished || boardView == null) return;
                hintThinking = false;
                hintMove = suggestion;
                refreshGameScreen();
                if (suggestion != null) {
                    Toast.makeText(this, "Подсказка: " + moveNotation(suggestion), Toast.LENGTH_LONG).show();
                }
            });
        }, "CheckersHint");
        worker.setDaemon(true);
        worker.start();
    }

    private boolean canUndo() {
        if (game == null || history.size() <= 1 || gameFinished || moveAnimating
                || SystemClock.uptimeMillis() < inputAllowedAt) return false;
        if (!vsComputer) return true;
        int steps = game.turn == humanSide ? 2 : 1;
        return history.size() - 1 >= steps;
    }

    private void undoMove() {
        if (!canUndo()) return;
        handler.removeCallbacksAndMessages(null);
        computerThinking = false;
        int steps = vsComputer && game.turn == humanSide ? 2 : 1;
        int target = history.size() - 1 - steps;
        Snapshot snapshot = history.get(target);
        String truncatedHistory = RustCheckers.truncateHistory(encodeHistory(), target + 1);
        if (truncatedHistory != null) readHistory(truncatedHistory);
        else while (history.size() > target + 1) history.remove(history.size() - 1);
        game = GameEngine.fromSaved(snapshot.board, snapshot.turn, game.rules);
        clearSelection();
        hintMove = null;
        hintThinking = false;
        gameFinished = false;
        saveGame(true);
        refreshGameScreen();
    }

    private void confirmNewGame() {
        new AlertDialog.Builder(this)
                .setTitle("Новая партия")
                .setMessage("Начать заново? Текущая партия будет заменена.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Начать", (dialog, which) -> {
                    resetVictoryCounters();
                    startGame(vsComputer, humanSide, difficulty);
                })
                .show();
    }

    private void clearSelection() {
        selectedMoves = null;
        selectedRow = selectedCol = -1;
        selectedStep = 0;
    }

    private void onBoardTap(int row, int col) {
        if (game == null || gameFinished || computerThinking || moveAnimating
                || SystemClock.uptimeMillis() < inputAllowedAt || isComputerTurn()) return;

        if (selectedMoves != null && !selectedMoves.isEmpty()) {
            ArrayList<GameEngine.Move> matching = new ArrayList<>();
            for (GameEngine.Move move : selectedMoves) {
                if (move.path.size() > selectedStep) {
                    GameEngine.Cell next = move.path.get(selectedStep);
                    if (next.row == row && next.col == col) matching.add(move);
                }
            }
            if (!matching.isEmpty()) {
                selectedMoves = matching;
                selectedStep++;
                selectedRow = row;
                selectedCol = col;
                GameEngine.Move complete = null;
                for (GameEngine.Move move : matching) {
                    if (move.path.size() == selectedStep) { complete = move; break; }
                }
                if (complete != null) applyMove(complete);
                else if (boardView != null) boardView.invalidate();
                return;
            }
            if (selectedStep > 0) return;
        }

        if (game.board[row][col] * game.turn > 0) {
            ArrayList<GameEngine.Move> moves = game.legalMoves();
            ArrayList<GameEngine.Move> fromPiece = new ArrayList<>();
            for (GameEngine.Move move : moves) {
                if (move.fromRow == row && move.fromCol == col) fromPiece.add(move);
            }
            if (!fromPiece.isEmpty()) {
                selectedMoves = fromPiece;
                selectedRow = row;
                selectedCol = col;
                selectedStep = 0;
            } else clearSelection();
        } else clearSelection();
        if (boardView != null) boardView.invalidate();
    }

    private void applyMove(GameEngine.Move move) {
        String notation = moveNotation(move);
        game.apply(move);
        startMoveAnimation(move);
        hintMove = null;
        appendHistorySnapshot(notation);
        clearSelection();
        computerThinking = false;
        saveGame(true);
        checkGameEndOrContinue();
    }

    private void checkGameEndOrContinue() {
        if (game.legalMoves().isEmpty()) {
            finishGame();
            return;
        }
        String current = game.serialize();
        Integer rustRepetitions = RustCheckers.repetitionCount(encodeHistory(), current, game.turn);
        int repetitions = rustRepetitions == null ? 0 : rustRepetitions;
        if (rustRepetitions == null) {
            for (Snapshot snapshot : history) {
                if (snapshot.turn == game.turn && snapshot.board.equals(current)) repetitions++;
            }
        }
        if (repetitions >= 3) {
            finishDraw("Одна и та же позиция повторилась три раза.");
            return;
        }
        refreshGameScreen();
        runComputerIfNeeded();
    }

    private void runComputerIfNeeded() {
        if (!isComputerTurn() || gameFinished || game == null || computerThinking || moveAnimating) return;
        computerThinking = true;
        refreshGameScreen();
        final GameEngine expectedGame = game;
        final GameEngine searchPosition = game.copy();
        final int searchLevel = difficulty;
        Thread worker = new Thread(() -> {
            GameEngine.Move move = CheckersAI.chooseMove(searchPosition, searchLevel);
            handler.post(() -> {
                if (game != expectedGame || gameFinished || boardView == null || !isComputerTurn()) return;
                computerThinking = false;
                if (move == null) {
                    finishGame();
                    return;
                }
                String notation = moveNotation(move);
                game.apply(move);
                startMoveAnimation(move);
                appendHistorySnapshot(notation);
                saveGame(true);
                checkGameEndOrContinue();
            });
        }, "CheckersAI");
        worker.setDaemon(true);
        worker.start();
    }

    private boolean isComputerTurn() {
        return vsComputer && game != null && game.turn != humanSide;
    }

    private void finishGame() {
        if (gameFinished) return;
        gameFinished = true;
        computerThinking = false;
        int winner = -game.turn;
        recordResult(winner);
        recordWin(winner);
        String winnerName = winner == 1 ? "Белые" : "Чёрные";
        // Победа завершает раунд без всплывающего окна.
        // Сразу начинается новый раунд с теми же настройками.
        startGame(vsComputer, humanSide, difficulty);
    }

    private void finishDraw(String reason) {
        if (gameFinished) return;
        gameFinished = true;
        recordResult(0);
        computerThinking = false;
        // После ничьей также автоматически начинается новый раунд.
        startGame(vsComputer, humanSide, difficulty);
    }

    private void continueSavedGame() {
        String encoded;
        int nextTurn;
        String[] versionedSave = RustCheckers.decodeSavedState(preferences.getString("saveState", null));
        if (versionedSave != null) {
            encoded = versionedSave[0];
            try { nextTurn = Integer.parseInt(versionedSave[1]); }
            catch (NumberFormatException invalidSave) {
                showMainMenu();
                return;
            }
        } else {
            // Backward compatibility for saves created before the versioned Rust format.
            encoded = preferences.getString("board", "");
            nextTurn = preferences.getInt("turn", 1);
        }
        RulesConfig savedRules = loadRules("gameRule_", loadGlobalRules());
        GameEngine restored = GameEngine.fromSaved(encoded, nextTurn, savedRules);
        if (restored == null) {
            showMainMenu();
            return;
        }
        game = restored;
        inputAllowedAt = 0L;
        vsComputer = preferences.getBoolean("vsComputer", true);
        humanSide = preferences.getInt("humanSide", 1);
        int savedDifficulty = preferences.getInt("difficulty", 5);
        difficulty = Math.max(1, Math.min(9, savedDifficulty));
        readHistory(preferences.getString("history", ""));
        if (history.isEmpty() || !history.get(history.size() - 1).board.equals(encoded)) {
            appendHistorySnapshot("Продолжение");
        }
        clearSelection();
        hintMove = null;
        hintThinking = false;
        gameFinished = false;
        computerThinking = false;
        showGameScreen();
        refreshGameScreen();
        runComputerIfNeeded();
    }

    private String encodeHistory() {
        StringBuilder out = new StringBuilder();
        for (Snapshot snapshot : history) {
            if (out.length() > 0) out.append(';');
            out.append(snapshot.board).append(':').append(snapshot.turn)
                    .append(':').append(snapshot.moveLabel.replace(";", ",").replace(":", ","));
        }
        return out.toString();
    }

    private void appendHistorySnapshot(String label) {
        String encoded = RustCheckers.appendHistory(encodeHistory(), game.serialize(), game.turn, label);
        if (encoded != null) {
            readHistory(encoded);
        } else {
            history.add(new Snapshot(game.serialize(), game.turn, label));
            if (history.size() > 101) history.remove(0);
        }
    }

    private void readHistory(String stored) {
        history.clear();
        if (stored == null || stored.isEmpty()) return;

        Integer rustCount = RustCheckers.historyCount(stored);
        if (rustCount != null) {
            for (int index = 0; index < rustCount; index++) {
                String entry = RustCheckers.historyEntry(stored, index);
                if (entry == null || entry.length() < 66 || entry.charAt(64) != ':') continue;
                try {
                    String encodedBoard = entry.substring(0, 64);
                    int second = entry.indexOf(':', 65);
                    String turnText = second < 0 ? entry.substring(65) : entry.substring(65, second);
                    String moveLabel = second < 0 ? "" : entry.substring(second + 1);
                    int nextTurn = Integer.parseInt(turnText);
                    if (GameEngine.fromSaved(encodedBoard, nextTurn) != null) {
                        history.add(new Snapshot(encodedBoard, nextTurn, moveLabel));
                    }
                } catch (NumberFormatException ignored) { }
            }
            return;
        }

        // Legacy JVM fallback when the Rust library is unavailable.
        String[] entries = stored.split(";");
        for (String entry : entries) {
            int first = entry.indexOf(':');
            if (first != 64) continue;
            int second = entry.indexOf(':', first + 1);
            try {
                String encodedBoard = entry.substring(0, first);
                String turnText = second < 0 ? entry.substring(first + 1) : entry.substring(first + 1, second);
                String moveLabel = second < 0 ? "" : entry.substring(second + 1);
                int nextTurn = Integer.parseInt(turnText);
                if (GameEngine.fromSaved(encodedBoard, nextTurn) != null) {
                    history.add(new Snapshot(encodedBoard, nextTurn, moveLabel));
                }
            } catch (NumberFormatException ignored) { }
        }
    }

    private void saveGame(boolean active) {
        if (preferences == null || game == null) return;
        String historyToStore = RustCheckers.validateHistory(encodeHistory());
        if (historyToStore == null) historyToStore = encodeHistory();
        SharedPreferences.Editor editor = preferences.edit()
                .putBoolean("active", active && !gameFinished)
                .putString("board", game.serialize())
                .putInt("turn", game.turn)
                .putBoolean("vsComputer", vsComputer)
                .putInt("humanSide", humanSide)
                .putInt("difficulty", difficulty)
                .putString("history", historyToStore);
        String versionedSave = RustCheckers.encodeSavedState(game.serialize(), game.turn);
        if (versionedSave != null) editor.putString("saveState", versionedSave);
        saveRules(editor, "gameRule_", game.rules);
        editor.apply();
    }

    @Override protected void onPause() {
        saveGame(!gameFinished);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (moveToneGenerator != null) {
            moveToneGenerator.release();
            moveToneGenerator = null;
        }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (boardView != null && game != null) requestExitGame();
        else super.onBackPressed();
    }

    private final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int lightSquare() {
            if (boardTheme == 1) return 0xffead9b7;
            if (boardTheme == 2) return 0xffdce7ed;
            if (boardTheme == 3) return 0xfff1f3f6;
            return 0xfff2f2ed;
        }
        private int darkSquare() {
            if (boardTheme == 1) return 0xff916a47;
            if (boardTheme == 2) return 0xff454545;
            if (boardTheme == 3) return 0xff111722;
            return 0xff101010;
        }
        private final boolean flipped = vsComputer && humanSide == -1;

        BoardView() {
            super(MainActivity.this);
            setContentDescription("Шашечная доска 8 на 8");
        }

        private float boardSize() { return Math.max(0, Math.min(getWidth(), getHeight()) - dp(14)); }
        private float boardLeft(float size) { return (getWidth() - size) / 2f; }
        private float boardTop(float size) { return (getHeight() - size) / 2f; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float size = boardSize();
            if (size <= 0 || game == null) return;
            float left = boardLeft(size), top = boardTop(size), cell = size / 8f;
            rect.set(left - dp(4), top - dp(4), left + size + dp(4), top + size + dp(4));
            paint.setColor(boardTheme == 3 ? 0xff3a3a3a : 0xff303030);
            canvas.drawRoundRect(rect, dp(9), dp(9), paint);

            for (int dr = 0; dr < 8; dr++) {
                for (int dc = 0; dc < 8; dc++) {
                    int row = flipped ? 7 - dr : dr;
                    int col = flipped ? 7 - dc : dc;
                    float x = left + dc * cell, y = top + dr * cell;
                    paint.setColor((dr + dc) % 2 == 0 ? lightSquare() : darkSquare());
                    canvas.drawRect(x, y, x + cell, y + cell, paint);
                    if (row == selectedRow && col == selectedCol) {
                        paint.setColor(0x8839ff14);
                        canvas.drawRect(x, y, x + cell, y + cell, paint);
                    }
                    int visiblePiece = game.board[row][col];
                    if (moveAnimating && animatedPath != null && !animatedPath.isEmpty()) {
                        GameEngine.Cell destination = animatedPath.get(animatedPath.size() - 1);
                        if (row == destination.row && col == destination.col) visiblePiece = 0;
                    }
                    drawPiece(canvas, visiblePiece, x + cell / 2f, y + cell / 2f, cell);
                }
            }

            if (hintMove != null && !hintMove.path.isEmpty()) {
                GameEngine.Cell target = hintMove.path.get(0);
                int dr = flipped ? 7 - target.row : target.row;
                int dc = flipped ? 7 - target.col : target.col;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(dp(2), cell * 0.045f));
                paint.setColor(0xffffc45d);
                canvas.drawCircle(left + (dc + 0.5f) * cell,
                        top + (dr + 0.5f) * cell, cell * 0.28f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            if (selectedMoves != null) {
                for (GameEngine.Move move : selectedMoves) {
                    if (selectedStep < move.path.size()) {
                        GameEngine.Cell target = move.path.get(selectedStep);
                        int dr = flipped ? 7 - target.row : target.row;
                        int dc = flipped ? 7 - target.col : target.col;
                        paint.setColor(0xff39ff14);
                        canvas.drawCircle(left + (dc + 0.5f) * cell,
                                top + (dr + 0.5f) * cell, cell * 0.105f, paint);
                    }
                }
            }
            if (moveAnimating && animatedPath != null && !animatedPath.isEmpty()) {
                int segments = animatedPath.size();
                float position = Math.min(0.9999f, animationProgress) * segments;
                int segment = Math.min(segments - 1, (int) position);
                float fraction = position - segment;
                int fromRow = segment == 0 ? animatedFromRow : animatedPath.get(segment - 1).row;
                int fromCol = segment == 0 ? animatedFromCol : animatedPath.get(segment - 1).col;
                GameEngine.Cell target = animatedPath.get(segment);
                int displayFromRow = flipped ? 7 - fromRow : fromRow;
                int displayFromCol = flipped ? 7 - fromCol : fromCol;
                int displayToRow = flipped ? 7 - target.row : target.row;
                int displayToCol = flipped ? 7 - target.col : target.col;
                float fromX = left + (displayFromCol + 0.5f) * cell;
                float fromY = top + (displayFromRow + 0.5f) * cell;
                float toX = left + (displayToCol + 0.5f) * cell;
                float toY = top + (displayToRow + 0.5f) * cell;
                drawAnimatedPiece(canvas, animatedPiece,
                        fromX + (toX - fromX) * fraction,
                        fromY + (toY - fromY) * fraction, cell);
            }
        }

        private void drawAnimatedPiece(Canvas canvas, int value, float cx, float cy, float cell) {
            if (value == 0) return;
            float pulse = 0.5f + 0.5f * (float) Math.sin(animationProgress * Math.PI);
            int alpha = 95 + (int) (75f * pulse);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((alpha << 24) | (SECONDARY_GREEN & 0x00ffffff));
            paint.setShadowLayer(dp(15), 0, 0, SECONDARY_GREEN);
            canvas.drawCircle(cx, cy, cell * (0.43f + 0.025f * pulse), paint);
            paint.clearShadowLayer();
            drawPiece(canvas, value, cx, cy, cell);
        }

        private void drawPiece(Canvas canvas, int value, float cx, float cy, float cell) {
            if (value == 0) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShadowLayer(dp(2), 0, dp(2), 0x66000000);
            paint.setColor(0xff07120a);
            canvas.drawCircle(cx, cy, cell * 0.405f, paint);
            paint.clearShadowLayer();
            paint.setColor(value > 0 ? 0xffffffff : 0xff171717);
            canvas.drawCircle(cx, cy - cell * 0.015f, cell * 0.355f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, cell * 0.025f));
            paint.setColor(value > 0 ? 0xfff4fff1 : 0xff39ff14);
            canvas.drawCircle(cx, cy - cell * 0.015f, cell * 0.275f, paint);
            paint.setStyle(Paint.Style.FILL);
            if (Math.abs(value) == 2) drawCrown(canvas, cx, cy, cell, value > 0);
        }

        private void drawCrown(Canvas canvas, float cx, float cy, float cell, boolean white) {
            float s = cell * 0.22f;
            Path crown = new Path();
            crown.moveTo(cx - s, cy + s * 0.55f);
            crown.lineTo(cx - s * 0.82f, cy - s * 0.55f);
            crown.lineTo(cx - s * 0.27f, cy - s * 0.02f);
            crown.lineTo(cx, cy - s * 0.95f);
            crown.lineTo(cx + s * 0.27f, cy - s * 0.02f);
            crown.lineTo(cx + s * 0.82f, cy - s * 0.55f);
            crown.lineTo(cx + s, cy + s * 0.55f);
            crown.close();
            paint.setColor(SECONDARY_GREEN);
            paint.setShadowLayer(dp(7), 0, 0, SECONDARY_GREEN);
            canvas.drawPath(crown, paint);
            paint.clearShadowLayer();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_UP) return true;
            float size = boardSize();
            if (size <= 0) return true;
            float left = boardLeft(size), top = boardTop(size), cell = size / 8f;
            float x = event.getX() - left, y = event.getY() - top;
            if (x < 0 || y < 0 || x >= size || y >= size) return true;
            int displayCol = (int) (x / cell), displayRow = (int) (y / cell);
            int row = flipped ? 7 - displayRow : displayRow;
            int col = flipped ? 7 - displayCol : displayCol;
            onBoardTap(row, col);
            return true;
        }
    }
}
