# 更新日志

## v1.1.0 (2026-12-29)

### 界面与设计系统
- **配色实色化**：`colorScheme` 槽位改为实色（`WolfSurfaceVariant` / `WolfSelectedContainer` / `WolfOutlineStrong` 等），`GlassCard` 改用实色卡片 + 统一圆角，新增输入框、语义文字色（成功/危险/金色/强调）token
- **主按钮规范**：渐变色、最小高度 48dp、禁用态置灰；`Type.kt` 补齐 `displayMedium / displaySmall / headlineSmall` 槽位
- **第四神选择改分段控件**：12 人局「守卫 / 白痴」由单选列表改为 `SegmentedButton`
- **返回与退出确认**：对局中按系统返回弹出「退出当前对局？」确认框；弹层改为单层动画并拦截穿透点击
- **加载/错误/空状态**：开局失败可重试；回放页、战绩页、设置页补齐加载态、错误态与空态；设置首次加载加保护

### 对局与数据
- **遗言状态建模**：遗言改为 `lastWordsContent / lastWordsGenerating` 状态，去掉白天发言反查与重复输入框
- **修复天亮死者显示为平安夜**：天亮阶段保留本轮死者，不再把有死者的夜晚显示成平安夜
- **设置保存事务化**：配置写入包裹 `NonCancellable`，11 项写库成功后才应用到 API 配置；Key 为空或写库失败分别提示，避免保存后立即返回丢配置
- **女巫毒杀网格限高**：毒药目标网格限高可滚动，确认按钮不再被挤出屏幕

### 动效与性能
- **减少动态效果**：设置页两个开关（减少动态效果 / 低性能模式）立即生效，粒子、彩带、天亮过渡、转场动画统一响应 `LocalReduceMotion`
- **动画值下沉绘制层**：计时独立组件、头像/阶段头动画改用 `graphicsLayer` / `offset` / `Canvas`，减少重组
- **天亮过渡卡**：1.8s 过渡 + 进度条，带无障碍语义播报
- **彩带修复**：结算彩带改 `withFrameNanos` 3 秒、移到结算页最上层
- **小屏适配**：首页、角色揭示页可滚动，输入区/聊天列表贴底逻辑修正

### 无障碍与系统
- 头像、开关行、滑条、弹层补充 `contentDescription` 与单焦点语义
- **edge-to-edge**：启用 `enableEdgeToEdge`，各页面状态栏图标颜色随深浅背景自适应，修正背景未铺到状态栏与底部按钮被导航栏遮挡的问题
- 清理未使用权限 `RECORD_AUDIO`、删除零调用死代码（SpectatorScreen / SpectatorViewModel / WolfExplodeOverlay / VoteResultModal / FloatingParticles / PulsingRing / TypingIndicator），`SpeechInput` 重命名为 `ChatTextInput`
- `design.md` 同步真实实现（观战链路、倍速档位、人设分配说明），新增「v1.1 候选规划（未实现）」
- 新增 `README.md`
- 版本号 1.0.9/9 → 1.1.0/10

### 改动文件
- app：`ui/theme/*`（Color / WerewolfTheme / Type / Motion / SystemBars）、`ui/components/*`、`ui/screens/*`、`ui/screens/game/*`、`MainActivity.kt`、`AndroidManifest.xml`、`app/build.gradle.kts`
- 其它：`design.md`、`CHANGELOG.md`、`README.md`、`docs/plans/2026-12-29-ui-optimization-plan.md`

## v1.0.9 (2026-12-26)

### 发言文字与语音同步
- **文字与语音保持一致**：新增发言展示流水线 —— LLM 可以提前生成后面玩家的发言，但文字的显示与语音播放按顺序同步进行：轮到某位玩家时才显示他的文字并播放他的语音，播完才显示/播放下一位；进入投票/下一阶段前等待本轮发言全部播完
- **修复语音读不完文字就切下一位**：长发言不再按 200 字截断，改为按句子切成多段逐段合成播放，整段文字都会读完
- **语音预取**：生成发言后立即提前合成（最多并行 2 条），轮到播放时直接播放，减少每位玩家之间的空等

### 观战模式控制
- 新增 **倍速** 按钮（1x / 1.5x / 2x / 3x），只影响语音播放速度与流程节奏，不影响 AI 响应速度
- 新增 **⏭ 跳过语音** 按钮：播放语音时出现，点击跳过当前玩家剩余语音直接进入下一位（文字保留）

### 背景音乐
- 重做 8-bit 风格 BGM（`bgm_day.wav` / `bgm_night.wav`）：更舒缓的旋律、低音量、去掉了刺耳的鼓点和尖锐音色，默认 BGM 音量由 35% 降到 22%

### 改动文件
- app：GameViewModel.kt、TTSPlayer.kt（分段/预取/跳过/倍速）、GameBoardScreen.kt、GameScreen.kt、AudioPrefs.kt、res/raw/bgm_day.wav、res/raw/bgm_night.wav、app/build.gradle.kts
- 版本号 1.0.8/8 → 1.0.9/9

## v1.0.8 (2026-12-26)

### 观战模式
- **修复观战结束后首页出现“继续游戏”并回到结算界面**：观战模式不再写自动存档（避免覆盖真人存档）；读档时若存档已是对局结束状态，自动清理并回首页
- **修复战绩出现无日志的空观战记录**：上述“继续游戏”会再次触发结算并新建一条没有玩家/发言/投票数据的 spectator 记录；随存档修复一并解决，观战记录会保留完整回放数据；启动时自动清理旧版本遗留的空战绩记录
- **新增观战视角选择**：开始观战前可选 平民视角（默认）/ 上帝视角 / 狼人视角 / 预言家视角 / 女巫视角，顶部显示当前视角
- 夜间信息按视角过滤：平民视角只看到公开信息（天黑/天亮/发言/投票）；狼人视角看袭击目标；预言家视角看查验；女巫视角看用药；上帝视角看全部。同时修复真人模式下非该角色也能看到预言家/女巫夜间信息的泄露

### 语音与音乐
- **修复语音播放顺序错乱**：TTS 改为串行排队播放，前一位发言播完才播下一位，不再被后一位打断
- **新增 8-bit 风格 BGM**：白天（bgm_day）/ 黑夜（bgm_night）循环播放，按阶段自动切换
- **游戏内音量调节**：点击对局顶部 🔊 弹出滑条，分别调节 BGM 与玩家语音音量（SharedPreferences 持久化）

### 流程与体验
- **投票提速**：全员 AI 同时并发请求（原本已并行），并把 OkHttp 并发上限从默认 5 提到 32，12 人局不再排队；等最慢一个返回后统一公布投票结果
- **夜晚提速**：狼人阶段去掉逐个 AI 讨论的串行 LLM 调用，直接由一个 AI 狼决策，缩短“天黑请闭眼后等狼刀”的耗时
- **对局计时**：顶部显示对局总时长（⏱ mm:ss）；每条发言消息显示该玩家本次发言用时；结算页显示总用时与每位玩家累计发言时间；对局记录写入 durationMs
- **文字发言带编号**：所有发言/遗言/PK/竞选宣言的发送者统一显示为“X号 名字”（真人显示“X号 你”）

### 改动文件
- app：GameViewModel.kt、TTSPlayer.kt、BgmPlayer.kt（新增）、AudioPrefs.kt（新增）、GameScreen.kt、GameBoardScreen.kt、GameOverScreen.kt、GameConfigScreen.kt、MainActivity.kt、ChatMessage.kt、PhaseHeader.kt、app/build.gradle.kts、res/raw/bgm_day.wav、res/raw/bgm_night.wav
- ai-service：LLMClient.java、TTSClient.java、ModelListClient.java（OkHttp 并发上限）
- 版本号 1.0.7/7 → 1.0.8/8

## v1.0.7 (2026-12-26)

### 设置页服务商模板 + 模型列表自动获取
- 新增服务商选择：**阿里云 Token Plan / 小米 Token Plan / 自定义第三方提供商**
  - 选阿里云：自动填入 compatible-mode LLM 地址 + qwen-audio SpeechSynthesizer TTS 地址，默认模型 `qwen4-max` / `qwen-audio-3.0-tts-plus`
  - 选小米：自动填入 `https://token-plan-cn.xiaomimimo.com/v1/chat/completions`（LLM/TTS 共用），默认模型 `mimo-v2.6-flash` / `mimo-v2.5-tts`
  - 选自定义：保留当前填写内容，可填任意 OpenAI 兼容第三方地址（填 Base URL 会自动补 `/chat/completions`）
  - 服务商选择持久化到 `provider_preset`，旧配置按地址自动识别
- **模型 ID 自动获取**：LLM / TTS 各自「获取模型」按钮 → `GET {base}/models`（`ModelListClient`）→ 「选择模型」下拉挑选；可直接在输入框手动填写，获取失败会提示并保留手动入口
  - `ApiConfig.toModelsUrl()` 从任意接口地址推导模型列表地址（qwen SpeechSynthesizer 地址自动转到 `compatible-mode/v1/models`）
  - 选完模板若已填 Key 会自动拉一次模型列表

### 改动文件
- ai-service：ApiConfig.java（模板地址常量、toModelsUrl）、ModelListClient.java（新增）
- app：di/AIModule.kt、ui/SettingsViewModel.kt、ui/screens/SettingsScreen.kt、app/build.gradle.kts
- 版本号 1.0.6/6 → 1.0.7/7

## v1.0.6 (2026-12-26)

### 遗言规则对齐
- **遗言只保留两种**：首夜（第 1 夜）出局的玩家、白天投票出局（含 PK 投票）的玩家；第 2 夜起夜间出局不再有遗言
- 状态机 `DAYBREAK → LAST_WORDS` 增加首夜判断；新增 `enterVoteOutLastWords()` 走“投票出局遗言”，结束后轮次 +1 进入下一夜（`GameState.lastWordsAfterVote/lastWordsPlayerIndex`，存档同步持久化）
- 终局那一票也能说完遗言再结算（`gameLoop` / `submitVote` 放行终局遗言阶段）
- 新增 2 个引擎单测：次日天亮无遗言、投票出局遗言后进夜并轮次 +1

### TTS 接入与修复
- **支持阿里云 tokenplan TTS**（`qwen-audio-3.0-tts-plus`）：`SpeechSynthesizer` 协议、`Authorization: Bearer`、解析 `output.audio.url` 并下载（http 自动升级 https）；人设音色映射 `longanlingxin`(女)/`longanlufeng`(男)
- **支持小米 tokenplan**：`tp-` 开头的 Key 自动走 `token-plan-cn.xiaomimimo.com`；`mimo-v2.5-tts` 预置音色映射（冰糖/茉莉/苏打/白桦），旧 `mimo-v2-tts` 仍用 `mimo_default`
- **修复 TTS 响应解析**：补充 OpenAI 兼容格式 `choices[0].message.audio.data`（base64），此前解析不到音频字段会把整段 JSON 当音频
- **修复设置页测试 LLM/TTS 报 404**：用户只填 Base URL（如 `https://token-plan-cn.xiaomimimo.com/v1`）时直接 POST 到 Base URL 会 404，现在自动补全 `/chat/completions`（`ApiConfig.ensureChatCompletionsUrl`，LLM/TTS 共用）

### 改动文件
- engine：GameState.java、GameStateMachine.java、GameEngine.java、StateMachineBadgeTest.java
- app：GameViewModel.kt、GameSaveManager.kt、app/build.gradle.kts
- ai-service：ApiConfig.java、LLMClient.java、TTSClient.java
- 版本号 1.0.5/5 → 1.0.6/6

## v1.0.5 (2026-12-26)

### 严重 Bug 修复（真机/模拟器实测复现）
- **对局结束必崩**：`handleGameOver()` 在主线程调用 Room（`getPlayingGames()`、`saveGameResult()`）抛 `IllegalStateException: Cannot access database on the main thread`，结算界面看不到、战绩也不落库。改为全部在 `Dispatchers.IO` 执行，异常只记录日志不再崩溃
- **“继续游戏”永久卡在加载圈**：`continueGame()` 在主线程读存档（`GameSaveManager.loadGame` → `gameDao.getConfig`），异常被吞后状态回到 `Idle`，界面永远转圈。存档读写统一切 IO，并在读档失败时回首页而不是卡死
- **12 人局警长竞选永远选不出来**：`handleDaySpeech()` 调用 `handlePoliceElection()` 后只判断了 `needsSpeechOrderSelect`，没判断 `waitingForHuman`，选举还没投票就继续往下发言，导致整局没有警长。补齐暂停条件 + 新增警长选举投票 UI（`ElectionVoteSelector`），并加 `policeElectionHeld` 防止平票后重复竞选
- **AI 女巫在 LLM 失败时永远不用药**：`AIDecisionEngine.makeNightDecision()` 失败时返回的是非空决策（action 为空），女巫的降级救人分支是死代码。改为返回 `action="error"`，ViewModel 据此走降级

### 规则缺陷修复
- **狼王被猎人射杀不带人**：`handleDaybreak()` 只处理猎人开枪，没有处理狼王；新增统一连锁处理 `handleDeathChain()`（狼王带人 / 猎人被射杀再开枪）
- **猎人被狼王带走/被射杀后不能开枪、甚至会抛异常崩溃**：`RuleEngine.canHunterShoot()` 只认 `voted`/`killed`，而 `processHunterShoot()` 会抛 `IllegalStateException("猎人无法开枪")`。放开为除毒杀外均可开枪，并新增 `Player.hunterShot` 防止二次开火
- **观战结束会清掉真人的进行中存档**：`handleGameOver()` 里 `deleteSave()` 改为只在真人局执行
- **观战/真人对局都不落战绩与回放**：`startGame()` 的对局记录插入切 IO 并同时写入玩家列表，`GameRecorder` 改为异步 IO 写入；观战局单独写 `spectator` 记录
- **真人狼人看不到队友**：夜间选刀面板给狼队友加 🐺队友 标记
- **投票出局公告泄露身份**：去掉公告里的角色名
- **PK 候选人未清理**：投票/白痴翻牌/平票流程统一清理 `pkCandidates`

### 真模型（qwen4-max）实测发现的问题
- **10s/15s 超时过短**：真实回复约 12-20s，发言超时后降级成“过。”。统一放宽到 30s，并改善降级文案
- **Prompt 变量未替换**：模板里的 `{{persona_description}}` 没有对应变量，会原样出现在 prompt；`{{seer_results}}` 恒为“暂无”。补齐人设描述，并把预言家查验结果只提供给预言家本人
- **JSON 解析健壮性**：`parseJson()` 兜底用 `lastIndexOf('{')`，遇到嵌套对象会截错，改为代码块优先 + 括号配对的第一个合法 JSON

### 其它
- 结算页“总轮数”之前显示的是人数，改为真实轮次
- 观战入口按钮文案改回“开始观战 →”
- 首页新增“战绩”“人设”入口（此前 `game_stats` / `persona_editor` 路由没有入口，整块功能不可达）
- 规则页文案与引擎对齐（守卫→狼人顺序、屠神/屠民胜利条件）
- 版本号 1.0.1/1 → 1.0.5/5

### 改动文件
- app：GameViewModel.kt、GameRepository.kt、GameSaveManager.kt、GameRecorder.kt、GameScreen.kt、GameBoardScreen.kt、GameInputArea.kt、GameOverScreen.kt、GameConfigScreen.kt、HomeScreen.kt、MainActivity.kt、RoleGuideScreen.kt
- engine：RuleEngine.java、NightActionHandler.java、Player.java
- ai-service：AIDecisionEngine.java、PromptBuilder.java
- app/build.gradle.kts

## v1.0.4 (2026-09-10)

### Bug 修复
- **第一晚黑夜卡死（严重）**：`gameLoop()` 重构后夜晚阶段丢失全部 `advancePhase()` 推进调用，导致第一晚（狼人/守卫/预言家/女巫任一阶段）处理完后阶段不流转，主循环无限重复执行同一夜晚阶段，游戏卡死。修复内容：
  - `handleWolfNight` / `handleGuardNight` / `handleSeerNight` / `handleWitchNight` AI 路径末尾补回 `engine.advancePhase()`
  - `handleLastWords` AI 死者遗言说完后补回推进（此前同样死循环）
  - 6 个真人夜间行动 handler（`onHumanWolfKill` / `onHumanGuardProtect` / `onHumanSeerCheck` / `onHumanWitchSave` / `onHumanWitchPoison` / `onHumanWitchSkip`）在 `resumeGameLoop()` 前补回推进
- **12 人局守卫首夜被跳过**：`newGame()` 初始阶段设为 `WOLF_NIGHT`，`shouldSkipCurrentPhase()` 检查对象错误导致守卫永远错过首夜。改为从 `GUARD_NIGHT` 起步，无守卫板型自动跳到 `WOLF_NIGHT`（与后续夜晚的 `determineNightStartPhase()` 一致）

### 改动文件
- GameViewModel.kt — 夜晚/遗言阶段补回 11 处阶段推进
- GameEngine.java — `newGame()` 首夜起始阶段修正

## v1.0.3 (2026-05-07)

### 文档更新
- **design.md 全面更新**：同步代码状态，更新版本号至 v1.2.2
- **角色清单更新**：新增狼王（WOLF_KING）角色说明
- **模块结构更新**：
  - 新增 `BoardConfigScreen`、`RoleRevealScreen`、`SplashScreen` 页面
  - 新增 `game/` 子目录下的游戏内页面（GameBoardScreen、DaybreakOverlay、LastWordsOverlay、WitchPanel、GameOverScreen、GameInputArea、WolfExplodeOverlay）
  - 新增 `SpectatorViewModel`、`GameRecorder`、`GameRepository`、`GameSaveManager`、`WolfChatViewModel`
- **API 配置更新**：`ApiConfig` 已改为可配置实例字段，支持自定义模型 ID 和 API 地址
- **TTSPlayer 更新**：使用 `prepareAsync()` 替代 `prepare()`，添加 `setOnErrorListener` 错误处理
- **数据库更新**：`GameSessionEntity` 新增 `gameMode` 字段（human/spectator），数据库版本升至 2
- **PromptBuilder 更新**：移除 `{var}` 格式，仅保留 `{{var}}` 避免与 JSON 冲突
- **Bug 修复记录**：新增代码审查修复的 18 项问题（含 7 个严重问题、5 个中等问题、6 个建议）

### 已知局限更新
- 警长竞选真人投票简化为自动参选
- PK 投票流程简化
- 存档 UI 未暴露首页入口
- 人设编辑需新开游戏生效
- 语音输入依赖系统 Google 语音识别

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
