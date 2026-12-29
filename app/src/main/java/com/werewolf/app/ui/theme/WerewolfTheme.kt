package com.werewolf.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = WolfPurple,
    onPrimary = WolfWhite,
    primaryContainer = WolfPurpleLight,
    onPrimaryContainer = WolfPurpleOnSurface,
    secondary = WolfPurpleLight,
    onSecondary = WolfWhite,
    secondaryContainer = WolfSelectedContainer,
    onSecondaryContainer = WolfOnSelectedContainer,
    tertiary = WolfSuccess,
    onTertiary = WolfWhite,
    tertiaryContainer = WolfSuccessLight,
    onTertiaryContainer = OnTertiaryContainerText,
    error = WolfDanger,
    onError = WolfWhite,
    errorContainer = WolfDangerLight,
    onErrorContainer = OnErrorContainerText,
    background = WolfPurpleSurface,
    onBackground = WolfPurpleOnSurface,
    surface = WolfWhite,
    onSurface = WolfPurpleOnSurface,
    surfaceVariant = WolfSurfaceVariant,
    onSurfaceVariant = WolfPurpleSecondaryText,
    outline = WolfOutlineStrong,
    outlineVariant = WolfOutlineSoft
)

private val DarkColorScheme = darkColorScheme(
    primary = WolfNightAccent,
    onPrimary = WolfNightBg,
    primaryContainer = WolfNightAccentLight,
    onPrimaryContainer = WolfNightText,
    secondary = WolfNightAccentLight,
    onSecondary = WolfNightBg,
    secondaryContainer = WolfNightSelectedContainer,
    onSecondaryContainer = WolfNightOnSelectedContainer,
    tertiary = WolfSuccess,
    onTertiary = WolfWhite,
    tertiaryContainer = WolfSuccessLight,
    onTertiaryContainer = WolfNightText,
    error = WolfDanger,
    onError = WolfWhite,
    errorContainer = WolfDangerLight,
    onErrorContainer = WolfDanger,
    background = WolfNightBg,
    onBackground = WolfNightText,
    surface = WolfNightSurface,
    onSurface = WolfNightText,
    surfaceVariant = WolfNightSurfaceVariant,
    onSurfaceVariant = WolfNightSecondaryText,
    outline = WolfNightOutlineStrong,
    outlineVariant = WolfNightOutlineSoft
)

@Immutable
data class WerewolfExtraColors(
    // Core
    val gold: Color = WolfGold,
    val goldLight: Color = WolfGoldLight,
    val goldGlow: Color = WolfGoldGlow,
    val successLight: Color = WolfSuccessLight,
    val dangerLight: Color = WolfDangerLight,
    val cardBg: Color = WolfCardBgSolid,
    val cardHover: Color = WolfSelectedContainer,
    val gradientStart: Color = WolfGradientStart,
    val gradientEnd: Color = WolfGradientEnd,
    val buttonGradientEnd: Color = ButtonGradientEnd,
    val phaseNightStart: Color = WolfNightPhaseStart,
    val phaseNightEnd: Color = WolfNightPhaseEnd,
    val phaseDayStart: Color = WolfDayPhaseStart,
    val phaseDayEnd: Color = WolfDayPhaseEnd,
    val phaseDayText: Color = WolfDayPhaseText,

    // Role-specific colors
    val roleWolf: Color = RoleWolf,
    val roleWolfLight: Color = RoleWolfLight,
    val roleWolfGlow: Color = RoleWolfGlow,
    val roleSeer: Color = RoleSeer,
    val roleSeerLight: Color = RoleSeerLight,
    val roleSeerGlow: Color = RoleSeerGlow,
    val roleWitch: Color = RoleWitch,
    val roleWitchLight: Color = RoleWitchLight,
    val roleWitchGlow: Color = RoleWitchGlow,
    val roleHunter: Color = RoleHunter,
    val roleHunterLight: Color = RoleHunterLight,
    val roleHunterGlow: Color = RoleHunterGlow,
    val roleGuard: Color = RoleGuard,
    val roleGuardLight: Color = RoleGuardLight,
    val roleGuardGlow: Color = RoleGuardGlow,
    val roleVillager: Color = RoleVillager,
    val roleVillagerLight: Color = RoleVillagerLight,
    val roleIdiot: Color = RoleIdiot,
    val roleIdiotLight: Color = RoleIdiotLight,

    // Atmosphere
    val nightSkyTop: Color = NightSkyTop,
    val nightSkyMid: Color = NightSkyMid,
    val nightSkyBottom: Color = NightSkyBottom,
    val nightStar: Color = NightStar,
    val nightMoon: Color = NightMoon,
    val daySkyTop: Color = DaySkyTop,
    val daySkyMid: Color = DaySkyMid,
    val daySkyBottom: Color = DaySkyBottom,
    val daySun: Color = DaySun,

    // Pulse / glow
    val pulseGold: Color = PulseGold,
    val pulsePrimary: Color = PulsePrimary,
    val pulseDanger: Color = PulseDanger,
    val pulseSuccess: Color = PulseSuccess,

    // Particles
    val particleStar: Color = ParticleStar,
    val particleConfetti1: Color = ParticleConfetti1,
    val particleConfetti2: Color = ParticleConfetti2,
    val particleConfetti3: Color = ParticleConfetti3,
    val particleConfetti4: Color = ParticleConfetti4,
    val particleConfetti5: Color = ParticleConfetti5,
    val particleConfetti6: Color = ParticleConfetti6,

    // Accent
    val accentCyan: Color = AccentCyan,
    val accentPink: Color = AccentPink,
    val accentEmerald: Color = AccentEmerald,
    val accentAmber: Color = AccentAmber,

    // 高对比度文字语义色
    val successText: Color = SuccessText,
    val dangerText: Color = DangerText,
    val goldText: Color = GoldText,
    val accentText: Color = AccentText
)

val LocalWerewolfColors = staticCompositionLocalOf { WerewolfExtraColors() }

private val LightExtraColors = WerewolfExtraColors(
    cardBg = WolfCardBgSolid,
    cardHover = WolfSelectedContainer
)

private val DarkExtraColors = WerewolfExtraColors(
    cardBg = WolfNightSurfaceVariant,
    cardHover = WolfNightSelectedContainer
)

@Composable
fun WerewolfTheme(
    isNightMode: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (isNightMode) DarkColorScheme else LightColorScheme
    val extraColors = if (isNightMode) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalWerewolfColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WerewolfTypography,
            shapes = WerewolfShapes,
            content = content
        )
    }
}

object WerewolfTheme {
    val extraColors: WerewolfExtraColors
        @Composable
        get() = LocalWerewolfColors.current
}
