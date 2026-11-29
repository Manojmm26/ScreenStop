package com.example.launcher

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import java.util.EnumMap
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// Mode-matched lightweight AGSL shaders (Android 13+ / API 33+):
// Each shader's spatial geometry matches its mode's actual physical interaction
// (radial astrolabe hearth, open 2D starfield, radial wet petri dish, horizontal brass axle).
// Compiled lazily per theme and rendered via a cached native Paint (zero per-frame allocs).
// ─────────────────────────────────────────────────────────────────────────────

private const val GRIMOIRE_RADIAL_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = (fragCoord - uResolution * 0.5) / max(min(uResolution.x, uResolution.y), 1.0);
    float r = length(p);
    float angle = atan(p.y, p.x);

    // Molten glowing ring matching the 360-degree rotary astrolabe dial
    float ringBand = exp(-pow((r - 0.37) / 0.085, 2.0));
    float hearthCore = exp(-pow(r / 0.24, 2.0));
    float runePulse = 0.55 + 0.45 * sin(angle * 8.0 + uScrollPhase * 0.785 - uTime * 2.2);
    float flame = 0.75 + 0.25 * sin(uv.y * 16.0 - uTime * 4.6 + sin(uv.x * 10.0 + uTime * 1.9));

    float3 ember = float3(1.0, 0.36, 0.06);
    float3 gold = float3(1.0, 0.74, 0.28);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += ember * ringBand * (0.42 + 0.48 * boost) * flame;
    col += gold * ringBand * runePulse * (0.22 + 0.36 * boost);
    col += mix(ember, uAccent, 0.45) * hearthCore * (0.18 + 0.20 * boost);

    float edgeFade = smoothstep(0.0, 0.12, uv.y) * smoothstep(1.0, 0.88, uv.y);
    col *= edgeFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.85);
    return half4(col * alpha, alpha);
}
"""

private const val COSMIC_STARFIELD_AGSL = """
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
    float dist = length(p);

    // Open 2D deep-space nebula wash with gentle swirl + telescope center glow
    float neb = sin(uv.x * 5.2 + uScrollPhase * 0.10 + sin(uv.y * 4.5 - uTime * 0.45)) * 0.5 + 0.5;
    float centerGlow = exp(-pow(dist / 0.28, 2.0));
    float rimMist = smoothstep(0.22, 0.58, dist) * (1.0 - smoothstep(0.58, 0.82, dist));

    float3 indigo = float3(0.18, 0.14, 0.52);
    float3 violet = float3(0.58, 0.36, 0.96);
    float3 stellar = float3(0.38, 0.86, 1.0);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += mix(indigo, violet, neb) * rimMist * (0.30 + 0.25 * boost);
    col += mix(stellar, uAccent, 0.55) * centerGlow * (0.14 + 0.20 * boost);

    // Subtle parallax 2D deep-space starfield
    float2 shifted = fragCoord + float2(uScrollPhase * 14.0, uScrollPhase * 9.0);
    float2 grid = floor(shifted / 32.0);
    float2 cell = fract(shifted / 32.0) - 0.5;
    float r = hash21(grid);
    if (r > 0.88) {
        float twinkle = 0.45 + 0.55 * sin(uTime * (2.0 + r * 4.2) + r * 48.0);
        float2 offset = (float2(hash21(grid + 3.1), hash21(grid + 9.7)) - 0.5) * 0.68;
        float star = smoothstep(0.11, 0.0, length(cell - offset)) * twinkle;
        col += mix(stellar, float3(1.0, 1.0, 1.0), step(0.95, r)) * star * 0.85;
    }

    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.10, 0.0, 0.86);
    return half4(col * alpha, alpha);
}
"""

private const val BIOPUNK_PETRI_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float radial = length(p * float2(1.0, 1.15));

    // Breathing radial organic petri membrane & undulating bioluminescent fluid
    float breath = 0.78 + 0.22 * sin(uTime * 2.4 - radial * 6.0);
    float membraneRim = smoothstep(0.32, 0.48, radial) * (1.0 - smoothstep(0.48, 0.62, radial));
    float cellMist = 0.5 + 0.5 * sin(uv.x * 11.0 + sin(uv.y * 9.0 + uTime * 1.4 + uScrollPhase * 0.4));
    float corePool = exp(-pow(radial / 0.34, 2.0));

    float3 toxic = float3(0.44, 1.0, 0.18);
    float3 emerald = float3(0.08, 0.84, 0.44);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += mix(emerald, toxic, cellMist) * membraneRim * (0.44 + 0.45 * boost) * breath;
    col += mix(emerald, uAccent, 0.5) * corePool * (0.10 + 0.14 * boost + 0.05 * cellMist) * breath;

    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.84);
    return half4(col * alpha, alpha);
}
"""

private const val DIESEL_HORIZONTAL_AXLE_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uSpinEnergy;
uniform float uScrollPhase;
uniform float3 uAccent;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
    float2 p = uv - 0.5;
    float nx = p.x / 0.46;
    float ny = p.y / 0.42;
    float insideX = 1.0 - smoothstep(0.94, 1.04, abs(nx));
    float insideY = 1.0 - smoothstep(0.92, 1.04, abs(ny));
    float mask = insideX * insideY;

    // Horizontal brushed bronze axle sheen + machined vertical knurling shifting horizontally
    float cylShade = sqrt(max(0.0, 1.0 - clamp(nx * nx * 0.78, 0.0, 0.99)));
    float knurl = 0.5 + 0.5 * sin((nx * 20.0 - uScrollPhase * 0.25) * 3.14159);
    float groove = pow(knurl, 4.0) * 0.11 * mask;

    // Warm Nixie-tube filament glow along TOP & BOTTOM horizontal cast-iron tracks
    float trackGlow = exp(-pow((abs(ny) - 0.84) / 0.07, 2.0)) * insideX;
    float filamentHum = 0.90 + 0.10 * sin(uTime * 18.0);
    float centerSlot = exp(-pow(nx / 0.26, 2.0)) * exp(-pow(ny / 0.72, 2.0));

    float3 copper = float3(0.68, 0.36, 0.12);
    float3 nixie = float3(1.0, 0.58, 0.12);
    float boost = clamp(uSpinEnergy, 0.0, 1.5);

    float3 col = float3(0.0);
    col += copper * (0.14 * cylShade + groove * (0.65 + boost)) * mask;
    col += nixie * trackGlow * (0.44 + 0.48 * boost) * filamentHum;
    col += mix(nixie, uAccent, 0.45) * centerSlot * (0.14 + 0.18 * boost);

    float hFade = smoothstep(0.0, 0.10, uv.x) * smoothstep(1.0, 0.90, uv.x);
    col *= hFade;
    float alpha = clamp(max(max(col.r, col.g), col.b) * 1.12, 0.0, 0.86);
    return half4(col * alpha, alpha);
}
"""

/**
 * Multi-mode GPU shader renderer for all 5 All-Apps picker modes.
 * Compiles AGSL shaders lazily on first use and renders through a single cached native Paint
 * so 60–120fps interaction generates zero per-frame allocations and zero conflicting chrome.
 */
class WheelThemeRenderer {

    private val holoRenderer = HoloDrumShaderRenderer()
    private val themeShaders = EnumMap<WheelPickerTheme, RuntimeShader?>(WheelPickerTheme::class.java)
    private val nativeShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun drawThemeShaderBackdrop(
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
                return
            }
        }
        drawThemeFallbackGlow(scope, theme, timeSeconds, spinEnergy, accentColor)
    }

    fun drawHoloReticle(
        scope: DrawScope,
        timeSeconds: Float,
        spinEnergy: Float,
        snapPulse: Float,
        accentColor: Color
    ) {
        holoRenderer.drawReticleFrame(scope, timeSeconds, spinEnergy, snapPulse, accentColor)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun getOrCompileShader(theme: WheelPickerTheme): RuntimeShader? {
        if (themeShaders.containsKey(theme)) return themeShaders[theme]
        val source = when (theme) {
            WheelPickerTheme.GRIMOIRE_OCCULT -> GRIMOIRE_RADIAL_AGSL
            WheelPickerTheme.COSMIC_VOID -> COSMIC_STARFIELD_AGSL
            WheelPickerTheme.BIOPUNK_ORGANIC -> BIOPUNK_PETRI_AGSL
            WheelPickerTheme.STEAM_DIESEL -> DIESEL_HORIZONTAL_AXLE_AGSL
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
}
