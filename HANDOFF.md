# 项目交接文档（HANDOFF）

- 2026-12-24，`main` 已合入本轮代码 [`febc5a1`](https://github.com/phhde2006/lingchu-ai-chef/commit/febc5a1cedd8e377cb8bcdd24e996a26acf84704)，上一基线为 `06063ae`（代码 `8f07edd`）。保留 `v1.5.0` / `versionCode 10`，未发布新 Release。
- [模拟器验证记录](docs/verification-2026-12-24-emulator.md) 区分了 Android 13 / 17 模拟器、本机测试签名和真实手机、正式签名的验收范围。后者仍待完成。
- 基线回归为后端 67 项、Android 83 项。本轮为后端 74 项、Android 99 项，失败和跳过均为 0，Debug 构建通过，Lint 0 错误。图库仍为 897 张、1,739 个名称、318/324（98.15%）。
- 提交仅含源码、资源、测试、工作流和文档。真实凭据、签名材料、`local.properties`、APK 和 R8 映射均不入库。

> 历史参考：[v1.5.0 合并验证](docs/verification-1.5-local.md) · [原开发版验证](docs/verification-1.5.md) · [已发布 v1.5.0 Release](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.0)

---

## 1. 项目当前目标

将「灵厨 (LingChu)」从多版本累加的工程化界面收敛为**面向自己与家人日常做饭顺手度优先**的家庭厨房助手：由管理员一次性帮家人配好 API，日常使用做到视觉统一、入口极简、做减法、灶台单手大字免误触跟做与后台倒计时闭环，并在真机实测与缺陷修复后推进后续系统生态集成（小组件/分享面板）。

---

## 2. 本轮实际完成的工作

- 修复首次授权后不显示倒计时、点通知未定位原步骤、出锅后留下闹钟等问题。确认出锅只处理本餐所选主料，取消展柜保存不扣库存。买菜入篮与清单删除原子写入，撤销跨标签可用。
- 修复 320 dp、1.6 倍字号的遮挡和问答重试滚动。双网关识别错误终态，末帧只追加未交付的正文，超长回答可重试。自定义路径与两轮搜菜通过本地模拟上游抽查。
- 增加 4×2 Glance 买菜清单、系统分享文字确认、仅影响离线同分项的时段排序。小组件和分享面板处于候选验证阶段。
- 新增的工作流通过本地 `actionlint` 校验。[GitHub Actions 首轮回归](https://github.com/phhde2006/lingchu-ai-chef/actions/runs/51597081893)在 `febc5a1` 上通过，覆盖后端单测、图库校验、Android 单测、Debug 构建和 Lint。工作流不需要生产凭据。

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
- `[已实现-未验证]` **批次三：灶台免手触跟做、后台计时与出锅闭环（UI 与真机通知行为待真机实测）**：
  - 新增 `CookingTimerNotifier.kt`（含 `CookingTimerAlarmReceiver`）及 `AndroidManifest.xml`（`POST_NOTIFICATIONS`、`launchMode="singleTop"`、非导出 Receiver）：运行中推送 `Chronometer` 实时倒数通知，后台/锁屏通过 `AlarmManager.setAndAllowWhileIdle` 到点触发闹铃与震动；所有 `notify()` 显式捕获 `SecurityException`。
  - `RecipeCookModeView.kt` 默认提供 22sp 大字「专注步」模式（可一键切回「全览」）、顶部可折叠配料单、底部常驻 54dp 防误触操作条（`上一步 / 问主厨 / 下一步或出锅完成`）、Android 13+ 首次计时温和申请通知权限及「出锅 1 秒清库存」弹窗 `FinishCookingInventoryDialog`。
  - `MainViewModel.kt` 新增 `CookedInventoryMutations.findUsedBasketIngredients`（基于 `SafetyFilter.isDefaultPantryStaple` 跳过常备油盐调料）与 `consumeIngredientsFromBasket`。
  - **状态说明**：纯逻辑单测与编译/Lint 已通过（`82 passed`），但真机锁屏/后台通知响铃、Android 13+ 权限弹窗及灶台单手实操尚未在真实手机上验收（见 `TODO.md` `LC-53`）。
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
| 家庭日用体验重构（代码与离线单测） | `[已实现且已测试]` | Android 99 项通过，Debug 构建与 Lint 均 0 错误 |
| 后端服务与双端契约/安全规则 | `[已实现且已测试]` | Python FastAPI 后端 `74` 项离线测试全过，图库覆盖率 `318/324` |
| 三批次重构真机实测与 Release 打包 | `[已实现-未验证]` | 代码已落地，待打 V3 正式签名包覆盖安装至真机验收通知倒计时、UI 布局与单手手感（`LC-53`） |
| 真实模型与自定义 API 真机联调 | `[尚未实现]` | `LC-50`、`LC-46`、`LC-14` 待真机与真实网关授权验证 |
| 桌面小组件 / 系统分享 | `[已实现-未验证]` | 已在临时 AppWidgetHost 与系统分享面板中测试，保留厂商桌面、微信和备忘录复验 |
| 离线时段排序与窄屏适配 | `[已实现且已测试]` | 同分排序有单测，320 dp × 1.6 倍字号经模拟器抽查 |

---

## 4. 修改过的文件及修改内容

本轮在下表所列基线之上增加 `PurchasedTransfer.kt`、`SharedIngredients.kt`、`SharedIngredientDialog.kt`、`ui/widget/ShoppingWidget.kt`、小组件资源和对应测试。同步调整了计时、主厨状态、流式解析、推荐、搜菜和 DataStore 写入。后端改动限于 `app/sol_client.py`、流式回归以及开发测试依赖。契约和 `LICENSE` 未动。

### 基线文件与历史验证

| 文件路径 | 变更类型 | 修改内容摘要 | 状态 |
|---|---|---|---|
| `android/app/src/main/AndroidManifest.xml` | 修改 | 新增 `POST_NOTIFICATIONS`、`launchMode="singleTop"` 及非导出 `CookingTimerAlarmReceiver` 注册 | `[已实现且已测试]` |
| `android/app/src/main/java/com/lingchu/aichef/data/CookingTimerNotifier.kt` | 新增 | 后台倒计时常驻 `Chronometer` 通知、`AlarmManager` 到点提醒与 `SecurityException` 降级 | `[已实现-未验证]` |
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
| `android/app/src/main/java/com/lingchu/aichef/ui/screens/RecipeCookModeView.kt` | 修改 | 默认 22sp 大字「专注步」、折叠配料单、54dp 防误触底栏、通知权限申请与出锅清库存弹窗 | `[已实现-未验证]` |
| `android/app/src/test/java/com/lingchu/aichef/LingChuCoreUnitTest.kt` | 修改 | 新增 `cookedInventoryMutationsAndFourTabNavigationWorkAsExpected` 单元测试 | `[已实现且已测试]` |
| `PROJECT_REPORT.md` / `CHANGELOG.md` / `README.md` / `HANDOFF.md` / `PROJECT_CONTEXT.md` / `TODO.md` | 修改 | 同步最新架构、变更日志、交接三件套（保留 `79ff5d4` 的 MITNC-1.0 协议说明） | `[已实现且已测试]` |

---

## 5. 已验证有效的方案

- **Windows 中文路径 Gradle 构建方案**：
  - 适用场景：仓库位于含中文路径（如桌面路径）时执行 Android Gradle 构建。
  - 关键操作：用 `subst L: "<仓库根目录>"` 映射**仓库根目录**（不可映射 `android/` 子目录），再切入 `L:\android` 执行 Gradle（如 `.\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 testDebugUnitTest assembleDebug lintDebug`），完成后 `subst L: /D` 卸载。
  - 本轮回归得到 `BUILD SUCCESSFUL`，Android `99 passed, 0 failed, 0 skipped`，Lint `0 Error`。
- **后端离线验证方案**：
  - 命令：`uv run --frozen pytest -q -o cache_dir=<可写临时目录>`
  - 本轮后端回归为 `74 passed, 0 failed`，Starlette 弃用提示已处理。

---

## 6. 尚未解决的问题

1. **[P0] 三批次家庭日用体验重构尚未完成真机实测与 V3 正式签名验证（`LC-53`）**
   - **现状与影响**：Android JVM 单测、编译与 Lint 已全部通过，但 22sp 灶台专注步排版、后台/锁屏倒计时 `AlarmManager` 闹铃提醒、Android 13+ `POST_NOTIFICATIONS` 权限弹窗及四栏导航单手手感尚未在真机运行验证。
   - **涉及文件**：`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`MainActivity.kt`
2. **[P1] 真实设备与真实上游模型/自定义 API 尚未完整复验（`LC-50`、`LC-46`、`LC-14`）**
   - **现状与影响**：原有 `LC-50` 自定义 API 路径与报错复验、`LC-46` 两轮搜菜真实模型耗时与相关性、`LC-14` 真机双网关全流程仍待用户设备与真实服务验证。
3. **[P1/P2] 待验收或待补项（`LC-44`、`LC-15`、`LC-39`、`LC-54`、`LC-55`、`LC-17`、`LC-18`）**
   - 15 项优先食材补图已补 6 项，余 9 项待图源。图标和 Starlette 弃用提示已处理。Lint 仍有 11 条依赖更新建议与 1 条 Debug 局域网网络配置提示，保留了调试与 Release 的网络边界。

---

## 7. 下一步最优先的具体任务

1. **[P0] LC-53：构建 V3 正式签名包并执行真机实测**
   - 目标文件：`android/app/build.gradle.kts`、`CookingTimerNotifier.kt`、`RecipeCookModeView.kt`、`MainActivity.kt`
   - 执行步骤：配置本地签名证书后使用 `subst L: "<repo>"` 在 `L:\android` 执行 `assembleRelease`，本地归档 `mapping.txt`（不入库）；通过 `adb -s <设备> install -r` 覆盖安装，逐项实测四栏导航、暖米纸/松绿主题、「挑今晚用」、买菜一键入篮+撤销、22sp 灶台专注步、锁屏倒计时提醒及出锅清库存弹窗。
   - 完成标准（DoD）：真机覆盖安装不丢旧数据，上述全链路无崩溃/遮挡/权限异常，锁屏倒计时按时响铃。
2. **[P1] LC-50 & LC-46 & LC-14：真实模型与自定义 API 真机联调**
   - 执行步骤：在真机验证设置页自定义直连路径/模型校验、AI 主厨上下文浮层流式问答及搜菜两轮生成。
3. **[P2] LC-54 ~ LC-56：低打扰 Android 生态提效（小组件 / 系统分享接管 / 时段推荐）**
   - 执行步骤：在完成 `LC-53` 真机验证后，抽查厂商桌面、微信与备忘录分享源。离线推荐仅在同分同耗时的情况下参考时段。

---

## 8. 已尝试但失败的方案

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
