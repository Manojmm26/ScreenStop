package com.example.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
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
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.WarningAmber
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class BiopunkLetterGroup(
    val letter: Char,
    val globalIndices: List<Int>
)

/**
 * Groups installed apps by their first A–Z letter (or `#`) while preserving global indices so
 * even a 91+ app library blooms only the 2–10 apps for the active spine vertebra on screen at once.
 */
internal fun buildBiopunkLetterGroups(apps: List<InstalledAppInfo>): List<BiopunkLetterGroup> {
    if (apps.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<Char, MutableList<Int>>()
    apps.forEachIndexed { index, app ->
        val key = firstAlphabetKey(app)
        grouped.getOrPut(key) { mutableListOf() }.add(index)
    }
    return grouped.entries.map { BiopunkLetterGroup(letter = it.key, globalIndices = it.value) }
}

internal fun findBiopunkLetterGroupIndex(
    groups: List<BiopunkLetterGroup>,
    globalAppIndex: Int
): Int {
    if (groups.isEmpty()) return 0
    val found = groups.indexOfFirst { globalAppIndex in it.globalIndices }
    return if (found >= 0) found else 0
}

/**
 * Computes organic staggered pod centers inside the left/center petri chamber for a bloomed letter.
 * Handles 1 app up to 16+ apps cleanly with zero overlap and guaranteed safe inset margins.
 */
internal fun computeSynapseBloomPositions(
    count: Int,
    chamberWidthPx: Float,
    chamberHeightPx: Float
): List<Offset> {
    if (count <= 0) return emptyList()
    if (count == 1) {
        return listOf(Offset(chamberWidthPx * 0.5f, chamberHeightPx * 0.5f))
    }

    val cols = when {
        count <= 3 -> 1
        count <= 10 -> 2
        else -> 3
    }
    val rows = ceil(count.toDouble() / cols).toInt().coerceAtLeast(1)

    val padX = when (cols) {
        1 -> chamberWidthPx * 0.5f
        2 -> chamberWidthPx * 0.27f
        else -> chamberWidthPx * 0.19f
    }
    val padY = when {
        rows <= 2 -> chamberHeightPx * 0.28f
        rows <= 4 -> chamberHeightPx * 0.17f
        else -> chamberHeightPx * 0.12f
    }
    val usableW = (chamberWidthPx - 2f * padX).coerceAtLeast(0f)
    val usableH = (chamberHeightPx - 2f * padY).coerceAtLeast(0f)

    val result = ArrayList<Offset>(count)
    for (i in 0 until count) {
        val r = i / cols
        val c = i % cols
        val itemsInRow = min(cols, count - r * cols)
        val x = if (itemsInRow <= 1) {
            chamberWidthPx * 0.5f
        } else {
            val fracX = c.toFloat() / (itemsInRow - 1)
            val organicSway = if (rows >= 2) (if (r % 2 == 0) -0.025f else 0.025f) * chamberWidthPx else 0f
            padX + fracX * usableW + organicSway
        }
        val y = if (rows <= 1) {
            chamberHeightPx * 0.5f
        } else {
            val fracY = r.toFloat() / (rows - 1)
            padY + fracY * usableH
        }
        result.add(Offset(x, y))
    }
    return result
}

internal fun findClosestBloomPod(
    touchPos: Offset,
    podCenters: List<Offset>,
    maxSnapRadiusPx: Float
): Int {
    if (podCenters.isEmpty()) return -1
    var bestIdx = -1
    var bestDist = Float.MAX_VALUE
    for (i in podCenters.indices) {
        val d = hypot(podCenters[i].x - touchPos.x, podCenters[i].y - touchPos.y)
        if (d < bestDist) {
            bestDist = d
            bestIdx = i
        }
    }
    return if (bestDist <= maxSnapRadiusPx) bestIdx else -1
}

/**
 * Variation 4 — BIOPUNK / ONE-GESTURE "SYNAPSE BLOOM":
 * Built specifically for 91+ app libraries with ZERO paging and ZERO scrolling.
 * - Glide your thumb along the curved right-edge organic A–Z Bio-Spine to sprout ONLY that
 *   letter's apps outward on pulsing bioluminescent tendrils into the petri chamber.
 * - Without lifting your thumb, slide left onto any bloomed app pod and release to launch
 *   immediately in one fluid sub-second motion (or tap any vertebra + tap any pod).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BiopunkSynapseBloomMode(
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
    val theme = WheelPickerTheme.BIOPUNK_ORGANIC
    val view = LocalView.current
    val localDensity = LocalDensity.current

    val letterGroups = remember(apps) { buildBiopunkLetterGroups(apps) }
    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)

    var activeGroupIdx by remember(letterGroups) {
        mutableIntStateOf(findBiopunkLetterGroupIndex(letterGroups, safeInitial))
    }
    var focusedGlobalIndex by remember(apps) { mutableIntStateOf(safeInitial) }
    var arenaSizePx by remember { mutableStateOf(IntSize.Zero) }

    // Continuous one-gesture bloom-and-pluck state (read strictly in Canvas / graphicsLayer)
    var isPluckGestureActive by remember { mutableStateOf(false) }
    var isHoveringPodDuringDrag by remember { mutableStateOf(false) }
    var fingerOverlayPos by remember { mutableStateOf<Offset?>(null) }

    val safeGroupIdx = activeGroupIdx.coerceIn(0, (letterGroups.lastIndex).coerceAtLeast(0))
    val activeGroup = letterGroups.getOrNull(safeGroupIdx)
    val bloomIndices = activeGroup?.globalIndices ?: emptyList()

    // Spring-driven sprout animation whenever a new letter blooms
    val bloomProgress = remember { Animatable(1f) }
    LaunchedEffect(safeGroupIdx, apps.size) {
        if (activeGroup != null && focusedGlobalIndex !in activeGroup.globalIndices) {
            focusedGlobalIndex = activeGroup.globalIndices.first()
        }
        bloomProgress.snapTo(0.18f)
        bloomProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.56f, stiffness = 340f)
        )
    }

    LaunchedEffect(focusedGlobalIndex, apps.size) {
        if (apps.isNotEmpty()) {
            onFocusedIndexChanged(focusedGlobalIndex.coerceIn(0, apps.lastIndex))
        }
    }

    val latestAccent by rememberUpdatedState(activeAccent)
    val latestOnLaunch by rememberUpdatedState(onLaunchApp)

    // Organic lub-dub heartbeat haptic + buoyant acid bio-spore burst whenever focus shifts
    var prevFocused by remember { mutableIntStateOf(-1) }
    LaunchedEffect(focusedGlobalIndex, apps.size) {
        if (apps.isNotEmpty() && prevFocused != -1 && focusedGlobalIndex != prevFocused) {
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = if (isPluckGestureActive) 1.08f else 0.92f
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.58f)
            if (arenaSizePx.width > 0 && arenaSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = arenaSizePx.width.toFloat(),
                    viewportHeight = arenaSizePx.height.toFloat(),
                    spinIntensity = 1.05f,
                    scrollingDown = true,
                    accentColor = latestAccent,
                    theme = theme
                )
            }
        }
        prevFocused = focusedGlobalIndex
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .onSizeChanged { arenaSizePx = it }
    ) {
        val totalW = with(localDensity) { maxWidth.toPx() }
        val totalH = with(localDensity) { maxHeight.toPx() }
        val compactMode = maxHeight < 250.dp
        val spineWidthDp = 52.dp
        val spineWidthPx = with(localDensity) { spineWidthDp.toPx() }
        val chamberWidthPx = (totalW - spineWidthPx - with(localDensity) { 6.dp.toPx() }).coerceAtLeast(120f)
        val spineStartX = totalW - spineWidthPx

        // Compute curved right-edge vertebra centers (ergonomic inward thumb arc)
        val spinePadY = with(localDensity) { 16.dp.toPx() }
        val spineUsableH = (totalH - 2f * spinePadY).coerceAtLeast(1f)
        val vertebraCenters = remember(letterGroups.size, totalW, totalH, spineWidthPx) {
            val n = letterGroups.size
            if (n <= 0) {
                emptyList()
            } else {
                List(n) { i ->
                    val frac = if (n == 1) 0.5f else i.toFloat() / (n - 1)
                    val curveIn = sin(frac * PI).toFloat() * (spineWidthPx * 0.16f)
                    Offset(
                        x = spineStartX + spineWidthPx * 0.56f - curveIn,
                        y = spinePadY + frac * spineUsableH
                    )
                }
            }
        }

        val activeVertebraOrigin = vertebraCenters.getOrNull(safeGroupIdx)
            ?: Offset(spineStartX + spineWidthPx * 0.5f, totalH * 0.5f)

        val podCenters = remember(bloomIndices.size, chamberWidthPx, totalH) {
            computeSynapseBloomPositions(
                count = bloomIndices.size,
                chamberWidthPx = chamberWidthPx,
                chamberHeightPx = totalH
            )
        }

        // Keep latest references fresh inside unified pointerInput
        val latestPodCenters by rememberUpdatedState(podCenters)
        val latestBloomIndices by rememberUpdatedState(bloomIndices)
        val latestSafeGroupIdx by rememberUpdatedState(safeGroupIdx)
        val latestFocusedGlobal by rememberUpdatedState(focusedGlobalIndex)

        val snapRadiusPx = with(localDensity) { 78.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(letterGroups, spineStartX, spinePadY, spineUsableH) {
                    if (letterGroups.isEmpty()) return@pointerInput

                    fun selectGroupForY(y: Float) {
                        val frac = ((y - spinePadY) / spineUsableH).coerceIn(0f, 0.9999f)
                        val idx = (frac * letterGroups.size).toInt().coerceIn(0, letterGroups.lastIndex)
                        if (idx != latestSafeGroupIdx) {
                            activeGroupIdx = idx
                            val firstApp = letterGroups[idx].globalIndices.firstOrNull()
                            if (firstApp != null) {
                                focusedGlobalIndex = firstApp
                            }
                            clock.injectMotion(instantEnergy = 0.85f, phaseDelta = idx * 0.8f)
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startedOnSpine = down.position.x >= spineStartX - 18f
                        if (!startedOnSpine) {
                            // Let direct taps/long-presses on bloomed pods flow through combinedClickable
                            return@awaitEachGesture
                        }

                        down.consume()
                        isPluckGestureActive = true
                        isHoveringPodDuringDrag = false
                        fingerOverlayPos = down.position
                        selectGroupForY(down.position.y)

                        var pluckedAppIndex = -1
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                // Release while hovering a bloomed pod launches immediately!
                                val launchTarget = if (pluckedAppIndex >= 0) apps.getOrNull(pluckedAppIndex) else null
                                isPluckGestureActive = false
                                isHoveringPodDuringDrag = false
                                fingerOverlayPos = null
                                if (launchTarget != null) {
                                    latestOnLaunch(launchTarget)
                                } else {
                                    hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                                }
                                break
                            }

                            change.consume()
                            val pos = change.position
                            fingerOverlayPos = pos

                            if (pos.x >= spineStartX - 14f) {
                                // Still gliding along the A–Z Bio-Spine: bloom letters rapidly!
                                isHoveringPodDuringDrag = false
                                pluckedAppIndex = -1
                                selectGroupForY(pos.y)
                            } else {
                                // Slid left into the bloomed Petri Chamber: lock onto nearest pod!
                                val localHit = findClosestBloomPod(pos, latestPodCenters, snapRadiusPx)
                                if (localHit >= 0) {
                                    val globalIdx = latestBloomIndices.getOrNull(localHit) ?: -1
                                    if (globalIdx >= 0) {
                                        isHoveringPodDuringDrag = true
                                        pluckedAppIndex = globalIdx
                                        if (globalIdx != latestFocusedGlobal) {
                                            focusedGlobalIndex = globalIdx
                                        }
                                    }
                                } else {
                                    isHoveringPodDuringDrag = false
                                    pluckedAppIndex = -1
                                }
                            }
                        }
                    }
                }
        ) {
            // Layer 0: Bespoke Organic Bio-Tech Backdrop
            WheelThemeBackdropArtwork(
                theme = theme,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 1: Radial Wet Petri Shader + Curved Living Spine + Sprouting Bezier Neural Tendrils
            val tendrilPath = remember { Path() }
            val spinePath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                shaderRenderer.drawThemeShaderBackdrop(
                    scope = this,
                    theme = theme,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    scrollPhase = safeGroupIdx * 1.8f,
                    accentColor = activeAccent
                )

                val pulse = 0.72f + 0.28f * sin(clock.shaderTime * 4.0f)
                val bloomT = bloomProgress.value.coerceIn(0f, 1.15f)
                val origin = activeVertebraOrigin

                // Draw curved organic spinal cord linking all A–Z vertebrae
                if (vertebraCenters.size >= 2) {
                    spinePath.reset()
                    spinePath.moveTo(vertebraCenters.first().x, vertebraCenters.first().y)
                    for (i in 1 until vertebraCenters.size) {
                        spinePath.lineTo(vertebraCenters[i].x, vertebraCenters[i].y)
                    }
                    drawPath(
                        path = spinePath,
                        color = theme.primaryAccent.copy(alpha = 0.14f * pulse),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
                        blendMode = BlendMode.Plus
                    )
                    drawPath(
                        path = spinePath,
                        color = theme.secondaryAccent.copy(alpha = 0.44f),
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Draw pulsing curved Bezier tendrils shooting from active letter vertebra -> each bloomed pod
                podCenters.forEachIndexed { localIdx, podCenter ->
                    val globalIdx = bloomIndices.getOrNull(localIdx) ?: return@forEachIndexed
                    val isFocused = globalIdx == focusedGlobalIndex
                    val liveX = origin.x + (podCenter.x - origin.x) * bloomT
                    val liveY = origin.y + (podCenter.y - origin.y) * bloomT

                    val ctrl1 = Offset(
                        x = origin.x - (origin.x - liveX) * 0.38f,
                        y = origin.y + sin(clock.shaderTime * 2.4f + localIdx) * 14f
                    )
                    val ctrl2 = Offset(
                        x = liveX + (origin.x - liveX) * 0.28f,
                        y = liveY - cos(clock.shaderTime * 2.1f + localIdx) * 14f
                    )

                    tendrilPath.reset()
                    tendrilPath.moveTo(origin.x, origin.y)
                    tendrilPath.cubicTo(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, liveX, liveY)

                    if (isFocused) {
                        drawPath(
                            path = tendrilPath,
                            color = activeAccent.copy(alpha = (0.28f + clock.snapPulse * 0.26f) * pulse),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                            blendMode = BlendMode.Plus
                        )
                        drawPath(
                            path = tendrilPath,
                            color = activeAccent.copy(alpha = 0.88f),
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else {
                        drawPath(
                            path = tendrilPath,
                            color = theme.primaryAccent.copy(alpha = 0.10f * pulse),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                            blendMode = BlendMode.Plus
                        )
                        drawPath(
                            path = tendrilPath,
                            color = theme.secondaryAccent.copy(alpha = 0.32f),
                            style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Active fingertip synaptic tether while performing the one-gesture Bloom & Pluck
                val touch = fingerOverlayPos
                if (isPluckGestureActive && touch != null) {
                    drawCircle(
                        color = activeAccent.copy(alpha = 0.26f),
                        radius = 28.dp.toPx(),
                        center = touch,
                        blendMode = BlendMode.Plus
                    )
                    drawCircle(
                        color = activeAccent.copy(alpha = 0.85f),
                        radius = 16.dp.toPx(),
                        center = touch,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                    if (isHoveringPodDuringDrag) {
                        val focusedLocal = bloomIndices.indexOf(focusedGlobalIndex)
                        val podCenter = podCenters.getOrNull(focusedLocal)
                        if (podCenter != null) {
                            drawLine(
                                color = activeAccent.copy(alpha = 0.92f),
                                start = touch,
                                end = podCenter,
                                strokeWidth = 2.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                blendMode = BlendMode.Plus
                            )
                        }
                    }
                }
            }

            // Layer 2: Bloomed Organic App Pods (sprout smoothly from active spine vertebra!)
            val focusedLocal = bloomIndices.indexOf(focusedGlobalIndex)
            val focusCenter = podCenters.getOrNull(focusedLocal)
            val podCount = bloomIndices.size
            val podWidthDp = when {
                podCount <= 3 -> (chamberWidthPx / localDensity.density * 0.72f).dp.coerceIn(132.dp, 200.dp)
                podCount <= 10 -> (chamberWidthPx / localDensity.density * 0.44f).dp.coerceIn(106.dp, 148.dp)
                else -> (chamberWidthPx / localDensity.density * 0.30f).dp.coerceIn(82.dp, 112.dp)
            }
            val podHeightDp = when {
                compactMode -> 40.dp
                podCount <= 4 -> 62.dp
                podCount <= 10 -> 50.dp
                else -> 42.dp
            }
            val podWPx = with(localDensity) { podWidthDp.toPx() }
            val podHPx = with(localDensity) { podHeightDp.toPx() }

            bloomIndices.forEachIndexed { localIdx, globalIdx ->
                val app = apps.getOrNull(globalIdx) ?: return@forEachIndexed
                val baseCenter = podCenters.getOrNull(localIdx) ?: return@forEachIndexed
                val isFocused = globalIdx == focusedGlobalIndex
                val isBlocked = app.isDetoxLocked(nowMillis) || app.isRestrictedByDeepWork(settings, nowMillis)

                val targetRepel = if (!isFocused && focusCenter != null && podCount <= 10) {
                    val dx = baseCenter.x - focusCenter.x
                    val dy = baseCenter.y - focusCenter.y
                    val dist = hypot(dx, dy).coerceAtLeast(1f)
                    val push = ((1f - dist / (min(chamberWidthPx, totalH) * 0.72f)).coerceIn(0f, 1f)) * (10f * localDensity.density)
                    Offset(dx / dist * push, dy / dist * push)
                } else {
                    Offset.Zero
                }
                val animatedRepelState = animateOffsetAsState(
                    targetValue = targetRepel,
                    animationSpec = spring(dampingRatio = 0.56f, stiffness = 280f),
                    label = "synapseRepel_$localIdx"
                )

                val podShape = RoundedCornerShape(
                    topStart = 22.dp,
                    bottomEnd = 22.dp,
                    topEnd = 9.dp,
                    bottomStart = 9.dp
                )

                Box(
                    modifier = Modifier
                        .offset {
                            val t = bloomProgress.value
                            val repel = animatedRepelState.value
                            val x = activeVertebraOrigin.x + (baseCenter.x + repel.x - activeVertebraOrigin.x) * t - podWPx * 0.5f
                            val y = activeVertebraOrigin.y + (baseCenter.y + repel.y - activeVertebraOrigin.y) * t - podHPx * 0.5f
                            IntOffset(x.roundToInt(), y.roundToInt())
                        }
                        .size(width = podWidthDp, height = podHeightDp)
                        .graphicsLayer {
                            val t = bloomProgress.value.coerceIn(0f, 1.12f)
                            val breath = sin(clock.shaderTime * 2.8f + localIdx * 0.9f)
                            val pluckBoost = if (isFocused && isHoveringPodDuringDrag) 0.10f else 0f
                            val baseScale = if (isFocused) {
                                1.08f + breath * 0.02f + clock.snapPulse * 0.05f + pluckBoost
                            } else {
                                0.94f + breath * 0.012f
                            }
                            val s = baseScale * (0.35f + 0.65f * t)
                            scaleX = s
                            scaleY = s
                            alpha = (t * 1.15f).coerceIn(0f, 1f)
                            translationY = cos(clock.shaderTime * 1.9f + localIdx * 1.1f) * 2.0f * density
                        }
                        .clip(podShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (isFocused) {
                                    listOf(
                                        Color(0xFF1F5424).copy(alpha = 0.95f),
                                        Color(0xFF0C2610).copy(alpha = 0.95f),
                                        Color(0xFF051307).copy(alpha = 0.97f)
                                    )
                                } else {
                                    listOf(
                                        Color(0xFF0E2812).copy(alpha = 0.88f),
                                        Color(0xFF061408).copy(alpha = 0.92f)
                                    )
                                }
                            )
                        )
                        .border(
                            width = if (isFocused) 1.8.dp else 0.9.dp,
                            color = when {
                                isBlocked -> SignalVermilion
                                isFocused -> activeAccent
                                else -> theme.primaryAccent.copy(alpha = 0.36f)
                            },
                            shape = podShape
                        )
                        .combinedClickable(
                            onClick = {
                                if (isFocused) onLaunchApp(app) else focusedGlobalIndex = globalIdx
                            },
                            onLongClick = { onLongPressApp(app) }
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("launcher_wheel_item_${app.packageName}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = app.displayLabel,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = theme.fontFamily,
                                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                                fontSize = when {
                                    compactMode || podCount > 10 -> 11.sp
                                    isFocused -> 13.5.sp
                                    else -> 12.sp
                                },
                                letterSpacing = 0.3.sp,
                                shadow = if (isFocused) Shadow(activeAccent, Offset.Zero, 14f) else null
                            ),
                            color = if (isBlocked) SignalVermilion else if (isFocused) theme.textPrimary else theme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isFocused && isHoveringPodDuringDrag && !compactMode) {
                            Text(
                                text = stringResource(R.string.launcher_biopunk_release_to_link),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = activeAccent
                            )
                        } else if (app.shouldShowDailyUsage && !compactMode && podCount <= 10) {
                            Text(
                                text = stringResource(R.string.launcher_usage_minutes, app.todayUsageMinutes),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (app.todayUsageMinutes >= 30) WarningAmber else theme.secondaryAccent,
                                modifier = Modifier.testTag("launcher_wheel_usage_${app.packageName}")
                            )
                        }
                    }
                }
            }

            // Layer 3: Curved Organic A–Z Bio-Spine Vertebrae (Right Edge)
            val vertebraSizeDp = if (letterGroups.size > 20 || compactMode) 20.dp else 24.dp
            val activeVertebraSizeDp = vertebraSizeDp + 8.dp
            val vSizePx = with(localDensity) { vertebraSizeDp.toPx() }
            val activeVSizePx = with(localDensity) { activeVertebraSizeDp.toPx() }

            letterGroups.forEachIndexed { idx, group ->
                val center = vertebraCenters.getOrNull(idx) ?: return@forEachIndexed
                val isSelected = idx == safeGroupIdx
                val sizeDp = if (isSelected) activeVertebraSizeDp else vertebraSizeDp
                val halfPx = (if (isSelected) activeVSizePx else vSizePx) * 0.5f

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (center.x - halfPx).roundToInt(),
                                (center.y - halfPx).roundToInt()
                            )
                        }
                        .size(sizeDp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color(0xFF1F5424) else Color(0xFF0A1D0D).copy(alpha = 0.88f)
                        )
                        .border(
                            width = if (isSelected) 1.6.dp else 0.8.dp,
                            color = if (isSelected) activeAccent else theme.primaryAccent.copy(alpha = 0.34f),
                            shape = CircleShape
                        )
                        .testTag("biopunk_spine_${group.letter}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = group.letter.toString(),
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = if (isSelected) 12.sp else 9.5.sp,
                            shadow = if (isSelected) Shadow(activeAccent, Offset.Zero, 12f) else null
                        ),
                        color = if (isSelected) theme.textPrimary else theme.textMuted
                    )
                }
            }

            // Layer 4: Subtle Active Cluster Badge (top-left of Petri Chamber)
            if (activeGroup != null && !compactMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF071609).copy(alpha = 0.82f))
                        .border(1.dp, activeAccent.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${activeGroup.letter} · ${activeGroup.globalIndices.size}",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = activeAccent
                    )
                }
            }

            // Layer 5: Buoyant Acid-Green Bioluminescent Spores Overlay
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
    }
}
