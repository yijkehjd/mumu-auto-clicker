package com.mumu.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Captures the game screen and reports OCR text with screen-space bounds. */
public final class ScreenObserver {
    public static final class Hit {
        public final String text;
        public final Rect bounds;
        Hit(String text, Rect bounds) { this.text=text; this.bounds=bounds; }
    }
    public interface Listener {
        void onFrame(String fullText, List<Hit> hits);
        void onError(String message);
    }
    private final AccessibilityService service;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor executor = Executors.newSingleThreadExecutor();
    private final TextRecognizer recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
    private volatile boolean running, busy;
    private final Runnable ticker = new Runnable() {
        @Override public void run() { if (!running) return; capture(); main.postDelayed(this, 2200); }
    };
    public ScreenObserver(AccessibilityService service, Listener listener) { this.service=service; this.listener=listener; }
    public void start() {
        if (Build.VERSION.SDK_INT < 30) { listener.onError("屏幕识别需要 Android 11 或更高版本"); return; }
        if (running) return; running=true; main.post(ticker);
    }
    public boolean isRunning() { return running; }
    public void stop() { running=false; main.removeCallbacks(ticker); }
    public void close() { stop(); recognizer.close(); }
    private void capture() {
        if (!running || busy || Build.VERSION.SDK_INT < 30) return;
        busy=true;
        try {
            service.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, executor, new AccessibilityService.TakeScreenshotCallback() {
                @Override public void onSuccess(AccessibilityService.ScreenshotResult result) {
                    Bitmap bitmap=null; HardwareBuffer buffer=result.getHardwareBuffer();
                    try {
                        if (buffer!=null) { Bitmap wrapped=Bitmap.wrapHardwareBuffer(buffer,result.getColorSpace()); if(wrapped!=null) bitmap=wrapped.copy(Bitmap.Config.ARGB_8888,false); }
                    } catch(Exception e) { report("截图转换失败："+e.getMessage()); }
                    finally { if(buffer!=null) buffer.close(); }
                    if(bitmap==null) { busy=false; report("无法取得屏幕图像"); return; }
                    final Bitmap frame=bitmap;
                    recognizer.process(InputImage.fromBitmap(frame,0))
                        .addOnSuccessListener(executor, resultText -> {
                            List<Hit> hits=new ArrayList<>();
                            StringBuilder all=new StringBuilder();
                            for(Text.TextBlock block:resultText.getTextBlocks()) {
                                if(block.getBoundingBox()==null) continue;
                                for(Text.Line line:block.getLines()) {
                                    Rect r=line.getBoundingBox();
                                    if(r!=null && line.getText()!=null && !line.getText().trim().isEmpty()) {
                                        hits.add(new Hit(line.getText().trim(),new Rect(r)));
                                        all.append(line.getText().trim()).append('\n');
                                    }
                                }
                            }
                            String value=all.toString();
                            main.post(() -> { busy=false; if(running) listener.onFrame(value,hits); });
                        })
                        .addOnFailureListener(executor,e -> { busy=false; report("OCR识别失败："+e.getMessage()); })
                        .addOnCompleteListener(executor,t -> frame.recycle());
                }
                @Override public void onFailure(int code) { busy=false; report("系统截图失败，错误码："+code); }
            });
        } catch(Exception e) { busy=false; report("截图启动失败："+e.getMessage()); }
    }
    private void report(String message) { main.post(() -> { if(running) listener.onError(message); }); }
}