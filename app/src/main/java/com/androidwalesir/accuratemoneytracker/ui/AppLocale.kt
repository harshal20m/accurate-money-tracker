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
    val supported = listOf("", "en", "hi", "mr")

    fun current(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        .substringBefore(',').substringBefore('-').let { if (it in supported) it else "" }

    fun set(tag: String) {
        AppCompatDelegate.setApplicationLocales(
            if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(if (tag == "mr") "mr-u-nu-latn" else tag)
        )
    }

    /** In its own language, so everyone finds theirs whatever the app is set to. */
    fun displayName(tag: String): String =
        Locale.forLanguageTag(tag).let { l -> l.getDisplayName(l).replaceFirstChar { it.titlecase(l) } }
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

fun formattingLocale(ui: Locale, region: String): Locale = runCatching {
    Locale.Builder().setLocale(ui).apply {
        if (region.isNotBlank()) setRegion(region)
        // Marathi would get its own digits, but amounts are typed, read by the chat and shown by banks as 0-9.
        if (ui.language == "mr") setUnicodeLocaleKeyword("nu", "latn")
    }.build()
}.getOrDefault(ui)

/** Amounts as the screens write them, for view models (composables have [LocalFormatting]). */
fun android.content.Context.moneyFormatter(region: String) =
    com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter(formattingLocale(inAppLanguage().resources.configuration.locales[0], region))

/**
 * This context in the app's chosen language. Before Android 13 only activities get it by themselves; widgets,
 * notifications and workers need it from here, also when no activity has run yet.
 */
fun android.content.Context.inAppLanguage(): android.content.Context = androidx.core.content.ContextCompat.getContextForLanguage(this).withLatinDigits()

/** Numbers look the same in every language: a phone set to Marathi would otherwise write counts as \u0967\u0968\u0969. */
fun android.content.Context.withLatinDigits(): android.content.Context {
    val l = resources.configuration.locales[0] ?: return this
    if (l.language != "mr" || l.getUnicodeLocaleType("nu") == "latn") return this
    // Only the language is set, everything else (size, night, font) keeps following the phone.
    val only = android.content.res.Configuration().apply { fontScale = 0f; setLocale(Locale.Builder().setLocale(l).setUnicodeLocaleKeyword("nu", "latn").build()) }
    return createConfigurationContext(only)
}
