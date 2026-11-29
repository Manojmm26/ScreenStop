package com.example.launcher

import android.view.HapticFeedbackConstants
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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

@OptIn(ExperimentalFoundationApi::class)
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
    val behavior = remember(currentTheme) { currentTheme.behaviorProfile() }
    val listState = rememberLazyListState()
    val snapFlingBehavior = rememberThemeSnapFlingBehavior(
        listState = listState,
        theme = currentTheme
    )
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val localDensity = LocalDensity.current
    val itemHeightPx = with(localDensity) { behavior.itemHeight.toPx() }
    val swipeThresholdPx = with(localDensity) { 56.dp.toPx() }

    val shaderRenderer = remember { WheelThemeRenderer() }
    val sparkEngine = remember { WheelSparkEngine() }
    val latestTheme by rememberUpdatedState(currentTheme)
    val latestBehavior by rememberUpdatedState(behavior)

    // Live GPU shader, motion & particle state (read strictly in Canvas/graphicsLayer scopes — zero recompositions)
    var drumSizePx by remember { mutableStateOf(IntSize.Zero) }
    var shaderTimeSeconds by remember { mutableFloatStateOf(0f) }
    var spinEnergy by remember { mutableFloatStateOf(0f) }
    var snapPulse by remember { mutableFloatStateOf(0f) }
    var scrollPhase by remember { mutableFloatStateOf(0f) }
    var particleFrameTick by remember { mutableLongStateOf(0L) }
    var lastScrollDown by remember { mutableStateOf(true) }
    var themeSlideDirection by remember { mutableIntStateOf(1) }
    val swipeOffsetX = remember { Animatable(0f) }

    fun switchTheme(nextTheme: WheelPickerTheme, direction: Int) {
        if (nextTheme == currentTheme) return
        themeSlideDirection = direction
        view.performHapticFeedback(nextTheme.behaviorProfile().detentHaptic)
        snapPulse = 1f
        if (drumSizePx.width > 0 && drumSizePx.height > 0) {
            sparkEngine.emitThemeSwitchBurst(
                viewportWidth = drumSizePx.width.toFloat(),
                viewportHeight = drumSizePx.height.toFloat(),
                theme = nextTheme
            )
        }
        onSelectTheme(nextTheme)
    }

    // Reset wheel to top whenever the filtered list changes significantly (e.g., typing a search query)
    val listSignature = remember(apps) {
        apps.firstOrNull()?.packageName to apps.size
    }
    LaunchedEffect(listSignature) {
        if (apps.isNotEmpty() && listState.firstVisibleItemIndex != 0) {
            listState.scrollToItem(0)
        }
    }

    val centeredIndex by remember(listState, apps) {
        derivedStateOf {
            resolveCenteredIndex(listState, apps.size)
        }
    }

    val focusedApp = apps.getOrNull(centeredIndex)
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

    // Native refresh-rate frame loop: drives AGSL shaders, measures real scroll velocity, & steps physics sparks
    LaunchedEffect(itemHeightPx) {
        var lastNanos = 0L
        var prevScrollPosPx =
            listState.firstVisibleItemIndex * itemHeightPx + listState.firstVisibleItemScrollOffset
        var wasScrolling = false

        while (isActive) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) {
                    0.016f
                } else {
                    ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastNanos = frameNanos
                shaderTimeSeconds += dt

                val currentScrollPosPx =
                    listState.firstVisibleItemIndex * itemHeightPx + listState.firstVisibleItemScrollOffset
                val deltaPx = currentScrollPosPx - prevScrollPosPx
                prevScrollPosPx = currentScrollPosPx

                val velocityPxPerSec = deltaPx / dt
                if (abs(deltaPx) > 0.5f) {
                    lastScrollDown = deltaPx > 0f
                    scrollPhase += deltaPx * 0.028f
                }

                val instantEnergy = (abs(velocityPxPerSec) / 1800f).coerceIn(0f, 1.6f)
                spinEnergy = if (instantEnergy > spinEnergy) {
                    spinEnergy + (instantEnergy - spinEnergy) * 0.45f
                } else {
                    (spinEnergy - dt * 2.1f).coerceAtLeast(0f)
                }

                // Emit continuous rim shear particles when spinning quickly
                if (abs(velocityPxPerSec) > 420f && drumSizePx.width > 0) {
                    sparkEngine.emitSpinShearSparks(
                        viewportWidth = drumSizePx.width.toFloat(),
                        viewportHeight = drumSizePx.height.toFloat(),
                        velocityPxPerSec = velocityPxPerSec,
                        accentColor = activeAccent,
                        theme = latestTheme
                    )
                }

                // Detect snap-settle when fling/drag ends + optional theme-specific heavy settle haptic
                val scrollingNow = listState.isScrollInProgress
                if (wasScrolling && !scrollingNow && drumSizePx.width > 0) {
                    snapPulse = 0.95f
                    latestBehavior.settleHaptic?.let { settleCode ->
                        view.performHapticFeedback(settleCode)
                    }
                    sparkEngine.emitSnapFlare(
                        viewportWidth = drumSizePx.width.toFloat(),
                        viewportHeight = drumSizePx.height.toFloat(),
                        accentColor = activeAccent,
                        theme = latestTheme
                    )
                }
                wasScrolling = scrollingNow

                snapPulse = (snapPulse - dt * 2.8f).coerceAtLeast(0f)
                sparkEngine.step(dtSeconds = dt, spinEnergy = spinEnergy, theme = latestTheme)
                particleFrameTick = frameNanos
            }
        }
    }

    // Per-theme tactile haptic + directional detent spark burst every time a new app ticks into focus
    var previousTickIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(centeredIndex, apps.size) {
        if (apps.isNotEmpty() && previousTickIndex != -1 && centeredIndex != previousTickIndex) {
            val movingDown = centeredIndex > previousTickIndex
            view.performHapticFeedback(latestBehavior.detentHaptic)
            snapPulse = 1f
            if (drumSizePx.width > 0 && drumSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = drumSizePx.width.toFloat(),
                    viewportHeight = drumSizePx.height.toFloat(),
                    spinIntensity = (0.55f + spinEnergy).coerceIn(0.55f, 1.8f),
                    scrollingDown = movingDown,
                    accentColor = targetAccent,
                    theme = latestTheme
                )
            }
        }
        previousTickIndex = centeredIndex
    }

    // Dynamic A-Z index mapping for quick thumb scrubbing
    val alphabetSections = remember(apps) {
        val map = LinkedHashMap<Char, Int>()
        apps.forEachIndexed { index, app ->
            val first = app.displayLabel.trim().firstOrNull()?.uppercaseChar()
            val key = if (first != null && first in 'A'..'Z') first else '#'
            if (key !in map) {
                map[key] = index
            }
        }
        map.entries.map { it.key to it.value }
    }
    val activeLetter = remember(focusedApp) {
        val first = focusedApp?.displayLabel?.trim()?.firstOrNull()?.uppercaseChar()
        if (first != null && first in 'A'..'Z') first else '#'
    }
    var scrubbingLetter by remember { mutableStateOf<Char?>(null) }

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
        // Swipeable 5-Variation Theme Switcher Bar + Position Counter
        WheelThemeSwitcherBar(
            theme = currentTheme,
            activeAccent = activeAccent,
            slideDirection = themeSlideDirection,
            itemPosition = (centeredIndex + 1).coerceIn(1, apps.size),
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
                                dragAccum <= -swipeThresholdPx * 0.7f -> switchTheme(currentTheme.next(), 1)
                                dragAccum >= swipeThresholdPx * 0.7f -> switchTheme(currentTheme.previous(), -1)
                            }
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f }
                    )
                }
        )

        // Main 5-Variation 3D Motion Viewport + Reactive Particle Engine + Ergonomic Scrubber
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("launcher_wheel_container")
        ) {
            val viewportHeight = maxHeight
            val verticalPadding = ((viewportHeight - behavior.itemHeight) / 2f).coerceAtLeast(0.dp)
            val showScrubber = alphabetSections.size >= 4 && viewportHeight >= 240.dp
            val scrubberPadding = if (showScrubber) 34.dp else 0.dp
            val drumStartPad = if (behavior.scrubberOnLeft) scrubberPadding else 0.dp
            val drumEndPad = if (behavior.scrubberOnLeft) 0.dp else scrubberPadding

            // Swipeable Drum Surface (horizontal swipe switches variation without conflicting with vertical scroll)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = drumStartPad, end = drumEndPad)
                    .pointerInput(currentTheme, swipeThresholdPx) {
                        var dragAccum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccum += dragAmount
                                scope.launch {
                                    swipeOffsetX.snapTo((dragAccum * 0.16f).coerceIn(-36f, 36f))
                                }
                            },
                            onDragEnd = {
                                when {
                                    dragAccum <= -swipeThresholdPx -> switchTheme(currentTheme.next(), 1)
                                    dragAccum >= swipeThresholdPx -> switchTheme(currentTheme.previous(), -1)
                                }
                                dragAccum = 0f
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onDragCancel = {
                                dragAccum = 0f
                                scope.launch {
                                    swipeOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                }
                            }
                        )
                    }
                    .graphicsLayer {
                        translationX = swipeOffsetX.value
                    }
            ) {
                // Layer 0: Bespoke Theme Backdrop Artwork with center obsidian readability scrim
                WheelThemeBackdropArtwork(
                    theme = currentTheme,
                    modifier = Modifier.fillMaxSize()
                )

                // Layer 1: GPU AGSL Theme Shader & Ornamental Frame / Orbital Arc / Bio-Spine / Gear Racks
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { drumSizePx = it }
                ) {
                    shaderRenderer.drawDrumBackdrop(
                        scope = this,
                        theme = currentTheme,
                        timeSeconds = shaderTimeSeconds,
                        spinEnergy = spinEnergy,
                        scrollPhase = scrollPhase,
                        accentColor = activeAccent
                    )
                }

                // Layer 2: Theme-Specific Center Reticle Lens & Brackets (hugs each theme's exact itemHeight)
                Canvas(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .height(behavior.itemHeight + 10.dp)
                ) {
                    shaderRenderer.drawReticleFrame(
                        scope = this,
                        theme = currentTheme,
                        timeSeconds = shaderTimeSeconds,
                        spinEnergy = spinEnergy,
                        snapPulse = snapPulse,
                        accentColor = activeAccent
                    )
                }

                // Layer 3: Theme-Specific 3D Motion LazyColumn
                LazyColumn(
                    state = listState,
                    flingBehavior = snapFlingBehavior,
                    contentPadding = PaddingValues(vertical = verticalPadding),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .testTag("launcher_drawer_list")
                ) {
                    itemsIndexed(
                        items = apps,
                        key = { _, app -> app.packageName }
                    ) { index, app ->
                        val isCentered = index == centeredIndex
                        val isLocked = app.isDetoxLocked(nowMillis)
                        val isDeepWorkRestricted = !isLocked && app.isRestrictedByDeepWork(settings, nowMillis)
                        val remaining = (app.blockedUntilMillis ?: 0L) - nowMillis

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(behavior.itemHeight)
                                .graphicsLayer {
                                    val layoutInfo = listState.layoutInfo
                                    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                    if (itemInfo != null) {
                                        val viewportCenter =
                                            (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                        val halfSpan =
                                            ((layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2f)
                                                .coerceAtLeast(1f)
                                        val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                        val normalized = ((itemCenter - viewportCenter) / halfSpan)
                                            .coerceIn(-1.25f, 1.25f)

                                        // Read live time only for variations that breathe / float so static themes skip idle redraws
                                        val animTime = if (
                                            currentTheme == WheelPickerTheme.BIOPUNK_ORGANIC ||
                                            currentTheme == WheelPickerTheme.COSMIC_VOID
                                        ) {
                                            shaderTimeSeconds
                                        } else {
                                            0f
                                        }

                                        applyTheme3DMotion(
                                            theme = currentTheme,
                                            normalized = normalized,
                                            isCentered = isCentered,
                                            index = index,
                                            timeSeconds = animTime,
                                            snapPulse = snapPulse,
                                            spinEnergy = spinEnergy,
                                            lastScrollDown = lastScrollDown
                                        )
                                    }
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = {
                                        if (isCentered) {
                                            onLaunchApp(app)
                                        } else {
                                            scope.launch {
                                                listState.animateScrollToItem(index)
                                            }
                                        }
                                    },
                                    onLongClick = { onLongPressApp(app) }
                                )
                                .testTag("launcher_wheel_item_${app.packageName}")
                        ) {
                            WheelThemeAppItemContent(
                                theme = currentTheme,
                                index = index,
                                app = app,
                                isCentered = isCentered,
                                isLocked = isLocked,
                                isDeepWorkRestricted = isDeepWorkRestricted,
                                remainingLockMillis = remaining,
                                activeAccent = activeAccent
                            )
                        }
                    }
                }

                // Layer 4: Top & Bottom Obsidian Vignette Fades
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height((viewportHeight * 0.22f).coerceAtLeast(36.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianCanvas,
                                    ObsidianCanvas.copy(alpha = 0.72f),
                                    Color.Transparent
                                )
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
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianCanvas.copy(alpha = 0.72f),
                                    ObsidianCanvas
                                )
                            )
                        )
                )

                // Layer 5: Foreground Additive GPU Spark / Ember / Comet / Spore / Steam Overlay
                Canvas(
                    modifier = Modifier.fillMaxSize()
                ) {
                    @Suppress("UNUSED_VARIABLE")
                    val frame = particleFrameTick
                    sparkEngine.draw(
                        scope = this,
                        accentColor = activeAccent,
                        spinEnergy = spinEnergy,
                        theme = currentTheme
                    )
                }
            }

            // Layer 6: Theme-Matched Quick-Jump Scrubber Rail (Left-side for Grimoire, Right-side for others)
            if (showScrubber) {
                WheelThemeScrubberRail(
                    theme = currentTheme,
                    sections = alphabetSections,
                    activeLetter = scrubbingLetter ?: activeLetter,
                    accentColor = activeAccent,
                    onJumpToSection = { letter, targetIndex ->
                        if (scrubbingLetter != letter) {
                            scrubbingLetter = letter
                            view.performHapticFeedback(latestBehavior.detentHaptic)
                            snapPulse = 1f
                            if (drumSizePx.width > 0 && drumSizePx.height > 0) {
                                sparkEngine.emitDetentSparks(
                                    viewportWidth = drumSizePx.width.toFloat(),
                                    viewportHeight = drumSizePx.height.toFloat(),
                                    spinIntensity = 1.25f,
                                    scrollingDown = lastScrollDown,
                                    accentColor = activeAccent,
                                    theme = latestTheme
                                )
                            }
                            scope.launch {
                                listState.scrollToItem(targetIndex)
                            }
                        }
                    },
                    onScrubEnd = { scrubbingLetter = null },
                    modifier = Modifier
                        .align(if (behavior.scrubberOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .fillMaxHeight(0.86f)
                        .width(30.dp)
                        .testTag("launcher_alphabet_scrubber")
                )
            }

            // Floating HUD Letter Bubble while scrubbing A-Z (mirrors left/right rail placement)
            androidx.compose.animation.AnimatedVisibility(
                visible = scrubbingLetter != null,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(if (behavior.scrubberOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(
                        start = if (behavior.scrubberOnLeft) 44.dp else 0.dp,
                        end = if (behavior.scrubberOnLeft) 0.dp else 44.dp
                    )
            ) {
                Surface(
                    color = ObsidianCanvas.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, activeAccent)
                ) {
                    Text(
                        text = (scrubbingLetter ?: activeLetter).toString(),
                        style = TextStyle(
                            fontFamily = currentTheme.fontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            shadow = Shadow(
                                color = activeAccent.copy(alpha = 0.9f),
                                offset = Offset.Zero,
                                blurRadius = 18f
                            )
                        ),
                        color = currentTheme.textPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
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
                onLaunchApp = onLaunchApp,
                onLongPressApp = onLongPressApp
            )
        }
    }
}

private fun resolveCenteredIndex(listState: LazyListState, itemCount: Int): Int {
    if (itemCount <= 0) return 0
    val layoutInfo = listState.layoutInfo
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) {
        return listState.firstVisibleItemIndex.coerceIn(0, itemCount - 1)
    }
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    val closest = visibleItems.minByOrNull { item ->
        val itemCenter = item.offset + item.size / 2f
        abs(itemCenter - viewportCenter)
    }
    return (closest?.index ?: listState.firstVisibleItemIndex).coerceIn(0, itemCount - 1)
}
