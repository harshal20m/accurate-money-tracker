package com.androidwalesir.accuratemoneytracker.ai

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
