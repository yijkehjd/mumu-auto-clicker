package com.mumu.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * 测试版屏幕观察器：通过 Android 无障碍截图 + ML Kit 中文 OCR 读取画面。
 * 仅报告识别结果，不根据未经校准的文字自动操作游戏。
 */
public final class ScreenObserver {
    public interface Listener {
        void onText(String text);
        void onError(String message);
    }

    private final AccessibilityService service;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor executor = Executors.newSingleThreadExecutor();
    private final TextRecognizer recognizer = TextRecognition.getClient(
            new ChineseTextRecognizerOptions.Builder().build());
    private boolean running;
    private boolean busy;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            capture();
            main.postDelayed(this, 5000);
        }
    };

    public ScreenObserver(AccessibilityService service, Listener listener) {
        this.service = service;
        this.listener = listener;
    }

    public void start() {
        if (Build.VERSION.SDK_INT < 30) {
            listener.onError("屏幕识别需要 Android 11 或更高版本");
            return;
        }
        if (running) return;
        running = true;
        main.post(ticker);
    }

    public boolean isRunning() { return running; }

    public void stop() {
        running = false;
        main.removeCallbacks(ticker);
        busy = false;
    }

    public void close() {
        stop();
        recognizer.close();
    }

    private void capture() {
        if (!running || busy || Build.VERSION.SDK_INT < 30) return;
        busy = true;
        try {
            service.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, executor,
                    new AccessibilityService.TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(@NonNull AccessibilityService.ScreenshotResult result) {
                            Bitmap bitmap = null;
                            HardwareBuffer buffer = result.getHardwareBuffer();
                            try {
                                if (buffer != null) {
                                    Bitmap wrapped = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                                    if (wrapped != null) bitmap = wrapped.copy(Bitmap.Config.ARGB_8888, false);
                                }
                            } catch (Exception e) {
                                reportError("截图转换失败：" + e.getMessage());
                            } finally {
                                if (buffer != null) buffer.close();
                            }
                            if (bitmap == null) {
                                busy = false;
                                reportError("没有取得可识别的屏幕图像");
                                return;
                            }
                            final Bitmap finalBitmap = bitmap;
                            recognizer.process(InputImage.fromBitmap(finalBitmap, 0))
                                    .addOnSuccessListener(executor, text -> {
                                        String value = text.getText();
                                        main.post(() -> {
                                            busy = false;
                                            if (running) listener.onText(value == null ? "" : value);
                                        });
                                    })
                                    .addOnFailureListener(executor, error -> {
                                        busy = false;
                                        reportError("OCR 识别失败：" + error.getMessage());
                                    })
                                    .addOnCompleteListener(executor, task -> finalBitmap.recycle());
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            busy = false;
                            reportError("系统截图失败，错误代码：" + errorCode);
                        }
                    });
        } catch (Exception e) {
            busy = false;
            reportError("无法启动屏幕截图：" + e.getMessage());
        }
    }

    private void reportError(String message) {
        main.post(() -> {
            if (running) listener.onError(message);
        });
    }
}
