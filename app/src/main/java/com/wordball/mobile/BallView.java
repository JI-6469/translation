package com.wordball.mobile;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** 悬浮球：可拖动、点击、长按，带取词状态指示 */
public class BallView extends View {

    public interface Listener {
        void onTap();

        void onLongPress();

        void onMoved(int x, int y);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap image;
    private boolean active = true;
    private boolean pressed;
    private boolean moved;
    private boolean longPressed;
    private float downRawX;
    private float downRawY;
    private int windowX;
    private int windowY;
    private int ballSize;
    private Listener listener;

    private final Runnable longPressTask = new Runnable() {
        @Override
        public void run() {
            longPressed = true;
            if (listener != null) listener.onLongPress();
        }
    };

    public BallView(Context context) {
        super(context);
        setClickable(true);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setBallSize(int px) {
        ballSize = px;
        requestLayout();
    }

    public void setActive(boolean active) {
        this.active = active;
        invalidate();
    }

    public void setImage(Bitmap bitmap) {
        image = bitmap;
        invalidate();
    }

    public void setWindowPos(int x, int y) {
        windowX = x;
        windowY = y;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int pad = (int) (ballSize * 0.22f);
        int total = ballSize + pad * 2;
        setMeasuredDimension(total, total);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = ballSize / 2f;

        // 投影
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x26000000);
        canvas.drawCircle(cx, cy + r * 0.06f, r * 1.02f, paint);

        Path circle = new Path();
        circle.addCircle(cx, cy, r, Path.Direction.CW);

        if (image != null) {
            canvas.save();
            canvas.clipPath(circle);
            RectF dst = new RectF(cx - r, cy - r, cx + r, cy + r);
            canvas.drawBitmap(image, null, dst, paint);
            canvas.restore();
            if (!active) {
                paint.setColor(0x8AFFFFFF);
                canvas.drawCircle(cx, cy, r, paint);
            }
        } else {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            int top = active ? 0xFF7DB0FF : 0xFFCBD5E1;
            int bottom = active ? 0xFF1D4ED8 : 0xFF94A3B8;
            bg.setShader(new RadialGradient(cx, cy - r * 0.35f, r * 1.35f,
                    new int[]{top, bottom}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, bg);

            Paint letter = new Paint(Paint.ANTI_ALIAS_FLAG);
            letter.setColor(0xFFFFFFFF);
            letter.setTextAlign(Paint.Align.CENTER);
            letter.setTextSize(r * 0.78f);
            letter.setFakeBoldText(true);
            Paint.FontMetrics fm = letter.getFontMetrics();
            float baseline = cy - (fm.ascent + fm.descent) / 2f;
            canvas.drawText("Aa", cx, baseline, letter);
        }

        // 白边
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, r * 0.05f));
        paint.setColor(0xE6FFFFFF);
        canvas.drawCircle(cx, cy, r - paint.getStrokeWidth() / 2f, paint);

        // 状态点
        float dx = cx + r * 0.62f;
        float dy = cy + r * 0.62f;
        float dr = Math.max(5f, r * 0.15f);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(dx, dy, dr + 2.5f, paint);
        paint.setColor(active ? 0xFF22C55E : 0xFF94A3B8);
        canvas.drawCircle(dx, dy, dr, paint);

        if (!active) {
            paint.setColor(0xFFFFFFFF);
            float bw = dr * 0.34f;
            float bh = dr * 1.15f;
            canvas.drawRect(dx - bw * 1.7f, dy - bh / 2, dx - bw * 0.5f, dy + bh / 2, paint);
            canvas.drawRect(dx + bw * 0.5f, dy - bh / 2, dx + bw * 1.7f, dy + bh / 2, paint);
        }

        if (pressed) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x14FFFFFF);
            canvas.drawCircle(cx, cy, r, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                moved = false;
                longPressed = false;
                pressed = true;
                invalidate();
                postDelayed(longPressTask, 520);
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downRawX;
                float dy = e.getRawY() - downRawY;
                if (!moved && Math.hypot(dx, dy) > dp(10)) {
                    moved = true;
                    removeCallbacks(longPressTask);
                }
                if (moved && listener != null) {
                    listener.onMoved((int) (windowX + dx), (int) (windowY + dy));
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
                removeCallbacks(longPressTask);
                pressed = false;
                invalidate();
                if (!moved && !longPressed && listener != null) {
                    listener.onTap();
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressTask);
                pressed = false;
                moved = true;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
