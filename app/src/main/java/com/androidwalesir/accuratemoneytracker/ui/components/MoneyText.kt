package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting

/** Formatted amount; TalkBack reads it in words ("250.00 Indian rupees"). */
@Composable
fun MoneyText(
    money: Money,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val f = LocalFormatting.current.money
    val spoken = f.formatSpoken(money)
    Text(
        text = f.format(money),
        style = style,
        color = color,
        modifier = modifier.semantics { contentDescription = spoken },
    )
}

/**
 * One total in a tinted tile (spent, income, net); the tint follows [color] (Color.Unspecified for neutral).
 * The full amount is shown when it fits; otherwise the region's short form ("₹2.35Cr", "$1.5M").
 * Screen readers always hear the full amount. With [onClick] the tile springs and opens details.
 */
@Composable
fun MoneyStatTile(
    icon: String,
    label: String,
    value: Money,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val theme = androidx.compose.material3.MaterialTheme
    val tint = if (color == Color.Unspecified) theme.colorScheme.primary else color
    val f = LocalFormatting.current.money
    val style = theme.typography.titleMedium
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
    val clickable = if (onClick != null) Modifier.pressScale(source)
        .clip(shape).clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick)
    else Modifier
    androidx.compose.material3.Surface(shape = shape, color = com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign.current?.tile ?: tint.copy(alpha = 0.10f), modifier = modifier.then(clickable)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val max = constraints.maxWidth
            fun fits(text: String, st: androidx.compose.ui.text.TextStyle) =
                measurer.measure(text, st, maxLines = 1, softWrap = false).size.width <= max
            // Full amount, then the short form with fewer and fewer decimals, then a smaller font.
            val candidates = listOf(f.format(value), f.formatCompactCurrency(value, 2), f.formatCompactCurrency(value, 1), f.formatCompactCurrency(value, 0))
            val text = candidates.firstOrNull { fits(it, style) } ?: candidates.last()
            var shown = style
            while (!fits(text, shown) && shown.fontSize.value > 11f) shown = shown.copy(fontSize = shown.fontSize * 0.9f)
            androidx.compose.foundation.layout.Column {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    val arrow = if (onClick != null) with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() } else 0f
                    Text(
                        "$icon $label", maxLines = 1, modifier = Modifier.weight(1f, fill = false),
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = measurer.fitting(listOf("$icon $label"), theme.typography.labelMedium, max - arrow), color = theme.colorScheme.onSurfaceVariant,
                    )
                    if (onClick != null) androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                        Modifier.size(16.dp), tint = theme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text,
                    style = shown, color = color, maxLines = 1, softWrap = false,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { contentDescription = f.formatSpoken(value) },
                )
            }
        }
    }
}
