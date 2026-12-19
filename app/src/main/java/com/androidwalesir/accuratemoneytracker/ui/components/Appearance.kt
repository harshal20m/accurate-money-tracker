package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.theme.PickerColors
import java.text.BreakIterator

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PickerColors.forEachIndexed { i, c ->
            val isSel = c == selected
            val desc = stringResource(R.string.cd_color_n, i + 1)
            Box(
                Modifier
                    .size(48.dp)
                    .background(Color(c), CircleShape)
                    .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable(role = Role.RadioButton) { onSelect(c) }
                    .semantics { contentDescription = desc; this.selected = isSel },
                contentAlignment = Alignment.Center,
            ) { if (isSel) Icon(Icons.Filled.Check, null, tint = Color.Black) }
        }
    }
}

/** Text field that keeps only the first emoji/grapheme typed. */
@Composable
fun EmojiField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, label: String = stringResource(R.string.field_icon)) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(lastGrapheme(it)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall,
        modifier = modifier,
    )
}

private fun lastGrapheme(s: String): String {
    if (s.isEmpty()) return s
    val it = BreakIterator.getCharacterInstance()
    it.setText(s)
    val end = it.last()
    val start = it.previous()
    return if (start == BreakIterator.DONE) s else s.substring(start, end)
}

@Composable
fun IconBadge(icon: String, color: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).background(Color(color).copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(icon, fontSize = 20.sp) }
}
