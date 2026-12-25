package com.androidwalesir.accuratemoneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTextTest {
    private fun range(word: String, decimal: Char = '.') = SearchText.range(word, decimal)

    @Test fun amounts() {
        assertEquals(250_0000L..250_9999L, range("250"))
        assertEquals(250_5000L..250_5999L, range("250.5"))
        assertEquals(250_5000L..250_5099L, range("250.50"))
        assertEquals("still typing", 250_0000L..250_9999L, range("250."))
        assertEquals(5000L..5999L, range(".5"))
        assertEquals(100000_0000L..100000_9999L, range("1,00,000"))
        assertEquals(250_0000L..250_9999L, range("₹250"))
        assertEquals(250_0000L..250_9999L, range("250€"))
    }

    @Test fun theRegionsDecimalSign() {
        assertEquals(1250_0000L..1250_9999L, range("1.250", ','))
        assertEquals(12_5000L..12_5999L, range("12,5", ','))
    }

    @Test fun wordsAreNoAmounts() {
        listOf("coffee", "2x", "7-eleven", "", "₹", "24.12.2026", "9876543210123456", "1.23456").forEach { assertNull(it, range(it)) }
    }

    @Test fun words() {
        assertEquals(listOf("raj", "dinner"), SearchText.words("  raj  dinner "))
        assertEquals(emptyList<String>(), SearchText.words("  "))
    }
}
