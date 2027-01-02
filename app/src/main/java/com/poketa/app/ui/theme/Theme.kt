package com.poketa.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.poketa.app.R
import com.poketa.app.data.prefs.ThemeMode
import dev.chrisbanes.haze.HazeState

/**
 * Legacy static light palette kept temporarily for unmigrated screens during Phase 4 rollout.
 * All Foundation/Pilot code uses [PoketaTheme.colors] and [MaterialTheme.colorScheme].
 */
object PoketaPalette {
    val lime = Color(0xFFB3D35B)
    val limeDeep = Color(0xFF4F6C13)
    val limeSoft = Color(0xFFE4F2C0)
    val mint = Color(0xFFEFF5E5)
    val ink = Color(0xFF11160F)
    val inkSoft = Color(0xFF3E4737)
    val card = Color(0xFFFDFEF9)
    val outlineSoft = Color(0xFFD6E0C6)
    val safe = Color(0xFF21662D)
    val safeSoft = Color(0xFFD9F0D6)
    val warning = Color(0xFF8C5200)
    val warningSoft = Color(0xFFFFE8BE)
    val danger = Color(0xFFA6211A)
    val dangerSoft = Color(0xFFFFDAD5)
    val info = Color(0xFF244F8A)
    val infoSoft = Color(0xFFD8E6FA)
    val glass = Color(0xEFFFFFFF)
}

data class UiEffects(
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.7f,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false
)

val LocalUiEffects = compositionLocalOf { UiEffects() }
val LocalPoketaColors = staticCompositionLocalOf { PoketaLightColors }
val LocalAiBusy = compositionLocalOf { false }
val LocalHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Heading serif family: Fraunces (variable font, API 26+), WONK axis explicitly kept off (0f)
 * and SOFT kept refined (50f). Use ONLY at 20 sp and above.
 * Note: Fraunces lacks native OpenType `tnum` glyphs; use [ManropeFontFamily] with [tabular]
 * for vertically aligned financial columns, percentages, and timers.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val FrauncesFontFamily = FontFamily(
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(400),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f)
        )
    ),
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f)
        )
    ),
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f)
        )
    ),
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f)
        )
    )
)

/**
 * Body/UI sans family: Manrope (variable font, API 26+).
 * Full OpenType `tnum` support for Rupiah values, percentages, and elapsed timers.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val ManropeFontFamily = FontFamily(
    Font(
        resId = R.font.manrope_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.manrope_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.manrope_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.manrope_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

/** Applies OpenType tabular numerals (`tnum`) for aligned money, timers, and number columns. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Complete Poketa typography scale:
 * - Display: 32 / 40 sp, Fraunces 600 (hero numbers & brand)
 * - Headline: 24 / 32 sp, Fraunces 600 (screen headings, >= 20 sp serif rule)
 * - Title: 18 / 26 sp, Manrope 600
 * - Body: 16 / 24 sp, Manrope 400
 * - Secondary (`bodyMedium`): 14 / 20 sp, Manrope 400
 * - Label: 12 / 16 sp, Manrope 500
 * No weight below 400; serif strictly >= 20 sp.
 */
val PoketaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.6).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

object PoketaTheme {
    val colors: PoketaExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPoketaColors.current

    val spacing: PoketaSpacing
        get() = PoketaSpacing

    val motion: PoketaMotion
        get() = PoketaMotion
}

@Composable
fun resolveDarkTheme(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun PoketaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    darkTheme: Boolean = resolveDarkTheme(themeMode),
    effects: UiEffects = UiEffects(),
    aiBusy: Boolean = false,
    content: @Composable () -> Unit
) {
    val extendedColors = if (darkTheme) PoketaDarkColors else PoketaLightColors
    val colorScheme = if (darkTheme) PoketaDarkColorScheme else PoketaLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalUiEffects provides effects,
        LocalPoketaColors provides extendedColors,
        LocalAiBusy provides aiBusy
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = PoketaShapes,
            typography = PoketaTypography,
            content = content
        )
    }
}
