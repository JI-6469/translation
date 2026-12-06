package com.wordball.mobile;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 常驻前台服务：悬浮球 + 截屏取词 + 释义卡片。
 * 交互：把球拖到单词上 → 点一下 → 球隐藏 → 截屏 OCR → 查词 → 弹卡片。
 */
public class FloatService extends Service implements BallView.Listener {

    public static final String ACTION_START = "com.wordball.mobile.action.START";
    public static final String ACTION_STOP = "com.wordball.mobile.action.STOP";
    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";

    private static final String CHANNEL_ID = "wordball";
    private static final int NOTIFICATION_ID = 1001;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private WindowManager wm;
    private BallView ballView;
    private WindowManager.LayoutParams ballParams;
    private WordCard card;
    private WindowManager.LayoutParams cardParams;

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private int screenW;
    private int screenH;

    private OcrHelper ocr;
    private DictService dict;
    private TtsHelper tts;
    private Prefs prefs;

    private boolean busy;
    private String currentWord = "";

    private boolean frozen;
    private boolean ocrReady;
    private SnapshotView snapView;
    private WindowManager.LayoutParams snapParams;
    private List<OcrHelper.Box> boxes = new ArrayList<>();

    private static FloatService instance;

    /** 供设置页调用（同进程） */
    public static FloatService get() {
        return instance;
    }

    public void reloadBallImage() {
        if (ballView == null) return;
        ballView.setImage(loadBallBitmap(prefs.ballImage()));
    }

    public void setEnabled(boolean enabled) {
        prefs.setEnabled(enabled);
        if (ballView != null) ballView.setActive(enabled);
    }

    public void speakSample(String word) {
        tts.speak(word);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = new Prefs(this);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        ocr = new OcrHelper();
        dict = new DictService();
        tts = new TtsHelper(this);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;

        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            toast("还没有「显示在其他应用上层」权限");
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && intent.hasExtra(EXTRA_RESULT_DATA)) {
            int code = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
            Intent data = (Intent) intent.getParcelableExtra(EXTRA_RESULT_DATA);
            startProjection(code, data);
        }

        if (ballView == null) {
            showBall();
        }
        return START_NOT_STICKY;
    }

    // ---------------- 通知 ----------------

    private Notification buildNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "词球", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("悬浮取词常驻通知");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }

        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setContentTitle("词球正在运行")
                .setContentText("把小球拖到英文单词上，点一下查词")
                .setSmallIcon(R.drawable.ic_ball)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    // ---------------- 屏幕捕获 ----------------

    private void startProjection(int resultCode, Intent data) {
        if (projection != null || data == null) return;
        try {
            MediaProjectionManager mgr =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mgr.getMediaProjection(resultCode, data);
            if (projection == null) return;

            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    exitFrozen();
                    releaseProjection();
                }
            }, handler);

            DisplayMetrics dm = getResources().getDisplayMetrics();
            imageReader = ImageReader.newInstance(screenW, screenH, PixelFormat.RGBA_8888, 2);
            virtualDisplay = projection.createVirtualDisplay(
                    "wordball", screenW, screenH, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, handler);
        } catch (Exception e) {
            toast("开启屏幕捕获失败：" + e.getMessage());
        }
    }

    private void releaseProjection() {
        try {
            if (virtualDisplay != null) virtualDisplay.release();
        } catch (Exception ignored) { }
        virtualDisplay = null;
        try {
            if (imageReader != null) imageReader.close();
        } catch (Exception ignored) { }
        imageReader = null;
        try {
            if (projection != null) projection.stop();
        } catch (Exception ignored) { }
        projection = null;
    }

    /** 截一张全屏（必须在工作线程调用） */
    private Bitmap captureFull() {
        if (imageReader == null) return null;
        Image image = null;
        long deadline = System.currentTimeMillis() + 1500;
        while (System.currentTimeMillis() < deadline) {
            image = imageReader.acquireLatestImage();
            if (image != null) break;
            try { Thread.sleep(40); } catch (InterruptedException ignored) { }
        }
        if (image == null) return null;

        try {
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            int rowPadding = rowStride - pixelStride * screenW;
            int width = screenW + rowPadding / pixelStride;
            Bitmap bmp = Bitmap.createBitmap(width, screenH, Bitmap.Config.ARGB_8888);
            bmp.copyPixelsFromBuffer(buffer);
            return bmp;
        } catch (Exception e) {
            return null;
        } finally {
            image.close();
        }
    }

    // ---------------- 悬浮球 ----------------

    private void showBall() {
        ballView = new BallView(this);
        ballView.setListener(this);
        ballView.setBallSize(dp(prefs.ballSize()));
        ballView.setActive(prefs.enabled());

        String imagePath = prefs.ballImage();
        if (imagePath != null) {
            Bitmap bmp = loadBallBitmap(imagePath);
            if (bmp != null) ballView.setImage(bmp);
        }

        int size = dp(prefs.ballSize() + 30);
        int x = prefs.ballX();
        int y = prefs.ballY();
        if (x < 0 || y < 0) {
            x = screenW - size - dp(8);
            y = (int) (screenH * 0.6f);
        }

        ballParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        ballParams.gravity = Gravity.TOP | Gravity.START;
        ballParams.x = x;
        ballParams.y = y;

        wm.addView(ballView, ballParams);
        ballView.setWindowPos(x, y);
        ballView.setVisibility(View.VISIBLE);
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    @Override
    public void onTap() {
        if (!prefs.enabled()) {
            toast("取词已暂停，长按小球可以开启");
            return;
        }
        if (frozen) {
            exitFrozen();
            return;
        }
        enterFrozen();
    }

    /** 点小球：冻结当前屏幕，进入「点哪个词查哪个词」模式 */
    private void enterFrozen() {
        if (projection == null) {
            toast("还没有屏幕捕获权限，请回到词球点「开启悬浮球」");
            return;
        }
        if (busy) return;
        busy = true;

        hideCard();
        if (ballView != null) ballView.setVisibility(View.GONE);

        handler.postDelayed(() -> executor.execute(() -> {
            Bitmap shot = null;
            try {
                shot = captureFull();
            } catch (Exception ignored) { }
            final Bitmap bmp = shot;

            handler.post(() -> {
                busy = false;
                if (ballView != null) ballView.setVisibility(View.VISIBLE);
                if (bmp == null) {
                    toast("截图失败，再点一次小球试试");
                    return;
                }
                showFrozen(bmp);
            });
        }), 200);
    }

    private void showFrozen(Bitmap bmp) {
        frozen = true;
        ocrReady = false;
        boxes = new ArrayList<>();

        snapView = new SnapshotView(this);
        snapView.setBitmap(bmp);
        snapView.setListener((x, y) -> onFrozenTap(x, y));

        snapParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        snapParams.gravity = Gravity.TOP | Gravity.START;
        snapParams.x = 0;
        snapParams.y = 0;

        wm.addView(snapView, snapParams);
        raiseBall();

        executor.execute(() -> {
            List<OcrHelper.Box> list = ocr.recognizeAll(bmp);
            handler.post(() -> {
                if (!frozen) return;
                boxes = list;
                ocrReady = true;
                if (list.isEmpty()) toast("这一屏没识别到文字");
            });
        });
    }

    private void onFrozenTap(float vx, float vy) {
        if (!frozen) return;
        if (!ocrReady) {
            toast("正在识别文字，稍等一下");
            return;
        }

        int bw = snapView != null ? snapView.bitmapWidth() : 0;
        int bh = snapView != null ? snapView.bitmapHeight() : 0;
        int vw = snapView != null ? snapView.getWidth() : 0;
        int vh = snapView != null ? snapView.getHeight() : 0;

        int bx = (int) vx;
        int by = (int) vy;
        if (bw > 0 && vw > 0) bx = (int) (vx * bw / (float) vw);
        if (bh > 0 && vh > 0) by = (int) (vy * bh / (float) vh);

        OcrHelper.Box hit = OcrHelper.hitTest(boxes, bx, by);
        if (hit == null) {
            toast("这里没有单词");
            return;
        }

        String word = normalize(hit.text);
        if (word == null) {
            toast("这里不是英文单词");
            return;
        }
        lookup(word, (int) vx, (int) vy);
    }

    /** 把小球提到最上层，保证冻结时也能点到它 */
    private void raiseBall() {
        if (ballView == null || ballParams == null) return;
        try {
            if (ballView.getParent() != null) wm.removeView(ballView);
            wm.addView(ballView, ballParams);
        } catch (Exception ignored) { }
    }

    private void exitFrozen() {
        frozen = false;
        ocrReady = false;
        boxes = new ArrayList<>();
        hideCard();
        if (snapView != null) {
            try {
                if (snapView.getParent() != null) wm.removeView(snapView);
            } catch (Exception ignored) { }
            snapView = null;
        }
    }

    @Override
    public void onLongPress() {
        exitFrozen();
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    @Override
    public void onMoved(int x, int y) {
        if (ballParams == null || ballView == null) return;
        int maxX = screenW - ballView.getWidth();
        int maxY = screenH - ballView.getHeight();
        ballParams.x = clamp(x, -dp(4), maxX + dp(4));
        ballParams.y = clamp(y, -dp(4), maxY + dp(4));
        try {
            wm.updateViewLayout(ballView, ballParams);
            ballView.setWindowPos(ballParams.x, ballParams.y);
        } catch (Exception ignored) { }
    }

    // ---------------- 查词 ----------------

    private void lookup(String word, int cx, int cy) {
        currentWord = word;
        showCard(word, null, cx, cy);
        executor.execute(() -> {
            DictService.Result r = dict.lookup(word);
            handler.post(() -> {
                if (!word.equals(currentWord)) return;
                showCard(word, r, cx, cy);
                if (prefs.autoSpeak() && r.ok()) tts.speak(word);
            });
        });
    }

    // ---------------- 卡片 ----------------

    private void showCard(String word, DictService.Result result, int cx, int cy) {
        if (card == null) {
            card = new WordCard(this);
            card.setListener(new WordCard.Listener() {
                @Override
                public void onClose() {
                    hideCard();
                }

                @Override
                public void onSpeak(String w) {
                    tts.speak(w);
                }

                @Override
                public void onBookmark(String w) {
                    toggleBookmark(w);
                }
            });
            card.setOnTouchListener((v, e) -> {
                if (e.getAction() == MotionEvent.ACTION_OUTSIDE) {
                    hideCard();
                    return true;
                }
                return false;
            });

            int width = Math.min(dp(300), screenW - dp(24));
            cardParams = new WindowManager.LayoutParams(
                    width,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                    PixelFormat.TRANSLUCENT);
            cardParams.gravity = Gravity.TOP | Gravity.START;
        }

        cardParams.x = clamp(cx - cardParams.width / 2, dp(12),
                Math.max(dp(12), screenW - cardParams.width - dp(12)));
        cardParams.y = clamp(cy + dp(56), dp(12), Math.max(dp(12), screenH - dp(240)));

        if (card.getParent() == null) {
            wm.addView(card, cardParams);
        } else {
            try { wm.updateViewLayout(card, cardParams); } catch (Exception ignored) { }
        }
        if (frozen) raiseBall();

        if (result == null) card.bindLoading(word);
        else card.bind(result);

        card.setBookmarked(isBookmarked(word));

        // 布局完成后再校正上下位置，避免超出屏幕
        card.post(() -> {
            if (card == null || cardParams == null || card.getParent() == null) return;
            int h = card.getHeight();
            int y = cy + dp(56);
            if (y + h > screenH - dp(16)) y = cy - dp(56) - h;
            if (y < dp(16)) y = dp(16);
            cardParams.y = y;
            try { wm.updateViewLayout(card, cardParams); } catch (Exception ignored) { }
        });
    }

    private void hideCard() {
        if (card != null && card.getParent() != null) {
            try { wm.removeView(card); } catch (Exception ignored) { }
        }
    }

    // ---------------- 生词本 ----------------

    private Set<String> vocab() {
        return new HashSet<>(getSharedPreferences("wordball", MODE_PRIVATE)
                .getStringSet("vocab", Collections.emptySet()));
    }

    private boolean isBookmarked(String word) {
        return vocab().contains(word.toLowerCase());
    }

    private void toggleBookmark(String word) {
        Set<String> set = vocab();
        String key = word.toLowerCase();
        if (set.contains(key)) set.remove(key);
        else set.add(key);
        getSharedPreferences("wordball", MODE_PRIVATE).edit()
                .putStringSet("vocab", set).apply();
        if (card != null) card.setBookmarked(set.contains(key));
        toast(set.contains(key) ? "已加入生词本" : "已从生词本移除");
    }

    // ---------------- 工具 ----------------

    private String normalize(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.length() < 2 || s.length() > 45) return null;
        // 去掉首尾非字母
        int start = 0, end = s.length() - 1;
        while (start <= end && !Character.isLetter(s.charAt(start))) start++;
        while (end >= start && !Character.isLetter(s.charAt(end))) end--;
        if (start > end) return null;
        s = s.substring(start, end - start + 1);
        if (!s.matches("[A-Za-z][A-Za-z'\\-]*")) return null;
        return s;
    }

    private Bitmap loadBallBitmap(String path) {
        if (path == null || path.length() == 0) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0) return null;

            int sample = 1;
            int target = dp(160);
            while (bounds.outWidth / (sample * 2) >= target
                    && bounds.outHeight / (sample * 2) >= target) {
                sample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Exception e) {
            return null;
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private static int clamp(int v, int min, int max) {
        if (v < min) return min;
        if (v > max) return max;
        return v;
    }

    private void toast(String msg) {
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        exitFrozen();
        try {
            if (ballParams != null) prefs.setBallPos(ballParams.x, ballParams.y);
        } catch (Exception ignored) { }
        hideCard();
        if (ballView != null && ballView.getParent() != null) {
            try { wm.removeView(ballView); } catch (Exception ignored) { }
        }
        card = null;
        ballView = null;
        releaseProjection();
        executor.shutdownNow();
        if (ocr != null) ocr.close();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
