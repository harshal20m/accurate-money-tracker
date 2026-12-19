package com.androidwalesir.accuratemoneytracker.domain

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Things the user can tell the app to do in "Tell AI" ("delete the last expense", "change coffee to 150",
 * "set my budget to 20000"). Only reads the words: whoever runs a command asks the user before changing data.
 * English only; an AI assistant produces the same commands from other wordings and languages.
 */
object ChatCommands {

    /** Which entry is meant. With no detail at all it is the one added last. */
    data class Which(
        val words: List<String> = emptyList(),
        val amount: BigDecimal? = null,
        val date: LocalDate? = null,
        /** null = expense or income. */
        val income: Boolean? = null,
    )

    sealed interface Command {
        data class Delete(val which: Which) : Command
        /** Exactly one of the new values is set; [category] is a word the runner looks up. */
        data class Change(val which: Which, val amount: BigDecimal? = null, val date: LocalDate? = null, val category: String? = null) : Command
        data class Show(val period: SmallTalk.Period?, val topic: String?, val income: Boolean?, val count: Int) : Command
        data class SetBudget(val amount: BigDecimal, val topic: String?) : Command
        /** [minuteOfDay] null = keep the time that is set. */
        data class Reminder(val on: Boolean, val minuteOfDay: Int?) : Command
        data object Undo : Command
        /** Clearly a command, but for something this screen doesn't do ("delete everything", "change the theme"). */
        data object NotHere : Command
    }

    fun read(text: String, today: LocalDate): Command? {
        val t = text.lowercase().replace('’', '\'').trim().trimEnd('.', '!', '?').replace(POLITE, "").trim()
        if (UNDO.matches(t)) return Command.Undo
        reminder(t)?.let { return it }
        budget(t)?.let { return it }
        DELETE.matchEntire(t)?.let { m ->
            val rest = m.groupValues[1].trim()
            return if (TOO_MUCH.containsMatchIn(rest)) Command.NotHere else Command.Delete(which(rest, today))
        }
        IT_WAS.matchEntire(t)?.let { m -> return Command.Change(Which(), amount = number(m.groupValues[1])) }
        change(t, today)?.let { return it }
        return show(t)
    }

    private fun change(t: String, today: LocalDate): Command? {
        val m = CHANGE.matchEntire(t) ?: MAKE.matchEntire(t) ?: return null
        val (target, value) = m.destructured
        if (NOT_AN_ENTRY.containsMatchIn(target)) return Command.NotHere
        // "change coffee from 120 to 150": 120 says which one.
        val which = which(target.replace(Regex("\\bfrom\\b"), " "), today)
        number(value)?.let { return Command.Change(which, amount = it) }
        day(value.trim(), today)?.let { return Command.Change(which, date = it) }
        val word = words(value).firstOrNull() ?: return null
        return Command.Change(which, category = word)
    }

    private fun show(t: String): Command? {
        val m = SHOW.matchEntire(t) ?: return null
        val rest = m.groupValues[1]
        if (!ENTRIES.containsMatchIn(rest)) return null
        val count = Regex("\\b(?:last|latest|recent)\\s+(\\d{1,2})\\b(?!\\s+(?:day|week|month))").find(rest)?.groupValues?.get(1)?.toInt()?.coerceIn(1, MAX_SHOWN)
        val income = when {
            Regex("\\b(income|earnings?|received)\\b").containsMatchIn(rest) -> true
            Regex("\\b(expenses?|spending|spent|purchases|payments)\\b").containsMatchIn(rest) -> false
            else -> null
        }
        val topic = words(rest.replace(PERIOD_WORDS, " ")).firstOrNull()
        return Command.Show(SmallTalk.periodOrNull(rest), topic, income, count ?: MAX_SHOWN)
    }

    private fun budget(t: String): Command? {
        if (!Regex("\\bbudget\\b").containsMatchIn(t)) return null
        if (!Regex("^(set|make|change|keep|create|add|update|increase|decrease|raise|lower|my|monthly|budget)\\b").containsMatchIn(t)) return null
        val amount = number(t) ?: return null
        val topic = words(t.replace(Regex("\\b(budget|set|make|change|keep|create|add|update|increase|decrease|raise|lower|monthly|month|per|every|each|new|overall|total)\\b"), " ")).firstOrNull()
        return if (Regex("\\b(week|weekly|daily|day|year|yearly)\\b").containsMatchIn(t)) Command.NotHere else Command.SetBudget(amount, topic)
    }

    private fun reminder(t: String): Command? {
        if (!Regex("\\bremind(er|ers|ing)?\\b").containsMatchIn(t)) return null
        if (Regex("\\b(stop|turn off|switch off|disable|cancel|remove|delete|don'?t|no more)\\b").containsMatchIn(t)) return Command.Reminder(false, null)
        val minute = time(t)
        val daily = Regex("\\b(daily|every ?day|every (night|evening|morning)|each day|expenses?|spending|log|turn on|switch on|enable|set)\\b").containsMatchIn(t)
        // "remind me to call mom at 5" isn't ours.
        return if (daily || Regex("^remind me at [\\d: apm.]+$").matches(t)) Command.Reminder(true, minute) else null
    }

    /** "9 pm", "21:30", "9 in the morning". A bare "9" is taken as evening, when people add up their day. */
    internal fun time(t: String): Int? {
        val m = Regex("\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m|p\\.m)?(?![\\d%])").find(t) ?: return null
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (h > 23 || min > 59) return null
        val half = m.groupValues[3].replace(".", "")
        if (h <= 12) {
            val am = half == "am" || half.isEmpty() && "morning" in t
            h = h % 12 + if (am) 0 else 12
        }
        return h * 60 + min
    }

    private fun which(target: String, today: LocalDate): Which {
        val date = target.split(Regex("\\s+")).firstNotNullOfOrNull { day(it, today) }
        val income = when {
            Regex("\\b(income|salary|refund|received)\\b").containsMatchIn(target) -> true
            Regex("\\b(expenses?|spending|purchase)\\b").containsMatchIn(target) -> false
            else -> null
        }
        return Which(words(target), number(target), date, income)
    }

    private fun day(word: String, today: LocalDate): LocalDate? = when (word) {
        "today", "today's" -> today
        "yesterday", "yesterday's" -> today.minusDays(1)
        else -> null
    }

    private fun number(s: String): BigDecimal? =
        Regex("(?<![\\w.,])(?:rs\\.?\\s?|inr\\s?|₹\\s?|\\$\\s?|€\\s?|£\\s?)?(\\d[\\d,]*(?:\\.\\d{1,3})?)(k)?(?![\\w%:])").find(s)?.let { m ->
            val n = m.groupValues[1].replace(",", "").toBigDecimalOrNull() ?: return null
            (if (m.groupValues[2].isEmpty()) n else n.multiply(BigDecimal(1000))).takeIf { it.signum() > 0 }
        }

    /** The words that describe an entry, without grammar and command words. */
    private fun words(s: String): List<String> =
        s.split(Regex("[^\\p{L}]+")).filter { it.length >= 3 && it !in NOISE }

    const val MAX_SHOWN = 10

    private val POLITE = Regex("^((please|pls|plz|hey|hi|ok|okay|now|so|and|can you|could you|would you|will you|i want to|i want you to|i need to|i need you to|just)[, ]+)+|[, ]+(please|pls|plz|for me|now)$")
    private val UNDO = Regex("undo( (it|that|this|last|the last one))?|bring it back|restore( it| that)?|put it back")
    private val DELETE = Regex("(?:delete|remove|erase)\\b(.*)")
    private val TOO_MUCH = Regex("\\b(all|everything|accounts?|categor(y|ies)|budgets?|apps?|data|projects?|habits?|loans?)\\b")
    private val IT_WAS = Regex("(?:no,? )?(?:it|that) (?:was|is|should be) (?:rs\\.? ?|₹ ?|\\$ ?)?(\\d[\\d,.]*)(?:,? not .*)?")
    private val CHANGE = Regex("(?:change|edit|update|correct|fix|move|set)\\s+(.+)\\s+(?:to|as|into)\\s+(.+)")
    private val MAKE = Regex("make\\s+(it|that|(?:the |my )?last(?: \\w+)?)\\s+(.+)")
    private val NOT_AN_ENTRY = Regex("\\b(theme|language|currency|password|icon|region|settings?|animations?|lock|alarm|time)\\b")
    private val SHOW = Regex("(?:show|list|see|view|display|open|give me|what are|what were|find)(?: me)?\\s+(.+)")
    private val ENTRIES = Regex("\\b(expenses?|entr(y|ies)|transactions?|spending|payments|purchases|income|earnings)\\b")
    private val PERIOD_WORDS = Regex("\\b(today'?s?|yesterday'?s?|this|last|past|previous|week'?s?|month'?s?|days?)\\b")
    private val NOISE = setOf(
        "the", "last", "latest", "recent", "previous", "that", "this", "one", "entry", "entries", "expense", "expenses", "income", "transaction",
        "transactions", "spending", "payment", "payments", "purchase", "purchases", "earnings", "from", "for", "with", "and", "not", "was", "added",
        "today", "yesterday", "amount", "category", "date", "price", "cost", "please", "all", "mine", "what", "which", "made", "did", "just", "rupees", "inr",
        "received", "spent", "have", "are", "were", "his", "her", "our", "my",
    )
}
