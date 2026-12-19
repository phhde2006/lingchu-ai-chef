# 灵厨 (LingChu) — AI 识材荐菜与分步跟做安卓应用

[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2029%2B%20(Target%2035)-3DDC84)](android/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%2B%20Jetpack%20Compose-7F52FF)](android/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI%20%2B%20Python%203.12-009688)](backend/)

**灵厨 (LingChu)** 是一款基于原生 **Kotlin + Jetpack Compose (Material 3)** 与 **Python FastAPI** 双模架构打造的厨房智能助手。拍下冰箱或案板上的食材，即可结合个人过敏原、忌口、辣度、健康目标与现有厨具，生成匹配度透明的家常美味菜谱，并提供大字分步计时跟做与 AI 主厨实时流式答疑。

针对 **OriginOS 6 / Android 16**（iQOO Z9 Turbo+ 等高刷直屏设备）已完成边到边状态栏避让、无存储权限系统选图与相机生命周期专项适配。

---

## 识材首页

<p>
  <img src="docs/images/pantry-home.webp" width="31%" alt="识材首页，食材篮里有西红柿和土豆">
  <img src="docs/images/pantry-catalog.webp" width="31%" alt="按分类或名字搜索食材">
  <img src="docs/images/pantry-dark.webp" width="31%" alt="深色识材首页">
</p>

点选常用食材，或打开「全部食材」按分类浏览。食材名支持中文、别名、拼音和首字母。输入 `xhs` 后点西红柿的图片，就能把它和填写的份量一起放进食材篮。图库没有的食材也能用加号手动添加。

9 类共 457 张食材图保存在安装包里，图片约 5.3 MiB。浏览、搜索和按名称配图可离线使用。拍照识别与生成菜谱仍要连接已配置的服务。图片包括开放图库的写实 AI 图、公开实拍照片和项目补图，见[图片与字体来源](android/app/src/main/assets/licenses/Pantry-notices.md)。

运行 `python scripts/pantry_coverage.py` 可复核覆盖率。374 道内置菜谱里，至少出现两次的食材和常备调料原名共 259 个，256 个可配图。其余「肉」「新鲜绿叶」「调味料」保留原名和通用图标。这个比例只统计名称能否配图。

## 核心特性

1. **浅色、暗色与跟随系统**
   - 首次使用默认为浅色，已保存的主题沿用原设置。识材页使用固定操作栏，荐菜、主厨和设置页保留原有悬浮导航。
2. **多模态食材识别 + 人工微调**
   - 按需调用 CameraX 拍照或 Android 系统级 `PickVisualMedia`（零存储权限读取相册）。
   - 双端支持全部 8 种 EXIF 旋转/镜像方向矫正与像素预算压缩，关闭相机即解绑释放并自动清理临时原图。
   - 支持手动增删改食材名称与分量，确保推荐前食材清单准确可控。
3. **内置 374 道公开真实食谱库（离线 RAG）+ 补料解锁 + 爱吃口味画像**
   - 基于公共领域开源项目 [Anduin2017/HowToCook](https://github.com/Anduin2017/HowToCook)（Unlicense）离线结构化构建 374 道精准量化家常食谱，端侧零依赖与后端双端离线 RAG 检索，直连 API 与本地后端均自动生效。
   - **补料解锁模式**：用现有食材 + 仅需补买 1~2 样主配菜，解锁全新菜式并高亮提示需补买的食材，支持一键加入买菜清单。
   - **「爱吃」栏目与口味偏好画像**：收藏与手动记下的爱吃菜品自动汇总出口味与做法画像，以约 30% 部分权重辅助推荐（不淹没食材匹配，支持随时开关）。
4. **餐桌组合、真实火候耗时、常备调料归类与手动移除不喜欢**
   - 支持「随心单菜 / 补料解锁 / 一荤一素 / 两菜一汤 / 一人快手 / 减脂轻食」6 种组合模式，支持多选拼成「今日餐桌组合」汇总耗时与缺料；支持「换一批菜谱」自动避重，也可点击卡片右上角 `×` 手动移除不喜欢的菜并自动加入排重。
   - 食用油、盐、糖、生抽、醋、干辣椒、花椒等厨房常备基础油盐干调料默认视为已拥有，自动归入所需用料而不再误报缺料。
   - 每道菜与每一步均明确标注家用灶具火候（如小火/中火/中大火/猛火快炒）与真实烹饪耗时，跟做大字防息屏页支持中文 TTS 自动朗读、单调时钟倒计时、`-15s / +15s / +30s` 临场微调与到点震动三连闹钟提示音。
5. **个人口味与厨房档案（双端硬性安全防线）**
   - DataStore 单一事务原子更新过敏原（花生、海鲜、牛奶、鸡蛋、坚果、大豆、麸质、芝麻及自定义项）、个人忌口、辣度、偏好菜系、饮食目标与现有厨具。
   - **程序化过敏原全链路拦截**：前后端统一 NFKC 规范化与衍生配料词表（含花生油、蚝油/耗油异写、酪蛋白、黄油、麸质等），覆盖 RAG 预过滤、荐菜结果、餐桌组合与跟做入口，命中即硬性拦截。
6. **作品展柜、全局买菜清单与按菜隔离的 AI 主厨多会话**
   - 做完菜可拍照打卡评分存入作品展柜，并自动关联该道菜的 AI 主厨对话记录；全局悬浮买菜清单抽屉支持一键合并缺料、勾选划掉与一键复制分享。
   - AI 主厨实时 SSE 流式问答支持按菜品自动分会话隔离、流式输出、中途停止与一键重试。
7. **双模连接、API 直连极速模式与硬件级凭据加密**
   - **模式一：电脑本地 FastAPI 后端**：API 密钥留在电脑端不进 APK；支持 USB `adb reverse` 回环零暴露连接，或家庭 Wi-Fi 局域网 `X-Chef-Token` 鉴权连接。
   - **模式二：手机独立 HTTPS API 直连**：自动兼容 `/v1/responses` 与 `/v1/chat/completions` 双协议并持久化探测结果消除冷启动回退延迟；内置「极速模式（low）/ 深度思考（medium）」切换开关；手机端 API Key 与口令经 `AndroidKeyStore` (256-bit AES-GCM + AtomicFile) 加密存放于 `noBackupFilesDir`。

---

## 仓库结构

```text
lingchu-ai-chef/
├── android/                     # 原生 Kotlin + Jetpack Compose 安卓客户端 (com.lingchu.aichef)
├── backend/                     # Python 3.12 + FastAPI 本地模型代理、RAG 与安全过滤服务 (端口 18790)
├── contracts/                   # 前后端共享 API v1 JSON Schema 契约
├── scripts/                     # 食谱库构建及食材图库覆盖率检查
├── docs/                        # 架构与协议细节说明 (docs/spec.md)
├── 启动灵厨后端.bat               # Windows 一键启动后端（127.0.0.1 本机安全回环模式）
├── 启动灵厨后端-局域网模式.bat     # Windows 一键启动后端（0.0.0.0 局域网自动口令保护模式）
└── 一键USB装机联调.bat            # 自动检测在线手机、安装 APK、配置 adb reverse 并拉起应用
```

---

## v1.4.0 源码与预览包

在 Android Studio 中打开仓库的 `android/` 目录，保留同级的 `contracts/`。两端都读取 `contracts/food/lingchu-rules.json`，后端部署时也要带上这个目录。测试用的双端样例在 `contracts/fixtures/`。

- 预览版可在 `android/` 执行 `.\gradlew.bat -Ppreview=true assembleDebug` 构建。安装包位于 `app/build/outputs/apk/debug/app-debug.apk`，包名 `com.lingchu.aichef.preview`，可和正式版共存，数据独立。
- 食材篮超过 40 种时可勾选本餐食材。生成结果会核对已有食材、缺料、排重和补料数量。按名称核对，暂不换算库存重量。
- 收藏、组合、从菜谱添加缺料和跟做共用档案检查。主厨问答有饮食限制时按句检查。词表只能识别已收录的写法，仍需自行核对实际配料。
- 食谱数据取自 HowToCook 提交 `d9766cbec47531dd500a3b4585a2d89115606c2e`。可在仓库根目录执行 `python scripts/build_howtocook_kb.py <HowToCook目录>` 重新生成。
- USB 脚本用于已签名的同包名正式版，需将其放在 `release/灵厨-v1.4.0.apk`。多台设备时需选择序列号，安装失败后保留旧应用。预览版请直接安装。

## 历史安装包（v1.3.1）

旧版本可在 **[Releases](../../releases)** 页面查看，以下为旧版安装包说明。本次源码更新未发布新的 Release。

- **`灵厨-v1.3.1.apk`（推荐正式版）**：V3 签名构建，默认禁止公网与局域网明文 HTTP（仅放行 USB `127.0.0.1` 回环与 `https://`），安全性最高。
- **`灵厨-v1.3.1-局域网联调版.apk`（家庭 Wi-Fi 联调版）**：允许连接家庭私有局域网 `http://192.168.x.x:18790`（代码层仍拦截公网明文地址），配合局域网访问口令使用。

### 方式 A：USB 一键装机联调（零网络暴露）
1. 配置并启动后端（见下方「后端环境配置」），或双击运行 `启动灵厨后端.bat`。
2. 手机开启「开发者选项 → USB 调试 & USB 安装」，连接电脑并授权调试。
3. 准备好上述 v1.4.0 正式包后双击 `一键USB装机联调.bat`（执行覆盖安装、 `adb reverse tcp:18790 tcp:18790` 并启动应用）。

### 方式 B：家庭同 Wi-Fi 局域网联调
1. 双击运行 `启动灵厨后端-局域网模式.bat`，终端会输出电脑局域网 IP 与自动生成的 **局域网访问口令**。
2. 手机安装 `灵厨-v1.3.1-局域网联调版.apk`，在 App **「口味与设置」** 页填入 `http://<电脑局域网IP>:18790` 与口令，保存测试即可。

### 方式 C：手机独立 HTTPS API 直连
安装正式版 APK 后，在 **「口味与设置」** 页切换为 **「自定义 API 直连」**，填入兼容 `/v1/responses` 或 `/v1/chat/completions` 的 `https://` Base URL、API Key 与模型名（默认启用「极速模式」），保存测活即可独立使用。

---

## 从源码运行与构建

### 1. 启动与测试 Python 后端 (`backend/`)

环境要求：Python 3.12.x 与 [`uv`](https://docs.astral.sh/uv/)。

```powershell
cd backend
uv sync

# 配置上游 Responses API（成对设置环境变量；若本机已有 ~/.codex/config.toml 亦可自动读取）
$env:AI_CHEF_BASE_URL = "https://api.openai.com/v1"
$env:AI_CHEF_API_KEY  = "sk-your-api-key"

# 运行离线契约与安全单元测试
uv run pytest -v
# 如果改动接口模型，重新生成契约并检查差异
uv run python export_contract.py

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

## 致谢与开源协议

- 离线食谱知识库（374 道结构化食谱）构建自公共领域项目 [Anduin2017/HowToCook](https://github.com/Anduin2017/HowToCook)（Unlicense）。
- 本项目基于 [MIT License](LICENSE) 开源。
