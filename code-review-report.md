# AI 狼人杀项目 — 代码审查报告

> 审查日期：2026-05-07
> 审查范围：engine、ai-service、app（ViewModel）核心模块
> 审查人：AI Assistant

---

## 执行摘要

经过全面代码审查，发现 **5 个严重问题**、**4 个中等问题**、**3 个建议**。最严重的问题集中在：
1. **GameViewModel 中狼人夜间决策缺少超时保护**（可能导致游戏卡死）
2. **GameEngine 中角色分配器存在越界风险**（特定条件下崩溃）
3. **PK 投票流程中真人投票后未正确重置等待状态**（导致游戏流程中断）
4. **女巫首夜自救限制未在真人操作路径中强制执行**（规则漏洞）
5. **TTSPlayer 临时文件泄漏**（磁盘空间持续增长）

---

## 严重问题（🔴 必须修复）

### 🔴 Issue 1: 狼人夜间 AI 讨论缺少超时保护

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：`handleWolfNight()` 方法，第 260-268 行

**问题描述**：
AI 狼人之间的私聊讨论调用 `aiEngine.generateSpeech()` 时**没有 `withTimeoutOrNull` 保护**：

```kotlin
for (wolf in wolves) {
    if (wolf.isHuman) continue
    val persona = personas[wolf.personaId] ?: continue
    try {
        val result = withContext(Dispatchers.IO) {  // ❌ 缺少 withTimeoutOrNull
            aiEngine.generateSpeech(persona, wolf, engine.state, ...)
        }
        addWolfChat(persona.name, persona.emoji, result.content)
    } catch (_: Exception) {
        addWolfChat(persona.name, persona.emoji, "我觉得随便刀一个都行...")
    }
}
```

**影响**：如果 LLM API 响应超时或挂起，整个游戏流程会**永久阻塞**，用户只能强制退出应用。

**修复建议**：
```kotlin
val result = withTimeoutOrNull(30_000) {
    withContext(Dispatchers.IO) {
        aiEngine.generateSpeech(persona, wolf, engine.state, ...)
    }
}
if (result != null) {
    addWolfChat(persona.name, persona.emoji, result.content)
} else {
    addWolfChat(persona.name, persona.emoji, "我觉得随便刀一个都行...")
}
```

---

### 🔴 Issue 2: RoleAllocator.allocateWithFixedRole 存在越界风险

**文件**：`engine/src/main/java/com/werewolf/engine/core/RoleAllocator.java`
**位置**：`allocateWithFixedRole()` 方法，第 33-46 行

**问题描述**：
```java
public List<Role> allocateWithFixedRole(BoardConfig config, Role humanRole) {
    List<Role> allRoles = new ArrayList<>(config.getRoles());
    allRoles.remove(humanRole);  // ❌ 只移除第一个匹配项
    Collections.shuffle(allRoles);
    allRoles.add(0, humanRole);  // 真人角色放第一个位置
    return allRoles;
}
```

当板型中有**多个相同角色**（如多个狼人、多个平民）时，`allRoles.remove(humanRole)` 只会移除**第一个**匹配项。如果真人角色是狼人，剩余角色列表中仍有狼人，但真人被固定在位置 0，其他角色随机分配。这本身逻辑正确，但存在以下问题：

1. **如果 `humanRole` 在板型中不存在**：`remove()` 不做任何事，结果列表多出一个角色（原板型角色数 + 1），导致后续 `newGame()` 中玩家数量与角色数量不匹配。
2. **如果 `humanRole` 参数为 null**：`remove(null)` 在 Java 中会尝试移除 null 元素，如果列表中没有 null 则不做任何事，但后续 `add(0, null)` 会导致玩家角色为 null。

**影响**：可能导致数组越界、NullPointerException，或角色分配错误。

**修复建议**：
```java
public List<Role> allocateWithFixedRole(BoardConfig config, Role humanRole) {
    if (humanRole == null) {
        throw new IllegalArgumentException("humanRole 不能为 null");
    }
    List<Role> allRoles = new ArrayList<>(config.getRoles());
    if (!allRoles.contains(humanRole)) {
        throw new IllegalArgumentException("板型中不包含指定角色: " + humanRole);
    }
    allRoles.remove(humanRole);
    Collections.shuffle(allRoles);
    allRoles.add(0, humanRole);
    return allRoles;
}
```

---

### 🔴 Issue 3: PK 投票后 processPKVotes 未重置 waitingForHuman

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：`submitVote()` 方法，第 1100-1112 行

**问题描述**：
当处于 `PK_VOTING` 阶段时，真人投票后调用 `processPKVotes()`：

```kotlin
if (engine.state.currentPhase == GameState.Phase.PK_VOTING) {
    val pkIndices = engine.state.pkCandidates ?: emptyList()
    val pkCandidates = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive() }
    processPKVotes(allVotes, pkCandidates)
}
```

在 `processPKVotes()` 中（第 1366-1456 行），如果 PK 投票结果**不是平票**且**有出局者**，会检查狼王带走、猎人开枪等逻辑。但如果这些逻辑**没有触发**（如出局者是平民），方法末尾会调用 `engine.advancePhase()`，但**没有显式重置 `waitingForHuman = false`**。

虽然 `submitVote()` 开头设置了 `waitingForHuman = false`，但如果 `processPKVotes()` 内部因为猎人开枪等原因重新设置了 `waitingForHuman = true`，流程是正确的。但如果**没有触发任何特殊逻辑**，`waitingForHuman` 保持 `false`，`resumeGameLoop()` 被调用，这看起来正确。

**真正的问题**：在 `processPKVotes()` 第 1450 行 `engine.advancePhase()` 之后，如果游戏没有结束，会回到 `submitVote()` 的 `if (!waitingForHuman && !engine.state.isGameOver)` 判断，此时应该继续游戏。但 `processPKVotes()` 中**白痴翻牌、狼王带走、猎人开枪**等逻辑都**没有提前 return**，而是继续执行到方法末尾。如果同时触发多个条件（如出局者既是白痴又是猎人——不可能，但如果是狼王+猎人也不可能），逻辑会混乱。

**更关键的问题**：`processPKVotes()` 中处理狼王带走和猎人开枪后，**没有检查游戏是否结束就直接 `engine.advancePhase()`**。如果在狼王带走或猎人开枪后游戏已经结束，`advancePhase()` 会把阶段从 `GAME_OVER` 推进到其他阶段，覆盖游戏结束状态。

**影响**：游戏结束状态被覆盖，可能导致游戏无法正确结束。

**修复建议**：
在 `processPKVotes()` 中，每次触发特殊逻辑（狼王带走、猎人开枪）后，立即检查游戏是否结束：

```kotlin
// 检查狼王带走
if (votedOut.role == Role.WOLF_KING && ...) {
    // ... 处理狼王带走 ...
    if (engine.state.isGameOver) {
        handleGameOver()
        return
    }
}

// 检查猎人
if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
    // ... 处理猎人开枪 ...
    if (engine.state.isGameOver) {
        handleGameOver()
        return
    }
}

// 检查游戏结束
if (engine.state.isGameOver) {
    handleGameOver()
    return
}

engine.advancePhase()
```

---

### 🔴 Issue 4: 女巫首夜自救限制未在真人操作路径强制执行

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：`onHumanWitchSave()` 方法，第 1545-1561 行

**问题描述**：
```kotlin
fun onHumanWitchSave(targetIndex: Int) {
    viewModelScope.launch {
        // ...
        val success = engine.witchSave(targetIndex)
        if (success) {
            addSystemMessage("💚", "你救了 ${targetIndex}号")
        } else {
            addSystemMessage("❌", "无法救人")
        }
        // ...
    }
}
```

`engine.witchSave(targetIndex)` 内部会调用 `NightActionHandler.processWitchSave()`，该方法检查了 `witchSaveAvailableRound1`（12人局首夜不可自救）。但**真人玩家在 UI 上仍然可以选择自己作为目标**，只是操作会失败（返回 false）。

**影响**：用户体验差，真人玩家不理解为什么救自己失败。更糟的是，如果 `engine.witchSave()` 的实现有 bug，可能允许首夜自救。

**修复建议**：
在 `onHumanWitchSave()` 中提前检查并给出明确提示：

```kotlin
fun onHumanWitchSave(targetIndex: Int) {
    viewModelScope.launch {
        val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
        if (!human.isAlive) return@launch
        
        // 12人局首夜不可自救
        if (currentBoardSize == 12 && engine.state.currentRound == 1 && targetIndex == human.playerIndex) {
            addSystemMessage("❌", "12人局首夜女巫不能自救")
            return@launch
        }
        
        val success = engine.witchSave(targetIndex)
        // ...
    }
}
```

---

### 🔴 Issue 5: TTSPlayer 临时文件泄漏

**文件**：`app/src/main/java/com/werewolf/app/service/TTSPlayer.kt`
**位置**：`speakAsync()` 方法

**问题描述**：
`TTSPlayer` 在 `prepareAsync()` 和 `setOnErrorListener` 中都有清理临时文件的逻辑，但以下场景会导致泄漏：

1. **Activity/Fragment 被销毁时**：如果 TTS 正在播放，MediaPlayer 可能还在持有文件引用，但 `TTSPlayer` 没有 `release()` 方法在生命周期结束时调用。
2. **快速连续调用 `speakAsync()`**：如果前一次播放还没完成就调用新的 `speakAsync()`，旧的 `tempFile` 可能没有被清理。
3. **应用崩溃时**：临时文件永远不会被清理。

**影响**：磁盘空间持续增长，可能导致存储空间不足。

**修复建议**：
1. 添加 `release()` 方法，在 Activity/Fragment `onDestroy()` 时调用
2. 在 `speakAsync()` 开始时清理上一次的临时文件
3. 使用应用私有缓存目录，并定期清理

```kotlin
fun release() {
    try {
        mediaPlayer?.release()
        mediaPlayer = null
        currentTempFile?.delete()
        currentTempFile = null
    } catch (_: Exception) {}
}
```

---

## 中等问题（🟡 建议修复）

### 🟡 Issue 6: GameViewModel 中多处 `engine.state` 直接访问可能 NPE

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：多个方法

**问题描述**：
`GameViewModel` 中大量方法直接访问 `engine.state`：

```kotlin
val state = engine.state  // state 可能为 null（游戏未开始时）
```

虽然 `newGame()` 会初始化 `state`，但在以下场景可能为 null：
- `updatePlayingState()` 被意外调用时
- 游戏未开始但 UI 状态更新触发时
- `handleGameOver()` 之后

**影响**：NullPointerException，应用崩溃。

**修复建议**：
在 `updatePlayingState()` 和所有公共方法中添加空检查：

```kotlin
private fun updatePlayingState(...) {
    val state = engine.state ?: run {
        android.util.Log.w("GameVM", "updatePlayingState called but state is null")
        return
    }
    // ...
}
```

---

### 🟡 Issue 7: 观战模式 `startSpectatorGame` 未处理 `humanSeatIndex`

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：`startGame()` 方法，第 163-214 行

**问题描述**：
```kotlin
fun startGame(boardSize: Int, hasGuard: Boolean = true, humanSeatIndex: Int = 1, humanRoleName: String = "VILLAGER") {
    // ...
    humanPlayerIndex = if (humanSeatIndex > 0) humanSeatIndex else -1
    // ...
}
```

当 `humanSeatIndex = -1`（观战模式）时，`engine.newGame(config, -1, fixedHumanRole)` 被调用。在 `GameEngine.newGame()` 中：

```java
for (int i = 0; i < boardConfig.getTotalPlayers(); i++) {
    boolean isHuman = (i + 1 == humanPlayerIndex);  // -1 永远不会匹配
    Player p = new Player(i + 1, isHuman, roles.get(i), null);
    // ...
}
```

这看起来正确（没有人类玩家），但 `GameViewModel` 后续逻辑中多处假设存在人类玩家：

```kotlin
val human = engine.state.players.firstOrNull { it.isHuman }
if (human != null && ...) { ... }
```

这些空检查是有的，但 `humanPlayerIndex` 字段在观战模式下是 `-1`，而某些逻辑可能使用它作为数组索引。

**影响**：潜在的数组越界或逻辑错误。

**修复建议**：
确保所有使用 `humanPlayerIndex` 的地方都检查是否为 -1：

```kotlin
// 在 submitVote 中
val human = engine.state.players.firstOrNull { it.isHuman }
if (human != null && !human.isAlive) return@launch

// 安全使用 humanPlayerIndex
if (humanPlayerIndex > 0) {
    // ...
}
```

---

### 🟡 Issue 8: `VoteSystem.tallyVotes` 中警长投票权重硬编码

**文件**：`engine/src/main/java/com/werewolf/engine/core/VoteSystem.java`
**位置**：`tallyVotes()` 方法，第 28-45 行

**问题描述**：
```java
if (policeChief != null && policeChief.isAlive() && 
    policeChief.getPlayerIndex() == record.getVoterIndex()) {
    voteCount += 1.5;  // 警长投票计 1.5 票
}
```

警长投票权重 `1.5` 是硬编码的，如果未来需要调整（如改为 2 票），需要修改多处代码。

**影响**：可维护性差。

**修复建议**：
提取为常量：

```java
public static final double POLICE_CHIEF_VOTE_WEIGHT = 1.5;
```

---

### 🟡 Issue 9: `GameState` 中的 `winner` 字段与 `isGameOver()` 存在循环依赖

**文件**：`engine/src/main/java/com/werewolf/engine/model/GameState.java`
**位置**：`isGameOver()` 和 `checkGameOver()` 方法，第 144-174 行

**问题描述**：
```java
public boolean isGameOver() {
    if (winner != null) return true;  // 如果 winner 已设置，直接返回 true
    String result = checkGameOver();   // 否则重新计算
    if (result != null) {
        this.winner = result;          // 设置 winner
        return true;
    }
    return false;
}
```

`isGameOver()` 会**修改** `winner` 字段，这是一个副作用。如果 `checkGameOver()` 被多次调用，`winner` 可能被重复设置（虽然值相同，但逻辑上不安全）。

**影响**：如果在多线程环境下（虽然当前是单线程），可能存在竞态条件。

**修复建议**：
将 `winner` 的设置逻辑从查询方法中分离：

```java
public boolean isGameOver() {
    return winner != null || checkGameOver() != null;
}

public String getWinner() {
    if (winner == null) {
        winner = checkGameOver();
    }
    return winner;
}
```

---

## 建议（🟢 可选优化）

### 🟢 Issue 10: `GameViewModel` 中 `messages` 使用 `CopyOnWriteArrayList` 可能性能不佳

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：第 105 行

**问题描述**：
```kotlin
private val messages = CopyOnWriteArrayList<ChatMessage>()
```

`CopyOnWriteArrayList` 每次修改都会复制整个数组。在消息频繁添加的场景下（如 12 人局，每轮 12 条消息），性能开销较大。

**建议**：
使用普通 `ArrayList` + `synchronized` 或 `MutableStateFlow` 管理状态：

```kotlin
private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
```

---

### 🟢 Issue 11: `buildSecretInfo()` 中消息历史使用字符串拼接，效率低

**文件**：`app/src/main/java/com/werewolf/app/viewmodel/GameViewModel.kt`
**位置**：`buildSecretInfo()` 方法，第 1899-1949 行

**问题描述**：
```kotlin
val recentSpeech = messages.filter { !it.isSystem }.takeLast(5)
if (recentSpeech.isNotEmpty()) {
    sb.append("\n近期发言：")
    recentSpeech.forEach { sb.append("\n  ${it.sender}: ${it.content.take(50)}") }
}
```

每次 AI 发言都会调用 `buildSecretInfo()`，每次都遍历 `messages` 列表过滤系统消息。

**建议**：
缓存非系统消息列表，避免重复过滤。

---

### 🟢 Issue 12: `LLMClient` 和 `TTSClient` 中 `ResponseBody` 未关闭

**文件**：`ai-service/src/main/java/com/werewolf/ai/LLMClient.java`
**位置**：`chat()` 和 `chatAsync()` 方法

**问题描述**：
```java
Response response = client.newCall(request).execute();
if (!response.isSuccessful()) {
    throw new IOException("Unexpected code " + response);  // response 未关闭
}
String responseBody = response.body().string();  // body 被读取后 response 未显式关闭
```

OkHttp 的 `Response` 需要显式关闭以释放连接池资源。

**建议**：
使用 try-with-resources：

```java
try (Response response = client.newCall(request).execute()) {
    if (!response.isSuccessful()) {
        throw new IOException("Unexpected code " + response);
    }
    String responseBody = response.body().string();
    // ...
}
```

---

## 修复优先级建议

| 优先级 | 问题 | 原因 |
|---|---|---|
| P0 | Issue 1: 狼人讨论无超时 | 游戏可能永久卡死 |
| P0 | Issue 3: PK 投票游戏结束状态覆盖 | 游戏无法正常结束 |
| P0 | Issue 4: 女巫首夜自救限制 | 规则漏洞 |
| P1 | Issue 2: RoleAllocator 越界 | 潜在崩溃 |
| P1 | Issue 5: TTS 临时文件泄漏 | 磁盘空间持续增长 |
| P1 | Issue 6: engine.state NPE | 应用崩溃 |
| P2 | Issue 7: 观战模式 humanSeatIndex | 逻辑错误 |
| P2 | Issue 8: 警长权重硬编码 | 可维护性 |
| P2 | Issue 9: winner 循环依赖 | 逻辑清晰性 |
| P3 | Issue 10-12 | 性能优化 |

---

## 附录：代码审查检查清单

- [x] 空指针检查
- [x] 数组/列表越界
- [x] 资源泄漏（文件、连接）
- [x] 超时保护
- [x] 并发安全
- [x] 异常处理完整性
- [x] 游戏规则逻辑正确性
- [x] 状态机一致性
- [x] 硬编码魔法数字
- [x] 生命周期管理

---

*报告生成时间：2026-05-07*
