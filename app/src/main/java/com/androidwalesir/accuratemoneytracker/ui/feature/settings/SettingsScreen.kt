package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.prefs.ThemeMode
import com.androidwalesir.accuratemoneytracker.ui.AppLanguage
import com.androidwalesir.accuratemoneytracker.ui.AppLock
import androidx.compose.ui.platform.testTag
import com.androidwalesir.accuratemoneytracker.ui.components.CurrencyPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.LanguagePickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.OptionDialog
import com.androidwalesir.accuratemoneytracker.ui.components.RegionPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.languageLabel
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import java.time.DayOfWeek
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onCategories: () -> Unit, onProjects: () -> Unit, onDetection: () -> Unit, onAi: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    val locale = uiLocale()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionHeader(stringResource(R.string.settings_section_region))
            ValueRow(stringResource(R.string.settings_language), languageLabel(AppLanguage.current()), { dialog = "language" })
            ValueRow(stringResource(R.string.settings_region), RegionDefaults.regionName(p.region, locale), { dialog = "region" })
            ValueRow(
                stringResource(R.string.settings_base_currency),
                p.baseCurrency?.let { "${it.code} · ${it.displayName(locale)}" } ?: "",
                { dialog = "currency" },
            )
            Text(
                stringResource(R.string.settings_base_currency_hint),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            SectionHeader(stringResource(R.string.settings_section_periods))
            ValueRow(stringResource(R.string.settings_month_start), stringResource(R.string.settings_month_start_value, p.monthStartDay), { dialog = "monthStart" })
            ValueRow(
                stringResource(R.string.settings_first_day),
                p.firstDayOfWeek?.getDisplayName(TextStyle.FULL, locale)
                    ?: stringResource(R.string.settings_first_day_auto, RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" }).getDisplayName(TextStyle.FULL, locale)),
                { dialog = "firstDay" },
            )

            SectionHeader(stringResource(R.string.settings_section_appearance))
            ValueRow(stringResource(R.string.settings_theme), stringResource(p.theme.labelRes()), { dialog = "theme" })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_dynamic_color)) },
                    supportingContent = { Text(stringResource(R.string.settings_dynamic_color_hint)) },
                    trailingContent = { Switch(checked = p.dynamicColor, onCheckedChange = null) },
                    modifier = Modifier.toggleable(p.dynamicColor, role = Role.Switch) { vm.setDynamicColor(it) },
                )
            }

            SectionHeader(stringResource(R.string.settings_section_rates))
            val fxDate by vm.fxDate.collectAsStateWithLifecycle()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_fx_online)) },
                supportingContent = { Text(stringResource(R.string.settings_fx_online_hint)) },
                trailingContent = { Switch(checked = p.fxOnlineEnabled, onCheckedChange = null) },
                modifier = Modifier.toggleable(p.fxOnlineEnabled, role = Role.Switch) { vm.setFxOnline(it) },
            )
            if (p.fxOnlineEnabled) {
                ValueRow(
                    stringResource(R.string.settings_fx_updated),
                    fxDate?.let { java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(locale).format(it) }
                        ?: stringResource(R.string.settings_fx_never),
                    { vm.refreshFx() },
                )
            }

            SectionHeader(stringResource(R.string.settings_section_security))
            val context = androidx.compose.ui.platform.LocalContext.current
            val lockTitle = stringResource(R.string.lock_prompt_title)
            val activity = androidx.activity.compose.LocalActivity.current as? androidx.fragment.app.FragmentActivity
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_app_lock)) },
                supportingContent = { Text(stringResource(R.string.settings_app_lock_hint)) },
                trailingContent = { Switch(checked = p.appLock, onCheckedChange = null) },
                modifier = Modifier.testTag("setting_app_lock").toggleable(p.appLock, role = Role.Switch) { on ->
                    when {
                        !AppLock.available(context) -> dialog = "noLock"
                        // Authenticate first either way, so nobody else can switch it off and nobody gets locked out.
                        activity != null -> AppLock.prompt(activity, lockTitle) { vm.setAppLock(on) }
                    }
                },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_hide_amounts)) },
                supportingContent = { Text(stringResource(R.string.settings_hide_amounts_hint)) },
                trailingContent = { Switch(checked = p.hideAmounts, onCheckedChange = null) },
                modifier = Modifier.toggleable(p.hideAmounts, role = Role.Switch) { vm.setHideAmounts(it) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_secure_screen)) },
                supportingContent = { Text(stringResource(R.string.settings_secure_screen_hint)) },
                trailingContent = { Switch(checked = p.secureScreen, onCheckedChange = null) },
                modifier = Modifier.toggleable(p.secureScreen, role = Role.Switch) { vm.setSecureScreen(it) },
            )

            SectionHeader(stringResource(R.string.settings_section_detection))
            ValueRow(
                stringResource(R.string.detect_settings_title),
                stringResource(if (p.detectionEnabled) R.string.detect_state_on else R.string.detect_state_off),
                onDetection,
                Modifier.testTag("setting_detection"),
            )
            ValueRow(
                stringResource(R.string.ai_title),
                stringResource(if (p.ai.nanoEnabled || p.ai.localEnabled || p.ai.cloudEnabled) R.string.ai_state_on else R.string.ai_state_off),
                onAi,
                Modifier.testTag("setting_ai"),
            )

            SectionHeader(stringResource(R.string.settings_section_backup))
            BackupSection(p.lastBackupAt)
            CloudBackupSection()

            SectionHeader(stringResource(R.string.settings_section_data))
            ValueRow(stringResource(R.string.categories_title), stringResource(R.string.settings_categories_hint), onCategories)
            ValueRow(stringResource(R.string.projects_title), stringResource(R.string.settings_projects_hint), onProjects)
            ValueRow(stringResource(R.string.settings_rerun_setup), stringResource(R.string.settings_rerun_setup_hint), { dialog = "rerun" })
        }
    }

    when (dialog) {
        "language" -> LanguagePickerDialog(AppLanguage.current(), { AppLanguage.set(it) }, { dialog = null })
        "region" -> RegionPickerDialog(p.region, vm::setRegion) { dialog = null }
        "currency" -> CurrencyPickerDialog(p.baseCurrency, listOf(RegionDefaults.currencyFor(p.region)), vm::setBaseCurrency) { dialog = null }
        "monthStart" -> OptionDialog(
            stringResource(R.string.settings_month_start), (1..Periods.MAX_MONTH_START_DAY).toList(), p.monthStartDay,
            { stringResource(R.string.settings_month_start_value, it) }, vm::setMonthStartDay,
        ) { dialog = null }
        "firstDay" -> OptionDialog(
            stringResource(R.string.settings_first_day), listOf<DayOfWeek?>(null) + DayOfWeek.entries, p.firstDayOfWeek,
            { it?.getDisplayName(TextStyle.FULL, locale) ?: stringResource(R.string.settings_first_day_auto_short) }, vm::setFirstDayOfWeek,
        ) { dialog = null }
        "theme" -> OptionDialog(
            stringResource(R.string.settings_theme), ThemeMode.entries, p.theme, { stringResource(it.labelRes()) }, vm::setTheme,
        ) { dialog = null }
        "noLock" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_app_lock)) },
            text = { Text(stringResource(R.string.lock_unavailable)) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_ok)) } },
        )
        "rerun" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_rerun_setup)) },
            text = { Text(stringResource(R.string.settings_rerun_setup_body)) },
            confirmButton = { TextButton(onClick = { dialog = null; vm.rerunSetup() }) { Text(stringResource(R.string.action_continue)) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun ThemeMode.labelRes() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.AMOLED -> R.string.theme_amoled
}


