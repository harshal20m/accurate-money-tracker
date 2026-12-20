package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.data.prefs.UpdatePrefs
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.HeroCard
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.ToastCenter
import com.androidwalesir.accuratemoneytracker.ui.components.ToastKind
import com.androidwalesir.accuratemoneytracker.ui.navigation.rememberNotificationPermission
import com.androidwalesir.accuratemoneytracker.update.AppUpdates
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updates: AppUpdates,
    private val prefs: UserPrefsRepository,
    private val toasts: ToastCenter,
) : ViewModel() {
    val state = prefs.prefs.map { it.updates }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpdatePrefs())
    val checking = MutableStateFlow(false)

    fun setEnabled(on: Boolean) = viewModelScope.launch { prefs.setUpdatesEnabled(on) }

    fun check() {
        if (!checking.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                // A newer version shows up as the card.
                if (updates.check() == null) toasts.saved(R.string.update_none)
            } catch (_: IOException) {
                toasts.show(ToastKind.WARNING, R.string.update_failed)
            } finally {
                checking.value = false
            }
        }
    }
}

/** "Version 0.3.0 is here" with what changed and the download; nothing when this is the newest. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier, vm: UpdateViewModel = hiltViewModel()) {
    val u by vm.state.collectAsStateWithLifecycle()
    val version = u.newVersion ?: return
    val context = LocalContext.current
    HeroCard(modifier.padding(16.dp).testTag("update_card")) {
        Text("🚀 " + stringResource(R.string.update_title, version), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        u.notes.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.update_how), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            Button(onClick = { u.url?.let(context::browse) }, Modifier.testTag("update_download")) { Text(stringResource(R.string.update_download)) }
        }
    }
}

/** Check now, and whether to look every day. */
@Composable
fun UpdateSettings(modifier: Modifier = Modifier, vm: UpdateViewModel = hiltViewModel()) {
    if (!BuildConfig.UPDATES) return
    val u by vm.state.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val askNotifications = rememberNotificationPermission()
    GroupCard(modifier) {
        NavRow("🔄", stringResource(R.string.update_check), vm::check, Modifier.testTag("update_check"), subtitle = stringResource(if (checking) R.string.update_checking else R.string.update_check_hint), enabled = !checking)
        GroupDivider()
        SwitchRow("🔔", stringResource(R.string.update_tell), u.enabled, { on -> if (on) askNotifications(); vm.setEnabled(on) }, Modifier.testTag("update_tell"), subtitle = stringResource(R.string.update_tell_hint))
    }
}

/** Opens the download in the browser; without one, nothing happens. */
private fun Context.browse(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
}
