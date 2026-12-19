package com.example.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AlabasterInk
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas

/**
 * Crossfades each variation's bespoke dark-mode frame artwork behind the live GPU shader
 * with a center obsidian readability scrim so ornate edges shine while app names stay razor-sharp.
 */
@Composable
fun WheelThemeBackdropArtwork(
    theme: WheelPickerTheme,
    modifier: Modifier = Modifier
) {
    Crossfade(
        targetState = theme,
        animationSpec = tween(durationMillis = 260),
        label = "wheelThemeBackdrop",
        modifier = modifier
    ) { activeTheme ->
        val resId = activeTheme.backdropRes
        if (resId != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
            ) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(activeTheme.backdropAlpha)
                )
                // Horizontal center readability scrim: preserves vibrant ornate edges while keeping center text ultra-legible
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.14f to ObsidianCanvas.copy(alpha = 0.58f),
                                0.50f to ObsidianCanvas.copy(alpha = 0.86f),
                                0.86f to ObsidianCanvas.copy(alpha = 0.58f),
                                1.00f to Color.Transparent
                            )
                        )
                )
                // Soft vertical fade into ObsidianCanvas at top/bottom edges
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.00f to ObsidianCanvas.copy(alpha = 0.96f),
                                0.16f to Color.Transparent,
                                0.84f to Color.Transparent,
                                1.00f to ObsidianCanvas.copy(alpha = 0.96f)
                            )
                        )
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * Compact swipeable variation carousel header above the 3D drum:
 * Displays current theme title + subtitle, left/right tap steppers, 5 interactive variation dots,
 * and live app position counter.
 */
@Composable
fun WheelThemeSwitcherBar(
    theme: WheelPickerTheme,
    activeAccent: Color,
    slideDirection: Int,
    itemPosition: Int,
    totalCount: Int,
    onPreviousTheme: () -> Unit,
    onNextTheme: () -> Unit,
    onSelectTheme: (WheelPickerTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = ObsidianCanvas.copy(alpha = 0.86f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.30f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("launcher_wheel_theme_switcher")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onPreviousTheme)
                            .testTag("launcher_wheel_prev_theme"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.launcher_wheel_prev_theme_cd),
                            tint = activeAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedContent(
                        targetState = theme,
                        transitionSpec = {
                            val dir = if (slideDirection >= 0) 1 else -1
                            (slideInHorizontally(tween(200)) { dir * it / 3 } + fadeIn(tween(180)))
                                .togetherWith(
                                    slideOutHorizontally(tween(180)) { -dir * it / 3 } + fadeOut(tween(150))
                                )
                        },
                        label = "wheelThemeTitle",
                        modifier = Modifier.weight(1f)
                    ) { current ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(current.primaryAccent)
                                )
                                Text(
                                    text = current.displayName,
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 1.2.sp
                                    ),
                                    color = AlabasterInk,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = current.subtitle,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 9.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = current.textMuted,
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onNextTheme)
                            .testTag("launcher_wheel_next_theme"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.launcher_wheel_next_theme_cd),
                            tint = activeAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = stringResource(R.string.launcher_wheel_count, itemPosition, totalCount),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = activeAccent.copy(alpha = 0.88f),
                modifier = Modifier.testTag("launcher_wheel_position_counter")
            )
        }

        // Bottom micro-row: swipe hint + 5 interactive variation indicator pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val modeHintRes = when (theme) {
                WheelPickerTheme.HOLO_CYBER -> R.string.launcher_mode_hint_holo
                WheelPickerTheme.GRIMOIRE_OCCULT -> R.string.launcher_mode_hint_grimoire
                WheelPickerTheme.COSMIC_VOID -> R.string.launcher_mode_hint_cosmic
                WheelPickerTheme.BIOPUNK_ORGANIC -> R.string.launcher_mode_hint_biopunk
                WheelPickerTheme.STEAM_DIESEL -> R.string.launcher_mode_hint_diesel
            }
            Text(
                text = stringResource(modeHintRes),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    letterSpacing = 0.4.sp
                ),
                color = theme.textMuted
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WheelPickerTheme.entries.forEach { option ->
                    val selected = option == theme
                    val pillWidth by animateDpAsState(
                        targetValue = if (selected) 18.dp else 6.dp,
                        animationSpec = tween(200),
                        label = "themeDotWidth"
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectTheme(option) }
                            .padding(horizontal = 4.dp, vertical = 8.dp)
                            .testTag("launcher_wheel_dot_${option.storageKey}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(pillWidth)
                                .clip(CircleShape)
                                .background(
                                    if (selected) option.primaryAccent else option.primaryAccent.copy(alpha = 0.22f)
                                )
                        )
                    }
                }
            }
        }
    }
}
