package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.domain.FxRates
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.KeepAlive
import com.androidwalesir.accuratemoneytracker.ui.components.KeepAliveDialog
import com.androidwalesir.accuratemoneytracker.ui.components.MonthDaySheet
import com.androidwalesir.accuratemoneytracker.ui.components.ChoiceSheet
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.GroupNote
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.height
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.androidwalesir.accuratemoneytracker.ui.components.RegionPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.SectionHeader
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.languageLabel
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import java.time.DayOfWeek
import java.time.format.FormatStyle
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onCategories: () -> Unit, onProjects: () -> Unit, onDetection: () -> Unit, onAi: () -> Unit, onAnimations: () -> Unit, onDesign: () -> Unit, onReminder: () -> Unit, onTour: () -> Unit, onAbout: () -> Unit, onClearData: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    val locale = uiLocale()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }

    val scroll = androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        topBar = {
            androidx.compose.material3.LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
                scrollBehavior = scroll,
            )
        },
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            UpdateCard()
            GroupCard(title = stringResource(R.string.settings_section_region)) {
                ValueRow(stringResource(R.string.settings_language), languageLabel(AppLanguage.current()), { dialog = "language" }, icon = "🗣️", tone = Tone.PRIMARY)
                GroupDivider()
                ValueRow(stringResource(R.string.settings_region), RegionDefaults.regionName(p.region, locale), { dialog = "region" }, icon = "🌍", tone = Tone.PRIMARY)
                GroupDivider()
                ValueRow(
                    stringResource(R.string.settings_base_currency),
                    p.baseCurrency?.let { "${it.code} · ${it.displayName(locale)}" } ?: "",
                    { dialog = "currency" },
                    icon = "💱", tone = Tone.PRIMARY,
                )
            }
            GroupNote(stringResource(R.string.settings_base_currency_hint))

            GroupCard(title = stringResource(R.string.settings_section_periods)) {
                ValueRow(stringResource(R.string.settings_month_start), stringResource(R.string.settings_month_start_value, p.monthStartDay), { dialog = "monthStart" }, icon = "📅", tone = Tone.TERTIARY)
                GroupDivider()
                ValueRow(
                    stringResource(R.string.settings_first_day),
                    p.firstDayOfWeek?.getDisplayName(TextStyle.FULL, locale)
                        ?: stringResource(R.string.settings_first_day_auto, RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" }).getDisplayName(TextStyle.FULL, locale)),
                    { dialog = "firstDay" },
                    icon = "🗓️", tone = Tone.TERTIARY,
                )
            }

            GroupCard(title = stringResource(R.string.settings_section_appearance)) {
                NavRow("🖼️", stringResource(R.string.design_title), onDesign, Modifier.testTag("setting_design"), subtitle = stringResource(p.design.labelRes()), tone = Tone.TERTIARY)
                GroupDivider()
                // A design brings its own colours, light or dark: there's no theme to choose then.
                if (p.design == AppDesign.NONE) {
                    ValueRow(stringResource(R.string.settings_theme), stringResource(p.theme.labelRes()), { dialog = "theme" }, icon = "🌗", tone = Tone.SECONDARY)
                    GroupDivider()
                }
                NavRow(
                    "🎬", stringResource(R.string.anim_title), onAnimations, Modifier.testTag("setting_animations"),
                    subtitle = stringResource(R.string.anim_setting_state, stringResource(p.screenAnimation.labelRes())),
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && p.design == AppDesign.NONE) {
                    GroupDivider()
                    SwitchRow("🎨", stringResource(R.string.settings_dynamic_color), p.dynamicColor, vm::setDynamicColor, subtitle = stringResource(R.string.settings_dynamic_color_hint))
                }
            }

            GroupCard(title = stringResource(R.string.reminder_section)) {
                NavRow(
                    "⏰", stringResource(R.string.reminder_daily_title), onReminder, Modifier.testTag("setting_reminder"),
                    subtitle = if (p.reminder.enabled) stringResource(R.string.reminder_state_on, reminderTime(p.reminder.minuteOfDay)) else stringResource(R.string.detect_state_off),
                    tone = Tone.SECONDARY,
                )
                GroupDivider()
                NavRow("🤝", stringResource(R.string.loan_remind_title), { dialog = "loans" }, Modifier.testTag("setting_loan_reminder"), subtitle = loanRemindLabel(p.loanDays), tone = Tone.SECONDARY)
                if (KeepAlive.worthKnowing) {
                    GroupDivider()
                    NavRow("🔋", stringResource(R.string.background_title), { dialog = "background" }, Modifier.testTag("setting_background"), subtitle = stringResource(R.string.background_hint), tone = Tone.SECONDARY)
                }
            }

            val fxRates by vm.fxRates.collectAsStateWithLifecycle()
            val fxLoading by vm.fxLoading.collectAsStateWithLifecycle()
            GroupCard(title = stringResource(R.string.settings_section_rates)) {
                SwitchRow("📈", stringResource(R.string.settings_fx_online), p.fxOnlineEnabled, vm::setFxOnline, subtitle = stringResource(R.string.settings_fx_online_hint), tone = Tone.TERTIARY)
                if (p.fxOnlineEnabled) {
                    GroupDivider()
                    ValueRow(
                        stringResource(R.string.settings_fx_updated),
                        when (fxLoading) {
                            SettingsViewModel.Loading.YES -> stringResource(R.string.settings_fx_loading)
                            SettingsViewModel.Loading.FAILED -> stringResource(R.string.settings_fx_failed)
                            SettingsViewModel.Loading.NO -> fxRates?.let { fxSummary(it, p.baseCurrency) } ?: stringResource(R.string.settings_fx_never)
                        },
                        { vm.refreshFx() },
                        icon = "🔄", tone = Tone.TERTIARY,
                    )
                }
            }

            val context = androidx.compose.ui.platform.LocalContext.current
            val lockTitle = stringResource(R.string.lock_prompt_title)
            val activity = androidx.activity.compose.LocalActivity.current as? androidx.fragment.app.FragmentActivity
            GroupCard(title = stringResource(R.string.settings_section_security)) {
                SwitchRow(
                    "🔒", stringResource(R.string.settings_app_lock), p.appLock,
                    { on ->
                        when {
                            !AppLock.available(context) -> dialog = "noLock"
                            // Authenticate first either way, so nobody else can switch it off and nobody gets locked out.
                            activity != null -> AppLock.prompt(activity, lockTitle) { vm.setAppLock(on) }
                        }
                    },
                    Modifier.testTag("setting_app_lock"),
                    subtitle = stringResource(R.string.settings_app_lock_hint), tone = Tone.ERROR,
                )
                GroupDivider()
                SwitchRow("🙈", stringResource(R.string.settings_hide_amounts), p.hideAmounts, vm::setHideAmounts, subtitle = stringResource(R.string.settings_hide_amounts_hint), tone = Tone.ERROR)
                GroupDivider()
                SwitchRow("📵", stringResource(R.string.settings_secure_screen), p.secureScreen, vm::setSecureScreen, subtitle = stringResource(R.string.settings_secure_screen_hint), tone = Tone.ERROR)
            }

            GroupCard(title = stringResource(if (BuildConfig.DETECTION) R.string.settings_section_detection else R.string.ai_title)) {
                if (BuildConfig.DETECTION) NavRow(
                    "📨", stringResource(R.string.detect_settings_title), onDetection, Modifier.testTag("setting_detection"),
                    subtitle = stringResource(if (p.detectionEnabled) R.string.detect_state_on else R.string.detect_state_off), tone = Tone.PRIMARY,
                )
                if (BuildConfig.DETECTION) GroupDivider()
                NavRow(
                    "✨", stringResource(R.string.ai_title), onAi, Modifier.testTag("setting_ai"),
                    subtitle = stringResource(if (p.ai.localEnabled || p.ai.cloudEnabled) R.string.ai_state_on else R.string.ai_state_off),
                    tone = Tone.TERTIARY,
                )
            }

            GroupCard(title = stringResource(R.string.settings_section_backup)) {
                BackupSection(p.lastBackupAt)
            }
            CloudBackupSection()

            GroupCard(title = stringResource(R.string.settings_section_data)) {
                NavRow("🏷️", stringResource(R.string.categories_title), onCategories, subtitle = stringResource(R.string.settings_categories_hint))
                GroupDivider()
                NavRow("🧳", stringResource(R.string.projects_title), onProjects, subtitle = stringResource(R.string.settings_projects_hint))
                GroupDivider()
                NavRow("🧹", stringResource(R.string.clear_title), onClearData, Modifier.testTag("setting_clear_data"), subtitle = stringResource(R.string.clear_setting_hint), tone = Tone.ERROR)
                GroupDivider()
                NavRow("🧭", stringResource(R.string.tour_setting), onTour, Modifier.testTag("setting_tour"), subtitle = stringResource(R.string.tour_setting_hint))
                GroupDivider()
                NavRow("🔁", stringResource(R.string.settings_rerun_setup), { dialog = "rerun" }, subtitle = stringResource(R.string.settings_rerun_setup_hint))
                GroupDivider()
                NavRow("ℹ️", stringResource(R.string.about_title), onAbout, Modifier.testTag("setting_about"), subtitle = p.updates.newVersion?.let { stringResource(R.string.update_title, it) } ?: stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    when (dialog) {
        "language" -> LanguagePickerDialog(AppLanguage.current(), vm::setLanguage, { dialog = null })
        "region" -> RegionPickerDialog(p.region, vm::setRegion) { dialog = null }
        "currency" -> CurrencyPickerDialog(p.baseCurrency, listOf(RegionDefaults.currencyFor(p.region)), vm::setBaseCurrency) { dialog = null }
        "monthStart" -> MonthDaySheet(
            stringResource(R.string.settings_month_start), Periods.MAX_MONTH_START_DAY, p.monthStartDay, { d -> d?.let(vm::setMonthStartDay) }, { dialog = null },
            emoji = "📅", hint = stringResource(R.string.settings_month_start_hint),
        )
        "firstDay" -> ChoiceSheet(
            stringResource(R.string.settings_first_day), listOf<DayOfWeek?>(null) + DayOfWeek.entries, p.firstDayOfWeek,
            { it?.getDisplayName(TextStyle.FULL, locale) ?: stringResource(R.string.settings_first_day_auto_short) }, vm::setFirstDayOfWeek, { dialog = null },
            emoji = "🗓️", columns = 2,
        )
        "background" -> KeepAliveDialog { dialog = null }
        "theme" -> ChoiceSheet(
            stringResource(R.string.settings_theme), ThemeMode.entries, p.theme, { stringResource(it.labelRes()) }, vm::setTheme, { dialog = null },
            emoji = "🌗", columns = 2, badge = { when (it) { ThemeMode.SYSTEM -> "📱"; ThemeMode.LIGHT -> "☀️"; ThemeMode.DARK -> "🌙"; ThemeMode.AMOLED -> "⚫" } },
        )
        "loans" -> LoanReminderDialog(p.loanDays, { vm.setLoanDays(it) }) { dialog = null }
        "noLock" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🔒",
            title = { Text(stringResource(R.string.settings_app_lock)) },
            text = { Text(stringResource(R.string.lock_unavailable), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { dialog = null }) { Text(stringResource(R.string.action_ok)) } },
        )
        "rerun" -> AskDialog(
            onDismissRequest = { dialog = null },
            emoji = "🔁",
            title = { Text(stringResource(R.string.settings_rerun_setup)) },
            text = { Text(stringResource(R.string.settings_rerun_setup_body), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { dialog = null; vm.rerunSetup() }) { Text(stringResource(R.string.action_continue)) } },
            dismissButton = { AskDismiss(onClick = { dialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "18 Dec 2026", then what a dollar, a euro and a pound are worth: one sees at once that it works. */
@Composable
private fun fxSummary(rates: FxRates, base: CurrencyCode?): String {
    val f = LocalFormatting.current
    val date = localizedDate(FormatStyle.MEDIUM, f.locale).format(rates.date)
    if (base == null) return date
    val samples = listOf("USD", "EUR", "GBP", "INR").map(::CurrencyCode).filter { it != base }.take(3)
        .mapNotNull { c -> rates.convert(Money.ofMajor(java.math.BigDecimal.ONE, c), base)?.let { "1 ${c.code} = ${f.exact.format(it)}" } }
    return (listOf(date) + samples.ifEmpty { listOf(stringResource(R.string.settings_fx_no_base, base.code)) }).joinToString("\n")
}

private fun ThemeMode.labelRes() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.AMOLED -> R.string.theme_amoled
}


