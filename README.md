# 灵厨 (LingChu)

[![Release](https://img.shields.io/github/v/release/phhde2006/lingchu-ai-chef?label=Release)](https://github.com/phhde2006/lingchu-ai-chef/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2029%2B%20(Target%2035)-3DDC84)](android/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%2B%20Jetpack%20Compose-7F52FF)](android/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI%20%2B%20Python%203.12-009688)](backend/)

**灵厨 (LingChu)** 是一款基于 **Kotlin + Jetpack Compose (Material 3)** 与 **Python FastAPI** 双模架构的开源家庭厨房助手。

**main 开发版 1.5.0（versionCode 10）**。打开识材页，点选鸡蛋和西红柿，选择「现在就能做」，就可以离线跟做西红柿炒鸡蛋。首次使用无需登录或填写 API Key。

本次只更新源码，未发布安装包。[已有正式版本](https://github.com/phhde2006/lingchu-ai-chef/releases) · [更新日志](CHANGELOG.md) · [本次验证记录](docs/verification-1.5.md) · [项目交接](HANDOFF.md)

## 识材首页

<p>
  <img src="docs/images/home-1.5.png" width="31%" alt="开发版识材首页">
  <img src="docs/images/pantry-catalog.webp" width="31%" alt="分类搜索全部食材">
  <img src="docs/images/pantry-dark.webp" width="31%" alt="1.4 深色主题示例">
</p>

图库含 9 类 457 张 WebP 图片，支持中文、别名、拼音与首字母搜索。输入 `xhs` 可以找到西红柿。按 374 道菜中至少出现两次的食材原名统计，图库覆盖 258/263（98.10%）。未命中的名称仍可手动添加。此指标只衡量名称配图。

## 选择做什么

| 入口 | 适用场景 | 需要联网 |
|---|---|---|
| 现在就能做 | 在 36 道完整家常菜里选主料已齐的菜。没有符合条件的菜时，会明确提示是否改看补料方案 | 否 |
| 再买一样 | 仅显示还缺一种主料的本地菜。把缺料加入清单，买好勾选后一键回填 | 否 |
| AI 定制 | 结合 374 条检索参考和个人档案生成菜谱，支持单菜、补料、套餐、快手和轻食。接口失败时会提示并尝试本地菜 | 是 |

- 食材按本餐勾选的名称匹配，份量供备菜参考。食用油、盐等常备品默认已有，单列展示。菜谱卡显示已备主料数和需要的总数。调料不会抬高主料覆盖率。
- 单次推荐最多选择 40 项。主页可手动点选或搜索。拍照、相册识别会把压缩后的照片发往所选服务，识别结果可编辑。
- 切换厨房档案会重新检查过敏原和忌口。收藏冲突时会提示并阻止跟做。词表只能识别已收录的表达，请核对实际食材和标签。
- 跟做支持大字步骤、屏幕常亮、中文朗读和倒计时。退出页面可在荐菜页继续，系统结束应用后不保证响铃。作品展柜最多 60 件，可导出照片、菜谱、评分与心得组成的 ZIP，不含聊天内容。
- 主厨会按当前菜谱和步骤提供快捷问题。「独立新聊」会清除本轮菜谱上下文，历史可在会话列表查看。

## 安装与可选联网功能

从源码构建的预览版包名为 `com.lingchu.aichef.preview`，可与正式应用并存。已有的 1.4.0 下载文件可能叫 `-v1.4.0.apk`，可原名放入 `release/`。后续 1.5.0 正式包约定名为 `LingChu-v1.5.0.apk`，目前没有该版本的 Release。

### USB 连接电脑

1. 启动本机 FastAPI 后端，或双击 `启动灵厨后端.bat`。
2. 已装预览版时，连接已授权的 Android 设备，在终端执行 `adb reverse tcp:18790 tcp:18790`，在「口味与设置」中选择「本地后端」及「USB 默认」。
3. 需安装正式包时，将对应 APK 放入 `release/`，可先运行 `.\一键USB装机联调.bat --check-apk` 仅核对文件名。双击脚本后依次选择设备、覆盖安装、转发端口并启动正式应用。安装失败会停止，不自动卸载。

### 手机直连或其他网络

- 在「口味与设置」选择「API 直连」，输入 HTTPS 地址、密钥与模型名。可使用兼容 `/v1/responses` 或 `/v1/chat/completions` 的服务。「仅保存」不会发测试请求，「保存并验证模型」会发送简短请求，可能计费。
- 正式构建只允许 HTTPS 或本机回环。调试版在可信家庭网络可用 `启动灵厨后端-局域网模式.bat`，按终端提示输入地址与访问口令。明文 HTTP 仅限联调。
- 地址与凭据由 Android Keystore 加密为一份配置。地址变更后需重新填写对应密钥或口令。后端测试仅核对连通、授权与配置，实际请求成功后才显示模型已验证。

---

## 从源码构建与测试

### 环境要求
- **Android**：JDK 17、Android SDK 35（`platforms;android-35`、`build-tools;35.0.0`）
- **后端**：Python 3.12.x、[`uv`](https://docs.astral.sh/uv/)

### 1. Python FastAPI 后端 (`backend/`)

```powershell
cd backend
uv sync --frozen --python 3.12

# 可选，在 PowerShell 7 中成对配置。未提供时后端尝试读取本机 ~/.codex/config.toml
$env:AI_CHEF_BASE_URL = "https://api.openai.com/v1"
$env:AI_CHEF_API_KEY  = Read-Host "输入服务密钥" -MaskInput

# 运行离线契约、RAG 与安全回归测试
uv run --frozen pytest -q

# 如改动 Pydantic 模型，重新导出共享 API 契约并复核差异
uv run --frozen python export_contract.py

# 启动本地回环服务
uv run --frozen uvicorn app.main:app --host 127.0.0.1 --port 18790 --no-access-log
```

### 2. Android 客户端 (`android/`)

请保留仓库根目录的 `contracts/` 目录（两端共享规则文件与测试样例）。参考 [`android/local.properties.example`](android/local.properties.example) 配置 `sdk.dir`；构建 Release 包时需额外配置签名属性。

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
python scripts/build_howtocook_kb.py ..\HowToCook
```

---

检索库使用 [HowToCook 固定快照](https://github.com/Anduin2017/HowToCook/tree/d9766cbec47531dd500a3b4585a2d89115606c2e)。`home-recipes.json` 是单独整理的 36 张离线卡，步骤与用量独立维护。更换上游快照时需复核菜名和来源 ID。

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
