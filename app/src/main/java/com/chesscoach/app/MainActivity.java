package com.chesscoach.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Coach coach = new Coach();
    private final List<Board> history = new ArrayList<>();
    private Engine engine;
    private BoardView view;
    private CoachView face;
    private TextView bubble, eloText, status;
    private Button hintButton, sharpButton;
    private SharedPreferences prefs;
    private boolean userWhite = true, hints;
    private int elo;
    private String comment = "";
    private String cachedFen;          // разбор текущей позиции, чтобы не считать дважды
    private Engine.Result cached;
    private float grabX, grabY;
    private volatile int game; // растёт при новой партии и отмене: старые ответы выбрасываются

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("s", MODE_PRIVATE);
        elo = prefs.getInt("elo", 800);
        hints = prefs.getBoolean("hints", true);
        coach.sharp = prefs.getBoolean("sharp", false);

        LinearLayout root = column();
        root.setBackgroundColor(0xFF1C1C1E);
        status = text(16, 0xFFFF8C1A);
        status.setPadding(dp(12), dp(8), dp(12), dp(4));
        root.addView(status);

        LinearLayout talk = new LinearLayout(this);
        talk.setPadding(dp(8), dp(4), dp(8), dp(8));
        face = new CoachView(this);
        talk.addView(face, new LinearLayout.LayoutParams(dp(72), dp(72)));
        bubble = text(16, 0xFF111111);
        bubble.setPadding(dp(12), dp(10), dp(12), dp(10));
        bubble.setBackground(round(0xFFFFFFFF));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(bubble);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, -1, 1);
        bp.leftMargin = dp(8);
        talk.addView(scroll, bp);
        root.addView(talk, new LinearLayout.LayoutParams(-1, dp(140)));

        view = new BoardView(this);
        view.listener = new BoardView.Listener() {
            public void onMove(List<Board.Move> options) { choose(options); }
        };
        LinearLayout holder = column();
        holder.setGravity(Gravity.CENTER);
        holder.addView(view);
        root.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1));

        eloText = text(14, 0xFFCCCCCC);
        eloText.setPadding(dp(16), 0, dp(16), 0);
        root.addView(eloText);
        SeekBar bar = new SeekBar(this);
        bar.setMax(26);
        bar.setProgress((elo - 400) / 100);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                elo = 400 + v * 100;
                prefs.edit().putInt("elo", elo).apply();
                labels();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(bar);

        LinearLayout row1 = new LinearLayout(this), row2 = new LinearLayout(this);
        button(row1, "Белыми", new Runnable() { public void run() { newGame(true); } });
        button(row1, "Чёрными", new Runnable() { public void run() { newGame(false); } });
        button(row1, "Отменить", new Runnable() { public void run() { undo(); } });
        hintButton = button(row2, "", new Runnable() { public void run() {
            hints = !hints;
            prefs.edit().putBoolean("hints", hints).apply();
            labels();
            if (userToMove()) userTurn();
        } });
        sharpButton = button(row2, "", new Runnable() { public void run() {
            coach.sharp = !coach.sharp;
            prefs.edit().putBoolean("sharp", coach.sharp).apply();
            labels();
        } });
        root.addView(row1);
        root.addView(row2);
        setContentView(root);

        labels();
        root.setClipChildren(false);
        talk.setClipChildren(false);
        talk.setClipToPadding(false);
        talk.setZ(dp(20)); // персонаж поверх доски, когда его тащат
        face.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    grabX = e.getRawX() - v.getTranslationX();
                    grabY = e.getRawY() - v.getTranslationY();
                } else if (e.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                    v.setTranslationX(e.getRawX() - grabX);
                    v.setTranslationY(e.getRawY() - grabY);
                }
                return true;
            }
        });
        newGame(true);
        background(new Job() { public Runnable run() throws Exception {
            engine();
            return new Runnable() { public void run() {} };
        } });
    }

    private void labels() {
        eloText.setText("Сила бота: около " + elo + " Elo (приблизительно)");
        hintButton.setText(hints ? "Начеку: вкл" : "Начеку: выкл");
        sharpButton.setText(coach.sharp ? "Язвительный" : "Добрый");
        face.sharp = coach.sharp;
        face.invalidate();
    }

    private Board board() { return history.get(history.size() - 1); }
    private List<String> keys() {
        List<String> k = new ArrayList<>();
        for (Board b : history) k.add(b.key());
        return k;
    }
    private boolean userToMove() {
        return board().white == userWhite && Coach.result(board(), keys()) == null;
    }

    private void newGame(boolean white) {
        game++;
        userWhite = white;
        view.flipped = !white;
        history.clear();
        history.add(Board.start());
        view.show(board(), -1, -1);
        comment = "Привет! Играем. Я буду разбирать твои ходы.";
        say(comment, false);
        if (white) userTurn(); else botTurn();
    }

    private void undo() {
        if (history.size() < 2) return;
        game++;
        do history.remove(history.size() - 1);
        while (history.size() > 1 && board().white != userWhite);
        view.show(board(), -1, -1);
        comment = "Вернули ход. Подумай ещё.";
        say(comment, false);
        if (board().white == userWhite) userTurn(); else botTurn();
    }

    private void say(String s, boolean alert) {
        bubble.setText(s);
        face.alert = alert;
        face.invalidate();
    }

    private Engine engine() throws Exception {
        if (engine == null) engine = new Engine(getApplicationInfo().nativeLibraryDir + "/libstockfish.so");
        return engine;
    }

    /** Вызывать только из фонового потока. */
    private Engine.Result analyse(Board b) throws Exception {
        String fen = b.fen();
        if (!fen.equals(cachedFen)) {
            cached = engine().analyse(fen, 350);
            cachedFen = fen;
        }
        return cached;
    }

    private interface Job { Runnable run() throws Exception; }

    /** Считает в фоне, результат применяет на экране, если партия не сменилась. */
    private void background(final Job job) {
        final int id = game;
        worker.execute(new Runnable() { public void run() {
            if (id != game) return;
            try {
                final Runnable ui = job.run();
                runOnUiThread(new Runnable() { public void run() { if (id == game) ui.run(); } });
            } catch (final Exception e) {
                if (engine != null) engine.close();
                engine = null;
                runOnUiThread(new Runnable() { public void run() { say("Движок не отвечает: " + e.getMessage(), true); } });
            }
        } });
    }

    private void userTurn() {
        view.enabled = true;
        status.setText("Твой ход");
        if (!hints) { say(comment, false); return; }
        final Board b = board().copy();
        background(new Job() { public Runnable run() throws Exception {
            Engine.Result now = analyse(b);
            Board.Move threat = null;
            int ifPass = 0;
            if (!b.inCheck(b.white)) {
                Board passed = Coach.passed(b);
                Engine.Result r = engine().analyse(passed.fen(), 250);
                threat = passed.find(r.best);
                ifPass = r.score;
            }
            final String w = coach.warn(b, threat, ifPass, now.score, b.find(now.best));
            return new Runnable() { public void run() {
                if (hints) say(w.isEmpty() ? comment : comment + "\n\n\u26A0 " + w, !w.isEmpty());
            } };
        } });
    }

    private void choose(final List<Board.Move> options) {
        if (options.size() == 1) { play(options.get(0)); return; }
        final int id = game;
        new AlertDialog.Builder(this).setTitle("В кого превратить?")
                .setItems(new String[]{"Ферзь", "Ладья", "Слон", "Конь"}, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) { if (id == game) play(options.get(i)); }
                }).show();
    }

    private void push(Board.Move m) {
        Board n = board().copy();
        n.apply(m);
        history.add(n);
        view.show(n, m.from, m.to);
    }

    private void play(final Board.Move m) {
        if (!view.enabled) return;
        view.enabled = false;
        game++;
        final Board before = board().copy();
        push(m);
        status.setText("Думаю над твоим ходом…");
        final String over = Coach.result(board(), keys());
        final Board after = board().copy();
        background(new Job() { public Runnable run() throws Exception {
            Engine.Result best = analyse(before);
            Engine.Result next = over == null ? engine().analyse(after.fen(), 350) : null;
            final String text = coach.review(before, m, best.score,
                    next == null ? 0 : -next.score, m.uci().equals(best.best),
                    next == null ? null : after.find(next.best));
            return new Runnable() { public void run() {
                comment = text;
                say(text, false);
                if (over != null) status.setText(over); else botTurn();
            } };
        } });
    }

    private void botTurn() {
        view.enabled = false;
        status.setText("Ход бота…");
        final Board b = board().copy();
        final int level = elo;
        background(new Job() { public Runnable run() throws Exception {
            final String u = engine().botMove(b, level, 250);
            return new Runnable() { public void run() {
                push(board().find(u));
                String over = Coach.result(board(), keys());
                if (over != null) status.setText(over); else userTurn();
            } };
        } });
    }

    @Override protected void onDestroy() {
        game++;
        worker.shutdownNow();
        if (engine != null) engine.close();
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private TextView text(int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }
    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        return g;
    }
    private Button button(LinearLayout row, String label, final Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(0xFF111111);
        b.setBackground(round(0xFFFF8C1A));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { action.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        row.addView(b, lp);
        return b;
    }
}
