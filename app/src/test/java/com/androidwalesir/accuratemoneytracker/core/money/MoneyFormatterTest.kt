package com.androidwalesir.accuratemoneytracker.core.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/** Runs on Robolectric so android.icu gives the same output as a device. */
@RunWith(RobolectricTestRunner::class)
class MoneyFormatterTest {
    private fun fmt(tag: String) = MoneyFormatter(Locale.forLanguageTag(tag))
    private fun clean(s: String) = s.replace('\u00A0', ' ').replace('\u202F', ' ')

    /** What stands in an amount field when something is edited has to be read back as the same amount. */
    @Test fun editedAmountsKeepTheirValue() {
        fun m(minor: Long, code: String) = Money(minor, CurrencyCode(code))
        val amounts = listOf(m(1_234, "TND"), m(1_234_000, "KWD"), m(12_340, "TND"), m(1_00_000_50, "INR"), m(1_500, "JPY"), m(1, "USD"), m(-75_00, "EUR"))
        for (tag in listOf("en-IN", "hi-IN", "mr-IN", "en-US", "de-DE", "fr-FR", "fr-TN", "pt-BR")) for (a in amounts) {
            val text = fmt(tag).forEditing(a)
            assertEquals("$tag: $text", AmountParser.Result.Ok(a), AmountParser.parse(text, a.currency, fmt(tag).decimalSeparator))
        }
        assertEquals("1,234", fmt("fr-TN").forEditing(m(1_234, "TND")))
        assertEquals("1500", fmt("en-IN").forEditing(m(1_500_00, "INR")))
    }

    @Test fun indianGrouping() {
        assertEquals("₹1,00,000.00", fmt("en-IN").format(Money(10_000_000, CurrencyCode("INR"))))
        assertEquals("₹12,34,567.89", fmt("en-IN").format(Money(123_456_789, CurrencyCode("INR"))))
    }

    @Test fun usDollars() {
        assertEquals("$1,234.56", fmt("en-US").format(Money(123_456, CurrencyCode("USD"))))
        assertEquals("-$5.00", fmt("en-US").format(Money(-500, CurrencyCode("USD"))))
    }

    @Test fun germanSeparatorsAndSymbolAfter() {
        assertEquals("1.234,56 €", clean(fmt("de-DE").format(Money(123_456, CurrencyCode("EUR")))))
    }

    @Test fun japaneseYenHasNoDecimals() {
        val s = fmt("ja-JP").format(Money(1_235, CurrencyCode("JPY")))
        assertTrue(s, s.endsWith("1,235"))
        assertTrue(s, '.' !in s)
    }

    @Test fun kuwaitiDinarHasThreeDecimals() {
        val s = clean(fmt("en-US").format(Money(1_250, CurrencyCode("KWD"))))
        assertTrue(s, s.endsWith("1.250"))
    }

    @Test fun arabicUsesArabicDigits() {
        val s = fmt("ar-SA").format(Money(123_456, CurrencyCode("SAR")))
        assertTrue(s, s.any { it in '٠'..'٩' })
    }

    @Test fun foreignCurrencyInLocalFormat() {
        // A USD account shown to an en-IN user keeps Indian grouping.
        assertEquals("$1,00,000.00", fmt("en-IN").format(Money(10_000_000, CurrencyCode("USD"))))
    }

    @Test fun plainAndSigned() {
        assertEquals("1,00,000.50", fmt("en-IN").formatPlain(Money(10_000_050, CurrencyCode("INR"))))
        assertEquals("+$1.00", fmt("en-US").format(Money(100, CurrencyCode("USD")), signed = true))
    }

    @Test fun spokenFormIsWords() {
        val s = fmt("en-US").formatSpoken(Money(25_000, CurrencyCode("INR")))
        assertTrue(s, s.contains("Indian rupees"))
    }

    @Test fun decimalSeparator() {
        assertEquals(',', fmt("de-DE").decimalSeparator)
        assertEquals('.', fmt("en-IN").decimalSeparator)
    }

    @Test fun compact() {
        assertEquals("1.2K", fmt("en-US").formatCompact(Money(123_456, CurrencyCode("USD"))))
        assertEquals("950", fmt("en-US").formatCompact(Money(95_000, CurrencyCode("USD"))))
        val lakh = fmt("en-IN").formatCompact(Money(25_000_000, CurrencyCode("INR")))
        assertTrue(lakh, lakh.startsWith("2.5"))
    }

    @Test fun compactCurrencyUsesRegionUnits() {
        fun c(tag: String, minor: Long, cur: String) = clean(fmt(tag).formatCompactCurrency(Money(minor, CurrencyCode(cur))))
        assertEquals("₹12.34K", c("en-IN", 12_345_00, "INR"))
        assertEquals("₹1.5L", c("en-IN", 1_50_000_00, "INR"))
        assertEquals("₹2.35Cr", c("en-IN", 2_35_00_000_00, "INR"))
        assertEquals("-₹1.5L", c("en-IN", -1_50_000_00, "INR"))
        assertEquals("$1.5M", c("en-US", 1_500_000_00, "USD"))
        assertEquals("$2.34B", c("en-US", 2_340_000_000_00, "USD"))
        assertEquals("-$1.5M", c("en-US", -1_500_000_00, "USD"))
        assertEquals("1,5 Mio. €", c("de-DE", 1_500_000_00, "EUR"))
        assertEquals("$999.99", c("en-US", 999_99, "USD"))
        // Fewer decimals for tight spaces; English in Pakistan also uses lakh/crore.
        assertEquals("$55.6M", clean(fmt("en-US").formatCompactCurrency(Money(55_565_905_05, CurrencyCode("USD")), 1)))
        assertEquals("$56M", clean(fmt("en-US").formatCompactCurrency(Money(55_565_905_05, CurrencyCode("USD")), 0)))
        assertEquals("₹976.40", clean(fmt("en-IN").formatCompactCurrency(Money(976_40, CurrencyCode("INR")), 0)))
        assertEquals("₹976", clean(fmt("en-IN").formatWhole(Money(976_40, CurrencyCode("INR")))))
        assertEquals("Rs 1.5L", c("en-PK", 1_50_000_00, "PKR"))
        assertEquals("5.6Cr", clean(fmt("en-IN").formatCompact(Money(5_55_65_905_05, CurrencyCode("INR")))))
        assertEquals(MoneyFormatter.MASK, MoneyFormatter(Locale.US, hidden = true).formatCompactCurrency(Money(1_500_000_00, CurrencyCode("USD"))))
    }
}
