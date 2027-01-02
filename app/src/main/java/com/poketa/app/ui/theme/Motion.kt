package com.poketa.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Centralized motion tokens (GSAP-inspired expressive easing, native Compose).
 */
object PoketaMotion {
    const val PRESS_SCALE = 0.96f
    const val ENTER_DURATION_MS = 340
    const val EXIT_DURATION_MS = 200
    const val PROGRESS_DURATION_MS = 420
    const val STAGGER_STEP_MS = 40L
    const val STAGGER_MAX_ITEMS = 8

    val EnterEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val ExitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    fun <T> pressSpring() = spring<T>(
        dampingRatio = 0.75f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> indicatorSpring() = spring<T>(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> enterTween(durationMs: Int = ENTER_DURATION_MS) = tween<T>(
        durationMillis = durationMs,
        easing = EnterEasing
    )

    fun <T> exitTween(durationMs: Int = EXIT_DURATION_MS) = tween<T>(
        durationMillis = durationMs,
        easing = ExitEasing
    )

    fun staggerDelayMs(index: Int): Long =
        index.coerceIn(0, STAGGER_MAX_ITEMS) * STAGGER_STEP_MS
}

/**
 * Returns false when the user enabled in-app "Kurangi animasi", system "remove animations"
 * (`ANIMATOR_DURATION_SCALE == 0f`), or (when [pauseWhenAiBusy] is true) an active AI inference
 * is competing for CPU/GPU.
 */
@Composable
fun rememberMotionEnabled(pauseWhenAiBusy: Boolean = false): Boolean {
    val effects = LocalUiEffects.current
    val aiBusy = LocalAiBusy.current
    val context = LocalContext.current
    val systemAnimationsOn = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }
    if (effects.reducedMotion || !systemAnimationsOn) return false
    if (pauseWhenAiBusy && aiBusy) return false
    return true
}

/**
 * Deferred graphicsLayer press scale feedback using the motion spring token.
 */
@Composable
fun Modifier.poketaPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier {
    val motionEnabled = rememberMotionEnabled()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && motionEnabled) PoketaMotion.PRESS_SCALE else 1f,
        animationSpec = PoketaMotion.pressSpring(),
        label = "press-scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * First-appearance staggered entrance (40 ms per item, capped at 8 items).
 * Never replays on recomposition or when scrolling back because completion is tracked via
 * [rememberSaveable]. Respects reduced motion and system "remove animations" (including delay).
 */
@Composable
fun Modifier.poketaEntrance(
    index: Int,
    key: Any = index
): Modifier {
    val motionEnabled = rememberMotionEnabled(pauseWhenAiBusy = true)
    var hasEntered by rememberSaveable(key.toString()) { mutableStateOf(!motionEnabled) }
    val progress = remember(key) { Animatable(if (hasEntered || !motionEnabled) 1f else 0f) }

    LaunchedEffect(key, motionEnabled) {
        if (!motionEnabled) {
            hasEntered = true
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (hasEntered) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        val wait = PoketaMotion.staggerDelayMs(index)
        if (wait > 0L) delay(wait)
        progress.animateTo(1f, PoketaMotion.enterTween())
        hasEntered = true
    }

    val translatePx = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    return this.graphicsLayer {
        val value = progress.value
        alpha = value
        translationY = (1f - value) * translatePx
    }
}
