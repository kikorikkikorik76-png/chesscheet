package com.chesscoach.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

public class BoardView extends View {
    public interface Listener { void onMove(List<Board.Move> options); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Board board = Board.start();
    boolean flipped, enabled;
    int lastFrom = -1, lastTo = -1;
    private int selected = -1;
    Listener listener;

    public BoardView(Context c) { super(c); }

    void show(Board b, int from, int to) {
        board = b; lastFrom = from; lastTo = to; selected = -1;
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        int ws = MeasureSpec.getSize(w), hs = MeasureSpec.getSize(h);
        int s = hs > 0 ? Math.min(ws, hs) : ws;
        setMeasuredDimension(s, s);
    }

    @Override protected void onDraw(Canvas c) {
        float s = getWidth() / 8f;
        List<Integer> targets = new ArrayList<>();
        if (selected >= 0) for (Board.Move m : board.legal()) if (m.from == selected) targets.add(m.to);
        p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 64; i++) {
            int col = flipped ? 7 - i % 8 : i % 8;
            int row = flipped ? i / 8 : 7 - i / 8;
            float x = col * s, y = row * s;
            p.setStyle(Paint.Style.FILL);
            p.setColor((i % 8 + i / 8) % 2 == 0 ? 0xFF8A5A36 : 0xFFE8CFA6);
            if (i == lastFrom || i == lastTo) p.setColor(0xFFD9A441);
            if (i == selected) p.setColor(0xFFFF8C1A);
            c.drawRect(x, y, x + s, y + s, p);
            char ch = board.sq[i];
            if (ch != '.') {
                int k = "kqrbnp".indexOf(Character.toLowerCase(ch));
                String g = new String[]{"\u265A", "\u265B", "\u265C", "\u265D", "\u265E", "\u265F"}[k] + "\uFE0E";
                p.setTextSize(s * 0.8f);
                float ty = y + s / 2 - (p.ascent() + p.descent()) / 2;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.05f);
                p.setColor(Board.isWhite(ch) ? 0xFF222222 : 0xFFDDDDDD);
                c.drawText(g, x + s / 2, ty, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Board.isWhite(ch) ? 0xFFFFFFFF : 0xFF111111);
                c.drawText(g, x + s / 2, ty, p);
            }
            if (targets.contains(i)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x80FF8C1A);
                c.drawCircle(x + s / 2, y + s / 2, s * 0.17f, p);
            }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!enabled) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        int col = (int) (e.getX() / (getWidth() / 8f)), row = (int) (e.getY() / (getWidth() / 8f));
        if (col < 0 || col > 7 || row < 0 || row > 7) return true;
        int s = flipped ? row * 8 + 7 - col : (7 - row) * 8 + col;
        List<Board.Move> options = new ArrayList<>();
        for (Board.Move m : board.legal()) if (m.from == selected && m.to == s) options.add(m);
        if (!options.isEmpty()) {
            selected = -1;
            listener.onMove(options);
        } else {
            char ch = board.sq[s];
            selected = ch != '.' && Board.isWhite(ch) == board.white ? s : -1;
        }
        invalidate();
        return true;
    }
}
