# AI 狼人杀（Android 单机）

> 一个纯单机的 AI 狼人杀 Android 应用：1 个真人 + N 个 AI 对战，也可以全 AI 观战。AI 的推理、发言与语音由你自己配置的大模型 / TTS 服务驱动，其余全部在本机离线运行。

当前版本：**v1.1.0**（见 [CHANGELOG.md](CHANGELOG.md)）

---

## 功能一览

| 模块 | 说明 |
|---|---|
| 单人模式 | 1 个真人玩家 + 若干 AI 玩家，AI 彼此讨论、投票、使用技能 |
| 观战模式 | 全 AI 对局，上帝视角观战；支持 1x / 1.5x / 2x / 3x 倍速与「跳过语音」 |
| 板型 | 6 / 9 / 10 / 12 人四种板型；12 人局第 4 神在「守卫 / 白痴」二选一（12 人局同时加入警长竞选） |
| 角色 | 狼人、狼王、预言家、女巫、猎人、守卫、白痴、平民；含首夜出局遗言、警长竞选与警徽流转、平票 PK 发言 |
| AI 人设 | 12 套内置人设（性格/发言风格/数值倾向），可在「人设」页自定义 |
| 语音 | TTS 逐句合成播报，与文字显示顺序同步；白天/黑夜 8-bit 风格 BGM，对局内可分别调节音量 |
| 战绩与回放 | 对战记录、按角色统计、逐回合回放（夜晚行动 / 发言 / 投票） |
| 设置 | 多服务商预设（阿里云 Token Plan / 小米 Token Plan / 自定义）、LLM 与 TTS 独立测试、显示与动效开关（减少动态效果 / 低性能模式） |
| 数据 | 全部本地存储（Room + SharedPreferences），无账号、无云端同步 |

### 页面流程

```
SplashScreen
└── HomeScreen
    ├── 开始游戏 → GameConfigScreen → BoardConfigScreen → RoleRevealScreen → GameScreen
    ├── 观战模式 → GameConfigScreen(isSpectator=true) → GameScreen（全 AI 观战分支）
    ├── 游戏规则 → RoleGuideScreen
    ├── 战绩     → GameStatsScreen → ReplayScreen
    ├── 人设     → PersonaEditorScreen
    └── 设置     → SettingsScreen
```

## 技术栈

- **语言 / UI**：Kotlin + Jetpack Compose（Material 3），Navigation Compose，ViewModel + StateFlow
- **架构**：多模块 Gradle 工程，Hilt 依赖注入，KSP
- **本地存储**：Room（配置 / 战绩 / 回放）、SharedPreferences（人设、音量与动效偏好）
- **网络**：OkHttp（仅用于调用用户在设置中配置的 LLM / TTS API）
- **构建**：Gradle 8.13（wrapper）、Android Gradle Plugin，`compileSdk / targetSdk 36`，`minSdk 26`，JDK 17

## 项目结构

```
werewolf-project/
├── app/           Android 应用（Compose 界面、ViewModel、DI、导航）
├── engine/        规则引擎（Java）：状态机、角色分配、夜晚行动、投票系统、规则判定
├── ai-service/    大模型与语音服务（Java）：LLMClient、TTSClient、Prompt 组装、模型列表、ApiConfig
├── data/          Room 数据库：实体（对局/玩家/发言/投票/夜晚行动/警徽/配置）与 DAO
├── voice/         空模块占位（语音播放实际在 app 内实现）
├── personas/      12 套 AI 人设 JSON 与各阶段 Prompt 模板（assets）
├── docs/          审查报告与历史方案
├── design.md      完整设计方案（规则 / 架构 / 界面 / 数据模型 / 流程）
├── CHANGELOG.md   版本更新日志
└── build.gradle.kts / settings.gradle.kts / gradle/
```

## 快速开始

### 环境要求

- JDK 17
- Android SDK（Platform 36、Build-Tools、Platform-Tools）
- 一台 Android 8.0（API 26）及以上设备或模拟器

### 构建

```bash
# 1. 指定 SDK 位置（或用 ANDROID_HOME 环境变量）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 2. 编译调试包
./gradlew :app:assembleDebug

# 产物：app/build/outputs/apk/debug/app-debug.apk
```

Windows 下若默认 Java 不是 17，可先设置 `JAVA_HOME` 指向 JDK 17 再执行 `./gradlew`。

### 安装

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
# 或指定设备（USB / 无线调试）
adb -s <device-id> install -r app/build/outputs/apk/debug/app-debug.apk
```

### 首次使用：配置模型

应用启动后进入 **设置**，填写任意一个服务商的配置并测试通过，才能开始游戏：

1. 选择服务商预设（阿里云 Token Plan / 小米 Token Plan）或「自定义第三方提供商」；
2. 填入 **API Key**，点击「获取模型」选择 Model ID（获取失败可手动填写），必要时改 API URL；
3. 点击「测试连接」直到显示 *已验证*；需要语音播报时同样配置 TTS 并测试通过。

> API Key 只保存在本机 Room 数据库，不会上传到任何第三方服务器；应用唯一的联网行为就是用你的 Key 请求你自己填写的 LLM / TTS 接口地址。

## 文档

- [design.md](design.md) — 设计方案（规则、AI 系统、架构、界面、数据模型、关键流程）
- [CHANGELOG.md](CHANGELOG.md) — 版本更新日志
- [docs/plans/2026-12-29-ui-optimization-plan.md](docs/plans/2026-12-29-ui-optimization-plan.md) — v1.1.0 界面优化方案
- [code-review-report.md](code-review-report.md) — 代码审查报告

## 版本记录

版本号规则见 `design.md` 第 13 节：每次更新修订号 +0.0.1，重大功能或架构调整次版本 +0.1.0。

| 版本 | 日期 | 要点 |
|---|---|---|
| v1.1.0 | 2026-12-29 | 界面与动效全面优化：设计系统实色化、设置保存事务化、四态加载与错误处理、无障碍语义与减少动态效果、性能（计时拆分/动画下沉绘制层）、edge-to-edge 与系统栏图标自适应、清理死代码 |
| v1.0.9 | 2026-12-26 | 发言文字与语音同步、观战倍速与跳过语音、8-bit 风格 BGM |
| v1.0.8 | 2026-12-26 | 观战视角选择、修复观战存档、TTS 串行队列、对局计时 |

更早版本见 [CHANGELOG.md](CHANGELOG.md)。
