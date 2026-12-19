package com.androidwalesir.accuratemoneytracker.ui.feature.ai

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore.Problem

/** The plain name people choose by; the technical one is in the details. */
@StringRes
internal fun LocalModel.title() = when (this) {
    LocalModel.ACCURATE -> R.string.model_accurate
    LocalModel.BETTER -> R.string.model_standard
    LocalModel.LIGHT -> R.string.model_light
}

@StringRes
private fun LocalModel.goodFor() = when (this) {
    LocalModel.ACCURATE -> R.string.model_accurate_hint
    LocalModel.BETTER -> R.string.model_standard_hint
    LocalModel.LIGHT -> R.string.model_light_hint
}

/** What a model is good for and what it needs, next to what this phone has. */
@Composable
internal fun ModelDetails(m: LocalModel, ram: Long, free: Long, problem: Problem?, installed: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    fun size(b: Long) = Formatter.formatShortFileSize(context, b)

    @Composable
    fun Need(text: String, ok: Boolean) = Text(
        (if (ok) "✅ " else "❌ ") + text, style = MaterialTheme.typography.bodySmall,
        color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(m.goodFor()), style = MaterialTheme.typography.bodyMedium)
        if (installed) Need("${stringResource(R.string.ai_model_installed)} · ${m.displayName} · ${size(m.sizeBytes)}", ok = true)
        else {
            Text(
                stringResource(R.string.model_download, size(m.sizeBytes), m.displayName),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Need(stringResource(R.string.model_ram, size(m.minRamBytes), size(ram)), problem != Problem.RAM)
            Need(stringResource(R.string.model_storage, size(m.sizeBytes + LocalModelStore.SPARE_BYTES), size(free)), free >= m.sizeBytes && problem != Problem.STORAGE)
        }
    }
}
