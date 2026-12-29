package com.werewolf.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.theme.*
import com.werewolf.engine.model.Role

@Composable
fun PlayerAvatar(
    emoji: String,
    number: Int,
    playerName: String? = null,
    isDead: Boolean = false,
    isSpeaking: Boolean = false,
    isSelected: Boolean = false,
    role: Role? = null,
    showRoleBadge: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val gold = WerewolfTheme.extraColors.gold
    val shape = RoundedCornerShape(12.dp)

    val roleColor = role?.let { RoleColorHelper.accentColor(it) } ?: MaterialTheme.colorScheme.primary

    val borderColor by animateColorAsState(
        targetValue = when {
            isSpeaking -> gold
            isSelected -> roleColor
            else -> Color.Transparent
        },
        animationSpec = tween(300),
        label = "borderColor"
    )

    val contentAlpha = if (isDead) 0.35f else 1f

    val reduceMotion = LocalReduceMotion.current
    var pulseScaleState: State<Float>? = null
    var pulseAlphaState: State<Float>? = null
    if (isSpeaking && !reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "avatarPulse")
        pulseScaleState = infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = EaseInOut),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseScale"
        )
        pulseAlphaState = infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = EaseInOut),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
    }
    val description = buildString {
        append("${number}号")
        if (!playerName.isNullOrBlank()) append("，$playerName")
        append(if (isDead) "，已出局" else "，存活")
        if (isSpeaking) append("，正在发言")
        if (showRoleBadge && role != null) append("，${role.displayName}")
        if (onClick != null) append("，可选择")
    }

    Box(
        modifier = modifier
            .width(48.dp)
            .heightIn(min = 52.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(
                if (onClick != null && !isDead) {
                    Modifier.clickable(
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = "选择目标",
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        // Pulse ring behind avatar (speaking)
        if (isSpeaking) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .graphicsLayer {
                        val s = pulseScaleState?.value ?: 1f
                        scaleX = s
                        scaleY = s
                        alpha = pulseAlphaState?.value ?: 0f
                    }
                    .clip(CircleShape)
                    .background(gold.copy(alpha = 0.3f))
            )
        }

        Box(
            modifier = Modifier
                .width(48.dp)
                .heightIn(min = 52.dp)
                .alpha(contentAlpha)
                .then(
                    if (isSpeaking) Modifier.shadow(
                        elevation = 6.dp,
                        shape = shape,
                        ambientColor = gold,
                        spotColor = gold
                    ) else Modifier
                )
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(2.dp, borderColor, shape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = emoji, fontSize = 20.sp)
                Text(
                    text = "${number}号",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Role badge (top-right corner)
            if (showRoleBadge && role != null && !isDead) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(1.dp)
                        .size(14.dp)
                        .background(roleColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (role) {
                            Role.WEREWOLF, Role.WOLF_KING -> "🐺"
                            Role.SEER -> "🔮"
                            Role.WITCH -> "🧪"
                            Role.HUNTER -> "🔫"
                            Role.GUARD -> "🛡"
                            Role.IDIOT -> "🤡"
                            Role.VILLAGER -> "👤"
                        },
                        fontSize = 8.sp
                    )
                }
            }

            // Speaking indicator dot
            if (isSpeaking) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(8.dp)
                        .background(gold, CircleShape)
                )
            }
        }

        // Death skull overlay
        if (isDead) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("💀", fontSize = 12.sp)
            }
        }
    }
}
