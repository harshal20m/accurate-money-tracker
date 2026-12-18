package com.androidwalesir.accuratemoneytracker.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.os.LocaleListCompat
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import java.util.Locale

/**
 * Per-app language. On API 33+ AppCompat delegates to the system per-app language setting;
 * on API 29–32 it stores the choice itself (autoStoreLocales service in the manifest).
 */
object AppLanguage {
    /** Language tags we ship strings for. "" = follow the system. Add a tag when adding values-xx. */
    val supported = listOf("", "en")

    fun current(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        .substringBefore(',').substringBefore('-').let { if (it in supported) it else "" }

    fun set(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        )
    }

    fun displayName(tag: String, inLocale: Locale): String =
        Locale.forLanguageTag(tag).getDisplayName(inLocale).replaceFirstChar { it.titlecase(inLocale) }
}

/**
 * The locale used to format numbers/money: the UI language combined with the user's chosen region,
 * so English + India gives en-IN grouping (1,00,000).
 */
data class Formatting(val locale: Locale, val hideAmounts: Boolean = false) {
    /** For displaying amounts; masked when "hide amounts" is on. */
    val money = MoneyFormatter(locale, hideAmounts)
    /** Never masked: for amounts the user is typing. */
    val exact = MoneyFormatter(locale)
}

val LocalFormatting = staticCompositionLocalOf { Formatting(Locale.getDefault()) }

@Composable
@ReadOnlyComposable
fun uiLocale(): Locale = LocalConfiguration.current.locales[0]

fun formattingLocale(ui: Locale, region: String): Locale =
    if (region.isBlank()) ui else runCatching { Locale.Builder().setLocale(ui).setRegion(region).build() }.getOrDefault(ui)
