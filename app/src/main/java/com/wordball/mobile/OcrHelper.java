package com.wordball.mobile;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 用 ML Kit 识别整屏截图里的所有单词，返回每个词的位置。
 * 中文模型同时支持拉丁字母。
 */
public final class OcrHelper {

    /** 一个识别出来的词 + 它在截图里的位置 */
    public static final class Box {
        public final String text;
        public final Rect rect;

        Box(String text, Rect rect) {
            this.text = text;
            this.rect = rect;
        }
    }

    private final TextRecognizer recognizer =
            TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());

    /** 识别整张图，返回所有候选词（按出现顺序） */
    public List<Box> recognizeAll(Bitmap bmp) {
        List<Box> result = new ArrayList<>();
        if (bmp == null) return result;

        try {
            InputImage image = InputImage.fromBitmap(bmp, 0);
            Text text = Tasks.await(recognizer.process(image), 8, TimeUnit.SECONDS);
            if (text == null) return result;

            for (Text.TextBlock block : text.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    for (Text.Element element : line.getElements()) {
                        Rect r = element.getBoundingBox();
                        String value = element.getText();
                        if (r == null || value == null) continue;
                        value = value.trim();
                        if (value.length() == 0) continue;
                        result.add(new Box(value, r));
                    }
                }
            }
        } catch (Exception ignored) { }
        return result;
    }

    /** 找到坐标下的词；不在任何词上时，取最近的（40px 内） */
    public static Box hitTest(List<Box> boxes, int x, int y) {
        if (boxes == null) return null;
        Box nearest = null;
        double nearestDist = 44;

        for (Box b : boxes) {
            Rect r = b.rect;
            if (x >= r.left - 3 && x <= r.right + 3 && y >= r.top - 4 && y <= r.bottom + 4) {
                return b;
            }
            double dx = Math.max(0, Math.max(r.left - x, x - r.right));
            double dy = Math.max(0, Math.max(r.top - y, y - r.bottom));
            double d = dx + dy;
            if (d < nearestDist) {
                nearestDist = d;
                nearest = b;
            }
        }
        return nearest;
    }

    public void close() {
        try { recognizer.close(); } catch (Exception ignored) { }
    }
}
