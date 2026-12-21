package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.theme.sheetColor
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.CloudVendor
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.AiSettingsViewModel
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.title
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.vendorLabel

/** Who answers in the chat: a model on the phone, the user's own online key, or the rules alone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSheet(onAiSettings: () -> Unit, onDismiss: () -> Unit, vm: AiSettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var warn by rememberSaveable { mutableStateOf(false) }
    val online = s.ai.cloudEnabled && s.keySaved
    val local = s.ai.localModel.takeIf { !online && s.ai.localEnabled && it in s.installed }
    fun useLocal(id: String) { vm.setCloudEnabled(false); vm.useModel(id); onDismiss() }

    ModalBottomSheet(containerColor = sheetColor(), onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.semantics { testTagsAsResourceId = true }.testTag("model_sheet").verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Text(stringResource(R.string.brain_title), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Column(Modifier.selectableGroup()) {
                LocalModel.offered(s.ram) { it.id in s.installed }.forEach { m ->
                    val here = m.id in s.installed
                    val busy = s.download != null && s.download !is LocalModelStore.DownloadState.Failed
                    val running = busy && s.download?.model == m
                    val hint = when {
                        here -> R.string.brain_on_phone
                        running -> R.string.brain_downloading
                        s.problems[m] == LocalModelStore.Problem.RAM -> R.string.brain_no_ram
                        s.problems[m] == LocalModelStore.Problem.STORAGE -> R.string.brain_no_space
                        else -> R.string.brain_not_here
                    }
                    Choice(
                        "brain_${m.id}", local == m.id, stringResource(m.title()), stringResource(hint, Formatter.formatShortFileSize(context, m.sizeBytes)), enabled = here,
                        action = if (here || running || s.problems[m] != null) null
                        else ({ TextButton(onClick = { vm.download(m) }, enabled = !busy) { Text(stringResource(R.string.ai_download)) } }),
                    ) { useLocal(m.id) }
                }
                if (LocalModel.FILE_ID in s.installed) {
                    Choice("brain_file", local == LocalModel.FILE_ID, stringResource(R.string.brain_own_file), stringResource(R.string.brain_own_file_hint)) { useLocal(LocalModel.FILE_ID) }
                }
                if (s.keySaved) {
                    val vendor = stringResource(vendorLabel(CloudVendor.of(s.ai.cloudVendor)))
                    Choice("brain_online", online, stringResource(R.string.brain_online), stringResource(R.string.brain_online_hint, vendor)) { if (online) onDismiss() else warn = true }
                }
                Choice("brain_rules", !online && local == null, stringResource(R.string.brain_rules), stringResource(R.string.brain_rules_hint)) {
                    vm.setCloudEnabled(false); vm.setLocal(false); onDismiss()
                }
            }
            TextButton(onClick = onAiSettings, modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("brain_settings")) { Text(stringResource(R.string.brain_settings)) }
        }
    }
    // The same warning as in the AI settings: from here on, words leave the phone.
    if (warn) {
        val vendor = stringResource(vendorLabel(CloudVendor.of(s.ai.cloudVendor)))
        AskDialog(
            onDismissRequest = { warn = false },
            emoji = "☁️",
            title = { Text(stringResource(R.string.ai_cloud_warning_title, vendor)) },
            text = { Text(stringResource(R.string.ai_cloud_warning, vendor), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { AskConfirm(onClick = { warn = false; vm.setCloudEnabled(true); onDismiss() }) { Text(stringResource(R.string.ai_cloud_accept)) } },
            dismissButton = { AskDismiss(onClick = { warn = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Choice(tag: String, chosen: Boolean, title: String, hint: String, enabled: Boolean = true, action: (@Composable () -> Unit)? = null, onClick: () -> Unit) = ListItem(
    colors = rowColors(),
    modifier = Modifier.selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onClick).testTag(tag),
    leadingContent = { RadioButton(chosen, null, enabled = enabled) },
    headlineContent = { Text(title) },
    supportingContent = { Text(hint) },
    trailingContent = action,
)
