# yg-qs-tile — 极轻量快速设置（QS）磁贴框架

用最少的代码把「系统级开关」做成 Android 通知栏磁贴：**不常驻、无前台服务、无后台唤醒、无广告**，点击即生效（约 0.5s 完成后台切换）。本仓库同时内置两个可用磁贴，并作为「再做一个开关」的通用模板。

| 磁贴 | 作用 | 实现层 |
|---|---|---|
| **5G 开关** | 开/关 5G NR（保留其它网络类型不变） | 特权层：`app_process` 反射 `ITelephony` |
| **极暗模式** | 开/关系统「极暗 / extra dim」 | Settings 层：`settings put secure` |

> 本仓库为**严格去敏后的通用版本**：不含任何设备私有数据（Magisk 授权数据库、真实 uid、IP、机型、磁贴备份等一律剔除）。可安全二次开发。

---

## 一、原理（两层架构）

整个项目就两种角色，任何新磁贴都是这两层的组合：

### A 层：`TileService`（纯 UI，运行在 App 进程内，无 root）
- 只声明磁贴、负责界面：
  - `onStartListening()`：磁贴出现在面板时回调 —— 读状态、刷新图标；
  - `onClick()`：点击回调 —— 切换状态。
- 由 SystemUI 按需 bind，**不常驻**。
- 这一层对每个磁贴几乎一样，换开关只改「读真实值 / 写新值」两处。

### B 层：特权执行（root），按目标分两队

| 目标类型 | 做法 | 适用 |
|---|---|---|
| Settings 键（Secure / Global / System） | `su -c "settings put <ns> <key> <val>"` | 极暗、深色、刷新率、ADB-WiFi、勿扰…… |
| 内部 Binder 服务方法（普通 settings 够不到） | `su -c "app_process … RootHelper"` 反射调系统服务 | 5G NR、首选网络类型、双卡数据切换…… |

**判断用哪层**：先 `su -c "settings get <ns> <key>"` 能读到 → 用 Settings 层（简单）；读不到 / 是私有服务方法 → 用 RootHelper 层。

`RootHelper` 的调用链（以 5G 为例）：
```
app_process(uid0, Magisk su)
  → android.os.ServiceManager.getService("phone")            // 拿到 IBinder
  → ITelephony$Stub.asInterface(binder)                      // 转成接口
  → getAllowedNetworkTypesForReason(subId, 0)               // 读当前掩码
  → setAllowedNetworkTypesForReason(subId, 0, cur | 0x80000) // 置/清 NR 位
```
`0x80000` 即 5G NR 的 allowed-network-type 位，`reason=0` 为 `ALLOWED_NETWORK_TYPES_REASON_USER`。此链在 Magisk 的 uid0 上下文里具备 `MODIFY_PHONE_STATE` 级权限。

详细说明见 [docs/原理.md](docs/原理.md)。

---

## 二、依赖

- **设备**：Android 12+（ColorOS / 氧OS / 类原生均可；ColorOS 的磁贴挂载方式见下文）
- **Root**：Magisk（本 App 必须被授予 root 才能执行 B 层）
- **构建**：Android SDK Build-Tools（`aapt` / `d8` / `zipalign` / `apksigner`）+ JDK 8+

---

## 三、构建

### 方式 1：一键脚本（Windows / PowerShell）
```powershell
# 前提：已安装 Android SDK，且设置了 ANDROID_HOME；或显式传 -Sdk
pwsh -File scripts\build.ps1 -Sdk "C:\Android\Sdk" -BuildTools "36.0.0" -Platform "android-29"
# 产物：out\signed\app-signed.apk
```
> 若本机没有 debug keystore，先执行一次：
> `keytool -genkeypair -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"`

### 方式 2：手工命令
```bash
SDK=/path/to/android-sdk; BT=$SDK/build-tools/36.0.0; JAR=$SDK/platforms/android-29/android.jar
mkdir -p out/classes out/dex
# 1) 无资源基础包
$BT/aapt package -f -M app/AndroidManifest.xml -I $JAR -F out/base.apk
# 2) 编译
javac -source 1.8 -target 1.8 -bootclasspath $JAR -d out/classes $(find app/src -name '*.java')
# 3) d8 生成 dex
$BT/d8 --lib $JAR --min-api 24 --output out/dex $(find out/classes -name '*.class')
# 4) 打入 dex
(cd out/dex && $BT/aapt add ../base.apk classes.dex)
# 5) 对齐 + 签名
$BT/zipalign -f 4 out/base.apk out/app-aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android --out out/app-signed.apk out/app-aligned.apk
```

---

## 四、安装与挂载磁贴

见 [scripts/install.md](scripts/install.md)，核心步骤：

1. `adb install -r out/signed/app-signed.apk`
2. 打开 Magisk，给「YG磁贴 / com.yg.qstile」授予超级用户权限（或在磁贴首次点击时允许弹窗）。
3. 挂磁贴到面板（ColorOS 官方持久化方式）：
   ```bash
   adb shell cmd statusbar set-tiles "wifi,bt,cell,custom(com.yg.qstile/.FiveGTile),custom(com.yg.qstile/.ExtraDimTile),..."
   ```
   > 注意：`settings put secure sysui_qs_tiles` 单独写在本机不一定持久；用 `cmd statusbar set-tiles` 才是权威入口。

---

## 五、新增一个系统设置磁贴

框架不用动，只要：写一个 `TileService` 子类 → manifest 加一项 → 重新打包安装 → 挂磁贴。完整模板与常见设置命令表见 [docs/新增磁贴-Cookbook.md](docs/新增磁贴-Cookbook.md)。

速览（Settings 层最小示例）：
```java
public class DarkModeTile extends TileService {
    private boolean on() {
        // su -c "cmd uimode night" 读取；或维护 SharedPreferences 记忆值
        return getSharedPreferences("qstile", MODE_PRIVATE).getBoolean("dark", false);
    }
    @Override public void onClick() {
        boolean t = !on();
        getSharedPreferences("qstile", MODE_PRIVATE).edit().putBoolean("dark", t).apply();
        Tile tile = getQsTile();
        tile.setState(t ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
        try {
            Runtime.getRuntime().exec(new String[]{ "su", "-c", "cmd uimode night " + (t ? "yes" : "no") });
        } catch (Throwable e) {}
    }
}
```
manifest 里加：
```xml
<service android:name=".DarkModeTile" android:exported="true" android:label="深色模式"
    android:icon="@android:drawable/sym_def_app_icon"
    android:permission="android.permission.BIND_QUICK_SETTINGS_TILE">
    <intent-filter><action android:name="android.service.quicksettings.action.QS_TILE"/></intent-filter>
    <meta-data android:name="android.service.quicksettings.TOGGLEABLE_TILE" android:value="true"/>
</service>
```
挂上：`adb shell cmd statusbar set-tiles "... ,custom(com.yg.qstile/.DarkModeTile), ..."`

---

## 六、去敏说明

本公开仓库在提交前做了**严格去敏**，以下内容均**未包含**：

- `magisk.db.bak`（Magisk 超级用户授权数据库，含本机所有 root 授权记录与签名信息）
- `backup_*_qs_tiles.txt` / `qsval.txt`（本机完整磁贴布局与第三方包名清单）
- 真实 uid（已改为占位描述）、真实设备 IP、真实机型 / 系统版本
- 构建中间产物 `out/`、已签名 APK

README 与文档中的设备信息均为示例（“ColorOS / Android 12+”）。源码本身为通用技术实现，无隐私。

---

## License

MIT License，见 [LICENSE](LICENSE)。
