package com.androidwalesir.accuratemoneytracker.ui.feature.ai

import androidx.core.net.toUri
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.Info
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.StatusPill
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.FontWeight
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.AiEngine
import com.androidwalesir.accuratemoneytracker.ai.AiEval
import com.androidwalesir.accuratemoneytracker.ai.AiKeyStore
import com.androidwalesir.accuratemoneytracker.ai.AiProviderId
import com.androidwalesir.accuratemoneytracker.ai.CloudVendor
import com.androidwalesir.accuratemoneytracker.ai.LiteRtProvider
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.data.prefs.AiPrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiSettingsUi(
    val ai: AiPrefs = AiPrefs(),
    val download: LocalModelStore.DownloadState? = null,
    val installed: Set<String> = emptySet(),
    val problems: Map<LocalModel, LocalModelStore.Problem> = emptyMap(),
    val ram: Long = 0,
    val keySaved: Boolean = false,
    val testing: AiProviderId? = null,
    val scores: Map<AiProviderId, AiEval.Score> = emptyMap(),
    /** A provider that answered nothing valid in the test, with the error if there was one. */
    val testError: Pair<AiProviderId, String?>? = null,
    val importing: Boolean = false,
)

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    private val prefs: UserPrefsRepository,
    private val store: LocalModelStore,
    private val local: LiteRtProvider,
    private val keys: AiKeyStore,
    private val engine: AiEngine,
) : ViewModel() {
    private val _state = MutableStateFlow(AiSettingsUi())
    val state: StateFlow<AiSettingsUi> = _state.asStateFlow()
    private var testJob: Job? = null

    init {
        viewModelScope.launch { prefs.prefs.collect { p -> _state.update { it.copy(ai = p.ai) } } }
        viewModelScope.launch {
            store.progress().collect { d ->
                _state.update { it.copy(download = d) }
                refreshFiles()
            }
        }
        refreshFiles()
    }

    private fun refreshFiles() = _state.update { s ->
        s.copy(
            installed = (LocalModel.entries.map { it.id } + LocalModel.FILE_ID).filter(store::isInstalled).toSet(),
            problems = LocalModel.entries.mapNotNull { m -> store.problem(m)?.let { m to it } }.toMap(),
            ram = store.totalRam(),
            keySaved = keys.has(),
        )
    }

    fun download(m: LocalModel) = store.download(m)
    fun cancelDownload() = store.cancelDownload()

    fun useModel(id: String) = viewModelScope.launch {
        local.release()
        prefs.setAiLocal(true, id)
    }

    fun setLocal(on: Boolean) = viewModelScope.launch { prefs.setAiLocal(on) }

    fun delete(id: String) = viewModelScope.launch {
        local.release()
        store.delete(id)
        if (_state.value.ai.localModel == id) prefs.clearAiLocalModel()
        refreshFiles()
    }

    fun importFile(uri: Uri) = viewModelScope.launch {
        _state.update { it.copy(importing = true) }
        local.release()
        val ok = store.importFile(uri)
        if (ok) prefs.setAiLocal(true, LocalModel.FILE_ID)
        _state.update { it.copy(importing = false) }
        refreshFiles()
    }

    /** Saves the key (encrypted) and turns the cloud provider on, after the user accepted the warning. */
    fun saveCloud(vendor: CloudVendor, model: String, baseUrl: String, apiKey: String?) = viewModelScope.launch {
        if (!apiKey.isNullOrBlank()) keys.save(apiKey)
        prefs.setAiCloud(keys.has(), vendor.name, model.trim(), if (vendor == CloudVendor.OPENAI_COMPATIBLE) baseUrl.trim().ifEmpty { vendor.defaultUrl } else "")
        refreshFiles()
    }

    fun setCloudSeesData(on: Boolean) = viewModelScope.launch { prefs.setAiCloudSeesData(on) }
    fun setCloudEnabled(on: Boolean) = viewModelScope.launch { prefs.setAiCloudEnabled(on && keys.has()) }

    fun removeKey() = viewModelScope.launch {
        keys.clear()
        prefs.setAiCloudEnabled(false)
        refreshFiles()
    }

    fun setMessages(on: Boolean) = viewModelScope.launch { prefs.setAiMessagesFallback(on) }

    /** Runs the eval set on one provider in the background; cancellable. */
    fun test(id: AiProviderId) {
        testJob?.cancel()
        testJob = viewModelScope.launch {
            _state.update { it.copy(testing = id, testError = null) }
            val provider = engine.provider(id)
            // One raw call first, so a bad key or model name shows its error instead of 0/7.
            val error = runCatching { provider.complete(com.androidwalesir.accuratemoneytracker.ai.AiTasks.monthlySummary("Month: test\nSpent: 10").request) }
                .exceptionOrNull()?.takeIf { it !is kotlinx.coroutines.CancellationException }
            if (error != null) {
                _state.update { it.copy(testing = null, testError = id to error.message) }
                return@launch
            }
            val score = AiEval.score(engine, provider)
            _state.update { it.copy(testing = null, scores = it.scores + (id to score), testError = if (score.passed == 0) id to null else null) }
        }
    }

    fun cancelTest() {
        testJob?.cancel()
        _state.update { it.copy(testing = null) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(onBack: () -> Unit, onPlayground: () -> Unit, vm: AiSettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importFile) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ai_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            val width = Modifier.widthIn(max = 720.dp).fillMaxWidth()
            HeroCard(width.padding(16.dp), Tone.TERTIARY) {
                Text("✨", style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.ai_explain_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.ai_explain))
                FilledTonalButton(onClick = onPlayground, modifier = Modifier.padding(top = 4.dp).testTag("ai_playground")) {
                    Text("🧪  " + stringResource(R.string.ai_playground_open))
                }
            }
            ProviderCard(width, "⚙️", stringResource(R.string.ai_rules), stringResource(R.string.ai_always_on) to Tone.PRIMARY) {
                Text(stringResource(R.string.ai_rules_hint), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }

            // 1. The downloaded model (LiteRT-LM).
            val localReady = s.ai.localModel in s.installed
            val localPill = when {
                s.ai.localEnabled && localReady -> stringResource(R.string.ai_pill_on) to Tone.PRIMARY
                localReady -> stringResource(R.string.ai_pill_downloaded) to Tone.SECONDARY
                else -> stringResource(R.string.ai_pill_off) to Tone.NEUTRAL
            }
            ProviderCard(width, "📦", stringResource(R.string.ai_local), localPill) {
            Text(stringResource(R.string.ai_local_hint, size(s.ram)), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val download = s.download
            LocalModel.entries.sortedByDescending { it == LocalModel.RECOMMENDED }.forEach { m ->
                val installed = m.id in s.installed
                val problem = s.problems[m]
                ListItem(
                    colors = rowColors(),
                    modifier = width.testTag("ai_model_${m.id}"),
                    leadingContent = { RadioButton(selected = s.ai.localModel == m.id && installed, onClick = { vm.useModel(m.id) }, enabled = installed) },
                    headlineContent = { Text(m.displayName + if (m == LocalModel.RECOMMENDED) " · " + stringResource(R.string.ai_recommended) else "") },
                    supportingContent = {
                        Text(
                            stringResource(R.string.ai_model_meta, size(m.sizeBytes), size(m.minRamBytes)) +
                                when {
                                    installed -> " · " + stringResource(R.string.ai_model_installed)
                                    problem == LocalModelStore.Problem.RAM -> " · " + stringResource(R.string.ai_model_low_ram)
                                    problem == LocalModelStore.Problem.STORAGE -> " · " + stringResource(R.string.ai_model_low_storage)
                                    else -> ""
                                },
                        )
                    },
                    trailingContent = {
                        when {
                            installed -> TextButton(onClick = { vm.delete(m.id) }) { Text(stringResource(R.string.action_delete)) }
                            download == null || download == LocalModelStore.DownloadState.Failed ->
                                TextButton(onClick = { vm.download(m) }, enabled = problem == null, modifier = Modifier.testTag("ai_download_${m.id}")) { Text(stringResource(R.string.ai_download)) }
                        }
                    },
                )
            }
            when (download) {
                is LocalModelStore.DownloadState.Running -> Column(width.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ai_downloading, size(download.done), size(download.total)), Modifier.weight(1f))
                        TextButton(onClick = vm::cancelDownload) { Text(stringResource(R.string.action_cancel)) }
                    }
                    LinearProgressIndicator(progress = { if (download.total > 0) download.done.toFloat() / download.total else 0f }, modifier = Modifier.fillMaxWidth())
                }
                LocalModelStore.DownloadState.Waiting -> Row(width.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ai_download_waiting), Modifier.weight(1f))
                    TextButton(onClick = vm::cancelDownload) { Text(stringResource(R.string.action_cancel)) }
                }
                LocalModelStore.DownloadState.Failed -> Text(stringResource(R.string.ai_download_failed), width.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                null -> {}
            }
            ListItem(
                colors = rowColors(),
                modifier = width,
                leadingContent = {
                    val installed = LocalModel.FILE_ID in s.installed
                    RadioButton(selected = s.ai.localModel == LocalModel.FILE_ID && installed, onClick = { vm.useModel(LocalModel.FILE_ID) }, enabled = installed)
                },
                headlineContent = { Text(stringResource(R.string.ai_model_file)) },
                supportingContent = { Text(stringResource(if (s.importing) R.string.ai_model_file_copying else R.string.ai_model_file_hint)) },
                trailingContent = {
                    if (LocalModel.FILE_ID in s.installed) TextButton(onClick = { vm.delete(LocalModel.FILE_ID) }) { Text(stringResource(R.string.action_delete)) }
                    else TextButton(onClick = { filePicker.launch(arrayOf("*/*")) }, enabled = !s.importing) { Text(stringResource(R.string.ai_model_file_pick)) }
                },
            )
            val localInstalled = s.ai.localModel in s.installed
            ListItem(
                colors = rowColors(),
                modifier = width.toggleable(s.ai.localEnabled && localInstalled, enabled = localInstalled, role = Role.Switch, onValueChange = vm::setLocal).testTag("ai_local"),
                headlineContent = { Text(stringResource(R.string.ai_local_use)) },
                trailingContent = { Switch(s.ai.localEnabled && localInstalled, null, enabled = localInstalled) },
            )
            LocalModel.byId(s.ai.localModel)?.takeIf { localInstalled }?.let {
                Text(stringResource(R.string.ai_licence, it.licence), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s.ai.localEnabled && localInstalled) TestRow(s, AiProviderId.LOCAL, width, vm)
            }

            // 2. The user's own API key.
            val cloudPill = when {
                s.ai.cloudEnabled -> stringResource(R.string.ai_pill_on) to Tone.PRIMARY
                s.keySaved -> stringResource(R.string.ai_pill_key) to Tone.SECONDARY
                else -> stringResource(R.string.ai_pill_off) to Tone.NEUTRAL
            }
            ProviderCard(width, "🔑", stringResource(R.string.ai_cloud), cloudPill) {
                CloudSection(s, width, vm)
            }

            // Bank messages: on-device providers only.
            ProviderCard(width, "📨", stringResource(R.string.ai_section_messages), null) {
            val onDeviceReady = s.ai.localEnabled && localReady
            ListItem(
                modifier = width.toggleable(s.ai.messagesFallback, enabled = onDeviceReady, role = Role.Switch, onValueChange = vm::setMessages).testTag("ai_messages"),
                headlineContent = { Text(stringResource(R.string.ai_messages)) },
                supportingContent = { Text(stringResource(R.string.ai_messages_hint)) },
                trailingContent = { Switch(s.ai.messagesFallback && onDeviceReady, null, enabled = onDeviceReady) },
                colors = rowColors(),
            )
            }
            Text(stringResource(R.string.ai_footer), width.padding(16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One provider in a rounded card: icon, title and a status pill, then its controls. */
@Composable
private fun ProviderCard(width: Modifier, icon: String, title: String, status: Pair<String, Tone>?, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = width.padding(horizontal = 16.dp, vertical = 6.dp).animateContentSize(),
    ) {
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                RowIcon(icon, status?.second?.takeIf { it != Tone.NEUTRAL } ?: Tone.SECONDARY)
                Text(title, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (status != null) StatusPill(status.first, status.second)
            }
            GroupDivider(inset = false)
            content()
        }
    }
}

@Composable
private fun TestRow(s: AiSettingsUi, id: AiProviderId, width: Modifier, vm: AiSettingsViewModel) {
    Row(width.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val score = s.scores[id]
        val text = when {
            s.testing == id -> stringResource(R.string.ai_testing)
            s.testError?.first == id -> s.testError.second?.let { stringResource(R.string.ai_test_error, it) } ?: stringResource(R.string.ai_test_none)
            score != null -> stringResource(R.string.ai_test_score, score.passed, score.total, (score.millis / 1000).toInt())
            else -> stringResource(R.string.ai_test_hint)
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        if (s.testing == id) TextButton(onClick = vm::cancelTest) { Text(stringResource(R.string.action_cancel)) }
        else TextButton(onClick = { vm.test(id) }, enabled = s.testing == null, modifier = Modifier.testTag("ai_test_${id.name.lowercase()}")) { Text(stringResource(R.string.ai_test)) }
    }
    if (s.testing == id) LinearProgressIndicator(width.padding(horizontal = 16.dp))
}

@Composable
private fun CloudSection(s: AiSettingsUi, width: Modifier, vm: AiSettingsViewModel) {
    var vendor by rememberSaveable(s.ai.cloudVendor) { mutableStateOf(CloudVendor.of(s.ai.cloudVendor, s.ai.cloudBaseUrl)) }
    var model by rememberSaveable(s.ai.cloudModel) { mutableStateOf(s.ai.cloudModel) }
    var url by rememberSaveable(s.ai.cloudBaseUrl) { mutableStateOf(s.ai.cloudBaseUrl) }
    var key by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    val vendorName = stringResource(vendorLabel(vendor))

    Text(stringResource(R.string.ai_cloud_hint), width.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(width.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CloudVendor.entries.forEach { v -> FilterChip(selected = v == vendor, onClick = { vendor = v }, label = { Text(stringResource(vendorLabel(v))) }) }
    }
    TextButton(onClick = { help = true }, modifier = Modifier.padding(horizontal = 8.dp).testTag("ai_key_help")) {
        Icon(Icons.Outlined.Info, null, Modifier.size(18.dp))
        Text(stringResource(R.string.ai_key_help, vendorName), Modifier.padding(start = 8.dp))
    }
    if (help) KeyHelpDialog(vendor, vendorName) { help = false }
    Column(width.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.ai_cloud_model)) }, placeholder = { Text(vendor.defaultModel) }, singleLine = true)
        if (vendor == CloudVendor.OPENAI_COMPATIBLE) OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.ai_cloud_url)) }, placeholder = { Text(vendor.defaultUrl) }, singleLine = true)
        OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth().testTag("ai_key"),
            label = { Text(stringResource(if (s.keySaved) R.string.ai_cloud_key_replace else R.string.ai_cloud_key)) },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (s.keySaved) Text(stringResource(R.string.ai_cloud_key_saved), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { confirm = true }, enabled = key.isNotBlank() || s.keySaved, modifier = Modifier.testTag("ai_cloud_save")) { Text(stringResource(R.string.action_save)) }
            if (s.keySaved) OutlinedButton(onClick = { vm.removeKey(); key = "" }) { Text(stringResource(R.string.ai_cloud_remove)) }
        }
    }
    if (s.keySaved) {
        ListItem(
            colors = rowColors(),
            modifier = width.toggleable(s.ai.cloudEnabled, role = Role.Switch, onValueChange = { on -> if (on) confirm = true else vm.setCloudEnabled(false) }).testTag("ai_cloud"),
            headlineContent = { Text(stringResource(R.string.ai_cloud_use, stringResource(vendorLabel(CloudVendor.of(s.ai.cloudVendor, s.ai.cloudBaseUrl))))) },
            trailingContent = { Switch(s.ai.cloudEnabled, null) },
        )
        if (s.ai.cloudEnabled) ListItem(
            colors = rowColors(),
            modifier = width.toggleable(s.ai.cloudSeesData, role = Role.Switch, onValueChange = vm::setCloudSeesData).testTag("ai_cloud_data"),
            headlineContent = { Text(stringResource(R.string.ai_cloud_data)) },
            supportingContent = { Text(stringResource(R.string.ai_cloud_data_hint)) },
            trailingContent = { Switch(s.ai.cloudSeesData, null) },
        )
        if (s.ai.cloudEnabled) TestRow(s, AiProviderId.CLOUD, width, vm)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ai_cloud_warning_title, vendorName)) },
        text = { Text(stringResource(R.string.ai_cloud_warning, vendorName)) },
        confirmButton = {
            TextButton(onClick = {
                vm.saveCloud(vendor, model, url, key.takeIf { it.isNotBlank() })
                key = ""
                confirm = false
            }, modifier = Modifier.testTag("ai_cloud_accept")) { Text(stringResource(R.string.ai_cloud_accept)) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Where the key comes from, in a few steps, with a link to the page. */
@Composable
private fun KeyHelpDialog(vendor: CloudVendor, name: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, null) },
        title = { Text(stringResource(R.string.ai_key_help, name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(when (vendor) {
                    CloudVendor.OPENROUTER -> R.string.ai_help_openrouter
                    CloudVendor.OPENAI_COMPATIBLE -> R.string.ai_help_compatible
                    CloudVendor.GEMINI -> R.string.ai_help_gemini
                    CloudVendor.OPENAI, CloudVendor.ANTHROPIC -> R.string.ai_help_paid
                }))
                Text(stringResource(R.string.ai_help_safe), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            vendor.keyPage?.let { page ->
                TextButton(onClick = {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, page.toUri())) }
                    onDismiss()
                }) { Text(stringResource(R.string.ai_help_open)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

private fun vendorLabel(v: CloudVendor) = when (v) {
    CloudVendor.OPENROUTER -> R.string.ai_vendor_openrouter
    CloudVendor.GEMINI -> R.string.ai_vendor_gemini
    CloudVendor.OPENAI -> R.string.ai_vendor_openai
    CloudVendor.ANTHROPIC -> R.string.ai_vendor_anthropic
    CloudVendor.OPENAI_COMPATIBLE -> R.string.ai_vendor_compatible
}
