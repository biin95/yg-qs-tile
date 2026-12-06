package com.yg.qstile;

import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.telephony.SubscriptionManager;

/**
 * 5G 开关磁贴。
 *
 * 架构（A 层：UI）：
 *  - onStartListening 读“记忆值”先上色，再后台用 root 查询真实状态纠正；
 *  - onClick 乐观上色，然后后台用 root 交给 RootHelper 切换 NR 位。
 *
 * 这里不常驻、不起前台服务，SystemUI 需要时才 bind。
 */
public class FiveGTile extends TileService {

    private SharedPreferences sp() { return getSharedPreferences("qstile", MODE_PRIVATE); }
    private boolean saved() { return sp().getBoolean("fiveg", false); }
    private void save(boolean b) { sp().edit().putBoolean("fiveg", b).apply(); }

    private void paint(Tile t, boolean on) {
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        try { t.setIcon(Icon.createWithResource(this, android.R.drawable.ic_menu_compass)); } catch (Throwable e) {}
        t.updateTile();
    }

    @Override
    public void onStartListening() {
        paint(getQsTile(), saved());
        // 后台用 root 查询一次真实状态（只读），纠正显示
        final int subId = SubscriptionManager.getDefaultDataSubscriptionId();
        new Thread(new Runnable() { public void run() {
            try {
                Boolean on = runQuery(subId);
                if (on != null) { save(on.booleanValue()); paint(getQsTile(), on.booleanValue()); }
            } catch (Throwable e) {}
        }}).start();
    }

    @Override
    public void onClick() {
        final boolean target = !saved();
        final int subId = SubscriptionManager.getDefaultDataSubscriptionId();
        paint(getQsTile(), target); // 乐观
        new Thread(new Runnable() { public void run() {
            try {
                String apk = getPackageCodePath();
                String cmd = "ANDROID_ROOT=/system ANDROID_DATA=/data CLASSPATH=" + apk
                        + " /system/bin/app_process /system/bin com.yg.qstile.RootHelper "
                        + subId + " " + (target ? "1" : "0");
                Process p = Runtime.getRuntime().exec(new String[] { "su", "-c", cmd });
                int code = p.waitFor();
                if (code == 0) save(target);
            } catch (Throwable e) {}
        }}).start();
    }

    private Boolean runQuery(int subId) {
        try {
            String apk = getPackageCodePath();
            String cmd = "ANDROID_ROOT=/system ANDROID_DATA=/data CLASSPATH=" + apk
                    + " /system/bin/app_process /system/bin com.yg.qstile.RootHelper q " + subId;
            Process p = Runtime.getRuntime().exec(new String[] { "su", "-c", cmd });
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("FIVEG_ON=")) {
                    return Boolean.valueOf(line.trim().endsWith("1"));
                }
            }
            p.waitFor();
        } catch (Throwable e) {}
        return null;
    }
}
