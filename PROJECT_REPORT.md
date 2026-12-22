# 「灵厨 (LingChu)」项目汇报文档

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
        UI_Tabs["四大主页面<br/>PantryScanScreen / RecipesScreen / ChefChatScreen / ProfileSettingsScreen"]
        UI_Recipes["食谱模块化组件<br/>RecipeRecommendationComponents / RecipeCookModeView / RecipeTasteAndShowcaseComponents"]
        UI_Dock["MainActivity & ShoppingListSheet<br/>胶囊底栏与全局买菜清单抽屉"]
        VM["MainViewModel<br/>状态机 · 毫秒级计时器 · 配置草稿 · 详情会话守卫"]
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
| `MainActivity.kt` | 应用主入口，承载 21st.dev 渐变网格背景、深浅主题适配、悬浮胶囊底栏与全局买菜清单弹窗调度。 |
| `ui/MainViewModel.kt` | 全局状态中心：管理食材清单、推荐流、毫秒级精度步骤倒计时（`StepTimerLogic`）、TTS 提示音/振动、连接配置草稿（`ConnectionConfigDraft`）、详情会话 ID 守卫（`activeDetailSessionId`）及多会话问答状态机。 |
| `ui/screens/PantryScanScreen.kt` | 拍照/选图识材页面，支持图片压缩上传、手动增删改食材、快速勾选常见备菜及触发菜谱生成。 |
| `ui/screens/RecipesScreen.kt` | 食谱主入口，协调「推荐 / 爱吃 / 展柜」三段式切换，并绑定详情页会话 ID 防止异步回调误关新页面。 |
| `ui/screens/RecipeRecommendationComponents.kt` | 荐菜列表核心卡片组件：餐桌组合模式选择与换菜卡、已选餐桌汇总卡（`MealComboTrayCard`）、火候徽章（`HeatLevelBadge`）、单菜 Bento 卡（`RecipeBentoCard`）及骨架屏。 |
| `ui/screens/RecipeCookModeView.kt` | 沉浸式大字防息屏跟做视图：包含步进进度条、中文 TTS 朗读（带销毁状态竞态校验）、毫秒精度倒计时与火力微调、AI 主厨悬浮求助及作品展柜打卡弹窗。 |
| `ui/screens/RecipeTasteAndShowcaseComponents.kt` | 「爱吃」口味画像与手动记菜管理卡片，以及「作品展柜」成品拍照打卡记录展示卡片。 |
| `ui/screens/ChefChatScreen.kt` | AI 主厨流式问答页，支持按菜品隔离的多会话历史切换、中断续传与重试。 |
| `ui/screens/ProfileSettingsScreen.kt` | 主题切换、AI 网关双模配置（绑定 ViewModel 草稿防切页丢失）、实时测活及过敏原/忌口/厨具档案管理。 |
| `ui/components/ShoppingListSheet.kt` | 全局买菜清单底部抽屉，支持缺料聚合、已购下沉与分享文本导出。 |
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
  Set-Location '<repo>/backend'; uv run pytest -v
  ```
- **实测结果**：`10 passed`（10/10 全部通过）。

### 4.2 Android 单元测试与 Debug 编译（`android/app/src/test/java/com/lingchu/aichef/LingChuCoreUnitTest.kt`）
- **覆盖场景**：
  - 推荐响应反序列化与 `Responses` / `Chat Completions` 协议及流式事件（含 `finish_reason=stop/length/content_filter`）解析；
  - 安全过滤词边界、衍生词异写与全角规范化、RAG 预过滤覆盖 `quantities` 字段；
  - 端点校验器 HTTPS 与私有局域网子网限制；
  - 菜谱与步骤 ID 去重、`RecipeNormalizer` 备菜/爆香/快炒真实耗时清洗与火候提取；
  - 收藏、买菜清单合并去重、多会话隔离、作品展柜评分钳位与 `MealComboMutations` 整桌汇总；
  - `StepTimerLogic` 亚秒级暂停/续跑/微调精度保留与到点状态切换；`ConnectionConfigDraft` 密钥脱敏与配置转换。
- **执行命令**：
  ```powershell
  subst L: '<repo>/android'
  try {
    $env:JAVA_HOME = '<JDK17_HOME>'
    $env:ANDROID_HOME = '<ANDROID_SDK>'
    $env:GRADLE_USER_HOME = '<GRADLE_USER_HOME>'
    Set-Location 'L:\'
    .\gradlew.bat testDebugUnitTest assembleDebug
  } finally {
    Set-Location '<workspace_root>'
    subst L: /D
  }
  ```
- **实测结果**：`testDebugUnitTest` 与 `assembleDebug` 均 `BUILD SUCCESSFUL`（退出码 `0`）。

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
| **2026-12-09** | 界面文案减负与独立介绍组件抽离：<br>1. 新增独立通用介绍组件 `FeatureInfoComponents.kt`（`FeatureInfoButton` + `FeatureInfoDialog` + `FeatureGuideItem`）；<br>2. 大幅精简「识材」「菜谱」「AI 主厨」「设置」及「买菜清单」的冗余副标题、空态长段说明与输入提示；<br>3. 将 RAG 说明、安全硬过滤、30% 偏好权重、搭配模式、AI 主厨会话机制及网关/隐私指南统一收纳进各页 `ⓘ` 介绍弹窗，并顺手消除 `Icons.Filled.MenuBook` 弃用警告。 | `FeatureInfoComponents.kt`<br>`PantryScanScreen.kt`<br>`RecipesScreen.kt`<br>`RecipeRecommendationComponents.kt`<br>`RecipeTasteAndShowcaseComponents.kt`<br>`RecipeCookModeView.kt`<br>`ChefChatScreen.kt`<br>`ProfileSettingsScreen.kt`<br>`ShoppingListSheet.kt`<br>`PROJECT_REPORT.md` | 减少主界面文字干扰，提升清爽度与首屏信息密度，同时保留完整规则与引导可按需查看。 |
| **2026-12-09** | 清理剩余 P2 优化项：<br>1. `StepTimerState` 新增 `remainingMillis` 与 `StepTimerLogic`，暂停与微调保留亚秒精度；<br>2. 将 `ProfileSettingsScreen` 连接配置草稿上移至 `MainViewModel.connectionDraft`，防切页丢失未保存输入；<br>3. 为展柜打卡回调增加 `activeDetailSessionId` 守卫，加固 TTS 异步回调销毁状态校验，并将 `RecipesScreen.kt` 拆分为推荐、跟做、爱吃与展柜模块化文件；<br>4. 后端推荐路径补齐 `describe_preference_match`，与前端对齐输出 `preference_match`；<br>5. 补齐双端回归测试并撰写 `PROJECT_REPORT.md`。 | `MainViewModel.kt`<br>`ProfileSettingsScreen.kt`<br>`RecipesScreen.kt`<br>`RecipeRecommendationComponents.kt`<br>`RecipeCookModeView.kt`<br>`RecipeTasteAndShowcaseComponents.kt`<br>`backend/app/rag.py`<br>`backend/app/main.py`<br>`LingChuCoreUnitTest.kt`<br>`test_contracts_and_safety.py`<br>`PROJECT_REPORT.md` | 消除 ChatGPT 审查留存的非阻塞 P2 隐患，提升计时精准度、页面状态稳定性、组件可维护性及双端响应一致性。 |
| **2026-12-06** | `v1.3.1` 提速与安全加固：API 直连极速/深度切换、协议探测持久化、精简 RAG 注入与输出、全库 P1 安全/持久化/流式中断修复，并构建发布双版本 APK 与发起 GitHub PR #1。 | `DirectResponsesGateway.kt`<br>`LocalBackendGateway.kt`<br>`CredentialStore.kt`<br>`PreferencesRepository.kt`<br>`SafetyFilter.kt`<br>`RecipeRagEngine.kt`<br>`backend/app/safety.py`<br>`backend/app/rag.py`<br>`backend/app/main.py` | 降低手机直连延迟，消除过敏原绕过、凭据损坏及流式连接泄漏隐患。 |
| **2026-12-05** | `v1.3.0` 离线 RAG、补料解锁与「爱吃」口味画像落地：接入 HowToCook 374 道食谱库、手动删除不喜欢菜谱及换一批避重。 | `scripts/build_howtocook_kb.py`<br>`recipes_kb.json`<br>`RecipeRagEngine.kt`<br>`backend/app/rag.py` | 增强真实配比与火候参考，支持补料解锁新菜及个性化口味加权。 |
