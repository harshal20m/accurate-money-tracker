package com.androidwalesir.accuratemoneytracker.ui.feature.settings

import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.fragment.app.FragmentActivity
import com.androidwalesir.accuratemoneytracker.backup.DriveAuthorizer
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefs
import com.androidwalesir.accuratemoneytracker.domain.SettingsSearch
import com.androidwalesir.accuratemoneytracker.domain.SettingsTips
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.domain.FxRates
import com.androidwalesir.accuratemoneytracker.ui.components.AskDismiss
import com.androidwalesir.accuratemoneytracker.ui.components.AskConfirm
import com.androidwalesir.accuratemoneytracker.ui.components.AskDialog
import com.androidwalesir.accuratemoneytracker.ui.components.EmptyState
import com.androidwalesir.accuratemoneytracker.ui.components.GroupLabel
import com.androidwalesir.accuratemoneytracker.ui.components.KeepAlive
import com.androidwalesir.accuratemoneytracker.ui.components.KeepAliveDialog
import com.androidwalesir.accuratemoneytracker.ui.components.LocalRowSearch
import com.androidwalesir.accuratemoneytracker.ui.components.MonthDaySheet
import com.androidwalesir.accuratemoneytracker.ui.components.ChoiceSheet
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.BuildConfig
import com.androidwalesir.accuratemoneytracker.ui.components.GroupCard
import com.androidwalesir.accuratemoneytracker.ui.components.GroupDivider
import com.androidwalesir.accuratemoneytracker.ui.components.MoreNote
import com.androidwalesir.accuratemoneytracker.ui.components.NavRow
import com.androidwalesir.accuratemoneytracker.ui.components.RowIcon
import com.androidwalesir.accuratemoneytracker.ui.components.RowSearch
import com.androidwalesir.accuratemoneytracker.ui.components.SwitchRow
import com.androidwalesir.accuratemoneytracker.ui.components.Tone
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
import androidx.compose.material3.Scaffold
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
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.languageLabel
import com.androidwalesir.accuratemoneytracker.ui.theme.LocalDesign
import com.androidwalesir.accuratemoneytracker.ui.theme.solidCard
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import com.androidwalesir.accuratemoneytracker.widget.NewDayReceiver
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** What Settings opens with, in this order: a few topics instead of a long list. */
enum class SettingsTopic(val icon: String, val tone: Tone, @param:StringRes val title: Int) {
    LOOK("🖼️", Tone.TERTIARY, R.string.settings_section_appearance),
    MONEY("📅", Tone.PRIMARY, R.string.set_money),
    LANGUAGE("🌍", Tone.PRIMARY, R.string.settings_section_region),
    REMINDERS("⏰", Tone.SECONDARY, R.string.reminder_section),
    PRIVACY("🔒", Tone.ERROR, R.string.settings_section_security),
    AI("✨", Tone.TERTIARY, if (BuildConfig.DETECTION) R.string.settings_section_detection else R.string.ai_title),
    BACKUP("☁️", Tone.PRIMARY, R.string.settings_section_backup),
    DATA("🗂️", Tone.SECONDARY, R.string.settings_section_data),
    HELP("ℹ️", Tone.SECONDARY, R.string.set_help),
}

/** Every setting: where it is, its name, what it says about itself, and the words that find it (`set_find_`). Its row is drawn by [SettingRow]. */
enum class Setting(val topic: SettingsTopic, @param:StringRes val title: Int, @param:StringRes val hint: Int?, @param:StringRes val words: Int) {
    DESIGN(SettingsTopic.LOOK, R.string.design_title, null, R.string.set_find_design),
    THEME(SettingsTopic.LOOK, R.string.settings_theme, null, R.string.set_find_theme),
    DYNAMIC_COLOR(SettingsTopic.LOOK, R.string.settings_dynamic_color, R.string.settings_dynamic_color_hint, R.string.set_find_colour),
    ANIMATIONS(SettingsTopic.LOOK, R.string.anim_title, null, R.string.set_find_animations),
    CURRENCY(SettingsTopic.MONEY, R.string.settings_base_currency, R.string.settings_base_currency_hint, R.string.set_find_currency),
    RATES(SettingsTopic.MONEY, R.string.settings_fx_online, R.string.set_fx_short, R.string.set_find_fx),
    MONTH_START(SettingsTopic.MONEY, R.string.settings_month_start, R.string.settings_month_start_hint, R.string.set_find_month),
    FIRST_DAY(SettingsTopic.MONEY, R.string.settings_first_day, null, R.string.set_find_week),
    LANGUAGE(SettingsTopic.LANGUAGE, R.string.settings_language, null, R.string.set_find_language),
    REGION(SettingsTopic.LANGUAGE, R.string.settings_region, null, R.string.set_find_region),
    DAILY(SettingsTopic.REMINDERS, R.string.reminder_daily_title, null, R.string.set_find_daily),
    LOANS(SettingsTopic.REMINDERS, R.string.loan_remind_title, null, R.string.set_find_loans),
    BACKGROUND(SettingsTopic.REMINDERS, R.string.background_title, R.string.background_hint, R.string.set_find_background),
    APP_LOCK(SettingsTopic.PRIVACY, R.string.settings_app_lock, R.string.settings_app_lock_hint, R.string.set_find_lock),
    HIDE_AMOUNTS(SettingsTopic.PRIVACY, R.string.settings_hide_amounts, R.string.settings_hide_amounts_hint, R.string.set_find_hide),
    SCREENSHOTS(SettingsTopic.PRIVACY, R.string.settings_secure_screen, R.string.settings_secure_screen_hint, R.string.set_find_screenshots),
    AI(SettingsTopic.AI, R.string.ai_title, null, R.string.set_find_ai),
    DETECTION(SettingsTopic.AI, R.string.detect_settings_title, null, R.string.set_find_detection),
    BACKUP(SettingsTopic.BACKUP, R.string.backup_create, null, R.string.set_find_backup),
    RESTORE(SettingsTopic.BACKUP, R.string.backup_restore, R.string.backup_restore_hint, R.string.set_find_restore),
    DRIVE(SettingsTopic.BACKUP, R.string.cloud_title, R.string.cloud_off_hint, R.string.set_find_drive),
    CATEGORIES(SettingsTopic.DATA, R.string.categories_title, R.string.settings_categories_hint, R.string.set_find_categories),
    PROJECTS(SettingsTopic.DATA, R.string.projects_title, R.string.settings_projects_hint, R.string.set_find_projects),
    FAVOURITES(SettingsTopic.DATA, R.string.fav_title, R.string.fav_setting_hint, R.string.set_find_favourites),
    TILES(SettingsTopic.DATA, R.string.tiles_title, R.string.tiles_hint, R.string.set_find_tiles),
    CLEAR(SettingsTopic.DATA, R.string.clear_title, R.string.clear_setting_hint, R.string.set_find_clear),
    TOUR(SettingsTopic.HELP, R.string.tour_setting, R.string.tour_setting_hint, R.string.set_find_tour),
    RERUN(SettingsTopic.HELP, R.string.settings_rerun_setup, R.string.settings_rerun_setup_hint, R.string.set_find_rerun),
    ABOUT(SettingsTopic.HELP, R.string.about_title, null, R.string.set_find_about);

    /** Whether this phone, this edition and the chosen design have it. */
    fun shown(p: UserPrefs) = when (this) {
        // A design brings its own colours, light or dark: there's no theme to choose then.
        THEME -> p.design == AppDesign.NONE
        DYNAMIC_COLOR -> p.design == AppDesign.NONE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        BACKGROUND -> KeepAlive.worthKnowing
        DETECTION -> BuildConfig.DETECTION
        DRIVE -> DriveAuthorizer.AVAILABLE
        else -> true
    }
}

/** What the search looks through: the texts in the app's language, and in English too. */
internal fun settingEntries(context: Context, p: UserPrefs): List<SettingsSearch.Entry<Setting>> {
    val english = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }).resources
    val both = listOf(context.resources, english)
    return Setting.entries.filter { it.shown(p) }.map { s ->
        SettingsSearch.Entry(s, both.map { it.getString(s.title) }, s.hint?.let { h -> both.map { it.getString(h) } }.orEmpty(), both.flatMap { listOf(it.getString(s.words), it.getString(s.topic.title)) })
    }
}

/**
 * Settings: a search field, at most one suggestion, and the topics with what is set now. [onOpen] goes to a setting
 * with a screen of its own, or else to its topic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onTopic: (SettingsTopic, Boolean) -> Unit, onOpen: (Setting) -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    val tip by vm.tip.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    fun leaveSearch() { query = ""; searching = false; focus.clearFocus() }
    BackHandler(searching) { leaveSearch() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = { if (searching) leaveSearch() else onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding()) {
            val field = MaterialTheme.colorScheme.surfaceContainerLow
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text(stringResource(R.string.set_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = if (searching) ({ IconButton(onClick = ::leaveSearch) { Icon(Icons.Filled.Close, stringResource(R.string.action_clear)) } }) else null,
                singleLine = true, shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = field, unfocusedContainerColor = field, unfocusedBorderColor = LocalDesign.current?.line ?: MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).onFocusChanged { if (it.isFocused) searching = true }.testTag("settings_search"),
            )
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                if (searching) Found(query, p, vm, onOpen, { dialog = it }) { query = it; focus.clearFocus() }
                else {
                    UpdateCard()
                    // A new version is news enough.
                    if (!BuildConfig.UPDATES || p.updates.newVersion == null) tip?.let { t ->
                        TipCard(t, p, onLater = { vm.hideTip(t) }, onGo = {
                            when (t) {
                                SettingsTips.Tip.BACKGROUND -> dialog = "background"
                                SettingsTips.Tip.BACKUP -> onTopic(SettingsTopic.BACKUP, true)
                                SettingsTips.Tip.APP_LOCK -> dialog = "lock"
                            }
                        })
                    }
                    GroupCard {
                        SettingsTopic.entries.forEachIndexed { i, t ->
                            if (i > 0) GroupDivider()
                            TopicRow(t, summary(t, p)) {
                                // Nothing to choose from: the page would only be in the way.
                                val only = Setting.entries.singleOrNull { it.topic == t && it.shown(p) }
                                if (only != null) onOpen(only) else onTopic(t, false)
                            }
                        }
                    }
                }
            }
        }
    }
    if (dialog == "lock") {
        val switchLock = lockSwitch(vm) { dialog = it }
        LaunchedEffect(Unit) { dialog = null; switchLock(true) }
    }
    SettingsDialogs(dialog, p, vm) {
        if (dialog == "background" && tip == SettingsTips.Tip.BACKGROUND) { NewDayReceiver.told(); vm.hideTip(SettingsTips.Tip.BACKGROUND) }
        dialog = null
    }
}

/** One topic. [backUpNow]: come from the suggestion, so it asks for the password at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTopicScreen(topic: SettingsTopic, backUpNow: Boolean, onBack: () -> Unit, onOpen: (Setting) -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val p by vm.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    @Composable
    fun group(title: Int?, vararg settings: Setting) = GroupCard(title = title?.let { stringResource(it) }) {
        settings.filter { it.shown(p) }.forEachIndexed { i, s ->
            if (i > 0) GroupDivider()
            SettingRow(s, p, vm, onOpen) { dialog = it }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(topic.title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 24.dp).testTag("settings_page")) {
            when (topic) {
                SettingsTopic.MONEY -> {
                    group(R.string.set_currency, Setting.CURRENCY, Setting.RATES)
                    MoreNote(stringResource(R.string.set_fx_note), stringResource(R.string.settings_fx_online_hint), Modifier.padding(start = 28.dp, end = 28.dp, top = 8.dp))
                    group(R.string.settings_section_periods, Setting.MONTH_START, Setting.FIRST_DAY)
                }
                SettingsTopic.BACKUP -> {
                    GroupCard { BackupSection(p.lastBackupAt, backUpNow) }
                    CloudBackupSection()
                }
                else -> group(null, *Setting.entries.filter { it.topic == topic }.toTypedArray())
            }
        }
    }
    SettingsDialogs(dialog, p, vm) { dialog = null }
}

/** The results, then what else could be typed or is often wanted. */
@Composable
private fun Found(query: String, p: UserPrefs, vm: SettingsViewModel, onOpen: (Setting) -> Unit, ask: (String?) -> Unit, onTry: (String) -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val entries = remember(configuration, p.design) { settingEntries(context, p) }
    val found = remember(query, entries) { SettingsSearch.find(query, entries) }
    if (query.isNotBlank()) {
        if (found.isEmpty()) EmptyState("🔍", stringResource(R.string.set_none, query.trim()))
        else GroupCard(Modifier.testTag("settings_found"), pluralStringResource(R.plurals.set_found, found.size, found.size)) {
            found.forEachIndexed { i, s ->
                if (i > 0) GroupDivider()
                key(s) {
                    CompositionLocalProvider(LocalRowSearch provides RowSearch(SettingsSearch.words(query), stringResource(s.topic.title))) { SettingRow(s, p, vm, onOpen, ask) }
                }
            }
        }
    }
    GroupCard(title = stringResource(R.string.set_everyday)) {
        listOf(Triple("🔒", R.string.set_try_lock, Setting.APP_LOCK), Triple("📅", R.string.set_try_month, Setting.MONTH_START), Triple("🖼️", R.string.set_try_look, Setting.DESIGN)).forEachIndexed { i, (icon, word, setting) ->
            if (i > 0) GroupDivider()
            val text = stringResource(word)
            ValueRow("“$text”", stringResource(R.string.set_finds, stringResource(setting.title)), { onTry(text) }, icon = icon)
        }
    }
    GroupLabel(stringResource(R.string.set_often))
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((icon, s) in listOf("🖼️" to Setting.DESIGN, "💾" to Setting.BACKUP, "🔒" to Setting.APP_LOCK, "⏰" to Setting.DAILY, "🏷️" to Setting.CATEGORIES)) {
            SuggestionChip({ onOpen(s) }, { Text(icon + "  " + stringResource(if (s == Setting.BACKUP) R.string.settings_section_backup else s.title)) }, Modifier.testTag("settings_often"), colors = SuggestionChipDefaults.suggestionChipColors(containerColor = solidCard()))
        }
    }
}

/** Lower than a list item, so all topics fit on one screen. */
@Composable
private fun TopicRow(topic: SettingsTopic, now: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("settings_topic_${topic.name}").heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RowIcon(topic.icon, topic.tone)
        Column(Modifier.weight(1f)) {
            Text(stringResource(topic.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(now, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What is set in [topic] now, so often there's no need to open it. */
@Composable
private fun summary(topic: SettingsTopic, p: UserPrefs): String = when (topic) {
    SettingsTopic.LOOK -> listOf(stringResource(p.design.labelRes()), stringResource(if (p.design == AppDesign.NONE) p.theme.labelRes() else p.screenAnimation.labelRes()))
    SettingsTopic.MONEY -> listOfNotNull(p.baseCurrency?.code, stringResource(R.string.set_month_day, p.monthStartDay))
    SettingsTopic.LANGUAGE -> listOf(languageLabel(AppLanguage.current()), RegionDefaults.regionName(p.region, uiLocale()))
    SettingsTopic.REMINDERS -> listOf(
        if (p.reminder.enabled) stringResource(R.string.set_daily_on, reminderTime(p.reminder.minuteOfDay)) else stringResource(R.string.set_daily_off),
        stringResource(R.string.set_loans, loanRemindLabel(p.loanDays)),
    )
    SettingsTopic.PRIVACY -> listOf(stringResource(if (p.appLock) R.string.set_lock_on else R.string.set_lock_off), stringResource(if (p.hideAmounts) R.string.set_amounts_hidden else R.string.set_amounts_shown))
    SettingsTopic.AI -> listOfNotNull(
        stringResource(if (p.ai.localEnabled || p.ai.cloudEnabled) R.string.set_ai_on else R.string.set_ai_off),
        if (BuildConfig.DETECTION) stringResource(if (p.detectionEnabled) R.string.set_detect_on else R.string.set_detect_off) else null,
    )
    SettingsTopic.BACKUP -> listOfNotNull(
        if (p.lastBackupAt > 0) stringResource(R.string.backup_last, localizedDate(FormatStyle.MEDIUM, LocalFormatting.current.locale).format(Instant.ofEpochMilli(p.lastBackupAt).atZone(ZoneId.systemDefault()))) else stringResource(R.string.backup_never),
        if (DriveAuthorizer.AVAILABLE) stringResource(if (p.cloud.enabled) R.string.set_drive_on else R.string.set_drive_off) else null,
    )
    SettingsTopic.DATA -> listOf(stringResource(R.string.categories_title), stringResource(R.string.projects_title), stringResource(R.string.clear_title))
    SettingsTopic.HELP -> listOf(stringResource(R.string.tour_setting), stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
}.joinToString(" · ")

@Composable
private fun TipCard(tip: SettingsTips.Tip, p: UserPrefs, onLater: () -> Unit, onGo: () -> Unit) {
    val last = maxOf(p.lastBackupAt, p.cloud.lastAt)
    val weeks = SettingsTips.weeks(last, System.currentTimeMillis())
    val (icon, title, hint) = when (tip) {
        SettingsTips.Tip.BACKGROUND -> Triple("🔋", stringResource(R.string.set_tip_background), stringResource(R.string.background_hint))
        SettingsTips.Tip.BACKUP ->
            if (last == 0L) Triple("💾", stringResource(R.string.set_tip_backup_never), stringResource(R.string.set_tip_backup_never_hint))
            else Triple("💾", pluralStringResource(R.plurals.set_tip_backup_old, weeks, weeks), stringResource(R.string.set_tip_backup_hint))
        SettingsTips.Tip.APP_LOCK -> Triple("🔒", stringResource(R.string.set_tip_lock), stringResource(R.string.set_tip_lock_hint))
    }
    val go = when (tip) { SettingsTips.Tip.BACKGROUND -> R.string.widgets_stuck_fix; SettingsTips.Tip.BACKUP -> R.string.set_tip_backup_go; SettingsTips.Tip.APP_LOCK -> R.string.set_tip_lock_go }
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth().testTag("settings_tip"),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RowIcon(icon, Tone.NEUTRAL)
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(hint, style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                TextButton(onLater, Modifier.testTag("settings_tip_later")) { Text(stringResource(R.string.set_tip_later)) }
                Button(onGo, Modifier.testTag("settings_tip_go")) { Text(stringResource(go)) }
            }
        }
    }
}

/** Switches the app lock after the user has shown who they are, so nobody else can switch it off and nobody gets locked out. */
@Composable
private fun lockSwitch(vm: SettingsViewModel, ask: (String?) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val title = stringResource(R.string.lock_prompt_title)
    val activity = LocalActivity.current as? FragmentActivity
    return { on ->
        when {
            !AppLock.available(context) -> ask("noLock")
            activity != null -> AppLock.prompt(activity, title) { vm.setAppLock(on) }
        }
    }
}

/** The row of one setting: the same on its topic's page and among the results. */
@Composable
private fun SettingRow(s: Setting, p: UserPrefs, vm: SettingsViewModel, onOpen: (Setting) -> Unit, ask: (String?) -> Unit) {
    val title = stringResource(s.title)
    val hint = s.hint?.let { stringResource(it) }
    val locale = uiLocale()
    @Composable
    fun opens(icon: String, now: String?, tag: String, tone: Tone = s.topic.tone, dialog: String? = null) =
        NavRow(icon, title, { if (dialog != null) ask(dialog) else onOpen(s) }, Modifier.testTag(tag), subtitle = now, tone = tone)
    when (s) {
        Setting.DESIGN -> opens("🖼️", stringResource(p.design.labelRes()), "setting_design")
        Setting.THEME -> opens("🌗", stringResource(p.theme.labelRes()), "setting_theme", dialog = "theme")
        Setting.DYNAMIC_COLOR -> SwitchRow("🎨", title, p.dynamicColor, vm::setDynamicColor, subtitle = hint, tone = s.topic.tone)
        Setting.ANIMATIONS -> opens("🎬", stringResource(R.string.anim_setting_state, stringResource(p.screenAnimation.labelRes())), "setting_animations")
        Setting.CURRENCY -> opens("💱", p.baseCurrency?.let { "${it.code} · ${it.displayName(locale)}" }, "setting_currency", dialog = "currency")
        Setting.RATES -> {
            SwitchRow("📈", title, p.fxOnlineEnabled, vm::setFxOnline, Modifier.testTag("setting_rates"), subtitle = hint, tone = s.topic.tone)
            if (p.fxOnlineEnabled) {
                val rates by vm.fxRates.collectAsStateWithLifecycle()
                val loading by vm.fxLoading.collectAsStateWithLifecycle()
                GroupDivider()
                ValueRow(
                    stringResource(R.string.settings_fx_updated),
                    when (loading) {
                        SettingsViewModel.Loading.YES -> stringResource(R.string.settings_fx_loading)
                        SettingsViewModel.Loading.FAILED -> stringResource(R.string.settings_fx_failed)
                        SettingsViewModel.Loading.NO -> rates?.let { fxSummary(it, p.baseCurrency) } ?: stringResource(R.string.settings_fx_never)
                    },
                    { vm.refreshFx() }, icon = "🔄", tone = s.topic.tone,
                )
            }
        }
        Setting.MONTH_START -> opens("📅", stringResource(R.string.settings_month_start_value, p.monthStartDay), "setting_month_start", dialog = "monthStart")
        Setting.FIRST_DAY -> opens(
            "🗓️",
            p.firstDayOfWeek?.getDisplayName(TextStyle.FULL, locale)
                ?: stringResource(R.string.settings_first_day_auto, RegionDefaults.firstDayOfWeekFor(p.region.ifEmpty { "US" }).getDisplayName(TextStyle.FULL, locale)),
            "setting_first_day", dialog = "firstDay",
        )
        Setting.LANGUAGE -> opens("🗣️", languageLabel(AppLanguage.current()), "setting_language", dialog = "language")
        Setting.REGION -> opens("🌍", RegionDefaults.regionName(p.region, locale), "setting_region", dialog = "region")
        Setting.DAILY -> opens("⏰", if (p.reminder.enabled) stringResource(R.string.reminder_state_on, reminderTime(p.reminder.minuteOfDay)) else stringResource(R.string.detect_state_off), "setting_reminder")
        Setting.LOANS -> opens("🤝", loanRemindLabel(p.loanDays), "setting_loan_reminder", dialog = "loans")
        Setting.BACKGROUND -> opens("🔋", hint, "setting_background", dialog = "background")
        Setting.APP_LOCK -> SwitchRow("🔒", title, p.appLock, lockSwitch(vm, ask), Modifier.testTag("setting_app_lock"), subtitle = hint, tone = s.topic.tone)
        Setting.HIDE_AMOUNTS -> SwitchRow("🙈", title, p.hideAmounts, vm::setHideAmounts, Modifier.testTag("setting_hide_amounts"), subtitle = hint, tone = s.topic.tone)
        Setting.SCREENSHOTS -> SwitchRow("📵", title, p.secureScreen, vm::setSecureScreen, Modifier.testTag("setting_screenshots"), subtitle = hint, tone = s.topic.tone)
        Setting.AI -> opens("✨", stringResource(if (p.ai.localEnabled || p.ai.cloudEnabled) R.string.ai_state_on else R.string.ai_state_off), "setting_ai")
        Setting.DETECTION -> opens("📨", stringResource(if (p.detectionEnabled) R.string.detect_state_on else R.string.detect_state_off), "setting_detection")
        // On their page these rows are [BackupSection] and [CloudBackupSection]; here they lead there.
        Setting.BACKUP -> opens("💾", null, "setting_backup")
        Setting.RESTORE -> opens("♻️", hint, "setting_restore")
        Setting.DRIVE -> opens("☁️", hint, "setting_drive")
        Setting.CATEGORIES -> opens("🏷️", hint, "setting_categories")
        Setting.PROJECTS -> opens("🧳", hint, "setting_projects")
        Setting.FAVOURITES -> opens("⭐", hint, "setting_favourites")
        Setting.TILES -> opens("⚡", hint, "setting_tiles", dialog = "tiles")
        Setting.CLEAR -> opens("🧹", hint, "setting_clear_data", Tone.ERROR)
        Setting.TOUR -> opens("🧭", hint, "setting_tour")
        Setting.RERUN -> opens("🔁", hint, "setting_rerun", dialog = "rerun")
        Setting.ABOUT -> opens("ℹ️", p.updates.newVersion?.let { stringResource(R.string.update_title, it) } ?: stringResource(R.string.about_version, BuildConfig.VERSION_NAME), "setting_about")
    }
}

@Composable
private fun SettingsDialogs(dialog: String?, p: UserPrefs, vm: SettingsViewModel, onClose: () -> Unit) {
    val locale = uiLocale()
    when (dialog) {
        "language" -> LanguagePickerDialog(AppLanguage.current(), vm::setLanguage, { onClose() })
        "region" -> RegionPickerDialog(p.region, vm::setRegion) { onClose() }
        "currency" -> CurrencyPickerDialog(p.baseCurrency, listOf(RegionDefaults.currencyFor(p.region)), vm::setBaseCurrency) { onClose() }
        "monthStart" -> MonthDaySheet(
            stringResource(R.string.settings_month_start), Periods.MAX_MONTH_START_DAY, p.monthStartDay, { d -> d?.let(vm::setMonthStartDay) }, { onClose() },
            emoji = "📅", hint = stringResource(R.string.settings_month_start_hint),
        )
        "firstDay" -> ChoiceSheet(
            stringResource(R.string.settings_first_day), listOf<DayOfWeek?>(null) + DayOfWeek.entries, p.firstDayOfWeek,
            { it?.getDisplayName(TextStyle.FULL, locale) ?: stringResource(R.string.settings_first_day_auto_short) }, vm::setFirstDayOfWeek, { onClose() },
            emoji = "🗓️", columns = 2,
        )
        "background" -> KeepAliveDialog { onClose() }
        "tiles" -> TilesSheet { onClose() }
        "theme" -> ChoiceSheet(
            stringResource(R.string.settings_theme), ThemeMode.entries, p.theme, { stringResource(it.labelRes()) }, vm::setTheme, { onClose() },
            emoji = "🌗", columns = 2, badge = { when (it) { ThemeMode.SYSTEM -> "📱"; ThemeMode.LIGHT -> "☀️"; ThemeMode.DARK -> "🌙"; ThemeMode.AMOLED -> "⚫" } },
        )
        "loans" -> LoanReminderDialog(p.loanDays, { vm.setLoanDays(it) }) { onClose() }
        "noLock" -> AskDialog(
            onDismissRequest = { onClose() },
            emoji = "🔒",
            title = { Text(stringResource(R.string.settings_app_lock)) },
            text = { Text(stringResource(R.string.lock_unavailable), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { onClose() }) { Text(stringResource(R.string.action_ok)) } },
        )
        "rerun" -> AskDialog(
            onDismissRequest = { onClose() },
            emoji = "🔁",
            title = { Text(stringResource(R.string.settings_rerun_setup)) },
            text = { Text(stringResource(R.string.settings_rerun_setup_body), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
            confirmButton = { AskConfirm(onClick = { onClose(); vm.rerunSetup() }) { Text(stringResource(R.string.action_continue)) } },
            dismissButton = { AskDismiss(onClick = { onClose() }) { Text(stringResource(R.string.action_cancel)) } },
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
