package com.androidwalesir.accuratemoneytracker.ui.feature.accounts

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditScreen(onBack: () -> Unit, vm: AccountEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val formatter = LocalFormatting.current.exact
    LaunchedEffect(Unit) { vm.load(formatter) }
    LaunchedEffect(s.done) { if (s.done) onBack() }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val draft = s.draft

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (draft?.id == 0L || draft == null) R.string.account_add else R.string.account_edit)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    TextButton(onClick = { vm.save(formatter.decimalSeparator) }, enabled = draft != null) { Text(stringResource(R.string.action_save)) }
                    if (draft != null && draft.id != 0L) {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (draft.isArchived) R.string.action_unarchive else R.string.action_archive)) },
                                onClick = { menu = false; vm.setArchived(!draft.isArchived) },
                            )
                            if (s.canDelete) DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; confirmDelete = true })
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (draft != null) {
            AccountForm(
                draft = draft,
                onChange = vm::update,
                errors = s.errors,
                suggestedCurrencies = s.suggestedCurrencies,
                linkableAccounts = s.linkable,
                entriesMinor = s.entriesMinor,
                modifier = Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            )
        }
    }
    if (confirmDelete) {
        AskDialog(
            onDismissRequest = { confirmDelete = false },
            emoji = "🗑️", danger = true,
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = { Text(stringResource(R.string.account_delete_body), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { confirmDelete = false; vm.delete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { AskDismiss(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
