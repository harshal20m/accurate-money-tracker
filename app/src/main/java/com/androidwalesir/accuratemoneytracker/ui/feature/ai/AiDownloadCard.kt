package com.androidwalesir.accuratemoneytracker.ui.feature.ai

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
    fun useMobileData() = store.download(LocalModel.RECOMMENDED, anyNetwork = true)
    fun retry() = store.download(LocalModel.RECOMMENDED)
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
                DownloadState.Waiting -> {
                    Text(stringResource(R.string.ai_card_waiting), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = vm::useMobileData, modifier = Modifier.testTag("ai_mobile_data")) { Text(stringResource(R.string.ai_use_mobile, size(LocalModel.RECOMMENDED.sizeBytes))) }
                }
                DownloadState.Failed -> {
                    Text(stringResource(R.string.ai_download_failed), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = vm::retry) { Text(stringResource(R.string.ai_retry)) }
                }
            }
        }
    }
}
