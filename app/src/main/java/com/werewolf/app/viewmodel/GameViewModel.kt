package com.werewolf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.AIDecisionEngine
import com.werewolf.app.service.TTSPlayer
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.GameSessionEntity
import com.werewolf.engine.GameEngine
import com.werewolf.engine.core.RuleEngine
import com.werewolf.engine.core.VoteSystem
import com.werewolf.engine.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
        val humanRole: Role? = null,
        val humanIndex: Int = 1,
        val winner: String? = null,
        val nightTarget: Int? = null,
        val seerResult: String? = null,
        val needsInput: Boolean = false,
        val inputPrompt: String = "",
        val isProcessing: Boolean = false,
        val votableTargets: List<PlayerInfo> = emptyList(),
        val deadThisRound: List<PlayerInfo> = emptyList()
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

    // ========== 游戏配置 ==========

    fun selectBoard(boardSize: Int) {
        _uiState.value = GameUiState.Configuring(selectedBoard = boardSize)
    }

    // ========== 开始游戏 ==========

    fun startGame(boardSize: Int, hasGuard: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = GameUiState.Configuring(selectedBoard = boardSize, hasGuard = hasGuard)
            currentBoardSize = boardSize

            val config = when (boardSize) {
                6 -> BoardConfig.create6Player()
                9 -> BoardConfig.create9Player()
                10 -> BoardConfig.create10Player()
                12 -> BoardConfig.create12Player(hasGuard)
                else -> BoardConfig.create6Player()
            }

            // 加载人设
            loadPersonas()

            // 创建游戏
            val state = engine.newGame(config, humanPlayerIndex, null)

            messages.clear()
            addSystemMessage("📢", "游戏开始！${boardSize}人局")

            val human = state.players.first { it.isHuman }
            addSystemMessage("🎲", "你的身份：${human.role.emoji} ${human.role.displayName}")

            // 分配AI人设
            assignPersonas(state)

            // 创建对局记录（Room）并开始录制
            val gameEntity = GameSessionEntity().apply {
                boardType = "$boardSize"
                humanPlayerId = human.playerIndex
                humanRole = human.role.name
                status = "playing"
                createdAt = System.currentTimeMillis()
            }
            val gameId = gameDao.insertGame(gameEntity)
            gameRecorder.startRecording(gameId)

            // 开始第一个夜晚
            processPhase()
        }
    }

    // ========== 阶段处理 ==========

    private suspend fun processPhase() {
        val state = engine.state
        val phase = state.currentPhase

        when (phase) {
            GameState.Phase.WOLF_NIGHT -> handleWolfNight()
            GameState.Phase.GUARD_NIGHT -> handleGuardNight()
            GameState.Phase.SEER_NIGHT -> handleSeerNight()
            GameState.Phase.WITCH_NIGHT -> handleWitchNight()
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

    private suspend fun handleWolfNight() {
        addSystemMessage("🌙", "天黑请闭眼...")
        addSystemMessage("🐺", "狼人请睁眼，选择要刀杀的目标")

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.WEREWOLF) {
            // 真人是狼人，需要选择目标
            updatePlayingState(needsInput = true, inputPrompt = "选择要刀杀的目标")
        } else {
            // AI狼人决策
            val wolves = engine.state.aliveWolves
            val target = engine.getRandomTarget(wolves.first().playerIndex)
            engine.wolfKill(target)
            addSystemMessage("🔪", "狼人选择了目标")
            advancePhase()
        }
    }

    private suspend fun handleGuardNight() {
        addSystemMessage("🛡️", "守卫请睁眼，选择要守护的人")

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.GUARD) {
            updatePlayingState(needsInput = true, inputPrompt = "选择要守护的目标")
        } else {
            val guard = engine.getPlayerByRole(Role.GUARD)
            if (guard != null) {
                val target = engine.getRandomTarget(guard.playerIndex)
                engine.guardProtect(target)
            }
            advancePhase()
        }
    }

    private suspend fun handleSeerNight() {
        addSystemMessage("🔮", "预言家请睁眼，选择要查验的人")

        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null && human.role == Role.SEER) {
            updatePlayingState(needsInput = true, inputPrompt = "选择要查验的目标")
        } else {
            val seer = engine.getPlayerByRole(Role.SEER)
            if (seer != null) {
                val target = engine.getRandomTarget(seer.playerIndex)
                val result = engine.seerCheck(target)
                // AI预言家的结果只有AI自己知道
            }
            advancePhase()
        }
    }

    private suspend fun handleWitchNight() {
        addSystemMessage("🧪", "女巫请睁眼")

        val state = engine.state
        val human = state.players.firstOrNull { it.isHuman }
        val wolfTarget = state.wolfKillTarget
        val witchPlayer = state.players.firstOrNull { it.role == Role.WITCH && it.isAlive() }

        if (human != null && human.role == Role.WITCH) {
            // 真人是女巫
            if (wolfTarget != null) {
                addSystemMessage("👁️", "今晚被刀的是 ${wolfTarget}号")
            } else {
                addSystemMessage("👁️", "今晚无人被刀")
            }
            updatePlayingState(needsInput = true, inputPrompt = "选择救人、毒人或跳过", nightTarget = wolfTarget)
        } else {
            // AI女巫决策
            if (witchPlayer != null) {
                val persona = personas[witchPlayer.personaId]
                val name = persona?.name ?: "女巫"
                if (wolfTarget != null && !state.isWitchSaveUsed && Math.random() < 0.5) {
                    val success = engine.witchSave(wolfTarget)
                    if (success) addSystemMessage("💚", "$name 救了 ${wolfTarget}号")
                }
            }
            advancePhase()
        }
    }

    // ========== 天亮 ==========

    private suspend fun handleDaybreak() {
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

        engine.advancePhase()
        processPhase()
    }

    private suspend fun handleLastWords() {
        val dead = engine.state.players.filter {
            !it.isAlive && it.diedRound == engine.state.currentRound
        }

        for (player in dead) {
            addSystemMessage("💀", "${player.playerIndex}号 ${player.role.displayName} 发表遗言")
            // AI遗言
            if (!player.isHuman) {
                val persona = personas[player.personaId]
                if (persona != null) {
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, player, engine.state,
                            messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            "你已死亡，发表遗言")
                    }
                    addChatMessage(persona.name, persona.emoji, result.content)
                    // 语音播报
                    playTTS(result.content, persona.voiceId)
                }
            }
        }

        engine.advancePhase()
        processPhase()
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
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(persona, cand, engine.state,
                            "你是参选警长的候选人，请发表竞选宣言",
                            buildSecretInfo(cand))
                    }
                    addChatMessage(persona.name, persona.emoji, "【竞选宣言】${result.content}")
                    playTTS(result.content, persona.voiceId)
                }
            }
        }

        // 投票选警长
        addSystemMessage("🗳️", "投票选举警长")

        val electionVotes = mutableMapOf<Int, Int>() // voterIndex -> candidateIndex
        for (voter in alivePlayers) {
            if (voter.isHuman) {
                // 真人投票
                val targetCandidates = candidates.filter { it.playerIndex != voter.playerIndex }
                if (targetCandidates.isNotEmpty()) {
                    updatePlayingState(needsInput = true, inputPrompt = "投票选警长")
                    // 简化：自动投第一个非自己的候选人
                    val vote = targetCandidates.first().playerIndex
                    electionVotes[voter.playerIndex] = vote
                }
            } else {
                // AI 随机投给候选人
                val others = candidates.filter { it.playerIndex != voter.playerIndex }
                if (others.isNotEmpty()) {
                    electionVotes[voter.playerIndex] = others.random().playerIndex
                }
            }
        }

        // 统计票数
        val voteCounts = electionVotes.values.groupingBy { it }.eachCount()
        val maxVotes = voteCounts.maxByOrNull { it.value }?.value ?: 0
        val winners = voteCounts.filter { it.value == maxVotes }.keys.toList()

        if (winners.size == 1) {
            val chiefIndex = winners.first()
            engine.handlePoliceBadge(0, "transfer", chiefIndex) // 设置警长
            val chief = alivePlayers.first { it.playerIndex == chiefIndex }
            val persona = personas[chief.personaId]
            val name = persona?.name ?: "${chiefIndex}号"
            addSystemMessage("🏆", "$name 当选警长！投票计1.5票")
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
        }

        addSystemMessage("☀️", "白天讨论时间，请依次发言")

        val alivePlayers = state.alivePlayers
        val human = alivePlayers.firstOrNull { it.isHuman }

        // AI玩家依次发言
        for (player in alivePlayers) {
            if (player.isHuman) {
                // 真人玩家发言
                updatePlayingState(needsInput = true, inputPrompt = "轮到你发言了")
                return
            }

            val persona = personas[player.personaId]
            if (persona != null) {
                updatePlayingState(isProcessing = true)
                val result = withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona, player, engine.state,
                        messages.takeLast(15).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                        buildSecretInfo(player))
                }
                addChatMessage(persona.name, persona.emoji, result.content)
                // 语音播报
                playTTS(result.content, persona.voiceId)
            }
        }

        // 所有发言完毕，进入投票
        engine.advancePhase()
        processPhase()
    }

    // ========== 投票 ==========

    private suspend fun handleVoting() {
        addSystemMessage("🗳️", "投票时间！请投票选出你认为的狼人")

        val alivePlayers = engine.state.alivePlayers
        val votes = mutableListOf<VoteRecord>()

        for (player in alivePlayers) {
            if (player.isHuman) {
                val targets = engine.getVotableTargets(player.playerIndex)
                updatePlayingState(
                    needsInput = true,
                    inputPrompt = "投票",
                    votableTargets = targets.map { it.toPlayerInfo() }
                )
                return
            }

            // AI投票（LLM 分析局势）
            val persona = personas[player.personaId]
            val target = if (persona != null) {
                withContext(Dispatchers.IO) {
                    aiEngine.decideVote(persona, player, engine.state,
                        messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" })
                }
            } else {
                engine.getRandomTarget(player.playerIndex)
            }
            votes.add(VoteRecord().apply {
                voterIndex = player.playerIndex
                this.targetIndex = target
            })
        }

        processVotes(votes)
    }

    fun submitVote(targetIndex: Int) {
        viewModelScope.launch {
            val vote = VoteRecord().apply {
                voterIndex = humanPlayerIndex
                this.targetIndex = targetIndex
            }

            // 记录投票
            gameRecorder.recordVote(engine.state.currentRound, humanPlayerIndex, targetIndex)

            val state = engine.state
            val votes = mutableListOf<VoteRecord>(vote)

            // AI投票（LLM 分析局势）
            for (player in state.alivePlayers) {
                if (!player.isHuman) {
                    val persona = personas[player.personaId]
                    val target = if (persona != null) {
                        withContext(Dispatchers.IO) {
                            aiEngine.decideVote(persona, player, state,
                                messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" })
                        }
                    } else {
                        engine.getRandomTarget(player.playerIndex)
                    }
                    votes.add(VoteRecord().apply {
                        voterIndex = player.playerIndex
                        this.targetIndex = target
                    })
                }
            }

            processVotes(votes)
        }
    }

    private suspend fun processVotes(votes: List<VoteRecord>) {
        val result = engine.handleVotes(votes)

        if (result.isTied) {
            val candidates = result.topCandidates.joinToString("、") { "${it.playerIndex}号" }
            addSystemMessage("⚖️", "平票！$candidates 进入PK")

            engine.nextPhase() // -> PK_SPEECH
            processPhase()
        } else if (result.topCandidates.isNotEmpty()) {
            val votedOut = result.topCandidates.first()
            addSystemMessage("💀", "${votedOut.playerIndex}号 ${votedOut.role.displayName} 被投票出局")

            // 检查猎人
            if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
                addSystemMessage("🔫", "猎人可以开枪带走一人")
                if (votedOut.isHuman) {
                    updatePlayingState(needsInput = true, inputPrompt = "选择开枪目标")
                    return
                }
                // AI猎人随机开枪
                val target = engine.getRandomTarget(votedOut.playerIndex)
                engine.hunterShoot(votedOut.playerIndex, target)
            }

            // 检查警徽
            if (engine.state.policeChief == votedOut.playerIndex) {
                addSystemMessage("⭐", "警长出局，请处理警徽")
            }

            // 检查游戏结束
            if (engine.state.isGameOver) {
                handleGameOver()
                return
            }

            // 进入下一夜
            engine.advancePhase()
            processPhase()
        } else {
            // 全部弃权
            addSystemMessage("🤷", "无人被投票出局")
            engine.advancePhase()
            processPhase()
        }
    }

    // ========== PK阶段 ==========

    private suspend fun handlePKSpeech() {
        addSystemMessage("⚔️", "PK发言阶段")
        engine.nextPhase()
        processPhase()
    }

    private suspend fun handlePKVoting() {
        addSystemMessage("🗳️", "PK投票阶段")
        // 简化处理
        engine.nextPhase()
        processPhase()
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
            // 更新已有记录
            try {
                val allFinished = gameDao.getAllFinishedGames()
                // 找最新的 playing 记录并更新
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
                // fallback: 新建记录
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
            engine.wolfKill(targetIndex)
            addSystemMessage("🔪", "你刀杀了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "wolf", humanPlayerIndex, targetIndex, "kill", null)
            advancePhase()
        }
    }

    fun onHumanGuardProtect(targetIndex: Int) {
        viewModelScope.launch {
            engine.guardProtect(targetIndex)
            addSystemMessage("🛡️", "你守护了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "guard", humanPlayerIndex, targetIndex, "protect", null)
            advancePhase()
        }
    }

    fun onHumanSeerCheck(targetIndex: Int) {
        viewModelScope.launch {
            val result = engine.seerCheck(targetIndex)
            val resultText = if (result == "wolf") "🐺 狼人" else "😇 好人"
            addSystemMessage("🔍", "${targetIndex}号 是 $resultText")
            gameRecorder.recordNightAction(engine.state.currentRound, "seer", humanPlayerIndex, targetIndex, "check", result)
            advancePhase()
        }
    }

    fun onHumanWitchSave(targetIndex: Int) {
        viewModelScope.launch {
            val success = engine.witchSave(targetIndex)
            if (success) {
                addSystemMessage("💚", "你救了 ${targetIndex}号")
                gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "save", "success")
            } else {
                addSystemMessage("❌", "无法救人")
            }
            advancePhase()
        }
    }

    fun onHumanWitchPoison(targetIndex: Int) {
        viewModelScope.launch {
            engine.witchPoison(targetIndex)
            addSystemMessage("☠️", "你毒杀了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "poison", null)
            advancePhase()
        }
    }

    fun onHumanWitchSkip() {
        viewModelScope.launch {
            addSystemMessage("⏭️", "女巫跳过")
            advancePhase()
        }
    }

    fun onHumanSpeech(content: String) {
        viewModelScope.launch {
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val name = persona?.name ?: "你"
            val emoji = persona?.emoji ?: "👤"
            addChatMessage(name, emoji, content, isMe = true)
            // 记录发言
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false)
            updatePlayingState(needsInput = false)

            // 真人发言完，继续让剩余 AI 发言
            val alivePlayers = engine.state.alivePlayers
            val humanIdx = alivePlayers.indexOfFirst { it.isHuman }
            val remaining = if (humanIdx >= 0) alivePlayers.subList(humanIdx + 1, alivePlayers.size) else emptyList()

            for (player in remaining) {
                val p = personas[player.personaId]
                if (p != null) {
                    updatePlayingState(isProcessing = true)
                    val result = withContext(Dispatchers.IO) {
                        aiEngine.generateSpeech(p, player, engine.state,
                            messages.takeLast(15).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" },
                            buildSecretInfo(player))
                    }
                    addChatMessage(p.name, p.emoji, result.content)
                    playTTS(result.content, p.voiceId)
                }
            }

            // 所有发言完毕，进入投票
            engine.advancePhase()
            processPhase()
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

            engine.advancePhase()
            processPhase()
        }
    }

    // ========== 存档/读档 ==========

    fun saveGame(): Boolean {
        return gameSaveManager.saveGame(engine, currentBoardSize, personas)
    }

    fun hasSave(): Boolean = gameSaveManager.hasSave()

    fun deleteSave() = gameSaveManager.deleteSave()

    // ========== 辅助方法 ==========

    private suspend fun advancePhase() {
        val next = engine.advancePhase()
        updatePlayingState()
        processPhase()
    }

    private fun addSystemMessage(emoji: String, content: String) {
        messages.add(ChatMessage("系统", emoji, content, isSystem = true))
        updatePlayingState()
    }

    private fun addChatMessage(sender: String, emoji: String, content: String, isMe: Boolean = false) {
        messages.add(ChatMessage(sender, emoji, content, isMe = isMe))
        updatePlayingState()
    }

    private fun updatePlayingState(
        needsInput: Boolean = false,
        inputPrompt: String = "",
        isProcessing: Boolean = false,
        votableTargets: List<PlayerInfo> = emptyList(),
        deadThisRound: List<PlayerInfo> = emptyList(),
        nightTarget: Int? = null,
        seerResult: String? = null
    ) {
        val state = engine.state ?: return
        val human = state.players.firstOrNull { it.isHuman }
        _uiState.value = GameUiState.Playing(
            round = state.currentRound,
            phase = state.currentPhase,
            players = state.players.map { it.toPlayerInfo() },
            messages = messages.toList(),
            humanRole = human?.role,
            humanIndex = humanPlayerIndex,
            winner = state.winner,
            nightTarget = nightTarget,
            seerResult = seerResult,
            needsInput = needsInput,
            inputPrompt = inputPrompt,
            isProcessing = isProcessing,
            votableTargets = votableTargets,
            deadThisRound = deadThisRound
        )
    }

    /**
     * 异步播放 TTS 语音（不阻塞游戏流程）
     */
    private fun playTTS(text: String, voiceId: String?) {
        ttsPlayer.speakAsync(text, voiceId ?: "default") { /* 播放完成，无需处理 */ }
    }

    private fun buildSecretInfo(player: Player): String {
        val sb = StringBuilder()
        sb.append("你的身份：${player.role.displayName}（${player.role.description}）")
        if (player.role == Role.WEREWOLF) {
            val wolves = engine.state.aliveWolves
                .filter { it.playerIndex != player.playerIndex }
            if (wolves.isNotEmpty()) {
                sb.append("\n你的狼队友：${wolves.joinToString("、") { "${it.playerIndex}号" }}")
            }
        }
        return sb.toString()
    }

    private fun loadPersonas() {
        // 从assets加载人设（简化版本使用内置数据）
        val defaultPersonas = listOf(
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
        personas = defaultPersonas.associateBy { it.id }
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
