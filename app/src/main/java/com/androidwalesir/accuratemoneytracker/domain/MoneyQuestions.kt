package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.core.time.Periods
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Questions about the user's own data that need more than one total: "did I spend more than last month?",
 * "what was my biggest expense?", "can I afford 3000?". English and Hinglish. The app looks the answer up itself:
 * measured with the real 0.8B model, it copies figures correctly but draws wrong conclusions from them.
 */
object MoneyQuestions {
    enum class Kind { COMPARE, BIGGEST, MOST, AVERAGE, LAST_TIME, BUDGET, BILLS, LOANS, AFFORD, ADVICE, OVERVIEW }

    /** [words]: what's left of the question and may name a category, a shop or something in the notes; [on] surely does ("on biscuits"). [shops]: by shop, not by category. [many]: several, "my biggest expenses". */
    data class Question(val kind: Kind, val period: SmallTalk.Period?, val words: List<String>, val amount: BigDecimal? = null, val on: String? = null, val shops: Boolean = false, val many: Boolean = false)

    /** [isTopic] says whether a word names a category, so "more on food than last month" counts as a money question. */
    fun read(text: String, isTopic: (String) -> Boolean = { false }): Question? {
        val t = text.lowercase().replace('’', '\'').trim()
        if (COMMAND.containsMatchIn(t) || !ASKS.containsMatchIn(t)) return null
        val all = t.split(Regex("[^\\p{L}]+")).filter { it.length >= 3 }
        val words = all.filter { it !in STOP }
        val money = MONEY.containsMatchIn(t)
        val about = money || all.any(isTopic)
        val kind = when {
            AFFORD.containsMatchIn(t) -> Kind.AFFORD
            LOANS.containsMatchIn(t) && MINE.containsMatchIn(t) -> Kind.LOANS
            BILLS.containsMatchIn(t) && WHEN_DUE.containsMatchIn(t) -> Kind.BILLS
            "budget" in t && BUDGET_STATE.containsMatchIn(t) && !MAKE_BUDGET.containsMatchIn(t) -> Kind.BUDGET
            about && (COMPARE.containsMatchIn(t) && BEFORE.containsMatchIn(t) || TREND.containsMatchIn(t)) -> Kind.COMPARE
            money && BIGGEST.containsMatchIn(t) || COSTLY_THINGS.containsMatchIn(t) -> Kind.BIGGEST
            WHERE_GOES.containsMatchIn(t) || money && MOST.containsMatchIn(t) -> Kind.MOST
            about && LAST_TIME.containsMatchIn(t) -> Kind.LAST_TIME
            about && AVERAGE.containsMatchIn(t) -> Kind.AVERAGE
            ADVICE.containsMatchIn(t) -> Kind.ADVICE
            OVERVIEW.containsMatchIn(t) -> Kind.OVERVIEW
            else -> return null
        }
        val amount = AMOUNT.find(t.replace(NOT_MONEY, " "))?.value?.replace(",", "")?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
        // A number in any other question means it is about something else, or an entry.
        if (kind != Kind.AFFORD && amount != null) return null
        val on = ON.findAll(t).map { it.groupValues[1] }.lastOrNull { it in words }
        return Question(kind, SmallTalk.periodOrNull(t), words, amount, on, SHOPS.containsMatchIn(t), MANY.containsMatchIn(t))
    }

    /** What's left of a message without grammar, question and money words: it may name something. */
    fun leftover(text: String): List<String> = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 3 && it !in STOP && it !in MORE_STOP }

    private val MORE_STOP = setOf(
        "exact", "those", "these", "them", "same", "list", "recent", "latest", "transaction", "transactions", "expensive", "cheapest", "smallest", "lowest", "total", "amount", "only",
        "want", "see", "view", "please", "pls", "bro", "bhai", "yaar", "gimme", "app", "not", "but", "also", "over", "spends", "cut", "bata", "batao", "dikha", "dikhao", "karta", "karti", "udaya", "gaya", "gayi",
        "delete", "del", "remove", "erase", "hata", "hatao", "change", "wala", "wali", "wale", "kar", "rupees", "monthly", "weekly", "daily", "saal", "its", "where", "some", "any", "per", "val",
    )

    /** "What about food?", "and this week?" after an answered question. */
    fun followUp(text: String, before: Question): Question? {
        val next = SmallTalk.followUp(text, SmallTalk.Talk.HowMuch(SmallTalk.Period.ThisMonth, false, null)) ?: return null
        return before.copy(period = SmallTalk.periodOrNull(text.lowercase()) ?: before.period, words = next.topic?.let(::listOf) ?: before.words, on = next.topic ?: before.on)
    }

    private val COMMAND = Regex("^(set|change|make|delete|remove|add|update|remind|create|undo)\\b")
    private val ASKS = Regex("\\?|\\b(kya|kitn\\w*|kisko|kaun\\w*|kab|kaha|kahan|kyu|kyun|kaise)\\b|^(so |and |ok |hey |please )?(what|which|who|when|where|why|how|did|do|does|am|is|has|i keep|paise bach\\w*|are|was|have|can|could|should|show|tell|give|compare|analy[sz]e|summari[sz]e|check|any|help|kya|kitn\\w*|kis\\w*|kaun|kab|kaha\\w*|kaise|mera|meri|mere|mujhe|maine|sabse)\\b")
    private val MONEY = Regex("\\b(spen[dt]\\w*|expenses?|expenditure|cash|salary|eating out|uda\\w+|paid|pay|payments?|cost\\w*|money|purchases?|buy|bought|entry|kharch\\w*|kharid\\w*|pais[ae])\\b")
    private val MINE = Regex("\\b(who|whom|my|me|i|anyone|anybody|kis\\w*|kaun|mera|mere|mujhe|maine)\\b")
    private val AFFORD = Regex("\\bafford\\b|(?<!how )(?<!where )\\b(can|could|should) i (buy|spend)\\b|\\b(kharid|le) sakt[aei]\\b|\\bis an? .{2,30} for \\d[\\d,]* (ok|okay|fine|possible|too much)\\b")
    private val LOANS = Regex("\\b(owes?|owed|lent|borrowed|udha+r)\\b|\\b(return(ed)?|gave|pay|paid) (me |my )?(back|money|cash)\\b")
    private val BILLS = Regex("\\b(bills?|subscriptions?|emis?)\\b|\\bupcoming payments?\\b|\\b(need|have) to pay\\b")
    private val WHEN_DUE = Regex("\\b(due|upcoming|next|pending|coming|left|when|any|kab|which|kaun\\w*|what are|show|soon)\\b")
    private val BUDGET_STATE = Regex("\\b(left|remaining|over|within|status|doing|much|cross\\w*|exceed\\w*|track|tight|what'?s|what is|bach\\w*|kitn\\w*|worry)\\b")
    private val MAKE_BUDGET = Regex("\\b(make|create|plan|start|should (my|a|the))\\b")
    private val COMPARE = Regex("\\b(than|compare[ds]?|comparison|versus|vs|more or less)\\b|\\bse (zyada|jyada|kam)\\b")
    private val MANY = Regex("\\b(expenses|purchases|things|payments|entries|transactions|stuff|top|kharche)\\b")
    private val TREND = Regex("\\b(gone|going|went|go) (up|down)\\b|\\b(increased|decreased|risen|dropped)\\b|\\bis (mahine|hafte) (zyada|jyada|kam)\\b")
    private val SHOPS = Regex("\\b(which|what|kis|kaunsi?) (shops?|stores?|merchants?|dukaa?n)\\b")
    private val COSTLY_THINGS = Regex("\\b(costliest|priciest|most expensive) (stuff|things?|items?|buys?)\\b")
    private val BEFORE = Regex("\\b(last|previous|before|usual|normal|months?|weeks?|pichh?l\\w*|pehle)\\b")
    private val BIGGEST = Regex("\\b(biggest|largest|highest|most expensive|costliest|priciest|sabse (bad[aei]?|meh?n?g[aei]))\\b")
    private val MOST = Regex("\\b(most|top|eats? up|eating up|sabse (zyada|jyada))\\b")
    private val WHERE_GOES = Regex("\\bwhere (did|does|do|is|has|am) (all )?(my|the|i|all) (money|pais\\w*|spend\\w*)\\b|\\bpais[ae] kaha\\w*\\b")
    private val LAST_TIME = Regex("\\bwhen did i\\b|\\blast time\\b|\\bwhen was (my|the) last\\b|\\b(aakhri|akhri|last) baar\\b|\\bkab\\b")
    private val AVERAGE = Regex("\\b(averages?|per day|usually|normally|typically)\\b")
    private val ADVICE = Regex(
        "\\b(how (can|do|should|could) i|where (can|could|should) i|tips?|advice|help me|ideas?|suggest\\w*|kaise)\\b.*\\b(sav(e|ing)|cut|spend(ing)? less|reduce|spending|expenses|kharch\\w*|bacha\\w*)\\b|" +
            "\\bwhy\\b.*\\b(spen[dt]\\w*|expens\\w*|money|kharch\\w*)\\b|\\bkharch\\w*\\b.*\\b(kyu\\w*|kyo\\w*)\\b|\\brunning out of (money|cash)\\b|\\bpais\\w* (kaise )?bacha\\w*\\b|\\b(am i|i'?m) (wasting|overspending|spending too much)\\b"
    )
    private val OVERVIEW = Regex("\\bhow am i doing\\b|\\b(money|spending|expense|monthly) (report|summary|overview)\\b|\\b(analy[sz]e|summari[sz]e|summary|overview|review) (of )?(my|this)\\b|\\bhow(('?s| is| are)) my (spending|finances|month|expenses|money)\\b")
    private val ON = Regex("\\b(?:on|for|from|at)\\s+(?:my\\s+|the\\s+)?(\\p{L}{3,})")
    private val NOT_MONEY = Regex("\\b\\d+ (days?|weeks?|months?|years?)\\b")
    private val AMOUNT = Regex("\\d[\\d,]*(?:\\.\\d{1,3})?")

    private val STOP = (
        "the and for did does was were are can could should what which who whom when where why how much many have has had with from than then that this these those last time previous " +
            "month months week weeks day days today yesterday year more less most top biggest largest highest expensive costliest average usually normally typically per spend spending spent expense " +
            "expenses cost costs money paid pay payment payments purchase purchases buy bought entry entries show tell give compare compared comparison versus budget left remaining over within " +
            "status bill bills due upcoming next pending coming any owe owes owed lent borrowed afford save saving tips tip advice help ideas idea suggest reduce cut wasting overspending too high " +
            "doing analyse analyze summarise summarize summary overview review finances you your mine about please just there been into out get got " +
            "kya kitna kitne kitni kis kisko kisne kaun kab kaha kahan kaise mera meri mere mujhe maine sabse zyada jyada kam bada badi pichle pichla mahine mahina hafte hafta aaj kal kharch kharcha kharche kiya " +
            "paisa paise tha thi hai kyu kyun itna raha rahe rha kar karu karun baar aakhri akhri bacha bache bachau bachaye hua mein usually subscription subscriptions emi emis udhar udhaar order ordered while now everything all really some shop shops store stores merchant gets goes gone going keep running change report quick tarika batao lately soon need thing things stuff item items " +
            "january february march april may june july august september october november december costliest priciest increased decreased dropped risen"
        ).split(" ").toSet()
}

/** Sums behind the answers. Amounts are base-currency minor units; entries without a rate are left out, as in all totals. */
object MoneyMath {
    fun sum(rows: List<TransactionEntity>): Long = rows.fold(0L) { s, r -> Math.addExact(s, r.baseAmountMinor ?: 0L) }

    /** [current] up to [today] and the same number of days of the period before it. */
    fun sameSpan(current: DateRange, previous: DateRange, today: LocalDate): Pair<DateRange, DateRange> {
        val end = minOf(today, current.endInclusive)
        val days = ChronoUnit.DAYS.between(current.start, end)
        // The last day of a month is compared with the whole month before it, however long that was.
        val before = if (end == current.endInclusive) previous.endInclusive else minOf(previous.start.plusDays(days), previous.endInclusive)
        return DateRange(current.start, end) to DateRange(previous.start, before)
    }

    /** What grew most, by [key], with how much. */
    fun <K : Any> grewMost(now: List<TransactionEntity>, before: List<TransactionEntity>, key: (TransactionEntity) -> K?): Pair<K, Long>? {
        val old = before.groupBy(key).mapValues { sum(it.value) }
        return now.groupBy(key).mapNotNull { (k, l) -> k?.let { it to sum(l) - (old[k] ?: 0L) } }.filter { it.second > 0 }.maxByOrNull { it.second }
    }

    fun <K : Any> top(rows: List<TransactionEntity>, key: (TransactionEntity) -> K?): List<Pair<K, Long>> =
        rows.groupBy(key).mapNotNull { (k, l) -> k?.let { it to sum(l) } }.filter { it.second > 0 }.sortedByDescending { it.second }

    /** The [n] full budget months before the one with [today], newest first. */
    fun monthsBefore(today: LocalDate, startDay: Int, n: Int): List<DateRange> =
        generateSequence(Periods.monthContaining(today, startDay)) { Periods.monthContaining(it.start.minusDays(1), startDay) }.drop(1).take(n).toList()
}
