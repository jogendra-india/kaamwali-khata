package com.kaamwalikhata.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaamwalikhata.app.R

/** Status colours from spec 2.12, separate from the Material scheme. */
@Immutable
data class KhataColors(
    val present: Color,
    val absent: Color,
    val halfDay: Color,
    val paidHoliday: Color,
    val weeklyOff: Color,
    val offWorked: Color,
    val marigold: Color,
    val teal: Color,
    /** Status colours dark or light enough to use as text on the app's surfaces (AC-23, 4.5:1). */
    val presentInk: Color,
    val absentInk: Color,
    val warnInk: Color,
)

internal val LightKhata = KhataColors(
    present = Color(0xFF2E9E5B), absent = Color(0xFFCF3F2B), halfDay = Color(0xFFF2B233),
    paidHoliday = Color(0xFF2F6FD6), weeklyOff = Color(0xFF9AA0A6), offWorked = Color(0xFF8E5BD6),
    marigold = Color(0xFFF4A300), teal = Color(0xFF0E7C7B),
    presentInk = Color(0xFF1E7A45), absentInk = Color(0xFFB8392A), warnInk = Color(0xFF8A5A00),
)
internal val DarkKhata = KhataColors(
    present = Color(0xFF5CC98A), absent = Color(0xFFFF7A66), halfDay = Color(0xFFFFD36B),
    paidHoliday = Color(0xFF7FA8FF), weeklyOff = Color(0xFF6B7378), offWorked = Color(0xFFB794F0),
    marigold = Color(0xFFFFC447), teal = Color(0xFF4FB3B1),
    presentInk = Color(0xFF5CC98A), absentInk = Color(0xFFFF7A66), warnInk = Color(0xFFFFD36B),
)

val LocalKhataColors = staticCompositionLocalOf { LightKhata }

internal val LightScheme = lightColorScheme(
    primary = Color(0xFF0C7473),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEDEC),
    onPrimaryContainer = Color(0xFF00302F),
    secondary = Color(0xFFF4A300),
    onSecondary = Color(0xFF1F2328),
    secondaryContainer = Color(0xFFFFE7B3),
    onSecondaryContainer = Color(0xFF3A2700),
    tertiary = Color(0xFF3D7BE0),
    background = Color(0xFFFFF8EE),
    onBackground = Color(0xFF1F2328),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2328),
    surfaceVariant = Color(0xFFF3ECE1),
    onSurfaceVariant = Color(0xFF4A5056),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFCF7),
    surfaceContainerHigh = Color(0xFFF7F0E6),
    outline = Color(0xFF8A9096),
    outlineVariant = Color(0xFFE2DACE),
    error = Color(0xFFC6392A),
)

internal val DarkScheme = darkColorScheme(
    primary = Color(0xFF4FB3B1),
    onPrimary = Color(0xFF00302F),
    primaryContainer = Color(0xFF0B5F5E),
    onPrimaryContainer = Color(0xFFCDEDEC),
    secondary = Color(0xFFFFC447),
    onSecondary = Color(0xFF3A2700),
    secondaryContainer = Color(0xFF5C4100),
    onSecondaryContainer = Color(0xFFFFE7B3),
    tertiary = Color(0xFF7FA8FF),
    background = Color(0xFF14181B),
    onBackground = Color(0xFFECEFF1),
    surface = Color(0xFF1E2428),
    onSurface = Color(0xFFECEFF1),
    surfaceVariant = Color(0xFF2A3136),
    onSurfaceVariant = Color(0xFFBFC6CC),
    surfaceContainer = Color(0xFF1E2428),
    surfaceContainerLow = Color(0xFF1A1F23),
    surfaceContainerHigh = Color(0xFF262D32),
    outline = Color(0xFF8A9298),
    outlineVariant = Color(0xFF353C41),
    error = Color(0xFFFF7A66),
)

val Mukta = FontFamily(
    Font(R.font.mukta_regular, FontWeight.Normal),
    Font(R.font.mukta_medium, FontWeight.Medium),
    Font(R.font.mukta_semibold, FontWeight.SemiBold),
    Font(R.font.mukta_bold, FontWeight.Bold),
)

// Devanagari needs about 20% more line height than Latin (spec 2.11).
private val lineStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
private fun style(size: Int, weight: FontWeight, line: Int = (size * 1.45f).toInt()) =
    TextStyle(fontFamily = Mukta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, lineHeightStyle = lineStyle)

internal val KhataType = Typography(
    displayLarge = style(44, FontWeight.Bold),
    displayMedium = style(36, FontWeight.SemiBold),
    displaySmall = style(30, FontWeight.SemiBold),
    headlineLarge = style(28, FontWeight.Bold),
    headlineMedium = style(24, FontWeight.SemiBold),
    headlineSmall = style(22, FontWeight.SemiBold),
    titleLarge = style(20, FontWeight.SemiBold),
    titleMedium = style(18, FontWeight.SemiBold),
    titleSmall = style(16, FontWeight.Medium),
    bodyLarge = style(17, FontWeight.Normal),
    bodyMedium = style(16, FontWeight.Normal),
    bodySmall = style(16, FontWeight.Normal),
    labelLarge = style(16, FontWeight.SemiBold),
    labelMedium = style(14, FontWeight.Medium),
    labelSmall = style(12, FontWeight.Medium),
)

private val KhataShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KhataTheme(content: @Composable () -> kotlin.Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalKhataColors provides if (dark) DarkKhata else LightKhata) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = KhataType,
            shapes = KhataShapes,
        ) {
            // Every Material button, chip and icon button gets a 56 dp touch area (AC-23).
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 56.dp, content = content)
        }
    }
}

object Khata {
    val colors: KhataColors
        @Composable get() = LocalKhataColors.current
}

private val Ink = Color(0xFF1F2328)

/** WCAG contrast ratio between two colours. */
fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return maxOf(la, lb) / minOf(la, lb)
}

/** White or near-black, whichever reads better on a filled status colour. */
fun inkOn(bg: Color): Color = if (contrast(Color.White, bg) >= contrast(Ink, bg)) Color.White else Ink
