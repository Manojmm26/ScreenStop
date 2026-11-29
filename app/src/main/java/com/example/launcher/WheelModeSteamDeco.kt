package com.example.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.SignalVermilionDim
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val BrassCylinderWidth = 104.dp

/**
 * Variation 5 — STEAM-DECO / INDUSTRIAL DIESELPUNK:
 * Horizontal Brass Axle Tumbler driven by horizontal axle drag, mechanical ratchet stepper
 * paddles, and an A–Z brass telegraph bar. Uses the unified [WheelModeClock], clean horizontal
 * AGSL shader + single analog Boiler Pressure Gauge + 4 Nixie indicator bulbs, and preserves
 * the focused app when switching modes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SteamDecoHorizontalAxleMode(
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
    val safeInitial = if (apps.isEmpty()) 0 else initialFocusedIndex.coerceIn(0, apps.lastIndex)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val snapFlingBehavior = rememberThemeSnapFlingBehavior(listState = listState, theme = theme)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val localDensity = LocalDensity.current
    val itemWidthPx = with(localDensity) { BrassCylinderWidth.toPx() }

    var axleSizePx by remember { mutableStateOf(IntSize.Zero) }
    var lastMovedRight by remember { mutableStateOf(true) }
    val latestAccent by rememberUpdatedState(activeAccent)

    val listSig = remember(apps) { apps.firstOrNull()?.packageName to apps.size }
    var initializedSig by remember { mutableStateOf<Pair<String?, Int>?>(null) }
    LaunchedEffect(listSig) {
        if (initializedSig != null && initializedSig != listSig && apps.isNotEmpty()) {
            listState.scrollToItem(0)
        }
        initializedSig = listSig
    }

    val centeredIndex by remember(listState, apps) {
        derivedStateOf { resolveHorizontalCenteredIndex(listState, apps.size) }
    }
    val focusedApp = apps.getOrNull(centeredIndex)
    LaunchedEffect(centeredIndex, apps.size) {
        onFocusedIndexChanged(centeredIndex)
    }

    // Heavy mechanical ratchet clunk + forge spark burst on each tumbler notch
    var prevTick by remember { mutableIntStateOf(-1) }
    LaunchedEffect(centeredIndex, apps.size) {
        if (apps.isNotEmpty() && prevTick != -1 && centeredIndex != prevTick) {
            lastMovedRight = centeredIndex > prevTick
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = (0.90f + clock.spinEnergy * 0.25f).coerceIn(0.90f, 1.3f)
            )
            clock.triggerSnapPulse(amount = 1f, energyBoost = 0.25f)
            if (axleSizePx.width > 0 && axleSizePx.height > 0) {
                sparkEngine.emitDetentSparks(
                    viewportWidth = axleSizePx.width.toFloat(),
                    viewportHeight = axleSizePx.height.toFloat(),
                    spinIntensity = (0.75f + clock.spinEnergy).coerceIn(0.75f, 1.8f),
                    scrollingDown = lastMovedRight,
                    accentColor = activeAccent,
                    theme = theme
                )
            }
        }
        prevTick = centeredIndex
    }

    // Observe horizontal axle movement via snapshotFlow (zero extra withFrameNanos loop!)
    LaunchedEffect(listState, itemWidthPx) {
        var prevPos = listState.firstVisibleItemIndex * itemWidthPx + listState.firstVisibleItemScrollOffset
        var prevTimeNs = System.nanoTime()
        var wasScrolling = false

        snapshotFlow {
            (listState.firstVisibleItemIndex * itemWidthPx + listState.firstVisibleItemScrollOffset) to
                listState.isScrollInProgress
        }.collect { (curPos, scrollingNow) ->
            val nowNs = System.nanoTime()
            val dt = ((nowNs - prevTimeNs) / 1_000_000_000f).coerceIn(0.008f, 0.1f)
            val deltaPx = curPos - prevPos
            prevPos = curPos
            prevTimeNs = nowNs

            if (abs(deltaPx) > 0.5f) {
                lastMovedRight = deltaPx > 0f
                val vel = deltaPx / dt
                clock.injectMotion(
                    instantEnergy = (abs(vel) / 1350f).coerceIn(0f, 1.5f),
                    phaseDelta = deltaPx * 0.032f
                )
                if (abs(vel) > 360f && axleSizePx.width > 0) {
                    sparkEngine.emitSpinShearSparks(
                        viewportWidth = axleSizePx.width.toFloat(),
                        viewportHeight = axleSizePx.height.toFloat(),
                        velocityPxPerSec = vel,
                        accentColor = latestAccent,
                        theme = theme
                    )
                }
            }

            if (wasScrolling && !scrollingNow && axleSizePx.width > 0) {
                clock.triggerSnapPulse(1f)
                hapticEngine.play(theme = theme, event = WheelHapticEvent.SETTLE, view = view)
                sparkEngine.emitSnapFlare(
                    viewportWidth = axleSizePx.width.toFloat(),
                    viewportHeight = axleSizePx.height.toFloat(),
                    accentColor = latestAccent,
                    theme = theme
                )
            }
            wasScrolling = scrollingNow
        }
    }

    val alphabetSections = remember(apps) { buildAlphabetIndex(apps) }
    val activeLetter = remember(focusedApp) { firstAlphabetKey(focusedApp) }

    fun stepRatchet(delta: Int) {
        if (apps.isEmpty()) return
        val next = (centeredIndex + delta).coerceIn(0, apps.lastIndex)
        if (next != centeredIndex) {
            hapticEngine.play(
                theme = theme,
                event = WheelHapticEvent.DETENT,
                view = view,
                intensity = 1.15f
            )
            clock.triggerSnapPulse(amount = 0.8f, energyBoost = 0.7f)
            scope.launch { listState.animateScrollToItem(next) }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Horizontal Cast-Iron & Riveted Brass Tumbler Chassis
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { axleSizePx = it }
        ) {
            val compactMode = maxHeight < 220.dp
            val horizontalPad = ((maxWidth - BrassCylinderWidth) / 2f).coerceAtLeast(0.dp)

            // Layer 0: Bespoke Industrial Brass Backdrop
            WheelThemeBackdropArtwork(
                theme = theme,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 1: Horizontal Brass Axle AGSL Shader + Meshing Gear Racks + Analog Pressure Gauge + 4 Nixie Bulbs
            Canvas(modifier = Modifier.fillMaxSize()) {
                shaderRenderer.drawThemeShaderBackdrop(
                    scope = this,
                    theme = theme,
                    timeSeconds = clock.shaderTime,
                    spinEnergy = clock.spinEnergy,
                    scrollPhase = clock.scrollPhase,
                    accentColor = activeAccent
                )

                val w = size.width
                val h = size.height
                val brass = theme.secondaryAccent
                val gold = theme.tertiaryAccent
                val nixie = theme.primaryAccent
                val padX = 12.dp.toPx()
                val padY = 10.dp.toPx()

                // Cast-iron bolted chassis border
                drawRoundRect(
                    color = Color(0xFF47311E).copy(alpha = 0.85f),
                    topLeft = Offset(padX, padY),
                    size = Size(w - 2f * padX, h - 2f * padY),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                    style = Stroke(width = 2.6.dp.toPx())
                )

                // Horizontal meshing gear teeth along TOP & BOTTOM of the axle (zero vertical gear clutter!)
                val toothPitch = 14.dp.toPx()
                val phaseOffset = ((-clock.scrollPhase * 9.5f) % toothPitch + toothPitch) % toothPitch
                val toothW = 5.5.dp.toPx()
                val toothH = 6.dp.toPx()
                val topTrackY = h * 0.14f
                val bottomTrackY = h * 0.86f - toothH
                var x = padX + 6.dp.toPx() + phaseOffset
                while (x < w - padX - 6.dp.toPx() - toothW) {
                    val distMid = abs(x - w * 0.5f) / (w * 0.5f)
                    val alpha = (1f - distMid * 0.6f).coerceIn(0.22f, 0.92f)
                    drawRect(
                        color = brass.copy(alpha = alpha * 0.78f),
                        topLeft = Offset(x, topTrackY),
                        size = Size(toothW, toothH)
                    )
                    drawRect(
                        color = brass.copy(alpha = alpha * 0.78f),
                        topLeft = Offset(x, bottomTrackY),
                        size = Size(toothW, toothH)
                    )
                    x += toothPitch
                }

                // Center brass clamping reticle framing the active cylinder
                val reticleW = BrassCylinderWidth.toPx() + 8.dp.toPx()
                val reticleLeft = (w - reticleW) * 0.5f
                val reticleTop = h * 0.18f
                val reticleH = h * 0.64f
                drawRoundRect(
                    color = activeAccent.copy(alpha = (0.28f + clock.snapPulse * 0.35f).coerceAtMost(0.65f)),
                    topLeft = Offset(reticleLeft, reticleTop),
                    size = Size(reticleW, reticleH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 6.dp.toPx()),
                    blendMode = BlendMode.Plus
                )
                drawRoundRect(
                    color = gold.copy(alpha = 0.88f),
                    topLeft = Offset(reticleLeft, reticleTop),
                    size = Size(reticleW, reticleH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    style = Stroke(width = 1.8.dp.toPx())
                )

                // Single Analog Boiler Pressure Dial (top-left) reacting live to spinEnergy
                if (!compactMode) {
                    val gaugeR = 16.dp.toPx()
                    val gaugeCenter = Offset(padX + 26.dp.toPx(), padY + 26.dp.toPx())
                    drawCircle(color = Color(0xFF1A1109), radius = gaugeR, center = gaugeCenter)
                    drawCircle(color = brass, radius = gaugeR, center = gaugeCenter, style = Stroke(width = 1.6.dp.toPx()))
                    for (t in 0..6) {
                        val rad = (135f + t * 45f) * (PI.toFloat() / 180f)
                        drawLine(
                            color = if (t >= 5) SignalVermilion else gold.copy(alpha = 0.7f),
                            start = Offset(gaugeCenter.x + cos(rad) * gaugeR * 0.65f, gaugeCenter.y + sin(rad) * gaugeR * 0.65f),
                            end = Offset(gaugeCenter.x + cos(rad) * gaugeR * 0.88f, gaugeCenter.y + sin(rad) * gaugeR * 0.88f),
                            strokeWidth = 1.1.dp.toPx()
                        )
                    }
                    val needleDeg = 140f + (clock.spinEnergy.coerceIn(0f, 1.4f) / 1.4f) * 245f + sin(clock.shaderTime * 9f) * 3f
                    val needleRad = needleDeg * (PI.toFloat() / 180f)
                    drawLine(
                        color = nixie,
                        start = gaugeCenter,
                        end = Offset(
                            gaugeCenter.x + cos(needleRad) * gaugeR * 0.72f,
                            gaugeCenter.y + sin(needleRad) * gaugeR * 0.72f
                        ),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = gold, radius = 2.dp.toPx(), center = gaugeCenter)

                    // 4 glowing Nixie indicator bulbs along bottom iron rail
                    val bulbY = h - padY - 12.dp.toPx()
                    val glow = (0.60f + clock.spinEnergy * 0.40f).coerceIn(0.60f, 1f)
                    for (b in 0 until 4) {
                        val bx = w * (0.26f + b * 0.16f)
                        val flicker = 0.78f + 0.22f * sin(clock.shaderTime * (6f + b * 1.7f))
                        val bulbColor = if (b == 1 || b == 2) activeAccent else nixie
                        drawCircle(bulbColor.copy(alpha = 0.35f * glow * flicker), 6.5.dp.toPx(), Offset(bx, bulbY), blendMode = BlendMode.Plus)
                        drawCircle(bulbColor.copy(alpha = 0.92f * flicker), 2.6.dp.toPx(), Offset(bx, bulbY))
                        drawCircle(Color(0xFFFFF6DC), 1.1.dp.toPx(), Offset(bx, bulbY))
                    }
                }
            }

            // Layer 2: Horizontal 3D Y-Axis Rotating Brass Cylinder Tumblers (LazyRow!)
            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("launcher_drawer_list")
            ) {
                itemsIndexed(items = apps, key = { _, app -> app.packageName }) { index, app ->
                    val isCentered = index == centeredIndex
                    val isLocked = app.isDetoxLocked(nowMillis)
                    val isDeepWork = !isLocked && app.isRestrictedByDeepWork(settings, nowMillis)
                    val isBlocked = isLocked || isDeepWork
                    val remaining = if (isLocked) {
                        (app.blockedUntilMillis ?: 0L) - nowMillis
                    } else {
                        (settings.deepWorkUntilMillis - nowMillis).coerceAtLeast(0L)
                    }

                    Box(
                        modifier = Modifier
                            .width(BrassCylinderWidth)
                            .fillMaxHeight(if (compactMode) 0.72f else 0.60f)
                            .graphicsLayer {
                                val layoutInfo = listState.layoutInfo
                                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                if (itemInfo != null) {
                                    val vpCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                    val halfSpan = ((layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset) / 2f)
                                        .coerceAtLeast(1f)
                                    val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                    val norm = ((itemCenter - vpCenter) / halfSpan).coerceIn(-1.25f, 1.25f)
                                    val absDist = abs(norm)

                                    cameraDistance = 12f * density
                                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                                    rotationY = norm * 52f
                                    val s = (1.03f - absDist * 0.24f).coerceIn(0.72f, 1.05f)
                                    scaleX = s
                                    scaleY = s
                                    val kickX = if (isCentered) {
                                        sin(clock.snapPulse * PI.toFloat()) * (if (lastMovedRight) 5f else -5f) * density
                                    } else {
                                        0f
                                    }
                                    translationX = kickX
                                    alpha = (1f - absDist * 0.72f).coerceIn(0.24f, 1f)
                                }
                            }
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = if (isCentered) {
                                        listOf(Color(0xFF3A2413), Color(0xFF1D1209), Color(0xFF3A2413))
                                    } else {
                                        listOf(Color(0xFF23160C), Color(0xFF140D07), Color(0xFF23160C))
                                    }
                                )
                            )
                            .drawBehind {
                                val borderCol = when {
                                    isBlocked -> SignalVermilion
                                    isCentered -> activeAccent
                                    else -> theme.secondaryAccent.copy(alpha = 0.45f)
                                }
                                drawRoundRect(
                                    color = borderCol,
                                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                                    size = Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                    style = Stroke(width = if (isCentered) 1.8.dp.toPx() else 1.dp.toPx())
                                )
                                val inset = 6.dp.toPx()
                                val r = 2.dp.toPx()
                                val riv = if (isCentered) theme.tertiaryAccent else theme.secondaryAccent
                                drawCircle(riv, r, Offset(inset, inset))
                                drawCircle(riv, r, Offset(size.width - inset, inset))
                                drawCircle(riv, r, Offset(inset, size.height - inset))
                                drawCircle(riv, r, Offset(size.width - inset, size.height - inset))
                            }
                            .combinedClickable(
                                onClick = {
                                    if (isCentered) onLaunchApp(app)
                                    else scope.launch { listState.animateScrollToItem(index) }
                                },
                                onLongClick = { onLongPressApp(app) }
                            )
                            .padding(horizontal = 8.dp, vertical = if (compactMode) 8.dp else 12.dp)
                            .testTag("launcher_wheel_item_${app.packageName}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF0E0905))
                                    .border(
                                        0.8.dp,
                                        theme.secondaryAccent.copy(alpha = if (isCentered) 0.8f else 0.35f),
                                        RoundedCornerShape(3.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%02d", (index + 1) % 100),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (isCentered) theme.primaryAccent else theme.textMuted
                                )
                            }

                            Text(
                                text = app.displayLabel.uppercase(Locale.getDefault()),
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = theme.fontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isCentered) 14.sp else 12.sp,
                                    letterSpacing = 0.9.sp,
                                    shadow = if (isCentered) Shadow(activeAccent, Offset.Zero, 14f) else null
                                ),
                                color = if (isBlocked) SignalVermilion else if (isCentered) theme.textPrimary else theme.textSecondary,
                                maxLines = if (compactMode) 2 else 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            when {
                                isBlocked -> {
                                    Surface(
                                        color = SignalVermilionDim,
                                        shape = RoundedCornerShape(3.dp),
                                        border = BorderStroke(1.dp, SignalVermilion.copy(alpha = 0.65f))
                                    ) {
                                        Text(
                                            text = GuardDefaults.formatRemainingLock(remaining),
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SignalVermilion,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                app.shouldShowDailyUsage -> {
                                    Text(
                                        text = stringResource(R.string.launcher_usage_minutes, app.todayUsageMinutes),
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (app.todayUsageMinutes >= 30) WarningAmber else theme.tertiaryAccent,
                                        modifier = Modifier.testTag("launcher_wheel_usage_${app.packageName}")
                                    )
                                }

                                app.isException -> {
                                    Text(
                                        text = "EXEMPT",
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = SafeEmerald
                                    )
                                }

                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (isCentered) activeAccent else theme.secondaryAccent.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Left & right obsidian housing vignette fades
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(26.dp)
                    .background(Brush.horizontalGradient(listOf(ObsidianCanvas, Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(26.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, ObsidianCanvas)))
            )

            // Layer 3: Heavy Forge Sparks + Rising Pressurized Steam Puffs Overlay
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

        // Tactile Mechanical Ratchet Stepper Paddles + A-Z Brass Telegraph Key Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                onClick = { stepRatchet(-1) },
                color = Color(0xFF24160B),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.2.dp, theme.secondaryAccent.copy(alpha = 0.72f)),
                modifier = Modifier
                    .size(width = 44.dp, height = 34.dp)
                    .testTag("diesel_ratchet_prev")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.launcher_diesel_prev_cd),
                        tint = theme.tertiaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                alphabetSections.forEach { (letter, targetIdx) ->
                    val selected = letter == activeLetter
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 30.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selected) activeAccent.copy(alpha = 0.25f) else Color(0xFF191009))
                            .border(
                                width = if (selected) 1.2.dp else 0.8.dp,
                                color = if (selected) activeAccent else theme.secondaryAccent.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(4.dp)
                            )
                            .clickable {
                                hapticEngine.play(
                                    theme = theme,
                                    event = WheelHapticEvent.DETENT,
                                    view = view,
                                    intensity = 1.05f
                                )
                                scope.launch { listState.animateScrollToItem(targetIdx) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = if (selected) theme.textPrimary else theme.textMuted
                        )
                    }
                }
            }

            Surface(
                onClick = { stepRatchet(1) },
                color = Color(0xFF24160B),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.2.dp, theme.secondaryAccent.copy(alpha = 0.72f)),
                modifier = Modifier
                    .size(width = 44.dp, height = 34.dp)
                    .testTag("diesel_ratchet_next")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.launcher_diesel_next_cd),
                        tint = theme.tertiaryAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun resolveHorizontalCenteredIndex(listState: LazyListState, itemCount: Int): Int {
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
