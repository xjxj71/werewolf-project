package com.werewolf.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.werewolf.ai.AIDecisionEngine
import com.werewolf.app.service.AudioPrefs
import com.werewolf.app.service.BgmPlayer
import com.werewolf.app.service.TTSPlayer
import com.werewolf.app.ui.loadPersonasFromPrefs
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.GamePlayerEntity
import com.werewolf.data.entity.GameSessionEntity
import com.werewolf.engine.GameEngine
import com.werewolf.engine.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

// ========== UI 状态 ==========

sealed class GameUiState {
    data object Idle : GameUiState()

    data class Configuring(
        val selectedBoard: Int = 6,
        val hasGuard: Boolean = true
    ) : GameUiState()

    data class StartError(val message: String) : GameUiState()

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
        val witchSaveUsed: Boolean = false,
        val witchPoisonUsed: Boolean = false,
        val guardLastTarget: Int? = null,
        val seerResult: String? = null,
        val needsInput: Boolean = false,
        val inputPrompt: String = "",
        val isProcessing: Boolean = false,
        val votableTargets: List<PlayerInfo> = emptyList(),
        val deadThisRound: List<PlayerInfo> = emptyList(),
        val currentSpeaker: Int? = null,  // 正在发言的玩家编号
        val needsSpeechOrderSelect: Boolean = false,  // 警长需要选发言顺序
        val needsBadgeSelect: Boolean = false,  // 真人警长需要选择警徽处理
        val badgeTargets: List<Int> = emptyList(),  // 可转移的玩家编号列表
        val needsHunterShoot: Boolean = false,  // 真人猎人需要选择开枪目标
        val needsWolfKingTake: Boolean = false,  // 真人狼王需要选择带走目标
        val needsElectionVote: Boolean = false,  // 真人需要投票选警长（候选人在 votableTargets）
        /** 对局开始时间戳，用于顶部总计时显示 */
        val startedAt: Long = System.currentTimeMillis(),
        /** BGM 音量（0..1） */
        val bgmVolume: Float = AudioPrefs.DEFAULT_BGM,
        /** 玩家语音音量（0..1） */
        val voiceVolume: Float = AudioPrefs.DEFAULT_VOICE,
        /** 观战视角（civilian/god/wolf/seer/witch） */
        val spectatorPerspective: String = "civilian",
        /** 是否观战模式 */
        val isSpectator: Boolean = false,
        /** 当前是否正在播放玩家语音 */
        val isTtsPlaying: Boolean = false,
        /** 对局播放倍速（1.0/1.5/2.0/3.0），只影响语音播放和流程节奏 */
        val playbackSpeed: Float = 1.0f,
        /** 当前出局玩家遗言内容（AI 生成完成后或真人提交后写入） */
        val lastWordsContent: String? = null,
        /** AI 遗言是否正在生成中 */
        val lastWordsGenerating: Boolean = false
    ) : GameUiState()

    data class GameOver(
        val winner: String,
        val players: List<PlayerInfo>,
        val messages: List<ChatMessage>,
        val humanRole: Role?,
        val rounds: Int = 0,
        val durationMs: Long = 0
    ) : GameUiState()
}

data class PlayerInfo(
    val index: Int,
    val name: String,
    val emoji: String,
    val role: Role,
    val isAlive: Boolean,
    val isHuman: Boolean,
    val diedReason: String? = null,
    val idiotRevealed: Boolean = false,
    /** 本局累计发言用时（毫秒） */
    val speechMs: Long = 0
)

data class ChatMessage(
    val sender: String,
    val emoji: String,
    val content: String,
    val isSystem: Boolean = false,
    val isMe: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    /** 本条发言用时（毫秒），仅发言消息有 */
    val durationMs: Long? = null,
    /** 唯一消息 id，作为列表 key 使用（sender+content 会重复） */
    val id: Long = nextMsgId()
) {
    companion object {
        private val idCounter = java.util.concurrent.atomic.AtomicLong(0)
        fun nextMsgId(): Long = idCounter.incrementAndGet()
    }
}

// ========== ViewModel ==========

@HiltViewModel
class GameViewModel @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
    private val engine: GameEngine,
    private val aiEngine: AIDecisionEngine,
    private val gameRepository: GameRepository,
    private val ttsPlayer: TTSPlayer,
    private val bgmPlayer: BgmPlayer,
    private val gameRecorder: GameRecorder,
    private val gameDao: GameDao,
    private val gameSaveManager: GameSaveManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<GameUiState>(GameUiState.Idle)
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var humanPlayerIndex = 1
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

    /** 当前白天的发言顺序列表（用于真人发言后恢复剩余AI发言顺序） */
    private var currentDaySpeechOrder: List<Player> = emptyList()

    /** 真人警长是否需要选择发言顺序 */
    private var needsSpeechOrderSelect: Boolean = false

    /** 真人是否需要投票选警长 */
    private var needsElectionVote: Boolean = false
    /** 本局是否已经举行过警长竞选（防止平票后重复竞选） */
    private var policeElectionHeld: Boolean = false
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
    /** 是否已处理过游戏结束（processPhase 和 gameLoop 出口都会走到，防止重复结算/重复写库） */
    private var gameOverHandled = false
    /** 投票出局后等待真人执行猎枪/狼王带人时，暂存的出局玩家（完成后继续警徽等后续流程） */
    private var pendingVoteOutPlayer: Player? = null
    private var pendingExplosion = false
    private var pendingBadgePlayer: Player? = null
    private var lastWordsCursor = 0
    /** 是否观战模式（无真人玩家） */
    private var isSpectatorGame = false
    /** 观战视角：civilian（平民，默认）/ god（上帝）/ wolf / seer / witch */
    private var spectatorPerspective = "civilian"
    /** 本局每个玩家累计发言用时（毫秒） */
    private val playerSpeechMs = mutableMapOf<Int, Long>()
    /** 真人开始发言的时间戳（计算真人发言用时） */
    private var humanSpeechStartMs = 0L
    private var bgmVolume = AudioPrefs.DEFAULT_BGM
    private var voiceVolume = AudioPrefs.DEFAULT_VOICE
    private var playbackSpeed = 1.0f

    // ========== 发言文字与语音同步流水线 ==========
    // 生成发言（LLM）可以提前跑，但文字的显示与语音播放由同一个串行队列按顺序执行：
    // 轮到某位玩家时才显示他的文字并播放他的语音，播完才显示/播放下一——文字与语音始终同步
    private data class SpokenMessage(
        val id: Long,
        val sender: String,
        val emoji: String,
        val content: String,
        val prefix: String,
        val voiceId: String?,
        val durationMs: Long?
    )

    private val speechChannel = Channel<SpokenMessage>(Channel.UNLIMITED)
    private val pendingSpeechCount = AtomicInteger(0)
    private val speechLineId = AtomicLong(0)
    private val pendingSpeechLines = LinkedHashMap<Long, String>()
    private var speechWorkerJob: Job? = null
    @Volatile
    private var isTtsPlayingFlag = false

    // ========== 游戏配置 ==========

    fun selectBoard(boardSize: Int) {
        _uiState.value = GameUiState.Configuring(selectedBoard = boardSize)
    }

    // ========== 开始游戏 ==========

    fun startGame(boardSize: Int, hasGuard: Boolean = true, humanSeatIndex: Int = 1, humanRoleName: String? = null, spectatorPerspective: String = "civilian") {
        viewModelScope.launch {
            try {
                _uiState.value = GameUiState.Configuring(selectedBoard = boardSize, hasGuard = hasGuard)
                currentBoardSize = boardSize
                humanPlayerIndex = humanSeatIndex
                this@GameViewModel.spectatorPerspective = spectatorPerspective
                playerSpeechMs.clear()
                humanSpeechStartMs = 0L
                bgmVolume = AudioPrefs.bgmVolume(context)
                voiceVolume = AudioPrefs.voiceVolume(context)
                ttsPlayer.setVolume(voiceVolume)
                bgmPlayer.setVolume(bgmVolume)
                playbackSpeed = 1.0f
                ttsPlayer.setPlaybackSpeed(playbackSpeed)
                resetSpeechPipeline()

                val config = when (boardSize) {
                    6 -> BoardConfig.create6Player()
                    9 -> BoardConfig.create9Player()
                    10 -> BoardConfig.create10Player()
                    12 -> BoardConfig.create12Player(hasGuard)
                    else -> BoardConfig.create6Player()
                }

                loadPersonas()

                val humanRoleEnum = humanRoleName?.let { try { Role.valueOf(it) } catch (_: Exception) { null } }
                val state = engine.newGame(config, humanPlayerIndex, humanRoleEnum)
                val human = state.players.firstOrNull { it.isHuman }
                isSpectatorGame = human == null

                messages.clear()
                wolfChatMessages.clear()
                pendingVoteOutPlayer = null
                pendingExplosion = false
                pendingBadgePlayer = null
                lastWordsCursor = 0
                needsSpeechOrderSelect = false
                needsElectionVote = false
                policeElectionHeld = false
                nightResolved = false
                gameOverHandled = false
                currentDaySpeechOrder = emptyList()
                addSystemMessage("📢", "游戏开始！${boardSize}人局")
                if (human != null) {
                    addSystemMessage("🎲", "你的身份：${human.role.emoji} ${human.role.displayName}")
                }

                assignPersonas(state)

                // 创建对局记录（Room 必须在 IO 线程访问，主线程访问会抛 IllegalStateException）
                try {
                    withContext(Dispatchers.IO) {
                        gameDao.abandonPlayingGames()
                        val gameEntity = GameSessionEntity().apply {
                            boardType = "$boardSize"
                            humanPlayerId = human?.playerIndex ?: 0
                            humanRole = human?.role?.name ?: "SPECTATOR"
                            gameMode = if (human != null) "human" else "spectator"
                            status = "playing"
                            createdAt = System.currentTimeMillis()
                        }
                        val gameId = gameDao.insertGame(gameEntity)
                        gameDao.insertPlayers(state.players.map { p ->
                            GamePlayerEntity().apply {
                                this.gameId = gameId
                                playerIndex = p.playerIndex
                                isHuman = p.isHuman
                                role = p.role.name
                                camp = p.role.camp
                                personaId = p.personaId
                                isAlive = p.isAlive
                            }
                        })
                        gameRecorder.startRecording(gameId)
                    }
                } catch (e: Exception) {
                    Log.e("GameVM", "创建对局记录失败: ${e.message}", e)
                }

                bgmPlayer.setNight(isNightPhase(state.currentPhase))
                gameLoop()
            } catch (e: Exception) {
                Log.e("GameVM", "startGame 失败: ${e.message}", e)
                _uiState.value = GameUiState.StartError(message = e.message ?: "开局失败，请稍后重试")
            }
        }
    }


    suspend fun continueGame(): Boolean {
        return try {
            _uiState.value = GameUiState.Configuring()
            val result = gameSaveManager.loadGame(engine) ?: run {
                Log.e("GameVM", "读档失败：存档为空或解析异常")
                _uiState.value = GameUiState.Idle
                return false
            }
            val (boardSize, savedPersonas, snapshot) = result
            if (snapshot.schemaVersion < 2) {
                Log.w("GameVM", "旧版进行中存档缺少续流状态，已安全清理")
                gameSaveManager.deleteSave()
                _hasSave.value = false
                _uiState.value = GameUiState.Idle
                return false
            }
            currentBoardSize = boardSize
            personas = savedPersonas.ifEmpty { emptyMap() }

            val state = engine.state
            val human = state.players.firstOrNull { it.isHuman }

            // 存档里的对局已经结束（例如旧版本观战模式残留的存档）：不要再次进入结算，直接清掉存档回首页
            if (state.isGameOver && state.currentPhase != GameState.Phase.LAST_WORDS) {
                Log.w("GameVM", "存档已是对局结束状态，清理后回首页")
                gameSaveManager.deleteSave()
                _hasSave.value = false
                _uiState.value = GameUiState.Idle
                return false
            }

            isSpectatorGame = human == null
            playerSpeechMs.clear()
            humanSpeechStartMs = 0L
            bgmVolume = AudioPrefs.bgmVolume(context)
            voiceVolume = AudioPrefs.voiceVolume(context)
            ttsPlayer.setVolume(voiceVolume)
            bgmPlayer.setVolume(bgmVolume)
            playbackSpeed = 1.0f
            ttsPlayer.setPlaybackSpeed(playbackSpeed)
            resetSpeechPipeline()

            // 存档中真人可能在任意座位，必须恢复座位号，
            // 否则投票/夜间行动/录制会全部记到 1 号位头上
            if (human != null) {
                humanPlayerIndex = human.playerIndex
            }

            messages.clear()
            messages.addAll(snapshot.messages)
            wolfChatMessages.clear()
            pendingVoteOutPlayer = snapshot.pendingVoteOutPlayerIndex?.let { index ->
                state.players.firstOrNull { it.playerIndex == index }
            }
            pendingExplosion = snapshot.pendingExplosion
            pendingBadgePlayer = snapshot.pendingBadgePlayerIndex?.let { index ->
                state.players.firstOrNull { it.playerIndex == index }
            }
            lastWordsCursor = snapshot.lastWordsCursor
            needsSpeechOrderSelect = snapshot.waitingOperation == "speech_order"
            needsElectionVote = snapshot.waitingOperation == "election_vote"
            policeElectionHeld = snapshot.policeElectionHeld
            nightResolved = snapshot.nightResolved
            pendingAIVotes = snapshot.pendingAIVotes.toMutableList()
            pendingElectionAIVotes = snapshot.pendingElectionAIVotes.toMutableMap()
            electionCandidateIndices = snapshot.electionCandidateIndices
            currentDaySpeechOrder = snapshot.currentDaySpeechOrder.mapNotNull { index ->
                state.players.firstOrNull { it.playerIndex == index }
            }
            speechOrderStartIndex = snapshot.speechOrderStartIndex
            gameOverHandled = false
            val playingId = withContext(Dispatchers.IO) { gameDao.getPlayingGames().firstOrNull()?.id }
            if (playingId != null && playingId > 0) {
                gameRecorder.startRecording(playingId)
            }
            addSystemMessage("📢", "已加载存档，继续游戏")
            if (human != null) {
                addSystemMessage("🎲", "你的身份：" + human.role.emoji + " " + human.role.displayName)
            }

            bgmPlayer.setNight(isNightPhase(state.currentPhase))
            if (snapshot.waitingOperation != null) {
                restoreWaitingOperation(snapshot)
            } else {
                updatePlayingState()
                gameLoop()
            }
            true
        } catch (e: Exception) {
            Log.e("GameVM", "continueGame 失败: ${e.message}", e)
            _uiState.value = GameUiState.Idle
            false
        }
    }
    private fun restoreWaitingOperation(snapshot: GameSessionSnapshot) {
        val operation = snapshot.waitingOperation ?: return
        val human = engine.state.players.firstOrNull { it.isHuman } ?: return
        waitingForHuman = true
        when (operation) {
            "vote" -> updatePlayingState(
                needsInput = true,
                inputPrompt = snapshot.inputPrompt,
                votableTargets = engine.getVotableTargets(human.playerIndex).map { it.toPlayerInfo() }
            )
            "pk_vote" -> {
                val candidates = engine.state.players.filter {
                    it.isAlive && engine.state.pkCandidates?.contains(it.playerIndex) == true
                }
                updatePlayingState(needsInput = true, inputPrompt = snapshot.inputPrompt, votableTargets = candidates.map { it.toPlayerInfo() })
            }
            "election_vote" -> {
                needsElectionVote = true
                val candidates = engine.state.players.filter { it.playerIndex in electionCandidateIndices }
                updatePlayingState(needsInput = true, inputPrompt = snapshot.inputPrompt, votableTargets = candidates.map { it.toPlayerInfo() })
            }
            "speech_order" -> {
                needsSpeechOrderSelect = true
                updatePlayingState(needsInput = true, inputPrompt = snapshot.inputPrompt)
            }
            "badge" -> updatePlayingState(
                needsBadgeSelect = true,
                badgeTargets = engine.state.alivePlayers.map { it.playerIndex } + listOf(-1)
            )
            "hunter" -> promptHunterShoot(human)
            "wolf_king" -> updatePlayingState(
                needsInput = true,
                inputPrompt = snapshot.inputPrompt,
                needsWolfKingTake = true,
                votableTargets = engine.state.alivePlayers.filter { it.playerIndex != human.playerIndex }.map { it.toPlayerInfo() }
            )
            "last_words" -> {
                val dead = if (engine.state.isLastWordsAfterVote) {
                    engine.state.players.filter { it.playerIndex == engine.state.lastWordsPlayerIndex }
                } else {
                    engine.state.players.filter { !it.isAlive && it.diedRound == engine.state.currentRound }
                }
                val current = dead.getOrNull((lastWordsCursor - 1).coerceAtLeast(0)) ?: dead.firstOrNull()
                updatePlayingState(
                    needsInput = true,
                    inputPrompt = snapshot.inputPrompt,
                    deadThisRound = listOfNotNull(current?.toPlayerInfo())
                )
            }
            "speech", "pk_speech" -> updatePlayingState(
                needsInput = true,
                inputPrompt = snapshot.inputPrompt,
                currentSpeaker = human.playerIndex
            )
            "witch" -> updatePlayingState(
                needsInput = true,
                inputPrompt = snapshot.inputPrompt,
                nightTarget = engine.state.wolfKillTarget
            )
            else -> updatePlayingState(needsInput = true, inputPrompt = snapshot.inputPrompt)
        }
    }

    // ========== 阶段处理 ==========

    private suspend fun processPhase() {
        // 如果正在等待真人输入，不要重复处理
        if (waitingForHuman) return

        val state = engine.state
        val phase = state.currentPhase
        bgmPlayer.setNight(isNightPhase(phase))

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

        val wolves = engine.state.aliveWolves
        val human = engine.state.players.firstOrNull { it.isHuman }

        if (human != null && (human.role == Role.WEREWOLF || human.role == Role.WOLF_KING)
            && human.isAlive && !humanDead) {
            // 真人狼人/狼王且存活：让真人选择刀谁
            addSystemMessage("🐺", "狼人请睁眼，开始讨论刀谁...")
            waitingForHuman = true
            updatePlayingState(needsInput = true, inputPrompt = "和队友讨论完毕，选择要刀杀的目标（可自刀）")
        } else {
            // 非狼人视角（平民/神职/观战非狼视角）不显示狼人阶段细节
            if (viewerSeesRole(Role.WEREWOLF)) {
                addSystemMessage("🐺", "狼人请睁眼，选择今晚袭击的目标...")
            }
            // AI 狼人直接决策（去掉逐个讨论的串行 LLM 调用，缩短夜晚等待）
            if (wolves.isNotEmpty()) {
                val aiWolf = wolves.filter { !it.isHuman }.randomOrNull() ?: wolves.random()
                val persona = personas[aiWolf.personaId]
                val target = if (persona != null) {
                    try {
                        val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                        val decision = withTimeoutOrNull(30_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("wolf", persona, aiWolf, engine.state, buildSecretInfo(aiWolf), chatContext)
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
                if (viewerSeesRole(Role.WEREWOLF)) {
                    addSystemMessage("🔪", "狼人选择袭击 ${target}号")
                }
                gameRecorder.recordNightAction(engine.state.currentRound, "wolf", aiWolf.playerIndex, target, "kill", null)
            }
            // 夜间行动完成，推进到下一阶段（预言家/女巫/天亮），否则 gameLoop 会重复执行本阶段
            engine.advancePhase()
        }
    }

    private suspend fun handleGuardNight(humanDead: Boolean = false) {
        if (viewerSeesRole(Role.GUARD)) {
            addSystemMessage("🛡️", "守卫请睁眼，选择要守护的人")
        }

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
                        val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                        val decision = withTimeoutOrNull(30_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("guard", persona, guard, engine.state, buildSecretInfo(guard), chatContext)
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
                gameRecorder.recordNightAction(
                    engine.state.currentRound, "guard", guard.playerIndex,
                    if (target > 0) target else null,
                    if (target > 0) "protect" else "skip", null
                )
            }
            // 守卫行动完成（或无守卫），推进到狼人阶段
            engine.advancePhase()
        }
    }

    private suspend fun handleSeerNight(humanDead: Boolean = false) {
        val showSeerInfo = viewerSeesRole(Role.SEER)
        if (showSeerInfo) {
            addSystemMessage("🔮", "预言家请睁眼，选择要查验的人")
        }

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
                        val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                        val decision = withTimeoutOrNull(30_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("seer", persona, seer, engine.state, buildSecretInfo(seer), chatContext)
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
                if (showSeerInfo) {
                    addSystemMessage("🔍", "预言家查验 ${target}号 是 $resultText")
                }
                gameRecorder.recordNightAction(engine.state.currentRound, "seer", seer.playerIndex, target, "check", result)
            }
            // 查验完成（或无预言家），推进到女巫阶段
            engine.advancePhase()
        }
    }

    private suspend fun handleWitchNight(humanDead: Boolean = false) {
        val showWitchInfo = viewerSeesRole(Role.WITCH)
        if (showWitchInfo) {
            addSystemMessage("🧪", "女巫请睁眼")
        }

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
                if (showWitchInfo) {
                    if (wolfTarget != null) addSystemMessage("👁️", "今晚被刀的是 ${wolfTarget}号")
                    else addSystemMessage("👁️", "今晚无人被刀")
                }
                if (persona != null) {
                    var llmFailed = false
                    try {
                        val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                        val decision = withTimeoutOrNull(30_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.makeNightDecision("witch", persona, witchPlayer, state, buildSecretInfo(witchPlayer), chatContext)
                            }
                        }
                        if (decision != null && decision.action != "error" && decision.action.isNotBlank()) {
                            when (decision.action) {
                                "save" -> {
                                    if (wolfTarget != null && !state.isWitchSaveUsed) {
                                        val success = engine.witchSave(wolfTarget)
                                        if (success) {
                                            addSystemMessageIf(showWitchInfo, "💚", "$witchName 救了 ${wolfTarget}号")
                                            gameRecorder.recordNightAction(state.currentRound, "witch", witchPlayer.playerIndex, wolfTarget, "save", "success")
                                        } else {
                                            addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 无法救下 ${wolfTarget}号，跳过了用药")
                                        }
                                    } else {
                                        addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 跳过了用药")
                                    }
                                }
                                "poison" -> {
                                    val tIdx = decision.targetIndex
                                    if (tIdx > 0 && !state.isWitchPoisonUsed) {
                                        engine.witchPoison(tIdx)
                                        addSystemMessageIf(showWitchInfo, "☠️", "$witchName 毒杀了 ${tIdx}号")
                                        gameRecorder.recordNightAction(state.currentRound, "witch", witchPlayer.playerIndex, tIdx, "poison", null)
                                    } else {
                                        addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 跳过了用药")
                                    }
                                }
                                else -> {
                                    addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 跳过了用药")
                                    gameRecorder.recordNightAction(state.currentRound, "witch", witchPlayer.playerIndex, null, "skip", null)
                                }
                            }
                        } else {
                            llmFailed = true
                        }
                    } catch (_: Exception) {
                        llmFailed = true
                    }
                    if (llmFailed) {
                        // LLM 超时或异常，降级为救人（避免游戏卡住）
                        if (wolfTarget != null && !state.isWitchSaveUsed && engine.witchSave(wolfTarget)) {
                            addSystemMessageIf(showWitchInfo, "💚", "$witchName 救了 ${wolfTarget}号")
                            gameRecorder.recordNightAction(state.currentRound, "witch", witchPlayer.playerIndex, wolfTarget, "save", "success")
                        } else {
                            addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 跳过了用药")
                        }
                    }
                } else {
                    // persona 为空，降级跳过
                    addSystemMessageIf(showWitchInfo, "⏭️", "$witchName 跳过了用药")
                }
            }
            // 女巫行动完成（或无女巫），夜晚行动全部结束，推进到天亮
            engine.advancePhase()
        }
    }

    // ========== 天亮 ==========

    private suspend fun handleDaybreak() {
        if (nightResolved) {
            if (!processNightChiefBadge()) {
                if (engine.tryFinalizeGameOver()) {
                    handleGameOver()
                    return
                }
                engine.advancePhase()
            }
            return
        }
        nightResolved = true

        val result = engine.resolveNight()
        addSystemMessage("☀️", "天亮了！${result.deathDescription}")

        val dead = result.deadPlayers
        if (dead.isNotEmpty()) {
            updatePlayingState(deadThisRound = dead.map { it.toPlayerInfo() })
        }

        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }

        for (player in dead) {
            if (player.role == Role.HUNTER && player.diedReason != "poisoned") {
                addSystemMessage("🔫", "猎人 ${player.playerIndex}号 被杀，可以开枪带走一人")
                if (player.isHuman) {
                    promptHunterShoot(player)
                    return
                }
                val shot = handleDeadHunterShoot(player)
                if (handleDeathChain(shot)) return
                if (engine.state.isGameOver) {
                    handleGameOver()
                    return
                }
            }
        }

        val deadWolfKing = dead.firstOrNull { it.role == Role.WOLF_KING && it.diedReason != "poisoned" }
        if (deadWolfKing != null && handleDeathChain(deadWolfKing)) return
        if (engine.state.isGameOver) {
            handleGameOver()
            return
        }

        if (!processNightChiefBadge()) {
            if (engine.tryFinalizeGameOver()) {
                handleGameOver()
                return
            }
            engine.advancePhase()
        }
    }

    /**
     * 警长夜间死亡后的警徽处理
     * @return true 表示已弹窗等待真人选择，调用方应暂停；AI 决策则同步完成后返回 false
     */
    private suspend fun processNightChiefBadge(): Boolean {
        val state = engine.state
        val chiefIndex = state.policeChief ?: return false
        if (state.isPoliceBadgeDestroyed) return false
        val chief = state.players.firstOrNull { it.playerIndex == chiefIndex } ?: return false
        if (chief.isAlive) return false

        addSystemMessage("⭐", "警长 ${chiefIndex}号 夜间死亡，请处理警徽")
        val aliveIndices = state.alivePlayers.map { it.playerIndex }
        if (aliveIndices.isEmpty()) return false

        if (chief.isHuman) {
            waitingForHuman = true
            updatePlayingState(needsBadgeSelect = true, badgeTargets = aliveIndices + listOf(-1))
            return true
        }

        handleAIBadgeDecision(chief, aliveIndices)
        return false
    }

    private suspend fun handleLastWords() {
        val state = engine.state
        val dead = if (state.isLastWordsAfterVote) {
            val idx = state.lastWordsPlayerIndex
            state.players.filter { it.playerIndex == idx && !it.isAlive }
        } else {
            if (state.currentRound != 1) {
                lastWordsCursor = 0
                engine.advancePhase()
                return
            }
            state.players.filter { !it.isAlive && it.diedRound == state.currentRound }
        }
        if (dead.isEmpty()) {
            lastWordsCursor = 0
            engine.advancePhase()
            return
        }

        while (lastWordsCursor < dead.size) {
            val player = dead[lastWordsCursor]
            lastWordsCursor++
            val currentDead = listOf(player.toPlayerInfo())

            if (player.isHuman) {
                updatePlayingState(
                    deadThisRound = currentDead,
                    lastWordsContent = null,
                    lastWordsGenerating = false
                )
                awaitSpeechIdle()
                addSystemMessage("💀", "${player.playerIndex}号 你已死亡，请发表遗言")
                waitingForHuman = true
                startHumanSpeechTimer()
                updatePlayingState(
                    needsInput = true,
                    inputPrompt = "发表你的遗言（遗言结束后你将无法参与后续操作）",
                    deadThisRound = currentDead,
                    lastWordsContent = null,
                    lastWordsGenerating = false
                )
                return
            }

            val persona = personas[player.personaId]
            val name = persona?.name ?: "${player.playerIndex}号"
            addSystemMessage("💀", "${player.playerIndex}号 $name 发表遗言")
            if (persona != null) {
                // 等上一位遗言播报完再切到下一位，避免生成状态覆盖仍在播放的遗言
                awaitSpeechIdle()
                // 下一位死者开始前清空上一位遗言，再标记正在生成
                updatePlayingState(
                    deadThisRound = currentDead,
                    lastWordsContent = null,
                    lastWordsGenerating = true
                )
                val startMs = System.currentTimeMillis()
                val historySnapshot = recentConversation(10)
                var content = "我...不知道该说什么..."
                try {
                    val result = withTimeoutOrNull(30_000) {
                        withContext(Dispatchers.IO) {
                            aiEngine.generateSpeech(persona, player, engine.state,
                                historySnapshot,
                                "你已死亡，发表遗言")
                        }
                    }
                    if (result != null) content = result.content
                } catch (_: Exception) {
                }
                val elapsed = System.currentTimeMillis() - startMs
                recordSpeechTime(player.playerIndex, elapsed)
                gameRecorder.recordSpeech(state.currentRound, player.playerIndex, content, player.personaId, true, "last_words")
                updatePlayingState(
                    deadThisRound = currentDead,
                    lastWordsContent = content,
                    lastWordsGenerating = false
                )
                enqueueSpokenMessage(chatSender(player), persona.emoji, content, persona.voiceId, durationMs = elapsed)
            } else {
                updatePlayingState(
                    deadThisRound = currentDead,
                    lastWordsContent = "我...不知道该说什么...",
                    lastWordsGenerating = false
                )
            }
        }

        awaitSpeechIdle()
        lastWordsCursor = 0
        engine.advancePhase()
        updatePlayingState(lastWordsContent = null, lastWordsGenerating = false)
    }

    /**
     * 真人玩家发表遗言
     */
    fun onHumanLastWords(content: String) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val emoji = persona?.emoji ?: "👤"
            val elapsed = takeHumanSpeechDuration()
            if (elapsed != null) recordSpeechTime(human.playerIndex, elapsed)
            addChatMessage(chatSender(human), emoji, content, isMe = true, durationMs = elapsed)
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false, "last_words")
            waitingForHuman = false
            updatePlayingState(needsInput = false, lastWordsContent = content, lastWordsGenerating = false)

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
                // 简化：真人默认参选（后面会进入投票环节）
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
            policeElectionHeld = true
            return
        }

        // 竞选宣言
        addSystemMessage("🎤", "竞选宣言阶段")
        for (cand in candidates) {
            if (!cand.isHuman) {
                val persona = personas[cand.personaId]
                if (persona != null) {
                    val startMs = System.currentTimeMillis()
                    val secretSnapshot = buildSecretInfo(cand)
                    try {
                        val result = withTimeoutOrNull(30_000) {
                            withContext(Dispatchers.IO) {
                                aiEngine.generateSpeech(persona, cand, engine.state,
                                    "你是参选警长的候选人，请发表竞选宣言",
                                    secretSnapshot)
                            }
                        }
                        val elapsed = System.currentTimeMillis() - startMs
                        val content = result?.content ?: "请大家投我一票！"
                        recordSpeechTime(cand.playerIndex, elapsed)
                        gameRecorder.recordSpeech(engine.state.currentRound, cand.playerIndex, content, cand.personaId, true, "police_election")
                        enqueueSpokenMessage(chatSender(cand), persona.emoji, content, persona.voiceId, prefix = "【竞选宣言】", durationMs = elapsed)
                    } catch (_: Exception) {
                        val elapsed = System.currentTimeMillis() - startMs
                        recordSpeechTime(cand.playerIndex, elapsed)
                        enqueueSpokenMessage(chatSender(cand), persona.emoji, "请大家投我一票！", persona.voiceId, prefix = "【竞选宣言】", durationMs = elapsed)
                    }
                }
            }
        }

        // 等所有竞选宣言说完再开始投票
        awaitSpeechIdle()

        // 投票选警长
        addSystemMessage("🗳️", "投票选举警长")

        // 先收集 AI 投票
        val electionVotes = mutableMapOf<Int, Int>() // voterIndex -> candidateIndex
        for (voter in alivePlayers) {
            if (!voter.isHuman) {
                val others = candidates.filter { it.playerIndex != voter.playerIndex }
                if (others.isNotEmpty()) {
                    val target = others.random().playerIndex
                    electionVotes[voter.playerIndex] = target
                    gameRecorder.recordVote(engine.state.currentRound, voter.playerIndex, target, voteType = "police_election")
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

    /** 真人提交警长选举投票（candidateIndex <= 0 表示弃票） */
    fun submitElectionVote(candidateIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            needsElectionVote = false
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            gameRecorder.recordVote(engine.state.currentRound, human.playerIndex, candidateIndex.takeIf { it > 0 }, voteType = "police_election")
            if (candidateIndex > 0) {
                pendingElectionAIVotes[human.playerIndex] = candidateIndex
                addSystemMessage("🗳️", "你投了 ${candidateIndex}号 参选警长")
            } else {
                addSystemMessage("🗳️", "你选择了弃票")
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            val candidates = engine.state.players.filter { it.playerIndex in electionCandidateIndices }
            finishElection(pendingElectionAIVotes, candidates, engine.state.alivePlayers)

            // 真人当选警长需要选发言顺序（已在 finishElection 里置位，等 onHumanSpeechOrderSelect）
            if (waitingForHuman || needsSpeechOrderSelect) {
                autoSave()
                return@launch
            }
            if (!engine.state.isGameOver) resumeGameLoop()
        }
    }

    /** 统计警长选举票数并宣布结果 */
    private suspend fun finishElection(
        electionVotes: Map<Int, Int>,
        candidates: List<Player>,
        alivePlayers: List<Player>
    ) {
        policeElectionHeld = true
        val voteCounts = electionVotes.values.groupingBy { it }.eachCount()
        val maxVotes = voteCounts.maxByOrNull { it.value }?.value ?: 0
        val winners = voteCounts.filter { it.value == maxVotes }.keys.toList()

        if (winners.size == 1) {
            val chiefIndex = winners.first()
            val chief = alivePlayers.firstOrNull { it.playerIndex == chiefIndex }
            if (chief == null) {
                addSystemMessage("⚖️", "警长选举异常，无人当选警长")
                return
            }
            // 同步 state 与 Player 的警长状态
            engine.setPoliceChief(chiefIndex)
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
        if (currentBoardSize == 12 && state.currentRound == 1 && state.policeChief == null && !policeElectionHeld) {
            handlePoliceElection()
            // 等真人投选举票 / 真人警长选发言顺序时，必须停在这里，否则选举还没结束就继续发言了
            if (waitingForHuman || needsSpeechOrderSelect) {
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

        // 保存发言顺序，供 onHumanSpeech 恢复使用
        currentDaySpeechOrder = alivePlayers.toList()

        // 按顺序发言：AI 到真人停下，真人说完后继续剩余 AI
        for (player in alivePlayers) {
            if (player.isHuman) {
                // 先等前面 AI 的语音/文字播完，再轮到真人发言
                awaitSpeechIdle()
                waitingForHuman = true
                startHumanSpeechTimer()
                updatePlayingState(needsInput = true, inputPrompt = "轮到你发言了", currentSpeaker = player.playerIndex)
                return
            }
            generateAISpeech(player)
        }

        // 等所有发言文字/语音播放完，再进入投票（文字与语音保持同步）
        awaitSpeechIdle()
        // 所有发言完毕（纯 AI 模式或真人已死亡），进入投票
        engine.advancePhase()
    }

    // ========== 投票 ==========

    private suspend fun handleVoting() {
        addSystemMessage("🗳️", "投票时间！请投票选出你认为的狼人")
        addSystemMessage("⏳", "所有玩家正在思考投票...")

        val alivePlayers = engine.state.alivePlayers.filter { it.canVote() }
        val conversationHistory = recentConversation(15)

        // 收集所有 AI 投票：全部同时发给 AI，等最慢的一个返回后统一公布结果
        pendingAIVotes.clear()
        val results = coroutineScope {
            alivePlayers.filter { !it.isHuman }.map { player ->
                async(Dispatchers.IO) {
                    val persona = personas[player.personaId]
                    val target = if (persona != null) {
                        try {
                            withTimeoutOrNull(30_000) {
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
            gameRecorder.recordVote(engine.state.currentRound, player.playerIndex, target,
                isPoliceVote = engine.state.policeChief == player.playerIndex)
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
            val isPolice = engine.state.policeChief != null && engine.state.policeChief == humanPlayerIndex
            gameRecorder.recordVote(
                engine.state.currentRound,
                humanPlayerIndex,
                targetIndex,
                isPolice,
                if (engine.state.currentPhase == GameState.Phase.PK_VOTING) "pk" else "normal"
            )

            // 合并：真人投票 + 预收集的 AI 投票
            val allVotes = mutableListOf(vote)
            allVotes.addAll(pendingAIVotes)
            pendingAIVotes.clear()
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            // 根据当前阶段决定走普通投票还是 PK 投票
            if (engine.state.currentPhase == GameState.Phase.PK_VOTING) {
                val pkIndices = engine.state.pkCandidates ?: emptyList()
                val pkCandidates = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive() }
                processPKVotes(allVotes, pkCandidates)
            } else {
                processVotes(allVotes)
            }

            if (waitingForHuman) {
                autoSave()
                return@launch
            }
            if (!engine.state.isGameOver || engine.state.currentPhase == GameState.Phase.LAST_WORDS) {
                resumeGameLoop()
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
            addSystemMessage("💀", "${votedOut.playerIndex}号 被投票出局")

            // 白痴翻牌免死（engine 已恢复其存活），无后续死亡结算
            if (votedOut.isAlive) {
                addSystemMessage("🤡", "白痴亮出身份，免于出局（失去投票权）")
                engine.state.pkCandidates = null
                engine.advancePhase()
                return
            }

            // 检查猎人
            if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
                addSystemMessage("🔫", "猎人可以开枪带走一人")
                if (votedOut.isHuman) {
                    pendingVoteOutPlayer = votedOut
                    promptHunterShoot(votedOut)
                    return
                }
                val shot = handleDeadHunterShoot(votedOut)
                // 打到狼王/猎人会触发连锁；流被接管时记住本次出局玩家，等真人操作完继续收尾
                if (handleDeathChain(shot)) {
                    if (pendingVoteOutPlayer == null) pendingVoteOutPlayer = votedOut
                    return
                }
            }

            // 狼王带人 / 警徽 / 游戏结束 / 推进阶段
            if (afterVoteOut(votedOut)) return
        } else {
            // 全部弃权
            addSystemMessage("🤷", "无人被投票出局")
            engine.advancePhase()
        }
    }

    // ========== 出局后续处理（猎枪 / 狼王带人 / 警徽） ==========

    /** 提示真人猎人选择开枪目标 */
    private fun promptHunterShoot(hunter: Player) {
        val targets = engine.getVotableTargets(hunter.playerIndex)
        waitingForHuman = true
        updatePlayingState(
            needsInput = true,
            inputPrompt = "作为猎人，选择开枪目标",
            needsHunterShoot = true,
            votableTargets = targets.map { it.toPlayerInfo() }
        )
    }

    /** AI 猎人死亡后开枪（被刀/被投出/被狼王带走/被射杀，毒杀除外）
     *  @return 被带走的玩家（没有开枪时返回 null） */
    private suspend fun handleDeadHunterShoot(hunter: Player): Player? {
        if (hunter.role != Role.HUNTER || hunter.isAlive) return null
        if (!engine.canHunterShoot(hunter.playerIndex)) return null
        val persona = personas[hunter.personaId]
        val shootTarget = if (persona != null) {
            try {
                val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                val decision = withTimeoutOrNull(30_000) {
                    withContext(Dispatchers.IO) {
                        aiEngine.makeNightDecision("hunter", persona, hunter, engine.state, buildSecretInfo(hunter), chatContext)
                    }
                }
                val t = decision?.targetIndex ?: -1
                if (t > 0 && engine.state.alivePlayers.any { it.playerIndex == t }) t
                else engine.getRandomTarget(hunter.playerIndex)
            } catch (_: Exception) {
                engine.getRandomTarget(hunter.playerIndex)
            }
        } else {
            engine.getRandomTarget(hunter.playerIndex)
        }
        val name = persona?.name ?: "${hunter.playerIndex}号"
        if (shootTarget <= 0) {
            addSystemMessage("🔫", "$name 选择不开枪")
            return null
        }
        engine.hunterShoot(hunter.playerIndex, shootTarget)
        addSystemMessage("🔫", "$name 开枪带走了 ${shootTarget}号")
        return engine.state.players.firstOrNull { it.playerIndex == shootTarget }
    }

    /**
     * 处理“死亡引发的连锁效果”：狼王带人 / 猎人被射杀后开枪
     * @return true 表示流程被接管（等待真人输入或游戏已结束）
     */
    private suspend fun handleDeathChain(deadPlayer: Player?): Boolean {
        if (deadPlayer == null || deadPlayer.isAlive) return false

        if (deadPlayer.role == Role.WOLF_KING && engine.canWolfKingTakeSomeone(deadPlayer.playerIndex)) {
            if (deadPlayer.isHuman && engine.state.policeChief == deadPlayer.playerIndex && !engine.state.isPoliceBadgeDestroyed) {
                pendingBadgePlayer = deadPlayer
            }
            if (handleWolfKingTake(deadPlayer)) return true
        }

        if (deadPlayer.role == Role.HUNTER && engine.canHunterShoot(deadPlayer.playerIndex)) {
            if (deadPlayer.isHuman && engine.state.policeChief == deadPlayer.playerIndex && !engine.state.isPoliceBadgeDestroyed) {
                pendingBadgePlayer = deadPlayer
            }
            addSystemMessage("🔫", "${deadPlayer.playerIndex}号 猎人出局，可以开枪")
            if (deadPlayer.isHuman) {
                promptHunterShoot(deadPlayer)
                return true
            }
            val shot = handleDeadHunterShoot(deadPlayer)
            if (handleDeathChain(shot)) return true
        }

        if (engine.state.policeChief == deadPlayer.playerIndex && !engine.state.isPoliceBadgeDestroyed) {
            addSystemMessage("⭐", "警长 ${deadPlayer.playerIndex}号 出局，请处理警徽")
            val aliveIndices = engine.state.alivePlayers.map { it.playerIndex }
            if (deadPlayer.isHuman) {
                waitingForHuman = true
                updatePlayingState(needsBadgeSelect = true, badgeTargets = aliveIndices + listOf(-1))
                return true
            }
            handleAIBadgeDecision(deadPlayer, aliveIndices)
        }
        return false
    }

    /**
     * 狼王死亡后带走一人（被投票出局/被枪杀/自爆，毒杀除外）
     * @return true 表示已接管流程（等待真人选择），调用方应直接 return
     */
    private suspend fun handleWolfKingTake(wolfKing: Player): Boolean {
        if (!engine.canWolfKingTakeSomeone(wolfKing.playerIndex)) return false
        addSystemMessage("👑", "狼王 ${wolfKing.playerIndex}号 可以带走一名玩家")

        val candidates = engine.state.alivePlayers.filter { it.playerIndex != wolfKing.playerIndex }
        if (candidates.isEmpty()) return false

        if (wolfKing.isHuman) {
            waitingForHuman = true
            updatePlayingState(
                needsInput = true,
                inputPrompt = "作为狼王，选择要带走的玩家",
                needsWolfKingTake = true,
                votableTargets = candidates.map { it.toPlayerInfo() }
            )
            return true
        }

        // AI 狼王：LLM 决策带走目标，超时/失败降级为随机
        val persona = personas[wolfKing.personaId]
        val target = if (persona != null) {
            try {
                val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                val decision = withTimeoutOrNull(30_000) {
                    withContext(Dispatchers.IO) {
                        aiEngine.makeNightDecision("wolf", persona, wolfKing, engine.state,
                            "你是狼王，你已出局。请选择带走一名玩家（target=玩家编号）", chatContext)
                    }
                }
                val t = decision?.targetIndex ?: -1
                if (t > 0 && candidates.any { it.playerIndex == t }) t
                else candidates.random().playerIndex
            } catch (_: Exception) {
                candidates.random().playerIndex
            }
        } else {
            candidates.random().playerIndex
        }
        if (engine.wolfKingTakeSomeone(wolfKing.playerIndex, target)) {
            addSystemMessage("👑", "狼王带走了 ${target}号")
            // 被带走的是猎人 / 狼王时可以继续连锁（猎人开枪、狼王带人）
            val taken = engine.state.players.firstOrNull { it.playerIndex == target }
            if (taken != null && handleDeathChain(taken)) return true
        }
        return false
    }

    /**
     * 投票出局的后续处理：狼王带人 → 警徽 → 游戏结束检查 → 推进阶段
     * @return true 表示流程已接管（等待真人输入或游戏已结束），调用方应直接 return
     */
    private suspend fun afterVoteOut(votedOut: Player): Boolean {
        if (votedOut.role == Role.WOLF_KING) {
            if (handleWolfKingTake(votedOut)) {
                pendingVoteOutPlayer = votedOut
                return true
            }
        }

        // 警长出局，处理警徽
        if (engine.state.policeChief == votedOut.playerIndex && !engine.state.isPoliceBadgeDestroyed) {
            addSystemMessage("⭐", "警长出局，请处理警徽")
            val aliveIndices = engine.state.alivePlayers
                .filter { it.playerIndex != votedOut.playerIndex }
                .map { it.playerIndex }
            if (votedOut.isHuman) {
                // 真人警长：弹出选择 UI（-1=撕毁警徽）
                pendingVoteOutPlayer = votedOut
                waitingForHuman = true
                updatePlayingState(needsBadgeSelect = true, badgeTargets = aliveIndices + listOf(-1))
                return true
            }
            handleAIBadgeDecision(votedOut, aliveIndices)
        }

        engine.tryFinalizeGameOver()
        engine.enterVoteOutLastWords(votedOut.playerIndex)
        return false
    }

    /**
     * 真人完成猎枪/狼王/警徽操作后，继续被暂停的出局后续流程
     * @return true 表示流程再次被接管（等待真人或游戏结束）
     */
    private suspend fun continueAfterPending(): Boolean {
        val pending = pendingVoteOutPlayer ?: return false
        pendingVoteOutPlayer = null
        return afterVoteOut(pending)
    }

    private suspend fun continuePendingChainBadge(): Boolean {
        val pending = pendingBadgePlayer ?: return false
        pendingBadgePlayer = null
        if (engine.state.policeChief != pending.playerIndex || engine.state.isPoliceBadgeDestroyed) return false

        addSystemMessage("⭐", "警长 ${pending.playerIndex}号 出局，请处理警徽")
        val aliveIndices = engine.state.alivePlayers.map { it.playerIndex }
        if (pending.isHuman) {
            waitingForHuman = true
            updatePlayingState(needsBadgeSelect = true, badgeTargets = aliveIndices + listOf(-1))
            return true
        }
        handleAIBadgeDecision(pending, aliveIndices)
        return false
    }

    /** AI 警长死亡后的警徽处理：LLM 决定转移或撕毁，超时/失败默认转移 */
    private suspend fun handleAIBadgeDecision(chief: Player, aliveIndices: List<Int>) {
        if (aliveIndices.isEmpty()) {
            engine.clearPoliceChief()
            addSystemMessage("⭐", "警徽被撕毁")
            return
        }
        val chiefPersona = personas[chief.personaId]
        if (chiefPersona != null) {
            try {
                val chatContext = messages.takeLast(10).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
                val badgeDecision = withTimeoutOrNull(30_000) {
                    withContext(Dispatchers.IO) {
                        aiEngine.makeNightDecision("police_badge", chiefPersona, chief, engine.state, buildSecretInfo(chief), chatContext)
                    }
                }
                val transferTo = badgeDecision?.targetIndex ?: -1
                if (transferTo > 0 && aliveIndices.contains(transferTo)) {
                    engine.transferPoliceBadge(transferTo)
                    addSystemMessage("⭐", "警徽转移给 ${transferTo}号")
                } else {
                    engine.clearPoliceChief()
                    addSystemMessage("⭐", "警徽被撕毁")
                }
            } catch (_: Exception) {
                // 默认转移给第一个存活玩家
                engine.transferPoliceBadge(aliveIndices.first())
                addSystemMessage("⭐", "警徽转移给 ${aliveIndices.first()}号")
            }
        } else {
            engine.clearPoliceChief()
            addSystemMessage("⭐", "警徽被撕毁")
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
                generateAIPKSpeech(player)
            } else {
                awaitSpeechIdle()
                waitingForHuman = true
                startHumanSpeechTimer()
                updatePlayingState(needsInput = true, inputPrompt = "PK发言", currentSpeaker = player.playerIndex)
                return
            }
        }
        // 等 PK 发言全部播完，进入 PK 投票
        awaitSpeechIdle()
        engine.nextPhase()
    }

    /** AI 的 PK 发言 */
    private suspend fun generateAIPKSpeech(player: Player) {
        val persona = personas[player.personaId] ?: return
        updatePlayingState(isProcessing = true, currentSpeaker = player.playerIndex)
        val startMs = System.currentTimeMillis()
        val historySnapshot = recentConversation(10)
        try {
            val result = withTimeoutOrNull(30_000) {
                withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona, player, engine.state,
                        historySnapshot,
                        "PK发言，为自己辩护")
                }
            }
            val elapsed = System.currentTimeMillis() - startMs
            val content = result?.content ?: "我是好人，请不要投我！"
            recordSpeechTime(player.playerIndex, elapsed)
            gameRecorder.recordSpeech(engine.state.currentRound, player.playerIndex, content, player.personaId, true, "pk_speech")
            enqueueSpokenMessage(chatSender(player), persona.emoji, content, persona.voiceId, prefix = "【PK】", durationMs = elapsed)
        } catch (_: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            recordSpeechTime(player.playerIndex, elapsed)
            enqueueSpokenMessage(chatSender(player), persona.emoji, "我是好人，请不要投我！", persona.voiceId, prefix = "【PK】", durationMs = elapsed)
        }
        updatePlayingState(currentSpeaker = null)
    }

    /** 真人提交 PK 发言，继续剩余 PK 候选人后进入 PK 投票 */
    fun onHumanPKSpeech(content: String) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val elapsed = takeHumanSpeechDuration()
            if (elapsed != null) recordSpeechTime(human.playerIndex, elapsed)
            addChatMessage(chatSender(human), persona?.emoji ?: "👤", "【PK】$content", isMe = true, durationMs = elapsed)
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false, "pk_speech")
            waitingForHuman = false
            updatePlayingState(needsInput = false, currentSpeaker = null)

            // 继续真人之后的 PK 候选人发言
            val pkIndices = engine.state.pkCandidates ?: emptyList()
            val pkPlayers = engine.state.players.filter { it.playerIndex in pkIndices && it.isAlive }
            val humanIdx = pkPlayers.indexOfFirst { it.isHuman }
            val remaining = if (humanIdx >= 0 && humanIdx + 1 < pkPlayers.size)
                pkPlayers.subList(humanIdx + 1, pkPlayers.size) else emptyList()
            for (player in remaining) {
                if (!player.isHuman) generateAIPKSpeech(player)
            }

            // 等剩余 PK 发言播完，进入 PK 投票
            awaitSpeechIdle()
            engine.nextPhase()
            resumeGameLoop()
        }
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
        val voters = engine.state.alivePlayers.filter { it.playerIndex !in pkSet && it.canVote() }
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
                            withTimeoutOrNull(30_000) {
                                aiEngine.decideVote(persona, voter, engine.state, conversationHistory)
                            }?.takeIf { target -> pkPlayers.any { it.playerIndex == target } }
                                ?: pkPlayers.random().playerIndex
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
            gameRecorder.recordVote(
                engine.state.currentRound,
                voter.playerIndex,
                target,
                isPoliceVote = engine.state.policeChief == voter.playerIndex,
                voteType = "pk"
            )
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
            addSystemMessage("💀", "${votedOut.playerIndex}号 被PK投票出局")
            engine.state.pkCandidates = null

            // 白痴翻牌免死，无后续死亡结算
            if (votedOut.isAlive) {
                addSystemMessage("🤡", "白痴亮出身份，免于出局（失去投票权）")
                engine.advancePhase()
                return
            }

            // 检查猎人
            if (votedOut.role == Role.HUNTER && !engine.state.isGameOver) {
                addSystemMessage("🔫", "猎人可以开枪带走一人")
                if (votedOut.isHuman) {
                    pendingVoteOutPlayer = votedOut
                    promptHunterShoot(votedOut)
                    return
                }
                val shot = handleDeadHunterShoot(votedOut)
                if (handleDeathChain(shot)) {
                    if (pendingVoteOutPlayer == null) pendingVoteOutPlayer = votedOut
                    return
                }
            }

            // 狼王带人 / 警徽 / 游戏结束 / 推进阶段
            if (afterVoteOut(votedOut)) return
        } else {
            addSystemMessage("🤷", "PK投票无人出局")
            engine.state.pkCandidates = null
            engine.advancePhase()
        }
    }

    // ========== 游戏结束 ==========

    private suspend fun handleGameOver() {
        if (gameOverHandled) return
        gameOverHandled = true
        val state = engine.state
        val winnerText = if (state.winner == "wolf") "🐺 狼人胜利！" else "😇 好人胜利！"
        addSystemMessage("🏆", winnerText)

        bgmPlayer.stop()
        resetSpeechPipeline()

        gameRecorder.flush()
        gameRecorder.stopRecording()
        val durationMs = (System.currentTimeMillis() - state.startedAt).coerceAtLeast(0L)

        // 更新 Room 对局记录（全部放到 IO 线程：主线程访问 Room 会直接抛 IllegalStateException 崩溃）
        val human = state.players.firstOrNull { it.isHuman }
        try {
            withContext(Dispatchers.IO) {
                // 先把本局那条 status='playing' 的记录收尾（真人局/观战局都存在），找不到再新建
                val playingGames = gameDao.getPlayingGames()
                if (playingGames.isNotEmpty()) {
                    val game = playingGames.first()
                    game.status = "finished"
                    game.winnerCamp = state.winner ?: "good"
                    game.roundsPlayed = state.currentRound
                    game.durationMs = durationMs
                    game.finishedAt = System.currentTimeMillis()
                    gameDao.updateGame(game)
                } else if (human != null) {
                    gameRepository.saveGameResult(
                        boardSize = currentBoardSize,
                        humanPlayer = human,
                        winner = state.winner ?: "good",
                        rounds = state.currentRound
                    )
                } else {
                    // 观战模式（无真人）：单独落一条 spectator 记录
                    gameRepository.saveSpectatorResult(
                        boardSize = currentBoardSize,
                        winner = state.winner ?: "good",
                        rounds = state.currentRound
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("GameVM", "保存对局结果失败: ${e.message}", e)
        }

        _uiState.value = GameUiState.GameOver(
            winner = winnerText,
            players = state.players.map { it.toPlayerInfo() },
            messages = messages.toList(),
            humanRole = human?.role,
            rounds = state.currentRound,
            durationMs = durationMs
        )

        // 只有真人局结束时才清除存档；观战局不能把真人的进行中存档清掉
        if (human != null) {
            deleteSave()
        }
    }

    // ========== 真人行动 ==========

    private fun acceptWaitingOperation(): Boolean {
        if (!waitingForHuman) return false
        waitingForHuman = false
        return true
    }

    fun onHumanWolfKill(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch // 真人已死亡，忽略操作
            engine.wolfKill(targetIndex)
            addSystemMessage("🔪", "你刀杀了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "wolf", humanPlayerIndex, targetIndex, "kill", null)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanGuardProtect(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            try {
                engine.guardProtect(targetIndex)
            } catch (e: Exception) {
                addSystemMessage("❌", e.message ?: "无法守护该目标")
                waitingForHuman = true
                updatePlayingState(needsInput = true, inputPrompt = "请选择其他守护目标")
                return@launch
            }
            addSystemMessage("🛡️", "你守护了 ${targetIndex}号")
            gameRecorder.recordNightAction(engine.state.currentRound, "guard", humanPlayerIndex, targetIndex, "protect", null)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanGuardSkip() {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            engine.guardProtect(0)
            addSystemMessage("⏭️", "你选择不守护")
            gameRecorder.recordNightAction(engine.state.currentRound, "guard", humanPlayerIndex, null, "skip", null)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanSeerCheck(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            val result = engine.seerCheck(targetIndex)
            val resultText = if (result == "wolf") "🐺 狼人" else "😇 好人"
            addSystemMessage("🔍", "${targetIndex}号 是 $resultText")
            gameRecorder.recordNightAction(engine.state.currentRound, "seer", humanPlayerIndex, targetIndex, "check", result)
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanWitchSave(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            val success = engine.witchSave(targetIndex)
            if (success) {
                addSystemMessage("💚", "你救了 ${targetIndex}号")
                gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "save", "success")
            } else {
                addSystemMessage("❌", "无法救人，请重新选择")
                waitingForHuman = true
                updatePlayingState(needsInput = true, inputPrompt = "解药不可用，请选择毒人或跳过")
                return@launch
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanWitchPoison(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            try {
                engine.witchPoison(targetIndex)
                addSystemMessage("☠️", "你毒杀了 ${targetIndex}号")
                gameRecorder.recordNightAction(engine.state.currentRound, "witch", humanPlayerIndex, targetIndex, "poison", null)
            } catch (e: Exception) {
                addSystemMessage("❌", "无法毒杀: ${e.message}")
                waitingForHuman = true
                updatePlayingState(needsInput = true, inputPrompt = "毒药不可用，请选择其他目标或跳过")
                return@launch
            }
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanWitchSkip() {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (!human.isAlive) return@launch
            addSystemMessage("⏭️", "女巫跳过")
            waitingForHuman = false
            updatePlayingState(needsInput = false)
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    fun onHumanSpeech(content: String) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            val persona = personas[human.personaId]
            val emoji = persona?.emoji ?: "👤"
            val elapsed = takeHumanSpeechDuration()
            if (elapsed != null) recordSpeechTime(human.playerIndex, elapsed)
            addChatMessage(chatSender(human), emoji, content, isMe = true, durationMs = elapsed)
            gameRecorder.recordSpeech(engine.state.currentRound, human.playerIndex, content, human.personaId, false)
            waitingForHuman = false
            updatePlayingState(needsInput = false)

            // 真人发言完，继续让剩余 AI 发言（按当前白天保存的顺序）
            val humanIdx = currentDaySpeechOrder.indexOfFirst { it.isHuman }
            val remaining = if (humanIdx >= 0 && humanIdx + 1 < currentDaySpeechOrder.size)
                currentDaySpeechOrder.subList(humanIdx + 1, currentDaySpeechOrder.size) else emptyList()

            for (player in remaining) {
                generateAISpeech(player)
            }

            // 等剩余 AI 发言全部说完，再推进到投票阶段（不推进会导致 handleDaySpeech 重复执行）
            awaitSpeechIdle()
            engine.advancePhase()
            resumeGameLoop()
        }
    }

    /**
     * 真人警长选择发言起始位置
     */
    fun onHumanSpeechOrderSelect(startIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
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

            currentDaySpeechOrder = orderedPlayers.toList()

            addSystemMessage("☀️", "白天讨论时间，请依次发言")
            // 按顺序发言
            for (player in orderedPlayers) {
                if (player.isHuman) {
                    awaitSpeechIdle()
                    waitingForHuman = true
                    startHumanSpeechTimer()
                    updatePlayingState(needsInput = true, inputPrompt = "轮到你发言了", currentSpeaker = player.playerIndex)
                    autoSave()
                    return@launch
                }
                generateAISpeech(player)
            }
            // 等剩余发言说完，推进到投票阶段
            awaitSpeechIdle()
            engine.advancePhase()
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

                pendingExplosion = true
                if (handleDeathChain(human)) {
                    autoSave()
                    return@launch
                }
                pendingExplosion = false
                completeHumanExplosion()
            }
        }
    }

    private suspend fun completeHumanExplosion() {
        if (engine.tryFinalizeGameOver()) {
            handleGameOver()
            return
        }
        engine.advancePhase()
        waitingForHuman = false
        updatePlayingState(needsInput = false)
        resumeGameLoop()
    }

    fun onHumanHunterShoot(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            var shot: Player? = null
            if (targetIndex > 0) {
                engine.hunterShoot(human.playerIndex, targetIndex)
                addSystemMessage("🔫", "你开枪带走了 ${targetIndex}号")
                shot = engine.state.players.firstOrNull { it.playerIndex == targetIndex }
            } else {
                addSystemMessage("🔫", "你选择不开枪")
            }

            waitingForHuman = false
            updatePlayingState(needsInput = false, needsHunterShoot = false)

            // 打到狼王/猎人会触发连锁（狼王带人 / 猎人再开枪）
            if (handleDeathChain(shot)) {
                autoSave()
                return@launch
            }
            if (continuePendingChainBadge()) {
                autoSave()
                return@launch
            }

            if (engine.state.isGameOver) {
                handleGameOver()
                return@launch
            }

            // 若是被投票出局的猎人，继续处理警徽/游戏结束/推进阶段
            if (continueAfterPending()) {
                autoSave()
                return@launch
            }
            resumeGameLoop()
        }
    }

    /** 真人狼王选择带走的玩家（targetIndex <= 0 表示放弃带人） */
    fun onHumanWolfKingTake(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            val human = engine.state.players.firstOrNull { it.isHuman } ?: return@launch
            if (targetIndex > 0) {
                val ok = engine.wolfKingTakeSomeone(human.playerIndex, targetIndex)
                if (ok) {
                    addSystemMessage("👑", "狼王带走了 ${targetIndex}号")
                    // 被带走的是猎人/狼王：继续连锁（真人猎人转为开枪选择，AI 猎人直接开枪）
                    val taken = engine.state.players.firstOrNull { it.playerIndex == targetIndex }
                    if (taken != null && handleDeathChain(taken)) {
                        autoSave()
                        return@launch
                    }
                }
            } else {
                addSystemMessage("👑", "狼王选择不带走任何人")
                // 放弃带人机会后必须标记已用，否则后续续流会再次触发选择
                human.setWolfKingTookSomeone(true)
            }

            waitingForHuman = false
            updatePlayingState(needsInput = false, needsWolfKingTake = false)
            if (continuePendingChainBadge()) {
                autoSave()
                return@launch
            }

            if (engine.state.isGameOver) {
                handleGameOver()
                return@launch
            }

            if (continueAfterPending()) {
                autoSave()
                return@launch
            }
            resumeGameLoop()
        }
    }

    /**
     * 真人警长处理警徽：转移给 targetIndex，传 0 或 -1 表示撕毁警徽
     */
    fun onHumanPoliceBadge(targetIndex: Int) {
        viewModelScope.launch {
            if (!acceptWaitingOperation()) return@launch
            updatePlayingState(needsInput = false, needsBadgeSelect = false)
            if (targetIndex <= 0) {
                engine.clearPoliceChief()
                addSystemMessage("⭐", "警徽被撕毁")
            } else {
                // 转移警徽（同时同步 Player 的 isPolice/hasPoliceBadge 状态）
                engine.transferPoliceBadge(targetIndex)
                addSystemMessage("⭐", "警徽转移给 ${targetIndex}号")
            }

            if (pendingExplosion) {
                pendingExplosion = false
                completeHumanExplosion()
                return@launch
            }

            if (engine.state.isGameOver) {
                handleGameOver()
                return@launch
            }

            // 警长是被投票出局的，继续完成出局后续流程（游戏结束检查/推进阶段）
            if (continueAfterPending()) {
                autoSave()
                return@launch
            }
            resumeGameLoop()
        }
    }

    // ========== 存档/读档 ==========

    /** 是否有可继续的存档（异步读取，供 UI 收集） */
    private val _hasSave = MutableStateFlow(false)
    val hasSave: StateFlow<Boolean> = _hasSave.asStateFlow()

    init {
        refreshHasSave()
    }

    fun refreshHasSave() {
        viewModelScope.launch {
            _hasSave.value = gameSaveManager.hasSave()
        }
    }

    private fun currentSnapshot(): GameSessionSnapshot {
        val playing = uiState.value as? GameUiState.Playing
        val operation = if (!waitingForHuman) null else when {
            playing?.needsHunterShoot == true -> "hunter"
            playing?.needsWolfKingTake == true -> "wolf_king"
            playing?.needsBadgeSelect == true -> "badge"
            playing?.needsSpeechOrderSelect == true -> "speech_order"
            needsElectionVote -> "election_vote"
            else -> when (engine.state.currentPhase) {
                GameState.Phase.VOTING -> "vote"
                GameState.Phase.PK_VOTING -> "pk_vote"
                GameState.Phase.PK_SPEECH -> "pk_speech"
                GameState.Phase.LAST_WORDS -> "last_words"
                GameState.Phase.DAY_SPEECH -> "speech"
                GameState.Phase.GUARD_NIGHT -> "guard"
                GameState.Phase.WOLF_NIGHT -> "wolf"
                GameState.Phase.SEER_NIGHT -> "seer"
                GameState.Phase.WITCH_NIGHT -> "witch"
                else -> null
            }
        }
        return GameSessionSnapshot(
            waitingOperation = operation,
            inputPrompt = playing?.inputPrompt.orEmpty(),
            pendingVoteOutPlayerIndex = pendingVoteOutPlayer?.playerIndex,
            pendingExplosion = pendingExplosion,
            pendingBadgePlayerIndex = pendingBadgePlayer?.playerIndex,
            pendingAIVotes = pendingAIVotes.toList(),
            pendingElectionAIVotes = pendingElectionAIVotes.toMap(),
            electionCandidateIndices = electionCandidateIndices,
            currentDaySpeechOrder = currentDaySpeechOrder.map { it.playerIndex },
            lastWordsCursor = lastWordsCursor,
            nightResolved = nightResolved,
            policeElectionHeld = policeElectionHeld,
            speechOrderStartIndex = speechOrderStartIndex,
            messages = messages.toList()
        )
    }

    /** 自动存档：Room 不允许主线程访问，GameSaveManager 内部已切 IO */
    private suspend fun autoSave() {
        // 观战模式不写存档：避免覆盖真人的进行中存档，也避免结束后首页出现"继续游戏"回到结算界面
        if (isSpectatorGame) return
        try {
            gameSaveManager.saveGame(engine, currentBoardSize, personas, currentSnapshot())
        } catch (_: Exception) {
            // 存档失败不影响游戏进行
        }
    }

    suspend fun saveGame(): Boolean {
        return gameSaveManager.saveGame(engine, currentBoardSize, personas, currentSnapshot())
    }

    fun deleteSave() {
        viewModelScope.launch {
            gameSaveManager.deleteSave()
            _hasSave.value = false
        }
    }

    // ========== 辅助方法 ==========

    /** 主循环：处理阶段直到需要真人输入或游戏结束 */
    private suspend fun gameLoop() {
        while (true) {
            // 已分出胜负时，遗言阶段仍需说完再结算
            val playingLastWords = engine.state.currentPhase == GameState.Phase.LAST_WORDS
            if (engine.state.isGameOver && !playingLastWords) break
            processPhase()
            // 每个阶段处理完自动存档（IO 线程，失败不影响游戏）
            autoSave()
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

    private fun addSystemMessageIf(condition: Boolean, emoji: String, content: String) {
        if (condition) addSystemMessage(emoji, content)
    }

    private fun addChatMessage(sender: String, emoji: String, content: String, isMe: Boolean = false, durationMs: Long? = null) {
        messages.add(ChatMessage(sender, emoji, content, isMe = isMe, durationMs = durationMs))
        updatePlayingState()
    }

    /** 带玩家编号的消息发送者，例如 "3号 小狐狸" / "2号 你" */
    private fun chatSender(player: Player): String {
        val name = personas[player.personaId]?.name ?: if (player.isHuman) "你" else ""
        return if (name.isNotEmpty()) "${player.playerIndex}号 $name" else "${player.playerIndex}号"
    }

    private fun recordSpeechTime(playerIndex: Int, ms: Long) {
        playerSpeechMs[playerIndex] = (playerSpeechMs[playerIndex] ?: 0L) + ms.coerceAtLeast(0L)
    }

    /** 真人开始发言计时 */
    private fun startHumanSpeechTimer() {
        humanSpeechStartMs = System.currentTimeMillis()
    }

    /** 取出真人本次发言用时（毫秒）并重置计时 */
    private fun takeHumanSpeechDuration(): Long? {
        if (humanSpeechStartMs <= 0L) return null
        val d = (System.currentTimeMillis() - humanSpeechStartMs).coerceAtLeast(0L)
        humanSpeechStartMs = 0L
        return d
    }

    private fun isNightPhase(phase: GameState.Phase): Boolean {
        return phase == GameState.Phase.GUARD_NIGHT || phase == GameState.Phase.WOLF_NIGHT ||
                phase == GameState.Phase.SEER_NIGHT || phase == GameState.Phase.WITCH_NIGHT
    }

    /**
     * 当前观看者是否能知道某个角色的夜间信息：
     * - 真人局：仅当真人本身是该角色且存活
     * - 观战局：上帝视角看全部；狼人/预言家/女巫视角看对应角色；平民视角什么都看不到
     */
    private fun viewerSeesRole(role: Role): Boolean {
        val human = engine.state.players.firstOrNull { it.isHuman }
        if (human != null) {
            if (!human.isAlive) return false
            return when (role) {
                Role.WEREWOLF, Role.WOLF_KING -> human.role == Role.WEREWOLF || human.role == Role.WOLF_KING
                else -> human.role == role
            }
        }
        return when (spectatorPerspective) {
            "god" -> true
            "wolf" -> role == Role.WEREWOLF || role == Role.WOLF_KING
            "seer" -> role == Role.SEER
            "witch" -> role == Role.WITCH
            else -> false // civilian 平民视角
        }
    }

    // ========== 音量调节 ==========

    fun setBgmVolume(v: Float) {
        bgmVolume = v.coerceIn(0f, 1f)
        AudioPrefs.setBgmVolume(context, bgmVolume)
        bgmPlayer.setVolume(bgmVolume)
        updateVolumesState()
    }

    fun setVoiceVolume(v: Float) {
        voiceVolume = v.coerceIn(0f, 1f)
        AudioPrefs.setVoiceVolume(context, voiceVolume)
        ttsPlayer.setVolume(voiceVolume)
        updateVolumesState()
    }

    private fun updateVolumesState() {
        val cur = _uiState.value
        if (cur is GameUiState.Playing) {
            _uiState.value = cur.copy(bgmVolume = bgmVolume, voiceVolume = voiceVolume)
        }
    }

    // ========== 发言流水线（文字与语音同步） ==========

    /**
     * 把一条 AI 发言交给串行展示队列：
     * 轮到他时显示文字 → 播放语音（完整播完/被跳过后）→ 下一位
     */
    private fun enqueueSpokenMessage(
        sender: String,
        emoji: String,
        content: String,
        voiceId: String?,
        prefix: String = "",
        durationMs: Long? = null
    ) {
        val id = speechLineId.incrementAndGet()
        synchronized(pendingSpeechLines) {
            pendingSpeechLines[id] = "$emoji$sender: $prefix$content"
        }
        pendingSpeechCount.incrementAndGet()
        // 提前合成语音（最多并行 2 条），轮到播放时不用再等合成
        if (!voiceId.isNullOrEmpty()) {
            ttsPlayer.prefetch(content, voiceId)
        }
        ensureSpeechWorker()
        speechChannel.trySend(SpokenMessage(id, sender, emoji, content, prefix, voiceId, durationMs))
    }

    private fun ensureSpeechWorker() {
        if (speechWorkerJob?.isActive == true) return
        speechWorkerJob = viewModelScope.launch(Dispatchers.IO) {
            for (msg in speechChannel) {
                try {
                    // 文字在轮到该玩家发言时显示，与语音同步
                    withContext(Dispatchers.Main.immediate) {
                        addChatMessage(msg.sender, msg.emoji, msg.prefix + msg.content, durationMs = msg.durationMs)
                        synchronized(pendingSpeechLines) { pendingSpeechLines.remove(msg.id) }
                    }
                    if (!msg.voiceId.isNullOrEmpty()) {
                        setTtsPlaying(true)
                        ttsPlayer.speakSuspend(msg.content, msg.voiceId)
                    }
                } catch (_: Exception) {
                } finally {
                    setTtsPlaying(false)
                    pendingSpeechCount.decrementAndGet()
                }
            }
        }
    }

    /** 等待所有已入队的发言都显示完、语音都播完（或被跳过） */
    private suspend fun awaitSpeechIdle() {
        while (pendingSpeechCount.get() > 0) {
            delay(40)
        }
    }

    private fun setTtsPlaying(playing: Boolean) {
        isTtsPlayingFlag = playing
        _uiState.update { cur ->
            if (cur is GameUiState.Playing) cur.copy(isTtsPlaying = playing) else cur
        }
    }

    /** 丢弃尚未展示的发言队列（新开一局 / 读档 / 结束时） */
    private fun resetSpeechPipeline() {
        speechWorkerJob?.cancel()
        speechWorkerJob = null
        while (speechChannel.tryReceive().isSuccess) { /* 清空 */ }
        synchronized(pendingSpeechLines) { pendingSpeechLines.clear() }
        pendingSpeechCount.set(0)
        setTtsPlaying(false)
        ttsPlayer.stopAll()
    }

    /** 提供给 AI 的最近发言上下文：已显示的发言 + 已生成但还没轮到播放的发言 */
    private fun recentConversation(limit: Int = 15): String {
        val fromMessages = messages.takeLast(limit).joinToString("\n") { "${it.emoji}${it.sender}: ${it.content}" }
        val pending = synchronized(pendingSpeechLines) { pendingSpeechLines.values.toList() }
        if (pending.isEmpty()) return fromMessages
        return (if (fromMessages.isBlank()) "" else "$fromMessages\n") + pending.joinToString("\n")
    }

    // ========== 观战：跳过语音 / 倍速 ==========

    /** 跳过当前正在播放的玩家语音（文字已显示，直接进下一位） */
    fun skipCurrentSpeech() {
        ttsPlayer.skipCurrent()
    }

    /** 设置对局倍速：只影响语音播放速度与流程节奏，不影响 AI 响应速度 */
    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(1f, 4f)
        ttsPlayer.setPlaybackSpeed(playbackSpeed)
        _uiState.update { cur ->
            if (cur is GameUiState.Playing) cur.copy(playbackSpeed = playbackSpeed) else cur
        }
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
        deadThisRound: List<PlayerInfo>? = null,
        nightTarget: Int? = null,
        seerResult: String? = null,
        currentSpeaker: Int? = null,
        needsBadgeSelect: Boolean = false,
        badgeTargets: List<Int> = emptyList(),
        needsHunterShoot: Boolean = false,
        needsWolfKingTake: Boolean = false,
        lastWordsContent: String? = (_uiState.value as? GameUiState.Playing)?.lastWordsContent,
        lastWordsGenerating: Boolean = (_uiState.value as? GameUiState.Playing)?.lastWordsGenerating ?: false
    ) {
        val state = engine.state ?: return
        val human = state.players.firstOrNull { it.isHuman }
        // 整体构造 Playing 时保留遗言字段及遗言/天亮阶段的死者列表，避免无参 updatePlayingState()（如猎人/警徽系统消息）把它们清空
        val resolvedDeadThisRound = deadThisRound
            ?: (if (state.currentPhase == GameState.Phase.LAST_WORDS || state.currentPhase == GameState.Phase.DAYBREAK) {
                (_uiState.value as? GameUiState.Playing)?.deadThisRound.orEmpty()
            } else emptyList())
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
            witchSaveUsed = state.isWitchSaveUsed,
            witchPoisonUsed = state.isWitchPoisonUsed,
            guardLastTarget = state.guardLastTarget,
            seerResult = seerResult,
            needsInput = needsInput || needsSpeechOrderSelect || needsBadgeSelect || needsHunterShoot || needsWolfKingTake,
            inputPrompt = if (needsSpeechOrderSelect) "作为警长，选择从谁开始发言"
                else if (needsBadgeSelect) "作为警长，请选择警徽处理"
                else inputPrompt,
            isProcessing = isProcessing,
            votableTargets = votableTargets,
            deadThisRound = resolvedDeadThisRound,
            currentSpeaker = currentSpeaker,
            needsSpeechOrderSelect = needsSpeechOrderSelect,
            needsBadgeSelect = needsBadgeSelect,
            badgeTargets = badgeTargets,
            needsHunterShoot = needsHunterShoot,
            needsWolfKingTake = needsWolfKingTake,
            needsElectionVote = this.needsElectionVote,
            startedAt = state.startedAt,
            bgmVolume = bgmVolume,
            voiceVolume = voiceVolume,
            spectatorPerspective = spectatorPerspective,
            isSpectator = isSpectatorGame,
            isTtsPlaying = isTtsPlayingFlag,
            playbackSpeed = playbackSpeed,
            lastWordsContent = lastWordsContent,
            lastWordsGenerating = lastWordsGenerating
        )
    }

    /**
     * AI 玩家发言（公共方法，避免 handleDaySpeech 和 onHumanSpeech 重复逻辑）
     */
    private suspend fun generateAISpeech(player: Player) {
        val persona = personas[player.personaId] ?: return
        updatePlayingState(isProcessing = true, currentSpeaker = player.playerIndex)
        val startMs = System.currentTimeMillis()
        // 在主线程先生成上下文快照，避免 IO 线程读取 messages 时被语音播放线程并发修改
        val historySnapshot = recentConversation(15)
        val secretSnapshot = buildSecretInfo(player)
        try {
            val result = withTimeoutOrNull(30_000) {
                withContext(Dispatchers.IO) {
                    aiEngine.generateSpeech(persona, player, engine.state,
                        historySnapshot, secretSnapshot)
                }
            }
            val elapsed = System.currentTimeMillis() - startMs
            val content = result?.content ?: "……我暂时没什么要补充的，先过。"
            recordSpeechTime(player.playerIndex, elapsed)
            gameRecorder.recordSpeech(engine.state.currentRound, player.playerIndex, content, player.personaId, true)
            enqueueSpokenMessage(chatSender(player), persona.emoji, content, persona.voiceId, durationMs = elapsed)
        } catch (_: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            recordSpeechTime(player.playerIndex, elapsed)
            enqueueSpokenMessage(chatSender(player), persona.emoji, "……我暂时没什么要补充的，先过。", persona.voiceId, durationMs = elapsed)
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
        if (player.role == Role.WEREWOLF || player.role == Role.WOLF_KING) {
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

        // 预言家：显示历史查验结果（从引擎状态读取，读档后仍然可用）
        if (player.role == Role.SEER && state.seerChecks.isNotEmpty()) {
            sb.append("\n你的查验记录：")
            state.seerChecks.forEach {
                sb.append("\n  第${it.round}夜 ${it.targetIndex}号=${if (it.camp == "wolf") "狼人" else "好人"}")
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
            diedReason = diedReason,
            speechMs = playerSpeechMs[playerIndex] ?: 0L
        )
    }

    override fun onCleared() {
        bgmPlayer.stop()
        resetSpeechPipeline()
        super.onCleared()
    }
}