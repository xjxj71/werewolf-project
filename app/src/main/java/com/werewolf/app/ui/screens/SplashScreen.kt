package com.werewolf.app.ui.screens

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.BuildConfig
import com.werewolf.app.ui.components.NightSkyBackground
import com.werewolf.app.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    SetStatusBarIcons(darkIcons = false)
    val reduceMotion = LocalReduceMotion.current
    val infiniteTransition = if (!reduceMotion) rememberInfiniteTransition(label = "splash") else null

    // Wolf emoji dramatic entrance
    var entered by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { entered = true }

    val wolfScale = animateFloatAsState(
        targetValue = if (entered) 1f else 0.3f,
        animationSpec = tween(if (reduceMotion) 0 else 1000, easing = EaseInOut),
        label = "wolfScale"
    )
    val wolfAlpha = animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 800),
        label = "wolfAlpha"
    )

    // Breathing glow
    val glowAlphaState = infiniteTransition?.animateFloat(
        initialValue = 0.3f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(2000, easing = EaseInOut), RepeatMode.Reverse),
        label = "glow"
    )

    // Title slide up
    var showTitle by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) delay(500)
        showTitle = true
    }
    val titleY = animateFloatAsState(
        targetValue = if (showTitle) 0f else 40f,
        animationSpec = tween(if (reduceMotion) 0 else 800, easing = EaseInOut),
        label = "titleY"
    )
    val titleAlpha = animateFloatAsState(
        targetValue = if (showTitle) 1f else 0f,
        animationSpec = tween(if (reduceMotion) 0 else 600),
        label = "titleAlpha"
    )

    LaunchedEffect(Unit) {
        delay(2800)
        onFinished()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Night sky background
        NightSkyBackground(modifier = Modifier.fillMaxSize(), starCount = 80)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Wolf emoji with glow
            Box(contentAlignment = Alignment.Center) {
                // Glow behind wolf
                Text(
                    text = "🐺",
                    fontSize = 88.sp,
                    modifier = Modifier.graphicsLayer {
                        val s = wolfScale.value * 1.3f
                        scaleX = s
                        scaleY = s
                        alpha = (glowAlphaState?.value ?: 0.4f) * 0.4f
                    }
                )
                // Main wolf
                Text(
                    text = "🐺",
                    fontSize = 80.sp,
                    modifier = Modifier.graphicsLayer {
                        scaleX = wolfScale.value
                        scaleY = wolfScale.value
                        alpha = wolfAlpha.value
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Title with gradient
            Text(
                text = "WEREWOLF",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp,
                color = WolfGradientStart,
                modifier = Modifier
                    .graphicsLayer { translationY = titleY.value; alpha = titleAlpha.value }
            )

            Text(
                text = "狼人杀",
                style = MaterialTheme.typography.bodyLarge,
                color = WolfNightAccentLight,
                modifier = Modifier.graphicsLayer { alpha = titleAlpha.value }
            )

            Spacer(modifier = Modifier.height(28.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            ) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = WolfGradientStart,
                    trackColor = WolfNightBorder
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "v${BuildConfig.VERSION_NAME} · 2026",
                style = MaterialTheme.typography.bodySmall,
                color = WolfNightSecondaryText
            )
        }
    }
}
