package com.yg.qstile;

import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * 极暗模式磁贴。
 *
 * 极暗状态存在 settings secure 的 reduce_bright_colors_activated；
 * 普通 App 进程读不到该键（返回 0），所以读/写都走 root。
 */
public class ExtraDimTile extends TileService {

    private SharedPreferences sp() { return getSharedPreferences("qstile", MODE_PRIVATE); }
    private boolean saved() { return sp().getBoolean("extradim", false); }
    private void save(boolean b) { sp().edit().putBoolean("extradim", b).apply(); }

    private void paint(Tile t, boolean on) {
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        try { t.setIcon(Icon.createWithResource(this, android.R.drawable.ic_menu_edit)); } catch (Throwable e) {}
        t.updateTile();
    }

    private String suGet() {
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "su", "-c",
                    "settings get secure reduce_bright_colors_activated" });
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String l = br.readLine();
            p.waitFor();
            return l == null ? "" : l.trim();
        } catch (Throwable e) { return ""; }
    }

    @Override
    public void onStartListening() {
        paint(getQsTile(), saved());
        new Thread(new Runnable() { public void run() {
            String v = suGet();
            if ("0".equals(v) || "1".equals(v)) {
                boolean on = "1".equals(v);
                save(on);
                paint(getQsTile(), on);
            }
        }}).start();
    }

    @Override
    public void onClick() {
        final boolean target = !saved();
        paint(getQsTile(), target);
        new Thread(new Runnable() { public void run() {
            try {
                Process p = Runtime.getRuntime().exec(new String[] { "su", "-c",
                        "settings put secure reduce_bright_colors_activated " + (target ? "1" : "0") });
                int c = p.waitFor();
                if (c == 0) save(target);
            } catch (Throwable e) {}
        }}).start();
    }
}
