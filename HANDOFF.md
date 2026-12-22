# 灵厨 v1.5.0 正式版交接

2026-12-22 20:02:28+08:00 · main · 代码提交 `46e06a252d37a92fef7d924bb43ba70c18433bdb` · v1.5.0（10）· 核验时仅三份交接文档待提交

[工程与命令](PROJECT_CONTEXT.md) · [任务清单](TODO.md) · [合并验证](docs/verification-1.5-local.md) · [前次交接](https://github.com/phhde2006/lingchu-ai-chef/blob/3330f6145b564e073a3876d2d2f283c88e51347c/HANDOFF.md)

## 本版完成情况

[正式版与安装包](https://github.com/phhde2006/lingchu-ai-chef/releases/tag/v1.5.0) · [变更记录](CHANGELOG.md) · [项目说明](README.md)

家常菜与 AI 菜谱都从同一张卡进入跟做。已有时长的步骤点「开始计时」。没有预设、时长为区间或涉及多段动作时点「设置计时」，可选 30 秒、1 分钟、3 分钟、5 分钟，或自行输入分秒。临时计时沿用暂停、继续、微调、重置和恢复功能，保持原配方与收藏不变。

| 编号 | 完成情况 | 验证依据 |
|---|---|---|
| LC-51 | 统一直连、后端和离线 AI 菜的步骤与计时 | 75 道 AI 原创菜共 225 步均有标题、火候、操作和贴士，142 步有预设。冷拌的小番茄拌牛油果和按包装煮面的芝麻酱拌拉面支持手动设时 |
| LC-52 | 生成 v1.5.0 正式 APK 并核对覆盖升级 | 同一签名证书、包名 `com.lingchu.aichef`、版本 10，名称「灵厨」。Android 15 独立模拟器从 v1.4.0 覆盖升级，鸡蛋、西红柿仍在食材篮，安装文件与原包哈希一致 |
| LC-39 | 本版 272 道的公开分发范围已由项目方确认 | 含 36 道原有菜、161 道改编和 75 道 AI 原创。保留各自出处和上游许可标记。家庭试做与用时校准仍在[任务清单](TODO.md) |

## 修改与复验

- 原因有两处。跟做页缺少秒数就隐藏入口，离线 AI 原创菜也没有单独填写计时字段。在线生成对控时步骤允许留空。`contracts/food/lingchu-rules.json` 中的 `recipeStepPrompt` 现在同时用于定制与搜菜补全。Android 直连与 FastAPI 共享份量和步骤规则。
- `scripts/kitchen_cards.json` 保存人工补充的 AI 步骤贴士与秒数。`StepDuration.kt` 和 `Models.kt` 区分明确的一个时长、区间、分段与备料。`ManualStepTimer.kt`、`RecipeCookModeView.kt` 和 `MainViewModel.kt` 共用同一份计时状态。初测误判“8分钟至热透”和“翻动至熟透，盛出”，修正后 `RecipeStepTimerTest` 全部通过。
- 根目录依次运行 `python scripts/pantry_coverage.py`、`python scripts/build_kitchen.py`、`python scripts/pantry_fonts.py` 和 `python scripts/build_search_pinyin.py`。结果为 897 张食材图，含别名 1,739 个名称，常用原名 318/324，常备 75/75。610 条检索参考和 272 道离线跟做菜共用当前索引，跟做卡共 888 步。
- 后端 `uv run --frozen python export_contract.py` 和 `uv run --frozen pytest -q` 通过，66 项测试，1 条 Starlette 弃用警告。Android 经临时盘符执行 `testDebugUnitTest lintDebug`，81 项测试通过，Lint 0 错误、4 条警告，涉及调试网络配置和图标资源。
- 原目录 `assembleRelease`，使用 Build Tools 35.0.0 的 `apksigner`、`aapt2` 和 `zipalign` 校验。R8 映射仅本地留档。APK 内的菜谱、共享规则、索引和字体已与源码逐项比对。897 张食材图逐张解码并核对哈希，v1.4.0 的 457 张原图全部保留。
- `LingChu-v1.5.0.apk` 的 SHA-256 为 `c0d98f2ac48aab3b8fdb054aca4926a63dcacbdd6eefe4d47f977a65d74a83fd`。同签名更新无需先卸载，预览版独立保存数据。自建服务同步部署本标签下的 `backend/` 和 `contracts/`，然后验证搜菜补全。
- 签名正式包通过本机模拟的 Responses 接口定制「番茄烩蛋」，请求包含统一步骤要求。实测第 1 步手设 3 分钟、暂停、增加 15 秒、继续，暂停后强制关闭再打开，仍剩 3 分 08 秒。第 2 步的 45 秒预设可启动与重置，第 3 步仅凭“翻炒约2分钟至番茄软化”显示 02:00。第 4 步手输 3 秒，结束显示「时间到！」，重置后恢复「设置计时」。离线搜「蒜香鸡翅」可见 4 分钟和 18 分钟的分步计时。家常菜「西红柿鸡蛋汤」有 1 分钟预设，备料步骤也能打开相同的手动计时面板。
- 本轮未覆盖用户手机，未调用真实模型或识别服务。模拟返回可验证客户端行为，无法评价实际生成质量或校准建议时长。已退出应用时不保证响铃。

## 中文显示和自定义 API（较早预览版的历史验证）

### 当时目标与完成情况

恢复「灵厨」名称，统一中文显示，修复自定义直连验证，并从源码构建含 897 张图的预览版。上一次交付只更新了资源，本轮由 Gradle 重新编译。手机上的正式版和用户的模型服务未操作。

| 任务 | 实现与验证 | 证据 |
|---|---|---|
| LC-48 源码构建 | 已完成 | `assembleDebug`、`testDebugUnitTest`、`lintDebug` 成功。验证包名、签名、897 张图片、安装后哈希和旧食材篮 |
| LC-49 中文显示 | 已完成，模拟器通过 | 首页、选材、设置和主厨中文抽查。放大字号后调整连接状态、验证按钮和底栏。字体子集覆盖校验通过 |
| LC-49 直连兼容 | 已完成本地验证 | `DirectApiCompatibilityTest` 新增 12 项。Android 15 通过设置界面访问本机模拟接口，并在「主厨」收到中文流式回答 |
| LC-50 原服务复验 | 待验证 | 已知用户选自定义 API。尚无原服务模型、脱敏路径和具体报错，无法确认本次命中用户实际故障 |

### 当时修改与排查依据

- `android/app/build.gradle.kts` 不再覆盖预览名称。桌面名称均为「灵厨」，预览包名 `com.lingchu.aichef.preview`，仍与正式包隔离。安装前比对包名与证书。
- `PantryDesign.kt`、`PantryPicker.kt`、`PantryScanScreen.kt`、`Theme.kt` 和通用控件统一相同层级字重。标题子集缺少「推、品、定、制」等字，原来一行中会混用系统回退字体。`scripts/pantry_fonts.py` 按同版本 Noto Serif SC 扩充标题 92 → 205、正文 830 → 908 个字符，保留原先全部字形、字宽及 710 / 555 字重。`MainActivity.kt` 与 `ProfileSettingsScreen.kt` 适配大字号。
- `DirectResponsesGateway.kt` 和 `DirectReply.kt` 保留完整接口路径。只填域名时沿用 `/v1`。验证的输出上限由 Chat 8、Responses 16 调整为 128。兼容顶层文本、标准消息、完整事件流和仅终帧带正文的返回。仅当服务明确拒绝参数时按提示改请求，每种调整最多一次。401、403、429 不切换协议，界面不展示上游原始错误。
- `MainViewModel.kt` 区分接口可达和收到有效正文，改配置后重置旧状态。原行为在新增测试中的前 8 项有 6 项失败。模拟器首次在 320 dp、1.6 倍字号下复现状态与按钮截短，调整后复测。用户原始服务未参与这些测试。

### 当时验证

- 便携 JDK 17、SDK 35、Gradle 8.10.2，按[工程说明](PROJECT_CONTEXT.md)临时映射 Android 目录，离线构建 `-Ppreview=true`。Android 9 个测试类共 76 项通过，0 失败、0 跳过。Lint 为 0 错误、4 条既有警告，涉及调试网络配置、图标目录与两处单色图标。映射已释放。
- `python scripts/pantry_fonts.py` 校验界面和词表。`python scripts/pantry_coverage.py` 核对 897 张图、1,739 个名称和常用原名 318/324。`python scripts/build_kitchen.py` 确认 610 条检索参考、272 道离线跟做菜。后端 `uv run --frozen pytest -q` 离线 65 项通过，1 条 Starlette 弃用提示。
- 使用 Build Tools 35.0.0 核对包名、版本、调试签名。`灵厨.apk` 为 1.5.0-preview（10），SHA-256 为 `83ef4fb9d38cf45eee1a0a73a26c51c8d46db06ff5ea85e6fcb53193fddddb5b`。Android 15 模拟器 `adb install -r` 覆盖升级，同一证书，已安装文件哈希一致，保留 6 项食材。APK 中 897 张图、索引、菜谱和两份字体与源码逐个一致。分类、选材、取消、拼音和连续滚动通过。
- 在模拟器内选择「API 直连」，用回环模拟服务和测试凭据覆盖标准 Responses、顶层文本、Chat 协议及参数回退、仅流式可用、长度不足、401 与 HTML 页面。手填 `/responses` 后，验证和主厨均访问同一路径。只发送本地模拟请求，未调用付费模型、未消耗拍照识别额度。
- `git diff --check` 通过。无正式签名、标签或发布操作。仓库内的旧预览哈希仅用于追溯。

## 图库扩充（2026-12-22 较早的历史验证）

### 当时目标

把项目方交付的食材图加入现有离线图库，保留搜索、推荐、旧食材篮和原始配图。LC-47 负责本批入库，LC-44 继续跟进缺图。

### 图库扩充完成情况

《灵厨-800常见食材清单》有 440 项附图。360 项新增，80 项由别名独立配图，其中 `XO酱` 原以 `xo酱` 共用干贝酱图片。保留原来 457 张图片和全部主名、图片 ID、分类。9 类共 897 张独立图，含 842 个别名可查 1,739 个名称。其余 360 项中，38 项已有共用图，322 项尚未收录，均未建空卡。

### 进度与验收

| 项目 | 实现状态 | 验证状态 | 本轮证据 |
|---|---|---|---|
| LC-47 图片与名称 | 已实现 | 本轮通过 | 原表和 440 张源图、457 张原 WebP 逐一核对 SHA-256。897 张包内图片均能解码且无重复像素，全部主名和别名与包内资源对应 |
| LC-47 检索及识别后处理 | 已实现 | 本轮通过 | JVM 用 `PantryCatalog` 读取预览 APK 的真实索引，逐项检查 897 张图卡的分类和主名、842 个别名、440 个模拟识别名称和 880 次拼音与首字母检索，以及 14 组首条命中 |
| LC-44 跟做优先图 | 部分实现 | 本轮通过 6 项 | 补入肉松、百合、虾滑、金枪鱼罐头、干鱿鱼、虾干。其他 9 项见 [TODO](TODO.md) |
| LC-47 覆盖升级与选材 | 已实现 | 本轮通过 | Android 15 独立模拟器从上一版搜菜预览升级，旧篮中的鸡翅保留。界面从 457 项变为 897 项。实测包与交付 APK 的 SHA-256 相同 |
| LC-48 标准构建 | 尚未完成验收 | 未测试 | 本次复用已有程序并更新资源。未跑全量 Gradle 和 Lint，真机与真实模型未测 |

### 修改位置与变化

- `android/app/src/main/assets/pantry/lc800-*.webp` 新增 440 张 240 × 240 透明缩略图，约 6.34 MiB。`assets/licenses/Pantry-notices.md` 记录来源和编号。项目方的 PNG 与 Excel 留在仓库外。
- `android/app/src/main/res/font/pantry_text.ttf` 沿用原字体版本和 555 字重，补齐主名、别名缺少的 356 个字符。新子集共 830 个字符，原有 474 个字符的字形和字宽一致，标题字体不变。
- `android/app/src/main/resources/pantry.tsv` 收录独立主名，转移精确别名，补充食用百合、白蔻等 17 个别名。`scripts/build_search_pinyin.py` 和 `dish-pinyin.tsv` 让搜菜与选材沿用相同的主名读音。
- `contracts/food/lingchu-rules.json` 只向 `scanNames` 补入 364 个名称。其他规则、用量、菜谱、评分及应用程序代码不变。`scripts/pantry_coverage.py` 校验归一化后的重名、词表及拼音一致性。`backend/tests/test_kitchen_data.py` 增加对拆分、复核标志及独立名称的回归。
- 更新项目说明、日志及交接三件套。保留以下搜菜和旧版合并记录，相关数字只描述当时版本。

### 已验证方案

- Python 3.14，根目录 `python scripts/build_search_pinyin.py` 索引 2,426 词，`python scripts/pantry_coverage.py` 常用原名 318/324（98.15%），常备调料 75/75，`python scripts/build_kitchen.py` 确认检索参考 610 条、离线跟做 272 道。均退出 0。
- Python 3.12，后端目录离线运行 `uv run --frozen pytest -q`，缓存放工作区。退出 0，65 项通过、0 失败、0 跳过，1 条 Starlette 客户端弃用提示。
- Android Studio JBR 25、JUnit 4.13.2，临时映射 Android 目录，用已有 Debug 编译类、测试类和本轮资源在 `app` 目录执行全部 8 个测试类。退出 0，64 项通过，0 失败、0 跳过。`KitchenCoverageTest` 回放 1,772 组。借用本机可用 JVM 依赖，此结果不能替代指定工具链干净构建。
- 本地预览 `com.lingchu.aichef.preview`，1.5.0-preview（10）。以上一版搜菜预览为底包，新增 440 张 WebP 并替换 5 个文件，包括图库索引、拼音索引、共享规则、图片说明与正文字体。其余 939 个 ZIP 条目逐项一致，包括 10 个 DEX。Build Tools 36.0.0 的 `zipalign`、`apksigner verify` 与包名核对通过，沿用同一调试证书。SHA-256 为 `a8a5c40b53f6ee82412720669b406695428a1453aae5e0923e29ff9ad2187f12`。

- Android 15 模拟器上通过 `adb install -r` 同签名覆盖，水产分类 144 项。旧版输入 `jichizhong` 得到鸡翅，更新后得到鸡翅中。`jichi` 展示四张不同图片，鸡翅与鸡翅中可分别勾选，老抽、酱油、虾滑、百合可同时入篮。连续 4 次滑动可见条目均变化，返回后 6 种选择保留。`tu` 仅命中土豆、兔肉、吐司、土豆淀粉，`sou` 无命中。

## 上一版搜菜与 AI 补全（2026-12-21 历史验证）

### 当前目标

LC-45 允许用户直接查找菜名、食材、做法或口味。保留「推荐菜品」与「AI 定制」，不增加做法专区或第三个推荐模式。

### 当时实际完成

在已有的 610 条检索参考、272 道离线跟做菜和免填克数流程上添加搜索。输入时仅查本地。按搜索键后，在 AI 补充开启、档案可用且没有同款完整卡时提名，去重后自动补成跟做卡。先显示本地菜和可用参考，生成中的菜有单独状态，完成后更新本行。无网络也可跟做本地菜。未消耗真实模型或识别额度。

### 进度与验收

| 项目 | 实现状态 | 验证状态 | 证据 |
|---|---|---|---|
| LC-45 本地搜菜 | 已实现 | 当时通过 | 空篮、拼音、别名、主味、主料、时长、去重及饮食限制见 `DishSearchTest` |
| LC-45 搜菜两轮生成 | 已实现 | 当时通过 | `test_dish_search.py`、`DishSearchTest` 覆盖 FastAPI、Responses 与 Chat Completions 的模拟请求、错菜剔除、单张重试、切换搜索词及重复提交 |
| LC-45 界面 | 已实现 | 当时通过，模拟模型 | 独立 Android 15 测试机由上一版预览包覆盖安装，空篮输入 xiangla 得到 8 道本地菜。点击搜索后，本机 FastAPI 配合模拟模型补出香辣虾、香辣排骨和香辣鸡爪煲。进入跟做后返回原位。细搜香辣排骨只生成一道，排除土豆炖排骨。同款干锅土豆片未发请求。断开后端仍可搜红烧，并打开红烧冬瓜四步跟做 |
| LC-46 真实模型与真机 | 尚未完成验收 | 未测试 | 未调用真实服务，未安装至用户手机。验收见任务清单 |

### 修改位置与变化

- `DishSearch.kt`、`RecipeRagEngine.kt` 复用菜谱库及档案检查，`scripts/build_search_pinyin.py` 生成 `dish-pinyin.tsv`。不改配方、配图、用量或原有食材别名。
- `DishSearchController.kt`、`MainViewModel.kt`、`RecipesScreen.kt`、`DishSearchUi.kt`、`RecipeCookModeView.kt` 管理查询、卡片和跟做。清空或改词取消旧请求，更新厨房条件后只重查本地。空篮不展示 0 分和全部缺料。
- `ChefGateway.kt`、`LocalBackendGateway.kt`、`DirectResponsesGateway.kt` 与 `backend/app/search.py`、`main.py`、`models.py`、`safety.py`、`sol_client.py` 接入两阶段请求。检索时不要求已有主料，原推荐保留此条件。
- 新增共享规则 `contracts/food/dish-search.json`。同步更新 `backend/export_contract.py`、`contracts/api-v1.schema.json` 及 [接口说明](docs/spec.md)。

### 已验证方案

- 根目录 `python scripts/pantry_coverage.py` 退出 0，常用原名 314/324。配方文件及用量表与当时开工快照一致。
- 后端目录 `uv run --frozen python export_contract.py` 及 `uv run --frozen pytest -q` 退出 0，指定工作区临时缓存。64 项通过，0 失败、0 跳过，1 条 Starlette 客户端弃用提示。
- Android 按 [工程说明](PROJECT_CONTEXT.md#启动与复现) 使用会话级 JDK 17 和原预览调试签名。单工作线程、进程内编译，`testDebugUnitTest :app:lintReportDebug --rerun lintDebug assembleDebug` 退出 0。64 项通过，0 失败、0 跳过。Lint 0 错误、4 项原有警告。
- `com.lingchu.aichef.preview`，1.5.0-preview（10），与上一份推荐改版预览包证书一致。APK 内 457 张食材图、菜谱、食材索引、拼音和规则均核对通过。SHA-256 为 `66ce4e31f042b7c5b8c0c902029f1023000c79351d705ebb6988c1e3fdecede0`。

## 前次合并及推荐改版记录（历史验证）

下面保留 LC-36 至 LC-44 的原始测试口径和旧包摘要。当前图库预览以页首为准。

### 此前目标

识材页和荐菜页只保留「推荐菜品」「AI 定制」两个入口。缺料只用于提醒和计算主料匹配度。第 2 项完成选图清单，等待用户收图，暂未新增或替换图库。

### 此前完成

在桌面主仓库已有合并工作树上修改。对照家庭用量交接和本地文件，确认 610 条检索、272 张跟做卡、图库索引和用量表沿用原数据。保留已合入的拼音修复、展柜、跟做复查、计时、备份和签名配置。未改动原家庭用量目录或发行文件。

食材网格改用全屏窗口，取消下拖关闭，只有主动更改搜索词或分类才回到顶部。两端共用调味判断，使用时显示原用量。洋葱、蒜苗、蒜苔照常参与匹配，香煎蒜瓣仍以蒜为主料。

「推荐菜品」按已选主料比例排列，至少命中一种主料，缺多种也能查看。菜名下展示已备种数、匹配度和缺少的主料，超过两种可展开。采购保留手动操作。「AI 定制」先选搭配，点击「开始定制」或「换一批」才请求模型。保留饮食档案、厨具、时长与免填克数。

### 历史验证

| 范围 | 实现状态 | 验证状态 | 结果 |
|---|---|---|---|
| LC-43 推荐改版 | 已实现 | 本地验证 | 两入口、换批、缺料展开、双端检索和模拟应答。未调真实模型 |
| LC-44 食材补图 | 等待收图 | 已核对清单 | 从 272 道跟做菜核出的 28 个待处理原名中，15 个拟单独补图，3 个待核形态，10 个只作调味提示。与全库常用原名口径不同 |
| LC-41 全屏选材 | 已实现 | 模拟器通过，真机未测 | Android 15 上旧弹层两次均在第 4 次反向滑动时退出，新版保留在列表。全屏版额外验证 90 次有效滚动，最终包复走原 5 个手势 |
| LC-42 调味计分 | 已实现 | 当时通过 | 272 张跟做卡中 118 道计分集合改变，含 104 道以葱姜蒜调香的菜。辣椒炒肉加蒜前后主料均 2/2，跟做单列大蒜 2 瓣 |
| LC-36 图库检索 | 已实现 | 当时通过 | 457 张与前一合并包逐张一致。全屏版实测 `tu` 只列四项，完整拼音和别名由单测覆盖 |
| LC-37 家常库 | 已实现 | 当时通过 | 610 条检索，272 道跟做，888 步。复算全部主料，保留配方原名 |
| LC-38 家庭用量 | 已实现 | 当时通过 | 不填克数，按食材种类决定是否缺料，269 道显示人数，3 道显示一锅 |
| LC-14 实机 | 部分实现 | 仅历史验证 | 真机结果限合并前的两个预览包。合并包通过 Android 15 模拟器覆盖，真机双网关尚未测试 |
| LC-15、LC-39 发布 | 尚未实现 | 未测试 | 正式同签名升级、许可和实做核对均待办 |

### 之前的修改

- LC-43 在 `MainViewModel`、`PantryDesign`、`RecipesScreen`、`RecipeRecommendationComponents` 更换入口和卡片。在 Android 的 `Models`、`MealRules`、`RecipeRagEngine`、`DirectResponsesGateway`、`SafetyFilter` 和后端 `main.py`、`rag.py`、`safety.py` 同步移除缺料门槛。旧版客户端的补料请求按普通单菜处理。
- LC-41 修改 `ui/screens/PantryPicker.kt`、`PantryScanScreen.kt`。新入口 `PantryCatalogScreen` 保留搜索、类别、选中状态与筛选清除，返回或完成可退出。
- LC-42 修改共享规则、安卓 `SafetyFilter`、`MealRules`、`Models`、`RecipeRagEngine`、`DirectResponsesGateway` 和后端 `safety.py`、`rag.py`、`main.py`。推荐和跟做在 `RecipeRecommendationComponents.kt`、`RecipeCookModeView.kt` 分开标注主料与调味。
- Android 测试见 `KitchenRegressionTest`、`KitchenCoverageTest`、`LingChuCoreUnitTest`、`RecipePortionsTest`。后端见 `test_quality.py`、`test_kitchen_data.py`、`test_contracts_and_safety.py`、`test_review_regression.py`。

### 前次合并保留的文件

- `scripts/kitchen_cards.json`、`scripts/batch03_cards.json`、`scripts/build_kitchen.py` 维护新增卡。两端检索资源、Android 完整卡和用量表同步。
- `contracts/food/lingchu-rules.json` 和 `contracts/fixtures/kitchen-names.json` 驱动两端的名称核对、识材复查与推荐提示。主料与常备品分开，配图不充当替代关系。
- `PantryCatalog.kt`、`PantryPicker.kt`、`PantryScanScreen.kt`、`MainViewModel.kt` 负责检索、录入与按名提交。`RecipePortions.kt` 只处理展示。时间上限增加至 240 分钟。
- 检索、双网关、后端接口和两端测试按新数据同步。保留 `docs/verification-1.5.md` 记录原开发版，新增[合并证据](docs/verification-1.5-local.md)。

### 之前的验证

Python 3.12、JDK 17、API 35。根目录 `python scripts/build_kitchen.py` 和 `python scripts/pantry_coverage.py` 通过，常用原名 314/324。后端 `uv run --frozen pytest -q` 指定可写缓存目录，59 项通过，1 条测试客户端弃用提示。Android 的 `testDebugUnitTest lintDebug assembleDebug` 全部通过，58 项单测，双端均无失败和跳过。Lint 0 错误、4 条原有警告。复现见[工程说明](PROJECT_CONTEXT.md#启动与复现)。

- 对照双端 1,332 组默认条件和 457 组放宽条件，前三条检索结果一致。默认条件含 175 组常用菜篮 × 5 种搭配及 457 次单种食材。逐道复算 272 张卡，分别移除主料 581 次、常备调香 1,041 次，缺料和计分均符合预期。
- 默认 30 分钟、炒锅和电饭煲，457 种食材逐项单选，123 种有本地跟做菜。用相同数据回算旧规则，要求齐全为 50 种，允许再缺一种为 93 种。该数字描述食材与离线菜的关联，不衡量图片识别。
- 前一版已在 Android 15 模拟器测试连续反向、冷启动和收键盘后各 30 次有效滑动。真机间歇性断触尚未复验。
- Android 15 独立模拟器覆盖安装通过。猪肉加青椒时《辣椒炒肉》2/2，加蒜不改变得分。只留猪肉显示缺青椒、50%，只选牛肉时《黑椒牛柳》缺洋葱和青椒，重启后仍为 33%。只选玉米粒时《松子炒玉米》为 25%，三种缺料可展开、收起并进入跟做，未自动入采购清单。只选青椒换批为 10 道、8 道。仅选生抽提示补选主料，单选大蒜保留《香煎蒜瓣》。AI 搭配可切换并返回，未连接真实模型，未安装到真机。
- 本地预览包 `com.lingchu.aichef.preview`，1.5.0-preview（10），调试签名 V2 通过。已核对安装后的摘要、共享规则、食材索引、全部图片、用量表与两份菜谱资源。APK SHA-256 为 `966dfe91f10041d3cc4533afdc92a6a323edb9143f24f760030152b79ad91cba`。

## 尚未解决的问题

LC-50 待用原自定义服务核对实际返回。LC-46 等待真实后端与直连服务的菜名相关性、耗时、合规返回率和真机验收。

LC-44 补图，LC-14 合并版真机与双网关，LC-16 问答完整回归，LC-17 六个常用原名暂未配图，LC-18 兼容性警告，LC-39 家庭试做与计时校准，LC-40 窄屏大字排版，LC-15 扩大旧版数据升级覆盖。

## 下一步最优先任务

LC-50 先确认预览版内有独立的自定义配置。用用户提供的脱敏路径、模型名和报错定位差异。获准调用后，用同一模型按顺序验证设置页和主厨短问答，仅记录协议、状态、耗时与是否有正文。不得收集密钥。LC-44 等候后续图源，LC-46 等待模型测试授权。

## 尝试失败及复验条件

- 上轮图库扩充时原便携工具链不可用，本轮已恢复并复建。JVM 首次漏加 `BuildConfig` 路径导致 2 项失败，加入原 Debug 的 Java 编译目录后全量复跑通过。
- 本机独立 Android 15 模拟器首次启动报 `0xC0000135`，补入运行库后又停在图形初始化。在工作区临时副本按同一版本补齐 SwiftShader 和 Vulkan 运行库，使用软件渲染并关闭 Vulkan 后正常启动。覆盖安装与界面回归通过，未改系统 SDK、用户手机或正式包。

### 历史排障

- 首次并行构建和启动模拟器时，进程中断。改用单工作线程、进程内编译，构建和模拟器分开运行。PowerShell 需要给整项 `"-Pkotlin.compiler.execution.strategy=in-process"` 加引号。旧测试报告不能作为本次证据。
- 首次构建使用的默认调试证书与前一份交付包不同。改用前一版的会话级调试签名目录，再核对两份安装包证书，未卸载原应用。
- 本机独立模拟器启动时找不到运行库。在工作区临时目录使用同一 SDK 的运行库和软件渲染启动，未修改系统设置和 SDK。
- 起初干辣椒的加分过高，导致酸辣土豆丝排在干锅土豆片前面。实测精确搜索又混入酱香微辣的土豆炖排骨。已按主味、做法和主料收紧，保留两条回归用例。

- 新卡片拆分后首轮编译漏导入 `primaryCount`，且 `FlowRow` 的布局注解随函数移动。修正后重新完整构建并验证。
- 初次覆盖出现 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`。恢复原预览版的会话级 `ANDROID_USER_HOME` 后，核对证书再覆盖成功。未卸载、未清数据。
- 葱免计分后，西红柿鸡蛋汤和西红柿炒鸡蛋同分。测试检查两者并列且均无缺料。辣椒炒肉的原方指定猪瘦肉，跟做卡写猪肉，继续分别核对。修复测试中 `primaryTotal` 导入遗漏和用量测试漏传菜名后，全量复验通过。

- 未配置模型时，输入校验测试曾得到 `503 == 422`。仅在该测试内提供本机虚拟依赖，保留配置缺失的独立测试。复跑后通过。
- Windows 将 Android 子目录映射到盘符根后，两个资源任务曾报 `Failed to create MD5 hash for file content`。通过初始化脚本显式指向原仓库共享目录后通过，退出时解除临时映射。旧增量报告不能代替本轮结果。

## 接手注意事项

先读 [项目说明与命令](PROJECT_CONTEXT.md) 和 [任务清单](TODO.md)。历史基线见 [原开发版验证](docs/verification-1.5.md) 和 [之前的本地合并](docs/verification-1.5-local.md)。正式版对应 `v1.5.0`。先运行 `python scripts/pantry_coverage.py` 并核对 897 张图、1,739 个名称和 318/324 的覆盖率，再按 LC-50 复验。不要提交本机配置、私人照片、签名文件、APK 或压缩映射。
