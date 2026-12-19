package com.example.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardDefaults
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.SignalVermilionDim
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.ZincMuted
import com.example.ui.theme.ZincSecondary
import java.util.Locale

/**
 * Cyber Holo vertical 3D drum row with HUD slot index, glowing title, and live usage/status tags.
 */
@Composable
fun HoloCyberDrumRow(
    index: Int,
    app: InstalledAppInfo,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    activeAccent: Color,
    modifier: Modifier = Modifier
) {
    val theme = WheelPickerTheme.HOLO_CYBER
    val isBlocked = isLocked || isDeepWorkRestricted
    val itemGlow = if (isCentered) activeAccent else theme.primaryAccent

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = String.format(Locale.US, "%02d", (index + 1) % 100),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (isCentered) itemGlow else theme.textMuted.copy(alpha = 0.42f)
            )
            Text(
                text = app.displayLabel,
                style = TextStyle(
                    fontFamily = theme.fontFamily,
                    fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (isCentered) 24.sp else 19.sp,
                    letterSpacing = if (isCentered) theme.focusedLetterSpacing else theme.unfocusedLetterSpacing,
                    shadow = Shadow(
                        color = itemGlow.copy(alpha = if (isCentered) 0.62f else 0.14f),
                        offset = Offset.Zero,
                        blurRadius = if (isCentered) 18f else 6f
                    )
                ),
                color = when {
                    isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                    app.isHiddenInLauncher -> ZincSecondary
                    isCentered -> theme.textPrimary
                    else -> theme.textSecondary.copy(alpha = 0.72f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (app.shouldShowDailyUsage || isBlocked || app.isPrompted || app.isException) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (app.shouldShowDailyUsage) {
                    val usageColor = when {
                        app.todayUsageMinutes >= 60 -> SignalVermilion
                        app.todayUsageMinutes >= 30 -> WarningAmber
                        isCentered -> theme.textPrimary
                        else -> theme.textMuted
                    }
                    Text(
                        text = stringResource(R.string.launcher_usage_minutes, app.todayUsageMinutes),
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = if (isCentered) 12.sp else 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = usageColor,
                        modifier = Modifier.testTag("launcher_wheel_usage_${app.packageName}")
                    )
                }

                when {
                    isLocked -> {
                        Surface(
                            color = SignalVermilionDim,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, SignalVermilion.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = GuardDefaults.formatRemainingLock(remainingLockMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalVermilion,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    isDeepWorkRestricted -> {
                        Surface(
                            color = SignalVermilionDim,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, SignalVermilion.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = stringResource(R.string.deep_work_pill_tag),
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalVermilion,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    app.isPrompted -> {
                        Text(
                            text = "PROMPT",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCentered) theme.secondaryAccent else theme.textMuted
                        )
                    }

                    app.isException -> {
                        Text(
                            text = "EXEMPT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SafeEmerald
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5 Distinct Mode-Matched Bottom Launch Docks
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun WheelThemeLaunchDock(
    theme: WheelPickerTheme,
    focusedApp: InstalledAppInfo,
    settings: GuardSettings,
    nowMillis: Long,
    activeAccent: Color,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onLongPressApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLocked = focusedApp.isDetoxLocked(nowMillis)
    val isDeepWorkRestricted = !isLocked && focusedApp.isRestrictedByDeepWork(settings, nowMillis)
    val isBlocked = isLocked || isDeepWorkRestricted
    val remaining = if (isLocked) {
        (focusedApp.blockedUntilMillis ?: 0L) - nowMillis
    } else {
        (settings.deepWorkUntilMillis - nowMillis).coerceAtLeast(0L)
    }

    val buttonShape: Shape = when (theme) {
        WheelPickerTheme.HOLO_CYBER -> RoundedCornerShape(14.dp)
        WheelPickerTheme.GRIMOIRE_OCCULT -> CutCornerShape(12.dp)
        WheelPickerTheme.COSMIC_VOID -> CircleShape
        WheelPickerTheme.BIOPUNK_ORGANIC -> RoundedCornerShape(
            topStart = 22.dp,
            bottomEnd = 22.dp,
            topEnd = 8.dp,
            bottomStart = 8.dp
        )
        WheelPickerTheme.STEAM_DIESEL -> RoundedCornerShape(4.dp)
    }

    val launchText = when (theme) {
        WheelPickerTheme.HOLO_CYBER -> stringResource(R.string.launcher_wheel_open_app, focusedApp.displayLabel)
        WheelPickerTheme.GRIMOIRE_OCCULT -> stringResource(R.string.launcher_wheel_invoke_app, focusedApp.displayLabel)
        WheelPickerTheme.COSMIC_VOID -> stringResource(R.string.launcher_wheel_warp_app, focusedApp.displayLabel)
        WheelPickerTheme.BIOPUNK_ORGANIC -> stringResource(R.string.launcher_wheel_link_app, focusedApp.displayLabel)
        WheelPickerTheme.STEAM_DIESEL ->
            stringResource(R.string.launcher_wheel_engage_app, focusedApp.displayLabel).uppercase(Locale.getDefault())
    }

    val launchIcon = when (theme) {
        WheelPickerTheme.HOLO_CYBER -> Icons.AutoMirrored.Filled.ArrowForward
        WheelPickerTheme.GRIMOIRE_OCCULT -> Icons.Filled.AutoAwesome
        WheelPickerTheme.COSMIC_VOID -> Icons.Filled.RocketLaunch
        WheelPickerTheme.BIOPUNK_ORGANIC -> Icons.Filled.Bolt
        WheelPickerTheme.STEAM_DIESEL -> Icons.Filled.Build
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (theme == WheelPickerTheme.GRIMOIRE_OCCULT) {
            ThemeOptionsKey(
                theme = theme,
                shape = buttonShape,
                onClick = { onLongPressApp(focusedApp) }
            )
        }

        Button(
            onClick = { onLaunchApp(focusedApp) },
            shape = buttonShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isBlocked) SignalVermilionDim.copy(alpha = 0.85f) else activeAccent.copy(alpha = 0.10f),
                contentColor = if (isBlocked) SignalVermilion else theme.textPrimary
            ),
            border = BorderStroke(
                width = if (theme == WheelPickerTheme.STEAM_DIESEL) 1.5.dp else 1.1.dp,
                color = if (isBlocked) SignalVermilion.copy(alpha = 0.65f) else activeAccent.copy(alpha = 0.82f)
            ),
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("launcher_wheel_launch_focused")
        ) {
            if (isBlocked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isDeepWorkRestricted) {
                        stringResource(R.string.deep_work_wheel_locked, GuardDefaults.formatRemainingLock(remaining))
                    } else {
                        stringResource(R.string.launcher_wheel_locked_app, GuardDefaults.formatRemainingLock(remaining))
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                if (theme == WheelPickerTheme.STEAM_DIESEL || theme == WheelPickerTheme.BIOPUNK_ORGANIC) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(activeAccent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = launchText,
                    style = TextStyle(
                        fontFamily = theme.fontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = if (theme == WheelPickerTheme.COSMIC_VOID || theme == WheelPickerTheme.STEAM_DIESEL) {
                            1.1.sp
                        } else {
                            0.5.sp
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = launchIcon,
                    contentDescription = null,
                    tint = activeAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (theme != WheelPickerTheme.GRIMOIRE_OCCULT) {
            ThemeOptionsKey(
                theme = theme,
                shape = buttonShape,
                onClick = { onLongPressApp(focusedApp) }
            )
        }
    }
}

@Composable
private fun ThemeOptionsKey(
    theme: WheelPickerTheme,
    shape: Shape,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = CarbonSurface,
        shape = shape,
        border = BorderStroke(1.dp, theme.surfaceBorderTint.copy(alpha = 0.45f)),
        modifier = Modifier
            .size(50.dp)
            .testTag("launcher_wheel_options_button")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.MoreHoriz,
                contentDescription = stringResource(R.string.launcher_wheel_options_cd),
                tint = theme.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Right-edge holographic A–Z quick-jump rail for Cyber Holo's vertical 3D drum.
 */
@Composable
fun HoloAlphabetScrubberRail(
    sections: List<Pair<Char, Int>>,
    activeLetter: Char,
    accentColor: Color,
    onJumpToSection: (Char, Int) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = WheelPickerTheme.HOLO_CYBER
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun jumpForY(y: Float) {
        if (sections.isEmpty() || railHeightPx <= 0) return
        val fraction = (y / railHeightPx.toFloat()).coerceIn(0f, 0.9999f)
        val idx = (fraction * sections.size).toInt().coerceIn(0, sections.lastIndex)
        val (letter, appIndex) = sections[idx]
        onJumpToSection(letter, appIndex)
    }

    Column(
        modifier = modifier
            .clip(CircleShape)
            .background(theme.scrubberTrackTint.copy(alpha = 0.40f))
            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
            .pointerInput(sections) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    jumpForY(down.position.y)
                    drag(down.id) { change ->
                        change.consume()
                        jumpForY(change.position.y)
                    }
                    onScrubEnd()
                }
            }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        sections.forEach { (letter, _) ->
            val isActive = letter == activeLetter
            Text(
                text = letter.toString(),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (isActive) 11.5.sp else 9.sp,
                    shadow = if (isActive) Shadow(accentColor, Offset.Zero, 10f) else null
                ),
                color = if (isActive) accentColor else theme.textMuted.copy(alpha = 0.72f)
            )
        }
    }
}
