package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
