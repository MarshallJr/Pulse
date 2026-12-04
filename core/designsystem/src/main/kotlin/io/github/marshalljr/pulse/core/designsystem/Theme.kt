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

/** Couleurs de statut : toujours accompagnées d'une icône et d'un libellé. */
@Immutable
data class PulseColors(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textMuted: Color,
    val line: Color,
    val good: Color,
    val goodContainer: Color,
    val watch: Color,
    val watchContainer: Color,
    val alert: Color,
    val alertContainer: Color,
    val neutralContainer: Color,
)

internal val DarkPulseColors = PulseColors(
    background = Color(0xFF111B20),
    surface = Color(0xFF1B292F),
    surfaceRaised = Color(0xFF223239),
    surfaceHigh = Color(0xFF293B42),
    text = Color(0xFFEDF4F1),
    textMuted = Color(0xFF9AABAD),
    line = Color(0xFF34464B),
    good = Color(0xFF8DDCC4),
    goodContainer = Color(0xFF24483F),
    watch = Color(0xFFE9B96E),
    watchContainer = Color(0xFF493B28),
    alert = Color(0xFFE58B88),
    alertContainer = Color(0xFF4B302F),
    neutralContainer = Color(0xFF2C3B42),
)

internal val LightPulseColors = PulseColors(
    background = Color(0xFFF3F6F4),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFEDF2EF),
    surfaceHigh = Color(0xFFE5ECE8),
    text = Color(0xFF17272A),
    textMuted = Color(0xFF647578),
    line = Color(0xFFD5DFDA),
    good = Color(0xFF176D58),
    goodContainer = Color(0xFFDCEFE8),
    watch = Color(0xFF875A16),
    watchContainer = Color(0xFFF8EDD8),
    alert = Color(0xFFA13E3C),
    alertContainer = Color(0xFFF6E2E0),
    neutralContainer = Color(0xFFE3EAE6),
)

val LocalPulseColors = staticCompositionLocalOf { DarkPulseColors }

object PulseTheme {
    val colors: PulseColors
        @Composable get() = LocalPulseColors.current
}

private val PulseTypography = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
)

private val PulseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun PulseTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors: PulseColors = if (darkTheme) DarkPulseColors else LightPulseColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.good,
            onPrimary = colors.background,
            primaryContainer = colors.goodContainer,
            onPrimaryContainer = colors.good,
            secondary = colors.watch,
            error = colors.alert,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.background,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceRaised,
            onSurfaceVariant = colors.textMuted,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surfaceRaised,
            surfaceContainerHighest = colors.surfaceHigh,
            outline = colors.line,
            outlineVariant = colors.line,
        )
    } else {
        lightColorScheme(
            primary = colors.good,
            onPrimary = Color.White,
            primaryContainer = colors.goodContainer,
            onPrimaryContainer = colors.good,
            secondary = colors.watch,
            error = colors.alert,
            background = colors.background,
            onBackground = colors.text,
            surface = colors.background,
            onSurface = colors.text,
            surfaceVariant = colors.surfaceRaised,
            onSurfaceVariant = colors.textMuted,
            surfaceContainer = colors.surface,
            surfaceContainerHigh = colors.surfaceRaised,
            surfaceContainerHighest = colors.surfaceHigh,
            outline = colors.line,
            outlineVariant = colors.line,
        )
    }
    CompositionLocalProvider(LocalPulseColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = PulseTypography, shapes = PulseShapes, content = content)
    }
}
