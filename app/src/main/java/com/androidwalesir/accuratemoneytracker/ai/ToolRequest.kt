package com.androidwalesir.accuratemoneytracker.ai

import com.androidwalesir.accuratemoneytracker.domain.MakeCommands
import com.androidwalesir.accuratemoneytracker.ai.AiTasks.Exchange
import com.androidwalesir.accuratemoneytracker.domain.MoneyQuestions
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import com.androidwalesir.accuratemoneytracker.importer.Amounts
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the model on the phone can ask the app to do. Looking is free; [changes] always need the user's yes. */
enum class Tool(val id: String, val changes: Boolean = false) {
    SHOW("show"), TOTAL("total"), COMPARE("compare"), STATUS("status"), AFFORD("afford"), ADVICE("advice"),
    ADD("add", true), DELETE("delete", true), CHANGE("change", true), BUDGET("budget", true), REMIND("remind", true),
    LEND("lend", true), BORROW("borrow", true), SETTLE("settle", true), REPEAT("repeat", true), HABIT("habit", true), CATEGORY("category", true), PROJECT("project", true),
    HELP("help"), CHAT("chat");

    /** Sets something up: [MakeCommands] reads the details from the user's words. */
    val makes: MakeCommands.Kind? get() = MakeCommands.Kind.entries.firstOrNull { it.name == name }
}

/** One request to the app's tools, as the model wrote it and [RequestRepair] corrected it. */
data class ToolRequest(
    val tool: Tool,
    /** The shop, thing or category, in the user's words. */
    val about: String? = null,
    /** A word that may or may not name something: used if it does, ignored if not. */
    val maybe: String? = null,
    val period: SmallTalk.Period? = null,
    val sort: Sort = Sort.NEWEST,
    val count: Int? = null,
    val split: Split? = null,
    val income: Boolean? = null,
    val amount: BigDecimal? = null,
    /** "1200 not 1400": the amount it has now. */
    val oldAmount: BigDecimal? = null,
    val category: String? = null,
    val of: Status? = null,
    val entries: List<Item> = emptyList(),
    /** Made-up examples the user asked for. */
    val sample: Boolean = false,
    /** "show those", "delete it": what the last answer showed. */
    val those: Boolean = false,
    /** Every match, not just the newest. */
    val every: Boolean = false,
) {
    enum class Sort { NEWEST, BIGGEST, SMALLEST }
    enum class Split { CATEGORY, SHOP }
    enum class Status { BUDGET, ACCOUNTS, BILLS, LOANS, OVERVIEW }
    data class Item(val name: String, val amount: BigDecimal)

    /** As the model sees its own earlier request, so "and last month?" can build on it. */
    fun json(): String = buildList {
        add("\"do\":\"${tool.id}\"")
        about?.let { add("\"about\":\"${it.replace(Regex("[\"\\\\]"), "")}\"") }
        period?.let { p -> PERIODS.entries.firstOrNull { it.value == p }?.let { add("\"when\":\"${it.key}\"") } }
        if (sort != Sort.NEWEST) add("\"sort\":\"${sort.name.lowercase()}\"")
        count?.let { add("\"count\":$it") }
        split?.let { add("\"split\":\"${it.name.lowercase()}\"") }
        of?.let { add("\"of\":\"${it.name.lowercase()}\"") }
    }.joinToString(",", "{", "}")

    companion object {
        val PERIODS: Map<String, SmallTalk.Period> = mapOf(
            "today" to SmallTalk.Period.Today, "yesterday" to SmallTalk.Period.Yesterday, "this_week" to SmallTalk.Period.ThisWeek,
            "last_week" to SmallTalk.Period.LastWeek, "this_month" to SmallTalk.Period.ThisMonth, "last_month" to SmallTalk.Period.LastMonth,
            "this_year" to SmallTalk.Period.ThisYear,
        )

        /** Null when the reply isn't a request. */
        fun parse(raw: String): ToolRequest? {
            val o = AiJson.extract(raw) ?: return null
            return with(AiJson) {
                val tool = Tool.entries.firstOrNull { it.id == o.str("do")?.lowercase() } ?: return null
                ToolRequest(
                    tool,
                    about = o.str("about")?.trim()?.take(40)?.ifEmpty { null },
                    period = PERIODS[o.str("when")?.lowercase()],
                    sort = when (o.str("sort")?.lowercase()) { "biggest" -> Sort.BIGGEST; "smallest" -> Sort.SMALLEST; else -> Sort.NEWEST },
                    count = o.int("count")?.coerceIn(1, 50),
                    split = Split.entries.firstOrNull { it.name.equals(o.str("split"), ignoreCase = true) },
                    income = when (o.str("type")?.lowercase()) { "income" -> true; "expense" -> false; else -> null },
                    amount = o.str("amount")?.let(Amounts::parse)?.abs()?.takeIf { it.signum() > 0 },
                    category = o.str("category")?.take(40),
                    of = Status.entries.firstOrNull { it.name.equals(o.str("of"), ignoreCase = true) },
                    entries = (o["entries"] as? JsonArray).orEmpty().mapNotNull { e ->
                        val x = e as? JsonObject ?: return@mapNotNull null
                        val amount = x.str("amount")?.let(Amounts::parse)?.abs()?.takeIf { it.signum() > 0 } ?: return@mapNotNull null
                        Item(x.str("name")?.trim()?.take(40).orEmpty(), amount)
                    }.take(10),
                    sample = (o["sample"] as? JsonPrimitive)?.content == "true",
                )
            }
        }
    }
}

/**
 * Reads a message with the model on the phone. What makes it work (measured, 50 messages the examples don't contain):
 * the model sees the examples most similar to the message instead of a long explanation. 0.8B then picks the right tool
 * 42 times and 2B 44 times; with fixed examples 0.8B got 20 of 30, and with the runtime's own tool calling far fewer.
 */
class RequestReader(private val complete: suspend (AiRequest) -> String) {

    /** [before]: the last message and the request it became. Null when the model gave nothing usable. */
    suspend fun read(text: String, before: Pair<String, ToolRequest>?): ToolRequest? {
        val history = examplesFor(text) + listOfNotNull(before?.let { (said, r) -> Exchange(said.take(150).trim(), r.json()) }?.takeIf { it.said.isNotEmpty() })
        val request = AiRequest(SYSTEM, text.take(300).trim(), JsonObject(emptyMap()), 120, conversation = true, history = history)
        val raw = try {
            withTimeoutOrNull(TIMEOUT_MS) { complete(request) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return raw?.let(ToolRequest::parse)?.let { RequestRepair.fix(it, text, before?.second) }
    }

    companion object {
        private const val TIMEOUT_MS = 45_000L
        private const val EXAMPLES = 12

        private const val SYSTEM = "You turn messages to an expense tracker app into one JSON request. People write short, with mistakes, or in Hinglish.\n" +
            "do: total (how much), show (list entries), compare (more or less than before), status (of: budget, accounts, bills, loans, overview), " +
            "afford, advice, add, delete, change, budget, remind, help, chat (not about their money), " +
            "lend (they gave someone money that comes back), borrow (they got money to give back), settle (a loan was paid back), repeat (a payment every week or month), " +
            "habit, category (a new one), project (or trip).\n" +
            "about: the thing, shop, person or category they mean. when: today, yesterday, this_week, last_week, this_month, last_month, all, or a month. " +
            "Leave out what they didn't say. Reply with the JSON only."

        private val parts by lazy { RequestExamples.ALL.map { grams(it.first) } }
        /** Always there, so the model sees the spread of tools whatever the message looks like. */
        private val always by lazy { RequestExamples.ALL.indices.filter { RequestExamples.ALL[it].first in setOf("hello", "where does my money go", "delete the last one", "tea 20 and bus 15") } }

        /** The fixed few, then the most similar ones with the closest last. */
        internal fun examplesFor(text: String): List<Exchange> {
            val g = grams(text)
            val near = parts.indices.filter { it !in always }.sortedByDescending { 2.0 * g.intersect(parts[it]).size / (g.size + parts[it].size) }.take(EXAMPLES - always.size)
            return (always + near.reversed()).map { RequestExamples.ALL[it].let { (said, json) -> Exchange(said, json) } }
        }

        /** Letter triples plus whole words; numbers are all alike. */
        private fun grams(s: String): Set<String> {
            val t = " " + s.lowercase().replace(Regex("\\d+"), "5").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim() + " "
            val words = t.trim().split(" ")
            return (0..t.length - 3).map { t.substring(it, it + 3) }.toSet() + words.map { "$it#" } + words.filter { it.length > 3 }.map { "$it##" }
        }
    }
}

/**
 * Corrects a request from what the user really wrote. Amounts, dates and names must be in the message: the model adds
 * some of its own ("train" became this week's trains), and leaves out words it doesn't know.
 */
object RequestRepair {
    fun fix(r: ToolRequest, text: String, before: ToolRequest?): ToolRequest {
        val t = text.lowercase().replace('’', '\'').trim()
        if (t.none(Char::isLetterOrDigit)) return ToolRequest(Tool.CHAT)
        val words = t.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        val sort = when {
            BIG.containsMatchIn(t) -> ToolRequest.Sort.BIGGEST
            SMALL.containsMatchIn(t) -> ToolRequest.Sort.SMALLEST
            else -> ToolRequest.Sort.NEWEST
        }
        var tool = r.tool
        if (tool == Tool.TOTAL && sort != ToolRequest.Sort.NEWEST && r.split == null) tool = Tool.SHOW
        // "1500 physiotherapy session for papa": a price and a thing, and nothing asked.
        val price = NUMBER.findAll(t).mapNotNull { Amounts.parse(it.value) }.any { it >= BigDecimal.TEN }
        if (tool in setOf(Tool.SHOW, Tool.TOTAL, Tool.COMPARE) && price && r.count == null && !ASKS.containsMatchIn(t) && SmallTalk.periodOrNull(t) !is SmallTalk.Period.LastDays) tool = Tool.ADD
        // Never on the model's word alone, even though the user is asked again.
        if (tool == Tool.DELETE && !DELETE_WORD.containsMatchIn(t)) tool = Tool.CHAT
        // "create a budget" without an amount: the app asks for it.
        if (tool == Tool.BUDGET && !t.any(Char::isDigit) && !SETS_UP.containsMatchIn(t)) tool = Tool.STATUS
        var loans = false
        if (tool == Tool.LEND || tool == Tool.BORROW || tool == Tool.SETTLE) {
            if (WHO.containsMatchIn(t)) { tool = Tool.STATUS; loans = true }
            // Who gave it to whom is in the user's words; the small model mixes it up.
            else if (tool == Tool.BORROW && I_GAVE.containsMatchIn(t) && !BACK.containsMatchIn(t)) tool = Tool.LEND
            else if (tool == Tool.LEND && I_GOT.containsMatchIn(t)) tool = Tool.BORROW
            // Without a person or a word for lending it's spending like any other.
            else if (MakeCommands.personIn(text) == null && !LOAN.containsMatchIn(t) && (r.about?.takeIf { mentioned(it, words) } == null || SPENT.containsMatchIn(t))) tool = if (price) Tool.ADD else Tool.CHAT
        }

        val those = THOSE.containsMatchIn(t.replace(THIS_PERIOD, " "))
        val followsOn = before != null && (those || FOLLOW_UP.containsMatchIn(t))
        val leftover = MoneyQuestions.leftover(t)
        val said = r.about?.takeIf { mentioned(it, words) }
        // The model knew there was a subject but put it in its own words ("Transport" for "vehicle"): the user's count.
        val about = said ?: leftover.takeIf { r.about != null && it.isNotEmpty() }?.joinToString(" ") ?: before?.about?.takeIf { followsOn && (tool == before.tool || those) }
        val period = SmallTalk.periodOrNull(t) ?: before?.period?.takeIf { followsOn }

        val swap = NOT.find(t)
        fun inText(a: BigDecimal?) = a?.takeIf { AiChecks.amountInText(it, text) }
        var amount = swap?.let { Amounts.parse(it.groupValues[1]) } ?: inText(r.amount)
        val every = ALL.containsMatchIn(t)
        val count = r.count?.takeIf { c -> c == 1 && !every || words.any { it == c.toString() } }
            ?: Regex("\\b(?:last|latest|recent|top)\\s+(\\d{1,2})\\b").find(t)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 50)
        if (count != null && count > 1 && amount?.compareTo(BigDecimal(count)) == 0) amount = null
        // An amount the model overlooked still says which entry is meant.
        if (amount == null && count == null && tool in setOf(Tool.CHANGE, Tool.BUDGET, Tool.AFFORD, Tool.DELETE)) amount = NUMBER.findAll(t).lastOrNull()?.value?.let(Amounts::parse)

        val real = r.entries.filter { AiChecks.amountInText(it.amount, text) }
        val sample = tool == Tool.ADD && real.isEmpty() && SAMPLE.containsMatchIn(t)
        return ToolRequest(
            tool, about,
            maybe = leftover.joinToString(" ").ifEmpty { null }.takeIf { about == null && tool in setOf(Tool.TOTAL, Tool.SHOW, Tool.COMPARE, Tool.DELETE, Tool.CHANGE) },
            period = period, sort = sort, count = count, split = r.split.takeIf { tool == Tool.TOTAL },
            income = if (INCOME.containsMatchIn(t)) r.income ?: (tool == Tool.TOTAL || tool == Tool.SHOW).takeIf { it } else null,
            amount = amount, oldAmount = swap?.let { Amounts.parse(it.groupValues[2]) },
            category = r.category?.takeIf { mentioned(it, words) },
            of = if (loans) ToolRequest.Status.LOANS else r.of ?: ToolRequest.Status.BUDGET.takeIf { tool == Tool.STATUS },
            entries = if (sample) r.entries.filter { it.name.length >= 2 && !NO_NAME.containsMatchIn(it.name) }.distinctBy { it.name.lowercase() } else real,
            sample = sample, those = those, every = every,
        )
    }

    private fun mentioned(about: String, words: List<String>) = about.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).any { a ->
        a.length >= 2 && words.any { w -> w == a || minOf(w.length, a.length) >= 4 && (w.startsWith(a) || a.startsWith(w)) }
    } || about.lowercase().replace(" ", "") in words.joinToString("")

    private const val N = "(\\d[\\d,]*(?:\\.\\d+)?)"
    private val NUMBER = Regex(N)
    private val NOT = Regex("$N\\s*(?:rs|rupees|inr)?,? not (?:rs\\.? ?|₹ ?)?$N")
    private val BIG = Regex("\\b(biggest|largest|highest|most expensive|expensive|costliest|priciest|maximum|max|sabse (bad\\w*|meh?n?g\\w*))\\b")
    private val SMALL = Regex("\\b(smallest|lowest|cheapest|least expensive|minimum|min|sabse (chot\\w*|sast\\w*))\\b")
    private val DELETE_WORD = Regex("\\b(delete|del|dlt|remove|erase|cancel|clear|hata\\w*|mita\\w*|nikal\\w*|uda do)\\b")
    private val SETS_UP = Regex("\\b(create|make|set|add|new|start|plan|banao|bana do|rakho)\\b")
    private val I_GAVE = Regex("\\bi (?:\\w+ )?(gave|give|lent|sent|transferred|paid)\\b")
    private val I_GOT = Regex("\\bi (?:\\w+ )?(got|took|borrowed|owe)\\b|\\b(gave|lent|sent) me\\b")
    private val BACK = Regex("\\b(back|return\\w*|repay|wapas)\\b")
    private val SPENT = Regex("\\b(spent|bought|paid for|ordered|ticket|bill)\\b")
    private val WHO = Regex("^(who|whom|how|what|which|kis\\w*|kaun|show|list)\\b")
    private val LOAN = Regex("\\b(loan|lent|lend|borrow\\w*|owes?|udha+r\\w*|udhar\\w*|karz\\w*|return\\w*|back|wapas|settle\\w*|repa(y|id))\\b")
    private val THIS_PERIOD = Regex("\\b(this|is) (week|month|year|mahine|hafte|saal)\\b")
    private val THOSE = Regex("\\b(it|that|this|those|these|them|exact|same|usko|isko|unko|inko|wo|woh|ye|yeh)\\b")
    private val FOLLOW_UP = Regex("^(and|aur|what about|how about|then|also)\\b")
    private val ASKS = Regex("\\?|\\b(show|list|find|see|view|give|tell|how|what|which|where|when|who|why|did|is|are|am|total|biggest|highest|last|top|more|less|than|kitn\\w*|kya|kab|kaun\\w*|dikha\\w*|bata\\w*|entry|entries|one|wala|wali)\\b")
    private val SAMPLE = Regex("\\b(dummy|random|fake|sample|samples|test|testing|example|examples|demo|some entries|kuch bhi)\\b")
    private val NO_NAME = Regex("(?i)^(dummy|random|fake|sample|test|example|demo|entry|expense|item)")
    private val ALL = Regex("\\b(all|every|everything|both|saar[aei]|sab|sabhi|entries|expenses|transactions)\\b")
    private val INCOME = Regex("\\b(income|earn\\w*|salary|received|got|refund\\w*|kama\\w*|credited)\\b")
}
