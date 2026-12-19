package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Answer
import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Exchange
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Command
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.time.LocalDate

class SmallChatTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val asked = mutableListOf<AiRequest>()

    /** A model that gives [replies] one after the other. */
    private fun answer(text: String, history: List<Exchange> = emptyList(), vararg replies: String) = runBlocking {
        asked.clear()
        val left = replies.toMutableList()
        SmallChat { asked += it; if (left.isEmpty()) throw IOException("down") else left.removeAt(0) }.answer(text, history, today) { it in setOf("chai", "food", "petrol") }
    }

    @Test fun talkGetsTheEarlierTurnsAndNoInstructionsAroundTheMessage() {
        val before = listOf(Exchange("my name is Harshal ", " Nice to meet you, Harshal! "))
        assertEquals(Answer.Say("Your name is Harshal."), answer("what is my name?", before, "Your name is Harshal."))
        val r = asked.single()
        assertEquals("what is my name?", r.prompt)
        assertEquals("trimmed: the runtime refuses loose ends", listOf(Exchange("my name is Harshal", "Nice to meet you, Harshal!")), r.history)
        assertTrue(r.conversation && r.creative)
    }

    @Test fun commandsInHinglishAreClassifiedAndFilledInByRules() {
        assertEquals(Answer.Do(Command.Delete(Which())), answer("pichla kharcha hata do", replies = arrayOf("DELETE")))
        // The model said DELETE, but there is a new amount and no word for deleting.
        assertEquals(Answer.Do(Command.Change(Which(listOf("chai")), amount = BigDecimal("30"))), answer("chai ko 30 kar do", replies = arrayOf("DELETE")))
        assertEquals(Answer.Total(SmallTalk.Talk.HowMuch(SmallTalk.Period.LastWeek, false, "food")), answer("pichle hafte food par kitna kharcha hua", replies = arrayOf("TOTAL")))
        assertEquals(Answer.Do(Command.SetBudget(BigDecimal("20000"), null)), answer("mahine ka budget 20,000 rakho", replies = arrayOf("BUDGET")))
    }

    @Test fun aWrongClassificationBecomesTalk() {
        // No amount, so it can't be a budget.
        assertEquals(Answer.Say("Drive slower."), answer("how to spend less on petrol", emptyList(), "BUDGET", "Drive slower."))
        assertEquals(Answer.Say("Fine!"), answer("kitna accha din hai", emptyList(), "CHAT", "Fine!"))
        // Plain talk is never classified at all.
        answer("why is the sky blue", emptyList(), "Sunlight scatters.")
        assertEquals(1, asked.size)
    }

    @Test fun loopsAndRepeatsAreAskedAgain() {
        val loop = "aam se ".repeat(40)
        assertEquals(Answer.Say("Cook at home."), answer("tips?", emptyList(), loop, "Cook at home."))
        assertTrue(asked[1].noRepeat)
        val joke = Exchange("tell me a joke", "Why did the hen cross the road?")
        assertEquals(Answer.Say("Knock knock."), answer("another one", listOf(joke), joke.reply, "Knock knock."))
        assertNull("nothing good: the app says so", answer("tips?", emptyList(), loop, loop))
    }

    @Test fun aFailingHistoryIsLeftOut() = runBlocking {
        val chat = SmallChat { if (it.history.isNotEmpty()) throw IOException("rendered string is shorter") else "Hello!" }
        assertEquals(Answer.Say("Hello!"), chat.answer("hi", listOf(Exchange("a", "b")), today) { false })
    }

    @Test fun repliesAreTidied() {
        assertEquals("Try Dal Tadka.", SmallChat.tidy("<think>\n\n</think>\n\n**Try** Dal Tadka."))
        val long = "First sentence is here and it is fine. ".repeat(9) + "And this one was cut in the mid"
        assertTrue(SmallChat.tidy(long)!!.endsWith("fine."))
        assertFalse(SmallChat.loops("You can cook rice, then add the vegetables, then add salt and serve it hot."))
    }

    @Test fun answersFromFactsAreShownOnlyWhenTheyAgree() = runBlocking {
        val facts = listOf("Budget: 5000 INR, 2150 INR left for 13 days.")
        suspend fun said(reply: String, ok: Boolean) = SmallChat { asked += it; reply }.fromFacts("how much is left?", facts) { ok }
        assertEquals("You have 2150 INR left.", said("You have 2150 INR left.", true))
        assertTrue(facts.single() in asked.last().system && !asked.last().creative)
        assertNull(said("You have 2150 INR left.", false))
        assertNull("the model failed: the app answers itself", SmallChat { throw IOException("down") }.fromFacts("how much is left?", facts) { true })
    }
}
