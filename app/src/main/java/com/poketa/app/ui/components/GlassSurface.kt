package com.poketa.app.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.poketa.app.ui.theme.LocalAiBusy
import com.poketa.app.ui.theme.LocalHazeState
import com.poketa.app.ui.theme.PoketaTheme
import com.poketa.app.ui.theme.poketaPressScale
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Single reusable glassmorphism surface for the entire app.
 *
 * Uses Haze 2.x real backdrop blur on API 31+ when a [hazeState] is provided and local AI
 * inference is NOT active (`!LocalAiBusy.current`). Falls back cleanly to a frosted translucent
 * solid surface with thin specular border on older APIs, when blur is disabled, or while the
 * on-device LLM is running (freeing GPU/CPU/memory).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.material3.MaterialTheme.shapes.large,
    hazeState: HazeState? = LocalHazeState.current,
    blurRadius: Dp = 20.dp,
    tintColor: Color = PoketaTheme.colors.glassTint,
    fallbackColor: Color = PoketaTheme.colors.glassFallback,
    borderColor: Color = PoketaTheme.colors.glassBorder,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 8.dp,
    enableBlur: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val aiBusy = LocalAiBusy.current
    val useRealBlur = enableBlur && !aiBusy && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val blurStyle = remember(blurRadius, tintColor, fallbackColor, useRealBlur) {
        if (useRealBlur) {
            HazeBlurStyle {
                blurRadius(blurRadius)
                colorEffects(listOf(HazeColorEffect.tint(tintColor)))
                fallbackColorEffect(HazeColorEffect.tint(fallbackColor))
            }
        } else {
            null
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val clickableModifier = if (onClick != null) {
        Modifier
            .poketaPressScale(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    } else {
        Modifier
    }

    val glassModifier = if (useRealBlur && blurStyle != null) {
        Modifier.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = blurStyle
        )
    } else {
        Modifier.background(fallbackColor)
    }

    val isDark = PoketaTheme.colors.isDark
    val ambientShadow = if (isDark) Color(0x88000000) else Color(0x1F182412)
    val spotShadow = if (isDark) Color(0xAA000000) else Color(0x2E182412)

    Box(
        modifier = modifier
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = shadowElevation,
                        shape = shape,
                        clip = false,
                        ambientColor = ambientShadow,
                        spotColor = spotShadow
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .then(glassModifier)
            .border(BorderStroke(borderWidth, borderColor), shape)
            .then(clickableModifier),
        content = content
    )
}

/**
 * Calm atmospheric backdrop behind app content so glass surfaces have subtle depth and color
 * to refract in both light and dark modes. Cached via [drawWithCache] to avoid per-frame allocations.
 */
@Composable
fun PoketaAtmosphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = PoketaTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val baseBrush = Brush.verticalGradient(
                    colors = listOf(
                        colors.atmosphereStart,
                        colors.atmosphereMid,
                        colors.atmosphereEnd
                    )
                )
                val primaryOrb = Brush.radialGradient(
                    colors = listOf(colors.orbPrimary, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.08f),
                    radius = size.maxDimension * 0.52f
                )
                val secondaryOrb = Brush.radialGradient(
                    colors = listOf(colors.orbSecondary, Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.72f),
                    radius = size.maxDimension * 0.48f
                )
                onDrawBehind {
                    drawRect(brush = baseBrush)
                    drawRect(brush = primaryOrb)
                    drawRect(brush = secondaryOrb)
                }
            },
        content = content
    )
}
