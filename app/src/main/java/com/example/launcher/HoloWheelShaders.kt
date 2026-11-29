package com.example.launcher

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.data.DistractingCategory
import com.example.data.InstalledAppInfo
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import kotlin.math.PI
import kotlin.math.sin

object HoloWheelPalette {
    val Cyan = Color(0xFF00F0FF)
    val CyanDeep = Color(0xFF063B4D)
    val Magenta = Color(0xFFFF2BD6)
    val Amber = Color(0xFFFFAA1D)
    val IceText = Color(0xFFD8FAFF)
    val IceDim = Color(0xFF6EA8B8)
    val SparkHotCore = Color(0xFFFFFFFF)
}

fun resolveHoloAccent(
    app: InstalledAppInfo?,
    isBlocked: Boolean
): Color {
    if (app == null) return HoloWheelPalette.Cyan
    return when {
        isBlocked -> SignalVermilion
        app.isException -> SafeEmerald
        app.todayUsageMinutes >= 30 -> HoloWheelPalette.Amber
        app.isPrompted || app.category == DistractingCategory.SOCIAL || app.category == DistractingCategory.VIDEO ->
            HoloWheelPalette.Magenta
        app.category == DistractingCategory.GAMES || app.category == DistractingCategory.SHOPPING ->
            HoloWheelPalette.Amber
        else -> HoloWheelPalette.Cyan
    }
}

/**
 * AGSL GPU shader (Android 13+ / API 33+) rendering a backlit holographic cylindrical glass drum:
 * - True curved cylinder Fresnel rim specular glow on left/right walls
 * - Scrolling plasma interference waves & subtle CRT/hologram micro-scanlines
 * - Reactive chromatic glow surge proportional to real-time wheel spin energy
 * - Procedural background holographic dust shimmer
 */
private const val HOLO_DRUM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 centered = uv - float2(0.5, 0.5);

    // Cylindrical drum bounds (slightly inset so rim curves frame the wheel)
    float drumHalfW = 0.455;
    float drumHalfH = 0.445;
    float nx = centered.x / drumHalfW;
    float ny = centered.y / drumHalfH;

    // Curved glass profile along X and Y
    float radialX = clamp(abs(nx), 0.0, 1.4);
    float radialY = clamp(abs(ny), 0.0, 1.4);
    float insideX = 1.0 - smoothstep(0.95, 1.06, radialX);
    float insideY = 1.0 - smoothstep(0.94, 1.05, radialY);
    float drumMask = insideX * insideY;

    // Fresnel glass wall lighting (bright electric cyan rim curving around edges)
    float edgeBand = exp(-pow((abs(nx) - 0.945) / 0.042, 2.0)) * insideY;
    float innerRim = exp(-pow((abs(nx) - 0.87) / 0.030, 2.0)) * insideY * 0.45;
    float cylCurve = sqrt(max(0.0, 1.0 - clamp(ny * ny * 0.85, 0.0, 0.99)));

    // Scanlines + scrolling holographic glass ribs tied to wheel scroll phase
    float scanline = 0.88 + 0.12 * sin(fragCoord.y * 1.65 - uTime * 3.2);
    float movingRibs = 0.5 + 0.5 * sin((ny * 14.0 + uScrollPhase * 0.18) * 3.14159);
    float ribGlow = pow(movingRibs, 8.0) * 0.10 * (0.4 + uSpinEnergy * 1.4) * drumMask;

    // Volumetric center plasma aura matching focused item's neon accent
    float centerBand = exp(-pow(ny / 0.24, 2.0)) * insideX;
    float centerCore = exp(-pow(ny / 0.11, 2.0)) * exp(-pow(nx / 0.72, 2.0));

    // Chromatic shimmer wave during fast spins
    float wave = sin(uv.x * 16.0 - uTime * 5.0 + uScrollPhase * 0.25) * 0.5 + 0.5;
    float spinBoost = clamp(uSpinEnergy, 0.0, 1.6);

    float3 cyan = float3(0.0, 0.94, 1.0);
    float3 deepCyan = float3(0.02, 0.22, 0.30);

    float3 col = float3(0.0);
    // Subtle translucent glass body fill
    col += deepCyan * (0.28 + 0.14 * cylCurve) * drumMask * scanline;
    // Left & right cylindrical neon glass walls
    col += cyan * (edgeBand * (0.68 + 0.55 * spinBoost) + innerRim * 0.38) * (0.65 + 0.35 * cylCurve);
    // Scrolling refraction ribs
    col += mix(cyan, uAccent, 0.45) * ribGlow;
    // Center focal plasma spill
    col += uAccent * (centerBand * (0.14 + 0.16 * spinBoost) + centerCore * (0.16 + 0.12 * wave));

    // Subtle procedural starfield dust outside & inside drum edges
    float2 grid = floor(fragCoord / 28.0);
    float2 cell = fract(fragCoord / 28.0) - 0.5;
    float rnd = hash21(grid);
    if (rnd > 0.92) {
        float twinkle = 0.45 + 0.55 * sin(uTime * (2.5 + rnd * 4.0) + rnd * 40.0);
        float d = length(cell - (float2(hash21(grid + 7.1), hash21(grid + 13.7)) - 0.5) * 0.65);
        float star = smoothstep(0.11, 0.0, d) * twinkle;
        col += mix(cyan, uAccent, step(0.96, rnd)) * star * 0.75;
    }

    // Soft top & bottom fade into obsidian canvas
    float verticalFade = smoothstep(0.0, 0.14, uv.y) * smoothstep(1.0, 0.86, uv.y);
    col *= verticalFade;

    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.15, 0.0, 0.95);
    return half4(col * alpha, alpha);
}
"""

/**
 * AGSL GPU shader (Android 13+ / API 33+) for the center focal reticle lens:
 * - Animated plasma border energy running along the top & bottom glass rails
 * - Soft iridescent glass sweep & hot center bloom reactive to spin/snap shockwaves
 */
private const val HOLO_RETICLE_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uSnapPulse;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;

    // Glass interior gradient + moving holographic sheen
    float sweepPos = fract(uTime * 0.24) * 1.8 - 0.4;
    float sheen = exp(-pow((uv.x - sweepPos + p.y * 0.45) / 0.16, 2.0)) * 0.18;

    // Top & bottom glowing plasma rails
    float topRail = exp(-pow(uv.y / 0.095, 2.0));
    float bottomRail = exp(-pow((1.0 - uv.y) / 0.095, 2.0));
    float leftEdge = exp(-pow(uv.x / 0.032, 2.0));
    float rightEdge = exp(-pow((1.0 - uv.x) / 0.032, 2.0));

    float energyFlow = 0.78 + 0.22 * sin(uv.x * 12.0 - uTime * 6.5);
    float railGlow = (topRail + bottomRail) * (0.42 + 0.35 * uSpinEnergy + 0.55 * uSnapPulse) * energyFlow;
    float sideGlow = (leftEdge + rightEdge) * (0.55 + 0.45 * uSnapPulse);

    // Subtle internal horizontal scanlines
    float scan = 0.91 + 0.09 * sin(fragCoord.y * 2.1);

    // Center snap shockwave laser line
    float shockLine = exp(-pow(p.y / 0.055, 2.0)) * uSnapPulse * 0.85;

    float3 col = float3(0.0);
    col += uAccent * (0.14 + 0.10 * uSpinEnergy + 0.18 * uSnapPulse) * scan;
    col += uAccent * railGlow * 0.85;
    col += uAccent * sideGlow * 0.90;
    col += mix(uAccent, float3(1.0, 1.0, 1.0), 0.55) * (sheen + shockLine);

    float alpha = clamp(0.24 + railGlow * 0.65 + sideGlow * 0.5 + shockLine * 0.65, 0.0, 0.92);
    return half4(col * alpha, alpha);
}
"""

class HoloDrumShaderRenderer {
    private val drumShader: RuntimeShader? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(HOLO_DRUM_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    private val reticleShader: RuntimeShader? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(HOLO_RETICLE_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    private val nativePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leftOuterPath = Path()
    private val leftInnerPath = Path()
    private val rightOuterPath = Path()
    private val rightInnerPath = Path()
    private val leftBracketPath = Path()
    private val rightBracketPath = Path()

    fun drawDrumBackdrop(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drumShader != null) {
            drawAgslDrum(scope, drumShader!!, timeSeconds, spinEnergy, scrollPhase, accentColor)
        } else {
            drawFallbackDrum(scope, timeSeconds, spinEnergy, accentColor)
        }
        drawCylinderGlassRibs(scope, spinEnergy, accentColor)
    }

    fun drawReticleFrame(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && reticleShader != null) {
            drawAgslReticle(scope, reticleShader!!, timeSeconds, spinEnergy, snapPulse, accentColor)
        } else {
            drawFallbackReticle(scope, spinEnergy, snapPulse, accentColor)
        }
        drawNeonReticleBrackets(scope, spinEnergy, snapPulse, accentColor)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslDrum(
        scope: DrawScope,
        shader: RuntimeShader,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        val w = scope.size.width.coerceAtLeast(1f)
        val h = scope.size.height.coerceAtLeast(1f)
        shader.setFloatUniform("uResolution", w, h)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uSpinEnergy", spinEnergy)
        shader.setFloatUniform("uScrollPhase", scrollPhase)
        shader.setFloatUniform("uAccent", accentColor.red, accentColor.green, accentColor.blue)
        nativePaint.shader = shader
        scope.drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativePaint)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslReticle(
        scope: DrawScope,
        shader: RuntimeShader,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width.coerceAtLeast(1f)
        val h = scope.size.height.coerceAtLeast(1f)
        val cornerPx = 14.dp.toPx(scope)
        shader.setFloatUniform("uResolution", w, h)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uSpinEnergy", spinEnergy)
        shader.setFloatUniform("uSnapPulse", snapPulse)
        shader.setFloatUniform("uAccent", accentColor.red, accentColor.green, accentColor.blue)
        nativePaint.shader = shader
        scope.drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRoundRect(0f, 0f, w, h, cornerPx, cornerPx, nativePaint)
        }
    }

    private fun drawFallbackDrum(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val pulse = 0.85f + 0.15f * sin(timeSeconds * 3f)

        // Center volumetric neon haze
        scope.drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = (0.16f + spinEnergy * 0.14f).coerceAtMost(0.38f) * pulse),
                    HoloWheelPalette.CyanDeep.copy(alpha = 0.24f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = maxOf(w, h) * 0.62f
            )
        )

        // Subtle glass scanlines
        val lineStep = 6.dp.toPx(scope)
        var y = 0f
        while (y < h) {
            scope.drawLine(
                color = HoloWheelPalette.Cyan.copy(alpha = 0.045f),
                start = Offset(w * 0.05f, y),
                end = Offset(w * 0.95f, y),
                strokeWidth = 1f
            )
            y += lineStep
        }
    }

    private fun drawFallbackReticle(
        scope: DrawScope,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val radius = CornerRadius(14.dp.toPx(scope), 14.dp.toPx(scope))
        scope.drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = (0.28f + snapPulse * 0.22f).coerceAtMost(0.55f)),
                    accentColor.copy(alpha = (0.11f + spinEnergy * 0.08f).coerceAtMost(0.26f)),
                    accentColor.copy(alpha = (0.28f + snapPulse * 0.22f).coerceAtMost(0.55f))
                )
            ),
            cornerRadius = radius
        )
    }

    /**
     * Draws the signature 3D translucent holographic cylinder rim arcs on the left & right edges
     * plus curved specular ribs echoing the futuristic glass drum in the reference design.
     */
    private fun drawCylinderGlassRibs(
        scope: DrawScope,
        spinEnergy: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padX = 8.dp.toPx(scope)
        val padY = 14.dp.toPx(scope)
        val curveDepth = 16.dp.toPx(scope)
        val glowBoost = (0.45f + spinEnergy * 0.45f).coerceIn(0.45f, 1f)

        // Left curved cylinder wall (reusing pre-allocated paths)
        val leftOuter = leftOuterPath.apply {
            reset()
            moveTo(padX + curveDepth, padY)
            cubicTo(
                padX - curveDepth * 0.35f, h * 0.28f,
                padX - curveDepth * 0.35f, h * 0.72f,
                padX + curveDepth, h - padY
            )
        }
        val leftInner = leftInnerPath.apply {
            reset()
            moveTo(padX + curveDepth + 8.dp.toPx(scope), padY + 6.dp.toPx(scope))
            cubicTo(
                padX + 4.dp.toPx(scope), h * 0.30f,
                padX + 4.dp.toPx(scope), h * 0.70f,
                padX + curveDepth + 8.dp.toPx(scope), h - padY - 6.dp.toPx(scope)
            )
        }

        // Right curved cylinder wall
        val rightOuter = rightOuterPath.apply {
            reset()
            moveTo(w - padX - curveDepth, padY)
            cubicTo(
                w - padX + curveDepth * 0.35f, h * 0.28f,
                w - padX + curveDepth * 0.35f, h * 0.72f,
                w - padX - curveDepth, h - padY
            )
        }
        val rightInner = rightInnerPath.apply {
            reset()
            moveTo(w - padX - curveDepth - 8.dp.toPx(scope), padY + 6.dp.toPx(scope))
            cubicTo(
                w - padX - 4.dp.toPx(scope), h * 0.30f,
                w - padX - 4.dp.toPx(scope), h * 0.70f,
                w - padX - curveDepth - 8.dp.toPx(scope), h - padY - 6.dp.toPx(scope)
            )
        }

        val rimBrush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                HoloWheelPalette.Cyan.copy(alpha = 0.65f * glowBoost),
                accentColor.copy(alpha = 0.92f * glowBoost),
                HoloWheelPalette.Cyan.copy(alpha = 0.65f * glowBoost),
                Color.Transparent
            )
        )
        val bloomBrush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                HoloWheelPalette.Cyan.copy(alpha = 0.22f * glowBoost),
                accentColor.copy(alpha = 0.34f * glowBoost),
                HoloWheelPalette.Cyan.copy(alpha = 0.22f * glowBoost),
                Color.Transparent
            )
        )

        // Multi-pass bloom for curved drum walls
        listOf(leftOuter, rightOuter).forEach { path ->
            scope.drawPath(
                path = path,
                brush = bloomBrush,
                style = Stroke(width = 7.dp.toPx(scope), cap = StrokeCap.Round),
                blendMode = BlendMode.Plus
            )
            scope.drawPath(
                path = path,
                brush = rimBrush,
                style = Stroke(width = 1.6.dp.toPx(scope), cap = StrokeCap.Round)
            )
        }
        listOf(leftInner, rightInner).forEach { path ->
            scope.drawPath(
                path = path,
                color = HoloWheelPalette.Cyan.copy(alpha = 0.22f * glowBoost),
                style = Stroke(width = 1.dp.toPx(scope), cap = StrokeCap.Round)
            )
        }

        // Precision etched radial hatch notches along both curved drum edges
        val notchCount = 19
        for (i in 1 until notchCount) {
            val t = i.toFloat() / notchCount.toFloat()
            val y = padY + (h - 2f * padY) * t
            val arch = sin(t * PI).toFloat()
            val inset = padX + curveDepth * (1f - arch * 0.78f)
            val tickLen = if (i % 2 == 0) 6.dp.toPx(scope) else 3.5.dp.toPx(scope)
            val tickAlpha = (0.14f + arch * 0.42f) * glowBoost

            scope.drawLine(
                color = HoloWheelPalette.Cyan.copy(alpha = tickAlpha),
                start = Offset(inset + 2.dp.toPx(scope), y),
                end = Offset(inset + 2.dp.toPx(scope) + tickLen, y),
                strokeWidth = 1.dp.toPx(scope)
            )
            scope.drawLine(
                color = HoloWheelPalette.Cyan.copy(alpha = tickAlpha),
                start = Offset(w - inset - 2.dp.toPx(scope), y),
                end = Offset(w - inset - 2.dp.toPx(scope) - tickLen, y),
                strokeWidth = 1.dp.toPx(scope)
            )
        }
    }

    /**
     * Draws the luminous double-frame neon focal box + extended outer cyberpunk side brackets `[   ]`
     * with multi-pass additive bloom and horizontal laser flares on snap.
     */
    private fun drawNeonReticleBrackets(
        scope: DrawScope,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padH = 10.dp.toPx(scope)
        val padV = 4.dp.toPx(scope)
        val innerCorner = CornerRadius(10.dp.toPx(scope), 10.dp.toPx(scope))
        val glowIntensity = (0.72f + spinEnergy * 0.25f + snapPulse * 0.35f).coerceIn(0.72f, 1.3f)

        // Outer additive neon bloom around inner focal frame
        scope.drawRoundRect(
            color = accentColor.copy(alpha = (0.28f * glowIntensity).coerceAtMost(0.55f)),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = innerCorner,
            style = Stroke(width = 7.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        // Crisp neon inner rectangle
        scope.drawRoundRect(
            color = accentColor.copy(alpha = 0.95f),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = innerCorner,
            style = Stroke(width = 1.8.dp.toPx(scope))
        )
        // Hot white inner specular core line
        scope.drawRoundRect(
            color = Color.White.copy(alpha = (0.45f + snapPulse * 0.45f).coerceAtMost(0.9f)),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = innerCorner,
            style = Stroke(width = 0.7.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )

        // Signature cyberpunk outer side brackets `[` and `]` extending beyond the inner box
        val bracketOutX = 2.dp.toPx(scope)
        val bracketTopY = 0f
        val bracketArmX = 16.dp.toPx(scope)

        val leftBracket = leftBracketPath.apply {
            reset()
            moveTo(bracketOutX + bracketArmX, bracketTopY)
            lineTo(bracketOutX, bracketTopY)
            lineTo(bracketOutX, h - bracketTopY)
            lineTo(bracketOutX + bracketArmX, h - bracketTopY)
        }
        val rightBracket = rightBracketPath.apply {
            reset()
            moveTo(w - bracketOutX - bracketArmX, bracketTopY)
            lineTo(w - bracketOutX, bracketTopY)
            lineTo(w - bracketOutX, h - bracketTopY)
            lineTo(w - bracketOutX - bracketArmX, h - bracketTopY)
        }

        listOf(leftBracket, rightBracket).forEach { bracket ->
            scope.drawPath(
                path = bracket,
                color = accentColor.copy(alpha = (0.36f * glowIntensity).coerceAtMost(0.65f)),
                style = Stroke(width = 6.dp.toPx(scope), cap = StrokeCap.Square),
                blendMode = BlendMode.Plus
            )
            scope.drawPath(
                path = bracket,
                color = accentColor,
                style = Stroke(width = 2.dp.toPx(scope), cap = StrokeCap.Square)
            )
            scope.drawPath(
                path = bracket,
                color = Color.White.copy(alpha = 0.65f),
                style = Stroke(width = 0.8.dp.toPx(scope), cap = StrokeCap.Square),
                blendMode = BlendMode.Plus
            )
        }

        // Horizontal laser emitter nodes on left & right midpoints (like the energy beams in the reference)
        val midY = h * 0.5f
        val beamReach = (14.dp.toPx(scope) + snapPulse * 16.dp.toPx(scope) + spinEnergy * 10.dp.toPx(scope))
        scope.drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.White, accentColor, Color.Transparent),
                startX = bracketOutX,
                endX = bracketOutX + beamReach
            ),
            start = Offset(bracketOutX, midY),
            end = Offset(bracketOutX + beamReach, midY),
            strokeWidth = (2.dp.toPx(scope) + snapPulse * 2.dp.toPx(scope)),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Plus
        )
        scope.drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, accentColor, Color.White),
                startX = w - bracketOutX - beamReach,
                endX = w - bracketOutX
            ),
            start = Offset(w - bracketOutX - beamReach, midY),
            end = Offset(w - bracketOutX, midY),
            strokeWidth = (2.dp.toPx(scope) + snapPulse * 2.dp.toPx(scope)),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Plus
        )
    }

    private fun androidx.compose.ui.unit.Dp.toPx(scope: DrawScope): Float = with(scope) { toPx() }
}
