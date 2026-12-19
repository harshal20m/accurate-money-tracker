package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class MoneyQuestionsTest {
    private val topics = setOf("food", "petrol", "shopping", "chai")
    private fun kind(t: String) = MoneyQuestions.read(t) { it in topics }?.kind

    @Test fun questionsAreUnderstood() {
        mapOf(
            "did I spend more than last month?" to Kind.COMPARE, "am I spending less on food than last week" to Kind.COMPARE,
            "kya maine pichle mahine se zyada kharch kiya?" to Kind.COMPARE, "compare my spending with last month" to Kind.COMPARE,
            "what was my biggest expense this month?" to Kind.BIGGEST, "sabse bada kharcha kya tha" to Kind.BIGGEST, "sabse bad kharcha kya tha" to Kind.BIGGEST,
            "where did my money go?" to Kind.MOST, "what do I spend the most on?" to Kind.MOST, "sabse zyada kharcha kaha hua" to Kind.MOST,
            "when did I last buy petrol?" to Kind.LAST_TIME, "how much do I usually spend on food?" to Kind.AVERAGE,
            "how much budget is left?" to Kind.BUDGET, "budget kitna bacha hai" to Kind.BUDGET, "am I over budget?" to Kind.BUDGET,
            "what bills are due?" to Kind.BILLS, "any upcoming subscriptions" to Kind.BILLS,
            "who owes me money?" to Kind.LOANS, "kisko udhaar diya maine" to Kind.LOANS,
            "can I afford shoes for 3000?" to Kind.AFFORD, "how can I spend less?" to Kind.ADVICE, "how can I save money on food?" to Kind.ADVICE, "where can I save money?" to Kind.ADVICE,
            "why is my spending so high?" to Kind.ADVICE, "mera kharcha itna zyada kyu hai" to Kind.ADVICE,
            "how am I doing this month?" to Kind.OVERVIEW, "analyse my spending" to Kind.OVERVIEW,
        ).forEach { (text, k) -> assertEquals(text, k, kind(text)) }
    }

    @Test fun otherMessagesAreLeftAlone() {
        listOf(
            "coffee 120", "bought shoes for 3000", "paid the biggest bill 500", "set budget 20000", "delete the last expense", "show my expenses this week",
            "how much did I spend on food this week?", "what is a loan?", "how do I make a budget?", "suggest a cheap dinner", "what is the biggest city in India?",
            "why is the sky blue?", "tell me a joke", "is tea better than coffee?", "remind me to pay bills",
        ).forEach { assertNull(it, kind(it)) }
    }

    @Test fun detailsAreRead() {
        assertEquals(BigDecimal("3000"), MoneyQuestions.read("can I afford shoes for 3,000?")!!.amount)
        assertEquals("biscuits", MoneyQuestions.read("did I spend more on biscuits than last month?")!!.on)
        assertNull(MoneyQuestions.read("did I spend more than last month?")!!.on)
        val q = MoneyQuestions.read("did I spend more than last month?")!!
        assertEquals("food", MoneyQuestions.followUp("what about food?", q)!!.on)
        assertEquals(SmallTalk.Period.ThisWeek, MoneyQuestions.followUp("and this week?", q)!!.period)
    }

    @Test fun equalNumberOfDaysIsCompared() {
        fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)
        val march = DateRange(d(3, 1), d(3, 31)); val feb = DateRange(d(2, 1), d(2, 28))
        assertEquals(DateRange(d(3, 1), d(3, 10)) to DateRange(d(2, 1), d(2, 10)), MoneyMath.sameSpan(march, feb, d(3, 10)))
        assertEquals(DateRange(d(2, 1), d(2, 28)), MoneyMath.sameSpan(march, feb, d(3, 30)).second)
        assertEquals("whole months", march, MoneyMath.sameSpan(DateRange(d(4, 1), d(4, 30)), march, d(4, 30)).second)
    }
}
