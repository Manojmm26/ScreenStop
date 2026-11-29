package com.example.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class PooledSpark {
    var active: Boolean = false
    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 1f
    var sizePx: Float = 2f
    var color: Color = Color.White
    var isStreak: Boolean = true
    var isSoftPuff: Boolean = false
}

private class AmbientMote(
    var xNorm: Float,
    var yNorm: Float,
    var vxNorm: Float,
    var vyNorm: Float,
    var phase: Float,
    var radiusPx: Float,
    var usePrimary: Boolean
)

/**
 * Zero-GC pre-allocated particle physics engine supporting 5 distinct visual profiles:
 * - HOLO_CYBER: electric plasma sparks & neon dust
 * - GRIMOIRE_OCCULT: rising molten fire embers & swirling ash cinders
 * - COSMIC_VOID: zero-G stardust & shooting comet streaks
 * - BIOPUNK_ORGANIC: buoyant acid-lime bioluminescent spores & mutagen bubbles
 * - STEAM_DIESEL: heavy grinding forge sparks + rising pressurized steam puffs
 */
class WheelSparkEngine {

    private val pool = Array(MAX_SPARKS) { PooledSpark() }
    private var nextCursor = 0
    private var activeCount = 0

    private val motes = Array(AMBIENT_MOTE_COUNT) {
        AmbientMote(
            xNorm = Random.nextFloat(),
            yNorm = Random.nextFloat(),
            vxNorm = (Random.nextFloat() - 0.5f) * 0.025f,
            vyNorm = -(0.015f + Random.nextFloat() * 0.032f),
            phase = Random.nextFloat() * (2f * PI.toFloat()),
            radiusPx = 1.4f + Random.nextFloat() * 2.3f,
            usePrimary = Random.nextFloat() > 0.30f
        )
    }

    val hasActiveSparks: Boolean
        get() = activeCount > 0

    private fun acquireSpark(): PooledSpark {
        val slot = pool[nextCursor]
        nextCursor = (nextCursor + 1) % MAX_SPARKS
        if (!slot.active) {
            slot.active = true
            activeCount++
        }
        return slot
    }

    fun emitThemeSwitchBurst(
        viewportWidth: Float,
        viewportHeight: Float,
        theme: WheelPickerTheme
    ) {
        if (viewportWidth <= 1f || viewportHeight <= 1f) return
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f
        repeat(24) { i ->
            val angle = (i.toFloat() / 24f) * (2f * PI.toFloat()) + Random.nextFloat() * 0.25f
            val speed = 150f + Random.nextFloat() * 340f
            val s = acquireSpark()
            s.x = cx + cos(angle) * (viewportWidth * 0.18f)
            s.y = cy + sin(angle) * 24f
            s.vx = cos(angle) * speed
            s.vy = sin(angle) * speed * 0.7f
            s.maxLife = 0.34f + Random.nextFloat() * 0.35f
            s.life = s.maxLife
            s.sizePx = 2.0f + Random.nextFloat() * 2.8f
            s.color = if (i % 2 == 0) theme.primaryAccent else theme.secondaryAccent
            s.isStreak = theme != WheelPickerTheme.BIOPUNK_ORGANIC
            s.isSoftPuff = false
        }
    }

    fun emitDetentSparks(
        viewportWidth: Float,
        viewportHeight: Float,
        spinIntensity: Float,
        scrollingDown: Boolean,
        accentColor: Color,
        theme: WheelPickerTheme = WheelPickerTheme.HOLO_CYBER
    ) {
        if (viewportWidth <= 1f || viewportHeight <= 1f) return
        val clampedIntensity = spinIntensity.coerceIn(0.35f, 1.8f)
        val count = (6 + (clampedIntensity * 10f).toInt()).coerceAtMost(20)
        val centerY = viewportHeight * 0.5f
        val leftX = viewportWidth * 0.09f
        val rightX = viewportWidth * 0.91f
        val dirSign = if (scrollingDown) -1f else 1f

        repeat(count) { i ->
            val s = acquireSpark()
            val fromLeft = i % 2 == 0
            val outwardDir = if (fromLeft) -1f else 1f
            s.x = if (fromLeft) leftX else rightX
            s.y = centerY + (Random.nextFloat() - 0.5f) * (viewportHeight * 0.13f)

            val sprayAngle = (Random.nextFloat() - 0.5f) * 1.15f
            val speed = (170f + Random.nextFloat() * 420f) * (0.65f + clampedIntensity * 0.62f)

            when (theme) {
                WheelPickerTheme.GRIMOIRE_OCCULT -> {
                    // Swirling upward molten fire embers
                    s.vx = outwardDir * (45f + Random.nextFloat() * 190f) + (Random.nextFloat() - 0.5f) * 90f
                    s.vy = -(120f + Random.nextFloat() * 260f) + dirSign * 90f
                    s.maxLife = 0.42f + Random.nextFloat() * 0.50f
                    s.sizePx = 2.2f + Random.nextFloat() * 3.2f
                    s.color = if (Random.nextFloat() < 0.45f) theme.secondaryAccent else theme.primaryAccent
                    s.isStreak = true
                    s.isSoftPuff = false
                }

                WheelPickerTheme.COSMIC_VOID -> {
                    // Crisp horizontal/diagonal zero-gravity comet streaks
                    s.vx = outwardDir * (220f + Random.nextFloat() * 380f)
                    s.vy = dirSign * (80f + Random.nextFloat() * 210f)
                    s.maxLife = 0.30f + Random.nextFloat() * 0.36f
                    s.sizePx = 1.7f + Random.nextFloat() * 2.4f
                    s.color = if (Random.nextFloat() < 0.45f) theme.secondaryAccent else theme.primaryAccent
                    s.isStreak = true
                    s.isSoftPuff = false
                }

                WheelPickerTheme.BIOPUNK_ORGANIC -> {
                    // Buoyant glowing bio-spores & droplets
                    s.vx = outwardDir * (50f + Random.nextFloat() * 165f)
                    s.vy = dirSign * (75f + Random.nextFloat() * 185f) - 45f
                    s.maxLife = 0.48f + Random.nextFloat() * 0.52f
                    s.sizePx = 2.6f + Random.nextFloat() * 3.8f
                    s.color = when {
                        Random.nextFloat() < 0.30f -> theme.tertiaryAccent
                        Random.nextFloat() < 0.65f -> theme.primaryAccent
                        else -> theme.secondaryAccent
                    }
                    s.isStreak = false
                    s.isSoftPuff = false
                }

                WheelPickerTheme.STEAM_DIESEL -> {
                    // 75% hot grinding forge sparks, 25% pressurized steam puffs
                    val steam = Random.nextFloat() < 0.25f
                    s.isSoftPuff = steam
                    if (steam) {
                        s.vx = outwardDir * (40f + Random.nextFloat() * 100f)
                        s.vy = -(70f + Random.nextFloat() * 120f)
                        s.maxLife = 0.48f + Random.nextFloat() * 0.42f
                        s.sizePx = 6.5f + Random.nextFloat() * 7.5f
                        s.color = Color(0xFFD8C9B8)
                        s.isStreak = false
                    } else {
                        s.vx = outwardDir * (120f + Random.nextFloat() * 320f) * cos(sprayAngle)
                        s.vy = dirSign * (150f + Random.nextFloat() * 320f) - 80f
                        s.maxLife = 0.30f + Random.nextFloat() * 0.38f
                        s.sizePx = 2.0f + Random.nextFloat() * 2.8f
                        s.color = if (Random.nextFloat() < 0.45f) theme.tertiaryAccent else theme.primaryAccent
                        s.isStreak = true
                    }
                }

                WheelPickerTheme.HOLO_CYBER -> {
                    s.vx = outwardDir * (0.35f + Random.nextFloat() * 0.85f) * speed * cos(sprayAngle)
                    s.vy = dirSign * (0.45f + Random.nextFloat() * 0.9f) * speed + sin(sprayAngle) * speed * 0.4f
                    s.maxLife = 0.28f + Random.nextFloat() * 0.42f
                    s.sizePx = 2.0f + Random.nextFloat() * 3.0f
                    s.color = when {
                        Random.nextFloat() < 0.28f -> HoloWheelPalette.Amber
                        Random.nextFloat() < 0.55f -> accentColor
                        else -> HoloWheelPalette.Cyan
                    }
                    s.isStreak = true
                    s.isSoftPuff = false
                }
            }
            s.life = s.maxLife
        }
    }

    fun emitSpinShearSparks(
        viewportWidth: Float,
        viewportHeight: Float,
        velocityPxPerSec: Float,
        accentColor: Color,
        theme: WheelPickerTheme = WheelPickerTheme.HOLO_CYBER
    ) {
        if (viewportWidth <= 1f || viewportHeight <= 1f) return
        val speedNorm = (abs(velocityPxPerSec) / 2200f).coerceIn(0f, 1.5f)
        if (speedNorm < 0.16f) return

        val count = (1 + (speedNorm * 3.5f).toInt()).coerceAtMost(5)
        val dirSign = if (velocityPxPerSec > 0f) -1f else 1f
        val leftX = viewportWidth * 0.07f
        val rightX = viewportWidth * 0.93f

        repeat(count) {
            val s = acquireSpark()
            val fromLeft = Random.nextBoolean()
            val outward = if (fromLeft) -1f else 1f
            s.x = if (fromLeft) leftX else rightX
            s.y = viewportHeight * (0.26f + Random.nextFloat() * 0.48f)
            s.vx = outward * (65f + Random.nextFloat() * 195f) * speedNorm
            s.vy = dirSign * (210f + Random.nextFloat() * 440f) * speedNorm
            s.maxLife = 0.22f + Random.nextFloat() * 0.28f
            s.life = s.maxLife
            s.sizePx = if (theme == WheelPickerTheme.BIOPUNK_ORGANIC) {
                2.5f + Random.nextFloat() * 2.8f
            } else {
                1.8f + Random.nextFloat() * 2.2f
            }
            s.color = if (Random.nextFloat() > 0.4f) accentColor else theme.primaryAccent
            s.isStreak = theme != WheelPickerTheme.BIOPUNK_ORGANIC
            s.isSoftPuff = false
        }
    }

    fun emitSnapFlare(
        viewportWidth: Float,
        viewportHeight: Float,
        accentColor: Color,
        theme: WheelPickerTheme = WheelPickerTheme.HOLO_CYBER
    ) {
        if (viewportWidth <= 1f || viewportHeight <= 1f) return
        val centerY = viewportHeight * 0.5f
        repeat(8) {
            val s = acquireSpark()
            s.x = viewportWidth * (0.14f + Random.nextFloat() * 0.72f)
            s.y = centerY + (if (Random.nextBoolean()) -1f else 1f) * 28f
            s.vx = (Random.nextFloat() - 0.5f) * 130f
            s.vy = (Random.nextFloat() - 0.5f) * 145f - 40f
            s.maxLife = 0.26f + Random.nextFloat() * 0.30f
            s.life = s.maxLife
            s.sizePx = if (theme == WheelPickerTheme.BIOPUNK_ORGANIC) 2.5f + Random.nextFloat() * 2.2f else 1.6f + Random.nextFloat() * 2.0f
            s.color = accentColor
            s.isStreak = false
            s.isSoftPuff = theme == WheelPickerTheme.STEAM_DIESEL && Random.nextFloat() < 0.35f
            if (s.isSoftPuff) {
                s.sizePx = 6f + Random.nextFloat() * 5f
                s.color = Color(0xFFD8C9B8)
            }
        }
    }

    fun step(
        dtSeconds: Float,
        spinEnergy: Float,
        theme: WheelPickerTheme = WheelPickerTheme.HOLO_CYBER
    ) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val gravity = when (theme) {
            WheelPickerTheme.GRIMOIRE_OCCULT -> -180f // Thermal updraft for fire embers
            WheelPickerTheme.COSMIC_VOID -> 0f // Zero gravity in deep space
            WheelPickerTheme.BIOPUNK_ORGANIC -> -55f // Buoyant bio-spores
            WheelPickerTheme.STEAM_DIESEL -> 580f // Heavy forge sparks
            WheelPickerTheme.HOLO_CYBER -> 420f
        }
        val dragRate = when (theme) {
            WheelPickerTheme.COSMIC_VOID -> 1.4f
            WheelPickerTheme.BIOPUNK_ORGANIC -> 2.8f
            else -> 2.3f
        }
        val drag = (1f - dragRate * dt).coerceAtLeast(0.7f)

        var alive = 0
        for (i in 0 until MAX_SPARKS) {
            val s = pool[i]
            if (!s.active) continue
            s.life -= dt
            if (s.life <= 0f) {
                s.active = false
                continue
            }
            alive++
            s.vx *= drag
            if (s.isSoftPuff) {
                // Pressurized steam expands & rises gently
                s.vy = s.vy * drag - 95f * dt
                s.sizePx += 14f * dt
            } else {
                s.vy = s.vy * drag + gravity * dt
                if (theme == WheelPickerTheme.GRIMOIRE_OCCULT || theme == WheelPickerTheme.BIOPUNK_ORGANIC) {
                    s.vx += sin(s.life * 16f + i) * 65f * dt
                }
            }
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        activeCount = alive

        val moteSpeedBoost = 1f + spinEnergy * 2.6f
        val moteDirY = when (theme) {
            WheelPickerTheme.GRIMOIRE_OCCULT -> 1.45f
            WheelPickerTheme.BIOPUNK_ORGANIC -> 0.85f
            WheelPickerTheme.COSMIC_VOID -> 0.45f
            else -> 1f
        }
        for (m in motes) {
            m.xNorm += m.vxNorm * dt * moteSpeedBoost
            m.yNorm += m.vyNorm * dt * moteSpeedBoost * moteDirY
            m.phase += dt * 3.0f
            if (m.yNorm < -0.05f) {
                m.yNorm = 1.05f
                m.xNorm = Random.nextFloat()
            }
            if (m.xNorm < -0.05f) m.xNorm = 1.05f
            if (m.xNorm > 1.05f) m.xNorm = -0.05f
        }
    }

    fun draw(
        scope: DrawScope,
        accentColor: Color,
        spinEnergy: Float,
        theme: WheelPickerTheme = WheelPickerTheme.HOLO_CYBER
    ) {
        val w = scope.size.width
        val h = scope.size.height

        // 1. Ambient theme motes (holo dust, floating embers, twinkling stars, bio-spores, copper motes)
        for (m in motes) {
            val x = m.xNorm * w
            val y = m.yNorm * h
            val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(m.phase))
            val alpha = (0.18f + spinEnergy * 0.18f).coerceAtMost(0.55f) * twinkle
            val color = if (m.usePrimary) theme.primaryAccent else accentColor

            scope.drawCircle(
                color = color.copy(alpha = alpha * 0.46f),
                radius = m.radiusPx * if (theme == WheelPickerTheme.BIOPUNK_ORGANIC) 2.8f else 2.2f,
                center = Offset(x, y),
                blendMode = BlendMode.Plus
            )
            scope.drawCircle(
                color = Color.White.copy(alpha = alpha * if (theme == WheelPickerTheme.BIOPUNK_ORGANIC) 0.7f else 1f),
                radius = m.radiusPx * 0.72f,
                center = Offset(x, y),
                blendMode = BlendMode.Plus
            )
        }

        // 2. Active pooled spin sparks / embers / comets / spores / steam puffs
        if (activeCount == 0) return
        for (i in 0 until MAX_SPARKS) {
            val s = pool[i]
            if (!s.active) continue
            val t = (s.life / s.maxLife).coerceIn(0f, 1f)
            val head = Offset(s.x, s.y)

            if (s.isSoftPuff) {
                // Soft translucent rising steam puff (Steam-Deco)
                scope.drawCircle(
                    color = s.color.copy(alpha = t * 0.20f),
                    radius = s.sizePx,
                    center = head
                )
                continue
            }

            if (s.isStreak) {
                val tailFactor = if (theme == WheelPickerTheme.COSMIC_VOID) 0.052f else 0.036f
                val tailStart = Offset(s.x - s.vx * tailFactor, s.y - s.vy * tailFactor)

                scope.drawLine(
                    color = s.color.copy(alpha = t * 0.46f),
                    start = tailStart,
                    end = head,
                    strokeWidth = s.sizePx * 2.6f,
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Plus
                )
                val hotColor = lerp(s.color, HoloWheelPalette.SparkHotCore, (t * 0.72f).coerceIn(0f, 0.85f))
                scope.drawLine(
                    color = hotColor.copy(alpha = t * 0.92f),
                    start = tailStart,
                    end = head,
                    strokeWidth = s.sizePx * 1.05f,
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Plus
                )
                scope.drawCircle(
                    color = Color.White.copy(alpha = t),
                    radius = s.sizePx * 0.72f,
                    center = head,
                    blendMode = BlendMode.Plus
                )
            } else {
                // Glowing bioluminescent orb / snap spore / star glint
                scope.drawCircle(
                    color = s.color.copy(alpha = t * 0.42f),
                    radius = s.sizePx * 2.3f,
                    center = head,
                    blendMode = BlendMode.Plus
                )
                scope.drawCircle(
                    color = lerp(s.color, Color.White, t * 0.6f).copy(alpha = t * 0.92f),
                    radius = s.sizePx * 0.95f,
                    center = head,
                    blendMode = BlendMode.Plus
                )
            }
        }
    }

    companion object {
        private const val MAX_SPARKS = 110
        private const val AMBIENT_MOTE_COUNT = 22
    }
}
