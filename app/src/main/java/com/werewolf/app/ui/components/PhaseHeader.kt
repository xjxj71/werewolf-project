package com.werewolf.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.theme.WerewolfTheme

@Composable
fun PhaseHeader(
    isNightPhase: Boolean,
    phaseText: String,
    leftIcon: String = "",
    rightIcon: String = "",
    onRightIconClick: (() -> Unit)? = null,
    titleTrailing: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extras = WerewolfTheme.extraColors
    val animSpec = tween<Color>(600)

    val gradientStart by animateColorAsState(
        targetValue = if (isNightPhase) extras.phaseNightStart else extras.phaseDayStart,
        animationSpec = animSpec, label = "gradientStart"
    )
    val gradientEnd by animateColorAsState(
        targetValue = if (isNightPhase) extras.phaseNightEnd else extras.phaseDayEnd,
        animationSpec = animSpec, label = "gradientEnd"
    )
    val textColor by animateColorAsState(
        targetValue = if (isNightPhase) Color.White else extras.phaseDayText,
        animationSpec = animSpec, label = "textColor"
    )

    // Subtle floating animation for icons
    val infiniteTransition = rememberInfiniteTransition(label = "phaseIcon")
    val iconOffset = infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
        label = "iconFloat"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(gradientStart, gradientEnd)))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = leftIcon,
                fontSize = 15.sp,
                modifier = Modifier.offset { IntOffset(0, iconOffset.value.dp.roundToPx()) }
            )
            Text(
                text = phaseText,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = textColor
            )
            Box(
                modifier = Modifier.wrapContentWidth(),
                contentAlignment = Alignment.Center
            ) {
                titleTrailing()
            }
            if (onRightIconClick != null) {
                IconButton(
                    onClick = onRightIconClick,
                    modifier = Modifier.offset { IntOffset(0, (-iconOffset.value).dp.roundToPx()) }
                ) {
                    Text(text = rightIcon, fontSize = 15.sp)
                }
            } else {
                Text(text = rightIcon, fontSize = 15.sp)
            }
        }
    }
}
