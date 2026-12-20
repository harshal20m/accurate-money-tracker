package com.androidwalesir.accuratemoneytracker.ui.feature.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ai.ModelCopies
import com.androidwalesir.accuratemoneytracker.ai.ModelCopies.Problem
import com.androidwalesir.accuratemoneytracker.ai.ModelCopies.State
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.rowColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltViewModel
class ModelCopyViewModel @Inject constructor(private val copies: ModelCopies) : ViewModel() {
    val state = copies.state
    fun save(m: LocalModel) = copies.save(m)
    fun restore(uri: Uri) = copies.restore(uri)
    fun cancel() = copies.cancel()
    fun seen() = copies.seen()
    suspend fun isSaved(m: LocalModel) = withContext(Dispatchers.IO) { copies.isSaved(m) }
}

/** The system's file picker, opened where the copies are. */
private class OpenSavedCopy : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent = super.createIntent(context, input).putExtra(
        DocumentsContract.EXTRA_INITIAL_URI,
        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download/" + ModelCopies.FOLDER),
    )
}

/** "Keep the AI after uninstalling" for one downloaded model. */
@Composable
fun SaveCopyRow(m: LocalModel, modifier: Modifier = Modifier, vm: ModelCopyViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val size = Formatter.formatShortFileSize(LocalContext.current, m.sizeBytes)
    var saved by remember { mutableStateOf(false) }
    LaunchedEffect(state is State.Saved) { saved = vm.isSaved(m) }
    ListItem(
        colors = rowColors(),
        modifier = modifier.testTag("ai_keep_${m.id}"),
        leadingContent = { RowIcon(if (saved) "✅" else "💾") },
        headlineContent = { Text(stringResource(R.string.ai_keep_title, stringResource(m.title()))) },
        supportingContent = { Text(if (saved) stringResource(R.string.ai_keep_saved, ModelCopies.FOLDER) else stringResource(R.string.ai_keep_hint, size)) },
        trailingContent = {
            if (!saved) TextButton(onClick = { vm.save(m) }, enabled = state !is State.Copying, modifier = Modifier.testTag("ai_keep_save_${m.id}")) { Text(stringResource(R.string.ai_keep_save)) }
        },
    )
}

/** Progress or outcome of a copy. Draws nothing when there is none. */
@Composable
fun ModelCopyStatus(modifier: Modifier = Modifier, vm: ModelCopyViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { vm.seen() } }
    when (val s = state) {
        State.Idle -> {}
        is State.Copying -> Column(modifier.fillMaxWidth().testTag("ai_copying"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (s.saving) R.string.ai_copy_saving else R.string.ai_copy_restoring, Formatter.formatShortFileSize(context, s.done), Formatter.formatShortFileSize(context, s.total.coerceAtLeast(s.done))),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = vm::cancel) { Text(stringResource(R.string.action_cancel)) }
            }
            LinearProgressIndicator(progress = { if (s.total > 0) s.done.toFloat() / s.total else 0f }, modifier = Modifier.fillMaxWidth())
        }
        is State.Saved -> Text("✅ " + stringResource(R.string.ai_copy_saved, ModelCopies.FOLDER), modifier.testTag("ai_copy_done"), style = MaterialTheme.typography.bodyMedium)
        State.Restored -> Text("✅ " + stringResource(R.string.ai_copy_restored), modifier.testTag("ai_copy_done"), style = MaterialTheme.typography.bodyMedium)
        is State.Failed -> Text(
            stringResource(
                when (s.problem) {
                    Problem.SPACE -> R.string.ai_copy_no_space
                    Problem.NOT_A_MODEL -> R.string.ai_copy_not_a_model
                    Problem.DAMAGED -> R.string.ai_copy_damaged
                    Problem.FAILED -> R.string.ai_copy_failed
                },
            ),
            modifier.testTag("ai_copy_error"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        )
    }
}

/** "Use a saved copy" instead of downloading again, with its progress. */
@Composable
fun UseSavedCopy(modifier: Modifier = Modifier, onRestored: () -> Unit = {}, vm: ModelCopyViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(OpenSavedCopy()) { uri -> uri?.let(vm::restore) }
    val restored by rememberUpdatedState(onRestored)
    LaunchedEffect(state) { if (state is State.Restored) restored() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = state !is State.Copying, modifier = Modifier.testTag("ai_use_copy")) { Text("📂 " + stringResource(R.string.ai_use_copy)) }
        ModelCopyStatus(Modifier.padding(horizontal = 12.dp))
    }
}
