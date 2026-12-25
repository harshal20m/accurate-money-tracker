package com.androidwalesir.accuratemoneytracker.ui.feature.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.style.TextAlign
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.data.prefs.AppDesign
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.UseSavedCopy
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.title
import com.androidwalesir.accuratemoneytracker.ui.feature.ai.ModelDetails
import androidx.compose.material3.Surface
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import com.androidwalesir.accuratemoneytracker.ai.LocalModelStore
import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import com.androidwalesir.accuratemoneytracker.ui.components.AppCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import com.androidwalesir.accuratemoneytracker.ui.AppLanguage
import com.androidwalesir.accuratemoneytracker.ui.LocalFormatting
import com.androidwalesir.accuratemoneytracker.ui.components.CurrencyPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.IconBadge
import com.androidwalesir.accuratemoneytracker.ui.components.LanguagePickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.RegionPickerDialog
import com.androidwalesir.accuratemoneytracker.ui.components.ValueRow
import com.androidwalesir.accuratemoneytracker.ui.components.languageLabel
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountForm
import com.androidwalesir.accuratemoneytracker.ui.feature.accounts.labelRes
import com.androidwalesir.accuratemoneytracker.ui.feature.settings.DesignCard
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import java.time.LocalDate
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Required setup: language & region → look → base currency → first account, then the AI. Optional steps live on the home checklist. */
@Composable
fun OnboardingScreen(vm: OnboardingViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (!s.loaded) return
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val decimalSeparator = LocalFormatting.current.money.decimalSeparator
    val defaultName = stringResource(R.string.account_default_cash)

    BackHandler(enabled = s.step > 0) { vm.back() }

    Scaffold(
        bottomBar = {
            Column(Modifier.navigationBarsPadding().imePadding().padding(16.dp)) {
                if (!s.canContinue) Text(
                    stringResource(R.string.onboarding_look_pick), Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (s.step > 0) TextButton(onClick = vm::back) { Text(stringResource(R.string.action_back)) } else Spacer(Modifier)
                    if (s.step < OnboardingUiState.AI_STEP - 1) {
                        Button(onClick = vm::next, enabled = s.canContinue, modifier = Modifier.testTag("onboarding_continue")) { Text(stringResource(R.string.action_continue)) }
                    } else if (s.step == OnboardingUiState.AI_STEP - 1 && s.editingAccount) {
                        Button(onClick = { vm.accountChosen(true, decimalSeparator, defaultName) }) { Text(stringResource(R.string.action_continue)) }
                    } else if (s.step == OnboardingUiState.AI_STEP) {
                        val later = !s.aiInstalled && s.aiModels.any { it !in s.aiProblems }
                        TextButton(onClick = { vm.finish(decimalSeparator, defaultName) }, enabled = !s.saving, modifier = Modifier.testTag("onboarding_ai_later")) {
                            Text(stringResource(if (later) R.string.onboarding_ai_later else R.string.onboarding_finish))
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (s.step == OnboardingUiState.LOOK_STEP) LookStep(s, vm::setLook, Modifier.padding(padding))
        else Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Progress(s)
                when (s.step) {
                    0 -> LanguageRegionStep(s, onLanguage = { dialog = "language" }, onRegion = { dialog = "region" })
                    OnboardingUiState.CURRENCY_STEP -> CurrencyStep(s, onChange = { dialog = "currency" })
                    OnboardingUiState.AI_STEP -> AiStep(s, onChoose = vm::chooseModel, onMobileData = vm::setMobileData, onDownload = { vm.downloadAi(decimalSeparator, defaultName) }, onRestored = vm::aiRestored)
                    else -> AccountStep(
                        s,
                        defaultName = defaultName,
                        onUseDefault = { vm.accountChosen(true, decimalSeparator, defaultName) },
                        onKeepExisting = { vm.accountChosen(false, decimalSeparator, defaultName) },
                        onEdit = vm::editAccount,
                        onDraftChange = vm::updateDraft,
                    )
                }
                Spacer(Modifier.padding(8.dp))
            }
        }
    }

    when (dialog) {
        "language" -> LanguagePickerDialog(AppLanguage.current(), { AppLanguage.set(it) }, { dialog = null })
        "region" -> RegionPickerDialog(s.region, vm::setRegion) { dialog = null }
        "currency" -> CurrencyPickerDialog(s.currency, listOf(RegionDefaults.currencyFor(s.region)), vm::setCurrency) { dialog = null }
    }
}

@Composable
private fun Progress(s: OnboardingUiState) {
    LinearProgressIndicator(progress = { (s.step + 1f) / OnboardingUiState.STEPS }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
    Text(stringResource(R.string.onboarding_step, s.step + 1, OnboardingUiState.STEPS), style = MaterialTheme.typography.labelLarge)
}

/** Every design as a small calendar. A tap puts it on, and the setup itself wears it from then on. */
@Composable
private fun LookStep(s: OnboardingUiState, onChoose: (AppDesign) -> Unit, modifier: Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyVerticalGrid(
        GridCells.Adaptive(92.dp), Modifier.widthIn(max = 648.dp).fillMaxSize().padding(horizontal = 24.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Progress(s)
                Title(stringResource(R.string.onboarding_look_title), stringResource(R.string.onboarding_look_body))
            }
        }
        items(AppDesign.entries, key = { it.name }) { d -> DesignCard(d, s.look == d, compact = true) { onChoose(d) } }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.padding(4.dp)) }
    }
}

@Composable
private fun Title(text: String, body: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LanguageRegionStep(s: OnboardingUiState, onLanguage: () -> Unit, onRegion: () -> Unit) {
    val ui = uiLocale()
    Title(stringResource(R.string.onboarding_welcome_title), stringResource(R.string.onboarding_welcome_body))
    AppCard(Modifier.fillMaxWidth()) {
        ValueRow(stringResource(R.string.settings_language), languageLabel(AppLanguage.current()), onLanguage)
        ValueRow(stringResource(R.string.settings_region), RegionDefaults.regionName(s.region, ui), onRegion)
    }
    // Live preview of how numbers, weeks and dates will look.
    val fmtLocale = formattingLocale(ui, s.region)
    val sample = MoneyFormatter(fmtLocale).format(Money.ofMajor(java.math.BigDecimal("100000"), RegionDefaults.currencyFor(s.region)))
    val week = RegionDefaults.firstDayOfWeekFor(s.region).getDisplayName(TextStyle.FULL, ui)
    val date = localizedDate(FormatStyle.SHORT, fmtLocale).format(LocalDate.now())
    Text(stringResource(R.string.onboarding_preview, sample, week, date), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun CurrencyStep(s: OnboardingUiState, onChange: () -> Unit) {
    val ui = uiLocale()
    Title(stringResource(R.string.onboarding_currency_title), stringResource(R.string.onboarding_currency_body))
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.currency.code, style = MaterialTheme.typography.displaySmall)
            Text("${s.currency.displayName(ui)} · ${s.currency.symbol(ui)}", style = MaterialTheme.typography.titleMedium)
        }
    }
    OutlinedButton(onClick = onChange, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onboarding_currency_change)) }
}

/** The assistant: what it does, and one big button. The download runs in the background. */
@Composable
private fun AiStep(s: OnboardingUiState, onChoose: (LocalModel) -> Unit, onMobileData: (Boolean) -> Unit, onDownload: () -> Unit, onRestored: () -> Unit) {
    val size = android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, s.aiModel.sizeBytes)
    Title("✨ " + stringResource(R.string.onboarding_ai_title), stringResource(R.string.onboarding_ai_body))
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(R.string.onboarding_ai_point_talk, R.string.onboarding_ai_point_do, R.string.onboarding_ai_point_private).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    when {
        s.aiInstalled -> Text(stringResource(R.string.onboarding_ai_ready), style = MaterialTheme.typography.titleMedium)
        s.aiModels.all { it in s.aiProblems } ->
            Text(stringResource(if (s.aiProblems.values.any { it == LocalModelStore.Problem.STORAGE }) R.string.onboarding_ai_no_space else R.string.onboarding_ai_no_ram))
        else -> {
            Text(stringResource(R.string.model_choose), style = MaterialTheme.typography.titleMedium)
            s.aiModels.forEach { m -> ModelChoice(m, s, selected = m == s.aiModel) { onChoose(m) } }
            Button(onClick = onDownload, enabled = !s.saving, modifier = Modifier.fillMaxWidth().testTag("onboarding_ai_download")) {
                Text(stringResource(R.string.onboarding_ai_download, size))
            }
            Text(stringResource(R.string.onboarding_ai_background), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                Modifier.fillMaxWidth().toggleable(s.mobileData, role = Role.Switch, onValueChange = onMobileData).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.onboarding_ai_mobile), Modifier.weight(1f))
                Switch(s.mobileData, null)
            }
            // Installed before and kept the file: no need to download it again.
            UseSavedCopy(onRestored = onRestored)
        }
    }
}

/** One model to pick: what it's good for and whether this phone can run it. */
@Composable
private fun ModelChoice(m: LocalModel, s: OnboardingUiState, selected: Boolean, onClick: () -> Unit) {
    val problem = s.aiProblems[m]
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("onboarding_model_${m.id}").selectable(selected, enabled = problem == null, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(selected, null, enabled = problem == null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(m.title()) + if (m == LocalModel.recommended(s.ram)) " · " + stringResource(R.string.ai_recommended) else "",
                    style = MaterialTheme.typography.titleMedium,
                )
                ModelDetails(m, s.ram, s.freeSpace, problem, installed = false)
            }
        }
    }
}

@Composable
private fun AccountStep(
    s: OnboardingUiState,
    defaultName: String,
    onUseDefault: () -> Unit,
    onKeepExisting: () -> Unit,
    onEdit: () -> Unit,
    onDraftChange: (com.androidwalesir.accuratemoneytracker.ui.feature.accounts.AccountDraft) -> Unit,
) {
    val ui = uiLocale()
    Title(stringResource(R.string.onboarding_account_title), stringResource(R.string.onboarding_account_body))
    if (s.existingAccounts > 0 && !s.editingAccount) {
        Text(stringResource(R.string.onboarding_existing_accounts, s.existingAccounts))
        Button(onClick = onKeepExisting, enabled = !s.saving, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.onboarding_keep_accounts))
        }
    }
    if (!s.editingAccount) {
        AppCard(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IconBadge(s.draft.icon, s.draft.color)
                Column(Modifier.weight(1f)) {
                    Text(s.draft.name.ifBlank { defaultName }, style = MaterialTheme.typography.titleMedium)
                    Text("${stringResource(s.draft.type.labelRes())} · ${s.draft.currency.code} · ${s.draft.currency.displayName(ui)}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button(
            onClick = onUseDefault,
            enabled = !s.saving,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_use_default"),
        ) { Text(stringResource(R.string.onboarding_use_this)) }
        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onboarding_edit_details)) }
    } else {
        AccountForm(
            draft = s.draft,
            onChange = onDraftChange,
            errors = s.errors,
            suggestedCurrencies = listOf(s.currency),
            linkableAccounts = emptyList(),
            namePlaceholder = defaultName,
        )
    }
}
