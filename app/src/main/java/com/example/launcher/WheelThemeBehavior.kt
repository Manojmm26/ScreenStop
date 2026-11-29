package com.example.launcher

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.InstalledAppInfo
import kotlin.math.abs
import kotlin.math.sin

/**
 * Defines distinct physical mechanics, scroll inertia, and haptic signatures for each
 * All-Apps picker variation.
 */
data class WheelBehaviorProfile(
    val itemHeight: Dp,
    val velocityScale: Float,
    val decayFrictionMultiplier: Float,
    val snapDampingRatio: Float,
    val snapStiffness: Float,
    val scrubberOnLeft: Boolean,
    val detentHaptic: Int,
    val settleHaptic: Int?,
    val motionTag: String
)

fun WheelPickerTheme.behaviorProfile(): WheelBehaviorProfile = when (this) {
    WheelPickerTheme.HOLO_CYBER -> WheelBehaviorProfile(
        itemHeight = 66.dp,
        velocityScale = 1.0f,
        decayFrictionMultiplier = 1.05f,
        snapDampingRatio = 0.86f,
        snapStiffness = 520f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.CLOCK_TICK,
        settleHaptic = null,
        motionTag = "3D GLASS DRUM"
    )

    WheelPickerTheme.GRIMOIRE_OCCULT -> WheelBehaviorProfile(
        itemHeight = 80.dp,
        velocityScale = 0.66f,
        decayFrictionMultiplier = 1.95f,
        snapDampingRatio = 0.92f,
        snapStiffness = 260f,
        scrubberOnLeft = true,
        detentHaptic = HapticFeedbackConstants.CONTEXT_CLICK,
        settleHaptic = HapticFeedbackConstants.VIRTUAL_KEY,
        motionTag = "ROTARY RUNE DIAL"
    )

    WheelPickerTheme.COSMIC_VOID -> WheelBehaviorProfile(
        itemHeight = 74.dp,
        velocityScale = 1.32f,
        decayFrictionMultiplier = 0.58f,
        snapDampingRatio = 0.62f,
        snapStiffness = 170f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.TEXT_HANDLE_MOVE,
        settleHaptic = null,
        motionTag = "2D STAR CHART"
    )

    WheelPickerTheme.BIOPUNK_ORGANIC -> WheelBehaviorProfile(
        itemHeight = 76.dp,
        velocityScale = 0.82f,
        decayFrictionMultiplier = 1.42f,
        snapDampingRatio = 0.44f,
        snapStiffness = 205f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.KEYBOARD_TAP,
        settleHaptic = HapticFeedbackConstants.CLOCK_TICK,
        motionTag = "CELLULAR BIO-HIVE"
    )

    WheelPickerTheme.STEAM_DIESEL -> WheelBehaviorProfile(
        itemHeight = 72.dp,
        velocityScale = 0.72f,
        decayFrictionMultiplier = 2.25f,
        snapDampingRatio = 0.78f,
        snapStiffness = 740f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.VIRTUAL_KEY,
        settleHaptic = HapticFeedbackConstants.CONTEXT_CLICK,
        motionTag = "HORIZONTAL BRASS AXLE"
    )
}

/**
 * Single shared native-refresh-rate clock & energy state owned once by [MinimalistWheelAppPicker].
 * Prevents duplicate `withFrameNanos` loops and eliminates double-stepping [WheelSparkEngine]
 * during mode crossfades. State fields are read strictly inside `Canvas` / `graphicsLayer` scopes
 * so 60–120fps motion triggers zero Compose recompositions.
 */
@Stable
class WheelModeClock {
    var shaderTime by mutableFloatStateOf(0f)
        private set
    var spinEnergy by mutableFloatStateOf(0f)
        private set
    var snapPulse by mutableFloatStateOf(0f)
        private set
    var scrollPhase by mutableFloatStateOf(0f)
        private set
    var particleTick by mutableLongStateOf(0L)
        private set

    fun stepFrame(
        dt: Float,
        frameNanos: Long,
        sparkEngine: WheelSparkEngine,
        theme: WheelPickerTheme
    ) {
        shaderTime += dt
        spinEnergy = (spinEnergy - dt * 2.0f).coerceAtLeast(0f)
        snapPulse = (snapPulse - dt * 2.7f).coerceAtLeast(0f)
        sparkEngine.step(dtSeconds = dt, spinEnergy = spinEnergy, theme = theme)
        particleTick = frameNanos
    }

    fun injectMotion(instantEnergy: Float, phaseDelta: Float = 0f) {
        val clamped = instantEnergy.coerceIn(0f, 1.6f)
        if (clamped > spinEnergy) {
            spinEnergy += (clamped - spinEnergy) * 0.5f
        }
        if (phaseDelta != 0f) {
            scrollPhase += phaseDelta
        }
    }

    fun triggerSnapPulse(amount: Float = 1f, energyBoost: Float = 0f) {
        snapPulse = maxOf(snapPulse, amount.coerceIn(0f, 1f))
        if (energyBoost > 0f) {
            spinEnergy = (spinEnergy + energyBoost).coerceAtMost(1.6f)
        }
    }
}

/**
 * Single shared A–Z section index builder used across Cyber Holo, Grimoire, Cosmic, and Steam-Deco.
 */
fun buildAlphabetIndex(apps: List<InstalledAppInfo>): List<Pair<Char, Int>> {
    val map = LinkedHashMap<Char, Int>()
    apps.forEachIndexed { index, app ->
        val key = firstAlphabetKey(app)
        if (key !in map) {
            map[key] = index
        }
    }
    return map.entries.map { it.key to it.value }
}

fun firstAlphabetKey(app: InstalledAppInfo?): Char {
    val ch = app?.displayLabel?.trim()?.firstOrNull()?.uppercaseChar()
    return if (ch != null && ch in 'A'..'Z') ch else '#'
}

/**
 * Per-theme weighted fling & snap physics for LazyColumn / LazyRow drum modes.
 */
@Composable
fun rememberThemeSnapFlingBehavior(
    listState: LazyListState,
    theme: WheelPickerTheme
): FlingBehavior {
    val profile = remember(theme) { theme.behaviorProfile() }
    val snapLayoutInfoProvider = remember(listState) {
        SnapLayoutInfoProvider(
            lazyListState = listState,
            snapPosition = SnapPosition.Center
        )
    }
    return remember(snapLayoutInfoProvider, profile) {
        val innerSnap = snapFlingBehavior(
            snapLayoutInfoProvider = snapLayoutInfoProvider,
            decayAnimationSpec = exponentialDecay(
                frictionMultiplier = profile.decayFrictionMultiplier
            ),
            snapAnimationSpec = spring(
                dampingRatio = profile.snapDampingRatio,
                stiffness = profile.snapStiffness
            )
        )
        WeightedVelocityFlingBehavior(
            delegate = innerSnap,
            velocityScale = profile.velocityScale
        )
    }
}

private class WeightedVelocityFlingBehavior(
    private val delegate: FlingBehavior,
    private val velocityScale: Float
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        return with(delegate) {
            performFling(initialVelocity * velocityScale)
        }
    }
}

/**
 * Pure 3D cylindrical glass wrap transform for Cyber Holo's vertical drum (draw-layer only).
 */
fun GraphicsLayerScope.applyCyberHoloCylinderTransform(normalized: Float) {
    val absDist = abs(normalized)
    transformOrigin = TransformOrigin(0.5f, 0.5f)
    cameraDistance = 12.5f * density
    rotationX = -normalized * 54f
    val scale = (1f - absDist * 0.25f).coerceIn(0.68f, 1.03f)
    scaleX = scale
    scaleY = scale
    val curvedPull = normalized - sin(normalized * 1.18f) / 1.18f
    translationY = -curvedPull * size.height * 0.9f
    alpha = (1f - absDist * 0.80f).coerceIn(0.16f, 1f)
}
