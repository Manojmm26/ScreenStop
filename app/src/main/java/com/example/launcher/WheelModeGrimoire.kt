package com.example.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardDefaults
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.SignalVermilionDim
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val GRIMOIRE_VISIBLE_SLOTS = 8

/**
 * Pure helper mapping a continuous rotary dial position to the orbiting slots around the
 * 360-degree astrolabe ring (delta 0f sits dead-center at 12 o'clock).
 */
internal fun resolveGrimoireRingSlots(
    virtualIndex: Float,
    itemCount: Int
): List<Pair<Int, Float>> {
    if (itemCount <= 0) return emptyList()
    val visibleCount = min(GRIMOIRE_VISIBLE_SLOTS, itemCount)
    val base = floor(virtualIndex.toDouble()).toInt()
    val frac = virtualIndex - base
    val halfBefore = (visibleCount - 1) / 2
    val halfAfter = visibleCount - 1 - halfBefore
    val result = ArrayList<Pair<Int, Float>>(visibleCount)
    for (offset in -halfBefore..halfAfter) {
        val wrapped = ((base + offset) % itemCount + itemCount) % itemCount
        val slotDelta = offset - frac
        result.add(wrapped to slotDelta)
    }
    return result
}

internal fun wrapGrimoireIndex(virtualIndex: Float, itemCount: Int): Int {
    if (itemCount <= 0) return 0
    val rounded = virtualIndex.roundToInt()
    return ((rounded % itemCount) + itemCount) % itemCount
}

/**
 * Variation 2 — GRIMOIRE / OCCULT PUNK:
 * 360° circular rotary Arcane Astrolabe Dial (NO vertical scroll!).
 * Defers continuous angle reads strictly to `Canvas` / `offset` / `graphicsLayer` so spinning
 * at 120fps triggers recompositions only when integer rune slots tick over.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GrimoireRotaryAstrolabeMode(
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
    val theme = WheelPickerTheme.GRIMOIRE_OCCULT
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val localDensity = LocalDensity.current

    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)
    val virtualIndex = remember { Animatable(safeInitial.toFloat()) }
    var dialSizePx by remember { mutableStateOf(IntSize.Zero) }
    var angularVelocity by remember { mutableFloatStateOf(0f) }
    var lastSpinClockwise by remember { mutableStateOf(true) }
    val latestAccent by rememberUpdatedState(activeAccent)

    // Reset only when the filtered list shrinks or changes search query
    val listSig = remember(apps) { apps.firstOrNull()?.packageName to apps.size }
    var initializedSig by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    LaunchedEffect(listSig) {
        if (initializedSig != null && initializedSig != listSig) {
            virtualIndex.snapTo(0f)
        }
        initializedSig = listSig
    }

    // Derived integer states: only recompose when crossing to a new app slot (never at 120fps!)
    val roundedSlot by remember {
        derivedStateOf { virtualIndex.value.roundToInt() }
    }
    val centeredIndex by remember(apps.size) {
        derivedStateOf { wrapGrimoireIndex(virtualIndex.value, apps.size) }
    }
    val baseSlotAnchor by remember(apps.size) {
        derivedStateOf { floor(virtualIndex.value.toDouble()).toInt() }
    }
    val visibleSlots = min(GRIMOIRE_VISIBLE_SLOTS, apps.size).coerceAtLeast(1)
    val halfBefore = (visibleSlots - 1) / 2
    val halfAfter = visibleSlots - 1 - halfBefore
    val slotOffsets = remember(baseSlotAnchor, apps.size) {
        if (apps.isEmpty()) {
            emptyList()
        } else {
            ( -halfBefore..halfAfter ).map { offset ->
                val absSlot = baseSlotAnchor + offset
                val appIdx = ((absSlot % apps.size) + apps.size) % apps.size
                absSlot to appIdx
            }
        }
    }

    val focusedApp = apps.getOrNull(centeredIndex)
    LaunchedEffect(centeredIndex, apps.size) {
        onFocusedIndexChanged(centeredIndex)
    }

    // Weighty carved-stone rotary detent + ember burst on each rune tick
    var prevTickIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(centeredIndex, apps.size) {
        if (apps.isNotEmpty() && prevTickIndex != -1 && centeredIndex != prevTickIndex) {
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = (0.85f + clock.spinEnergy * 0.25f).coerceIn(0.85f, 1.25f)
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.25f)
            if (dialSizePx.width > 0 && dialSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = dialSizePx.width.toFloat(),
                    viewportHeight = dialSizePx.height.toFloat(),
                    spinIntensity = (0.65f + clock.spinEnergy).coerceIn(0.65f, 1.8f),
                    scrollingDown = lastSpinClockwise,
                    accentColor = activeAccent,
                    theme = theme
                )
            }
        }
        prevTickIndex = centeredIndex
    }

    val alphabetSections = remember(apps) { buildAlphabetIndex(apps) }
    val activeLetter = remember(focusedApp) { firstAlphabetKey(focusedApp) }

    fun rotateToTargetAppIndex(targetAppIndex: Int) {
        if (apps.isEmpty()) return
        val cur = virtualIndex.value
        val curMod = ((cur.roundToInt() % apps.size) + apps.size) % apps.size
        var shortest = targetAppIndex - curMod
        if (shortest > apps.size / 2) shortest -= apps.size
        if (shortest < -apps.size / 2) shortest += apps.size
        lastSpinClockwise = shortest >= 0
        clock.injectMotion(instantEnergy = 0.9f, phaseDelta = shortest * 1.4f)
        scope.launch {
            virtualIndex.animateTo(
                targetValue = cur.roundToInt() + shortest.toFloat(),
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 210f)
            )
            hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
            clock.triggerSnapPulse(0.9f)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main Circular Arcane Astrolabe Arena (scales cleanly even when search keyboard is open)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { dialSizePx = it }
                .pointerInput(apps.size) {
                    if (apps.size <= 1) return@pointerInput
                    val slotRad = (2.0 * PI / min(GRIMOIRE_VISIBLE_SLOTS, apps.size)).toFloat()
                    var prevAngle = 0f
                    var lastTimeNs = 0L

                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            prevAngle = atan2(startOffset.y - cy, startOffset.x - cx)
                            lastTimeNs = System.nanoTime()
                            angularVelocity = 0f
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val pos = change.position
                            val currAngle = atan2(pos.y - cy, pos.x - cx)
                            val dTheta = atan2(
                                sin(currAngle - prevAngle).toDouble(),
                                cos(currAngle - prevAngle).toDouble()
                            ).toFloat()
                            prevAngle = currAngle

                            val nowNs = System.nanoTime()
                            val dt = ((nowNs - lastTimeNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                            lastTimeNs = nowNs

                            val deltaIndex = -dTheta / slotRad
                            lastSpinClockwise = deltaIndex >= 0f
                            val instantVel = (deltaIndex / dt).coerceIn(-18f, 18f)
                            angularVelocity = angularVelocity * 0.6f + instantVel * 0.4f

                            clock.injectMotion(
                                instantEnergy = (abs(instantVel) / 7.5f).coerceIn(0f, 1.5f),
                                phaseDelta = deltaIndex * 1.6f
                            )
                            if (abs(instantVel) > 3.0f && dialSizePx.width > 0) {
                                sparkEngine.emitSpinShearSparks(
                                    viewportWidth = dialSizePx.width.toFloat(),
                                    viewportHeight = dialSizePx.height.toFloat(),
                                    velocityPxPerSec = instantVel * 360f,
                                    accentColor = latestAccent,
                                    theme = theme
                                )
                            }

                            scope.launch {
                                virtualIndex.snapTo(virtualIndex.value + deltaIndex)
                            }
                        },
                        onDragEnd = {
                            val coast = (angularVelocity * 0.22f).coerceIn(-5f, 5f)
                            val targetSnap = (virtualIndex.value + coast).roundToInt().toFloat()
                            scope.launch {
                                virtualIndex.animateTo(
                                    targetValue = targetSnap,
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 240f)
                                )
                                hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                                clock.triggerSnapPulse(0.92f)
                                if (dialSizePx.width > 0) {
                                    sparkEngine.emitSnapFlare(
                                        dialSizePx.width.toFloat(),
                                        dialSizePx.height.toFloat(),
                                        latestAccent,
                                        theme
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                virtualIndex.animateTo(
                                    targetValue = virtualIndex.value.roundToInt().toFloat(),
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 240f)
                                )
                            }
                        }
                    )
                }
        ) {
            val compactMode = maxHeight < 250.dp
            val widthPx = with(localDensity) { maxWidth.toPx() }
            val heightPx = with(localDensity) { maxHeight.toPx() }
            val minDim = min(widthPx, heightPx)
            val ringRadiusPx = (minDim * 0.365f).coerceIn(
                with(localDensity) { 54.dp.toPx() },
                with(localDensity) { 155.dp.toPx() }
            )
            val centerX = widthPx * 0.5f
            val centerY = heightPx * 0.5f
            val slotAngleRad = (2.0 * PI / visibleSlots).toFloat()

            // Layer 0: Bespoke Grimoire Rune Artwork Backdrop
            WheelThemeBackdropArtwork(
                theme = theme,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 1: Radial Molten Hearth AGSL Shader + Carved Circular Astrolabe Ring (zero vertical-rail clutter!)
            val runeRingPath = remember { Path() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val vIdx = virtualIndex.value
                shaderRenderer.drawThemeShaderBackdrop(
                    scope = this,
                    theme = theme,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    scrollPhase = vIdx * 1.2f,
                    accentColor = activeAccent
                )

                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val r = ringRadiusPx
                val ember = theme.primaryAccent
                val gold = theme.secondaryAccent
                val rotRad = -(vIdx * slotAngleRad)
                val bandW = if (compactMode) 22.dp.toPx() else 32.dp.toPx()

                // Carved obsidian circular rune track (matte volcanic slate + etched hairline rings)
                drawCircle(
                    color = Color(0xFF0A0605).copy(alpha = 0.88f),
                    radius = r + bandW * 0.45f,
                    center = Offset(cx, cy),
                    style = Stroke(width = bandW)
                )
                drawCircle(
                    color = ember.copy(alpha = (0.20f + clock.spinEnergy * 0.34f).coerceAtMost(0.64f)),
                    radius = r + bandW * 0.95f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.5.dp.toPx()),
                    blendMode = BlendMode.Plus
                )
                drawCircle(
                    color = gold.copy(alpha = 0.66f),
                    radius = r + bandW * 0.95f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.1.dp.toPx())
                )
                drawCircle(
                    color = gold.copy(alpha = 0.44f),
                    radius = (r - bandW * 0.48f).coerceAtLeast(16.dp.toPx()),
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.0.dp.toPx())
                )

                // Hairline compass ticks synced live to thumb rotation angle
                val spokeCount = 24
                val innerR = (r - bandW * 0.48f).coerceAtLeast(14.dp.toPx())
                val outerR = innerR + 7.5.dp.toPx()
                for (i in 0 until spokeCount) {
                    val a = rotRad + i * (2f * PI.toFloat() / spokeCount)
                    val major = i % 3 == 0
                    drawLine(
                        color = if (major) gold.copy(alpha = 0.68f) else ember.copy(alpha = 0.32f),
                        start = Offset(cx + cos(a) * innerR, cy + sin(a) * innerR),
                        end = Offset(
                            cx + cos(a) * (if (major) outerR else innerR + 4.5.dp.toPx()),
                            cy + sin(a) * (if (major) outerR else innerR + 4.5.dp.toPx())
                        ),
                        strokeWidth = if (major) 1.4.dp.toPx() else 0.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Blazing 12-o'clock Hearth Altar pointer diamond
                val topY = (cy - r - bandW * 0.95f).coerceAtLeast(10.dp.toPx())
                val ptr = (if (compactMode) 6.dp.toPx() else 8.5.dp.toPx()) + clock.snapPulse * 2.5.dp.toPx()
                runeRingPath.reset()
                runeRingPath.moveTo(cx, topY + ptr * 1.4f)
                runeRingPath.lineTo(cx - ptr * 0.9f, topY - ptr * 0.3f)
                runeRingPath.lineTo(cx, topY - ptr * 1.2f)
                runeRingPath.lineTo(cx + ptr * 0.9f, topY - ptr * 0.3f)
                runeRingPath.close()
                drawPath(runeRingPath, color = activeAccent.copy(alpha = 0.75f), blendMode = BlendMode.Plus)
                drawPath(runeRingPath, color = gold, style = Stroke(width = 1.5.dp.toPx()))
            }

            // Layer 2: Orbiting Carved Rune App Slabs (continuous orbital math deferred to offset/graphicsLayer!)
            slotOffsets.forEach { (absSlot, appIndex) ->
                val app = apps[appIndex]
                val isTop = absSlot == roundedSlot
                val isBlocked = app.isDetoxLocked(nowMillis) || app.isRestrictedByDeepWork(settings, nowMillis)

                val nodeWidthDp = when {
                    compactMode && isTop -> 94.dp
                    compactMode -> 74.dp
                    isTop -> 114.dp
                    else -> 88.dp
                }
                val nodeHeightDp = when {
                    compactMode && isTop -> 32.dp
                    compactMode -> 26.dp
                    isTop -> 40.dp
                    else -> 32.dp
                }
                val nodeW = with(localDensity) { nodeWidthDp.toPx() }
                val nodeH = with(localDensity) { nodeHeightDp.toPx() }
                val slabShape = CutCornerShape(8.dp)

                Box(
                    modifier = Modifier
                        .offset {
                            val slotDelta = absSlot - virtualIndex.value
                            val angle = (-PI / 2.0).toFloat() + slotDelta * slotAngleRad
                            val x = centerX + cos(angle) * ringRadiusPx - nodeW * 0.5f
                            val y = centerY + sin(angle) * ringRadiusPx - nodeH * 0.5f
                            IntOffset(x.roundToInt(), y.roundToInt())
                        }
                        .size(width = nodeWidthDp, height = nodeHeightDp)
                        .graphicsLayer {
                            val distFromTop = abs(absSlot - virtualIndex.value)
                            val s = (1.06f - distFromTop * 0.11f).coerceIn(0.76f, 1.08f)
                            scaleX = s
                            scaleY = s
                            alpha = (1f - distFromTop * 0.16f).coerceIn(0.45f, 1f)
                        }
                        .clip(slabShape)
                        .background(
                            if (isTop) Color(0xFF331509).copy(alpha = 0.94f)
                            else Color(0xFF170B06).copy(alpha = 0.88f)
                        )
                        .border(
                            width = if (isTop) 1.5.dp else 0.9.dp,
                            color = when {
                                isBlocked -> SignalVermilion.copy(alpha = 0.85f)
                                isTop -> activeAccent
                                else -> theme.secondaryAccent.copy(alpha = 0.35f)
                            },
                            shape = slabShape
                        )
                        .combinedClickable(
                            onClick = {
                                if (isTop) onLaunchApp(app) else rotateToTargetAppIndex(appIndex)
                            },
                            onLongClick = { onLongPressApp(app) }
                        )
                        .padding(horizontal = 8.dp)
                        .testTag("launcher_wheel_item_${app.packageName}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = app.displayLabel,
                        style = TextStyle(
                            fontFamily = theme.fontFamily,
                            fontWeight = if (isTop) FontWeight.Bold else FontWeight.Medium,
                            fontSize = if (compactMode) 10.5.sp else if (isTop) 13.sp else 11.sp,
                            letterSpacing = 0.5.sp,
                            shadow = if (isTop) Shadow(activeAccent, Offset.Zero, 14f) else null
                        ),
                        color = when {
                            isBlocked -> SignalVermilion
                            isTop -> theme.textPrimary
                            else -> theme.textSecondary.copy(alpha = 0.84f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Layer 3: Center Blazing Grimoire Altar Medallion (tap to Invoke!)
            if (focusedApp != null) {
                val isLocked = focusedApp.isDetoxLocked(nowMillis)
                val isDeepWork = !isLocked && focusedApp.isRestrictedByDeepWork(settings, nowMillis)
                val isBlocked = isLocked || isDeepWork
                val remaining = if (isLocked) {
                    (focusedApp.blockedUntilMillis ?: 0L) - nowMillis
                } else {
                    (settings.deepWorkUntilMillis - nowMillis).coerceAtLeast(0L)
                }
                val medallionDiameter = with(localDensity) { (ringRadiusPx * 1.15f).toDp() }
                    .coerceIn(if (compactMode) 82.dp else 118.dp, 166.dp)

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(medallionDiameter)
                        .graphicsLayer {
                            val pulse = 1f + clock.snapPulse * 0.045f
                            scaleX = pulse
                            scaleY = pulse
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF2B1208).copy(alpha = 0.96f),
                                    Color(0xFF140804).copy(alpha = 0.98f),
                                    ObsidianCanvas
                                )
                            )
                        )
                        .border(
                            width = 2.dp,
                            color = if (isBlocked) SignalVermilion else activeAccent.copy(alpha = 0.88f),
                            shape = CircleShape
                        )
                        .combinedClickable(
                            onClick = { onLaunchApp(focusedApp) },
                            onLongClick = { onLongPressApp(focusedApp) }
                        )
                        .padding(if (compactMode) 8.dp else 14.dp)
                        .testTag("grimoire_center_medallion"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (!compactMode) {
                            Text(
                                text = "✦  $activeLetter  ✦",
                                style = TextStyle(
                                    fontFamily = theme.fontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.6.sp
                                ),
                                color = theme.secondaryAccent.copy(alpha = 0.88f)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = focusedApp.displayLabel,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = theme.fontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compactMode) 14.sp else 18.sp,
                                letterSpacing = 0.7.sp,
                                shadow = Shadow(activeAccent.copy(alpha = 0.9f), Offset.Zero, 18f)
                            ),
                            color = if (isBlocked) SignalVermilion else theme.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!compactMode && (focusedApp.shouldShowDailyUsage || isBlocked || focusedApp.isException)) {
                            Spacer(modifier = Modifier.height(6.dp))
                            when {
                                isBlocked -> {
                                    Surface(
                                        color = SignalVermilionDim,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, SignalVermilion.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = GuardDefaults.formatRemainingLock(remaining),
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SignalVermilion,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                focusedApp.shouldShowDailyUsage -> {
                                    Text(
                                        text = stringResource(R.string.launcher_usage_minutes, focusedApp.todayUsageMinutes),
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (focusedApp.todayUsageMinutes >= 30) WarningAmber else theme.secondaryAccent,
                                        modifier = Modifier.testTag("launcher_wheel_usage_${focusedApp.packageName}")
                                    )
                                }

                                focusedApp.isException -> {
                                    Text(
                                        text = "EXEMPT",
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = SafeEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Layer 4: Rising Molten Fire Embers Particle Overlay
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

        // Compact Arcane Chapter Rune Strip (tap any letter to spin straight there)
        if (alphabetSections.size >= 3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                alphabetSections.forEach { (letter, targetIdx) ->
                    val selected = letter == activeLetter
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 30.dp)
                            .clip(CutCornerShape(6.dp))
                            .background(if (selected) activeAccent.copy(alpha = 0.25f) else Color(0xFF1A0D07))
                            .border(
                                width = if (selected) 1.2.dp else 0.8.dp,
                                color = if (selected) activeAccent else theme.secondaryAccent.copy(alpha = 0.30f),
                                shape = CutCornerShape(6.dp)
                            )
                            .clickable { rotateToTargetAppIndex(targetIdx) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter.toString(),
                            style = TextStyle(
                                fontFamily = theme.fontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = if (selected) theme.textPrimary else theme.textMuted
                        )
                    }
                }
            }
        }
    }
}
