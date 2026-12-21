package com.androidwalesir.accuratemoneytracker.ui.components

import androidx.core.net.toUri
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import android.content.Intent
import androidx.compose.runtime.Composable
import java.util.Locale
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.locale.RegionDefaults
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.ui.AppLanguage
import com.androidwalesir.accuratemoneytracker.ui.uiLocale

private val WELL_KNOWN = listOf("INR", "USD", "EUR", "GBP", "AED").map(::CurrencyCode)

@Composable
fun CurrencyPickerDialog(
    selected: CurrencyCode?,
    suggested: List<CurrencyCode>,
    onPick: (CurrencyCode) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = uiLocale()
    // Android also knows money that's gone, like the franc: only what is used today, and whatever was chosen before.
    val all = remember(selected) { val now = java.util.Date(); CurrencyCode.all().filter { it == selected || android.icu.util.Currency.isAvailable(it.code, now, now) } }
    SearchablePickerDialog(
        title = stringResource(R.string.picker_currency_title),
        items = all,
        selected = selected,
        headline = { it.displayName(locale) },
        supporting = { it.code },
        searchText = { "${it.code} ${it.displayName(locale)} ${it.symbol(locale)}" },
        badge = { it.symbol(locale).takeIf { s -> s.length <= 3 } ?: it.code },
        emoji = "💱",
        suggested = (suggested + WELL_KNOWN).distinct(),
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
        supporting = { RegionDefaults.currencyFor(it).code },
        badge = ::flag,
        emoji = "🌍", hint = stringResource(R.string.picker_region_hint),
        onPick = { onPick(it); onDismiss() },
        onDismiss = onDismiss,
    )
}

/** "IN" to its flag: two letters from Unicode's flag alphabet. */
private fun flag(region: String): String? =
    region.takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } }?.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }?.joinToString("")

@Composable
fun languageLabel(tag: String): String =
    if (tag.isEmpty()) stringResource(R.string.language_system) else AppLanguage.displayName(tag)

@Composable
fun LanguagePickerDialog(selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val locale = uiLocale()
    ChoiceSheet(
        title = stringResource(R.string.picker_language_title),
        options = AppLanguage.supported,
        selected = selected,
        label = { languageLabel(it) },
        onSelect = onPick,
        onDismiss = onDismiss,
        emoji = "🗣️",
        badge = { when (it) { "" -> "📱"; "en" -> "A"; "hi" -> "अ"; "mr" -> "म"; else -> it } },
        // What it's called in the language shown now, below its own name.
        note = { tag -> tag.takeIf { it.isNotEmpty() }?.let { Locale.forLanguageTag(it).getDisplayLanguage(locale) }?.takeIf { it != AppLanguage.displayName(tag) } },
        footer = {
            val context = LocalContext.current
            val url = stringResource(R.string.translate_url)
            NavRow(
                "🌐", stringResource(R.string.picker_language_more), { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } },
                Modifier.testTag("language_more"), subtitle = stringResource(R.string.picker_language_more_hint), tone = Tone.TERTIARY,
            )
        },
    )
}
