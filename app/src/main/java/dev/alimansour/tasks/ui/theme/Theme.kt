package dev.alimansour.tasks.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val ForestGreen = Color(0xFF1B5E3A)
val ForestGreenContainer = Color(0xFFD6F0E0)
val WarmAmber = Color(0xFFB35E00)
val WarmAmberContainer = Color(0xFFFFECD6)
val SoftErrorRed = Color(0xFFB3261E)
val SoftErrorContainer = Color(0xFFFCE8E6)
val DeckBackground = Color(0xFFF5F5F3)
val DeckSurface = Color(0xFFFFFFFF)
val DeckOutline = Color(0xFFDDE0DC)
val InkPrimary = Color(0xFF181C19)
val InkSecondary = Color(0xFF525A54)

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color.White,
    primaryContainer = ForestGreenContainer,
    onPrimaryContainer = Color(0xFF0A3820),
    secondary = WarmAmber,
    onSecondary = Color.White,
    secondaryContainer = WarmAmberContainer,
    onSecondaryContainer = Color(0xFF5A2E00),
    error = SoftErrorRed,
    onError = Color.White,
    errorContainer = SoftErrorContainer,
    onErrorContainer = Color(0xFF690005),
    background = DeckBackground,
    onBackground = InkPrimary,
    surface = DeckSurface,
    onSurface = InkPrimary,
    surfaceVariant = Color(0xFFEBECE9),
    onSurfaceVariant = InkSecondary,
    outline = DeckOutline,
)

private val TasksTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun TasksTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = TasksTypography,
        content = content,
    )
}
