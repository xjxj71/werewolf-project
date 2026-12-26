package com.werewolf.app.ui.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.WerewolfPrimaryButton
import com.werewolf.app.ui.theme.WerewolfTheme
import com.werewolf.app.viewmodel.PlayerInfo

@Composable
fun WolfExplodeOverlay(
    visible: Boolean,
    player: PlayerInfo?,
    onContinue: () -> Unit
) {
    val offsetX = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            offsetX.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 500
                    -8f at 50
                    8f at 100
                    -6f at 200
                    6f at 300
                    -4f at 375
                    4f at 450
                    0f at 500
                }
            )
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(WerewolfTheme.extraColors.dangerLight),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "💥",
                    fontSize = 56.sp,
                    modifier = Modifier.offset {
                        IntOffset(offsetX.value.dp.roundToPx(), 0)
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = player?.emoji ?: "", fontSize = 32.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = player?.name ?: "",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "自爆！身份是 ${player?.role?.displayName ?: ""}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(32.dp))
                WerewolfPrimaryButton(
                    onClick = onContinue,
                    text = "继续",
                    modifier = Modifier.fillMaxWidth(0.6f)
                )
            }
        }
    }
}
