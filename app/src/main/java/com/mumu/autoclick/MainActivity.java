package com.mumu.autoclick;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 天龙八部手游自动化助手控制台。 */
public class MainActivity extends Activity {
    private TextView state;
    private final Handler handler=new Handler();
    private final Runnable refreshTask=new Runnable() {
        @Override public void run() {
            if(state!=null) state.setText(ClickService.getState());
            handler.postDelayed(this,1000);
        }
    };
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad=dp(18);
        ScrollView scroll=new ScrollView(this);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad,pad,pad,pad); scroll.addView(root); setContentView(scroll);
        TextView title=new TextView(this); title.setText("天龙八部手游｜智能自动化助手");
        title.setTextSize(21); title.setTextColor(Color.rgb(20,35,55)); root.addView(title);
        TextView desc=new TextView(this);
        desc.setText("MuMu12 · 1600×900 · OCR画面识别 + 可见文字定位 + 无障碍手势执行\n不再使用固定坐标连点。请先打开游戏并停留在可识别的游戏界面。");
        desc.setTextSize(13); desc.setPadding(0,dp(10),0,dp(14)); root.addView(desc);
        state=new TextView(this); state.setTextSize(14); state.setTextColor(Color.rgb(25,110,65));
        state.setPadding(dp(10),dp(12),dp(10),dp(12)); state.setBackgroundColor(Color.rgb(235,245,238)); root.addView(state);
        Button permission=new Button(this); permission.setText("1. 开启无障碍权限");
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))); root.addView(permission);
        addMode(root,"2. 自动刷马贼",GameAutomationEngine.Mode.HORSE_THIEF);
        addMode(root,"3. 自动一条龙副本",GameAutomationEngine.Mode.DUNGEON);
        addMode(root,"4. 自动做任务",GameAutomationEngine.Mode.DAILY);
        Button stop=new Button(this); stop.setText("停止自动化");
        stop.setOnClickListener(v -> { if(ClickService.instance!=null) ClickService.instance.stopAutomation(); });
        root.addView(stop);
        TextView note=new TextView(this);
        note.setText("重要说明：这是自动化重构测试版。当前通过屏幕 OCR 识别可见中文按钮并执行有限流程动作；游戏内活动入口、马贼刷新机制、具体副本机制、队伍/战力/死亡复活等尚未完成实机校准，不能保证无人值守完成整套流程。识别不到目标时会等待，超过90秒无进展会暂停提醒。首次运行请在模拟器内观察测试。");
        note.setTextSize(12); note.setTextColor(Color.DKGRAY); note.setPadding(0,dp(14),0,dp(8)); root.addView(note);
    }
    private void addMode(LinearLayout root,String label,GameAutomationEngine.Mode mode) {
        Button b=new Button(this); b.setText(label);
        b.setOnClickListener(v -> {
            if(ClickService.instance==null) {
                state.setText("无障碍服务未就绪：请开启权限后返回，再启动模式。"); return;
            }
            ClickService.instance.startMode(mode);
            state.setText("启动中："+label);
        });
        root.addView(b);
    }
    @Override protected void onResume() { super.onResume(); handler.post(refreshTask); }
    @Override protected void onPause() { handler.removeCallbacks(refreshTask); super.onPause(); }
    private int dp(int v) { return (int)(getResources().getDisplayMetrics().density*v); }
}