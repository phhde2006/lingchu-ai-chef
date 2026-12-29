# 灵厨 (LingChu)

[![Release](https://img.shields.io/github/v/release/phhde2006/lingchu-ai-chef?label=Release)](https://github.com/phhde2006/lingchu-ai-chef/releases)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-orange.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-API%2029%2B%20(Target%2035)-3DDC84)](android/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21%20%2B%20Jetpack%20Compose-7F52FF)](android/)
[![Backend](https://img.shields.io/badge/Backend-FastAPI%20%2B%20Python%203.12-009688)](backend/)

**灵厨 (LingChu)** 是一款基于 **Kotlin + Jetpack Compose (Material 3)** 与 **Python FastAPI** 双模架构的家庭厨房助手。

**[下载灵厨 v1.5.2 正式版](https://github.com/phhde2006/lingchu-ai-chef/releases/download/v1.5.2/LingChu-v1.5.2.apk)（versionCode 12）**。打开识材页，点选鸡蛋和西红柿，点击「看看能做什么」或底栏「做菜」，就能离线选择西红柿鸡蛋汤、西红柿炒鸡蛋等做法。首次使用无需登录或填写 API Key。

> **v1.5.2 更新**　食材页和底栏「做菜」使用相同的离线推荐。分享导入后继续编辑不再覆盖整篮，买菜勾选不跳行，跟做中断后能从原步骤继续。限时内没有合适做法时，可查看多留几分钟的备选。详见[更新记录](CHANGELOG.md)和[本版验收](HANDOFF.md)。

> **v1.5.1 更新**：家庭日用体验重构（统一暖米纸青绿/松绿主题、四栏贴底导航「食材 / 做菜 / 买菜 / 我的」、22sp 灶台专注步与后台通知倒计时）、前端字体补全至 4,035 字防缺字、跟做每步语音改为「按一下朗读、再按一下停止」、AI 定制新增「要求或限制」输入框。每个版本的安装包都在 [Releases](https://github.com/phhde2006/lingchu-ai-chef/releases) 页面下载。

[最新交接与验证](HANDOFF.md) · [项目背景](PROJECT_CONTEXT.md) · [任务清单](TODO.md) · [合并时验证](docs/verification-1.5-local.md) · [已有正式版本](https://github.com/phhde2006/lingchu-ai-chef/releases) · [更新日志](CHANGELOG.md) · [原开发版验证](docs/verification-1.5.md)

## 快速试用

在食材篮里放入鸡蛋和西红柿即可试用「挑今晚用」。跟做时第一次启动计时会在 Android 13 及以上申请通知权限。若系统提示后台提醒可能延迟，可点「允许准时提醒」进入系统设置。拒绝通知后请留在跟做页看倒数。

- 在桌面小组件列表找到「灵厨买菜清单」，点选未买食材即可标为已买，点标题打开完整清单。
- 从其他应用分享纯文本配料，用逗号、顿号或换行分开。灵厨在本机从前 4096 个字符中识别最多 100 项已知食材，原文不发送给模型。核对勾选项后选择「放入食材篮」或「加入买菜清单」，取消不会写入。
- 离线推荐仍优先看主料匹配。原有排序条件相同时，早、午、晚会优先显示适合该时段的家常做法。

以上功能自 v1.5.1 起提供。可查看[模拟器验证记录与真机待验项](docs/verification-2026-12-24-emulator.md)和[最新自动回归结果](https://github.com/phhde2006/lingchu-ai-chef/actions/workflows/checks.yml)。

## 识材首页

<p>
  <img src="docs/images/home-1.5.png" width="31%" alt="合并前的开发版识材首页">
  <img src="docs/images/pantry-catalog.webp" width="31%" alt="分类搜索全部食材">
  <img src="docs/images/pantry-dark.webp" width="31%" alt="1.4 深色主题示例">
</p>

首页默认显示 10 个常用食材。点「全部食材」可浏览 9 类 897 张离线图片。如果仍有搜索词，先点输入框右侧的清除按钮，再选「全部」。上方截图来自合并前版本，当前录入只需食材名。

输入汉字、拼音或首字母即可搜索。`tu` 只列土豆、兔肉、吐司、土豆淀粉。`xhs` 和 `fanqie` 都能找到西红柿。610 条检索记录中，至少出现两次的食材原名共 324 个，其中 318 个有配图（98.15%）。未命中的名称仍可手动添加。这项统计仅衡量名称配图。

## 选择做什么

| 入口 | 适用场景 | 需要联网 |
|---|---|---|
| 搜菜 | 在「做菜 → 本餐」输入「香辣」、菜名、主料、做法或拼音。空篮也能查，开启 AI 补充并点搜索后自动提名和补全，已有同款直接跟做 | 本地无需，AI 补充需要 |
| 推荐菜品 | 从 272 道本地跟做菜里找至少命中一种主料的菜，按主料匹配度排序。缺料列在菜名下，点开可看全 | 否 |
| AI 定制 | 先选单菜、套餐、快手或轻食，再点「开始定制」。结合 610 条检索参考和厨房档案生成，连接失败时回到本地推荐 | 生成时需要 |

- 点选食材即可，无需填写克数或人数。主料匹配度按已选种数占所需种数的比例计算。缺几种都可查看，可手动将缺料加入买菜清单，空篮搜菜也能添加所需主料。葱姜蒜作调味时单列，是否勾选都不影响得分。推荐卡和跟做页提供人数与用量参考。
- 单次推荐最多选择 40 项。主页可手动点选或搜索。拍照、相册识别会把压缩后的照片发往所选服务，识别结果可编辑。
- 切换厨房档案会重新检查过敏原和忌口。收藏冲突时会提示并阻止跟做。词表只能识别已收录的表达，请核对实际食材和标签。
- 家常菜和 AI 菜谱共用跟做页。每一步都能计时。有明确时长时点「开始计时」，多段、区间或没有预设时点「设置计时」，可用快捷时长或输入分、秒。计时可暂停、继续、微调和重置。到点请按步骤贴士检查实际状态。
- 跟做支持大字步骤、屏幕常亮、中文朗读和倒计时。退出页面可从食材页或做菜页继续最近的步骤，即使未启动计时也可续做，系统结束应用后不保证响铃。作品展柜最多 60 件，可导出照片、菜谱、评分与心得组成的 ZIP，不含聊天内容。
- 主厨会按当前菜谱和步骤提供快捷问题。「独立新聊」会清除本轮菜谱上下文，历史可在会话列表查看。

## 安装与可选联网功能

预览版和正式版的桌面名称均为「灵厨」，两者的设置与密钥分别保存。从源码构建的预览版包名为 `com.lingchu.aichef.preview`，可与正式应用并存。正式版包名为 `com.lingchu.aichef`。在 Android 10 及以上设备，已安装 1.4.0 及以上正式版的用户可直接安装 [LingChu-v1.5.2.apk](https://github.com/phhde2006/lingchu-ai-chef/releases/download/v1.5.2/LingChu-v1.5.2.apk) 覆盖升级，保留应用数据。使用自建后端时，请同步更新至同版本以启用搜菜补全和新的计时规则。

### USB 连接电脑

1. 启动本机 FastAPI 后端，或双击 `启动灵厨后端.bat`。
2. 已装预览版时，连接已授权的 Android 设备，在终端执行 `adb reverse tcp:18790 tcp:18790`，在「口味与设置」中选择「本地后端」及「USB 默认」。
3. 需安装正式包时，将对应 APK 放入 `release/`，可先运行 `.\一键USB装机联调.bat --check-apk` 仅核对文件名。双击脚本后依次选择设备、覆盖安装、转发端口并启动正式应用。安装失败会停止，不自动卸载。

### 手机直连或其他网络

- 在「口味与设置」选择「API 直连」，输入 HTTPS 地址、密钥与模型名。基础地址按协议补全，裸域名默认补 `/v1`。若服务商给了以 `/responses` 或 `/chat/completions` 结尾的完整地址，直接粘贴即可。「仅保存」不会发测试请求。「保存并验证模型」会发送简短请求，遇到协议或参数不兼容时可能重试并计费。若提示达到长度上限，可到「主厨」提一个简短问题确认能否收到正文。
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
python scripts/build_kitchen.py

# 核对离线食材图库对内置食谱常用原名的覆盖率（支持 --csv 导出）
python scripts/pantry_coverage.py

# 从 HowToCook 源码目录重新生成双端离线食谱库
python scripts/build_howtocook_kb.py ..\HowToCook
```

---

检索库的原始 374 条记录使用 [HowToCook 固定快照](https://github.com/Anduin2017/HowToCook/tree/d9766cbec47531dd500a3b4585a2d89115606c2e)。`home-recipes.json` 含 36 张原有卡和 236 张新增卡。新增部分有 161 张改编卡、75 张 AI 原创卡。项目方已确认本版可公开分发全部 272 张卡。改编资料保留原始出处，未标明许可的上游条目仍标记为 `unspecified`。更换上游快照时需复核菜名和来源 ID。

## 仓库结构

```text
lingchu-ai-chef/
├── android/                     # Kotlin + Jetpack Compose 安卓客户端 (com.lingchu.aichef)
│   ├── app/src/main/assets/     # 离线食谱库、897 张食材图 (pantry/) 与素材许可说明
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

## 致谢与许可

- 原始 374 条食谱检索记录构建自项目 [Anduin2017/HowToCook](https://github.com/Anduin2017/HowToCook)（Unlicense）。
- 食材配图与中文字体来源详见 [图片与字体来源说明](android/app/src/main/assets/licenses/Pantry-notices.md)（包含 Ingredient Atlas CC0、Wikimedia Commons 实拍图及 Noto Serif SC OFL）。
- 本仓库原创代码采用 [MITNC-1.0](LICENSE)（MIT + NO CLAUDE）。第三方数据、配图和字体按各自的许可处理。
