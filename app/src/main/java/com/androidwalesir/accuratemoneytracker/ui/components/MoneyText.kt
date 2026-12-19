package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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

/** One total in a tinted tile (spent, income, net); the tint follows [color]. Pass Color.Unspecified for neutral. */
@Composable
fun MoneyStatTile(icon: String, label: String, value: Money, color: Color, modifier: Modifier = Modifier) {
    val tint = if (color == Color.Unspecified) androidx.compose.material3.MaterialTheme.colorScheme.primary else color
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.10f),
        modifier = modifier,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                "$icon $label", maxLines = 1,
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MoneyText(value, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = color)
        }
    }
}
