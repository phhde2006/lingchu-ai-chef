# 灵厨 (LingChu)

[![Release](https://img.shields.io/github/v/release/phhde2006/lingchu-ai-chef?label=Release)](https://github.com/phhde2006/lingchu-ai-chef/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2029%2B%20(Target%2035)-3DDC84)](android/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%2B%20Jetpack%20Compose-7F52FF)](android/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI%20%2B%20Python%203.12-009688)](backend/)

**灵厨 (LingChu)** 是一款基于 **Kotlin + Jetpack Compose (Material 3)** 与 **Python FastAPI** 双模架构的开源家庭厨房助手。

点选或拍下现有食材，结合个人过敏原、忌口、辣度、健康目标与现有厨具，即可从 374 道离线食谱参考中生成匹配度透明的家常菜谱，并进入大字防息屏分步跟做与 AI 主厨实时答疑。

> 更新记录见 [CHANGELOG.md](CHANGELOG.md) · 安装包请前往 [Releases](https://github.com/phhde2006/lingchu-ai-chef/releases) 下载

---

## 界面预览

<p>
  <img src="docs/images/pantry-home.webp" width="31%" alt="浅色识材首页">
  <img src="docs/images/pantry-catalog.webp" width="31%" alt="分类搜索全部食材">
  <img src="docs/images/pantry-dark.webp" width="31%" alt="深色识材首页">
</p>

- **离线食材图库**：内置 9 类共 **457 张** WebP 食材图（约 5.3 MiB），支持中文名、别名、拼音与首字母检索（如输入 `xhs` 即可选择西红柿）。常用食材原名覆盖率达 **256 / 259（98.84%）**，未收录食材支持手动添加并保留原名。
- **浅色 / 暗色 / 跟随系统**：默认浅色纸感识材首页，保留固定操作栏；荐菜、主厨、设置页支持深浅双色切换。

---

## 核心功能

| 模块 | 主要能力 |
| :--- | :--- |
| **识材与食材篮** | CameraX 拍照与系统零权限选图（EXIF 方向矫正与像素压缩）；457 张离线图库点选/搜索；超过 40 项时支持勾选本餐参与食材，80+ 项持久化不丢失。 |
| **离线 RAG 荐菜** | 内置基于 HowToCook 构建的 **374 道**结构化食谱（双端本地检索）；支持「随心单菜 / 补料解锁 / 一荤一素 / 两菜一汤 / 一人快手 / 减脂轻食」6 种搭配模式。 |
| **补料解锁 & 排重** | 「补料解锁」只推荐额外缺 1~2 样主配菜的新菜，高亮缺料并支持一键加入买菜清单；支持「换一批」与卡片手动移除排重；常备油盐调料默认已有。 |
| **爱吃与口味画像** | 「爱吃」栏目合并收藏与手动记菜，自动归纳口味/做法偏好，以约 30% 部分权重辅助推荐（可随时开关）。 |
| **安全档案硬拦截** | 过敏原与忌口规则统一收敛至共享文件 `contracts/food/lingchu-rules.json`，双端复用同一套规范化与衍生词拦截；收藏、餐桌组合、加买菜清单与跟做共用档案检查。 |
| **大字跟做与展柜** | 明确火候与真实耗时、中文 TTS 朗读、毫秒级精度单调时钟倒计时与微调、到点震动提示音；出锅拍照打卡存入作品展柜，并支持按菜隔离的 AI 主厨 SSE 流式问答。 |
| **双模连接与加密** | 支持 **电脑本地 FastAPI 后端**（USB `adb reverse` 或局域网口令）与 **手机独立 HTTPS API 直连**（自动兼容 `/v1/responses` 与 `/v1/chat/completions` 并持久化探测结果，含极速/深度切换）；端侧密钥由 Android Keystore AES-GCM 加密存储。 |

> **安全提示**：内置词表仅能识别已收录写法，不能替代人工核对实际配料；有严重过敏风险时请务必以实物标签为准。

---

## 下载与快速上手

前往 **[Releases](https://github.com/phhde2006/lingchu-ai-chef/releases)** 下载最新正式版安装包 **`灵厨-v1.4.0.apk`**（V3 正式签名，默认禁止明文 HTTP，仅放行本机 `127.0.0.1` 回环与 `https://`）。

### 方式 1：手机独立 HTTPS API 直连（免电脑）
1. 安装 `灵厨-v1.4.0.apk`。
2. 打开 App → **「设置」** → 选择 **「自定义 API 直连」**。
3. 填入兼容 `/v1/responses` 或 `/v1/chat/completions` 的 `https://` Base URL、API Key 与模型名，保存并测试连通性即可使用。

### 方式 2：USB 连接电脑本地后端（零网络暴露）
1. 启动电脑端后端（见下方源码运行，或双击 `启动灵厨后端.bat`）。
2. 手机开启 USB 调试并连接电脑，将正式安装包放入 `release/灵厨-v1.4.0.apk`。
3. 双击 `一键USB装机联调.bat` 完成覆盖安装、`adb reverse tcp:18790 tcp:18790` 并拉起应用（多设备时按提示选择序列号，失败保留旧应用）。

### 方式 3：家庭同 Wi-Fi 局域网联调
1. 双击 `启动灵厨后端-局域网模式.bat`，记录终端显示的电脑局域网 IP 与自动生成的访问口令。
2. 如需使用局域网明文 HTTP，请从源码按调试/局域网模式配置或使用历史局域网联调包；在 App **「设置」** 中填入地址与口令测试连接。

> 若想与正式版并存体验开发版，可在 `android/` 执行 `.\gradlew.bat -Ppreview=true assembleDebug` 构建包名为 `com.lingchu.aichef.preview` 的独立预览包。

---

## 从源码构建与测试

### 环境要求
- **Android**：JDK 17、Android SDK 35（`platforms;android-35`、`build-tools;35.0.0`）
- **后端**：Python 3.12+、[`uv`](https://docs.astral.sh/uv/)

### 1. Python FastAPI 后端 (`backend/`)

```powershell
cd backend
uv sync --frozen

# 可选：配置上游模型 API（成对设置；亦支持读取本机 ~/.codex/config.toml）
$env:AI_CHEF_BASE_URL = "https://api.openai.com/v1"
$env:AI_CHEF_API_KEY  = "sk-your-api-key"

# 运行离线契约、RAG 与安全回归测试
uv run --frozen pytest -q

# 如改动 Pydantic 模型，重新导出共享 API 契约并复核差异
uv run --frozen python export_contract.py

# 启动本地回环服务
uv run --frozen uvicorn app.main:app --host 127.0.0.1 --port 18790 --no-access-log
```

### 2. Android 客户端 (`android/`)

请保留仓库同级的 `contracts/` 目录（两端共享规则文件与测试样例）。参考 [`android/local.properties.example`](android/local.properties.example) 配置 `sdk.dir`；构建 Release 包时需额外配置签名属性。

```powershell
cd android
# 单元测试 + Debug 预览包 + Lint 检查
.\gradlew.bat -Ppreview=true testDebugUnitTest assembleDebug lintDebug
```

### 3. 数据与覆盖率维护

```powershell
# 核对离线食材图库对内置食谱常用原名的覆盖率（支持 --csv 导出）
python scripts/pantry_coverage.py

# 从 HowToCook 源码目录重新生成双端离线食谱库
python scripts/build_howtocook_kb.py <HowToCook目录>
```

---

## 仓库结构

```text
lingchu-ai-chef/
├── android/                     # Kotlin + Jetpack Compose 安卓客户端 (com.lingchu.aichef)
│   ├── app/src/main/assets/     # 离线食谱库、457 张食材图 (pantry/) 与素材许可说明
│   └── app/src/main/resources/  # 食材索引表 pantry.tsv
├── backend/                     # FastAPI 代理、RAG、安全过滤与接口导出 (端口 18790)
├── contracts/                   # 前后端共享 API Schema、规则词表与测试样例
├── scripts/                     # HowToCook 食谱构建与食材图库覆盖率检查脚本
├── docs/                        # 界面截图与技术说明
├── CHANGELOG.md                 # 版本更新日志
├── 启动灵厨后端.bat               # Windows 本机回环启动脚本 (127.0.0.1)
├── 启动灵厨后端-局域网模式.bat     # Windows 局域网启动脚本 (自动口令保护)
└── 一键USB装机联调.bat            # USB 覆盖安装、端口映射与拉起脚本
```

---

## 致谢与开源协议

- 离线食谱知识库（374 道结构化食谱）构建自公共领域项目 [Anduin2017/HowToCook](https://github.com/Anduin2017/HowToCook)（Unlicense）。
- 食材配图与中文字体来源详见 [图片与字体来源说明](android/app/src/main/assets/licenses/Pantry-notices.md)（包含 Ingredient Atlas CC0、Wikimedia Commons 实拍图及 Noto Serif SC OFL）。
- 本项目基于 [MIT License](LICENSE) 开源。
