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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Defines distinct physical mechanics, motion geometry, scroll inertia, haptic signatures,
 * and ergonomic chrome placement so each All-Apps wheel variation feels like a completely
 * different physical instrument rather than a visual skin.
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
    // 1. Classic crisp vertical holographic 3D glass cylinder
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

    // 2. Heavy carved obsidian stone slabs — slower momentum, weighty clunk, left-hand rune rail
    WheelPickerTheme.GRIMOIRE_OCCULT -> WheelBehaviorProfile(
        itemHeight = 80.dp,
        velocityScale = 0.66f,
        decayFrictionMultiplier = 1.95f,
        snapDampingRatio = 0.92f,
        snapStiffness = 260f,
        scrubberOnLeft = true,
        detentHaptic = HapticFeedbackConstants.CONTEXT_CLICK,
        settleHaptic = HapticFeedbackConstants.VIRTUAL_KEY,
        motionTag = "STONE RELIC SLABS"
    )

    // 3. Sweeping planetary orbital arc — floaty zero-G glide & soft weightless settle
    WheelPickerTheme.COSMIC_VOID -> WheelBehaviorProfile(
        itemHeight = 74.dp,
        velocityScale = 1.32f,
        decayFrictionMultiplier = 0.58f,
        snapDampingRatio = 0.62f,
        snapStiffness = 170f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.TEXT_HANDLE_MOVE,
        settleHaptic = null,
        motionTag = "ZERO-G ORBITAL ARC"
    )

    // 4. Living undulating peristaltic spine — viscous drag & rubbery elastic bio-bounce
    WheelPickerTheme.BIOPUNK_ORGANIC -> WheelBehaviorProfile(
        itemHeight = 76.dp,
        velocityScale = 0.82f,
        decayFrictionMultiplier = 1.42f,
        snapDampingRatio = 0.44f,
        snapStiffness = 205f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.KEYBOARD_TAP,
        settleHaptic = HapticFeedbackConstants.CLOCK_TICK,
        motionTag = "LIVING BIO-SPINE"
    )

    // 5. Rigid octagonal brass tumbler — high-torque notched ratchet + heavy mechanical stop slam
    WheelPickerTheme.STEAM_DIESEL -> WheelBehaviorProfile(
        itemHeight = 72.dp,
        velocityScale = 0.72f,
        decayFrictionMultiplier = 2.25f,
        snapDampingRatio = 0.78f,
        snapStiffness = 740f,
        scrubberOnLeft = false,
        detentHaptic = HapticFeedbackConstants.VIRTUAL_KEY,
        settleHaptic = HapticFeedbackConstants.CONTEXT_CLICK,
        motionTag = "BRASS RATCHET DRUM"
    )
}

/**
 * Per-theme weighted fling & snap physics:
 * Scales initial fling velocity and applies each variation's custom friction decay & snap spring.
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
 * Pure render-node transform (runs exclusively inside Modifier.graphicsLayer — zero recompositions).
 * Gives each of the 5 variations an unmistakably different 3D spatial trajectory and physical feel.
 */
fun GraphicsLayerScope.applyTheme3DMotion(
    theme: WheelPickerTheme,
    normalized: Float,
    isCentered: Boolean,
    index: Int,
    timeSeconds: Float,
    snapPulse: Float,
    spinEnergy: Float,
    lastScrollDown: Boolean
) {
    val absDist = abs(normalized)
    transformOrigin = TransformOrigin(0.5f, 0.5f)
    rotationZ = 0f
    rotationY = 0f
    translationX = 0f

    when (theme) {
        WheelPickerTheme.HOLO_CYBER -> {
            // Classic sharp holographic glass cylinder wrap
            cameraDistance = 12.5f * density
            rotationX = -normalized * 54f
            val scale = (1f - absDist * 0.25f).coerceIn(0.68f, 1.03f)
            scaleX = scale
            scaleY = scale
            val curvedPull = normalized - sin(normalized * 1.18f) / 1.18f
            translationY = -curvedPull * size.height * 0.9f
            alpha = (1f - absDist * 0.80f).coerceIn(0.16f, 1f)
        }

        WheelPickerTheme.GRIMOIRE_OCCULT -> {
            // Heavy carved stone slabs tilting like ancient altar keystones with a stamp-lock drop
            cameraDistance = 11f * density
            rotationX = -normalized * 34f
            rotationY = normalized * 11f // subtle arcane keystone twist as slabs recede
            val focusPop = if (isCentered) 1.03f + snapPulse * 0.025f else (1f - absDist * 0.28f).coerceIn(0.70f, 0.98f)
            scaleX = focusPop
            scaleY = focusPop
            // Subtle heavy stone settle stamp when locking into the molten hearth
            val stampKick = if (isCentered) {
                (if (lastScrollDown) 1f else -1f) * snapPulse * 4.5f * density
            } else {
                0f
            }
            translationY = -normalized * absDist * size.height * 0.14f + stampKick
            alpha = (1f - absDist * 0.88f).coerceIn(0.12f, 1f)
        }

        WheelPickerTheme.COSMIC_VOID -> {
            // Sweeping planetary orbital gravity arc across X + Z depth with zero-G micro-float
            cameraDistance = 14f * density
            val arcPhase = (normalized * 1.15f).coerceIn(-1.45f, 1.45f)
            val orbitSweepX = (1f - cos(arcPhase)) * size.width * 0.30f
            val floatDriftY = if (isCentered) sin(timeSeconds * 2.1f + index * 0.7f) * 2.5f * density else 0f
            val floatDriftX = if (isCentered) cos(timeSeconds * 1.5f + index * 0.5f) * 2.0f * density else 0f

            translationX = orbitSweepX + floatDriftX
            translationY = floatDriftY
            rotationZ = normalized * 11.5f // orbital banking along the trajectory
            rotationY = -normalized * 20f // planetary perspective yaw
            rotationX = -normalized * 18f

            val depthScale = (1.06f - absDist * 0.42f).coerceIn(0.56f, 1.08f)
            scaleX = depthScale
            scaleY = depthScale
            alpha = (1f - absDist * 0.84f).coerceIn(0.14f, 1f)
        }

        WheelPickerTheme.BIOPUNK_ORGANIC -> {
            // Living undulating peristaltic S-wave spine with organic breathing & elastic squish
            cameraDistance = 13f * density
            val waveOffset = sin(normalized * 2.3f + timeSeconds * 1.35f) * 14f * density
            val breath = if (isCentered) {
                1f + sin(timeSeconds * 2.9f) * 0.024f
            } else {
                1f + sin(timeSeconds * 2.2f + index * 0.8f) * 0.010f
            }
            // Organic squish/stretch during snap pulse & fast scroll
            val squishX = if (isCentered) 1f + snapPulse * 0.045f else 1f
            val squishY = if (isCentered) 1f - snapPulse * 0.032f else 1f
            val baseScale = (1.03f - absDist * 0.24f).coerceIn(0.72f, 1.05f)

            translationX = waveOffset * (0.35f + absDist * 0.85f)
            translationY = sin(normalized * PI.toFloat()) * 4f * density * (1f + spinEnergy * 0.35f)
            rotationZ = sin(normalized * 1.9f) * 5.5f
            rotationX = -normalized * 26f
            scaleX = baseScale * breath * squishX
            scaleY = baseScale * breath * squishY
            alpha = (1f - absDist * 0.76f).coerceIn(0.20f, 1f)
        }

        WheelPickerTheme.STEAM_DIESEL -> {
            // Rigid faceted octagonal brass tumbler plates — crisp stepped angles + ratchet snap kick
            cameraDistance = 10.5f * density
            // Faceted mechanical angle (flat in center, sharp bevel roll-off at neighbors)
            rotationX = -normalized * 66f
            val plateScale = (1f - absDist * 0.18f).coerceIn(0.76f, 1.01f)
            scaleX = plateScale
            scaleY = (1f - absDist * 0.26f).coerceIn(0.68f, 1.01f)
            // Mechanical ratchet recoil clunk when snapping into a tooth
            val ratchetKick = if (isCentered) {
                sin(snapPulse * PI.toFloat()) * (if (lastScrollDown) 5.5f else -5.5f) * density
            } else {
                0f
            }
            val facetPull = normalized - sin(normalized * 1.32f) / 1.32f
            translationY = -facetPull * size.height * 1.05f + ratchetKick
            alpha = (1f - absDist * 0.82f).coerceIn(0.18f, 1f)
        }
    }
}
