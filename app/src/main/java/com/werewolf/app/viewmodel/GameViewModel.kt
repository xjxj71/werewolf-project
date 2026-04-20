package com.werewolf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.AIDecisionEngine
import com.werewolf.app.service.TTSPlayer
import com.werewolf.app.ui.loadPersonasFromPrefs
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.GameSessionEntity
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

// ========== UI 状态 ==========

sealed class GameUiState {
    data object Idle : GameUiState()

    data class Configuring(
        val selectedBoard: Int = 6,
        val hasGuard: Boolean = true
    ) : GameUiState()

    data class Playing(
        val round: Int = 1,
        val phase: GameState.Phase = GameState.Phase.WOLF_NIGHT,
        val players: List<PlayerInfo> = emptyList(),
        val messages: List<ChatMessage> = emptyList(),
        val wolfChatMessages: List<ChatMessage> = emptyList(),  // 狼人夜间私聊
        val humanRole: Role? = null,
        val humanIndex: Int = 1,
        val winner: String? = null,
        val nightTarget: Int? = null,
        val seerResult: String? = null,
        val needsInput: Boolean = false,
        val inputPrompt: String = "",
        val isProcessing: Boolean = false,
        val votableTargets: List<PlayerInfo> = emptyList(),
        val deadThisRound: List<PlayerInfo> = emptyList(),
        val currentSpeaker: Int? = null,  // 正在发言的玩家编号
        val needsSpeechOrderSelect: Boolean = false,  // 警长需要选发言顺序
        val needsBadgeSelect: Boolean = false,  // 真人警长需要选择警徽处理
        val badgeTargets: List<Int> = emptyList()  // 可转移的玩家编号列表
    ) : GameUiState()

    data class GameOver(
        val winner: String,
        val players: List<PlayerInfo>,
        val messages: List<ChatMessage>,
        val humanRole: Role?
    ) : GameUiState()
}

data class PlayerInfo(
    val index: Int,
    val name: String,
    val emoji: String,
    val role: Role,
    val isAlive: Boolean,
    val isHuman: Boolean,
    val diedReason: String? = null
)

data class ChatMessage(
    val sender: String,
    val emoji: String,
    val content: String,
    val isSystem: Boolean = false,
    val isMe: Boolean = false
)

// ========== ViewModel ==========

@HiltViewModel
class GameViewModel @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
    private val engine: GameEngine,
    private val aiEngine: AIDecisionEngine,
    private val gameRepository: GameRepository,
    private val ttsPlayer: TTSPlayer,
    private val gameRecorder: GameRecorder,
    private val gameDao: GameDao,
    private val gameSaveManager: GameSaveManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<GameUiState>(GameUiState.Idle)
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private val humanPlayerIndex = 1 // 真人固定为1号
    private val messages = mutableListOf<ChatMessage>()
    private var personas: Map<String, AIPersona> = emptyMap()
    private var currentBoardSize = 6
    /** 上次选择的玩家数，用于"再来一局" */
    fun getLastBoardSize() = currentBoardSize

    private var pendingAIVotes = mutableListOf<VoteRecord>()

    /** 狼人夜间私聊消息 */
    private val wolfChatMessages = mutableListOf<ChatMessage>()

    /** 警长指定的发言起始位置（null=默认顺序） */
    private var speechOrderStartIndex: Int? = null

    /** 真人警长是否需要选择发言顺序 */
    private var needsSpeechOrderSelect: Boolean = false

    /** 真人是否需要投票选警长 */
    private var needsElectionVote: Boolean = false
    /** 警长竞选中已收集的AI投票 */
    private var pendingElectionAIVotes = mutableMapOf<Int, Int>()
    /** 警长竞选候选人编号列表 */
    private var electionCandidateIndices = listOf<Int>()

    /** 夜晚是否已结算（防止handleDaybreak重复调用resolveNight） */
    private var nightResolved = false
    /** 天亮死者是否已处理完 */
    private var daybreakDeadProcessed = false
    /** 是否正在等待真人输入（gameLoop暂停标记） */
    private var waitingForHuman = false

    // ========== 游戏配置 ==========

    fun selectBoard(boardSize: Int) {
        _uiState.value = GameUiState.Configuring(selectedBoard = boardSize)
    }

    // ========== 开始游戏 ==========

    fun startGame(boardSize: Int, hasGuard: Boolean = true) {
        viewModelScope.launch {
            try {
                _uiState.value = GameUiState.Configuring(selectedBoard = boardSize, hasGuard = hasGuard)
                currentBoardSize = boardSize

                val config = when (boardSize) {
                    6 -> BoardConfig.create6Player()
                    9 -> BoardConfig.create9Player()
                    10 -> BoardConfig.create10Player()
                    12 -> BoardConfig.create12Player(hasGuard)
                    else -> BoardConfig.create6Player()
                }

                loadPersonas()

                val state = engine.newGame(config, humanPlayerIndex, null)
                val human = state.players.firstOrNull { it.isHuman }

                messages.clear()
                wolfChatMessages.clear()
                addSystemMessage("📢", "游戏开始！${boardSize}人局")
                if (human != null) {
                    addSystemMessage("🎲", "你的身份：${human.role.emoji} ${human.role.displayName}")
                }

                assignPersonas(state)

                // 创建对局记录
                try {
                    val gameEntity = GameSessionEntity().apply {
                        boardType = "$boardSize"
                        humanPlayerId = human?.playerIndex ?: 1
                        humanRole = human?.role?.name ?: "VILLAGER"
                        gameMode = "human"
                        status = "playing"
                        createdAt = System.currentTimeMillis()
                    }
                    val gameId = gameDao.insertGame(gameEntity)
                    gameRecorder.startRecording(gameId)
                } catch (e: Exception) {
                    // Room 写入失败不影响游戏进行
                }

                gameLoop()
            } catch (e: Exception) {
                _uiState.value = GameUiState.Idle
            }
        }
    }

    // ========== 阶段处理 ==========

    private suspend fun processPhase() {
        // 如果正在等待真人输入，不要重复处理
        if (waitingForHuman) return

        val state = engine.state
        val phase = state.currentPhase

        // 真人已死亡：跳过需要真人操作的夜晚阶段，直接让 AI 处理
        val human = state.players.firstOrNull { it.isHuman }
        val humanDead = human != null && !human.isAlive

        when (phase) {
            GameState.Phase.WOLF_NIGHT -> handleWolfNight(humanDead)
            GameState.Phase.GUARD_NIGHT -> handleGuardNight(humanDead)
            GameState.Phase.SEER_NIGHT -> handleSeerNight(humanDead)
            GameState.Phase.WITCH_NIGHT -> handleWitchNight(humanDead)
            GameState.Phase.DAYBREAK -> handleDaybreak()
            GameState.Phase.LAST_WORDS -> handleLastWords()
            GameState.Phase.DAY_SPEECH -> handleDaySpeech()
            GameState.Phase.VOTING -> handleVoting()
            GameState.Phase.PK_SPEECH -> handlePKSpeech()
            GameState.Phase.PK_VOTING -> handlePKVoting()
            GameState.Phase.GAME_OVER -> handleGameOver()
        }
    }

    // ========== 夜晚阶段 ==========

    private suspend fun handleWolfNight(humanDead: Boolean = false) {
        nightResolved = false
        addSystemMessage("🌙", "天黑请闭眼...")
        addSystemMessage("🐺", "狼人请睁眼，开始讨论刀谁...")

        val wolves = engine.state.aliveWolves

        // AI 狼人之间讨论（私聊消息，只有狼人可见）
        addWolfChat("system", "🐺", "狼人讨论开始...")
        for (wolf in wolves) {
            if (wolf.isHuman) continue
            val persona = personas[wolf.personaId] ?: continue
            try {
                val result = withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona, wolf, engine.state,
                        wolfChatMessages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                        "你是狼人，和狼队友讨论今晚刀谁。说出你的建议和理由。")
                }
                addWolfChat(persona.name, persona.emoji, result.content)
            } catch (_: Exception) {
                addWolfChat(persona.name, persona.emoji, "我觉得随便刀一个都行...")
            }
        }

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.WEREWOLF && human.isAlive && !humanDead) {
            // 真人狼人且存活：让真人选择刀谁
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "和队友讨论完毕，选择要刀杀的目标（可自刀）")
        } else {
            // 真人死亡或不是狼人：AI 自行决定
            if (wolves.isNotEmpty()) {
                val aiWolf = wolves.random()
                val persona = personas[aiWolf.personaId]
                val target = if (persona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("wolf", persona, aiWolf, engine.state, buildSecretInfo(aiWolf))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                        else engine.getRandomTargetIncludingSelf(aiWolf.playerIndex)
                    } catch (_: Exception) {
                        engine.getRandomTargetIncludingSelf(aiWolf.playerIndex)
                    }
                } else {
                    engine.getRandomTargetIncludingSelf(aiWolf.playerIndex)
                }
                engine.wolfKill(target)
                addSystemMessage("🔪", "狼人选择了目标")
            }
        }
    }

    private suspend fun handleGuardNight(humanDead: Boolean = false) {
        addSystemMessage("🛡️", "守卫请睁眼，选择要守护的人")

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.GUARD && human.isAlive && !humanDead) {
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "选择要守护的目标")
        } else {
            val guard = engine.getPlayerByRole(Role.GUARD)
            if (guard != null) {
                val persona = personas[guard.personaId]
                val target = if (persona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("guard", persona, guard, engine.state, buildSecretInfo(guard))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }
                            && engine.canGuardProtect(t)) t
                        else 0 // 空守
                    } catch (_: Exception) {
                        0 // 空守
                    }
                } else {
                    0
                }
                engine.guardProtect(target)
            }
        }
    }

    private suspend fun handleSeerNight(humanDead: Boolean = false) {
        addSystemMessage("🔮", "预言家请睁眼，选择要查验的人")

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.SEER && human.isAlive && !humanDead) {
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "选择要查验的目标")
        } else {
            val seer = engine.getPlayerByRole(Role.SEER)
            if (seer != null) {
                val persona = personas[seer.personaId]
                val target = if (persona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("seer", persona, seer, engine.state, buildSecretInfo(seer))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                        else engine.getRandomTarget(seer.playerIndex)
                    } catch (_: Exception) {
                        engine.getRandomTarget(seer.playerIndex)
                    }
                } else {
                    engine.getRandomTarget(seer.playerIndex)
                }
                val result = engine.seerCheck(target)
                val resultText = if (result == "wolf") "狼人" else "好人"
                addSystemMessage("🔍", "预言家查验 ${target}号 是 $resultText")
            }
        }
    }

    private suspend fun handleWitchNight(humanDead: Boolean = false) {
        addSystemMessage("🧪", "女巫请睁眼")

        val state = engine.state
        val human = state.players.firstOrNull { it.isHuman }
        val wolfTarget = state.wolfKillTarget
        val witchPlayer = state.players.firstOrNull { it.role == Role.WITCH && it.isAlive() }

        if (human != null && human.role == Role.WITCH && human.isAlive && !humanDead) {
            // 真人是女巫且存活
            if (wolfTarget != null) {
                addSystemMessage("👁️", "今晚被刀的是 ${wolfTarget}号")
            } else {
                addSystemMessage("👁️", "今晚无人被刀")
            }
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "选择救人、毒人或跳过", nightTarget = wolfTarget)
        } else {
            // AI女巫决策 或 真人死亡
            if (witchPlayer != null) {
                val persona = personas[witchPlayer.personaId]
                val witchName = persona?.name ?: "${witchPlayer.playerIndex}号女巫"
                if (persona != null) {
                    try {
                        val decision = withContext(Dispatchers.IO) {
                            aiEngine.makeNightDecision("witch", persona, witchPlayer, state, buildSecretInfo(witchPlayer))
                        }
                        when (decision.action) {
                            "save" -> {
                                if (wolfTarget != null && !state.isWitchSaveUsed) {
                                    val success = engine.witchSave(wolfTarget)
                                    if (success) addSystemMessage("💚", "$witchName 救了 ${wolfTarget}号")
                                }
                            }
                            "poison" -> {
                                val tIdx = decision.targetIndex
                                if (tIdx > 0 && !state.isWitchPoisonUsed) {
                                    engine.witchPoison(tIdx)
                                    addSystemMessage("☠️", "$witchName 毒杀了 ${tIdx}号")
                                }
                            }
                            else -> {
                                addSystemMessage("⏭️", "$witchName 跳过了用药")
                            }
                        }
                    } catch (_: Exception) {
                        // LLM 失败，降级为救人（如果有目标且解药可用）
                        fallbackWitchAction(witchPlayer, wolfTarget, witchName, state)
                    }
                } else {
                    // persona 为空，降级决策
                    fallbackWitchAction(witchPlayer, wolfTarget, witchName, state)
                }
            }
        }
    }

    /** AI女巫降级决策：LLM失败或persona为空时的兜底逻辑 */
    private fun fallbackWitchAction(witch: Player, wolfTarget: Int?, name: String, state: GameState) {
        // 优先救人：如果有被刀目标且解药可用
        if (wolfTarget != null && !state.isWitchSaveUsed) {
            val success = engine.witchSave(wolfTarget)
            if (success) addSystemMessage("💚", "$name 救了 ${wolfTarget}号")
            else addSystemMessage("⏭️", "$name 跳过了用药")
        } else {
            addSystemMessage("⏭️", "$name 跳过了用药")
        }
    }

    // ========== 天亮 ==========

    private suspend fun handleDaybreak() {
        // 如果已经结算过（猎人开枪后resume回来），直接推进
        if (nightResolved) {
            engine.advancePhase()
            return
        }
        nightResolved = true

        val result = engine.resolveNight()
        addSystemMessage("☀️", "天亮了！${result.deathDescription}")

        val dead = result.deadPlayers
        if (dead.isNotEmpty()) {
            updatePlayingState(deadThisRound = dead.map { it.toPlayerInfo() })
        }

        // 检查游戏是否结束
        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }

        // 检查死亡玩家中是否有猎人（非毒杀），触发开枪
        for (player in dead) {
            if (player.role == Role.HUNTER && player.diedReason != "poisoned") {
                addSystemMessage("🔫", "猎人 ${player.playerIndex}号 被杀，可以开枪带走一人")
                if (player.isHuman) {
                    val targets = engine.getVotableTargets(player.playerIndex)
                    waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "作为猎人，选择开枪目标",
                        votableTargets = targets.map { it.toPlayerInfo() })
                    return // 等真人选择后继续
                }
                // AI 猎人决策
                val persona = personas[player.personaId]
                val shootTarget = if (persona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("hunter", persona, player, engine.state, buildSecretInfo(player))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                        else engine.getRandomTarget(player.playerIndex)
                    } catch (_: Exception) {
                        engine.getRandomTarget(player.playerIndex)
                    }
                } else {
                    engine.getRandomTarget(player.playerIndex)
                }
                engine.hunterShoot(player.playerIndex, shootTarget)
                val name = persona?.name ?: "${player.playerIndex}号"
                addSystemMessage("🔫", "$name 开枪带走了 ${shootTarget}号")

                if (engine.state.isGameOver) {
                    handleGameOver()
                    return
                }
            }
        }

        engine.advancePhase()
    }

    private suspend fun handleLastWords() {
        val dead = engine.state.players.filter {
            !it.isAlive && it.diedRound == engine.state.currentRound
        }

        for (player in dead) {
            if (player.isHuman) {
                // 真人玩家死亡 — 等待输入遗言
                addSystemMessage("💀", "${player.playerIndex}号 你已死亡，请发表遗言")
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "发表你的遗言（遗言结束后你将无法参与后续操作）")
                return // 等真人输入完再继续
            }

            val persona = personas[player.personaId]
            val name = persona?.name ?: "${player.playerIndex}号"
            addSystemMessage("💀", "${player.playerIndex}号 $name 发表遗言")
            if (persona != null) {
                try {
                    val result = withTimeoutOrNull(15_000) {
                        withContext(Dispatchers.IO) {
                            aiEngine.generateSpeech(persona, player, engine.state,
                                messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                                "你已死亡，发表遗言")
                        }
                    }
                    if (result != null) {
                        addChatMessage(persona.name, persona.emoji, result.content)
                        playTTS(result.content, persona.voiceId)
                    } else {
                        addChatMessage(name, persona.emoji, "我...不知道该说什么...")
                    }
                } catch (_: Exception) {
                    addChatMessage(name, persona.emoji, "我...不知道该说什么...")
                }
            }
        }

    }

    /**
     * 真人玩家发表遗言
     */
    fun onHumanLastWords(content: String) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val name = persona?.name ?: "你"
            val emoji = persona?.emoji ?: "👤"
            addChatMessage(name, emoji, content, isMe = true)
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false)
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            // 遗言完毕，继续流程
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    // ========== 警长竞选 ==========

    private suspend fun handlePoliceElection() {
        addSystemMessage("⭐", "=== 警长竞选 ===")
        addSystemMessage("📢", "12人局首日，开始警长竞选！警长投票计1.5票，可指定发言顺序。")

        val alivePlayers = engine.state.alivePlayers

        // AI 玩家随机决定是否参选
        val candidates = mutableListOf<Player>()
        for (player in alivePlayers) {
            if (player.isHuman) {
                // 真人选择是否参选
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "是否参选警长？")
                // 简化：真人默认参选
                candidates.add(player)
                addSystemMessage("⭐", "你参选了警长")
            } else {
                // AI 随机参选（40% 概率）
                if (Math.random() < 0.4) {
                    candidates.add(player)
                    val persona = personas[player.personaId]
                    val name = persona?.name ?: "${player.playerIndex}号"
                    addSystemMessage("⭐", "$name 参选警长")
                }
            }
        }

        if (candidates.size < 2) {
            addSystemMessage("🤷", "参选人数不足，本次无人当选警长")
            return
        }

        // 竞选宣言
        addSystemMessage("🎤", "竞选宣言阶段")
        for (cand in candidates) {
            if (!cand.isHuman) {
                val persona = personas[cand.personaId]
                if (persona != null) {
                    try {
                        val result = withTimeoutOrNull(15_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.generateSpeech(persona, cand, engine.state,
                                    "你是参选警长的候选人，请发表竞选宣言",
                                    buildSecretInfo(cand))
                            }
                        }
                        val content = result?.content ?: "请大家投我一票！"
                        addChatMessage(persona.name, persona.emoji, "【竞选宣言】$content")
                        playTTS(content, persona.voiceId)
                    } catch (_: Exception) {
                        addChatMessage(persona.name, persona.emoji, "【竞选宣言】请大家投我一票！")
                    }
                }
            }
        }

        // 投票选警长
        addSystemMessage("🗳️", "投票选举警长")

        // 先收集 AI 投票
        val electionVotes = mutableMapOf<Int, Int>() // voterIndex -> candidateIndex
        for (voter in alivePlayers) {
            if (!voter.isHuman) {
                val others = candidates.filter { it.playerIndex != voter.playerIndex }
                if (others.isNotEmpty()) {
                    electionVotes[voter.playerIndex] = others.random().playerIndex
                }
            }
        }

        // 真人投票
        val human = alivePlayers.firstOrNull { it.isHuman }
        if (human != null && candidates.any { it.playerIndex == human.playerIndex } == false) {
            // 真人未参选，可以投票
            val votableCandidates = candidates.map { it.playerIndex }
            pendingElectionAIVotes = electionVotes
            electionCandidateIndices = votableCandidates
            needsElectionVote = true
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "投票选举警长",
                votableTargets = candidates.map { it.toPlayerInfo() })
            return // 暂停，等真人投票后由 submitElectionVote 继续
        } else if (human != null) {
            // 真人参选了，也给投票机会
            val votableCandidates = candidates.filter { it.playerIndex != human.playerIndex }.map { it.playerIndex }
            if (votableCandidates.isNotEmpty()) {
                pendingElectionAIVotes = electionVotes
                electionCandidateIndices = votableCandidates
                needsElectionVote = true
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "投票选举警长",
                    votableTargets = candidates.filter { it.playerIndex != human.playerIndex }.map { it.toPlayerInfo() })
                return
            }
        }

        // 无真人，直接统计
        finishElection(electionVotes, candidates, alivePlayers)
    }

    /** 真人提交警长选举投票 */
    fun submitElectionVote(candidateIndex: Int) {
        viewModelScope.launch {
            needsElectionVote = false
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            pendingElectionAIVotes[human.playerIndex] = candidateIndex
            addSystemMessage("🗳️", "你投了 ${candidateIndex}号 参选警长")
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            val candidates = engine.state.players.filter { it.playerIndex in electionCandidateIndices || it.playerIndex == candidateIndex }
            finishElection(pendingElectionAIVotes, candidates, engine.state.alivePlayers)
        }
    }

    /** 统计警长选举票数并宣布结果 */
    private suspend fun finishElection(
        electionVotes: Map<Int, Int>,
        candidates: List<Player>,
        alivePlayers: List<Player>
    ) {
        val voteCounts = electionVotes.values.groupingBy { it }.eachCount()
        val maxVotes = voteCounts.maxByOrNull { it.value }?.value ?: 0
        val winners = voteCounts.filter { it.value == maxVotes }.keys.toList()

        if (winners.size == 1) {
            val chiefIndex = winners.first()
            val chief = alivePlayers.first { it.playerIndex == chiefIndex }
            chief.isPolice = true
            chief.setHasPoliceBadge(true)
            engine.state.policeChief = chiefIndex
            val persona = personas[chief.personaId]
            val name = persona?.name ?: "${chiefIndex}号"
            addSystemMessage("🏆", "$name 当选警长！投票计1.5票")

            // 警长指定发言顺序（指定起始位置）
            if (chief.isHuman) {
                // 真人警长：选择从谁开始发言
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "作为警长，指定从谁开始发言")
                // 标记需要警长选起始位置，实际选择在 onHumanSpeechOrderSelect 处理
                needsSpeechOrderSelect = true
            } else {
                // AI 警长：LLM 决定从谁开始
                try {
                    val orderResult = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona!!, chief, engine.state,
                            "作为警长，请决定从几号玩家开始发言（只说一个数字即可）",
                            buildSecretInfo(chief))
                    }
                    // 尝试从回复中提取数字
                    val startIdx = "\\d+".toRegex().find(orderResult.content)?.value?.toIntOrNull()
                    if (startIdx != null && alivePlayers.any { it.playerIndex == startIdx }) {
                        speechOrderStartIndex = startIdx
                        addSystemMessage("📋", "警长指定从 ${startIdx}号 开始发言")
                    }
                } catch (_: Exception) {}
            }
        } else {
            addSystemMessage("⚖️", "竞选平票，无人当选警长")
        }
    }

    // ========== 白天发言 ==========

    private suspend fun handleDaySpeech() {
        val state = engine.state

        // 12人局首轮：警长竞选
        if (currentBoardSize == 12 && state.currentRound == 1 && state.policeChief == null) {
            handlePoliceElection()
            // 如果真人警长需要选起始位置，先停下来等
            if (needsSpeechOrderSelect) {
                return
            }
        }

        addSystemMessage("☀️", "白天讨论时间，请依次发言")

        var alivePlayers = state.alivePlayers.toMutableList()

        // 警长指定了起始位置，调整发言顺序
        val startIdx = speechOrderStartIndex
        if (startIdx != null) {
            val startPos = alivePlayers.indexOfFirst { it.playerIndex == startIdx }
            if (startPos > 0) {
                alivePlayers = (alivePlayers.subList(startPos, alivePlayers.size) +
                        alivePlayers.subList(0, startPos)).toMutableList()
            }
            speechOrderStartIndex = null // 用完重置
        } else {
            // 没有警长指定，随机打乱发言顺序
            alivePlayers.shuffle()
        }

        // 按顺序发言：AI 到真人停下，真人说完后继续剩余 AI
        for (player in alivePlayers) {
            if (player.isHuman) {
                // 轮到真人发言，等待用户输入
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "轮到你发言了", currentSpeaker = player.playerIndex)
                return
            }
            generateAISpeech(player)
        }

        // 所有发言完毕（纯 AI 模式或真人已死亡），进入投票
        engine.advancePhase()
    }

    // ========== 投票 ==========

    private suspend fun handleVoting() {
        addSystemMessage("🗳️", "投票时间！请投票选出你认为的狼人")

        val alivePlayers = engine.state.alivePlayers
        val conversationHistory = messages.takeLast(15).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }

        // 收集所有 AI 投票（并行调用 LLM，超时降级为随机）
        pendingAIVotes.clear()
        val results = coroutineScope {
            alivePlayers.filter { !it.isHuman }.map { player ->
                async(Dispatchers.IO) {
                    val persona = personas[player.personaId]
                    val target = if (persona != null) {
                        try {
                            withTimeoutOrNull(10_000) {
                                aiEngine.decideVote(persona, player, engine.state, conversationHistory)
                            } ?: engine.getRandomTarget(player.playerIndex)
                        } catch (_: Exception) {
                            engine.getRandomTarget(player.playerIndex)
                        }
                    } else {
                        engine.getRandomTarget(player.playerIndex)
                    }
                    Pair(player, target)
                }
            }.awaitAll()
        }
        for ((player, target) in results) {
            pendingAIVotes.add(VoteRecord().apply {
                voterIndex = player.playerIndex
                this.targetIndex = target
            })
            val persona2 = personas[player.personaId]
            val name = persona2?.name ?: "${player.playerIndex}号"
            addSystemMessage("🗳️", "$name 投票 → ${target}号")
        }

        // 真人投票 UI（仅存活的真人需要投票）
        val human = alivePlayers.firstOrNull { it.isHuman }
        if (human != null) {
            val targets = engine.getVotableTargets(human.playerIndex)
            waitingForHuman = true
            updatePlayingState(
                needsInput = true,
                inputPrompt = "投票",
                votableTargets = targets.map { it.toPlayerInfo() }
            )
        } else {
            // 真人已死亡或无真人，直接结算
            processVotes(pendingAIVotes.toList())
        }
    }

    fun submitVote(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman }
            if (human != null && !human.isAlive) return@launch // 真人已死亡，忽略投票

            val vote = VoteRecord().apply {
                voterIndex = humanPlayerIndex
                this.targetIndex = targetIndex
            }
            gameRecorder.recordVote(engine.state.currentRound, humanPlayerIndex, targetIndex)

            // 合并：真人投票 + 预收集的 AI 投票
            val allVotes = mutableListOf(vote)
            allVotes.addAll(pendingAIVotes)
            pendingAIVotes.clear()

            // 根据当前阶段决定走普通投票还是 PK 投票
            if (engine.state.currentPhase == GameState.Phase.PK_VOTING) {
                val pkIndices = engine.state.pkCandidates ?: emptyList()
                val pkCandidates = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive() }
                processPKVotes(allVotes, pkCandidates)
            } else {
                processVotes(allVotes)
            }
        }
    }

    private suspend fun processVotes(votes: List<VoteRecord>) {
        val result = engine.handleVotes(votes)

        if (result.isTied) {
            // 存储 PK 候选人
            val pkPlayerIndices = result.topCandidates.map { it.playerIndex }
            engine.state.pkCandidates = pkPlayerIndices
            val candidates = result.topCandidates.joinToString("、") { "${it.playerIndex}号" }
            addSystemMessage("⚖️", "平票！$candidates 进入PK")

            engine.nextPhase() // -> PK_SPEECH
        } else if (result.topCandidates.isNotEmpty()) {
            val votedOut = result.topCandidates.first()
            addSystemMessage("💀", "${votedOut.playerIndex}号 ${votedOut.role.displayName} 被投票出局")

            // 检查猎人
            if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
                addSystemMessage("🔫", "猎人可以开枪带走一人")
                if (votedOut.isHuman) {
                    waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "选择开枪目标")
                    return
                }
                // AI猎人用LLM决策开枪目标
                val hunterPersona = personas[votedOut.personaId]
                val shootTarget = if (hunterPersona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("hunter", hunterPersona, votedOut, engine.state, buildSecretInfo(votedOut))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                        else engine.getRandomTarget(votedOut.playerIndex)
                    } catch (_: Exception) {
                        engine.getRandomTarget(votedOut.playerIndex)
                    }
                } else {
                    engine.getRandomTarget(votedOut.playerIndex)
                }
                engine.hunterShoot(votedOut.playerIndex, shootTarget)
                addSystemMessage("🔫", "猎人开枪带走了 ${shootTarget}号")
            }

            // 检查警徽
            if (engine.state.policeChief == votedOut.playerIndex && !engine.state.isPoliceBadgeDestroyed) {
                addSystemMessage("⭐", "警长出局，请处理警徽")
                val aliveIndices = engine.state.alivePlayers
                    .filter { it.playerIndex != votedOut.playerIndex }
                    .map { it.playerIndex }
                if (votedOut.isHuman) {
                    // 真人警长：弹出选择 UI（选择转移给谁，或 0=撕毁）
                    updatePlayingState(needsBadgeSelect = true, badgeTargets = aliveIndices)
                    return
                }
                // AI 警长：用 LLM 决定转移还是撕毁
                val chiefPersona = personas[votedOut.personaId]
                if (chiefPersona != null && aliveIndices.isNotEmpty()) {
                    try {
                        val badgeDecision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("police_badge", chiefPersona, votedOut, engine.state, buildSecretInfo(votedOut))
                            }
                        }
                        val transferTo = badgeDecision?.targetIndex ?: -1
                        if (transferTo > 0 && aliveIndices.contains(transferTo)) {
                            engine.state.policeChief = transferTo
                            addSystemMessage("⭐", "警徽转移给 ${transferTo}号")
                        } else {
                            engine.state.setPoliceBadgeDestroyed(true)
                            engine.state.policeChief = null
                            addSystemMessage("⭐", "警徽被撕毁")
                        }
                    } catch (_: Exception) {
                        // 默认转移给第一个存活玩家
                        engine.state.policeChief = aliveIndices.first()
                        addSystemMessage("⭐", "警徽转移给 ${aliveIndices.first()}号")
                    }
                } else {
                    engine.state.setPoliceBadgeDestroyed(true)
                    engine.state.policeChief = null
                    addSystemMessage("⭐", "警徽被撕毁")
                }
            }

            // 检查游戏结束
            if (engine.state.isGameOver) {
                handleGameOver()
                return
            }

            // 进入下一夜
            engine.advancePhase()
        } else {
            // 全部弃权
            addSystemMessage("🤷", "无人被投票出局")
            engine.advancePhase()
        }
    }

    // ========== PK阶段 ==========

    private suspend fun handlePKSpeech() {
        addSystemMessage("⚔️", "PK发言阶段 — 平票选手各发言一轮")

        // 从 GameState 获取 PK 候选人
        val pkIndices = engine.state.pkCandidates
        if (pkIndices.isNullOrEmpty()) {
            // 没有 PK 候选人，跳过
            engine.nextPhase()
            return
        }

        val pkPlayers = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive() }

        for (player in pkPlayers) {
            if (!player.isHuman) {
                val persona = personas[player.personaId]
                if (persona != null) {
                    updatePlayingState(isProcessing = true, currentSpeaker = player.playerIndex)
                    try {
                        val result = withTimeoutOrNull(15_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.generateSpeech(persona, player, engine.state,
                                    messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                                    "PK发言，为自己辩护")
                            }
                        }
                        val content = result?.content ?: "我是好人，请不要投我！"
                        addChatMessage(persona.name, persona.emoji, "【PK】$content")
                        playTTS(content, persona.voiceId)
                    } catch (_: Exception) {
                        addChatMessage(persona.name, persona.emoji, "【PK】我是好人，请不要投我！")
                    }
                    updatePlayingState(currentSpeaker = null)
                }
            } else {
                waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "PK发言", currentSpeaker = player.playerIndex)
                return
            }
        }
        // PK 发言完毕，进入 PK 投票
        engine.nextPhase()
    }

    private suspend fun handlePKVoting() {
        addSystemMessage("🗳️", "PK投票阶段 — 非PK玩家投票淘汰PK候选人")

        val pkIndices = engine.state.pkCandidates
        if (pkIndices.isNullOrEmpty()) {
            engine.nextPhase()
            return
        }

        // PK 候选人不能投票，非 PK 的存活玩家投票
        val pkSet = pkIndices.toSet()
        val voters = engine.state.alivePlayers.filter { it.playerIndex !in pkSet }
        val pkPlayers = engine.state.players.filter { it.playerIndex in pkSet && it.isAlive() }

        if (pkPlayers.size <= 1 || voters.isEmpty()) {
            // 只剩一个 PK 候选人或没人能投票，跳过
            engine.nextPhase()
            return
        }

        // 收集 AI 投票（并行 LLM 决策，超时降级为随机）
        pendingAIVotes.clear()
        val conversationHistory = messages.takeLast(15).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
        val results = coroutineScope {
            voters.filter { !it.isHuman }.map { voter ->
                async(Dispatchers.IO) {
                    val persona = personas[voter.personaId]
                    val target = if (persona != null) {
                        try {
                            withTimeoutOrNull(10_000) {
                                aiEngine.decideVote(persona, voter, engine.state, conversationHistory)
                            } ?: pkPlayers.random().playerIndex
                        } catch (_: Exception) {
                            pkPlayers.random().playerIndex
                        }
                    } else {
                        pkPlayers.random().playerIndex
                    }
                    Pair(voter, target)
                }
            }.awaitAll()
        }
        for ((voter, target) in results) {
            pendingAIVotes.add(VoteRecord().apply {
                voterIndex = voter.playerIndex
                this.targetIndex = target
            })
        }

        // 真人投票
        val human = voters.firstOrNull { it.isHuman }
        if (human != null) {
            waitingForHuman = true
            updatePlayingState(
                needsInput = true,
                inputPrompt = "PK投票 — 选出要淘汰的PK选手",
                votableTargets = pkPlayers.map { it.toPlayerInfo() }
            )
        } else {
            // 无真人，直接结算
            processPKVotes(pendingAIVotes.toList(), pkPlayers)
        }
    }

    private suspend fun processPKVotes(votes: List<VoteRecord>, candidates: List<Player>) {
        val result = engine.handlePKVotes(votes, candidates)
        if (result.isTied) {
            addSystemMessage("🤷", "PK仍平票，无人出局，进入黑夜")
            // 再次平票，直接进入黑夜
            engine.state.pkCandidates = null
            engine.advancePhase()
        } else if (result.topCandidates.isNotEmpty()) {
            val votedOut = result.topCandidates.first()
            addSystemMessage("💀", "${votedOut.playerIndex}号 ${votedOut.role.displayName} 被PK投票出局")
            engine.state.pkCandidates = null

            // 检查猎人
            if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
                addSystemMessage("🔫", "猎人可以开枪带走一人")
                if (votedOut.isHuman) {
                    waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "选择开枪目标")
                    return
                }
                // AI猎人用LLM决策开枪目标
                val hunterPersona = personas[votedOut.personaId]
                val target = if (hunterPersona != null) {
                    try {
                        val decision = withTimeoutOrNull(10_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("hunter", hunterPersona, votedOut, engine.state, buildSecretInfo(votedOut))
                            }
                        }
                        val t = decision?.targetIndex ?: -1
                        if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                        else engine.getRandomTarget(votedOut.playerIndex)
                    } catch (_: Exception) {
                        engine.getRandomTarget(votedOut.playerIndex)
                    }
                } else {
                    engine.getRandomTarget(votedOut.playerIndex)
                }
                engine.hunterShoot(votedOut.playerIndex, target)
            }

            if (engine.state.isGameOver) {
                handleGameOver()
                return
            }

            engine.advancePhase()
        } else {
            addSystemMessage("🤷", "PK投票无人出局")
            engine.state.pkCandidates = null
            engine.advancePhase()
        }
    }

    // ========== 游戏结束 ==========

    private suspend fun handleGameOver() {
        val state = engine.state
        val winnerText = if (state.winner == "wolf") "🐺 狼人胜利！" else "😇 好人胜利！"
        addSystemMessage("🏆", winnerText)

        // 停止录制
        gameRecorder.stopRecording()

        // 更新 Room 对局记录
        val human = state.players.firstOrNull { it.isHuman }
        if (human != null) {
            try {
                val playingGames = gameDao.getPlayingGames()
                if (playingGames.isNotEmpty()) {
                    val game = playingGames.first()
                    game.status = "finished"
                    game.winnerCamp = state.winner ?: "good"
                    game.roundsPlayed = state.currentRound
                    game.finishedAt = System.currentTimeMillis()
                    gameDao.updateGame(game)
                }
            } catch (_: Exception) {
                gameRepository.saveGameResult(
                    boardSize = currentBoardSize,
                    humanPlayer = human,
                    winner = state.winner ?: "good",
                    rounds = state.currentRound
                )
            }
        }

        _uiState.value = GameUiState.GameOver(
            winner = winnerText,
            players = state.players.map { it.toPlayerInfo() },
            messages = messages.toList(),
            humanRole = human?.role
        )
    }

    // ========== 真人行动 ==========

    fun onHumanWolfKill(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch // 真人已死亡，忽略操作
            engine.wolfKill(targetIndex)
            addSystemMessage("🔪", "你刀杀了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "wolf", humanPlayerIndex, targetIndex, "kill", null)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanGuardProtect(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            engine.guardProtect(targetIndex)
            addSystemMessage("🛡️", "你守护了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "guard", humanPlayerIndex, targetIndex, "protect", null)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanSeerCheck(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            val result = engine.seerCheck(targetIndex)
            val resultText = if (result == "wolf") "🐺 狼人" else "😇 好人"
            addSystemMessage("🔍", "${targetIndex}号 是 $resultText")
            gameRecorder.recordNightAction(engine.state.currentRound, "seer", humanPlayerIndex, targetIndex, "check", result)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanWitchSave(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            val success = engine.witchSave(targetIndex)
            if (success) {
                addSystemMessage("💚", "你救了 ${targetIndex}号")
                gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "save", "success")
            } else {
                addSystemMessage("❌", "无法救人")
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanWitchPoison(targetIndex: Int) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            try {
                engine.witchPoison(targetIndex)
                addSystemMessage("☠️", "你毒杀了 ${targetIndex}号")
                gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "poison", null)
            } catch (e: Exception) {
                addSystemMessage("❌", "无法毒杀: ${e.message}")
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanWitchSkip() {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            addSystemMessage("⏭️", "女巫跳过")
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    fun onHumanSpeech(content: String) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val name = persona?.name ?: "你"
            val emoji = persona?.emoji ?: "👤"
            addChatMessage(name, emoji, content, isMe = true)
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false)
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            // 真人发言完，继续让剩余 AI 发言（从真人之后的位置继续）
            val alivePlayers = engine.state.alivePlayers
            val humanIdx = alivePlayers.indexOfFirst { it.isHuman }
            val remaining = if (humanIdx >= 0) alivePlayers.subList(humanIdx + 1, alivePlayers.size) else emptyList()

            for (player in remaining) {
                generateAISpeech(player)
            }

            // 所有发言完毕，进入投票
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    /**
     * 真人警长选择发言起始位置
     */
    fun onHumanSpeechOrderSelect(startIndex: Int) {
        viewModelScope.launch {
            needsSpeechOrderSelect = false
            speechOrderStartIndex = startIndex
            addSystemMessage("📋", "你指定从 ${startIndex}号 开始发言")
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            // 继续白天发言流程
            val alivePlayers = engine.state.alivePlayers
            val startPos = alivePlayers.indexOfFirst { it.playerIndex == startIndex }
            val orderedPlayers = if (startPos > 0) {
                alivePlayers.subList(startPos, alivePlayers.size) + alivePlayers.subList(0, startPos)
            } else alivePlayers
            speechOrderStartIndex = null // 用完重置

            addSystemMessage("☀️", "白天讨论时间，请依次发言")
            // 按顺序发言
            for (player in orderedPlayers) {
                if (player.isHuman) {
                    waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "轮到你发言了", currentSpeaker = player.playerIndex)
                    return@launch
                }
                generateAISpeech(player)
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    /**
     * 真人狼人自爆
     */
    fun onHumanExplode() {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val success = engine.wolfExplode(human.playerIndex)
            if (success) {
                addSystemMessage("💥", "${human.playerIndex}号 自爆出局！跳过所有发言进入黑夜")
                val persona = personas[human.personaId]
                val name = persona?.name ?: "你"
                gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, "自爆", human.personaId, false)
                waitingForHuman = false
            updatePlayingState(needsInput = false)

                if (engine.state.isGameOver) {
                    handleGameOver()
                    return@launch
                }

                waitingForHuman = false
            updatePlayingState(needsInput = false)
                resumeGameLoop()
            }
        }
    }

    fun onHumanHunterShoot(targetIndex: Int) {
        viewModelScope.launch {
            engine.hunterShoot(humanPlayerIndex, targetIndex)
            addSystemMessage("🔫", "你开枪带走了 ${targetIndex}号")

            if (engine.state.isGameOver) {
                handleGameOver()
                return@launch
            }

            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    /**
     * 真人警长处理警徽：转移给 targetIndex，传 0 表示撕毁警徽
     */
    fun onHumanPoliceBadge(targetIndex: Int) {
        viewModelScope.launch {
            waitingForHuman = false
            updatePlayingState(needsInput = false, needsBadgeSelect = false)
            if (targetIndex <= 0) {
                engine.state.setPoliceBadgeDestroyed(true)
                engine.state.policeChief = null
                addSystemMessage("⭐", "警徽被撕毁")
            } else {
                engine.state.policeChief = targetIndex
                addSystemMessage("⭐", "警徽转移给 ${targetIndex}号")
            }

            if (engine.state.isGameOver) {
                handleGameOver()
                return@launch
            }

            waitingForHuman = false
            updatePlayingState(needsInput = false)
            resumeGameLoop()
        }
    }

    // ========== 存档/读档 ==========

    fun saveGame(): Boolean {
        return gameSaveManager.saveGame(engine, currentBoardSize, personas)
    }

    fun hasSave(): Boolean = gameSaveManager.hasSave()

    fun deleteSave() = gameSaveManager.deleteSave()

    // ========== 辅助方法 ==========

    /** 主循环：处理阶段直到需要真人输入或游戏结束 */
    private suspend fun gameLoop() {
        while (!engine.state.isGameOver) {
            processPhase()
            if (waitingForHuman) return
        }
        handleGameOver()
    }

    /** 真人操作完成后恢复游戏循环 */
    private suspend fun resumeGameLoop() {
        gameLoop()
    }

    private fun addSystemMessage(emoji: String, content: String) {
        messages.add(ChatMessage("系统", emoji, content, isSystem = true))
        updatePlayingState()
    }

    private fun addChatMessage(sender: String, emoji: String, content: String, isMe: Boolean = false) {
        messages.add(ChatMessage(sender, emoji, content, isMe = isMe))
        updatePlayingState()
    }

    /** 添加狼人私聊消息 */
    private fun addWolfChat(sender: String, emoji: String, content: String, isMe: Boolean = false) {
        wolfChatMessages.add(ChatMessage(sender, emoji, content, isMe = isMe))
        updatePlayingState()
    }

    private fun updatePlayingState(
        needsInput: Boolean = false,
        inputPrompt: String = "",
        isProcessing: Boolean = false,
        votableTargets: List<PlayerInfo> = emptyList(),
        deadThisRound: List<PlayerInfo> = emptyList(),
        nightTarget: Int? = null,
        seerResult: String? = null,
        currentSpeaker: Int? = null,
        needsBadgeSelect: Boolean = false,
        badgeTargets: List<Int> = emptyList()
    ) {
        val state = engine.state ?: return
        val human = state.players.firstOrNull { it.isHuman }
        _uiState.value = GameUiState.Playing(
            round = state.currentRound,
            phase = state.currentPhase,
            players = state.players.map { it.toPlayerInfo() },
            messages = messages.toList(),
            wolfChatMessages = wolfChatMessages.toList(),
            humanRole = human?.role,
            humanIndex = humanPlayerIndex,
            winner = state.winner,
            nightTarget = nightTarget,
            seerResult = seerResult,
            needsInput = needsInput || needsSpeechOrderSelect || needsBadgeSelect,
            inputPrompt = if (needsSpeechOrderSelect) "作为警长，选择从谁开始发言"
                else if (needsBadgeSelect) "作为警长，请选择警徽处理"
                else inputPrompt,
            isProcessing = isProcessing,
            votableTargets = votableTargets,
            deadThisRound = deadThisRound,
            currentSpeaker = currentSpeaker,
            needsSpeechOrderSelect = needsSpeechOrderSelect,
            needsBadgeSelect = needsBadgeSelect,
            badgeTargets = badgeTargets
        )
    }

    /**
     * AI 玩家发言（公共方法，避免 handleDaySpeech 和 onHumanSpeech 重复逻辑）
     */
    private suspend fun generateAISpeech(player: Player) {
        val persona = personas[player.personaId] ?: return
        updatePlayingState(isProcessing = true, currentSpeaker = player.playerIndex)
        try {
            val result = withTimeoutOrNull(15_000) {
                withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona, player, engine.state,
                        messages.takeLast(15).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                        buildSecretInfo(player))
                }
            }
            val content = result?.content ?: "过。"
            addChatMessage(persona.name, persona.emoji, content)
            playTTS(content, persona.voiceId)
        } catch (_: Exception) {
            addChatMessage(persona.name, persona.emoji, "过。")
        }
        updatePlayingState(currentSpeaker = null)
    }

    /**
     * 异步播放 TTS 语音（不阻塞游戏流程）
     */
    private fun playTTS(text: String, voiceId: String?) {
        ttsPlayer.speakAsync(text, voiceId ?: "mimo_default") { /* 播放完成，无需处理 */ }
    }

    private fun buildSecretInfo(player: Player): String {
        val sb = StringBuilder()
        val state = engine.state
        sb.append("你的身份：${player.role.displayName}（${player.role.description}）")

        // 狼人：显示队友
        if (player.role == Role.WEREWOLF) {
            val wolves = state.aliveWolves
                .filter { it.playerIndex != player.playerIndex }
            if (wolves.isNotEmpty()) {
                sb.append("\n你的狼队友：${wolves.joinToString("、") { "${it.playerIndex}号" }}")
            }
        }

        // 当前存活玩家
        val alivePlayers = state.alivePlayers
        sb.append("\n存活玩家（${alivePlayers.size}人）：${alivePlayers.joinToString("、") { "${it.playerIndex}号" }}")

        // 最近死亡信息（最近两轮）
        val recentDeaths = messages.filter { it.isSystem && it.emoji == "💀" }.takeLast(4)
        if (recentDeaths.isNotEmpty()) {
            sb.append("\n近期死亡记录：")
            recentDeaths.forEach { sb.append("\n  ${it.content}") }
        }

        // 预言家：显示历史查验结果
        if (player.role == Role.SEER) {
            val checkResults = messages.filter { it.isSystem && it.emoji == "🔍" }
            if (checkResults.isNotEmpty()) {
                sb.append("\n你的查验记录：")
                checkResults.forEach { sb.append("\n  ${it.content}") }
            }
        }

        // 守卫：显示上一轮守护目标（防止连守）
        if (player.role == Role.GUARD) {
            val lastTarget = state.guardLastTarget
            if (lastTarget != null) {
                sb.append("\n你上一轮守护了 ${lastTarget}号，本轮不能连续守护同一人")
            }
        }

        // 近期发言摘要（最近5条非系统消息）
        val recentSpeech = messages.filter { !it.isSystem }.takeLast(5)
        if (recentSpeech.isNotEmpty()) {
            sb.append("\n近期发言：")
            recentSpeech.forEach { sb.append("\n  ${it.sender}: ${it.content.take(50)}") }
        }

        return sb.toString()
    }

    private fun loadPersonas() {
        // 从 SharedPreferences 加载自定义人设，无则用默认
        personas = loadPersonasFromPrefs(context).associateBy { it.id }
    }

    private fun assignPersonas(state: GameState) {
        val availablePersonas = personas.values.toMutableList()
        availablePersonas.shuffle()
        var idx = 0
        for (player in state.players) {
            if (!player.isHuman && idx < availablePersonas.size) {
                player.personaId = availablePersonas[idx].id
                idx++
            }
        }
    }

    private fun Player.toPlayerInfo(): PlayerInfo {
        val persona = personas[personaId]
        return PlayerInfo(
            index = playerIndex,
            name = persona?.name ?: "${playerIndex}号",
            emoji = persona?.emoji ?: role.emoji,
            role = role,
            isAlive = isAlive,
            isHuman = isHuman,
            diedReason = diedReason
        )
    }
}
