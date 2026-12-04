package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Palette « Dark Premium » de Pulse.
 * Les couleurs de statut sont toujours accompagnées d'une icône ou d'un libellé.
 */
@Immutable
data class PulseColors(
    val isDark: Boolean,
    val background: Color,
    /** Fond des cartes. */
    val surface: Color,
    /** Surface secondaire (puces, pistes de graphiques, champs). */
    val surfaceRaised: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textMuted: Color,
    /** Bordures très discrètes. */
    val line: Color,
    val violet: Color,
    val turquoise: Color,
    val blue: Color,
    val orange: Color,
    val pink: Color,
    /** Statut habituel. */
    val good: Color,
    /** Statut à surveiller. */
    val watch: Color,
    /** Statut inhabituel. */
    val alert: Color,
) {
    val goodContainer: Color get() = good.copy(alpha = if (isDark) 0.16f else 0.14f)
    val watchContainer: Color get() = watch.copy(alpha = if (isDark) 0.16f else 0.14f)
    val alertContainer: Color get() = alert.copy(alpha = if (isDark) 0.16f else 0.12f)
    val violetContainer: Color get() = violet.copy(alpha = if (isDark) 0.20f else 0.12f)
    val neutralContainer: Color get() = surfaceRaised
}

internal val DarkPulseColors = PulseColors(
    isDark = true,
    background = Color(0xFF0D111B),
    surface = Color(0xFF171F2D),
    surfaceRaised = Color(0xFF202A38),
    surfaceHigh = Color(0xFF29354A),
    text = Color(0xFFF4F6FA),
    textMuted = Color(0xFFA3ADBA),
    line = Color(0xFF253043),
    violet = Color(0xFF8957FF),
    turquoise = Color(0xFF21D4C2),
    blue = Color(0xFF438BFF),
    orange = Color(0xFFF5A742),
    pink = Color(0xFFFF5C8A),
    good = Color(0xFF21D4C2),
    watch = Color(0xFFF5A742),
    alert = Color(0xFFFF5C8A),
)

internal val LightPulseColors = PulseColors(
    isDark = false,
    background = Color(0xFFF4F5FA),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFECEEF5),
    surfaceHigh = Color(0xFFE1E4EE),
    text = Color(0xFF121722),
    textMuted = Color(0xFF5C6676),
    line = Color(0xFFE0E3EC),
    violet = Color(0xFF6B3FF0),
    turquoise = Color(0xFF0B998B),
    blue = Color(0xFF2B6BDA),
    orange = Color(0xFFB86E0B),
    pink = Color(0xFFD02F5E),
    good = Color(0xFF0B998B),
    watch = Color(0xFFB86E0B),
    alert = Color(0xFFD02F5E),
)

val LocalPulseColors = staticCompositionLocalOf { DarkPulseColors }

object PulseTheme {
    val colors: PulseColors
        @Composable get() = LocalPulseColors.current
}

private val PulseTypography = Typography(
    displayLarge = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp),
    displaySmall = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
)

private val PulseShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun PulseTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors: PulseColors = if (darkTheme) DarkPulseColors else LightPulseColors
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = colors.violet,
        onPrimary = Color.White,
        primaryContainer = colors.violetContainer,
        onPrimaryContainer = colors.text,
        secondary = colors.turquoise,
        onSecondary = colors.background,
        tertiary = colors.blue,
        error = colors.alert,
        background = colors.background,
        onBackground = colors.text,
        surface = colors.background,
        onSurface = colors.text,
        surfaceVariant = colors.surfaceRaised,
        onSurfaceVariant = colors.textMuted,
        surfaceContainerLowest = colors.background,
        surfaceContainerLow = colors.surface,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceRaised,
        surfaceContainerHighest = colors.surfaceHigh,
        secondaryContainer = colors.violetContainer,
        onSecondaryContainer = colors.text,
        outline = colors.line,
        outlineVariant = colors.line,
    )
    CompositionLocalProvider(LocalPulseColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = PulseTypography, shapes = PulseShapes, content = content)
    }
}
