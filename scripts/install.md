# 安装与挂载磁贴

## 1. 安装 APK
```bash
adb install -r out/signed/app-signed.apk
```

## 2. 授予 root
- 打开 **Magisk → 超级用户**，找到 **YG磁贴（com.yg.qstile）**，打开允许；或
- 直接下拉面板点一下磁贴，Magisk 弹超级用户请求时点「允许」（建议勾选「记住」）。

> 需非交互执行时，也可把本 App 的 uid 加入 Magisk 的允许列表（`/data/adb/magisk.db` 的 `policies` 表，`policy=2` 表示允许）。

## 3. 挂磁贴到通知栏

ColorOS 的权威持久化入口是 `cmd statusbar set-tiles`（整体覆盖，务必带上原有全部磁贴）。

先备份原列表：
```bash
adb shell settings get secure sysui_qs_tiles
adb shell settings get secure oplus_sysui_qs_tiles
```

再一次性写入（把 `...` 替换成你原来的磁贴，中间插入两个 custom 项）：
```bash
adb shell cmd statusbar set-tiles "wifi,bt,cell,custom(com.yg.qstile/.FiveGTile),custom(com.yg.qstile/.ExtraDimTile),location,dnd,nfc,rotation,darkmode,screenrecord,hotspot,airplane"
```

> 注意：
> - 磁贴组件写法是 **裸组件名** `com.yg.qstile/.FiveGTile`，不要加 `custom(...)` 以外的引号层级错误。
> - 只 `settings put secure sysui_qs_tiles` 在部分机型重启后会回退，`cmd statusbar set-tiles` 才是持久入口。

## 4. 验证
下拉通知栏，应看到「5G开关」「极暗模式」。点一下应切换并变蓝/变灰。可用下面的方式快速验证点按：
```bash
adb shell cmd statusbar click-tile com.yg.qstile/.FiveGTile
adb shell cmd statusbar click-tile com.yg.qstile/.ExtraDimTile
```

## 5. 回滚
```bash
# 恢复磁贴列表为备份内容
adb shell cmd statusbar set-tiles "<第 3 步备份的原始列表>"
# 卸载 App
adb shell pm uninstall com.yg.qstile
```
