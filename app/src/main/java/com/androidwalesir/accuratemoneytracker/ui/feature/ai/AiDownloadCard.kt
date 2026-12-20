package com.androidwalesir.accuratemoneytracker.ui.feature.ai

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore.DownloadState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class AiDownloadViewModel @Inject constructor(private val store: LocalModelStore) : ViewModel() {
    val state = store.progress().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun useMobileData(m: LocalModel) = store.download(m, anyNetwork = true)
    fun retry(m: LocalModel) = store.download(m)

    /** Models this phone can take, the suggested one first. */
    val choices: List<LocalModel> = store.totalRam().let { ram ->
        val best = LocalModel.recommended(ram)
        LocalModel.offered(ram).filter { store.problem(it) == null }.sortedByDescending { it == best }
    }
    /** One is on the phone already and only switched off. */
    val installed: Boolean get() = LocalModel.entries.any { store.isInstalled(it.id) }
}

/** How far the AI model's download is. Draws nothing when none is running. */
@Composable
fun AiDownloadCard(modifier: Modifier = Modifier, vm: AiDownloadViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state ?: return
    val context = LocalContext.current
    fun size(b: Long) = Formatter.formatShortFileSize(context, b)
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = modifier.fillMaxWidth().testTag("ai_download_card")) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("✨ " + stringResource(R.string.ai_card_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            when (s) {
                is DownloadState.Running -> {
                    Text(stringResource(R.string.ai_downloading, size(s.done), size(s.total)), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { if (s.total > 0) s.done.toFloat() / s.total else 0f }, modifier = Modifier.fillMaxWidth())
                }
                is DownloadState.Waiting -> {
                    Text(stringResource(R.string.ai_card_waiting), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.useMobileData(s.model) }, modifier = Modifier.testTag("ai_mobile_data")) { Text(stringResource(R.string.ai_use_mobile, size(s.model.sizeBytes))) }
                }
                is DownloadState.Failed -> {
                    Text(stringResource(R.string.ai_download_failed), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { vm.retry(s.model) }) { Text(stringResource(R.string.ai_retry)) }
                }
            }
        }
    }
}

/**
 * Says plainly that only simple rules are at work while no AI is set up, and how to change that. Draws nothing during
 * a download, which has its own card.
 */
@Composable
fun UnlockAiCard(onAiSettings: () -> Unit, modifier: Modifier = Modifier, vm: AiDownloadViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (state != null) return
    val context = LocalContext.current
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = modifier.fillMaxWidth().testTag("ai_unlock_card")) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🔓 " + stringResource(R.string.unlock_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.unlock_body), style = MaterialTheme.typography.bodyMedium)
            when {
                vm.installed -> Button(onClick = onAiSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.unlock_turn_on)) }
                vm.choices.isEmpty() -> {
                    Text(stringResource(R.string.unlock_no_room), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onAiSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.unlock_own_key)) }
                }
                else -> {
                    vm.choices.forEachIndexed { i, m ->
                        val label = stringResource(R.string.unlock_download, stringResource(m.title()), Formatter.formatShortFileSize(context, m.sizeBytes))
                        if (i == 0) Button(onClick = { vm.retry(m) }, modifier = Modifier.fillMaxWidth().testTag("unlock_${m.id}")) { Text(label) }
                        else OutlinedButton(onClick = { vm.retry(m) }, modifier = Modifier.fillMaxWidth().testTag("unlock_${m.id}")) { Text(label) }
                    }
                    TextButton(onClick = onAiSettings) { Text(stringResource(R.string.unlock_compare)) }
                    UseSavedCopy()
                }
            }
        }
    }
}
