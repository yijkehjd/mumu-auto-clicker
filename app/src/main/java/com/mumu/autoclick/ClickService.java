package com.mumu.autoclick;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;
import java.util.List;

/** 游戏自动化无障碍执行服务。所有点击必须来自当前帧 OCR 命中的可见文字区域。 */
public class ClickService extends AccessibilityService {
    public static volatile ClickService instance;
    private ScreenObserver observer;
    private GameAutomationEngine engine;
    private final Handler main=new Handler(Looper.getMainLooper());
    private static volatile String currentState="等待启动", currentDetail="请先打开游戏并选择自动化模式";
    @Override public void onCreate() {
        super.onCreate(); instance=this;
        engine=new GameAutomationEngine(new GameAutomationEngine.Host() {
            @Override public void tap(int x,int y) { dispatchTap(x,y); }
            @Override public void status(String state,String detail) { currentState=state; currentDetail=detail; }
            @Override public void pauseWithAlert(String reason) {
                currentState="异常暂停"; currentDetail=reason;
                main.post(() -> Toast.makeText(ClickService.this,reason,Toast.LENGTH_LONG).show());
            }
        });
        observer=new ScreenObserver(this,new ScreenObserver.Listener() {
            @Override public void onFrame(String text,List<ScreenObserver.Hit> hits) {
                if(engine!=null) engine.onFrame(text,hits);
            }
            @Override public void onError(String message) {
                currentState="识别异常"; currentDetail=message;
                main.post(() -> Toast.makeText(ClickService.this,message,Toast.LENGTH_LONG).show());
            }
        });
    }
    public static String getState() { return currentState+"｜"+currentDetail; }
    public void startMode(GameAutomationEngine.Mode mode) {
        if(observer==null || engine==null) return;
        engine.start(mode); observer.start();
    }
    public void stopAutomation() {
        if(engine!=null) engine.stop("用户手动停止");
        if(observer!=null) observer.stop();
        currentState="已停止"; currentDetail="自动化已停止";
    }
    private void dispatchTap(int x,int y) {
        Path p=new Path(); p.moveTo(x,y);
        GestureDescription g=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,70)).build();
        boolean ok=dispatchGesture(g,new GestureResultCallback() {
            @Override public void onCancelled(GestureDescription gesture) {
                currentState="执行失败"; currentDetail="系统取消了点击手势";
            }
        },main);
        if(!ok) { currentState="执行失败"; currentDetail="无障碍手势派发失败"; }
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { stopAutomation(); }
    @Override public void onDestroy() {
        stopAutomation(); if(observer!=null) observer.close();
        observer=null; engine=null; instance=null; super.onDestroy();
    }
}