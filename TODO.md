# 灵厨任务清单

2026-12-21 18:22:09 +08:00 · main · 代码快照 `c5f17f6b3bbb7ab8c9df7037b4c2e3ef064e1c1e` · 写交接前无未提交改动

[项目背景与命令](PROJECT_CONTEXT.md) · [验收证据](HANDOFF.md)

P0 阻塞交接或关键目标，P1 为下一阶段核心任务，P2 为后续优化。已完成项的优先级沿用修复时的影响程度。

## 已完成

| 编号 | 优先级 | 行动与完成标准 | 证据 | 依赖 |
|---|---|---|---|---|
| LC-01 | P0 | 安装失败停止，多设备不自动选最后一台 | 模拟 ADB 7 场景，0 次卸载 | Windows 批处理 |
| LC-02 | P0 | 收藏与跟做使用相同限制规则，冲突项不能整菜加入采购与组合 | `restrictionChangesApplyToSavedRecipes`、模拟器 | 共享词表 |
| LC-03 | P0 | 限制词跨分片时先检查再显示，档案更新取消旧流 | `test_guard_before_publish`、`outputCheckedBeforeDisplay`、模拟器 | 双端问答策略 |
| LC-04 | P1 | 8 分钟煮面保留 480 秒，说明与倒计时一致 | `timerAndGeneratedIds`、模拟器 | 计时清洗 |
| LC-05 | P1 | 食材与库存不一致时更新实际缺料和匹配分数 | `inventoryAndAliases`、`test_correct_ingredient_lists_and_score` | 食材别名 |
| LC-06 | P1 | 保留带数字的食材名、排除已发现的厨具、两端库一致 | `test_shared_rules_and_kb`、`test_parser_preserves_numeric_names` | HowToCook 源数据 |
| LC-07 | P1 | 选择本餐食材，提交前限制 40 种及 20 个排重标题 | `test_request_edges`、`unlockExclusionsAndLimits` 及客户端提交检查 | 请求契约 |
| LC-08 | P1 | 补料仅接受缺 1 至 2 样的合规新菜，过滤排重标题 | `test_final_recommendation_constraints` | LC-05 |
| LC-09 | P1 | 直连推荐后台检索，每次复用规则，复测耗时下降 | [上一版 JVM 实测](https://github.com/phhde2006/lingchu-ai-chef/blob/d01d8890ad6f875f8eadd2952eee86c212bed43c/HANDOFF.md) | LC-06 |
| LC-10 | P1 | 失败轮次可恢复问题、原步骤及最新档案 | `restoredRetryUsesLatestProfileAndOriginalStep` | 会话存储 |
| LC-11 | P2 | 重复、空白及后缀碰撞的菜谱编号保持唯一 | `timerAndGeneratedIds` | 编号规范化 |
| LC-12 | P1 | 同帧文字与终态按顺序交付 | `lastDeltaAndFinishReason` | 直连解析器 |
| LC-13 | P1 | 接口契约从模型生成，双端可读取同一份样例 | `test_contract_and_android_sample`、`sharedContractFixture` | Pydantic、Kotlin 序列化 |
| LC-19 | P1 | 识材首页可点选、搜索、填写份量、编辑及移除，深浅主题可切换 | [界面截图](README.md#识材首页)，Android 15 验证 320、360、约 411 dp 宽度和 1.35、1.6 倍字号 | Compose、Coil、本地图片和字体 |
| LC-20 | P1 | 常用原名配图率至少 95%，未知项保留原名，名称相近的调料可以分别保存 | `python scripts/pantry_coverage.py` 统计 258/263，常备调料 69/69。预览包内 457 张图逐张解码通过 | 374 道本地食谱、`pantry.tsv` 及对应 WebP |
| LC-21 | P1 | 40 项可提交，41 项提示选择本餐，80 和 81 项重启后食材数量及本餐选择保持一致 | 模拟器两次重启应用通过，`savedBasketsRemainCompatibleWithOldRowsAndKeepMealSelections` | DataStore、本餐排除标记 |
| LC-22 | P1 | 系统选图和模拟拍照可回填图片、保留待核对状态并打开荐菜页 | 本机固定响应验证番茄去重、马铃薯配图与原名提交、自制蘸汁回退。真实模型见 LC-14 | Android 15、相机模拟画面、合成图库样本 |
| LC-28 | P0 | 统一别名、类别和衍生调料限制，复核收藏与跨片问答 | [01](docs/verification-1.5.md)，两端共用 23 个样例 | 共享规则 |
| LC-29 | P0 | 校准复合时长，离开页面及重启应用后恢复倒计时 | [02、09.1](docs/verification-1.5.md)，旧卡从 00:30 修正到 08:30 | 单调时钟、持久化 |
| LC-30 | P1 | 库存变化同步到收藏、组合与采购，拒绝迟到的结果，合并同单位用量 | [03、06](docs/verification-1.5.md)，模拟器与 JVM | 规范食材名 |
| LC-31 | P1 | 按主料计分，核对步骤漏料、厨具、时间和套餐完整性 | [04、05](docs/verification-1.5.md)，双端回归 | 共享规则 |
| LC-32 | P1 | 新安装不填密钥即可看菜和跟做，明确区分模型内容和单菜参考 | [07.1、12](docs/verification-1.5.md)，飞行模式、36 张离线卡 | 固定来源快照 |
| LC-33 | P1 | 分清可达、配置和模型响应，连接配置更新失败时保留原快照 | [07.2、08](docs/verification-1.5.md)，HTML 200、模拟配置中断与覆盖升级 | Keystore、DataStore |
| LC-34 | P1 | 展柜上限保护、可选无图保存、ZIP 导出与删除确认 | [09.2](docs/verification-1.5.md)，模拟照片失效、导出后读回 | 系统文件选择器 |
| LC-35 | P1 | 兼容 USB 旧包名、取消问答网络请求、独立新聊清除步骤、验证压缩收益 | [10、11 和构建结果](docs/verification-1.5.md) | 批处理、HTTP 测试服务、R8 |

## 进行中

无。v1.5.0 开发版已完成本轮代码和模拟器验证，下一步优先执行 LC-14。正式版尚未发布。

## 待处理

| 编号 | 优先级 | 行动 | 完成标准与验收 | 依赖或阻塞 |
|---|---|---|---|---|
| LC-14 | P1 | 首先执行真机联调，分别走本地后端和 HTTPS 直连 | 记录机型与系统版本，两种网关各跑一次拍照、选图、推荐、问答中止及重试、中文 TTS、锁屏、振动、倒计时、收藏、带图打卡和进程恢复。用已知食材照片分别记录模型识别和名称配图结果，检查大字号及滑动流畅度。保留脱敏记录 | 测试手机、可用模型、经授权的样本和调用额度 |
| LC-15 | P1 | 验证正式版同签名升级与发布准备 | 在可恢复的测试机上用旧版样本升级，验证食材、收藏、采购清单、配置和展柜保留。记录包哈希、签名校验结果并归档对应 R8 映射，发布前单独确认 | LC-14、原签名持有人、发行授权 |
| LC-16 | P1 | 补充问答跨进程界面回归。同进程停止、重试及独立新聊已完成，见 LC-35 | 中断后重启进程并重试，原问题只发送一次。覆盖多片正文、length、stop 和 [DONE] 组合 | 测试模拟器、可控模型应答 |
| LC-17 | P2 | 复核长尾食材、复合调料、否定语境与多段耗时 | 当前缺山奈、新鲜绿叶、白蔻、肉、调味料。有明确材料时再补图和别名，复跑配图统计和双端测试。保留泛称，不猜测品种。评估数量换算，明确单位与不确定量规则后再实现 | 人工标注的正反例与单位规则 |
| LC-18 | P2 | 清理警告并配置持续集成 | 复核 4 个 Lint 警告和依赖兼容性，处理 Starlette 测试客户端弃用提示。CI 在无生产凭据环境中运行两端测试、契约检查、Debug 构建 | 依赖兼容性验证、CI 运行权限 |
