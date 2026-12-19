package com.androidwalesir.accuratemoneytracker.ui.feature.onboarding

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
import com.androidwalesir.accuratemoneytracker.ui.formattingLocale
import com.androidwalesir.accuratemoneytracker.ui.uiLocale
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Required setup: language & region → base currency → first account. Optional steps live on the home checklist. */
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
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (s.step > 0) TextButton(onClick = vm::back) { Text(stringResource(R.string.action_back)) } else Spacer(Modifier)
                if (s.step < OnboardingUiState.STEPS - 1) {
                    Button(onClick = vm::next, modifier = Modifier.testTag("onboarding_continue")) { Text(stringResource(R.string.action_continue)) }
                } else if (s.editingAccount) {
                    Button(onClick = { vm.finish(true, decimalSeparator, defaultName) }, enabled = !s.saving) {
                        Text(stringResource(R.string.onboarding_finish))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LinearProgressIndicator(
                    progress = { (s.step + 1f) / OnboardingUiState.STEPS },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                )
                Text(
                    stringResource(R.string.onboarding_step, s.step + 1, OnboardingUiState.STEPS),
                    style = MaterialTheme.typography.labelLarge,
                )
                when (s.step) {
                    0 -> LanguageRegionStep(s, onLanguage = { dialog = "language" }, onRegion = { dialog = "region" })
                    1 -> CurrencyStep(s, onChange = { dialog = "currency" })
                    else -> AccountStep(
                        s,
                        defaultName = defaultName,
                        onUseDefault = { vm.finish(true, decimalSeparator, defaultName) },
                        onKeepExisting = { vm.finish(false, decimalSeparator, defaultName) },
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
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(fmtLocale).format(LocalDate.now())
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
