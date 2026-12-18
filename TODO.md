# 灵厨任务清单

2026-12-18 23:18:29 +08:00 · main · 代码快照 `a900789c8d9af6740be586b13112174470a5e324` · 写文档前无未提交改动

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
| LC-09 | P1 | 直连推荐后台检索，每次复用规则，复测耗时下降 | `HANDOFF.md` 中 JVM 实测 | LC-06 |
| LC-10 | P1 | 失败轮次可恢复问题、原步骤及最新档案 | `restoredRetryUsesLatestProfileAndOriginalStep` | 会话存储 |
| LC-11 | P2 | 重复、空白及后缀碰撞的菜谱编号保持唯一 | `timerAndGeneratedIds` | 编号规范化 |
| LC-12 | P1 | 同帧文字与终态按顺序交付 | `lastDeltaAndFinishReason` | 直连解析器 |
| LC-13 | P1 | 接口契约从模型生成，双端可读取同一份样例 | `test_contract_and_android_sample`、`sharedContractFixture` | Pydantic、Kotlin 序列化 |

## 进行中

无。代码和预览包已完成本轮验证，后续任务尚未开始。

## 待处理

| 编号 | 优先级 | 行动 | 完成标准与验收 | 依赖或阻塞 |
|---|---|---|---|---|
| LC-14 | P1 | 首先执行真机联调，分别走本地后端和 HTTPS 直连 | 记录机型与系统版本，复测拍照、选图、推荐、问答中止及重试、TTS、振动、计时和主线程流畅度。两种网关各跑一次完整流程，记录脱敏结果 | 测试手机、可用模型、用户授权的调用额度 |
| LC-15 | P1 | 验证正式版同签名升级与发布准备 | 在可恢复的测试机上用旧版样本升级，验证收藏、配置和展柜保留。签名校验通过并记录包哈希，发布前单独确认 | LC-14、原签名持有人、发行授权 |
| LC-16 | P1 | 补充 Android 界面与跨进程回归 | 40、41、80 项选择不丢食材。中断后重启进程并重试，原问题只发送一次。覆盖多片正文、length、stop 和 [DONE] 组合 | 测试模拟器、可控模型应答 |
| LC-17 | P2 | 扩充食谱质量样例和配料检查 | 复核长尾别名、复合调料、否定语境与多段耗时。评估数量换算，明确单位与不确定量规则后再实现 | 人工标注的正反例与单位规则 |
| LC-18 | P2 | 清理警告并配置持续集成 | 复核 11 个依赖版本提示和其余 6 个 Lint 警告，处理 Starlette 测试客户端弃用提示。CI 在无生产凭据环境中运行两端测试、契约检查、Debug 构建 | 依赖兼容性验证、CI 运行权限 |
