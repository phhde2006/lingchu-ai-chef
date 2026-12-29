# 「灵厨 (LingChu)」项目汇报文档

> 2026-12-29 23:10（UTC+8） · `main` · [v1.5.2](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.2)（`versionCode 12`） · 版本代码基线 `03f9976`。产品评审修复（LC-61 至 LC-65）包含食材篮并发合并、双入口推荐一致、买菜勾选与撤销、独立续做与跨步计时、限时备选和离线配餐。Android 119 项、后端 76 项全部通过。Debug Lint 0 错误、1 条提示。Android 15 隔离模拟器同证书覆盖升级保留测试数据，真机、锁屏响铃和外部模型仍待验证。见[本版验收](HANDOFF.md)和[评审复测](docs/verification-2026-12-26-product-review.md)。

> 2026-12-26 升版为 **v1.5.1（versionCode 11）**：在真机实测反馈基础上补全字体（4,035 字）、跟做语音单键开关、AI 定制要求框（当时回归为 Android **106 项**、后端 **76 项**，正式签名 V3 包已在 iQOO Z9 Turbo+ / Android 16 实测第一版；三项新修复待回装复验）。

> 2026-12-25 在 [`febc5a1`](https://github.com/phhde2006/lingchu-ai-chef/commit/febc5a1cedd8e377cb8bcdd24e996a26acf84704)（Android 13 / 17 模拟器验证基线）之上完成全库深度审查与交互加固（当时回归为 Android **103 项**、后端 **75 项**）。详见[脱敏验证记录](docs/verification-2026-12-24-emulator.md)与[项目交接](HANDOFF.md)。

> [灵厨 v1.5.0 正式版](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.0) 面向 Android 10 及以上系统，版本代码为 10。家常菜和 AI 菜谱共用跟做页。在线生成统一要求短标题、火候、操作、贴士和单步计时。离线 AI 原创菜共 75 道，225 步均有贴士，142 步带计时预设。没有预设的步骤也可临时设时，原菜谱和收藏保持不变。

> 桌面名统一为「灵厨」。中文显示与自定义 API 在 Android 15 模拟器及本机模拟服务通过抽查。真实服务与真机见 LC-50。

> 搜菜更新。输入时查本地，确认搜索可让 AI 先选菜名再写完整跟做卡。原有「本餐」两种模式保留。当前测试证据见 [HANDOFF.md](HANDOFF.md)。

> 本文保留早期架构和验收记录。v1.5.0 正式版有 610 条检索参考、272 道离线跟做菜和 897 张食材图。「推荐菜品」与「AI 定制」按主料种类核对，缺料只提醒和计分，用量只供参考。最新验收见[项目交接](HANDOFF.md)。见 [PROJECT_CONTEXT.md](PROJECT_CONTEXT.md)、[合并验证](docs/verification-1.5-local.md)及[早期回归](docs/verification-1.5.md)。

> 本文档为「灵厨 (LingChu)」AI 厨房智能助手的中文项目汇报，涵盖架构设计、文件职责、核心调用链、测试验证、运行日志排查与迭代修改记录。

---

## 1. 项目架构图

```mermaid
flowchart TD
    subgraph Android客户端["Android 客户端 (Kotlin + Jetpack Compose / Material 3)"]
        UI_Tabs["四大一级页与浮层<br/>食材(PantryScanScreen) / 做菜(RecipesScreen) / 买菜(ShoppingTabScreen) / 我的(ProfileSettingsScreen)"]
        UI_Recipes["食谱与灶台模块<br/>RecipeRecommendationComponents / RecipeCookModeView(22sp专注步+清库存) / RecipeTasteAndShowcaseComponents"]
        UI_Dock["MainActivity & AI主厨浮层<br/>稳固四栏贴底导航 · 全站上下文 ChefChatScreen 浮层"]
        VM["MainViewModel<br/>状态机 · 毫秒级计时器 · 买菜一键入篮撤销 · 配置草稿 · 详情会话守卫"]
        Timer["CookingTimerNotifier & AlarmReceiver<br/>Chronometer 常驻通知 · AlarmManager 后台/锁屏闹铃"]
        Prefs["PreferencesRepository & CredentialStore<br/>DataStore 原子持久化 · Android Keystore 硬件加密"]
        Safety_K["SafetyFilter & RecipeNormalizer<br/>NFKC 规范化 · 过敏原/忌口硬拦截 · 火候/计时清洗"]
        RAG_K["RecipeRagEngine & TasteProfileAnalyzer<br/>610 条检索参考 · 272 道跟做 · 爱吃口味画像"]
        GW_Local["LocalBackendGateway<br/>OkHttp + SSE"]
        GW_Direct["DirectResponsesGateway<br/>Responses / Chat Completions 双协议兼容"]
    end

    subgraph Backend服务端["Python FastAPI 后端 (端口 18790)"]
        MW["SecurityAndContextMiddleware<br/>X-Request-ID · 局域网 Token 鉴权 · 请求体流式截断"]
        Routes["FastAPI 路由层 (main.py)<br/>/healthz · /recognize · /recommend · /chef/ask/stream"]
        Safety_P["safety.py<br/>双端对齐过敏原硬过滤 · 惯用语与显式忌口校验"]
        RAG_P["rag.py<br/>离线 HowToCook RAG · preference_match 命中标注"]
        Sol["SolClient (sol_client.py)<br/>异步连接池 · 严格 JSON Schema · SSE 解析"]
    end

    KB["离线食谱知识库<br/>recipes_kb.json (Anduin2017/HowToCook, Unlicense)"]
    Upstream["上游大模型网关<br/>(gpt-6.2-sol / OpenAI 兼容接口)"]

    UI_Tabs --> VM
    UI_Tabs --> UI_Recipes
    UI_Dock --> VM
    VM --> Timer
    VM --> Prefs
    VM --> Safety_K
    VM --> RAG_K
    VM --> GW_Local
    VM --> GW_Direct

    GW_Local -->|HTTP / SSE| MW
    MW --> Routes
    Routes --> Safety_P
    Routes --> RAG_P
    Routes --> Sol

    RAG_K -.-> KB
    RAG_P -.-> KB
    GW_Direct -->|HTTPS| Upstream
    Sol -->|HTTPS| Upstream
```

---

## 2. 文件职责说明

### 2.1 Android 客户端 (`android/app/src/main/java/com/lingchu/aichef/`)
| 文件路径 | 核心职责 |
| :--- | :--- |
| `MainActivity.kt` | 应用主入口，承载统一暖纸/松木视觉主题、稳固四栏贴底导航（`食材 / 做菜 / 买菜 / 我的`）与全站按需弹出的 AI 主厨上下文浮层。 |
| `ui/MainViewModel.kt` | 全局状态中心：管理食材清单、随时挑今晚用、推荐流、毫秒级精度步骤倒计时（`StepTimerLogic` + `CookingTimerNotifier` 后台通知保活）、买菜清单一键入篮与撤销（`transferPurchasedToBasket`）、出锅 1 秒清库存（`CookedInventoryMutations`）、连接配置草稿与多会话问答状态机。 |
| `ui/screens/PantryScanScreen.kt` | 拍照/选图识材页面，支持图片压缩上传、手动增删改食材、快速勾选常见备菜及触发菜谱生成。 |
| `ui/screens/RecipesScreen.kt` | 食谱主入口，协调「推荐 / 爱吃 / 展柜」三段式切换，并绑定详情页会话 ID 防止异步回调误关新页面。 |
| `ui/screens/RecipeRecommendationComponents.kt` | 荐菜列表核心卡片组件：餐桌组合模式选择与换菜卡、已选餐桌汇总卡（`MealComboTrayCard`）、火候徽章（`HeatLevelBadge`）、单菜 Bento 卡（`RecipeBentoCard`）及骨架屏。 |
| `ui/screens/RecipeCookModeView.kt` | 灶台免手触跟做视图：默认「专注步」大字单步卡（可一键切回「全览」）、顶部可折叠配料单、中文 TTS 朗读、后台倒计时通知与火力微调、底部 54dp 三大防误触操作条（上一步/问主厨/下一步或出锅完成）及出锅 1 秒清库存弹窗。 |
| `ui/screens/RecipeTasteAndShowcaseComponents.kt` | 「爱吃」口味画像与手动记菜管理卡片，以及「作品展柜」成品拍照打卡记录展示卡片（展柜已归入「我的」页）。 |
| `ui/screens/ChefChatScreen.kt` | AI 主厨流式问答页（已降级为全站按需弹出的上下文浮层，跟做时提问不离场），支持按菜品隔离的多会话历史切换、中断续传与重试。 |
| `ui/screens/ProfileSettingsScreen.kt` | 「我的」主页面：顶部两段切换「口味与设置 / 作品展柜」；饮食过敏原与忌口置顶首屏，「AI 服务配置」默认折叠为摘要卡，不打扰日常做饭。 |
| `ui/components/ShoppingListSheet.kt` | 「买菜」一级 Tab 整页（`ShoppingTabScreen`）：支持缺料聚合、一键「已购入食材篮 + 清已购」及撤销闭环、一键复制分享（已移除废弃的旧底部抽屉死代码）。 |
| `ui/widget/ShoppingWidget.kt` | 4×2 Jetpack Glance 桌面买菜小组件与导出 Receiver：支持桌面直接勾选已买、63 位非负 FNV-1a 稳定列表项 ID、买齐后展示「已买齐 N 项，点此一键入篮」直达引导。 |
| `data/SharedIngredients.kt` & `ui/components/SharedIngredientDialog.kt` | 系统分享纯文本配料本地解析与确认导入弹窗：兼容微信/小红书/下厨房常见的 `食材清单：`、`做法步骤`、`西红柿：2个`、`五花肉（切块）：300克`、`西红柿（2个）` 及含“做法”标题格式，不上传也不持久化原始分享文本。 |
| `data/PurchasedTransfer.kt` | 买菜已购入篮与清单清理的原子变更计划及跨 Tab 安全撤销模型（撤销恢复原顺序与勾选态）。 |
| `data/PantryChange.kt` | 多窗口食材篮按行合并与版本投影（`PantryChange` / `PantrySnapshot` / `PantryProjection`），防止旧窗口覆盖分享或新购食材。 |
| `ui/components/ContinueCooking.kt` | 首页标题区复用的「继续做」续做卡片：读取独立持久化的 `CookingProgress`，校验当前过敏原/忌口后一键返回上次步骤。 |
| `data/CookingTimerNotifier.kt` | 后台灶台倒计时通知与 `CookingTimerAlarmReceiver`（支持准时提醒 `SCHEDULE_EXACT_ALARM`、普通提醒与应用内降级），点击通知直达对应跟做步骤。 |
| `ui/components/FeatureInfoComponents.kt` | 独立通用功能介绍组件（`FeatureInfoButton` / `FeatureInfoDialog` / `FeatureGuideItem`），以紧凑 `ⓘ` 按钮按需弹窗展示规则、安全机制与配置指南。 |
| `data/Models.kt` | 全量领域模型与纯函数变更集：`UserProfile`、`Recipe`、`TasteProfileAnalyzer`、`RecipeNormalizer`、`ShoppingListMutations`、`MealComboMutations` 等。 |
| `data/SafetyFilter.kt` | 客户端安全拦截层：NFKC 规范化、过敏原衍生词（如酪蛋白、蚝油/耗油）拦截、常备油盐调料归类及匹配度重算。 |
| `data/RecipeRagEngine.kt` | 在已选主料中检索家常菜，按主料匹配度排序，支持 AI 参考、口味偏好及主厨问答。 |
| `data/DirectResponsesGateway.kt` | 直连 API 网关，支持 `Responses` 与 `Chat Completions` 协议探测缓存、极速/深度思考切换及流式取消传播。 |
| `data/LocalBackendGateway.kt` | 本地/局域网后端网关，支持可取消 HTTP 请求及标准 SSE 事件流消费。 |
| `data/PreferencesRepository.kt` & `CredentialStore.kt` | 线程安全的 DataStore 原子读写与基于 `AtomicFile` + Android Keystore 的硬件加密凭据存储。 |

### 2.2 Python FastAPI 后端 (`backend/app/`)
| 文件路径 | 核心职责 |
| :--- | :--- |
| `main.py` | ASGI 安全中间件（请求 ID、UTF-8 Token 恒定时间鉴权、流式请求体截断）、接口路由、Prompt 编排与 RAG/口味偏好标签回填。 |
| `models.py` | 严格 Pydantic v2 接口契约模型（`extra="forbid", strict=True`）。 |
| `safety.py` | 服务端过敏原/忌口硬拦截与常备调料归类，规则与 Android 端保持一致。 |
| `rag.py` | 服务端离线 HowToCook 食谱库检索、`infer_flavors` / `infer_methods` 推导与 `describe_preference_match` 命中标注。 |
| `sol_client.py` | 异步 `httpx` 客户端封装，提供结构化 JSON 输出校验与 SSE 流式事件解析。 |
| `config.py` / `errors.py` / `image_utils.py` | 环境变量与 TOML 配置加载、局域网绑定校验、统一错误模型及上传图片安全缩放编码。 |

### 2.3 测试与辅助目录
- `android/app/src/test/java/com/lingchu/aichef/LingChuCoreUnitTest.kt`：Android JVM 核心逻辑单元测试。
- `android/app/src/test/java/com/lingchu/aichef/PantryFontCoverageTest.kt`：纯 `ByteBuffer` 解析 OpenType `cmap` / `OS/2`，校验内置字体 4,035 字覆盖与字重，并覆盖跟做语音单键开关逻辑（两条永久红线的门禁）。
- `android/app/src/test/java/com/lingchu/aichef/PantrySyncTest.kt` & `CookingFlowTest.kt`：覆盖多窗口食材篮行级并发合并、稳定买菜勾选撤销、独立续做恢复、限时单菜补充、空篮搜菜购买及 720 次离线选菜样本复跑。
- `scripts/pantry_fonts.py`：从官方 Noto Serif SC（OFL-1.1）子集化生成 `pantry_display.ttf` / `pantry_text.ttf`，需覆盖全仓文案与食材名。
- `backend/tests/test_contracts_and_safety.py`：后端契约、鉴权、RAG 与安全过滤单元测试。
- `scripts/build_howtocook_kb.py`：从公开 `Anduin2017/HowToCook` 仓库构建双端离线知识库 `recipes_kb.json`。
- `docs/spec.md`：协议与接口规范文档。

---

## 3. 核心功能调用链

1. **拍照识材链路**  
   `PantryScanScreen` 选择/拍摄图片 → `MainViewModel.recognizeFromUri()` 压缩图片并清理临时拍摄文件 → 经当前选择的网关（`DirectResponsesGateway` 或 `LocalBackendGateway` → 后端 `/api/v1/ingredients/recognize`）识别食材 → 去重合并入 `_ingredients` 并持久化至 DataStore。
2. **离线 RAG + 爱吃权重荐菜链路**  
   `RecipesScreen` / `PantryScanScreen` 触发 `MainViewModel.recommendRecipes()` → 关闭旧详情会话并携带 `excludeTitles` 与 `tastePreferenceSummary` → 经网关（直连或后端 `/api/v1/recipes/recommend`）先用 `RecipeRagEngine` / `rag.py` 在安全预过滤后召回参考食谱 → 模型生成 3 道菜谱 → 双端 `SafetyFilter` / `safety.py` 执行过敏原/忌口硬过滤与调料归类，并确定性补齐 `rag_source` 与 `preference_match` → 更新 `_recipes` 与本地缓存。
3. **沉浸式大字跟做、毫秒计时与展柜打卡链路**  
   点击菜谱卡 → `MainViewModel.openRecipeDetail()` 分配递增 `activeDetailSessionId` 并绑定该菜品独立 AI 会话 → `RecipeCookModeView` 锁定屏幕常亮、初始化带销毁保护的中文 `TextToSpeech` → 步进计时由 `StepTimerLogic` 保留毫秒级剩余时长（反复暂停/微调不丢精度）→ 出锅后通过 `DishShowcaseDialog` 提交 `saveCookedDish()`，回调经 `closeRecipeDetailIfSession(savedSessionId)` 校验会话一致后切至「展柜」。
4. **AI 主厨流式问答链路**  
   `ChefChatScreen` 或跟做页悬浮按钮触发 `sendChefQuestion()` → 仅携带完整成功的上下文历史与当前步骤 → 经 `streamChefAsk()` 消费 SSE 增量帧并实时刷新消息列表，异常或中断均隔离处理。
5. **设置草稿保存与测活链路**  
   `ProfileSettingsScreen` 实时读写 `MainViewModel.connectionDraft`（切换页面不丢失未保存修改）→ 点击保存后调用 `saveConnectionDraft()` 取消旧测活与在途请求 → `PreferencesRepository` 原子加密落盘 → `testConnectionWithSnapshot()` 探测真实连通性与延迟。

---

## 4. 测试用例

### 4.1 后端单元测试（`backend/tests/test_contracts_and_safety.py`）
- **覆盖场景**：
  - 严格 JSON Schema 校验（`RECOGNIZE_SCHEMA` / `RECOMMEND_SCHEMA`）与 `output` 数组推理节点跳过；
  - 多行 SSE 帧解析与边界重置；
  - 配置强制 HTTPS（本机回环除外）与局域网绑定无 Token 拒绝；
  - 图片旋转压缩与损坏字节流拦截（`400 invalid_image`）；
  - 过敏原词边界（`egg` 不误杀 `eggplant`、`酪蛋白`/`耗油` 准确拦截、显式忌口不触发惯用语豁免）与常备调料归类；
  - 离线食谱检索、缺少多种主料的保留与排序、主厨问答检索。
  - 局域网 Token 鉴权（含非 ASCII 原始字节 Token 安全返回 `401`）、请求体 256 KiB 截断（`413`）与空参数拦截（`422`）；
  - `describe_preference_match` 口味/做法命中格式化及 `/api/v1/recipes/recommend` 路由注入端到端 `preference_match` + `rag_source` 回填校验。
- **执行命令**：
  ```powershell
  Set-Location '<repo>/backend'; uv run --frozen pytest -q
  ```
- **实测结果**：`76 passed`（76/76 全部通过，含 `test_stream_completion.py`、`test_review_regression.py`（含 AI 定制 `custom_note` 解析与硬过滤），0 弃用警告）。

### 4.2 Android 单元测试与 Debug 编译（`android/app/src/test/java/com/lingchu/aichef/LingChuCoreUnitTest.kt`）
- **覆盖场景**：
  - 推荐响应反序列化与 `Responses` / `Chat Completions` 协议及流式事件（含 `finish_reason=stop/length/content_filter`）解析；
  - 安全过滤词边界、衍生词异写与全角规范化、RAG 预过滤覆盖 `quantities` 字段；
  - 端点校验器 HTTPS 与私有局域网子网限制；
  - 菜谱与步骤 ID 去重、`RecipeNormalizer` 备菜/爆香/快炒真实耗时清洗与火候提取；
  - 收藏、买菜清单合并去重、多会话隔离、作品展柜评分钳位与 `MealComboMutations` 整桌汇总；
  - `StepTimerLogic` 亚秒级暂停/续跑/微调精度保留与到点状态切换；`ConnectionConfigDraft` 密钥脱敏与配置转换。
- **执行命令**（Windows 中文路径须将仓库根目录映射至 `L:` 后切入 `L:\android`）：
  ```powershell
  subst L: '<repo>'
  try {
    $env:JAVA_HOME = '<JDK17_HOME>'
    $env:ANDROID_HOME = '<ANDROID_SDK>'
    $env:GRADLE_USER_HOME = '<GRADLE_USER_HOME>'
    Set-Location 'L:\android'
    .\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 testDebugUnitTest assembleDebug lintDebug
  } finally {
    Set-Location '<repo>'
    subst L: /D
  }
  ```
- **实测结果**：`BUILD SUCCESSFUL`，Android 单元测试 `119 passed, 0 failed, 0 skipped`（16 个测试类全量重跑通过，含 `PantryFontCoverageTest` 字体与语音开关红线门禁、`PantrySyncTest` 并发食材篮/稳定买菜撤销与 `CookingFlowTest` 续做/限时选菜/720 次样本复跑），`assembleDebug` 成功，`lintDebug` 0 Error（9 条既有提示）。

---

## 5. 运行日志说明

- **Android 客户端日志**：
  - 本地无外部持久化日志文件；排查运行时问题请连接手机后通过 ADB Logcat 按包名进程或系统标签过滤（示例：`adb -s <设备序列号> logcat | findstr com.lingchu.aichef`）。
  - 所有连接配置模型（`ConnectionConfig` 与 `ConnectionConfigDraft`）均已重写 `toString()` 隐藏 `lanToken` 与 `directApiKey`，日志与异常提示中不会输出明文密钥。
- **Python FastAPI 后端日志**：
  - 运行在前景控制台/启动窗口中，默认设置 `access_log=False` 以降低高频轮询噪声并避免请求头敏感信息外泄。
  - 每个 HTTP 请求均由 `SecurityAndContextMiddleware` 生成唯一 `request_id`，并在响应头 `X-Request-ID` 与 `ErrorResponse.request_id` 中返回，用于定位鉴权（`401`）、超限（`413`）、参数校验（`422`）或上游模型网关错误（`502`/`504`）。

---

## 6. 修改记录

| 日期 | 改动内容 | 涉及文件 | 改动原因 |
| :--- | :--- | :--- | :--- |
| **2026-12-26 / 12-29** | **产品评审修复（`LC-61` ~ `LC-65`）验证合入 `main`**：<br>1. **并发食材篮按行合并（`LC-61`）**：新增 `PantryChange` / `PantryProjection` 与 `PANTRY_REVISION` 版本号，多窗口订阅 DataStore 并按稳定行 ID 合并，杜绝分享返回旧页覆盖食材；<br>2. **双做菜入口统一（`LC-62`）**：底栏「做菜」与首页「看看能做什么」共用离线推荐查询，消除底栏误报缺食材；<br>3. **买菜勾选稳定与真实清单回显（`LC-63`）**：勾选不再跳行，固定底部入篮按钮、顶部收进更多菜单，撤销恢复原顺序与勾选态；推荐/搜菜/组合加购状态取自真实清单并支持空篮搜菜「主料入清单」；<br>4. **独立续做进度与跨步计时条（`LC-64`）**：新增 `CookingProgress` 与首页 `ContinueCooking` 续做卡（不依赖计时器，重启可一键续做，出锅自动清理）；灶台顶部悬浮其他步骤计时条，拒绝通知也能跨步查看与返回；<br>5. **主料/限时说明与离线配餐保留（`LC-65`）**：菜卡清晰展示实际用到主料与缺量，提供受控的 +1~5 分钟「多留几分钟」单菜入口（不改用户上限与排序），AI 不可用时保留配餐目标并提示缺口，主厨问答空态/失败时展示当前步骤菜谱原文（不写入 AI 历史）。 | `PantryChange.kt`<br>`ContinueCooking.kt`<br>`CookingProgress.kt`<br>`PreferencesRepository.kt`<br>`PurchasedTransfer.kt`<br>`Models.kt` / `ChatPolicy.kt`<br>`RecipePortions.kt` / `RecipeRagEngine.kt`<br>`MainActivity.kt` / `MainViewModel.kt`<br>`ShoppingListSheet.kt` / `DishSearchUi.kt`<br>`PantryDesign.kt` / `PantryScanScreen.kt`<br>`RecipeCookModeView.kt` / `ChefChatScreen.kt`<br>`RecipeRecommendationComponents.kt` / `RecipesScreen.kt`<br>`CookingFlowTest.kt` / `PantrySyncTest.kt`<br>`docs/verification-2026-12-26-product-review.md` | 落地产品决策评审中的高优先级体验与数据一致性问题，同步补齐 13 项自动化回归与模拟器验证。 |
| **2026-12-26** | **v1.5.1：真机实测反馈三项修复 + 版本升级与 Release 发布**：<br>1. **字体防缺字（永久红线）**：双字体从 205/908 字扩到各 4,035 字（GB2312 一级 + 全仓文案 + 1,739 食材名），新增 `PantryFontGuard` 运行时 `hasGlyph` 回退与 `PantryFontCoverageTest`；<br>2. **跟做语音单键开关（永久红线）**：「朗读/停止」切换，防旧回调竞态；<br>3. **AI 定制「要求或限制」输入框**：双端 `custom_note`，提示词注入 + 忌口/免辣/时长硬过滤，契约重新导出并保持空值时不发送；<br>4. **版本升级**：`versionCode 10 → 11`、`versionName 1.5.1`，同步后端 `pyproject.toml`/`uv.lock`/`main.py`/`sol_client.py` 与契约 `version`；<br>5. **GitHub Release**：发布 `v1.5.1`（V3 签名 APK）并补发能对应源码的 `v1.3.1`。 | `scripts/pantry_fonts.py`<br>`res/font/pantry_display.ttf` / `pantry_text.ttf`<br>`PantryDesign.kt` / `PantryScanScreen.kt` / `PantryPicker.kt`<br>`RecipeCookModeView.kt`<br>`Models.kt` / `MainViewModel.kt` / `RecipesScreen.kt` / `RecipeRecommendationComponents.kt`<br>`DirectResponsesGateway.kt` / `LocalBackendGateway.kt` / `ChefGateway.kt`<br>`backend/app/{main,models,safety}.py`<br>`contracts/api-v1.schema.json`<br>`build.gradle.kts` / `pyproject.toml` / `uv.lock`<br>`PantryFontCoverageTest.kt`<br>一键 USB 装机联调脚本 | 真机实测发现首页个别字缺失、语音关不掉，并需要 AI 定制支持个人要求；同版本号不能覆盖已发布的 v1.5.0，故升为 v1.5.1。 |
| **2026-12-25** | **全库深度审查加固与真机兼容修复**：<br>1. **桌面小组件兼容与 63 位稳定 ID**：将 `ShoppingWidgetReceiver` 修正为 `android:exported="true"` 以适配厂商桌面小组件枚举与刷新，引入 63 位非负 FNV-1a 稳定 `stableWidgetItemId` 避开 Glance 负数保留 ID 与 32 位哈希碰撞，补齐买齐后「点此一键入篮」引导及 R8 `ActionCallback` 构造函数保留规则；<br>2. **分享配料解析深度增强**：`SharedIngredients.parse` 扩充 `食材清单/准备食材/原料` 分节头与 `做法步骤/具体做法/详细步骤/制作过程` 停止头，支持 `食材：用量` / `食材 - 用量` / 制表符、括号纯用量展开合并（如 `西红柿（2个）`）与括号切配备注安全剥离（如 `五花肉（切块）：300克`、`生姜 3片（拍扁）`），并防止含“做法”标题误触发首行截断；<br>3. **作品展柜忌口拦截与灶台交互细节**：展柜卡片新增当前忌口/过敏原冲突提醒并禁用「再做一次」（避免报错被覆盖及误跳 Tab）；灶台未开自动连读时切步或出锅自动终止上一步残留 TTS 语音防串音；修复推荐卡缺料入清单状态未随缺料变化重置的问题；买菜、自定义忌口与记爱吃菜统一支持软键盘回车快捷连录；<br>4. **直连流式代码块校验、持久化兜底与双端 RAG 对齐**：拆分原始自然语言提取与 JSON 代码块剥离防 `response.completed` 误报错；`restoreTimers()` 冷启动消费过期计时后立即落盘；`commitPurchase` 补齐解码兜底；`DishSearchUi` 加入清单改为原地两段式反馈并清理废弃 `ShoppingListBottomSheet`；`backend/app/rag.py` 对齐 `normalize` 标题排重与主厨可选配料上下文。 | `AndroidManifest.xml`<br>`proguard-rules.pro`<br>`ShoppingWidget.kt`<br>`SharedIngredients.kt`<br>`SharedIngredientDialog.kt`<br>`PreferencesRepository.kt`<br>`DirectReply.kt`<br>`DirectResponsesGateway.kt`<br>`CookingTimerNotifier.kt`<br>`MainViewModel.kt`<br>`MainActivity.kt`<br>`ShoppingListSheet.kt`<br>`DishSearchUi.kt`<br>`ProfileSettingsScreen.kt`<br>`RecipeTasteAndShowcaseComponents.kt`<br>`RecipeCookModeView.kt`<br>`RecipeRecommendationComponents.kt`<br>`backend/app/rag.py`<br>`ShareAndWidgetTest.kt`<br>`DirectApiCompatibilityTest.kt`<br>`test_review_regression.py`<br>`test_stream_completion.py` | 消除真机厂商桌面搜不到小组件、社交平台带括号/做法步骤菜谱解析漏项、作品展柜忌口冲突空跳、灶台切步语音串音、流式代码块回答末帧误报错及双端 RAG 细节偏差。 |
| **2026-12-24** | **模拟器验证与日用修复**。通知按菜谱和步骤隔离，点击后恢复原步骤。出锅只处理所选主料和本菜计时。买菜入篮与撤销原子更新。双网关校验流式终态。加入 4×2 桌面清单、分享文字确认和离线同分时段排序。 | `CookingTimerNotifier.kt`、`MainViewModel.kt`、`PurchasedTransfer.kt`、`ShoppingWidget.kt`、`SharedIngredients.kt`、`MealRules.kt`、`ChatPolicy.kt`、`DirectResponsesGateway.kt`、`backend/app/sol_client.py` | 解决首次授权无通知、切步定位不准、误扣库存、断流误判成功和窄屏遮挡。详见[交接文档](HANDOFF.md)。 |
| **2026-12-24** | **AI 定制优先常见家常做法 & 全屏选材窗口高度修复**：<br>1. 双端新增 `customRecipePrompt` 与 `cookingActions` 校验，RAG 优先有来源完整步骤参考，后处理三档排序 + `selectRoles` 保留模型常见家常菜顺序；<br>2. `PantryPicker.kt` 全屏 `Dialog` 改为 `MATCH_PARENT` 窗口约束，避免越过系统栏高度；<br>3. 更新与补齐双端回归测试（后端 `67 passed` / Android `83 passed`）。 | `contracts/food/lingchu-rules.json`<br>`backend/app/{main,rag,safety}.py`<br>`backend/tests/test_quality.py`<br>`DirectResponsesGateway.kt`<br>`MealRules.kt` / `Models.kt`<br>`RecipeRagEngine.kt` / `SafetyFilter.kt`<br>`MainViewModel.kt` / `PantryPicker.kt`<br>`KitchenRegressionTest.kt` | 防止 AI 定制为凑齐库存硬改传统菜名做法，并修复全屏选材在 Compose 1.7 下的系统栏越界问题。 |
| **2026-12-24** | 家庭日用体验三阶段深度重构（减法 + 统一 + 灶台闭环）：<br>1. **首屏去工程化与高频闭环**：移除首页运维状态点与重复主题按钮，收敛底部推荐双按钮分叉；解除食材篮满 41 样才显示勾选框的限制（≥2 样即可随时「挑今晚用」）；买菜清单合并为「买齐一键入食材篮 + 撤销」；设置页将过敏原/忌口置顶，默认折叠「AI 服务配置」；压缩荐菜页顶部多层控件并移除主厨空态重复的第二个 `ⓘ` 按钮。<br>2. **全站统一视觉与四栏导航重构**：统一浅色暖米纸青绿 / 深色静谧松绿主题，消除双轨底栏分裂，重构为「食材 / 做菜 / 买菜 / 我的」四栏贴底导航；买菜清单升为一级 Tab、作品展柜迁入「我的」、AI 主厨降级为全站上下文浮层（跟做提问不离场）。<br>3. **灶台免手触跟做与后台计时**：新增 `CookingTimerNotifier` + `AlarmManager` 后台倒计时与到点通知提醒；跟做页默认大字「专注步」+ 折叠配料单 + 底部 54dp 三大防误触操作条 + 「出锅 1 秒清库存」弹窗，并补齐单元测试。 | `MainActivity.kt`<br>`Theme.kt`<br>`MainViewModel.kt`<br>`CookingTimerNotifier.kt`<br>`AndroidManifest.xml`<br>`PantryDesign.kt`<br>`PantryScanScreen.kt`<br>`RecipesScreen.kt`<br>`RecipeRecommendationComponents.kt`<br>`DishSearchUi.kt`<br>`RecipeCookModeView.kt`<br>`ChefChatScreen.kt`<br>`ProfileSettingsScreen.kt`<br>`ShoppingListSheet.kt`<br>`LingChuCoreUnitTest.kt`<br>`PROJECT_REPORT.md` | 彻底消除多版本累加造成的视觉割裂、极客门槛、首屏冗余与灶台操作不便，回归家庭日常做饭最短闭环。 |
| **2026-12-09** | 界面文案减负与独立介绍组件抽离：<br>1. 新增独立通用介绍组件 `FeatureInfoComponents.kt`（`FeatureInfoButton` + `FeatureInfoDialog` + `FeatureGuideItem`）；<br>2. 大幅精简「识材」「菜谱」「AI 主厨」「设置」及「买菜清单」的冗余副标题、空态长段说明与输入提示；<br>3. 将 RAG 说明、安全硬过滤、30% 偏好权重、搭配模式、AI 主厨会话机制及网关/隐私指南统一收纳进各页 `ⓘ` 介绍弹窗，并顺手消除 `Icons.Filled.MenuBook` 弃用警告。 | `FeatureInfoComponents.kt`<br>`PantryScanScreen.kt`<br>`RecipesScreen.kt`<br>`RecipeRecommendationComponents.kt`<br>`RecipeTasteAndShowcaseComponents.kt`<br>`RecipeCookModeView.kt`<br>`ChefChatScreen.kt`<br>`ProfileSettingsScreen.kt`<br>`ShoppingListSheet.kt`<br>`PROJECT_REPORT.md` | 减少主界面文字干扰，提升清爽度与首屏信息密度，同时保留完整规则与引导可按需查看。 |
| **2026-12-09** | 清理剩余 P2 优化项：<br>1. `StepTimerState` 新增 `remainingMillis` 与 `StepTimerLogic`，暂停与微调保留亚秒精度；<br>2. 将 `ProfileSettingsScreen` 连接配置草稿上移至 `MainViewModel.connectionDraft`，防切页丢失未保存输入；<br>3. 为展柜打卡回调增加 `activeDetailSessionId` 守卫，加固 TTS 异步回调销毁状态校验，并将 `RecipesScreen.kt` 拆分为推荐、跟做、爱吃与展柜模块化文件；<br>4. 后端推荐路径补齐 `describe_preference_match`，与前端对齐输出 `preference_match`；<br>5. 补齐双端回归测试并撰写 `PROJECT_REPORT.md`。 | `MainViewModel.kt`<br>`ProfileSettingsScreen.kt`<br>`RecipesScreen.kt`<br>`RecipeRecommendationComponents.kt`<br>`RecipeCookModeView.kt`<br>`RecipeTasteAndShowcaseComponents.kt`<br>`backend/app/rag.py`<br>`backend/app/main.py`<br>`LingChuCoreUnitTest.kt`<br>`test_contracts_and_safety.py`<br>`PROJECT_REPORT.md` | 消除 ChatGPT 审查留存的非阻塞 P2 隐患，提升计时精准度、页面状态稳定性、组件可维护性及双端响应一致性。 |
| **2026-12-06** | `v1.3.1` 提速与安全加固：API 直连极速/深度切换、协议探测持久化、精简 RAG 注入与输出、全库 P1 安全/持久化/流式中断修复，并构建发布双版本 APK 与发起 GitHub PR #1。 | `DirectResponsesGateway.kt`<br>`LocalBackendGateway.kt`<br>`CredentialStore.kt`<br>`PreferencesRepository.kt`<br>`SafetyFilter.kt`<br>`RecipeRagEngine.kt`<br>`backend/app/safety.py`<br>`backend/app/rag.py`<br>`backend/app/main.py` | 降低手机直连延迟，消除过敏原绕过、凭据损坏及流式连接泄漏隐患。 |
| **2026-12-05** | `v1.3.0` 离线 RAG、补料解锁与「爱吃」口味画像落地：接入 HowToCook 374 道食谱库、手动删除不喜欢菜谱及换一批避重。 | `scripts/build_howtocook_kb.py`<br>`recipes_kb.json`<br>`RecipeRagEngine.kt`<br>`backend/app/rag.py` | 增强真实配比与火候参考，支持补料解锁新菜及个性化口味加权。 |
