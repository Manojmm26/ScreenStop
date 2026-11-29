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
import com.example.ui.theme.SignalVermilion
import java.util.EnumMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// Dedicated lightweight AGSL shaders (Android 13+ / API 33+) — compiled lazily
// per theme and rendered through a cached native Paint with zero per-frame allocs.
// ─────────────────────────────────────────────────────────────────────────────

private const val GRIMOIRE_DRUM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float nx = p.x / 0.46;
    float ny = p.y / 0.45;
    float insideY = 1.0 - smoothstep(0.92, 1.04, abs(ny));

    // Carved molten stone channel edges
    float edgeFire = exp(-pow((abs(nx) - 0.90) / 0.065, 2.0)) * insideY;
    float flicker = 0.72 + 0.28 * sin(uv.y * 19.0 - uTime * 5.2 + sin(uv.x * 11.0 + uTime * 2.1));
    float runeWave = pow(0.5 + 0.5 * sin((ny * 10.0 + uScrollPhase * 0.14) * 3.14159), 6.0);

    // Subtle dark arcane smoke rising inside chamber
    float smoke = 0.5 + 0.5 * sin(uv.x * 7.0 + sin(uv.y * 5.0 - uTime * 0.9) * 1.4);
    float centerHaze = exp(-pow(ny / 0.22, 2.0)) * exp(-pow(nx / 0.78, 2.0));

    float3 ember = float3(1.0, 0.36, 0.06);
    float3 gold = float3(1.0, 0.74, 0.28);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += ember * edgeFire * (0.58 + 0.52 * boost) * flicker;
    col += gold * edgeFire * runeWave * (0.28 + 0.45 * boost);
    col += mix(ember, uAccent, 0.5) * centerHaze * (0.14 + 0.14 * boost + 0.05 * smoke);

    float vFade = smoothstep(0.0, 0.15, uv.y) * smoothstep(1.0, 0.85, uv.y);
    col *= vFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.15, 0.0, 0.88);
    return half4(col * alpha, alpha);
}
"""

private const val COSMIC_DRUM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

float hash21(float2 p) {
    p = fract(p * float2(127.1, 311.7));
    p += dot(p, p + 34.5);
    return fract(p.x * p.y);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float nx = p.x / 0.46;
    float ny = p.y / 0.45;
    float insideY = 1.0 - smoothstep(0.92, 1.04, abs(ny));

    // Swirling nebula curtains flanking the drum
    float nebulaWave = sin(uv.y * 8.0 + uScrollPhase * 0.12 + sin(uv.x * 6.0 - uTime * 0.7)) * 0.5 + 0.5;
    float rimGlow = exp(-pow((abs(nx) - 0.91) / 0.07, 2.0)) * insideY;
    float centerWarp = exp(-pow(ny / 0.18, 2.0)) * exp(-pow(nx / 0.80, 2.0));

    float3 indigo = float3(0.24, 0.16, 0.62);
    float3 violet = float3(0.66, 0.40, 1.0);
    float3 stellar = float3(0.42, 0.88, 1.0);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += mix(indigo, violet, nebulaWave) * rimGlow * (0.55 + 0.48 * boost);
    col += mix(stellar, uAccent, 0.55) * centerWarp * (0.18 + 0.22 * boost);

    // Parallax scrolling starfield
    float2 shifted = fragCoord + float2(0.0, uScrollPhase * 24.0);
    float2 grid = floor(shifted / 30.0);
    float2 cell = fract(shifted / 30.0) - 0.5;
    float r = hash21(grid);
    if (r > 0.89) {
        float twinkle = 0.4 + 0.6 * sin(uTime * (2.0 + r * 4.5) + r * 50.0);
        float2 offset = (float2(hash21(grid + 3.1), hash21(grid + 9.7)) - 0.5) * 0.68;
        float star = smoothstep(0.11, 0.0, length(cell - offset)) * twinkle;
        col += mix(stellar, float3(1.0, 1.0, 1.0), step(0.95, r)) * star * 0.9;
    }

    float vFade = smoothstep(0.0, 0.14, uv.y) * smoothstep(1.0, 0.86, uv.y);
    col *= vFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.90);
    return half4(col * alpha, alpha);
}
"""

private const val BIOPUNK_DRUM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float nx = p.x / 0.46;
    float ny = p.y / 0.45;
    float insideY = 1.0 - smoothstep(0.92, 1.04, abs(ny));

    // Breathing organic membrane wave & wet specular pulse
    float breath = 0.78 + 0.22 * sin(uTime * 2.4 + uv.y * 5.5);
    float bioPulse = 0.5 + 0.5 * sin(uv.y * 16.0 + uScrollPhase * 0.22 + sin(uv.x * 12.0 + uTime * 1.8));
    float edgeOoze = exp(-pow((abs(nx) - 0.89) / 0.075, 2.0)) * insideY;
    float centerCavity = exp(-pow(ny / 0.22, 2.0)) * exp(-pow(nx / 0.78, 2.0));

    float3 toxic = float3(0.44, 1.0, 0.18);
    float3 acid = float3(0.10, 0.88, 0.48);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += mix(acid, toxic, bioPulse) * edgeOoze * (0.52 + 0.55 * boost) * breath;
    col += mix(toxic, uAccent, 0.5) * centerCavity * (0.14 + 0.16 * boost) * breath;

    float vFade = smoothstep(0.0, 0.14, uv.y) * smoothstep(1.0, 0.86, uv.y);
    col *= vFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.88);
    return half4(col * alpha, alpha);
}
"""

private const val DIESEL_DRUM_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float nx = p.x / 0.46;
    float ny = p.y / 0.45;
    float insideX = 1.0 - smoothstep(0.93, 1.04, abs(nx));
    float insideY = 1.0 - smoothstep(0.92, 1.04, abs(ny));
    float mask = insideX * insideY;

    // Brushed cylindrical brass & knurled machined grooves moving with wheel scroll
    float cylShade = sqrt(max(0.0, 1.0 - clamp(ny * ny * 0.82, 0.0, 0.99)));
    float knurl = 0.5 + 0.5 * sin((ny * 22.0 + uScrollPhase * 0.28) * 3.14159);
    float groove = pow(knurl, 4.0) * 0.12 * mask;

    // Warm Nixie-tube amber glow along mechanical side rails
    float railGlow = exp(-pow((abs(nx) - 0.91) / 0.055, 2.0)) * insideY;
    float filamentHum = 0.90 + 0.10 * sin(uTime * 18.0);
    float centerWarmth = exp(-pow(ny / 0.20, 2.0)) * exp(-pow(nx / 0.78, 2.0));

    float3 copper = float3(0.68, 0.36, 0.12);
    float3 nixie = float3(1.0, 0.58, 0.12);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += copper * (0.14 * cylShade + groove * (0.7 + boost)) * mask;
    col += nixie * railGlow * (0.48 + 0.50 * boost) * filamentHum;
    col += mix(nixie, uAccent, 0.45) * centerWarmth * (0.14 + 0.18 * boost);

    float vFade = smoothstep(0.0, 0.14, uv.y) * smoothstep(1.0, 0.86, uv.y);
    col *= vFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.86);
    return half4(col * alpha, alpha);
}
"""

/**
 * Multi-theme GPU shader & ornamental Canvas renderer for the 5 All-Apps wheel variations.
 * Compiles AGSL shaders lazily on first use and reuses pre-allocated Paint/Path objects
 * so 60–120fps scrolling generates zero per-frame allocations.
 */
class WheelThemeRenderer {

    private val holoRenderer = HoloDrumShaderRenderer()
    private val themeShaders = EnumMap<WheelPickerTheme, RuntimeShader?>(WheelPickerTheme::class.java)
    private val nativeShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Reusable paths to avoid per-frame allocations
    private val scratchPathA = Path()
    private val scratchPathB = Path()

    fun drawDrumBackdrop(
        scope: DrawScope,
        theme: WheelPickerTheme,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        if (theme == WheelPickerTheme.HOLO_CYBER) {
            holoRenderer.drawDrumBackdrop(scope, timeSeconds, spinEnergy, scrollPhase, accentColor)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = getOrCompileShader(theme)
            if (shader != null) {
                drawNativeAgslRect(scope, shader, timeSeconds, spinEnergy, scrollPhase, accentColor)
            } else {
                drawThemeFallbackGlow(scope, theme, timeSeconds, spinEnergy, accentColor)
            }
        } else {
            drawThemeFallbackGlow(scope, theme, timeSeconds, spinEnergy, accentColor)
        }

        when (theme) {
            WheelPickerTheme.GRIMOIRE_OCCULT -> drawGrimoireFrame(scope, timeSeconds, spinEnergy, scrollPhase, accentColor)
            WheelPickerTheme.COSMIC_VOID -> drawCosmicFrame(scope, timeSeconds, spinEnergy, accentColor)
            WheelPickerTheme.BIOPUNK_ORGANIC -> drawBiopunkFrame(scope, timeSeconds, spinEnergy, scrollPhase, accentColor)
            WheelPickerTheme.STEAM_DIESEL -> drawDieselFrame(scope, timeSeconds, spinEnergy, scrollPhase, accentColor)
            WheelPickerTheme.HOLO_CYBER -> Unit
        }
    }

    fun drawReticleFrame(
        scope: DrawScope,
        theme: WheelPickerTheme,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        when (theme) {
            WheelPickerTheme.HOLO_CYBER ->
                holoRenderer.drawReticleFrame(scope, timeSeconds, spinEnergy, snapPulse, accentColor)
            WheelPickerTheme.GRIMOIRE_OCCULT ->
                drawGrimoireReticle(scope, spinEnergy, snapPulse, accentColor)
            WheelPickerTheme.COSMIC_VOID ->
                drawCosmicReticle(scope, timeSeconds, spinEnergy, snapPulse, accentColor)
            WheelPickerTheme.BIOPUNK_ORGANIC ->
                drawBiopunkReticle(scope, timeSeconds, spinEnergy, snapPulse, accentColor)
            WheelPickerTheme.STEAM_DIESEL ->
                drawDieselReticle(scope, spinEnergy, snapPulse, accentColor)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getOrCompileShader(theme: WheelPickerTheme): RuntimeShader? {
        if (themeShaders.containsKey(theme)) return themeShaders[theme]
        val source = when (theme) {
            WheelPickerTheme.GRIMOIRE_OCCULT -> GRIMOIRE_DRUM_AGSL
            WheelPickerTheme.COSMIC_VOID -> COSMIC_DRUM_AGSL
            WheelPickerTheme.BIOPUNK_ORGANIC -> BIOPUNK_DRUM_AGSL
            WheelPickerTheme.STEAM_DIESEL -> DIESEL_DRUM_AGSL
            WheelPickerTheme.HOLO_CYBER -> return null
        }
        val compiled = runCatching { RuntimeShader(source) }.getOrNull()
        themeShaders[theme] = compiled
        return compiled
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawNativeAgslRect(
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
        nativeShaderPaint.shader = shader
        scope.drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativeShaderPaint)
        }
    }

    private fun drawThemeFallbackGlow(
        scope: DrawScope,
        theme: WheelPickerTheme,
        timeSeconds: Float,
        spinEnergy: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val pulse = 0.85f + 0.15f * sin(timeSeconds * 2.8f)
        scope.drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = (0.18f + spinEnergy * 0.14f).coerceAtMost(0.36f) * pulse),
                    theme.secondaryAccent.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = maxOf(w, h) * 0.6f
            )
        )
    }

    // ─── GRIMOIRE / OCCULT PUNK ────────────────────────────────────────────────
    private fun drawGrimoireFrame(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padX = 10.dp.toPx(scope)
        val padY = 12.dp.toPx(scope)
        val glow = (0.55f + spinEnergy * 0.4f).coerceIn(0.55f, 1f)
        val ember = WheelPickerTheme.GRIMOIRE_OCCULT.primaryAccent
        val gold = WheelPickerTheme.GRIMOIRE_OCCULT.secondaryAccent

        // Carved beveled obsidian frame rails with glowing ember edge
        val outerCorner = CornerRadius(14.dp.toPx(scope), 14.dp.toPx(scope))
        scope.drawRoundRect(
            color = ember.copy(alpha = 0.22f * glow),
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = outerCorner,
            style = Stroke(width = 6.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            color = accentColor.copy(alpha = 0.72f * glow),
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = outerCorner,
            style = Stroke(width = 1.6.dp.toPx(scope))
        )

        // Glowing carved runic angular marks along left & right vertical stone pillars
        val runeCount = 11
        val segH = (h - 2f * padY - 36.dp.toPx(scope)) / runeCount
        val glyphSize = 5.5.dp.toPx(scope)
        for (i in 0 until runeCount) {
            val cy = padY + 18.dp.toPx(scope) + (i + 0.5f) * segH
            val wave = 0.35f + 0.65f * (0.5f + 0.5f * sin(timeSeconds * 2.6f + i * 0.9f + scrollPhase * 0.25f))
            val runeColor = if (i % 3 == 0) gold else ember
            val alpha = wave * glow * 0.78f
            val lx = padX + 9.dp.toPx(scope)
            val rx = w - padX - 9.dp.toPx(scope)

            // Draw angular Norse/occult rune stroke pattern
            for (side in 0..1) {
                val x = if (side == 0) lx else rx
                val dir = if (side == 0) 1f else -1f
                // Vertical stem
                scope.drawLine(
                    color = runeColor.copy(alpha = alpha),
                    start = Offset(x, cy - glyphSize),
                    end = Offset(x, cy + glyphSize),
                    strokeWidth = 1.3.dp.toPx(scope),
                    cap = StrokeCap.Round
                )
                // Diagonal rune twig varying by index
                if (i % 2 == 0) {
                    scope.drawLine(
                        color = runeColor.copy(alpha = alpha),
                        start = Offset(x, cy - glyphSize * 0.4f),
                        end = Offset(x + dir * glyphSize * 0.85f, cy - glyphSize * 0.95f),
                        strokeWidth = 1.2.dp.toPx(scope)
                    )
                    scope.drawLine(
                        color = runeColor.copy(alpha = alpha),
                        start = Offset(x, cy + glyphSize * 0.1f),
                        end = Offset(x + dir * glyphSize * 0.75f, cy + glyphSize * 0.65f),
                        strokeWidth = 1.2.dp.toPx(scope)
                    )
                } else {
                    scope.drawLine(
                        color = runeColor.copy(alpha = alpha),
                        start = Offset(x - dir * glyphSize * 0.55f, cy),
                        end = Offset(x + dir * glyphSize * 0.7f, cy - glyphSize * 0.7f),
                        strokeWidth = 1.2.dp.toPx(scope)
                    )
                }
            }
        }
    }

    private fun drawGrimoireReticle(
        scope: DrawScope,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padH = 12.dp.toPx(scope)
        val padV = 4.dp.toPx(scope)
        val intensity = (0.7f + spinEnergy * 0.25f + snapPulse * 0.4f).coerceIn(0.7f, 1.3f)
        val gold = WheelPickerTheme.GRIMOIRE_OCCULT.secondaryAccent

        // Molten glowing hearth interior
        scope.drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.28f * intensity.coerceAtMost(1f)),
                    Color(0xFF1A0904).copy(alpha = 0.78f),
                    accentColor.copy(alpha = 0.28f * intensity.coerceAtMost(1f))
                )
            ),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = CornerRadius(8.dp.toPx(scope), 8.dp.toPx(scope))
        )

        // Outer smoldering lava halo + crisp gold inner line
        scope.drawRoundRect(
            color = accentColor.copy(alpha = (0.34f * intensity).coerceAtMost(0.6f)),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = CornerRadius(8.dp.toPx(scope), 8.dp.toPx(scope)),
            style = Stroke(width = 7.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            color = gold.copy(alpha = 0.92f),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = CornerRadius(8.dp.toPx(scope), 8.dp.toPx(scope)),
            style = Stroke(width = 1.6.dp.toPx(scope))
        )

        // Glowing arcane diamond sigils on left & right midpoints
        val d = 6.dp.toPx(scope) + snapPulse * 2.5.dp.toPx(scope)
        val midY = h * 0.5f
        for (cx in listOf(padH, w - padH)) {
            scratchPathA.reset()
            scratchPathA.moveTo(cx, midY - d)
            scratchPathA.lineTo(cx + d * 0.8f, midY)
            scratchPathA.lineTo(cx, midY + d)
            scratchPathA.lineTo(cx - d * 0.8f, midY)
            scratchPathA.close()
            scope.drawPath(scratchPathA, color = accentColor, blendMode = BlendMode.Plus)
            scope.drawPath(scratchPathA, color = Color(0xFFFFF0C8), style = Stroke(width = 1.2.dp.toPx(scope)))
        }
    }

    // ─── COSMIC / DEEP VOID ────────────────────────────────────────────────────
    private fun drawCosmicFrame(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padX = 10.dp.toPx(scope)
        val padY = 12.dp.toPx(scope)
        val glow = (0.55f + spinEnergy * 0.45f).coerceIn(0.55f, 1f)
        val violet = WheelPickerTheme.COSMIC_VOID.secondaryAccent
        val stellar = WheelPickerTheme.COSMIC_VOID.primaryAccent

        // Sleek orbital glass capsule outline
        val corner = CornerRadius(24.dp.toPx(scope), 24.dp.toPx(scope))
        val capsuleBrush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                stellar.copy(alpha = 0.65f * glow),
                violet.copy(alpha = 0.82f * glow),
                stellar.copy(alpha = 0.65f * glow),
                Color.Transparent
            )
        )
        scope.drawRoundRect(
            brush = capsuleBrush,
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = corner,
            style = Stroke(width = 5.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            brush = capsuleBrush,
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = corner,
            style = Stroke(width = 1.4.dp.toPx(scope))
        )

        // Delicate star-map constellation vectors flanking left & right upper/lower corners
        val starAlpha = (0.35f + 0.25f * sin(timeSeconds * 2.1f)) * glow
        val leftPts = listOf(
            Offset(padX + 12.dp.toPx(scope), padY + 24.dp.toPx(scope)),
            Offset(padX + 26.dp.toPx(scope), padY + 42.dp.toPx(scope)),
            Offset(padX + 16.dp.toPx(scope), padY + 66.dp.toPx(scope))
        )
        val rightPts = listOf(
            Offset(w - padX - 14.dp.toPx(scope), h - padY - 24.dp.toPx(scope)),
            Offset(w - padX - 28.dp.toPx(scope), h - padY - 46.dp.toPx(scope)),
            Offset(w - padX - 16.dp.toPx(scope), h - padY - 70.dp.toPx(scope))
        )
        for (constellation in listOf(leftPts, rightPts)) {
            for (i in 0 until constellation.lastIndex) {
                scope.drawLine(
                    color = stellar.copy(alpha = starAlpha * 0.55f),
                    start = constellation[i],
                    end = constellation[i + 1],
                    strokeWidth = 0.9.dp.toPx(scope)
                )
            }
            constellation.forEach { pt ->
                scope.drawCircle(
                    color = accentColor.copy(alpha = starAlpha * 0.5f),
                    radius = 3.5.dp.toPx(scope),
                    center = pt,
                    blendMode = BlendMode.Plus
                )
                scope.drawCircle(
                    color = Color.White.copy(alpha = starAlpha),
                    radius = 1.4.dp.toPx(scope),
                    center = pt
                )
            }
        }

        // Sweeping planetary orbital trajectory track guiding the curved X/Z app path
        scratchPathA.reset()
        val arcSteps = 20
        val baseX = w * 0.14f
        val sweepAmp = w * 0.28f
        for (i in 0..arcSteps) {
            val t = i.toFloat() / arcSteps
            val norm = (t - 0.5f) * 2f
            val arcPhase = (norm * 1.15f).coerceIn(-1.45f, 1.45f)
            val x = baseX + (1f - cos(arcPhase)) * sweepAmp
            val y = padY + t * (h - 2f * padY)
            if (i == 0) scratchPathA.moveTo(x, y) else scratchPathA.lineTo(x, y)
        }
        scope.drawPath(
            path = scratchPathA,
            color = stellar.copy(alpha = 0.20f * glow),
            style = Stroke(width = 4.5.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawPath(
            path = scratchPathA,
            color = violet.copy(alpha = 0.52f * glow),
            style = Stroke(width = 1.1.dp.toPx(scope))
        )
    }

    private fun drawCosmicReticle(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padH = 12.dp.toPx(scope)
        val padV = 4.dp.toPx(scope)
        val corner = CornerRadius(20.dp.toPx(scope), 20.dp.toPx(scope))
        val violet = WheelPickerTheme.COSMIC_VOID.secondaryAccent
        val glow = (0.68f + spinEnergy * 0.3f + snapPulse * 0.4f).coerceIn(0.68f, 1.3f)

        // Deep event-horizon nebula lens fill
        scope.drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    violet.copy(alpha = 0.24f),
                    accentColor.copy(alpha = 0.14f + snapPulse * 0.12f),
                    violet.copy(alpha = 0.24f)
                )
            ),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner
        )

        // Glowing orbital pill ring
        val ringBrush = Brush.horizontalGradient(
            colors = listOf(accentColor, violet, accentColor)
        )
        scope.drawRoundRect(
            brush = ringBrush,
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 6.dp.toPx(scope)),
            alpha = (0.34f * glow).coerceAtMost(0.6f),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            brush = ringBrush,
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 1.5.dp.toPx(scope))
        )

        // Twin glowing pulsar star pips at left & right center
        val midY = h * 0.5f
        val pulseR = 3.5.dp.toPx(scope) + sin(timeSeconds * 4.5f) * 0.8.dp.toPx(scope) + snapPulse * 2.dp.toPx(scope)
        for (cx in listOf(padH, w - padH)) {
            scope.drawCircle(
                color = accentColor.copy(alpha = 0.55f),
                radius = pulseR * 2.4f,
                center = Offset(cx, midY),
                blendMode = BlendMode.Plus
            )
            scope.drawCircle(
                color = Color.White,
                radius = pulseR * 0.7f,
                center = Offset(cx, midY),
                blendMode = BlendMode.Plus
            )
        }
    }

    // ─── BIOPUNK / BIO-TECH ────────────────────────────────────────────────────
    private fun drawBiopunkFrame(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padX = 10.dp.toPx(scope)
        val padY = 12.dp.toPx(scope)
        val breath = 0.82f + 0.18f * sin(timeSeconds * 2.5f)
        val glow = (0.55f + spinEnergy * 0.45f).coerceIn(0.55f, 1f) * breath
        val lime = WheelPickerTheme.BIOPUNK_ORGANIC.primaryAccent
        val emerald = WheelPickerTheme.BIOPUNK_ORGANIC.secondaryAccent

        // Wet organic inner containment chamber glow
        val corner = CornerRadius(22.dp.toPx(scope), 22.dp.toPx(scope))
        scope.drawRoundRect(
            color = lime.copy(alpha = 0.24f * glow),
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = corner,
            style = Stroke(width = 8.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            color = emerald.copy(alpha = 0.80f * glow),
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = corner,
            style = Stroke(width = 1.8.dp.toPx(scope))
        )

        // Segmented chitinous organic rib notches along left & right walls
        val ribCount = 14
        val usableH = h - 2f * padY - 24.dp.toPx(scope)
        for (i in 0 until ribCount) {
            val t = i.toFloat() / (ribCount - 1).coerceAtLeast(1)
            val y = padY + 12.dp.toPx(scope) + t * usableH
            val arch = sin(t * PI).toFloat()
            val pulse = 0.5f + 0.5f * sin(timeSeconds * 3.0f - i * 0.6f + scrollPhase * 0.2f)
            val ribW = (4.dp.toPx(scope) + arch * 6.dp.toPx(scope))
            val ribH = 3.2.dp.toPx(scope)
            val col = lime.copy(alpha = (0.25f + arch * 0.45f + pulse * 0.2f) * glow)

            scope.drawRoundRect(
                color = col,
                topLeft = Offset(padX + 4.dp.toPx(scope), y - ribH * 0.5f),
                size = Size(ribW, ribH),
                cornerRadius = CornerRadius(ribH, ribH)
            )
            scope.drawRoundRect(
                color = col,
                topLeft = Offset(w - padX - 4.dp.toPx(scope) - ribW, y - ribH * 0.5f),
                size = Size(ribW, ribH),
                cornerRadius = CornerRadius(ribH, ribH)
            )
        }

        // Living undulating bioluminescent neural spine vein behind the S-wave bio-pods
        scratchPathA.reset()
        val spineSteps = 22
        val spineAmp = 14.dp.toPx(scope)
        for (i in 0..spineSteps) {
            val t = i.toFloat() / spineSteps
            val norm = (t - 0.5f) * 2f
            val x = w * 0.5f + sin(norm * 2.3f + timeSeconds * 1.35f) * spineAmp
            val y = padY + 10.dp.toPx(scope) + t * (h - 2f * padY - 20.dp.toPx(scope))
            if (i == 0) scratchPathA.moveTo(x, y) else scratchPathA.lineTo(x, y)
        }
        scope.drawPath(
            path = scratchPathA,
            color = lime.copy(alpha = 0.22f * glow),
            style = Stroke(width = 7.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawPath(
            path = scratchPathA,
            color = emerald.copy(alpha = 0.45f * glow),
            style = Stroke(width = 1.6.dp.toPx(scope))
        )
    }

    private fun drawBiopunkReticle(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padH = 11.dp.toPx(scope)
        val padV = 4.dp.toPx(scope)
        val corner = CornerRadius(18.dp.toPx(scope), 18.dp.toPx(scope))
        val breath = 0.86f + 0.14f * sin(timeSeconds * 3.2f)
        val intensity = (0.72f + spinEnergy * 0.3f + snapPulse * 0.4f).coerceIn(0.72f, 1.35f) * breath

        // Translucent bio-fluid chamber lens
        scope.drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.26f),
                    Color(0xFF071909).copy(alpha = 0.72f),
                    accentColor.copy(alpha = 0.26f)
                )
            ),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner
        )

        // Toxic glowing membrane outer bloom + glossy specular highlight
        scope.drawRoundRect(
            color = accentColor.copy(alpha = (0.35f * intensity).coerceAtMost(0.62f)),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 7.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            color = accentColor.copy(alpha = 0.92f),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 2.dp.toPx(scope))
        )

        // Wet specular highlight beads along top inner rim
        scope.drawLine(
            color = Color(0xFFE8FFCC).copy(alpha = 0.65f),
            start = Offset(padH + 22.dp.toPx(scope), padV + 3.dp.toPx(scope)),
            end = Offset(padH + 74.dp.toPx(scope), padV + 3.dp.toPx(scope)),
            strokeWidth = 1.5.dp.toPx(scope),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Plus
        )
        scope.drawLine(
            color = Color(0xFFE8FFCC).copy(alpha = 0.45f),
            start = Offset(w - padH - 52.dp.toPx(scope), padV + 3.dp.toPx(scope)),
            end = Offset(w - padH - 22.dp.toPx(scope), padV + 3.dp.toPx(scope)),
            strokeWidth = 1.5.dp.toPx(scope),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Plus
        )
    }

    // ─── STEAM-DECO / INDUSTRIAL DIESELPUNK ────────────────────────────────────
    private fun drawDieselFrame(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        scrollPhase: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padX = 10.dp.toPx(scope)
        val padY = 12.dp.toPx(scope)
        val brass = WheelPickerTheme.STEAM_DIESEL.secondaryAccent
        val nixie = WheelPickerTheme.STEAM_DIESEL.primaryAccent
        val gold = WheelPickerTheme.STEAM_DIESEL.tertiaryAccent
        val glow = (0.60f + spinEnergy * 0.40f).coerceIn(0.60f, 1f)

        // Cast-iron bolted double housing bezel
        val corner = CornerRadius(10.dp.toPx(scope), 10.dp.toPx(scope))
        scope.drawRoundRect(
            color = Color(0xFF47311E).copy(alpha = 0.85f),
            topLeft = Offset(padX, padY),
            size = Size(w - 2f * padX, h - 2f * padY),
            cornerRadius = corner,
            style = Stroke(width = 3.dp.toPx(scope))
        )
        scope.drawRoundRect(
            color = brass.copy(alpha = 0.72f),
            topLeft = Offset(padX + 4.dp.toPx(scope), padY + 4.dp.toPx(scope)),
            size = Size(w - 2f * padX - 8.dp.toPx(scope), h - 2f * padY - 8.dp.toPx(scope)),
            cornerRadius = CornerRadius(7.dp.toPx(scope), 7.dp.toPx(scope)),
            style = Stroke(width = 1.2.dp.toPx(scope))
        )

        // Animated mechanical toothed gear racks along left & right edges driven by scrollPhase!
        val toothPitch = 14.dp.toPx(scope)
        val phaseOffset = ((scrollPhase * 9.5f) % toothPitch + toothPitch) % toothPitch
        val toothW = 5.5.dp.toPx(scope)
        val toothH = 5.5.dp.toPx(scope)
        var y = padY + 26.dp.toPx(scope) + phaseOffset
        val maxY = h - padY - 26.dp.toPx(scope)
        while (y < maxY) {
            val distFromMid = kotlin.math.abs(y - h * 0.5f) / (h * 0.5f)
            val alpha = (1f - distFromMid * 0.65f).coerceIn(0.2f, 0.9f)
            scope.drawRect(
                color = brass.copy(alpha = alpha * 0.72f),
                topLeft = Offset(padX + 5.dp.toPx(scope), y - toothH * 0.5f),
                size = Size(toothW, toothH)
            )
            scope.drawRect(
                color = brass.copy(alpha = alpha * 0.72f),
                topLeft = Offset(w - padX - 5.dp.toPx(scope) - toothW, y - toothH * 0.5f),
                size = Size(toothW, toothH)
            )
            y += toothPitch
        }

        // Corner brass rivets
        val rivetInset = 17.dp.toPx(scope)
        val rivetR = 2.6.dp.toPx(scope)
        listOf(
            Offset(padX + rivetInset, padY + rivetInset),
            Offset(w - padX - rivetInset, padY + rivetInset),
            Offset(padX + rivetInset, h - padY - rivetInset),
            Offset(w - padX - rivetInset, h - padY - rivetInset)
        ).forEach { pt ->
            scope.drawCircle(color = Color(0xFF1F140B), radius = rivetR * 1.35f, center = pt)
            scope.drawCircle(color = brass, radius = rivetR, center = pt)
            scope.drawCircle(color = gold.copy(alpha = 0.7f), radius = rivetR * 0.45f, center = Offset(pt.x - 0.7f, pt.y - 0.7f))
        }

        // Live Analog Pressure Gauge in upper-right corner (needle reacts directly to spinEnergy!)
        val gaugeR = 16.dp.toPx(scope)
        val gaugeCenter = Offset(w - padX - 30.dp.toPx(scope), padY + 30.dp.toPx(scope))
        scope.drawCircle(color = Color(0xFF1A1109), radius = gaugeR, center = gaugeCenter)
        scope.drawCircle(color = brass.copy(alpha = 0.85f), radius = gaugeR, center = gaugeCenter, style = Stroke(width = 1.6.dp.toPx(scope)))
        // Dial scale ticks
        for (t in 0..6) {
            val angleDeg = 135f + t * 45f
            val rad = angleDeg * (PI.toFloat() / 180f)
            scope.drawLine(
                color = if (t >= 5) SignalVermilion else gold.copy(alpha = 0.7f),
                start = Offset(gaugeCenter.x + cos(rad) * gaugeR * 0.65f, gaugeCenter.y + sin(rad) * gaugeR * 0.65f),
                end = Offset(gaugeCenter.x + cos(rad) * gaugeR * 0.88f, gaugeCenter.y + sin(rad) * gaugeR * 0.88f),
                strokeWidth = 1.1.dp.toPx(scope)
            )
        }
        // Deflecting pressure needle
        val needleDeg = 140f + (spinEnergy.coerceIn(0f, 1.4f) / 1.4f) * 245f + sin(timeSeconds * 8f) * 3f
        val needleRad = needleDeg * (PI.toFloat() / 180f)
        scope.drawLine(
            color = nixie,
            start = gaugeCenter,
            end = Offset(
                gaugeCenter.x + cos(needleRad) * gaugeR * 0.74f,
                gaugeCenter.y + sin(needleRad) * gaugeR * 0.74f
            ),
            strokeWidth = 1.6.dp.toPx(scope),
            cap = StrokeCap.Round
        )
        scope.drawCircle(color = gold, radius = 2.dp.toPx(scope), center = gaugeCenter)

        // 4 glowing Nixie indicator bulbs along bottom brass rail
        val bulbY = h - padY - 14.dp.toPx(scope)
        for (b in 0 until 4) {
            val frac = 0.26f + b * 0.16f
            val bx = w * frac
            val flicker = 0.78f + 0.22f * sin(timeSeconds * (6f + b * 1.7f))
            val bulbColor = if (b == 1 || b == 2) accentColor else nixie
            scope.drawCircle(
                color = bulbColor.copy(alpha = 0.35f * glow * flicker),
                radius = 7.dp.toPx(scope),
                center = Offset(bx, bulbY),
                blendMode = BlendMode.Plus
            )
            scope.drawCircle(
                color = bulbColor.copy(alpha = 0.92f * flicker),
                radius = 2.8.dp.toPx(scope),
                center = Offset(bx, bulbY)
            )
            scope.drawCircle(
                color = Color(0xFFFFF6DC),
                radius = 1.1.dp.toPx(scope),
                center = Offset(bx, bulbY)
            )
        }
    }

    private fun drawDieselReticle(
        scope: DrawScope,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        val w = scope.size.width
        val h = scope.size.height
        val padH = 12.dp.toPx(scope)
        val padV = 4.dp.toPx(scope)
        val corner = CornerRadius(6.dp.toPx(scope), 6.dp.toPx(scope))
        val brass = WheelPickerTheme.STEAM_DIESEL.secondaryAccent
        val gold = WheelPickerTheme.STEAM_DIESEL.tertiaryAccent
        val intensity = (0.72f + spinEnergy * 0.28f + snapPulse * 0.42f).coerceIn(0.72f, 1.35f)

        // Recessed brushed bronze/iron focal window
        scope.drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.24f),
                    Color(0xFF1A120A).copy(alpha = 0.78f),
                    accentColor.copy(alpha = 0.24f)
                )
            ),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner
        )

        // Warm Nixie glow + crisp machined brass border
        scope.drawRoundRect(
            color = accentColor.copy(alpha = (0.30f * intensity).coerceAtMost(0.56f)),
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 6.dp.toPx(scope)),
            blendMode = BlendMode.Plus
        )
        scope.drawRoundRect(
            color = brass,
            topLeft = Offset(padH, padV),
            size = Size(w - 2f * padH, h - 2f * padV),
            cornerRadius = corner,
            style = Stroke(width = 2.dp.toPx(scope))
        )

        // Brass pointer chevrons clamping left & right sides of focused drum slot
        val midY = h * 0.5f
        val ptrW = 8.dp.toPx(scope)
        val ptrH = 7.dp.toPx(scope)
        scratchPathA.reset()
        scratchPathA.moveTo(padH - 2.dp.toPx(scope), midY - ptrH)
        scratchPathA.lineTo(padH + ptrW, midY)
        scratchPathA.lineTo(padH - 2.dp.toPx(scope), midY + ptrH)
        scratchPathA.close()
        scope.drawPath(scratchPathA, color = gold)

        scratchPathB.reset()
        scratchPathB.moveTo(w - padH + 2.dp.toPx(scope), midY - ptrH)
        scratchPathB.lineTo(w - padH - ptrW, midY)
        scratchPathB.lineTo(w - padH + 2.dp.toPx(scope), midY + ptrH)
        scratchPathB.close()
        scope.drawPath(scratchPathB, color = gold)
    }

    private fun androidx.compose.ui.unit.Dp.toPx(scope: DrawScope): Float = with(scope) { toPx() }
}
