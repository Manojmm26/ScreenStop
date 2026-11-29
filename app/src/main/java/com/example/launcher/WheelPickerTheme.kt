package com.example.launcher

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DistractingCategory
import com.example.data.InstalledAppInfo
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SignalVermilion
import com.example.ui.theme.SpaceGroteskFontFamily

enum class WheelPickerTheme(
    val storageKey: String,
    val displayName: String,
    val subtitle: String,
    @DrawableRes val backdropRes: Int?,
    val backdropAlpha: Float,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val tertiaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val scrubberTrackTint: Color,
    val surfaceBorderTint: Color,
    val fontFamily: FontFamily,
    val focusedLetterSpacing: TextUnit,
    val unfocusedLetterSpacing: TextUnit
) {
    HOLO_CYBER(
        storageKey = "holo_cyber",
        displayName = "CYBER HOLO",
        subtitle = "VERTICAL 3D DRUM",
        backdropRes = null,
        backdropAlpha = 0f,
        primaryAccent = Color(0xFF00F0FF),
        secondaryAccent = Color(0xFFFF2BD6),
        tertiaryAccent = Color(0xFFFFAA1D),
        textPrimary = Color(0xFFF5FCFF),
        textSecondary = Color(0xFFD8FAFF),
        textMuted = Color(0xFF6EA8B8),
        scrubberTrackTint = Color(0xFF063B4D),
        surfaceBorderTint = Color(0xFF00F0FF),
        fontFamily = SpaceGroteskFontFamily,
        focusedLetterSpacing = 0.4.sp,
        unfocusedLetterSpacing = 0.1.sp
    ),
    GRIMOIRE_OCCULT(
        storageKey = "grimoire_occult",
        displayName = "GRIMOIRE",
        subtitle = "ROTARY RUNE DIAL",
        backdropRes = R.drawable.img_wheel_grimoire,
        backdropAlpha = 0.56f,
        primaryAccent = Color(0xFFFF6A1A),
        secondaryAccent = Color(0xFFFFB84D),
        tertiaryAccent = Color(0xFFE0342A),
        textPrimary = Color(0xFFFFF3E0),
        textSecondary = Color(0xFFEBD2B0),
        textMuted = Color(0xFF9E7B5A),
        scrubberTrackTint = Color(0xFF2B1208),
        surfaceBorderTint = Color(0xFFFF7A26),
        fontFamily = FontFamily.Serif,
        focusedLetterSpacing = 0.9.sp,
        unfocusedLetterSpacing = 0.4.sp
    ),
    COSMIC_VOID(
        storageKey = "cosmic_void",
        displayName = "COSMIC VOID",
        subtitle = "2D STAR CHART",
        backdropRes = R.drawable.img_wheel_cosmic,
        backdropAlpha = 0.60f,
        primaryAccent = Color(0xFF66E0FF),
        secondaryAccent = Color(0xFFA86BFF),
        tertiaryAccent = Color(0xFFE2F1FF),
        textPrimary = Color(0xFFF4F9FF),
        textSecondary = Color(0xFFCADBF5),
        textMuted = Color(0xFF7B8FB5),
        scrubberTrackTint = Color(0xFF101936),
        surfaceBorderTint = Color(0xFF8C7AFF),
        fontFamily = SpaceGroteskFontFamily,
        focusedLetterSpacing = 1.4.sp,
        unfocusedLetterSpacing = 0.7.sp
    ),
    BIOPUNK_ORGANIC(
        storageKey = "biopunk_organic",
        displayName = "BIOPUNK",
        subtitle = "CELLULAR BIO-HIVE",
        backdropRes = R.drawable.img_wheel_biopunk,
        backdropAlpha = 0.58f,
        primaryAccent = Color(0xFF7BFF2E),
        secondaryAccent = Color(0xFF1DE986),
        tertiaryAccent = Color(0xFFD9FF3F),
        textPrimary = Color(0xFFF3FFE8),
        textSecondary = Color(0xFFC5F0A4),
        textMuted = Color(0xFF6C9A59),
        scrubberTrackTint = Color(0xFF0D2410),
        surfaceBorderTint = Color(0xFF7BFF2E),
        fontFamily = SpaceGroteskFontFamily,
        focusedLetterSpacing = 0.5.sp,
        unfocusedLetterSpacing = 0.2.sp
    ),
    STEAM_DIESEL(
        storageKey = "steam_diesel",
        displayName = "STEAM-DECO",
        subtitle = "HORIZONTAL BRASS AXLE",
        backdropRes = R.drawable.img_wheel_diesel,
        backdropAlpha = 0.58f,
        primaryAccent = Color(0xFFFF9422),
        secondaryAccent = Color(0xFFD97A36),
        tertiaryAccent = Color(0xFFFFD166),
        textPrimary = Color(0xFFFFF2DB),
        textSecondary = Color(0xFFE0C097),
        textMuted = Color(0xFF947757),
        scrubberTrackTint = Color(0xFF24170D),
        surfaceBorderTint = Color(0xFFD98636),
        fontFamily = JetBrainsMonoFontFamily,
        focusedLetterSpacing = 0.9.sp,
        unfocusedLetterSpacing = 0.4.sp
    );

    fun next(): WheelPickerTheme {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun previous(): WheelPickerTheme {
        val all = entries
        return all[(ordinal - 1 + all.size) % all.size]
    }

    fun resolveFocusedAccent(app: InstalledAppInfo?, isBlocked: Boolean): Color {
        if (app == null) return primaryAccent
        return when {
            isBlocked -> SignalVermilion
            app.isException -> if (this == BIOPUNK_ORGANIC) secondaryAccent else SafeEmerald
            app.todayUsageMinutes >= 30 -> tertiaryAccent
            app.isPrompted || app.category == DistractingCategory.SOCIAL || app.category == DistractingCategory.VIDEO ->
                secondaryAccent
            app.category == DistractingCategory.GAMES || app.category == DistractingCategory.SHOPPING ->
                tertiaryAccent
            else -> primaryAccent
        }
    }

    companion object {
        fun fromStorageKey(key: String?): WheelPickerTheme =
            entries.firstOrNull { it.storageKey == key } ?: HOLO_CYBER
    }
}
