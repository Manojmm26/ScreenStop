package com.example.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GuardDefaults
import com.example.data.GuardSettings
import com.example.data.InstalledAppInfo
import com.example.ui.theme.AlabasterInk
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
 * Five genuinely distinct item layouts & surface silhouettes so each wheel variation has its
 * own visual hierarchy, alignment, and tactile identity rather than sharing one flat row.
 */
@Composable
fun WheelThemeAppItemContent(
    theme: WheelPickerTheme,
    index: Int,
    app: InstalledAppInfo,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    activeAccent: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    val itemGlow = if (isCentered) activeAccent else theme.primaryAccent

    when (theme) {
        WheelPickerTheme.HOLO_CYBER -> HoloCyberItem(
            index = index,
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis,
            itemGlow = itemGlow,
            modifier = modifier
        )

        WheelPickerTheme.GRIMOIRE_OCCULT -> GrimoireStoneSlabItem(
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis,
            itemGlow = itemGlow,
            modifier = modifier
        )

        WheelPickerTheme.COSMIC_VOID -> CosmicOrbitalNodeItem(
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis,
            itemGlow = itemGlow,
            modifier = modifier
        )

        WheelPickerTheme.BIOPUNK_ORGANIC -> BiopunkCellPodItem(
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis,
            itemGlow = itemGlow,
            modifier = modifier
        )

        WheelPickerTheme.STEAM_DIESEL -> SteamBrassPlateItem(
            index = index,
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis,
            itemGlow = itemGlow,
            modifier = modifier
        )
    }
}

// ─── 1. CYBER HOLO: Sharp HUD Index + Left-Aligned Neon Typography ────────────
@Composable
private fun HoloCyberItem(
    index: Int,
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    itemGlow: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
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
                color = if (isCentered) itemGlow else theme.textMuted.copy(alpha = 0.65f)
            )
            Text(
                text = app.displayLabel,
                style = TextStyle(
                    fontFamily = theme.fontFamily,
                    fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (isCentered) 23.sp else 19.sp,
                    letterSpacing = if (isCentered) theme.focusedLetterSpacing else theme.unfocusedLetterSpacing,
                    shadow = Shadow(
                        color = itemGlow.copy(alpha = if (isCentered) 0.85f else 0.28f),
                        offset = Offset.Zero,
                        blurRadius = if (isCentered) 22f else 8f
                    )
                ),
                color = when {
                    isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                    app.isHiddenInLauncher -> ZincSecondary
                    isCentered -> theme.textPrimary
                    else -> theme.textSecondary.copy(alpha = 0.86f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ItemMetadataCluster(
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis
        )
    }
}

// ─── 2. GRIMOIRE: Centered Engraved Obsidian Stone Relic Slab ─────────────────
@Composable
private fun GrimoireStoneSlabItem(
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    itemGlow: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    val slabShape = CutCornerShape(10.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 4.dp, horizontal = 4.dp)
            .clip(slabShape)
            .background(
                Brush.verticalGradient(
                    colors = if (isCentered) {
                        listOf(
                            Color(0xFF281209).copy(alpha = 0.90f),
                            Color(0xFF140905).copy(alpha = 0.92f),
                            Color(0xFF261108).copy(alpha = 0.90f)
                        )
                    } else {
                        listOf(
                            Color(0xFF170D09).copy(alpha = 0.78f),
                            Color(0xFF0E0806).copy(alpha = 0.82f)
                        )
                    }
                )
            )
            .border(
                width = if (isCentered) 1.3.dp else 0.8.dp,
                color = if (isCentered) {
                    itemGlow.copy(alpha = 0.85f)
                } else {
                    theme.secondaryAccent.copy(alpha = 0.24f)
                },
                shape = slabShape
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isCentered) {
                    Text(
                        text = "✦",
                        fontSize = 11.sp,
                        color = theme.secondaryAccent.copy(alpha = 0.9f),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                Text(
                    text = app.displayLabel,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = theme.fontFamily,
                        fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (isCentered) 22.sp else 18.sp,
                        letterSpacing = if (isCentered) 1.1.sp else 0.5.sp,
                        shadow = Shadow(
                            color = itemGlow.copy(alpha = if (isCentered) 0.9f else 0.28f),
                            offset = Offset.Zero,
                            blurRadius = if (isCentered) 20f else 6f
                        )
                    ),
                    color = when {
                        isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                        app.isHiddenInLauncher -> ZincSecondary
                        isCentered -> theme.textPrimary
                        else -> theme.textSecondary.copy(alpha = 0.82f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCentered) {
                    Text(
                        text = "✦",
                        fontSize = 11.sp,
                        color = theme.secondaryAccent.copy(alpha = 0.9f),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            if (app.shouldShowDailyUsage || isBlocked || app.isPrompted || app.isException) {
                Spacer(modifier = Modifier.height(2.dp))
                ItemMetadataCluster(
                    app = app,
                    theme = theme,
                    isCentered = isCentered,
                    isLocked = isLocked,
                    isDeepWorkRestricted = isDeepWorkRestricted,
                    remainingLockMillis = remainingLockMillis,
                    compactCaption = true
                )
            }
        }
    }
}

// ─── 3. COSMIC VOID: Orbital Star Node + Celestial Sector Telemetry ───────────
@Composable
private fun CosmicOrbitalNodeItem(
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    itemGlow: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    val nodeColor = if (isBlocked) SignalVermilion else itemGlow
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Glowing celestial star/pulsar orb with orbital halo ring when at perihelion
        Box(
            modifier = Modifier
                .size(24.dp)
                .drawBehind {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    if (isCentered) {
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.35f),
                            radius = size.minDimension * 0.50f,
                            center = c
                        )
                        drawCircle(
                            color = theme.secondaryAccent.copy(alpha = 0.85f),
                            radius = size.minDimension * 0.44f,
                            center = c,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White,
                            radius = size.minDimension * 0.19f,
                            center = c
                        )
                    } else {
                        drawCircle(
                            color = nodeColor.copy(alpha = 0.55f),
                            radius = size.minDimension * 0.17f,
                            center = c
                        )
                    }
                }
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = app.displayLabel,
                style = TextStyle(
                    fontFamily = theme.fontFamily,
                    fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = if (isCentered) 22.sp else 18.sp,
                    letterSpacing = if (isCentered) 1.8.sp else 0.9.sp,
                    shadow = Shadow(
                        color = nodeColor.copy(alpha = if (isCentered) 0.9f else 0.3f),
                        offset = Offset.Zero,
                        blurRadius = if (isCentered) 24f else 8f
                    )
                ),
                color = when {
                    isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                    app.isHiddenInLauncher -> ZincSecondary
                    isCentered -> theme.textPrimary
                    else -> theme.textSecondary.copy(alpha = 0.80f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (isCentered || app.shouldShowDailyUsage || isBlocked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val sectorChar = app.displayLabel.trim().firstOrNull()?.uppercaseChar() ?: '#'
                    Text(
                        text = "ORB-$sectorChar",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.sp,
                            letterSpacing = 1.2.sp
                        ),
                        color = theme.secondaryAccent.copy(alpha = if (isCentered) 0.9f else 0.5f)
                    )
                    ItemMetadataCluster(
                        app = app,
                        theme = theme,
                        isCentered = isCentered,
                        isLocked = isLocked,
                        isDeepWorkRestricted = isDeepWorkRestricted,
                        remainingLockMillis = remainingLockMillis,
                        compactCaption = true
                    )
                }
            }
        }
    }
}

// ─── 4. BIOPUNK: Asymmetric Chitinous Bio-Cell Pod + Bioluminescent Nucleus ──
@Composable
private fun BiopunkCellPodItem(
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    itemGlow: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    val podShape = RoundedCornerShape(
        topStart = 26.dp,
        bottomEnd = 26.dp,
        topEnd = 9.dp,
        bottomStart = 9.dp
    )
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .clip(podShape)
            .background(
                Brush.horizontalGradient(
                    colors = if (isCentered) {
                        listOf(
                            Color(0xFF0E2912).copy(alpha = 0.88f),
                            Color(0xFF071609).copy(alpha = 0.90f),
                            Color(0xFF102C13).copy(alpha = 0.86f)
                        )
                    } else {
                        listOf(
                            Color(0xFF0A1B0C).copy(alpha = 0.72f),
                            Color(0xFF061108).copy(alpha = 0.76f)
                        )
                    }
                )
            )
            .border(
                width = if (isCentered) 1.5.dp else 0.8.dp,
                color = if (isCentered) {
                    itemGlow.copy(alpha = 0.85f)
                } else {
                    theme.primaryAccent.copy(alpha = 0.22f)
                },
                shape = podShape
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = app.displayLabel,
            style = TextStyle(
                fontFamily = theme.fontFamily,
                fontWeight = if (isCentered) FontWeight.Bold else FontWeight.Medium,
                fontSize = if (isCentered) 22.sp else 18.sp,
                letterSpacing = if (isCentered) 0.6.sp else 0.2.sp,
                shadow = Shadow(
                    color = itemGlow.copy(alpha = if (isCentered) 0.9f else 0.26f),
                    offset = Offset.Zero,
                    blurRadius = if (isCentered) 20f else 8f
                )
            ),
            color = when {
                isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                app.isHiddenInLauncher -> ZincSecondary
                isCentered -> theme.textPrimary
                else -> theme.textSecondary.copy(alpha = 0.84f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ItemMetadataCluster(
                app = app,
                theme = theme,
                isCentered = isCentered,
                isLocked = isLocked,
                isDeepWorkRestricted = isDeepWorkRestricted,
                remainingLockMillis = remainingLockMillis
            )
            // Bioluminescent organic synapse nucleus bead
            Box(
                modifier = Modifier
                    .size(if (isCentered) 10.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (isBlocked) SignalVermilion else itemGlow.copy(alpha = if (isCentered) 0.95f else 0.45f)
                    )
            )
        }
    }
}

// ─── 5. STEAM-DECO: Riveted Stamped Brass Tumbler Nameplate ───────────────────
@Composable
private fun SteamBrassPlateItem(
    index: Int,
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    itemGlow: Color,
    modifier: Modifier = Modifier
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    val plateShape = RoundedCornerShape(4.dp)
    val brassBorder = if (isCentered) theme.primaryAccent else theme.secondaryAccent.copy(alpha = 0.42f)

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 3.dp, horizontal = 2.dp)
            .clip(plateShape)
            .background(
                Brush.verticalGradient(
                    colors = if (isCentered) {
                        listOf(
                            Color(0xFF2B1C10).copy(alpha = 0.92f),
                            Color(0xFF170F08).copy(alpha = 0.95f),
                            Color(0xFF24170C).copy(alpha = 0.92f)
                        )
                    } else {
                        listOf(
                            Color(0xFF1C130B).copy(alpha = 0.84f),
                            Color(0xFF120C07).copy(alpha = 0.86f)
                        )
                    }
                )
            )
            .drawBehind {
                // Machined plate bevel + 4 brass corner rivets
                val inset = 5.dp.toPx()
                val rivetR = 1.7.dp.toPx()
                val rivetColor = if (isCentered) theme.tertiaryAccent else theme.secondaryAccent.copy(alpha = 0.65f)
                drawRoundRect(
                    color = brassBorder,
                    topLeft = Offset(0.8.dp.toPx(), 0.8.dp.toPx()),
                    size = Size(size.width - 1.6.dp.toPx(), size.height - 1.6.dp.toPx()),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = Stroke(width = if (isCentered) 1.6.dp.toPx() else 0.9.dp.toPx())
                )
                drawCircle(color = rivetColor, radius = rivetR, center = Offset(inset, inset))
                drawCircle(color = rivetColor, radius = rivetR, center = Offset(size.width - inset, inset))
                drawCircle(color = rivetColor, radius = rivetR, center = Offset(inset, size.height - inset))
                drawCircle(color = rivetColor, radius = rivetR, center = Offset(size.width - inset, size.height - inset))
            }
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Glowing Nixie-style plate serial slot
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF0E0905))
                    .border(
                        width = 0.8.dp,
                        color = theme.secondaryAccent.copy(alpha = if (isCentered) 0.7f else 0.3f),
                        shape = RoundedCornerShape(3.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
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
                style = TextStyle(
                    fontFamily = theme.fontFamily,
                    fontWeight = if (isCentered) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = if (isCentered) 19.sp else 16.sp,
                    letterSpacing = if (isCentered) 1.2.sp else 0.6.sp,
                    shadow = Shadow(
                        color = itemGlow.copy(alpha = if (isCentered) 0.78f else 0.2f),
                        offset = Offset.Zero,
                        blurRadius = if (isCentered) 16f else 5f
                    )
                ),
                color = when {
                    isBlocked -> if (isCentered) SignalVermilion else ZincMuted
                    app.isHiddenInLauncher -> ZincSecondary
                    isCentered -> theme.textPrimary
                    else -> theme.textSecondary.copy(alpha = 0.82f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        ItemMetadataCluster(
            app = app,
            theme = theme,
            isCentered = isCentered,
            isLocked = isLocked,
            isDeepWorkRestricted = isDeepWorkRestricted,
            remainingLockMillis = remainingLockMillis
        )
    }
}

@Composable
private fun ItemMetadataCluster(
    app: InstalledAppInfo,
    theme: WheelPickerTheme,
    isCentered: Boolean,
    isLocked: Boolean,
    isDeepWorkRestricted: Boolean,
    remainingLockMillis: Long,
    compactCaption: Boolean = false
) {
    val isBlocked = isLocked || isDeepWorkRestricted
    if (!app.shouldShowDailyUsage && !isBlocked && !app.isPrompted && !app.isException) return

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
                    fontSize = if (compactCaption) 10.sp else if (isCentered) 12.sp else 11.sp,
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

// ─────────────────────────────────────────────────────────────────────────────
// 5 Distinct Theme-Matched Bottom Launch Docks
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
        // Flip options key to the left for Grimoire to match its left-hand rune rail ergonomics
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
                containerColor = if (isBlocked) SignalVermilionDim else activeAccent.copy(alpha = 0.16f),
                contentColor = if (isBlocked) SignalVermilion else theme.textPrimary
            ),
            border = BorderStroke(
                width = if (theme == WheelPickerTheme.STEAM_DIESEL) 1.6.dp else 1.2.dp,
                color = if (isBlocked) SignalVermilion.copy(alpha = 0.65f) else activeAccent.copy(alpha = 0.85f)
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
                    // Pilot Nixie lamp / glowing bio-synapse indicator on the left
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

// ─────────────────────────────────────────────────────────────────────────────
// 5 Distinct Theme-Matched A–Z Scrubber Rails
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun WheelThemeScrubberRail(
    theme: WheelPickerTheme,
    sections: List<Pair<Char, Int>>,
    activeLetter: Char,
    accentColor: Color,
    onJumpToSection: (Char, Int) -> Unit,
    onScrubEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var railHeightPx by remember { mutableIntStateOf(1) }

    fun jumpForY(y: Float) {
        if (sections.isEmpty() || railHeightPx <= 0) return
        val fraction = (y / railHeightPx.toFloat()).coerceIn(0f, 0.9999f)
        val idx = (fraction * sections.size).toInt().coerceIn(0, sections.lastIndex)
        val (letter, appIndex) = sections[idx]
        onJumpToSection(letter, appIndex)
    }

    val railShape: Shape = when (theme) {
        WheelPickerTheme.HOLO_CYBER -> CircleShape
        WheelPickerTheme.GRIMOIRE_OCCULT -> CutCornerShape(8.dp)
        WheelPickerTheme.COSMIC_VOID -> CircleShape
        WheelPickerTheme.BIOPUNK_ORGANIC -> RoundedCornerShape(14.dp)
        WheelPickerTheme.STEAM_DIESEL -> RoundedCornerShape(4.dp)
    }

    val railBgAlpha = when (theme) {
        WheelPickerTheme.COSMIC_VOID -> 0.08f // Open floating star-coordinate strip
        WheelPickerTheme.STEAM_DIESEL -> 0.65f
        WheelPickerTheme.GRIMOIRE_OCCULT -> 0.62f
        else -> 0.40f
    }

    Column(
        modifier = modifier
            .clip(railShape)
            .background(theme.scrubberTrackTint.copy(alpha = railBgAlpha))
            .then(
                when (theme) {
                    WheelPickerTheme.GRIMOIRE_OCCULT, WheelPickerTheme.STEAM_DIESEL ->
                        Modifier.border(0.9.dp, theme.surfaceBorderTint.copy(alpha = 0.42f), railShape)
                    else -> Modifier
                }
            )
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
            when (theme) {
                WheelPickerTheme.BIOPUNK_ORGANIC -> {
                    // Segmented bio-vertebra bead that swells when active
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isActive) accentColor.copy(alpha = 0.28f) else Color.Transparent)
                            .padding(horizontal = if (isActive) 5.dp else 2.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                fontSize = if (isActive) 11.sp else 8.5.sp,
                                shadow = if (isActive) Shadow(accentColor, Offset.Zero, 10f) else null
                            ),
                            color = if (isActive) accentColor else theme.textMuted.copy(alpha = 0.68f)
                        )
                    }
                }

                WheelPickerTheme.COSMIC_VOID -> {
                    // Celestial star-pip + floating letter
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (isActive) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                        Text(
                            text = letter.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                fontSize = if (isActive) 11.sp else 8.5.sp,
                                shadow = if (isActive) Shadow(accentColor, Offset.Zero, 12f) else null
                            ),
                            color = if (isActive) Color.White else theme.textMuted.copy(alpha = 0.62f)
                        )
                    }
                }

                else -> {
                    Text(
                        text = letter.toString(),
                        style = TextStyle(
                            fontFamily = if (theme == WheelPickerTheme.GRIMOIRE_OCCULT) {
                                theme.fontFamily
                            } else {
                                JetBrainsMonoFontFamily
                            },
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            fontSize = if (isActive) 11.5.sp else 9.sp,
                            shadow = if (isActive) Shadow(accentColor, Offset.Zero, 10f) else null
                        ),
                        color = if (isActive) accentColor else theme.textMuted.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}
