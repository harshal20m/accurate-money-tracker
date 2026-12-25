package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import androidx.compose.runtime.saveable.rememberSaveable
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDateTime
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import androidx.compose.material3.FilledTonalButton
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.backup.BackupError
import com.androidwalesir.accuratemoneytracker.backup.BackupException
import com.androidwalesir.accuratemoneytracker.backup.BackupInfo
import com.androidwalesir.accuratemoneytracker.backup.BackupManager
import com.androidwalesir.accuratemoneytracker.ui.components.LocalSnackbar
import com.androidwalesir.accuratemoneytracker.ui.components.MoreNote
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle
import javax.inject.Inject

data class BackupUi(
    val busy: Boolean = false,
    /** A restore waiting for the user to confirm, after the file was decrypted and checked. */
    val pending: Pair<Uri, BackupInfo>? = null,
)

sealed interface BackupEvent {
    data object Created : BackupEvent
    data object Restored : BackupEvent
    data class Failed(val error: BackupError) : BackupEvent
}

@HiltViewModel
class BackupViewModel @Inject constructor(private val backup: BackupManager) : ViewModel() {
    private val _state = MutableStateFlow(BackupUi())
    val state: StateFlow<BackupUi> = _state
    private val events = Channel<BackupEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    /** Kept only in memory between choosing a password and picking the file. */
    private var password: CharArray? = null

    fun setPassword(p: String) { password = p.toCharArray() }

    private fun run(onFail: suspend () -> Unit = {}, block: suspend (CharArray) -> Unit) {
        val pw = password
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block(pw ?: throw BackupException(BackupError.INTERRUPTED))
            } catch (e: Exception) {
                onFail()
                events.send(BackupEvent.Failed((e as? BackupException)?.error ?: BackupError.IO))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun create(uri: Uri?) {
        if (uri == null) { clear(); return }
        run(onFail = { backup.removeIfEmpty(uri) }) { pw -> backup.create(uri, pw); clear(); events.send(BackupEvent.Created) }
    }

    fun inspect(uri: Uri?) {
        if (uri == null) { clear(); return }
        run { pw -> _state.update { it.copy(pending = uri to backup.inspect(uri, pw)) } }
    }

    fun confirmRestore() {
        val uri = _state.value.pending?.first ?: return
        _state.update { it.copy(pending = null) }
        run { pw -> backup.restore(uri, pw); clear(); events.send(BackupEvent.Restored) }
    }

    fun cancelRestore() { _state.update { it.copy(pending = null) }; clear() }

    private fun clear() { password?.fill(' '); password = null }

    override fun onCleared() = clear()
}

/** Settings → Backup: create an encrypted file anywhere the user picks, or restore one. */
@Composable
fun BackupSection(lastBackupAt: Long, backUpNow: Boolean = false, vm: BackupViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val res = LocalResources.current
    var dialog by remember { mutableStateOf<String?>(null) }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (backUpNow && !asked) { asked = true; dialog = "create" } }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { vm.create(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { vm.inspect(it) }

    LaunchedEffect(Unit) {
        vm.eventFlow.collect { e ->
            val msg = when (e) {
                BackupEvent.Created -> res.getString(R.string.backup_created)
                BackupEvent.Restored -> res.getString(R.string.backup_restored)
                is BackupEvent.Failed -> res.getString(e.error.messageRes())
            }
            snackbar.showSnackbar(msg)
        }
    }

    val locale = com.androidwalesir.accuratemoneytracker.ui.LocalFormatting.current.locale
    val fmt = localizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT, locale)
    ValueRow(
        stringResource(R.string.backup_create),
        if (lastBackupAt > 0) stringResource(R.string.backup_last, fmt.format(Instant.ofEpochMilli(lastBackupAt).atZone(ZoneId.systemDefault())))
        else stringResource(R.string.backup_never),
        { dialog = "create" },
        Modifier.testTag("backup_create"),
        enabled = !s.busy,
        icon = "💾", tone = Tone.PRIMARY,
    )
    GroupDivider()
    ValueRow(
        stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_hint), { dialog = "restore" },
        Modifier.testTag("backup_restore"), enabled = !s.busy, icon = "♻️", tone = Tone.PRIMARY,
    )
    if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    MoreNote(stringResource(R.string.set_backup_note), stringResource(R.string.backup_explainer), Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp))

    when (dialog) {
        "create" -> PasswordDialog(confirm = true, onDismiss = { dialog = null }) { pw ->
            dialog = null
            vm.setPassword(pw)
            create.launch("money-backup-${java.time.LocalDate.now()}.amtbackup")
        }
        "restore" -> PasswordDialog(confirm = false, onDismiss = { dialog = null }) { pw ->
            dialog = null
            vm.setPassword(pw)
            open.launch(arrayOf("*/*"))
        }
    }
    s.pending?.let { (_, info) ->
        AskDialog(
            onDismissRequest = vm::cancelRestore,
            emoji = "♻️", danger = true,
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_restore_confirm_text,
                        fmt.format(Instant.ofEpochMilli(info.createdAt).atZone(ZoneId.systemDefault())),
                        pluralStringResource(R.plurals.backup_transactions, info.transactions, info.transactions),
                        pluralStringResource(R.plurals.backup_accounts, info.accounts, info.accounts),
                    )
                )
            },
            confirmButton = { AskConfirm(onClick = vm::confirmRestore, modifier = Modifier.testTag("restore_confirm")) { Text(stringResource(R.string.backup_restore_replace)) } },
            dismissButton = { AskDismiss(onClick = vm::cancelRestore) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "Save a backup first", where something is about to be deleted. Says below the button whether it worked. */
@Composable
fun BackupFirstButton(vm: BackupViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Int?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { vm.create(it) }
    LaunchedEffect(Unit) {
        vm.eventFlow.collect { e -> result = if (e is BackupEvent.Failed) e.error.messageRes() else R.string.backup_created }
    }
    Column {
        FilledTonalButton(onClick = { ask = true }, enabled = !s.busy, modifier = Modifier.fillMaxWidth().testTag("backup_first")) { Text("💾 " + stringResource(R.string.backup_first)) }
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        result?.let { Text(stringResource(it), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall) }
    }
    if (ask) PasswordDialog(confirm = true, onDismiss = { ask = false }) { pw ->
        ask = false
        result = null
        vm.setPassword(pw)
        create.launch("money-backup-${java.time.LocalDate.now()}.amtbackup")
    }
}

@Composable
internal fun PasswordDialog(
    confirm: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    hint: String? = null,
    onOk: (String) -> Unit,
) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    AskDialog(
        onDismissRequest = onDismiss,
        emoji = "🔐",
        title = { Text(title ?: stringResource(if (confirm) R.string.backup_create else R.string.backup_restore)) },
        text = {
            // Dialogs are separate windows: expose test tags to UI Automator here too.
            Column(Modifier.semantics { testTagsAsResourceId = true }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hint ?: stringResource(if (confirm) R.string.backup_password_hint else R.string.backup_password_restore_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    pw, { pw = it; error = null },
                    label = { Text(stringResource(R.string.backup_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true, isError = error != null,
                    modifier = Modifier.testTag("backup_password"),
                )
                if (confirm) OutlinedTextField(
                    again, { again = it; error = null },
                    label = { Text(stringResource(R.string.backup_password_again)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true, isError = error != null,
                    modifier = Modifier.testTag("backup_password_again"),
                )
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            AskConfirm(onClick = {
                error = when {
                    confirm && pw.length < MIN_PASSWORD -> R.string.backup_password_short
                    confirm && pw != again -> R.string.backup_password_mismatch
                    pw.isEmpty() -> R.string.backup_password_short
                    else -> null
                }
                if (error == null) onOk(pw)
            }, modifier = Modifier.testTag("backup_password_ok")) { Text(stringResource(R.string.action_continue)) }
        },
        dismissButton = { AskDismiss(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private const val MIN_PASSWORD = 8

internal fun BackupError.messageRes() = when (this) {
    BackupError.WRONG_PASSWORD -> R.string.backup_error_password
    BackupError.NOT_A_BACKUP -> R.string.backup_error_not_backup
    BackupError.NEWER_VERSION -> R.string.backup_error_newer
    BackupError.CORRUPT -> R.string.backup_error_corrupt
    BackupError.IO -> R.string.backup_error_io
    BackupError.INTERRUPTED -> R.string.backup_error_interrupted
}
