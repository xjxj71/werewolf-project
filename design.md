# AI 狼人杀 App 设计方案

> 版本：v1.3.0
> 日期：2026-12-29
> 作者：小虾 🦐

---

## 1. 产品概述

### 1.1 定位

Android 端 AI 狼人杀单机游戏。纯单机游玩，仅 AI 推理需要联网调用大模型 API。

- **单人模式**：1 个真人 + N 个 AI 对战
- **观战模式**：全 AI 对局，玩家当上帝视角观战

### 1.2 核心卖点

- 6-12 人可配，经典板型全覆盖
- 12 种 AI 人设（支持自定义编辑），各有性格
- 语音 + 文字交互（TTS 语音播报 + 文字输入）
- 纯单机，无需注册账号
- LLM 通过智谱 GLM-4.7，TTS 通过小米 MiMo mimo-v2-tts，用户自带 API Key
- LLM/TTS 分开测试，准入检查确保可用再开始

### 1.3 约束

- **纯单机**：无联网对战、无排行榜、无账号系统
- **唯一联网点**：调用大模型 API（智谱 GLM-4.7）和 TTS API（小米 MiMo mimo-v2-tts）
- 用户在设置中自行配置 API Key（LLM 和 TTS 各一个）
- **前置条件**：LLM 必须测试通过才能开始游戏；TTS 填了 Key 也必须测试通过
- 所有数据存储在本地 Room 数据库（配置/战绩/回放）
- 人设编辑存储在 SharedPreferences

---

## 2. 游戏规则

### 2.1 板型配置

| 板型 | 总人数 | 狼人 | 神职 | 平民 | 神职构成 |
|---|---|---|---|---|---|
| 6 人局 | 6 | 2 | 2 | 2 | 预言家、女巫 |
| 9 人局 | 9 | 3 | 3 | 3 | 预言家、女巫、猎人 |
| 10 人局 | 10 | 3 | 3 | 4 | 预言家、女巫、猎人 |
| 12 人局 | 12 | 4 | 4 | 4 | 预言家、女巫、猎人 + 守卫/白痴（二选一） |

> 10 人局固定 3 神，不引入守卫/白痴。
> 12 人局第 4 个神职位守卫与白痴二选一，互斥。
> 可在创建游戏时选择板型。

### 2.2 角色技能

| 角色 | 阵营 | 技能 | 备注 |
|---|---|---|---|
| 狼人 | 狼 | 夜间集体刀杀一人；白天伪装好人 | 狼人之间可夜间私聊 |
| 狼王 | 狼 | 死亡时可带走一名玩家；被女巫毒杀或白天自爆时不可带人 | 仅 12 人局选守卫时出现（3小狼+1狼王）；被投票、夜晚自刀未被救或被猎人射杀均可带人 |
| 预言家 | 神 | 每晚查验一人身份（狼/好人） | 查验结果仅自己可见 |
| 女巫 | 神 | 一瓶解药 + 一瓶毒药（各限一次） | 每晚仅能使用一瓶药；能看见被刀目标（含自己）；12 人局首夜不可自救 |
| 猎人 | 神 | 死亡时可开枪带走一人 | 被投票出局可开枪、被狼刀可开枪、被毒杀不可开枪 |
| 守卫 | 神 | 每晚守护一人免受狼刀 | 不可连续两晚守同一人；守中狼刀目标且女巫未救时无人死亡；同守同救时目标死亡；仅 12 人局可选；与白痴互斥 |
| 白痴 | 神 | 被投票出局后可亮明身份免死 | 失去投票权，亮身份后仍算存活；仅 12 人局可选；与守卫互斥 |
| 平民 | 好人 | 无技能，靠推理投票 | — |
| 警长 | 附加身份 | 12人局特有，通过竞选获得 | 详见 2.6 警徽机制 |

### 2.3 游戏流程

```
┌─────────────┐
│  游戏开始     │
│  选择板型     │
│  分配角色     │
│  分配 AI 人设  │
└──────┬──────┘
       ▼
┌─────────────────────────────────────┐
│  首夜（固定顺序）                      │
│  ① 守卫守护（12人局）                │
│  ② 狼人刀人（同时讨论）               │
│  ③ 预言家查验                        │
│  ④ 女巫行动（救人/毒人/跳过）         │
│     每晚仅用一瓶药；12人局首夜不可自救 │
│     能看到被刀目标（含自己）           │
└──────┬──────────────────────────────┘
       ▼
┌─────────────┐
│  天亮公告     │ ← 公布死亡结果
└──────┬──────┘
       ▼
┌─────────────┐
│  遗言阶段     │ ← 首夜出局者发表遗言
└──────┬──────┘
       ▼
┌─────────────────────────────────────┐
│  首日：警长竞选（仅 12 人局）         │
│  所有存活玩家竞选发言 → 全员投票      │
│  得票最多者当选警长                   │
│  平票则 PK 发言再投，仍平票则无人当选  │
└──────┬──────────────────────────────┘
       ▼
┌─────────────────────────────────────┐
│  自由发言                             │
│  每人轮流发言（语音 + 文字同步）       │
│  真人玩家：按住说话 / 打字            │
│  AI 玩家：自动生成语音 + 文字         │
└──────┬──────────────────────────────┘
       ▼
┌─────────────────────────────────────┐
│  投票阶段                             │
│  公开投票 → 票数统计                  │
│                                      │
│  ┌─ 最高票唯一 → 出局                 │
│  └─ 平票 → PK 流程                   │
│      ├─ 平票玩家 PK 发言              │
│      └─ 其他玩家再次投票              │
│          ├─ 最高票唯一 → 出局         │
│          └─ 仍平票 → 无人出局         │
└──────┬──────────────────────────────┘
       ▼
┌─────────────┐
│  遗言阶段     │ ← 被投票出局者遗言
└──────┬──────┘
       ▼
┌─────────────┐
│  警长死亡处理 │ ← 警长出局时可移交警徽
│ （12人局）   │   或撕毁警徽
└──────┬──────┘
       ▼
┌─────────────┐
│  结果判断     │
│  → 胜负？    │ → 是 → 结束
│  → 继续？    │ → 否 → 回到夜晚
└─────────────┘
```

### 2.4 投票与 PK 规则

**普通投票：**
- 每人一票，可投任意存活玩家或弃权
- 票数最高者出局
- 警长投票计 1.5 票（12 人局）

**PK 机制（平票处理）：**
- 出现最高票并列时触发 PK
- 平票玩家各进行一轮 PK 发言（顺序随机）
- 其他存活玩家对 PK 玩家再次投票（只能投 PK 玩家之一或弃权）
- PK 轮票数最高者出局
- PK 轮仍平票 → 本轮白天无人出局

### 2.5 胜负条件

- **好人阵营胜利**：所有狼人出局
- **狼人阵营胜利**：所有平民出局（屠民）或所有神职出局（屠神），满足其一即可
- **超时**（可选，如 20 轮）：好人阵营获胜

### 2.6 警徽机制（仅 12 人局）

警长是 12 人局特有的附加身份，不属于角色牌，通过首日竞选获得。

**竞选规则：**
- 首日天亮后、正式发言前，所有存活玩家可参与警长竞选
- AI 玩家由 LLM 根据人设性格 + 当局角色身份决定是否竞选
- 竞选者各发表一段竞选宣言
- 全体存活玩家投票（含未竞选者）
- 得票最多者当选警长
- 平票则 PK 发言再投，仍平票则本局无警长

**警长特权：**
- 投票时计 1.5 票
- 白天发言时**手动指定发言顺序**（真人警长手选；AI 警长由 LLM 根据局势指定）

**警长死亡处理：**
- 警长出局时（无论被刀、被票、被毒）必须处理警徽：
  - **移交警徽**：选择一名存活玩家继承警长身份
  - **撕毁警徽**：本局不再有警长
- 警长被毒杀时仍可移交警徽（被毒不可开枪的猎人不同）
- 白痴被投票亮身份免死时，不触发警徽处理（白痴仍算存活）

**无警长的情况：**
- 竞选平票无人当选
- 警长撕毁警徽
- 此后投票恢复 1 人 1 票

### 2.7 游戏记录与复盘

每局游戏记录狼和神的夜间操作 + 白天投票信息，游戏结束后可逐轮回看。

**夜晚记录（每轮）：**
```
第1轮 · 夜晚
─────────────────────────
🐺 狼人刀杀 → 老实人
🛡️ 守卫守护 → 自己
🔍 预言家查验 小狐狸 → 狼人
🧪 女巫使用解药救活 → 老实人
```

**白天记录（每轮）：**
```
第1轮 · 白天 · 投票结果
─────────────────────────
小狐狸 → 分析师
老实人 → 分析师
分析师 → 小狐狸
→ 分析师 出局（2票 vs 1票）
```

**复盘功能要求：**
- 按轮次时间线浏览，夜晚/白天分开展示
- 仅记录文字，不存储语音文件
- 不保存详细发言内容，仅记录投票归属
- 结局时显示所有角色真实身份
- 复盘数据随游戏存档保存，可随时查看

---

## 3. AI 玩家系统

### 3.1 AI 人设体系

每个 AI 玩家拥有独立人设：

```json
{
  "id": "xiaohu",
  "name": "小狐狸",
  "emoji": "🦊",
  "personality": {
    "trait": "话多型，喜欢带节奏，表面热情实则心机",
    "speechStyle": "喜欢用反问句，经常说'你想想'、'这不对吧'",
    "suspicionSensitivity": 0.7,
    "bluffTendency": 0.8,
    "allianceEagerness": 0.6,
    "emotionalReactivity": 0.5
  },
  "voiceId": "female_young_energetic"
}
```

### 3.2 12 种预置人设

| 编号 | 名称 | Emoji | 性格 | 发言风格 | 最适合角色 |
|---|---|---|---|---|---|
| 1 | 小狐狸 | 🦊 | 话多，带节奏，心机 | 反问式，煽动 | 狼人 |
| 2 | 老实人 | 🐻 | 逻辑清晰，直来直去 | 数据流，列举证据 | 预言家 |
| 3 | 戏精 | 🎭 | 情绪化，爱演 | 夸张，戏剧性 | 任意 |
| 4 | 沉默哥 | 🗿 | 寡言，关键时刻爆发 | 简短有力 | 猎人 |
| 5 | 分析师 | 🔍 | 理性，客观 | 条理清晰，不带情绪 | 平民 |
| 6 | 和事佬 | 🕊️ | 爱调解，和平主义 | 圆滑，不得罪人 | 女巫 |
| 7 | 毒舌 | 🦂 | 爱嘲讽，犀利 | 一针见血 | 狼人 |
| 8 | 小白兔 | 🐰 | 天然呆，看起来无害 | 可爱，无辜 | 狼人 |
| 9 | 福尔摩斯 | 🕵️ | 侦探型，善于推理 | 冷静分析 | 预言家 |
| 10 | 老好人 | 🌻 | 热心肠，爱帮助人 | 温暖，鼓励 | 任意 |
| 11 | 怀疑论 | 🧐 | 看谁都可疑 | 质疑一切 | 平民 |
| 12 | 复仇者 | ⚔️ | 被票出局会记仇 | 犀利反击 | 猎人 |

### 3.3 AI 思维链

每轮 AI 发言经过以下推理：

```
┌──────────────────────────────────────┐
│ Step 1: 信息收集                        │
│   - 回顾所有公开发言                     │
│   - 回顾投票记录                        │
│   - 回顾夜间信息（如有）                  │
│   - 自己的角色秘密                       │
└──────────────┬───────────────────────┘
               ▼
┌──────────────────────────────────────┐
│ Step 2: 推理判断                        │
│   - 谁可疑？为什么？                     │
│   - 自己阵营需要什么策略？                │
│   - 发言有无矛盾？                       │
└──────────────┬───────────────────────┘
               ▼
┌──────────────────────────────────────┐
│ Step 3: 策略决策                        │
│   - 引导什么方向？                       │
│   - 保护谁 / 指控谁？                    │
│   - 是否撒谎？怎么撒？                   │
└──────────────┬───────────────────────┘
               ▼
┌──────────────────────────────────────┐
│ Step 4: 生成发言                        │
│   - 人设 + 策略 + 场景 → LLM 生成文本    │
│   - 文本 → TTS 生成语音                  │
└──────────────────────────────────────┘
```

### 3.4 AI 夜间决策

```
狼人夜间：
  - 所有狼 AI 同时独立分析 → 各自推荐刀人目标
  - 系统取多数决 / 加权选择最终目标
  - 狼 AI 之间有私聊讨论（仅狼可见）

神职夜间：
  - 预言家 AI：根据可疑度选择查验目标
  - 女巫 AI：根据局势决定救人/毒人
  - 守卫 AI：根据保护策略选择守护目标
```

---

## 4. 技术架构

### 4.1 总体架构（纯单机）

```
┌──────────────────────────────────────────────────┐
│                   Android App                      │
│                                                    │
│  ┌──────────┐  ┌──────────┐  ┌───────────────┐   │
│  │  Game UI  │  │ 语音模块  │  │  设置/配置     │   │
│  │ Compose   │  │ STT/TTS  │  │  API Key 管理  │   │
│  └────┬─────┘  └────┬─────┘  └───────┬───────┘   │
│       │             │                │            │
│       └─────────────┼────────────────┘            │
│                     │                             │
│            ┌────────┴────────┐                    │
│            │  Game Engine    │                    │
│            │  (Java 模块)    │                    │
│            │                 │                    │
│            │  ┌───────────┐  │                    │
│            │  │ 角色分配   │  │                    │
│            │  │ 状态机     │  │                    │
│            │  │ 规则判定   │  │                    │
│            │  │ 投票系统   │  │                    │
│            │  │ AI 决策器  │  │                    │
│            │  └───────────┘  │                    │
│            └────────┬────────┘                    │
│                     │                             │
│            ┌────────┴────────┐                    │
│            │  AI Service     │                    │
│            │  (网络层)       │                    │
│            │                 │                    │
│            │  ┌───────────┐  │    仅此处联网      │
│            │  │ LLM Client │──┼──→ 智谱 GLM-4.7   │
│            │  │ TTS Client │──┼──→ 小米 mimo-v2-tts│
│            │  └───────────┘  │                    │
│            └─────────────────┘                    │
│                                                   │
│  ┌──────────────────────────────────────────┐    │
│  │  Local Storage (Room / SQLite)            │    │
│  │  - 游戏存档 / 回放                         │    │
│  │  - 用户配置（API Key）                    │    │
│  │  - AI 人设数据                             │    │
│  │  - 对局历史                                │    │
│  └──────────────────────────────────────────┘    │
└──────────────────────────────────────────────────┘
```

### 4.2 技术栈

#### Android 客户端

| 模块 | 技术方案 | 说明 |
|---|---|---|
| 语言 | **Kotlin** + **Java** | UI 层 Kotlin，引擎层 Java |
| UI 框架 | **Jetpack Compose** | 声明式 UI，Material3 |
| DI | **Hilt** | 依赖注入（EngineModule + AIModule + DataModule） |
| 数据库 | **Room** | 配置、战绩、回放持久化 |
| 导航 | **Navigation Compose** | 页面路由（13 个页面） |
| 状态管理 | **StateFlow** + **ViewModel** | 单向数据流（5 个 ViewModel） |
| 网络 | **OkHttp** | 调用智谱 GLM-4.7 / 小米 MiMo TTS API |
| 语音 | **MediaPlayer**（TTSPlayer） | TTS 语音播报 |
| 存储 | **SharedPreferences** | 人设 JSON 持久化 |
| 构建 | **AGP 8.13.2** + **Gradle 8.13** + **Kotlin 2.1.20** + **JDK 21** | |

#### 模块结构

| 模块 | 语言 | 职责 |
|---|---|---|
| `engine` | Java | 状态机、规则引擎、投票系统、夜间处理、角色分配 |
| `ai-service` | Java | LLM Client、TTS Client、PromptBuilder、AIDecisionEngine |
| `data` | Java | Room 实体、DAO、数据库 |
| `voice` | Kotlin | 语音模块（预留，TTSPlayer 实际在 app 模块） |
| `personas` | assets | 12 种人设 JSON + Prompt 模板 MD |
| `app` | Kotlin | UI 层（Compose Screen + ViewModel + DI） |
| 数据库 | **Room (SQLite)** | 游戏存档、配置、回放 |
| 语音播放 | MediaPlayer | 播放 AI 语音（TTSPlayer） |
| 序列化 | Gson | JSON 处理 |
| 依赖注入 | Hilt | 模块化管理 |

#### Game Engine（Java 模块）

| 子模块 | 职责 |
|---|---|
| `RoleAllocator` | 角色随机分配、板型配置 |
| `GameStateMachine` | 游戏状态流转（夜晚→天亮→发言→投票→判定） |
| `RuleEngine` | 规则判定（胜负、技能合法性、顺序） |
| `VoteSystem` | 投票统计、平票处理 |
| `NightActionHandler` | 夜间行动处理（刀人/查验/守护/救人/毒人） |
| `GameEngine` | 门面类，封装所有引擎操作 |

#### AI Service（网络层）

| 子模块 | 职责 |
|---|---|
| `LLMClient` | 智谱 GLM-4.7 API 调用客户端（thinking + Bearer 认证） |
| `TTSClient` | TTS API 调用（mimo-v2-tts） |
| `ApiConfig` | API Key 和模型配置管理（可配置化，支持自定义模型ID和API地址） |
| `PromptBuilder` | Prompt 模板管理与组装（从 assets 加载） |
| `AIDecisionEngine` | AI 决策引擎（发言生成、夜间决策、投票决策） |

### 4.3 模块项目结构

```
werewolf-project/
├── app/                          # Android App 主模块
│   ├── src/main/java/
│   │   └── com/werewolf/app/
│   │       ├── ui/               # Compose UI 页面
│   │       │   ├── screens/      # 各页面 Screen
│   │       │   │   ├── game/     # 游戏内子页面（GameScreen、DaybreakOverlay、LastWordsOverlay、WitchPanel、GameOverScreen、GameBoardScreen、GameInputArea）
│   │       │   │   └── ...       # HomeScreen、GameConfigScreen、BoardConfigScreen、RoleRevealScreen、RoleGuideScreen、GameStatsScreen、ReplayScreen、PersonaEditorScreen、SettingsScreen、SplashScreen
│   │       │   ├── components/   # 可复用组件（ActionModal、ChatMessage、GlassCard、ParticleEffects、PhaseHeader、PlayerAvatar、PlayerSelectionGrid、PulsingGlow、SunshineBackground、ToggleSwitch、WerewolfButton）
│   │       │   ├── theme/        # 主题（Color、Shape、Type、WerewolfTheme）
│   │       │   ├── MainActivity.kt
│   │       │   ├── SettingsViewModel.kt
│   │       │   ├── GameStatsViewModel.kt
│   │       │   ├── ReplayViewModel.kt
│   │       │   ├── PersonaPrefs.kt
│   │       │   └── PhaseExt.kt
│   │       ├── viewmodel/        # ViewModel 层
│   │       │   ├── GameViewModel.kt
│   │       │   ├── GameRecorder.kt
│   │       │   ├── GameRepository.kt
│   │       │   ├── GameSaveManager.kt
│   │       │   └── WolfChatViewModel.kt
│   │       ├── service/          # 服务层
│   │       │   └── TTSPlayer.kt
│   │       ├── di/               # Hilt 依赖注入
│   │       │   ├── AIModule.kt
│   │       │   ├── DataModule.kt
│   │       │   └── EngineModule.kt
│   │       └── WerewolfApp.kt
│   └── build.gradle.kts
│
├── engine/                       # 游戏引擎（纯 Java）
│   ├── src/main/java/
│   │   └── com/werewolf/engine/
│   │       ├── model/            # 数据模型
│   │       │   ├── GameState.java
│   │       │   ├── Player.java
│   │       │   ├── Role.java（含 WOLF_KING 狼王角色）
│   │       │   ├── BoardConfig.java
│   │       │   ├── AIPersona.java
│   │       │   ├── VoteRecord.java
│   │       │   └── NightAction.java
│   │       ├── core/             # 核心逻辑
│   │       │   ├── GameStateMachine.java
│   │       │   ├── RuleEngine.java
│   │       │   ├── VoteSystem.java
│   │       │   ├── RoleAllocator.java
│   │       │   └── NightActionHandler.java
│   │       └── GameEngine.java   # 门面类
│   └── build.gradle.kts
│
├── ai-service/                   # AI 网络服务层
│   ├── src/main/java/
│   │   └── com/werewolf/ai/
│   │       ├── LLMClient.java
│   │       ├── TTSClient.java
│   │       ├── ApiConfig.java（可配置化）
│   │       ├── PromptBuilder.java
│   │       └── AIDecisionEngine.java
│   └── build.gradle.kts
│
├── data/                         # 数据层
│   ├── src/main/java/
│   │   └── com/werewolf/data/
│   │       ├── db/               # Room 数据库
│   │       │   ├── WerewolfDatabase.java（version 2）
│   │       │   └── GameDao.java
│   │       └── entity/           # 实体类
│   │           ├── GameSessionEntity.java（含 gameMode 字段）
│   │           ├── GamePlayerEntity.java
│   │           ├── NightActionEntity.java
│   │           ├── SpeechRecordEntity.java
│   │           ├── VoteRecordEntity.java
│   │           ├── WolfChatEntity.java
│   │           ├── PoliceBadgeEntity.java
│   │           └── UserConfigEntity.java
│   └── build.gradle.kts
│
├── voice/                        # 语音模块（预留）
│   ├── src/main/java/
│   │   └── com/werewolf/voice/
│   └── build.gradle.kts
│
├── personas/                     # AI 人设资源
│   └── src/main/assets/
│       ├── personas/             # 12 个 JSON 人设文件
│       │   ├── xiaohu.json
│       │   ├── laoshi.json
│       │   └── ...
│       └── prompts/              # Prompt 模板（6 个）
│           ├── speech_generation.md
│           ├── night_wolf.md
│           ├── night_seer.md
│           ├── night_witch.md
│           ├── night_guard.md
│           └── police_election.md
│
└── settings.gradle.kts
```

---

## 5. 界面设计

### 5.1 页面结构

```
SplashScreen
└── HomeScreen
    ├── 🎮 开始游戏 → GameConfigScreen → BoardConfigScreen → RoleRevealScreen → GameScreen
    ├── 👁️ 观战模式 → GameConfigScreen(isSpectator=true) → GameScreen（全 AI 观战分支，观战栏支持 1x/1.5x/2x/3x 倍速切换）
    ├── 📖 角色 → RoleGuideScreen
    ├── 📊 战绩 → GameStatsScreen
    ├── 🎭 人设 → PersonaEditorScreen
    └── ⚙️ 设置 → SettingsScreen

GameScreen 内嵌：
├── GameBoardScreen（主游戏面板）
├── DaybreakOverlay（天亮公告）
├── LastWordsOverlay（遗言阶段）
├── WitchPanel（女巫操作面板）
├── GameOverScreen（游戏结束）
└── GameInputArea（输入区域，真人文字输入组件 ChatTextInput）
```

### 5.2 已实现页面清单

| 页面 | 文件 | 功能 |
|---|---|---|
| SplashScreen | `screens/SplashScreen.kt` | 启动页 |
| HomeScreen | `screens/HomeScreen.kt` | 首页导航（开始/观战/角色/战绩/人设/设置） |
| GameConfigScreen | `screens/GameConfigScreen.kt` | 选人数 + 守卫/白痴；`isSpectator=true` 时选观战视角并直接进入 GameScreen（观战不经过 BoardConfigScreen/RoleRevealScreen） |
| BoardConfigScreen | `screens/BoardConfigScreen.kt` | 选择座位号（真人模式） |
| RoleRevealScreen | `screens/RoleRevealScreen.kt` | 角色 reveal 动画 |
| GameScreen | `screens/game/GameScreen.kt` | 主游戏界面（路由到各子页面；同时承载全 AI 观战分支，观战栏支持 1x/1.5x/2x/3x 倍速切换） |
| RoleGuideScreen | `screens/RoleGuideScreen.kt` | 8 角色技能 + 攻略 Tips |
| GameStatsScreen | `screens/GameStatsScreen.kt` | 战绩总览 + 按角色统计 + 历史对局（分真人/观战模式 Tab） |
| ReplayScreen | `screens/ReplayScreen.kt` | 对局回放（从 Room 读取真实夜晚/发言/投票记录） |
| PersonaEditorScreen | `screens/PersonaEditorScreen.kt` | 12 人设编辑（名字/性格/风格/数值滑块 → SharedPreferences） |
| SettingsScreen | `screens/SettingsScreen.kt` | LLM/TTS Key 分开配置 + 服务商预设与「获取模型」下拉 + 独立测试连接 + 高级设置（模型ID/API地址可配置）+ 显示与动效开关 + Room 持久化 |

### 5.3 ViewModel 清单

| ViewModel | 注入依赖 | 职责 |
|---|---|---|
| GameViewModel | Context, Engine, AI, TTS, Recorder, DAO, SaveManager, Repository | 主游戏流程控制（含 PK 流程、狼王带走、警长竞选）+ 全 AI 观战流程（isSpectator） |
| GameStatsViewModel | GameRepository | 战绩查询（分 human/spectator 模式） |
| SettingsViewModel | ApiConfig, LLMClient, TTSClient, GameDao | 配置读写 + LLM/TTS 测试 + 测试状态持久化 |

### 5.4 LLM/TTS 准入逻辑

```
点击「开始游戏」/「开始观战」
    ↓
apiConfig.isReady()
    = isLlmReady() && isTtsReady()
    = (isValid() && testPassed) && (!isTtsConfigured() || ttsTestPassed)
    ↓
  true  → 开始游戏
  false → 弹窗显示具体未通过模块 → 「去设置」
```

---

## 6. LLM 调用设计

### 6.1 AI 发言 Prompt

Prompt 模板从 `personas/src/main/assets/prompts/speech_generation.md` 加载，使用 `{{variable}}` 格式替换变量。

### 6.2 AI 夜间决策 Prompt

模板文件：
- `night_wolf.md` — 狼人夜间决策
- `night_seer.md` — 预言家查验决策
- `night_witch.md` — 女巫救人/毒人决策
- `night_guard.md` — 守卫守护决策
- `police_election.md` — 警长竞选决策

AI 输出 JSON 格式：
```json
{
  "target": 玩家编号,
  "reason": "简短理由",
  "action": "可选动作标识"
}
```

### 6.3 对话历史压缩策略

```
当 conversation_history 超过 3000 字时：
1. 保留最近 3 轮的完整发言
2. 更早的发言压缩为摘要：
   - "第1轮：小狐狸怀疑小猫，小猫自辩，投票淘汰小熊（狼人）"
3. 保留关键事件（查验暴露、投票结果、死亡信息）
```

### 6.4 API 调用流程

```
用户配置 (Settings)
  │
  │  model_id: "glm-4.7"
  │  api_url:  "https://open.bigmodel.cn/api/paas/v4/chat/completions"
  │  api_key:  "xxxxxxxx"
  │
  ▼
┌──────────────────────────┐
│      LLMClient           │
│                          │
│  1. 读取用户配置          │
│  2. 组装请求头            │
│     Authorization: Bearer {api_key}
│  3. 组装请求体            │
│     model: {model_id}    │
│     messages: [...]      │
│     max_tokens: 2048     │
│     temperature: 0.8     │
│  4. 发送 HTTPS 请求      │
│  5. 解析响应              │
│  6. 返回发言文本          │
└──────────────────────────┘
```

---

## 7. 数据模型

### 7.1 Room 数据库表

```sql
-- 用户配置
CREATE TABLE user_config (
    key     TEXT PRIMARY KEY,
    value   TEXT NOT NULL
);
-- 存储：llm_model_id, llm_api_url, llm_api_key, tts_model_id, tts_api_url, tts_api_key, llm_test_passed, tts_test_passed

-- 游戏对局（进行中/已完成）
CREATE TABLE game_session (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    board_type      TEXT NOT NULL,       -- '6' / '9' / '10' / '12'
    board_config    TEXT NOT NULL,       -- JSON: 完整板型配置
    human_player_id INTEGER NOT NULL,    -- 真人玩家编号
    human_role      TEXT NOT NULL,
    game_mode       TEXT,                -- 'human' / 'spectator'
    status          TEXT DEFAULT 'playing', -- 'playing' / 'finished'
    winner_camp     TEXT,                -- 'good' / 'wolf' / NULL
    rounds_played   INTEGER DEFAULT 0,
    duration_ms     INTEGER DEFAULT 0,
    created_at      INTEGER NOT NULL,
    finished_at     INTEGER
);

-- 玩家分配记录
CREATE TABLE game_player (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    player_index    INTEGER NOT NULL,    -- 1-based 座位号
    is_human        INTEGER NOT NULL,
    role            TEXT NOT NULL,        -- 'werewolf' / 'seer' / 'witch' / ...
    camp            TEXT NOT NULL,        -- 'wolf' / 'good'
    persona_id      TEXT,                 -- AI 人设 ID，人类为 NULL
    is_alive        INTEGER DEFAULT 1,
    died_round      INTEGER,
    died_reason     TEXT,                 -- 'killed' / 'voted' / 'poisoned' / 'shot' / 'exploded' / 'alphaKilled'
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);

-- 夜晚操作记录
CREATE TABLE night_action (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    round_num       INTEGER NOT NULL,
    actor_id        INTEGER NOT NULL,    -- 执行者 player_index
    action_type     TEXT NOT NULL,        -- 'kill' / 'guard' / 'check' / 'save' / 'poison' / 'skip'
    target_id       INTEGER,             -- 目标 player_index
    result          TEXT,                 -- 预言家查验结果: 'wolf' / 'good'
    is_valid        INTEGER DEFAULT 1,   -- 是否生效（如女巫已无药）
    reason          TEXT,                 -- 无效原因
    created_at      INTEGER NOT NULL,
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);

-- 发言记录（游戏中使用，不纳入复盘展示）
CREATE TABLE speech_record (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    round_num       INTEGER NOT NULL,
    phase           TEXT NOT NULL,        -- 'day_discuss' / 'last_words'
    speaker_id      INTEGER NOT NULL,    -- 发言者 player_index
    content         TEXT NOT NULL,
    is_ai           INTEGER NOT NULL,
    persona_id      TEXT,                 -- AI 人设 ID
    llm_model       TEXT,                 -- 使用的 LLM 模型
    llm_tokens      INTEGER DEFAULT 0,   -- 本次发言消耗的 token
    created_at      INTEGER NOT NULL,
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);

-- 投票记录
CREATE TABLE vote_record (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    round_num       INTEGER NOT NULL,
    vote_type       TEXT NOT NULL,        -- 'normal' / 'pk' / 'police_election'
    voter_id        INTEGER NOT NULL,    -- 投票者 player_index
    target_id       INTEGER,             -- 目标 player_index，NULL = 弃权
    is_police_vote  INTEGER DEFAULT 0,   -- 是否为警长投票（计 1.5 票）
    created_at      INTEGER NOT NULL,
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);

-- 狼人夜间私聊记录
CREATE TABLE wolf_chat (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    round_num       INTEGER NOT NULL,
    speaker_id      INTEGER NOT NULL,    -- 发言狼 player_index
    content         TEXT NOT NULL,
    is_ai           INTEGER NOT NULL,
    created_at      INTEGER NOT NULL,
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);

-- 警徽流转记录（仅 12 人局）
CREATE TABLE police_badge_log (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    game_id         INTEGER NOT NULL,
    event_type      TEXT NOT NULL,        -- 'elected' / 'transferred' / 'destroyed'
    from_player_id  INTEGER,             -- NULL 表示首次当选
    to_player_id    INTEGER,             -- NULL 表示撕毁
    round_num       INTEGER,             -- 流转发生在第几轮
    created_at      INTEGER NOT NULL,
    FOREIGN KEY (game_id) REFERENCES game_session(id)
);
```

---

## 8. 关键流程详细设计

### 8.1 创建游戏流程

```
1. 选择板型 → 6/9/10/12 人
2. 选择座位号 → BoardConfigScreen
3. 角色 reveal → RoleRevealScreen
4. 分配 AI 人设 → AI 人设随机分配（确保不重复；人设自选入口未实现，列入文末 v1.1 候选规划）
5. 初始化 GameState
6. 进入首夜
7. [仅 12 人局] 首夜结束后的首日天亮进行警长竞选
   - 所有玩家可参与竞选
   - AI 玩家由 LLM 根据人设性格 + 当局角色身份决策是否竞选
   - 竞选者发言 → 全员投票 → 选出警长
```

### 8.2 夜晚阶段流程

```
夜晚开始（固定顺序）
  │
  ├─ 1. 守卫守护（仅 12 人局）
  │    如果真人是守卫 → 显示守护界面
  │    AI 守卫 → LLM 决策
  │    不可连续两晚守同一人
  │
  ├─ 2. 狼人刀人
  │    如果真人是狼 → 显示刀人界面
  │    AI 狼人 → 各自 LLM 决策 → 多数决
  │    狼人之间有私聊（实时语音/文字）
  │    如果目标被守卫守护且女巫未救 → 无人死亡；同守同救 → 目标死亡
  │
  ├─ 3. 预言家查验
  │    如果真人是预言家 → 显示查验界面
  │    AI 预言家 → LLM 决策
  │    结果仅预言家可见
  │
  └─ 4. 女巫行动（每晚仅能使用一瓶药）
       女巫能看到被刀目标（含自己中刀也能看到）
       如果真人是女巫 → 显示救人/毒人界面
       AI 女巫 → LLM 决策
       12 人局首夜：不可自救（但能看到自己被刀）
       解药/毒药用过后跳过

  夜晚结算 → 公布死亡结果（不公布是谁操作的）
```

### 8.2a 死亡处理与警徽（12 人局）

```
玩家死亡（被刀/被票/被毒/被开枪/狼王带走）
  │
  ├─ 遗言阶段
  │    仅首夜死亡或白天投票出局者发表遗言（语音/文字）
  │    其他后续夜间死亡及白天技能连锁死亡不进入遗言
  │
  ├─ 猎人开枪判定
  │    如果死者是猎人且非被毒杀
  │    → 猎人选择带走一人
  │    → 被带走者继续执行技能与警徽处理
  │
  ├─ 狼王带走判定
  │    如果死者是狼王，且不是被女巫毒杀或白天自爆
  │    → 狼王选择带走一人；夜晚自刀未被救或被猎人射杀也可带人
  │
  └─ 警徽处理（仅 12 人局且死者持有警徽）
       ├─ 移交警徽 → 选择一名存活玩家继承
       └─ 撕毁警徽 → 本局不再有警长
```

### 8.3 AI 发言生成时序

```
轮到 AI 玩家发言（串行队列推进）
    │
    ▼
┌──────────────────┐
│ 1. 组装 Context   │
│   - 游戏状态       │
│   - 历史发言（压缩）│
│   - 角色秘密       │
│   - 人设信息       │
└────────┬─────────┘
         ▼
┌──────────────────┐
│ 2. 调用 LLM API  │ ← 用户配置的模型 + Key
│   一次性返回完整文本│    （非流式接口，不逐字上屏）
└────────┬─────────┘
         ▼
┌──────────────────┐
│ 3. 进入串行发言队列│ ← enqueueSpokenMessage 排队，
│   （暂不提前上屏） │    前序发言未播完时排队等待
└────────┬─────────┘
         ▼
┌──────────────────┐
│ 4. 轮到该玩家发言 │ ← 发言文字整段上屏 + TTS（mimo-v2-tts）
│   文字上屏并播 TTS│    合成后 MediaPlayer 播放；awaitSpeechIdle
└──────────────────┘    等待播报完成后再推进后续玩家
```

### 8.4 真人玩家发言

真人玩家通过 `GameInputArea` 中的文字输入组件 `ChatTextInput` 发言（用于 `DAY_SPEECH` 与 `PK_SPEECH` 阶段的真人发言输入）：

```
文字输入流程
  ┌──────────────────────┐
  │ OutlinedTextField    │ ← 键盘输入文字（minHeight 56dp，
  │ 输入发言内容          │    rememberSaveable 保留草稿）
  └──────┬───────────────┘
         ▼
  ┌──────────────────────┐
  │ 点击「发送」按钮 或    │ ← 发送条件：text.isNotBlank() && !isProcessing
  │ 键盘 IME Send 动作    │    （ImeAction.Send + KeyboardActions.onSend）
  └──────┬───────────────┘
         ▼
  ┌──────────────────────┐
  │ onSendMessage(text)  │ ← 提交 text.trim() 并清空输入框，
  │ 发言文字进入消息流     │    推进对局流程
  └──────────────────────┘
```

> 语音输入（STT）未实现，已列入文末「v1.1 候选规划（未实现）」。

---

## 9. 性能与成本

### 9.1 LLM 调用优化

| 策略 | 说明 | 效果 |
|---|---|---|
| Prompt 缓存 | system prompt 固定部分复用 | 省 token ~30% |
| 历史压缩 | 超长历史做摘要 | 省 token ~40% |
| 并行推理 | 夜间 AI 同时决策 | 时间 -50% |
| 串行发言队列 | 前一位文字上屏并播完 TTS 后再推进下一位 | 避免文字/语音抢话与提前剧透 |
| 发言长度控制 | 限制 50-200 字 | 避免废话 |

### 9.2 单局成本估算（12 人局，10 轮）

```
发言：12 人 × 10 轮 × 350 token ≈ 42,000 token
夜间决策：12 人 × 10 轮 × 200 token ≈ 24,000 token
Prompt 开销：约 10,000 token
总计：≈ 76,000 token/局

GLM-4.7 约 ¥0.1/千 token → 约 ¥7.6/局（含 thinking 推理 token）
TTS：约 15,000 字 → 约 ¥0.15/局

总计：约 ¥7.7/局（12 人局）
      约 ¥3/局（6 人局）
```

> 注：GLM-4.7 的 thinking 推理会消耗额外 token，实际成本可能更高。
> 可考虑用 GLM-4.7-flash 降低成本（免费模型）。

---

## 10. 开发计划 — 全部完成（2026-03-27）

### Phase 1 — 可玩 MVP ✅

- [x] Java 引擎：状态机 + 规则引擎 + 投票系统 + 夜间处理 + 角色分配
- [x] AI 发言：LLM 调用 + Prompt 组装 + 从 assets 加载模板 ({{variable}})
- [x] AI 夜间决策：makeNightDecision 调 LLM 输出 JSON
- [x] AI 投票：decideVote 调 LLM 分析局势投票
- [x] AI Service：LLMClient + TTSClient + PromptBuilder + AIDecisionEngine
- [x] 设置页面：LLM Key + TTS Key 分开配置 + 独立测试连接 + Room 持久化 + 准入检查
- [x] 游戏主界面：Compose + GameViewModel + StateFlow + Hilt DI
- [x] 6 人局全流程：夜晚→天亮→发言→投票→胜负
- [x] 12 个预置人设 JSON + 6 种 Prompt 模板
- [x] LLM 调用链异常安全：catch Exception + 降级发言

### Phase 2 — 完善体验 ✅

- [x] 支持 6 / 9 / 10 / 12 人局
- [x] 12 人局守卫/白痴选择
- [x] 角色图鉴 + 战绩统计 + 对局回放（Room）
- [x] 全角色引擎实现：守卫/白痴/猎人/警长/狼王
- [x] 狼人夜间私聊 + 全 AI 观战模式
- [x] 警长竞选 + PK 流程

### Phase 3 — 打磨上线 ✅

- [x] UI 统一：消息气泡 + 状态栏 + 阶段指示 + 按钮样式
- [x] TTS 语音播报（真人发言为文字输入）
- [x] 人设编辑持久化 + 存档/读档
- [x] 游戏录制（Room 回放数据）
- [x] 应用图标 + LLM/TTS 准入检查
- [ ] 签名打包发布

### v1.0.1 更新（2026-03-29）

- [x] PK 发言范围修复：PK 发言改为只有平票候选人发言
- [x] PK 投票流程实现：PK 发言后非 PK 玩家投票淘汰 PK 候选人
- [x] 观战模式 PK 流程完整实现
- [x] 发言高亮 UI：发言者显示编号前缀标记
- [x] 观战模式对局记录自动保存
- [x] LLM 连接重写：对标智谱 GLM-4.7 官方测试案例
- [x] TTS 连接重写：对标小米 MiMo 官方测试案例，voice 强制 `mimo_default`
- [x] API 配置可配置化：模型 ID 和 API 地址支持在设置页高级面板中修改
- [x] 战绩统计分模式：战绩页新增真人模式 / 观战模式 Tab 切换
- [x] Room 数据库迁移：version 1→2，新增 gameMode 列
- [x] PromptBuilder 移除 {var} 格式，仅保留 {{var}} 避免与 JSON 冲突
- [x] GameState 新增 pkCandidates 字段

### v1.0.2 更新（2026-03-29）

- [x] 模型测试状态持久化：LLM/TTS 测试通过状态保存到 Room，重启 App 后不再需要重新测试
- [x] HomeScreen hasSave 检查：改用 SharedPreferences 检查存档

### Bug 修复记录（12 个 + 代码审查 18 个）

| # | 问题 | 修复 |
|---|---|---|
| 1 | skipAndAdvance 跳过初始阶段 | while跳过→推进→while再跳过 |
| 2 | 投票丢失真人前AI票 | pendingAIVotes 预收集+合并 |
| 3 | 警长竞选 handlePoliceBadge(0) 崩溃 | 直接设置 state.policeChief |
| 4 | isGameOver 不设 winner | checkGameOver 返回胜者字符串 |
| 5 | AI 女巫随机决策 | makeNightDecision("witch") |
| 6 | LLMClient 只 catch IOException | catch Exception + 前置校验 |
| 7 | getWitchIndex 女巫死后返回 -1 | getAliveWitchIndex |
| 8 | startGame 未 try-catch | 整体 try-catch + firstOrNull |
| 9 | 测试连接闪退 | withContext(IO) + 全异常捕获 |
| 10 | 观战女巫闪退 | try-catch + LLM 决策 |
| 11 | 人设编辑不持久化 | SharedPreferences JSON |
| 12 | 设置按钮样式不统一 | Button 最小高度 heightIn(min = 48.dp) 统一（替代固定 height(48.dp)） |
| 13 | LLMClient max_tokens 硬编码 65536 | 改用 config.getMaxTokens()，默认值 2048 |
| 14 | LLMClient temperature 硬编码 1.0 | 改用 config.getTemperature()，添加 do_sample:true |
| 15 | TTSPlayer.prepare() 阻塞主线程 | 改用 prepareAsync() + setOnPreparedListener |
| 16 | TTSPlayer 临时文件未清理 | 添加 setOnErrorListener 清理 |
| 17 | handleDaySpeech() 和 onHumanSpeech() AI 发言逻辑重复 | 抽取 generateAISpeech(player) 公共方法 |
| 18 | handlePKVoting() 从未真正实现 PK 投票 | 实现完整 PK 投票流程 |
| 19 | handlePoliceElection() 真人投票是假投票 | 改为随机投票 + 提示消息 |
| 20 | chatAsync() 缺少 API Key/URL 校验 | 添加与 chat() 一致的前置校验 |
| 21 | TTSClient.synthesizeAsync() 同样缺少校验 | 添加前置校验 |
| 22 | PromptBuilder.render() {var} 格式会误匹配 JSON | 移除 {var} 格式，仅保留 {{var}} |
| 23 | HomeScreen hasSave 始终返回 false | 改用 SharedPreferences 检查 |
| 24 | LLMClient 代码重复 | 抽取 validateEndpoint/buildRequestBody/parseResponse |
| 25 | TTSClient 代码重复 | 抽取 validateEndpoint/buildRequestBody/parseResponse |
| 26 | ApiConfig 硬编码配置缺少灵活性 | 改为可配置字段 + 设置页高级面板 |

### 已知局限（后续迭代）

- 警长竞选真人投票简化为自动参选
- PK 投票流程简化
- 存档/读档代码可用但未暴露首页入口
- 人设编辑需新开游戏生效
- 语音输入（STT）未实现，真人发言当前仅支持文字输入（见文末 v1.1 候选规划）

---

## 11. 风险与对策

| 风险 | 影响 | 对策 |
|---|---|---|
| LLM API 延迟高 | AI 发言等待时间长 | 思考动画（isProcessing 提示）+ 超时降级（模板发言） |
| LLM API 不稳定 | 游戏卡死 | 重试机制 + 本地降级方案 |
| AI 发言同质化 | 长期玩无聊 | 人设差异化 prompt + 定期更新人设 |
| 语音合成延迟 | 体验差 | 异步生成 + 先显示文字 |
| API Key 泄露风险 | 用户损失 | 仅本地存储，不上传任何服务器 |
| Token 消耗快 | 用户费用高 | 长度控制 + 历史压缩 + 提示消耗量 |
| 12 人轮流发言耗时长 | 玩家等得烦 | AI 发言并行生成 + 可跳过语音直接看文字 |
| 6 人局节奏太快体验差 | 好人信息不足 | 6 人局适当延长讨论时间 + AI 发言信息量更大 |
| 复盘数据体积大 | 占存储空间 | 仅记录文字操作，不存语音，体积极小 |

---

## 12. 设计自查（v1.2.2）

### ✅ 游戏规则 — 全部实现

- **板型**：6/9/10/12 人局全部支持，守卫/白痴选择
- **女巫**：每晚一瓶药 + 12人首夜不可自救 ✅
- **猎人/守卫/白痴/狼王**：全部引擎层实现 ✅
- **夜间顺序**：守卫→狼人→预言家→女巫 ✅
- **投票+PK**：投票统计+平票PK+仍平票无人出局 ✅
- **警长**：12人首日竞选+1.5票+移交警徽 ✅
- **狼王**：12人局选守卫时出现，被票可带走一人 ✅

### ✅ AI 系统 — 全部实现 + 异常安全

- **发言/夜间/投票**：全部调 LLM + 降级文案 ✅
- **Prompt 模板**：assets 加载 + {{variable}} ✅
- **12 种人设**：内置 + SharedPreferences 编辑 ✅
- **异常安全**：LLMClient catch Exception + AIDecisionEngine 全方法 try-catch ✅

### ✅ 设置 + 准入 — 全部实现

- **LLM 配置**：智谱 GLM-4.7 Key + 测试连接 ✅
- **TTS 配置**：小米 MiMo Key + 测试连接（填了Key才显示） ✅
- **高级设置**：模型ID、API 地址可配置 + 恢复默认按钮 ✅
- **准入逻辑**：LLM 必须测试通过 + TTS 填了Key必须测试通过 ✅
- **Room 持久化**：配置/战绩/回放 全部 ✅
- **测试状态持久化**：重启后保留测试通过状态 ✅

### ✅ 数据持久化 — 全部实现

- **配置**：Room user_config ✅
- **战绩**：Room game_session（含 gameMode 分模式） ✅
- **回放**：Room night_action / speech_record / vote_record ✅
- **人设**：SharedPreferences JSON ✅

### ✅ 语音播报 — 已实现

- **TTS 播报**：TTSPlayer + MediaPlayer（prepareAsync） ✅
- **TTS 错误处理**：setOnErrorListener + 临时文件清理 ✅

### ⚠️ 已知局限

- 警长竞选真人投票简化
- PK 投票流程简化
- 存档 UI 未暴露
- 人设编辑需新开游戏生效

---

*方案 v1.2.2 · 小虾 🦐 · 2026-05-07*

---

## 13. 版本管理规范

### 版本号规则
- 格式：`主版本.次版本.修订号`（如 `1.0.0`）
- 每次更新 app 时 **修订号 +0.0.1**（如 1.0.0 → 1.0.1 → 1.0.2）
- 重大功能变更或架构调整时次版本 +0.1.0
- 版本号同时更新两处：
  1. `app/build.gradle.kts` 中的 `versionName`
  2. `design.md` 头部的版本号

### 更新日志
- 所有 bug 修复和功能更新记录在 `CHANGELOG.md`（项目根目录）
- 每个版本一个章节，包含：Bug 修复、功能优化、改动文件列表
- 日期格式：`YYYY-MM-DD`

---

## v1.1 候选规划（未实现）

以下条目**均未在当前版本实现**，仅作后续版本候选方向记录（原独立观战页源码 `SpectatorScreen` 已随零调用死代码清理下线，观战现由 `GameScreen` 分支承载）：

1. **STT 语音输入**：真人发言的语音识别转文字（原设想基于 Android SpeechRecognizer 与录音权限；当前未集成任何 STT 能力，AndroidManifest 亦未声明录音权限，真人发言统一走 `ChatTextInput` 文字输入）。
2. **AI 人设自选入口**：开局时由玩家手动为 AI 指定人设（当前创建流程仅为随机分配且不重复，自定义人设仅能通过人设编辑页修改内容后由随机分配命中）。
3. **LLM 流式逐字上屏**：LLM 流式输出 token 并逐字渲染到聊天流（当前 LLM 一次性返回完整发言文本，经串行语音队列轮到该玩家时整段上屏并同步触发 TTS 播报）。
4. **独立观战页**：独立于对局页的纯观战界面（当前全 AI 观战直接复用 `GameConfigScreen(isSpectator=true)` → `GameScreen` 观战分支，倍速档位为 1x / 1.5x / 2x / 3x）。
