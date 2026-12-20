package com.androidwalesir.accuratemoneytracker.ui

import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddDraft
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddRequest
import com.androidwalesir.accuratemoneytracker.ui.feature.addtx.AddTxForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AddDraftTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val form = AddTxForm(
        visible = true, ready = true, plainNew = true, openedFor = today, date = today.minusDays(1),
        expr = "120+30", accountId = 1, categoryId = 7, note = "team", paymentMode = "UPI",
    )

    @Test fun survivesAsJson() {
        val back = AddDraft.fromJson(AddDraft.of(form)!!.toJson())!!.toForm(AddRequest(date = today), today)
        assertEquals("120+30", back.expr)
        assertEquals(7L, back.categoryId)
        assertEquals("UPI", back.paymentMode)
        assertEquals("the date the user had picked", today.minusDays(1), back.date)
        assertTrue(back.restored && back.plainNew && back.visible)
        assertNull(AddDraft.fromJson("not json"))
    }

    @Test fun aNewlyTappedDayOrTypeWins() {
        val d = AddDraft.of(form)!!
        assertEquals(today.minusDays(5), d.toForm(AddRequest(date = today.minusDays(5)), today.minusDays(5)).date)
        val income = d.toForm(AddRequest(type = TransactionType.INCOME, accountId = 2), today)
        assertEquals(TransactionType.INCOME, income.type)
        assertEquals(2L, income.accountId)
        assertNull("an expense category doesn't fit income", income.categoryId)
    }

    @Test fun theAddButtonStartsWithTheLastType() {
        val plain = AddRequest()
        assertEquals("first time", TransactionType.EXPENSE, plain.startType(null, 2))
        assertEquals(TransactionType.INCOME, plain.startType(TransactionType.INCOME, 1))
        assertEquals(TransactionType.TRANSFER, plain.startType(TransactionType.TRANSFER, 2))
        assertEquals("a transfer needs two accounts", TransactionType.EXPENSE, plain.startType(TransactionType.TRANSFER, 1))
        assertEquals("a button that names the type wins", TransactionType.EXPENSE, AddRequest(type = TransactionType.EXPENSE).startType(TransactionType.INCOME, 2))
    }

    @Test fun aDraftKeepsItsTypeUnlessTheButtonNamesOne() {
        val d = AddDraft.of(form.copy(type = TransactionType.INCOME))!!
        assertEquals(TransactionType.INCOME, d.toForm(AddRequest(), today).type)
        assertEquals(TransactionType.EXPENSE, d.toForm(AddRequest(type = TransactionType.EXPENSE), today).type)
    }

    @Test fun defaultsAloneOrEditsAreNoDraft() {
        assertNull(AddDraft.of(form.copy(expr = "", note = "")))
        assertNull(AddDraft.of(form.copy(plainNew = false)))
    }
}
