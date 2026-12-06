package com.wordball.mobile;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.Set;

/** 设置页：开权限、启动/停止悬浮球、换图片、生词本 */
public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_IMAGE = 1002;
    private static final int REQ_NOTIFICATION = 1003;

    private Prefs prefs;
    private TextView statusView;
    private Switch speakSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        if (speakSwitch != null) speakSwitch.setChecked(prefs.autoSpeak());
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        int pad = dp(22);
        root.setPadding(pad, pad + dp(12), pad, pad);

        TextView title = new TextView(this);
        title.setText("词球");
        title.setTextSize(26);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(0xFF0F172A);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("把小圆球拖到英文单词上，点一下就能查词。");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF64748B);
        subtitle.setPadding(0, dp(6), 0, dp(18));
        root.addView(subtitle);

        statusView = new TextView(this);
        statusView.setTextSize(13);
        statusView.setTextColor(0xFF334155);
        GradientDrawable statusBg = new GradientDrawable();
        statusBg.setColor(0xFFF1F5F9);
        statusBg.setCornerRadius(dp(12));
        statusView.setBackground(statusBg);
        statusView.setPadding(dp(14), dp(12), dp(14), dp(12));
        statusView.setLineSpacing(dp(3), 1f);
        root.addView(statusView);

        root.addView(space(16));

        Button start = primaryButton("开启悬浮球");
        start.setOnClickListener(v -> startFlow());
        root.addView(start);

        root.addView(space(10));

        Button stop = secondaryButton("停止悬浮球");
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, FloatService.class).setAction(FloatService.ACTION_STOP);
            startService(i);
            toast("已停止");
            refreshStatus();
        });
        root.addView(stop);

        root.addView(space(18));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(this);
        label.setText("查词后自动朗读");
        label.setTextSize(15);
        label.setTextColor(0xFF0F172A);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(label, lp);

        speakSwitch = new Switch(this);
        speakSwitch.setChecked(prefs.autoSpeak());
        speakSwitch.setOnCheckedChangeListener((b, checked) -> {
            prefs.setAutoSpeak(checked);
            if (checked && FloatService.get() != null) {
                FloatService.get().speakSample("hello");
            }
        });
        row.addView(speakSwitch);
        root.addView(row);

        root.addView(space(10));

        Button pick = secondaryButton("更换悬浮球图片");
        pick.setOnClickListener(v -> pickImage());
        root.addView(pick);

        root.addView(space(10));

        Button vocab = secondaryButton("生词本");
        vocab.setOnClickListener(v -> showVocab());
        root.addView(vocab);

        root.addView(space(22));

        TextView tip = new TextView(this);
        tip.setText("用法：\n" +
                "1. 点「开启悬浮球」，允许悬浮窗和屏幕捕获\n" +
                "2. 点一下小球 → 屏幕定格 → 点哪个单词就查哪个\n" +
                "3. 再点一下小球 → 退出查词模式\n\n" +
                "长按小球回到这个设置页。");
        tip.setTextSize(12);
        tip.setTextColor(0xFF94A3B8);
        tip.setLineSpacing(dp(3), 1f);
        root.addView(tip);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        return scroll;
    }

    // ---------------- 权限 / 启动 ----------------

    private void startFlow() {
        if (!Settings.canDrawOverlays(this)) {
            toast("请先允许「显示在其他应用上层」");
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
            return;
        }

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATION);
            return;
        }

        requestCapture();
    }

    private void requestCapture() {
        MediaProjectionManager mgr =
                (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATION) {
            requestCapture();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQ_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                Intent svc = new Intent(this, FloatService.class)
                        .setAction(FloatService.ACTION_START)
                        .putExtra(FloatService.EXTRA_RESULT_CODE, resultCode)
                        .putExtra(FloatService.EXTRA_RESULT_DATA, data);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
                toast("悬浮球已开启");
                refreshStatus();
            } else {
                toast("没有屏幕捕获权限，无法取词");
            }
            return;
        }

        if (requestCode == REQ_IMAGE && resultCode == RESULT_OK && data != null) {
            saveImage(data.getData());
        }
    }

    private void saveImage(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new Exception("打不开这张图片");
            java.io.File target = new java.io.File(getFilesDir(), "ball_custom.png");
            try (OutputStream out = new java.io.FileOutputStream(target)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            prefs.setBallImage(target.getAbsolutePath());
            if (FloatService.get() != null) FloatService.get().reloadBallImage();
            toast("图片已更换");
        } catch (Exception e) {
            toast("保存图片失败：" + e.getMessage());
        }
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        startActivityForResult(i, REQ_IMAGE);
    }

    private void showVocab() {
        Set<String> words = getSharedPreferences("wordball", MODE_PRIVATE)
                .getStringSet("vocab", java.util.Collections.emptySet());
        if (words.isEmpty()) {
            toast("生词本还是空的");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String w : words) sb.append("· ").append(w).append('\n');
        new android.app.AlertDialog.Builder(this)
                .setTitle("生词本（" + words.size() + "）")
                .setMessage(sb.toString().trim())
                .setPositiveButton("好", null)
                .show();
    }

    // ---------------- 界面工具 ----------------

    private void refreshStatus() {
        boolean overlay = Settings.canDrawOverlays(this);
        boolean running = FloatService.get() != null;
        String s = "悬浮窗权限：" + (overlay ? "已允许" : "未允许（点「开启悬浮球」去授权）")
                + "\n悬浮球：" + (running ? "运行中" : "未运行")
                + "\n取词状态：" + (prefs.enabled() ? "开启" : "已暂停（长按小球恢复）");
        if (statusView != null) statusView.setText(s);
    }

    private Button primaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF2563EB);
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        b.setPadding(0, dp(6), 0, dp(6));
        b.setAllCaps(false);
        return b;
    }

    private Button secondaryButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(15);
        b.setTextColor(0xFF1F2937);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFF1F5F9);
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        b.setAllCaps(false);
        return b;
    }

    private View space(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
        return v;
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
