package com.werewolf.app.ui.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.werewolf.app.ui.components.ActionModal
import com.werewolf.app.ui.components.ActionModalConfig
import com.werewolf.app.ui.components.ChatMessage
import com.werewolf.app.ui.components.ChatMessageData
import com.werewolf.app.ui.components.MessageType
import com.werewolf.app.ui.components.NightSkyBackground
import com.werewolf.app.ui.components.PhaseHeader
import com.werewolf.app.ui.components.PlayerAvatar
import com.werewolf.app.ui.components.PlayerSlotData
import com.werewolf.app.ui.components.SunshineBackground
import com.werewolf.app.ui.displayName
import com.werewolf.app.ui.theme.LocalReduceMotion
import com.werewolf.app.ui.theme.WerewolfTheme
import com.werewolf.app.viewmodel.GameUiState
import com.werewolf.engine.model.GameState
import com.werewolf.engine.model.Role

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameBoardContent(
    state: GameUiState.Playing,
    isNightPhase: Boolean,
    onPlayerAction: (Int) -> Unit,
    onSkipAction: () -> Unit,
    onSendMessage: (String) -> Unit,
    onVote: (Int) -> Unit,
    onElectionVote: (Int) -> Unit,
    onHunterShoot: (Int) -> Unit,
    onWolfKingTake: (Int) -> Unit,
    onSpeechOrderSelect: (Int) -> Unit,
    onBadgeAction: (Int) -> Unit,
    onBgmVolumeChange: (Float) -> Unit = {},
    onVoiceVolumeChange: (Float) -> Unit = {},
    onSkipSpeech: () -> Unit = {},
    onSpeedChange: (Float) -> Unit = {}
) {
    val players = state.players
    val leftPlayers = players.take(players.size / 2)
    val rightPlayers = players.drop(players.size / 2)

    var showActionModal by rememberSaveable { mutableStateOf(false) }
    var selectedTarget by rememberSaveable { mutableStateOf<Int?>(null) }
    var showAudioDialog by remember { mutableStateOf(false) }

    val perspectiveLabel = when (state.spectatorPerspective) {
        "god" -> "上帝视角"
        "wolf" -> "狼人视角"
        "seer" -> "预言家视角"
        "witch" -> "女巫视角"
        else -> "平民视角"
    }
    val headerText = if (state.humanRole == null) {
        "第${state.round}轮 · ${state.phase.displayName()} · $perspectiveLabel"
    } else {
        "第${state.round}轮 · ${state.phase.displayName()}"
    }

    // 天亮过渡卡纯 UI 本地计时：1.8s 后自动让位给下方聊天，不调用 ViewModel 推进
    val reduceMotion = LocalReduceMotion.current
    var daybreakLocalVisible by remember(state.round, state.phase) { mutableStateOf(true) }
    LaunchedEffect(state.round, state.phase, reduceMotion) {
        if (state.phase == GameState.Phase.DAYBREAK) {
            if (reduceMotion) {
                daybreakLocalVisible = false
            } else {
                delay(1800)
                daybreakLocalVisible = false
            }
        }
    }

    // 猎人开枪 / 狼王带人 是独立的行动弹窗，优先级最高
    val needsHunterShoot = state.needsHunterShoot
    val needsWolfKingTake = state.needsWolfKingTake
    // 女巫有专属面板，排除在通用夜间行动弹窗之外
    val needsAction = state.needsInput && isNightPhase && !needsHunterShoot && !needsWolfKingTake &&
            state.phase != GameState.Phase.WITCH_NIGHT
    val needsVote = state.needsInput && !needsHunterShoot && !needsWolfKingTake && state.phase in listOf(
        GameState.Phase.VOTING, GameState.Phase.PK_VOTING
    )

    LaunchedEffect(state.phase, state.needsInput, needsHunterShoot, needsWolfKingTake) {
        if (needsAction || needsVote || needsHunterShoot || needsWolfKingTake) {
            showActionModal = true
            selectedTarget = null
        }
    }

    val chatListState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        val stickToBottom = !chatListState.canScrollForward
        if (stickToBottom && state.messages.isNotEmpty()) {
            chatListState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        // Atmosphere background based on phase
        if (isNightPhase) {
            NightSkyBackground(modifier = Modifier.fillMaxSize())
        } else {
            SunshineBackground(modifier = Modifier.fillMaxSize())
        }

        Column(modifier = Modifier.fillMaxSize()) {
            PhaseHeader(
                isNightPhase = isNightPhase,
                phaseText = headerText,
                rightIcon = "🔊",
                onRightIconClick = { showAudioDialog = true },
                titleTrailing = {
                    ElapsedTimerText(
                        startedAt = state.startedAt,
                        color = if (isNightPhase) Color.White else WerewolfTheme.extraColors.phaseDayText
                    )
                }
            )

            // 观战模式：全局倍速 + 跳过当前语音
            if (state.isSpectator) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("倍速", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x", 3.0f to "3x").forEach { (sp, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(state.playbackSpeed - sp) < 0.01f,
                            onClick = { onSpeedChange(sp) },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (state.isTtsPlaying) {
                        TextButton(onClick = onSkipSpeech) {
                            Text("⏭ 跳过语音", fontSize = 12.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(54.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    leftPlayers.forEach { player ->
                        PlayerAvatar(
                            emoji = player.emoji,
                            number = player.index,
                            playerName = player.name,
                            isDead = !player.isAlive,
                            isSpeaking = state.currentSpeaker == player.index,
                            role = player.role,
                            onClick = if (state.needsInput && player.isAlive) {
                                { selectedTarget = player.index }
                            } else null
                        )
                    }
                }

                LazyColumn(
                    state = chatListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 4.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        ChatMessage(
                            message = ChatMessageData(
                                sender = msg.sender,
                                emoji = msg.emoji,
                                content = msg.content,
                                timestamp = msg.timestamp,
                                type = when {
                                    msg.isSystem -> MessageType.SYSTEM
                                    msg.isMe -> MessageType.SELF
                                    else -> MessageType.AI
                                },
                                durationMs = msg.durationMs
                            )
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .width(54.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rightPlayers.forEach { player ->
                        PlayerAvatar(
                            emoji = player.emoji,
                            number = player.index,
                            playerName = player.name,
                            isDead = !player.isAlive,
                            isSpeaking = state.currentSpeaker == player.index,
                            role = player.role,
                            onClick = if (state.needsInput && player.isAlive) {
                                { selectedTarget = player.index }
                            } else null
                        )
                    }
                }
            }

            GameInputArea(
                state = state,
                isNightPhase = isNightPhase,
                onSendMessage = onSendMessage,
                onOpenAction = { showActionModal = true },
                onSpeechOrderSelect = onSpeechOrderSelect,
                onBadgeAction = onBadgeAction,
                onElectionVote = onElectionVote
            )
        }

        // 四个通用弹窗常驻组合，用 visible 驱动单层 AnimatedVisibility，保证退场动画可播放
        val nightModalConfig = remember(
            state.phase,
            state.players,
            state.guardLastTarget,
            state.inputPrompt,
            state.humanRole,
            state.humanIndex
        ) {
            buildNightActionConfig(state)
        }
        ActionModal(
            visible = needsAction && showActionModal,
            config = nightModalConfig,
            selectedIndex = selectedTarget,
            onSelectPlayer = { selectedTarget = it },
            onConfirm = {
                selectedTarget?.let { target ->
                    onPlayerAction(target)
                    showActionModal = false
                }
            },
            onSkip = {
                onSkipAction()
                showActionModal = false
            },
            onDismiss = {}
        )

        val voteConfig = ActionModalConfig(
            title = if (state.phase == GameState.Phase.PK_VOTING) "⚔️ PK投票" else "🗮️ 投票放逐",
            hint = "选择你要投票放逐的玩家",
            players = state.votableTargets.map { p ->
                PlayerSlotData(p.index, p.emoji, p.name, !p.isAlive)
            },
            showSkipButton = true,
            skipText = "弃票"
        )
        ActionModal(
            visible = needsVote && showActionModal,
            config = voteConfig,
            selectedIndex = selectedTarget,
            onSelectPlayer = { selectedTarget = it },
            onConfirm = {
                selectedTarget?.let { target ->
                    onVote(target)
                    showActionModal = false
                }
            },
            onSkip = {
                onVote(-1)
                showActionModal = false
            },
            onDismiss = {}
        )

        ActionModal(
            visible = needsHunterShoot && showActionModal,
            config = ActionModalConfig(
                title = "🔫 猎人开枪",
                hint = "你已出局，选择要带走的玩家（被毒杀时无法开枪）",
                players = state.votableTargets.map { p ->
                    PlayerSlotData(p.index, p.emoji, p.name, !p.isAlive)
                },
                showSkipButton = true,
                skipText = "不开枪"
            ),
            selectedIndex = selectedTarget,
            onSelectPlayer = { selectedTarget = it },
            onConfirm = {
                selectedTarget?.let { target ->
                    onHunterShoot(target)
                    showActionModal = false
                }
            },
            onSkip = {
                // 不开枪也需要结束等待，复用开枪入口传 -1 表示放弃
                onHunterShoot(-1)
                showActionModal = false
            },
            onDismiss = {}
        )

        ActionModal(
            visible = needsWolfKingTake && showActionModal,
            config = ActionModalConfig(
                title = "👑 狼王带人",
                hint = "你已出局，选择要带走的玩家",
                players = state.votableTargets.map { p ->
                    PlayerSlotData(p.index, p.emoji, p.name, !p.isAlive)
                },
                showSkipButton = true,
                skipText = "不带走"
            ),
            selectedIndex = selectedTarget,
            onSelectPlayer = { selectedTarget = it },
            onConfirm = {
                selectedTarget?.let { target ->
                    onWolfKingTake(target)
                    showActionModal = false
                }
            },
            onSkip = {
                // 放弃带人也需结束等待，传 -1 表示放弃
                onWolfKingTake(-1)
                showActionModal = false
            },
            onDismiss = {}
        )

        // Witch special panel
        WitchPanel(
            state = state,
            onSave = { onPlayerAction(-2) },
            onPoison = { target -> onPlayerAction(target) },
            onSkip = { onSkipAction() },
            visible = state.needsInput && state.phase == GameState.Phase.WITCH_NIGHT
        )

        // Daybreak overlay（本地计时到期或待处理输入时让位）
        AnimatedVisibility(
            visible = daybreakLocalVisible && state.phase == GameState.Phase.DAYBREAK && !state.needsInput,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            DaybreakOverlay(
                visible = true,
                deadPlayers = state.deadThisRound,
                onContinue = null
            )
        }

        // Last words overlay
        AnimatedVisibility(
            visible = state.phase == GameState.Phase.LAST_WORDS && state.deadThisRound.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val deadPlayer = state.deadThisRound.firstOrNull()
            val isHumanDead = deadPlayer?.isHuman == true && state.needsInput
            LastWordsOverlay(
                visible = true,
                player = deadPlayer,
                lastWords = state.lastWordsContent ?: "",
                isGenerating = state.lastWordsGenerating,
                isHumanInput = isHumanDead,
                onSubmitLastWords = if (isHumanDead) { words -> onSendMessage(words) } else null,
                onContinue = null
            )
        }

        // 音量调节弹窗（BGM / 玩家语音分别调节）：本地草稿拖动，松手后再提交 ViewModel
        if (showAudioDialog) {
            var localBgm by remember(state.bgmVolume) { mutableFloatStateOf(state.bgmVolume) }
            var localVoice by remember(state.voiceVolume) { mutableFloatStateOf(state.voiceVolume) }
            AlertDialog(
                onDismissRequest = { showAudioDialog = false },
                title = { Text("音量调节") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("🎵 背景音乐  ${(localBgm * 100).toInt()}%", fontSize = 13.sp)
                        Slider(
                            value = localBgm,
                            onValueChange = { localBgm = it },
                            onValueChangeFinished = { onBgmVolumeChange(localBgm) },
                            valueRange = 0f..1f,
                            modifier = Modifier.semantics { contentDescription = "背景音乐音量" }
                        )
                        Text("🗣️ 玩家语音  ${(localVoice * 100).toInt()}%", fontSize = 13.sp)
                        Slider(
                            value = localVoice,
                            onValueChange = { localVoice = it },
                            onValueChangeFinished = { onVoiceVolumeChange(localVoice) },
                            valueRange = 0f..1f,
                            modifier = Modifier.semantics { contentDescription = "语音音量" }
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAudioDialog = false }) { Text("完成") }
                }
            )
        }
    }
}

@Composable
private fun ElapsedTimerText(
    startedAt: Long,
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val nowMs by produceState(initialValue = System.currentTimeMillis(), key1 = startedAt) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    val elapsedSec = ((nowMs - startedAt) / 1000).coerceAtLeast(0L)
    val timerText = String.format(java.util.Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
    Text(
        text = "⏱ $timerText",
        fontSize = 15.sp,
        color = color,
        maxLines = 1,
        modifier = modifier.padding(start = 6.dp)
    )
}

private fun buildNightActionConfig(state: GameUiState.Playing): ActionModalConfig {
    val alivePlayers = state.players.filter { it.isAlive }
    val slots = alivePlayers.map { PlayerSlotData(it.index, it.emoji, it.name) }

    return when (state.phase) {
        GameState.Phase.WOLF_NIGHT -> {
            // 真人狼人需要知道谁是队友，否则没法配合
            val isHumanWolf = state.humanRole == Role.WEREWOLF || state.humanRole == Role.WOLF_KING
            ActionModalConfig(
                title = "🐺 狼人袭击",
                hint = if (isHumanWolf) "选择今晚要袭击的目标（可自刀 · 名字后带🐺的是你的狼队友）"
                       else "选择今晚要袭击的目标（可自刀）",
                players = alivePlayers.map { p ->
                    val suffix = when {
                        !isHumanWolf -> ""
                        p.index == state.humanIndex -> "（你）"
                        p.role == Role.WEREWOLF || p.role == Role.WOLF_KING -> " 🐺队友"
                        else -> ""
                    }
                    PlayerSlotData(p.index, p.emoji, if (suffix.isEmpty()) p.name else p.name + suffix)
                },
                showSkipButton = false
            )
        }
        GameState.Phase.GUARD_NIGHT -> ActionModalConfig(
            title = "🛡️ 守卫守护",
            hint = "选择今晚要守护的玩家（不可连续两晚守同一人）",
            players = state.players.filter { it.isAlive && it.index != state.guardLastTarget }.map {
                PlayerSlotData(it.index, it.emoji, it.name)
            },
            showSkipButton = true,
            skipText = "不守护"
        )
        GameState.Phase.SEER_NIGHT -> {
            val seerTargets = state.players.filter { it.isAlive && !it.isHuman }
            ActionModalConfig(
                title = "🔮 预言家查验",
                hint = "选择要查验身份的玩家",
                players = seerTargets.map { PlayerSlotData(it.index, it.emoji, it.name) },
                showSkipButton = false
            )
        }
        else -> ActionModalConfig(
            title = state.phase.displayName(),
            hint = state.inputPrompt,
            players = slots,
            showSkipButton = true
        )
    }
}
