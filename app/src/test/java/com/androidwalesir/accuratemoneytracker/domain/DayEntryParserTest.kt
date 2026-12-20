package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.ai.AiJson
import com.androidwalesir.accuratemoneytracker.ai.AiTasks
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser.AccountItem
import com.androidwalesir.accuratemoneytracker.domain.QuickEntryParser.NamedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class DayEntryParserTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val cats = listOf(
        NamedItem(1, listOf("Restaurants") + CategoryKeywords.byKey.getValue("restaurants")),
        NamedItem(2, listOf("Coffee") + CategoryKeywords.byKey.getValue("coffee")),
        NamedItem(3, listOf("Taxi") + CategoryKeywords.byKey.getValue("taxi")),
        NamedItem(4, listOf("Salary") + CategoryKeywords.byKey.getValue("salary")),
        NamedItem(5, listOf("Groceries") + CategoryKeywords.byKey.getValue("groceries")),
    )
    private val accts = listOf(AccountItem(10, "Cash", AccountType.CASH), AccountItem(11, "HDFC Card", AccountType.CREDIT_CARD))
    private fun parse(text: String) = DayEntryParser.parse(text, today, cats, accts, incomeCategoryIds = setOf(4))

    @Test fun wholeDay() {
        val d = parse("coffee 120, lunch 350 with Raj, paid by card and uber 240 yesterday. Got salary 50,000")
        assertEquals(4, d.size)
        assertEquals(listOf("120", "350", "240", "50000"), d.map { it.amount!!.toPlainString() })
        assertEquals(listOf(2L, 1L, 3L, 4L), d.map { it.categoryId })
        assertEquals(11L, d[1].accountId)                       // "paid by card" joined onto lunch
        assertEquals(today.minusDays(1), d[2].date)
        assertNull(d[0].date)                                   // no day named: the screen asks
        assertEquals(TransactionType.INCOME, d[3].type)
        assertEquals("Lunch Raj", d[1].note)
    }

    @Test fun linesLeadingDateAndRupeeAbbreviation() {
        val d = parse("Yesterday: groceries Rs. 1,250\nauto 60")
        assertEquals(2, d.size)
        assertEquals(BigDecimal("1250"), d[0].amount)
        assertEquals(today.minusDays(1), d[0].date)
        assertEquals(5L, d[0].categoryId)
        assertEquals(3L, d[1].categoryId)
    }

    @Test fun entriesWithoutCommas() {
        assertEquals(listOf("20", "30"), parse("chai 20 samosa 30").map { it.amount!!.toPlainString() })
        val d = parse("uber 240 yesterday lunch 350 coffee 60")
        assertEquals(listOf("240", "350", "60"), d.map { it.amount!!.toPlainString() })
        assertEquals(listOf(today.minusDays(1), null, null), d.map { it.date })
        assertEquals("a number of things isn't an amount", 1, parse("bought 2 shirts 900").size)
        assertEquals(1, parse("paid 300 for pizza").size)
    }

    /** The user's own message, read by the rules alone. */
    @Test fun hindiAndNumbersStuckToTheNextWord() {
        val d = parse("250 geyser repair , 200pani puri aur 60 sandwich aur 200 condom")
        assertEquals(listOf("250", "200", "60", "200"), d.map { it.amount!!.toPlainString() })
        assertEquals(listOf("Geyser repair", "Pani puri", "Sandwich", "Condom"), d.map { it.note })
        assertEquals(listOf("40", "80"), parse("40 auto 80 momos").map { it.amount!!.toPlainString() })
        assertEquals("500rs is an amount", BigDecimal("500"), parse("500rs ki dawai").single().amount)
        assertEquals("a weight is not", 1, parse("12kg atta 600").size)
        assertEquals(today.minusDays(1), parse("sabzi 150 kal").single().date)
    }

    @Test fun amountFirstAfterAVerb() {
        val d = parse("yesterday paid 300 for pizza 200 for coke")
        assertEquals(listOf("300", "200"), d.map { it.amount!!.toPlainString() })
        assertEquals(listOf("Pizza", "Coke"), d.map { it.note })
        assertEquals("the day is for both", List(2) { today.minusDays(1) }, d.map { it.date })
        assertEquals("the phone's keyboard turns aur into our", 3, parse("250 geyser repair 200 pani puri our 60 sandwich").size)
        assertEquals("12 is how many, not what it cost", 1, parse("bought 12 eggs 100").size)
    }

    @Test fun numberGluedToTheWord() {
        val d = parse("had lunch with friends250, coffee120")
        assertEquals(listOf("250", "120"), d.map { it.amount!!.toPlainString() })
        assertEquals(listOf(1L, 2L), d.map { it.categoryId })
    }

    @Test fun incomeCategoryNotUsedForExpense() {
        val d = parse("refund 499")
        assertEquals(TransactionType.INCOME, d.single().type)
        assertNull(d.single().categoryId)
    }

    @Test fun aiAnswerRejectsInventedAmountsAndCategories() {
        val text = "coffee 120 and lunch 350"
        val task = AiTasks.dayEntries(text, today, listOf("Coffee", "Restaurants"), listOf("Cash"))
        val raw = """{"items": [
            {"amount": "120", "type": "expense", "date": null, "category": "Coffee", "account": "Cash", "note": "coffee"},
            {"amount": "999", "type": "expense", "date": null, "category": "Coffee", "account": null, "note": null},
            {"amount": "350", "type": "expense", "date": "2026-12-18", "category": "Travel", "account": null, "note": "lunch"}
        ]}"""
        val out = task.parse(AiJson.extract(raw)!!)!!
        assertEquals(listOf(BigDecimal("120"), BigDecimal("350")), out.map { it.amount })
        assertEquals("Coffee", out[0].category)
        assertNull(out[1].category)                             // not in the list
        assertEquals(LocalDate.of(2026, 12, 18), out[1].date)
    }
}
