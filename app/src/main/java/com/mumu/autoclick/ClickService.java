package com.mumu.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Random;

/** 无障碍服务：悬浮控制面板 + 全屏取点 + 手势点击调度。 */
public class ClickService extends AccessibilityService {
    public static volatile ClickService instance = null;
    public static volatile boolean running = false;
    public static volatile boolean picking = false;
    private static int totalClicks = 0;

    private WindowManager wm;
    private View panelView;
    private View pickerView;
    private WindowManager.LayoutParams panelLp;
    private boolean panelShown = false;
    private TextView stateLabel;
    private Button toggleBtn;
    private Button observeBtn;
    private ScreenObserver screenObserver;
    private String lastOcr = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private ConfigStore.Config cfg = new ConfigStore.Config();
    private int cursor = 0;
    private int loopsDone = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        cfg = ConfigStore.load(this);
        buildPanel();
        screenObserver = new ScreenObserver(this, new ScreenObserver.Listener() {
            @Override public void onText(String text) {
                lastOcr = text == null ? "" : text.trim();
                updatePanel();
            }
            @Override public void onError(String message) {
                Toast.makeText(ClickService.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroy() {
        running = false;
        picking = false;
        if (screenObserver != null) screenObserver.close();
        handler.removeCallbacksAndMessages(null);
        removeViewSafe(panelView);
        removeViewSafe(pickerView);
        panelShown = false;
        panelView = null;
        pickerView = null;
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() {
        running = false;
        handler.removeCallbacks(nextTask);
        updatePanel();
    }

    public void reloadConfig() {
        cfg = ConfigStore.load(this);
        cursor = 0;
        loopsDone = 0;
        updatePanel();
    }

    public void showPanel() {
        if (wm == null) return;
        if (panelView == null) {
            buildPanel();
            return;
        }
        if (!panelShown) {
            try {
                wm.addView(panelView, panelLp);
                panelShown = true;
            } catch (Exception ignored) { }
        }
    }

    private void hidePanel() {
        if (panelShown) {
            removeViewSafe(panelView);
            panelShown = false;
        }
    }

    private void buildPanel() {
        int pad = dp(8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#E6222933"));
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("MuMu 连点 · 拖动此处移动");
        title.setTextColor(Color.WHITE);
        title.setTextSize(12);
        title.setBackgroundColor(Color.parseColor("#FF2563EB"));
        title.setPadding(pad, dp(4), pad, dp(4));
        root.addView(title);

        stateLabel = new TextView(this);
        stateLabel.setTextColor(Color.WHITE);
        stateLabel.setTextSize(12);
        stateLabel.setPadding(0, dp(6), 0, dp(4));
        root.addView(stateLabel);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        toggleBtn = makeButton("开始");
        toggleBtn.setOnClickListener(v -> {
            if (running) stopClicking(); else startClicking();
        });
        Button pickBtn = makeButton("取点");
        pickBtn.setOnClickListener(v -> enterPickMode());
        observeBtn = makeButton("识屏");
        observeBtn.setOnClickListener(v -> {
            if (screenObserver == null) return;
            if (screenObserver.isRunning()) {
                screenObserver.stop();
                Toast.makeText(this, "已停止屏幕识别", Toast.LENGTH_SHORT).show();
            } else {
                screenObserver.start();
                Toast.makeText(this, "开始每 5 秒识别画面文字（仅观察）", Toast.LENGTH_SHORT).show();
            }
            updatePanel();
        });
        Button hideBtn = makeButton("隐藏");
        hideBtn.setOnClickListener(v -> hidePanel());
        row.addView(toggleBtn);
        row.addView(pickBtn);
        row.addView(observeBtn);
        row.addView(hideBtn);
        root.addView(row);

        title.setOnTouchListener(new View.OnTouchListener() {
            int startX, startY, initX, initY;
            boolean dragged;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (panelLp == null) return false;
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = (int) e.getRawX();
                        startY = (int) e.getRawY();
                        initX = panelLp.x;
                        initY = panelLp.y;
                        dragged = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) e.getRawX() - startX;
                        int dy = (int) e.getRawY() - startY;
                        if (Math.abs(dx) > 3 || Math.abs(dy) > 3) dragged = true;
                        panelLp.x = initX + dx;
                        panelLp.y = initY + dy;
                        try { wm.updateViewLayout(panelView, panelLp); } catch (Exception ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                        return true;
                    default:
                        return false;
                }
            }
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 24;
        lp.y = 160;
        panelLp = lp;
        panelView = root;
        try {
            wm.addView(panelView, lp);
            panelShown = true;
        } catch (Exception e) {
            panelShown = false;
        }
        updatePanel();
    }

    /** 全屏取点层：点击位置只记录坐标，不传给下层游戏。 */
    public void enterPickMode() {
        if (picking || wm == null) return;
        reloadConfig();
        picking = true;
        updatePanel();

        LinearLayout overlay = new LinearLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#66000000"));
        overlay.setGravity(Gravity.CENTER);
        TextView hint = new TextView(this);
        hint.setText("点击游戏中要点击的位置\n（只记录坐标，不会触发游戏点击）");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(17);
        hint.setGravity(Gravity.CENTER);
        overlay.addView(hint);
        overlay.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                int x = (int) e.getRawX();
                int y = (int) e.getRawY();
                cfg.points.add(new ConfigStore.Point(x, y, 60, 0));
                ConfigStore.save(this, cfg);
                exitPickMode();
                Toast.makeText(this, "已添加点位 (" + x + ", " + y + ")", Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        pickerView = overlay;
        try {
            wm.addView(pickerView, lp);
        } catch (Exception e) {
            picking = false;
            Toast.makeText(this, "取点层显示失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void exitPickMode() {
        picking = false;
        removeViewSafe(pickerView);
        pickerView = null;
        updatePanel();
    }

    public void startClicking() {
        if (running) return;
        reloadConfig();
        if (cfg.points.isEmpty()) {
            Toast.makeText(this, "请先点「取点」添加坐标", Toast.LENGTH_SHORT).show();
            return;
        }
        running = true;
        cursor = 0;
        loopsDone = 0;
        updatePanel();
        handler.post(nextTask);
    }

    public void stopClicking() {
        running = false;
        handler.removeCallbacks(nextTask);
        updatePanel();
    }

    private final Runnable nextTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (cfg.points.isEmpty()) {
                stopClicking();
                return;
            }
            ConfigStore.Point p = cfg.points.get(cursor % cfg.points.size());
            int x = p.x;
            int y = p.y;
            if (cfg.jitterPx > 0) {
                x += random.nextInt(cfg.jitterPx * 2 + 1) - cfg.jitterPx;
                y += random.nextInt(cfg.jitterPx * 2 + 1) - cfg.jitterPx;
            }
            performTap(x, y, Math.max(30, p.holdMs));

            cursor++;
            if (cursor >= cfg.points.size()) {
                cursor = 0;
                loopsDone++;
                if (cfg.loopCount > 0 && loopsDone >= cfg.loopCount) {
                    stopClicking();
                    return;
                }
            }
            ConfigStore.Point next = cfg.points.get(cursor);
            int delay = next.delayMs > 0 ? next.delayMs : cfg.intervalMs;
            handler.postDelayed(nextTask, Math.max(30, delay));
        }
    };

    private void performTap(int x, int y, int holdMs) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, holdMs);
        GestureDescription gesture = new GestureDescription.Builder().addStroke(stroke).build();
        boolean ok = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription g) {
                totalClicks++;
                updatePanel();
            }

            @Override
            public void onCancelled(GestureDescription g) {
                updatePanel();
            }
        }, handler);
        if (!ok) {
            Toast.makeText(this, "手势派发失败，请确认无障碍服务已开启", Toast.LENGTH_SHORT).show();
        }
    }

    private void updatePanel() {
        if (stateLabel == null || toggleBtn == null) return;
        if (running) {
            String loop = cfg.loopCount > 0
                    ? (loopsDone + 1) + "/" + cfg.loopCount
                    : (loopsDone + 1) + "/∞";
            stateLabel.setText("运行中 · 点位 " + (cursor + 1) + "/" + cfg.points.size()
                    + " · 轮次 " + loop + " · 累计 " + totalClicks);
        } else {
            stateLabel.setText("待机 · 点位 " + cfg.points.size() + " 个 · 累计 " + totalClicks + " 次");
        }
        toggleBtn.setText(running ? "停止" : "开始");
        if (observeBtn != null) observeBtn.setText(screenObserver != null && screenObserver.isRunning() ? "停识别" : "识屏");
        if (screenObserver != null && screenObserver.isRunning() && !lastOcr.isEmpty()) {
            stateLabel.setText(stateLabel.getText() + "\n识别：" + lastOcr.substring(0, Math.min(80, lastOcr.length())));
        }
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12);
        b.setBackgroundColor(Color.parseColor("#FF334155"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v);
    }

    private void removeViewSafe(View v) {
        if (v != null && wm != null) {
            try { wm.removeView(v); } catch (Exception ignored) { }
        }
    }
}
