package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.core.net.toUri
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import androidx.compose.foundation.clickable
import android.content.Intent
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
    if (tag.isEmpty()) stringResource(R.string.language_system) else AppLanguage.displayName(tag)

@Composable
fun LanguagePickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    OptionDialogWithFooter(
        title = stringResource(R.string.picker_language_title),
        options = AppLanguage.supported,
        selected = selected,
        label = { languageLabel(it) },
        onSelect = onPick,
        onDismiss = onDismiss,
        footer = {
            val context = LocalContext.current
            val url = stringResource(R.string.translate_url)
            ListItem(
                headlineContent = { Text(stringResource(R.string.picker_language_more), color = MaterialTheme.colorScheme.primary) },
                supportingContent = { Text(stringResource(R.string.picker_language_more_hint)) },
                leadingContent = { Text("\uD83C\uDF10", style = MaterialTheme.typography.titleLarge) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } }.testTag("language_more"),
            )
        },
    )
}
