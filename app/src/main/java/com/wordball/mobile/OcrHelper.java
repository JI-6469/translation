package com.wordball.mobile;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.util.concurrent.TimeUnit;

/**
 * 用 ML Kit 识别截图里的文字，取指定坐标下的那个单词。
 * 中文模型同时支持拉丁字母，和桌面版用 Windows OCR 的思路一致。
 */
public final class OcrHelper {

    private final TextRecognizer recognizer =
            TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());

    /**
     * @param bmp 已经裁好的小图（球附近那块）
     * @param x   目标点在 bmp 内的 x
     * @param y   目标点在 bmp 内的 y
     * @return 识别到的单词，失败返回 null
     */
    public String wordAt(Bitmap bmp, int x, int y) {
        try {
            InputImage image = InputImage.fromBitmap(bmp, 0);
            Text text = Tasks.await(recognizer.process(image), 4, TimeUnit.SECONDS);
            if (text == null) return null;

            String best = null;
            double bestDist = 40;

            for (Text.TextBlock block : text.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    for (Text.Element element : line.getElements()) {
                        Rect r = element.getBoundingBox();
                        if (r == null) continue;
                        String value = element.getText();
                        if (value == null || value.trim().length() == 0) continue;

                        if (x >= r.left - 3 && x <= r.right + 3 && y >= r.top - 4 && y <= r.bottom + 4) {
                            return value.trim();
                        }
                        double dx = Math.max(0, Math.max(r.left - x, x - r.right));
                        double dy = Math.max(0, Math.max(r.top - y, y - r.bottom));
                        double d = dx + dy;
                        if (d < bestDist) {
                            bestDist = d;
                            best = value.trim();
                        }
                    }
                }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    public void close() {
        try { recognizer.close(); } catch (Exception ignored) { }
    }
}
