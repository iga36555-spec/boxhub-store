package com.appinfo.hub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Simple line icons drawn on a 24x24 grid, so no image resources are needed. */
public class IconView extends View {
    public static final int HOME = 0, GRID = 1, DOWNLOAD = 2, REFRESH = 3, BACK = 4, PLAY = 5,
            CHECK = 6, TRASH = 7, BOX = 8, WIFI = 9, SHIELD = 10, STAR = 11;

    int type;
    int color;
    float stroke = 2f;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();

    public IconView(Context c, int type, int color) {
        super(c);
        this.type = type;
        this.color = color;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setFocusable(false);
    }

    public void setColor(int c) {
        color = c;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        cv.save();
        cv.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        cv.scale(s, s);
        p.setColor(color);
        p.setStrokeWidth(stroke);
        p.setStyle(Paint.Style.STROKE);
        path.reset();
        switch (type) {
            case HOME:
                path.moveTo(3, 10.5f); path.lineTo(12, 3); path.lineTo(21, 10.5f); path.lineTo(21, 20);
                path.lineTo(15, 20); path.lineTo(15, 14); path.lineTo(9, 14); path.lineTo(9, 20);
                path.lineTo(3, 20); path.close();
                cv.drawPath(path, p);
                break;
            case GRID:
                round(cv, 3, 3, 10, 10); round(cv, 14, 3, 21, 10); round(cv, 3, 14, 10, 21); round(cv, 14, 14, 21, 21);
                break;
            case DOWNLOAD:
                path.moveTo(12, 4); path.lineTo(12, 15);
                path.moveTo(7.5f, 10.5f); path.lineTo(12, 15); path.lineTo(16.5f, 10.5f);
                path.moveTo(4, 19.5f); path.lineTo(20, 19.5f);
                cv.drawPath(path, p);
                break;
            case REFRESH:
                cv.drawArc(new RectF(4, 4, 20, 20), -40, 300, false, p);
                path.moveTo(20, 3.5f); path.lineTo(20, 8.5f); path.lineTo(15, 8.5f);
                cv.drawPath(path, p);
                break;
            case BACK:
                path.moveTo(15, 5); path.lineTo(8, 12); path.lineTo(15, 19);
                cv.drawPath(path, p);
                break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                path.moveTo(8, 5.5f); path.lineTo(18.5f, 12); path.lineTo(8, 18.5f); path.close();
                cv.drawPath(path, p);
                break;
            case CHECK:
                path.moveTo(5, 12.5f); path.lineTo(9.5f, 17); path.lineTo(19, 7.5f);
                cv.drawPath(path, p);
                break;
            case TRASH:
                path.moveTo(4, 7); path.lineTo(20, 7);
                path.moveTo(9, 7); path.lineTo(9, 4); path.lineTo(15, 4); path.lineTo(15, 7);
                path.moveTo(6, 7); path.lineTo(7, 20); path.lineTo(17, 20); path.lineTo(18, 7);
                cv.drawPath(path, p);
                break;
            case BOX:
                path.moveTo(3, 7.5f); path.lineTo(12, 3); path.lineTo(21, 7.5f); path.lineTo(21, 16.5f);
                path.lineTo(12, 21); path.lineTo(3, 16.5f); path.close();
                path.moveTo(3, 7.5f); path.lineTo(12, 12); path.lineTo(21, 7.5f);
                path.moveTo(12, 12); path.lineTo(12, 21);
                cv.drawPath(path, p);
                break;
            case WIFI:
                cv.drawArc(new RectF(2, 6, 22, 26), 225, 90, false, p);
                cv.drawArc(new RectF(6, 10, 18, 22), 225, 90, false, p);
                p.setStyle(Paint.Style.FILL);
                cv.drawCircle(12, 18.5f, 1.4f, p);
                break;
            case SHIELD:
                path.moveTo(12, 3); path.cubicTo(16, 5, 18.5f, 5.5f, 20, 5.5f); path.lineTo(20, 12);
                path.cubicTo(20, 17, 16, 20, 12, 21.5f); path.cubicTo(8, 20, 4, 17, 4, 12);
                path.lineTo(4, 5.5f); path.cubicTo(5.5f, 5.5f, 8, 5, 12, 3); path.close();
                cv.drawPath(path, p);
                break;
            case STAR:
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI / 2 + i * Math.PI / 5;
                    float r = (i % 2 == 0) ? 9f : 4f;
                    float x = 12 + (float) (r * Math.cos(a)), y = 13 - (float) (r * Math.sin(a));
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                cv.drawPath(path, p);
                break;
        }
        cv.restore();
    }

    void round(Canvas cv, float l, float t, float r, float b) {
        cv.drawRoundRect(new RectF(l, t, r, b), 2, 2, p);
    }
}
