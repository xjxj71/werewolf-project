# 更新日志

## v1.0.2 (2026-03-29)

### Bug 修复
- **模型测试状态丢失**：LLM/TTS 测试通过状态持久化到 Room 数据库，重启 App 后不再需要重新测试

### 改动文件
- SettingsViewModel.kt — 加载/保存 llm_test_passed + tts_test_passed；测试成功后立即写入 Room
- SettingsScreen.kt — 已测试通过显示提示文案；修改配置时自动清除旧测试状态

## v1.0.1 (2026-03-29)

### Bug 修复
- **PK 发言范围错误**：PK 发言改为只有平票候选人发言，非 PK 玩家不参与
- **PK 投票流程缺失**：PK 发言后非 PK 玩家投票淘汰 PK 候选人；再次平票则直接进入黑夜
- **观战模式 PK 流程**：实现完整的 PK 发言 + 投票逻辑
- **发言高亮 UI**：发言者显示编号前缀标记，不使用边框避免布局变形
- **观战模式对局记录**：观战模式结束时自动保存对局到战绩

### 功能优化
- **代码审查修复**：30 个问题中处理 19 个（18 修复 + 1 验证非 Bug）
- **LLM 连接**：重写请求格式对标智谱 GLM-4.7 官方测试案例
- **TTS 连接**：重写请求格式对标小米 MiMo 官方测试案例，voice 强制 `mimo_default`
- **API 配置可配置化**：模型 ID 和 API 地址支持在设置页高级面板中修改
- **战绩统计分模式**：战绩页新增真人模式 / 观战模式 Tab 切换
- **Room 数据库迁移**：version 1→2，新增 gameMode 列
- **版本管理**：建立更新日志和版本号递增规范

### 改动文件
- LLMClient.java — 全面重构，对标 glm47.md
- TTSClient.java — 全面重构，对标 tts.md，强制 mimo_default
- ApiConfig.java — 可配置实例字段
- TTSPlayer.kt — prepareAsync + setOnErrorListener
- GameViewModel.kt — PK 流程修复 + currentSpeaker + generateAISpeech 公共方法
- SpectatorViewModel.kt — PK 流程 + 战绩保存 + currentSpeaker
- GameSessionEntity.java — 新增 gameMode 字段
- WerewolfDatabase.java — version 2 迁移
- GameDao.java — 按模式查询
- GameRepository.kt — 观战战绩保存
- GameStatsViewModel.kt — 分模式统计
- GameStatsScreen.kt — 模式 Tab
- SettingsViewModel.kt — modelId/apiUrl 支持
- SettingsScreen.kt — 高级设置面板
- HomeScreen.kt — hasSave 检查
- PromptBuilder.java — 移除 {var} 格式
- GameState.java — pkCandidates 字段
- GameScreen.kt — 发言者高亮
- SpectatorScreen.kt — 发言者高亮
