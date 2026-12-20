# 更新日志 (Changelog)

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 风格记录版本变更，版本号遵循语义化版本规范。

---

## [v1.4.0] - 2026-12-20

**versionCode: 9** · 识材首页重做、457 张离线食材图库与双端规则统一正式版。

### 新增 (Added)
- **全新识材首页与 457 张离线食材图库**（`e1f8476`）：
  - 重做识材页为浅色米纸 / 深色夜间双主题，配备固定操作栏、番茄土豆主视觉与 10 项常用入口；保留相机、系统选图与其余页面的悬浮导航。
  - 内置 9 类共 457 张 WebP 食材缩略图（约 5.3 MiB），包含 Ingredient Atlas (CC0)、Wikimedia Commons 实拍图与项目补图，随包附带许可与 Noto Serif SC 字体子集。
  - 支持中文名、别名、拼音与首字母离线检索（如 `xhs` 匹配西红柿）；374 道内置食谱常用原名覆盖率达 **256 / 259（98.84%）**，未知食材保留原名与通用图标。
- **本餐勾选与大食材篮支持**（`a900789`、`e1f8476`）：
  - 食材篮超过 40 项时可勾选本餐参与食材（每轮推荐仍限制 1~40 种），未选项保留在篮中。
- **双端共享食物规则与契约样例**（`a900789`）：
  - 新增 `contracts/food/lingchu-rules.json` 与 `contracts/fixtures/recommend.json`，前后端共用同一套食材别名、常备调料与过敏原/忌口规则。
  - 新增 `backend/export_contract.py`，支持从 Pydantic 模型重新导出 `contracts/api-v1.schema.json`。
- **预览包与回归测试**：
  - 支持 `-Ppreview=true` 构建独立包名 `com.lingchu.aichef.preview`，可与正式版并存且数据独立。
  - 新增 `PantryCatalogTest`、`QualityRegressionTest` 与 `backend/tests/test_quality.py`（Android 28 项、后端 19 项离线测试）。

### 变更 (Changed)
- 首次安装默认主题调整为浅色，已保存主题偏好保持不变。
- `一键USB装机联调.bat` 支持多设备时选择目标序列号，且仅执行覆盖安装（失败时保留旧应用），默认指向 `release/灵厨-v1.4.0.apk`。
- 主厨问答存在饮食限制时按句执行内容检查，失败重试保留原问题和步骤并应用最新档案。

### 修复 (Fixed)
- 修复食材篮超过 80 项后重启应用丢失尾部条目以及勾选本餐状态未持久化的问题。
- 修复「番茄 / 西红柿」同义词重复添加，确保「生抽 / 老抽」等独立调味品可分别加入。
- 统一收藏、餐桌组合、从菜谱添加缺料与跟做入口的档案安全检查，避免受限菜谱绕过拦截。
- 修复计时、推荐库存/缺料/排重/补料数量核对及推荐模式标签串扰问题。

---

## [v1.3.1] - 2026-12-09（源码已随 PR #1 合入 `main`）

**versionCode: 8** · 界面文案减负、P2 加固、API 直连提速与全库安全修复。

### 新增 (Added)
- **独立功能介绍组件 `FeatureInfoComponents.kt`**：以紧凑 `ⓘ` 按钮与 `AlertDialog` 按需展示 RAG 原理、安全机制、30% 偏好权重、搭配模式及网关配置指南。
- **API 直连极速/深度模式切换与协议探测缓存**：自动兼容 `/v1/responses` 与 `/v1/chat/completions` 并持久化探测结果，减少冷启动回退延迟。

### 变更 (Changed)
- 精简识材、菜谱、AI 主厨、设置与买菜清单的冗余副标题与空态长文。
- 将 `RecipesScreen.kt` 拆分为推荐、跟做、爱吃与展柜模块化文件，消除 `MenuBook` 图标弃用警告。
- 后端推荐接口补齐 `describe_preference_match`，与 Android 端对齐返回 `preference_match`。

### 修复 (Fixed)
- `StepTimerState` 保留毫秒级剩余精度（`remainingMillis`），暂停、续跑与微调不再丢失亚秒时间。
- 连接配置草稿上移至 `MainViewModel.connectionDraft`，防止切换页面丢失未保存输入。
- 新增 `activeDetailSessionId` 守卫防止展柜打卡回调误关新详情页；加固 TTS 异步回调销毁状态校验。
- 修复全库 P1 安全过滤、凭据 `AtomicFile` 硬件加密持久化与 SSE 流式取消/中断隐患。

---

## [v1.3.0] - 2026-12-05

- 接入基于 `Anduin2017/HowToCook`（Unlicense）的 **374 道离线食谱知识库（RAG）**，双端本地检索。
- 新增「**补料解锁**」搭配模式，支持用现有食材 + 1~2 样主配菜解锁新菜。
- 升级原「收藏」为「**爱吃**」栏目，支持手动记菜与约 30% 口味偏好权重开关。
- 支持手动移除不喜欢菜谱并自动加入「换一批」排重列表。

---

## [v1.0.1] - 2026-12-06

**初始开源版本**。

- 发布原生 Kotlin + Jetpack Compose 安卓客户端与 Python FastAPI 后端双模架构。
- 支持 CameraX 拍照与系统零权限选图识别、EXIF 方向矫正与手动增删改食材。
- 内置过敏原/忌口全链路硬拦截、常备调料归类、大字防息屏跟做（中文 TTS + 倒计时 + 震动提示音）、作品展柜、买菜清单与按菜隔离的 AI 主厨 SSE 流式问答。
- 支持电脑本地后端（USB / 局域网口令）与手机独立 HTTPS API 直连（Android Keystore AES-GCM 加密）。
