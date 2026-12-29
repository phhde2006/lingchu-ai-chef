@echo off
chcp 65001 >nul
setlocal
title 灵厨 (LingChu) 一键 USB 装机与联调

set "APK="
for %%F in ("LingChu-v1.5.2.apk" "LingChu-v1.5.1.apk" "LingChu-v1.5.0.apk" "灵厨-v1.5.0.apk" "-v1.5.0.apk" "LingChu-v1.4.0.apk" "灵厨-v1.4.0.apk" "-v1.4.0.apk") do (
    if not defined APK if exist "%~dp0release\%%~F" set "APK=%~dp0release\%%~F"
)
if not defined APK (
    echo [错误] 请将 LingChu-v1.5.2.apk 放在脚本旁的 release 目录。兼容 v1.5.1、v1.5.0 与 v1.4.0 原名 -v1.4.0.apk。
    if /i not "%~1"=="--check-apk" pause
    exit /b 1
)
echo [安装包] "%APK%"
if /i "%~1"=="--check-apk" exit /b 0

set "ADB="
if defined ADB_PATH if exist "%ADB_PATH%" set "ADB=%ADB_PATH%"
if not defined ADB (
    for /f "delims=" %%P in ('where adb 2^>nul') do if not defined ADB set "ADB=%%P"
)
if not defined ADB if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"

if not defined ADB (
    echo [错误] 未找到 adb.exe，请安装 Android SDK Platform-Tools 或配置环境变量 ADB_PATH / ANDROID_SDK_ROOT。
    pause
    exit /b 1
)

echo [1/4] 正在检测在线 Android 设备...
"%ADB%" devices -l
echo.

set "SERIAL="
set "COUNT=0"
for /f "skip=1 tokens=1,2" %%A in ('"%ADB%" devices') do (
    if "%%B"=="device" (
        set "SERIAL=%%A"
        set /a COUNT+=1
    )
)

if "%COUNT%"=="0" (
    echo [未检测到已授权的手机] 请按以下步骤开启 iQOO Z9 Turbo+ OriginOS 6 调试模式：
    echo   1. 手机打开「设置」→「系统管理与升级」→「关于手机」→「版本信息」
    echo   2. 连续点击「版本号」7 次开启开发者模式
    echo   3. 返回「系统管理与升级」→「开发者选项」，开启「USB 调试」与「USB 安装」
    echo   4. 插上数据线（传输文件模式），并在手机弹窗点击「允许 USB 调试」
    echo.
    pause
    exit /b 1
)

if "%COUNT%"=="1" goto install
echo [提示] 有多台设备在线，请输入上面列出的目标设备序列号。
set "SERIAL="
set /p "SERIAL=目标序列号（直接回车退出）: "
if not defined SERIAL goto cancelled
setlocal EnableDelayedExpansion
for /f "skip=1 tokens=1,2" %%A in ('"%ADB%" devices') do (
    if "%%B"=="device" if "%%A"=="!SERIAL!" goto install
)
:cancelled
echo [取消] 未选择有效设备。
exit /b 1

:install
echo [2/4] 正在向设备 %SERIAL% 安装 "%APK%" ...
"%ADB%" -s "%SERIAL%" install -r "%APK%"
if errorlevel 1 (
    echo [安装失败] 已停止，不会卸载旧应用。请检查上方错误、剩余空间、USB 授权和应用签名。
    pause
    exit /b 1
)

echo [3/4] 正在建立 USB 端口转发 (手机 127.0.0.1:18790 → 电脑 127.0.0.1:18790) ...
"%ADB%" -s "%SERIAL%" reverse tcp:18790 tcp:18790
if errorlevel 1 (
    echo [错误] adb reverse 端口转发失败，请检查 USB 数据线连接状态。
    pause
    exit /b 1
)

echo [4/4] 正在手机上启动「灵厨」App...
"%ADB%" -s "%SERIAL%" shell am start -n com.lingchu.aichef/.MainActivity
if errorlevel 1 (
    echo [错误] 启动应用失败，请手动在手机桌面点击「灵厨」图标打开。
    pause
    exit /b 1
)

echo.
echo [完成] 已成功安装并启动「灵厨」！离线菜谱无需配置。使用 USB 后端时请运行 启动灵厨后端.bat。
pause
