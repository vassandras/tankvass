package hu.maus145.dashboard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class MausSemanticColors(
    val positive: Color,
    val warning: Color,
    val error: Color,
    val petrol: Color,
    val steelCyan: Color,
    val surfaceLow: Color,
    val surfaceHigh: Color,
    val outlineHairline: Color
)

private val DarkMausSemanticColors = MausSemanticColors(
    positive = Color(0xFF47C993),
    warning = Color(0xFFE5A93C),
    error = Color(0xFFF05A5A),
    petrol = Color(0xFF03494E),
    steelCyan = Color(0xFF5E8D9C),
    surfaceLow = Color(0xFF070809),
    surfaceHigh = Color(0xFF15191C),
    outlineHairline = Color(0xFF1F2A30)
)

private val LightMausSemanticColors = MausSemanticColors(
    positive = Color(0xFF167A52),
    warning = Color(0xFFB36B00),
    error = Color(0xFFC92A2A),
    petrol = Color(0xFF03494E),
    steelCyan = Color(0xFF5E8D9C),
    surfaceLow = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE7EBEE),
    outlineHairline = Color(0xFFD4DDE1)
)

val LocalMausColors = staticCompositionLocalOf { DarkMausSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF0E6B72),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF03494E),
    onPrimaryContainer = Color(0xFFE3F4F6),
    secondary = Color(0xFF5E8D9C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF03494E),
    onSecondaryContainer = Color(0xFFE3F4F6),
    tertiary = Color(0xFF47C993),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF1F5F7),
    surface = Color(0xFF0B0D0E),
    onSurface = Color(0xFFF1F5F7),
    surfaceVariant = Color(0xFF15191C),
    onSurfaceVariant = Color(0xFFA7B7C0),
    outline = Color(0xFF3A4D56),
    outlineVariant = Color(0xFF1F2A30),
    error = Color(0xFFF05A5A),
    onError = Color(0xFFFFFFFF)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF03494E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFECEE),
    onPrimaryContainer = Color(0xFF03494E),
    secondary = Color(0xFF5E8D9C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFECEE),
    onSecondaryContainer = Color(0xFF03494E),
    tertiary = Color(0xFF167A52),
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF14191C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14191C),
    surfaceVariant = Color(0xFFE7EBEE),
    onSurfaceVariant = Color(0xFF4A5A63),
    outline = Color(0xFF8DA2AB),
    outlineVariant = Color(0xFFD4DDE1),
    error = Color(0xFFC92A2A),
    onError = Color(0xFFFFFFFF)
)

val TabularTelemetryStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 13.sp,
    fontFeatureSettings = "tnum"
)

private val MausTypography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun MausTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkMausSemanticColors else LightMausSemanticColors

    CompositionLocalProvider(LocalMausColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MausTypography,
            content = content
        )
    }
}
