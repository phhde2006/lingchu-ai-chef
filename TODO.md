# 项目任务清单（TODO）

> 状态标签：`[已实现且已测试]` / `[已实现-未验证]` / `[理论可行-未实现]` / `[尚未实现]`
> 优先级：`P0`（阻断/立即处理） / `P1`（高优先/本阶段必须完成） / `P2`（中低优先/可后续迭代）
> 2026-12-29 23:10（UTC+8） · `main` · [v1.5.2](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.2)（`versionCode 12`） · 版本代码基线 `03f9976` · [项目背景](PROJECT_CONTEXT.md) · [本轮交接](HANDOFF.md) · [评审验证](docs/verification-2026-12-26-product-review.md)

---

## 进行中

- [ ] **[P0] LC-53　用 v1.5.2 正式包复验真机覆盖升级、三项修复与锁屏响铃** — 当前状态为 `[已实现-未验证]`
  - Android 15 模拟器已验证同证书升级。真机仍需对照升级前后的食材、买菜单、档案和收藏，分别允许和拒绝通知，记录锁屏计划时间、实际响铃时间和通知返回的步骤。
  - **关联文件**：`android/app/src/main/java/com/lingchu/aichef/MainActivity.kt`、`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`ShoppingListSheet.kt`、`ProfileSettingsScreen.kt`
  - 2026-12-26 第一版正式签名 V3 包已在 iQOO Z9 Turbo+（Android 16 / OriginOS 6）覆盖安装并实测：数据保留、四栏、挑今晚用、买菜入篮与撤销、22sp 专注步、通知权限与准时提醒、`AlarmManager` 闹钟、出锅弹窗。尚缺：① 锁屏/息屏真实响铃；② 字体、语音开关、定制要求三项修复（之后重打的包）的真机复验；③ 清理上轮测试残留在「买菜」页的 `西红柿 2个`。
  - **完成标准（DoD）**：同证书 `v1.5.2` Release 包覆盖安装不丢数据；识材页「灵厨 / 看看能做什么 / 问主厨 / 挑今晚用 / 配置需修复」无缺字；跟做语音按钮点一下朗读、再点立即停声；AI 定制要求框输入「不放香菜 免辣 15分钟内」后菜谱遵守；锁屏倒计时到点真实响铃。

- [ ] **[P1] LC-44：补齐 15 项跟做优先食材图源（余 9 项）** — 当前状态：`[尚未实现]`
  - **关联文件**：`android/app/src/main/resources/pantry.tsv`、`android/app/src/main/assets/pantry/`、`scripts/pantry_coverage.py`
  - **当前进展与卡点**：已补入 6 项，余下吉利丁片、蜜枣、桑葚干、杨梅、黄芪、白凉粉、黄豆粉、速溶咖啡、奶粉等待合规图源。
  - **完成标准（DoD）**：补图后通过 `python scripts/pantry_coverage.py` 校验，且双端回归测试全部通过。

- [ ] **[P1] LC-14：真机双网关全流程联调** — 当前状态：`[尚未实现]`
  - **关联文件**：`LocalBackendGateway.kt`、`DirectResponsesGateway.kt`、`MainViewModel.kt`
  - 虚拟相机、双网关调用、问答断流重试和中文 TTS 已在模拟器抽查。上游为本地固定响应，真机与真实模型全流程仍待验证。
  - **完成标准（DoD）**：在真实手机分别通过本地后端和 HTTPS 直连完成拍照识材、推荐、AI 定制、主厨流式问答中断与重试及 TTS 播报，保留脱敏验证记录。

---

## 待处理

- [ ] **[P1] LC-50：原自定义 API 服务真实设备复验** — 当前状态：`[已实现-未验证]`（2026-12-26 用户在真机自定义 HTTPS 直连校验通过，`Responses` 协议，约 2.8 秒；网关域名不入库，主厨问答与搜菜正文尚未跑）
  - **前置依赖**：可用测试网关与调用授权
  - **关联模块**：`DirectResponsesGateway.kt`、`DirectReply.kt`、`ProfileSettingsScreen.kt`
  - 本地直连完整路径、401、模型校验、中文正文及配置重载已复测。原自定义 HTTPS 服务尚未获准调用。
  - **完成标准（DoD）**：核对直连完整路径、模型与错误类型，设置页测活与主厨浮层问答均收到预期中文正文且无误报。

- [ ] **[P1] LC-46：真机核对真实服务两轮搜菜与本地回退** — 当前状态：`[尚未实现]`
  - **前置依赖**：`LC-50` 或可用本地后端
  - **关联模块**：`DishSearchController.kt`、`DishSearchUi.kt`、`backend/app/search.py`
  - 本地模拟上游的两种网关已覆盖精确菜名、空篮、排除词、改词取消和单项重试。真实模型的相关性与耗时仍待复验。
  - **完成标准（DoD）**：双网关下分别验证口味、精确菜名、空篮、排除词、改词取消及单项失败重试，已有完整卡不重复生成。

- [ ] **[P1] LC-15：扩大旧版数据覆盖升级抽检** — 当前状态：`[已实现-未验证]`
  - **前置依赖**：`LC-53`
  - 基线至候选的预览包同测试证书覆盖安装后，清单、食材、收藏、加密配置和展柜笔记可读。还需较早版本及正式证书的覆盖样本。
  - **完成标准（DoD）**：从旧版升级后核对旧食材篮、收藏、买菜清单、加密配置与展柜数据完整可读可编辑。

- [ ] **[P1] LC-39：家庭实际试做并校准离线菜谱与预设倒计时** — 当前状态：`[尚未实现]`
  - 按[评审建议](docs/product-decision-2026-12-25.md)先试做番茄鸡胸肉与土豆丝鸡蛋饼，保留未试做标记直至实测。现有 90 组食材复跑见 `CookingFlowTest`。茄子、胡萝卜、芹菜的单主料补菜待试做后再定。
  - **完成标准（DoD）**：记录真实火候与耗时偏差并回写 `home-recipes.json` / `scripts/kitchen_cards.json`，保留来源标注。

- [ ] **[P2] LC-54：Android 桌面 4×2 买菜清单小组件（Glance Widget）** — 当前状态：`[已实现-未验证]`
  - **前置依赖**：`LC-53`
  - **关联模块**：`AndroidManifest.xml`、`proguard-rules.pro`、`ShoppingWidget.kt`、`ShoppingListSheet.kt`、`PreferencesRepository.kt`
  - 已实现 4×2 Glance 小组件并在模拟器验证勾选与同步；2026-12-25 审查补齐 `ShoppingWidgetReceiver` 导出声明、63 位非负稳定 `stableWidgetItemId`、买齐后一键入篮引导及 R8 `ActionCallback` 混淆保留。保留真机厂商桌面复验。
  - **完成标准（DoD）**：桌面小组件直接展示未买食材并支持一键勾选已买，与 App 内买菜页实时同步。

- [ ] **[P2] LC-55：Android 系统分享面板（`ACTION_SEND`）接管买菜文字** — 当前状态：`[已实现-未验证]`
  - **前置依赖**：`LC-53`
  - **关联模块**：`AndroidManifest.xml`、`MainActivity.kt`、`SharedIngredients.kt`、`SharedIngredientDialog.kt`
  - 系统选择器与模拟分享方已验证确认导入、取消、重复分享和数量保留；2026-12-25 扩充支持 `食材清单/准备食材`、下厨房/小红书 `食材：用量` / `食材 - 用量` / `做法步骤` 停止头、括号纯用量展开合并与括号切配备注剥离，且防含“做法”标题误截断。尚待实际微信、备忘录分享源真机抽查。
  - **完成标准（DoD）**：从微信/备忘录选中菜谱配料文字分享至「灵厨」，自动解析并一键加入食材篮或买菜清单。

- [ ] **[P2] LC-17：复核长尾食材、复合调料、否定语境与单位规则** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：补充人工标注正反例与规则，复跑 `pantry_coverage.py` 与双端回归全部通过。

- [ ] **[P2] LC-18：清理 Lint 既有警告并评估配置 GitHub Actions CI** — 当前状态：`[已实现-未验证]`
  - 图标资源和 Starlette 测试弃用提示已处理。工作流已通过本地 `actionlint` 和[GitHub Actions 首轮回归](https://github.com/phhde2006/lingchu-ai-chef/actions/runs/51597081893)，双端测试、Debug 构建、Lint 与图库检查均成功。Lint 0 错误，仍保留 8 条依赖更新建议与 1 条 Debug 局域网明文配置提示。后续需复核调试网络配置，保留家庭局域网联调能力。
  - **完成标准（DoD）**：处理 Android 4 条既有 Lint 警告及 Starlette 弃用提示；CI 在无生产凭据下自动运行双端测试与 Debug 构建。

---

## 已完成

- [x] **[P0] LC-66　v1.5.2 正式构建与模拟器覆盖升级** · `[已实现且已测试]`
  - 同步 Android、后端、API 契约与 USB 安装脚本。Android 119 项、后端 76 项全部通过。Debug Lint 0 错误、1 条提示。原证书签名覆盖 `v1.5.1`，食材、清单、收藏及口味设置保留，复测双入口、买菜撤销与第 2 步续做。见[本版验收](HANDOFF.md)。

- [x] **[P0] LC-61　分享返回后旧页面覆盖食材** · `[已实现且已测试]`
  - `PantryChange.kt`、`PreferencesRepository.kt`、`MainViewModel.kt` 按行合并。两个独立页面复测 3 + 3 + 1，重启仍为 7 样。别名去重、删除、迟到回执和失败回滚有单测。真实微信与备忘录来源仍归 LC-55。
- [x] **[P0] LC-62　两个做菜入口统一离线推荐** · `[已实现且已测试]`
  - `MainActivity.kt` 和 `MainViewModel.kt` 让底栏和食材页共用本地查询。鸡蛋、西红柿从两个入口均返回 10 道候选。90 组 × 2 档 × 4 时段的覆盖复测见[本次验证](docs/verification-2026-12-26-product-review.md)。
- [x] **[P1] LC-63　稳定勾选和入篮撤销** · `[已实现且已测试]`
  - `ShoppingListSheet.kt` 固定入篮按钮。连勾第 3 至 5 行后，移入的是土豆、香菇和鸡胸肉。撤销恢复原顺序、勾选与食材篮。单菜和组合加购按真实清单回显。
- [x] **[P1] LC-64　续做与跨步计时** · `[已实现且已测试]`
  - `CookingProgress.kt` 独立记录跟做步骤。模拟器强停后点一次继续第 3 步，切换到第 4 步可看、可点回第 3 步倒计时。出锅清除本菜的进度和计时。真机铃声归 LC-53。
- [x] **[P1] LC-65　说明用料和时限，保留离线配餐** · `[已实现且已测试]`
  - `RecipeRagEngine.kt`、`RecipesScreen.kt` 和 `ChefChatScreen.kt` 已复测限时选菜、离线两菜一汤、缺口提示和当前步骤原文。正常推荐排序与既有菜谱数据保持不变。

- [x] **[P0] LC-59：真机反馈三项修复（字体防缺字、跟做语音单键开关、AI 定制要求框）** — 当前状态：`[已实现且已测试]`（单测；真机复验见 `LC-53`）
  - **完成标准（DoD）**：两个内置字体各 4,035 字并有运行时回退与 `PantryFontCoverageTest` 门禁（**永久红线**）；跟做每步语音按钮为朗读/停止单键开关（**永久红线**，禁止改回）；AI 定制要求框双端提示词注入 + 忌口/免辣/时长硬过滤且契约夹具兼容。
  - **验证依据**：后端 `76 passed, 0 failed`；Android `106 passed, 0 failed, 0 skipped`，Lint `0 errors, 9 warnings`，Release 包 V3 签名校验通过。
- [x] **[P1] LC-60：版本升为 v1.5.1（versionCode 11）并建立「每个版本一个 GitHub Release」机制** — 当前状态：`[已实现且已测试]`
  - **完成标准（DoD）**：`v1.5.1` Release 附 V3 签名 APK；补发能对应源码的 `v1.3.1`（tag 到合并提交 `4727a1d`）；无源码对应的 v1.0.2/v1.1.0/v1.2.x/v1.3.0 与局域网联调版旧包不补发。今后每次升版必须同步发 Release。

- [x] **[P1] LC-58：全库深度审查加固（小组件导出与 63 位稳定 ID、社交菜谱括号/步骤解析、作品展柜忌口拦截、灶台切步止音、流式代码块核对与双端 RAG 对齐）** — 当前状态：`[已实现且已测试]`
  - **完成标准（DoD）**：修正 `ShoppingWidgetReceiver` `exported="true"`、63 位非负 `stableWidgetItemId`、R8 `ActionCallback` 规则与买齐入篮提示；`SharedIngredients.parse` 支持下厨房/小红书冒号/破折号/`做法步骤` 头、括号纯用量展开合并与括号切配备注剥离且不误截断含“做法”标题；作品展柜补齐忌口冲突拦截与防空跳 Tab；灶台切步自动停止残留手动朗读语音；推荐卡缺料状态随缺料变化同步重置；买菜/自定义忌口/记爱吃菜支持软键盘回车连录；直连流式回答含 Markdown 代码块时 `response.completed` 不误报错；冷启动过期计时立即落盘；后端 RAG 对齐 `normalize` 标题排重与主厨可选配料上下文。
  - **验证依据**：后端 `uv run --frozen pytest -q` -> `75 passed, 0 failed`；Android `testDebugUnitTest assembleDebug lintDebug` -> `103 passed, 0 failed, 0 skipped`，Lint `0 errors, 9 warnings`。

- [x] **[P1] LC-16：补充问答跨进程中断与恢复 UI 回归** — 当前状态：`[已实现且已测试]`
  - Android 13 模拟器中断后退出后台进程，从历史恢复再重试，原问题没有重复入列。补测末帧补全、仅末帧正文、错误终态、超长回答和重试可见性。
  - **完成标准（DoD）**：问答中断后杀进程重启并重试，原问题仅发送一次且正确覆盖流式片段与终态组合。

- [x] **[P2] LC-56：按当前时段（早/午/晚）智能微调默认推荐排序** — 当前状态：`[已实现且已测试]`
  - **前置依赖**：`LC-53`
  - 仅在离线推荐原排序条件全部相同时按早、午、晚打破平局。`MealTimeOrderTest` 覆盖边界、夜间、主料、偏好、耗时及 AI 顺序。
  - **完成标准（DoD）**：在离线推荐同分场景下柔和加权早/午/晚常见家常菜，不破坏主料匹配度核心排序。

- [x] **[P2] LC-40：复核 320 dp 窄屏与 1.6 倍大字号下的布局适配** — 当前状态：`[已实现且已测试]`
  - Android 13 模拟器在 320 dp 与字体 1.6 下复测浅色和深色、选材、四栏、跟做各步、餐桌组合及问答重试。
  - **完成标准（DoD）**：菜名、操作按钮与四栏底栏在窄屏大字号下可读可点，无截断遮挡。

- [x] **[P1] LC-57：AI 定制优先常见家常做法（`customRecipeRank` + `selectRoles`）与全屏选材窗口高度修复** — 当前状态：`[已实现且已测试]`
  - **完成标准（DoD）**：双端对齐 `customRecipePrompt` 与 `cookingActions` 校验，AI 定制保留常见家常做法顺序且不破坏离线推荐覆盖率排序；修复 `PantryPicker` 全屏窗口越界问题；双端回归测试全部通过。
  - **验证依据**：后端 `uv run --frozen pytest -q` -> `67 passed, 0 failed`；Android `testDebugUnitTest assembleDebug lintDebug` -> `83 passed, 0 failed, 0 skipped`，Lint `0 Error`。
- [x] **[P0] LC-53a：三批次家庭日用体验重构编码与双端离线回归验证** — 当前状态：`[已实现且已测试]`
  - **完成标准（DoD）**：完成首屏去工程化、全站暖米纸/松绿统一主题、四栏贴底导航（`食材/做菜/买菜/我的`）、AI 主厨上下文浮层、买菜一键入篮+撤销、22sp 灶台专注步、后台通知倒计时编码与「出锅 1 秒清库存」弹窗，且双端离线测试、Debug 编译与 Lint 全部通过。
  - **验证依据**：Android `testDebugUnitTest assembleDebug lintDebug` -> `BUILD SUCCESSFUL`（`82 passed, 0 failed, 0 skipped`，Lint `0 Error`）；后端 `uv run --frozen pytest -q` -> `66 passed, 0 failed`；`python scripts/pantry_coverage.py` -> `897` 张图、`318/324`（`98.15%`）。
- [x] **[P0] LC-52：v1.5.0 正式签名构建、覆盖升级与 GitHub Release 发版** — `[已实现且已测试]`（Android 15 模拟器覆盖升级、SHA-256 与 897 张图核验通过）。
- [x] **[P1] LC-51：统一 AI 定制与家常菜分步计时及 75 道原创菜贴士补全** — `[已实现且已测试]`。
- [x] **[P1] LC-47 / LC-48 / LC-49：440 张食材图入库（共 897 张）、恢复「灵厨」名称、字体补字与直连兼容测试** — `[已实现且已测试]`。
- [x] **[P1] LC-45：空篮搜菜、两轮 AI 补全与防重入回归** — `[已实现且已测试]`。
- [x] **[P1] LC-41 / LC-42 / LC-43：全屏选材网格、调味免计分规则与双模式推荐改版** — `[已实现且已测试]`。
- [x] **[P0/P1] LC-01 ~ LC-38：双端契约对齐、过敏原/忌口全链路硬拦截、Keystore 加密、毫秒计时与展柜导出** — `[已实现且已测试]`。
