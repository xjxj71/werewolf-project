package com.werewolf.app.ui.screens

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.service.MotionPrefs
import com.werewolf.app.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Floating particle for background ambiance
private data class FloatingParticle(
    val x: Float, val y: Float, val radius: Float,
    val speed: Float, val phase: Float, val alpha: Float
)

@OptIn(ExperimentalTextApi::class)
@Composable
fun HomeScreen(
    viewModel: com.werewolf.app.viewmodel.GameViewModel =
        androidx.hilt.navigation.compose.hiltViewModel(),
    onStartGame: () -> Unit,
    onSpectate: () -> Unit,
    onRules: () -> Unit,
    onSettings: () -> Unit,
    onContinueGame: () -> Unit = {},
    onStats: () -> Unit = {},
    onPersonaEditor: () -> Unit = {}
) {
    SetStatusBarIcons(darkIcons = false)
    val hasSave by viewModel.hasSave.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshHasSave() }
    val reduceMotion = LocalReduceMotion.current
    val lowPerformance = MotionPrefs.lowPerformance(LocalContext.current)
    var floatOffsetState: State<Float>? = null
    var gradientAngleState: State<Float>? = null
    var timeState: State<Float>? = null
    if (!reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "float")
        floatOffsetState = infiniteTransition.animateFloat(
            initialValue = 0f, targetValue = -10f,
            animationSpec = infiniteRepeatable(tween(4000, easing = EaseInOut), RepeatMode.Reverse),
            label = "floatY"
        )
        gradientAngleState = infiniteTransition.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart),
            label = "gradientRotation"
        )
        timeState = infiniteTransition.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
            label = "particleTime"
        )
    }

    var entered by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { entered = true }
    val wolfScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.5f,
        animationSpec = tween(if (reduceMotion) 0 else 1200, easing = EaseInOut),
        label = "wolfEntrance"
    )

    val particles = remember(lowPerformance) {
        List(if (lowPerformance) 8 else 25) {
            FloatingParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 3f + 1f,
                speed = Random.nextFloat() * 1.5f + 0.5f,
                phase = Random.nextFloat() * 360f,
                alpha = Random.nextFloat() * 0.3f + 0.1f
            )
        }
    }

    val extra = WerewolfTheme.extraColors
    val gradientColors = remember { listOf(WolfNightBg, WolfNightPhaseEnd, WolfNightSurface, WolfNightBg) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dynamic gradient background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gradientAngle = gradientAngleState?.value ?: 0f
            val angleRad = Math.toRadians(gradientAngle.toDouble())
            val cx = size.width / 2
            val cy = size.height / 2
            val dx = cos(angleRad).toFloat() * size.width * 0.5f
            val dy = sin(angleRad).toFloat() * size.height * 0.5f

            drawRect(
                brush = Brush.linearGradient(
                    colors = gradientColors,
                    start = Offset(cx - dx, cy - dy),
                    end = Offset(cx + dx, cy + dy)
                )
            )
        }

        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val time = timeState?.value ?: 0f
                particles.forEach { p ->
                    val px = p.x * size.width
                    val py = p.y * size.height + sin(Math.toRadians((time * p.speed + p.phase).toDouble())).toFloat() * 20f
                    val a = p.alpha * (0.5f + 0.5f * sin(Math.toRadians((time * p.speed * 0.5 + p.phase).toDouble())).toFloat())
                    drawCircle(
                        color = WolfNightAccent.copy(alpha = a),
                        radius = p.radius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(100.dp))

            // Brand title with gradient
            Text(
                text = "WEREWOLF",
                style = TextStyle(
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 5.sp,
                    brush = Brush.linearGradient(
                        listOf(WolfGradientStart, WolfGradientEnd)
                    )
                )
            )

            Text(
                text = "\u72fc\u4eba\u6740",
                style = MaterialTheme.typography.bodyLarge,
                color = WolfNightAccentLight
            )

            Spacer(modifier = Modifier.height(28.dp))

            // Wolf emoji with glow and float
            Box(
                modifier = Modifier.clearAndSetSemantics {},
                contentAlignment = Alignment.Center
            ) {
                // Glow behind wolf
                Text(
                    text = "\ud83d\udc3a",
                    fontSize = 56.sp,
                    modifier = Modifier
                        .scale(wolfScale * 1.4f)
                        .alpha(0.2f)
                        .offset { IntOffset(0, (floatOffsetState?.value ?: 0f).dp.roundToPx()) }
                )
                // Main wolf
                Text(
                    text = "\ud83d\udc3a",
                    fontSize = 52.sp,
                    modifier = Modifier
                        .scale(wolfScale)
                        .offset { IntOffset(0, (floatOffsetState?.value ?: 0f).dp.roundToPx()) }
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Menu buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 有存档时优先展示"继续游戏"
                if (hasSave) {
                    Button(
                        onClick = onContinueGame,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WolfGradientEnd
                        )
                    ) {
                        Text("▶\uFE0F  \u7EE7\u7EED\u6E38\u620F", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = onStartGame,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WolfGradientStart
                    )
                ) {
                    Text("\ud83c\udfae  \u5f00\u59cb\u6e38\u620f", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = onSpectate,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WolfNightAccentLight
                    ),
                    border = BorderStroke(1.dp, WolfNightBorder)
                ) {
                    Text("\ud83d\udc41\ufe0f  \u89c2\u6218\u6a21\u5f0f", fontSize = 14.sp)
                }

                OutlinedButton(
                    onClick = onRules,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WolfNightAccentLight
                    ),
                    border = BorderStroke(1.dp, WolfNightBorder)
                ) {
                    Text("\ud83d\udcd6  \u6e38\u620f\u89c4\u5219", fontSize = 14.sp)
                }

                OutlinedButton(
                    onClick = onSettings,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WolfNightAccentLight
                    ),
                    border = BorderStroke(1.dp, WolfNightBorder)
                ) {
                    Text("\u2699\ufe0f  \u6e38\u620f\u8bbe\u7f6e", fontSize = 14.sp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onStats,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = WolfNightAccentLight
                        ),
                        border = BorderStroke(1.dp, WolfNightBorder)
                    ) {
                        Text("\ud83c\udfc6  \u6218\u7ee9", fontSize = 14.sp)
                    }
                    OutlinedButton(
                        onClick = onPersonaEditor,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = WolfNightAccentLight
                        ),
                        border = BorderStroke(1.dp, WolfNightBorder)
                    ) {
                        Text("\ud83c\udfad  \u4eba\u8bbe", fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Tagline
            Text(
                text = "\u63a8\u7406 \u00b7 \u6f14\u6280 \u00b7 \u5fc3\u7406\u535a\u5f08",
                style = MaterialTheme.typography.bodySmall,
                color = WolfNightSecondaryText
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
