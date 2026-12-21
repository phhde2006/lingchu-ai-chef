# 灵厨项目背景与开发说明

2026-12-21 18:22:09 +08:00 · main · 代码快照 `c5f17f6b3bbb7ab8c9df7037b4c2e3ef064e1c1e` · 写交接前无未提交改动

[本轮交接](HANDOFF.md) · [任务清单](TODO.md)

## 用途与技术栈

灵厨面向家庭烹饪。用户拍摄或手动录入食材，依据厨房档案得到推荐，补齐缺料后进入分步跟做，可按菜提问、收藏和打卡。

| 层次 | 当前版本或约束 | 依据 |
|---|---|---|
| Android | v1.5.0 开发版，versionCode 10，最低 API 29，编译与目标 API 35，JDK 17 | `android/app/build.gradle.kts` |
| 构建与界面 | Gradle 8.10.2、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.12.01 | `android/gradle/wrapper/gradle-wrapper.properties`、`android/build.gradle.kts` 与应用构建文件 |
| 后端 | v1.5.0，Python 3.12.x、FastAPI、Pydantic、HTTPX、Pillow、uv | `backend/pyproject.toml`、`backend/uv.lock` |
| 离线跟做 | 36 道独立整理的家常菜、144 个步骤，含用量与单菜来源 | `android/app/src/main/assets/home-recipes.json` |
| 检索 | HowToCook 374 条检索参考，两端均可本地检索。模型生成仍需要上游连接 | `scripts/build_howtocook_kb.py`、`backend/data/recipes_kb.json` |
| 离线配图 | 9 类、457 张 WebP、含别名共 1,359 个名称。主图、字体与食材图随 APK 安装 | `PantryCatalog.kt`、`pantry.tsv`、[素材说明](android/app/src/main/assets/licenses/Pantry-notices.md) |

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
2. 「现在就能做」与「再买一样」从 `RecipeRagEngine.homeMeals` 取得主料已齐或缺一样的本地卡，最多 10 张。推荐和聊天需要网络时通过 `LocalBackendGateway` 访问 FastAPI，或由 `DirectResponsesGateway` 调用 Responses 或 Chat Completions。AI 定制失败可退回本地。
3. `RecipeRagEngine` 与 `backend/app/rag.py` 使用规范食材名检索。可选点缀不计缺料，仍按饮食限制筛选。AI 生成结果由双端复核，最多 3 道。AI 补料要求至少命中 1 样非常备食材，额外缺 1 至 2 样。
4. `MealRules` 和 `backend/app/safety.py` 按已备主料数除以所需主料数计算，常备品单列。明确写入步骤的已知漏料纳入核对。按档案过滤厨具与时间，一人快手上限 15 分钟。套餐缺角色时提示。篮子变更会刷新推荐、收藏、组合和自动采购，旧请求不能覆盖新选择。
5. `StepDuration` 解析明确的复合时长。`SavedTimer` 用菜名、步骤内容及步骤号定位，同一次开机按单调时钟恢复，重启设备或无法核对启动计数时回退到保存的暂停值。`DishArchive` 导出作品 JSON 和本机展柜照片，跳过缺失或越界文件，去掉聊天标识。展柜满 60 条时由用户决定如何腾出空间。
6. 后端 `AnswerGuard` 和手机 `guardAnswers` 在有饮食限制时按句核对流式正文。`ChatPolicy` 从对话恢复失败问题、原步骤和历史，重试时采用当前档案。「独立新聊」不携带旧菜和步骤。停止回答会取消底层请求。
7. `ConnectionSnapshots` 串行处理配置加载与保存。`CredentialStore` 用 Android Keystore 加密整份配置，`PreferencesRepository` 写入 DataStore，兼容旧版迁移。读取失败时暂停覆盖和联网，可手动重试。改地址后重新填写对应凭据。配置检查与模型实际回答分别记录。

### 识材与配图

- `MainActivity` 只在识材标签使用 `PantryNavigation`。`PantryDesign.kt` 管理纸色、深色、主图、拍照栏和底部选菜入口。未保存主题的新安装默认浅色，已有偏好保持不变。
- `PantryPicker.kt` 提供 10 个常用入口、手动输入和完整分类图库。在首页输入名称或拼音后点结果图片，份量一起入篮。加号按输入的原文添加，适用于没有专图的家庭食材。
- `PantryCatalog` 延迟读取 UTF-8 索引。每行有六列，由制表符分隔，依次为主名、分类、图片 ID、空格分隔的别名、拼音与首字母、来源分类。图片位于 `assets/pantry/<ID>.webp`。Coil 通过本地资源地址按需解码。
- `photoFor` 优先精确名称和别名，其次尝试去除数量或描述。未知项显示叶子图标并保留可编辑原文。拼音与部分匹配只提供候选。`identity` 使用较小的明确同义词表去重。生抽和老抽、鸡蛋和鸡蛋液可以分别入篮。推荐、忌口及过敏原核对继续使用两端共享规则。
- 家用场景优先离线配图。搜索无需把食材名或照片发到图床。相机及相册的识别请求仍会把压缩图发给当前配置的识别服务，AI 定制与主厨问答仍需相应网关。腾讯静态托管未启用。日后若需独立更新，可仅托管可公开分发的补图与版本索引，保留本地回退，家庭原片和密钥不放入静态站点。

### 本地后端接口

| 请求 | 用途 |
|---|---|
| `GET /healthz` | 检查后端进程可达性，不调用模型 |
| `GET /api/v1/ready` | 验证访问口令与后端模型配置，无上游推理请求 |
| `POST /api/v1/ingredients/recognize` | 上传字段 `image`，返回识别结果与待确认标记 |
| `POST /api/v1/recipes/recommend` | 传食材、档案、模式、至多 20 个排重标题及偏好 |
| `POST /api/v1/chef/ask` | 非流式问答 |
| `POST /api/v1/chef/ask/stream` | SSE 的 delta、done、error 事件 |

## 关键约束与理由

- Android Gradle 使用相邻的 `contracts/food` 作为主资源目录，测试读取 `contracts/fixtures`。后端也按仓库相对路径加载规则。部署时保留目录关系，防止两端词表分叉。
- 应用 API 契约保留现有引用路径 `#/defs/...`。修改 `backend/app/models.py` 后运行导出脚本、复核差异，再执行两端测试。上游模型生成格式由 `backend/app/sol_client.py` 另行维护。
- 普通安装只允许覆盖，失败时停止。多设备连接必须指定目标。调试预览包名为 `com.lingchu.aichef.preview`，正式版为 `com.lingchu.aichef`，各自存储独立。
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

**维护数据和契约**

- 仓库根目录执行 `python scripts/pantry_coverage.py`。加 `--csv pantry-coverage.csv` 可导出带 UTF-8 BOM 的明细。每道菜的同一原名只计一次。主料与常备调料合并后取至少两道菜使用的原名，剔除脚本内列出的 10 个工具和栏目词，泛称仍进入分母。按名称和别名直接匹配，不把推测结果算进覆盖率。
- 扩充图库时先检查可复用图片与许可，再补缺图。添加唯一的 WebP 文件和索引行，避免别名冲突，更新素材说明及其出处，复测浅色和深色。已有缩略图长边 240 像素。更改名称时同步维护拼音索引，必要时补充字体子集，禁止把配图别名批量导入饮食限制规则。
- 契约变更时，在 `backend/` 运行 `uv run --frozen python export_contract.py`。提交前复核 `contracts/api-v1.schema.json` 和样例。
- 重建食谱时在根目录运行 `python scripts/build_howtocook_kb.py <HowToCook目录>`。本次上游为 [HowToCook d9766cb](https://github.com/Anduin2017/HowToCook/tree/d9766cbec47531dd500a3b4585a2d89115606c2e)。脚本会同时写两份 JSON，应核对菜谱总数、主料词、常备调料和两端哈希。

## 当前验收标准

- 后端 48 项、Android 41 项测试通过，Debug 预览包构建成功，Lint 0 错误、4 警告。见[回归记录](docs/verification-1.5.md)。
- `PantryCatalogTest` 覆盖图片文件、别名、拼音、检索排序、去重、覆盖门槛及旧数据兼容。当前快照合计 258/263 个常用原名有图，达到 95% 门槛。常备调料 69/69 个有图。真实视觉模型识别准确率另测。
- 识材首页与图库间点选、取消同步。按 `xhs` 搜索、填入 300g、选西红柿，食材篮应保留份量。加入第 41 项后需要选择本餐食材，选 1 项后重启，81 项食材及单项本餐选择应保留。
- 核对库存时缺料清单与得分一致，已排除的菜名不再返回，食材库不把冰箱、擦丝器归类为食材。
- 受限收藏可以保留和移除，但不能进入跟做、加入组合或从该菜自动采购。检查词表无法替代用户核对配料。
- 同一帧含正文和结束原因时分别处理。失败重试保留原问题和步骤，应用当前档案。
- 全新安装后开启飞行模式，点选鸡蛋再查看「再买一样」，西红柿炒鸡蛋应显示主料 1/2。补齐后从「现在就能做」进入，检查 2/2、用量、四步、来源和打卡入口。
- 真实设备及签名发行验收仍待执行，见 LC-14 和 LC-15。现有模拟结果不作为发布通过凭据。
