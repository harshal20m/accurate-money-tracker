package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Answer
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Command
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class AssistantTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val cats = listOf("Food & drink", "Groceries")

    private fun answer(text: String, json: String) = AiTasks.assistant(text, emptyList(), today, cats).parse(AiJson.extract(json)!!)

    @Test fun talksFreely() {
        assertEquals(Answer.Say("A leap year has 366 days."), answer("how long is a leap year", """{"action":"chat","reply":"A leap year has 366 days."}"""))
        // The action may be missing when a small model only answers.
        assertEquals(Answer.Say("Sure, pasta is quick!"), answer("what to cook", """{"reply":"Sure, pasta is quick!"}"""))
    }

    @Test fun neverShowsInventedFiguresOrFalseClaims() {
        fun say(reply: String) = answer("hello", """{"action":"chat","reply":"$reply"}""")
        assertNull(say("You spent 450 this week."))
        assertNull(say("Your balance is ₹9,000."))
        assertNull(say("Done, I've deleted it!"))
        assertNull(say("Your coffee has been added."))
        assertNull(say("See https://example.com"))
        // Amounts the user mentioned are fine.
        assertEquals(Answer.Say("₹500 split by two is easy!"), answer("split 500 between two", """{"action":"chat","reply":"₹500 split by two is easy!"}"""))
    }

    @Test fun commandsInAnyLanguage() {
        assertEquals(Answer.Do(Command.Delete(Which())), answer("pichla kharcha hata do", """{"action":"delete","which":"last"}"""))
        assertEquals(
            Answer.Do(Command.Change(Which(listOf("chai")), amount = BigDecimal("30"))),
            answer("chai ko 30 kar do", """{"action":"change","which":"chai","amount":"30"}"""),
        )
        // An amount that isn't in the message is thrown away.
        assertNull(answer("chai ko theek karo", """{"action":"change","which":"chai","amount":"30"}"""))
        assertEquals(
            Answer.Total(SmallTalk.Talk.HowMuch(SmallTalk.Period.LastWeek, false, "Groceries")),
            answer("pichle hafte kirana?", """{"action":"total","period":"last_week","category":"Groceries"}"""),
        )
        assertEquals(Answer.Do(Command.Reminder(true, 1260)), answer("roz 9 baje yaad dilana", """{"action":"remind_on","time":"21:00"}"""))
    }

    @Test fun conversationIsPassedOn() {
        val task = AiTasks.assistant("why?", listOf(AiTasks.Exchange("I like tea", "Tea is lovely.")), today, cats)
        assertTrue("User: I like tea\nYou: Tea is lovely." in task.request.prompt)
        assertTrue(task.request.creative)
        assertFalse(AiTasks.dayEntries("tea 20", today, cats, listOf("Cash")).request.creative)
    }

    @Test fun plainWordsFromASmallModelStillCount() = runBlocking {
        val provider = object : AiProvider {
            override val id = AiProviderId.LOCAL
            override val onDevice = true
            override suspend fun isReady() = true
            override suspend fun complete(request: AiRequest) = "<think>hm</think>I'm well, thanks for asking!"
        }
        assertEquals(Answer.Say("I'm well, thanks for asking!"), AiEngine(listOf(provider)).run(AiTasks.assistant("how are you", emptyList(), today, cats))!!.value)
    }

    @Test fun figuresAreOnlyStatedWhenTheUserSharesThem() {
        val closed = AiTasks.assistant("am I doing ok?", emptyList(), today, cats)
        assertTrue("You can't see their figures" in closed.request.prompt)
        val open = AiTasks.assistant("am I doing ok?", emptyList(), today, cats, listOf("Budget: 5000 INR, 2150 INR left, 13 days to go."))
        assertTrue("2150 INR left" in open.request.prompt && "You can't see" !in open.request.prompt)
        fun said(t: AiTask<Answer>, reply: String) = t.parse(AiJson.extract("""{"action":"chat","reply":"$reply"}""")!!)
        assertEquals(Answer.Say("You have ₹2,150 left."), said(open, "You have ₹2,150 left."))
        assertNull("an invented figure", said(open, "You have ₹3,400 left."))
        assertNull("it couldn't know", said(closed, "You have ₹2,150 left."))
    }
}
