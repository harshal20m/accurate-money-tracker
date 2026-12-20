package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Answer
import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Exchange
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Command
import com.androidwalesir.accuratemoneytracker.domain.ChatCommands.Which
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject

/**
 * Conversation with the downloaded model (Qwen3.5 0.8B). Measured with the real model: one long prompt with
 * rules, categories and a JSON shape makes it lose the thread, while the same model follows a chat well when it
 * gets a short instruction and the earlier turns as real turns. So this does two small things instead:
 * a one-word classification, only for messages that could be a command in other words or another language, and
 * plain talk. Amounts, dates and categories are always read by rules, never taken from the model.
 */
class SmallChat(private val complete: suspend (AiRequest) -> String) {

    enum class Intent { DELETE, CHANGE, TOTAL, SHOW, BUDGET, UNDO }

    /** [isCategory] says whether a word names a category. Null = no good answer. */
    suspend fun answer(text: String, history: List<Exchange>, today: LocalDate, isCategory: (String) -> Boolean): Answer? {
        if (MAYBE_COMMAND.containsMatchIn(text)) intent(text)?.let { command(it, text, today, isCategory) }?.let { return it }
        return reply(text, history)?.let(Answer::Say)
    }

    /**
     * The user's question answered from [facts], the few things the app looked up for it. Few on purpose: with the whole
     * month's data even the 2B model mixes things up, and talks about money when asked about cricket.
     * [agrees] compares the answer with the facts; null when there is no answer that does.
     */
    suspend fun fromFacts(text: String, facts: List<String>, agrees: (String) -> Boolean): String? {
        val system = FACTS_SYSTEM.replace("{facts}", facts.joinToString("\n") { "- $it" })
        val said = tidy(ask(AiRequest(system, text.take(300).trim(), NO_SCHEMA, 100, conversation = true)) ?: return null) ?: return null
        return said.takeIf { !loops(it) && agrees(it) }?.let { AiTasks.chatText(it, text + " " + facts.joinToString(" ")) }
    }

    private suspend fun intent(text: String): Intent? {
        val raw = ask(AiRequest(INTENT_SYSTEM, text.take(200), NO_SCHEMA, 8, conversation = true, history = EXAMPLES)) ?: return null
        val word = raw.trim().uppercase().takeWhile { it in 'A'..'Z' }
        return Intent.entries.firstOrNull { it.name == word }
    }

    /** Plain talk, with the earlier turns. */
    suspend fun reply(text: String, history: List<Exchange>, country: String? = null): String? {
        // Trimmed on purpose: the runtime refuses some histories with loose ends.
        val before = history.takeLast(TURNS).map { Exchange(it.said.take(300).trim(), it.reply.take(400).trim()) }.filter { it.said.isNotEmpty() && it.reply.isNotEmpty() }
        val known = text + " " + before.joinToString(" ") { it.said + " " + it.reply }
        val request = AiRequest(SYSTEM + country?.let { " The user lives in $it." }.orEmpty(), text.take(600).trim(), NO_SCHEMA, 160, creative = true, conversation = true, history = before)
        for (r in listOf(request, request.copy(noRepeat = true))) {
            val said = tidy(ask(r) ?: continue) ?: continue
            if (loops(said) || before.any { it.reply.equals(said, ignoreCase = true) }) continue
            AiTasks.chatText(said, known)?.let { return it }
        }
        return null
    }

    private suspend fun ask(r: AiRequest): String? = try {
        withTimeoutOrNull(TIMEOUT_MS) { complete(r) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Rather an answer without the earlier turns than none.
        if (r.history.isEmpty() || r.maxTokens < 20) null else runCatching { withTimeoutOrNull(TIMEOUT_MS) { complete(r.copy(history = emptyList())) } }.getOrElse { if (it is CancellationException) throw it; null }
    }

    companion object {
        private const val TURNS = 6
        private const val TIMEOUT_MS = 60_000L
        private val NO_SCHEMA = JsonObject(emptyMap())

        private const val SYSTEM = "You are Penny, the friendly money assistant inside an expense tracker app on the user's phone. You help them note and understand their spending; the app itself asks before it changes anything. " +
            "Chat about anything. Stay kind when they are rude, and ask what they mean when a message makes no sense. Answer their last message directly and " +
            "concretely in one to three short sentences, without lists. Use what they told you earlier in the chat."

        private const val FACTS_SYSTEM = "You are the friendly assistant in an expense tracker app. These facts were just looked up in the user's entries and are exact:\n{facts}\n\n" +
            "Answer the user's question from these facts in one to three short sentences, in the user's language. Start with the direct answer. Copy amounts exactly and don't calculate new ones."

        private const val INTENT_SYSTEM = "Classify the user's message for an expense tracker app. Answer with one word only:\n" +
            "DELETE - remove an entry\nCHANGE - correct an entry\nTOTAL - ask how much was spent or earned\nSHOW - list entries\n" +
            "BUDGET - set a budget\nUNDO - take back\nCHAT - anything else"
        private val EXAMPLES = listOf(Exchange("last wala hata do", "DELETE"), Exchange("kitna kharcha hua aaj", "TOTAL"), Exchange("good morning", "CHAT"))

        /** Words that hint at the user's entries, in English and Hinglish. Everything else is simply talk. */
        private val MAYBE_COMMAND = Regex(
            "(?i)\\b(kharch\\w*|kharid\\w*|pais[ae]|hata\\w*|mita\\w*|nikal\\w*|badal\\w*|galat|wapas|dikha\\w*|kitn[aei]|budget|kar ?do|karo|rakho|" +
                "delete|remove|erase|change|correct|wrong|actually|undo|expenses?|entry|entries|transactions?|spent|spend|cost|paid|show|list)\\b"
        )
        private val DELETE_WORD = Regex("(?i)\\b(hata\\w*|mita\\w*|nikal\\w*|delete|remove|erase)\\b")
        private val YESTERDAY = Regex("(?i)\\b(kal|yesterday)\\b")

        /** The command behind an [intent], with everything that matters read from the text. Null when it doesn't add up. */
        internal fun command(intent: Intent, text: String, today: LocalDate, isCategory: (String) -> Boolean): Answer? {
            val words = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 3 && isCategory(it) }
            val amount = Regex("\\d[\\d,]*(?:\\.\\d{1,3})?").findAll(text).lastOrNull()?.value?.replace(",", "")?.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
            val date = if (YESTERDAY.containsMatchIn(text)) today.minusDays(1) else null
            val period = SmallTalk.periodOrNull(text.lowercase())
            return when (intent) {
                // "chai ko 30 kar do": a new amount and no word for deleting.
                Intent.DELETE, Intent.CHANGE ->
                    if (DELETE_WORD.containsMatchIn(text)) Answer.Do(Command.Delete(Which(words, amount, date)))
                    else if (amount != null) Answer.Do(Command.Change(Which(words), amount = amount)) else null
                Intent.TOTAL -> Answer.Total(SmallTalk.Talk.HowMuch(period ?: SmallTalk.Period.ThisMonth, false, words.firstOrNull()))
                Intent.SHOW -> Answer.Do(Command.Show(period, words.firstOrNull(), null, 10))
                Intent.BUDGET -> amount?.let { Answer.Do(Command.SetBudget(it, words.firstOrNull())) }
                Intent.UNDO -> Answer.Do(Command.Undo)
            }
        }

        /** Without markdown and thinking blocks, and cut at the last full sentence when the model ran out of room. */
        internal fun tidy(raw: String): String? {
            val t = raw.replace(Regex("(?s)<think>.*?(</think>|$)"), "").replace(Regex("[*_`#]+"), "").replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{2,}"), "\n").trim()
            if (t.isEmpty()) return null
            if (t.length < 300 || t.last() in ".!?।…)" || !t.last().isLetterOrDigit() && t.last() !in ",;:-") return t
            val end = t.indexOfLast { it in ".!?।" }
            return if (end > 40) t.substring(0, end + 1) else t
        }

        /** "aam se aam se aam se": the same three words again and again. */
        internal fun loops(text: String): Boolean {
            val w = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
            return w.size >= 12 && w.windowed(3).groupingBy { it }.eachCount().values.max() >= 4
        }
    }
}
