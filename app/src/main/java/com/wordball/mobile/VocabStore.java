package com.wordball.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 生词本：单词 + 释义 + 加入时间，按加入顺序保存到 filesDir/vocab.json。
 * 旧版本用 SharedPreferences 的 StringSet 存单词，这里会自动迁移。
 */
public final class VocabStore {

    public static final class Entry {
        public final String word;
        public final String meaning;
        public final long time;

        Entry(String word, String meaning, long time) {
            this.word = word;
            this.meaning = meaning;
            this.time = time;
        }
    }

    private final File file;
    private final ArrayList<Entry> entries = new ArrayList<>();

    private static VocabStore shared;

    /** 全进程共用一个实例，服务和设置页看到的是同一份数据 */
    public static synchronized VocabStore get(Context context) {
        if (shared == null) shared = new VocabStore(context.getApplicationContext());
        return shared;
    }

    private VocabStore(Context context) {
        file = new File(context.getFilesDir(), "vocab.json");
        load();
        migrateLegacy(context);
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized List<Entry> all() {
        return new ArrayList<>(entries);
    }

    public synchronized boolean contains(String word) {
        if (word == null) return false;
        String key = word.trim().toLowerCase(Locale.US);
        for (Entry e : entries) {
            if (e.word.toLowerCase(Locale.US).equals(key)) return true;
        }
        return false;
    }

    /** 收藏/取消，返回 true 表示现在是「已收藏」 */
    public synchronized boolean toggle(String word, String meaning) {
        if (word == null) return false;
        String key = word.trim().toLowerCase(Locale.US);
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).word.toLowerCase(Locale.US).equals(key)) {
                entries.remove(i);
                save();
                return false;
            }
        }
        entries.add(new Entry(word.trim(), meaning == null ? "" : meaning, System.currentTimeMillis()));
        save();
        return true;
    }

    public synchronized void remove(String word) {
        if (word == null) return;
        String key = word.trim().toLowerCase(Locale.US);
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).word.toLowerCase(Locale.US).equals(key)) entries.remove(i);
        }
        save();
    }

    public synchronized void clear() {
        entries.clear();
        save();
    }

    // ---------------- 导出 ----------------

    /** 给分享/剪贴板用的纯文本 */
    public synchronized String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append("词球生词本（共 ").append(entries.size()).append(" 个）\n");
        sb.append("导出时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date())).append("\n\n");
        for (Entry e : entries) {
            sb.append(e.word);
            if (e.meaning != null && e.meaning.length() > 0) {
                sb.append("  ").append(e.meaning);
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** CSV（Excel 可直接打开，带 UTF-8 BOM） */
    public synchronized String toCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("单词,释义,加入时间\n");
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA);
        for (Entry e : entries) {
            sb.append(csv(e.word)).append(',')
                    .append(csv(e.meaning)).append(',')
                    .append(csv(fmt.format(new Date(e.time))))
                    .append('\n');
        }
        return sb.toString();
    }

    private static String csv(String s) {
        if (s == null) s = "";
        boolean needQuote = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        String v = s.replace("\"", "\"\"");
        return needQuote ? "\"" + v + "\"" : v;
    }

    // ---------------- 存取 ----------------

    private void load() {
        try {
            if (!file.exists()) return;
            FileInputStream in = new FileInputStream(file);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();

            JSONArray arr = new JSONArray(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String w = o.optString("w", "");
                if (w.length() == 0) continue;
                entries.add(new Entry(w, o.optString("m", ""), o.optLong("t", 0)));
            }
        } catch (Exception ignored) { }
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("w", e.word);
                o.put("m", e.meaning == null ? "" : e.meaning);
                o.put("t", e.time);
                arr.put(o);
            }
            FileOutputStream out = new FileOutputStream(file);
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            out.close();
        } catch (Exception ignored) { }
    }

    /** 把旧版的 StringSet 生词迁移过来 */
    private void migrateLegacy(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences("wordball", Context.MODE_PRIVATE);
            java.util.Set<String> old = sp.getStringSet("vocab", null);
            if (old == null || old.isEmpty()) return;

            boolean changed = false;
            for (String w : old) {
                if (w == null || w.trim().length() == 0) continue;
                if (!contains(w)) {
                    entries.add(new Entry(w, "", 0));
                    changed = true;
                }
            }
            if (changed) save();
            sp.edit().remove("vocab").apply();
        } catch (Exception ignored) { }
    }
}
