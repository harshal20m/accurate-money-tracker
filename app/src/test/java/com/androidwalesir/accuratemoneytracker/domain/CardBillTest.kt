package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardBillTest {
    private val today = LocalDate.of(2026, 12, 26)
    private fun card(balance: Long, statement: Int? = 16, due: Int? = 5, type: AccountType = AccountType.CREDIT_CARD) =
        AccountWithBalance(AccountEntity(id = 1, name = "Card", type = type, currency = "INR", statementDay = statement, dueDay = due, color = 0, icon = "💳", createdAt = 0, updatedAt = 0), balance, 5)

    @Test fun billIsWhatWasOwedOnTheStatementDay() {
        val b = CardBills.of(card(-18650_00), listOf(CardMove(1, 20261216, 0, 900_00), CardMove(1, 20261217, 0, 250_00), CardMove(1, 20261225, 0, 6000_00), CardMove(2, 20261220, 0, 77_00)), today)!!
        assertEquals(LocalDate.of(2026, 12, 16), b.date); assertEquals(LocalDate.of(2027, 1, 5), b.due)
        assertEquals(12400_00L, b.totalMinor); assertEquals(12400_00L, b.leftMinor); assertEquals(6250_00L, b.nextMinor); assertEquals(10L, b.daysLeft(today))
    }

    @Test fun paymentsCountAgainstTheBill() {
        val part = CardBills.of(card(-13650_00), listOf(CardMove(1, 20261217, 0, 6250_00), CardMove(1, 20261220, 5000_00, 0)), today)!!
        assertEquals(12400_00L, part.totalMinor); assertEquals(7400_00L, part.leftMinor); assertEquals(6250_00L, part.nextMinor)
        // Everything paid at once: nothing left, nothing for the next one.
        val all = CardBills.of(card(0), listOf(CardMove(1, 20261217, 0, 6250_00), CardMove(1, 20261220, 18650_00, 0)), today)!!
        assertEquals(0L, all.leftMinor); assertEquals(0L, all.nextMinor); assertEquals(0, CardBills.step(all, LocalDate.of(2027, 1, 5)))
    }

    @Test fun noBill() {
        assertNull(CardBills.of(card(-100, statement = null), emptyList(), today))
        assertNull(CardBills.of(card(-100, type = AccountType.BANK), emptyList(), today))
        assertNull(CardBills.of(card(-100), listOf(CardMove(1, 20261220, 0, 100)), today)) // all bought after the statement
        assertNull(CardBills.of(card(500), emptyList(), today)) // the bank owes the user
        assertNull(CardBills.of(card(-100, due = null), emptyList(), today)!!.due)
    }

    @Test fun datesInShortMonths() {
        assertEquals(LocalDate.of(2027, 2, 28), CardBills.statement(31, LocalDate.of(2027, 3, 1)))
        assertEquals(LocalDate.of(2026, 12, 26), CardBills.statement(26, today))
        assertEquals(LocalDate.of(2026, 11, 27), CardBills.statement(27, today))
        assertEquals(LocalDate.of(2026, 12, 28), CardBills.due(28, LocalDate.of(2026, 12, 10)))
        assertEquals(LocalDate.of(2027, 2, 28), CardBills.due(30, LocalDate.of(2027, 1, 31)))
    }

    @Test fun remindsThreeDaysBeforeAndOnTheDay() {
        val b = CardBills.of(card(-12400_00), emptyList(), today)!!
        assertEquals(listOf(0, 1, 1, 2, 3), listOf(1, 2, 4, 5, 6).map { CardBills.step(b, LocalDate.of(2027, 1, it)) })
    }
}
