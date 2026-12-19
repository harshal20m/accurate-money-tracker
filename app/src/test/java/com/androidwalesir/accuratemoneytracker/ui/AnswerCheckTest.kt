package com.androidwalesir.accuratemoneytracker.ui

import com.androidwalesir.accuratemoneytracker.ai.LocalModel
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.About
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.AnswerCheck
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.Fact
import com.androidwalesir.accuratemoneytracker.ui.feature.smartadd.forAi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The replies are what Qwen3.5 0.8B and 2B really wrote about these facts. */
class AnswerCheckTest {
    private val inr = CurrencyCode("INR")
    private fun rs(n: Long) = Money(n * 100, inr)
    private fun row(name: String, amount: Long, day: Int) = TransactionRow(
        TransactionEntity(
            type = TransactionType.EXPENSE, amountMinor = amount * 100, currency = "INR", accountId = 1, baseAmountMinor = amount * 100, merchant = name,
            dateTime = 0, zoneId = "UTC", localDate = day, createdAt = 0, updatedAt = 0,
        ), null, null, null, null, "Cash", null, null,
    )

    private val more = listOf(Fact.Compare(null, rs(18450), rs(15200), false), Fact.Grew(About("Shopping"), rs(4100)))
    private val lessFood = listOf(Fact.Compare(About("Food"), rs(5320), rs(6100), false))
    private val budget = listOf(Fact.BudgetLeft(null, rs(20000), rs(1550), 12))
    private val afford = listOf(Fact.Afford(rs(3000), rs(-1450), true)) + budget
    private val biggest = listOf(Fact.Biggest(listOf(row("Rent", 12000, 20261201), row("Amazon", 2999, 20261205), row("Petrol", 1500, 20261212)), null, SmallTalk.Period.ThisMonth))

    private fun good(q: String, f: List<Fact>, reply: String) = assertTrue(reply, AnswerCheck.agrees(reply, q, f))
    private fun bad(q: String, f: List<Fact>, reply: String) = assertFalse(reply, AnswerCheck.agrees(reply, q, f))

    @Test fun rightAnswersPass() {
        good("did I spend more than last month?", more, "Yes, you spent 3250 INR more this month than last month. Shopping specifically grew by 4100 INR, which is the largest increase among all categories.")
        good("am I spending less on food?", lessFood, "Yes, you are spending 780 INR less on food this month compared to last month.")
        good("what was my biggest expense?", biggest, "Your biggest expense was Rent, which cost 12,000 INR on December 1st.")
        good("can I afford shoes for 3000?", afford, "No, you cannot afford shoes for 3000 INR because spending that amount would leave you 1450 INR over your budget.")
        good("kya maine pichle mahine se zyada kharch kiya?", more, "Ha, aapne pichle mahine se zyada kharch kiya kyunki aapne 18450 INR kiya jabki pichle mahine aapne 15200 INR kiya.")
        good("should I worry about my budget?", budget, "Yes, 92% of your budget is used, leaving you only 1,550 INR for the next 12 days.")
        good("can I afford a book for 500?", listOf(Fact.Afford(rs(500), rs(1050), true)) + budget, "Yes, you can afford a book for 500 INR, as there is 1050 INR left after it.")
        good("where can I save money?", more, "You could spend less on shopping, which grew by 4100 INR.")
    }

    @Test fun wrongAnswersAreCaught() {
        bad("am I spending less on food?", lessFood, "No, you are spending more on food this month (6100 INR) compared to last month (5320 INR).")
        bad("has my eating out gone up lately?", lessFood, "Yes, your food spending has gone up by 780 INR recently. This month you spent 5320 INR on food, compared to 6100 INR last month.")
        bad("am I spending less on food?", lessFood, "Yes, you are spending less on food this month. You spent 5,320 INR this month, which is 7,800 INR less than the 6,100 INR you spent last month.")
        bad("did I spend more than last month?", more, "Yes, you spent 18450 INR this month, which is 15200 INR more than your previous month.")
        bad("did I spend more than last month?", more, "No, because the difference is only 3250 INR.")
        bad("what was my biggest expense?", biggest, "Your biggest expense this month was the Amazon headphones, costing 2999 INR.")
        bad("what was my biggest expense?", biggest, "My biggest expense this month was Rent, which cost 12,000 INR.")
        bad("is this ok right now?", afford, "That sounds like a great idea! You have 1550 INR left for 12 days.")
        bad("can I afford a phone?", listOf(Fact.Afford(rs(20000), rs(-18450), true)) + budget, "No, a new phone for 20,000 INR is not okay because you only have 18,450 INR left in your budget, which is 1,550 INR too much.")
        bad("has my eating out gone up lately?", lessFood, "Yes, your eating out spending has increased by 780 INR this month compared to last month.")
        bad("did I spend more than last month?", more, "Yes, you spent more than last month by 13150 INR (3250 INR more than 18450 INR).")
        bad("should I worry about my budget?", budget, "You are currently 75% through your monthly budget, with only 1550 INR left for the remaining 12 days. While you have a comfortable cushion, monitor your spending.")
        bad("should I worry about my budget?", budget, "No, you should not worry, as you have spent 18,450 INR.")
        bad("mera budget kitna bacha hai?", budget, "Aapka budget 12 INR bacha hai, jo 12 dinon ke liye zaroori hai.")
        bad("mera budget kitna bacha hai?", budget, "Mera monthly budget 20,000 INR hai, lekin aapke paas 15,500 INR hai.")
    }

    @Test fun modelsAreToldWhatTheBudgetMeans() {
        assertEquals("Budget: 20000 INR, 1550 INR left for 12 days. 92% is used, so it is nearly used up.", budget.single().forAi())
        assertTrue("Rent 12000 INR on 1 December" in biggest.single().forAi())
    }

    @Test fun strongPhonesAreOfferedTheAccurateModel() {
        val gb = 1_000_000_000L
        assertEquals(LocalModel.ACCURATE, LocalModel.recommended(11_500 * gb / 1000))
        assertEquals("8 GB: possible, but not suggested", LocalModel.BETTER, LocalModel.recommended(7_600 * gb / 1000))
        assertEquals(listOf(LocalModel.ACCURATE, LocalModel.BETTER), LocalModel.offered(6 * gb))
        assertTrue(LocalModel.LIGHT in LocalModel.offered(3 * gb))
        assertTrue("still listed, so it can be deleted", LocalModel.LIGHT in LocalModel.offered(12 * gb) { it == LocalModel.LIGHT })
    }
}
