package com.werewolf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.AIDecisionEngine
import com.werewolf.app.service.TTSPlayer
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * 观战模式 ViewModel
 * 全 AI 对局，玩家当上帝视角观看
 */
@HiltViewModel
class SpectatorViewModel @Inject constructor(
    private val engine: GameEngine,
    private val aiEngine: AIDecisionEngine,
    private val ttsPlayer: TTSPlayer,
    private val gameRepository: GameRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<SpectatorUiState>(SpectatorUiState.Idle)
    val uiState: StateFlow<SpectatorUiState> = _uiState.asStateFlow()

    private val messages = mutableListOf<ChatMessage>()
    private var personas: Map<String, AIPersona> = emptyMap()
    private var speedMultiplier = 1.0f

    fun startSpectating(boardSize: Int = 6, hasGuard: Boolean = true) {
        viewModelScope.launch {
            loadPersonas()

            val config = when (boardSize) {
                6 -> BoardConfig.create6Player()
                9 -> BoardConfig.create9Player()
                10 -> BoardConfig.create10Player()
                12 -> BoardConfig.create12Player(hasGuard)
                else -> BoardConfig.create6Player()
            }

            // 全AI游戏，humanPlayerIndex设为1但所有人都是AI
            val state = engine.newGame(config, 1, null)
            // 把"真人"也标记为AI
            state.players.forEach { it.isHuman = false }
            assignPersonas(state)

            messages.clear()
            addSystem("📢", "${boardSize}人局 · 全AI观战模式")
            updateState()

            processPhase()
        }
    }

    fun setSpeed(speed: Float) {
        speedMultiplier = speed
    }

    private suspend fun processPhase() {
        val state = engine.state
        if (state.isGameOver) {
            handleGameOver()
            return
        }

        val phase = state.currentPhase
        when (phase) {
            GameState.Phase.WOLF_NIGHT -> processWolfNight()
            GameState.Phase.GUARD_NIGHT -> processGuardNight()
            GameState.Phase.SEER_NIGHT -> processSeerNight()
            GameState.Phase.WITCH_NIGHT -> processWitchNight()
            GameState.Phase.DAYBREAK -> processDaybreak()
            GameState.Phase.LAST_WORDS -> processLastWords()
            GameState.Phase.DAY_SPEECH -> processDaySpeech()
            GameState.Phase.VOTING -> processVoting()
            GameState.Phase.PK_SPEECH -> processPKSpeech()
            GameState.Phase.PK_VOTING -> processPKVoting()
            GameState.Phase.GAME_OVER -> handleGameOver()
        }
    }

    private suspend fun processWolfNight() {
        addSystem("🌙", "天黑请闭眼...")
        addSystem("🐺", "狼人请睁眼，开始讨论...")
        delay((1000 / speedMultiplier).toLong())

        val wolves = engine.state.aliveWolves
        if (wolves.isNotEmpty()) {
            // AI 狼人讨论
            addSystem("💬", "狼人讨论（私聊）")
            for (wolf in wolves) {
                val persona = personas[wolf.personaId] ?: continue
                try {
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, wolf, engine.state,
                            messages.takeLast(5).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            "你是狼人，和狼队友讨论今晚刀谁。说出你的建议。")
                    }
                    addChat(persona.name, persona.emoji, "【狼聊】${result.content}")
                } catch (_: Exception) {
                    addChat(persona.name, persona.emoji, "【狼聊】我觉得随便刀一个吧...")
                }
                delay((600 / speedMultiplier).toLong())
            }

            // 狼人选择刀人目标
            val wolf = wolves.first()
            val target = engine.getRandomTargetIncludingSelf(wolf.playerIndex)
            engine.wolfKill(target)

            val persona = personas[wolf.personaId]
            val name = persona?.name ?: "${wolf.playerIndex}号"
            if (target == wolf.playerIndex) {
                addSystem("🔪", "${wolf.playerIndex}号 $name 选择自刀 ${target}号 🗡️")
            } else {
                addSystem("🔪", "${wolf.playerIndex}号 $name 选择刀杀 ${target}号")
            }
        }
        engine.advancePhase()
        updateState()
        delay((800 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processGuardNight() {
        addSystem("🛡️", "守卫请睁眼")
        delay((800 / speedMultiplier).toLong())

        val guard = engine.getPlayerByRole(Role.GUARD)
        if (guard != null) {
            val target = engine.getRandomTarget(guard.playerIndex)
            engine.guardProtect(target)
        }
        engine.advancePhase()
        updateState()
        delay((500 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processSeerNight() {
        addSystem("🔮", "预言家请睁眼")
        delay((800 / speedMultiplier).toLong())

        val seer = engine.getPlayerByRole(Role.SEER)
        if (seer != null) {
            val target = engine.getRandomTarget(seer.playerIndex)
            val result = engine.seerCheck(target)
            val persona = personas[seer.personaId]
            val name = persona?.name ?: "${seer.playerIndex}号"
            addSystem("🔍", "${seer.playerIndex}号 $name 查验 ${target}号 → ${if (result == "wolf") "🐺狼人" else "😇好人"}")
        }
        engine.advancePhase()
        updateState()
        delay((500 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processWitchNight() {
        addSystem("🧪", "女巫请睁眼")
        delay((800 / speedMultiplier).toLong())

        val witch = engine.getPlayerByRole(Role.WITCH)
        if (witch != null) {
            val wolfTarget = engine.state.wolfKillTarget
            val persona = personas[witch.personaId]
            val name = persona?.name ?: "${witch.playerIndex}号"
            if (wolfTarget != null) {
                addSystem("👁️", "${witch.playerIndex}号 $name 看到被刀的是 ${wolfTarget}号")
            }
            // AI女巫决策：LLM
            try {
                val decision = withContext(Dispatchers.IO) {
                    aiEngine.makeNightDecision("witch", persona ?: return@withContext null, witch, engine.state, "")
                }
                if (decision != null) {
                    when (decision.action) {
                        "save" -> {
                            if (wolfTarget != null && !engine.state.isWitchSaveUsed) {
                                val success = engine.witchSave(wolfTarget)
                                if (success) addSystem("💚", "${witch.playerIndex}号 $name 救了 ${wolfTarget}号")
                            }
                        }
                        "poison" -> {
                            val tIdx = decision.targetIndex
                            if (tIdx > 0 && !engine.state.isWitchPoisonUsed) {
                                engine.witchPoison(tIdx)
                                addSystem("☠️", "${witch.playerIndex}号 $name 毒杀了 ${tIdx}号")
                            }
                        }
                        else -> addSystem("⏭️", "${witch.playerIndex}号 $name 跳过了用药")
                    }
                }
            } catch (_: Exception) {
                // LLM 失败时跳过
            }
        }
        engine.advancePhase()
        updateState()
        delay((500 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processDaybreak() {
        val result = engine.resolveNight()
        addSystem("☀️", "天亮了！${result.deathDescription}")
        updateState()

        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }

        engine.advancePhase()
        delay((1000 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processLastWords() {
        val dead = engine.state.players.filter {
            !it.isAlive && it.diedRound == engine.state.currentRound
        }
        for (player in dead) {
            val persona = personas[player.personaId]
            val name = persona?.name ?: "${player.playerIndex}号"
            addSystem("💀", "${player.playerIndex}号 $name 的遗言")
            delay((500 / speedMultiplier).toLong())

            if (persona != null) {
                try {
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, player, engine.state,
                            messages.takeLast(5).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            "你已死亡，发表遗言")
                    }
                    addChat(name, persona.emoji, result.content)
                    ttsPlayer.speakSuspend(result.content, persona.voiceId)
                } catch (_: Exception) {
                    addChat(name, persona.emoji, "我...不知道该说什么...")
                }
            }
        }
        engine.advancePhase()
        updateState()
        processPhase()
    }

    private suspend fun processDaySpeech() {
        // 12人局首日：警长竞选
        if (engine.state.boardConfig.totalPlayers == 12 && engine.state.currentRound == 1 && engine.state.policeChief == null) {
            handlePoliceElection()
        }

        addSystem("☀️", "白天讨论，依次发言")
        delay((500 / speedMultiplier).toLong())

        for (player in engine.state.alivePlayers) {
            val persona = personas[player.personaId]
            if (persona != null) {
                try {
                    updateState(isProcessing = true, currentSpeaker = player.playerIndex)
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, player, engine.state,
                            messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            buildSecretInfo(player))
                    }
                    addChat(persona.name, persona.emoji, result.content)
                    ttsPlayer.speakSuspend(result.content, persona.voiceId)
                } catch (_: Exception) {
                    addChat(persona.name, persona.emoji, "嗯...让我想想...")
                }
                updateState(isProcessing = false, currentSpeaker = null)
                delay((600 / speedMultiplier).toLong())

                // 狼人自爆检查：存活狼人有概率在发言后自爆（模拟策略性自爆）
                if (player.role == Role.WEREWOLF && engine.state.aliveWolves.size > 1) {
                    val explodeChance = when {
                        engine.state.currentRound <= 2 -> 0.05f  // 前两轮低概率
                        engine.state.alivePlayers.size <= 5 -> 0.15f // 残局高概率
                        else -> 0.08f
                    }
                    if (Math.random() < explodeChance) {
                        val success = engine.wolfExplode(player.playerIndex)
                        if (success) {
                            addSystem("💥", "${player.playerIndex}号 ${persona.name} 自爆出局！跳过剩余发言进入黑夜")
                            updateState()
                            delay((1000 / speedMultiplier).toLong())
                            // 自爆后直接进入黑夜
                            if (!engine.state.isGameOver) {
                                engine.advancePhase()
                                processPhase()
                                return
                            } else {
                                handleGameOver()
                                return
                            }
                        }
                    }
                }
            }
        }
        engine.advancePhase()
        processPhase()
    }

    private suspend fun processVoting() {
        addSystem("🗳️", "投票时间")
        delay((500 / speedMultiplier).toLong())

        val votes = mutableListOf<VoteRecord>()
        for (player in engine.state.alivePlayers) {
            val target = engine.getRandomTarget(player.playerIndex)
            votes.add(VoteRecord().apply {
                voterIndex = player.playerIndex
                this.targetIndex = target
            })
            val persona = personas[player.personaId]
            val name = persona?.name ?: "${player.playerIndex}号"
            addSystem("🗳️", "${player.playerIndex}号 $name 投票 → ${target}号")
            delay((200 / speedMultiplier).toLong())
        }

        val result = engine.handleVotes(votes)
        if (result.isTied) {
            val pkPlayerIndices = result.topCandidates.map { it.playerIndex }
            engine.state.pkCandidates = pkPlayerIndices
            val cands = result.topCandidates.joinToString("、") { "${it.playerIndex}号" }
            addSystem("⚖️", "平票！$cands 进入PK")
        } else if (result.topCandidates.isNotEmpty()) {
            val out = result.topCandidates.first()
            addSystem("💀", "${out.playerIndex}号 ${out.role.displayName} 被投票出局")
        }
        updateState()

        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }
        engine.advancePhase()
        delay((1000 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun processPKSpeech() {
        addSystem("⚔️", "PK发言阶段 — 平票选手各发言一轮")
        delay((500 / speedMultiplier).toLong())

        val pkIndices = engine.state.pkCandidates
        if (pkIndices.isNullOrEmpty()) {
            engine.advancePhase()
            processPhase()
            return
        }

        val pkPlayers = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive() }

        for (player in pkPlayers) {
            val persona = personas[player.personaId]
            if (persona != null) {
                try {
                    updateState(isProcessing = true, currentSpeaker = player.playerIndex)
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, player, engine.state,
                            messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            "PK发言，为自己辩护")
                    }
                    addChat(persona.name, persona.emoji, "【PK】${result.content}")
                    ttsPlayer.speakSuspend(result.content, persona.voiceId)
                } catch (_: Exception) {
                    addChat(persona.name, persona.emoji, "我没什么好说的...")
                }
                updateState(currentSpeaker = null)
                delay((600 / speedMultiplier).toLong())
            }
        }
        engine.advancePhase()
        processPhase()
    }

    /**
     * 观战模式警长竞选
     */
    private suspend fun handlePoliceElection() {
        addSystem("⭐", "=== 警长竞选 ===")
        delay((500 / speedMultiplier).toLong())

        val alivePlayers = engine.state.alivePlayers

        // AI 随机参选
        val candidates = mutableListOf<Player>()
        for (player in alivePlayers) {
            if (Math.random() < 0.4) {
                candidates.add(player)
                val persona = personas[player.personaId]
                val name = persona?.name ?: "${player.playerIndex}号"
                addSystem("⭐", "$name 参选警长")
            }
        }

        if (candidates.size < 2) {
            addSystem("🤷", "参选人数不足，无人当选警长")
            delay((500 / speedMultiplier).toLong())
            return
        }

        // 竞选宣言
        for (cand in candidates) {
            val persona = personas[cand.personaId]
            if (persona != null) {
                try {
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, cand, engine.state,
                            "你是参选警长的候选人，发表竞选宣言",
                            buildSecretInfo(cand))
                    }
                    addChat(persona.name, persona.emoji, "【竞选】${result.content}")
                    ttsPlayer.speakSuspend(result.content, persona.voiceId)
                } catch (_: Exception) {}
                delay((600 / speedMultiplier).toLong())
            }
        }

        // 投票
        addSystem("🗳️", "投票选举警长")
        delay((300 / speedMultiplier).toLong())
        val electionVotes = mutableMapOf<Int, Int>()
        for (voter in alivePlayers) {
            val others = candidates.filter { it.playerIndex != voter.playerIndex }
            if (others.isNotEmpty()) {
                electionVotes[voter.playerIndex] = others.random().playerIndex
            }
        }

        val voteCounts = electionVotes.values.groupingBy { it }.eachCount()
        val maxVotes = voteCounts.maxByOrNull { it.value }?.value ?: 0
        val winners = voteCounts.filter { it.value == maxVotes }.keys.toList()

        if (winners.size == 1) {
            val chiefIndex = winners.first()
            val chief = alivePlayers.first { it.playerIndex == chiefIndex }
            chief.isPolice = true
            chief.setHasPoliceBadge(true)
            engine.state.policeChief = chiefIndex
            val persona = personas[chief.playerIndex.toString()] ?: personas[chief.personaId]
            val name = persona?.name ?: "${chiefIndex}号"
            addSystem("🏆", "$name 当选警长！")

            // AI 警长指定发言顺序
            try {
                val orderResult = withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona ?: return@withContext null, chief, engine.state,
                        "作为警长，指定从几号开始发言（只说一个数字）",
                        buildSecretInfo(chief))
                }
                val startIdx = "\\d+".toRegex().find(orderResult?.content ?: "")?.value?.toIntOrNull()
                if (startIdx != null && alivePlayers.any { it.playerIndex == startIdx }) {
                    addSystem("📋", "警长指定从 ${startIdx}号 开始发言")
                }
            } catch (_: Exception) {}
        } else {
            addSystem("⚖️", "竞选平票，无人当选警长")
        }
        delay((500 / speedMultiplier).toLong())
    }

    private suspend fun processPKVoting() {
        addSystem("🗳️", "PK投票 — 非PK玩家投票淘汰PK候选人")
        delay((500 / speedMultiplier).toLong())

        val pkIndices = engine.state.pkCandidates
        if (pkIndices.isNullOrEmpty()) {
            engine.advancePhase()
            processPhase()
            return
        }

        val pkSet = pkIndices.toSet()
        val voters = engine.state.alivePlayers.filter { it.playerIndex !in pkSet }
        val pkPlayers = engine.state.players.filter { it.playerIndex in pkSet && it.isAlive() }

        if (pkPlayers.size <= 1 || voters.isEmpty()) {
            engine.state.pkCandidates = null
            engine.advancePhase()
            processPhase()
            return
        }

        // 非 PK 玩家投票给 PK 候选人
        val votes = mutableListOf<VoteRecord>()
        for (voter in voters) {
            val target = pkPlayers.random().playerIndex
            votes.add(VoteRecord().apply {
                voterIndex = voter.playerIndex
                this.targetIndex = target
            })
            val persona = personas[voter.personaId]
            val name = persona?.name ?: "${voter.playerIndex}号"
            addSystem("🗳️", "${voter.playerIndex}号 $name 投票 → ${target}号")
            delay((200 / speedMultiplier).toLong())
        }

        val result = engine.handlePKVotes(votes, pkPlayers)
        if (result.isTied) {
            addSystem("🤷", "PK仍平票，无人出局，进入黑夜")
        } else if (result.topCandidates.isNotEmpty()) {
            val votedOut = result.topCandidates.first()
            addSystem("💀", "${votedOut.playerIndex}号 ${votedOut.role.displayName} 被PK投票出局")
        }
        engine.state.pkCandidates = null
        updateState()

        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }
        engine.advancePhase()
        delay((1000 / speedMultiplier).toLong())
        processPhase()
    }

    private suspend fun handleGameOver() {
        val state = engine.state
        val winnerText = if (state.winner == "wolf") "🐺 狼人胜利！" else "😇 好人胜利！"
        addSystem("🏆", winnerText)

        // 记录观战对局到战绩（Room 操作需在 IO 线程）
        try {
            withContext(Dispatchers.IO) {
                gameRepository.saveSpectatorResult(
                    boardSize = state.players.size,
                    winner = state.winner ?: "good",
                    rounds = state.currentRound
                )
            }
            addSystem("💾", "对局已保存到战绩")
        } catch (e: Exception) {
            addSystem("⚠️", "保存战绩失败: ${e.message}")
        }

        _uiState.value = SpectatorUiState.GameOver(
            winner = winnerText,
            players = state.players.map { it.toInfo() },
            messages = messages.toList()
        )
    }

    private fun addSystem(emoji: String, content: String) {
        messages.add(ChatMessage("系统", emoji, content, isSystem = true))
    }

    private fun addChat(sender: String, emoji: String, content: String) {
        messages.add(ChatMessage(sender, emoji, content))
    }

    private fun updateState(isProcessing: Boolean = false, currentSpeaker: Int? = null) {
        val state = engine.state ?: return
        _uiState.value = SpectatorUiState.Watching(
            round = state.currentRound,
            phase = state.currentPhase,
            players = state.players.map { it.toInfo() },
            messages = messages.toList(),
            isProcessing = isProcessing,
            winner = state.winner,
            currentSpeaker = currentSpeaker
        )
    }

    private fun buildSecretInfo(player: Player): String {
        val sb = StringBuilder()
        sb.append("你的身份：${player.role.displayName}")
        if (player.role == Role.WEREWOLF) {
            val wolves = engine.state.aliveWolves.filter { it.playerIndex != player.playerIndex }
            if (wolves.isNotEmpty()) {
                sb.append("\n狼队友：${wolves.joinToString("、") { "${it.playerIndex}号" }}")
            }
        }
        return sb.toString()
    }

    private fun loadPersonas() {
        val defaults = listOf(
            AIPersona("xiaohu", "小狐狸", "🦊", AIPersona.Personality("狡猾机敏", "拐弯抹角", 0.8f, 0.9f, 0.3f, 0.5f), null),
            AIPersona("laoshi", "老实人", "🐻", AIPersona.Personality("憨厚直率", "有话直说", 0.3f, 0.1f, 0.7f, 0.4f), null),
            AIPersona("xiaobaitu", "小白兔", "🐰", AIPersona.Personality("胆小善良", "结结巴巴", 0.9f, 0.2f, 0.6f, 0.8f), null),
            AIPersona("fenxishi", "分析师", "🦉", AIPersona.Personality("冷静理性", "逻辑严密", 0.7f, 0.3f, 0.4f, 0.2f), null),
            AIPersona("fuchouzhe", "复仇者", "🦅", AIPersona.Personality("记仇执着", "犀利直接", 0.9f, 0.5f, 0.3f, 0.9f), null),
            AIPersona("chenmo", "沉默者", "🐢", AIPersona.Personality("沉默寡言", "言简意赅", 0.5f, 0.4f, 0.2f, 0.1f), null),
            AIPersona("dushe", "毒舌", "🐍", AIPersona.Personality("刻薄毒辣", "冷嘲热讽", 0.7f, 0.6f, 0.3f, 0.7f), null),
            AIPersona("heshilao", "和事佬", "🐼", AIPersona.Personality("温和圆滑", "和气生财", 0.3f, 0.2f, 0.9f, 0.3f), null),
            AIPersona("xijing", "戏精", "🎭", AIPersona.Personality("戏剧夸张", "情感丰富", 0.4f, 0.8f, 0.5f, 1.0f), null),
            AIPersona("laohaoren", "老好人", "🐕", AIPersona.Personality("善良轻信", "真诚友善", 0.2f, 0.1f, 0.8f, 0.5f), null),
            AIPersona("huaiyilun", "怀疑论", "🐱", AIPersona.Personality("多疑敏感", "步步紧逼", 1.0f, 0.4f, 0.3f, 0.6f), null),
            AIPersona("fumoasi", "福尔摩斯", "🔍", AIPersona.Personality("洞察敏锐", "抽丝剥茧", 0.8f, 0.3f, 0.5f, 0.3f), null)
        )
        personas = defaults.associateBy { it.id }
    }

    private fun assignPersonas(state: GameState) {
        val pool = personas.values.toMutableList()
        pool.shuffle()
        var idx = 0
        for (player in state.players) {
            if (idx < pool.size) {
                player.personaId = pool[idx].id
                idx++
            }
        }
    }

    private fun Player.toInfo(): PlayerInfo {
        val persona = personas[personaId]
        return PlayerInfo(
            index = playerIndex,
            name = persona?.name ?: "${playerIndex}号",
            emoji = persona?.emoji ?: role.emoji,
            role = role,
            isAlive = isAlive,
            isHuman = false,
            diedReason = diedReason
        )
    }
}

sealed class SpectatorUiState {
    data object Idle : SpectatorUiState()

    data class Watching(
        val round: Int = 1,
        val phase: GameState.Phase = GameState.Phase.WOLF_NIGHT,
        val players: List<PlayerInfo> = emptyList(),
        val messages: List<ChatMessage> = emptyList(),
        val isProcessing: Boolean = false,
        val winner: String? = null,
        val currentSpeaker: Int? = null
    ) : SpectatorUiState()

    data class GameOver(
        val winner: String,
        val players: List<PlayerInfo>,
        val messages: List<ChatMessage>
    ) : SpectatorUiState()
}
