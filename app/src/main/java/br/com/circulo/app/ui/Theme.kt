package br.com.circulo.app.ui

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import br.com.circulo.app.R
import br.com.circulo.app.domain.Appearance

/** Semantic energy tokens synced 1:1 with DESIGN.md (Circulo Obsidian Sanctuary). */
object CirculoPalette {
    val AuraJade = Color(0xFF3FD09A)
    val AuraTeal = Color(0xFF38B6B8)
    val AuraAmber = Color(0xFFF2B866)
    val AuraCoral = Color(0xFFF08A7B)
    val HeroObsidian = Color(0xFF141B17)
    val HeroObsidianBorder = Color(0xFF28362F)
    val HeroTextPrimary = Color(0xFFF3F7F4)
    val HeroTextMuted = Color(0xFFC2CEC7)
    val HeroPillActiveBg = Color(0xFF15382B)
    val HeroPillActiveText = Color(0xFF9DF0CE)
    val HeroPillPausedBg = Color(0xFF362917)
    val HeroPillPausedText = Color(0xFFFCE0B2)
    val HeroPillAlertBg = Color(0xFF3B201D)
    val HeroPillAlertText = Color(0xFFFFC2B8)
    val HeroCtaActiveBg = Color(0xFF3FD09A)
    val HeroCtaActiveFg = Color(0xFF062A1E)
    val HeroCtaPausedBg = Color(0xFFF2B866)
    val HeroCtaPausedFg = Color(0xFF2B1A04)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF146C4B), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF4EA), onPrimaryContainer = Color(0xFF0A3D2A),
    secondary = Color(0xFF535D56), onSecondary = Color.White,
    secondaryContainer = Color(0xFF19211D), onSecondaryContainer = Color(0xFFF1F5F2),
    tertiary = Color(0xFF9A5D0A), tertiaryContainer = Color(0xFFF8ECDA),
    onTertiaryContainer = Color(0xFF5C3604),
    background = Color(0xFFF6F6F1), onBackground = Color(0xFF1B211E),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B211E),
    surfaceVariant = Color(0xFFE7EBE4), onSurfaceVariant = Color(0xFF535D56),
    surfaceContainer = Color(0xFFECEEE8), surfaceContainerLow = Color(0xFFF1F3EE),
    surfaceContainerHigh = Color(0xFFE1E5DD),
    inversePrimary = Color(0xFF3FD09A), inverseSurface = Color(0xFF1B211E), inverseOnSurface = Color(0xFFF6F6F1),
    outline = Color(0xFF55605A), outlineVariant = Color(0xFFD5DBD3),
    error = Color(0xFFB53D34), onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3FD09A), onPrimary = Color(0xFF062A1E),
    primaryContainer = Color(0xFF14352A), onPrimaryContainer = Color(0xFFC8F5E3),
    secondary = Color(0xFFA9B5AE), onSecondary = Color(0xFF18201C),
    secondaryContainer = Color(0xFF1A221E), onSecondaryContainer = Color(0xFFF1F5F2),
    tertiary = Color(0xFFF2B866), tertiaryContainer = Color(0xFF33281A),
    onTertiaryContainer = Color(0xFFFBE5C3),
    background = Color(0xFF0E1210), onBackground = Color(0xFFF1F4F1),
    surface = Color(0xFF151A17), onSurface = Color(0xFFF1F4F1),
    surfaceVariant = Color(0xFF232C27), onSurfaceVariant = Color(0xFFA8B2AB),
    surfaceContainer = Color(0xFF1C231F), surfaceContainerLow = Color(0xFF141916),
    surfaceContainerHigh = Color(0xFF252E29),
    inversePrimary = Color(0xFF3FD09A), inverseSurface = Color(0xFFF1F4F1), inverseOnSurface = Color(0xFF1B211E),
    outline = Color(0xFF49544D), outlineVariant = Color(0xFF28322C),
    error = Color(0xFFF08A7B), onError = Color(0xFF42110B),
)

@OptIn(ExperimentalTextApi::class)
private val Manrope = FontFamily(
    Font(
        R.font.manrope,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
)

private val CirculoTypography = Typography(
    displayLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-1.4).sp),
    headlineLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.9).sp),
    headlineMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun CirculoTheme(appearance: Appearance, content: @Composable (Boolean) -> Unit) {
    val dark = when (appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    // Material 3's native sheets read uiMode for system-bar contrast. Keep their
    // effective configuration aligned with the in-app choice as well as colors.
    val configuration = LocalConfiguration.current
    val themedConfiguration = remember(configuration, dark) {
        Configuration(configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }
    CompositionLocalProvider(LocalConfiguration provides themedConfiguration) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = CirculoTypography) {
            content(dark)
        }
    }
}
