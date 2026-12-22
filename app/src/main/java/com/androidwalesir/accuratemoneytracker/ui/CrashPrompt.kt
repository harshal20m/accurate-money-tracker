package com.androidwalesir.accuratemoneytracker.ui

import android.content.ActivityNotFoundException
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.crash.CrashReports
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss

/** After a crash, the next start asks once whether to send the report (see [CrashReports]). */
@Composable
fun CrashPrompt() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(CrashReports.pending(context).isNotEmpty()) }
    if (!open) return
    val subject = stringResource(R.string.crash_subject)
    AskDialog(
        onDismissRequest = { open = false },
        emoji = "🐞",
        title = { Text(stringResource(R.string.crash_title)) },
        text = { Text(stringResource(R.string.crash_text)) },
        dismissButton = { AskDismiss({ open = false; CrashReports.dismissAll(context) }, Modifier.testTag("crash_dismiss")) { Text(stringResource(R.string.crash_not_now)) } },
        confirmButton = {
            AskConfirm({
                open = false
                CrashReports.shareIntent(context, subject)?.let { try { context.startActivity(it) } catch (_: ActivityNotFoundException) { } }
            }, Modifier.testTag("crash_send")) { Text(stringResource(R.string.crash_send)) }
        },
    )
}
