package com.androidwalesir.accuratemoneytracker.ui.theme

import androidx.annotation.RequiresApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.luminance
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.androidwalesir.accuratemoneytracker.data.prefs.ThemeMode

@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.AMOLED -> true
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    design: AppDesign = AppDesign.NONE,
    content: @Composable () -> Unit,
) {
    val dark = isAppInDarkTheme(mode)
    val context = LocalContext.current
    val colors = Designs.colors(design)
    val base: ColorScheme = when {
        colors != null -> remember(design) { colors.scheme() }
        else -> plainScheme(context, dark, dynamicColor, mode == ThemeMode.AMOLED)
    }
    val scheme = base
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = AppTypography,
        shapes = AppShapes,
    ) { // Text on a colour Material doesn't know (a design's solid sheet) would be black otherwise.
        CompositionLocalProvider(LocalDesign provides colors, LocalContentColor provides scheme.onSurface, content = content) }
}

/** The colours without a design. */
fun plainScheme(context: android.content.Context, dark: Boolean, dynamicColor: Boolean, amoled: Boolean): ColorScheme = when {
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).withMatchingContainers(dark) { palette, shade -> accent(context, palette, shade) }
    dark -> DarkFallback
    else -> LightFallback
}.let { if (amoled) it.amoled() else it }

/**
 * Since Android 16 the phone's dark colours can hold a light container, and its grey style has dark ones in the light theme.
 * The app lays containers thinly over the background, where the text made for such a one can't be read. So those take the
 * usual tones of the same palette. [tone] gives shade 100, 700 or 900 of accent palette 1 to 3.
 */
internal fun ColorScheme.withMatchingContainers(dark: Boolean, tone: (palette: Int, shade: Int) -> Color): ColorScheme {
    fun fits(c: Color) = if (dark) c.luminance() < 0.2f else c.luminance() > 0.4f
    val (ground, text) = if (dark) 700 to 100 else 100 to 900
    var s = this
    if (!fits(primaryContainer)) s = s.copy(primaryContainer = tone(1, ground), onPrimaryContainer = tone(1, text))
    if (!fits(secondaryContainer)) s = s.copy(secondaryContainer = tone(2, ground), onSecondaryContainer = tone(2, text))
    if (!fits(tertiaryContainer)) s = s.copy(tertiaryContainer = tone(3, ground), onTertiaryContainer = tone(3, text))
    return s
}

@RequiresApi(Build.VERSION_CODES.S)
private fun accent(context: android.content.Context, palette: Int, shade: Int): Color = Color(
    context.getColor(
        when (palette * 1000 + shade) {
            1100 -> android.R.color.system_accent1_100
            1700 -> android.R.color.system_accent1_700
            1900 -> android.R.color.system_accent1_900
            2100 -> android.R.color.system_accent2_100
            2700 -> android.R.color.system_accent2_700
            2900 -> android.R.color.system_accent2_900
            3100 -> android.R.color.system_accent3_100
            3700 -> android.R.color.system_accent3_700
            else -> android.R.color.system_accent3_900
        }
    )
)

/** A day's background and text colour for each [com.androidwalesir.accuratemoneytracker.domain.CalendarMath.heatLevel] (0 to 4). */
fun heatColors(scheme: ColorScheme, design: DesignColors?): List<Pair<Color, Color>> = (0..4).map { level ->
    if (design != null) when (level) { 0 -> design.cell; 1 -> design.heat1; 2, 3 -> design.heat2; else -> design.heat3 } to if (level == 4) design.onHeat3 else if (level == 3) scheme.onPrimaryContainer else scheme.onSurface
    else (if (level == 0) scheme.surfaceContainerLow else androidx.compose.ui.graphics.lerp(scheme.surfaceContainerHigh, scheme.primaryContainer, level / 4f)) to if (level >= 3) scheme.onPrimaryContainer else scheme.onSurface
}

private fun ColorScheme.amoled() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF202020),
)

@Composable
fun incomeColor(): Color = LocalDesign.current?.green ?:
    if (MaterialTheme.colorScheme.background.luminanceIsDark()) MoneyColors.IncomeDark else MoneyColors.IncomeLight

@Composable
fun expenseColor(): Color = LocalDesign.current?.red ?:
    if (MaterialTheme.colorScheme.background.luminanceIsDark()) MoneyColors.ExpenseDark else MoneyColors.ExpenseLight

private fun Color.luminanceIsDark() = (0.299 * red + 0.587 * green + 0.114 * blue) < 0.5
