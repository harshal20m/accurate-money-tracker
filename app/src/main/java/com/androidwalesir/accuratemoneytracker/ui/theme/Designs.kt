package com.androidwalesir.accuratemoneytracker.ui.theme

import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign

/**
 * The colours that go with a wallpaper. Cards and day cells are see-through; everything that floats over other content
 * (sheets, dialogs, menus) uses solid colours made from them, see [scheme].
 */
@Immutable
data class DesignColors(
    val dark: Boolean,
    /** The plain colour behind everything, and under see-through ones where they must be solid. */
    val base: Color,
    /** How much of [base] lies over the wallpaper on screens with lists, so their text stays easy to read. */
    val calm: Float,
    val text: Color, val muted: Color, val card: Color, val tile: Color, val line: Color,
    val cell: Color, val heat1: Color, val heat2: Color, val heat3: Color, val onHeat3: Color,
    val accent: Color, val onAccent: Color, val nav: Color, val navOn: Color,
    val aiButton: Color, val onAiButton: Color, val addButton: Color, val onAddButton: Color,
    val red: Color, val green: Color,
    /** Behind the calendar's title, and behind the weekdays. */
    val veil: Color, val strip: Color,
    /** A light design whose wallpaper ends in a dark colour: the phone's own buttons there must be light. */
    val darkBottom: Boolean = false,
) {
    /** [card] as it looks on the plain colour. */
    val solidCard: Color get() = card.compositeOver(base)

    /**
     * Screens draw on the wallpaper, so background and surface are see-through. They keep the colour of [base] in them,
     * because the app asks them whether it's dark.
     */
    fun scheme(): ColorScheme {
        fun up(part: Float) = lerp(base, text, part)
        val clear = base.copy(alpha = 0f)
        val soft = navOn.compositeOver(base)
        val warm = lerp(base, aiButton, if (dark) 0.45f else 0.55f)
        val alarm = lerp(base, red, if (dark) 0.35f else 0.22f)
        return (if (dark) darkColorScheme() else lightColorScheme()).copy(
            primary = accent, onPrimary = onAccent, primaryContainer = soft, onPrimaryContainer = text, inversePrimary = lerp(accent, base, 0.3f),
            secondary = muted, onSecondary = base, secondaryContainer = lerp(soft, base, 0.2f), onSecondaryContainer = text,
            tertiary = lerp(accent, text, 0.35f), onTertiary = base, tertiaryContainer = warm, onTertiaryContainer = text,
            error = red, onError = if (dark) Color(0xFF3A0906) else Color.White, errorContainer = alarm, onErrorContainer = text,
            background = clear, onBackground = text, surface = clear, onSurface = text, surfaceTint = accent,
            surfaceVariant = up(0.12f), onSurfaceVariant = muted, outline = lerp(muted, base, 0.25f), outlineVariant = lerp(base, muted, 0.35f),
            inverseSurface = text, inverseOnSurface = base,
            surfaceBright = up(0.02f), surfaceDim = up(0.08f), surfaceContainerLowest = base,
            surfaceContainerLow = card, surfaceContainer = up(0.05f), surfaceContainerHigh = up(0.08f), surfaceContainerHighest = up(0.12f),
        )
    }
}

/** The chosen design, or null for the app's plain look. */
val LocalDesign = staticCompositionLocalOf<DesignColors?> { null }

/** A card's colour where something behind it must not show: rows that are swiped aside, sheets. */
@Composable
fun solidCard(): Color = LocalDesign.current?.solidCard ?: MaterialTheme.colorScheme.surfaceContainerLow

/** The page's colour where it must be solid. */
@Composable
fun solidSurface(): Color = LocalDesign.current?.base ?: MaterialTheme.colorScheme.surface

/** For every bottom sheet: with a design, Material's own choice would let the screen shine through. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun sheetColor(): Color = LocalDesign.current?.solidCard ?: BottomSheetDefaults.ContainerColor

object Designs {
    fun colors(d: AppDesign): DesignColors? = all[d]

    private val all: Map<AppDesign, DesignColors> = mapOf(
        AppDesign.AURORA to DesignColors(
            dark = true, base = Color(0xFF0B2233), calm = 0.45f,
            text = Color(0xFFEAF6F4), muted = Color(0xFFA9C6CB), card = Color(0x9E0A1E2C), tile = Color(0x2178DCC8), line = Color(0x29A0F0DC),
            cell = Color(0x990C2230), heat1 = Color(0x9E287878), heat2 = Color(0xAD2AA88C), heat3 = Color(0xFF4FE3AE), onHeat3 = Color(0xFF04241B),
            accent = Color(0xFF5CEBB8), onAccent = Color(0xFF04241B), nav = Color(0xE6091B28), navOn = Color(0x385CEBB8), aiButton = Color(0xFF8E7BFF),
            onAiButton = Color(0xFFFFFFFF), addButton = Color(0xFF5CEBB8), onAddButton = Color(0xFF04241B), red = Color(0xFFFF9C93), green = Color(0xFF7BF0B9),
            veil = Color(0x00071426), strip = Color(0x590A1E2C),
        ),
        AppDesign.BOTANICAL to DesignColors(
            dark = false, base = Color(0xFFFAF3E4), calm = 0.74f,
            text = Color(0xFF2F3A2C), muted = Color(0xFF606553), card = Color(0xDBFFFCF4), tile = Color(0x337E9B76), line = Color(0x335F7D5B),
            cell = Color(0xD6FFFCF4), heat1 = Color(0xF0D6E2C9), heat2 = Color(0xF2ACC29E), heat3 = Color(0xFF5F7D5B), onHeat3 = Color(0xFFFFFFFF),
            accent = Color(0xFF557252), onAccent = Color(0xFFFFFFFF), nav = Color(0xF2FFFBF2), navOn = Color(0xFFDCE6CF), aiButton = Color(0xFFF1D3A6),
            onAiButton = Color(0xFF4A3312), addButton = Color(0xFFC9714E), onAddButton = Color(0xFFFFFFFF), red = Color(0xFFB0492F), green = Color(0xFF3F7A48),
            veil = Color(0xE0FAF3E4), strip = Color(0xCCFFFCF4),
        ),
        AppDesign.CITY_LIGHTS to DesignColors(
            dark = true, base = Color(0xFF2B1C50), calm = 0.66f,
            text = Color(0xFFFFF3EA), muted = Color(0xFFE3C5D2), card = Color(0xB8261846), tile = Color(0x26FFC896), line = Color(0x2EFFD6B4),
            cell = Color(0x8F2A1A4C), heat1 = Color(0xBD783C78), heat2 = Color(0xD1CE5C7A), heat3 = Color(0xFFFFB871), onHeat3 = Color(0xFF3A1838),
            accent = Color(0xFFFFB871), onAccent = Color(0xFF3A1838), nav = Color(0xEB211640), navOn = Color(0x3DFFB871), aiButton = Color(0xFFD96A93),
            onAiButton = Color(0xFFFFFFFF), addButton = Color(0xFFFFB871), onAddButton = Color(0xFF3A1838), red = Color(0xFFFFADA2), green = Color(0xFFA6EFB9),
            veil = Color(0x40231B4D), strip = Color(0x66261846),
        ),
        AppDesign.MOUNTAIN_DAWN to DesignColors(
            dark = false, base = Color(0xFFFFF0E3), calm = 0.5f,
            text = Color(0xFF2B3B42), muted = Color(0xFF5C5E64), card = Color(0xCCFFFAF4), tile = Color(0x3DF6AA8C), line = Color(0x8CFFFFFF),
            cell = Color(0xC2FFFAF5), heat1 = Color(0xEBFFDBC4), heat2 = Color(0xF0F6B098), heat3 = Color(0xFFD9775F), onHeat3 = Color(0xFFFFFFFF),
            accent = Color(0xFF2F6270), onAccent = Color(0xFFFFFFFF), nav = Color(0xF2FFFAF5), navOn = Color(0xFFFAD9C6), aiButton = Color(0xFFFFE2B0),
            onAiButton = Color(0xFF54390C), addButton = Color(0xFF2F6270), onAddButton = Color(0xFFFFFFFF), red = Color(0xFFB8462F), green = Color(0xFF2C7660),
            veil = Color(0x00FFE1C4), strip = Color(0x80FFFAF4), darkBottom = true,
        ),
        AppDesign.BLOCK_PRINT to DesignColors(
            dark = false, base = Color(0xFFF7F0E1), calm = 0.9f,
            text = Color(0xFF1D2E55), muted = Color(0xFF575E7C), card = Color(0xEBFDF8EC), tile = Color(0x1723407A), line = Color(0x3D23407A),
            cell = Color(0xEDFDF8EC), heat1 = Color(0xF5DAE0F0), heat2 = Color(0xF7A8B8DC), heat3 = Color(0xFF23407A), onHeat3 = Color(0xFFFFFFFF),
            accent = Color(0xFF23407A), onAccent = Color(0xFFFFFFFF), nav = Color(0xF7FDF8EC), navOn = Color(0xFFDBE1F0), aiButton = Color(0xFFF0C9A8),
            onAiButton = Color(0xFF57200F), addButton = Color(0xFFB5452F), onAddButton = Color(0xFFFFFFFF), red = Color(0xFFB5452F), green = Color(0xFF2E7650),
            veil = Color(0xEDF7F0E1), strip = Color(0xEBFDF8EC), darkBottom = true,
        ),
        AppDesign.GREAT_WAVES to DesignColors(
            dark = false, base = Color(0xFFEAF6F4), calm = 0.84f,
            text = Color(0xFF123B49), muted = Color(0xFF466670), card = Color(0xD6FAFEFD), tile = Color(0x1F1F6F86), line = Color(0x2E1F6F86),
            cell = Color(0xD6F9FDFC), heat1 = Color(0xF2C6E5E4), heat2 = Color(0xF588C4CA), heat3 = Color(0xFF1F6F86), onHeat3 = Color(0xFFFFFFFF),
            accent = Color(0xFF1F6F86), onAccent = Color(0xFFFFFFFF), nav = Color(0xF5FAFEFD), navOn = Color(0xFFCDE7E7), aiButton = Color(0xFFF8E3AE),
            onAiButton = Color(0xFF4C3A07), addButton = Color(0xFFF2654C), onAddButton = Color(0xFFFFFFFF), red = Color(0xFFC8432C), green = Color(0xFF1F7A5E),
            veil = Color(0x00E6F4F1), strip = Color(0xB8FAFEFD), darkBottom = true,
        ),
        AppDesign.POP_SHAPES to DesignColors(
            dark = false, base = Color(0xFFFFF6F2), calm = 0.82f,
            text = Color(0xFF2D2A45), muted = Color(0xFF625F79), card = Color(0xE0FFFFFF), tile = Color(0x1C6C7BFF), line = Color(0x142D2A45),
            cell = Color(0xE0FFFFFF), heat1 = Color(0xF7FFE2D9), heat2 = Color(0xF7FFB0A3), heat3 = Color(0xFFFF7A6B), onHeat3 = Color(0xFF45100A),
            accent = Color(0xFF4E5CE3), onAccent = Color(0xFFFFFFFF), nav = Color(0xF5FFFFFF), navOn = Color(0xFFE2E4FF), aiButton = Color(0xFFFFD988),
            onAiButton = Color(0xFF4D3600), addButton = Color(0xFF5C6BF2), onAddButton = Color(0xFFFFFFFF), red = Color(0xFFC63B2B), green = Color(0xFF177866),
            veil = Color(0xE0FFF4F0), strip = Color(0xD6FFFFFF),
        ),
        AppDesign.MIDNIGHT_GOLD to DesignColors(
            dark = true, base = Color(0xFF1A1A1F), calm = 0.4f,
            text = Color(0xFFF5EEDC), muted = Color(0xFFB4AA94), card = Color(0xC71C1B21), tile = Color(0x1AE6BE6E), line = Color(0x38E6C378),
            cell = Color(0xCC1E1D24), heat1 = Color(0xE64A3E28), heat2 = Color(0xEB846634), heat3 = Color(0xFFE3BC6B), onHeat3 = Color(0xFF241A05),
            accent = Color(0xFFE3BC6B), onAccent = Color(0xFF241A05), nav = Color(0xF218171C), navOn = Color(0x38E3BC6B), aiButton = Color(0xFF3A3540),
            onAiButton = Color(0xFFF3D88F), addButton = Color(0xFFE3BC6B), onAddButton = Color(0xFF241A05), red = Color(0xFFF39A86), green = Color(0xFF9AD6A4),
            veil = Color(0x7316171C), strip = Color(0x991C1B21),
        ),
        AppDesign.EMERALD_DECO to DesignColors(
            dark = true, base = Color(0xFF0B2A23), calm = 0.42f,
            text = Color(0xFFF4F0DD), muted = Color(0xFFABC0B1), card = Color(0xC70B2620), tile = Color(0x1FE0C27A), line = Color(0x38E0C27A),
            cell = Color(0xCC0D2C25), heat1 = Color(0xE61F5746), heat2 = Color(0xEB3B8263), heat3 = Color(0xFFE0C27A), onHeat3 = Color(0xFF1D2410),
            accent = Color(0xFFE0C27A), onAccent = Color(0xFF1D2410), nav = Color(0xF2092119), navOn = Color(0x38E0C27A), aiButton = Color(0xFF2F7A5E),
            onAiButton = Color(0xFFF7F1D9), addButton = Color(0xFFE0C27A), onAddButton = Color(0xFF1D2410), red = Color(0xFFFF9F8C), green = Color(0xFF8FE0A8),
            veil = Color(0x73082019), strip = Color(0x990B2620),
        ),
        AppDesign.ROSE_NOIR to DesignColors(
            dark = true, base = Color(0xFF23121B), calm = 0.4f,
            text = Color(0xFFFBEDE9), muted = Color(0xFFCBABAE), card = Color(0xC7241219), tile = Color(0x1FF0B3A4), line = Color(0x38F0B3A4),
            cell = Color(0xCC27141D), heat1 = Color(0xE6552A3B), heat2 = Color(0xEB8F4A5C), heat3 = Color(0xFFF0B3A4), onHeat3 = Color(0xFF35131C),
            accent = Color(0xFFF0B3A4), onAccent = Color(0xFF35131C), nav = Color(0xF21E0F17), navOn = Color(0x38F0B3A4), aiButton = Color(0xFF7A3B52),
            onAiButton = Color(0xFFFFE9E2), addButton = Color(0xFFF0B3A4), onAddButton = Color(0xFF35131C), red = Color(0xFFFF8F8F), green = Color(0xFF9CDDA6),
            veil = Color(0x731E0F17), strip = Color(0x99241219),
        ),
        AppDesign.CELESTIAL to DesignColors(
            dark = true, base = Color(0xFF111A45), calm = 0.44f,
            text = Color(0xFFF1F2FF), muted = Color(0xFFB0BAE2), card = Color(0xC2101840), tile = Color(0x26A9BBFF), line = Color(0x38C4D0FF),
            cell = Color(0xC7131C4A), heat1 = Color(0xE62C3C86), heat2 = Color(0xEB5268C4), heat3 = Color(0xFFF2D896), onHeat3 = Color(0xFF2B2205),
            accent = Color(0xFFB9C8FF), onAccent = Color(0xFF131D4F), nav = Color(0xF20D1438), navOn = Color(0x38B9C8FF), aiButton = Color(0xFF5268C4),
            onAiButton = Color(0xFFFFFFFF), addButton = Color(0xFFF2D896), onAddButton = Color(0xFF2B2205), red = Color(0xFFFF9E9A), green = Color(0xFF93E3B4),
            veil = Color(0x4D0B1236), strip = Color(0x99101840),
        ),
        AppDesign.BLACK_MARBLE to DesignColors(
            dark = true, base = Color(0xFF16171B), calm = 0.4f,
            text = Color(0xFFF4F5F7), muted = Color(0xFFB0B4BD), card = Color(0xC7191A1F), tile = Color(0x1FDDE2EA), line = Color(0x38DDE2EA),
            cell = Color(0xCC1B1C21), heat1 = Color(0xE63A3D45), heat2 = Color(0xEB676C77), heat3 = Color(0xFFDDE2EA), onHeat3 = Color(0xFF17181C),
            accent = Color(0xFFDDE2EA), onAccent = Color(0xFF17181C), nav = Color(0xF2131417), navOn = Color(0x38DDE2EA), aiButton = Color(0xFF3F434D),
            onAiButton = Color(0xFFF4F5F7), addButton = Color(0xFFDDE2EA), onAddButton = Color(0xFF17181C), red = Color(0xFFFF9A8C), green = Color(0xFF92DBA6),
            veil = Color(0x66121316), strip = Color(0x99191A1F),
        ),
        AppDesign.AMETHYST to DesignColors(
            dark = true, base = Color(0xFF1D1036), calm = 0.42f,
            text = Color(0xFFF6EFFF), muted = Color(0xFFC1ADDE), card = Color(0xC21C0F34), tile = Color(0x26CDAEFF), line = Color(0x38CDAEFF),
            cell = Color(0xC7201139), heat1 = Color(0xE6472A7A), heat2 = Color(0xEB7A4FC0), heat3 = Color(0xFFCFB1FF), onHeat3 = Color(0xFF2A1152),
            accent = Color(0xFFCFB1FF), onAccent = Color(0xFF2A1152), nav = Color(0xF2180D2D), navOn = Color(0x38CFB1FF), aiButton = Color(0xFFE08BC4),
            onAiButton = Color(0xFF3A0E2C), addButton = Color(0xFFCFB1FF), onAddButton = Color(0xFF2A1152), red = Color(0xFFFF9DA6), green = Color(0xFF93E3B8),
            veil = Color(0x66150B28), strip = Color(0x991C0F34),
        ),
    )
}
