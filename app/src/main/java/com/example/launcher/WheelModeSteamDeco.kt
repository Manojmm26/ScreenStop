package com.example.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardDefaults
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.SignalVermilionDim
import com.example.ui.theme.WarningAmber
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val STEAM_TOP_DRAWER_ID = "top"
private const val STEAM_MAX_TOP_APPS = 12
private const val STEAM_MAX_ALPHA_DRAWERS = 5

internal data class SteamIndexDrawer(
    val id: String,
    val label: String,
    val isPriorityDrawer: Boolean,
    val appIndices: List<Int>
)

/**
 * Selects pinned favorites first and then highest daily-usage apps for the instant-access `TOP`
 * drawer. Returns empty when no apps are pinned or used today so we never show a filler drawer.
 */
internal fun resolveTopDrawerIndices(
    apps: List<InstalledAppInfo>,
    maxCount: Int = STEAM_MAX_TOP_APPS
): List<Int> {
    if (apps.isEmpty() || maxCount <= 0) return emptyList()
    return apps.indices
        .filter { idx ->
            val app = apps[idx]
            app.isPinnedFavorite || app.todayUsageMinutes > 0
        }
        .sortedWith(
            compareByDescending<Int> { apps[it].isPinnedFavorite }
                .thenByDescending { apps[it].todayUsageMinutes }
                .thenBy { apps[it].displayLabel.lowercase(Locale.US) }
        )
        .take(maxCount)
}

/**
 * Partitions an app library (such as 91+ installed apps) into a small, ergonomic set of riveted
 * brass drawers: an optional `TOP` drawer (pinned + used today) plus balanced non-empty A–Z
 * range drawers so every tab fits cleanly across one row with zero horizontal scrolling.
 */
internal fun buildSteamIndexDrawers(
    apps: List<InstalledAppInfo>,
    topLabel: String = "TOP",
    maxAlphaDrawers: Int = STEAM_MAX_ALPHA_DRAWERS
): List<SteamIndexDrawer> {
    if (apps.isEmpty()) return emptyList()
    val drawers = ArrayList<SteamIndexDrawer>(maxAlphaDrawers + 1)

    val topIndices = resolveTopDrawerIndices(apps)
    if (topIndices.isNotEmpty()) {
        drawers.add(
            SteamIndexDrawer(
                id = STEAM_TOP_DRAWER_ID,
                label = topLabel,
                isPriorityDrawer = true,
                appIndices = topIndices
            )
        )
    }

    // Group indices by sorted alphabet key ('#' first, then 'A'..'Z')
    val grouped = LinkedHashMap<Char, MutableList<Int>>()
    apps.indices
        .sortedWith(
            compareBy<Int> {
                val key = firstAlphabetKey(apps[it])
                if (key == '#') 0 else 1
            }
                .thenBy { firstAlphabetKey(apps[it]) }
                .thenBy { apps[it].displayLabel.lowercase(Locale.US) }
        )
        .forEach { idx ->
            val key = firstAlphabetKey(apps[idx])
            grouped.getOrPut(key) { mutableListOf() }.add(idx)
        }

    val entries = grouped.entries.toList()
    if (entries.isEmpty()) return drawers

    val bucketCount = minOf(maxAlphaDrawers.coerceAtLeast(1), entries.size)
    val totalAlphaApps = entries.sumOf { it.value.size }
    val targetPerBucket = totalAlphaApps.toFloat() / bucketCount

    var startGroup = 0
    for (bucketIdx in 0 until bucketCount) {
        val remainingBuckets = bucketCount - bucketIdx
        if (remainingBuckets == 1) {
            val slice = entries.subList(startGroup, entries.size)
            drawers.add(createRangeDrawer(slice, bucketIdx))
            break
        }

        val maxEnd = entries.size - (remainingBuckets - 1)
        var endGroup = startGroup + 1
        var runningCount = entries[startGroup].value.size
        while (endGroup < maxEnd) {
            val nextCount = runningCount + entries[endGroup].value.size
            val curDist = kotlin.math.abs(runningCount - targetPerBucket)
            val nextDist = kotlin.math.abs(nextCount - targetPerBucket)
            if (nextDist <= curDist) {
                runningCount = nextCount
                endGroup++
            } else {
                break
            }
        }
        val slice = entries.subList(startGroup, endGroup)
        drawers.add(createRangeDrawer(slice, bucketIdx))
        startGroup = endGroup
    }

    return drawers
}

private fun createRangeDrawer(
    slice: List<Map.Entry<Char, MutableList<Int>>>,
    bucketIdx: Int
): SteamIndexDrawer {
    val firstKey = slice.first().key
    val lastKey = slice.last().key
    val label = if (firstKey == lastKey) firstKey.toString() else "$firstKey–$lastKey"
    val mergedIndices = ArrayList<Int>(slice.sumOf { it.value.size })
    slice.forEach { mergedIndices.addAll(it.value) }
    return SteamIndexDrawer(
        id = "range_${bucketIdx}_${firstKey}_$lastKey",
        label = label,
        isPriorityDrawer = false,
        appIndices = mergedIndices
    )
}

/**
 * Resolves the drawer containing [globalAppIndex], preferring an A–Z drawer so switching modes
 * lands predictably on the app's alphabetical plate drawer.
 */
internal fun findSteamDrawerIndexForApp(
    drawers: List<SteamIndexDrawer>,
    globalAppIndex: Int
): Int {
    if (drawers.isEmpty()) return 0
    val alphaMatch = drawers.indexOfFirst { !it.isPriorityDrawer && globalAppIndex in it.appIndices }
    if (alphaMatch >= 0) return alphaMatch
    val anyMatch = drawers.indexOfFirst { globalAppIndex in it.appIndices }
    return if (anyMatch >= 0) anyMatch else 0
}

/**
 * Variation 5 — STEAM-DECO / BRASS INDEX BOARD:
 * Built for effortless 1–2 tap access across 91+ apps with zero typing and zero awkward controls.
 * - Top riveted Brass Index Tabs slice the library into an instant `TOP` drawer (pinned + used
 *   today) plus balanced A–Z range drawers that all fit across one row.
 * - Spacious 2-column Solari plaque board displays 10–14 apps at once with direct 1-tap launch,
 *   long-press options, glowing Nixie status lamps, and daily usage readouts.
 * - Swipe left/right across the board or tap the brass ratchet chevrons to clunk between drawers
 *   with a mechanical split-flap wave, analog boiler gauge needle sweep, forge sparks, and heavy
 *   cast-iron ratchet haptics.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SteamDecoIndexBoardMode(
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
    val theme = WheelPickerTheme.STEAM_DIESEL
    val view = LocalView.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 46.dp.toPx() }
    val latestAccent by rememberUpdatedState(activeAccent)
    val topLabel = stringResource(R.string.launcher_diesel_drawer_top)

    val drawers = remember(apps, topLabel) { buildSteamIndexDrawers(apps, topLabel = topLabel) }
    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)

    var selectedDrawerIndex by remember(drawers) {
        mutableIntStateOf(
            if (apps.isNotEmpty() && drawers.isNotEmpty()) {
                val hasPriority = drawers.firstOrNull()?.isPriorityDrawer == true
                if (safeInitial == 0 && hasPriority) 0
                else findSteamDrawerIndexForApp(drawers, safeInitial)
            } else {
                0
            }
        )
    }
    var slideDirection by remember { mutableIntStateOf(1) }
    var focusedGlobalIndex by remember { mutableIntStateOf(safeInitial) }
    var arenaSizePx by remember { mutableStateOf(IntSize.Zero) }
    var flapWaveVersion by remember { mutableIntStateOf(0) }

    val safeDrawerIdx = if (drawers.isEmpty()) 0 else selectedDrawerIndex.coerceIn(0, drawers.lastIndex)
    val activeDrawer = drawers.getOrNull(safeDrawerIdx)

    // Keep focused app aligned with external list updates
    LaunchedEffect(apps, safeDrawerIdx) {
        if (apps.isEmpty() || activeDrawer == null) return@LaunchedEffect
        if (focusedGlobalIndex !in activeDrawer.appIndices) {
            focusedGlobalIndex = activeDrawer.appIndices.firstOrNull() ?: 0
        }
        onFocusedIndexChanged(focusedGlobalIndex)
    }

    // Mechanical split-flap cascade wave on drawer flip
    val cascadeAnim = remember { Animatable(1f) }
    LaunchedEffect(safeDrawerIdx, flapWaveVersion) {
        cascadeAnim.snapTo(0f)
        cascadeAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260)
        )
    }

    val gaugeFraction = if (drawers.size <= 1) 0.5f else safeDrawerIdx.toFloat() / (drawers.size - 1)
    val animatedNeedle by animateFloatAsState(
        targetValue = gaugeFraction,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "boilerIndexNeedle"
    )

    fun fireRatchetFeedback(isSettle: Boolean) {
        hapticEngine.play(
            theme = theme,
            event = if (isSettle) WheelHapticEvent.SETTLE else WheelHapticEvent.DETENT,
            view = view,
            intensity = if (isSettle) 1.05f else 1.15f
        )
        clock.injectMotion(instantEnergy = 1.05f, phaseDelta = slideDirection * 2.2f)
        clock.triggerSnapPulse(amount = 0.95f, energyBoost = 0.35f)
        if (arenaSizePx.width > 0 && arenaSizePx.height > 0) {
            if (isSettle) {
                sparkEngine.emitSnapFlare(
                    viewportWidth = arenaSizePx.width.toFloat(),
                    viewportHeight = arenaSizePx.height.toFloat(),
                    accentColor = latestAccent,
                    theme = theme
                )
            } else {
                sparkEngine.emitDetentSparks(
                    viewportWidth = arenaSizePx.width.toFloat(),
                    viewportHeight = arenaSizePx.height.toFloat(),
                    spinIntensity = 1.15f,
                    scrollingDown = slideDirection >= 0,
                    accentColor = latestAccent,
                    theme = theme
                )
            }
        }
    }

    fun selectDrawer(targetIdx: Int) {
        if (drawers.isEmpty()) return
        val wrapped = (targetIdx + drawers.size) % drawers.size
        if (wrapped == safeDrawerIdx) return
        slideDirection = if (
            (wrapped > safeDrawerIdx && !(safeDrawerIdx == 0 && wrapped == drawers.lastIndex)) ||
            (safeDrawerIdx == drawers.lastIndex && wrapped == 0)
        ) 1 else -1
        selectedDrawerIndex = wrapped
        flapWaveVersion++
        val firstApp = drawers[wrapped].appIndices.firstOrNull() ?: 0
        focusedGlobalIndex = firstApp
        onFocusedIndexChanged(firstApp)
        fireRatchetFeedback(isSettle = true)
    }

    val brassPlateDark = Color(0xFF1A120C)
    val brassPlateRim = Color(0xFF8C6235)
    val brassRivet = Color(0xFFD99A4E)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { arenaSizePx = it }
    ) {
        // Warm brushed-bronze shader backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            shaderRenderer.drawThemeShaderBackdrop(
                scope = this,
                theme = theme,
                timeSeconds = clock.shaderTime,
                spinEnergy = clock.spinEnergy,
                scrollPhase = clock.scrollPhase,
                accentColor = activeAccent
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Mechanical Brass Header: Ratchet Prev | Drawer Status + Boiler Gauge | Ratchet Next
            Surface(
                color = brassPlateDark.copy(alpha = 0.88f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.2.dp, brassPlateRim.copy(alpha = 0.72f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectDrawer(safeDrawerIdx - 1) },
                        enabled = drawers.size > 1,
                        modifier = Modifier.testTag("diesel_ratchet_prev")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.launcher_diesel_prev_cd),
                            tint = if (drawers.size > 1) brassRivet else theme.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        // Compact analog brass dial gauge showing alphabet drawer position
                        Canvas(modifier = Modifier.size(width = 48.dp, height = 28.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height * 0.88f
                            val radius = size.height * 0.72f
                            drawArc(
                                color = brassPlateRim.copy(alpha = 0.38f),
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset(cx - radius, cy - radius),
                                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                                style = Stroke(width = 4f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = activeAccent.copy(alpha = 0.9f),
                                startAngle = 180f,
                                sweepAngle = 180f * animatedNeedle.coerceIn(0.06f, 1f),
                                useCenter = false,
                                topLeft = Offset(cx - radius, cy - radius),
                                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                                style = Stroke(width = 4f, cap = StrokeCap.Round)
                            )
                            val angleRad = PI * (1.0 - animatedNeedle.toDouble())
                            val tipX = cx + (cos(angleRad) * (radius * 0.88f)).toFloat()
                            val tipY = cy - (sin(angleRad) * (radius * 0.88f)).toFloat()
                            drawLine(
                                color = Color(0xFFFFE5B8),
                                start = Offset(cx, cy),
                                end = Offset(tipX, tipY),
                                strokeWidth = 2.6f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(color = brassRivet, radius = 3.6f, center = Offset(cx, cy))
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(verticalArrangement = Arrangement.Center) {
                            Text(
                                text = activeDrawer?.label ?: "--",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    letterSpacing = 1.4.sp,
                                    shadow = Shadow(activeAccent.copy(alpha = 0.55f), Offset.Zero, 10f)
                                ),
                                color = theme.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = stringResource(
                                    R.string.launcher_diesel_drawer_count,
                                    activeDrawer?.appIndices?.size ?: 0
                                ),
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.8.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = theme.textMuted,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = { selectDrawer(safeDrawerIdx + 1) },
                        enabled = drawers.size > 1,
                        modifier = Modifier.testTag("diesel_ratchet_next")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.launcher_diesel_next_cd),
                            tint = if (drawers.size > 1) brassRivet else theme.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // One-Row Riveted Brass Index Tab Strip (fits all drawers with ZERO scrolling)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("diesel_index_tab_row"),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                drawers.forEachIndexed { idx, drawer ->
                    val selected = idx == safeDrawerIdx
                    val tabBg = if (selected) {
                        Brush.verticalGradient(
                            listOf(activeAccent.copy(alpha = 0.30f), brassPlateDark.copy(alpha = 0.96f))
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(Color(0xFF281B12).copy(alpha = 0.90f), brassPlateDark.copy(alpha = 0.88f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(tabBg)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) activeAccent else brassPlateRim.copy(alpha = 0.50f),
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                if (idx != safeDrawerIdx) {
                                    selectDrawer(idx)
                                } else {
                                    fireRatchetFeedback(isSettle = false)
                                }
                            }
                            .testTag("diesel_drawer_tab_${drawer.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = drawer.label,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = if (drawer.label.length >= 4) 10.sp else 11.5.sp,
                                    letterSpacing = 0.4.sp
                                ),
                                color = if (selected) theme.textPrimary else theme.textSecondary.copy(alpha = 0.85f),
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(activeAccent)
                                )
                            } else {
                                Text(
                                    text = drawer.appIndices.size.toString(),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 9.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = theme.textMuted.copy(alpha = 0.8f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Swipeable 2-Column Solari Brass Plaque Board (direct 1-tap launch!)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(drawers.size, safeDrawerIdx, swipeThresholdPx) {
                        if (drawers.size <= 1) return@pointerInput
                        var dragAccum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                            onDragEnd = {
                                when {
                                    dragAccum <= -swipeThresholdPx -> selectDrawer(safeDrawerIdx + 1)
                                    dragAccum >= swipeThresholdPx -> selectDrawer(safeDrawerIdx - 1)
                                }
                                dragAccum = 0f
                            },
                            onDragCancel = { dragAccum = 0f }
                        )
                    }
                    .testTag("diesel_plaque_board")
            ) {
                AnimatedContent(
                    targetState = safeDrawerIdx,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(200)) { fullW -> dir * (fullW / 4) } + fadeIn(tween(180))) togetherWith
                            (slideOutHorizontally(tween(170)) { fullW -> -dir * (fullW / 4) } + fadeOut(tween(140)))
                    },
                    label = "dieselDrawerTransition"
                ) { drawerIdx ->
                    val drawer = drawers.getOrNull(drawerIdx)
                    val appIndices = drawer?.appIndices ?: emptyList()

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = appIndices,
                            key = { _, globalIdx -> apps[globalIdx].packageName }
                        ) { localPos, globalIdx ->
                            val app = apps[globalIdx]
                            val isFocused = globalIdx == focusedGlobalIndex
                            val isLocked = app.isDetoxLocked(nowMillis)
                            val isDeepWork = !isLocked && app.isRestrictedByDeepWork(settings, nowMillis)
                            val isBlocked = isLocked || isDeepWork
                            val remaining = if (isLocked) {
                                (app.blockedUntilMillis ?: 0L) - nowMillis
                            } else {
                                (settings.deepWorkUntilMillis - nowMillis).coerceAtLeast(0L)
                            }
                            val accent = theme.resolveFocusedAccent(app, isBlocked)

                            SteamBrassPlaqueTile(
                                app = app,
                                isFocused = isFocused,
                                isBlocked = isBlocked,
                                remainingLockMillis = remaining,
                                plaqueAccent = accent,
                                theme = theme,
                                cascadeIndex = localPos,
                                cascadeProgress = { cascadeAnim.value },
                                onClick = {
                                    focusedGlobalIndex = globalIdx
                                    onFocusedIndexChanged(globalIdx)
                                    onLaunchApp(app)
                                },
                                onLongClick = {
                                    focusedGlobalIndex = globalIdx
                                    onFocusedIndexChanged(globalIdx)
                                    fireRatchetFeedback(isSettle = false)
                                    onLongPressApp(app)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Forge sparks overlay driven by shared native-refresh-rate clock
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frame = clock.particleTick
            sparkEngine.draw(
                scope = this,
                accentColor = activeAccent,
                spinEnergy = clock.spinEnergy,
                theme = theme
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SteamBrassPlaqueTile(
    app: InstalledAppInfo,
    isFocused: Boolean,
    isBlocked: Boolean,
    remainingLockMillis: Long,
    plaqueAccent: Color,
    theme: WheelPickerTheme,
    cascadeIndex: Int,
    cascadeProgress: () -> Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val lampColor = when {
        isBlocked -> SignalVermilion
        app.isException -> SafeEmerald
        app.todayUsageMinutes >= 30 -> WarningAmber
        else -> plaqueAccent
    }

    val plateBrush = if (isBlocked) {
        Brush.verticalGradient(listOf(SignalVermilionDim.copy(alpha = 0.65f), Color(0xFF140B0A)))
    } else if (isFocused) {
        Brush.verticalGradient(listOf(Color(0xFF281B11), Color(0xFF120C08)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF18120E).copy(alpha = 0.96f), Color(0xFF0E0A07).copy(alpha = 0.98f)))
    }

    val borderColor = when {
        isBlocked -> SignalVermilion.copy(alpha = 0.58f)
        isFocused -> plaqueAccent.copy(alpha = 0.92f)
        else -> Color(0xFF5A4024).copy(alpha = 0.58f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .graphicsLayer {
                val stagger = (cascadeIndex.coerceAtMost(10) * 0.055f)
                val localT = ((cascadeProgress() - stagger) / (1f - stagger).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
                cameraDistance = 11f * density
                rotationX = (1f - localT) * -36f
                alpha = 0.25f + 0.75f * localT
            }
            .clip(RoundedCornerShape(6.dp))
            .background(plateBrush)
            .border(
                width = if (isFocused) 1.4.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(6.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("launcher_wheel_item_${app.packageName}")
    ) {
        // Subtle Solari horizontal hinge seam across plaque center
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.Black.copy(alpha = 0.58f))
        )

        // Left glowing Nixie indicator bar + hinge cap
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight(0.36f)
                .width(3.dp)
                .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                .background(if (isFocused || isBlocked) lampColor else lampColor.copy(alpha = 0.52f))
        )

        // Right subtle bronze hinge bracket tick
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.22f)
                .width(2.5.dp)
                .clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp))
                .background(Color(0xFF7D5A34).copy(alpha = 0.55f))
        )

        // 4 subtle Art-Deco corner rivets
        val rivetColor = Color(0xFFB38047).copy(alpha = 0.46f)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 5.dp, start = 5.dp)
                .size(3.dp)
                .clip(CircleShape)
                .background(rivetColor)
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 5.dp, end = 5.dp)
                .size(3.dp)
                .clip(CircleShape)
                .background(rivetColor)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 5.dp, start = 5.dp)
                .size(3.dp)
                .clip(CircleShape)
                .background(rivetColor)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 5.dp, end = 5.dp)
                .size(3.dp)
                .clip(CircleShape)
                .background(rivetColor)
        )

        // Centered uppercase monospace Solari title
        Text(
            text = app.displayLabel.uppercase(Locale.getDefault()),
            style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 0.6.sp,
                shadow = if (isFocused && !isBlocked) {
                    Shadow(plaqueAccent.copy(alpha = 0.45f), Offset.Zero, 8f)
                } else {
                    null
                }
            ),
            color = when {
                isBlocked -> SignalVermilion.copy(alpha = 0.90f)
                isFocused -> plaqueAccent
                else -> theme.textPrimary.copy(alpha = 0.92f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 14.dp)
        )

        // Calm top-right vermilion lock pill when blocked
        if (isBlocked) {
            Surface(
                color = SignalVermilion.copy(alpha = 0.85f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(8.5.dp)
                    )
                    Text(
                        text = GuardDefaults.formatRemainingLock(remainingLockMillis),
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        // Bottom-left daily usage or exempt tag
        if (!isBlocked && app.shouldShowDailyUsage) {
            Text(
                text = stringResource(R.string.launcher_usage_minutes, app.todayUsageMinutes),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 9.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (app.todayUsageMinutes >= 30) WarningAmber else theme.textMuted,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 5.dp)
                    .testTag("launcher_wheel_usage_${app.packageName}")
            )
        } else if (!isBlocked && app.isException) {
            Text(
                text = stringResource(R.string.apps_badge_exempt),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.5.sp
                ),
                color = SafeEmerald.copy(alpha = 0.80f),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 5.dp)
            )
        }

        // Bottom-right pin indicator
        if (app.isPinnedFavorite) {
            Icon(
                imageVector = Icons.Filled.PushPin,
                contentDescription = null,
                tint = Color(0xFFD99A4E),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 5.dp)
                    .size(11.dp)
            )
        }
    }
}
