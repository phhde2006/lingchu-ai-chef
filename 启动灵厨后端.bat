@echo off
chcp 65001 >nul
setlocal
title 灵厨 (LingChu) AI 后端服务 - 本机安全模式 (127.0.0.1:18790)

echo ========================================================
echo   灵厨 (LingChu) AI 后端服务 [USB 本机回环安全模式]
echo   模型: gpt-6.2-sol (reasoning: medium)
echo   监听地址: 127.0.0.1:18790 (仅限本机与 USB adb reverse 访问)
echo   提示: 如需家庭 Wi-Fi 局域网访问，请运行 启动灵厨后端-局域网模式.bat
echo ========================================================
echo.

cd /d "%~dp0backend"
if errorlevel 1 (
    echo [错误] 无法切换到 backend 目录。
    pause
    exit /b 1
)

if not exist ".venv\Scripts\python.exe" (
    echo [错误] 未找到 backend\.venv\Scripts\python.exe，请先在 backend 目录运行 uv sync。
    pause
    exit /b 1
)

set "AI_CHEF_HOST=127.0.0.1"
".venv\Scripts\python.exe" -m uvicorn app.main:app --host 127.0.0.1 --port 18790 --no-access-log
pause
