package com.wordball.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 冻结的整屏截图：显示截图 + 顶部提示，并把点击坐标交给 Service */
public class SnapshotView extends View {

    public interface Listener {
        void onTap(float x, float y);
    }

    private Bitmap bitmap;
    private Listener listener;

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SnapshotView(Context context) {
        super(context);
        setClickable(true);
    }

    public void setBitmap(Bitmap b) {
        bitmap = b;
        invalidate();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public int bitmapWidth() {
        return bitmap == null ? 0 : bitmap.getWidth();
    }

    public int bitmapHeight() {
        return bitmap == null ? 0 : bitmap.getHeight();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, null,
                    new RectF(0, 0, getWidth(), getHeight()), bitmapPaint);
        } else {
            canvas.drawColor(Color.BLACK);
        }
        drawHint(canvas);
    }

    private void drawHint(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        String hint = "点单词查词 · 点小球退出";

        textPaint.setTextSize(13 * d);
        textPaint.setColor(0xFFFFFFFF);

        float w = textPaint.measureText(hint);
        float padH = 14 * d;
        float padV = 9 * d;
        float left = (getWidth() - (w + padH * 2)) / 2f;
        float top = 30 * d;

        RectF pill = new RectF(left, top, left + w + padH * 2, top + textPaint.getTextSize() + padV * 2);
        pillPaint.setColor(0xCC1F2937);
        canvas.drawRoundRect(pill, pill.height() / 2f, pill.height() / 2f, pillPaint);

        float baseline = pill.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(hint, left + padH, baseline, textPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            if (listener != null) listener.onTap(e.getX(), e.getY());
        }
        return true;
    }
}
