@echo off
chcp 65001 >nul
setlocal
title 灵厨 (LingChu) 一键 USB 装机与联调

set "ADB="
if defined ADB_PATH if exist "%ADB_PATH%" set "ADB=%ADB_PATH%"
if not defined ADB (
    for /f "delims=" %%P in ('where adb 2^>nul') do if not defined ADB set "ADB=%%P"
)
if not defined ADB if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not defined ADB if exist "D:\AndroidToolchain\sdk\platform-tools\adb.exe" set "ADB=D:\AndroidToolchain\sdk\platform-tools\adb.exe"

set "APK=%~dp0release\灵厨-v1.0.1.apk"
if not exist "%APK%" if exist "%~dp0release\LingChu-v1.0.1.apk" set "APK=%~dp0release\LingChu-v1.0.1.apk"

if not defined ADB (
    echo [错误] 未找到 adb.exe，请安装 Android SDK Platform-Tools 或配置环境变量 ADB_PATH / ANDROID_SDK_ROOT。
    pause
    exit /b 1
)

if not exist "%APK%" (
    echo [错误] 未找到安装包: %APK%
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

if not "%COUNT%"=="1" (
    echo [提示] 检测到多台在线设备，将默认操作最后识别到的设备: %SERIAL%
)

echo [2/4] 正在向设备 %SERIAL% 安装 灵厨-v1.0.1.apk ...
"%ADB%" -s "%SERIAL%" install -r "%APK%"
if errorlevel 1 (
    echo [提示] 覆盖安装若提示签名不一致，将先卸载旧测试版再全新安装...
    "%ADB%" -s "%SERIAL%" uninstall com.lingchu.aichef >nul 2>nul
    "%ADB%" -s "%SERIAL%" install "%APK%"
    if errorlevel 1 (
        echo [安装失败] 请确认手机开发者选项已开启「USB 安装」，并在手机弹窗点击允许安装。
        pause
        exit /b 1
    )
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
echo [完成] 已成功安装并启动「灵厨」v1.0.1！请确保同时双击运行 启动灵厨后端.bat。
pause
