package com.wordball.mobile;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 设置页：开权限、启动/停止悬浮球、换图片、生词本 */
public class MainActivity extends Activity {

    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_IMAGE = 1002;
    private static final int REQ_NOTIFICATION = 1003;
    private static final int REQ_EXPORT = 1004;

    private Prefs prefs;
    private TextView statusView;
    private Switch speakSwitch;
    private String pendingExportCsv;
    private String pendingExportName;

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

        root.addView(space(10));

        Button export = secondaryButton("导出生词本");
        export.setOnClickListener(v -> showExportDialog());
        root.addView(export);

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
            return;
        }

        if (requestCode == REQ_EXPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null && pendingExportCsv != null) {
                writeExport(data.getData());
            }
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
        VocabStore store = VocabStore.get(this);
        if (store.size() == 0) {
            toast("生词本还是空的");
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (VocabStore.Entry e : store.all()) {
            sb.append("· ").append(e.word);
            if (e.meaning != null && e.meaning.length() > 0) {
                String m = e.meaning;
                if (m.length() > 46) m = m.substring(0, 46) + "…";
                sb.append("\n    ").append(m);
            }
            sb.append('\n');
        }

        new android.app.AlertDialog.Builder(this)
                .setTitle("生词本（" + store.size() + "）")
                .setMessage(sb.toString().trim())
                .setPositiveButton("导出", (d, w) -> showExportDialog())
                .setNeutralButton("清空", (d, w) -> confirmClear())
                .setNegativeButton("关闭", null)
                .show();
    }

    // ---------------- 导出生词本 ----------------

    private void showExportDialog() {
        VocabStore store = VocabStore.get(this);
        if (store.size() == 0) {
            toast("生词本还是空的");
            return;
        }
        String[] items = {"保存为 CSV 文件", "分享文本", "复制到剪贴板"};
        new android.app.AlertDialog.Builder(this)
                .setTitle("导出生词（共 " + store.size() + " 个）")
                .setItems(items, (d, which) -> {
                    if (which == 0) exportToFile();
                    else if (which == 1) shareText();
                    else copyToClipboard();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void exportToFile() {
        pendingExportCsv = VocabStore.get(this).toCsv();
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(new Date());
        pendingExportName = "词球生词本-" + stamp + ".csv";

        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, pendingExportName);
        startActivityForResult(i, REQ_EXPORT);
    }

    private void shareText() {
        String text = VocabStore.get(this).toText();
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, "词球生词本");
        share.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(share, "分享生词本"));
    }

    private void copyToClipboard() {
        VocabStore store = VocabStore.get(this);
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("词球生词本", store.toText()));
        }
        toast("已复制 " + store.size() + " 个单词");
    }

    private void confirmClear() {
        int count = VocabStore.get(this).size();
        new android.app.AlertDialog.Builder(this)
                .setTitle("清空生词本？")
                .setMessage("会删除全部 " + count + " 个生词，无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    VocabStore.get(this).clear();
                    toast("已清空");
                })
                .show();
    }

    private void writeExport(Uri uri) {
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new Exception("无法写入这个位置");
            out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            out.write(pendingExportCsv.getBytes(StandardCharsets.UTF_8));
            out.flush();
            toast("已导出：" + pendingExportName);
        } catch (Exception e) {
            toast("导出失败：" + e.getMessage());
        }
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
