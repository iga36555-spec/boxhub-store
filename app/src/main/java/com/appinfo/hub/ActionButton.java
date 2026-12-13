package com.appinfo.hub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Button that can turn into its own progress bar ("Pobieranie… 64%").
 * Focus ring is drawn for TV remotes.
 */
public class ActionButton extends View {
    String text = "";
    String right = "";
    boolean primary;
    int accent;
    int progress = -1; // -1 = plain button
    float density;
    final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF r = new RectF();

    public ActionButton(Context c, String text, boolean primary, int accent) {
        super(c);
        this.text = text;
        this.primary = primary;
        this.accent = accent;
        density = c.getResources().getDisplayMetrics().density;
        tp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tp.setTextSize(16 * density);
        setFocusable(true);
        setClickable(true);
        setContentDescription(text);
    }

    public void setText(String t) {
        text = t;
        right = "";
        setContentDescription(t);
        requestLayout();
        invalidate();
    }

    public void setProgress(int pct, String label) {
        progress = pct;
        text = label;
        right = pct >= 0 ? pct + "%" : "";
        invalidate();
    }

    public void reset(String label) {
        progress = -1;
        setText(label);
    }

    @Override
    protected void onMeasure(int w, int h) {
        int padH = (int) (24 * density);
        int width = (int) (tp.measureText(text) + padH * 2);
        if (progress >= 0) width = Math.max(width, (int) (280 * density));
        int height = (int) (52 * density);
        setMeasuredDimension(resolveSize(width, w), resolveSize(height, h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float d = density;
        float rad = 14 * d;
        float inset = isFocused() ? 4 * d : 0;
        r.set(inset, inset, getWidth() - inset, getHeight() - inset);

        if (isFocused()) {
            bg.setStyle(Paint.Style.STROKE);
            bg.setStrokeWidth(2 * d);
            bg.setColor(0xFFF2F2F5);
            c.drawRoundRect(new RectF(d, d, getWidth() - d, getHeight() - d), rad + 3 * d, rad + 3 * d, bg);
        }
        bg.setStyle(Paint.Style.FILL);
        if (progress >= 0) {
            bg.setColor(0xFF23232D);
            c.drawRoundRect(r, rad, rad, bg);
            c.save();
            c.clipRect(r.left, r.top, r.left + r.width() * Math.min(100, progress) / 100f, r.bottom);
            bg.setColor(accent);
            c.drawRoundRect(r, rad, rad, bg);
            c.restore();
        } else {
            bg.setColor(primary ? accent : 0xFF23232D);
            c.drawRoundRect(r, rad, rad, bg);
        }

        tp.setColor(0xFFFFFFFF);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float y = r.centerY() - (fm.ascent + fm.descent) / 2f;
        if (progress >= 0) {
            tp.setTextAlign(Paint.Align.LEFT);
            c.drawText(text, r.left + 18 * d, y, tp);
            tp.setTextAlign(Paint.Align.RIGHT);
            c.drawText(right, r.right - 18 * d, y, tp);
        } else {
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(text, r.centerX(), y, tp);
        }
    }

    @Override
    protected void onFocusChanged(boolean f, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(f, dir, prev);
        invalidate();
    }
}
