package com.poketa.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object PoketaPalette {
    val lime = Color(0xFFB3D35B)
    val limeDeep = Color(0xFF7EA22A)
    val limeSoft = Color(0xFFE5F3C2)
    val mint = Color(0xFFF1F7E6)
    val ink = Color(0xFF111410)
    val inkSoft = Color(0xFF3A4234)
    val card = Color(0xFFFDFEF9)
    val outlineSoft = Color(0xFFD9E2CB)
    val safe = Color(0xFF2F7D3B)
    val safeSoft = Color(0xFFDDF1D9)
    val warning = Color(0xFFB26A00)
    val warningSoft = Color(0xFFFFEBC7)
    val danger = Color(0xFFB3261E)
    val dangerSoft = Color(0xFFFFDAD5)
    val info = Color(0xFF2F5E9E)
    val infoSoft = Color(0xFFDCE8FA)
    val glass = Color(0xEFFFFFFF)
}

data class UiEffects(
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.7f,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false
)

val LocalUiEffects = compositionLocalOf { UiEffects() }

private val PoketaColors = lightColorScheme(
    primary = PoketaPalette.lime,
    onPrimary = PoketaPalette.ink,
    primaryContainer = PoketaPalette.limeSoft,
    onPrimaryContainer = Color(0xFF1B2907),
    secondary = Color(0xFF44622F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E8BE),
    onSecondaryContainer = Color(0xFF0F1F05),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDE9E),
    onTertiaryContainer = Color(0xFF261A00),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = PoketaPalette.dangerSoft,
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5F9EC),
    onBackground = Color(0xFF151A10),
    surface = Color(0xFFF5F9EC),
    onSurface = Color(0xFF151A10),
    surfaceVariant = Color(0xFFE5ECD9),
    onSurfaceVariant = Color(0xFF454C3D),
    outline = Color(0xFF757D6C),
    outlineVariant = PoketaPalette.outlineSoft,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5E8),
    surfaceContainer = Color(0xFFEAF0E2),
    surfaceContainerHigh = Color(0xFFE4EADD),
    surfaceContainerHighest = Color(0xFFDEE5D7),
    inverseSurface = Color(0xFF2A2F26),
    inverseOnSurface = Color(0xFFEDF2E4),
    inversePrimary = PoketaPalette.lime,
    scrim = Color(0xFF000000)
)

private val PoketaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

private val PoketaTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    )
)

@Composable
fun PoketaTheme(
    effects: UiEffects = UiEffects(),
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalUiEffects provides effects) {
        MaterialTheme(
            colorScheme = PoketaColors,
            shapes = PoketaShapes,
            typography = PoketaTypography,
            content = content
        )
    }
}

@Suppress("unused")
private fun isDarkPreferred(): Boolean = false
