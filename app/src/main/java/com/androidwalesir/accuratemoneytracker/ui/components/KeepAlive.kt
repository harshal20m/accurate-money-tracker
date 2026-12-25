package com.androidwalesir.accuratemoneytracker.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.widget.NewDayReceiver
import com.androidwalesir.accuratemoneytracker.widget.Widgets
import kotlinx.coroutines.delay

/**
 * Many phones stop apps to save power, and their alarms with them: widgets stay on yesterday and reminders don't come.
 * An app can't change that itself, only the user can, in the phone's settings. This says where.
 */
object KeepAlive {
    private val maker = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(java.util.Locale.ROOT)

    /** Phones that start an app by themselves only when "Autostart" is on. */
    val needsAutostart = listOf("xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "vivo", "iqoo", "huawei", "honor", "tecno", "infinix", "itel").any { it in maker }

    /** Makers known for stopping apps in the background: worth a line in the settings. */
    val worthKnowing = needsAutostart || "samsung" in maker

    fun openSettings(context: Context) = try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

/** Why the phone's settings matter, what to choose there, and the way to them. */
@Composable
fun KeepAliveDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AskDialog(
        onDismissRequest = onDismiss, emoji = "🔋",
        title = { Text(stringResource(R.string.background_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.background_why))
                Text(stringResource(if (KeepAlive.needsAutostart) R.string.background_steps_autostart else R.string.background_steps), color = MaterialTheme.colorScheme.onSurface)
            }
        },
        confirmButton = { AskConfirm({ onDismiss(); KeepAlive.openSettings(context) }, Modifier.testTag("background_open")) { Text(stringResource(R.string.background_open)) } },
        dismissButton = { AskDismiss(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** On the calendar, once the phone has been caught stopping the app: the widgets had missed a new day. */
@Composable
fun WidgetsStuckCard() {
    val context = LocalContext.current
    var shown by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    // A sleeping phone delivers a late alarm just after it's opened: then nothing was wrong.
    LaunchedEffect(Unit) { delay(4000); shown = NewDayReceiver.wasStopped && !Widgets.hintOff(context) }
    if (help) KeepAliveDialog { help = false; shown = false; NewDayReceiver.told() }
    if (shown) HeroCard(Modifier.fillMaxWidth().testTag("widgets_stuck"), Tone.TERTIARY) {
        Text(stringResource(R.string.widgets_stuck_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.widgets_stuck_text), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton({ Widgets.hideHint(context); shown = false }, Modifier.testTag("widgets_stuck_hide")) { Text(stringResource(R.string.widgets_stuck_hide)) }
            TextButton({ help = true }, Modifier.testTag("widgets_stuck_fix")) { Text(stringResource(R.string.widgets_stuck_fix)) }
        }
    }
}
