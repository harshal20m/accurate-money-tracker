package com.androidwalesir.accuratemoneytracker.ai

import java.time.LocalDate
import com.androidwalesir.accuratemoneytracker.domain.DayEntryParser
import com.androidwalesir.accuratemoneytracker.ai.EntryThinker.Option
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The replies are what Qwen3.5 0.8B really wrote. */
class EntryThinkerTest {
    private var asked: AiRequest? = null
    private fun thinker(reply: String) = EntryThinker { asked = it; reply }
    private val options = listOf(Option(1, "Restaurants", "restaurants"), Option(2, "Bills", "bills"), Option(3, "Health", "health"), Option(4, "My cat", null), Option(5, "Other", "other_expense"))

    @Test fun everyThingIsFoundOnce() = runBlocking {
        val text = "250 geyser repair , 200pani puri aur 60 sandwich aur 200 condom"
        val items = thinker("""[{"name":"geyser repair","amount":250},{"name":"pani puri","amount":200},{"name":"sandwich","amount":60},{"name":"condom","amount":200},{"name":"condom","amount":200}]""").split(text)!!
        assertEquals("two things at 200 stay, a third is the model's invention", listOf("geyser repair", "pani puri", "sandwich", "condom"), items.map { it.name })
        assertTrue(items.none { it.income || it.yesterday })
    }

    private fun check(text: String, expected: String, vararg reply: Pair<String, Int>) {
        val rules = DayEntryParser.parse(text, LocalDate.of(2026, 12, 20), emptyList(), emptyList(), emptySet())
        val got = EntryThinker.pair(reply.map { (n, a) -> EntryThinker.Item(n, a.toBigDecimal(), yesterday = false, income = false) }, rules, text)
        assertEquals(text, expected, got.joinToString { (i, r) -> (i?.name ?: r!!.note!!.lowercase()) + " " + (i?.amount ?: r!!.amount) })
    }

    /** What the 0.8B model really answered to messages without commas. */
    @Test fun everyThingGetsTheAmountBesideIt() {
        check("250 geyser repair 200 pani Puri our 60 sandwich", "geyser repair 250, pani puri 200, sandwich 60", "geyser repair" to 200, "pani puri" to 60, "sandwich" to 250)
        check("250 geyser repair 200 pani puri aur 60 sandwich", "geyser repair 250, pani puri 200, sandwich 60", "geyser repair" to 200, "pani puri" to 250, "sandwich" to 60)
        check("100 petrol 50 parking 30 tea 20 samosa", "petrol 100, parking 50, tea 30, samosa 20", "petrol" to 100, "parking" to 50, "tea" to 20, "samosa" to 30)
        check("paid 300 for pizza 200 for coke", "pizza 300, coke 200", "pizza" to 200, "coke" to 300)
        check("200 haircut 200 shampoo 90 soap", "haircut 200, shampoo 200, soap 90", "haircut" to 200, "shampoo" to 90, "soap" to 200)
        check("120 uber 350 lunch 40 coffee 999 shoes", "uber 120, lunch 350, coffee 40, shoes 999", "uber" to 120, "lunch" to 350, "coffee" to 999)
        check("gas cylinder 1100 bijli bill 1800 wifi 700", "gas cylinder 1100, bijli bill 1800, wifi 700", "gas cylinder" to 1100, "wifi" to 700)
        check("I spent 250 on geyser 200 on pani puri and 60 on sandwich", "geyser 250, pani puri 200, sandwich 60", "geyser" to 200, "pani puri" to 250, "sandwich" to 60)
        check("rent 12000 maid 1500 petrol 800 tea 30", "rent 12000, maid 1500, petrol 800, tea 30", "maid" to 12000, "petrol" to 800, "tea" to 30)
    }

    @Test fun rightAnswersStayAsTheyAre() {
        check("milk 60 bread 40 eggs 80", "milk 60, bread 40, eggs 80", "milk" to 60, "bread" to 40, "eggs" to 80)
        check("2 coffee 240 3 samosa 60", "coffee 240, samosa 60", "coffee" to 240, "samosa" to 60)
        check("chai 20, chai 30", "chai 20, chai 30", "chai" to 30, "chai" to 20)
        check("bought 12 eggs 100", "eggs 100", "eggs" to 100)
        check("bought 2 shirts 900", "shirts 900", "shirts" to 900)
        check("had tea with friends for 80", "tea 80", "tea" to 80)
    }

    @Test fun inventedPartsAreDropped() = runBlocking {
        val items = thinker("""```json
[{"name":"tea","amount":20,"when":"yesterday","type":"income"},{"name":"pizza","amount":99}]
```""").split("chai 20")!!
        assertEquals(1, items.size); assertNull("not the user's word", items[0].name); assertFalse(items[0].yesterday || items[0].income)
        assertNull(thinker("I don't know").split("chai 20"))
        assertNull(EntryThinker { throw IOException("down") }.split("chai 20"))
    }

    @Test fun oneThingIsThoughtAboutAtATime() = runBlocking {
        assertEquals("Restaurants", thinker("a street snack -> Restaurants").category("pani puri", options)?.name)
        assertEquals("pani puri", asked!!.prompt)
        assertTrue("the user's own categories too", "My cat" in asked!!.system)
        assertTrue("examples only with categories that exist", asked!!.history.none { "Clothing" in it.reply })
        assertNull("not sure: the user is asked", thinker("a lighter -> Other").category("lighter", options))
        assertNull(thinker("something -> Grooming").category("haircut", options))
    }
}
