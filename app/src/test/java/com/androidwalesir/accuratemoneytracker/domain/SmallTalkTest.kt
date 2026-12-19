package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.domain.SmallTalk.Kind
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk.Period
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk.Talk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SmallTalkTest {
    @Test fun entriesAreNeverTakenForChat() {
        listOf(
            "coffee 120", "hi, lunch 350 with Raj", "thanks for lunch 200", "nice dinner 900", "gym 1 month 1500", "milk 2 kg 120",
            "got salary 50000", "bought a joke book 250",
        ).forEach { assertNull(it, SmallTalk.read(it)) }
    }

    @Test fun chat() {
        mapOf(
            "hi" to Kind.HELLO, "Hellooo!" to Kind.HELLO, "how are you?" to Kind.HOW_ARE_YOU, "what can you do" to Kind.HELP,
            "who are you" to Kind.WHO, "Thank you so much" to Kind.THANKS, "good night" to Kind.BYE, "tell me a joke" to Kind.JOKE,
            "I'm bored" to Kind.BORED, "no expenses today" to Kind.NOTHING_SPENT, "I didn’t spend anything" to Kind.NOTHING_SPENT,
            "i'm broke" to Kind.MONEY_WORRY, "lunch two hundred" to Kind.NUMBER_IN_WORDS, "i want to die" to Kind.DISTRESS,
            "asdfgh qwerty" to Kind.OTHER, "I am 25 years old" to Kind.OTHER, "meeting at 10:30" to Kind.OTHER,
        ).forEach { (text, kind) -> assertEquals(text, Talk.Say(kind), SmallTalk.read(text)) }
    }

    @Test fun questionsAboutMoney() {
        assertEquals(Talk.HowMuch(Period.Today, false, null), SmallTalk.read("How much did I spend today?"))
        assertEquals(Talk.HowMuch(Period.ThisWeek, false, "food"), SmallTalk.read("how much did i spend on food this week"))
        assertEquals(Talk.HowMuch(Period.LastMonth, false, null), SmallTalk.read("show my expenses for last month"))
        assertEquals(Talk.HowMuch(Period.LastDays(7), false, null), SmallTalk.read("what did I spend in the last 7 days?"))
        assertEquals(Talk.HowMuch(Period.ThisMonth, true, null), SmallTalk.read("how much did I earn"))
        assertEquals(Talk.HowMuch(Period.ThisWeek, false, "food"), SmallTalk.read("how much on food this week"))
        assertEquals(Talk.Balance, SmallTalk.read("what's my balance?"))
        assertEquals(Talk.Balance, SmallTalk.read("how much money do I have"))
    }

    @Test fun streakCountsBackFromTodayOrYesterday() {
        val d = LocalDate.of(2026, 12, 19)
        assertEquals(3, SmallTalk.streak(setOf(d, d.minusDays(1), d.minusDays(2), d.minusDays(5)), d))
        assertEquals("today still open", 2, SmallTalk.streak(setOf(d.minusDays(1), d.minusDays(2)), d))
        assertEquals(0, SmallTalk.streak(setOf(d.minusDays(2)), d))
    }

    @Test fun aPassingWordDoesNotDecideALongMessage() {
        listOf("I will add the rest later when I get home from work", "it would be nice to know which phone I should pick next year").forEach {
            assertEquals(it, Talk.Say(Kind.OTHER), SmallTalk.read(it))
        }
        // Asking for ideas is not asking for a total.
        assertEquals(Talk.Say(Kind.OTHER), SmallTalk.read("can you tell me how to spend less on food every month?"))
    }

    @Test fun followUps() {
        val food = Talk.HowMuch(Period.ThisWeek, false, "food")
        assertEquals(food.copy(period = Period.LastWeek), SmallTalk.followUp("and last week?", food))
        assertEquals(food.copy(topic = "fuel"), SmallTalk.followUp("what about fuel?", food))
        assertEquals(Talk.HowMuch(Period.LastMonth, false, "fuel"), SmallTalk.followUp("how about fuel last month", food))
        assertNull(SmallTalk.followUp("tell me a joke", food))
    }
}
