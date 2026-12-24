# 项目任务清单（TODO）

> 状态标签：`[已实现且已测试]` / `[已实现-未验证]` / `[理论可行-未实现]` / `[尚未实现]`
> 优先级：`P0`（阻断/立即处理） / `P1`（高优先/本阶段必须完成） / `P2`（中低优先/可后续迭代）
> 同步基准：`2026-12-24` · `main`（`8f07edd`）· [项目背景](PROJECT_CONTEXT.md) · [本轮交接](HANDOFF.md)

---

## 进行中

- [ ] **[P0] LC-53：三批次家庭日用体验重构真机实测与 V3 正式签名验证** — 当前状态：`[已实现-未验证]`
  - **关联文件**：`android/app/src/main/java/com/lingchu/aichef/MainActivity.kt`、`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`ShoppingListSheet.kt`、`ProfileSettingsScreen.kt`
  - **当前进展与卡点**：全部重构代码与 83 项 Android JVM 单元测试、Debug 构建、Lint（0 Error）已通过；尚未构建 V3 正式签名 Release APK 并推送至真实 Android 设备验证。
  - **完成标准（DoD）**：同证书 Release 包覆盖安装成功且不丢旧数据；真机实测四栏贴底导航、暖米纸/松绿主题、「挑今晚用」、买菜一键入篮与撤销、22sp 灶台专注步、Android 13+ 通知权限申请、锁屏倒计时到点响铃及「出锅 1 秒清库存」弹窗均正常无崩溃。

- [ ] **[P1] LC-44：补齐 15 项跟做优先食材图源（余 9 项）** — 当前状态：`[尚未实现]`
  - **关联文件**：`android/app/src/main/resources/pantry.tsv`、`android/app/src/main/assets/pantry/`、`scripts/pantry_coverage.py`
  - **当前进展与卡点**：已补入 6 项，余下吉利丁片、蜜枣、桑葚干、杨梅、黄芪、白凉粉、黄豆粉、速溶咖啡、奶粉等待合规图源。
  - **完成标准（DoD）**：补图后通过 `python scripts/pantry_coverage.py` 校验，且双端回归测试全部通过。

- [ ] **[P1] LC-14：真机双网关全流程联调** — 当前状态：`[尚未实现]`
  - **关联文件**：`LocalBackendGateway.kt`、`DirectResponsesGateway.kt`、`MainViewModel.kt`
  - **当前进展与卡点**：历史真机测试仅覆盖早期预览版，新架构下的本地后端与 HTTPS 直连尚未在真机跑通全流程。
  - **完成标准（DoD）**：在真实手机分别通过本地后端和 HTTPS 直连完成拍照识材、推荐、AI 定制、主厨流式问答中断与重试及 TTS 播报，保留脱敏验证记录。

---

## 待处理

- [ ] **[P1] LC-50：原自定义 API 服务真实设备复验** — 当前状态：`[尚未实现]`
  - **前置依赖**：可用测试网关与调用授权
  - **关联模块**：`DirectResponsesGateway.kt`、`DirectReply.kt`、`ProfileSettingsScreen.kt`
  - **完成标准（DoD）**：核对直连完整路径、模型与错误类型，设置页测活与主厨浮层问答均收到预期中文正文且无误报。

- [ ] **[P1] LC-46：真机核对真实服务两轮搜菜与本地回退** — 当前状态：`[尚未实现]`
  - **前置依赖**：`LC-50` 或可用本地后端
  - **关联模块**：`DishSearchController.kt`、`DishSearchUi.kt`、`backend/app/search.py`
  - **完成标准（DoD）**：双网关下分别验证口味、精确菜名、空篮、排除词、改词取消及单项失败重试，已有完整卡不重复生成。

- [ ] **[P1] LC-15：扩大旧版数据覆盖升级抽检** — 当前状态：`[尚未实现]`
  - **前置依赖**：`LC-53`
  - **完成标准（DoD）**：从旧版升级后核对旧食材篮、收藏、买菜清单、加密配置与展柜数据完整可读可编辑。

- [ ] **[P1] LC-16：补充问答跨进程中断与恢复 UI 回归** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：问答中断后杀进程重启并重试，原问题仅发送一次且正确覆盖流式片段与终态组合。

- [ ] **[P1] LC-39：家庭实际试做并校准离线菜谱与预设倒计时** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：记录真实火候与耗时偏差并回写 `home-recipes.json` / `scripts/kitchen_cards.json`，保留来源标注。

- [ ] **[P2] LC-54：Android 桌面 4×2 买菜清单小组件（Glance Widget）** — 当前状态：`[理论可行-未实现]`
  - **前置依赖**：`LC-53`
  - **关联模块**：`ShoppingListSheet.kt`、`PreferencesRepository.kt`
  - **完成标准（DoD）**：桌面小组件直接展示未买食材并支持一键勾选已买，与 App 内买菜页实时同步。

- [ ] **[P2] LC-55：Android 系统分享面板（`ACTION_SEND`）接管买菜文字** — 当前状态：`[理论可行-未实现]`
  - **前置依赖**：`LC-53`
  - **关联模块**：`AndroidManifest.xml`、`MainActivity.kt`、`ShoppingAmount`
  - **完成标准（DoD）**：从微信/备忘录选中菜谱配料文字分享至「灵厨」，自动解析并一键加入食材篮或买菜清单。

- [ ] **[P2] LC-56：按当前时段（早/午/晚）智能微调默认推荐排序** — 当前状态：`[尚未实现]`
  - **前置依赖**：`LC-53`
  - **完成标准（DoD）**：在离线推荐同分场景下柔和加权早/午/晚常见家常菜，不破坏主料匹配度核心排序。

- [ ] **[P2] LC-40：复核 320 dp 窄屏与 1.6 倍大字号下的布局适配** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：菜名、操作按钮与四栏底栏在窄屏大字号下可读可点，无截断遮挡。

- [ ] **[P2] LC-17：复核长尾食材、复合调料、否定语境与单位规则** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：补充人工标注正反例与规则，复跑 `pantry_coverage.py` 与双端回归全部通过。

- [ ] **[P2] LC-18：清理 Lint 既有警告并评估配置 GitHub Actions CI** — 当前状态：`[尚未实现]`
  - **完成标准（DoD）**：处理 Android 4 条既有 Lint 警告及 Starlette 弃用提示；CI 在无生产凭据下自动运行双端测试与 Debug 构建。

---

## 已完成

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
