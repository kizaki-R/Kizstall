package com.kizakiworks.kizstall.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizakiworks.kizstall.core.Accent

/**
 * One theme colour: the accent itself plus the tinted neutrals around it, so
 * each of the four reads as a whole palette and not a recoloured button.
 */
private class Palette(
    val accent: Color,
    val ink: Color,
    val error: Color,
    val bg: Color,
    val panel: Color,
    val raised: Color,
    val logoBg: Color,
    val faceLeft: Color,
    val faceRight: Color,
    val faceTop: Color,
)

private fun palette(accent: Accent): Palette = when (accent) {
    Accent.TEAL -> Palette(
        accent = Color(0xFF2FB8A6), ink = Color(0xFF06130F), error = Color(0xFFFF8A7A),
        bg = Color(0xFF090E0E), panel = Color(0xFF0F1717), raised = Color(0xFF162120),
        logoBg = Color(0xFF0D1A19), faceLeft = Color(0xFF1D3835), faceRight = Color(0xFF284A46), faceTop = Color(0xFF3E7A72),
    )
    Accent.COBALT -> Palette(
        accent = Color(0xFF4D7CFF), ink = Color(0xFF070D1F), error = Color(0xFFFF8A7A),
        bg = Color(0xFF090B12), panel = Color(0xFF0F131E), raised = Color(0xFF161B2A),
        logoBg = Color(0xFF0F1426), faceLeft = Color(0xFF222B4A), faceRight = Color(0xFF2E3A62), faceTop = Color(0xFF4A5A92),
    )
    Accent.VIOLET -> Palette(
        accent = Color(0xFFA66CFF), ink = Color(0xFF12081F), error = Color(0xFFFF8A7A),
        bg = Color(0xFF0C0A12), panel = Color(0xFF130F1C), raised = Color(0xFF1A1527),
        logoBg = Color(0xFF15102A), faceLeft = Color(0xFF2E2650), faceRight = Color(0xFF40356E), faceTop = Color(0xFF5F52A0),
    )
    // Coral sits close to the usual error red, so its errors lean pink.
    Accent.CORAL -> Palette(
        accent = Color(0xFFFF6A4D), ink = Color(0xFF1F0A05), error = Color(0xFFFF5D8F),
        bg = Color(0xFF0F0B0A), panel = Color(0xFF181210), raised = Color(0xFF211916),
        logoBg = Color(0xFF1D1512), faceLeft = Color(0xFF3A2B26), faceRight = Color(0xFF4E3A33), faceTop = Color(0xFF6E544A),
    )
}

/** The accent as it appears on a swatch; the same everywhere. */
fun Accent.swatch(): Color = palette(this).accent

private val DarkText = Color(0xFFEEF0F3)
private val DarkMuted = Color(0xFFA3AAB4)

private fun darkScheme(p: Palette): ColorScheme = darkColorScheme(
    primary = p.accent,
    onPrimary = p.ink,
    primaryContainer = p.accent.copy(alpha = 0.22f).compositeOver(p.panel),
    onPrimaryContainer = p.accent,
    secondary = p.accent,
    onSecondary = p.ink,
    secondaryContainer = p.raised,
    onSecondaryContainer = DarkText,
    tertiary = p.accent,
    onTertiary = p.ink,
    background = p.bg,
    onBackground = DarkText,
    surface = p.bg,
    onSurface = DarkText,
    surfaceVariant = p.raised,
    onSurfaceVariant = DarkMuted,
    surfaceDim = p.bg,
    surfaceBright = lerp(p.raised, Color.White, 0.06f),
    surfaceContainerLowest = p.bg,
    surfaceContainerLow = p.panel,
    surfaceContainer = p.panel,
    surfaceContainerHigh = p.panel,
    surfaceContainerHighest = p.raised,
    outline = Color(0xFF7F8792),
    outlineVariant = Color.White.copy(alpha = 0.10f),
    error = p.error,
    onError = p.ink,
    errorContainer = p.error.copy(alpha = 0.20f).compositeOver(p.panel),
    onErrorContainer = p.error,
)

/** The accent currently in effect, for the pieces (the logo mark) that draw their own colours. */
val LocalAccent = staticCompositionLocalOf { Accent.DEFAULT }

val Accent.logoBackground: Color get() = palette(this).logoBg
internal val Accent.faceLeft: Color get() = palette(this).faceLeft
internal val Accent.faceRight: Color get() = palette(this).faceRight
internal val Accent.faceTop: Color get() = palette(this).faceTop

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

// Headings run heavy and tight, as in the design; body text stays at the
// platform defaults so CJK glyphs keep their normal spacing.
private val AppTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1.2).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

/**
 * The design is dark-only: a quiet, tinted surface with one bright accent.
 * Following the system's light mode would turn it into a different app.
 */
@Composable
fun AppTheme(accent: Accent = Accent.DEFAULT, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(
            colorScheme = darkScheme(palette(accent)),
            shapes = AppShapes,
            typography = AppTypography,
            content = content,
        )
    }
}
