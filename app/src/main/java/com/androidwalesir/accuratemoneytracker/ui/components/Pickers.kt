package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.androidwalesir.accuratemoneytracker.R

/** Single-choice dialog with radio buttons. */
@Composable
fun <T> OptionDialog(title: String, options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, onDismiss: () -> Unit) =
    OptionDialogWithFooter(title, options, selected, label, onSelect, onDismiss, footer = null)

/** [footer] comes after the options, for something that isn't one of them. */
@Composable
fun <T> OptionDialogWithFooter(
    title: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(options) { option ->
                    ListItem(
                        headlineContent = { Text(label(option)) },
                        leadingContent = { RadioButton(selected = option == selected, onClick = null) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .selectable(option == selected, role = Role.RadioButton) { onSelect(option); onDismiss() },
                    )
                }
                footer?.let { f -> item { f() } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Full-screen searchable list, used for currencies, regions and languages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SearchablePickerDialog(
    title: String,
    items: List<T>,
    selected: T?,
    headline: (T) -> String,
    supporting: (T) -> String? = { null },
    searchText: (T) -> String = headline,
    suggested: List<T> = emptyList(),
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, items) {
        if (query.isBlank()) items
        else items.filter { searchText(it).contains(query.trim(), ignoreCase = true) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                        }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.action_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
                LazyColumn {
                    if (query.isBlank() && suggested.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.picker_suggested)) }
                        items(suggested, key = { "s" + headline(it) }) { PickerRow(it, selected, headline, supporting, onPick) }
                        item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
                    }
                    items(filtered, key = { headline(it) + (supporting(it) ?: "") }) { PickerRow(it, selected, headline, supporting, onPick) }
                }
            }
        }
    }
}

@Composable
private fun <T> PickerRow(item: T, selected: T?, headline: (T) -> String, supporting: (T) -> String?, onPick: (T) -> Unit) {
    ListItem(
        headlineContent = { Text(headline(item)) },
        supportingContent = supporting(item)?.let { { Text(it) } },
        trailingContent = if (item == selected) ({ Icon(Icons.Filled.Check, stringResource(R.string.cd_selected)) }) else null,
        modifier = Modifier.clickable { onPick(item) },
    )
}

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
        colors = rowColors(),
        modifier = modifier.heightIn(min = if (icon != null) 64.dp else 56.dp).clickable(enabled = enabled, onClick = onClick),
    )
}

/** Multi-choice dialog with checkboxes. */
@Composable
fun <T> MultiOptionDialog(
    title: String,
    options: List<T>,
    selected: Set<T>,
    label: @Composable (T) -> String,
    onDone: (Set<T>) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn {
                items(options) { o ->
                    val on = o in current
                    ListItem(
                        headlineContent = { Text(label(o)) },
                        leadingContent = { androidx.compose.material3.Checkbox(checked = on, onCheckedChange = null) },
                        modifier = Modifier.heightIn(min = 48.dp).selectable(on, role = Role.Checkbox) {
                            current = if (on) current - o else current + o
                        },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(current); onDismiss() }) { Text(stringResource(R.string.action_apply)) } },
        dismissButton = { TextButton(onClick = { onDone(emptySet()); onDismiss() }) { Text(stringResource(R.string.action_clear)) } },
    )
}
