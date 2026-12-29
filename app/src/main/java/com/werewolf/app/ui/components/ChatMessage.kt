package com.werewolf.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.theme.WerewolfTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MessageType {
    SYSTEM, AI, SELF
}

data class ChatMessageData(
    val sender: String,
    val emoji: String,
    val content: String,
    val type: MessageType,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long? = null
)

@Composable
fun ChatMessage(
    message: ChatMessageData,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 })
    ) {
        when (message.type) {
            MessageType.SYSTEM -> SystemMessage(message, modifier)
            MessageType.AI -> AiMessage(message, modifier)
            MessageType.SELF -> SelfMessage(message, modifier)
        }
    }
}

@Composable
private fun SystemMessage(message: ChatMessageData, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = message.content,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AiMessage(message: ChatMessageData, modifier: Modifier = Modifier) {
    val extraColors = WerewolfTheme.extraColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = extraColors.cardBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            SenderLine(emoji = message.emoji, sender = message.sender, color = MaterialTheme.colorScheme.primary)
            Text(
                text = message.content,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            TimestampText(message.timestamp, message.durationMs)
        }
    }
}

@Composable
private fun SelfMessage(message: ChatMessageData, modifier: Modifier = Modifier) {
    val extraColors = WerewolfTheme.extraColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = extraColors.cardHover,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            SenderLine(emoji = message.emoji, sender = message.sender, color = MaterialTheme.colorScheme.tertiary)
            Text(
                text = message.content,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            TimestampText(message.timestamp, message.durationMs)
        }
    }
}

@Composable
private fun TimestampText(timestamp: Long, durationMs: Long? = null) {
    val timeStr = rememberTimestamp(timestamp)
    val durationStr = durationMs?.let { " · 发言 " + String.format(java.util.Locale.US, "%.1fs", it / 1000.0) } ?: ""
    Text(
        text = timeStr + durationStr,
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun rememberTimestamp(timestamp: Long): String {
    val formatter = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
    return formatter.format(java.util.Date(timestamp))
}

@Composable
private fun SenderLine(emoji: String, sender: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 2.dp)
    ) {
        Text(
            text = "$emoji $sender",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}
