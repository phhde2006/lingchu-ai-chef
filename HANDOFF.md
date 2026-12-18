# 灵厨 v1.4.0 交接记录

2026-12-18 23:18:29 +08:00 · main · 代码快照 `a900789c8d9af6740be586b13112174470a5e324` · 写文档前无未提交改动

[项目背景与复现步骤](PROJECT_CONTEXT.md) · [任务及验收标准](TODO.md) · [本轮代码差异](https://github.com/phhde2006/lingchu-ai-chef/compare/4727a1d89f35d67cd0dd9de9f8c1459ef02263d8...a900789c8d9af6740be586b13112174470a5e324)

## 当前目标

让用户在两种连接模式下看到一致的食材、档案检查和跟做计时结果，并让装机失败时的旧应用保持原样。基线为 v1.3.1 的 `4727a1d`。本次代码已推送并核对 GitHub `main`，还没有发布 v1.4.0 Release。

## 本轮实际完成

- 对应上次审查 13 项发现，修改 31 个文件。新增 8 个 Android JVM 测试与 9 个后端测试用例，原测试保留。
- 两端读取同一份配料词表。根据库存重新划分“已有”和“缺料”，按实际缺料执行补料模式，并在模型生成后再次核对排重。
- 重新解析 374 道菜，修正中文数字截断和厨具混入。两份食谱文件的 SHA-256 均为 `14F64383DA925C506283383E5EFE4E5CC6AE3C6E26AC8764FFBFAB090D7D72D3`。
- 独立包名预览版已在隔离模拟器安装和覆盖安装。应用启动、联调、数据保留均有实测。设备未连接真实模型。

## 进度与验证矩阵

下表中的“本轮通过”仅指证据列列出的检查。未覆盖部分见任务编号。

| 编号 | 事项 | 实现状态 | 验证状态 | 证据与边界 |
|---|---|---|---|---|
| 01 | 安装失败保留旧应用 | 已实现 | 本轮通过 | 模拟 ADB 共 7 种情况，取消、空间不足、签名不符和无效目标均停止，0 次卸载。真机升级见 LC-15 |
| 02 | 收藏、组合、跟做和采购一致检查 | 已实现 | 本轮通过 | `restrictionChangesApplyToSavedRecipes`。模拟器把鸡蛋加入限制后，旧收藏显示冲突，跟做和整菜采购入口消失 |
| 03 | 主厨答复展示前检查 | 已实现 | 本轮通过 | `test_guard_before_publish`、`outputCheckedBeforeDisplay`。模拟 SSE 分两帧返回限制词，界面显示替代提示。真实直连见 LC-14 |
| 04 | 明确时长的计时 | 已实现 | 本轮通过 | `timerAndGeneratedIds`。模拟器煮面指令为 8 分钟，界面从 08:00 开始，暂停显示 07:59 |
| 05 | 统一库存、评分、采购 | 已实现 | 本轮通过 | `inventoryAndAliases`、`test_correct_ingredient_lists_and_score`。模拟器显示缺面条，加入后清单计数为 1 |
| 06 | 食谱库清洗 | 已实现 | 本轮通过 | `test_shared_rules_and_kb`、`test_parser_preserves_numeric_names`。回锅肉保留五花肉，糖拌西红柿不再缺冰箱。长尾数据见 LC-17 |
| 07 | 40 种食材和 20 个排重标题的边界 | 已实现 | 本轮通过 | `test_request_edges`、`unlockExclusionsAndLimits`。服务端仍拒绝超限输入，大食材篮交互见 LC-16 |
| 08 | 补料与换菜结果复核 | 已实现 | 本轮通过 | `test_final_recommendation_constraints`、`unlockExclusionsAndLimits`，覆盖缺 0 至 3 样和上一批同名菜 |
| 09 | 限制词检索耗时 | 已实现 | 本轮通过 | 同一桌面 JVM 条件下的测量见下文，手机帧耗时见 LC-14 |
| 10 | 失败会话恢复与重试 | 已实现 | 本轮通过 | `restoredRetryUsesLatestProfileAndOriginalStep`。跨进程界面复验见 LC-16 |
| 11 | 重复菜谱编号 | 已实现 | 本轮通过 | `timerAndGeneratedIds` 覆盖重复编号、修正后碰撞和空编号 |
| 12 | 同帧正文与结束原因 | 已实现 | 本轮通过 | `lastDeltaAndFinishReason` 验证先交付正文，再交付 length 或 stop 对应的终态 |
| 13 | 契约与跨端样例 | 已实现 | 本轮通过 | `test_contract_and_android_sample`、`sharedContractFixture`。仓库暂未配置自动运行这些检查的 CI，见 LC-18 |

### 本轮执行记录

| 目录 | 命令或工具 | 结果 |
|---|---|---|
| `backend/` | `uv run --frozen pytest -q` | 退出码 0，19 通过，0 失败，0 跳过，1 条 Starlette 弃用警告 |
| `android/` | `.\gradlew.bat --console=plain --max-workers=4 -Ppreview=true testDebugUnitTest assembleDebug lintDebug` | 退出码 0，12 个原用例和 8 个新增用例通过，0 失败，0 跳过。Lint 0 错误、17 警告 |
| 仓库根目录 | `python scripts/build_howtocook_kb.py <HowToCook目录>` | 退出码 0，Android 和后端各写入 374 道菜 |
| 本地预览包 | Android Build Tools 35.0.0 的 `apksigner verify --verbose` | 退出码 0，V2 调试签名通过。未验证正式签名 |
| 临时测试环境 | Android 35 x86_64、FastAPI、模拟上游 | 安装和冷启动成功，健康检查、推荐、流式问答返回 200。最终预览包覆盖安装后仍有食材、收藏和购物项，复测冲突菜未返回 |

测试环境为 Windows、JDK 17.0.21.1、Gradle 8.10.2、Python 3.12.13、uv 0.11.16。模拟器联调分两阶段，先验证完整操作，再对最后一次构建验证覆盖安装、冷启动和档案过滤。模拟 ADB、计时脚本、模拟上游及构建报告仅留本地，没有随仓库分发。

## 修改文件与逐项变化

以下 Android 源码相对 `android/app/src/main/java/com/lingchu/aichef/`。

| 文件 | 变化 |
|---|---|
| `data/SafetyFilter.kt`、`data/Models.kt` | 加载共享规则，核实库存与别名，计算一致的分数和清单，处理编号、时间与请求上限 |
| `data/RecipeRagEngine.kt` | 延迟建立食材索引，先选相交菜谱，单次检索复用匹配器 |
| `data/ChatPolicy.kt`、`data/DirectResponsesGateway.kt`、`data/LocalBackendGateway.kt` | 恢复失败轮次、过滤分句、解析结束帧，两种网关复核生成结果 |
| `data/PreferencesRepository.kt`、`ui/MainViewModel.kt` | 保存生成时模式，跟踪档案版本，取消失效请求，统一菜谱入口检查，后台运行检索 |
| `ui/screens/PantryScanScreen.kt`、`ui/screens/RecipesScreen.kt`、`ui/screens/RecipeRecommendationComponents.kt`、`ui/screens/ChefChatScreen.kt` | 选择本餐食材、提示冲突、隐藏不可用入口、限制重试显示 |
| `android/app/build.gradle.kts`、`android/app/src/test/java/com/lingchu/aichef/QualityRegressionTest.kt` | 版本与预览包、共享资源、跨端样例和八个回归测试 |
| `backend/app/main.py`、`backend/app/rag.py`、`backend/app/safety.py` | 后端检索、结果核对、流式和非流式答复展示前检查 |
| `backend/export_contract.py`、`backend/tests/test_quality.py`、`backend/pyproject.toml`、`backend/uv.lock` | 生成契约、后端回归及版本同步 |
| `contracts/api-v1.schema.json`、`contracts/fixtures/recommend.json`、`contracts/food/lingchu-rules.json` | 接口结构、双端读写样例和配料规则 |
| `scripts/build_howtocook_kb.py`、`android/app/src/main/assets/recipes_kb.json`、`backend/data/recipes_kb.json` | 修复解析并从相同上游版本重建 |
| `一键USB装机联调.bat`、`启动灵厨后端-局域网模式.bat`、`README.md`、`.gitignore` | 安装失败退出、多设备选择、使用说明与忽略本地 IDE 目录 |

## 已验证有效方案及适用范围

使用同一台电脑、同一批输入“鸡蛋、番茄”、374 道候选、随心单菜取前三项。每组预热 3 次、采样 9 次。无约束时中位耗时从 3.27 降至 1.12 毫秒，海鲜和花生两项从 210.56 降至 8.64 毫秒，再加大豆和坚果后从 229.96 降至 7.40 毫秒。数据包含食谱和算法更新影响，仅适用于本机 JVM 的检索阶段。

## 尚未解决的问题

- **LC-14** 真机相机、TTS、振动、帧时及真实模型双模式未测试。
- **LC-15** 正式签名升级和发行未测试，当前仅有本地预览包。
- **LC-16** 大食材篮、进程重建重试及多种流结束事件还要补界面自动化。
- **LC-17** 词表无法覆盖全部复合配料和语境，库存按名称判断，尚未换算分量。
- **LC-18** 仍有 17 条 Android Lint 警告、1 条后端测试弃用提示，仓库无 CI 工作流。

## 下一步最优先任务

先做 **LC-14**。使用独立包名预览版在 Android 真机验证选图、拍照、跟做计时、语音和振动。真实模型请求需要可用的测试配置和调用授权。

## 尝试失败的方案、原因与重试条件

- 原始无界面模拟器进程退出 `-1073741515`。在工作区 SDK 副本补齐同版本运行库后，Vulkan 初始化又退出 `-1073741819`。独立副本上禁用 Vulkan 并使用软件渲染后启动成功。仅在相同故障时考虑这一环境处理，不必改全局 SDK。
- 收紧食材主名匹配后一度出现 `expected:<[蒜瓣 3粒]> but was:<[包菜 半颗, 蒜瓣 3粒]>`。补齐中文数量词处理后全套复测通过。
- 离线 Lint 曾因 `No cached version of androidx.collection:collection:1.4.0` 失败，联网取得依赖后复验通过。看最终联网报告，不要用离线警告数替代。

## 接手注意事项

保留 `contracts/` 和两份食谱文件。正式升级需要原签名持有人提供受控签名环境，不要把签名配置、用户数据或服务密钥提交到仓库。预览包使用独立存储，不会自动迁移正式版数据。历史说明以 `PROJECT_REPORT.md` 和 `docs/spec.md` 当时的版本为准。

> 接手时先读 PROJECT_CONTEXT.md 的复现步骤，执行后端测试和 Android 预览构建，预期分别为 19 和 20 个通过。再读 TODO.md 的 LC-14，在真机上用模拟输入验证“8 分钟”和冲突收藏，最后按授权复核两种模型连接。
