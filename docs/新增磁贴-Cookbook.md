# Cookbook：新增一个系统设置磁贴

照着这份抄即可。分两类：**Settings 层**（最简单）和 **RootHelper 层**（内部 API）。

---

## 一、通用步骤（两类都一样）

1. 新建 `app/src/com/yg/qstile/XxxTile.java`（extends `TileService`，见下方模板）。
2. 在 `app/AndroidManifest.xml` 的 `<application>` 里加一段 `<service .../>`。
3. 重新构建、安装：`scripts\build.ps1` → `adb install -r out\signed\app-signed.apk`。
4. 给本 App 授予 root（Magisk）。
5. 挂磁贴：
   ```bash
   adb shell cmd statusbar set-tiles "wifi,bt,<其它>,custom(com.yg.qstile/.XxxTile)"
   ```
   （务必把**原有全部磁贴**一起带上，`set-tiles` 是整体覆盖；先 `settings get secure sysui_qs_tiles` 备份原列表。）

---

## 二、Settings 层模板（推荐优先用）

适用：值存在 `settings` 里、`su -c "settings get <ns> <key>"` 能读到。

```java
package com.yg.qstile;

import android.content.SharedPreferences;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class DarkModeTile extends TileService {
    private SharedPreferences sp() { return getSharedPreferences("qstile", MODE_PRIVATE); }
    private boolean saved() { return sp().getBoolean("dark", false); }
    private void save(boolean b) { sp().edit().putBoolean("dark", b).apply(); }

    private void paint(boolean on) {
        Tile t = getQsTile(); if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override public void onStartListening() { paint(saved()); }

    @Override public void onClick() {
        final boolean target = !saved();
        paint(target); // 乐观
        new Thread(() -> {
            try {
                int code = Runtime.getRuntime().exec(new String[]{"su","-c",
                        "cmd uimode night " + (target ? "yes" : "no")}).waitFor();
                if (code == 0) save(target);
            } catch (Throwable ignored) {}
        }).start();
    }
}
```

---

## 三、RootHelper 层模板（内部 API）

适用：目标是系统服务方法（如网络/电话），`settings` 够不到。做法：新增一个「模式分支」到 `RootHelper.main()`，或在里面加专用静态方法。

```java
// RootHelper.java 里加一个模式，例如 "prefnet"：设置首选网络类型
if (args.length >= 3 && "prefnet".equals(args[0])) {
    int subId = Integer.parseInt(args[1]);
    int type  = Integer.parseInt(args[2]);           // 例如 九=RILConstants 的 NETWORK_MODE_*
    Method set = itc.getMethod("setPreferredNetworkType", int.class, int.class);
    set.invoke(telephony, subId, type);
    System.exit(0);
}
```
Tile 侧调用：
```java
String cmd = "ANDROID_ROOT=/system ANDROID_DATA=/data CLASSPATH=" + getPackageCodePath()
        + " /system/bin/app_process /system/bin com.yg.qstile.RootHelper prefnet " + subId + " " + type;
Runtime.getRuntime().exec(new String[]{"su","-c",cmd});
```

---

## 四、常见系统设置命令表

> 不同 ColorOS / Android 版本命令略有差异，**上线前先在 `su` shell 里 `settings get` 验证能读到再写**。

### Settings 层（`su -c "settings ..."` 或 `cmd ...`）

| 磁贴 | 读取 | 写入 |
|---|---|---|
| 极暗模式 | `settings get secure reduce_bright_colors_activated` | `settings put secure reduce_bright_colors_activated 1/0` |
| 深色模式 | `cmd uimode night` | `cmd uimode night yes/no` |
| 飞行模式 | `settings get global airplane_mode_on` | `cmd connectivity airplane-mode enable/disable` |
| 移动数据 | `settings get global mobile_data` | `svc data enable/disable` |
| Wi-Fi | `settings get global wifi_on` | `svc wifi enable/disable` |
| 蓝牙 | `settings get global bluetooth_on` | `svc bluetooth enable/disable`（或 `cmd bluetooth_manager`） |
| ADB over Wi-Fi | `settings get global adb_wifi_enabled` | `settings put global adb_wifi_enabled 1/0` |
| 勿扰 DND | `settings get global zen_mode` | `cmd notification set_dnd on/off` |
| 屏幕刷新率 | `settings get system min_refresh_rate` | `settings put system min_refresh_rate 60/120`（机型相关） |
| 屏幕超时 | `settings get system screen_off_timeout` | `settings put system screen_off_timeout 30000` |
| 定位 | `settings get secure location_mode` | `settings put secure location_mode 3/0`（可能需广播触发） |

### RootHelper 层（系统服务方法）

| 磁贴 | 方法（ITelephony 或其它服务） |
|---|---|
| 5G NR 开关 | `setAllowedNetworkTypesForReason(subId, 0, mask\|0x80000)` |
| 首选网络类型 | `setPreferredNetworkType(subId, NETWORK_MODE_*)` |
| 默认数据卡切换 | `setDefaultDataSubId(subId)` |
| 其它私有服务 | 先用 `service list` 找服务名，再反射对应接口 |

---

## 五、调试建议

- 磁贴点击无反应：确认 Magisk 已给本 App root、`com.yg.qstile` 在超级用户列表里允许。
- 显示状态不对：`onStartListening` 里读回真实值的分支出错（`su` 没返回预期字符串）。
- 命令能跑但没效果：先 `su` shell 手工执行一遍同样命令，确认命令本身有效，再确认权限（uid0）。
- 换图标：把 `android.R.drawable.*` 换成自定义 `R.drawable.*`，并在 `res/` 放图。
