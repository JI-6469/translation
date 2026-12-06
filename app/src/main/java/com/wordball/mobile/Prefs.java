package com.wordball.mobile;

import android.content.Context;
import android.content.SharedPreferences;

/** 轻量配置存储 */
public final class Prefs {

    private static final String FILE = "wordball";
    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean enabled() { return sp.getBoolean("enabled", true); }
    public void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    public boolean autoSpeak() { return sp.getBoolean("autospeak", true); }
    public void setAutoSpeak(boolean v) { sp.edit().putBoolean("autospeak", v).apply(); }

    public int ballX() { return sp.getInt("ballx", -1); }
    public int ballY() { return sp.getInt("bally", -1); }
    public void setBallPos(int x, int y) { sp.edit().putInt("ballx", x).putInt("bally", y).apply(); }

    public int ballSize() { return sp.getInt("ballsize", 64); }
    public void setBallSize(int v) { sp.edit().putInt("ballsize", v).apply(); }

    public String ballImage() { return sp.getString("ballimage", null); }
    public void setBallImage(String path) { sp.edit().putString("ballimage", path).apply(); }

    public int captureBox() { return sp.getInt("capturebox", 260); }
    public void setCaptureBox(int v) { sp.edit().putInt("capturebox", v).apply(); }
}
