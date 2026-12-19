package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import java.math.BigDecimal
import kotlin.math.abs

/**
 * Compares what a model on the phone wrote with the facts it was given. Both Qwen sizes sometimes swap two months,
 * call a nearly used budget "comfortable" or make up a figure; such an answer is dropped and the app's own words are
 * shown. It can't judge every sentence, only what can be compared: figures, more or less, yes or no, and who is first.
 */
object AnswerCheck {
    fun agrees(reply: String, question: String, facts: List<Fact>): Boolean {
        val t = reply.lowercase().replace('’', '\'').replace(GOOD_ADVICE, " ")
        if (t.length > MAX_LENGTH || OWN_VOICE.containsMatchIn(t)) return false
        val known = numbers(question) + facts.flatMap { numbers(it.forAi()) }
        if (numbers(t).any { n -> n >= BigDecimal.TEN && known.none { it.compareTo(n) == 0 } }) return false
        return facts.all { fits(it, t, question.lowercase(), facts) }
    }

    private fun fits(f: Fact, t: String, q: String, all: List<Fact>): Boolean = when (f) {
        is Fact.Compare -> compare(f, t, q, all)
        is Fact.Afford -> if (f.left.minor < 0) NO.containsMatchIn(t) && !YES_FIRST.containsMatchIn(t) else !NO.containsMatchIn(t)
        is Fact.BudgetLeft -> when {
            f.left.minor < 0 -> OVER.containsMatchIn(t)
            LEFT.findAll(t).mapNotNull { number(it.groupValues[1]) }.any { n -> leftovers(all).none { it.compareTo(n) == 0 } } -> false
            f.left.minor * 5 < f.limit.minor -> !RELAXED.containsMatchIn(t)
            else -> true
        }
        // Only where it is the answer itself, not a detail among others.
        is Fact.Biggest -> all.first() !is Fact.Biggest || firstIsNamed(f, t)
        is Fact.Top -> if (RANK.containsMatchIn(t)) false else all.first() !is Fact.Top || f.items.map { t.indexOf(it.first.name.lowercase()) }.let { at -> at.first() >= 0 && at.drop(1).all { it < 0 || it > at.first() } }
        else -> true
    }

    /** Everything that may truly be called "left". */
    private fun leftovers(all: List<Fact>) = all.flatMap {
        when (it) {
            is Fact.BudgetLeft -> listOf(it.left)
            is Fact.Afford -> if (it.left.minor >= 0) listOf(it.left) else emptyList()
            is Fact.Have -> it.totals
            else -> emptyList()
        }
    }.map { it.toMajor() }

    private fun compare(f: Fact.Compare, t: String, q: String, all: List<Fact>): Boolean {
        val diff = f.now.minor - f.before.minor
        if (diff > 0 && LESS.containsMatchIn(t) || diff < 0 && MORE.containsMatchIn(t)) return false
        // "Did I spend more?" with a rise is a yes, with a fall a no.
        val asksMore = MORE.containsMatchIn(q)
        val asksLess = LESS.containsMatchIn(q)
        if (asksMore != asksLess && diff != 0L) {
            val yes = asksMore == diff > 0
            if (YES_FIRST.containsMatchIn(t) && !yes || NO_FIRST.containsMatchIn(t) && yes) return false
        }
        // The figure next to "more" or "less" is a difference, not one of the totals.
        val changes = all.mapNotNull {
            when (it) {
                is Fact.Compare -> it.now.minor - it.before.minor
                is Fact.Grew -> it.by.minor
                else -> null
            }
        }.map { Money(abs(it), f.now.currency).toMajor() }
        if (BY_HOW_MUCH.findAll(t).mapNotNull { number(it.groupValues[1]) }.any { n -> changes.none { it.compareTo(n) == 0 } }) return false
        // The two totals aren't swapped.
        if (diff == 0L) return true
        fun near(r: Regex) = r.findAll(t).mapNotNull { m -> number(m.groupValues[1].ifEmpty { m.groupValues[2] }) }
        return near(LAST).none { it.compareTo(f.now.toMajor()) == 0 } && near(THIS).none { it.compareTo(f.before.toMajor()) == 0 }
    }

    private fun firstIsNamed(f: Fact.Biggest, t: String): Boolean {
        val amounts = f.rows.map { Money(it.tx.amountMinor, CurrencyCode(it.tx.currency)).toMajor() }
        val said = numbers(t).firstOrNull { n -> amounts.any { it.compareTo(n) == 0 } }
        val name = f.rows.first().let { it.tx.merchant ?: it.tx.note ?: it.categoryName }?.lowercase()
        return if (said != null) said.compareTo(amounts.first()) == 0 else name != null && name in t
    }

    private fun number(s: String): BigDecimal? = s.trimEnd('.', ',').replace(",", "").toBigDecimalOrNull()
    private fun numbers(s: String): List<BigDecimal> = NUMBER.findAll(s).mapNotNull { number(it.value) }.toList()

    private const val MAX_LENGTH = 400
    private const val N = "(\\d[\\d,]*(?:\\.\\d+)?)"
    private val NUMBER = Regex(N)
    /** "Spend less on shopping" is a suggestion, not a claim about the figures. */
    private val GOOD_ADVICE = Regex("\\b(spend(ing)?|buy(ing)?) less\\b|\\bsav(e|ing) more\\b")
    private val MORE = Regex("\\b(more|higher|increas\\w*|rose|risen|(gone|went) up|zyada|jyada)\\b")
    private val LESS = Regex("\\b(less|lower|fewer|decreas\\w*|dropped|(gone|went) down|kam)\\b")
    private val BY_HOW_MUCH = Regex("$N\\s*(?:[a-z]{3}\\s+|₹\\s*)?(?:more|less|higher|lower|zyada|jyada|kam)\\b")
    private val LAST = Regex("last (?:month|week)[^.\\d]{0,12}$N|$N[^.\\d]{0,12}last (?:month|week)")
    private val THIS = Regex("this (?:month|week)[^.\\d]{0,12}$N|$N[^.\\d]{0,12}this (?:month|week)")
    /** "1550 INR left", "1550 INR bacha". */
    private val LEFT = Regex("$N\\s*(?:[a-z]{3}\\s+|₹\\s*)?(?:left|remaining|bach\\w*)\\b")
    /** "The second-highest is…" is wrong too often, and hard to compare. */
    private val RANK = Regex("\\b(second|third)\\b")
    private val YES_FIRST = Regex("^\\W*(yes|yeah|sure|haan?|ha)\\b")
    private val NO_FIRST = Regex("^\\W*(no|nope|nahi\\w*)\\b")
    private val NO = Regex("\\b(no|not|can't|cannot|won't|over|exceed\\w*|short|nahi\\w*)\\b")
    private val OVER = Regex("\\b(over|exceed\\w*|above|more than|zyada|jyada)\\b")
    private val RELAXED = Regex("\\b(comfortabl\\w*|plenty|cushion|on track|good shape|great shape|doing (great|well)|relax)\\b|\\b(don't|do not|not|no)( need| have)?( to)? worry\\b")
    /** "My biggest expense was…": the model speaking as the user. */
    private val OWN_VOICE = Regex("\\b(my|mine|maine|mera|meri|mere)\\b|\\bi (spent|have|owe|paid|bought)\\b")
}
