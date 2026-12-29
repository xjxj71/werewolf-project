package com.werewolf.app.ui.screens.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.viewmodel.GameUiState
import com.werewolf.engine.model.GameState

@Composable
fun GameInputArea(
    state: GameUiState.Playing,
    isNightPhase: Boolean,
    onSendMessage: (String) -> Unit,
    onOpenAction: () -> Unit,
    onSpeechOrderSelect: (Int) -> Unit,
    onBadgeAction: (Int) -> Unit,
    onElectionVote: (Int) -> Unit = {}
) {
    val hasContent = state.needsElectionVote ||
            state.needsSpeechOrderSelect ||
            state.needsBadgeSelect ||
            (state.phase == GameState.Phase.DAY_SPEECH && state.needsInput) ||
            (state.phase == GameState.Phase.PK_SPEECH && state.needsInput) ||
            (state.needsInput && isNightPhase &&
                    state.phase != GameState.Phase.WITCH_NIGHT &&
                    !state.needsHunterShoot && !state.needsWolfKingTake) ||
            state.isProcessing
    if (!hasContent) return

    val bgColor = if (isNightPhase)
        MaterialTheme.colorScheme.surface.copy(alpha = 0.3f)
    else
        MaterialTheme.colorScheme.surface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        when {
            state.needsElectionVote -> {
                ElectionVoteSelector(
                    candidates = state.votableTargets,
                    onSelect = onElectionVote
                )
            }
            state.needsSpeechOrderSelect -> {
                SpeechOrderSelector(
                    players = state.players.filter { it.isAlive },
                    onSelect = onSpeechOrderSelect
                )
            }
            state.needsBadgeSelect -> {
                BadgeSelector(
                    targets = state.badgeTargets,
                    players = state.players,
                    onSelect = onBadgeAction
                )
            }
            state.phase == GameState.Phase.DAY_SPEECH && state.needsInput -> {
                ChatTextInput(onSendMessage = onSendMessage, isProcessing = state.isProcessing)
            }
            state.phase == GameState.Phase.PK_SPEECH && state.needsInput -> {
                ChatTextInput(onSendMessage = onSendMessage, isProcessing = state.isProcessing)
            }
            // 女巫有专属面板；猎枪/狼王有专属弹窗
            state.needsInput && isNightPhase &&
                    state.phase != GameState.Phase.WITCH_NIGHT &&
                    !state.needsHunterShoot && !state.needsWolfKingTake -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = onOpenAction,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(state.inputPrompt.ifEmpty { "执行操作" }, fontSize = 13.sp)
                    }
                }
            }
            state.isProcessing -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "AI 正在思考…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatTextInput(
    onSendMessage: (String) -> Unit,
    isProcessing: Boolean = false
) {
    var text by rememberSaveable { mutableStateOf("") }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            placeholder = { Text("输入你的发言...", fontSize = 13.sp) },
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = {
                if (text.isNotBlank() && !isProcessing) {
                    onSendMessage(text.trim())
                    text = ""
                }
            })
        )
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = {
                if (text.isNotBlank() && !isProcessing) {
                    onSendMessage(text.trim())
                    text = ""
                }
            },
            enabled = text.isNotBlank() && !isProcessing,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Text("发送", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ElectionVoteSelector(
    candidates: List<com.werewolf.app.viewmodel.PlayerInfo>,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 160.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "投票选举警长（警长投票计 1.5 票）",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            candidates.forEach { p ->
                OutlinedButton(
                    onClick = { onSelect(p.index) },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        "${p.emoji} ${p.index}号 ${p.name}",
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = { onSelect(-1) },
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("弃票", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeechOrderSelector(
    players: List<com.werewolf.app.viewmodel.PlayerInfo>,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 160.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "你是警长，请选择发言起始位置",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            players.forEach { p ->
                OutlinedButton(
                    onClick = { onSelect(p.index) },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("${p.index}号", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgeSelector(
    targets: List<Int>,
    players: List<com.werewolf.app.viewmodel.PlayerInfo>,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 160.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "选择警徽传递对象（撕毁 = 警徽作废）",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            targets.forEach { idx ->
                val label = if (idx <= 0) "撕毁" else {
                    val p = players.find { it.index == idx }
                    "${p?.emoji ?: ""} ${idx}号"
                }
                OutlinedButton(
                    onClick = { onSelect(idx) },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
