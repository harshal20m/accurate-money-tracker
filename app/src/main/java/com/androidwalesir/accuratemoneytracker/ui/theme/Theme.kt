package com.androidwalesir.accuratemoneytracker.ui.theme

import androidx.compose.material3.LocalContentColor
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
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    dark -> DarkFallback
    else -> LightFallback
}.let { if (amoled) it.amoled() else it }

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
