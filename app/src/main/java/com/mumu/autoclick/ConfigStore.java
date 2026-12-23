package com.mumu.autoclick;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** 主界面与无障碍服务共享的配置存储。 */
public final class ConfigStore {
    private static final String PREF = "autoclick_cfg";

    private ConfigStore() { }

    public static final class Point {
        public int x;
        public int y;
        public int holdMs;
        public int delayMs;

        public Point(int x, int y, int holdMs, int delayMs) {
            this.x = x;
            this.y = y;
            this.holdMs = holdMs;
            this.delayMs = delayMs;
        }
    }

    public static final class Config {
        public final List<Point> points = new ArrayList<>();
        public int intervalMs = 500;
        public int loopCount = 0;   // 0 = 无限
        public int jitterPx = 0;
    }

    public static Config load(Context ctx) {
        Config cfg = new Config();
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = sp.getString("points", "");
        if (raw != null && !raw.isEmpty()) {
            for (String item : raw.split(";")) {
                String[] parts = item.split(",");
                if (parts.length >= 4) {
                    try {
                        cfg.points.add(new Point(
                                Integer.parseInt(parts[0].trim()),
                                Integer.parseInt(parts[1].trim()),
                                Integer.parseInt(parts[2].trim()),
                                Integer.parseInt(parts[3].trim())));
                    } catch (NumberFormatException ignored) { }
                }
            }
        }
        cfg.intervalMs = sp.getInt("interval", 500);
        cfg.loopCount = sp.getInt("loops", 0);
        cfg.jitterPx = sp.getInt("jitter", 0);
        return cfg;
    }

    public static void save(Context ctx, Config cfg) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cfg.points.size(); i++) {
            Point p = cfg.points.get(i);
            if (i > 0) sb.append(';');
            sb.append(p.x).append(',').append(p.y).append(',')
              .append(p.holdMs).append(',').append(p.delayMs);
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString("points", sb.toString())
                .putInt("interval", cfg.intervalMs)
                .putInt("loops", cfg.loopCount)
                .putInt("jitter", cfg.jitterPx)
                .apply();
    }
}
