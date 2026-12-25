package com.androidwalesir.accuratemoneytracker.ui

import android.content.Context
import android.content.res.Configuration
import android.icu.text.NumberingSystem
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.ContextCompat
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
 * The language of the app's texts on a phone set to [phone]. Without a translation they're English, so the months, the date
 * picker and the amounts are English too, written as in the phone's region.
 */
fun textLocale(phone: Locale): Locale = runCatching {
    if (phone.language.isNotEmpty() && phone.language in AppLanguage.supported) phone.withLatinDigits()
    else Locale.Builder().setLanguage("en").setRegion(phone.country).build()
}.getOrDefault(Locale.ENGLISH)

/** Digits are 0-9 in every language, also where a phone writes its own: amounts are typed, read by the chat and shown by banks that way. */
private fun Locale.withLatinDigits(): Locale =
    if (NumberingSystem.getInstance(this).name == "latn") this
    else Locale.Builder().setLocale(this).setUnicodeLocaleKeyword("nu", "latn").build()

/** The region the phone is set to, whatever language is chosen in the app (those have none). */
fun Context.phoneRegion(): String? = LocaleManagerCompat.getSystemLocales(this).let { l -> (0 until l.size()).firstNotNullOfOrNull { i -> l[i]?.country?.takeIf { it.length == 2 } } }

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
    Locale.Builder().setLocale(textLocale(ui)).apply { if (region.isNotBlank()) setRegion(region) }.build().withLatinDigits()
}.getOrDefault(ui)

/** Amounts as the screens write them, for view models (composables have [LocalFormatting]). */
fun Context.moneyFormatter(region: String) =
    MoneyFormatter(formattingLocale(inAppLanguage().resources.configuration.locales[0], region))

/**
 * This context in the app's chosen language. Before Android 13 only activities get it by themselves; widgets,
 * notifications and workers need it from here, also when no activity has run yet.
 */
fun Context.inAppLanguage(): Context = ContextCompat.getContextForLanguage(this).inTextLocale()

/** This context in the [textLocale]: dates, counts ("3 entries") and the date picker follow the texts, not the phone. */
fun Context.inTextLocale(): Context {
    val phone = resources.configuration.locales[0] ?: return this
    val own = textLocale(phone)
    // Only the language is set, everything else (size, night, font) keeps following the phone.
    return if (own == phone) this else createConfigurationContext(Configuration().apply { fontScale = 0f; setLocale(own) })
}
