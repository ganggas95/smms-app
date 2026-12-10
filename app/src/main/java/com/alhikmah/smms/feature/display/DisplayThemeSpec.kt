package com.alhikmah.smms.feature.display

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.alhikmah.smms.domain.model.DisplayThemeId

enum class PrayerLayoutStyle {
    /** Classic 2-column split: Next prayer on left (42%), 5-prayer list on right (58%). */
    SPLIT_LEFT,

    /** Horizontal hero banner for next prayer on top + 5 prayer cards in a row below. */
    TOP_BANNER_GRID,

    /** Reversed 2-column split: 5-prayer list on left (56%), Next prayer + countdown on right (44%). */
    SPLIT_RIGHT,
}

/**
 * Screen-level component placement. [STANDARD] keeps the existing header + content card layout;
 * [HERO_OVERLAY] replaces the prayer slide with a full-bleed photo, a three-zone overlay header,
 * and a bottom prayer strip. Theme-specific component flags below only apply to hero templates.
 */
enum class DisplayTemplate {
    STANDARD,
    HERO_OVERLAY,
}

data class DisplayThemeSpec(
    val id: DisplayThemeId,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val card: Color,
    val innerCard: Color,
    val cardBorder: Color,
    val accent: Color,
    val highlight: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val subtleText: Color,
    val nextRowBackground: Color,
    val priorityScrim: Color,
    val cardCornerDp: Int,
    val prayerLayout: PrayerLayoutStyle,
    val template: DisplayTemplate = DisplayTemplate.STANDARD,
    /** True when cards/header use a light panel with dark text. Priority views then need light text. */
    val lightPanels: Boolean = false,
    /** Foreground colour used inside the orange "next prayer" block. */
    val highlightContent: Color = Color.White,
    val showModeChip: Boolean = false,
    val showEventBanner: Boolean = false,
    val showSettingsBadge: Boolean = false,
)

val LocalDisplayTheme = staticCompositionLocalOf { displayThemeSpec(DisplayThemeId.AL_HIKMAH) }

data class FridayCardTextColors(
    val label: Color,
    val date: Color,
)

/**
 * Friday cards use accent/highlight on dark panels, but those colours have poor contrast on the
 * light glass panels used by SINEMATIK and MINIMALIS_SIANG. Light panels therefore use the theme's
 * primary text for both the label and the date.
 */
fun fridayCardTextColors(theme: DisplayThemeSpec): FridayCardTextColors =
    if (theme.lightPanels) {
        FridayCardTextColors(label = theme.primaryText, date = theme.primaryText)
    } else {
        FridayCardTextColors(label = theme.accent, date = theme.highlight)
    }

@Composable
fun ProvideDisplayTheme(themeId: DisplayThemeId, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDisplayTheme provides displayThemeSpec(themeId), content = content)
}

fun displayThemeSpec(id: DisplayThemeId): DisplayThemeSpec = when (id) {
    DisplayThemeId.AL_HIKMAH -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF06131A),
        backgroundBottom = Color(0xFF0A1F2A),
        card = Color(0xCC0B2230),
        innerCard = Color(0x66061A24),
        cardBorder = Color(0x332DD4BF),
        accent = Color(0xFF2DD4BF),
        highlight = Color(0xFFFFD166),
        primaryText = Color.White,
        secondaryText = Color(0xFFD7E6EA),
        mutedText = Color(0xFF8FB3BC),
        subtleText = Color(0xFF5E7D86),
        nextRowBackground = Color.Transparent,
        priorityScrim = Color(0xEE06131A),
        cardCornerDp = 28,
        prayerLayout = PrayerLayoutStyle.SPLIT_LEFT,
    )

    DisplayThemeId.ZAMRUD_NABAWI -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF051C14),
        backgroundBottom = Color(0xFF0A2E20),
        card = Color(0xCC0B2B1E),
        innerCard = Color(0x77061F15),
        cardBorder = Color(0x55EAB308),
        accent = Color(0xFF34D399),
        highlight = Color(0xFFFACC15),
        primaryText = Color(0xFFF8FAFC),
        secondaryText = Color(0xFFD1FAE5),
        mutedText = Color(0xFF86EFAC),
        subtleText = Color(0xFF4ADE80),
        nextRowBackground = Color(0x33FACC15),
        priorityScrim = Color(0xEE051C14),
        cardCornerDp = 24,
        prayerLayout = PrayerLayoutStyle.TOP_BANNER_GRID,
    )

    DisplayThemeId.NUSANTARA_HANGAT -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF1A110B),
        backgroundBottom = Color(0xFF2B1C12),
        card = Color(0xCC281910),
        innerCard = Color(0x7719100A),
        cardBorder = Color(0x44F59E0B),
        accent = Color(0xFFFBBF24),
        highlight = Color(0xFFFB923C),
        primaryText = Color(0xFFFFFBEB),
        secondaryText = Color(0xFFFDE68A),
        mutedText = Color(0xFFD6B59C),
        subtleText = Color(0xFFA88972),
        nextRowBackground = Color(0x28FB923C),
        priorityScrim = Color(0xEE1A110B),
        cardCornerDp = 30,
        prayerLayout = PrayerLayoutStyle.SPLIT_RIGHT,
    )

    DisplayThemeId.MINIMALIS_SIANG -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFFF1F5F9),
        backgroundBottom = Color(0xFFE2E8F0),
        card = Color(0xEBFFFFFF),
        innerCard = Color(0xFFF1F5F9),
        cardBorder = Color(0x330F766E),
        accent = Color(0xFF0F766E),
        highlight = Color(0xFFD97706),
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF334155),
        mutedText = Color(0xFF475569),
        subtleText = Color(0xFF64748B),
        nextRowBackground = Color(0x1A0F766E),
        priorityScrim = Color(0xF50F172A),
        cardCornerDp = 24,
        prayerLayout = PrayerLayoutStyle.SPLIT_LEFT,
        lightPanels = true,
    )

    DisplayThemeId.KUBAH_MALAM -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF090F24),
        backgroundBottom = Color(0xFF111C44),
        card = Color(0xCC111B3D),
        innerCard = Color(0x770B132B),
        cardBorder = Color(0x4438BDF8),
        accent = Color(0xFF38BDF8),
        highlight = Color(0xFFFDE047),
        primaryText = Color.White,
        secondaryText = Color(0xFFCBD5E1),
        mutedText = Color(0xFF94A3B8),
        subtleText = Color(0xFF64748B),
        nextRowBackground = Color(0x3338BDF8),
        priorityScrim = Color(0xEE090F24),
        cardCornerDp = 20,
        prayerLayout = PrayerLayoutStyle.SPLIT_LEFT,
    )

    DisplayThemeId.MONOKROM_KONTRAS -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF000000),
        backgroundBottom = Color(0xFF0A0A0A),
        card = Color(0xE6111111),
        innerCard = Color(0xFF1A1A1A),
        cardBorder = Color(0x66FFFFFF),
        accent = Color(0xFFFACC15),
        highlight = Color(0xFFFFFFFF),
        primaryText = Color.White,
        secondaryText = Color(0xFFE5E5E5),
        mutedText = Color(0xFFB3B3B3),
        subtleText = Color(0xFF808080),
        nextRowBackground = Color(0x33FACC15),
        priorityScrim = Color(0xF2000000),
        cardCornerDp = 14,
        prayerLayout = PrayerLayoutStyle.TOP_BANNER_GRID,
    )

    DisplayThemeId.SINEMATIK -> DisplayThemeSpec(
        id = id,
        backgroundTop = Color(0xFF0B1E2A),
        backgroundBottom = Color(0xFF1E3A4A),
        card = Color(0xE6F8FAFC),
        innerCard = Color(0xB3FFFFFF),
        cardBorder = Color(0x66FFFFFF),
        accent = Color(0xFF0F766E),
        highlight = Color(0xFFF59E0B),
        primaryText = Color(0xFF0F172A),
        secondaryText = Color(0xFF334155),
        mutedText = Color(0xFF475569),
        subtleText = Color(0xFF64748B),
        nextRowBackground = Color(0x33F59E0B),
        priorityScrim = Color(0xEE0B1220),
        cardCornerDp = 24,
        // The hero renderer owns the prayer bar placement; the standard split is only a fallback.
        prayerLayout = PrayerLayoutStyle.SPLIT_LEFT,
        template = DisplayTemplate.HERO_OVERLAY,
        lightPanels = true,
        highlightContent = Color.White,
        showModeChip = true,
        showEventBanner = true,
        showSettingsBadge = true,
    )
}
