# AI 狼人杀项目审查报告

> 审查日期：2026-12-27  
> 审查对象：Android App、独立规则引擎、AI/语音联动、存档与回放  
> 当前 App 版本：1.0.9（versionCode 9）  
> 审查方式：源码逐路径审查、引擎单元测试、独立运行探针、Android 真机截图走查  
> 结论口径：未修改生产代码；动态复现、源码确定、需求缺口和视觉建议分别标注，避免混为一谈。

---

## 1. 总体结论

**当前版本不宜认定为“游戏逻辑正确”，也不建议直接作为稳定版本发布。** 基础板型、常规夜间顺序和正常路径下的计票已有一定完成度，但关键路径仍存在以下问题：

- 可以导致错误胜负、跳过技能或错误轮次；
- 可以导致真人守卫操作异常、多人遗言卡死；
- 可以在读档后重复投票、重复发言或丢失待处理技能；
- PK、警徽、女巫和死亡连锁没有形成统一、可恢复的规则事务；
- 首页次要按钮对比度不足，部分自定义控件不满足基本可用性要求；
- 动画数量不少，但缺少优先级、减弱动态效果和后台/性能策略。

建议先完成 P0 规则与状态一致性修复，再处理存档、回放和设置准入，最后进行视觉和动效升级。**不建议先堆叠更多粒子、光效或全屏动画。**

### 1.1 值得保留的基础

- 6、9、10、12 人板型及守卫/白痴互斥配置基本正确，见 [BoardConfig.java:31-82](../engine/src/main/java/com/werewolf/engine/model/BoardConfig.java#L31-L82)。
- 12 人守卫板使用 3 小狼加 1 狼王，狼王计入狼阵营，白痴计入神职。
- 常规夜间顺序为守卫、狼人、预言家、女巫、天亮，正常路径清晰。
- 合法操作下，女巫药品全局各限一次、12 人局首夜不可自救、猎人被毒杀不能开枪等基础规则已经存在。
- 合法且不重复的选票下，普通计票、最高票并列检测、警长 1.5 票和 PK 目标限制已有实现。
- UI 已有日夜色彩、角色色、卡牌翻牌、发言高亮和结算页等组件基础，不必推倒重做。

### 1.2 优先级总览

| 优先级 | 应先处理的内容 | 用户影响 |
|---|---|---|
| P0 | 死亡队列与最终胜负、守卫、多人遗言、PK、读档恢复 | 错判胜负、卡死、崩溃、重复结算 |
| P1 | 投票校验、警徽、女巫输入、选举、回放、配置准入 | 规则被绕过、记录失真、未验证配置也能开局 |
| P2 | 生命周期、异步取消、防重复提交、版本和文案一致性 | 后台资源消耗、操作竞态、信任感下降 |
| UI-A | 对比度、字号、触控目标、TalkBack 语义、窄屏和大字体 | 看不清、点不准、无法顺畅操作 |
| UI-B | 信息架构、角色与规则表达、结果反馈、统一图标 | 学习成本高、界面显得像原型 |
| UI-C | 有节制的转场、关键事件动画、减弱动态效果和性能分级 | 提升质感，但不应先于正确性 |

---

## 2. 审查范围与验证证据

### 2.1 已完成的验证

| 项目 | 结果 | 说明 |
|---|---|---|
| Android 构建 | 通过 | 使用 JDK 21 执行 `:app:assembleDebug`，构建成功 |
| 引擎单元测试 | 50/50 通过 | 5 个测试类，0 失败、0 错误；实际使用 `--rerun-tasks` 重跑 |
| App 层自动化测试 | 未发现 | `app/src/test` 与 `app/src/androidTest` 未发现测试源码 |
| 独立运行探针 | 5 组关键缺陷、6 项结果复现 | 使用当前 `engine.jar` 在 JShell 中执行，不改动源码 |
| 真机 UI 走查 | 8 张有效截图 | 覆盖首页、配置、选座、身份牌、规则、设置 |
| 完整在线对局 | 未执行 | 正式开局会调用已配置的在线模型并产生费用，未擅自触发 |
| TalkBack/大字体/窄屏 | 未执行真机测试 | 以下相关结论来自截图与组件实现，不能视为完整无障碍合规认证 |

本机默认 `JAVA_HOME` 指向 Java 8，首次构建因此失败；本次临时切换 JDK 21 后成功。建议将项目要求的 Java 版本写入开发环境说明，避免其他开发者重复踩坑。

### 2.2 关键缺陷的动态复现结果

以下输出均来自当前代码构建出的引擎，不依赖旧审查报告：

| 探针 | 实际输出 | 正确行为 |
|---|---|---|
| 平民被投票死亡后查询猎枪资格 | `nonHunterCanShoot=true` | 非猎人必须返回 false |
| 女巫对 0 号非法目标使用解药 | `invalidSaveAccepted=true` | 拒绝操作且不消耗药品 |
| 非法解药后继续下毒 | `poisonAfterInvalidSaveTarget=1` | 不得形成同晚两瓶药 |
| 同一投票人重复提交两票 | `duplicateVotesCounted=2.0` | 一人最多计一票 |
| 守卫板在已解决的 PK 阶段调用推进 | `phaseAfterResolvedPKAdvance=WOLF_NIGHT` | 应进入 `GUARD_NIGHT`，不能跳过守卫 |
| 第二晚未守护，仍刀上一晚目标 | `guardedAliveAfterSecondNightWithoutGuardAction=true` | 没有本晚守护时不得继续产生守护效果 |

### 2.3 证据限制

- “动态复现”仅指上表中的引擎探针；未声称已在真机逐项复现所有 App 编排问题。
- “源码确定”表示调用链和分支可以从当前代码直接建立，但仍建议补自动化回归测试。
- 真机截图来自设备上已安装的 1.0.9 版本；源码构建也成功，二者版本号一致。
- 未主动读取或展示 API Key；设置截图中密钥由 App 自身的密码掩码隐藏。
- 未做完整 WCAG 或 Android 无障碍合规认证，对比度计算只覆盖明确列出的颜色组合。

---

## 3. P0：必须优先修复的游戏与功能逻辑

### P0-1 守卫连守会抛异常，“不守护”还错误复用了女巫入口

**类型：源码确定；旧守护目标跨夜生效已动态复现。**

证据：

- 守卫弹窗展示全部存活玩家，没有排除或禁用上一晚目标：[GameBoardScreen.kt:475-483](../app/src/main/java/com/werewolf/app/ui/screens/game/GameBoardScreen.kt#L475-L483)。
- 真人守护没有合法性预检和异常处理：[GameViewModel.kt:1683-1694](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1683-L1694)。
- 引擎对连守直接抛出 `IllegalArgumentException`：[NightActionHandler.java:53-65](../engine/src/main/java/com/werewolf/engine/core/NightActionHandler.java#L53-L65)。
- 通用夜间弹窗的跳过统一调用 `onHumanWitchSkip()`：[GameScreen.kt:80-92](../app/src/main/java/com/werewolf/app/ui/screens/game/GameScreen.kt#L80-L92)。
- 女巫跳过只推进阶段，不调用 `guardProtect(0)`：[GameViewModel.kt:1748-1757](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1748-L1757)。
- 夜间结算把 `guardLastTarget` 同时当作上一晚和本晚目标：[RuleEngine.java:232-256](../engine/src/main/java/com/werewolf/engine/core/RuleEngine.java#L232-L256)。

影响：

1. 第二晚再次选择同一目标可能抛出未处理异常并中断操作协程，存在崩溃路径。
2. 第二晚选择“不守护”后，旧目标仍可继续生效。
3. 第二晚空守、第三晚再守原目标时，按规则应允许，当前却可能仍被判为连守。
4. 守卫跳过时，消息错误显示为“女巫跳过”。

建议：

- 分离 `guardCurrentTarget` 与 `guardPreviousTarget`，每夜结算后只滚动一次历史目标。
- 增加独立的 `onHumanGuardSkip()`，空守必须走守卫自己的行动和录制逻辑。
- UI 禁用上一晚目标并说明原因；ViewModel 再次校验，非法输入保持当前面板，不得推进。
- 增加“守 A → 空守 → 再守 A”和“第二晚未行动直接结算”的跨夜测试。

### P0-2 胜负在猎枪、狼王、遗言和警徽之前提前生效

**类型：源码确定，可产生错误胜方或跳过合法技能。**

证据：

- 夜晚和投票结算在返回前就写入 winner 和 `GAME_OVER`：[GameEngine.java:163-175](../engine/src/main/java/com/werewolf/engine/GameEngine.java#L163-L175)、[GameEngine.java:227-235](../engine/src/main/java/com/werewolf/engine/GameEngine.java#L227-L235)。
- 天亮后一旦 `isGameOver`，App 直接结算，不再处理猎人：[GameViewModel.kt:655-695](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L655-L695)。
- 投票后的猎人和狼王处理也被 `!isGameOver` 阻断：[GameViewModel.kt:1173-1179](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1173-L1179)、[GameViewModel.kt:1328-1337](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1328-L1337)。

典型场景：最后一名存活神职是猎人，夜晚被狼刀。引擎立即判定狼人屠神胜利，App 直接进入结算，猎人失去合法开枪机会，也无法通过击毙最后一只狼改变结果。

建议：

- 将一次死亡结算建模为统一事务：原始死亡 → 新死亡入队 → 遗言/猎枪/狼王/警徽 → 连锁死亡继续入队 → 最终胜负。
- `resolveNight()` 和 `handleVotes()` 不应把“中间状态胜负”当作可跳过死亡技能的终局信号。
- 胜负只在死亡队列为空后计算一次；终局遗言可以保留，但不得再增加轮次或进入下一夜。

### P0-3 存档缺少 App 续流状态，读档可能丢技能、重复投票和重复发言

**类型：源码确定。**

当前存档保存了引擎字段，但没有保存 `pendingVoteOutPlayer`、待投 AI 票、当前发言游标、发言顺序、消息列表、当前操作类型等：[GameSaveManager.kt:31-84](../app/src/main/java/com/werewolf/app/viewmodel/GameSaveManager.kt#L31-L84)。读档时这些续流状态反而被清空：[GameViewModel.kt:354-367](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L354-L367)。

高风险场景：

- 真人猎人或狼王被投票出局，在技能弹窗处杀进程；读档后可能跳过技能并重新执行投票。
- 普通投票提示处重进，旧 AI 票已经写入回放，新 AI 票又会生成并再次写入。
- 白天或 PK 发言提示处重进，此前 AI 发言可能重新生成，发言顺序和上下文丢失。
- `pkTied` 位于状态机而非可序列化状态，读档后默认 false，进一步放大 PK 跳转错误。

建议：

- 最优方案是把 App 编排也改成显式、可序列化状态机，而不是依赖多个内存布尔值和临时变量。
- 若短期无法重构，只在完整、可恢复的事务边界自动存档，并禁止在等待真人技能或半批投票时保存。
- 回放事件增加 `gameId + phaseSequence + eventSequence` 幂等键，恢复后不得重复插入。
- 建立“每个真人等待点分别存档、杀进程、恢复”的矩阵测试。

### P0-4 首夜多人遗言可能卡死，也可能漏掉后续死者

**类型：源码确定。**

- ViewModel 按座位顺序处理死者，遇到真人立即返回：[GameViewModel.kt:728-763](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L728-L763)。
- 真人提交遗言后直接推进，没有继续处理其后的死者：[GameViewModel.kt:802-817](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L802-L817)。
- Overlay 永远展示 `deadThisRound.firstOrNull()`，而非当前遗言玩家：[GameBoardScreen.kt:401-419](../app/src/main/java/com/werewolf/app/ui/screens/game/GameBoardScreen.kt#L401-L419)。

当狼刀和毒药造成双死时：

- 若真人不是首位死者，Overlay 显示首位 AI，但 ViewModel 等待真人输入；全屏遮挡可能使流程无法继续。
- 若真人是首位死者，提交后直接进入下一阶段，后续 AI 死者没有遗言。

建议：维护 `deathQueue` 和 `currentDeathIndex`，每个死者依次完成遗言、技能和警徽；Overlay 只读取当前死者，真人提交后继续下一位。

### P0-5 PK 的投票约束、状态恢复和阶段推进不一致

**类型：部分动态复现，部分源码确定。**

1. AI 在 PK 中仍调用普通 `decideVote()`，没有候选列表约束：[GameViewModel.kt:1514-1542](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1514-L1542)。返回非候选目标时会被引擎静默忽略，可能形成“无有效票”。
2. `handlePKVotes()` 在非平票时将 `pkTied=false`，而 `advancePhase()` 会先跳过一次再推进一次：[GameEngine.java:276-279](../engine/src/main/java/com/werewolf/engine/GameEngine.java#L276-L279)、[GameStateMachine.java:211-236](../engine/src/main/java/com/werewolf/engine/core/GameStateMachine.java#L211-L236)。守卫板动态复现结果为跳过守卫进入 `WOLF_NIGHT`。
3. `pkTied` 未纳入存档，PK 中恢复后再次平票也可能触发同样的双推进。
4. 普通投票和 PK 收集投票者时没有统一排除已翻牌白痴，导致无效 UI、无效 AI 调用和错误回放。

建议：

- PK 使用独立决策接口，显式传入候选列表和“只能候选或弃权”的约束，App 对返回值再次校验。
- 重构 `advancePhase()`，每次调用只能完成一种语义：处理当前阶段并推进一次，或单纯跳过未执行阶段，不能隐式双推进。
- 将 PK 状态完整纳入可序列化状态。
- 投票者统一使用 `canVote()`，PK 候选人不得参与 PK 投票。

### P0-6 女巫非法操作被吞掉，引擎还接受非法救药目标

**类型：非法解药和同晚下毒已动态复现；App 推进问题为源码确定。**

- 面板没有完整展示药品剩余量和首夜自救限制：[WitchPanel.kt:118-140](../app/src/main/java/com/werewolf/app/ui/screens/game/WitchPanel.kt#L118-L140)。
- 救人失败后仍清除等待并推进：[GameViewModel.kt:1712-1727](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1712-L1727)。
- 毒人异常被捕获后也仍推进：[GameViewModel.kt:1730-1745](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1730-L1745)。
- `processWitchSave()` 不验证目标是否为当夜合法狼刀目标：[NightActionHandler.java:106-125](../engine/src/main/java/com/werewolf/engine/core/NightActionHandler.java#L106-L125)。

建议：

- 解药只能作用于当夜合法狼刀目标；非法、未知、死亡或 0/负数目标必须拒绝且不消耗药品。
- 每晚只能使用一瓶药的状态判断不能依赖 `witchSaveTarget > 0`。
- UI 提前禁用非法选项；引擎拒绝后保持女巫输入，不得进入天亮。

---

## 4. P1：重要规则、功能和数据一致性问题

### 4.1 计票和角色技能缺少引擎边界校验

- `canHunterShoot()` 没有检查角色必须为猎人：[RuleEngine.java:118-141](../engine/src/main/java/com/werewolf/engine/core/RuleEngine.java#L118-L141)。动态探针已证明平民可获得开枪资格。
- `canIdiotReveal()` 也没有检查角色：[RuleEngine.java:151-160](../engine/src/main/java/com/werewolf/engine/core/RuleEngine.java#L151-L160)。虽然正常投票外层有角色判断，公共入口仍不完整。
- 普通投票和 PK 没有拒绝死亡投票人、未知投票人和重复投票：[VoteSystem.java:56-105](../engine/src/main/java/com/werewolf/engine/core/VoteSystem.java#L56-L105)。动态探针已证明重复票可计为 2 票。
- `requiresHumanAction()` 对死者提前返回 false，使后面的遗言分支不可达；PK 投票资格也与“非候选人投票”的设计不一致：[GameStateMachine.java:144-178](../engine/src/main/java/com/werewolf/engine/core/GameStateMachine.java#L144-L178)。

建议：引擎作为最终防线，统一校验执行者角色、存活状态、目标合法性、每轮投票唯一性和操作所属阶段，不能只依赖 UI 自觉。

### 4.2 狼王规则超出当前设计，警徽可复活且连锁死亡处理不完整

- 设计写的是狼王“被投票出局时”可带人，但引擎对所有非毒死亡开放：[RuleEngine.java:169-177](../engine/src/main/java/com/werewolf/engine/core/RuleEngine.java#L169-L177)。
- `clearPoliceChief()` 后又能通过 `setPoliceChief()` 或 `transferPoliceBadge()` 把撕毁状态改回 false：[GameEngine.java:371-407](../engine/src/main/java/com/werewolf/engine/GameEngine.java#L371-L407)。
- 警徽操作不验证发起人是否为已死亡的现任警长：[NightActionHandler.java:228-261](../engine/src/main/java/com/werewolf/engine/core/NightActionHandler.java#L228-L261)。
- `handleDeathChain()` 只继续处理猎人和狼王，不处理被连锁带走警长的警徽：[GameViewModel.kt:1245-1270](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1245-L1270)。

建议：先确认狼王规则，再统一文档、引擎和测试；警徽撕毁必须不可逆，全局只保留一个一致的警长状态，所有新增死亡都进入同一死亡队列。

### 4.3 警长竞选是简化流程，未达到设计需求

当前实现存在以下差距：[GameViewModel.kt:828-1000](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L828-L1000)。

- AI 是否参选为固定 40% 随机，不是按人设和角色由 LLM 决策。
- 真人被强制参选，且没有真人竞选宣言输入。
- 竞选平票直接无人当选，没有 PK 宣言和第二轮投票。
- AI 选举投票也是随机，缺少策略与记录。
- 警长指定发言起始位置只在当选时使用一次，后续白天仍随机：[GameViewModel.kt:1021-1033](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1021-L1033)。

建议：把竞选也纳入正式状态机，至少包含参选选择、宣言、投票、PK、当选、撕毁/移交和每个白天的发言顺序特权。

### 4.4 回放事件类型、弃权和终局轮次不可信

- `recordVote()` 永远写入 `voteType="normal"`：[GameRecorder.kt:62-71](../app/src/main/java/com/werewolf/app/viewmodel/GameRecorder.kt#L62-L71)。
- 真人弃权传 `-1`，回放把所有非空目标显示为玩家编号，因此可能出现“-> -1号”：[ReplayScreen.kt:268-279](../app/src/main/java/com/werewolf/app/ui/screens/ReplayScreen.kt#L268-L279)。
- 警长选举没有录制投票，AI 遗言没有调用 `recordSpeech()`。
- 录制使用独立作用域逐条异步写入，`stopRecording()` 不等待队列落库：[GameRecorder.kt:22-77](../app/src/main/java/com/werewolf/app/viewmodel/GameRecorder.kt#L22-L77)。
- 终局投票遗言后仍可能轮次加一，再写入结算页和统计：[GameViewModel.kt:1627-1658](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L1627-L1658)。

建议：使用统一事件模型记录阶段、序号、投票类型、实际权重和弃权；结算前 `flush()`，并明确“实际完成轮次”而非“准备进入的下一夜”。

### 4.5 开局准入和设置测试状态不符合要求

- 首页和配置页直接进入游戏，没有调用 LLM/TTS 就绪准入：[MainActivity.kt:50-84](../app/src/main/java/com/werewolf/app/ui/MainActivity.kt#L50-L84)。
- 修改 Key、模型或 URL 不会使旧测试通过状态失效：[SettingsViewModel.kt:74-111](../app/src/main/java/com/werewolf/app/ui/SettingsViewModel.kt#L74-L111)。
- 测试途中修改配置，旧请求成功后可能给新配置写回通过状态：[SettingsViewModel.kt:206-229](../app/src/main/java/com/werewolf/app/ui/SettingsViewModel.kt#L206-L229)。
- 设置保存是异步 fire-and-forget，UI 立即返回，存在写入被取消的竞态：[SettingsViewModel.kt:169-184](../app/src/main/java/com/werewolf/app/ui/SettingsViewModel.kt#L169-L184)。

建议：测试通过状态绑定配置快照哈希；任何连接字段变化立即失效；保存成功后再导航；开始游戏和观战统一检查“LLM 已通过，且配置了 TTS 时 TTS 也已通过”。

### 4.6 已明确存在的需求缺口

| 需求 | 当前实际表现 | 证据 |
|---|---|---|
| 狼人集体讨论、独立推荐和多数决 | 随机选一只 AI 狼决策；真人狼直接单独刀人 | [GameViewModel.kt:421-457](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L421-L457) |
| 真人语音输入 | 只有文字输入框和发送按钮 | [GameInputArea.kt:118-157](../app/src/main/java/com/werewolf/app/ui/screens/game/GameInputArea.kt#L118-L157) |
| 观战全局倍速 | 主要只修改 TTS 速度，未配置 TTS 时对流程节奏无效 | [GameViewModel.kt:2184-2190](../app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt#L2184-L2190) |
| 角色规则完整说明 | 角色指南缺少狼王，基础规则缺少警徽、完整 PK 和药剂限制 | [RoleGuideScreen.kt:51-79](../app/src/main/java/com/werewolf/app/ui/screens/RoleGuideScreen.kt#L51-L79) |

这些应标为“未实现/简化实现”，不要在商店说明或界面中当作已完整支持的能力宣传。

---

## 5. 需要产品先统一的规则与文档冲突

以下不能简单由代码或测试单方面决定：

| 规则点 | 当前文档 | 当前实现 | 必须做的决策 |
|---|---|---|---|
| 同守同救 | 设计文字写守中则无人死亡 | 代码和测试采用同守同救死亡 | 明确采用哪一种，再同步三方 |
| 狼王带人 | 被投票出局时可带人 | 几乎所有非毒死亡都可带人 | 是否扩展为被射杀、自刀等也可带人 |
| 后续夜晚遗言 | 通用死亡流程含遗言 | 状态机只保留首夜和投票出局遗言 | 明确只有首夜/投票，还是所有夜间死亡 |
| 警长竞选时序 | 不同章节存在首夜前与首日后两种描述 | 当前在首夜后的白天进行 | 统一唯一流程图和状态机 |
| 平民命名 | 设计主要使用“平民” | UI 使用“村民” | 统一术语，避免统计和规则混用 |
| AI 服务商与版本 | 设计仍写固定 GLM 方案 | 当前支持阿里云、小米和自定义提供商 | 更新需求和能力说明 |

另外，App `versionName` 为 1.0.9，启动页显示 `v2.0.0 · 2026`，设计文档为 v1.2.2：[app/build.gradle.kts:16-17](../app/build.gradle.kts#L16-L17)、[SplashScreen.kt:159-162](../app/src/main/java/com/werewolf/app/ui/screens/SplashScreen.kt#L159-L162)。建议由同一个构建配置注入版本号，启动页不要手写。

---

## 6. 真机 UI 走查

### 步骤 1：首页

**健康度：主入口清晰，但次要操作可读性不足，需要优先修复。**

![首页](audit-screenshots/01-home.png)

优点：

- “开始游戏”是唯一高强调按钮，主任务明确。
- 继续游戏、观战、规则、设置、战绩和人设均有入口。
- 深色夜空与紫色品牌色已经形成基本识别度。

问题：

- 首页使用自定义深色背景，但主题仍由 `isNightMode=false` 驱动浅色方案：[MainActivity.kt:35-36](../app/src/main/java/com/werewolf/app/ui/MainActivity.kt#L35-L36)。次要按钮沿用浅色主题的 primary 紫色，实测 `#7C3AED` 对 `#0D1B2A` 的对比度约为 **3.05:1**，低于普通文字 4.5:1 的参考目标。
- 次要按钮在截图中看起来像“禁用”，会削弱可点击感。
- 狼头、游戏手柄、眼睛、书本、齿轮等 emoji 的风格、粗细和平台渲染不统一，难以形成稳定品牌质感。
- 首屏主要按钮纵向堆叠较多，战绩和人设又被压缩成双列，信息架构不够一致。

建议：先修复深色表面的内容色，再重排为“主游戏操作”和“辅助功能”两组；使用统一的 Material Icon 或正式品牌插画，不以 emoji 承担核心图标系统。

### 步骤 2：板型与角色配置

**健康度：基本可用，但控件语义和规则反馈不准确。**

![板型与角色配置](audit-screenshots/02-game-config.png)

优点：

- 人数选择、角色配置和底部主按钮顺序自然。
- 当前板型有明确的边框和底色反馈。
- 12 人局守卫和白痴互斥，非法组合会禁用下一步。

问题：

- 预言家、女巫、猎人等固定角色仍显示为“可开关”的开关外观，用户容易误以为可以关闭。
- 守卫和白痴是二选一，使用两个独立开关不如单选语义清晰。
- 默认选中 12 人局，但没有在人数区域直接展示狼、神、民构成，用户要依靠先验知识理解板型。
- 固定角色和可选角色没有视觉分组。

建议：

- 固定角色显示锁形图标和“固定”，不要显示可交互开关。
- 12 人第四神改为“守卫板（含狼王）/白痴板”单选卡，并同步展示完整角色构成。
- 选择人数后，用一行摘要实时更新“4 狼、4 神、4 民；含警长竞选”。

### 步骤 3：选择座位

**健康度：选中反馈明确，文案可进一步减少误解。**

![未选座位](audit-screenshots/03-seat-selection.png)

![已选座位](audit-screenshots/04-seat-selected.png)

优点：

- 未选时主按钮禁用，选中后出现明确的边框和底色。
- 12 个座位一屏可见，座位编号易扫描。

问题：

- 未选座位同时写“空位”和“AI”，语义矛盾；这里不是等待真人加入的空位，而是将由 AI 填充。
- 选中态主要依赖紫色和灰紫色块，缺少勾选图标，色觉差异用户不易识别。
- 选中卡片的缩放、阴影和边框叠加后显得厚重，视觉上像多层嵌套框。

建议：未选显示“AI 座位”，选中显示“你 · 1 号”加勾选图标；取消缩放大卡片，仅用边框、浅色底和勾选表达状态。

### 步骤 4：身份翻牌

**健康度：翻牌具有仪式感，但允许跳过身份查看，翻后文案没有更新。**

![身份牌背面](audit-screenshots/05-role-reveal-back.png)

![身份牌正面](audit-screenshots/06-role-revealed.png)

优点：

- 卡背、卡面和昼夜氛围一致，翻牌是适合该产品的关键仪式动作。
- 身份、阵营和技能说明集中展示，信息结构基本清楚。

问题：

- 尚未翻牌时“我知道了，天黑请闭眼”已经可以点击，用户可能完全没看身份就开局：[RoleRevealScreen.kt:199-210](../app/src/main/java/com/werewolf/app/ui/screens/RoleRevealScreen.kt#L199-L210)。
- 翻牌后顶部仍显示“点击卡牌查看你的身份”，没有更新为“牢记身份，点击可隐藏”等状态文案。
- 技能说明区域的文字换行和留白不够精致，长描述容易挤压。
- 缺少隐私提示和主动隐藏身份的明确引导。

建议：首次翻开前禁用主按钮；翻牌后更新标题，提供“再按一次隐藏”和“请确认周围无人看到”的短提示；技能区使用稳定的最小高度、合理行高和左右内边距。

### 步骤 5：游戏规则

**健康度：版面干净，但内容不足以支撑完整对局。**

![游戏规则](audit-screenshots/07-role-guide.png)

优点：

- 基础规则、角色介绍、策略技巧三个页签容易理解。
- 卡片间距和正文行距较舒适。

问题：

- 首屏只有三张规则卡，大量空间空白，却没有覆盖警长、狼王、警徽、完整 PK、遗言和女巫限制。
- 规则是静态通用文本，不会随用户准备选择的板型变化。
- 基础流程被压缩成一行长箭头，手机上阅读效率低。

建议：改为“流程总览 + 当前板型规则 + 角色详情 + 特殊情形”四层；流程使用纵向阶段列表，特殊规则用可展开卡片，确保规则说明与实际引擎一致。

### 步骤 6：AI 与语音设置

**健康度：专业配置较完整，但新手理解成本和状态信任问题较高。**

![设置](audit-screenshots/08-settings.png)

优点：

- API Key 使用密码掩码。
- 服务商预设、模型获取、自定义 URL 和连接测试均已提供。
- LLM 与可选 TTS 分区明确。

问题：

- “Token Plan”“LLM”“Model ID”等术语集中出现，没有面向新手的解释和配置完成状态。
- 高级 URL 与基础字段同级展示，页面很长，用户不容易判断哪些必填。
- 界面没有直接说明“当前配置已通过测试”绑定的是哪一组 Key、模型和 URL，这与前述逻辑缺陷叠加后风险更高。

建议：改为“推理模型”和“语音播报”两个状态卡，显示“未配置/待测试/已验证 + 模型名”；URL 和高级参数折叠；首次启动提供分步配置，完成后明确显示可开始游戏。

### 步骤 7：正式对局与结算

**健康度：本次未完成真机视觉验收，仅有源码审查结论。**

未截图原因：正式开局会调用设备中已配置的在线模型并可能产生费用，本次未擅自触发。局内布局、投票弹窗、遗言和结算页的以下建议来自当前 Compose 实现，仍需在测试 API 或离线假数据环境中复验。

源码中需要优先关注的问题：

- 两侧 54dp 玩家栏会压缩中央聊天宽度；在 320dp 窄屏或大字体下风险更高：[GameBoardScreen.kt:179-253](../app/src/main/java/com/werewolf/app/ui/screens/game/GameBoardScreen.kt#L179-L253)。
- 聊天正文只有 12sp，发送者 10sp，时间 9sp，系统消息还叠加透明度：[ChatMessage.kt:101-167](../app/src/main/java/com/werewolf/app/ui/components/ChatMessage.kt#L101-L167)。
- 音量入口只是 15sp 文本图标，没有 48dp 触控区域：[PhaseHeader.kt:73-95](../app/src/main/java/com/werewolf/app/ui/components/PhaseHeader.kt#L73-L95)。
- 结算页无论真人输赢都显示奖杯和彩带，观战也同样处理，结果反馈不准确：[GameOverScreen.kt:67-97](../app/src/main/java/com/werewolf/app/ui/screens/game/GameOverScreen.kt#L67-L97)。

---

## 7. UI 视觉与交互改版建议

### 7.1 推荐方向：“月影议会”，保留现有日夜双色体系

不需要推翻当前紫色品牌，而应减少随意感并建立统一秩序：

- **夜晚**：深蓝黑作为主背景，紫色只用于当前行动和关键身份，不大面积使用高饱和渐变。
- **白天**：暖白和浅金替代刺眼的亮蓝黄渐变，正文仍使用深色高对比文字。
- **角色色**：用于头像边线、阵营标签和小面积状态，不用于整屏铺色。
- **图标**：核心操作统一使用 Material Icons；角色形象使用同一套正式插画或统一风格头像，避免系统 emoji 跨平台变化。
- **卡片**：以 16dp 为主要圆角，12dp 用于小控件；减少多层阴影、发光和嵌套边框。
- **字体**：中文正文建议 15–16sp，辅助文字不低于 12–13sp；发言正文不应只有 12sp。

### 7.2 首页：以“继续/开始”为中心，而不是菜单清单

推荐结构：

1. 品牌区缩小到首屏上部约三分之一，保留狼头标识和一句产品定位。
2. 有存档时，主卡展示“继续第 N 天 · 12 人守卫板 · 上次保存时间”，点击继续。
3. “开始新游戏”作为次主按钮；若会覆盖现有存档，必须二次确认。
4. 观战与开局同级或次一级，规则、战绩、人设、设置组成四个辅助入口。
5. 首页每次恢复可见时刷新存档状态，避免继续按钮残留或缺失。

### 7.3 配置与选座：把规则决策变成可理解的选项

- 人数卡直接附角色构成，不只显示数字。
- 固定角色与可选角色分区；互斥项使用单选，不使用开关。
- 座位卡突出“你”和“AI”，避免“空位”。
- 主按钮写成明确的下一步，如“查看身份”，并在底部显示当前选择摘要。
- 底部操作区增加 `navigationBarsPadding()`，键盘出现时相关输入区使用 `imePadding()`。

### 7.4 对局 HUD：优先回答“现在发生什么、轮到我做什么”

建议顶部固定三层信息：

- 第一层：第 N 天/夜、当前阶段、剩余等待状态；
- 第二层：当前发言者或当前行动者，真人回合使用明确的高亮条；
- 第三层只在需要时出现：合法目标、药品剩余、是否可弃权等行动约束。

聊天区：

- 正文提高到 15–16sp，时间和系统消息不通过额外透明度进一步削弱。
- 当前发言者使用头像边线、姓名标签和“正在发言”文字，不只有光圈。
- 系统公告、公开投票、私密信息使用不同版式，私密信息必须明确“仅你可见/当前视角可见”。
- 玩家出局同时使用灰化、文字“出局”和图标，不能只靠骷髅或透明度。
- 窄屏改为顶部两排玩家摘要，宽屏才保留左右侧栏，避免中央聊天被挤压。

操作区：

- 所有真人输入统一有“当前阶段 + 操作令牌 + 防重复提交”。
- 确认按钮在未选目标时禁用，并说明还差哪一步。
- 非法操作保留输入面板和错误原因，不能静默推进。
- 音量、跳过、倍速等图标按钮均提供至少 48dp 的触控目标和内容描述。

### 7.5 规则、设置与结算：按任务组织内容

规则：

- 提供“当前板型规则”，自动展示实际配置。
- 补齐狼王、警徽、PK、白痴、遗言和药剂限制。
- 规则说明必须和引擎测试来自同一份规则定义，避免文档再次分叉。

设置：

- 首次使用采用分步配置，日常设置只显示状态卡和修改入口。
- 高级 URL、模型 ID 手输和自定义提供商折叠到“高级”。
- 连接测试成功后显示配置摘要和验证时间；修改任一字段立即变为“待重新验证”。

结算：

- 真人胜利、真人失败和观战结果使用不同视觉，不要始终奖杯加彩带。
- 首屏展示胜方、你的阵营、实际轮次和关键转折。
- 主行动建议为“查看复盘”，次行动为“再来一局”，返回菜单保持第三优先级。

---

## 8. App 动画效果与设计建议

### 8.1 当前动效的主要问题

- 多个页面使用无限循环动画，但缺少统一目的和性能预算。
- 每个玩家头像都创建无限 Transition 和多个动画值，即使不在发言：[PlayerAvatar.kt:68-87](../app/src/main/java/com/werewolf/app/ui/components/PlayerAvatar.kt#L68-L87)。
- 首页同时运行标题浮动、渐变旋转、粒子和狼头缩放：[HomeScreen.kt:75-155](../app/src/main/java/com/werewolf/app/ui/screens/HomeScreen.kt#L75-L155)。
- 结算奖杯永久缩放，彩带对失败和观战也播放：[GameOverScreen.kt:67-97](../app/src/main/java/com/werewolf/app/ui/screens/game/GameOverScreen.kt#L67-L97)。
- 没有“减少动态效果”设置，也未看到按生命周期停止环境动画的统一策略。
- 部分 Overlay 的继续按钮回调为空，控件看似可操作却没有实际作用，例如 [GameBoardScreen.kt:394-419](../app/src/main/java/com/werewolf/app/ui/screens/game/GameBoardScreen.kt#L394-L419)。

### 8.2 动效原则：关键事件有仪式感，常规操作保持安静

| 场景 | 推荐动画 | 建议时长 | 不建议 |
|---|---|---:|---|
| 页面进入/返回 | 透明度加 12–16dp 位移，共享顶部栏 | 180–240ms | 每个元素都缩放、弹跳 |
| 人数/座位选中 | 边框、勾选和底色过渡，可配轻触觉反馈 | 120–180ms | 整张卡明显放大 |
| 身份翻牌 | 保留 3D 翻转，在 90 度切换卡面并给一次轻反馈 | 450–600ms | 无限粒子、重复强制翻牌 |
| 昼夜切换 | 背景色、月亮/太阳和阶段标题交叉淡化 | 600–900ms | 长时间阻断操作的全屏演出 |
| 正在发言 | 仅当前头像一圈低幅呼吸，姓名同步高亮 | 1000–1400ms 循环 | 12 个头像都运行动画状态 |
| 投票选择 | 勾选出现和边线过渡，结果公布时票数短滚动 | 150–450ms | 每次点击都粒子和强震动 |
| 死亡与遗言 | 灰化、淡出和当前死者切换，保持克制 | 250–400ms | 骷髅弹跳、夸张闪烁 |
| 胜利结算 | 标题入场后播放一次少量彩带 | 800–1200ms | 永久奖杯呼吸、失败也庆祝 |
| AI 等待 | 当前玩家“思考中”与阶段状态，支持跳过等待策略 | 按实际状态 | 无限假进度条 |

### 8.3 建议建立 Motion Token

- 即时反馈：80–120ms。
- 微交互：160–200ms。
- 普通转场：240–320ms。
- 身份和阶段场景：450–600ms。
- 只允许少数仪式动画达到 800–1000ms，并且可跳过。
- 进入使用减速曲线，退出使用加速曲线；不要用线性曲线处理所有漂浮和界面转场。

### 8.4 性能与减弱动态效果

- 每屏最多保留一个低强度环境循环动画；关键事件动画优先于环境动画。
- 只为当前发言者创建呼吸动画，其他头像不运行无限 Transition。
- 页面不可见时暂停粒子、渐变和背景绘制；后台音频是否继续必须单独明确，不要与动画混为一谈。
- 提供“减少动态效果”和“低性能模式”：关闭粒子、旋转背景和 3D 翻转，仅保留 100–150ms 淡入淡出。
- 彩带数量按设备能力分级，不要固定所有结果都创建 100 个粒子。
- 使用 Android 帧耗时和实际目标机验证，不以“代码中有动画”代替流畅度验收。

---

## 9. 可用性与无障碍专项建议

### 9.1 已明确的风险

| 项目 | 当前实现 | 建议 |
|---|---|---|
| 首页次要按钮 | 紫色对深色背景约 3.05:1 | 普通文字至少按 4.5:1 目标调整 |
| 浅色辅助文字 | `#6B7280` 对 `#F5F0FF` 约 4.33:1 | 小字稍微加深，不再叠加透明度 |
| 自定义开关 | 轨道只有 44×24dp，点击区仅限小轨道 | 整行至少 48dp 高，可点击并带 `Role.Switch` |
| 音量图标 | 15sp 文本图标直接 clickable | 使用 48dp IconButton 和内容描述 |
| 发言与系统文字 | 9–12sp，部分再叠加 alpha | 正文 15–16sp，辅助信息至少 12–13sp |
| 选中/出局状态 | 主要依赖颜色和透明度 | 增加勾选、文字和图形差异 |
| 自定义玩家卡 | 缺少完整 TalkBack 状态描述 | 读出编号、姓名、存活、当前发言和可操作状态 |

相关实现：[ToggleSwitch.kt:59-89](../app/src/main/java/com/werewolf/app/ui/components/ToggleSwitch.kt#L59-L89)、[PlayerAvatar.kt:106-187](../app/src/main/java/com/werewolf/app/ui/components/PlayerAvatar.kt#L106-L187)。

### 9.2 TalkBack 和系统反馈

- 玩家按钮示例：“3 号，小狐狸，存活，可选择，双击投票”；不要只读 emoji。
- 开关读出角色名、固定/可选、当前状态和互斥原因。
- 阶段变化、死亡公告和真人回合可以使用适当的 live region，但不要因每条聊天和时间刷新反复打断。
- 私密信息必须读出可见范围，避免观战或狼人视角用户误解信息公开程度。
- 所有图标按钮提供 `contentDescription`，装饰性粒子、月亮和背景从语义树中排除。

### 9.3 必测显示组合

- 320dp、360dp、400dp 宽度；
- 6、9、12 人局，尤其是 12 人聊天和投票弹窗；
- 系统字体 1.0、1.3、最大档；
- 中文长姓名、长角色说明、长 AI 发言；
- 键盘弹出、底部手势导航、状态栏和刘海区域；
- 减少动态效果开启、TalkBack 开启、仅触摸和仅键盘/方向键场景。

---

## 10. 推荐实施顺序

### 阶段一：先让规则成为单一事实来源

1. 建立统一死亡队列和终局判定边界。
2. 修复守卫当前/历史目标、独立空守、女巫非法输入。
3. 修复 PK 单次推进、候选人约束和投票者资格。
4. 补齐引擎角色、目标、投票唯一性校验。
5. 统一第 5 节列出的规则冲突，并同步设计文档、代码和测试。

完成标准：正常路径和异常路径都由引擎拒绝/接受规则决定，UI 不再自行猜测。

### 阶段二：让流程可恢复、事件可追踪

1. 将 App 编排纳入可序列化状态机。
2. 为每个真人等待点定义稳定存档边界。
3. 回放事件增加阶段序号和幂等键，结算前等待落库。
4. 修复终局轮次、弃权、PK、选举和遗言记录。
5. 绑定配置快照与测试状态，开局前执行统一准入。

完成标准：任意等待点杀进程恢复后，阶段、技能、票、发言和回放均只执行一次。

### 阶段三：先修可用性，再做视觉升级

1. 修复首页和局内对比度、字号、触控目标与 TalkBack。
2. 调整配置、选座、身份牌和局内 HUD 的信息层级。
3. 补齐规则、设置状态和结果反馈。
4. 最后再统一插画、图标、转场和关键事件动效。

完成标准：主流程看得清、点得准、错误可恢复，动效不会妨碍阅读和操作。

---

## 11. 回归测试与验收清单

### 11.1 规则引擎必补测试

- 非猎人开枪、非白痴翻牌、死亡执行者、死亡/未知目标；
- 女巫对 0、负数、未知、死亡和非狼刀目标用药；
- 先毒后救、先救后毒、非法救药后再毒；
- 守卫跨晚换守、空守后再守、未行动结算；
- 死亡投票人、未知投票人、重复投票、全部弃权；
- PK 非候选目标、候选人投票、翻牌白痴、唯一结果、再次平票；
- 每种板型的 PK 后首个夜间阶段；
- 最后神职猎人、最后狼王、连锁开枪改变胜负；
- 警徽撕毁后不可恢复，非现任警长不能操作警徽；
- 终局遗言后保持 `GAME_OVER`，轮次不增加。

### 11.2 App 集成必补测试

- 每个真人等待点的存档 → 杀进程 → 恢复；
- 首夜双死，真人分别位于死者列表第一位和第二位；
- 猎人/狼王连锁带走警长，包含遗言、警徽和最终胜负；
- PK 中 AI 返回非候选、再次平票、PK 中恢复；
- 真人双击确认、IME Send 与按钮同时触发、延迟旧回调；
- 修改 Key/模型/URL、测试途中修改配置、保存后立即返回；
- TTS 合成中跳过、LLM 请求中退出页面、按 Home 后的音频与流程策略；
- 结算后立即打开回放，验证事件完整、类型正确且没有重复。

### 11.3 UI 验收

- 首页、聊天、按钮和辅助文字通过约定的对比度检查；
- 所有核心触控目标至少 48dp；
- 未翻牌不能进入对局，非法操作不会静默推进；
- 12 人局在窄屏和大字体下仍能阅读并投票；
- TalkBack 能完成配置、翻牌、发言和投票；
- 开启减少动态效果后无无限环境动画和强制 3D 翻转；
- 失败、观战和胜利结算的视觉反馈各自一致；
- 后台无未经授权的环境动画，目标机连续转场无明显卡顿。

---

## 12. 最终判断

项目已经具备可演示的界面骨架和基础规则引擎，但目前最大的风险不是“动画不够炫”，而是**规则、流程续流和持久化分属不同状态来源**。这会造成测试全绿但真实对局仍可能错判、重复或卡死。

最有效的下一步是：以统一状态机和死亡事务为核心完成 P0 修复，同时补齐逐阶段恢复测试；随后按本报告的对比度、字号、触控目标和信息层级建议改造 UI，最后再增加有节制的视觉与动效 polish。
