package com.werewolf.app.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.werewolf.app.service.MotionPrefs
import com.werewolf.app.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class Star(
    val x: Float, val y: Float, val radius: Float,
    val twinkleSpeed: Float, val twinklePhase: Float
)

@Composable
fun NightSkyBackground(modifier: Modifier = Modifier, starCount: Int = 60) {
    val reduceMotion = MotionPrefs.reduceMotion(LocalContext.current)
    val lowPerformance = MotionPrefs.lowPerformance(LocalContext.current)
    // radius 以 dp 数值存储，绘制时统一转 px，保证高分屏可见
    val stars = remember(starCount, lowPerformance) {
        List(if (lowPerformance) minOf(starCount, 20) else starCount) {
            Star(
                x = Random.nextFloat(), y = Random.nextFloat(),
                radius = Random.nextFloat() * 1.5f + 0.5f,
                twinkleSpeed = Random.nextFloat() * 2f + 1f,
                twinklePhase = Random.nextFloat() * 360f
            )
        }
    }
    val skyBrush = remember { Brush.verticalGradient(listOf(NightSkyTop, NightSkyMid, NightSkyBottom)) }
    val timeState: State<Float>? = if (!reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "stars")
        infiniteTransition.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
            label = "time"
        )
    } else {
        null
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(brush = skyBrush)
        val time = timeState?.value ?: 0f
        val moonX = size.width * 0.8f; val moonY = size.height * 0.12f; val moonR = size.width * 0.06f
        drawCircle(NightMoon.copy(alpha = 0.1f), moonR * 3f, Offset(moonX, moonY))
        drawCircle(NightMoon.copy(alpha = 0.2f), moonR * 1.8f, Offset(moonX, moonY))
        drawCircle(NightMoon.copy(alpha = 0.9f), moonR, Offset(moonX, moonY))
        drawCircle(NightSkyTop, moonR * 0.85f, Offset(moonX - moonR * 0.35f, moonY - moonR * 0.15f))
        stars.forEach { s ->
            val tw = (sin(Math.toRadians((time * s.twinkleSpeed + s.twinklePhase).toDouble())) * 0.5 + 0.5).toFloat()
            val a = 0.3f + tw * 0.7f
            val r = (s.radius * (0.8f + tw * 0.4f)).dp.toPx()
            drawCircle(NightStar.copy(alpha = a), r, Offset(s.x * size.width, s.y * size.height * 0.85f))
        }
    }
}

data class ConfettiParticle(
    val x: Float, val y: Float, val vx: Float, val vy: Float,
    val color: Color, val size: Float, val rot: Float, val rotSpd: Float, val shape: Int
)

@Composable
fun ConfettiOverlay(modifier: Modifier = Modifier, isActive: Boolean = true, particleCount: Int = 80) {
    if (!isActive) return
    val context = LocalContext.current
    if (MotionPrefs.reduceMotion(context)) return
    val actualCount = if (MotionPrefs.lowPerformance(context)) minOf(particleCount, 20) else particleCount
    val density = LocalDensity.current
    var particles by remember { mutableStateOf(emptyList<ConfettiParticle>()) }
    var animProgress by remember { mutableFloatStateOf(0f) }
    val trianglePath = remember { Path() }
    val confettiColors = remember {
        listOf(ParticleConfetti1, ParticleConfetti2, ParticleConfetti3, ParticleConfetti4, ParticleConfetti5, ParticleConfetti6)
    }
    LaunchedEffect(isActive, actualCount, density) {
        particles = List(actualCount) {
            ConfettiParticle(
                x = Random.nextFloat(), y = -0.1f - Random.nextFloat() * 0.3f,
                vx = (Random.nextFloat() - 0.5f) * 0.02f, vy = Random.nextFloat() * 0.015f + 0.005f,
                color = confettiColors[Random.nextInt(confettiColors.size)],
                size = with(density) { (4f + Random.nextFloat() * 8f).dp.toPx() },
                rot = Random.nextFloat() * 360f, rotSpd = (Random.nextFloat() - 0.5f) * 15f,
                shape = Random.nextInt(3)
            )
        }
        animProgress = 0f
        var startNanos = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (startNanos == 0L) startNanos = frame
            val elapsedMs = (frame - startNanos) / 1_000_000f
            val progress = (elapsedMs / 3000f).coerceIn(0f, 1f)
            animProgress = progress
            if (progress >= 1f) break
        }
        particles = emptyList()
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        particles.forEach { p ->
            val cx = (p.x + p.vx * animProgress * 60f) * size.width
            val cy = (p.y + p.vy * animProgress * 60f + 0.005f * animProgress * animProgress * 3600f) * size.height
            if (cy > size.height * 1.1f) return@forEach
            val a = (1f - animProgress * 0.5f).coerceIn(0f, 1f)
            val cr = p.rot + p.rotSpd * animProgress * 60f
            when (p.shape) {
                0 -> rotate(cr, Offset(cx, cy)) { drawRect(p.color.copy(alpha = a), Offset(cx - p.size / 2, cy - p.size / 4), Size(p.size, p.size / 2)) }
                1 -> drawCircle(p.color.copy(alpha = a), p.size / 2, Offset(cx, cy))
                2 -> rotate(cr, Offset(cx, cy)) {
                    trianglePath.reset()
                    trianglePath.moveTo(cx, cy - p.size / 2)
                    trianglePath.lineTo(cx - p.size / 2, cy + p.size / 2)
                    trianglePath.lineTo(cx + p.size / 2, cy + p.size / 2)
                    trianglePath.close()
                    drawPath(trianglePath, p.color.copy(alpha = a))
                }
            }
        }
    }
}

data class FloatingParticle(val bx: Float, val by: Float, val r: Float, val spd: Float, val ph: Float, val c: Color, val a: Float)

@Composable
fun FloatingParticles(modifier: Modifier = Modifier, count: Int = 25) {
    val particles = remember {
        val cs = listOf(WolfPurpleLight, AccentPink, AccentCyan, AccentAmber, WolfGoldLight, AccentEmerald)
        List(count) { FloatingParticle(Random.nextFloat(), Random.nextFloat(), Random.nextFloat() * 3f + 1f, Random.nextFloat() * 0.5f + 0.3f, Random.nextFloat() * 360f, cs[Random.nextInt(cs.size)], Random.nextFloat() * 0.3f + 0.1f) }
    }
    val t = rememberInfiniteTransition(label = "float")
    val time by t.animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), label = "ft")
    Canvas(modifier = modifier.fillMaxSize()) {
        particles.forEach { p ->
            val ox = sin(Math.toRadians((time * p.spd + p.ph).toDouble())).toFloat() * 20f
            val oy = cos(Math.toRadians((time * p.spd * 0.7f + p.ph).toDouble())).toFloat() * 15f
            val x = p.bx * size.width + ox; val y = p.by * size.height + oy
            drawCircle(p.c.copy(alpha = p.a * 0.3f), p.r * 3f, Offset(x, y))
            drawCircle(p.c.copy(alpha = p.a), p.r, Offset(x, y))
        }
    }
}

@Composable
fun PulsingRing(modifier: Modifier = Modifier, color: Color = PulseGold, isActive: Boolean = true) {
    if (!isActive) return
    val t = rememberInfiniteTransition(label = "pulse")
    val sc by t.animateFloat(0.8f, 1.2f, infiniteRepeatable(tween(800, easing = EaseInOut), RepeatMode.Reverse), label = "ps")
    val al by t.animateFloat(0.6f, 0.1f, infiniteRepeatable(tween(800, easing = EaseInOut), RepeatMode.Reverse), label = "pa")
    Canvas(modifier = modifier) { drawCircle(color.copy(alpha = al), size.minDimension / 2 * sc, Offset(size.width / 2, size.height / 2)) }
}

@Composable
fun SunriseRays(modifier: Modifier = Modifier, isActive: Boolean = true) {
    if (!isActive) return
    val t = rememberInfiniteTransition(label = "sunrise")
    val rot by t.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "sr")
    val al by t.animateFloat(0.05f, 0.15f, infiniteRepeatable(tween(2000), RepeatMode.Reverse), label = "sa")
    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2; val cy = size.height * 0.35f
        drawCircle(DaySun.copy(alpha = al * 2f), size.width * 0.15f, Offset(cx, cy))
        rotate(rot, Offset(cx, cy)) {
            for (i in 0 until 12) {
                rotate(i * 30f, Offset(cx, cy)) {
                    drawRect(DaySun.copy(alpha = al), Offset(cx - 2f, cy - size.height * 0.5f), Size(4f, size.height * 0.5f))
                }
            }
        }
    }
}
