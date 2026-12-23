package com.mumu.autoclick;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 配置与管理界面。 */
public class MainActivity extends Activity {
    private ConfigStore.Config cfg;
    private LinearLayout pointsBox;
    private TextView serviceState;
    private Button startBtn;
    private EditText intervalEdit;
    private EditText loopsEdit;
    private EditText jitterEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        cfg = ConfigStore.load(this);
        buildUi();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        cfg = ConfigStore.load(this);
        refresh();
    }

    private void buildUi() {
        int pad = dp(16);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        root.addView(title("MuMu 连点器", 20, Color.parseColor("#FF1E293B")));
        serviceState = new TextView(this);
        serviceState.setTextSize(13);
        serviceState.setPadding(0, dp(6), 0, dp(10));
        root.addView(serviceState);

        Button enableBtn = new Button(this);
        enableBtn.setText("开启无障碍服务");
        enableBtn.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(enableBtn);

        TextView guide = new TextView(this);
        guide.setText("使用步骤：\n"
                + "1. 点上方按钮，在列表里开启「MuMu 连点器」无障碍权限\n"
                + "2. 打开 MuMu 里的游戏，悬浮窗会出现在左上角\n"
                + "3. 点悬浮窗「取点」，在游戏按钮上点一下记录坐标（可重复添加多个点）\n"
                + "4. 点「开始」运行，按点位顺序循环点击；点「停止」结束\n"
                + "提示：悬浮窗可拖动标题栏移动，点「隐藏」后可从这里恢复显示");
        guide.setTextSize(12);
        guide.setTextColor(Color.parseColor("#FF475569"));
        guide.setPadding(0, dp(10), 0, dp(10));
        root.addView(guide);

        Button showPanelBtn = new Button(this);
        showPanelBtn.setText("显示悬浮窗 / 取点");
        showPanelBtn.setOnClickListener(v -> pickPoint());
        root.addView(showPanelBtn);

        root.addView(title("点击点位列表", 15, Color.parseColor("#FF1E293B")));
        pointsBox = new LinearLayout(this);
        pointsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(pointsBox);

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        Button addBtn = new Button(this);
        addBtn.setText("手动添加点位");
        addBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        addBtn.setOnClickListener(v -> editPoint(-1));
        Button clearBtn = new Button(this);
        clearBtn.setText("清空点位");
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        clearBtn.setOnClickListener(v -> {
            cfg.points.clear();
            persist();
            refresh();
        });
        addRow.addView(addBtn);
        addRow.addView(clearBtn);
        root.addView(addRow);

        root.addView(title("全局参数", 15, Color.parseColor("#FF1E293B")));
        intervalEdit = numberField("默认间隔(ms)，单点未设间隔时使用", cfg.intervalMs);
        loopsEdit = numberField("总轮数，0 = 无限循环", cfg.loopCount);
        jitterEdit = numberField("随机偏移(px)，0 = 固定坐标", cfg.jitterPx);
        root.addView(intervalEdit);
        root.addView(loopsEdit);
        root.addView(jitterEdit);

        Button saveBtn = new Button(this);
        saveBtn.setText("保存全局参数");
        saveBtn.setOnClickListener(v -> {
            cfg.intervalMs = parseIntSafe(intervalEdit.getText().toString(), 500);
            cfg.loopCount = parseIntSafe(loopsEdit.getText().toString(), 0);
            cfg.jitterPx = parseIntSafe(jitterEdit.getText().toString(), 0);
            persist();
            toast("参数已保存");
        });
        root.addView(saveBtn);

        startBtn = new Button(this);
        startBtn.setText("开始 / 停止");
        startBtn.setBackgroundColor(Color.parseColor("#FF16A34A"));
        startBtn.setTextColor(Color.WHITE);
        startBtn.setOnClickListener(v -> toggleRunning());
        root.addView(startBtn);
    }

    private void refresh() {
        boolean enabled = isServiceEnabled();
        serviceState.setText(enabled ? "无障碍状态：已开启 ✓" : "无障碍状态：未开启 ✗（请先开启）");
        serviceState.setTextColor(enabled ? Color.parseColor("#FF15803D") : Color.parseColor("#FFDC2626"));
        startBtn.setText(ClickService.running ? "停止点击" : "开始点击");
        pointsBox.removeAllViews();
        if (cfg.points.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无点位，点「显示悬浮窗 / 取点」在游戏上点选");
            empty.setTextColor(Color.parseColor("#FF94A3B8"));
            empty.setPadding(0, dp(6), 0, dp(6));
            pointsBox.addView(empty);
        } else {
            for (int i = 0; i < cfg.points.size(); i++) {
                final int idx = i;
                ConfigStore.Point p = cfg.points.get(i);
                TextView row = new TextView(this);
                row.setText((i + 1) + ". (" + p.x + ", " + p.y + ")  间隔 "
                        + (p.delayMs > 0 ? p.delayMs + "ms" : "默认")
                        + "  长按 " + p.holdMs + "ms   [点击编辑]");
                row.setTextSize(13);
                row.setPadding(dp(8), dp(8), dp(8), dp(8));
                row.setBackgroundColor(Color.parseColor("#FFF1F5F9"));
                row.setOnClickListener(v -> editPoint(idx));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(4);
                row.setLayoutParams(lp);
                pointsBox.addView(row);
            }
        }
    }

    private void editPoint(final int idx) {
        ConfigStore.Point old = idx >= 0 ? cfg.points.get(idx) : new ConfigStore.Point(960, 540, 60, 0);
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(old.x + "," + old.y + "," + old.delayMs + "," + old.holdMs);
        input.setHint("x,y,间隔ms,长按ms");
        new AlertDialog.Builder(this)
                .setTitle(idx >= 0 ? "编辑点位 " + (idx + 1) : "添加点位")
                .setMessage("格式：X坐标,Y坐标,间隔毫秒,长按毫秒\n例如：960,540,500,60")
                .setView(input)
                .setPositiveButton("保存", (dialog, which) -> {
                    String[] parts = input.getText().toString().split(",");
                    if (parts.length < 4) {
                        toast("格式不对，需要 4 个数字");
                        return;
                    }
                    try {
                        ConfigStore.Point p = new ConfigStore.Point(
                                Integer.parseInt(parts[0].trim()),
                                Integer.parseInt(parts[1].trim()),
                                Integer.parseInt(parts[2].trim()),
                                Integer.parseInt(parts[3].trim()));
                        if (idx >= 0) cfg.points.set(idx, p);
                        else cfg.points.add(p);
                        persist();
                        refresh();
                    } catch (NumberFormatException e) {
                        toast("请输入有效数字");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickPoint() {
        if (!isServiceEnabled()) {
            toast("请先开启无障碍服务");
            return;
        }
        if (ClickService.instance == null) {
            toast("无障碍服务尚未就绪，请稍候再试");
            return;
        }
        ClickService.instance.showPanel();
        ClickService.instance.enterPickMode();
        toast("请在游戏画面上点击要记录的位置");
    }

    private void toggleRunning() {
        if (!isServiceEnabled()) {
            toast("请先开启无障碍服务");
            return;
        }
        if (ClickService.instance == null) {
            toast("无障碍服务尚未就绪");
            return;
        }
        if (ClickService.running) ClickService.instance.stopClicking();
        else ClickService.instance.startClicking();
        refresh();
    }

    private void persist() {
        ConfigStore.save(this, cfg);
        if (ClickService.instance != null) {
            ClickService.instance.reloadConfig();
        }
    }

    private boolean isServiceEnabled() {
        try {
            String enabled = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            String pkg = getPackageName();
            String cls = ClickService.class.getSimpleName();
            for (String s : enabled.split(":")) {
                if (s.contains(pkg) && s.contains(cls)) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    private TextView title(String text, float size, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(size);
        tv.setTextColor(color);
        tv.setPadding(0, dp(10), 0, dp(4));
        return tv;
    }

    private EditText numberField(String hint, int value) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(String.valueOf(value));
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        return et;
    }

    private int parseIntSafe(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
