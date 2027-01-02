package com.poketa.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 4/8 dp spacing scale — single source of truth for layout gaps and padding.
 */
object PoketaSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val huge = 48.dp

    /** Minimum interactive touch target size (accessibility requirement). */
    val minTouchTarget = 48.dp

    /** Bottom clearance for scrollable screens with a floating glass bottom bar. */
    val floatingBarClearance = 104.dp

    /** Bottom clearance for scrollable screens with a FAB above the floating bar. */
    val floatingBarWithFabClearance = 176.dp

    /** Maximum readable width for content columns on medium/expanded screens. */
    val maxContentWidth = 880.dp
}

val PoketaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Immutable
data class PoketaExtendedColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardBorder: Color,
    val subtleSurface: Color,
    val ink: Color,
    val inkSoft: Color,
    val lime: Color,
    val onLime: Color,
    val limeDeep: Color,
    val limeSoft: Color,
    val safe: Color,
    val safeSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val neutralPillContainer: Color,
    val track: Color,
    val segmentedTrack: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
    val switchUncheckedThumb: Color,
    val switchUncheckedTrack: Color,
    // Hero balance card tokens (high-contrast focal surface in both themes)
    val heroBase: Color,
    val heroFallback: Color,
    val heroBorder: Color,
    val heroContent: Color,
    val heroContentMuted: Color,
    val heroDivider: Color,
    val heroChip: Color,
    val heroSecondaryAction: Color,
    // GlassSurface tokens
    val glassTint: Color,
    val glassFallback: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val glassStrongTint: Color,
    val glassStrongFallback: Color,
    // Atmospheric backdrop gradient stops (gives glass color/depth to refract)
    val atmosphereStart: Color,
    val atmosphereMid: Color,
    val atmosphereEnd: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    // Chart / goal palette tuned per theme
    val chartPrimary: Color,
    val chartSecondary: Color,
    val chartTertiary: Color,
    val chartQuaternary: Color
)

val PoketaLightColors = PoketaExtendedColors(
    isDark = false,
    canvas = Color(0xFFEFF5E5),
    card = Color(0xFFFDFEF9),
    cardBorder = Color(0xFFD6E0C6),
    subtleSurface = Color(0xFFEBF2DF),
    ink = Color(0xFF11160F),
    inkSoft = Color(0xFF3E4737),
    lime = Color(0xFFB3D35B),
    onLime = Color(0xFF11160F),
    // Darkened for WCAG AA (>= 4.5:1) contrast on light card/mint surfaces.
    limeDeep = Color(0xFF4F6C13),
    limeSoft = Color(0xFFE4F2C0),
    safe = Color(0xFF21662D),
    safeSoft = Color(0xFFD9F0D6),
    warning = Color(0xFF8C5200),
    warningSoft = Color(0xFFFFE8BE),
    danger = Color(0xFFA6211A),
    dangerSoft = Color(0xFFFFDAD5),
    info = Color(0xFF244F8A),
    infoSoft = Color(0xFFD8E6FA),
    neutralPillContainer = Color(0xFFE4EBD8),
    track = Color(0xFFDFE7D1),
    segmentedTrack = Color(0xFFE3EBD6),
    disabledContainer = Color(0xFFDDE3D2),
    disabledContent = Color(0xFF6B7364),
    switchUncheckedThumb = Color(0xFF6C7465),
    switchUncheckedTrack = Color(0xFFDFE6D3),
    heroBase = Color(0xD9141B11),
    heroFallback = Color(0xF5151C12),
    heroBorder = Color(0x38D5EA9E),
    heroContent = Color(0xFFF7FAF2),
    heroContentMuted = Color(0xFFC5CEB9),
    heroDivider = Color(0xFF394433),
    heroChip = Color(0xFF263022),
    heroSecondaryAction = Color(0xFF2A3525),
    glassTint = Color(0xB8F8FBF2),
    glassFallback = Color(0xF2F7FAF0),
    glassBorder = Color(0x99FFFFFF),
    glassHighlight = Color(0x66FFFFFF),
    glassStrongTint = Color(0xD9FAFDF5),
    glassStrongFallback = Color(0xFAF8FBF3),
    atmosphereStart = Color(0xFFEDF5E0),
    atmosphereMid = Color(0xFFF4F8EC),
    atmosphereEnd = Color(0xFFE2EFCF),
    orbPrimary = Color(0x66B3D35B),
    orbSecondary = Color(0x4086B89A),
    chartPrimary = Color(0xFF5D8018),
    chartSecondary = Color(0xFF3B6E99),
    chartTertiary = Color(0xFFB37A1E),
    chartQuaternary = Color(0xFF4F8A72)
)

val PoketaDarkColors = PoketaExtendedColors(
    isDark = true,
    canvas = Color(0xFF0D110C),
    card = Color(0xFF171E15),
    cardBorder = Color(0xFF2A3526),
    subtleSurface = Color(0xFF1E261B),
    ink = Color(0xFFEEF3E6),
    inkSoft = Color(0xFFB5BFA9),
    lime = Color(0xFFBEE064),
    onLime = Color(0xFF10150D),
    limeDeep = Color(0xFFC8E971),
    limeSoft = Color(0xFF28351B),
    safe = Color(0xFF83D38E),
    safeSoft = Color(0xFF1C3220),
    warning = Color(0xFFF2BE62),
    warningSoft = Color(0xFF362812),
    danger = Color(0xFFFF8F85),
    dangerSoft = Color(0xFF3E1C1A),
    info = Color(0xFF8DB9F2),
    infoSoft = Color(0xFF1B2B40),
    neutralPillContainer = Color(0xFF252E22),
    track = Color(0xFF273123),
    segmentedTrack = Color(0xFF20281D),
    disabledContainer = Color(0xFF252C22),
    disabledContent = Color(0xFF7D8675),
    switchUncheckedThumb = Color(0xFF9DA695),
    switchUncheckedTrack = Color(0xFF2B3427),
    heroBase = Color(0xBF1E291A),
    heroFallback = Color(0xF51D2719),
    heroBorder = Color(0x47C5E86D),
    heroContent = Color(0xFFF4F8EE),
    heroContentMuted = Color(0xFFBCC7B1),
    heroDivider = Color(0xFF364330),
    heroChip = Color(0xFF2B3923),
    heroSecondaryAction = Color(0xFF2E3C27),
    glassTint = Color(0xB8182015),
    glassFallback = Color(0xF2171F15),
    glassBorder = Color(0x2EEEF5DF),
    glassHighlight = Color(0x1FFFFFFF),
    glassStrongTint = Color(0xD91A2217),
    glassStrongFallback = Color(0xFA182016),
    atmosphereStart = Color(0xFF0E130D),
    atmosphereMid = Color(0xFF121810),
    atmosphereEnd = Color(0xFF151E12),
    orbPrimary = Color(0x3888B030),
    orbSecondary = Color(0x303B7062),
    chartPrimary = Color(0xFFBDE062),
    chartSecondary = Color(0xFF7AAEE8),
    chartTertiary = Color(0xFFE7B65A),
    chartQuaternary = Color(0xFF76BCA1)
)

val PoketaLightColorScheme = lightColorScheme(
    primary = PoketaLightColors.lime,
    onPrimary = PoketaLightColors.onLime,
    primaryContainer = PoketaLightColors.limeSoft,
    onPrimaryContainer = Color(0xFF1B2907),
    secondary = Color(0xFF425E2C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E8BE),
    onSecondaryContainer = Color(0xFF0F1F05),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDE9E),
    onTertiaryContainer = Color(0xFF261A00),
    error = PoketaLightColors.danger,
    onError = Color(0xFFFFFFFF),
    errorContainer = PoketaLightColors.dangerSoft,
    onErrorContainer = Color(0xFF410002),
    background = PoketaLightColors.canvas,
    onBackground = PoketaLightColors.ink,
    surface = PoketaLightColors.canvas,
    onSurface = PoketaLightColors.ink,
    surfaceVariant = Color(0xFFE4ECD7),
    onSurfaceVariant = PoketaLightColors.inkSoft,
    outline = Color(0xFF6B7462),
    outlineVariant = PoketaLightColors.cardBorder,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F8EB),
    surfaceContainer = Color(0xFFECF2E3),
    surfaceContainerHigh = Color(0xFFE5ECDC),
    surfaceContainerHighest = Color(0xFFDFE6D5),
    inverseSurface = Color(0xFF262D23),
    inverseOnSurface = Color(0xFFEDF2E4),
    inversePrimary = PoketaLightColors.lime,
    scrim = Color(0xFF000000)
)

val PoketaDarkColorScheme = darkColorScheme(
    primary = PoketaDarkColors.lime,
    onPrimary = PoketaDarkColors.onLime,
    primaryContainer = PoketaDarkColors.limeSoft,
    onPrimaryContainer = Color(0xFFDDF4A2),
    secondary = Color(0xFFB5CC9D),
    onSecondary = Color(0xFF1F3014),
    secondaryContainer = Color(0xFF2E3F21),
    onSecondaryContainer = Color(0xFFD6E8C2),
    tertiary = Color(0xFFEBC16A),
    onTertiary = Color(0xFF3E2D00),
    tertiaryContainer = Color(0xFF563F00),
    onTertiaryContainer = Color(0xFFFFE0A3),
    error = PoketaDarkColors.danger,
    onError = Color(0xFF410E0B),
    errorContainer = PoketaDarkColors.dangerSoft,
    onErrorContainer = Color(0xFFFFDAD6),
    background = PoketaDarkColors.canvas,
    onBackground = PoketaDarkColors.ink,
    surface = PoketaDarkColors.canvas,
    onSurface = PoketaDarkColors.ink,
    surfaceVariant = Color(0xFF222B1F),
    onSurfaceVariant = PoketaDarkColors.inkSoft,
    outline = Color(0xFF7B8573),
    outlineVariant = PoketaDarkColors.cardBorder,
    surfaceContainerLowest = Color(0xFF0A0D09),
    surfaceContainerLow = Color(0xFF141A12),
    surfaceContainer = Color(0xFF182016),
    surfaceContainerHigh = Color(0xFF1F281C),
    surfaceContainerHighest = Color(0xFF263022),
    inverseSurface = Color(0xFFE6EDE0),
    inverseOnSurface = Color(0xFF1A2017),
    inversePrimary = Color(0xFF4F6C13),
    scrim = Color(0xFF000000)
)
