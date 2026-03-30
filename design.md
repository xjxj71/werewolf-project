# AI 狼人杀 App 设计方案

> 版本：v1.2.1  
> 日期：2026-03-29  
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
- 语音 + 文字双模态交互（TTS 播报 + 语音输入）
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
| 预言家 | 神 | 每晚查验一人身份（狼/好人） | 查验结果仅自己可见 |
| 女巫 | 神 | 一瓶解药 + 一瓶毒药（各限一次） | 每晚仅能使用一瓶药；能看见被刀目标（含自己）；12 人局首夜不可自救 |
| 猎人 | 神 | 死亡时可开枪带走一人 | 被投票出局可开枪、被狼刀可开枪、被毒杀不可开枪 |
| 守卫 | 神 | 每晚守护一人免受狼刀 | 不可连续两晚守同一人；守中狼刀目标则该晚无人死亡（与空刀结果相同但逻辑不同）；仅 12 人局可选；与白痴互斥 |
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
│  首日：警长竞选（仅 12 人局）         │
│  所有存活玩家竞选发言 → 全员投票      │
│  得票最多者当选警长                   │
│  平票则 PK 发言再投，仍平票则无人当选  │
└──────┬──────────────────────────────┘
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
│  遗言阶段     │ ← 出局者发表遗言
│              │   （首夜中刀也有遗言）  │
└──────┬──────┘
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
  "persona_id": "xiaohu",
  "name": "小狐狸",
  "emoji": "🦊",
  "personality": {
    "trait": "话多型，喜欢带节奏，表面热情实则心机",
    "speech_style": "喜欢用反问句，经常说'你想想'、'这不对吧'",
    "suspicion_sensitivity": 0.7,
    "bluff_tendency": 0.8,
    "alliance_eagerness": 0.6,
    "emotional_reactivity": 0.5
  },
  "voice": {
    "voice_id": "female_young_energetic",
    "speed": 1.1
  }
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
| 导航 | **Navigation Compose** | 页面路由（11 个页面） |
| 状态管理 | **StateFlow** + **ViewModel** | 单向数据流（5 个 ViewModel） |
| 网络 | **OkHttp** | 调用智谱 GLM-4.7 / 小米 MiMo TTS API |
| 语音 | **SpeechRecognizer** + **MediaPlayer** | 语音输入 + TTS 播放 |
| 存储 | **SharedPreferences** | 人设 JSON 持久化 |
| 构建 | **AGP 8.13.2** + **Gradle 8.13** + **Kotlin 2.1.20** + **JDK 21** | |

#### 模块结构

| 模块 | 语言 | 职责 |
|---|---|---|
| `engine` | Java | 状态机、规则引擎、投票系统、夜间处理、角色分配 |
| `ai-service` | Java | LLM Client、TTS Client、PromptBuilder、AIDecisionEngine |
| `data` | Java | Room 实体、DAO、数据库 |
| `voice` | Kotlin | 语音模块（预留） |
| `personas` | assets | 12 种人设 JSON + Prompt 模板 MD |
| `app` | Kotlin | UI 层（Compose Screen + ViewModel + DI） |
| 数据库 | **Room (SQLite)** | 游戏存档、配置、回放 |
| 语音输入 | Android SpeechRecognizer | 实时语音转文字 |
| 语音播放 | ExoPlayer | 播放 AI 语音 |
| 音频录制 | AudioRecord | 录制玩家语音 |
| 序列化 | Gson / Kotlinx Serialization | JSON 处理 |
| 依赖注入 | Hilt | 模块化管理 |

#### Game Engine（Java 模块）

| 子模块 | 职责 |
|---|---|
| `RoleAllocator` | 角色随机分配、板型配置 |
| `GameStateMachine` | 游戏状态流转（夜晚→天亮→发言→投票→判定） |
| `RuleEngine` | 规则判定（胜负、技能合法性、顺序） |
| `VoteSystem` | 投票统计、平票处理 |
| `AIDecisionEngine` | AI 夜间决策（刀人/查验/守护/救人/毒人） |
| `AISpeechGenerator` | AI 发言文本生成（组装 prompt + 调用 LLM） |
| `PromptBuilder` | Prompt 模板管理与组装 |
| `ConversationMemory` | 对话历史管理与压缩 |

#### AI Service（网络层）

| 子模块 | 职责 |
|---|---|
| `LLMClient` | 智谱 GLM-4.7 API 调用客户端（thinking + Bearer 认证） |
| `TTSClient` | TTS API 调用（mimo-v2-tts） |
| `ApiConfig` | API Key 和模型配置管理 |
| `RequestQueue` | 请求队列管理（限流、重试） |

### 4.3 模块项目结构

```
werewolf-project/
├── app/                          # Android App 主模块
│   ├── src/main/java/
│   │   └── com/werewolf/app/
│   │       ├── ui/               # Compose UI 页面
│   │       ├── viewmodel/        # ViewModel 层
│   │       ├── di/               # Hilt 依赖注入
│   │       └── WerewolfApp.kt
│   └── build.gradle.kts
│
├── engine/                       # 游戏引擎（纯 Java）
│   ├── src/main/java/
│   │   └── com/werewolf/engine/
│   │       ├── model/            # 数据模型
│   │       │   ├── Game.java
│   │       │   ├── Player.java
│   │       │   ├── Role.java
│   │       │   ├── BoardConfig.java
│   │       │   ├── AIPersona.java
│   │       │   └── Speech.java
│   │       ├── core/             # 核心逻辑
│   │       │   ├── GameStateMachine.java
│   │       │   ├── RuleEngine.java
│   │       │   ├── VoteSystem.java
│   │       │   └── RoleAllocator.java
│   │       ├── ai/               # AI 决策
│   │       │   ├── AIDecisionEngine.java
│   │       │   ├── AISpeechGenerator.java
│   │       │   └── PromptBuilder.java
│   │       └── memory/           # 对话记忆
│   │           ├── ConversationMemory.java
│   │           └── ConversationCompressor.java
│   └── build.gradle.kts
│
├── ai-service/                   # AI 网络服务层
│   ├── src/main/java/
│   │   └── com/werewolf/ai/
│   │       ├── LLMClient.java
│   │       ├── TTSClient.java
│   │       ├── ApiConfig.java
│   │       └── RequestQueue.java
│   └── build.gradle.kts
│
├── data/                         # 数据层
│   ├── src/main/java/
│   │   └── com/werewolf/data/
│   │       ├── db/               # Room 数据库
│   │       ├── repository/       # 仓库层
│   │       └── entity/           # 实体类
│   └── build.gradle.kts
│
├── voice/                        # 语音模块
│   ├── src/main/java/
│   │   └── com/werewolf/voice/
│   │       ├── SpeechToText.java  # 语音识别
│   │       ├── TextToSpeech.java  # 语音合成播放
│   │       └── AudioRecorder.java # 录音
│   └── build.gradle.kts
│
├── personas/                     # AI 人设资源
│   └── src/main/assets/
│       ├── personas/             # 12 个 JSON 人设文件
│       │   ├── xiaohu.json
│   │   │   ├── laoshi.json
│   │   │   └── ...
│       └── prompt_templates/     # Prompt 模板
│           ├── speech_generation.md
│           ├── night_wolf.md
│           ├── night_seer.md
│           └── ...
│
└── settings.gradle.kts
```

---

## 5. 界面设计

### 5.1 页面结构（已实现）

```
首页 HomeScreen
├── 🎮 开始游戏 → GameConfigScreen → GameScreen
├── 👁️ 观战模式 → SpectatorConfigScreen → SpectatorScreen
├── 📖 角色 → RoleGuideScreen
├── 📊 战绩 → GameStatsScreen
├── 🎭 人设 → PersonaEditorScreen
└── ⚙️ 设置 → SettingsScreen
```

### 5.2 已实现页面清单

| 页面 | 文件 | 功能 |
|---|---|---|
| HomeScreen | `HomeScreen.kt` | 首页导航（开始/观战/角色/战绩/人设/设置） |
| GameConfigScreen | `GameConfigScreen.kt` | 选人数 + 守卫/白痴 + LLM 准入检查 |
| GameScreen | `GameScreen.kt` | 主游戏界面（消息流 + 输入 + 阶段指示 + 存档 + 语音输入） |
| SpectatorConfigScreen | `SpectatorScreen.kt` | 观战配置（人数 + 守卫/白痴 + LLM 准入检查） |
| SpectatorScreen | `SpectatorScreen.kt` | 观战模式（消息流 + 速度控制 0.5x~5x） |
| RoleGuideScreen | `RoleGuideScreen.kt` | 7 角色技能 + 攻略 Tips |
| GameStatsScreen | `GameStatsScreen.kt` | 战绩总览 + 按角色统计 + 历史对局（Room 数据） |
| ReplayScreen | `ReplayScreen.kt` | 对局回放（从 Room 读取真实夜晚/发言/投票记录） |
| PersonaEditorScreen | `PersonaEditorScreen.kt` | 12 人设编辑（名字/性格/风格/数值滑块 → SharedPreferences） |
| SettingsScreen | `SettingsScreen.kt` | LLM Key + TTS Key 分开配置 + 独立测试连接 + Room 持久化 |

### 5.3 ViewModel 清单

| ViewModel | 注入依赖 | 职责 |
|---|---|---|
| GameViewModel | Context, Engine, AI, TTS, Recorder, DAO, SaveManager | 主游戏流程控制 |
| SpectatorViewModel | Engine, AI, TTS | 全 AI 观战流程 |
| GameStatsViewModel | GameRepository | 战绩查询（Room） |
| ReplayViewModel | GameDao | 回放数据加载（Room） |
| SettingsViewModel | ApiConfig, LLMClient, TTSClient, GameDao | 配置读写 + LLM/TTS 测试 |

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

### 5.2 游戏配置页

```
┌─────────────────────────────────────┐
│ ← 返回        新建游戏                │
├─────────────────────────────────────┤
│                                     │
│ 玩家人数                             │
│ ┌──┐ ┌──┐ ┌──┐ ┌──┐               │
│ │6 │ │9 │ │10│ │12│               │
│ └──┘ └──┘ └──┘ └──┘               │
│  ↑ 选中                              │
│                                     │
│ 当前板型：6人局                       │
│ 2狼 1预言家 1女巫 1猎人 1平民        │
│                                     │
│ 你的角色                             │
│ ┌─────────────────────────┐        │
│ │ 🎲 随机分配              │        │
│ └─────────────────────────┘        │
│                                     │
│ AI 人设分配                          │
│ ┌─────────────────────────┐        │
│ │ 🎲 随机  /  ✏️ 自选       │        │
│ └─────────────────────────┘        │
│                                     │
│      [ 🐺 开始游戏 ]                 │
└─────────────────────────────────────┘
```

### 5.3 游戏主界面（6人局）

```
┌─────────────────────────────────────┐
│ 🐺 第3轮 · 白天 · 自由发言          │
│ 存活：4人   出局：2人                │
├─────────────────────────────────────┤
│                                     │
│  ┌───┐  ┌───┐  ┌───┐  ┌───┐      │
│  │ 🦊 │  │ 🐻 │  │ 🐰 │  │ 👤 │      │
│  │ 小狐│  │ 老实│  │ 小兔│  │ 你  │      │
│  │ ✅ │  │ ✅ │  │ ⚰️ │  │ ✅ │      │
│  └───┘  └───┘  └───┘  └───┘      │
│                                     │
├─────────────────────────────────────┤
│                                     │
│ 💬 发言记录                          │
│ ┌─────────────────────────────────┐ │
│ │ 🦊 小狐狸说：                    │ │
│ │ "我觉得小猫很可疑，她上一轮..."  │ │
│ │ 🎙️ ▶ 0:15          [00:45]     │ │
│ ├─────────────────────────────────┤ │
│ │ 🐻 老实人说：                    │ │
│ │ "我同意小狐狸的分析，数据上..."  │ │
│ │ 🎙️ ▶ 0:22          [01:10]     │ │
│ ├─────────────────────────────────┤ │
│ │ 🐰 小白兔说：                    │ │
│ │ "呜呜，我觉得大家都好可疑..."    │ │
│ │ 🎙️ ▶ 0:18          [01:35]     │ │
│ ├─────────────────────────────────┤ │
│ │ 👤 轮到你发言了！                │ │
│ │                                 │ │
│ └─────────────────────────────────┘ │
│                                     │
├─────────────────────────────────────┤
│                                     │
│  ┌───────────────────────────────┐  │
│  │     🎤 按住说话                │  │
│  └───────────────────────────────┘  │
│                                     │
│  ┌────────────────┐ ┌───────────┐  │
│  │  ⌨️ 切换文字输入 │ │  ⏭️ 跳过  │  │
│  └────────────────┘ └───────────┘  │
│                                     │
└─────────────────────────────────────┘
```

### 5.4 投票界面

```
┌─────────────────────────────────────┐
│ ⚖️ 投票 · 选出你认为的狼人           │
├─────────────────────────────────────┤
│                                     │
│  ┌─────────┐  ┌─────────┐         │
│  │  🦊     │  │  🐻     │         │
│  │  小狐狸  │  │  老实人  │         │
│  │ 当前: 1票│  │ 当前: 0票│         │
│  │ [投TA]  │  │ [投TA]  │         │
│  └─────────┘  └─────────┘         │
│                                     │
│  ┌─────────┐                        │
│  │  🚫     │                        │
│  │  弃权    │                        │
│  │ [投TA]  │                        │
│  └─────────┘                        │
│                                     │
│ ⏳ 倒计时: 00:30                    │
│                                     │
└─────────────────────────────────────┘
```

### 5.5 设置界面

```
┌─────────────────────────────────────┐
│ ← 返回        ⚙️ 设置               │
├─────────────────────────────────────┤
│                                     │
│ 🤖 AI 模型配置                       │
│                                     │
│ LLM 模型                            │
│ ┌─────────────────────────────────┐ │
│ │ 模型 ID                         │ │
│ 🤖 大模型（LLM）— 必填               │
│ 模型：glm-4.7（智谱 AI）              │
│ ┌─────────────────────────────────┐ │
│ │ 智谱 API Key                    │ │
│ │ ••••••••••••••••                │ │
│ └─────────────────────────────────┘ │
│ [ 🔗 测试 LLM 连接 ]                │
│                                     │
│ 🔊 语音合成（TTS）— 可选             │
│ 模型：mimo-v2-tts（小米 Mimo）       │
│ ┌─────────────────────────────────┐ │
│ │ 小米 Mimo API Key               │ │
│ │ ••••••••••••••••                │ │
│ └─────────────────────────────────┘ │
│ [ 🔊 测试 TTS 连接 ]                │
│                                     │
│ [ 💾 保存配置 ]                      │
│                                     │
│ ───────────────────────             │
│                                     │
│ 🎮 游戏设置                          │
│                                     │
│ AI 发言速度    ████████░░ 快        │
│ 超时自动投票    ✅ 开启              │
│ 狼人私聊可见    ❌ 关闭              │
│ 回放保存       ✅ 开启              │
│ 语音模式       ✅ 语音+文字         │
│                                     │
│ ───────────────────────             │
│                                     │
│ 📱 关于                              │
│ 版本: 1.0.0                         │
│                                     │
└─────────────────────────────────────┘
```

---

## 6. LLM 调用设计

### 6.1 AI 发言 Prompt

```markdown
# System Prompt
你是狼人杀游戏中的一名玩家，名叫「{name}」。
你的性格：{personality}
你的发言风格：{speech_style}

## 你的身份
- 角色：{role}
- 阵营：{camp}
- {role_instructions}

## 当前游戏状态
- 板型：{board_config}
- 存活玩家：{alive_players}
- 已出局：{dead_players}
- 阶段：{phase}
- 轮次：第{round}轮

## 历史发言（按时间顺序）
{conversation_history}

## 你的秘密信息
{secret_info}

## 规则
- 发言长度：{min_words}-{max_words} 字
- 不要暴露你是 AI
- 保持角色一致性
- {role_specific_rules}

现在轮到你发言：
```

### 6.2 AI 夜间决策 Prompt

```markdown
你是狼人杀中的「{role}」，名叫「{name}」。

## 当前状态
{game_state}

## 你的秘密
{secret_info}

## 任务
{night_task}

请输出你的决策（JSON 格式）：
{
  "target": "玩家ID",
  "reason": "简短理由"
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
  │  model_id: "glm-5-flash"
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
    died_reason     TEXT,                 -- 'killed' / 'voted' / 'poisoned' / 'shot'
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

-- AI 人设（支持用户自定义）
CREATE TABLE ai_persona (
    id              TEXT PRIMARY KEY,
    name            TEXT NOT NULL,
    emoji           TEXT NOT NULL,
    personality     TEXT NOT NULL,       -- JSON
    voice_id        TEXT,
    is_custom       INTEGER DEFAULT 0
);
```

---

## 8. 关键流程详细设计

### 8.1 创建游戏流程

```
1. 选择板型 → 6/9/10/12 人
2. 选择真人角色 → 随机 / 自选
3. 分配 AI 人设 → 随机 / 自选（确保不重复）
4. 分配角色 → 随机洗牌
5. 初始化 GameState
6. [仅 12 人局] 进入首日警长竞选
   - 所有玩家可参与竞选
   - AI 玩家由 LLM 根据人设性格 + 当局角色身份决策是否竞选
   - 竞选者发言 → 全员投票 → 选出警长
7. 进入首夜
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
  │    如果目标被守卫守护 → 无人死亡（守中，非空刀）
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
玩家死亡（被刀/被票/被毒/被开枪）
  │
  ├─ 遗言阶段
  │    出局者发表遗言（语音/文字）
  │
  ├─ 猎人开枪判定
  │    如果死者是猎人且非被毒杀
  │    → 猎人选择带走一人
  │    → 被带走者也进入遗言 + 警徽处理
  │
  └─ 警徽处理（仅 12 人局且死者持有警徽）
       ├─ 移交警徽 → 选择一名存活玩家继承
       └─ 撕毁警徽 → 本局不再有警长
```

### 8.3 AI 发言生成时序

```
轮到 AI 玩家发言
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
│   流式返回文本    │
└────────┬─────────┘
         ▼
┌──────────────────┐
│ 3. 并行处理       │
│  ├─ 文字 → UI    │ ← 实时显示
│  └─ 文本 → TTS   │ ← mimo-v2-tts
└────────┬─────────┘
         ▼
┌──────────────────┐
│ 4. 语音流式播放   │ ← 边生成边播放
└──────────────────┘
```

### 8.4 真人玩家发言

```
方式 A：语音输入
  ┌──────────────┐
  │ 按住录音按钮   │
  │ AudioRecord   │
  └──────┬───────┘
         ▼
  ┌──────────────┐
  │ STT 识别     │ ← Android SpeechRecognizer
  │ 生成文字      │
  └──────┬───────┘
         ▼
  ┌──────────────┐
  │ 文字 → TTS   │ ← 可选：用统一语音播报
  │ 或播放原声    │
  └──────────────┘

方式 B：文字输入
  ┌──────────────┐
  │ 键盘输入文字   │
  └──────┬───────┘
         ▼
  ┌──────────────┐
  │ 文字 → TTS   │ ← 可选：合成语音
  │ 直接显示文字   │
  └──────────────┘
```

---

## 9. 性能与成本

### 9.1 LLM 调用优化

| 策略 | 说明 | 效果 |
|---|---|---|
| Prompt 缓存 | system prompt 固定部分复用 | 省 token ~30% |
| 历史压缩 | 超长历史做摘要 | 省 token ~40% |
| 并行推理 | 夜间 AI 同时决策 | 时间 -50% |
| 流式输出 | 边想边说 | 体感延迟低 |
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
- [x] 12 个预置人设 JSON + 12 种 Prompt 模板
- [x] LLM 调用链异常安全：catch Exception + 降级发言

### Phase 2 — 完善体验 ✅

- [x] 支持 6 / 9 / 10 / 12 人局
- [x] 12 人局守卫/白痴选择
- [x] 角色图鉴 + 战绩统计 + 对局回放（Room）
- [x] 全角色引擎实现：守卫/白痴/猎人/警长
- [x] 狼人夜间私聊 + 全 AI 观战模式
- [x] 警长竞选 + PK 流程

### Phase 3 — 打磨上线 ✅

- [x] UI 统一：消息气泡 + 状态栏 + 阶段指示 + 按钮样式
- [x] TTS 语音播报 + 语音输入
- [x] 人设编辑持久化 + 存档/读档
- [x] 游戏录制（Room 回放数据）
- [x] 应用图标 + LLM/TTS 准入检查
- [ ] 签名打包发布

### Bug 修复记录（12 个）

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
| 12 | 设置按钮样式不统一 | Button 高度48dp 统一 |

### 已知局限（后续迭代）

- 警长竞选真人投票简化为自动参选
- PK 投票流程简化
- 存档/读档代码可用但未暴露首页入口
- 人设编辑需新开游戏生效
- 语音输入依赖系统 Google 语音识别

---

## 11. 风险与对策

| 风险 | 影响 | 对策 |
|---|---|---|
| LLM API 延迟高 | AI 发言等待时间长 | 流式输出 + 思考动画 + 超时降级（模板发言） |
| LLM API 不稳定 | 游戏卡死 | 重试机制 + 本地降级方案 |
| AI 发言同质化 | 长期玩无聊 | 人设差异化 prompt + 定期更新人设 |
| 语音合成延迟 | 体验差 | 异步生成 + 先显示文字 |
| API Key 泄露风险 | 用户损失 | 仅本地存储，不上传任何服务器 |
| Token 消耗快 | 用户费用高 | 长度控制 + 历史压缩 + 提示消耗量 |
| 12 人轮流发言耗时长 | 玩家等得烦 | AI 发言并行生成 + 可跳过语音直接看文字 |
| 6 人局节奏太快体验差 | 好人信息不足 | 6 人局适当延长讨论时间 + AI 发言信息量更大 |
| 复盘数据体积大 | 占存储空间 | 仅记录文字操作，不存语音，体积极小 |

---

## 12. 设计自查（v1.1）

### ✅ 游戏规则 — 全部实现

- **板型**：6/9/10/12 人局全部支持，守卫/白痴选择
- **女巫**：每晚一瓶药 + 12人首夜不可自救 ✅
- **猎人/守卫/白痴**：全部引擎层实现 ✅
- **夜间顺序**：守卫→狼人→预言家→女巫 ✅
- **投票+PK**：投票统计+平票PK+仍平票无人出局 ✅
- **警长**：12人首日竞选+1.5票+移交警徽 ✅

### ✅ AI 系统 — 全部实现 + 异常安全

- **发言/夜间/投票**：全部调 LLM + 降级文案 ✅
- **Prompt 模板**：assets 加载 + {{variable}} ✅
- **12 种人设**：内置 + SharedPreferences 编辑 ✅
- **异常安全**：LLMClient catch Exception + AIDecisionEngine 全方法 try-catch ✅

### ✅ 设置 + 准入 — 全部实现

- **LLM 配置**：智谱 GLM-4.7 Key + 测试连接 ✅
- **TTS 配置**：小米 MiMo Key + 测试连接（填了Key才显示） ✅
- **准入逻辑**：LLM 必须测试通过 + TTS 填了Key必须测试通过 ✅
- **Room 持久化**：配置/战绩/回放 全部 ✅

### ✅ 数据持久化 — 全部实现

- **配置**：Room user_config ✅
- **战绩**：Room game_session ✅
- **回放**：Room night_action / speech_record / vote_record ✅
- **人设**：SharedPreferences JSON ✅

### ✅ 语音 — 全部实现

- **TTS 播报**：TTSPlayer + MediaPlayer ✅
- **语音输入**：SpeechRecognizer + 🎤 ✅

### ⚠️ 已知局限

- 警长竞选真人投票简化
- PK 投票流程简化
- 存档 UI 未暴露
- 人设编辑需新开游戏生效

---

*方案 v1.1 · 小虾 🦐 · 2026-03-27*

---

## 13. 版本管理规范

### 版本号规则
- 格式：`主版本.次版本.修订号`（如 `1.0.0`）
- 每次更新 app 时 **修订号 +0.0.1**（如 1.0.0 → 1.0.1 → 1.0.2）
- 重大功能变更或架构调整时次版本 +0.1.0
- 版本号同时更新两处：
  1. `app/build.gradle.kts` 中的 `versionName`
  2. `design.md` 第 691 行的版本号

### 更新日志
- 所有 bug 修复和功能更新记录在 `CHANGELOG.md`（项目根目录）
- 每个版本一个章节，包含：Bug 修复、功能优化、改动文件列表
- 日期格式：`YYYY-MM-DD`
