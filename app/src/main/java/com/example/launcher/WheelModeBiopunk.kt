package com.example.launcher

import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class BiopunkCluster(
    val label: String,
    val startIndex: Int,
    val endExclusive: Int
)

/**
 * Partitions an app list into compact living cellular clusters (up to [maxCellsPerDish] per petri dish)
 * so every organic cell is large, touchable, and browsable without any vertical scroll list.
 */
internal fun partitionBiopunkClusters(
    apps: List<InstalledAppInfo>,
    maxCellsPerDish: Int = 9
): List<BiopunkCluster> {
    if (apps.isEmpty()) return emptyList()
    val safeMax = maxCellsPerDish.coerceAtLeast(1)
    val clusterCount = ceil(apps.size.toDouble() / safeMax).toInt().coerceAtLeast(1)
    val perCluster = ceil(apps.size.toDouble() / clusterCount).toInt()
    val result = ArrayList<BiopunkCluster>(clusterCount)
    var start = 0
    while (start < apps.size) {
        val end = min(start + perCluster, apps.size)
        val firstCh = firstAlphabetKey(apps[start])
        val lastCh = firstAlphabetKey(apps[end - 1])
        val label = if (firstCh == lastCh) "$firstCh" else "$firstCh–$lastCh"
        result.add(BiopunkCluster(label = label, startIndex = start, endExclusive = end))
        start = end
    }
    return result
}

internal fun findBiopunkClusterIndexForApp(
    clusters: List<BiopunkCluster>,
    appIndex: Int
): Int {
    if (clusters.isEmpty()) return 0
    val found = clusters.indexOfFirst { appIndex in it.startIndex until it.endExclusive }
    return if (found >= 0) found else 0
}

/**
 * Variation 4 — BIOPUNK / ORGANIC BIO-TECH:
 * Direct-Touch Cellular Petri Hive with Real-Time Fisheye Swell & Neural Tendrils (NO scrolling!).
 * Uses unified [WheelModeClock], preserves focused app across mode switches, and dynamically
 * adapts petri dish density when the soft search keyboard shrinks viewport height.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BiopunkCellularHiveMode(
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

    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)
    var focusedGlobalIndex by remember(apps) { mutableIntStateOf(safeInitial) }
    var isTouchingChamber by remember { mutableStateOf(false) }
    var chamberSizePx by remember { mutableStateOf(IntSize.Zero) }
    val compactHeightPx = with(localDensity) { 235.dp.toPx() }
    var isCompactHeight by remember { mutableStateOf(false) }

    val maxCells = if (isCompactHeight) 6 else 9
    val clusters = remember(apps, maxCells) { partitionBiopunkClusters(apps, maxCellsPerDish = maxCells) }
    var activeClusterIndex by remember(apps, maxCells) {
        mutableIntStateOf(findBiopunkClusterIndexForApp(clusters, focusedGlobalIndex))
    }
    val safeClusterIdx = activeClusterIndex.coerceIn(0, (clusters.lastIndex).coerceAtLeast(0))
    val activeCluster = clusters.getOrNull(safeClusterIdx)

    LaunchedEffect(activeCluster) {
        if (activeCluster != null && (focusedGlobalIndex < activeCluster.startIndex || focusedGlobalIndex >= activeCluster.endExclusive)) {
            focusedGlobalIndex = activeCluster.startIndex
        }
    }

    LaunchedEffect(focusedGlobalIndex, apps.size) {
        if (apps.isNotEmpty()) {
            onFocusedIndexChanged(focusedGlobalIndex.coerceIn(0, apps.lastIndex))
        }
    }

    // Organic lub-dub heartbeat haptic + buoyant acid bio-spore emission whenever thumb locks onto a new cell
    var prevFocused by remember { mutableIntStateOf(-1) }
    LaunchedEffect(focusedGlobalIndex, apps.size) {
        if (apps.isNotEmpty() && prevFocused != -1 && focusedGlobalIndex != prevFocused) {
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = if (isTouchingChamber) 1.05f else 0.92f
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.65f)
            if (chamberSizePx.width > 0 && chamberSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = chamberSizePx.width.toFloat(),
                    viewportHeight = chamberSizePx.height.toFloat(),
                    spinIntensity = 1.0f,
                    scrollingDown = true,
                    accentColor = activeAccent,
                    theme = theme
                )
            }
        }
        prevFocused = focusedGlobalIndex
    }

    val dishApps = remember(apps, activeCluster) {
        if (activeCluster == null) emptyList() else apps.subList(activeCluster.startIndex, activeCluster.endExclusive)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Living Cellular Petri Chamber
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .onSizeChanged { size ->
                    chamberSizePx = size
                    isCompactHeight = size.height < compactHeightPx
                }
        ) {
            val chamberMaxWidth = maxWidth
            val chamberMaxHeight = maxHeight
            val compactNow = isCompactHeight
            val wPx = with(localDensity) { chamberMaxWidth.toPx() }
            val hPx = with(localDensity) { chamberMaxHeight.toPx() }

            val cellCenters = remember(dishApps.size, wPx, hPx) {
                computeHoneycombCellCenters(dishApps.size, wPx, hPx)
            }
            val startGlobalIdx = activeCluster?.startIndex ?: 0

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cellCenters, startGlobalIdx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var prevPos = down.position
                            var dragged = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    isTouchingChamber = false
                                    if (dragged) {
                                        hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                                    }
                                    break
                                }
                                val move = hypot(change.position.x - prevPos.x, change.position.y - prevPos.y)
                                if (move > 8f) {
                                    dragged = true
                                }
                                if (dragged) {
                                    change.consume()
                                    if (!isTouchingChamber) isTouchingChamber = true
                                    prevPos = change.position
                                    var bestLocal = -1
                                    var bestDist = Float.MAX_VALUE
                                    for (i in cellCenters.indices) {
                                        val d = hypot(
                                            cellCenters[i].x - change.position.x,
                                            cellCenters[i].y - change.position.y
                                        )
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestLocal = i
                                        }
                                    }
                                    if (bestLocal >= 0) {
                                        focusedGlobalIndex = startGlobalIdx + bestLocal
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

                // Layer 1: Radial Wet Petri Membrane AGSL Shader + Pulsing Bioluminescent Synaptic Tendrils
                Canvas(modifier = Modifier.fillMaxSize()) {
                    shaderRenderer.drawThemeShaderBackdrop(
                        scope = this,
                        theme = theme,
                        timeSeconds = clock.shaderTime,
                        spinEnergy = clock.spinEnergy,
                        scrollPhase = safeClusterIdx * 2.2f,
                        accentColor = activeAccent
                    )

                    val focusedLocal = (focusedGlobalIndex - startGlobalIdx).coerceIn(0, (cellCenters.lastIndex).coerceAtLeast(0))
                    val focusCenter = cellCenters.getOrNull(focusedLocal)
                    if (focusCenter != null) {
                        val pulse = 0.65f + 0.35f * sin(clock.shaderTime * 4.2f)
                        for (i in cellCenters.indices) {
                            if (i == focusedLocal) continue
                            val other = cellCenters[i]
                            val dist = hypot(other.x - focusCenter.x, other.y - focusCenter.y)
                            if (dist < min(size.width, size.height) * 0.68f) {
                                val alpha = (1f - dist / (min(size.width, size.height) * 0.72f)).coerceIn(0.12f, 0.7f)
                                drawLine(
                                    color = theme.primaryAccent.copy(alpha = alpha * 0.35f * pulse),
                                    start = focusCenter,
                                    end = other,
                                    strokeWidth = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    blendMode = BlendMode.Plus
                                )
                                drawLine(
                                    color = activeAccent.copy(alpha = alpha * 0.85f * pulse),
                                    start = focusCenter,
                                    end = other,
                                    strokeWidth = 1.6.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }

                // Layer 2: Living Asymmetric Bio-Cells with Fisheye Swell & Radial Tissue Repulsion
                val focusedLocal = focusedGlobalIndex - startGlobalIdx
                val focusCenter = cellCenters.getOrNull(focusedLocal)
                val baseCellW = (chamberMaxWidth * 0.29f).coerceIn(88.dp, 118.dp)
                val baseCellH = (chamberMaxHeight * if (compactNow) 0.34f else 0.22f).coerceIn(58.dp, 94.dp)
                val cellWPx = with(localDensity) { baseCellW.toPx() }
                val cellHPx = with(localDensity) { baseCellH.toPx() }

                dishApps.forEachIndexed { localIdx, app ->
                    val globalIdx = startGlobalIdx + localIdx
                    val baseCenter = cellCenters.getOrNull(localIdx) ?: return@forEachIndexed
                    val isFocused = globalIdx == focusedGlobalIndex
                    val isBlocked = app.isDetoxLocked(nowMillis) || app.isRestrictedByDeepWork(settings, nowMillis)

                    val targetRepelOffset = if (!isFocused && focusCenter != null) {
                        val dx = baseCenter.x - focusCenter.x
                        val dy = baseCenter.y - focusCenter.y
                        val dist = hypot(dx, dy).coerceAtLeast(1f)
                        val push = ((1f - dist / (min(wPx, hPx) * 0.75f)).coerceIn(0f, 1f)) * (13f * localDensity.density)
                        Offset(dx / dist * push, dy / dist * push)
                    } else {
                        Offset.Zero
                    }
                    val animatedRepelState = animateOffsetAsState(
                        targetValue = targetRepelOffset,
                        animationSpec = spring(dampingRatio = 0.56f, stiffness = 260f),
                        label = "bioRepel_$localIdx"
                    )

                    val cellShape = RoundedCornerShape(
                        topStart = 26.dp,
                        bottomEnd = 26.dp,
                        topEnd = 10.dp,
                        bottomStart = 10.dp
                    )

                    Box(
                        modifier = Modifier
                            .offset {
                                val repel = animatedRepelState.value
                                IntOffset(
                                    (baseCenter.x + repel.x - cellWPx * 0.5f).roundToInt(),
                                    (baseCenter.y + repel.y - cellHPx * 0.5f).roundToInt()
                                )
                            }
                            .size(width = baseCellW, height = baseCellH)
                            .graphicsLayer {
                                val breath = sin(clock.shaderTime * 2.8f + localIdx * 0.9f)
                                val fingerBoost = if (isTouchingChamber && isFocused) 0.08f else 0f
                                val targetScale = if (isFocused) {
                                    1.13f + breath * 0.025f + clock.snapPulse * 0.06f + fingerBoost
                                } else {
                                    0.92f + breath * 0.015f
                                }
                                scaleX = targetScale
                                scaleY = targetScale * if (isFocused) (1f - clock.snapPulse * 0.04f) else 1f
                                translationY = cos(clock.shaderTime * 1.9f + localIdx * 1.1f) * 2.5f * density
                            }
                            .clip(cellShape)
                            .background(
                                Brush.radialGradient(
                                    colors = if (isFocused) {
                                        listOf(
                                            Color(0xFF1A471E).copy(alpha = 0.94f),
                                            Color(0xFF0A200D).copy(alpha = 0.94f),
                                            Color(0xFF051107).copy(alpha = 0.96f)
                                        )
                                    } else {
                                        listOf(
                                            Color(0xFF0E2611).copy(alpha = 0.84f),
                                            Color(0xFF061308).copy(alpha = 0.88f)
                                        )
                                    }
                                )
                            )
                            .border(
                                width = if (isFocused) 1.8.dp else 0.9.dp,
                                color = when {
                                    isBlocked -> SignalVermilion
                                    isFocused -> activeAccent
                                    else -> theme.primaryAccent.copy(alpha = 0.34f)
                                },
                                shape = cellShape
                            )
                            .combinedClickable(
                                onClick = {
                                    if (isFocused) onLaunchApp(app) else focusedGlobalIndex = globalIdx
                                },
                                onLongClick = { onLongPressApp(app) }
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .testTag("launcher_wheel_item_${app.packageName}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isFocused) 8.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isBlocked) SignalVermilion else if (isFocused) activeAccent else theme.secondaryAccent
                                    )
                            )
                            Text(
                                text = app.displayLabel,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = theme.fontFamily,
                                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = if (compactNow) 11.sp else if (isFocused) 13.5.sp else 11.5.sp,
                                    letterSpacing = 0.3.sp,
                                    shadow = if (isFocused) Shadow(activeAccent, Offset.Zero, 14f) else null
                                ),
                                color = if (isBlocked) SignalVermilion else if (isFocused) theme.textPrimary else theme.textSecondary,
                                maxLines = if (compactNow) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                            if (app.shouldShowDailyUsage && !compactNow) {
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

                // Layer 3: Buoyant Acid-Green Bioluminescent Spores Overlay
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

        // Bottom Synapse Strain Cluster Switcher (zero scrolling!)
        if (clusters.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                clusters.forEachIndexed { idx, cluster ->
                    val selected = idx == safeClusterIdx
                    val pillShape = RoundedCornerShape(
                        topStart = 14.dp,
                        bottomEnd = 14.dp,
                        topEnd = 5.dp,
                        bottomStart = 5.dp
                    )
                    Box(
                        modifier = Modifier
                            .clip(pillShape)
                            .background(if (selected) activeAccent.copy(alpha = 0.24f) else Color(0xFF0A1D0D))
                            .border(
                                width = if (selected) 1.3.dp else 0.8.dp,
                                color = if (selected) activeAccent else theme.primaryAccent.copy(alpha = 0.30f),
                                shape = pillShape
                            )
                            .clickable {
                                activeClusterIndex = idx
                                focusedGlobalIndex = cluster.startIndex
                                hapticEngine.play(
                                    theme = theme,
                                    event = WheelHapticEvent.SETTLE,
                                    view = view,
                                    intensity = 0.85f
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("biopunk_cluster_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cluster.label,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp,
                                letterSpacing = 0.6.sp
                            ),
                            color = if (selected) theme.textPrimary else theme.textMuted
                        )
                    }
                }
            }
        }
    }
}

private fun computeHoneycombCellCenters(count: Int, widthPx: Float, heightPx: Float): List<Offset> {
    if (count <= 0) return emptyList()
    if (count == 1) return listOf(Offset(widthPx * 0.5f, heightPx * 0.5f))

    val cols = when {
        count <= 2 -> count
        count <= 4 -> 2
        else -> 3
    }
    val rows = ceil(count.toDouble() / cols).toInt()
    val padX = widthPx * 0.19f
    val padY = heightPx * 0.21f
    val usableW = (widthPx - 2f * padX).coerceAtLeast(1f)
    val usableH = (heightPx - 2f * padY).coerceAtLeast(1f)

    val centers = ArrayList<Offset>(count)
    for (i in 0 until count) {
        val r = i / cols
        val c = i % cols
        val itemsInRow = min(cols, count - r * cols)
        val rowFracX = if (itemsInRow <= 1) 0.5f else c.toFloat() / (itemsInRow - 1)
        val rowFracY = if (rows <= 1) 0.5f else r.toFloat() / (rows - 1)
        val staggerX = if (rows >= 2 && itemsInRow == cols) {
            (if (r % 2 == 0) -0.03f else 0.03f) * widthPx
        } else {
            0f
        }
        centers.add(
            Offset(
                x = padX + rowFracX * usableW + staggerX,
                y = padY + rowFracY * usableH
            )
        )
    }
    return centers
}
