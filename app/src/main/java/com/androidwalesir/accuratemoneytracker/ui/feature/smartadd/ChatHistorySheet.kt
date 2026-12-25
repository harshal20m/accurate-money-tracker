package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDateTime
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.LocalToday
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.db.dao.ChatRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.ChatEntity
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.GroupLabel
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastHost
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatHistoryViewModel @Inject constructor(private val history: ChatHistory, private val prefs: UserPrefsRepository, private val toasts: ToastCenter) : ViewModel() {
    val search = MutableStateFlow("")
    /** Null while loading. */
    val chats = search.flatMapLatest { history.observe(it) }.map { l -> l as List<ChatRow>? }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val keep = prefs.prefs.map { it.keepChats }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val openId get() = history.current

    fun setKeep(on: Boolean) = viewModelScope.launch { prefs.setKeepChats(on) }
    fun pin(c: ChatEntity) = viewModelScope.launch { history.pin(c.id, !c.isPinned) }
    fun rename(id: Long, title: String) = viewModelScope.launch { history.rename(id, title) }

    /** [ids] null: all of them. */
    fun delete(ids: List<Long>?, onDeleted: () -> Unit) = viewModelScope.launch {
        val undo = history.delete(ids)
        onDeleted()
        toasts.show(ToastKind.DELETED, if (ids?.size == 1) R.string.history_deleted else R.string.history_deleted_many, onUndo = undo)
    }
}

/** The heading a chat stands under. */
internal sealed interface ChatGroup {
    data object Pinned : ChatGroup
    data object Today : ChatGroup
    data object Yesterday : ChatGroup
    data object Week : ChatGroup
    data class Month(val month: YearMonth) : ChatGroup

    companion object {
        fun of(c: ChatEntity, today: LocalDate, zone: ZoneId): ChatGroup {
            val day = Instant.ofEpochMilli(c.updatedAt).atZone(zone).toLocalDate()
            return when {
                c.isPinned -> Pinned
                !day.isBefore(today) -> Today
                day == today.minusDays(1) -> Yesterday
                day.isAfter(today.minusDays(7)) -> Week
                else -> Month(YearMonth.from(day))
            }
        }
    }
}

@Composable
internal fun historyTime(at: Long): String {
    val locale = LocalFormatting.current.locale
    return remember(at, locale) { localizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT, locale).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())) }
}

/** Earlier conversations: open, search, pin, rename, and delete one, several or all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatHistorySheet(onOpen: (ChatEntity) -> Unit, onDeleted: () -> Unit, onDismiss: () -> Unit, vm: ChatHistoryViewModel = hiltViewModel()) {
    val chats by vm.chats.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val keep by vm.keep.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var deleteAll by rememberSaveable { mutableStateOf(false) }
    var rename by remember { mutableStateOf<ChatEntity?>(null) }
    val today = LocalToday.current
    val zone = ZoneId.systemDefault()

    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = { vm.search.value = ""; onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        BackHandler(selected.isNotEmpty()) { selected = emptyList() }
        Box {
            Column(Modifier.semantics { testTagsAsResourceId = true }.testTag("history_sheet").navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selected.isEmpty()) {
                        Text(stringResource(R.string.history_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (search.isEmpty() && !chats.isNullOrEmpty()) {
                            TextButton(onClick = { deleteAll = true }, modifier = Modifier.testTag("history_delete_all")) { Text(stringResource(R.string.history_delete_all)) }
                        }
                    } else {
                        IconButton(onClick = { selected = emptyList() }) { Icon(Icons.Filled.Close, stringResource(R.string.action_cancel)) }
                        Text(pluralStringResource(R.plurals.history_selected, selected.size, selected.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = { vm.delete(selected, onDeleted); selected = emptyList() }, modifier = Modifier.testTag("history_delete_selected")) {
                            Icon(Icons.Filled.Delete, stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                val list = chats
                if (search.isNotEmpty() || (list?.size ?: 0) > 3) OutlinedTextField(
                    search, { vm.search.value = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("history_search"),
                    placeholder = { Text(stringResource(R.string.history_search)) }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
                )
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    if (list != null && list.isEmpty()) item {
                        Text(
                            stringResource(if (search.isEmpty()) R.string.history_empty else R.string.history_nothing_found), Modifier.padding(24.dp),
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    list.orEmpty().groupBy { ChatGroup.of(it.chat, today, zone) }.forEach { (group, rows) ->
                        item(key = group.toString()) { GroupLabel(group.label()) }
                        items(rows, key = { it.chat.id }) { row ->
                            val id = row.chat.id
                            val toggle = { selected = if (id in selected) selected - id else selected + id }
                            ChatRowItem(
                                row, open = id == vm.openId, selecting = selected.isNotEmpty(), checked = id in selected,
                                onClick = { if (selected.isEmpty()) { vm.search.value = ""; onOpen(row.chat) } else toggle() }, onSelect = toggle,
                                onPin = { vm.pin(row.chat) }, onRename = { rename = row.chat }, onDelete = { vm.delete(listOf(id), onDeleted) }, modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
                GroupDivider()
                SwitchRow("💬", stringResource(R.string.history_keep), keep, { vm.setKeep(it) }, Modifier.testTag("history_keep"), subtitle = stringResource(R.string.history_keep_hint))
            }
            ToastHost(Modifier.align(Alignment.TopCenter), inSheet = true)
        }
    }

    if (deleteAll) AskDialog(
        onDismissRequest = { deleteAll = false },
        emoji = "🗑️", danger = true,
        title = { Text(stringResource(R.string.history_delete_all_title)) },
        text = { Text(stringResource(R.string.history_delete_all_text), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
        confirmButton = { AskConfirm(onClick = { deleteAll = false; vm.delete(null, onDeleted) }) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { AskDismiss(onClick = { deleteAll = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    rename?.let { c ->
        var title by remember(c.id) { mutableStateOf(c.title) }
        AskDialog(
            onDismissRequest = { rename = null },
            emoji = "✏️",
            title = { Text(stringResource(R.string.history_rename)) },
            text = { OutlinedTextField(title, { title = it }, singleLine = true, modifier = Modifier.testTag("history_name")) },
            confirmButton = { AskConfirm(onClick = { vm.rename(c.id, title); rename = null }, enabled = title.isNotBlank()) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { AskDismiss(onClick = { rename = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowItem(
    row: ChatRow, open: Boolean, selecting: Boolean, checked: Boolean, onClick: () -> Unit, onSelect: () -> Unit,
    onPin: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, modifier: Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val hidden = LocalFormatting.current.hideAmounts
    Row(
        modifier.fillMaxWidth().combinedClickable(onLongClickLabel = stringResource(R.string.history_select), onLongClick = onSelect, onClick = onClick)
            .then(if (selecting) Modifier.semantics { toggleableState = ToggleableState(checked); role = Role.Checkbox } else Modifier)
            .padding(start = if (selecting) 12.dp else 24.dp, top = 10.dp, bottom = 10.dp, end = 8.dp).testTag("history_row"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selecting) Checkbox(checked, null, Modifier.padding(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (row.chat.isPinned) "📌 " else "") + row.chat.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            row.lastReply?.let {
                val text = it.lineSequence().first()
                Text(if (hidden) maskAmounts(text) else text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                historyTime(row.chat.updatedAt) + " · " + pluralStringResource(R.plurals.history_messages, row.turns, row.turns) + if (open) " · " + stringResource(R.string.history_open_now) else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!selecting) Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.testTag("history_menu")) { Icon(Icons.Filled.MoreVert, stringResource(R.string.history_more)) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(if (row.chat.isPinned) R.string.history_unpin else R.string.history_pin)) }, onClick = { menu = false; onPin() })
                DropdownMenuItem(text = { Text(stringResource(R.string.history_rename)) }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text(stringResource(R.string.history_select)) }, onClick = { menu = false; onSelect() })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

/** Kept answers hold their amounts; with "hide amounts" on they are masked like everywhere else. */
internal fun maskAmounts(text: String) = text.replace(Regex("\\d[\\d.,]*"), "•••")

@Composable
private fun ChatGroup.label(): String = when (this) {
    ChatGroup.Pinned -> stringResource(R.string.history_pinned)
    ChatGroup.Today -> stringResource(R.string.cal_today)
    ChatGroup.Yesterday -> stringResource(R.string.history_yesterday)
    ChatGroup.Week -> stringResource(R.string.history_week)
    is ChatGroup.Month -> DateTimeFormatter.ofPattern("LLLL yyyy", LocalFormatting.current.locale).format(month)
}
