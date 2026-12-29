# 项目交接文档（HANDOFF）

> 2026-12-29 23:10（UTC+8） · `main` · [v1.5.2](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.2)（`versionCode 12`） · 版本代码基线 `03f9976`。本版由 `v1.5.1` 的源码和 `LC-61` 至 `LC-65` 修复构建，使用原应用 ID 和原签名。接手先核对 `git status --short`、[任务清单](TODO.md) 和 [评审复测记录](docs/verification-2026-12-26-product-review.md)。

### v1.5.2 正式包验收 · LC-66

- `release/LingChu-v1.5.2.apk`，Android 10 及以上，包名 `com.lingchu.aichef`。`apksigner` 验证新旧 V3 签名有效，签名证书 SHA-256 一致。APK 的 SHA-256 为 `6a346aaeb9651035340d4d00a4418e51c64008859d98235302430484320da427`。
- Android 119 项、后端 76 项全部通过。Debug Lint 0 错误、1 条提示。`assembleRelease` 启用 R8。后端锁文件和导出契约已核对。图库有 897 张图片，两套内置字体均覆盖要求的 4,035 个字符。USB 脚本优先选取新版。签名材料与 R8 映射仅保留在本地。
- 在隔离的 Android 15 模拟器安装与上版 GitHub 附件摘要一致的 `v1.5.1`，写入样本后通过 `adb install -r` 升级。首次安装时间未变，版本代码从 11 升至 12。鸡蛋和西红柿、土豆等 3 项买菜清单、西红柿鸡蛋汤收藏、免辣和忌口香菜均保留。
- 断网复验两个做菜入口的首道菜与匹配信息，勾选黄瓜、入篮再撤销，核对原顺序和勾选数。西红柿鸡蛋汤在第 2 步强制停止应用，重开后从「继续做」恢复到原步骤。
- 下一步按 `LC-53` 在真机复验字体、语音开关、定制要求与锁屏响铃。本轮未操作实体手机或请求外部模型，预览包的历史记录单列如下。

### 评审阶段的独立预览包

- 本地预览包和完整补丁位于 `android/build/previews/`，文件名分别为 `LingChu-review-20261226-preview.apk` 和 `LingChu-review-20261226-c2dc0fc.patch`。补丁已用干净基线试应用，含 5 个新增文件。两者均未纳入 Git，清理构建目录前请留意。

### 之前的已发布基线

- 2026-12-25，在 `931be84`（代码 [`febc5a1`](https://github.com/phhde2006/lingchu-ai-chef/commit/febc5a1cedd8e377cb8bcdd24e996a26acf84704)）基线之上完成全库审查加固与体验修复。2026-12-26 起版本升为 **`v1.5.1` / `versionCode 11`**（`v1.5.0` 的已发布 Release 保持不动），并补发 GitHub Release：`v1.5.1`（含 V3 正式签名 APK）与可对应源码的 `v1.3.1`。
- [模拟器验证记录](docs/verification-2026-12-24-emulator.md) 区分了 Android 13 / 17 模拟器、本机测试签名和真实手机、正式签名的验收范围。2026-12-26 已补做 iQOO Z9 Turbo+（Android 16 / OriginOS 6）正式签名 V3 包覆盖安装实测，范围与未覆盖项见第 2 节。
- 发布基线回归为后端 **76 项**、Android **106 项**，失败和跳过均为 0，Debug 与 Release（R8，V3 签名）构建通过，Lint 0 错误（9 条既有提示）。图库仍为 897 张、1,739 个名称、318/324（98.15%）。
- 2026-12-26 真机实测后新增两条**永久红线**（用户明确要求后续不得再改）：① 前端内置字体不得缺字；② 跟做每步语音按钮必须是「按一下朗读、再按一下停止」的单键开关。见第 9 节。
- 提交仅含源码、资源、测试、工作流和文档。真实凭据、签名材料、`local.properties`、APK 和 R8 映射均不入库。

> 历史参考：[v1.5.0 合并验证](docs/verification-1.5-local.md) · [原开发版验证](docs/verification-1.5.md) · [已发布 v1.5.0 Release](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.0)

---

## 1. 项目当前目标

将「灵厨 (LingChu)」从多版本累加的工程化界面收敛为**面向自己与家人日常做饭顺手度优先**的家庭厨房助手：由管理员一次性帮家人配好 API，日常使用做到视觉统一、入口极简、做减法、灶台单手大字免误触跟做与后台倒计时闭环，并在真机实测与缺陷修复后推进后续系统生态集成（小组件/分享面板）。

---

## 2. 本轮实际完成的工作

### 2026-12-26 评审修复 · LC-61 至 LC-65

- [产品评审稿](docs/product-decision-2026-12-25.md) 对应 v1.5.0 开发态。在 `c2dc0fc` 上复现了回旧窗口丢 3 样食材与底栏误报无菜，均已修复。现在多窗口订阅食材篮，按行提交，两处做菜入口共用离线查询。
- 买菜勾选不移位，底部入篮、顶部更多菜单，撤销保留顺序。空篮搜菜可加主料，入单状态取自真实清单。清单放不下整份缺料时不部分写入。
- 跟做不依赖计时也能在重启后继续。进度入口复用首页标题区，出锅或主动移除即清除。跨步可见剩余时间，点击可返回计时步骤。拒绝通知不反复弹窗。模拟器允许通知时，熄屏后有到点通知，点回第 3 步。实体机扬声器、精度与省电限制仍待验。
- 菜卡显示实际用料和缺量。保留来源、未试做与可展开的调味和编号。仅在其他条件均满足时给出最多额外 5 分钟的单菜选择。AI 失败保留配餐目标，跟做问答可读本步原文。
- [复测记录和 720 次样本查询](docs/verification-2026-12-26-product-review.md) 列明命令、范围和限制。未改菜库、AI 评分、接口、签名、正式安装包、版本或发布工作流。

### v1.5.1 发布前的工作

- `[已实现且已测试]` **2026-12-26 真机实测反馈修复（三项，单测通过；重新打的包尚未回装真机复验）**：
  - **字体缺字根治（永久红线）**：真机识材页出现「灵厨 / 看看能做什么 / 问主厨 / 挑今晚用 / 配置需修复」个别字空白。根因是 Compose 对 `FontFamily(Font(R.font.*))` 中缺失的字形直接显示空白、不回退系统字体，而旧 `pantry_display.ttf` 仅 205 字、`pantry_text.ttf` 仅 908 字。处理：`scripts/pantry_fonts.py` 重新子集化官方 Noto Serif SC（OFL-1.1），两个字体各含 **4,035 字**（GB2312 一级 3,755 常用字 + 全仓 `.kt` 中文 + 1,739 食材名 + `home-recipes.json` + 规则 + 标点 ASCII），字重 `710` / `555`；新增运行时 `PantryFontGuard`（`pantryTitleFor` / `pantryTextFor`，`Paint.hasGlyph` + 码点缓存），超出字集的罕见字自动回退系统中文字体；新增 `PantryFontCoverageTest`（纯 `ByteBuffer` 解析 `cmap` Format 4/12 与 `OS/2` 字重，不依赖 `java.awt`，本地与 CI 均可跑）作为构建门禁。涉及 `PantryDesign.kt`、`PantryScanScreen.kt`、`PantryPicker.kt`。
  - **跟做语音单键开关（永久红线）**：`RecipeCookModeView.kt` 的「专注步」与「全览」语音按钮由「只能重读」改为开关：按一下朗读（图标 `VolumeUp`，文案「朗读」），再按一下立即 `stop()`（高亮「停止」，`VolumeOff`）。用 `StepSpeechToggleState` + 递增 `utteranceSeq` + `AtomicReference` 防旧回调覆盖新状态，自动连读触发的朗读同样可被关掉。
  - **AI 定制「要求或限制」输入框**：`做菜 → AI 定制` 新增选填框（≤120 字，如「少油免辣、不放香菜、给老人小孩吃」，带清除按钮与键盘 Done 提交，按钮文案随之变为「按新要求生成」）。双端 `custom_note` / `customNote` 字段（`models.py`、`Models.kt`），Android 端用 `@EncodeDefault(NEVER)` 在为空时不序列化，旧后端与 `contracts/fixtures/recommend.json` 保持兼容；`CustomNoteResolver`（`Models.kt`）与 `resolve_custom_note`（`backend/app/safety.py`）在提示词中注入要求，并**硬执行**临时忌口（不吃/不放/不要/去掉/忌口…）、免辣（改 `spiceLevel="免辣"` 并排除辣味食材）与「N 分钟内」时长上限，忽略「太油/太咸」等非食材形容词以免误拦食用油。`contracts/api-v1.schema.json` 已重新导出。
  - **验证结果**：后端 `uv lock --check --offline` + `uv run --frozen pytest -q` → `76 passed`；Android `testDebugUnitTest assembleDebug lintDebug assembleRelease` → `106 passed, 0 failed, 0 skipped`，Lint `0 errors, 9 warnings`；Release 包 `apksigner verify` 仅 V3 通过，证书 SHA-256 前缀 `ee39511b`，与已装 `v1.3.1` 同证书。**该包做完后手机已拔线，三项修复尚未装机复验。**
- `[已实现且已测试]` **2026-12-26 真机（iQOO Z9 Turbo+，`V2417A`，Android 16 / OriginOS 6）正式签名 V3 包实测**（第一版 Release 包）：
  - 同证书 `adb install -r` 覆盖安装与强停后，DataStore 食材篮完整保留；R8 `mapping.txt` 中 `PersistedIngredient$$serializer`、`ActionCallbackBroadcastReceiver` 均在。
  - OriginOS 桌面（`com.bbk.launcher2`）能枚举 `ShoppingWidgetReceiver`（`zombie=false`）；系统登记了 `MainActivity` 接收 `ACTION_SEND text/plain`。
  - 四栏底栏、AI 主厨浮层、「挑今晚用」、离线推荐、`ACTION_SEND` 多行菜谱（`胡萝卜（去皮切丝）：1根`、`小葱（2根）`）导入、买菜勾选入篮与跨标签撤销均正常。
  - 跟做：`FLAG_KEEP_SCREEN_ON` 生效、22sp 专注步 ↔ 全览、Android 16 通知权限与准时提醒授权、`AlarmManager` 闹钟与通知发布/移除无崩溃、出锅弹窗只列主料并跳过油盐、完成后通知清除。
  - 用户自行在手机配置自定义 HTTPS 直连并校验通过（`Responses` 协议，延迟约 2.8 秒；网关域名按约定不入库）。
  - **未覆盖**：锁屏/息屏真实响铃、真实微信/备忘录分享源、桌面小组件放置后点击、真实模型下的主厨问答与两轮搜菜（手机在这些步骤前被拔线）。
- `[已实现且已测试]` **2026-12-25 全库审查修复与优化（`LC-58` & 二次深度审查加固）**：
  - **小组件导出、63 位非负稳定 ID 与买齐入篮闭环**：将 `AndroidManifest.xml` 中 `ShoppingWidgetReceiver` 修正为 `android:exported="true"` 以兼容真机厂商桌面枚举与 `APPWIDGET_UPDATE` 投递；`ShoppingWidget.kt` 为 Glance `LazyColumn` 引入 63 位非负 FNV-1a 稳定 `stableWidgetItemId`（避开 Glance 负数保留 ID 区间并消除 32 位哈希碰撞风险），且在待买全部勾完且有已购项时显示「已买齐 N 项，点此一键入篮 ›」；`proguard-rules.pro` 显式保留 `ActionCallback` 无参构造函数防 R8 反射失败。
  - **真实社交菜谱分享格式与括号备注兼容**：`SharedIngredients.kt` 扩充 `食材清单/准备食材/原料/腌料` 等分节头与下厨房/小红书常见的 `做法步骤/具体做法/详细步骤/制作过程` 停止规则，支持 `西红柿：2个`、`牛腩 - 500克`、`土豆\t2个` 格式（保留 `1-2根` 数字区间），并将括号内的纯用量（如 `西红柿（2个）`）展开保留以便同单位合并、将括号切配备注（如 `五花肉（切块）：300克`、`生姜 3片（拍扁）`）安全剥离防漏项与名称污染；`SharedIngredientDialog.kt` 明确主次按钮视觉层级；`MainActivity.onNewIntent` 补齐 `setIntent(intent)`。
  - **作品展柜忌口安全对齐与灶台体验细节加固**：`ProfileSettingsScreen.kt` 与 `RecipeTasteAndShowcaseComponents.kt` 为作品展柜卡片补齐当前过敏原/忌口冲突横幅提醒并禁用「再做一次」，`MainViewModel.openRecipeDetail()` 返回布尔结果避免冲突时误跳 Tab 且报错被覆盖；`RecipeCookModeView.kt` 在未开自动连读时切步或点击「出锅完成」自动终止上一步未读完的手动 TTS 语音防串音；`RecipeRecommendationComponents.kt` 修复推荐卡「缺料入清单」状态未随缺料列表变化重置的问题；为买菜页手动加项、自定义过敏原/忌口与记爱吃菜弹窗统一补齐软键盘 `ImeAction.Done` 回车连录。
  - **直连流式代码块末帧校验、持久化兜底与双端 RAG 对齐**：`DirectReply.kt` 与 `DirectResponsesGateway.kt` 将原始自然语言提取与 JSON 代码块剥离解耦，修复流式回答含 ```` ``` ```` 代码块时在 `response.completed` 末帧误报“模型返回的正文前后不一致”的问题；`MainViewModel.restoreTimers()` 消费冷启动过期计时后立即落盘，`CookingTimerNotifier.finish()` 补齐渠道兜底，`PreferencesRepository.commitPurchase()` 补齐清单解码异常兜底；`DishSearchUi.kt`「加入清单」改为原地两段式反馈并清理废弃 `ShoppingListBottomSheet`；`backend/app/rag.py` 对齐 `exclude_titles` 的 `normalize()` 规范化排重及主厨问答 RAG 的口味/做法加分与 `可选：...` 配料上下文。
  - **验证结果**：后端 `uv lock --check --offline` + `uv run --frozen pytest -q` -> `75 passed, 0 failed`；Android `testDebugUnitTest assembleDebug lintDebug` -> `103 passed, 0 failed, 0 skipped`，Lint `0 errors, 9 warnings`；图库 `318/324`（`98.15%`）。
- **2026-12-24 模拟器验证与生态功能合入（`febc5a1`）**：
  - 修复首次授权后不显示倒计时、点通知未定位原步骤、出锅后留下闹钟等问题。确认出锅只处理本餐所选主料，取消展柜保存不扣库存。买菜入篮与清单删除原子写入，撤销跨标签可用。
  - 修复 320 dp、1.6 倍字号的遮挡和问答重试滚动。双网关识别错误终态，末帧只追加未交付的正文，超长回答可重试。自定义路径与两轮搜菜通过本地模拟上游抽查。
  - 增加 4×2 Glance 买菜清单、系统分享文字确认、仅影响离线同分项的时段排序。
  - 新增的工作流通过本地 `actionlint` 校验与 [GitHub Actions 回归](https://github.com/phhde2006/lingchu-ai-chef/actions/runs/51597081893)。

### 截至 `06063ae` 的历史交接记录

- `[已实现且已测试]` **批次一：首屏去工程化与日常闭环减法**：
  - 移除识材页顶栏运维状态胶囊与重复日夜主题按钮；底部 `RecommendBar` 收敛为主按钮「看看能做什么（N）」+ 轻量次按钮「AI 定制」。
  - 解除食材篮满 41 样才出现勾选框的限制，≥2 样即可点「挑今晚用」随时勾选/排除今晚食材。
  - 买菜清单合并「已购入篮 + 清已购」为 `transferPurchasedToBasket()` 一键入篮并支持 `undoTransferPurchased()` 撤销。
  - 「我的」页将过敏原、忌口、口味与时长、厨具置顶首屏，「AI 服务配置」默认折叠为单行摘要卡。
  - 搜菜框收进做菜顶栏搜索图标按需展开，移除重复 `MealRoute` 切换条与空态第二个重复 `ⓘ` 按钮。
  - **验证方式**：Android JVM 单元测试 + Debug 编译 + Lint（`testDebugUnitTest assembleDebug lintDebug`）-> `BUILD SUCCESSFUL`，`82 passed, 0 failed, 0 skipped`，Lint `0 Error`。
- `[已实现且已测试]` **批次二：全站视觉统一与四栏导航重构**：
  - `Theme.kt` 统一全站为浅色暖米纸青绿（`#FBF7EF` / `#185C38`）与深色静谧松绿（`#141F1A` / `#7FD4A3`），消除识材页与其余页面的视觉割裂。
  - `MainActivity.kt` & `MainViewModel.kt` 删除双轨底栏分裂，统一为稳固贴底四栏 `LingChuBottomBar`（`食材 / 做菜 / 买菜 / 我的`）；买菜升为一级 Tab（`ShoppingTabScreen`），作品展柜迁入「我的」页双段切换，AI 主厨降级为全站上下文 `ModalBottomSheet` 浮层（`showChefSheet`，跟做提问不离场）。
  - **验证方式**：`LingChuCoreUnitTest.cookedInventoryMutationsAndFourTabNavigationWorkAsExpected` + `assembleDebug` + `lintDebug` -> 全部通过。
- `[已实现且已测试]` **批次三：灶台免手触跟做、后台计时与出锅闭环（真机通知/闹钟/权限/出锅弹窗已于 2026-12-26 实测；锁屏真实响铃待补）**：
  - 新增 `CookingTimerNotifier.kt`（含 `CookingTimerAlarmReceiver`）及 `AndroidManifest.xml`（`POST_NOTIFICATIONS`、`launchMode="singleTop"`、非导出 Receiver）：运行中推送 `Chronometer` 实时倒数通知，后台/锁屏通过 `AlarmManager.setAndAllowWhileIdle` 到点触发闹铃与震动；所有 `notify()` 显式捕获 `SecurityException`。
  - `RecipeCookModeView.kt` 默认提供 22sp 大字「专注步」模式（可一键切回「全览」）、顶部可折叠配料单、底部常驻 54dp 防误触操作条（`上一步 / 问主厨 / 下一步或出锅完成`）、Android 13+ 首次计时温和申请通知权限及「出锅 1 秒清库存」弹窗 `FinishCookingInventoryDialog`。
  - `MainViewModel.kt` 新增 `CookedInventoryMutations.findUsedBasketIngredients`（基于 `SafetyFilter.isDefaultPantryStaple` 跳过常备油盐调料）与 `consumeIngredientsFromBasket`。
  - **状态说明**：纯逻辑单测与编译/Lint 已通过；真机（iQOO Z9 Turbo+）已实测 22sp 专注步、Android 16 通知权限、`AlarmManager` 闹钟登记与通知发布/移除、出锅弹窗；锁屏/息屏状态下的真实响铃尚未听验（见 `TODO.md` `LC-53`）。
- `[已实现且已测试]` **AI 定制优先常见家常做法与全屏选材窗口修复（`8f07edd`）**：
  - 双端 `contracts/food/lingchu-rules.json`、`backend/app/{main,rag,safety}.py` 与 Android `data/`、`MainViewModel.kt` 对齐 `customRecipePrompt` 与 `cookingActions` 校验；AI 定制保留模型常见家常菜顺序（`customRecipeRank` / `custom_recipe_rank` + `selectRoles`），离线推荐继续按主料覆盖率排序。
  - `PantryPicker.kt` 修复全屏 `Dialog` 在 Compose 1.7 下测量越过系统栏高度的问题。
  - **验证方式**：`backend/tests/test_quality.py`（`67 passed`）与 Android `KitchenRegressionTest.customRecipeRankAndRoleSelectionPreserveCommonOrder`（`83 passed`，Lint `0 Error`）。
- `[已实现且已测试]` **跨端回归与数据基线核对**：
  - 后端 `uv run --frozen pytest -q` -> `67 passed, 0 failed`（1 条既有 Starlette 弃用警告）。
  - `python scripts/pantry_coverage.py` -> `897` 张图、`1,739` 名称、`318/324`（`98.15%`）。

---

## 3. 当前准确进度

| 模块 / 阶段 | 当前状态 | 准确说明 |
|---|---|---|
| LC-61 至 LC-65 评审修复 | `[已实现且已测试]` | 已纳入 `v1.5.2` 正式包，模拟器覆盖升级结果见 LC-66。真实设备和外部服务另行验收 |
| v1.5.1 发布基线 | `[已实现且已测试]` | Android 106 项通过，Debug / Release 构建与 Lint 均 0 错误 |
| 前端字体防缺字（红线） | `[已实现且已测试]` | 4,035 字双字重 + 运行时回退 + `PantryFontCoverageTest` 门禁；真机复验待回装新包 |
| 跟做语音单键开关（红线） | `[已实现且已测试]` | 单测覆盖开→关与旧回调竞态；真机复验待回装新包 |
| AI 定制「要求或限制」输入框 | `[已实现且已测试]` | 双端提示词注入与硬过滤单测通过，契约夹具兼容；真机复验待回装新包 |
| 后端服务与双端契约/安全规则 | `[已实现且已测试]` | Python FastAPI 后端 `76` 项离线测试全过，图库覆盖率 `318/324` |
| 三批次重构真机实测与 Release 打包 | `[已实现且已测试]`（锁屏响铃除外） | 正式签名 V3 包已在真机覆盖安装并实测四栏、跟做、通知权限与闹钟、出锅弹窗；锁屏真实响铃仍待补测（`LC-53`） |
| 真实模型与自定义 API 真机联调 | `[已实现-未验证]` | 自定义 HTTPS 直连已在真机校验通过（`LC-50` 部分完成）；真实模型下的主厨流式问答与两轮搜菜（`LC-46`、`LC-14`）未跑 |
| 桌面小组件 / 系统分享 | `[已实现-未验证]` | 真机已确认厂商桌面枚举到小组件、系统登记分享入口、`adb` 模拟分享导入正确；放置后点击与真实微信/备忘录分享源待测 |
| 离线时段排序与窄屏适配 | `[已实现且已测试]` | 同分排序有单测，320 dp × 1.6 倍字号经模拟器抽查 |

---

## 4. 修改过的文件及修改内容

- 本轮食材与购物改动集中在 `PantryChange.kt`、`PreferencesRepository.kt`、`Models.kt`、`PurchasedTransfer.kt`、`ShoppingListSheet.kt`。回归见 `PantrySyncTest.kt`。
- 入口、离线定制与菜卡改动见 `MainActivity.kt`、`MainViewModel.kt`、`RecipeRagEngine.kt`、`RecipePortions.kt`、`RecipesScreen.kt`、`RecipeRecommendationComponents.kt`、`DishSearchUi.kt`。
- 续做和问答涉及 `CookingProgress.kt`、`ContinueCooking.kt`、`PantryDesign.kt`、`PantryScanScreen.kt`、`RecipeCookModeView.kt`、`ChatPolicy.kt`、`ChefChatScreen.kt`。回归见 `CookingFlowTest.kt`。

2026-12-26 追加修改：`scripts/pantry_fonts.py`、`res/font/pantry_display.ttf`、`res/font/pantry_text.ttf`、`PantryDesign.kt`、`PantryScanScreen.kt`、`PantryPicker.kt`（字体）；`RecipeCookModeView.kt`（语音开关）；`Models.kt`、`MainViewModel.kt`、`RecipesScreen.kt`、`RecipeRecommendationComponents.kt`、`ChefGateway.kt`、`LocalBackendGateway.kt`、`DirectResponsesGateway.kt`、`backend/app/{main,models,safety}.py`、`contracts/api-v1.schema.json`（定制要求）；新增 `PantryFontCoverageTest.kt`，补充 `backend/tests/test_review_regression.py` 与 `DirectApiCompatibilityTest.kt`。

本轮在 `febc5a1` 之上修改了 `AndroidManifest.xml`、`proguard-rules.pro`、`ShoppingWidget.kt`、`SharedIngredients.kt`、`SharedIngredientDialog.kt`、`PreferencesRepository.kt`、`DirectReply.kt`、`DirectResponsesGateway.kt`、`CookingTimerNotifier.kt`、`MainViewModel.kt`、`MainActivity.kt`、`ShoppingListSheet.kt`、`DishSearchUi.kt`、`ProfileSettingsScreen.kt`、`RecipeTasteAndShowcaseComponents.kt`、`RecipeCookModeView.kt`、`RecipeRecommendationComponents.kt`、`backend/app/rag.py` 以及测试文件 `ShareAndWidgetTest.kt`、`DirectApiCompatibilityTest.kt`、`backend/tests/test_review_regression.py`、`backend/tests/test_stream_completion.py`。契约和 `LICENSE` 未动。

### 基线文件与历史验证

| 文件路径 | 变更类型 | 修改内容摘要 | 状态 |
|---|---|---|---|
| `android/app/src/main/AndroidManifest.xml` | 修改 | 新增 `POST_NOTIFICATIONS`、`launchMode="singleTop"` 及非导出 `CookingTimerAlarmReceiver` 注册 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/data/CookingTimerNotifier.kt` | 新增 | 后台倒计时常驻 `Chronometer` 通知、`AlarmManager` 到点提醒与 `SecurityException` 降级 | `[已实现且已测试]`（锁屏响铃待补） |
| `android/app/src/main/java/com/lingchu/aichef/MainActivity.kt` | 修改 | 重构为稳固四栏贴底导航（`食材/做菜/买菜/我的`）及全站上下文 AI 主厨浮层 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/theme/Theme.kt` | 修改 | 统一全站为浅色暖米纸青绿与深色静谧松绿视觉主题 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/MainViewModel.kt` | 修改 | 新增 `AppTab.SHOPPING`、`showChefSheet`、`transferPurchasedToBasket`、`undoTransferPurchased`、`CookedInventoryMutations` 及计时通知联动 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/components/ShoppingListSheet.kt` | 修改 | 升级 `ShoppingTabScreen` 一级买菜页，合并「已购入篮 + 清已购」并带撤销条 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/PantryDesign.kt` | 修改 | 移除顶栏运维胶囊与重复主题按钮，收敛底部 `RecommendBar` 主次按钮 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/PantryScanScreen.kt` | 修改 | 解除 41 样限制，≥2 样即可点「挑今晚用」随时勾选/排除今晚食材 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/RecipesScreen.kt` | 修改 | 精简顶栏与按需搜索展开，移除冗余 `MealRoute` 切换条与展柜 Tab（迁至「我的」） | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/RecipeRecommendationComponents.kt` | 修改 | 精简推荐卡片与换批交互，去除多余「重选食材」按钮 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/DishSearchUi.kt` | 修改 | 移除多余 Switch，搜菜结果区提供一键「AI 补充」 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/ChefChatScreen.kt` | 修改 | 适配全站浮层模式，移除空态卡片重复的第二个 `FeatureInfoButton` | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/ProfileSettingsScreen.kt` | 修改 | 增加「口味与设置 / 作品展柜」切换；过敏原/忌口置顶，AI 服务配置默认折叠 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/RecipeCookModeView.kt` | 修改 | 默认 22sp 大字「专注步」、折叠配料单、54dp 防误触底栏、通知权限申请与出锅清库存弹窗；2026-12-26 起语音按钮为单键开关（红线） | `[已实现且已测试]`（语音开关待真机复验） |
| `android/app/src/test/java/com/lingchu/aichef/LingChuCoreUnitTest.kt` | 修改 | 新增 `cookedInventoryMutationsAndFourTabNavigationWorkAsExpected` 单元测试 | `[已实现且已测试]` |
| `PROJECT_REPORT.md` / `CHANGELOG.md` / `README.md` / `HANDOFF.md` / `PROJECT_CONTEXT.md` / `TODO.md` | 修改 | 同步最新架构、变更日志、交接三件套（保留 `79ff5d4` 的 MITNC-1.0 协议说明） | `[已实现且已测试]` |

---

## 5. 已验证有效的方案

- **Windows 中文路径 Gradle 构建方案**：
  - 适用场景：仓库位于含中文路径（如桌面路径）时执行 Android Gradle 构建。
  - 关键操作：用 `subst L: "<仓库根目录>"` 映射**仓库根目录**（不可映射 `android/` 子目录），再切入 `L:\android` 执行 Gradle（如 `.\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 testDebugUnitTest assembleDebug lintDebug`），完成后 `subst L: /D` 卸载。
  - 本轮回归得到 `BUILD SUCCESSFUL`，Android `119 passed, 0 failed, 0 skipped`，Lint `0 errors, 9 warnings`；同一命令追加 `assembleRelease` 即得 V3 正式签名包，R8 `mapping.txt` 归档到仓库外（不入库）。
  - **覆盖安装真机**：`adb -s <序列号> install -r <apk>`（同证书，数据保留）；启动用 `am start -n com.lingchu.aichef/.MainActivity`，**不要用 `monkey`**（会注入随机点击）；多行中文分享须把 `am start ... ACTION_SEND` 写进 UTF-8 `.sh` 推到 `/data/local/tmp/` 再 `adb shell sh` 执行；点底栏前先查 `dumpsys input_method` 的 `mInputShown`，键盘弹出会盖住底栏。
- **后端离线验证方案**：
  - 命令：`uv run --frozen pytest -q -o cache_dir=<可写临时目录>`
  - 本轮后端回归为 `76 passed, 0 failed`，Starlette 弃用提示已处理。

---

## 6. 尚未解决的问题

1. **[P0] v1.5.2 正式包待真机验收（`LC-53`）**
   - **现状与影响**：第一版 V3 包的四栏、跟做、通知权限与闹钟、出锅弹窗已真机实测；字体、语音开关、定制要求三项修复是之后重打的包，尚未装机。锁屏/息屏真实响铃也还没听过。
   - **涉及文件**：`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`MainActivity.kt`
2. **[P1] 真实设备与真实上游模型/自定义 API 尚未完整复验（`LC-50`、`LC-46`、`LC-14`）**
   - **现状与影响**：原有 `LC-50` 自定义 API 路径与报错复验、`LC-46` 两轮搜菜真实模型耗时与相关性、`LC-14` 真机双网关全流程仍待用户设备与真实服务验证。
3. **[P1/P2] 待验收或待补项（`LC-44`、`LC-15`、`LC-39`、`LC-54`、`LC-55`、`LC-17`、`LC-18`）**
   - 15 项优先食材补图已补 6 项，余 9 项待图源。本版离线 Debug Lint 报告 1 条调试版局域网配置警告。历史报告另有 8 条依赖更新建议，本次没有变更依赖。

---

## 7. 下一步最优先的具体任务

1. **[P0] LC-53 复验 v1.5.2 真机升级、三项修复和锁屏响铃**
   - 目标文件：`android/app/build.gradle.kts`、`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`MainActivity.kt`
   - 先用 `adb devices -l` 确认设备，再核对 `release/LingChu-v1.5.2.apk` 的版本及证书。经设备所有者确认后覆盖安装，对照升级前后食材篮、清单、档案和收藏，复验字体、语音单键停止、定制要求和真实锁屏响铃。预览包使用独立包名，不能用于覆盖验证。保留真机上的原有数据。
   - 完成标准（DoD）：覆盖安装不丢旧数据；上述四项在真机均通过且无崩溃/遮挡/权限异常；锁屏倒计时按时响铃。
2. **[P1] LC-50 & LC-46 & LC-14：真实模型与自定义 API 真机联调**
   - 执行步骤：在真机验证设置页自定义直连路径/模型校验、AI 主厨上下文浮层流式问答及搜菜两轮生成。
3. **[P2] LC-54 ~ LC-56：低打扰 Android 生态提效（小组件 / 系统分享接管 / 时段推荐）**
   - 执行步骤：在完成 `LC-53` 真机验证后，抽查厂商桌面、微信与备忘录分享源。离线推荐仅在同分同耗时的情况下参考时段。

---

## 8. 已尝试但失败的方案

- 模拟器工具首次启动因为本机一套模拟器组件不完整而失败。改用本机同版本可用的模拟器程序和独立测试目录，无需修改已安装 SDK。调试包测试使用 `-Ppreview=true`，数据和正式版隔离。
- 增补并发改名用例后，旧窗口可把黄瓜重命名为别处刚导入的「西红柿」的别名「番茄」。已在事务中按最新名称再次去重，复跑通过。

- **将 `android/` 子目录直接映射为 `L:` 盘符**：
  - 尝试内容：`subst L: "<repo>\android"` 后直接运行 Gradle。
  - 失败现象：`:app:processDebugJavaRes` 报错 `Failed to create MD5 hash for file content`。
  - 失败原因：`android/app/build.gradle.kts` 配置了 `sourceSets.main.resources.srcDir("../../contracts/food")`，映射到 `android/` 时 `../../contracts` 越过 `L:\` 根目录。
  - 结论：改为映射**仓库根目录** `subst L: "<repo>"` 后切入 `L:\android` 构建即可根治。
- **切换构建盘符后直接增量编译**：
  - 尝试内容：映射 `L:` 后不清理旧缓存直接编译，报 `Unresolved reference`。
  - 结论：跨路径切换时若遇增量缓存错乱，可清理 `android/app/build/kotlin` 与 `tmp/kotlin-classes` 或临时附带 `'-Pkotlin.incremental=false'`（PowerShell 须加单引号）。
- **`NotificationManagerCompat.notify` 未显式捕获 `SecurityException`**：
  - 尝试内容：直接调用 `notify()` 被 `:app:lintDebug` 拦截报 `[MissingPermission]` Error。
  - 结论：在 `CookingTimerNotifier.kt` 两处 `notify()` 调用显式包裹 `try { ... } catch (_: SecurityException) {}`，`lintDebug` 复跑 0 Error 通过。

---

## 9. 接手模型需要特别注意的事项

- **永久红线（用户 2026-12-26 明确要求，后续禁止再改）**：
  1. **前端字体不得缺字**：新增任何界面文案、食材名或菜谱后，必须保证 `pantry_display.ttf` / `pantry_text.ttf` 覆盖；先运行 `scripts/pantry_fonts.py` 重新子集化，再跑 `PantryFontCoverageTest`（缺字即失败）。不要绕开 `PantryFontGuard` 直接用 `FontFamily(Font(R.font.pantry_*))` 渲染未知文本。
  2. **跟做每步语音按钮只能是开关**：按一下朗读、再按一下立即停止；`专注步`与`全览`两处必须一致，不得改回「只能重读」。受 `PantryFontCoverageTest.cookStepSpeechToggleStartsOnFirstTapAndStopsOnSecondTapWithoutStaleCallbackRace` 保护。
  - 两条红线已写入个人记忆库（Project Memory OS，`memory` id `c76385e2-78ed-4518-8cdb-f183e177564c`）。

- **产品定位与克制原则（用户已拍板，严禁违背）**：
  1. 管理员会帮家人一次性配好 API，日常界面不得再出现工程化/运维配置打扰。
  2. 优先「自己和家人用得舒服」，持续做减法；**暂时千万别做**：不做精确克重库存扣减、不把 AI 主厨做成通用聊天客户端、不急于堆云端图床与重度社交展柜。
- **协议与安全红线**：
  - 本仓库原创代码自 `79ff5d4` 起已采用 **MITNC-1.0（MIT + NO CLAUDE）** 协议（`LICENSE`），第三方食谱/图库/字体保留原许可，严禁擅自改回或删改。
  - 严禁向仓库或任何文档提交真实 API Key、`.lan_token`、Keystore 密码/证书、`local.properties`、R8 `mapping.txt` 或本地私人绝对路径。
- **PowerShell 5.1 语法**：在 Windows 下执行命令严禁使用 `&&` 或 `||`，使用 `;` 并检查 `$LASTEXITCODE`；向 Gradle 传入含 `.` 的 `-P` 参数需加单引号。
- **环境与关键配置**：
  - Android：JDK 17、Compile/Target SDK 35、Min SDK 29、Gradle 8.10.2。Release 签名通过环境变量 `LINGCHU_RELEASE_STORE_FILE` / `LINGCHU_RELEASE_STORE_PASSWORD` / `LINGCHU_RELEASE_KEY_ALIAS` / `LINGCHU_RELEASE_KEY_PASSWORD` 或本机 `android/local.properties` 注入。
  - 后端：Python 3.12 + `uv`，端口 `18790`；环境变量 `AI_CHEF_BASE_URL`、`AI_CHEF_API_KEY`。

### 接手提示

请先读 HANDOFF.md、PROJECT_CONTEXT.md 和 TODO.md，确认分支与设备。以 v1.5.2 为基线继续 LC-53，分别记录真机与模拟器结果，保留用户数据和本地签名配置。
