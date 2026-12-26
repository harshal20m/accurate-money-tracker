package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import kotlinx.coroutines.launch

// Every pop-up of the app has one of two shapes: a sheet to choose something, and a small window that asks something.

/** Closes the sheet with its animation first; what happens then may rebuild the screen (a new language, a new theme). */
private typealias Close = (then: () -> Unit) -> Unit

/** The sheet around every choice: a badge, a large title, one line about what it does, and the choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceFrame(title: String, emoji: String?, hint: String?, onDismiss: () -> Unit, tall: Boolean = false, content: @Composable ColumnScope.(Close) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: Close = { then ->
        if (!closing) {
            closing = true
            scope.launch { state.hide() }.invokeOnCompletion { then(); onDismiss() }
        }
    }
    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().then(if (tall) Modifier.fillMaxHeight(0.94f) else Modifier).semantics { testTagsAsResourceId = true }.testTag("choice_sheet")
                .then(if (tall) Modifier.imePadding() else Modifier.navigationBarsPadding()),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                emoji?.let { RowIcon(it, Tone.PRIMARY, 52) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)) }
                }
            }
            content(close)
        }
    }
}

/** One choice as a card; the chosen one is filled and has a tick. */
@Composable
internal fun ChoiceCard(
    text: String, selected: Boolean, modifier: Modifier = Modifier, badge: String? = null, note: String? = null, checkbox: Boolean = false, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val back by animateColorAsState(if (selected) scheme.primaryContainer else scheme.surfaceContainer, label = "choice")
    val shape = RoundedCornerShape(18.dp)
    Surface(
        color = back, contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface, shape = shape,
        border = if (selected) BorderStroke(1.5.dp, scheme.primary) else null,
        modifier = modifier.clip(shape).then(
            if (checkbox) Modifier.toggleable(selected, role = Role.Checkbox) { onClick() } else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        ),
    ) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            badge?.let { Badge(it, selected) }
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (selected) Box(Modifier.size(24.dp).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, stringResource(R.string.cd_selected), tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** A flag, a symbol or a letter in a rounded square. */
@Composable
private fun Badge(text: String, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).background(if (selected) scheme.surfaceContainerLowest.copy(alpha = 0.6f) else scheme.secondaryContainer, RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, maxLines = 1, fontWeight = FontWeight.SemiBold, color = if (selected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
            style = if (text.length <= 2 || text.any { it.isSurrogate() }) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
        )
    }
}

/** Many labels start with an emoji (a pizza, then "Food"): it becomes the card's badge. Spaces before it mean a sub-category. */
private fun badgeOf(label: String): Triple<String?, String, Boolean> {
    val t = label.trimStart()
    val first = t.substringBefore(' ')
    val inner = label.length - t.length >= 2
    return if (first.length < t.length && first.isNotEmpty() && first.none { it.isLetterOrDigit() || it.code < 128 }) Triple(first, t.substringAfter(' '), inner)
    else Triple(null, t, inner)
}

/** Choose one. [columns]: short choices stand side by side; an extra one then takes the first row alone. */
@Composable
fun <T> ChoiceSheet(
    title: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    emoji: String? = null,
    hint: String? = null,
    columns: Int = 1,
    badge: (T) -> String? = { null },
    note: @Composable (T) -> String? = { null },
    footer: (@Composable () -> Unit)? = null,
) = ChoiceFrame(title, emoji, hint, onDismiss) { close ->
    val rows = remember(options, columns) {
        val alone = options.size % columns
        options.take(alone).map { listOf(it) } + options.drop(alone).chunked(columns)
    }
    LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(rows) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { o ->
                    val (own, text, inner) = badgeOf(label(o))
                    ChoiceCard(text, o == selected, Modifier.weight(1f).padding(start = if (inner) 24.dp else 0.dp), badge(o) ?: own, note(o)) { close { onSelect(o) } }
                }
            }
        }
        footer?.let { f -> item { f() } }
    }
}

/** Choose several, then Apply. */
@Composable
fun <T> MultiOptionDialog(title: String, options: List<T>, selected: Set<T>, label: @Composable (T) -> String, onDone: (Set<T>) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf(selected) }
    ChoiceFrame(title, null, null, onDismiss) { close ->
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { o ->
                val (own, text, inner) = badgeOf(label(o))
                ChoiceCard(text, o in current, Modifier.fillMaxWidth().padding(start = if (inner) 24.dp else 0.dp), own, checkbox = true) {
                    current = if (o in current) current - o else current + o
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { AskDismiss(onClick = { close { onDone(emptySet()) } }) { Text(stringResource(R.string.action_clear)) } }
            Box(Modifier.weight(1f)) { AskConfirm(onClick = { close { onDone(current) } }) { Text(stringResource(R.string.action_apply)) } }
        }
    }
}

/** Choose a day of the month from a small calendar page. [none]: a first choice for "no day". */
@Composable
fun MonthDaySheet(title: String, last: Int, selected: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit, emoji: String? = null, hint: String? = null, none: String? = null) =
    ChoiceFrame(title, emoji, hint, onDismiss) { close ->
        val scheme = MaterialTheme.colorScheme
        LazyColumn(Modifier.selectableGroup(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            none?.let { n -> item { ChoiceCard(n, selected == null, Modifier.fillMaxWidth()) { close { onPick(null) } } } }
            items((1..last).chunked(7)) { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    week.forEach { day ->
                        val on = day == selected
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(if (on) scheme.primary else scheme.surfaceContainer)
                                .selectable(on, role = Role.RadioButton) { close { onPick(day) } }.testTag("month_day_$day"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(day.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) scheme.onPrimary else scheme.onSurface)
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

/** A long list with a search field, for currencies, regions and categories. */
@Composable
fun <T> SearchablePickerDialog(
    title: String,
    items: List<T>,
    selected: T?,
    headline: (T) -> String,
    supporting: (T) -> String? = { null },
    searchText: (T) -> String = headline,
    suggested: List<T> = emptyList(),
    emoji: String? = null,
    hint: String? = null,
    badge: (T) -> String? = { null },
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceFrame(title, emoji, hint, onDismiss, tall = true) { close ->
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, items) { if (query.isBlank()) items else items.filter { searchText(it).contains(query.trim(), ignoreCase = true) } }
    // The one in use comes first, so nobody has to scroll for it.
    val top = remember(suggested, selected, items) { (listOfNotNull(selected.takeIf { it in items }) + suggested).distinct() }
    TextField(
        value = query, onValueChange = { query = it }, singleLine = true, shape = RoundedCornerShape(28.dp),
        leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(stringResource(R.string.action_search)) },
        trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.action_clear)) } }),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("picker_search"),
    )

    @Composable
    fun Item(o: T) {
        val (own, text, inner) = badgeOf(headline(o))
        ChoiceCard(text, o == selected, Modifier.fillMaxWidth().padding(start = if (inner) 24.dp else 0.dp), badge(o) ?: own, supporting(o)) { close { onPick(o) } }
    }
    LazyColumn(
        Modifier.selectableGroup().weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (query.isBlank() && top.isNotEmpty()) {
            items(top, key = { "s" + headline(it) }) { Item(it) }
            item { GroupDivider(inset = false) }
        }
        items(if (query.isBlank()) filtered - top.toSet() else filtered, key = { headline(it) + (supporting(it) ?: "") }) { Item(it) }
        if (filtered.isEmpty()) item {
            Text(
                stringResource(R.string.picker_nothing), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
        }
    }
}

// ---- asking

private val LocalDanger = staticCompositionLocalOf { false }

/**
 * A small window that asks or explains something. [danger] colours it for what can't be undone.
 * Use [AskConfirm] and [AskDismiss] for its buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    title: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    emoji: String? = null,
    danger: Boolean = false,
) = BasicAlertDialog(onDismissRequest = onDismissRequest) {
    Surface(shape = RoundedCornerShape(32.dp), color = sheetColor(), contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.widthIn(max = 420.dp)) {
        Column(Modifier.semantics { testTagsAsResourceId = true }.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            emoji?.let {
                RowIcon(it, if (danger) Tone.ERROR else Tone.PRIMARY, 64)
                Spacer(Modifier.size(16.dp))
            }
            CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)) { title() }
            if (text != null) {
                Spacer(Modifier.size(12.dp))
                CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyLarge, LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    Box(Modifier.weight(1f, fill = false)) { text() }
                }
            }
            Spacer(Modifier.size(22.dp))
            CompositionLocalProvider(LocalDanger provides danger) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    dismissButton?.let { Box(Modifier.weight(1f)) { it() } }
                    Box(Modifier.weight(1f)) { confirmButton() }
                }
            }
        }
    }
}

@Composable
fun AskConfirm(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    colors = if (LocalDanger.current) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError) else ButtonDefaults.buttonColors(),
) { CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(textAlign = TextAlign.Center)) { content() } }

@Composable
fun AskDismiss(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) = FilledTonalButton(
    onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
) { CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(textAlign = TextAlign.Center)) { content() } }
