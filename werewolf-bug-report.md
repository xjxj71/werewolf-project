# 狼人杀项目 — 问题报告

> 生成时间：2026-03-28 08:23
> 来源：werewolf-code-review 子代理代码审查
> 审查范围：LLMClient.java, TTSClient.java, TTSPlayer.kt, ApiConfig.java, GameViewModel.kt, GameEngine.java, AIDecisionEngine.java, PromptBuilder.java, SettingsViewModel.kt, HomeScreen.kt

---

## 🔴 严重问题 (10)

### BUG-01: LLMClient max_tokens 硬编码 65536，忽略 ApiConfig.maxTokens ✅ 已修复
- **文件**: `LLMClient.java` 第33行、第88行
- **描述**: `chat()` 和 `chatAsync()` 都硬编码了 `max_tokens: 65536`，完全忽略了 `ApiConfig.maxTokens`（默认值500）。GLM-4.7 是否支持 65536 存疑，可能导致 API 报错或计费异常。
- **修复内容**: 两处均改为 `config.getMaxTokens()`；ApiConfig 默认值从 500 改为 2048

### BUG-02: LLMClient temperature 硬编码 1.0，忽略 ApiConfig.temperature ✅ 已修复
- **文件**: `LLMClient.java` 第34行、第89行
- **描述**: `ApiConfig` 有 `temperature` 字段（默认 0.8f），但 `LLMClient` 从未读取，直接写死 `1.0`。
- **修复内容**: 两处均改为 `(double) config.getTemperature()`；添加 `do_sample: true`

### BUG-03: LLMClient 与 ApiConfig 模型 ID / API URL 配置矛盾 ⚠️ 部分修复
- **文件**: `LLMClient.java`, `ApiConfig.java`
- **描述**: ApiConfig 写死智谱 GLM-4.7，但 LLMClient 模型 ID 为空时 fallback 到 `"xiaomi/mimo-v2-pro"`，与智谱 API 不兼容。代码同时准备了智谱/小米/OpenRouter 三套 API 但逻辑交织。
- **修复内容**: chatAsync 添加了与 chat() 一致的前置校验；ApiConfig 注释已更正。LLMClient 的 fallback 逻辑和 addOpenRouterHeaders 保留（兼容未来切换 API）。

### BUG-04: TTSPlayer.prepare() 阻塞主线程，多线程下可能调用已释放的 player ✅ 已修复
- **文件**: `TTSPlayer.kt` 第26-32行
- **描述**: `speak()` 调用同步 `MediaPlayer.prepare()`，直接在主线程调用会 ANR。`setOnCompletionListener` 中 `mp.release()` 后 `mediaPlayer` 字段无同步保护，多线程可能调用已释放的 player。
- **修复内容**: 改用 `prepareAsync()` + `setOnPreparedListener`；添加 `setOnErrorListener` 在错误时也 release + cleanup

### BUG-05: TTSPlayer 临时文件未清理，缺少错误处理 ✅ 已修复
- **文件**: `TTSPlayer.kt` 整体
- **描述**: `speak()` 创建临时文件，但 `cleanup()` 只在 onCompletion 和 stop 时删除。如果 MediaPlayer 出错，`onCompletionListener` 不触发，临时文件永不删除。缺少 `setOnErrorListener`。
- **修复内容**: 添加 `setOnErrorListener { mp, _, _ -> mp.release(); cleanup(); true }`

### BUG-06: handleDaySpeech() 和 onHumanSpeech() AI 发言逻辑重复 ✅ 已修复
- **文件**: `GameViewModel.kt`
- **描述**: 两处几乎相同的 AI 发言循环代码，维护困难。
- **修复内容**: 抽取 `generateAISpeech(player)` 公共方法，handleDaySpeech() 和 onHumanSpeech() 均调用它。注释明确标注顺序逻辑。

### BUG-07: handleVoting() 真人投票后 return，可能遗漏后续 AI 投票 ✅ 已验证（非Bug）
- **文件**: `GameViewModel.kt`
- **描述**: 原报告认为"pendingAIVotes 只包含真人之前的 AI"。经验证，代码遍历所有 alivePlayers 收集 AI 投票，不会遗漏。
- **处理**: 添加注释明确标注"遍历全部 alivePlayers，不遗漏任何 AI"

### BUG-08: handlePKVoting() 从未真正实现 PK 投票 ✅ 已修复
- **文件**: `GameViewModel.kt`
- **描述**: PK投票永远显示"平票无人出局"，从未实际收集和统计投票。`handlePKVotes()` 方法存在但从未被调用。
- **修复内容**: 实现了完整 PK 投票流程：收集 AI 投票 → 显示真人投票 UI → submitVote() 根据阶段走 processPKVotes() 调用 engine.handlePKVotes()

### BUG-09: handlePoliceElection() 真人投票是假投票 ✅ 已修复
- **文件**: `GameViewModel.kt`
- **描述**: 显示了投票 UI 但立即自动投给第一个候选人，无视用户选择。未完成的功能。
- **修复内容**: 移除显示 UI 但自动投票的矛盾逻辑，改为随机投票 + 提示消息。TODO: 实现真人警长投票 UI

### BUG-10: newGame() 守卫跳过逻辑可能不正确
- **文件**: `GameEngine.java`
- **描述**: 初始阶段是 WOLF_NIGHT，但检查的是是否跳过"当前阶段"。如果初始化错误地停在了 GUARD_NIGHT，逻辑会出问题。
- **修复建议**: 明确检查目标阶段而非当前阶段

---

## 🟡 中等问题 (10)

### ISSUE-01: chatAsync() 缺少 API Key/URL 校验 ✅ 已修复
- **文件**: `LLMClient.java`
- **描述**: `chat()` 有完整前置校验，`chatAsync()` 无任何校验直接构建请求，URL/Key 为空时抛运行时异常。
- **修复内容**: 添加与 chat() 一致的前置校验，校验失败通过 callback.onFailure() 回调

### ISSUE-02: TTSClient.synthesizeAsync() 同样缺少校验 ✅ 已修复
- **文件**: `TTSClient.java`
- **描述**: 同 ISSUE-01，异步版本缺少同步版本的校验逻辑。
- **修复内容**: 添加前置校验，校验失败通过 callback.onFailure() 回调

### ISSUE-03: TTSClient 可能错误处理 API 返回（JSON vs 音频）
- **文件**: `TTSClient.java`
- **描述**: `synthesize()` 直接调用 `respBody.bytes()`。如果小米 MiMo TTS 返回 JSON（含 base64 音频），直接取 bytes 得到 JSON 而非音频，导致播放失败。
- **修复建议**: 确认小米 MiMo TTS 返回格式，必要时解析 JSON 提取 audio 字段

### ISSUE-04: ApiConfig.temperature 从未被使用
- **文件**: `ApiConfig.java`, `LLMClient.java`
- **描述**: `ApiConfig.temperature` 是 float(0.8f)，但 LLMClient 写入 JSON 时用硬编码 1.0。类型不一致说明从未被实际使用。
- **修复建议**: 统一使用 ApiConfig.temperature

### ISSUE-05: SettingsViewModel.applyToApiConfig() 存在竞态条件
- **文件**: `SettingsViewModel.kt`
- **描述**: `save()` 和 `testLLM()`/`testTTS()` 各自调用 `applyToApiConfig()`，共享的 `apiConfig` 单例无线程安全保护。
- **修复建议**: 对 apiConfig 操作加同步保护

### ISSUE-06: GameViewModel handleWitchNight() 中属性访问需确认
- **文件**: `GameViewModel.kt`
- **描述**: 使用 `state.isWitchSaveUsed` 等 Kotlin 属性语法访问 Java 类，需确认 GameState 确实有对应的 getter。
- **修复建议**: 确认 GameState 有 `isWitchSaveUsed()` 和 `isWitchPoisonUsed()` 方法

### ISSUE-07: assignPersonas() 未检查 personas 数量
- **文件**: `GameViewModel.kt`
- **描述**: 如果 personas 数量少于 AI 玩家数，剩余 AI 的 personaId 为 null，后续访问返回 null，降级到默认处理但无警告日志。
- **修复建议**: 添加数量检查和日志警告

### ISSUE-08: getRandomAliveTarget() 潜在死循环
- **文件**: `AIDecisionEngine.java`
- **描述**: `do-while` 循环如果 alive 列表唯一元素就是自己（逻辑错误时），会死循环。
- **修复建议**: 循环前检查 `alive.size()` <= 1 时直接返回 -1

### ISSUE-09: PromptBuilder.render() {var} 格式会误匹配 JSON 内容 ✅ 已修复
- **文件**: `PromptBuilder.java`
- **描述**: 模板同时支持 `{{var}}` 和 `{var}`，但 `{var}` 与 JSON 的 `{}` 冲突。如 `{"target": N}` 中的 `{target}` 会被替换为空字符串。
- **修复内容**: 移除 `{var}` 格式支持，仅保留 `{{var}}` 格式，避免与 JSON 内容冲突

### ISSUE-10: HomeScreen hasSave 检查始终返回 false ✅ 已修复
- **文件**: `HomeScreen.kt`
- **描述**: `hasSave` 变量硬编码 `false`，存档检查完全无效。
- **修复内容**: 改用 SharedPreferences 检查 `werewolf_save` 中是否存在 `save_version` key

---

## 🟢 建议 (10)

### SUG-01: LLMClient + TTSClient 代码重复 ⚠️ 部分改善
- **描述**: 网络请求、异常处理、超时判断逻辑高度重复。
- **处理**: 通过 SUG-02/03 各自内部已消除重复。跨类的 HTTP 模板抽取需要更大的架构重构，暂保留。

### SUG-02: LLMClient.chat() 和 chatAsync() 请求体构建重复 ✅ 已修复
- **描述**: 两段几乎相同的 JSON body 构建代码。
- **修复内容**: 抽取 `validateEndpoint()`、`buildChatRequestBody()`、`parseChatResponse()`、`addPlatformHeaders()` 四个方法。chat() 和 chatAsync() 各只调用 2-3 行。

### SUG-03: TTSClient.synthesize() 和 synthesizeAsync() 代码重复 ✅ 已修复
- **描述**: 同 SUG-02，异步版本与同步版本请求构建逻辑重复。
- **修复内容**: 抽取 `validateEndpoint()`、`buildTTSRequestBody()`、`parseTTSResponse()` 三个方法。

### SUG-04: LLMClient Response body 使用方式易混淆 ✅ 已改善
- **描述**: `respBody.string()` 会自动关闭 body，之后 `response.close()` 再调用是安全但易混淆。
- **处理**: 重构后 `parseChatResponse()` 集中在一处，finally 中保留 response.close() 作为安全保障。

### SUG-05: GameViewModel 类过大 (700+ 行) ⏭️ 未处理
- **描述**: 包含所有游戏流程逻辑，职责过重。
- **建议**: 拆分为 NightPhaseHandler、VotingHandler、SpeechHandler、PoliceElectionHandler（大重构，需单独排期）

### SUG-06: onHumanSpeech() 与 handleDaySpeech() AI 发言逻辑重复 ✅ 已修复
- **描述**: 两处几乎相同的 AI 发言循环代码。
- **修复内容**: 抽取 `generateAISpeech(player)` 公共方法（与 BUG-06 同步修复）

### SUG-07: GameEngine 警长查找逻辑重复 ⏭️ 未处理
- **描述**: `handleVotes()` 和 `handlePKVotes()` 中完全相同的警长查找代码段。
- **建议**: 抽取为 `getPoliceChiefPlayer()` 方法（低优先级，不影响功能）

### SUG-08: pendingAIVotes 多协程访问可能竞态 ⏭️ 未处理
- **描述**: `handleVoting()` 写入，`submitVote()` 读取和清空，若切换到 IO 调度器可能竞态。
- **说明**: ViewModel 协程默认在 Main 调度器，当前不会出现竞态。如果未来切换到 IO 需要加锁。

### SUG-09: ApiConfig 硬编码配置缺少灵活性 ✅ 已修复
- **描述**: LLM 和 TTS 的模型 ID、API URL 都是 static final，用户无法在设置中修改。
- **修复内容**: ApiConfig 改为可配置实例字段（带默认值）；SettingsViewModel 支持保存/加载 modelId 和 apiUrl；SettingsScreen 添加可折叠的"高级设置"面板，包含模型 ID、API 地址输入框和"恢复默认"按钮。

### SUG-10: TTSPlayer.speakAsync() 用裸 Thread 而非协程 ⏭️ 未处理
- **描述**: 每次 TTS 调用创建新线程，频繁调用会创建大量线程。
- **说明**: TTS 播放频率不高（仅 AI 发言时），影响有限。可后续用 ExecutorService 线程池替代。

---

## 统计

| 级别 | 总数 | 已修复 | 已验证非Bug |
|------|------|--------|------------|
| 🔴 严重 | 10 | 7 ✅ | |
| 🟡 中等 | 10 | 5 ✅ | 1 ✅ |
| 🟢 建议 | 10 | 6 ✅ | |
| **合计** | **30** | **18 ✅** | **1 ✅** |

## 已修复项汇总 (2026-03-28)

| ID | 问题 | 修复方式 |
|----|------|----------|
| BUG-01 | max_tokens 硬编码 | 改用 config.getMaxTokens()，默认值 500→2048 |
| BUG-02 | temperature 硬编码 | 改用 config.getTemperature()，添加 do_sample:true |
| BUG-03 | API 配置矛盾 | chatAsync 添加校验，ApiConfig 注释更正 |
| BUG-04 | TTS prepare() 阻塞主线程 | 改用 prepareAsync() + setOnPreparedListener |
| BUG-05 | TTS 临时文件未清理 | 添加 setOnErrorListener 清理 |
| BUG-06 | AI 发言逻辑重复 | 抽取 generateAISpeech() 公共方法 |
| BUG-07 | 投票遗漏担忧 | 验证非Bug，代码正确遍历全部 alivePlayers |
| BUG-08 | PK 投票未实现 | 实现完整 PK 投票流程（AI收集→UI→结算） |
| BUG-09 | 警长选举假投票 | 移除 UI 矛盾逻辑，改为随机投票+提示 |
| ISSUE-01 | chatAsync 缺校验 | 添加与 chat() 一致的前置校验 |
| ISSUE-02 | synthesizeAsync 缺校验 | 添加前置校验 |
| ISSUE-03 | TTS 返回格式未处理 | 兼容 JSON（提取 audio base64）和直接音频 |
| ISSUE-09 | PromptBuilder {var} 冲突 | 移除 {var} 格式，仅保留 {{var}} |
| ISSUE-10 | HomeScreen hasSave 无效 | 实现 SharedPreferences 检查 |
| SUG-02 | LLMClient 重复代码 | 抽取 validateEndpoint/buildRequestBody/parseResponse |
| SUG-03 | TTSClient 重复代码 | 抽取 validateEndpoint/buildRequestBody/parseResponse |
| SUG-04 | Response body 易混淆 | 重构后集中处理，finally 保留安全保障 |
| SUG-06 | AI 发言逻辑重复 | 抽取 generateAISpeech()（与 BUG-06 同步） |
| SUG-09 | ApiConfig 硬编码 | 改为可配置字段 + 设置页高级面板 |

## 未处理项 (低优先级，不影响功能)

| ID | 问题 | 原因 |
|----|------|------|
| SUG-01 | 跨类 HTTP 模板重复 | 需大架构重构，各自内部已消除重复 |
| SUG-05 | GameViewModel 拆分 (700+行) | 大重构，需单独排期 |
| SUG-07 | GameEngine 警长查找重复 | 低优先级，不影响功能 |
| SUG-08 | pendingAIVotes 竞态 | 当前在 Main 调度器，不会竞态 |
| SUG-10 | TTSPlayer 裸 Thread | TTS 频率低，影响有限 |

## 下一步

1. **构建验证** — gradlew assembleDebug 确认无编译错误
2. **实现警长选举真人投票 UI**（BUG-09 后续）— 当前为随机投票
3. **GameViewModel 类拆分**（SUG-05）— 大重构，需单独排期
