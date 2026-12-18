package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.ui.AppLanguage
import com.androidwalesir.accuratemoneytracker.ui.uiLocale

@Composable
fun CurrencyPickerDialog(
    selected: CurrencyCode?,
    suggested: List<CurrencyCode>,
    onPick: (CurrencyCode) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = uiLocale()
    val all = remember { CurrencyCode.all() }
    SearchablePickerDialog(
        title = stringResource(R.string.picker_currency_title),
        items = all,
        selected = selected,
        headline = { "${it.code} · ${it.displayName(locale)}" },
        supporting = { it.symbol(locale).takeIf { s -> s != it.code } },
        suggested = suggested.distinct(),
        onPick = { onPick(it); onDismiss() },
        onDismiss = onDismiss,
    )
}

@Composable
fun RegionPickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val locale = uiLocale()
    val regions = remember(locale) { RegionDefaults.allRegions(locale) }
    SearchablePickerDialog(
        title = stringResource(R.string.picker_region_title),
        items = regions,
        selected = selected,
        headline = { RegionDefaults.regionName(it, locale) },
        searchText = { RegionDefaults.regionName(it, locale) + " " + it },
        onPick = { onPick(it); onDismiss() },
        onDismiss = onDismiss,
    )
}

@Composable
fun languageLabel(tag: String): String =
    if (tag.isEmpty()) stringResource(R.string.language_system) else AppLanguage.displayName(tag, uiLocale())

@Composable
fun LanguagePickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    OptionDialog(
        title = stringResource(R.string.picker_language_title),
        options = AppLanguage.supported,
        selected = selected,
        label = { languageLabel(it) },
        onSelect = onPick,
        onDismiss = onDismiss,
    )
}
