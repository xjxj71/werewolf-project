package com.werewolf.app.ui.screens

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.service.MotionPrefs
import com.werewolf.app.ui.components.NightSkyBackground
import com.werewolf.app.ui.components.PulsingGlow
import com.werewolf.app.ui.theme.*

@Composable
fun RoleRevealScreen(
    roleEmoji: String,
    roleName: String,
    roleCamp: String,
    roleAbility: String,
    onConfirm: () -> Unit
) {
    val reduceMotion = MotionPrefs.reduceMotion(LocalContext.current)
    var isFlipped by remember { mutableStateOf(false) }
    val animatedRotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(500),
        label = "cardFlip"
    )
    val rotation = if (reduceMotion) {
        if (isFlipped) 180f else 0f
    } else {
        animatedRotation
    }

    val extra = WerewolfTheme.extraColors

    val glowAlphaState: State<Float>? = if (!reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "cardGlow")
        infiniteTransition.animateFloat(
            initialValue = 0.3f, targetValue = 0.7f,
            animationSpec = infiniteRepeatable(tween(1500, easing = EaseInOut), RepeatMode.Reverse),
            label = "glowAlpha"
        )
    } else {
        null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Night sky background
        NightSkyBackground(modifier = Modifier.fillMaxSize(), starCount = 40)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = if (isFlipped) "身份仅你可见，点击卡牌可隐藏" else "点击卡牌查看你的身份",
                style = MaterialTheme.typography.bodyLarge,
                color = WolfNightAccentLight,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .width(200.dp)
                    .heightIn(min = 280.dp)
                    .clip(MaterialTheme.shapes.large)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 12f * density
                    }
                    .semantics(mergeDescendants = true) {
                        stateDescription = if (isFlipped) "已翻开" else "未翻开"
                    }
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (isFlipped) "隐藏身份牌" else "翻开身份牌"
                    ) { isFlipped = !isFlipped },
                contentAlignment = Alignment.Center
            ) {
                // Glow behind card when flipped
                if (isFlipped) {
                    PulsingGlow(
                        color = extra.gradientStart,
                        modifier = Modifier
                            .width(220.dp)
                            .height(300.dp)
                            .graphicsLayer { alpha = glowAlphaState?.value ?: 0.4f }
                    )
                }

                if (rotation <= 90f) {
                    // Back face
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(extra.gradientStart, Color(0xFF581C87))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("❓", fontSize = 60.sp, color = Color.White.copy(alpha = 0.3f))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "点击翻牌",
                                fontSize = 14.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    // Front face (mirrored)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                            .shadow(8.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(roleEmoji, fontSize = 56.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                roleName,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                roleCamp,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                roleAbility,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .background(
                                        WerewolfTheme.extraColors.cardHover,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onConfirm,
                enabled = isFlipped,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(if (isFlipped) "我知道了，天黑请闭眼" else "请先翻开身份牌", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
