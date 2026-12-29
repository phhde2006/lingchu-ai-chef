# 项目长期背景文档（PROJECT_CONTEXT）

> 2026-12-29 23:10（UTC+8） · `main` · [v1.5.2](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.2)（`versionCode 12`） · 版本代码基线 `03f9976`。沿用 `com.lingchu.aichef` 和原正式证书，包含 [LC-61 至 LC-65](docs/verification-2026-12-26-product-review.md)。Android 15 模拟器从 `v1.5.1` 覆盖升级验证通过，真机验收见 LC-53。
> 关联文档：[本轮交接](HANDOFF.md) · [任务清单](TODO.md) · [项目汇报](PROJECT_REPORT.md)

---

## 1. 项目架构

灵厨（LingChu）采用 **Android 客户端 + 可选本地 Python FastAPI 后端 + 共享契约规则** 的双模离线优先架构：

```text
+-------------------------------------------------------------------------+
| Android 客户端 (Kotlin + Jetpack Compose / Material 3)                  |
|                                                                         |
|  四栏贴底导航 (LingChuBottomBar):                                       |
|    [食材 PantryScanScreen] <-> [做菜 RecipesScreen]                      |
|    [买菜 ShoppingTabScreen] <-> [我的 ProfileSettingsScreen(含展柜)]     |
|                                                                         |
|  全站上下文浮层: AI 主厨 (ChefChatScreen ModalBottomSheet)               |
|  灶台跟做视图:   RecipeCookModeView (22sp专注步 + 后台倒计时 + 出锅清库存)|
|                                                                         |
|  状态与数据层: MainViewModel -> PreferencesRepository / CredentialStore  |
|                SafetyFilter / MealRules / RecipeRagEngine               |
|                CookingTimerNotifier (Chronometer + AlarmManager)        |
|  网络双网关:   LocalBackendGateway (HTTP/SSE) | DirectResponsesGateway  |
+-----------------------------------+-------------------------------------+
                                    |  (可选联网: AI定制 / 搜菜补全 / 识图 / 问答)
                                    v
+-------------------------------------------------------------------------+
| Python FastAPI 后端 (backend/, 端口 18790)                              |
|  SecurityAndContextMiddleware -> 路由 (main.py) -> safety.py / rag.py   |
|  SolClient (sol_client.py) -> 上游大模型网关 (Responses / Chat)          |
+-------------------------------------------------------------------------+
                                    ^
                                    |  (双端共享同一份规则与测试样例)
                          contracts/food/lingchu-rules.json
                          contracts/api-v1.schema.json
```

---

## 2. 技术栈

| 层次 | 技术 / 框架 / 工具 | 版本（以锁文件/配置为准） | 用途说明 |
|---|---|---|---|
| Android 客户端 | Kotlin / Jetpack Compose / Material 3 | Kotlin `2.0.21`、Compose BOM `2024.12.01`、Min API `29`、Target/Compile `35` | 端侧 UI、四栏导航、跟做视图与状态管理 |
| Android 系统入口 | Glance AppWidget / ACTION_SEND | Glance `1.2.0` | 4×2 买菜小组件与纯文本配料确认导入 |
| 构建工具 | Gradle / AGP / JDK | Gradle `8.10.2`、AGP `8.7.3`、JDK `17` | 离线编译、R8 混淆压缩、Lint 与单元测试 |
| 网络与存储 | OkHttp / Serialization / Coil / DataStore | OkHttp `4.12.0`、Serialization `1.7.3`、Coil `2.7.0`、DataStore `1.1.1` | 双协议网关、SSE 流式消费、本地图片加载、Keystore 加密存储 |
| 后端服务 | Python / FastAPI / Pydantic / HTTPX / uv | Python `3.12.x`、`backend/uv.lock` | 局域网代理、RAG 检索、安全硬过滤与契约导出 |
| 离线数据 | 食材图库 + 食谱知识库 | `897` 张 WebP 图（`1,739` 名称）、`610` 条检索参考、`272` 道离线跟做（`888` 步） | 零密钥离线推荐、跟做、拼音搜菜与常备调料判定 |

---

## 3. 核心模块

- **`MainActivity.kt` & `Theme.kt`**（`android/app/src/main/java/com/lingchu/aichef/`）
  - 职责：统一浅色暖米纸青绿（`#FBF7EF` / `#185C38`）与深色静谧松绿（`#141F1A` / `#7FD4A3`）主题；承载稳固四栏贴底导航（`食材 / 做菜 / 买菜 / 我的`）与全站上下文 AI 主厨 `ModalBottomSheet` 浮层。
- **`MainViewModel.kt`**（`android/.../ui/MainViewModel.kt`）
  - 职责：全局状态中心，管理食材篮与「挑今晚用」（`omitted`）、`ShoppingTabScreen` 买菜一键入篮与撤销（`transferPurchasedToBasket` / `undoTransferPurchased`）、毫秒级步骤倒计时（`StepTimerLogic`）、`CookedInventoryMutations` 出锅清库存、连接配置草稿与多会话问答状态机。
- **`CookingTimerNotifier.kt`**（`android/.../data/CookingTimerNotifier.kt`）
  - 倒数通知和系统闹钟共用开机后经过时间的截止点。获得准时提醒授权后使用 `setExactAndAllowWhileIdle`，否则用普通闹钟并提示可能延迟。拒绝通知时保留应用内计时。通知按菜谱内容与步骤识别，点按后等待库存和计时恢复，再进入原步骤。
- **`ShoppingWidget.kt` / `SharedIngredients.kt` / `PurchasedTransfer.kt`**
  - 导出的 `ShoppingWidgetReceiver` 读取同一份 DataStore 清单与主题，只将未变更的待买项标为已买，买齐后提示直达入篮。分享模块本地解析常见菜谱/清单配料格式并先经弹窗核对再写入。已购入篮与清单删除在一次 DataStore 编辑中完成，撤销保留后续修改。
- **`RecipeCookModeView.kt`**（`android/.../ui/screens/RecipeCookModeView.kt`）
  - 职责：灶台免手触跟做页面，默认 22sp 大字「专注步」（可一键切回「全览」）、顶部可折叠配料单、中文 TTS 朗读、底部 54dp 防误触操作条、Android 13+ 通知权限申请及 `FinishCookingInventoryDialog` 出锅清库存弹窗。
- **`PantryScanScreen.kt` / `RecipesScreen.kt` / `ShoppingListSheet.kt` / `ProfileSettingsScreen.kt` / `ChefChatScreen.kt`**
  - 职责：四大主页面与浮层 UI，分别负责识材与挑今晚用、离线/AI 推荐与按需搜菜、买菜清单闭环、个人忌口/设置（默认折叠网关配置）与作品展柜、以及不离场 AI 主厨问答。
- **`SafetyFilter.kt` / `MealRules.kt` / `RecipeRagEngine.kt` / `DirectResponsesGateway.kt` / `LocalBackendGateway.kt`**
  - 职责：双端对齐的过敏原/忌口硬拦截、常备调料排除、离线 RAG 检索与双网关调用。
- **`backend/app/`**（`main.py`、`models.py`、`safety.py`、`rag.py`、`sol_client.py`、`config.py`）
  - 职责：FastAPI 服务端，端口 `18790`，提供 `/healthz`、`/api/v1/ready`、识图、推荐、搜菜两阶段生成及 SSE 主厨问答，并与 Android 共用 `contracts/food/lingchu-rules.json`。

---

## 4. 目录结构

```text
lingchu-ai-chef/
├── android/
│   ├── app/src/main/java/com/lingchu/aichef/
│   │   ├── MainActivity.kt
│   │   ├── data/                  # 模型、网关、RAG、SafetyFilter、CookingTimerNotifier、加密存储
│   │   └── ui/                    # MainViewModel、theme/Theme.kt、screens/、components/、widget/
│   ├── app/src/main/assets/       # home-recipes.json、pantry/ (897张WebP)、licenses/
│   ├── app/src/main/resources/    # pantry.tsv、dish-pinyin.tsv
│   └── app/src/test/              # Android JVM 单元测试 (119项)
├── backend/
│   ├── app/                       # FastAPI 路由、RAG、安全过滤、大模型客户端
│   ├── data/                      # recipes_kb.json (610条)
│   ├── tests/                     # pytest 离线回归测试 (76项)
│   └── export_contract.py         # Pydantic -> api-v1.schema.json
├── contracts/                     # api-v1.schema.json、food/lingchu-rules.json、fixtures/
├── scripts/                       # pantry_coverage.py、build_kitchen.py、build_search_pinyin.py 等
├── docs/                          # verification-1.5.md、verification-1.5-local.md、spec.md、images/
├── PROJECT_REPORT.md              # 中文项目汇报（架构/职责/调用链/测试/日志/修改记录）
├── HANDOFF.md                     # 本轮交接快照
├── PROJECT_CONTEXT.md             # 长期工程背景手册（本文件）
├── TODO.md                        # 任务清单与优先级
├── CHANGELOG.md                   # 版本更新日志
└── README.md                      # 仓库说明
```

---

## 5. 关键技术决策

| 决策主题 | 选定方案 | 决策原因与权衡 | 涉及范围 | 日期/状态 |
|---|---|---|---|---|
| 食材篮并发编辑 | 各页面订阅同一份 DataStore，按稳定行 ID 提交增删改，修订号只用于比较新旧 | 迟到的旧页面不能覆盖刚导入或入篮的食材。已购入篮及撤销在同一事务内更新清单和食材篮 | `PantryChange.kt`、`PreferencesRepository.kt`、`PurchasedTransfer.kt` | 2026-12-29 生效中 |
| 本餐推荐 | 从食材页进入两个做菜入口都先查本地。只有用户主动定制才发起 AI 请求 | 正常离线排序保持不变。可多花至多 5 分钟做一份用齐所选主料的菜，点按仅打开该菜，不回写档案。离线配餐保留目标并按主料齐备的菜提示缺口 | `MainViewModel.kt`、`RecipeRagEngine.kt`、`RecipesScreen.kt` | 2026-12-29 生效中 |
| 跟做恢复 | 单独保存最近一份菜谱快照与步骤 ID，倒计时仍独立保存 | 即使没开倒计时也能恢复。重开时校验步骤和当前忌口，出锅时清除对应记录。移除首页续做记录时保留计时 | `CookingProgress.kt`、`ContinueCooking.kt`、`RecipeCookModeView.kt` | 2026-12-29 生效中 |
| 导航与信息架构 | 统一稳固四栏贴底导航（`食材/做菜/买菜/我的`）+ AI 主厨上下文浮层 + 展柜迁入「我的」 | 消除双轨底栏割裂；把高频「买菜」升为一级入口，跟做提问不打断当前步骤 | `MainActivity.kt`、`MainViewModel.kt`、`ChefChatScreen.kt` | 2026-12-24 生效中 |
| 视觉主题统一 | 全站浅色暖米纸青绿（`#FBF7EF`/`#185C38`）与深色松绿（`#141F1A`/`#7FD4A3`） | 解决旧版识材页与其余页面风格割裂问题 | `Theme.kt`、`PantryDesign.kt` | 2026-12-24 生效中 |
| 配置与减法原则 | 过敏原/忌口置顶，「AI 服务配置」默认折叠进「我的」；不做克重扣减 | 管理员替家人配好 API，日常界面零工程干扰；出锅仅按食材种数一键移出主料 | `ProfileSettingsScreen.kt`、`RecipeCookModeView.kt` | 2026-12-24 生效中 |
| 后台计时 | `Chronometer` 倒数通知 + `AlarmManager` 非导出广播 | 按实际授权切换准时提醒、普通提醒或应用内计时。真机锁屏响铃待 LC-53 验收 | `CookingTimerNotifier.kt`、`AndroidManifest.xml` | 2026-12-24 生效中 |
| 开源协议 | 原创代码采用 **MITNC-1.0**（MIT + NO CLAUDE），第三方数据保留原许可 | 沿用远端 `79ff5d4` 已生效的仓库协议策略 | `LICENSE`、`README.md`、`CHANGELOG.md` | 2026-12-23 生效中 |
| 前端字体防缺字（用户红线） | 双字体各 4,035 字 + `PantryFontGuard` 运行时回退 + `PantryFontCoverageTest` 门禁 | Compose 对字体缺失字形不回退、直接显示空白；新文案须先跑 `scripts/pantry_fonts.py` 再测 | `scripts/pantry_fonts.py`、`res/font/pantry_*.ttf`、`PantryDesign.kt` | 2026-12-26 生效中，**禁止再犯** |
| 跟做语音按钮（用户红线） | 单键开关：按一下朗读、再按一下停止 | 用户需要随时关掉语音，不得改回「只能重读」 | `RecipeCookModeView.kt` | 2026-12-26 生效中，**禁止再改** |
| 版本与发布 | 每个版本一个同名 tag + GitHub Release（附 V3 签名 APK），升版必须同步 `versionCode/versionName`、后端 `pyproject.toml`/`uv.lock`、契约 `version` | 同版本号覆盖会让已装用户无法区分与升级；无源码对应的旧包不补发；局域网联调包不上传 | `build.gradle.kts`、`backend/pyproject.toml` | 2026-12-26 生效中 |

---

## 6. 设计约束和验收标准

### 设计约束
- **双端契约与路径约束**：`android/app/build.gradle.kts` 通过 `../../contracts/food` 引用共享规则目录，两端共用 `contracts/food/lingchu-rules.json` 与 `contracts/api-v1.schema.json`，不可破坏相对目录结构。
- **包名与隐私安全**：正式包 `com.lingchu.aichef`、预览包 `com.lingchu.aichef.preview` 数据隔离；严禁将签名证书、密码、API Key、`.lan_token`、`local.properties` 或 R8 `mapping.txt` 提交至仓库。
- **Windows 中文路径构建约束**：若工作区路径含中文字符，必须将**仓库根目录**映射至虚拟盘符（如 `subst L: "<repo-root>"`），再进入 `L:\android` 执行 Gradle，严禁直接映射 `android/` 子目录（否则 `../../contracts` 越过盘符根会触发 `:app:processDebugJavaRes` MD5 报错）。

### 通用验收标准
- **后端离线测试**：`cd backend; uv run --frozen pytest -q` -> `76 passed, 0 failed`。
- **Android 离线单测 + Debug 构建 + Lint**：
  ```powershell
  subst L: '<repo-root>'
  try {
    Set-Location 'L:\android'
    .\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 testDebugUnitTest assembleDebug lintDebug
  } finally {
    Set-Location '<repo-root>'
    subst L: /D
  }
  ```
  要求：`BUILD SUCCESSFUL`，`119` 项单测 0 失败（含 `PantryFontCoverageTest` 字体覆盖与语音开关门禁、`PantrySyncTest` 与 `CookingFlowTest`），`lintDebug` 0 Error。
- **图库覆盖率核对**：`python scripts/pantry_coverage.py` -> `897` 张图、`1,739` 名称、常用原名覆盖率 ≥ 95%（当前 `318/324 = 98.15%`）。
