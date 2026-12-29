# UI 优化方案（v1.0.9 之后）

> 来源：Qoder CLI（模型 Kimi-K3.2-Flash）两轮只读审查（报告 + 讨论收敛）＋ 本地独立核查。
> 结论均落到 `文件:行号`，工时按 1 名熟悉 Compose 的工程师估算（S<2h / M=2–4h / L=半天–1 天）。
> 本方案只改 UI 层与必要的 ViewModel 状态暴露，不改引擎规则、不改 Room 表结构。

## 0. 总体结论

视觉氛围（夜空/晨光/翻牌/彩带）有辨识度，公共组件原型完成度尚可，但存在三条系统性断裂：

1. **主题与颜色 token 断裂**：`MainActivity.isNightMode` 写死 `false`（深色主题是死代码）；夜间对局只换根背景不换 `colorScheme`；`colorScheme` 多个槽位塞的是 8%~85% alpha 半透明色，导致选中态/描边/轨道/卡片发虚；文字语义色（绿/红/金/青）多处低于 WCAG AA 4.5:1。
2. **容器约束与模态规则不统一**：用全屏 `Box` + 空 `clickable` 手搓弹层，没有 `Dialog` 隔离、没有 `BackHandler`、丢掉退出动画；`WitchPanel` 的 LazyGrid 未限高直接造成对局级卡死；`Settings` 保存协程随出栈被取消直接丢配置。
3. **「减少动效 / 大字体 / edge-to-edge / 读屏」四个系统承诺基本未兑现**：多处动画在组合期读 `.value` 导致 60fps 整页重组；彩带因时间单位错误完全看不到；targetSdk 36 下多页没有系统栏避让；头像/开关的语义被拆成两个无效焦点；`design.md` 还承诺了未实现的语音输入/人设自选/流式上屏/独立观战页。

量化：`Color(0x` 91 处（81 处集中在 `Color.kt`，真正的问题不是硬编码而是语义槽位错配）；`fontSize` 硬编码约 115 处；`RoundedCornerShape(数字)` 71 处而 `MaterialTheme.shapes` 0 次使用；`contentDescription` 仅 12 处；`BackHandler`、`collectAsStateWithLifecycle` 各 0 处。

## 1. 已核查确认的关键缺陷

| 级别 | 结论 | 位置 |
|---|---|---|
| P0 | 女巫展开毒杀网格后 `LazyVerticalGrid` 吃满高度，「确认毒杀 / 不使用药水」被压成 0 高，对局硬卡死 | `ui/screens/game/WitchPanel.kt:84-93,150-188` |
| P0 | `save()` 非挂起 + `viewModelScope.launch`，页面 `onBack()` 即销毁 VM 并取消 11 次 Room 写入 → 配置丢失或写一半；系统返回直接丢弃修改 | `ui/SettingsViewModel.kt:195-220`、`ui/screens/SettingsScreen.kt:79-80,335-339` |
| P1 | 遗言弹层用 `messages.lastOrNull { sender.contains(name) }` 反查，AI 遗言最长 30s 生成期间显示的是该玩家白天的发言；真人遗言同时出现弹层与底部两套输入框 | `GameViewModel.kt:handleLastWords`、`GameBoardScreen.kt:404-424`、`GameInputArea.kt:88-90` |
| P1 | `ConfettiOverlay` 时间单位错（纳秒÷1000÷3 → 3 微秒跑满），且被结算页 0.92 alpha 的内容层盖住 → 胜利彩带完全不可见 | `ui/components/ParticleEffects.kt:99`、`GameOverScreen.kt:96-108` |
| P1 | 主页/结算/翻牌/顶栏/头像脉冲在组合期读动画 `.value`，60fps 整页重组；`NightSkyBackground` 每帧重建 Brush | 见阶段 3 表 |
| P1 | `GameScreen` 开局失败回 `Idle` 后永久转圈无出口；`ReplayScreen` 无 loading/error 状态；`GameStatsScreen` 查库前闪假空态、切 Tab 残留旧数据 | `GameScreen.kt:37-52`、`ReplayScreen.kt:81`、`GameStatsScreen.kt:76-107` |
| P1 | `AndroidManifest` 声明 `RECORD_AUDIO` 但全工程无 STT；`SpectatorScreen` / `SpectatorViewModel` / `WolfExplodeOverlay` / `VoteResultModal` / `FloatingParticles` / `PulsingRing` / `TypingIndicator` 零调用（已 grep 确认） | `AndroidManifest.xml:4`、各文件 |

讨论中补充确认（qoder 原报告未列）：`GameBoardScreen.kt:91-99` 的 `nowMs` 每秒更新且在 `GameBoardContent` 顶层读取 → 整页每秒重组（定 P2）；`buildNightActionConfig` 每次重组重建（P3，`remember` 一行解决）；音量弹窗拖动 Slider 每帧推 `uiState`（P3）。

## 2. 讨论后的 6 条口径（与 Qoder 收敛结果）

| # | 议题 | 结论 |
|---|---|---|
| Q1 | 设置保存怎么修 | **不改 Room 表**。`save()` 改 `suspend fun save(): SaveResult`（`Success/BlankKey/IoError`），11 次写入放进 `withContext(NonCancellable + Dispatchers.IO)`（可选再套 `db.withTransaction`）；`applyToApiConfig` 移到写库成功之后；页面用唯一 `requestSaveAndExit()` 统一顶部箭头 / 底部按钮 / `BackHandler` 三出口，`isSaving` 防重入，失败弹 Snackbar 且提供「仍要退出」。 |
| Q2 | 主按钮粉紫渐变对比度 | **不能靠字号/描边糊弄**（16sp 不是 WCAG 大字，3.53:1 不达标）。保留 `#EC4899` 给标题/辉光/进度条等装饰；按钮单独定义端色 `#DB2777`（白字 4.6:1），起点仍 `#7C3AED`（5.7:1）。必须同时修 `contentPadding` 内缩（渐变铺满 ≥48dp）与禁用态置灰。 |
| Q3 | 字号/圆角 token 迁移范围 | **不全量迁**。只做：`Type.kt` 补 `displayMedium 28sp / displaySmall 24sp / headlineSmall 22sp`（零调用，消除 45>36 倒挂）；9 个公共组件内收敛；**不动** `bodyLarge/bodyMedium/labelSmall` 现有数值（非滚动页会溢出）。屏幕内一次性 `fontSize` 不动。 |
| Q4 | 天亮弹层阻塞 | **降级为独立一轮**。本轮只做纯 UI 本地状态：1.8s 自动淡出（key 绑 `round + phase`，`needsInput` 变 true 立即让位）、`showDetails` 复位、进度条移出 `textAlpha` 的 `graphicsLayer`、根 Box `pointerInput { detectTapGestures {} }` 拦截穿透。不动 `GameViewModel.handleDaybreak` 时序。 |
| Q5 | 文档与产品范围 | 本轮只做：删 `RECORD_AUDIO`、`SpeechInput` 改名 `ChatTextInput`、删死代码、`design.md` 同步为真实实现；STT / 人设自选 / 流式上屏 / 独立观战页记入 v1.1。 |
| Q6 | 只有 2 天做什么 | 见 §4「2 天最小清单」，7 条 14.5h + 1.5h 编译自测缓冲。 |

## 3. 分阶段方案

### 阶段 0 — 立即修（4h，会卡死/丢数据）

| 编号 | 动作 | 文件 | 工时 | 验收 |
|---|---|---|---|---|
| 0-1 | 面板 Column 加 `heightIn(max = screenHeight*0.85f).navigationBarsPadding()`；`PlayerSelectionGrid` 改 `weight(1f, fill = false)`；两按钮 `heightIn(min = 48.dp)`；切换药水时清 `selectedPoisonTarget`；删内部永真 `AnimatedVisibility(visible = true)` | `WitchPanel.kt`、`PlayerSelectionGrid.kt` | 1h | 12 人局真人女巫夜间点「毒药」，确认/不使用两按钮完整可见可点，选目标后可进下一阶段，收起再展开无旧选中 |
| 0-2 | `save()` → `suspend` 返回 `SaveResult`，写库块包 `NonCancellable + IO` + `try/catch`，`applyToApiConfig` 后移；`requestSaveAndExit()` 统一三出口 + `isSaving` 防重入 + Snackbar（BlankKey 提供「仍要退出」） | `SettingsViewModel.kt`、`SettingsScreen.kt` | 3h | 三个出口退出后立刻杀进程冷启动，11 个字段全部为新值；log 顺序「save 开始 → 11 次写完 → onBack」且只 pop 一次；Key 清空不锁死页面 |

### 阶段 1 — 设计系统（9h，不打开 Dark 开关）

| 编号 | 动作 | 文件 | 工时 | 验收 |
|---|---|---|---|---|
| 1-1 | colorScheme 容器/描边改实色：Light `surfaceVariant #F3F0FF`、`secondaryContainer #EDE9FE`、`onSecondaryContainer #4C1D95`、`outline #B8A9E0`、`outlineVariant #E5DEF8`；Dark 同步填实色（未启用）；`GlassCard` 改实色底不再半透明+阴影 | `WerewolfTheme.kt`、`GlassCard.kt` | 2h | FilterChip 选中/未选一眼可分；输入框未聚焦边框与进度条轨道可见；GlassCard 无灰脏投影边 |
| 1-2 | 新增 `successText #047857`、`dangerText #B91C1C`、`goldText #B45309`、`accentText #0E7490`；`onErrorContainer #991B1B`、`onTertiaryContainer #065F46`；替换统计页/结算页/女巫面板/角色指南/天亮页文字色；出局行去掉整行 `alpha(0.5f)` | `WerewolfTheme.kt`、`GameStatsScreen.kt`、`GameOverScreen.kt`、`WitchPanel.kt`、`RoleGuideScreen.kt`、`DaybreakOverlay.kt` | 2.5h | 替换点对比度 ≥4.5:1；结算/统计/天亮/女巫页文字肉眼清晰 |
| 1-3 | 主按钮 `heightIn(min = 48.dp)`、`contentPadding = PaddingValues(0.dp)`、`shape = shapes.large`；按钮端色 `#DB2777`；禁用态整体置灰 + 文字色切换；Secondary 同步 48dp；Settings 删重复外部转圈 | `WerewolfButton.kt`、`SettingsScreen.kt` | 2h | 彩色胶囊与外轮廓等高；禁用明显置灰且无第二转圈；任意渐变位置白字清晰 |
| 1-4 | `Type.kt` 补 3 槽位；`PhaseHeader` 标题 `titleMedium` + 单行省略 + `weight(1f)`；`PlayerSelectionGrid` 把「N号」提为主信息、名字单行省略、改 `selectable(role = RadioButton)`；`GlassCard` 圆角走 `shapes.large` | `Type.kt`、`PhaseHeader.kt`、`PlayerSelectionGrid.kt`、`GlassCard.kt` | 2.5h | 现有页面字号零变化；观战长标题单行省略；带「🐺队友」的名字不撑高格子；TalkBack 能读单选态 |

### 阶段 2 — 交互与状态机（19.5h）

| 编号 | 动作 | 文件 | 工时 | 验收 |
|---|---|---|---|---|
| 2-1 | `GameUiState.Playing` 加 `lastWordsContent/lastWordsGenerating`（`updatePlayingState` 默认值沿用旧值）；删 `sender.contains` 反查；删 `GameInputArea` LAST_WORDS 分支；Overlay 加 `pointerInput` 拦截、`verticalScroll`、`imePadding`、`navigationBarsPadding`、草稿 `rememberSaveable`、提交后锁定 | `GameViewModel.kt`、`GameBoardScreen.kt`、`GameInputArea.kt`、`LastWordsOverlay.kt` | 4h | 让白天发过言的 AI 出局：生成期显示「正在构思遗言…」而非白天发言；真人遗言只有 1 个输入框；不穿透；键盘不遮按钮；连点只提交 1 次 |
| 2-2 | `StartError` 状态 + 重试/返回；Idle 加载加说明与返回；`else` 兜底；`ReplayViewModel` 加 `isLoading/error`，`LaunchedEffect(gameId)`，四态渲染 | `GameViewModel.kt`、`GameScreen.kt`、`ReplayViewModel.kt`、`ReplayScreen.kt` | 3h | 临时让 `startGame` 抛异常出现错误与两按钮；不存在的 `gameId` 1–2 秒内显示「未找到该对局」 |
| 2-3 | Stats：`isLoading/error`，切 Tab 清旧数据，空态只在 `!loading && !error && empty`；列表补 key。Settings：`isLoading` 期间禁用表单/骨架 | `GameStatsViewModel.kt`、`GameStatsScreen.kt`、`SettingsViewModel.kt`、`SettingsScreen.kt` | 3h | 快速切 Tab 不闪假空、不串旧数据；设置初载不覆盖用户输入 |
| 2-4 | `GameScreen` 加 `BackHandler` + 退出确认 `AlertDialog`；`ActionModal` 内层假 `clickable` 改 `pointerInput { detectTapGestures {} }`、按钮区加 `navigationBarsPadding`、删 0dp border；去双层 `AnimatedVisibility`；`showActionModal`/`selectedTarget` 改 `rememberSaveable` | `GameScreen.kt`、`ActionModal.kt`、`GameBoardScreen.kt`、`DaybreakOverlay.kt`、`LastWordsOverlay.kt` | 3h | 弹窗打开时按返回出确认框而非直接退出；格子/确认/跳过可点；点外部不穿透；动画缩放 5x 可见滑出 |
| 2-5 | `GameInputArea` 仅在有分支时组合；输入框 `heightIn(min = 56.dp)` + `rememberSaveable`；`isProcessing` 改 16dp spinner + liveRegion；三个 `FlowRow` 加 `verticalArrangement` 与 `heightIn(max = 160.dp).verticalScroll`；聊天仅贴近底部才自动滚动；侧头像列可滚动 | `GameInputArea.kt`、`GameBoardScreen.kt` | 3h | 无输入阶段底部无空条；fontScale 1.5 输入框不裁字；上翻历史不被拽底；候选多时不挤没聊天区 |
| 2-6 | `HomeScreen` 加滚动 + insets、去 `weight(1f)` 占位、装饰狼 emoji `clearAndSetSemantics`；`RoleRevealScreen` 卡牌 `heightIn(min)` + 内边距 + 可滚动 + 圆角裁剪 + `stateDescription`；`GameConfigScreen` 第四神改 `SingleChoiceSegmentedButtonRow`、删不可达 `isValidationFailed`、底部 Box 改 Column | `HomeScreen.kt`、`RoleRevealScreen.kt`、`GameConfigScreen.kt` | 3.5h | fontScale 1.5 + 分屏：Home 全部按钮可滚到；长技能说明不裁字；第四神任一时刻恰一个选中；按钮无文字叠印 |

### 阶段 3 — 动效性能与无障碍（12.5h）

| 编号 | 动作 | 文件 | 工时 | 验收 |
|---|---|---|---|---|
| 3-1 | 计时拆 `ElapsedTimerText(startedAt)`（`produceState` 每秒自更新），`PhaseHeader` 加默认参数 `titleTrailing: @Composable () -> Unit = {}`；`modalConfig` 用 `remember(keys)`；音量 Slider 本地草稿 + `onValueChangeFinished` 提交 | `GameBoardScreen.kt`、`PhaseHeader.kt` | 1.5h | 静置 10s：计时组件重组 ~10 次、`GameBoardContent` 0 次；拖音量不再每帧推 uiState |
| 3-2 | 动画值改在 `graphicsLayer {}` / `offset {}` / `Canvas` draw lambda 内读取：`NightSkyBackground`（含 Brush `remember`、星半径 `dp.toPx()`）、`HomeScreen`、`GameOverScreen`（删未读 `showContent`、`players`/Brush `remember`）、`RoleRevealScreen`、`PhaseHeader`、`PlayerAvatar`、`SplashScreen` | `ParticleEffects.kt`、`HomeScreen.kt`、`GameOverScreen.kt`、`RoleRevealScreen.kt`、`PhaseHeader.kt`、`PlayerAvatar.kt`、`SplashScreen.kt` | 3.5h | 首页/结算静置 5s 函数体重组 0 次，动画肉眼仍在动；星点在高分屏可见 |
| 3-3 | `ConfettiOverlay` 改 `withFrameNanos` 推进 3s、尺寸 `dp.toPx()`、Path 复用 `reset()`；`GameOverScreen` 把彩带移到内容 Column 之后 | `ParticleEffects.kt`、`GameOverScreen.kt` | 1h | 结算页彩带飘落约 3s 后消失；期间按钮可点 |
| 3-4 | 新增 `LocalReduceMotion` 由 `MainActivity` 提供、设置页写开关时同步更新；`NightSkyBackground` / `PhaseHeader` / `GameOverScreen` / `RoleRevealScreen` / `SplashScreen` / `ConfettiOverlay` 改读该 Local | `MainActivity.kt`、`SettingsScreen.kt`、`ParticleEffects.kt`、其余动画文件 | 2.5h | 打开开关不重启，首页/夜空/顶栏动画立即停；关掉恢复；开启时结算不撒彩带 |
| 3-5 | 天亮过渡卡：`daybreakLocalVisible`（key `round+phase`）1.8s 后淡出、`needsInput` 立即让位；`DaybreakOverlay` 修 `showDetails` 复位、进度条移出 `graphicsLayer`、根 Box `pointerInput` 拦截穿透 | `GameBoardScreen.kt`、`DaybreakOverlay.kt` | 1.5h | 过渡卡 ≤1.8s 淡出，下方聊天结算消息露出；进度条可见；猎人开枪时立即消失；1.8s 内不误触底层 |
| 3-6 | `PlayerAvatar` 语义与点击合并到外层节点、内层去 `clickable`；`ToggleSwitch` 去掉 `indication = null`；`MotionSettingRow` 整行 `toggleable(role = Switch)` + 内层 `onCheckedChange = null`；音量 Slider 加 `contentDescription`；女巫禁用原因文字去整卡 0.4 alpha | `PlayerAvatar.kt`、`ToggleSwitch.kt`、`SettingsScreen.kt`、`GameBoardScreen.kt`、`WitchPanel.kt` | 2.5h | TalkBack：开关读出「减少动态效果，开/关」且单焦点；头像一次聚焦即完整信息 + 双击可选；两个 Slider 分别播报背景音乐/语音音量 |

### 阶段 4 — 收口（3h，同一批提交）

| 编号 | 动作 | 文件 | 工时 | 验收 |
|---|---|---|---|---|
| 4-1 | 全仓（含 `app/src/test`）grep 确认零引用后删除：`SpectatorScreen.kt`、`SpectatorViewModel.kt`、`WolfExplodeOverlay.kt`、`VoteResultModal.kt`；删 `FloatingParticles`、`PulsingRing`、`TypingIndicator` | 上述文件 | 1h | `assembleDebug` + KSP 通过；grep 0 匹配 |
| 4-2 | 删 `AndroidManifest` 的 `RECORD_AUDIO`；`SpeechInput` → `ChatTextInput` | `AndroidManifest.xml`、`GameInputArea.kt` | 0.5h | 合并后 Manifest 无该权限；发言/PK 发言功能不变 |
| 4-3 | `design.md` 同步：去语音输入/STT 描述，改为「文字输入 + TTS 播报」；观战走 `GameScreen`，删独立观战页与内嵌 `WolfExplodeOverlay`；人设改为随机分配（自选列 v1.1）；8.3 写明串行 TTS「轮到某人才上屏」；按钮高度规范 `heightIn(min = 48.dp)`；文末新增「v1.1 候选规划（未实现）」 | `design.md` | 1.5h | grep `SpectatorScreen/WolfExplodeOverlay/SpeechRecognizer` 为 0；语音输入/流式/人设自选只出现在「未实现」段落 |

**合计约 48h（≈6 人天）。** 阶段 0 独立；阶段 1 建议先于 2/3；`3-2`/`3-4` 需在 `1-4` 之后集中改动画文件；`4-2` 必须在 `2-5` 之后。

## 4. 如果只有 2 天（14.5h + 1.5h 缓冲）

| 顺序 | 条目 | 工时 | 解决什么 |
|---|---|---|---|
| 1 | 0-1 女巫毒杀网格 | 1h | 对局卡死 |
| 2 | 0-2 设置保存 | 3h | 丢配置/写一半 |
| 3 | 3-3 彩带 + 结算层叠 | 1h | 胜利反馈完全失效（1h 最高性价比） |
| 4 | 1-1 colorScheme 实色化 + GlassCard | 2h | 选中态/边框/轨道隐形 |
| 5 | 1-2 文字对比度 token | 2.5h | 绿/红/金字看不清 |
| 6 | 2-2 开局失败 + 回放永久转圈 | 3h | 另一类卡死 |
| 7 | 1-3 主按钮 | 2h | 禁用看不出来、胶囊内缩 |

若更看重「遗言显示白天发言」这个玩家可见 bug：用 `2-1`（4h）替换第 7 项 + 第 3 项，变 6 条 15.5h。

## 5. 明确不做 / 延后

- 全量迁移 115 处 `fontSize`、71 处 `RoundedCornerShape`，上调 `bodyLarge/bodyMedium` 基线字号（纯重构 + 回归面大，另立专项逐屏看）。
- 设置存储迁 DataStore / 单实体 JSON（现有 `saveConfig` + `NonCancellable` 已消除根因）。
- 开启跟随系统的深色主题与重构 Home 页深色硬编码（Home 固定 `WolfNight*`、`cardBg` 半透明，需全屏重新校对，另立「深色模式专项」；本轮只把 Dark 槽位改实色但不启用）。
- STT 语音输入、AI 人设自选、LLM 流式逐字上屏、恢复独立 `SpectatorScreen`（v1.1）。
- 天亮弹层重构为聊天流摘要卡 / 改 `handleDaybreak` 时序（单独一轮交互重构）。
- 4 处 `ActionModal` 全换 `Dialog`/`ModalBottomSheet`（测量约束/遮罩/返回键回归面大；本轮只做 BackHandler、去假 clickable、去双层动画）。
- `updatePlayingState` 的 `players.map`/`messages.toList()` 全量拷贝优化（事件级开销，另立 VM 重构）。

## 6. 风险与自测（Top 3）

1. **colorScheme 实色化后夜间对局混搭破版**：夜间是「深色天空 + 浅色 colorScheme」。自测 5 个场景：夜晚刀人弹窗、女巫面板展开毒杀网格、白天投票弹窗、设置页 GlassCard 内输入框、**观战倍速栏**（其文字/FilterChip 直接画在夜空上，实色化救不了，必要时给该 Row 包 `Surface(color = surface.copy(alpha = 0.92f))` 或改白字）。确认 `isNightMode` 仍为 `false`。
2. **设置保存改动后「退不出 / 多弹一页 / 卡在保存中」**：log 验证「save 开始 → 11 次写完 → onBack」且只 pop 一次；临时 `delay(1500)` 连按 5 次系统返回仍不闪退；清空 Key 走三出口都有提示且能离开；`testLLM` 成功后立刻退出不互相覆盖。
3. **弹层触摸拦截 / BackHandler 后子按钮点不动**：`ActionModal` 内点格子（可滚）＋确认＋跳过各成功一次；点外部不穿透；`pointerInput` 只能用 `detectTapGestures {}`，禁止 `PointerEventPass.Initial` 无差别 `consume()`；Back 链路：刀人弹窗 → 退出确认 → 继续游戏 → 弹窗点击仍正常 → 非弹层 Back → 退出回上一页。
