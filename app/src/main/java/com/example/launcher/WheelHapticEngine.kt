package com.example.launcher

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.EnumMap
import kotlin.math.roundToInt

/**
 * Tactile interaction events emitted across all 5 All-Apps picker variations.
 */
enum class WheelHapticEvent {
    /** Crossing a single detent: glass drum row, rune slot, constellation star, bio-cell, or brass cylinder. */
    DETENT,
    /** Settling into focus lock after a fling, rotary coast, telescope capture, or ratchet stop. */
    SETTLE,
    /** Launching / invoking / warping / linking / engaging the focused app. */
    ACTIVATE,
    /** Tactile signature played when switching into a variation so each mode announces its physical material. */
    MODE_ENTER,
    /** Distinct rejection feedback when attempting to open a Detox-locked or Deep-Work-blocked app. */
    BLOCKED
}

/**
 * Portable haptic primitive token mapped to [VibrationEffect.Composition] primitives on Android 11+ / 12+.
 */
enum class HapticPrimitiveToken(val minApi: Int) {
    TICK(Build.VERSION_CODES.R),
    CLICK(Build.VERSION_CODES.R),
    QUICK_RISE(Build.VERSION_CODES.R),
    QUICK_FALL(Build.VERSION_CODES.R),
    SLOW_RISE(Build.VERSION_CODES.R),
    THUD(Build.VERSION_CODES.S),
    SPIN(Build.VERSION_CODES.S),
    LOW_TICK(Build.VERSION_CODES.S);

    @RequiresApi(Build.VERSION_CODES.R)
    fun toAndroidPrimitiveId(): Int = when (this) {
        TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
        CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
        QUICK_RISE -> VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        QUICK_FALL -> VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
        SLOW_RISE -> VibrationEffect.Composition.PRIMITIVE_SLOW_RISE
        THUD -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_THUD
        } else {
            VibrationEffect.Composition.PRIMITIVE_CLICK
        }
        SPIN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_SPIN
        } else {
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        }
        LOW_TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK
        } else {
            VibrationEffect.Composition.PRIMITIVE_TICK
        }
    }
}

/**
 * Single step inside a hardware-primitive haptic composition.
 */
data class PrimitivePulse(
    val token: HapticPrimitiveToken,
    val scale: Float,
    val delayMs: Int = 0
)

/**
 * Complete dual-layer haptic pattern specification:
 * - [primitives]: High-definition LRA primitive sequence (Android 11+/12+ when supported by hardware)
 * - [timingsMs] + [amplitudes]: Amplitude-modulated waveform fallback (Android 8+, and timing-only on API 24–25)
 * - [fallbackConstant]: Standard [HapticFeedbackConstants] fallback if vibrator hardware is unavailable
 */
data class WheelHapticPattern(
    val primitives: List<PrimitivePulse>,
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val fallbackConstant: Int
) {
    init {
        require(timingsMs.isNotEmpty() && timingsMs.size == amplitudes.size) {
            "Haptic timings and amplitudes must be non-empty and equal length"
        }
    }

    /** Total duration in milliseconds of the waveform envelope. */
    val totalDurationMs: Long
        get() = timingsMs.sum()

    /** Scales non-zero amplitudes by [intensity] while preserving silent pause slots (`0`). */
    fun scaledAmplitudes(intensity: Float): IntArray {
        val clamped = intensity.coerceIn(0.45f, 1.35f)
        return IntArray(amplitudes.size) { i ->
            val raw = amplitudes[i]
            if (raw <= 0) 0 else (raw * clamped).roundToInt().coerceIn(18, 255)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WheelHapticPattern) return false
        return primitives == other.primitives &&
            timingsMs.contentEquals(other.timingsMs) &&
            amplitudes.contentEquals(other.amplitudes) &&
            fallbackConstant == other.fallbackConstant
    }

    override fun hashCode(): Int {
        var result = primitives.hashCode()
        result = 31 * result + timingsMs.contentHashCode()
        result = 31 * result + amplitudes.contentHashCode()
        result = 31 * result + fallbackConstant
        return result
    }
}

/**
 * Full per-variation tactile personality profile.
 */
data class WheelHapticProfile(
    val signatureTag: String,
    val detentThrottleMs: Long,
    val detent: WheelHapticPattern,
    val settle: WheelHapticPattern,
    val activate: WheelHapticPattern,
    val modeEnter: WheelHapticPattern,
    val blocked: WheelHapticPattern
) {
    fun patternFor(event: WheelHapticEvent): WheelHapticPattern = when (event) {
        WheelHapticEvent.DETENT -> detent
        WheelHapticEvent.SETTLE -> settle
        WheelHapticEvent.ACTIVATE -> activate
        WheelHapticEvent.MODE_ENTER -> modeEnter
        WheelHapticEvent.BLOCKED -> blocked
    }
}

/**
 * Returns the bespoke tactile personality profile for each of the 5 All-Apps picker variations:
 * 1. CYBER HOLO      — Razor-sharp optical glass micro-ticks & high-voltage plasma lock
 * 2. GRIMOIRE        — Deep carved-stone rotary grind & heavy altar keystone seal
 * 3. COSMIC VOID     — Weightless zero-G harmonic shimmer & smooth orbital warp swell
 * 4. BIOPUNK         — Living organic lub-dub heartbeat & viscous elastic membrane pulse
 * 5. STEAM-DECO      — Heavy cast-iron gear ratchet clunk, recoil tick & boiler ignition slam
 */
fun WheelPickerTheme.hapticProfile(): WheelHapticProfile = when (this) {
    WheelPickerTheme.HOLO_CYBER -> WheelHapticProfile(
        signatureTag = "OPTICAL_GLASS_MICRO_TICK",
        detentThrottleMs = 16L,
        detent = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.65f)
            ),
            timingsMs = longArrayOf(0L, 7L),
            amplitudes = intArrayOf(0, 148),
            fallbackConstant = HapticFeedbackConstants.CLOCK_TICK
        ),
        settle = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.62f),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.88f, delayMs = 18)
            ),
            timingsMs = longArrayOf(0L, 6L, 18L, 10L),
            amplitudes = intArrayOf(0, 128, 0, 212),
            fallbackConstant = HapticFeedbackConstants.CONTEXT_CLICK
        ),
        activate = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.72f),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 1.0f, delayMs = 10)
            ),
            timingsMs = longArrayOf(0L, 10L, 10L, 16L),
            amplitudes = intArrayOf(0, 165, 0, 245),
            fallbackConstant = HapticFeedbackConstants.VIRTUAL_KEY
        ),
        modeEnter = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.42f),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.68f, delayMs = 14),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.90f, delayMs = 14)
            ),
            timingsMs = longArrayOf(0L, 6L, 14L, 7L, 14L, 10L),
            amplitudes = intArrayOf(0, 95, 0, 155, 0, 225),
            fallbackConstant = HapticFeedbackConstants.CLOCK_TICK
        ),
        blocked = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.85f),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.90f, delayMs = 24),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.85f, delayMs = 24)
            ),
            timingsMs = longArrayOf(0L, 10L, 22L, 8L, 22L, 12L),
            amplitudes = intArrayOf(0, 220, 0, 200, 0, 225),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        )
    )

    WheelPickerTheme.GRIMOIRE_OCCULT -> WheelHapticProfile(
        signatureTag = "CARVED_STONE_ALTAR_SEAL",
        detentThrottleMs = 28L,
        detent = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.78f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.48f, delayMs = 16)
            ),
            timingsMs = longArrayOf(0L, 18L, 12L, 11L),
            amplitudes = intArrayOf(0, 188, 0, 112),
            fallbackConstant = HapticFeedbackConstants.CONTEXT_CLICK
        ),
        settle = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.96f),
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.62f, delayMs = 26)
            ),
            timingsMs = longArrayOf(0L, 28L, 22L, 14L),
            amplitudes = intArrayOf(0, 236, 0, 128),
            fallbackConstant = HapticFeedbackConstants.VIRTUAL_KEY
        ),
        activate = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.SLOW_RISE, scale = 0.85f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 1.0f, delayMs = 18),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.56f, delayMs = 34)
            ),
            timingsMs = longArrayOf(0L, 32L, 18L, 30L, 32L, 16L),
            amplitudes = intArrayOf(0, 148, 0, 250, 0, 132),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        ),
        modeEnter = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.SLOW_RISE, scale = 0.76f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.92f, delayMs = 20)
            ),
            timingsMs = longArrayOf(0L, 34L, 18L, 26L),
            amplitudes = intArrayOf(0, 132, 0, 224),
            fallbackConstant = HapticFeedbackConstants.CONTEXT_CLICK
        ),
        blocked = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 1.0f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.92f, delayMs = 46)
            ),
            timingsMs = longArrayOf(0L, 34L, 42L, 32L),
            amplitudes = intArrayOf(0, 245, 0, 225),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        )
    )

    WheelPickerTheme.COSMIC_VOID -> WheelHapticProfile(
        signatureTag = "ZERO_G_HARMONIC_SHIMMER",
        detentThrottleMs = 22L,
        detent = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.36f),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.22f, delayMs = 22)
            ),
            timingsMs = longArrayOf(0L, 8L, 22L, 6L),
            amplitudes = intArrayOf(0, 78, 0, 48),
            fallbackConstant = HapticFeedbackConstants.TEXT_HANDLE_MOVE
        ),
        settle = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.54f),
                PrimitivePulse(HapticPrimitiveToken.QUICK_FALL, scale = 0.42f, delayMs = 24)
            ),
            timingsMs = longArrayOf(0L, 14L, 10L, 18L, 14L, 10L),
            amplitudes = intArrayOf(0, 66, 0, 126, 0, 58),
            fallbackConstant = HapticFeedbackConstants.TEXT_HANDLE_MOVE
        ),
        activate = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.SLOW_RISE, scale = 0.84f),
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.95f, delayMs = 8),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.85f, delayMs = 16)
            ),
            timingsMs = longArrayOf(0L, 22L, 8L, 26L, 12L, 16L),
            amplitudes = intArrayOf(0, 82, 0, 178, 0, 236),
            fallbackConstant = HapticFeedbackConstants.CONTEXT_CLICK
        ),
        modeEnter = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.50f),
                PrimitivePulse(HapticPrimitiveToken.QUICK_FALL, scale = 0.44f, delayMs = 26)
            ),
            timingsMs = longArrayOf(0L, 16L, 18L, 20L, 16L, 10L),
            amplitudes = intArrayOf(0, 64, 0, 124, 0, 54),
            fallbackConstant = HapticFeedbackConstants.TEXT_HANDLE_MOVE
        ),
        blocked = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.QUICK_FALL, scale = 0.78f),
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.65f, delayMs = 34)
            ),
            timingsMs = longArrayOf(0L, 20L, 30L, 16L),
            amplitudes = intArrayOf(0, 168, 0, 118),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        )
    )

    WheelPickerTheme.BIOPUNK_ORGANIC -> WheelHapticProfile(
        signatureTag = "ORGANIC_LUB_DUB_HEARTBEAT",
        detentThrottleMs = 36L,
        detent = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.56f),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.80f, delayMs = 44)
            ),
            timingsMs = longArrayOf(0L, 14L, 44L, 18L),
            amplitudes = intArrayOf(0, 116, 0, 178),
            fallbackConstant = HapticFeedbackConstants.KEYBOARD_TAP
        ),
        settle = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.62f),
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.52f, delayMs = 38),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.34f, delayMs = 28)
            ),
            timingsMs = longArrayOf(0L, 18L, 36L, 14L, 26L, 9L),
            amplitudes = intArrayOf(0, 142, 0, 106, 0, 64),
            fallbackConstant = HapticFeedbackConstants.CLOCK_TICK
        ),
        activate = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.82f),
                PrimitivePulse(HapticPrimitiveToken.QUICK_RISE, scale = 0.96f, delayMs = 42),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.76f, delayMs = 30)
            ),
            timingsMs = longArrayOf(0L, 22L, 42L, 28L, 28L, 14L),
            amplitudes = intArrayOf(0, 178, 0, 236, 0, 132),
            fallbackConstant = HapticFeedbackConstants.VIRTUAL_KEY
        ),
        modeEnter = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.66f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.86f, delayMs = 58)
            ),
            timingsMs = longArrayOf(0L, 18L, 56L, 26L),
            amplitudes = intArrayOf(0, 132, 0, 208),
            fallbackConstant = HapticFeedbackConstants.KEYBOARD_TAP
        ),
        blocked = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.84f),
                PrimitivePulse(HapticPrimitiveToken.QUICK_FALL, scale = 0.74f, delayMs = 32),
                PrimitivePulse(HapticPrimitiveToken.LOW_TICK, scale = 0.58f, delayMs = 30)
            ),
            timingsMs = longArrayOf(0L, 20L, 32L, 18L, 28L, 14L),
            amplitudes = intArrayOf(0, 210, 0, 168, 0, 118),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        )
    )

    WheelPickerTheme.STEAM_DIESEL -> WheelHapticProfile(
        signatureTag = "BRASS_RATCHET_BOILER_CLUNK",
        detentThrottleMs = 30L,
        detent = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.96f),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.68f, delayMs = 16)
            ),
            timingsMs = longArrayOf(0L, 14L, 14L, 16L),
            amplitudes = intArrayOf(0, 236, 0, 168),
            fallbackConstant = HapticFeedbackConstants.VIRTUAL_KEY
        ),
        settle = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 1.0f),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.82f, delayMs = 22),
                PrimitivePulse(HapticPrimitiveToken.TICK, scale = 0.48f, delayMs = 18)
            ),
            timingsMs = longArrayOf(0L, 24L, 20L, 12L, 16L, 8L),
            amplitudes = intArrayOf(0, 250, 0, 198, 0, 112),
            fallbackConstant = HapticFeedbackConstants.CONTEXT_CLICK
        ),
        activate = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 1.0f),
                PrimitivePulse(HapticPrimitiveToken.SPIN, scale = 0.88f, delayMs = 16),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 1.0f, delayMs = 14)
            ),
            timingsMs = longArrayOf(0L, 14L, 14L, 34L, 14L, 28L),
            amplitudes = intArrayOf(0, 246, 0, 184, 0, 255),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        ),
        modeEnter = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.72f),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 0.86f, delayMs = 24),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 1.0f, delayMs = 24)
            ),
            timingsMs = longArrayOf(0L, 12L, 22L, 14L, 22L, 26L),
            amplitudes = intArrayOf(0, 178, 0, 218, 0, 250),
            fallbackConstant = HapticFeedbackConstants.VIRTUAL_KEY
        ),
        blocked = WheelHapticPattern(
            primitives = listOf(
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 1.0f),
                PrimitivePulse(HapticPrimitiveToken.CLICK, scale = 1.0f, delayMs = 22),
                PrimitivePulse(HapticPrimitiveToken.THUD, scale = 0.96f, delayMs = 22)
            ),
            timingsMs = longArrayOf(0L, 14L, 20L, 14L, 20L, 26L),
            amplitudes = intArrayOf(0, 242, 0, 242, 0, 250),
            fallbackConstant = HapticFeedbackConstants.LONG_PRESS
        )
    )
}

/**
 * Hardware-adaptive haptic synthesizer for the 5 All-Apps picker modes:
 * 1. Uses [VibrationEffect.Composition] HD primitives on Android 11+/12+ when the device's actuator
 *    supports all primitives in the pattern (cached once per engine instance).
 * 2. Falls back to amplitude-modulated [VibrationEffect.createWaveform] on API 26+ (or timing-only
 *    waveforms when amplitude control is absent / API 24–25).
 * 3. Respects system Touch Feedback preferences via [VibrationAttributes.USAGE_TOUCH] on Android 13+.
 * 4. Throttles rapid detents per theme so fast flings stay crisp instead of muddying the motor.
 */
@Stable
class WheelHapticEngine(context: Context) {

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)
    private val hasHardwareVibrator: Boolean = runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
    private val hasAmplitudeControl: Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasHardwareVibrator) {
        runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
    } else {
        false
    }

    private val supportedPrimitives: Map<HapticPrimitiveToken, Boolean> = buildPrimitiveSupportMap()
    private val touchAttributes: VibrationAttributes? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_TOUCH)
            .build()
    } else {
        null
    }

    private var lastDetentElapsedMs: Long = 0L

    fun play(
        theme: WheelPickerTheme,
        event: WheelHapticEvent,
        view: View? = null,
        intensity: Float = 1f
    ) {
        val profile = theme.hapticProfile()
        if (event == WheelHapticEvent.DETENT) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastDetentElapsedMs < profile.detentThrottleMs) return
            lastDetentElapsedMs = now
        }

        val pattern = profile.patternFor(event)
        val vib = vibrator
        if (vib == null || !hasHardwareVibrator) {
            view?.performHapticFeedback(pattern.fallbackConstant)
            return
        }

        val dispatched = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = buildVibrationEffect(pattern, intensity)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touchAttributes != null) {
                    vib.vibrate(effect, touchAttributes)
                } else {
                    vib.vibrate(effect)
                }
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern.timingsMs, -1)
            }
            true
        }.getOrDefault(false)

        if (!dispatched) {
            view?.performHapticFeedback(pattern.fallbackConstant)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildVibrationEffect(
        pattern: WheelHapticPattern,
        intensity: Float
    ): VibrationEffect {
        val clampedIntensity = intensity.coerceIn(0.45f, 1.35f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && canPlayPrimitives(pattern.primitives)) {
            val composition = VibrationEffect.startComposition()
            pattern.primitives.forEach { pulse ->
                val scaled = (pulse.scale * clampedIntensity).coerceIn(0.12f, 1.0f)
                composition.addPrimitive(pulse.token.toAndroidPrimitiveId(), scaled, pulse.delayMs)
            }
            return composition.compose()
        }
        return if (hasAmplitudeControl) {
            VibrationEffect.createWaveform(pattern.timingsMs, pattern.scaledAmplitudes(clampedIntensity), -1)
        } else {
            VibrationEffect.createWaveform(pattern.timingsMs, -1)
        }
    }

    private fun canPlayPrimitives(pulses: List<PrimitivePulse>): Boolean {
        if (pulses.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return pulses.all { pulse ->
            Build.VERSION.SDK_INT >= pulse.token.minApi && supportedPrimitives[pulse.token] == true
        }
    }

    private fun buildPrimitiveSupportMap(): Map<HapticPrimitiveToken, Boolean> {
        val map = EnumMap<HapticPrimitiveToken, Boolean>(HapticPrimitiveToken::class.java)
        val vib = vibrator
        if (vib == null || !hasHardwareVibrator || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            HapticPrimitiveToken.entries.forEach { map[it] = false }
            return map
        }
        HapticPrimitiveToken.entries.forEach { token ->
            val supported = if (Build.VERSION.SDK_INT >= token.minApi) {
                runCatching { vib.areAllPrimitivesSupported(token.toAndroidPrimitiveId()) }.getOrDefault(false)
            } else {
                false
            }
            map[token] = supported
        }
        return map
    }

    companion object {
        private fun resolveVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }
    }
}

@Composable
fun rememberWheelHapticEngine(): WheelHapticEngine {
    val context = LocalContext.current
    return remember(context) { WheelHapticEngine(context) }
}
