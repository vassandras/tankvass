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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import hu.maus145.dashboard.R

@Immutable
data class MausSemanticColors(
    val positive: Color,
    val warning: Color,
    val error: Color,
    val onError: Color,
    /** Leállás-sáv: sötétvörös felület és a rajta olvasható szöveg. */
    val stopSurface: Color,
    val onStopSurface: Color,
    /** Kiemelt gombok, számok és vonalak színe. */
    val accent: Color,
    val onAccent: Color,
    val petrol: Color,
    val steelCyan: Color,
    /** Jelvezeték a bekötési rajzon; a táptól és a mínusztól el kell válnia. */
    val signalWire: Color,
    val surfaceLow: Color,
    val surfaceHigh: Color,
    val outlineHairline: Color
)

private val DarkMausSemanticColors = MausSemanticColors(
    positive = Color(0xFF47C993),
    warning = Color(0xFFE5A93C),
    error = Color(0xFFF05A5A),
    onError = Color(0xFF262626),
    stopSurface = Color(0xFF4A1616),
    onStopSurface = Color(0xFFFFDAD6),
    accent = Color(0xFF7CB3C4),
    onAccent = Color(0xFF0A1012),
    petrol = Color(0xFF03494E),
    steelCyan = Color(0xFF7CB3C4),
    signalWire = Color(0xFFD59BEA),
    surfaceLow = Color(0xFF17191B),
    surfaceHigh = Color(0xFF23272B),
    outlineHairline = Color(0xFF2A2F35)
)

private val LightMausSemanticColors = MausSemanticColors(
    positive = Color(0xFF167A52),
    warning = Color(0xFF8A5200),
    error = Color(0xFFC92A2A),
    onError = Color(0xFFFFFFFF),
    stopSurface = Color(0xFFFFDAD6),
    onStopSurface = Color(0xFF4A1616),
    accent = Color(0xFF03494E),
    onAccent = Color(0xFFFFFFFF),
    petrol = Color(0xFF03494E),
    steelCyan = Color(0xFF2F6675),
    signalWire = Color(0xFF8A3FA8),
    surfaceLow = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE7EBEE),
    outlineHairline = Color(0xFFD4DDE1)
)

val LocalMausColors = staticCompositionLocalOf { DarkMausSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CB3C4),
    onPrimary = Color(0xFF0A1012),
    primaryContainer = Color(0xFF03494E),
    onPrimaryContainer = Color(0xFFE3F4F6),
    secondary = Color(0xFF5E8D9C),
    onSecondary = Color(0xFF0A1012),
    secondaryContainer = Color(0xFF03494E),
    onSecondaryContainer = Color(0xFFE3F4F6),
    tertiary = Color(0xFF47C993),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFEDF2F4),
    surface = Color(0xFF1A1D21),
    onSurface = Color(0xFFEDF2F4),
    surfaceVariant = Color(0xFF23272B),
    onSurfaceVariant = Color(0xFF9AAAB3),
    surfaceContainerLow = Color(0xFF17191B),
    surfaceContainer = Color(0xFF1A1D21),
    surfaceContainerHigh = Color(0xFF23272B),
    outline = Color(0xFF3F555E),
    outlineVariant = Color(0xFF2A2F35),
    error = Color(0xFFF05A5A),
    onError = Color(0xFF262626)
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

val HeadingFont = FontFamily(
    Font(R.font.red_hat_display_600, FontWeight.SemiBold),
    Font(R.font.red_hat_display_700, FontWeight.Bold)
)
val BodyFont = FontFamily(
    Font(R.font.instrument_sans_400, FontWeight.Normal),
    Font(R.font.instrument_sans_600, FontWeight.SemiBold)
)
val NumberFont = FontFamily(
    Font(R.font.red_hat_mono_600, FontWeight.SemiBold),
    Font(R.font.red_hat_mono_700, FontWeight.Bold)
)

val TabularTelemetryStyle = TextStyle(
    fontFamily = NumberFont,
    fontWeight = FontWeight.SemiBold,
    fontSize = 13.sp,
    fontFeatureSettings = "tnum"
)

private val MausTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = titleMedium.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold, fontSize = 18.sp),
        titleSmall = titleSmall.copy(fontFamily = HeadingFont, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontFamily = BodyFont, fontSize = 15.sp),
        bodyMedium = bodyMedium.copy(fontFamily = BodyFont),
        bodySmall = bodySmall.copy(fontFamily = BodyFont, fontSize = 13.sp),
        labelLarge = labelLarge.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold)
    )
}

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
