package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Choose one, without extras. */
@Composable
fun <T> OptionDialog(title: String, options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) =
    ChoiceSheet(title, options, selected, label, onSelect, onDismiss)

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    // A short accent bar before the title: a styled separator between sections.
    androidx.compose.foundation.layout.Row(
        modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(width = 4.dp, height = 18.dp)
                .background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
        )
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** A tappable settings/form row showing a label and its current value. */
@Composable
fun ValueRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: String? = null,
    tone: Tone = Tone.SECONDARY,
) {
    ListItem(
        leadingContent = icon?.let { { RowIcon(it, tone) } },
        headlineContent = { Text(label, fontWeight = if (icon != null) androidx.compose.ui.text.font.FontWeight.Medium else null) },
        supportingContent = value.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        // In a form it would look like plain text otherwise; settings rows have their badge.
        trailingContent = if (icon == null && enabled) ({ Icon(Icons.Filled.ArrowDropDown, null) }) else null,
        colors = rowColors(),
        modifier = modifier.heightIn(min = if (icon != null) 64.dp else 56.dp).clickable(enabled = enabled, onClick = onClick),
    )
}
