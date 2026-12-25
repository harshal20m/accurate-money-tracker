package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDateTime
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.backup.BackupException
import com.androidwalesir.accuratemoneytracker.backup.BackupInfo
import com.androidwalesir.accuratemoneytracker.backup.BackupManager
import com.androidwalesir.accuratemoneytracker.backup.CloudBackupRepository
import com.androidwalesir.accuratemoneytracker.backup.CloudError
import com.androidwalesir.accuratemoneytracker.backup.CloudFailure
import com.androidwalesir.accuratemoneytracker.backup.DriveException
import com.androidwalesir.accuratemoneytracker.backup.DriveToken
import com.androidwalesir.accuratemoneytracker.backup.RemoteBackup
import com.androidwalesir.accuratemoneytracker.data.prefs.CloudBackupPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.LocalSnackbar
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle
import javax.inject.Inject

data class CloudUi(
    val busy: Boolean = false,
    /** Non-null while the restore picker is open. */
    val backups: List<RemoteBackup>? = null,
    /** The backup chosen in the picker, waiting for its password. */
    val choosing: RemoteBackup? = null,
    /** Decrypted and checked, waiting for "Replace". */
    val pending: Pair<RemoteBackup, BackupInfo>? = null,
)

sealed interface CloudEvent {
    data class Consent(val request: IntentSenderRequest) : CloudEvent
    data class Message(val res: Int, val arg: String? = null) : CloudEvent
}

@HiltViewModel
class CloudBackupViewModel @Inject constructor(
    private val repo: CloudBackupRepository,
    private val backup: BackupManager,
    prefs: UserPrefsRepository,
) : ViewModel() {
    private enum class Action { ENABLE, BACKUP_NOW, LIST }

    val available = repo.available
    val prefs: StateFlow<CloudBackupPrefs> = prefs.prefs.map { it.cloud }.stateIn(viewModelScope, SharingStarted.Eagerly, CloudBackupPrefs())
    private val _state = MutableStateFlow(CloudUi())
    val state: StateFlow<CloudUi> = _state
    private val events = Channel<CloudEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    /** Waiting for the Google consent screen to come back. */
    private var waiting: Action? = null
    private var enablePassword: CharArray? = null
    private var restorePassword: CharArray? = null
    private var restoreBytes: ByteArray? = null
    private var token: DriveToken.Ok? = null

    fun enable(password: String) {
        enablePassword = password.toCharArray()
        authorize(Action.ENABLE)
    }

    fun backupNow() = authorize(Action.BACKUP_NOW)
    fun openRestore() = authorize(Action.LIST)

    fun disable() = work {
        repo.disable()
        events.send(CloudEvent.Message(R.string.cloud_turned_off))
    }

    fun setSchedule(weekly: Boolean, wifiOnly: Boolean) {
        viewModelScope.launch { repo.setSchedule(weekly, wifiOnly) }
    }

    private fun authorize(action: Action) = work { handle(action, repo.token()) }

    fun onConsent(data: Intent?) {
        // Android closed the app behind Google's screen: the password is gone, so say it instead of just staying off.
        val action = waiting ?: return work { events.send(CloudEvent.Message(R.string.backup_error_interrupted)) }
        waiting = null
        work { handle(action, repo.fromIntent(data)) }
    }

    private suspend fun handle(action: Action, t: DriveToken) {
        when (t) {
            is DriveToken.NeedsConsent -> {
                waiting = action
                events.send(CloudEvent.Consent(IntentSenderRequest.Builder(t.intent).build()))
            }
            is DriveToken.Failed -> {
                clearSecrets()
                events.send(CloudEvent.Message(R.string.cloud_error_sign_in))
            }
            is DriveToken.Ok -> {
                token = t
                when (action) {
                    Action.ENABLE -> {
                        val pw = enablePassword ?: return
                        repo.enable(t, pw)
                        clearSecrets()
                        events.send(CloudEvent.Message(R.string.cloud_done))
                    }
                    Action.BACKUP_NOW -> {
                        repo.backupNow(t)
                        events.send(CloudEvent.Message(R.string.cloud_done))
                    }
                    Action.LIST -> _state.update { it.copy(backups = repo.list(t)) }
                }
            }
        }
    }

    fun choose(b: RemoteBackup) = _state.update { it.copy(backups = null, choosing = b) }

    fun closePicker() = _state.update { it.copy(backups = null, choosing = null) }

    /** Downloads the chosen backup and checks the password without changing anything. */
    fun unlock(password: String) {
        val b = _state.value.choosing ?: return
        val t = token ?: return
        _state.update { it.copy(choosing = null) }
        restorePassword = password.toCharArray()
        work {
            val bytes = repo.download(t, b.id)
            val info = backup.inspectBytes(bytes, restorePassword!!)
            restoreBytes = bytes
            _state.update { it.copy(pending = b to info) }
        }
    }

    fun confirmRestore() {
        val bytes = restoreBytes ?: return
        val pw = restorePassword ?: return
        _state.update { it.copy(pending = null) }
        work {
            backup.restoreBytes(bytes, pw)
            clearSecrets()
            events.send(CloudEvent.Message(R.string.backup_restored))
        }
    }

    fun cancelRestore() {
        _state.update { it.copy(pending = null) }
        clearSecrets()
    }

    private fun work(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: BackupException) {
                clearSecrets()
                events.send(CloudEvent.Message(e.error.messageRes()))
            } catch (e: CloudFailure) {
                clearSecrets()
                events.send(CloudEvent.Message(e.error.messageRes()))
            } catch (e: DriveException) {
                clearSecrets()
                events.send(
                    if (e.code == 401 || e.code == 403) CloudEvent.Message(R.string.cloud_error_sign_in)
                    else CloudEvent.Message(R.string.cloud_error_drive, e.message),
                )
            } catch (_: IOException) {
                clearSecrets()
                events.send(CloudEvent.Message(R.string.cloud_error_network))
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun clearSecrets() {
        enablePassword?.fill(' '); enablePassword = null
        restorePassword?.fill(' '); restorePassword = null
        restoreBytes = null
    }

    override fun onCleared() = clearSecrets()
}

internal fun CloudError.messageRes() = when (this) {
    CloudError.NO_PASSWORD -> R.string.cloud_error_password
    CloudError.SIGN_IN -> R.string.cloud_error_sign_in_again
    CloudError.NETWORK -> R.string.cloud_error_network
    CloudError.DRIVE -> R.string.cloud_error_drive_generic
}

/** Settings → Backup → Google Drive (play only; the caller skips it when [CloudBackupViewModel.available] is false). */
@Composable
fun CloudBackupSection(vm: CloudBackupViewModel = hiltViewModel()) {
    if (!vm.available) return
    val c by vm.prefs.collectAsStateWithLifecycle()
    val s by vm.state.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val res = LocalResources.current
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<String?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.onConsent(it.data) }

    LaunchedEffect(Unit) {
        vm.eventFlow.collect { e ->
            when (e) {
                is CloudEvent.Consent -> consent.launch(e.request)
                is CloudEvent.Message -> snackbar.showSnackbar(if (e.arg != null) res.getString(e.res, e.arg) else res.getString(e.res))
            }
        }
    }

    val locale = LocalFormatting.current.locale
    val fmt = localizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT, locale)
    fun date(ms: Long) = fmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    val frequency = stringResource(if (c.weekly) R.string.cloud_weekly else R.string.cloud_daily)
    val network = stringResource(if (c.wifiOnly) R.string.cloud_wifi else R.string.cloud_any_network)
    val summary = if (!c.enabled) stringResource(R.string.cloud_off_hint) else listOfNotNull(
        stringResource(R.string.cloud_on_summary, frequency, network),
        c.account,
        if (c.lastAt > 0) stringResource(R.string.cloud_last, date(c.lastAt)) else stringResource(R.string.cloud_never),
    ).joinToString("\n")
    GroupCard(title = stringResource(R.string.cloud_title)) {
        SwitchRow(
            "☁️", stringResource(R.string.cloud_title), c.enabled,
            { on -> if (on) dialog = "enable" else vm.disable() },
            Modifier.testTag("cloud_toggle"),
            subtitle = summary, tone = Tone.TERTIARY, enabled = !s.busy,
        )
        val error = c.lastError?.let { n -> runCatching { CloudError.valueOf(n) }.getOrNull() }
        if (c.enabled && error != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
            ) {
                Text(
                    "⚠️  " + stringResource(error.messageRes()),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp).testTag("cloud_error"),
                )
            }
        }
        if (c.enabled) {
            GroupDivider()
            ValueRow(stringResource(R.string.cloud_frequency), frequency, { dialog = "frequency" }, Modifier.testTag("cloud_frequency"), icon = "⏱️", tone = Tone.TERTIARY)
            GroupDivider()
            SwitchRow("📶", stringResource(R.string.cloud_wifi), c.wifiOnly, { vm.setSchedule(c.weekly, it) }, Modifier.testTag("cloud_wifi"), subtitle = stringResource(R.string.cloud_wifi_hint), tone = Tone.TERTIARY)
            GroupDivider()
            NavRow("⬆️", stringResource(R.string.cloud_now), vm::backupNow, Modifier.testTag("cloud_now"), tone = Tone.TERTIARY, enabled = !s.busy)
        }
        GroupDivider()
        NavRow(
            "⬇️", stringResource(R.string.cloud_restore), vm::openRestore, Modifier.testTag("cloud_restore"),
            subtitle = stringResource(R.string.cloud_restore_hint), tone = Tone.TERTIARY, enabled = !s.busy,
        )
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp))
        Text(
            stringResource(R.string.cloud_explainer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp),
        )
    }

    when (dialog) {
        "enable" -> PasswordDialog(
            confirm = true,
            onDismiss = { dialog = null },
            title = stringResource(R.string.cloud_title),
            hint = stringResource(R.string.cloud_password_hint),
        ) { pw -> dialog = null; vm.enable(pw) }
        "frequency" -> OptionDialog(
            title = stringResource(R.string.cloud_frequency),
            options = listOf(false, true),
            selected = c.weekly,
            label = { stringResource(if (it) R.string.cloud_weekly else R.string.cloud_daily) },
            onSelect = { vm.setSchedule(it, c.wifiOnly) },
            onDismiss = { dialog = null },
        )
    }

    s.backups?.let { list ->
        AskDialog(
            onDismissRequest = vm::closePicker,
            emoji = "☁️",
            title = { Text(stringResource(R.string.cloud_restore_pick)) },
            text = {
                if (list.isEmpty()) Text(stringResource(R.string.cloud_restore_none))
                else LazyColumn {
                    items(list, key = { it.id }) { b ->
                        ListItem(
                        colors = rowColors(),
                            headlineContent = { Text(date(b.createdAt)) },
                            supportingContent = {
                                Text(listOfNotNull(b.device, Formatter.formatShortFileSize(context, b.size)).joinToString(" · "))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("cloud_backup_item").clickable { vm.choose(b) },
                        )
                    }
                }
            },
            confirmButton = { AskConfirm(onClick = vm::closePicker) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (s.choosing != null) {
        PasswordDialog(confirm = false, onDismiss = vm::closePicker, title = stringResource(R.string.cloud_restore)) { vm.unlock(it) }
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
                        date(info.createdAt),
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
