package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Command
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class ChatCommandsTest {
    private val today = LocalDate.of(2026, 12, 19)
    private fun read(t: String) = ChatCommands.read(t, today)
    private fun n(s: String) = BigDecimal(s)

    @Test fun delete() {
        assertEquals(Command.Delete(Which()), read("delete the last entry"))
        assertEquals(Command.Delete(Which(income = false)), read("Please delete my last expense."))
        assertEquals(Command.Delete(Which(listOf("coffee"))), read("can you remove the coffee one"))
        assertEquals(Command.Delete(Which(listOf("uber"), n("240"), today.minusDays(1))), read("delete uber 240 yesterday"))
        // Never more than one entry at a time.
        listOf("delete everything", "remove all expenses", "delete my account").forEach { assertEquals(it, Command.NotHere, read(it)) }
    }

    @Test fun change() {
        assertEquals(Command.Change(Which(income = false), amount = n("150")), read("change last expense to 150"))
        assertEquals(Command.Change(Which(listOf("coffee"), n("120")), amount = n("150")), read("change coffee from 120 to 150"))
        assertEquals(Command.Change(Which(listOf("lunch")), category = "groceries"), read("change the category of lunch to groceries"))
        assertEquals(Command.Change(Which(listOf("uber")), date = today.minusDays(1)), read("move uber to yesterday"))
        assertEquals(Command.Change(Which(), amount = n("99.50")), read("make it 99.50"))
        assertEquals(Command.Change(Which(), amount = n("450")), read("no, it was 450 not 540"))
        assertEquals(Command.NotHere, read("change the theme to dark"))
    }

    @Test fun show() {
        assertEquals(Command.Show(null, null, false, 5), read("show my last 5 expenses"))
        assertEquals(Command.Show(SmallTalk.Period.Yesterday, null, null, ChatCommands.MAX_SHOWN), read("list yesterday's transactions"))
        assertEquals(Command.Show(SmallTalk.Period.ThisMonth, "food", false, ChatCommands.MAX_SHOWN), read("show food expenses this month"))
        assertNull(read("show me a joke"))
    }

    @Test fun budgetReminderUndo() {
        assertEquals(Command.SetBudget(n("20000"), null), read("set my monthly budget to 20,000"))
        assertEquals(Command.SetBudget(n("5000"), "food"), read("set budget for food to 5k"))
        assertNull(read("how is my budget?"))
        assertEquals(Command.Reminder(true, 21 * 60), read("remind me daily at 9 pm"))
        assertEquals(Command.Reminder(true, 7 * 60 + 30), read("remind me every day at 7:30 am"))
        assertEquals(Command.Reminder(false, null), read("stop the daily reminder"))
        assertNull(read("remind me to call mom at 5"))
        assertEquals(Command.Undo, read("undo that"))
    }

    @Test fun entriesAndChatAreNoCommands() {
        listOf("coffee 120", "it was 250 for lunch", "spent 90 on uber yesterday", "got salary 50000", "how are you", "I removed sugar from my diet", "tell me a story").forEach {
            assertNull(it, read(it))
        }
    }
}
