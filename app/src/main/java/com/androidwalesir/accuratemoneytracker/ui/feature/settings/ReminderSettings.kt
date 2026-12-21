package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.notification.Notifications
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.GroupNote
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.navigation.rememberNotificationPermission
import java.time.format.TextStyle

/** "9:00 PM" or "21:00", following the phone's clock setting. */
@Composable
fun reminderTime(minuteOfDay: Int): String {
    val c = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, minuteOfDay / 60); set(java.util.Calendar.MINUTE, minuteOfDay % 60) }
    return DateFormat.getTimeFormat(LocalContext.current).format(c.time)
}

/** Daily reminder: on/off, time, days, when to stay quiet and the user's own words. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderSettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    val r = p.reminder
    val context = LocalContext.current
    val locale = LocalFormatting.current.locale
    val askPermission = rememberNotificationPermission()
    var pickTime by rememberSaveable { mutableStateOf(false) }
    // Checked again whenever the user comes back from the permission dialog or the system settings.
    var allowed by rememberSaveable { mutableStateOf(Notifications.canPost(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = Notifications.canPost(context) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(r.message) { if (message == null && r.message.isNotEmpty()) message = r.message }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.reminder_daily_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            GroupCard(Modifier.padding(top = 8.dp)) {
                SwitchRow(
                    "⏰", stringResource(R.string.reminder_daily_title), r.enabled,
                    { on -> if (on) askPermission(); vm.updateReminder { it.copy(enabled = on) } },
                    Modifier.testTag("reminder_toggle"), subtitle = stringResource(R.string.reminder_daily_hint), tone = Tone.PRIMARY,
                )
                if (r.enabled) {
                    GroupDivider()
                    ValueRow(stringResource(R.string.reminder_time), reminderTime(r.minuteOfDay), { pickTime = true }, icon = "🕘", tone = Tone.PRIMARY)
                }
            }
            if (r.enabled && !allowed) {
                GroupNote(stringResource(R.string.reminder_blocked))
                TextButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) },
                    modifier = Modifier.padding(horizontal = 16.dp).testTag("reminder_allow"),
                ) { Text(stringResource(R.string.reminder_allow)) }
            }
            if (r.enabled) {
                GroupCard(title = stringResource(R.string.reminder_days)) {
                    FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val first = p.firstDayOfWeek ?: RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" })
                        (0L..6L).map(first::plus).forEach { d ->
                            FilterChip(
                                selected = d in r.days,
                                // At least one day stays on; the switch above turns it off completely.
                                onClick = { vm.updateReminder { it.copy(days = (if (d in it.days) it.days - d else it.days + d).ifEmpty { it.days }) } },
                                label = { Text(d.getDisplayName(TextStyle.SHORT, locale)) },
                                modifier = Modifier.testTag("reminder_${d.name}"),
                            )
                        }
                    }
                }
                GroupCard(title = stringResource(R.string.reminder_how)) {
                    SwitchRow(
                        "🤫", stringResource(R.string.reminder_quiet), r.onlyIfNothingLogged, { on -> vm.updateReminder { it.copy(onlyIfNothingLogged = on) } },
                        Modifier.testTag("reminder_quiet"), subtitle = stringResource(R.string.reminder_quiet_hint),
                    )
                    GroupDivider()
                    OutlinedTextField(
                        value = message ?: "", onValueChange = { v -> message = v.take(120); vm.updateReminder { it.copy(message = v.trim()) } },
                        label = { Text(stringResource(R.string.reminder_message)) }, placeholder = { Text(stringResource(R.string.reminder_message_hint)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("reminder_message"),
                    )
                    FilledTonalButton(onClick = vm::tryReminder, enabled = allowed, modifier = Modifier.padding(start = 16.dp, bottom = 12.dp).testTag("reminder_try")) {
                        Text(stringResource(R.string.reminder_try))
                    }
                }
                GroupNote(stringResource(R.string.reminder_note))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickTime) {
        val state = rememberTimePickerState(r.minuteOfDay / 60, r.minuteOfDay % 60, DateFormat.is24HourFormat(context))
        AskDialog(
            onDismissRequest = { pickTime = false },
            emoji = "⏰",
            title = { Text(stringResource(R.string.reminder_time), style = MaterialTheme.typography.titleLarge) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(state) } },
            confirmButton = { AskConfirm(onClick = { vm.updateReminder { it.copy(minuteOfDay = state.hour * 60 + state.minute) }; pickTime = false }) { Text(stringResource(R.string.action_ok)) } },
            dismissButton = { AskDismiss(onClick = { pickTime = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
