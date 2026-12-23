package com.mumu.autoclick;

import android.graphics.Rect;
import java.util.List;
import java.util.Locale;

/**
 * OCR-driven game workflow controller. Actions are only dispatched against visible,
 * recognized text bounds; it never replays a blind coordinate list.
 * Game-specific screen semantics still require in-game calibration.
 */
public final class GameAutomationEngine {
    public enum Mode { DAILY, HORSE_THIEF, DUNGEON }
    public interface Host {
        void tap(int x, int y);
        void status(String state, String detail);
        void pauseWithAlert(String reason);
    }
    private final Host host;
    private Mode mode;
    private boolean running;
    private long lastActionAt, lastProgressAt;
    private String lastAction="";
    private int completed;
    private int stagnantFrames;
    private static final long ACTION_GAP=1800, STALL_LIMIT=90000;
    public GameAutomationEngine(Host host) { this.host=host; }
    public void start(Mode mode) {
        this.mode=mode; running=true; completed=0; stagnantFrames=0;
        lastActionAt=0; lastProgressAt=System.currentTimeMillis(); lastAction="";
        host.status("启动中",label()+"：正在识别当前游戏界面");
    }
    public void stop(String reason) { running=false; host.status("已停止",reason); }
    public boolean isRunning() { return running; }
    public void onFrame(String raw, List<ScreenObserver.Hit> hits) {
        if(!running) return;
        long now=System.currentTimeMillis();
        String text=raw==null?"":raw.replaceAll("\\s+","");
        if(text.isEmpty()) { checkStall(now); return; }
        if(containsAny(text,"网络连接断开","重新连接","登录失效","账号异常")) {
            host.pauseWithAlert("检测到掉线或账号状态异常，已暂停，请检查游戏后手动恢复"); running=false; return;
        }
        if(containsAny(text,"背包已满","包裹已满","道具已满")) {
            host.pauseWithAlert("背包空间不足，自动流程已暂停"); running=false; return;
        }
        if(tryTap(hits,new String[]{"关闭","确定","确认","知道了","继续游戏"},now,"处理弹窗")) return;

        if(mode==Mode.HORSE_THIEF) {
            if(containsAny(text,"击败马贼","马贼已被击败","任务完成")) {
                completed++; lastProgressAt=now;
                host.status("马贼循环 "+completed,"检测到完成提示，继续寻找下一个目标");
                if(tryTap(hits,new String[]{"继续","确定","领取"},now,"完成马贼阶段")) return;
            }
            if(containsAny(text,"战斗中","自动战斗","攻击")) {
                if(tryTap(hits,new String[]{"自动战斗","自动","攻击"},now,"维持自动战斗")) return;
            }
            if(tryTap(hits,new String[]{"马贼"},now,"锁定马贼目标")) return;
            if(tryTap(hits,new String[]{"前往","自动寻路","寻路"},now,"前往马贼位置")) return;
            if(tryTap(hits,new String[]{"参加","前往活动","活动前往"},now,"进入马贼活动")) return;
        } else if(mode==Mode.DUNGEON) {
            if(containsAny(text,"副本完成","通关成功","挑战成功","本轮完成")) {
                completed++; lastProgressAt=now;
                host.status("一条龙进度 "+completed,"识别到副本完成，尝试进入下一环节");
                if(tryTap(hits,new String[]{"下一关","继续挑战","继续","领取奖励","确定"},now,"推进一条龙")) return;
            }
            if(containsAny(text,"战斗中","自动战斗","怪物")) {
                if(tryTap(hits,new String[]{"自动战斗","自动","攻击"},now,"副本自动战斗")) return;
            }
            if(tryTap(hits,new String[]{"进入副本","进入","挑战","匹配","组队进入"},now,"进入副本")) return;
            if(tryTap(hits,new String[]{"下一环","下一项","继续任务","领取奖励","完成"},now,"推进副本流程")) return;
            if(tryTap(hits,new String[]{"前往","自动寻路","寻路"},now,"副本任务寻路")) return;
        } else {
            if(containsAny(text,"任务完成","完成任务","可领取")) {
                completed++; lastProgressAt=now;
                if(tryTap(hits,new String[]{"领取","提交","完成","确定"},now,"提交或领取任务")) return;
            }
            if(tryTap(hits,new String[]{"自动战斗","自动","攻击"},now,"任务战斗")) return;
            if(tryTap(hits,new String[]{"前往","自动寻路","寻路","任务追踪"},now,"任务寻路")) return;
            if(tryTap(hits,new String[]{"接取","接受","领取任务","继续任务"},now,"接取任务")) return;
            if(tryTap(hits,new String[]{"提交","完成","交付"},now,"提交任务")) return;
        }
        checkStall(now);
    }
    private boolean tryTap(List<ScreenObserver.Hit> hits,String[] words,long now,String action) {
        if(now-lastActionAt<ACTION_GAP) return false;
        for(ScreenObserver.Hit hit:hits) {
            String s=hit.text.replaceAll("\\s+","");
            for(String word:words) {
                if(s.contains(word) && hit.bounds!=null && hit.bounds.width()>4 && hit.bounds.height()>4) {
                    Rect b=hit.bounds;
                    // Ignore status-bar text and implausibly tiny OCR fragments.
                    if(b.centerY()<12) continue;
                    lastActionAt=now; lastProgressAt=now; lastAction=action; stagnantFrames=0;
                    host.status("执行中",action+"："+hit.text);
                    host.tap(b.centerX(),b.centerY());
                    return true;
                }
            }
        }
        return false;
    }
    private void checkStall(long now) {
        stagnantFrames++;
        if(now-lastProgressAt>STALL_LIMIT) {
            running=false;
            host.pauseWithAlert(label()+"超过90秒没有识别到可执行进展，已暂停。请检查游戏界面/网络/角色状态。");
        } else if(stagnantFrames%8==0) {
            host.status("等待识别",label()+"：等待界面变化或可识别操作");
        }
    }
    private boolean containsAny(String s,String... words) { for(String w:words) if(s.contains(w)) return true; return false; }
    private String label() {
        if(mode==Mode.HORSE_THIEF) return "自动刷马贼";
        if(mode==Mode.DUNGEON) return "一条龙副本";
        return "自动任务";
    }
}