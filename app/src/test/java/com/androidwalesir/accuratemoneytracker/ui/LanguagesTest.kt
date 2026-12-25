package com.androidwalesir.accuratemoneytracker.ui

import android.content.res.Configuration
import com.androidwalesir.accuratemoneytracker.core.locale.isDayFirst
import com.androidwalesir.accuratemoneytracker.core.locale.localizedDate
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import java.time.LocalDate
import java.time.format.FormatStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
class LanguagesTest {
    private val res = File("src/main/res")

    /** Name to its texts: one for a string, several for a plural or an array. */
    private fun texts(folder: String): Map<String, List<String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml")).documentElement
        return (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }.filter { it.getAttribute("translatable") != "false" }.associate { e ->
            val items = e.getElementsByTagName("item")
            e.getAttribute("name") to if (e.tagName == "string") listOf(e.textContent) else (0 until items.length).map { items.item(it).textContent }
        }
    }

    private fun placeholders(s: String) = Regex("%(\\d+\\$)?[-+.\\d]*[a-zA-Z]|%%").findAll(s).map { it.value }.toSortedSet()

    @Test fun noTranslationLosesAPlaceholder() {
        val english = texts("values")
        val bad = mutableListOf<String>()
        for (folder in res.list()!!.filter { it.startsWith("values-") && File(res, "$it/strings.xml").exists() }) {
            for ((name, own) in texts(folder)) {
                val en = english[name]
                if (en == null) { bad += "$folder/$name isn't in English"; continue }
                // The last one of a plural is the general form; arrays go item by item.
                if (placeholders(own.last()) != placeholders(en.last())) bad += "$folder/$name: ${placeholders(own.last())} instead of ${placeholders(en.last())}"
                if (own.any { t -> t.isBlank() }) bad += "$folder/$name is empty"
                if (own.any { t -> Regex("(?<!\\\\)['\"]").containsMatchIn(t) }) bad += "$folder/$name has a quote without a backslash"
            }
        }
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }

    /** A folder whose language isn't in the list would never be shown: the app speaks English for it. */
    @Test fun theLanguagesOfferedAreThoseWithTexts() {
        val folders = res.list()!!.filter { it.startsWith("values-") && File(res, "$it/strings.xml").exists() }.map { it.removePrefix("values-") }
        assertEquals(folders.toSet(), AppLanguage.supported.toSet() - setOf("", "en"))
    }

    @Test fun onAPhoneInAnotherLanguageEverythingIsEnglish() {
        fun shown(phone: String) = textLocale(Locale.forLanguageTag(phone)).toLanguageTag()
        assertEquals(
            listOf("en-IN", "en-BD", "en-NP", "en-EG", "en-PK", "en-DE", "en-419", "en-TW", "en"),
            listOf("bn-IN", "bn-BD", "ne-NP", "ar-EG", "ur-PK", "de-DE", "es-419", "zh-Hant-TW", "gu").map(::shown),
        )
        assertEquals(listOf("en", "en-GB", "hi-IN", "mr-IN-u-nu-latn", "hi-IN-u-nu-latn"), listOf("en", "en-GB", "hi-IN", "mr-IN", "hi-IN-u-nu-deva").map(::shown))
        for (phone in listOf("bn-BD", "ne-NP", "ar-EG", "fa-IR")) {
            val text = MoneyFormatter(formattingLocale(Locale.forLanguageTag(phone), "IN")).format(Money(1_234_567_50, CurrencyCode("INR")))
            assertEquals(phone, "₹12,34,567.50", text)
        }
    }

    /** Android writes English like in the US where it has none for the region: "12/3/26" for 3 December, and never a decimal comma. */
    @Test fun englishFollowsTheRegion() {
        fun date(region: String, style: FormatStyle) = localizedDate(style, formattingLocale(Locale.ENGLISH, region)).format(LocalDate.of(2026, 12, 3))
        assertEquals("12/3/26", date("US", FormatStyle.SHORT))
        assertFalse(isDayFirst(Locale.US))
        for (region in listOf("IN", "NP", "BD", "LK", "SA", "KW", "FR", "GB")) {
            assertEquals(region, "03/12", date(region, FormatStyle.SHORT).take(5))
            assertTrue(region, date(region, FormatStyle.MEDIUM).trimStart('0').startsWith("3"))
            assertTrue(region, isDayFirst(formattingLocale(Locale.ENGLISH, region)))
        }
        fun amount(region: String, currency: String) = MoneyFormatter(formattingLocale(Locale.ENGLISH, region)).run {
            format(Money(1_234_567_50, CurrencyCode(currency))).filter { it.isDigit() || it in ",." } to decimalSeparator
        }
        assertEquals("12,34,567.50" to '.', amount("BD", "BDT"))
        assertEquals("1,234,567.50" to '.', amount("SA", "SAR"))
        assertEquals("1.234.567,50" to ',', amount("ES", "EUR"))
        assertEquals("1234567,50" to ',', amount("FR", "EUR"))
        assertEquals("12.3L", MoneyFormatter(formattingLocale(Locale.ENGLISH, "NP")).formatCompact(Money(1_234_567_50, CurrencyCode("NPR"))))
    }

    /** The libraries' own texts, such as the date picker's, are only there in our languages. */
    @Test fun librariesSpeakTheSameLanguage() {
        val app = RuntimeEnvironment.getApplication()
        fun up(tag: String) = app.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) }).getString(androidx.appcompat.R.string.abc_action_bar_up_description)
        for (tag in listOf("en", "en-IN", "de", "bn-IN", "gu", "en-XC")) assertEquals(tag, "Navigate up", up(tag))
        for (tag in listOf("hi", "mr")) assertNotEquals(tag, "Navigate up", up(tag))
    }

    /** Hindi and Marathi are ours: a new text needs both, except what the app says in Tell AI. */
    @Test fun hindiAndMarathiAreComplete() {
        val same = setOf("app_name", "licence_text", "toast_made", "review_from_sms")
        val left = Regex("^(chat|fact|tips|make|made|ask|freq|pm|ai_vendor)_")
        val english = texts("values").keys.filter { it !in same && !left.containsMatchIn(it) }
        for (tag in listOf("hi", "mr")) assertEquals(tag, emptyList<String>(), english - texts("values-$tag").keys)
    }

    @Test fun amountsKeepTheirDigits() {
        val m = Money(1_234_567_50, CurrencyCode("INR"))
        for (tag in AppLanguage.supported.filter { it.isNotEmpty() }) {
            val f = MoneyFormatter(formattingLocale(Locale.forLanguageTag(tag), "IN"))
            assertEquals(tag, "12,34,567.50", f.format(m).filter { it.isDigit() || it in ",." })
            assertEquals(tag, "12.3L", f.formatCompact(m))
        }
    }
}
