package com.lexivact.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Semantic grading and status color tokens supplementing Material 3 roles.
 */
@Immutable
data class LexiVactExtendedColors(
    val correct: Color,
    val correctContainer: Color,
    val onCorrectContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val highlight: Color,
    val highlightContainer: Color,
    val onHighlightContainer: Color
)

private val LightBackground = Color(0xFFF8FAFC)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFF1F5F9)
private val LightTextPrimary = Color(0xFF0F172A)
private val LightTextSecondary = Color(0xFF475569)
private val LightAccent = Color(0xFF2563EB)
private val LightOutline = Color(0xFFCBD5E1)
private val LightOutlineVariant = Color(0xFFE2E8F0)

private val DarkBackground = Color(0xFF0F172A)
private val DarkSurface = Color(0xFF1E293B)
private val DarkSurfaceVariant = Color(0xFF273449)
private val DarkTextPrimary = Color(0xFFF1F5F9)
private val DarkTextSecondary = Color(0xFF94A3B8)
private val DarkAccent = Color(0xFF60A5FA)
private val DarkOutline = Color(0xFF475569)
private val DarkOutlineVariant = Color(0xFF334155)

private val LightExtendedColors = LexiVactExtendedColors(
    correct = Color(0xFF16A34A),
    correctContainer = Color(0xFFDCFCE7),
    onCorrectContainer = Color(0xFF14532D),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    highlight = LightAccent,
    highlightContainer = Color(0xFFDBEAFE),
    onHighlightContainer = Color(0xFF1E3A8A)
)

private val DarkExtendedColors = LexiVactExtendedColors(
    correct = Color(0xFF4ADE80),
    correctContainer = Color(0xFF143326),
    onCorrectContainer = Color(0xFF86EFAC),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF3B2A12),
    onWarningContainer = Color(0xFFFDE68A),
    error = Color(0xFFF87171),
    errorContainer = Color(0xFF3B181C),
    onErrorContainer = Color(0xFFFCA5A5),
    highlight = DarkAccent,
    highlightContainer = Color(0xFF1E3A5F),
    onHighlightContainer = Color(0xFFDBEAFE)
)

val LexiVactLightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF334155),
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

val LexiVactDarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFFCBD5E1),
    onSecondary = DarkBackground,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    error = Color(0xFFF87171),
    onError = DarkBackground,
    errorContainer = Color(0xFF3B181C),
    onErrorContainer = Color(0xFFFCA5A5),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

val LexiVactTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

val LexiVactShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val LocalLexiVactExtendedColors = staticCompositionLocalOf { LightExtendedColors }

val MaterialTheme.extendedColors: LexiVactExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalLexiVactExtendedColors.current

/**
 * Calm, high-contrast study theme for LexiVACT with `dynamicColor` disabled.
 */
@Composable
fun LexiVactTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LexiVactDarkColorScheme else LexiVactLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalLexiVactExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LexiVactTypography,
            shapes = LexiVactShapes,
            content = content
        )
    }
}
