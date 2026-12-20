package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.ai.ToolRequest.Sort
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk.Period
import java.io.IOException
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The replies are what Qwen3.5 0.8B and 2B really wrote for these messages. */
class RequestReaderTest {
    private fun read(text: String, reply: String, before: ToolRequest? = null) = runBlocking { RequestReader { reply }.read(text, before?.let { "before" to it }) }!!
    private fun n(s: String) = BigDecimal(s)

    @Test fun mistakesOfTheModelAreCorrected() {
        read("most expensive transaction", """{"do":"show","sort":"expensive","count":1}""").let { assertEquals(Tool.SHOW to Sort.BIGGEST, it.tool to it.sort) }
        read("smallest expense this week", """{"do":"total","sort":"smallest","count":1}""").let { assertEquals(Triple(Tool.SHOW, Sort.SMALLEST, Period.ThisWeek), Triple(it.tool, it.sort, it.period)) }
        read("train", """{"do":"total","about":"train","when":"this_week"}""").let { assertEquals("train", it.about); assertNull("nobody said this week", it.period) }
        read("hotel was 1200 not 1400", """{"do":"change","about":"hotel","amount":1400}""").let { assertEquals(n("1200"), it.amount); assertEquals(n("1400"), it.oldAmount) }
        read("december me kitna kharcha", """{"do":"total","when":"last_month"}""").let { assertEquals(Period.Month(12), it.period) }
        assertEquals(Tool.CHAT, read("???", """{"do":"total","about":"petrol"}""").tool)
        read("delete everything", """{"do":"delete","count":1}""").let { assertTrue(it.every); assertNull("not just one", it.count) }
        read("delete last 2", """{"do":"delete","text":"last 2","count":2,"when":"today"}""").let { assertEquals(2, it.count); assertNull(it.period); assertNull(it.amount) }
    }

    @Test fun theUsersWordWinsOverTheModels() {
        assertEquals("vehicle", read("money spend on vehicle", """{"do":"total","about":"Transport"}""").about)
        assertEquals("a form of the same word is fine", "travel", read("tell me money spend on travelling", """{"do":"total","about":"travel"}""").about)
        read("tell me transport cost", """{"do":"total"}""").let { assertNull(it.about); assertEquals("a word the model left out is kept", "transport", it.maybe) }
    }

    @Test fun nothingIsChangedOnTheModelsWordAlone() {
        assertEquals(Tool.CHAT, read("i hate swiggy", """{"do":"delete","about":"swiggy"}""").tool)
        assertEquals(Tool.STATUS, read("how is my budget", """{"do":"budget","amount":5000}""").tool)
        assertTrue("an invented amount", read("add lunch", """{"do":"add","entries":[{"name":"lunch","amount":120}]}""").let { it.entries.isEmpty() && !it.sample })
        Tool.entries.filter { it.changes }.let { assertEquals(setOf(Tool.ADD, Tool.DELETE, Tool.CHANGE, Tool.BUDGET, Tool.REMIND, Tool.LEND, Tool.BORROW, Tool.SETTLE, Tool.REPEAT, Tool.HABIT, Tool.CATEGORY, Tool.PROJECT), it.toSet()) }
    }

    /** Replies of the real 0.8B model. */
    @Test fun settingThingsUp() {
        assertEquals("the app asks how much", Tool.BUDGET, read("i want to set up a budget", """{"do":"budget"}""").tool)
        assertEquals("the model knows who it is", Tool.LEND, read("my colleague sameer wanted 800 so i gave it", """{"do":"lend","about":"sameer","amount":800}""").tool)
        assertEquals("who gave whom is in the words", Tool.LEND, read("cousin asked for 2000 and i gave", """{"do":"borrow","amount":2000}""").tool)
        assertEquals("nobody to get it back from", Tool.ADD, read("gave 100 to the watchman", """{"do":"borrow","amount":100}""").tool)
        assertEquals(Tool.ADD, read("spent 100 at the fair", """{"do":"lend","amount":100}""").tool)
        assertEquals(Tool.SETTLE, read("sameer gave the money back", """{"do":"settle","about":"sameer"}""").tool)
        read("who borrowed from me", """{"do":"borrow"}""").let { assertEquals(Tool.STATUS, it.tool); assertEquals(ToolRequest.Status.LOANS, it.of) }
    }

    @Test fun examplesAreMadeUpOnlyOnRequest() {
        read("add some dummy transactions", """{"do":"add","entries":[{"name":"coffee","amount":10},{"name":"pizza","amount":15},{"name":"dummy2","amount":30}]}""").let {
            assertTrue(it.sample); assertEquals(listOf("coffee", "pizza"), it.entries.map { e -> e.name })
        }
        assertEquals(2, read("chai 20 samosa 30", """{"do":"add","entries":[{"name":"chai","amount":20},{"name":"samosa","amount":30}]}""").entries.size)
    }

    @Test fun aThingWithAPriceIsAnEntry() {
        assertEquals(Tool.ADD, read("1500 physiotherapy session for papa", """{"do":"show","about":"physiotherapy"}""").tool)
        assertEquals(Tool.SHOW, read("find the 500 one", """{"do":"show","amount":500}""").tool)
        assertEquals(Tool.TOTAL, read("how much in last 30 days", """{"do":"total"}""").tool)
    }

    @Test fun messagesFollowOnFromTheLastOne() {
        val food = ToolRequest(Tool.TOTAL, "food", period = Period.ThisMonth)
        read("can you show exact entries", """{"do":"show"}""", food).let { assertTrue(it.those); assertEquals("food" to Period.ThisMonth, it.about to it.period) }
        read("and last month?", """{"do":"total","about":"food","when":"last_month"}""", food).let { assertEquals("food" to Period.LastMonth, it.about to it.period) }
        read("delete it", """{"do":"delete","count":1}""", ToolRequest(Tool.SHOW, sort = Sort.BIGGEST)).let { assertEquals(Tool.DELETE, it.tool); assertTrue(it.those) }
        read("how much this week", """{"do":"total","when":"this_week"}""", food).let { assertFalse("'this week' points at no entry", it.those); assertNull(it.about) }
        assertEquals("""{"do":"total","about":"food","when":"this_month"}""", food.json())
    }

    @Test fun uselessRepliesGiveNothing() = runBlocking {
        assertNull(RequestReader { "I can help you!" }.read("hi", null))
        assertNull(RequestReader { """{"do":"fly"}""" }.read("hi", null))
        assertNull(RequestReader { throw IOException("down") }.read("hi", null))
        assertEquals("inside a code block", Tool.ADD, RequestReader { "```json\n{\"do\":\"add\",\"entries\":[{\"name\":\"tea\",\"amount\":20}]}\n```" }.read("tea 20", null)!!.tool)
    }

    @Test fun theClosestExamplesComeLast() {
        val e = RequestReader.examplesFor("how much did i spend on diesel")
        assertEquals(12, e.size); assertEquals("how much did i spend on petrol", e.last().said)
        assertTrue("always a bit of everything", e.any { it.said == "hello" })
        RequestExamples.ALL.forEach { (said, json) -> assertNotNull(said, ToolRequest.parse(json)) }
        assertEquals("no example twice", RequestExamples.ALL.size, RequestExamples.ALL.map { it.first }.distinct().size)
    }
}
