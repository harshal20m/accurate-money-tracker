package com.androidwalesir.accuratemoneytracker.ui

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.core.money.MoneyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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

    @Test fun everyLanguageOfferedHasItsTexts() {
        for (tag in AppLanguage.supported - setOf("", "en")) assertTrue(tag, File(res, "values-$tag/strings.xml").exists())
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
        for (tag in listOf("hi", "mr")) {
            val f = MoneyFormatter(formattingLocale(Locale.forLanguageTag(tag), "IN"))
            assertEquals("12,34,567.50", f.format(m).filter { it.isDigit() || it in ",." })
            assertEquals("12.3L", f.formatCompact(m))
        }
    }
}
