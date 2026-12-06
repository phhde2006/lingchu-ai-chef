# 灵厨 (LingChu) — AI 识材荐菜与分步跟做安卓应用

[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2029%2B%20(Target%2035)-3DDC84)](android/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%2B%20Jetpack%20Compose-7F52FF)](android/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI%20%2B%20Python%203.12-009688)](backend/)

**灵厨 (LingChu)** 是一款基于原生 **Kotlin + Jetpack Compose (Material 3)** 与 **Python FastAPI** 双模架构打造的厨房智能助手。拍下冰箱或案板上的食材，即可结合个人过敏原、忌口、辣度、健康目标与现有厨具，生成匹配度透明的家常美味菜谱，并提供大字分步计时跟做与 AI 主厨实时流式答疑。

针对 **OriginOS 6 / Android 16**（iQOO Z9 Turbo+ 等高刷直屏设备）已完成边到边状态栏避让、无存储权限系统选图与相机生命周期专项适配。

---

## 核心特性

1. **多模态食材识别 + 人工微调**
   - 按需调用 CameraX 拍照或 Android 系统级 `PickVisualMedia`（零存储权限读取相册）。
   - 双端支持全部 8 种 EXIF 旋转/镜像方向矫正与像素预算压缩，关闭相机即解绑释放并自动清理临时原图。
   - 支持手动增删改食材名称与分量，确保推荐前食材清单准确可控。
2. **个人口味与厨房档案（双端硬性安全防线）**
   - DataStore 单一事务原子更新过敏原（花生、海鲜、牛奶、鸡蛋、坚果、大豆、麸质、芝麻及自定义项）、个人忌口、辣度、偏好菜系、饮食目标（减脂/高蛋白/控糖）与现有厨具。
   - **程序化过敏原二次校验**：不盲信大模型文本输出，前后端均内置中英文词边界与衍生配料表（如花生酱、蚝油、虾皮、黄油、酱油小麦麸质等）硬过滤，命中即整道菜剔除。
3. **智能荐菜 & 大字跟做计时器**
   - 程序化核对现有库存重新计算真实匹配率，对缺料自动给出安全替代建议。
   - 全屏大字版分步跟做模式，采用 `SystemClock.elapsedRealtime()` 单调时钟防后台漂移倒计时，到点震动提醒。
4. **AI 主厨实时 SSE 流式问答**
   - `developer` 指令与 `user` 数据严格分层防提示词注入，自动携带当前正在做的菜谱、步骤与忌口档案快照，支持流式输出、中途停止与一键重试。
5. **双模连接与硬件级凭据加密**
   - **模式一：电脑本地 FastAPI 后端（默认推荐）**：API 密钥留在电脑端不进 APK；支持 USB `adb reverse` 回环零暴露连接，或家庭 Wi-Fi 局域网 `X-Chef-Token` 鉴权连接。
   - **模式二：手机自定义 API 直连**：支持配置任意兼容 OpenAI `/v1/responses` 协议的 `https://` 端点脱离电脑独立运行；手机端 API Key 与口令经 `AndroidKeyStore` (256-bit AES-GCM) 加密存放于 `noBackupFilesDir`，并关闭系统自动云备份。

---

## 仓库结构

```text
lingchu-ai-chef/
├── android/                     # 原生 Kotlin + Jetpack Compose 安卓客户端 (com.lingchu.aichef)
├── backend/                     # Python 3.12 + FastAPI 本地模型代理与安全过滤服务 (端口 18790)
├── contracts/                   # 前后端共享 API v1 JSON Schema 契约
├── docs/                        # 架构与协议细节说明 (docs/spec.md)
├── 启动灵厨后端.bat               # Windows 一键启动后端（127.0.0.1 本机安全回环模式）
├── 启动灵厨后端-局域网模式.bat     # Windows 一键启动后端（0.0.0.0 局域网自动口令保护模式）
└── 一键USB装机联调.bat            # 自动检测在线手机、安装 APK、配置 adb reverse 并拉起应用
```

---

## 快速体验（直接下载安装包）

前往仓库右侧 **[Releases](../../releases)** 页面下载编译好的安装包放入仓库根目录 `release/` 文件夹（或直接传到手机安装）：

- **`LingChu-v1.0.1.apk` / `灵厨-v1.0.1.apk`（推荐正式版）**：V3 签名构建，默认禁止公网与局域网明文 HTTP（仅放行 USB `127.0.0.1` 回环与 `https://`），安全性最高。
- **`LingChu-v1.0.1-lan.apk` / `灵厨-v1.0.1-局域网版.apk`（家庭 Wi-Fi 联调版）**：允许连接家庭私有局域网 `http://192.168.x.x:18790`（代码层仍拦截公网明文地址），配合局域网访问口令使用。

### 方式 A：USB 一键装机联调（零网络暴露）
1. 配置并启动后端（见下方「后端环境配置」），或双击运行 `启动灵厨后端.bat`。
2. 手机开启「开发者选项 → USB 调试 & USB 安装」，连接电脑并授权调试。
3. 双击 `一键USB装机联调.bat`（自动安装 `release\灵厨-v1.0.1.apk`、执行 `adb reverse tcp:18790 tcp:18790` 并启动应用）。

### 方式 B：家庭同 Wi-Fi 局域网联调
1. 双击运行 `启动灵厨后端-局域网模式.bat`，终端会输出电脑局域网 IP 与自动生成的 **局域网访问口令**。
2. 手机安装 `灵厨-v1.0.1-局域网版.apk`，在 App **「口味与设置」** 页填入 `http://<电脑局域网IP>:18790` 与口令，保存测试即可。

### 方式 C：手机独立 HTTPS API 直连
安装正式版 APK 后，在 **「口味与设置」** 页切换为 **「自定义 API 直连」**，填入兼容 `/v1/responses` 的 `https://` Base URL、API Key 与模型名即可独立使用。

---

## 从源码运行与构建

### 1. 启动与测试 Python 后端 (`backend/`)

环境要求：Python 3.12+ 与 [`uv`](https://docs.astral.sh/uv/)。

```powershell
cd backend
uv sync

# 配置上游 Responses API（成对设置环境变量；若本机已有 ~/.codex/config.toml 亦可自动读取）
$env:AI_CHEF_BASE_URL = "https://api.openai.com/v1"
$env:AI_CHEF_API_KEY  = "sk-your-api-key"

# 运行离线契约与安全单元测试
uv run pytest -v tests/test_contracts_and_safety.py

# 启动本地回环服务
uv run uvicorn app.main:app --host 127.0.0.1 --port 18790
```

### 2. 编译与测试 Android 客户端 (`android/`)

环境要求：JDK 17、Android SDK (`platforms;android-35`、`build-tools;35.0.0`)。

1. 参考 [`android/local.properties.example`](android/local.properties.example) 在 `android/` 下创建 `local.properties` 指定 `sdk.dir`（若构建 Release 包需同时提供签名证书配置）。
2. 执行单元测试与打包：

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
