package com.wordball.mobile;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 释义卡片（悬浮窗里的内容） */
public class WordCard extends LinearLayout {

    public interface Listener {
        void onClose();

        void onSpeak(String word);

        void onBookmark(String word);
    }

    private final TextView wordView;
    private final TextView phonView;
    private final TextView bodyView;
    private final TextView exampleView;
    private final TextView starView;
    private final TextView closeView;
    private final View divider;
    private String currentWord = "";
    private boolean bookmarked;
    private Listener listener;

    public WordCard(Context context) {
        super(context);
        setOrientation(VERTICAL);

        int pad = dp(16);
        setPadding(pad, dp(14), pad, dp(12));

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x22000000);
        setBackground(bg);
        setElevation(dp(8));

        wordView = new TextView(context);
        wordView.setTextColor(0xFF0F172A);
        wordView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        wordView.setTypeface(wordView.getTypeface(), android.graphics.Typeface.BOLD);
        addView(wordView);

        phonView = new TextView(context);
        phonView.setTextColor(0xFF64748B);
        phonView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        phonView.setPadding(0, dp(2), 0, dp(6));
        phonView.setOnClickListener(v -> {
            if (listener != null && currentWord.length() > 0) listener.onSpeak(currentWord);
        });
        addView(phonView);

        divider = new View(context);
        divider.setBackgroundColor(0xFFE2E8F0);
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(10);
        divider.setLayoutParams(lp);
        addView(divider);

        bodyView = new TextView(context);
        bodyView.setTextColor(0xFF1F2937);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        bodyView.setLineSpacing(dp(2), 1f);
        addView(bodyView);

        exampleView = new TextView(context);
        exampleView.setTextColor(0xFF64748B);
        exampleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        exampleView.setLineSpacing(dp(1), 1f);
        exampleView.setPadding(0, dp(10), 0, 0);
        addView(exampleView);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, 0);

        starView = new TextView(context);
        starView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        starView.setTextColor(0xFF64748B);
        starView.setPadding(dp(8), dp(4), dp(8), dp(4));
        starView.setOnClickListener(v -> {
            if (listener != null && currentWord.length() > 0) listener.onBookmark(currentWord);
        });
        row.addView(starView);

        closeView = new TextView(context);
        closeView.setText("✕");
        closeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        closeView.setTextColor(0xFF94A3B8);
        closeView.setPadding(dp(12), dp(4), dp(8), dp(4));
        closeView.setOnClickListener(v -> {
            if (listener != null) listener.onClose();
        });
        row.addView(closeView);

        addView(row);
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setBookmarked(boolean value) {
        bookmarked = value;
        starView.setText(value ? "★ 已收藏" : "☆ 收藏");
        starView.setTextColor(value ? 0xFFB45309 : 0xFF64748B);
    }

    public void bindLoading(String word) {
        currentWord = word;
        wordView.setText(word);
        phonView.setText("正在查询…");
        phonView.setVisibility(VISIBLE);
        bodyView.setText("");
        exampleView.setVisibility(GONE);
        divider.setVisibility(GONE);
        starView.setVisibility(GONE);
        setBookmarked(false);
    }

    public void bind(DictService.Result r) {
        currentWord = r.word;
        wordView.setText(r.word);

        if (r.phonetic != null && r.phonetic.length() > 0) {
            phonView.setText("/" + r.phonetic + "/   🔊");
            phonView.setVisibility(VISIBLE);
        } else {
            phonView.setVisibility(GONE);
        }

        if (r.ok()) {
            StringBuilder sb = new StringBuilder();
            int count = Math.min(4, r.defs.size());
            for (int i = 0; i < count; i++) {
                if (i > 0) sb.append('\n');
                sb.append("· ").append(r.defs.get(i));
            }
            bodyView.setText(sb.toString());
            divider.setVisibility(VISIBLE);

            if (r.examples.isEmpty()) {
                exampleView.setVisibility(GONE);
            } else {
                StringBuilder ex = new StringBuilder();
                int n = Math.min(2, r.examples.size());
                for (int i = 0; i < n; i++) {
                    if (i > 0) ex.append("\n");
                    ex.append(r.examples.get(i));
                }
                exampleView.setText(ex.toString());
                exampleView.setVisibility(VISIBLE);
            }
            starView.setVisibility(VISIBLE);
        } else {
            bodyView.setText(r.error != null ? r.error : "没有查到这个词");
            divider.setVisibility(VISIBLE);
            exampleView.setVisibility(GONE);
            starView.setVisibility(GONE);
        }
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
