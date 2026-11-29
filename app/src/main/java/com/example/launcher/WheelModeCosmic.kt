package com.example.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class CosmicStarCoord(
    val xDp: Float,
    val yDp: Float
)

/**
 * Arranges apps deterministically in a 2D Golden-Angle Fibonacci Spiral Galaxy so every star
 * has generous breathing room (~114dp) and nearby alphabetical stars form visual constellations.
 */
internal fun buildCosmicGalaxyCoords(count: Int, spacingDp: Float = 114f): List<CosmicStarCoord> {
    if (count <= 0) return emptyList()
    val goldenAngle = 2.3999632f
    return List(count) { i ->
        if (i == 0) {
            CosmicStarCoord(0f, 0f)
        } else {
            val r = spacingDp * sqrt(i.toFloat())
            val theta = i * goldenAngle
            CosmicStarCoord(
                xDp = cos(theta) * r,
                yDp = sin(theta) * r
            )
        }
    }
}

internal fun findNearestCosmicStarIndex(
    coords: List<CosmicStarCoord>,
    cameraXDp: Float,
    cameraYDp: Float
): Int {
    if (coords.isEmpty()) return 0
    var bestIdx = 0
    var bestDistSq = Float.MAX_VALUE
    for (i in coords.indices) {
        val dx = coords[i].xDp - cameraXDp
        val dy = coords[i].yDp - cameraYDp
        val dSq = dx * dx + dy * dy
        if (dSq < bestDistSq) {
            bestDistSq = dSq
            bestIdx = i
        }
    }
    return bestIdx
}

/**
 * Variation 3 — COSMIC VOID / DEEP SPACE:
 * 2D Omnidirectional Free-Pan Star-Chart / Constellation Galaxy (NO 1D vertical scroll!).
 * Uses quantized spatial tile culling + deferred `offset`/`graphicsLayer` camera reads so
 * 2D panning runs smoothly at 120fps without recomposing the composable tree every frame.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CosmicStarChartMode(
    apps: List<InstalledAppInfo>,
    settings: GuardSettings,
    nowMillis: Long,
    initialFocusedIndex: Int,
    activeAccent: Color,
    clock: WheelModeClock,
    hapticEngine: WheelHapticEngine,
    shaderRenderer: WheelThemeRenderer,
    sparkEngine: WheelSparkEngine,
    onFocusedIndexChanged: (Int) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onLongPressApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = WheelPickerTheme.COSMIC_VOID
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val localDensity = LocalDensity.current
    val dpToPx = localDensity.density

    val galaxyCoords = remember(apps.size) { buildCosmicGalaxyCoords(apps.size) }
    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)
    val initialStar = galaxyCoords.getOrNull(safeInitial) ?: CosmicStarCoord(0f, 0f)

    val cameraXDp = remember { Animatable(initialStar.xDp) }
    val cameraYDp = remember { Animatable(initialStar.yDp) }

    var arenaSizePx by remember { mutableStateOf(IntSize.Zero) }
    var velXDp by remember { mutableFloatStateOf(0f) }
    var velYDp by remember { mutableFloatStateOf(0f) }

    // Reset camera to origin only when search filter changes
    val listSig = remember(apps) { apps.firstOrNull()?.packageName to apps.size }
    var initializedSig by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    LaunchedEffect(listSig) {
        if (initializedSig != null && initializedSig != listSig) {
            cameraXDp.snapTo(0f)
            cameraYDp.snapTo(0f)
        }
        initializedSig = listSig
    }

    // Derived locked star index: only recomposes when telescope locks onto a different star!
    val lockedIndex by remember(galaxyCoords) {
        derivedStateOf { findNearestCosmicStarIndex(galaxyCoords, cameraXDp.value, cameraYDp.value) }
    }
    // Quantized camera tile (changes every 72dp of pan) for low-recomposition spatial culling
    val cameraTileKey by remember {
        derivedStateOf {
            Pair(
                floor((cameraXDp.value / 72f).toDouble()).toInt(),
                floor((cameraYDp.value / 72f).toDouble()).toInt()
            )
        }
    }

    val focusedApp = apps.getOrNull(lockedIndex)
    val latestAccent by rememberUpdatedState(activeAccent)
    val latestLockedIndex by rememberUpdatedState(lockedIndex)
    LaunchedEffect(lockedIndex, apps.size) {
        onFocusedIndexChanged(lockedIndex)
    }

    // Zero-G magnetic star shimmer + shooting comet burst whenever telescope locks onto a new star
    var prevLocked by remember { mutableIntStateOf(-1) }
    LaunchedEffect(lockedIndex, apps.size) {
        if (apps.isNotEmpty() && prevLocked != -1 && lockedIndex != prevLocked) {
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = (0.80f + clock.spinEnergy * 0.25f).coerceIn(0.80f, 1.2f)
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.22f)
            if (arenaSizePx.width > 0 && arenaSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = arenaSizePx.width.toFloat(),
                    viewportHeight = arenaSizePx.height.toFloat(),
                    spinIntensity = (0.6f + clock.spinEnergy).coerceIn(0.6f, 1.7f),
                    scrollingDown = velYDp >= 0f,
                    accentColor = activeAccent,
                    theme = theme
                )
            }
        }
        prevLocked = lockedIndex
    }

    fun glideToStar(index: Int) {
        val target = galaxyCoords.getOrNull(index) ?: return
        clock.injectMotion(instantEnergy = 1.0f, phaseDelta = 2.5f)
        scope.launch {
            val jobX = launch {
                cameraXDp.animateTo(
                    targetValue = target.xDp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 140f)
                )
            }
            val jobY = launch {
                cameraYDp.animateTo(
                    targetValue = target.yDp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 140f)
                )
            }
            jobX.join()
            jobY.join()
            hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
            clock.triggerSnapPulse(0.85f)
        }
    }

    val alphabetSections = remember(apps) { buildAlphabetIndex(apps) }
    val activeLetter = remember(focusedApp) { firstAlphabetKey(focusedApp) }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 2D Deep-Space Free-Pan Constellation Viewport
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .onSizeChanged { arenaSizePx = it }
                .pointerInput(galaxyCoords) {
                    var lastNs = 0L
                    detectDragGestures(
                        onDragStart = {
                            lastNs = System.nanoTime()
                            velXDp = 0f
                            velYDp = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val nowNs = System.nanoTime()
                            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                            lastNs = nowNs

                            val dxDp = -dragAmount.x / dpToPx
                            val dyDp = -dragAmount.y / dpToPx
                            val speedDpPerSec = hypot(dxDp, dyDp) / dt
                            velXDp = velXDp * 0.55f + (dxDp / dt) * 0.45f
                            velYDp = velYDp * 0.55f + (dyDp / dt) * 0.45f

                            clock.injectMotion(
                                instantEnergy = (speedDpPerSec / 600f).coerceIn(0f, 1.6f),
                                phaseDelta = (dxDp + dyDp) * 0.04f
                            )
                            if (speedDpPerSec > 260f && arenaSizePx.width > 0) {
                                sparkEngine.emitSpinShearSparks(
                                    viewportWidth = arenaSizePx.width.toFloat(),
                                    viewportHeight = arenaSizePx.height.toFloat(),
                                    velocityPxPerSec = speedDpPerSec * dpToPx,
                                    accentColor = latestAccent,
                                    theme = theme
                                )
                            }

                            scope.launch {
                                cameraXDp.snapTo(cameraXDp.value + dxDp)
                                cameraYDp.snapTo(cameraYDp.value + dyDp)
                            }
                        },
                        onDragEnd = {
                            val coastX = cameraXDp.value + (velXDp * 0.24f).coerceIn(-220f, 220f)
                            val coastY = cameraYDp.value + (velYDp * 0.24f).coerceIn(-220f, 220f)
                            val targetIdx = findNearestCosmicStarIndex(galaxyCoords, coastX, coastY)
                            val star = galaxyCoords.getOrNull(targetIdx) ?: CosmicStarCoord(0f, 0f)
                            scope.launch {
                                val jobX = launch {
                                    cameraXDp.animateTo(
                                        targetValue = star.xDp,
                                        animationSpec = spring(
                                            dampingRatio = 0.66f,
                                            stiffness = Spring.StiffnessVeryLow
                                        )
                                    )
                                }
                                val jobY = launch {
                                    cameraYDp.animateTo(
                                        targetValue = star.yDp,
                                        animationSpec = spring(
                                            dampingRatio = 0.66f,
                                            stiffness = Spring.StiffnessVeryLow
                                        )
                                    )
                                }
                                jobX.join()
                                jobY.join()
                                hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                                clock.triggerSnapPulse(0.88f)
                            }
                        },
                        onDragCancel = { glideToStar(latestLockedIndex) }
                    )
                }
        ) {
            val compactMode = maxHeight < 220.dp
            val viewW = with(localDensity) { maxWidth.toPx() }
            val viewH = with(localDensity) { maxHeight.toPx() }
            val halfW = viewW * 0.5f
            val halfH = viewH * 0.5f
            val cullMarginDp = 160f // generous buffer covering quantized 72dp tile steps
            val halfWDp = maxWidth.value * 0.5f + cullMarginDp
            val halfHDp = maxHeight.value * 0.5f + cullMarginDp

            val visibleStarIndices = remember(galaxyCoords, cameraTileKey, halfWDp, halfHDp) {
                val tileCenterX = (cameraTileKey.first + 0.5f) * 72f
                val tileCenterY = (cameraTileKey.second + 0.5f) * 72f
                val list = ArrayList<Int>(24)
                for (i in galaxyCoords.indices) {
                    val c = galaxyCoords[i]
                    if (abs(c.xDp - tileCenterX) <= halfWDp && abs(c.yDp - tileCenterY) <= halfHDp) {
                        list.add(i)
                    }
                }
                list
            }

            // Layer 0: Bespoke Deep Space Nebula Artwork
            WheelThemeBackdropArtwork(
                theme = theme,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 1: Open 2D Nebula Starfield Shader + Constellation Vectors + Telescope Reticle
            val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val camX = cameraXDp.value
                val camY = cameraYDp.value
                shaderRenderer.drawThemeShaderBackdrop(
                    scope = this,
                    theme = theme,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    scrollPhase = (camX + camY) * 0.04f,
                    accentColor = activeAccent
                )

                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val stellar = theme.primaryAccent
                val violet = theme.secondaryAccent

                for (i in 0 until galaxyCoords.lastIndex) {
                    val a = galaxyCoords[i]
                    val b = galaxyCoords[i + 1]
                    val axDp = a.xDp - camX
                    val ayDp = a.yDp - camY
                    val bxDp = b.xDp - camX
                    val byDp = b.yDp - camY
                    if ((abs(axDp) < halfWDp && abs(ayDp) < halfHDp) ||
                        (abs(bxDp) < halfWDp && abs(byDp) < halfHDp)
                    ) {
                        val sameLetter = firstAlphabetKey(apps.getOrNull(i)) == firstAlphabetKey(apps.getOrNull(i + 1))
                        drawLine(
                            color = if (sameLetter) stellar.copy(alpha = 0.28f) else violet.copy(alpha = 0.14f),
                            start = Offset(cx + axDp * dpToPx, cy + ayDp * dpToPx),
                            end = Offset(cx + bxDp * dpToPx, cy + byDp * dpToPx),
                            strokeWidth = if (sameLetter) 1.3.dp.toPx() else 0.8.dp.toPx()
                        )
                    }
                }

                // Target-lock warp tether from center telescope to locked star
                val lockedCoord = galaxyCoords.getOrNull(lockedIndex)
                if (lockedCoord != null) {
                    val lx = cx + (lockedCoord.xDp - camX) * dpToPx
                    val ly = cy + (lockedCoord.yDp - camY) * dpToPx
                    drawLine(
                        color = activeAccent.copy(alpha = 0.65f),
                        start = Offset(cx, cy),
                        end = Offset(lx, ly),
                        strokeWidth = 1.4.dp.toPx(),
                        pathEffect = dashEffect,
                        blendMode = BlendMode.Plus
                    )
                }

                // Center Orbital Telescope Crosshair Ring
                val baseRingDp = if (compactMode) 26.dp else 36.dp
                val ringR = baseRingDp.toPx() + sin(clock.shaderTime * 3.2f) * 2.dp.toPx() + clock.snapPulse * 6.dp.toPx()
                drawCircle(
                    color = activeAccent.copy(alpha = 0.25f),
                    radius = ringR + 5.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.dp.toPx()),
                    blendMode = BlendMode.Plus
                )
                drawCircle(
                    color = activeAccent.copy(alpha = 0.78f),
                    radius = ringR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.3.dp.toPx(), pathEffect = dashEffect)
                )
                val tickIn = ringR + 4.dp.toPx()
                val tickOut = ringR + 12.dp.toPx()
                for (k in 0 until 4) {
                    val a = k * (PI.toFloat() * 0.5f)
                    drawLine(
                        color = stellar.copy(alpha = 0.75f),
                        start = Offset(cx + cos(a) * tickIn, cy + sin(a) * tickIn),
                        end = Offset(cx + cos(a) * tickOut, cy + sin(a) * tickOut),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
            }

            // Layer 2: Spatially Culled 2D Constellation Star-Apps (smooth camera offset deferred to layout/draw!)
            visibleStarIndices.forEach { index ->
                val coord = galaxyCoords[index]
                val app = apps[index]
                val isLockedFocus = index == lockedIndex
                val isBlocked = app.isDetoxLocked(nowMillis) || app.isRestrictedByDeepWork(settings, nowMillis)

                val nodeWidthDp = if (isLockedFocus) 128.dp else 96.dp
                val nodeHeightDp = if (isLockedFocus) 68.dp else 54.dp
                val nodeHalfW = with(localDensity) { nodeWidthDp.toPx() } * 0.5f
                val nodeHalfH = with(localDensity) { nodeHeightDp.toPx() } * 0.5f

                Column(
                    modifier = Modifier
                        .offset {
                            val relXDp = coord.xDp - cameraXDp.value
                            val relYDp = coord.yDp - cameraYDp.value
                            val screenX = halfW + relXDp * dpToPx - nodeHalfW
                            val screenY = halfH + relYDp * dpToPx - nodeHalfH
                            IntOffset(screenX.roundToInt(), screenY.roundToInt())
                        }
                        .size(width = nodeWidthDp, height = nodeHeightDp)
                        .graphicsLayer {
                            val relXDp = coord.xDp - cameraXDp.value
                            val relYDp = coord.yDp - cameraYDp.value
                            val distNorm = (hypot(relXDp, relYDp) / 190f).coerceIn(0f, 1.2f)
                            val s = if (isLockedFocus) {
                                1.08f + clock.snapPulse * 0.06f
                            } else {
                                (1f - distNorm * 0.28f).coerceIn(0.68f, 0.96f)
                            }
                            scaleX = s
                            scaleY = s
                            alpha = (1f - distNorm * 0.45f).coerceIn(0.38f, 1f)
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = {
                                if (isLockedFocus) onLaunchApp(app) else glideToStar(index)
                            },
                            onLongClick = { onLongPressApp(app) }
                        )
                        .testTag("launcher_wheel_item_${app.packageName}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isLockedFocus) 22.dp else 12.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isBlocked -> SignalVermilion
                                    isLockedFocus -> activeAccent
                                    else -> theme.primaryAccent.copy(alpha = 0.72f)
                                }
                            )
                            .border(
                                width = if (isLockedFocus) 2.dp else 1.dp,
                                color = Color.White.copy(alpha = if (isLockedFocus) 0.95f else 0.55f),
                                shape = CircleShape
                            )
                    )

                    Text(
                        text = app.displayLabel,
                        textAlign = TextAlign.Center,
                        style = TextStyle(
                            fontFamily = theme.fontFamily,
                            fontWeight = if (isLockedFocus) FontWeight.Bold else FontWeight.Medium,
                            fontSize = if (isLockedFocus) 14.sp else 11.sp,
                            letterSpacing = if (isLockedFocus) 1.2.sp else 0.5.sp,
                            shadow = Shadow(
                                color = if (isLockedFocus) activeAccent else theme.secondaryAccent,
                                offset = Offset.Zero,
                                blurRadius = if (isLockedFocus) 18f else 8f
                            )
                        ),
                        color = if (isBlocked) SignalVermilion else if (isLockedFocus) Color.White else theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
                    )

                    if (isLockedFocus && app.shouldShowDailyUsage) {
                        Text(
                            text = stringResource(R.string.launcher_usage_minutes, app.todayUsageMinutes),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (app.todayUsageMinutes >= 30) WarningAmber else theme.primaryAccent,
                            modifier = Modifier.testTag("launcher_wheel_usage_${app.packageName}")
                        )
                    }
                }
            }

            // Layer 3: Zero-G Shooting Comets & Stardust Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = clock.particleTick
                sparkEngine.draw(
                    scope = this,
                    accentColor = activeAccent,
                    spinEnergy = clock.spinEnergy,
                    theme = theme
                )
            }
        }

        // Bottom Celestial Sector Hyper-Jump Strip (A-Z)
        if (alphabetSections.size >= 3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                alphabetSections.forEach { (letter, targetIdx) ->
                    val selected = letter == activeLetter
                    Box(
                        modifier = Modifier
                            .size(width = 30.dp, height = 28.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) activeAccent.copy(alpha = 0.24f) else ObsidianCanvas.copy(alpha = 0.65f)
                            )
                            .border(
                                width = if (selected) 1.2.dp else 0.7.dp,
                                color = if (selected) activeAccent else theme.secondaryAccent.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable { glideToStar(targetIdx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = if (selected) Color.White else theme.textMuted
                        )
                    }
                }
            }
        }
    }
}
