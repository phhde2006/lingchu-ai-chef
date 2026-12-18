# 灵厨项目背景与开发说明

2026-12-18 23:18:29 +08:00 · main · 代码快照 `a900789c8d9af6740be586b13112174470a5e324` · 写文档前无未提交改动

[本轮交接](HANDOFF.md) · [任务清单](TODO.md)

## 用途与技术栈

灵厨面向家庭烹饪。用户拍摄或手动录入食材，依据厨房档案得到推荐，补齐缺料后进入分步跟做，可按菜提问、收藏和打卡。

| 层次 | 当前版本或约束 | 依据 |
|---|---|---|
| Android | v1.4.0，versionCode 9，最低 API 29，编译与目标 API 35，JDK 17 | `android/app/build.gradle.kts` |
| 构建与界面 | Gradle 8.10.2、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.12.01 | `android/gradle/wrapper/gradle-wrapper.properties`、`android/build.gradle.kts` 与应用构建文件 |
| 后端 | Python 3.12.x、FastAPI、Pydantic、HTTPX、Pillow、uv | `backend/pyproject.toml`、`backend/uv.lock` |
| 检索 | HowToCook 374 道，端侧与后端均可本地检索。模型生成仍需要上游连接 | `scripts/build_howtocook_kb.py`、`backend/data/recipes_kb.json` |

## 目录与职责

```text
android/
  app/src/main/java/com/lingchu/aichef/
    MainActivity.kt          Compose 入口和页面切换
    ui/                      MainViewModel、屏幕与组件
    data/                    模型、网关、检索、档案、计时清洗和对话策略
  app/src/main/assets/       端侧食谱
  app/src/test/              Android JVM 回归测试
backend/
  app/                       HTTP 路由、模型调用、图片处理和推荐规则
  data/                      后端食谱
  tests/                     接口、模型格式与业务规则测试
  export_contract.py         从 Pydantic 模型生成 API 契约
contracts/
  api-v1.schema.json         共享接口定义
  fixtures/recommend.json    双端推荐样例
  food/lingchu-rules.json    别名、常备调料和受限词
scripts/                     HowToCook 源数据解析
```

## 架构与数据流

1. `PantryScanScreen` 调用 `MainViewModel`。相机与系统选图共用 `ImageCompressor`。食材篮本地最多持久化 80 项，每次推荐选择 1 至 40 种。
2. `ChefGateway` 的两种实现为 `LocalBackendGateway` 和 `DirectResponsesGateway`。前者调用 FastAPI，后者支持 Responses 和 Chat Completions。直连所需配置由用户在手机本地提供。`PreferencesRepository` 和 `CredentialStore` 分别负责普通状态及加密凭据。
3. `RecipeRagEngine` 和 `backend/app/rag.py` 根据规范食材名选出候选。`SafetyFilter.filterAndScore` 和 `backend/app/safety.py` 在生成后复核档案、库存与排重，最多返回 3 道。补料模式要求至少命中 1 样非常备食材，额外缺 1 至 2 样。常备调料默认已有，库存暂按名称核对。
4. `RecipeNormalizer` 校准编号与计时。`StepTimerLogic` 依赖单调时钟。保存推荐时同时保存生成模式，选择下一轮的模式不应改变旧卡片标签。
5. 后端 `AnswerGuard` 和手机 `guardAnswers` 在有饮食限制时按句处理流式正文。`ChatPolicy` 从对话恢复上次失败问题、原步骤及完整历史，重试时采用当前档案。原来已保存的旧对话不做批量改写。

### 本地后端接口

| 请求 | 用途 |
|---|---|
| `GET /healthz` | 检查后端进程可达性，不调用模型 |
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

产物在 `android/app/build/outputs/apk/debug/app-debug.apk`。USB 联调可先运行 `adb devices` 确认目标，再针对该设备用 `adb -s <序列号> reverse tcp:18790 tcp:18790`，应用选择本地后端。正式签名证书及密码不随仓库分发。

**维护数据和契约**

- 契约变更时，在 `backend/` 运行 `uv run --frozen python export_contract.py`。提交前复核 `contracts/api-v1.schema.json` 和样例。
- 重建食谱时在根目录运行 `python scripts/build_howtocook_kb.py <HowToCook目录>`。本次上游为 [HowToCook d9766cb](https://github.com/Anduin2017/HowToCook/tree/d9766cbec47531dd500a3b4585a2d89115606c2e)。脚本会同时写两份 JSON，应核对菜谱总数、主料词、常备调料和两端哈希。

## 当前验收标准

- 后端 19 个、Android 20 个测试通过，构建 Debug 预览包，Lint 无错误。警告清单见 [交接记录](HANDOFF.md)。
- 核对库存时缺料清单与得分一致，已排除的菜名不再返回，食材库不把冰箱、擦丝器归类为食材。
- 受限收藏可以保留和移除，但不能进入跟做、加入组合或从该菜自动采购。检查词表无法替代用户核对配料。
- 同一帧含正文和结束原因时分别处理。失败重试保留原问题和步骤，应用当前档案。
- 真实设备及签名发行验收仍待执行，见 LC-14 和 LC-15。现有模拟结果不作为发布通过凭据。
