package com.checkersgame;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final String PREFS = "checkers_local_game";
    private static final int BG = 0xff030604;
    private static final int PANEL = 0xff101a13;
    private static final int ACCENT = 0xff79a879;
    private static final int TEXT = 0xffffffff;
    private static final int MUTED = 0xffb8c2b8;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Snapshot> history = new ArrayList<>();
    private SharedPreferences preferences;
    private GameEngine game;
    private BoardView boardView;
    private TextView statusView;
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
        migrateStatisticsToComputerOnly();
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
        button.setTextColor(primary ? 0xff13211c : TEXT);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(54));
        button.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? ACCENT : PANEL);
        shape.setCornerRadius(dp(16));
        button.setBackground(shape);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void showMainMenu() {
        handler.removeCallbacksAndMessages(null);
        boardView = null;
        statusView = null;
        undoButton = null;
        hintButton = null;
        computerThinking = false;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        scroll.addView(root);

        TextView title = label("ШАШКИ", 39, TEXT, false);
        title.setLetterSpacing(0.10f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, dp(100));
        titleParams.bottomMargin = dp(20);
        root.addView(title, titleParams);

        boolean saved = preferences.getBoolean("active", false)
                && !preferences.getString("board", "").isEmpty();
        if (saved) addMenuButton(root, "Продолжить", "↻", this::continueSavedGame, 0);
        addMenuButton(root, "Играть", "♟", this::chooseSide, 0);
        addMenuButton(root, "Игра вдвоём", "♟", () -> startGame(false, 1, 5), 0);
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
                new int[]{0xff526b54, 0xff263c2b, 0xff0a100b, 0xff020302});
        background.setCornerRadius(dp(48));
        background.setStroke(dp(2), 0xff405d43);
        button.setBackground(background);
        button.setElevation(dp(5));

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
        new AlertDialog.Builder(this).setTitle("Настройки")
                .setItems(new String[]{"Оформление доски", "Правила игры"}, (dialog, which) -> {
                    if (which == 0) chooseBoardTheme();
                    else showRules();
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
        divider.setBackgroundColor(0xff26372b);
        content.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        return toggle;
    }

    private void showRuleSettings() {
        RulesConfig current = loadGlobalRules();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable panelBackground = new GradientDrawable();
        panelBackground.setColor(0xff101a13);
        panelBackground.setCornerRadius(dp(18));
        panelBackground.setStroke(dp(1), 0xff344b38);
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

    private void showStatistics() {
        int played = preferences.getInt("statsPlayed", 0);
        int white = preferences.getInt("statsWhite", 0);
        int black = preferences.getInt("statsBlack", 0);
        int draws = preferences.getInt("statsDraws", 0);
        String stats = "Партии против компьютера\n\n"
                + "Сыграно партий: " + played + "\n"
                + "Побед белых: " + white + "\n"
                + "Побед чёрных: " + black + "\n"
                + "Ничьих: " + draws;
        new AlertDialog.Builder(this).setTitle("Статистика")
                .setMessage(stats).setPositiveButton("Закрыть", null)
                .setNeutralButton("Сбросить", (dialog, which) ->
                        new AlertDialog.Builder(this).setTitle("Сбросить статистику?")
                                .setNegativeButton("Отмена", null)
                                .setPositiveButton("Сбросить", (d, w) -> preferences.edit()
                                        .putInt("statsPlayed", 0).putInt("statsWhite", 0)
                                        .putInt("statsBlack", 0).putInt("statsDraws", 0).apply())
                                .show()).show();
    }

    private void recordResult(int result) {
        if (!vsComputer) return;
        preferences.edit().putInt("statsPlayed", preferences.getInt("statsPlayed", 0) + 1)
                .putInt(result == 1 ? "statsWhite" : result == -1 ? "statsBlack" : "statsDraws",
                        preferences.getInt(result == 1 ? "statsWhite" : result == -1 ? "statsBlack" : "statsDraws", 0) + 1)
                .apply();
    }

    private void chooseBoardTheme() {
        new AlertDialog.Builder(this).setTitle("Оформление доски")
                .setSingleChoiceItems(new String[]{"Лесная", "Классическая", "Синяя"}, boardTheme,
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
        new AlertDialog.Builder(this)
                .setTitle("За кого играть?")
                .setItems(new String[]{"Белыми — первый ход", "Чёрными — компьютер начнёт"}, (dialog, which) -> {
                    int side = which == 0 ? 1 : -1;
                    chooseDifficulty(side);
                }).show();
    }

    private void chooseDifficulty(int side) {
        new AlertDialog.Builder(this)
                .setTitle("Сложность компьютера")
                .setItems(new String[]{"1 · Новичок", "2 · Очень лёгкая", "3 · Лёгкая",
                        "4 · Ниже средней", "5 · Средняя", "6 · Выше средней",
                        "7 · Сильная", "8 · Мастер", "9 · Чемпион"}, (dialog, which) ->
                        startGame(true, side, which + 1)).show();
    }

    private void startGame(boolean againstComputer, int side, int level) {
        handler.removeCallbacksAndMessages(null);
        vsComputer = againstComputer;
        humanSide = side;
        difficulty = level;
        game = new GameEngine(loadGlobalRules());
        history.clear();
        history.add(new Snapshot(game.serialize(), game.turn, "Начало партии"));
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
        Button menu = makeButton("Меню", false, () -> {
            saveGame(!gameFinished);
            showMainMenu();
        });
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
            boolean available = !gameFinished && !computerThinking && !hintThinking && !isComputerTurn();
            hintButton.setEnabled(available);
            hintButton.setAlpha(available ? 1f : 0.45f);
        }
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
        if (game == null || gameFinished || computerThinking || hintThinking || isComputerTurn()) return;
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
        if (game == null || history.size() <= 1 || gameFinished) return false;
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
        while (history.size() > target + 1) history.remove(history.size() - 1);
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
                .setPositiveButton("Начать", (dialog, which) -> startGame(vsComputer, humanSide, difficulty))
                .show();
    }

    private void clearSelection() {
        selectedMoves = null;
        selectedRow = selectedCol = -1;
        selectedStep = 0;
    }

    private void onBoardTap(int row, int col) {
        if (game == null || gameFinished || computerThinking || isComputerTurn()) return;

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
        hintMove = null;
        history.add(new Snapshot(game.serialize(), game.turn, notation));
        if (history.size() > 101) history.remove(0);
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
        int repetitions = 0;
        String current = game.serialize();
        for (Snapshot snapshot : history) {
            if (snapshot.turn == game.turn && snapshot.board.equals(current)) repetitions++;
        }
        if (repetitions >= 3) {
            finishDraw("Одна и та же позиция повторилась три раза.");
            return;
        }
        refreshGameScreen();
        runComputerIfNeeded();
    }

    private void runComputerIfNeeded() {
        if (!isComputerTurn() || gameFinished || game == null || computerThinking) return;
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
                history.add(new Snapshot(game.serialize(), game.turn, notation));
                if (history.size() > 101) history.remove(0);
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
        String winnerName = winner == 1 ? "Белые" : "Чёрные";
        saveGame(false);
        refreshGameScreen();
        new AlertDialog.Builder(this)
                .setTitle(winnerName + " победили")
                .setMessage("У соперника не осталось допустимых ходов.")
                .setPositiveButton("Новая партия", (dialog, which) -> startGame(vsComputer, humanSide, difficulty))
                .setNegativeButton("В меню", (dialog, which) -> showMainMenu())
                .setCancelable(false)
                .show();
    }

    private void finishDraw(String reason) {
        if (gameFinished) return;
        gameFinished = true;
        recordResult(0);
        computerThinking = false;
        saveGame(false);
        refreshGameScreen();
        new AlertDialog.Builder(this).setTitle("Ничья")
                .setMessage(reason)
                .setPositiveButton("Новая партия", (dialog, which) -> startGame(vsComputer, humanSide, difficulty))
                .setNegativeButton("В меню", (dialog, which) -> showMainMenu())
                .setCancelable(false).show();
    }

    private void continueSavedGame() {
        String encoded = preferences.getString("board", "");
        int nextTurn = preferences.getInt("turn", 1);
        RulesConfig savedRules = loadRules("gameRule_", loadGlobalRules());
        GameEngine restored = GameEngine.fromSaved(encoded, nextTurn, savedRules);
        if (restored == null) {
            showMainMenu();
            return;
        }
        game = restored;
        vsComputer = preferences.getBoolean("vsComputer", true);
        humanSide = preferences.getInt("humanSide", 1);
        int savedDifficulty = preferences.getInt("difficulty", 5);
        difficulty = savedDifficulty <= 2 ? Math.max(1, savedDifficulty * 4 + 1)
                : Math.max(1, Math.min(9, savedDifficulty));
        readHistory(preferences.getString("history", ""));
        if (history.isEmpty() || !history.get(history.size() - 1).board.equals(encoded)) {
            history.add(new Snapshot(encoded, nextTurn, "Продолжение"));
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

    private void readHistory(String stored) {
        history.clear();
        if (stored == null || stored.isEmpty()) return;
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
        StringBuilder savedHistory = new StringBuilder();
        for (Snapshot snapshot : history) {
            if (savedHistory.length() > 0) savedHistory.append(';');
            savedHistory.append(snapshot.board).append(':').append(snapshot.turn)
                    .append(':').append(snapshot.moveLabel.replace(";", ","));
        }
        SharedPreferences.Editor editor = preferences.edit()
                .putBoolean("active", active && !gameFinished)
                .putString("board", game.serialize())
                .putInt("turn", game.turn)
                .putBoolean("vsComputer", vsComputer)
                .putInt("humanSide", humanSide)
                .putInt("difficulty", difficulty)
                .putString("history", savedHistory.toString());
        saveRules(editor, "gameRule_", game.rules);
        editor.apply();
    }

    @Override protected void onPause() {
        saveGame(!gameFinished);
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (boardView != null && game != null) {
            saveGame(!gameFinished);
            showMainMenu();
        } else super.onBackPressed();
    }

    private final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int lightSquare() {
            return boardTheme == 1 ? 0xffead9b7 : boardTheme == 2 ? 0xffdce7ed : 0xffe6ddc9;
        }
        private int darkSquare() {
            return boardTheme == 1 ? 0xff916a47 : boardTheme == 2 ? 0xff526f91 : 0xff456b5c;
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
            paint.setColor(0xffc7b99f);
            canvas.drawRoundRect(rect, dp(9), dp(9), paint);

            for (int dr = 0; dr < 8; dr++) {
                for (int dc = 0; dc < 8; dc++) {
                    int row = flipped ? 7 - dr : dr;
                    int col = flipped ? 7 - dc : dc;
                    float x = left + dc * cell, y = top + dr * cell;
                    paint.setColor((dr + dc) % 2 == 0 ? lightSquare() : darkSquare());
                    canvas.drawRect(x, y, x + cell, y + cell, paint);
                    if (row == selectedRow && col == selectedCol) {
                        paint.setColor(0x8879b88c);
                        canvas.drawRect(x, y, x + cell, y + cell, paint);
                    }
                    drawPiece(canvas, game.board[row][col], x + cell / 2f, y + cell / 2f, cell);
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
                        paint.setColor(0xffd5e8bd);
                        canvas.drawCircle(left + (dc + 0.5f) * cell,
                                top + (dr + 0.5f) * cell, cell * 0.105f, paint);
                    }
                }
            }
        }

        private void drawPiece(Canvas canvas, int value, float cx, float cy, float cell) {
            if (value == 0) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setShadowLayer(dp(2), 0, dp(2), 0x66000000);
            paint.setColor(0xff19211d);
            canvas.drawCircle(cx, cy, cell * 0.405f, paint);
            paint.clearShadowLayer();
            paint.setColor(value > 0 ? 0xfff5f0e2 : 0xff242b28);
            canvas.drawCircle(cx, cy - cell * 0.015f, cell * 0.355f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, cell * 0.025f));
            paint.setColor(value > 0 ? 0xffc5b99f : 0xff65736b);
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
            paint.setColor(white ? 0xff8a6a2c : 0xffe3bd5a);
            canvas.drawPath(crown, paint);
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
