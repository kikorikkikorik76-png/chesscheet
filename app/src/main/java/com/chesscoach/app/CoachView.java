package com.chesscoach.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Персонаж, нарисованный кодом. */
public class CoachView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean sharp, alert;

    public CoachView(Context c) { super(c); }

    private void circle(Canvas c, float x, float y, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    @Override protected void onDraw(Canvas c) {
        float u = Math.min(getWidth(), getHeight()) / 100f;
        circle(c, 50 * u, 50 * u, 48 * u, alert ? 0xFFFF8C1A : 0xFF3A3A3A);
        circle(c, 50 * u, 55 * u, 32 * u, 0xFFF2C29B);
        p.setColor(sharp ? 0xFF7B3FB5 : 0xFF2E8B57);
        c.drawArc(new RectF(17 * u, 17 * u, 83 * u, 75 * u), 180, 180, true, p);
        circle(c, 50 * u, 17 * u, 7 * u, 0xFFFF8C1A);
        circle(c, 39 * u, 56 * u, 4 * u, 0xFF222222);
        circle(c, 61 * u, 56 * u, 4 * u, 0xFF222222);
        p.setColor(0xFF222222);
        p.setStrokeWidth(3 * u);
        float tilt = sharp ? 4 * u : 0;
        c.drawLine(32 * u, 49 * u - tilt, 45 * u, 49 * u, p);
        c.drawLine(55 * u, 49 * u, 68 * u, 49 * u - (alert ? 4 * u : 0), p);
        p.setStyle(Paint.Style.STROKE);
        if (alert) c.drawCircle(50 * u, 72 * u, 5 * u, p);
        else c.drawArc(new RectF(38 * u, 58 * u, 62 * u, 77 * u), sharp ? 10 : 30, sharp ? 100 : 120, false, p);
    }
}
