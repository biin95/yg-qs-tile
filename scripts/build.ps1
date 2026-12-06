# 一键构建 yg-qs-tile（无资源 APK）
# 用法:
#   pwsh -File scripts\build.ps1 -Sdk "C:\Android\Sdk" -BuildTools "36.0.0" -Platform "android-29"
# 产物:
#   out\signed\app-signed.apk
param(
    [string]$Sdk        = $env:ANDROID_HOME,
    [string]$BuildTools = "36.0.0",
    [string]$Platform   = "android-29",
    [string]$OutDir     = ""
)

$ErrorActionPreference = "Stop"

if (-not $Sdk) { throw "未找到 Android SDK：请设置环境变量 ANDROID_HOME 或用 -Sdk 传入路径" }

$bt   = Join-Path $Sdk "build-tools\$BuildTools"
$jar  = Join-Path $Sdk "platforms\$Platform\android.jar"
$root = Split-Path -Parent $PSScriptRoot
if (-not $OutDir) { $OutDir = Join-Path $root "out\signed" }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

if (-not (Test-Path (Join-Path $bt "aapt.exe")))   { throw "找不到 aapt: $bt" }
if (-not (Test-Path $jar))                          { throw "找不到 android.jar: $jar" }

Write-Host "[1/6] aapt 生成无资源基础包"
$base    = Join-Path $OutDir "base.apk"
$manifest = Join-Path $root "app\AndroidManifest.xml"
& (Join-Path $bt "aapt.exe") package -f -M $manifest -I $jar -F $base

Write-Host "[2/6] javac 编译"
$cls = Join-Path $OutDir "classes"
New-Item -ItemType Directory -Force -Path $cls | Out-Null
$src = Get-ChildItem -Recurse (Join-Path $root "app\src") -Filter *.java | ForEach-Object { $_.FullName }
& javac -source 1.8 -target 1.8 -bootclasspath $jar -d $cls $src

Write-Host "[3/6] d8 生成 dex"
$dexDir = Join-Path $OutDir "dex"
New-Item -ItemType Directory -Force -Path $dexDir | Out-Null
$classFiles = Get-ChildItem -Recurse $cls -Filter *.class | ForEach-Object { $_.FullName }
& (Join-Path $bt "d8.bat") --lib $jar --min-api 24 --output $dexDir $classFiles

Write-Host "[4/6] 打入 dex"
Push-Location $dexDir
try { & (Join-Path $bt "aapt.exe") add $base "classes.dex" } finally { Pop-Location }

Write-Host "[5/6] zipalign"
$aligned = Join-Path $OutDir "app-aligned.apk"
& (Join-Path $bt "zipalign.exe") -f 4 $base $aligned

Write-Host "[6/6] apksigner 签名（debug keystore）"
$ks = Join-Path $env:USERPROFILE ".android\debug.keystore"
if (-not (Test-Path $ks)) {
    throw "缺少 debug keystore: $ks`n先执行:`nkeytool -genkeypair -keystore `"$ks`" -alias androiddebugkey -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname `"CN=Android Debug,O=Android,C=US`""
}
$final = Join-Path $OutDir "app-signed.apk"
& (Join-Path $bt "apksigner.bat") sign --ks $ks --ks-pass pass:android --key-pass pass:android --out $final $aligned

Write-Host ""
Write-Host "构建完成 -> $final"
