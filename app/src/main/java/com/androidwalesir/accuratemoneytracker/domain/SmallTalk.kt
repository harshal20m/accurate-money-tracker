package com.androidwalesir.accuratemoneytracker.domain

import java.time.LocalDate

/**
 * Understands what isn't an entry in "Tell AI": greetings, chat, and questions about the user's own money.
 * Returns null for text that holds amounts, which is then read as entries. English only, like the entry rules.
 */
object SmallTalk {

    enum class Kind { HELLO, HOW_ARE_YOU, THANKS, BYE, WHO, HELP, JOKE, BORED, PRAISE, NOTHING_SPENT, MONEY_WORRY, DISTRESS, NUMBER_IN_WORDS, OTHER }

    sealed interface Period {
        data object Today : Period
        data object Yesterday : Period
        data object ThisWeek : Period
        data object LastWeek : Period
        data object ThisMonth : Period
        data object LastMonth : Period
        data class LastDays(val days: Int) : Period
    }

    sealed interface Talk {
        data class Say(val kind: Kind) : Talk
        /** "How much did I spend on food this week?" [topic] is the word after "on". */
        data class HowMuch(val period: Period, val income: Boolean, val topic: String?) : Talk
        data object Balance : Talk
    }

    fun read(text: String): Talk? {
        val t = text.lowercase().replace('’', '\'').trim()
        // Before everything else, and never answered with cheerfulness.
        if (DISTRESS.containsMatchIn(t)) return Talk.Say(Kind.DISTRESS)
        if (BALANCE.containsMatchIn(t)) return Talk.Balance
        if (ASKS.containsMatchIn(t) && ABOUT_MONEY.containsMatchIn(t) || HOW_MUCH_ON.containsMatchIn(t)) {
            val topic = TOPIC.findAll(t).map { it.groupValues[1] }.lastOrNull { it !in NOT_TOPICS }
            return Talk.HowMuch(period(t), INCOME.containsMatchIn(t) && !SPENDING.containsMatchIn(t), topic)
        }
        if (t.replace(NOT_MONEY, " ").any(Char::isDigit)) return null
        return Talk.Say(RULES.firstOrNull { (_, r) -> r.containsMatchIn(t) }?.first ?: Kind.OTHER)
    }

    private fun period(t: String): Period = when {
        "yesterday" in t -> Period.Yesterday
        LAST_DAYS.containsMatchIn(t) -> Period.LastDays(LAST_DAYS.find(t)!!.groupValues[1].toInt().coerceIn(1, 365))
        Regex("\\b(last|previous) week\\b").containsMatchIn(t) -> Period.LastWeek
        Regex("\\b(last|previous) month\\b").containsMatchIn(t) -> Period.LastMonth
        "week" in t -> Period.ThisWeek
        "today" in t || "so far" in t && "month" !in t -> Period.Today
        else -> Period.ThisMonth
    }

    /** Days in a row with an entry, ending today, or yesterday while today is still open. */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    private val DISTRESS = Regex("\\b(kill (myself|me)|suicid\\w*|end my life|want to die|wanna die|self[- ]?harm|hurt myself|no reason to live)\\b")
    private val BALANCE = Regex("\\b((my|total|account|current|what'?s? (is )?(the|my)) balance|net worth|how much (money )?(do i have|have i got|is left))\\b")
    private val ASKS = Regex("\\b(how much|what did i|what have i|what'?s my|what is my|what was my|show( me)?|tell me|total|where did my)\\b|\\?")
    /** "how much on food", "how much this week": no verb needed. */
    private val HOW_MUCH_ON = Regex("\\bhow much (on|for|today|yesterday|this|last|in)\\b")
    private val ABOUT_MONEY = Regex("\\b(spen[dt]\\w*|expens\\w*|paid|pay|cost|earn\\w*|income|received|money go)\\b")
    private val SPENDING = Regex("\\b(spen[dt]\\w*|expens\\w*|paid|pay|cost)\\b")
    private val INCOME = Regex("\\b(earn\\w*|income|received)\\b")
    private val TOPIC = Regex("\\b(?:on|for)\\s+(?:my\\s+|the\\s+)?([a-z]{3,})")
    private val NOT_TOPICS = setOf("today", "yesterday", "this", "last", "the", "week", "month", "far", "now", "everything", "average")
    private val LAST_DAYS = Regex("\\b(?:last|past) (\\d{1,3}) days\\b")

    /** Numbers that aren't amounts: "25 years", "3rd", "7 pm", "10:30". */
    private val NOT_MONEY = Regex(
        "\\b\\d{1,2}:\\d{2}\\b|\\b24/7\\b|\\b\\d+(st|nd|rd|th)\\b|\\b\\d+\\s*(years?|yrs?|days?|weeks?|months?|hours?|hrs?|minutes?|mins?|am|pm|km|kms|kgs?|people|persons?|times|%)(?![a-z])"
    )

    private val RULES: List<Pair<Kind, Regex>> = listOf(
        Kind.NOTHING_SPENT to Regex("\\b(no (expenses?|spending|spends?)|nothing (today|spent|to (add|log))|(didn'?t|did not|haven'?t|have not) (spend|spent|buy|bought)|zero spend|no[- ]spend)\\b"),
        Kind.NUMBER_IN_WORDS to Regex("\\b(hundred|thousand|lakhs?|crores?|fifty|twenty|thirty|forty|sixty|seventy|eighty|ninety)\\b"),
        Kind.MONEY_WORRY to Regex("\\b(i'?m broke|am broke|no money|in debt|so much debt|can'?t (save|afford)|overspen\\w*|spend(ing)? too much|spent too much|bad with money|money (is )?tight|stressed|worried)\\b"),
        Kind.JOKE to Regex("\\b(joke|funny|make me laugh)\\b"),
        Kind.HOW_ARE_YOU to Regex("\\b(how are (you|u)|how r u|how'?s it going|how do you do|what'?s up|wass?up|sup)\\b"),
        Kind.HELP to Regex("\\b(help|what can (you|u) do|how (does|do) (this|you|i)( work| use| add)?|what (do|should) i (do|write|type|say))\\b"),
        Kind.WHO to Regex("\\b(who are (you|u)|what are (you|u)|your name|are (you|u) (a )?(real|human|bot|robot|ai|chatgpt))\\b"),
        Kind.THANKS to Regex("\\b(thanks?|thank (you|u)|thx|ty|dhanyavaad|shukriya)\\b"),
        Kind.BYE to Regex("\\b(bye|goodbye|good ?night|gn|see (you|ya)|later)\\b"),
        Kind.PRAISE to Regex("\\b(good (job|bot|app)|nice|great|awesome|amazing|love (you|this|it)|cool|well done|wow)\\b"),
        Kind.BORED to Regex("\\b(bored|boring|nothing to do)\\b"),
        Kind.HELLO to Regex("^\\W*(hi+|hey+|hello+|hlo+|yo|namaste|namaskar|hola|good (morning|afternoon|evening))\\b"),
    )
}
