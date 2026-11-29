package com.example.launcher

import android.graphics.RuntimeShader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AlabasterInk
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object DeepWorkSciFiPalette {
    val EmeraldCore = Color(0xFF00FFAA)
    val CyanEdge = Color(0xFF00D4FF)
    val DeepVoidTeal = Color(0xFF04221E)
    val PlasmaWhite = Color(0xFFE6FFF7)
}

/**
 * High-performance branchless AGSL GPU shader (Android 13+ / API 33+) for the Home Screen
 * Deep Work containment field:
 * - Procedural hexagonal sci-fi energy lattice (pure math, zero texture lookups)
 * - Expanding plasma shockwave ring on engagement that illuminates the hex lattice as it sweeps
 * - Breathing bioluminescent emerald-cyan perimeter forcefield keeping the OLED center dark & legible
 * - Subtle holographic CRT micro-scanlines & vertical containment sweep
 */
private const val DEEP_WORK_FIELD_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uActive;
uniform float uWave;

float hexEdge(float2 p) {
    float2 r = float2(1.0, 1.7320508);
    float2 h = r * 0.5;
    float2 a = mod(p, r) - h;
    float2 b = mod(p - h, r) - h;
    float2 gv = dot(a, a) < dot(b, b) ? a : b;
    float edgeDist = max(abs(gv.x), dot(abs(gv), normalize(r)));
    return smoothstep(0.455, 0.50, edgeDist);
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;

    // Aspect-corrected distance from the Deep Work launch bar origin (bottom-center)
    float2 origin = float2(0.5, 0.80);
    float2 delta = float2((uv.x - origin.x) * aspect, uv.y - origin.y);
    float dist = length(delta);

    // Expanding engagement shockwave ring (sweeps from 0 -> ~1.35 screen radius)
    float waveRadius = uWave * 1.45;
    float waveFade = sin(clamp(uWave, 0.0, 1.0) * 3.14159);
    float primaryRing = exp(-pow((dist - waveRadius) / 0.045, 2.0)) * waveFade;
    float trailRing = exp(-pow((dist - (waveRadius - 0.09)) / 0.085, 2.0)) * waveFade;
    float behindWave = 1.0 - smoothstep(waveRadius - 0.14, waveRadius + 0.03, dist);

    // Blend visibility cleanly: sweeps in behind shockwave during engage, uniform during steady state
    float fieldMask = mix(uActive, uActive * behindWave, waveFade * 0.85);

    // Perimeter containment field (dark OLED center for razor-sharp app legibility)
    float2 edgeVec = abs(uv - 0.5) * 2.0;
    float boxEdge = max(edgeVec.x, edgeVec.y);
    float perimeterGlow = pow(clamp(boxEdge, 0.0, 1.0), 3.6);
    float outerBorder = smoothstep(0.92, 1.0, boxEdge);

    // Slow, hypnotic living breath
    float breath = 0.82 + 0.18 * sin(uTime * 1.65 - dist * 2.2);

    // Procedural sci-fi hexagonal lattice (brightens dramatically inside the engagement shockwave)
    float2 hexUv = float2(uv.x * aspect, uv.y) * 9.5;
    float hexLine = hexEdge(hexUv);
    float hexSteady = hexLine * (0.045 + 0.18 * perimeterGlow) * fieldMask * breath;
    float hexFlash = hexLine * (primaryRing * 0.78 + trailRing * 0.34);

    // Subtle slow downward holographic telemetry scan beam
    float scanY = fract(uTime * 0.11);
    float scanBeam = exp(-pow((uv.y - scanY) / 0.035, 2.0)) * 0.09 * fieldMask * (0.35 + 0.65 * perimeterGlow);

    // Ultra-fine scanlines along perimeter
    float microScan = 0.92 + 0.08 * sin(fragCoord.y * 1.8 - uTime * 2.5);

    float3 emerald = float3(0.0, 1.0, 0.667);
    float3 cyan = float3(0.0, 0.83, 1.0);
    float3 voidTeal = float3(0.015, 0.14, 0.13);
    float3 hotWhite = float3(0.90, 1.0, 0.96);

    float3 col = float3(0.0);
    // Deep sci-fi perimeter atmospheric aura
    col += voidTeal * (0.35 + 0.65 * perimeterGlow) * fieldMask * breath * microScan;
    col += mix(emerald, cyan, uv.y * 0.65) * (perimeterGlow * 0.24 + outerBorder * 0.38) * fieldMask * breath;
    // Hexagonal containment grid
    col += mix(emerald, cyan, 0.4) * (hexSteady + hexFlash);
    // Slow vertical scan sweep
    col += emerald * scanBeam;
    // Blazing engagement shockwave rings
    col += hotWhite * primaryRing * 0.82;
    col += mix(emerald, cyan, 0.5) * trailRing * 0.62;

    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.18, 0.0, 0.96);
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL GPU shader for the active Deep Work bar on the Home screen:
 * animated plasma conduit sheen sweeping smoothly along the focus control bar.
 */
private const val DEEP_WORK_BAR_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uActive;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float sweep = fract(uTime * 0.28) * 1.7 - 0.35;
    float sheen = exp(-pow((uv.x - sweep + (uv.y - 0.5) * 0.35) / 0.14, 2.0)) * 0.28;
    float topRail = exp(-pow(uv.y / 0.12, 2.0));
    float botRail = exp(-pow((1.0 - uv.y) / 0.12, 2.0));
    float flow = 0.72 + 0.28 * sin(uv.x * 10.0 - uTime * 4.2);

    float3 emerald = float3(0.0, 1.0, 0.667);
    float3 cyan = float3(0.0, 0.83, 1.0);
    float3 col = mix(emerald, cyan, uv.x * 0.55) * (0.12 + (topRail + botRail) * 0.34 * flow);
    col += float3(0.85, 1.0, 0.95) * sheen;
    col *= uActive;

    float alpha = clamp((0.18 + (topRail + botRail) * 0.32 + sheen * 0.6) * uActive, 0.0, 0.85);
    return half4(col * alpha, alpha);
}
"""

private data class StasisParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    var maxLife: Float,
    var sizePx: Float,
    var cyanTint: Boolean
)

private data class StasisMote(
    var xNorm: Float,
    var yNorm: Float,
    var vyNorm: Float,
    var phase: Float,
    var radiusPx: Float,
    var cyanTint: Boolean
)

private class DeepWorkParticleSystem {
    private val burstParticles = ArrayList<StasisParticle>(MAX_BURST)
    private val ambientMotes = ArrayList<StasisMote>(MOTE_COUNT).apply {
        repeat(MOTE_COUNT) {
            // Bias motes gently near the left & right edges so center text stays crystal-clean
            val edgeSide = if (it % 2 == 0) Random.nextFloat() * 0.24f else 0.76f + Random.nextFloat() * 0.24f
            add(
                StasisMote(
                    xNorm = edgeSide,
                    yNorm = Random.nextFloat(),
                    vyNorm = -(0.012f + Random.nextFloat() * 0.025f),
                    phase = Random.nextFloat() * (2f * PI.toFloat()),
                    radiusPx = 1.4f + Random.nextFloat() * 2.0f,
                    cyanTint = Random.nextFloat() > 0.5f
                )
            )
        }
    }

    fun emitEngageSurge(widthPx: Float, heightPx: Float) {
        if (widthPx <= 1f || heightPx <= 1f) return
        val originX = widthPx * 0.5f
        val originY = heightPx * 0.80f
        burstParticles.clear()
        repeat(42) {
            val angle = Random.nextFloat() * (2f * PI.toFloat())
            val speed = 160f + Random.nextFloat() * 520f
            val life = 0.55f + Random.nextFloat() * 0.65f
            burstParticles.add(
                StasisParticle(
                    x = originX + cos(angle) * 28f,
                    y = originY + sin(angle) * 18f,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed - 120f,
                    life = life,
                    maxLife = life,
                    sizePx = 2.0f + Random.nextFloat() * 3.0f,
                    cyanTint = Random.nextFloat() > 0.55f
                )
            )
        }
    }

    fun step(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val iter = burstParticles.iterator()
        while (iter.hasNext()) {
            val p = iter.next()
            p.life -= dt
            if (p.life <= 0f) {
                iter.remove()
                continue
            }
            val drag = (1f - 2.1f * dt).coerceAtLeast(0.75f)
            p.vx *= drag
            p.vy = p.vy * drag - 35f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
        }

        for (m in ambientMotes) {
            m.yNorm += m.vyNorm * dt
            m.phase += dt * 2.1f
            if (m.yNorm < -0.04f) {
                m.yNorm = 1.04f
            }
        }
    }

    fun draw(scope: DrawScope, activeProgress: Float) {
        if (activeProgress <= 0.001f && burstParticles.isEmpty()) return
        val w = scope.size.width
        val h = scope.size.height

        // 1. Quiet drifting perimeter stasis motes
        if (activeProgress > 0.02f) {
            for (m in ambientMotes) {
                val x = m.xNorm * w
                val y = m.yNorm * h
                val twinkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(m.phase))
                val alpha = 0.34f * activeProgress * twinkle
                val tint = if (m.cyanTint) DeepWorkSciFiPalette.CyanEdge else DeepWorkSciFiPalette.EmeraldCore
                scope.drawCircle(
                    color = tint.copy(alpha = alpha * 0.45f),
                    radius = m.radiusPx * 2.4f,
                    center = Offset(x, y),
                    blendMode = BlendMode.Plus
                )
                scope.drawCircle(
                    color = DeepWorkSciFiPalette.PlasmaWhite.copy(alpha = alpha),
                    radius = m.radiusPx * 0.7f,
                    center = Offset(x, y),
                    blendMode = BlendMode.Plus
                )
            }
        }

        // 2. Engagement surge sparks
        for (p in burstParticles) {
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val tail = Offset(p.x - p.vx * 0.032f, p.y - p.vy * 0.032f)
            val head = Offset(p.x, p.y)
            val tint = if (p.cyanTint) DeepWorkSciFiPalette.CyanEdge else DeepWorkSciFiPalette.EmeraldCore

            scope.drawLine(
                color = tint.copy(alpha = t * 0.5f),
                start = tail,
                end = head,
                strokeWidth = p.sizePx * 2.6f,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Plus
            )
            scope.drawLine(
                color = DeepWorkSciFiPalette.PlasmaWhite.copy(alpha = t * 0.9f),
                start = tail,
                end = head,
                strokeWidth = p.sizePx * 0.95f,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Plus
            )
        }
    }

    companion object {
        private const val MAX_BURST = 48
        private const val MOTE_COUNT = 18
    }
}

class DeepWorkFieldRenderer {
    private val fieldShader: RuntimeShader? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(DEEP_WORK_FIELD_AGSL) }.getOrNull()
        } else {
            null
        }

    private val barShader: RuntimeShader? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(DEEP_WORK_BAR_AGSL) }.getOrNull()
        } else {
            null
        }

    fun drawHomeField(
        scope: DrawScope,
        timeSeconds: Float,
        activeProgress: Float,
        waveProgress: Float
    ) {
        if (activeProgress <= 0.001f && waveProgress <= 0.001f) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && fieldShader != null) {
            drawAgslField(scope, fieldShader, timeSeconds, activeProgress, waveProgress)
        } else {
            drawFallbackField(scope, timeSeconds, activeProgress, waveProgress)
        }
        drawCornerLockHud(scope, timeSeconds, activeProgress, waveProgress)
    }

    fun drawActiveBarOverlay(
        scope: DrawScope,
        timeSeconds: Float,
        activeProgress: Float
    ) {
        if (activeProgress <= 0.001f) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && barShader != null) {
            drawAgslBar(scope, barShader, timeSeconds, activeProgress)
        } else {
            val radius = CornerRadius(14.dp.toPx(scope), 14.dp.toPx(scope))
            scope.drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        DeepWorkSciFiPalette.EmeraldCore.copy(alpha = 0.16f * activeProgress),
                        DeepWorkSciFiPalette.CyanEdge.copy(alpha = 0.12f * activeProgress),
                        DeepWorkSciFiPalette.EmeraldCore.copy(alpha = 0.16f * activeProgress)
                    )
                ),
                cornerRadius = radius
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslField(
        scope: DrawScope,
        shader: RuntimeShader,
        timeSeconds: Float,
        activeProgress: Float,
        waveProgress: Float
    ) {
        val w = scope.size.width.coerceAtLeast(1f)
        val h = scope.size.height.coerceAtLeast(1f)
        shader.setFloatUniform("uResolution", w, h)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uActive", activeProgress)
        shader.setFloatUniform("uWave", waveProgress)
        scope.drawRect(brush = ShaderBrush(shader))
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslBar(
        scope: DrawScope,
        shader: RuntimeShader,
        timeSeconds: Float,
        activeProgress: Float
    ) {
        val w = scope.size.width.coerceAtLeast(1f)
        val h = scope.size.height.coerceAtLeast(1f)
        shader.setFloatUniform("uResolution", w, h)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uActive", activeProgress)
        scope.drawRoundRect(
            brush = ShaderBrush(shader),
            cornerRadius = CornerRadius(14.dp.toPx(scope), 14.dp.toPx(scope))
        )
    }

    private fun drawFallbackField(
        scope: DrawScope,
        timeSeconds: Float,
        activeProgress: Float,
        waveProgress: Float
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val breath = 0.85f + 0.15f * sin(timeSeconds * 1.7f)

        // Subtle emerald-cyan perimeter radial glow
        scope.drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    DeepWorkSciFiPalette.DeepVoidTeal.copy(alpha = 0.25f * activeProgress * breath),
                    DeepWorkSciFiPalette.EmeraldCore.copy(alpha = 0.18f * activeProgress * breath)
                ),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = maxOf(w, h) * 0.72f
            )
        )

        // Expanding shockwave ring during engagement transition
        if (waveProgress > 0.01f && waveProgress < 0.99f) {
            val fade = sin(waveProgress * PI).toFloat()
            val radius = waveProgress * maxOf(w, h) * 1.15f
            val origin = Offset(w * 0.5f, h * 0.80f)
            scope.drawCircle(
                color = DeepWorkSciFiPalette.EmeraldCore.copy(alpha = 0.42f * fade),
                radius = radius,
                center = origin,
                style = Stroke(width = 16.dp.toPx(scope)),
                blendMode = BlendMode.Plus
            )
            scope.drawCircle(
                color = DeepWorkSciFiPalette.PlasmaWhite.copy(alpha = 0.82f * fade),
                radius = radius,
                center = origin,
                style = Stroke(width = 2.5.dp.toPx(scope)),
                blendMode = BlendMode.Plus
            )
        }
    }

    /**
     * Draws sci-fi tactical HUD corner lock brackets (`┌ ┐ └ ┘`) that glide inward and lock
     * around the viewport perimeter as Deep Work engages, plus subtle telemetry ticks.
     */
    private fun drawCornerLockHud(
        scope: DrawScope,
        timeSeconds: Float,
        activeProgress: Float,
        waveProgress: Float
    ) {
        if (activeProgress <= 0.02f) return
        val w = scope.size.width
        val h = scope.size.height
        val slideOffset = (1f - activeProgress) * 28.dp.toPx(scope)
        val insetX = 12.dp.toPx(scope) - slideOffset
        val insetTop = 44.dp.toPx(scope) - slideOffset
        val insetBottom = 26.dp.toPx(scope) - slideOffset
        val arm = 22.dp.toPx(scope)
        val flash = sin(waveProgress.coerceIn(0f, 1f) * PI).toFloat()
        val pulse = 0.78f + 0.22f * sin(timeSeconds * 2.2f)
        val alpha = (activeProgress * (0.68f * pulse + 0.32f * flash)).coerceIn(0f, 1f)

        val corners = listOf(
            // Top-left
            Path().apply {
                moveTo(insetX, insetTop + arm)
                lineTo(insetX, insetTop)
                lineTo(insetX + arm, insetTop)
            },
            // Top-right
            Path().apply {
                moveTo(w - insetX - arm, insetTop)
                lineTo(w - insetX, insetTop)
                lineTo(w - insetX, insetTop + arm)
            },
            // Bottom-left
            Path().apply {
                moveTo(insetX, h - insetBottom - arm)
                lineTo(insetX, h - insetBottom)
                lineTo(insetX + arm, h - insetBottom)
            },
            // Bottom-right
            Path().apply {
                moveTo(w - insetX - arm, h - insetBottom)
                lineTo(w - insetX, h - insetBottom)
                lineTo(w - insetX, h - insetBottom - arm)
            }
        )

        corners.forEach { path ->
            scope.drawPath(
                path = path,
                color = DeepWorkSciFiPalette.EmeraldCore.copy(alpha = alpha * 0.42f),
                style = Stroke(width = 6.dp.toPx(scope), cap = StrokeCap.Square),
                blendMode = BlendMode.Plus
            )
            scope.drawPath(
                path = path,
                color = DeepWorkSciFiPalette.EmeraldCore.copy(alpha = alpha),
                style = Stroke(width = 1.6.dp.toPx(scope), cap = StrokeCap.Square)
            )
        }

        // Precision micro-ticks along left & right vertical perimeter edges
        val tickCount = 9
        val startY = h * 0.24f
        val endY = h * 0.74f
        val stepY = (endY - startY) / (tickCount - 1)
        val edgePad = 6.dp.toPx(scope)
        for (i in 0 until tickCount) {
            val y = startY + i * stepY
            val isMajor = i % 2 == 0
            val len = if (isMajor) 6.dp.toPx(scope) else 3.dp.toPx(scope)
            val tickAlpha = alpha * (if (isMajor) 0.48f else 0.24f)
            scope.drawLine(
                color = DeepWorkSciFiPalette.CyanEdge.copy(alpha = tickAlpha),
                start = Offset(edgePad, y),
                end = Offset(edgePad + len, y),
                strokeWidth = 1.dp.toPx(scope)
            )
            scope.drawLine(
                color = DeepWorkSciFiPalette.CyanEdge.copy(alpha = tickAlpha),
                start = Offset(w - edgePad, y),
                end = Offset(w - edgePad - len, y),
                strokeWidth = 1.dp.toPx(scope)
            )
        }
    }

    private fun androidx.compose.ui.unit.Dp.toPx(scope: DrawScope): Float = with(scope) { toPx() }
}

/**
 * Full-screen high-performance sci-fi shader containment field & engagement transition layer
 * for the Minimalist Home screen. Consumes zero frame budget when Deep Work is inactive.
 */
@Composable
fun DeepWorkHomeShaderBackdrop(
    isDeepWorkActive: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val renderer = remember { DeepWorkFieldRenderer() }
    val particleSystem = remember { DeepWorkParticleSystem() }

    val activeAnim = remember { Animatable(if (isDeepWorkActive) 1f else 0f) }
    val waveAnim = remember { Animatable(0f) }

    var initialized by remember { mutableStateOf(false) }
    var wasActive by remember { mutableStateOf(isDeepWorkActive) }
    var showEngageBanner by remember { mutableStateOf(false) }
    var fieldTimeSeconds by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var canvasWidthPx by remember { mutableFloatStateOf(0f) }
    var canvasHeightPx by remember { mutableFloatStateOf(0f) }

    // Orchestrate animated startup shockwave when Deep Work engages, and smooth power-down on exit
    LaunchedEffect(isDeepWorkActive) {
        if (!initialized) {
            initialized = true
            wasActive = isDeepWorkActive
            activeAnim.snapTo(if (isDeepWorkActive) 1f else 0f)
            return@LaunchedEffect
        }

        if (isDeepWorkActive && !wasActive) {
            wasActive = true
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            particleSystem.emitEngageSurge(canvasWidthPx, canvasHeightPx)
            showEngageBanner = true

            val waveJob = launch {
                waveAnim.snapTo(0f)
                waveAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 980,
                        easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                    )
                )
                waveAnim.snapTo(0f)
            }
            val activeJob = launch {
                activeAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 720,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            launch {
                delay(1_650L)
                showEngageBanner = false
            }
            waveJob.join()
            activeJob.join()
        } else if (!isDeepWorkActive && wasActive) {
            wasActive = false
            showEngageBanner = false
            waveAnim.snapTo(0f)
            activeAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 520,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    // Run 60fps shader/particle clock ONLY while Deep Work is active or transitioning
    val shouldTick = isDeepWorkActive || activeAnim.value > 0.001f || waveAnim.value > 0.001f
    LaunchedEffect(shouldTick) {
        if (!shouldTick) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                fieldTimeSeconds += dt
                particleSystem.step(dt)
                frameTick = frameNanos
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (shouldTick) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                canvasWidthPx = size.width
                canvasHeightPx = size.height
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                renderer.drawHomeField(
                    scope = this,
                    timeSeconds = fieldTimeSeconds,
                    activeProgress = activeAnim.value,
                    waveProgress = waveAnim.value
                )
                particleSystem.draw(
                    scope = this,
                    activeProgress = activeAnim.value
                )
            }
        }

        // Brief, non-blocking sci-fi engagement confirmation flash banner at top of Home
        AnimatedVisibility(
            visible = showEngageBanner,
            enter = fadeIn(tween(240)) + slideInVertically(tween(320)) { -it / 2 },
            exit = fadeOut(tween(420)) + slideOutVertically(tween(420)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 12.dp)
        ) {
            Surface(
                color = ObsidianCanvas.copy(alpha = 0.90f),
                shape = CircleShape,
                border = BorderStroke(1.dp, DeepWorkSciFiPalette.EmeraldCore.copy(alpha = 0.78f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(DeepWorkSciFiPalette.EmeraldCore)
                    )
                    Text(
                        text = stringResource(R.string.deep_work_engaged_toast),
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp
                        ),
                        color = AlabasterInk
                    )
                }
            }
        }
    }
}
