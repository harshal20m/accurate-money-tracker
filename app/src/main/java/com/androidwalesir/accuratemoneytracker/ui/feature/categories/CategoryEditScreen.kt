package com.androidwalesir.accuratemoneytracker.ui.feature.categories

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.saveable.rememberSaveable
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.ui.components.ColorPicker
import com.androidwalesir.accuratemoneytracker.ui.components.EmojiField
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditScreen(onBack: () -> Unit, vm: CategoryEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val res = LocalResources.current
    val names = s.parents.associate { it.id to categoryName(it) }
    LaunchedEffect(Unit) { vm.load { c -> categoryName(c, res) } }
    LaunchedEffect(s.done) { if (s.done) onBack() }
    var menu by remember { mutableStateOf(false) }
    var parentDialog by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (s.id == 0L) R.string.category_add else R.string.category_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    TextButton(onClick = vm::save, enabled = s.loaded) { Text(stringResource(R.string.action_save)) }
                    if (s.id != 0L) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (s.isArchived) R.string.action_unarchive else R.string.action_archive)) },
                                onClick = { menu = false; vm.setArchived(!s.isArchived) },
                            )
                            if (s.canDelete) DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!s.loaded) return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = s.name,
                onValueChange = { v -> vm.update { it.copy(name = v) } },
                label = { Text(stringResource(R.string.field_name)) },
                isError = s.nameError,
                supportingText = if (s.nameError) ({ Text(stringResource(R.string.error_name_required)) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val inUse = s.id != 0L && !s.canDelete // its entries would be left with a category of the other kind
            val typeLocked = s.parentId != null || inUse
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                CategoryType.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = s.type == t,
                        onClick = { vm.setType(t) },
                        enabled = !typeLocked,
                        shape = SegmentedButtonDefaults.itemShape(i, CategoryType.entries.size),
                    ) { Text(stringResource(if (t == CategoryType.EXPENSE) R.string.type_expense else R.string.type_income)) }
                }
            }
            if (inUse) Text(
                stringResource(R.string.category_type_locked), Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ValueRow(
                stringResource(R.string.field_parent_category),
                s.parentId?.let { names[it] } ?: stringResource(R.string.value_none_top_level),
                { parentDialog = true },
                enabled = !s.hasChildren,
            )
            SectionHeader(stringResource(R.string.section_appearance))
            EmojiField(s.icon, { v -> vm.update { it.copy(icon = v) } })
            ColorPicker(s.color, { v -> vm.update { it.copy(color = v) } })
        }
    }
    if (parentDialog) {
        OptionDialog(
            stringResource(R.string.field_parent_category),
            listOf<CategoryEntity?>(null) + s.parents,
            s.parents.firstOrNull { it.id == s.parentId },
            { it?.let { c -> categoryName(c) } ?: stringResource(R.string.value_none_top_level) },
            { p -> vm.update { it.copy(parentId = p?.id) } },
            { parentDialog = false },
        )
    }
    if (confirmDelete) {
        AskDialog(
            onDismissRequest = { confirmDelete = false },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.category_delete_title)) },
            text = { Text(stringResource(R.string.category_delete_body), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { confirmDelete = false; vm.delete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
