@echo off
chcp 65001 >nul
setlocal
title 灵厨 (LingChu) AI 后端服务 - 局域网鉴权模式 (0.0.0.0:18790)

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

for /f "usebackq delims=" %%T in (`".venv\Scripts\python.exe" -c "import pathlib, secrets; p = pathlib.Path('.lan_token'); t = p.read_text(encoding='utf-8').strip() if p.exists() else ''; t = t if len(t) >= 16 else secrets.token_urlsafe(18); p.write_text(t, encoding='utf-8'); print(t)"`) do set "AI_CHEF_LAN_TOKEN=%%T"

set "AI_CHEF_HOST=0.0.0.0"

echo ========================================================
echo   灵厨 (LingChu) AI 后端服务 [家庭局域网口令保护模式]
echo   模型: gpt-6.2-sol (reasoning: medium)
echo ========================================================
echo.
echo [1] 手机端后端地址请填以下任一局域网 IP（需安装 灵厨-v1.4.0-局域网联调版.apk）：
powershell -NoProfile -Command "Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.InterfaceAlias -notmatch 'Loopback|vEthernet' -and $_.IPAddress -notmatch '^169\.254\.' } | ForEach-Object { Write-Host ('    http://' + $_.IPAddress + ':18790  (' + $_.InterfaceAlias + ')') }"
echo.
echo [2] 手机端「局域网访问口令」请填入：
echo     %AI_CHEF_LAN_TOKEN%
echo ========================================================
echo.

".venv\Scripts\python.exe" -m uvicorn app.main:app --host 0.0.0.0 --port 18790 --no-access-log
pause
