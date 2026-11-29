package com.example.launcher

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.ZincMuted
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Pure helper preserving the focused app across mode switches and background list refreshes,
 * while resetting cleanly to 0 if a search filter removes the previously focused app.
 */
internal fun resolvePreservedFocusIndex(
    apps: List<InstalledAppInfo>,
    previousPackageName: String?,
    fallbackIndex: Int = 0
): Int {
    if (apps.isEmpty()) return 0
    if (previousPackageName != null) {
        val exact = apps.indexOfFirst { it.packageName == previousPackageName }
        if (exact >= 0) return exact
        return 0
    }
    return fallbackIndex.coerceIn(0, apps.lastIndex)
}

/**
 * Multi-mode All Apps Picker hosting 5 genuinely different interaction mechanics:
 * 1. CYBER HOLO      — Vertical 3D Cylindrical Glass Drum
 * 2. GRIMOIRE        — 360° Rotary Arcane Astrolabe Dial (polar angle thumb spin)
 * 3. COSMIC VOID     — 2D Free-Pan Constellation Star-Chart (X/Y galaxy navigation)
 * 4. BIOPUNK         — Direct-Touch Cellular Petri Hive (fisheye swell + neural tendrils)
 * 5. STEAM-DECO      — Horizontal Brass Axle Tumbler + Mechanical Ratchet Paddles & Telegraph Keys
 *
 * Owns a single native-refresh-rate [WheelModeClock] so all 5 modes share one `withFrameNanos`
 * loop, never double-step [WheelSparkEngine] during crossfades, and preserve the focused app
 * seamlessly when switching between modes.
 */
@Composable
fun MinimalistWheelAppPicker(
    apps: List<InstalledAppInfo>,
    settings: GuardSettings,
    nowMillis: Long,
    currentTheme: WheelPickerTheme,
    onSelectTheme: (WheelPickerTheme) -> Unit,
    onFocusedAppChanged: (InstalledAppInfo?) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onLongPressApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 48.dp.toPx() }

    val shaderRenderer = remember { WheelThemeRenderer() }
    val sparkEngine = remember { WheelSparkEngine() }
    val clock = remember { WheelModeClock() }
    val hapticEngine = rememberWheelHapticEngine()
    val latestTheme by rememberUpdatedState(currentTheme)

    // Single unified native-refresh-rate clock driving shaders, energy decay, and particles
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                clock.stepFrame(
                    dt = dt,
                    frameNanos = frameNanos,
                    sparkEngine = sparkEngine,
                    theme = latestTheme
                )
            }
        }
    }

    var themeSlideDirection by remember { mutableIntStateOf(1) }
    var focusedPackageName by remember { mutableStateOf<String?>(null) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    var arenaSizePx by remember { mutableStateOf(IntSize.Zero) }

    // Preserve focused app across list updates; reset cleanly when search filters it out
    val safeFocusedIndex = remember(apps, focusedIndex, focusedPackageName) {
        val currentAtIdx = apps.getOrNull(focusedIndex)
        if (currentAtIdx != null && (focusedPackageName == null || currentAtIdx.packageName == focusedPackageName)) {
            focusedIndex
        } else {
            resolvePreservedFocusIndex(apps, focusedPackageName, focusedIndex)
        }
    }
    LaunchedEffect(apps, safeFocusedIndex) {
        if (focusedIndex != safeFocusedIndex) {
            focusedIndex = safeFocusedIndex
        }
        focusedPackageName = apps.getOrNull(safeFocusedIndex)?.packageName
    }

    val focusedApp = apps.getOrNull(safeFocusedIndex)
    val focusedBlocked = focusedApp != null && (
        focusedApp.isDetoxLocked(nowMillis) ||
            focusedApp.isRestrictedByDeepWork(settings, nowMillis)
        )

    val targetAccent = currentTheme.resolveFocusedAccent(focusedApp, focusedBlocked)
    val activeAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 220),
        label = "wheelThemeAccent"
    )

    LaunchedEffect(focusedApp) {
        onFocusedAppChanged(focusedApp)
    }

    fun updateFocusedFromMode(mode: WheelPickerTheme, newIndex: Int) {
        if (mode != latestTheme || apps.isEmpty()) return
        val clamped = newIndex.coerceIn(0, apps.lastIndex)
        focusedIndex = clamped
        focusedPackageName = apps[clamped].packageName
    }

    fun handleLaunchWithHaptics(app: InstalledAppInfo) {
        val blocked = app.isDetoxLocked(nowMillis) || app.isRestrictedByDeepWork(settings, nowMillis)
        hapticEngine.play(
            theme = latestTheme,
            event = if (blocked) WheelHapticEvent.BLOCKED else WheelHapticEvent.ACTIVATE,
            view = view
        )
        onLaunchApp(app)
    }

    fun switchTheme(nextTheme: WheelPickerTheme, direction: Int) {
        if (nextTheme == currentTheme) return
        themeSlideDirection = direction
        hapticEngine.play(
            theme = nextTheme,
            event = WheelHapticEvent.MODE_ENTER,
            view = view
        )
        clock.triggerSnapPulse(amount = 0.85f, energyBoost = 0.45f)
        if (arenaSizePx.width > 0 && arenaSizePx.height > 0) {
            sparkEngine.emitThemeSwitchBurst(
                viewportWidth = arenaSizePx.width.toFloat(),
                viewportHeight = arenaSizePx.height.toFloat(),
                theme = nextTheme
            )
        }
        onSelectTheme(nextTheme)
    }

    if (apps.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("launcher_wheel_empty"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.launcher_wheel_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = ZincMuted
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Always-accessible Swipeable Mode Switcher Bar (< Mode · Mechanic > + 5 interactive dots)
        WheelThemeSwitcherBar(
            theme = currentTheme,
            activeAccent = activeAccent,
            slideDirection = themeSlideDirection,
            itemPosition = (safeFocusedIndex + 1).coerceIn(1, apps.size),
            totalCount = apps.size,
            onPreviousTheme = { switchTheme(currentTheme.previous(), -1) },
            onNextTheme = { switchTheme(currentTheme.next(), 1) },
            onSelectTheme = { picked ->
                switchTheme(picked, if (picked.ordinal >= currentTheme.ordinal) 1 else -1)
            },
            modifier = Modifier
                .padding(bottom = 4.dp)
                .pointerInput(currentTheme, swipeThresholdPx) {
                    var dragAccum = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                        onDragEnd = {
                            when {
                                dragAccum <= -swipeThresholdPx -> switchTheme(currentTheme.next(), 1)
                                dragAccum >= swipeThresholdPx -> switchTheme(currentTheme.previous(), -1)
                            }
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f }
                    )
                }
        )

        // Active Mode Viewport — 5 Completely Different Interactive Mechanics
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { arenaSizePx = it }
                .testTag("launcher_wheel_container")
        ) {
            Crossfade(
                targetState = currentTheme,
                animationSpec = tween(durationMillis = 240),
                label = "wheelInteractionMode"
            ) { mode ->
                when (mode) {
                    WheelPickerTheme.HOLO_CYBER -> CyberHoloVerticalDrumMode(
                        apps = apps,
                        settings = settings,
                        nowMillis = nowMillis,
                        initialFocusedIndex = safeFocusedIndex,
                        activeAccent = activeAccent,
                        clock = clock,
                        hapticEngine = hapticEngine,
                        shaderRenderer = shaderRenderer,
                        sparkEngine = sparkEngine,
                        onSwipeSwitchTheme = { dir ->
                            switchTheme(if (dir > 0) mode.next() else mode.previous(), dir)
                        },
                        onFocusedIndexChanged = { updateFocusedFromMode(mode, it) },
                        onLaunchApp = ::handleLaunchWithHaptics,
                        onLongPressApp = onLongPressApp
                    )

                    WheelPickerTheme.GRIMOIRE_OCCULT -> GrimoireRotaryAstrolabeMode(
                        apps = apps,
                        settings = settings,
                        nowMillis = nowMillis,
                        initialFocusedIndex = safeFocusedIndex,
                        activeAccent = activeAccent,
                        clock = clock,
                        hapticEngine = hapticEngine,
                        shaderRenderer = shaderRenderer,
                        sparkEngine = sparkEngine,
                        onFocusedIndexChanged = { updateFocusedFromMode(mode, it) },
                        onLaunchApp = ::handleLaunchWithHaptics,
                        onLongPressApp = onLongPressApp
                    )

                    WheelPickerTheme.COSMIC_VOID -> CosmicStarChartMode(
                        apps = apps,
                        settings = settings,
                        nowMillis = nowMillis,
                        initialFocusedIndex = safeFocusedIndex,
                        activeAccent = activeAccent,
                        clock = clock,
                        hapticEngine = hapticEngine,
                        shaderRenderer = shaderRenderer,
                        sparkEngine = sparkEngine,
                        onFocusedIndexChanged = { updateFocusedFromMode(mode, it) },
                        onLaunchApp = ::handleLaunchWithHaptics,
                        onLongPressApp = onLongPressApp
                    )

                    WheelPickerTheme.BIOPUNK_ORGANIC -> BiopunkCellularHiveMode(
                        apps = apps,
                        settings = settings,
                        nowMillis = nowMillis,
                        initialFocusedIndex = safeFocusedIndex,
                        activeAccent = activeAccent,
                        clock = clock,
                        hapticEngine = hapticEngine,
                        shaderRenderer = shaderRenderer,
                        sparkEngine = sparkEngine,
                        onFocusedIndexChanged = { updateFocusedFromMode(mode, it) },
                        onLaunchApp = ::handleLaunchWithHaptics,
                        onLongPressApp = onLongPressApp
                    )

                    WheelPickerTheme.STEAM_DIESEL -> SteamDecoHorizontalAxleMode(
                        apps = apps,
                        settings = settings,
                        nowMillis = nowMillis,
                        initialFocusedIndex = safeFocusedIndex,
                        activeAccent = activeAccent,
                        clock = clock,
                        hapticEngine = hapticEngine,
                        shaderRenderer = shaderRenderer,
                        sparkEngine = sparkEngine,
                        onFocusedIndexChanged = { updateFocusedFromMode(mode, it) },
                        onLaunchApp = ::handleLaunchWithHaptics,
                        onLongPressApp = onLongPressApp
                    )
                }
            }
        }

        // Theme-Matched Bottom Launch Dock
        if (focusedApp != null) {
            Spacer(modifier = Modifier.height(8.dp))
            WheelThemeLaunchDock(
                theme = currentTheme,
                focusedApp = focusedApp,
                settings = settings,
                nowMillis = nowMillis,
                activeAccent = activeAccent,
                onLaunchApp = ::handleLaunchWithHaptics,
                onLongPressApp = onLongPressApp
            )
        }
    }
}

/**
 * Variation 1 — CYBER HOLO:
 * Signature Vertical 3D Cylindrical Glass Drum with laser scanline reticle, right-edge A-Z
 * scrubber rail, electric rim sparks, and horizontal-swipe shortcut to switch modes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CyberHoloVerticalDrumMode(
    apps: List<InstalledAppInfo>,
    settings: GuardSettings,
    nowMillis: Long,
    initialFocusedIndex: Int,
    activeAccent: Color,
    clock: WheelModeClock,
    hapticEngine: WheelHapticEngine,
    shaderRenderer: WheelThemeRenderer,
    sparkEngine: WheelSparkEngine,
    onSwipeSwitchTheme: (Int) -> Unit,
    onFocusedIndexChanged: (Int) -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onLongPressApp: (InstalledAppInfo) -> Unit
) {
    val theme = WheelPickerTheme.HOLO_CYBER
    val behavior = remember { theme.behaviorProfile() }
    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val snapFlingBehavior = rememberThemeSnapFlingBehavior(listState = listState, theme = theme)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val itemHeightPx = with(density) { behavior.itemHeight.toPx() }
    val swipeThresholdPx = with(density) { 56.dp.toPx() }
    val latestAccent by rememberUpdatedState(activeAccent)

    var drumSizePx by remember { mutableStateOf(IntSize.Zero) }
    var lastScrollDown by remember { mutableStateOf(true) }
    val swipeOffsetX = remember { Animatable(0f) }

    // Reset to top only when search query filters the list
    val listSig = remember(apps) { apps.firstOrNull()?.packageName to apps.size }
    var initializedSig by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    LaunchedEffect(listSig) {
        if (initializedSig != null && initializedSig != listSig && apps.isNotEmpty()) {
            listState.scrollToItem(0)
        }
        initializedSig = listSig
    }

    val centeredIndex by remember(listState, apps) {
        derivedStateOf { resolveVerticalCenteredIndex(listState, apps.size) }
    }
    LaunchedEffect(centeredIndex, apps.size) {
        onFocusedIndexChanged(centeredIndex)
    }

    var prevTick by remember { mutableIntStateOf(-1) }
    LaunchedEffect(centeredIndex, apps.size) {
        if (apps.isNotEmpty() && prevTick != -1 && centeredIndex != prevTick) {
            val movingDown = centeredIndex > prevTick
            lastScrollDown = movingDown
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = (0.85f + clock.spinEnergy * 0.25f).coerceIn(0.85f, 1.25f)
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.22f)
            if (drumSizePx.width > 0 && drumSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = drumSizePx.width.toFloat(),
                    viewportHeight = drumSizePx.height.toFloat(),
                    spinIntensity = (0.55f + clock.spinEnergy).coerceIn(0.55f, 1.8f),
                    scrollingDown = movingDown,
                    accentColor = latestAccent,
                    theme = theme
                )
            }
        }
        prevTick = centeredIndex
    }

    // Observe vertical scroll via snapshotFlow — drives the shared WheelModeClock without a 2nd frame loop
    LaunchedEffect(listState, itemHeightPx) {
        var prevPos = listState.firstVisibleItemIndex * itemHeightPx + listState.firstVisibleItemScrollOffset
        var prevTimeNs = System.nanoTime()
        var wasScrolling = false

        snapshotFlow {
            (listState.firstVisibleItemIndex * itemHeightPx + listState.firstVisibleItemScrollOffset) to
                listState.isScrollInProgress
        }.collect { (curPos, scrollingNow) ->
            val nowNs = System.nanoTime()
            val dt = ((nowNs - prevTimeNs) / 1_000_000_000f).coerceIn(0.008f, 0.1f)
            val deltaPx = curPos - prevPos
            prevPos = curPos
            prevTimeNs = nowNs

            if (abs(deltaPx) > 0.5f) {
                lastScrollDown = deltaPx > 0f
                val vel = deltaPx / dt
                clock.injectMotion(
                    instantEnergy = (abs(vel) / 1800f).coerceIn(0f, 1.6f),
                    phaseDelta = deltaPx * 0.028f
                )
                if (abs(vel) > 420f && drumSizePx.width > 0) {
                    sparkEngine.emitSpinShearSparks(
                        viewportWidth = drumSizePx.width.toFloat(),
                        viewportHeight = drumSizePx.height.toFloat(),
                        velocityPxPerSec = vel,
                        accentColor = latestAccent,
                        theme = theme
                    )
                }
            }

            if (wasScrolling && !scrollingNow && drumSizePx.width > 0) {
                clock.triggerSnapPulse(0.9f)
                hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                sparkEngine.emitSnapFlare(
                    viewportWidth = drumSizePx.width.toFloat(),
                    viewportHeight = drumSizePx.height.toFloat(),
                    accentColor = latestAccent,
                    theme = theme
                )
            }
            wasScrolling = scrollingNow
        }
    }

    val alphabetSections = remember(apps) { buildAlphabetIndex(apps) }
    val focusedApp = apps.getOrNull(centeredIndex)
    val activeLetter = remember(focusedApp) { firstAlphabetKey(focusedApp) }
    var scrubbingLetter by remember { mutableStateOf<Char?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        val verticalPadding = ((viewportHeight - behavior.itemHeight) / 2f).coerceAtLeast(0.dp)
        val showScrubber = alphabetSections.size >= 4 && viewportHeight >= 240.dp
        val scrubberEndPad = if (showScrubber) 34.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(end = scrubberEndPad)
                .pointerInput(swipeThresholdPx) {
                    var dragAccum = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccum += dragAmount
                            scope.launch {
                                swipeOffsetX.snapTo((dragAccum * 0.16f).coerceIn(-34f, 34f))
                            }
                        },
                        onDragEnd = {
                            when {
                                dragAccum <= -swipeThresholdPx -> onSwipeSwitchTheme(1)
                                dragAccum >= swipeThresholdPx -> onSwipeSwitchTheme(-1)
                            }
                            dragAccum = 0f
                            scope.launch {
                                swipeOffsetX.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        },
                        onDragCancel = {
                            dragAccum = 0f
                            scope.launch { swipeOffsetX.animateTo(0f) }
                        }
                    )
                }
                .graphicsLayer { translationX = swipeOffsetX.value }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { drumSizePx = it }
            ) {
                shaderRenderer.drawThemeShaderBackdrop(
                    scope = this,
                    theme = theme,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    scrollPhase = clock.scrollPhase,
                    accentColor = activeAccent
                )
            }

            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(behavior.itemHeight + 10.dp)
            ) {
                shaderRenderer.drawHoloReticle(
                    scope = this,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    snapPulse = clock.snapPulse,
                    accentColor = activeAccent
                )
            }

            LazyColumn(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(vertical = verticalPadding),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .testTag("launcher_drawer_list")
            ) {
                itemsIndexed(items = apps, key = { _, app -> app.packageName }) { index, app ->
                    val isCentered = index == centeredIndex
                    val isLocked = app.isDetoxLocked(nowMillis)
                    val isDeepWork = !isLocked && app.isRestrictedByDeepWork(settings, nowMillis)
                    val remaining = (app.blockedUntilMillis ?: 0L) - nowMillis

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(behavior.itemHeight)
                            .graphicsLayer {
                                val layoutInfo = listState.layoutInfo
                                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                if (itemInfo != null) {
                                    val vpCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                    val halfSpan = ((layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2f)
                                        .coerceAtLeast(1f)
                                    val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                    val normalized = ((itemCenter - vpCenter) / halfSpan).coerceIn(-1.25f, 1.25f)
                                    applyCyberHoloCylinderTransform(normalized)
                                }
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = {
                                    if (isCentered) onLaunchApp(app)
                                    else scope.launch { listState.animateScrollToItem(index) }
                                },
                                onLongClick = { onLongPressApp(app) }
                            )
                            .testTag("launcher_wheel_item_${app.packageName}")
                    ) {
                        HoloCyberDrumRow(
                            index = index,
                            app = app,
                            isCentered = isCentered,
                            isLocked = isLocked,
                            isDeepWorkRestricted = isDeepWork,
                            remainingLockMillis = remaining,
                            activeAccent = activeAccent
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height((viewportHeight * 0.22f).coerceAtLeast(36.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianCanvas, ObsidianCanvas.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((viewportHeight * 0.22f).coerceAtLeast(36.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, ObsidianCanvas.copy(alpha = 0.72f), ObsidianCanvas)
                        )
                    )
            )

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

        if (showScrubber) {
            HoloAlphabetScrubberRail(
                sections = alphabetSections,
                activeLetter = scrubbingLetter ?: activeLetter,
                accentColor = activeAccent,
                onJumpToSection = { letter, targetIndex ->
                    if (scrubbingLetter != letter) {
                        scrubbingLetter = letter
                        hapticEngine.play(
                            theme = theme,
                            event = WheelHapticEvent.DETENT,
                            view = view,
                            intensity = 1.15f
                        )
                        clock.triggerSnapPulse(amount = 1f, energyBoost = 0.35f)
                        if (drumSizePx.width > 0 && drumSizePx.height > 0) {
                            sparkEngine.emitDetentSparks(
                                viewportWidth = drumSizePx.width.toFloat(),
                                viewportHeight = drumSizePx.height.toFloat(),
                                spinIntensity = 1.25f,
                                scrollingDown = lastScrollDown,
                                accentColor = latestAccent,
                                theme = theme
                            )
                        }
                        scope.launch { listState.scrollToItem(targetIndex) }
                    }
                },
                onScrubEnd = { scrubbingLetter = null },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight(0.86f)
                    .width(30.dp)
                    .testTag("launcher_alphabet_scrubber")
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = scrubbingLetter != null,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 44.dp)
        ) {
            Surface(
                color = ObsidianCanvas.copy(alpha = 0.92f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, activeAccent)
            ) {
                Text(
                    text = (scrubbingLetter ?: activeLetter).toString(),
                    style = TextStyle(
                        fontFamily = theme.fontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        shadow = Shadow(activeAccent.copy(alpha = 0.9f), Offset.Zero, 18f)
                    ),
                    color = theme.textPrimary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }
}

private fun resolveVerticalCenteredIndex(listState: LazyListState, itemCount: Int): Int {
    if (itemCount <= 0) return 0
    val layoutInfo = listState.layoutInfo
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) return listState.firstVisibleItemIndex.coerceIn(0, itemCount - 1)
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    val closest = visibleItems.minByOrNull { item ->
        val itemCenter = item.offset + item.size / 2f
        abs(itemCenter - viewportCenter)
    }
    return (closest?.index ?: listState.firstVisibleItemIndex).coerceIn(0, itemCount - 1)
}
