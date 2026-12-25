package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

/** [style], smaller if one of [texts] would be cut at [width]: with the phone's large text "14.4K" must not become "14.4". */
@Composable
fun rememberFittingStyle(texts: List<String>, style: TextStyle, width: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, width, density) { measurer.fitting(texts, style, with(density) { width.toPx() }) }
}

/** The longest few decide for all, so that they look alike. */
fun TextMeasurer.fitting(texts: List<String>, style: TextStyle, maxPx: Float): TextStyle {
    val longest = texts.distinct().sortedByDescending { it.length }.take(3)
    var s = style
    while (s.fontSize.value > 6f && longest.any { measure(it, s, maxLines = 1, softWrap = false).size.width > maxPx }) s = s.copy(fontSize = s.fontSize * 0.94f)
    return s
}
