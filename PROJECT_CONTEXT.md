# 灵厨项目背景与开发说明

2026-12-22 20:02:28+08:00 · main · 代码提交 `46e06a252d37a92fef7d924bb43ba70c18433bdb` · v1.5.0（10）· 核验时仅三份交接文档待提交

[本轮交接](HANDOFF.md) · [任务清单](TODO.md)

## 用途与技术栈

灵厨面向家庭烹饪。用户拍摄或手动录入食材，依据厨房档案得到推荐，查看所缺主料并进入分步跟做，可按菜提问、收藏和打卡。

| 层次 | 当前版本或约束 | 依据 |
|---|---|---|
| Android | v1.5.0 正式版，versionCode 10，最低 API 29，编译与目标 API 35，JDK 17 | `android/app/build.gradle.kts` |
| 构建与界面 | Gradle 8.10.2、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.12.01 | `android/gradle/wrapper/gradle-wrapper.properties`、`android/build.gradle.kts` 与应用构建文件 |
| 后端 | v1.5.0，Python 3.12.x、FastAPI、Pydantic、HTTPX、Pillow、uv | `backend/pyproject.toml`、`backend/uv.lock` |
| 离线跟做 | 272 道家常菜、888 个步骤，含用量与单菜来源 | `android/app/src/main/assets/home-recipes.json` |
| 检索 | 610 条检索参考，含 HowToCook 374 条、改编 161 条和 AI 原创 75 条。模型生成仍需要上游连接 | `scripts/build_kitchen.py`、`backend/data/recipes_kb.json` |
| 离线配图 | 9 类、897 张 WebP、含别名共 1,739 个名称。主图、字体与食材图随 APK 安装 | `PantryCatalog.kt`、`pantry.tsv`、[素材说明](android/app/src/main/assets/licenses/Pantry-notices.md) |

## 目录与职责

```text
android/
  app/src/main/java/com/lingchu/aichef/
    MainActivity.kt          Compose 入口和页面切换
    ui/                      MainViewModel、屏幕与组件
    data/                    模型、网关、检索、档案、计时清洗和对话策略
  app/src/main/assets/       端侧食谱、pantry/ 食材图、licenses/ 来源与许可
  app/src/main/resources/    pantry.tsv 名称、图片、分类、拼音和来源索引
  app/src/main/res/          识材页主图和两份 Noto Serif SC 字体子集
  app/src/test/              Android JVM 回归测试
backend/
  app/                       HTTP 路由、模型调用、图片处理和推荐规则
  data/                      后端食谱
  tests/                     接口、模型格式与业务规则测试
  export_contract.py         从 Pydantic 模型生成 API 契约
contracts/
  api-v1.schema.json         共享接口定义
  fixtures/                  双端推荐及饮食限制样例
  food/lingchu-rules.json    别名、常备调料和受限词
scripts/                     HowToCook 源数据解析、图库覆盖率检查
docs/                        验证记录、接口说明和 images/ 界面截图
```

## 架构与数据流

1. `PantryScanScreen` 调用 `MainViewModel`。相机与系统选图共用 `ImageCompressor`，由当前网关识别，返回名称后在手机配图。食材篮完整保存到 DataStore，每行的 `omitted` 记录本餐是否排除。旧数据缺少该字段时默认为参与本餐。每次推荐仍限 1 至 40 种。
2. 「推荐菜品」从 `RecipeRagEngine.homeMeals` 取得最多 10 张本地跟做卡。至少命中一种主料。主料匹配度按已备种数除以所需种数，换算为百分比后四舍五入，缺几样都可展示。同分时优先命中种数、开启的口味偏好和较短耗时。换批优先展示没看过的菜。菜名下可展开缺料，采购须手动触发。
3. 「AI 定制」才显示随心单菜、一荤一素、两菜一汤、一人快手和减脂轻食。选搭配后主动生成。通过 `LocalBackendGateway` 访问 FastAPI，或由 `DirectResponsesGateway` 调用 Responses 或 Chat Completions。连接失败回到本地推荐。双端按主料覆盖率排序，不按缺料数另扣分。仍复核饮食限制、厨具、时间和组合角色，最多返回 3 道。
4. `MealRules` 和 `backend/app/safety.py` 按已备主料数除以所需主料数计算，排除常备和调香用料。明确写入步骤的已知漏料纳入核对。按档案过滤厨具与时间，一人快手上限 15 分钟。套餐缺角色时提示。篮子变更会刷新推荐、收藏、组合和自动采购，旧请求不能覆盖新选择。
5. AI 定制与搜菜补全共享 `recipeAmountPrompt` 和 `recipeStepPrompt`，按家常菜格式提供人数、参考用量、火候、操作、贴士和预设时间。`StepDuration` 解析明确的复合时长。区间或分段操作交由 `ManualStepTimer` 设置单段倒计时。`SavedTimer` 用菜名、步骤内容及步骤号定位，同一次开机按单调时钟恢复，重启设备或无法核对启动计数时回退到保存的暂停值。`DishArchive` 导出作品 JSON 和本机展柜照片，跳过缺失或越界文件，去掉聊天标识。展柜满 60 条时由用户决定如何腾出空间。
6. 后端 `AnswerGuard` 和手机 `guardAnswers` 在有饮食限制时按句核对流式正文。`ChatPolicy` 从对话恢复失败问题、原步骤和历史，重试时采用当前档案。「独立新聊」不携带旧菜和步骤。停止回答会取消底层请求。
7. `ConnectionSnapshots` 串行处理配置加载与保存。`CredentialStore` 用 Android Keystore 加密整份配置，`PreferencesRepository` 写入 DataStore，兼容旧版迁移。读取失败时暂停覆盖和联网，可手动重试。改地址后重新填写对应凭据。配置检查与模型实际回答分别记录。

### 菜品搜索

- 「荐菜 → 本餐」的搜索框独立于两种推荐模式。输入后等待 130 毫秒再查手机上的完整卡和参考。菜名、食材、做法、口味与拼音都可检索。重点口味还需配料或步骤佐证。搜「香辣」时，明确写出主味的菜优先于只用少许干辣椒的菜。没有全站搜索量，首版按相关性和家常做法推荐，不展示热榜。
- `RecipeRagEngine.dishSearch` 延迟构建索引。共享 `contracts/food/dish-search.json` 中的搜索别名只用于搜菜，在食材匹配与过敏检查中沿用原规则。更新菜名或食材词表后，在有 `pypinyin` 的构建环境运行 `python scripts/build_search_pinyin.py`，核查 `dish-pinyin.tsv`。手机无需安装拼音依赖。
- `DishSearchController` 在提交时发送查询、档案、选择参与本餐的食材名称和已启用的口味偏好，不发送库存重量、照片或展柜记录。支持只查本地。搜索结果与推荐列表隔离，不写入公共库。收藏和跟做复用已有功能。
- 模型第一轮最多列 5 道，手机合并重名、优先不同主料，已有完整卡直接打开。第二轮最多写 3 道，每份的返回编号与菜名必须同为候选标题。重新检查主料、风味、步骤、时长、厨具及饮食限制，按当前篮子核对缺料与调味，核实同菜参考。失败项可单独重试。只用于本次搜索的排除词不写入档案。

### 调味与主料

- `contracts/food/lingchu-rules.json` 保留原始 `staples` 供建库。两端在运行时按规范名整词查找 `seasonings` 和 `dishSeasonings`。例如葱姜蒜、白胡椒粒、常用调味酱只标注，不加入评分分子、分母、缺料或自动采购。个别用法按菜名区分，如五香水煮蚕豆的茴香。调味使用原始用量，继续核查过敏和忌口。
- `seasoningMains` 记录以调味食材为主的特例。《香煎蒜瓣》只在选了蒜时命中，卡片显示主料，隐藏进度条。洋葱、蒜苔和蒜苗依旧按蔬菜判断。编辑菜名或规则时，复核对应特例和两端测试。
- 接口字段不变。调香用料与常备品沿用 `matched_ingredients` 传递，卡片与跟做按菜品用途分开展示，不能由此推断用户已购买。手动添加的购物条目保留。检索原方有时要求具体部位，跟做卡可另用通用名称，不能据此建立双向等价。

### 识材与配图

- `MainActivity` 只在识材标签使用 `PantryNavigation`。`PantryDesign.kt` 管理纸色、深色、主图、拍照栏和底部选菜入口。未保存主题的新安装默认浅色，已有偏好保持不变。
- `PantryPicker.kt` 提供 10 个常用入口、手动输入和完整分类图库。首页和修改页只填名称，点图片可直接入篮。全屏 `PantryCatalogScreen` 继承首页查询，显示结果数和「清除筛选」。仅网格负责纵向滑动，选中和收起键盘保留当前位置，搜索词或分类变化才请求回到顶部。加号按输入的原文添加，适用于没有专图的家庭食材。
- `PantryCatalog` 延迟读取 UTF-8 索引。每行有六列，由制表符分隔，依次为主名、分类、图片 ID、空格分隔的别名、拼音与首字母、来源分类。图片位于 `assets/pantry/<ID>.webp`。Coil 通过本地资源地址按需解码。
- LC-47 已按清单原序号打入 `lc800-<三位序号>.webp` 共 440 张。旧图和旧 ID 保留，原别名升为主名时从原卡移出，拼音也随之迁移。图卡别名只负责查找，共图关系不能充当配方替代规则。LC-44 的 15 项优先图已补 6 项，其余见任务表。 继续接图时核对 `pantry_text.ttf` 字符覆盖，保留原字符和项目字体名称。
- 继续导入时先核对清单名称与源图，再用空白裁边、保持比例和透明背景生成 240 × 240 WebP。只给实际到图项建卡，不重排序号。核对名称规范化后的唯一性及 `scanNames`，运行 `python scripts/build_search_pinyin.py` 与 `python scripts/pantry_coverage.py`。前者读取图库人工校准的主名拼音，后者检查两份索引、别名和文件一一对应。
- 第五列前两项为主名的全拼和首字母，允许前缀匹配。别名的拼音和首字母须完整输入。输入 `tu` 不会根据土鸡蛋联想到鸡蛋，英文图片 ID 也不参加匹配。
- `EditableIngredient.forRecommendation` 只提交名称，历史用量仍可随同一食材保留。配方卡和跟做使用 `RecipePortions` 与 `portion-guide.json`。人数和用量提示不会改变库存、缺料或采购。269 道标人数，3 道标整锅。
- `photoFor` 优先精确名称和别名，其次尝试去除数量或描述。未知项显示叶子图标并保留可编辑原文。拼音与部分匹配只提供候选。`identity` 使用较小的明确同义词表去重。生抽和老抽、鸡蛋和鸡蛋液可以分别入篮。推荐、忌口及过敏原核对继续使用两端共享规则。
- 家用场景优先离线配图。搜索无需把食材名或照片发到图床。相机及相册的识别请求仍会把压缩图发给当前配置的识别服务，AI 定制与主厨问答仍需相应网关。腾讯静态托管未启用。日后若需独立更新，可仅托管可公开分发的补图与版本索引，保留本地回退，家庭原片和密钥不放入静态站点。

### 自定义 API 直连

- 在「口味与设置」中选择「API 直连」。输入完整 `/responses` 或 `/chat/completions` 地址时只请求指定路径。基础地址按模型和已确认的协议选择路由，裸域名默认补 `/v1`。
- `DirectResponsesGateway.kt` 发送请求。`DirectReply.kt` 核对 JSON、事件流和截断状态。只有收到非空有效正文才显示模型已验证。遇到认证失败和限流时保留状态码，不回显网关原文。换地址后清除该地址关联的旧凭据。
- 本地覆盖见 `DirectApiCompatibilityTest.kt`、`NetworkRegressionTest.kt` 和 `DishSearchTest.kt`。真实服务、设备和调用授权见 LC-50。

### 本地后端接口

| 请求 | 用途 |
|---|---|
| `GET /healthz` | 检查后端进程可达性，不调用模型 |
| `GET /api/v1/ready` | 验证访问口令与后端模型配置，无上游推理请求 |
| `POST /api/v1/ingredients/recognize` | 上传字段 `image`，返回识别结果与待确认标记 |
| `POST /api/v1/recipes/search/ideas` | 按搜索词、档案、可空菜篮和偏好提名 0 至 5 道菜 |
| `POST /api/v1/recipes/search/generate` | 将 1 至 3 个候选写成原有 Recipe 格式，独立检查 |
| `POST /api/v1/recipes/recommend` | 传食材、档案、模式、至多 20 个排重标题及偏好 |
| `POST /api/v1/chef/ask` | 非流式问答 |
| `POST /api/v1/chef/ask/stream` | SSE 的 delta、done、error 事件 |

## 关键约束与理由

- Android Gradle 使用相邻的 `contracts/food` 作为主资源目录，测试读取 `contracts/fixtures`。后端也按仓库相对路径加载规则。部署时保留目录关系，防止两端词表分叉。
- 应用 API 契约保留现有引用路径 `#/defs/...`。修改 `backend/app/models.py` 后运行导出脚本、复核差异，再执行两端测试。上游模型生成格式由 `backend/app/sol_client.py` 另行维护。
- 普通安装只允许覆盖，失败时停止。多设备连接必须指定目标。调试预览包名为 `com.lingchu.aichef.preview`，正式版为 `com.lingchu.aichef`，各自存储独立。两者的桌面名称均为「灵厨」。预览版不能读取正式版保存的密钥。
- 后端运行时可成对设置 `AI_CHEF_BASE_URL` 和 `AI_CHEF_API_KEY`。未设置时有本机配置回退，见 `backend/app/config.py`。测试时使用模拟客户端。不得把可用凭据、私有签名文件或真实对话用作样例。

## 启动与复现

以下 PowerShell 片段分别从仓库根目录执行。先配置 JDK 17 和 Android SDK 35。Android Studio 打开 `android/` 子目录，SDK 路径可写入本机的 `android/local.properties`，示例见 `android/local.properties.example`。

**后端离线测试与本地启动**

```powershell
Set-Location backend
uv sync --frozen
uv run --frozen pytest -q
uv run --frozen uvicorn app.main:app --host 127.0.0.1 --port 18790 --no-access-log
```

首次同步依赖可能需要联网。另开终端执行 `Invoke-RestMethod http://127.0.0.1:18790/healthz`。模型联调前确认测试网关和调用授权。真实上游脚本 `backend/tests/smoke_live_sol.py` 不属于离线测试。

**Android 单测与预览构建**

```powershell
Set-Location android
.\gradlew.bat -Ppreview=true testDebugUnitTest assembleDebug lintDebug
```

产物在 `android/app/build/outputs/apk/debug/app-debug.apk`。USB 联调可先运行 `adb devices` 确认目标，再针对该设备用 `adb -s <序列号> reverse tcp:18790 tcp:18790`，应用选择本地后端。正式构建开启 R8 和资源收缩，正式签名证书及密码不随仓库分发。本轮没有新 Release。

中文路径出现类加载错误时，在仓库根目录执行以下 PowerShell。使用空闲的 L 盘，映射后显式传入共享规则目录，防止盘符根目录截断相对路径。环境变量只对当前进程有效。

覆盖已有预览版时，在构建进程设置与上次相同的 `ANDROID_USER_HOME`，使用原调试签名。先用 `apksigner verify --print-certs` 比对新旧调试包，再按目标设备执行覆盖安装。证书不同应停止，保留原应用数据。

```powershell
$root = (Get-Location).Path
$android = Join-Path $root 'android'
$init = Join-Path $root 'scripts/subst.init.gradle'
if (Get-PSDrive -Name L -ErrorAction SilentlyContinue) { throw 'L 盘已占用' }
$prev = $env:LC_SHARED_CONTRACTS
subst L: $android
if ($LASTEXITCODE -ne 0) { throw '盘符映射失败' }
try {
    $env:LC_SHARED_CONTRACTS = Join-Path $root 'contracts'
    Set-Location -LiteralPath 'L:\'
    .\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 -I $init -Ppreview=true testDebugUnitTest lintDebug assembleDebug
    if ($LASTEXITCODE -ne 0) { throw '预览验证失败' }
} finally {
    Set-Location -LiteralPath $root
    subst L: /D
    $env:LC_SHARED_CONTRACTS = $prev
}
```

**正式版构建与核验**

在仓库的 `android/` 原目录执行 `.\gradlew.bat --no-daemon --offline --no-watch-fs --console=plain --max-workers=2 assembleRelease`。通过本机受保护的签名配置构建。使用 `apksigner verify --verbose` 核对签名并与上版比较证书，使用 `aapt2 dump badging` 核对包名、标签与版本。计算 SHA-256，归档对应 `app/build/outputs/mapping/release/mapping.txt`。只把签名 APK 作为发行附件上传。正式版与预览版相互独立。

**维护数据和契约**

- 修改界面文案或图库名称时，用安装了 fonttools 的 Python 执行 `python scripts/pantry_fonts.py`。若有缺字，传入 `--source` 指定与原子集同版本的 Noto Serif SC 可变字体，复查字重、浅色与深色显示。

- 运行 `python scripts/build_kitchen.py` 只校验文件。合并后应得到 610 条检索、272 张离线跟做卡、236 张新增卡。编辑配方时维护 `scripts/kitchen_cards.json` 与 `scripts/batch03_cards.json`。仅在核对来源和人工修改后才用 `--write` 重建。原始参考、家庭改编和 AI 原创须独立标注，项目方已确认本版 161 道改编菜随全部 272 道菜公开分发。保留原始出处，不改写未注明的上游许可。其他批次单独核验。

- 仓库根目录执行 `python scripts/pantry_coverage.py`。加 `--csv pantry-coverage.csv` 可导出带 UTF-8 BOM 的明细。每道菜的同一原名只计一次。主料与常备调料合并后取至少两道菜使用的原名，剔除脚本内列出的 10 个工具和栏目词，泛称仍进入分母。按名称和别名直接匹配，不把推测结果算进覆盖率。
- 扩充图库时先检查可复用图片与许可，再补缺图。添加唯一的 WebP 文件和索引行，避免别名冲突，更新素材说明及其出处，复测浅色和深色。已有缩略图长边 240 像素。更改名称时同步维护拼音索引，必要时补充字体子集，禁止把配图别名批量导入饮食限制规则。
- 契约变更时，在 `backend/` 运行 `uv run --frozen python export_contract.py`。提交前复核 `contracts/api-v1.schema.json` 和样例。
- 重建食谱时在根目录运行 `python scripts/build_howtocook_kb.py <HowToCook目录>`。本次上游为 [HowToCook d9766cb](https://github.com/Anduin2017/HowToCook/tree/d9766cbec47531dd500a3b4585a2d89115606c2e)。脚本会合入追加配方，同时写入两端检索库和 Android 离线卡。请核对菜谱总数、主料、常备调料和两端哈希。

## 当前验收标准

- `RecipeStepTimerTest` 逐道核验 75 道离线 AI 卡的步骤编号、提示、火候及秒数。用「蒜香鸡翅」检查步骤 2 和 3 有 4 分钟和 18 分钟预设。用无时长的备料步骤验证临时计时，检查暂停、微调、重置后恢复「设置计时」。

- 空篮输入 `xiangla` 或「香辣」先见干锅土豆片，不显示蚝油生菜或 0 分。搜索「香辣排骨」时不补虾。输入已有的「干锅土豆片」不重复生成。AI 不可用时本地卡仍能打开。验证真机双网关见 LC-46。

- 本轮后端 66 项和 Android 81 项通过。正式签名构建成功，Lint 为 0 错误和 4 条警告。Android 15 独立模拟器升级后显示 897 项，保留旧食材篮。直连仅在本机模拟服务验收，原服务实测见待办 LC-50。见[本轮交接](HANDOFF.md)，此前场景另见[本地合并回归](docs/verification-1.5-local.md)及[原开发版记录](docs/verification-1.5.md)。
- 「全部食材」在冷启动、连续反向和收起键盘后三种情况下各滑动 30 次。排除列表边界，检查内容随手势移动、没有误选或意外关闭。只选猪肉、青椒，《辣椒炒肉》应为主料 2/2，大蒜仅标注。加入大蒜后分数不变，单选大蒜不能匹配这道菜。
- `PantryCatalogTest` 覆盖图片文件、别名、拼音、检索排序、去重、覆盖门槛及旧数据兼容。当前快照合计 318/324 个常用原名有图，达到 95% 门槛。常备调料 75/75 个有图。真实视觉模型识别准确率另测。
- 识材首页与图库间点选、取消同步。按 `xhs` 搜索并选择西红柿，加入鸡蛋后应直接出现主料 2/2。修改页不要求重量。加入第 41 项后需要选择本餐食材，选 1 项后重启，81 项食材及单项本餐选择应保留。
- 核对库存时缺料清单与得分一致，已排除的菜名不再返回，食材库不把冰箱、擦丝器归类为食材。
- 受限收藏可以保留和移除，但不能进入跟做、加入组合或从该菜自动采购。检查词表无法替代用户核对配料。
- 同一帧含正文和结束原因时分别处理。失败重试保留原问题和步骤，应用当前档案。
- 只选玉米粒，进入「推荐菜品」检查《松子炒玉米》主料 1/4、匹配 25% 和三项缺料展开。只选猪肉时《辣椒炒肉》缺青椒，补齐后显示 2/2。切到「AI 定制」后选择搭配，主动生成前不请求模型。
- 同证书 v1.4.0 → v1.5.0 已在 Android 15 模拟器验证。真机双网关及更多旧版数据的迁移验证见 LC-14 与 LC-15。
