package com.androidwalesir.accuratemoneytracker.domain

import kotlinx.serialization.Serializable

/** A friend in a [Split]. [fixedMinor]: a share the user typed; null = an equal part of what is left. */
@Serializable
data class SplitPerson(val name: String, val fixedMinor: Long? = null)

/**
 * One bill shared with [people] (the user is always part of it). [paidBy] is the friend who paid, or null when the
 * user did. Only the user's own share is spending; the rest is money between people, kept as loans.
 */
@Serializable
data class Split(val people: List<SplitPerson> = emptyList(), val paidBy: String? = null)

object SplitMath {
    /** The user's share and the friends' shares, in the order of the people. They always add up to the total. */
    data class Shares(val mine: Long, val others: List<Long>)

    /**
     * Null when it doesn't work out: nobody to split with, or the typed shares leave nothing for the others.
     * Paise that can't be divided go to the user first (1000 for three is 333.34, 333.33 and 333.33).
     */
    fun shares(totalMinor: Long, split: Split): Shares? {
        if (split.people.isEmpty() || totalMinor <= 0) return null
        val fixed = split.people.mapNotNull { it.fixedMinor }
        if (fixed.any { it <= 0 || it >= totalMinor }) return null
        val left = fixed.fold(totalMinor) { rest, f -> if (rest < 0) rest else rest - f }
        val parts = 1 + split.people.count { it.fixedMinor == null }
        if (left < parts) return null
        val each = left / parts
        var extra = left % parts
        fun part() = each + if (extra > 0) { extra--; 1 } else 0
        val mine = part()
        return Shares(mine, split.people.map { it.fixedMinor ?: part() })
    }

    /** Who owes after it: the friends their shares, or the user their own share to the friend who paid. */
    fun debts(totalMinor: Long, split: Split): List<Pair<String, Long>>? {
        val s = shares(totalMinor, split) ?: return null
        return if (split.paidBy == null) split.people.map { it.name }.zip(s.others) else listOf(split.paidBy to s.mine)
    }
}

/** Finds a shared bill in words: "dinner 1200 split with Raj and Amit", "Raj paid 900 for the cab, split". */
object SplitReader {
    /** [rest] is the text without the people, for reading the entry itself. */
    data class Read(val split: Split, val rest: String)

    private val always = Regex("""(?i)\b(?:split(?:ted|ting|s)?|fifty[ -]fifty|half[ -]half|aadha[ -]aadha|adha[ -]adha|baa?nt(?:\s*(?:do|diya|liya|na))?)\b""")
    /** "share" and "divide" need company: "share market 5000" is no shared bill. */
    private val shared = Regex("""(?i)\b(?:shared?|sharing|divided?)\b""")
    private val company = Regex("""(?i)\b(?:with|between|among|saath|sath)\b""")
    private val filler = Regex("""(?i)\b(?:equally|equal|evenly|barabar)\b""")
    private val crowd = Regex("""(?i)\b(?:with|between|among)\s+(?:(?:the|my|some)\s+)?(?:(?:\d{1,2}|two|three|four|five|six|all)(?:\s+(?:of\s+us|of\s+them|people|persons?|friends?|log))?|friends?|people|everyone|us)\b|\bin\s+\d{1,2}\s+(?:ways|parts)\b""")
    private val withWord = Regex("""(?i)\b(?:with|between|among)\s+""")
    private val paidBy = Regex("""(?i)\bpaid\s+by\s+(\p{L}[\p{L}'.-]{1,19})\b""")
    private val paid = Regex("""(?i)\b(\p{L}[\p{L}'.-]{1,19})\s+(?:ne\s+)?(?:has\s+)?(?:paid|pay\s+kiya|diya|diye|de\s+diya|de\s+diye)\b""")
    private val saath = Regex("""(?i)((?:\p{L}[\p{L}'.-]{1,19}(?:\s*,\s*|\s+(?:and|aur|&)\s+))*\p{L}[\p{L}'.-]{1,19})\s+(?:ke|k)\s+(?:saath|sath)\b""")
    private val joiner = setOf("and", "aur", "&", ",", "n")
    private val self = setOf("me", "i", "myself", "us", "we", "maine", "mai", "main", "mere", "hum", "humne", "ham")
    /** Words that end a list of names, or can't be one. */
    private val stop = self + setOf(
        "for", "on", "at", "in", "to", "from", "by", "of", "the", "a", "an", "my", "our", "friend", "friends", "people", "all", "everyone", "today", "yesterday", "kal", "aaj", "parso",
        "paid", "pay", "split", "equally", "equal", "evenly", "barabar", "card", "cash", "upi", "gpay", "phonepe", "paytm", "bank", "was", "is", "it", "who", "ke", "ka", "ki", "ne", "rs", "rupees", "inr", "with", "between", "among", "half", "that", "this", "already", "just",
    )

    fun read(text: String): Read? {
        val word = always.find(text) ?: shared.find(text)?.takeIf { company.containsMatchIn(text) } ?: return null
        var rest = text.removeRange(word.range).let { it.replace(filler, " ") }
        val names = mutableListOf<String>()
        var payer: String? = null

        paidBy.find(rest)?.let { m -> name(m.groupValues[1])?.let { payer = it; rest = rest.removeRange(m.range) } }
        if (payer == null) paid.find(rest)?.let { m -> name(m.groupValues[1])?.let { payer = it; rest = rest.removeRange(m.range) } }
        saath.find(rest)?.let { m ->
            val found = m.groupValues[1].split(Regex("""(?i)\s*,\s*|\s+(?:and|aur|&)\s+"""))
            names += found.mapNotNull(::name)
            rest = rest.removeRange(m.range)
        }
        rest = rest.replace(crowd, " ")
        withWord.find(rest)?.let { m ->
            val (list, end) = list(rest, m.range.last + 1)
            names += list
            rest = rest.removeRange(m.range.first, end)
        }
        payer?.let { p -> if (names.none { it.equals(p, true) }) names.add(0, p) }
        val people = names.distinctBy { it.lowercase() }.map { SplitPerson(it) }
        rest = rest.replace(Regex("""\s+"""), " ").replace(Regex("""\s+,"""), ",").trim(' ', ',', '.', '&').replace(Regex("""(?i)\s+(?:and|aur|with|between|among)$"""), "").trim(' ', ',')
        return Read(Split(people, payer?.let { p -> people.first { it.name.equals(p, true) }.name }), rest)
    }

    /** Names from [start] on, joined by commas and "and", and where they end. */
    private fun list(text: String, start: Int): Pair<List<String>, Int> {
        val tokens = Regex("""[\p{L}][\p{L}'.-]*|\d[\d.,]*|[,&]|\S""").findAll(text, start).toList()
        val out = mutableListOf<String>()
        var end = start
        var expect = true
        for ((i, t) in tokens.withIndex()) {
            val w = t.value.lowercase().trimEnd('.')
            when {
                w in joiner -> { if (expect && out.isEmpty()) break; expect = true; continue }
                // "with me and Raj": the user is in it anyway.
                w in self && expect -> { end = t.range.last + 1; expect = false }
                expect && name(t.value) != null -> {
                    // After a comma, "coffee 50" is the next entry and not a person.
                    if (out.isNotEmpty() && tokens.getOrNull(i - 1)?.value == "," && tokens.getOrNull(i + 1)?.value?.first()?.isDigit() == true) break
                    out += name(t.value)!!; end = t.range.last + 1; expect = false
                }
                // "Raj Sharma": a surname, when both are written like names.
                !expect && out.isNotEmpty() && w !in stop && t.value.first().isUpperCase() && out.last().first().isUpperCase() && ' ' !in out.last() &&
                    tokens[i - 1].value.equals(out.last(), true) -> { out[out.lastIndex] = out.last() + " " + t.value.trimEnd('.'); end = t.range.last + 1 }
                else -> break
            }
        }
        return out to end
    }

    private fun name(raw: String): String? {
        val w = raw.trim().trimEnd('.', '-')
        if (w.length < 2 || w.lowercase() in stop || w.any(Char::isDigit)) return null
        return w.replaceFirstChar { it.uppercase() }
    }
}
