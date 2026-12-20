package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Splits a free-text description of several entries ("coffee 120, lunch 350 on card and uber 240 yesterday,
 * got salary 50000") into one [Draft] per amount, using [QuickEntryParser] on each piece.
 * Pieces without a number ("paid by card") belong to the entry before them.
 * English keywords only; the AI task [com.androidwalesir.accuratemoneytracker.ai.AiTasks.dayEntries] covers the rest.
 */
object DayEntryParser {

    data class Draft(
        val type: TransactionType,
        val amount: BigDecimal?,
        /** Null when the text named no day (the caller assumes today and asks the user to check). */
        val date: LocalDate?,
        val categoryId: Long?,
        val accountId: Long?,
        val note: String?,
        /** The words this entry came from, shown so the user can check it. */
        val source: String,
    )

    private val separators = Regex("""\s*(?:\n|;|,\s+|(?<![Rr][Ss])\.\s+|\s+and\s+|\s+then\s+|\s+also\s+|\s+&\s+|\s+plus\s+)\s*""", RegexOption.IGNORE_CASE)
    private val glued = Regex("""(\p{L}{3,})(\d)""")
    private val hasNumber = Regex("""\d""")
    private val incomeWords = setOf(
        "salary", "received", "receive", "got", "earned", "income", "refund", "refunded", "cashback",
        "credited", "bonus", "interest", "sold", "dividend", "stipend", "reimbursed", "reimbursement", "won",
    )
    // Filler words that would otherwise end up in the note.
    private val filler = setOf(
        "spent", "spend", "paid", "pay", "for", "on", "at", "to", "the", "a", "an", "rs", "rs.", "inr", "rupees",
        "bucks", "dollars", "i", "my", "me", "by", "via", "using", "with", "from", "of", "in", "bought", "buy", "had", "have", "went", "was", "did", "add", "log", "record", "note", "please", "entry",
    )

    /** "chai 20 samosa 30": words and a number, again and again, without commas. */
    private fun unpunctuated(piece: String): List<String> {
        if (!run.matches(piece)) return listOf(piece)
        val parts = one.findAll(piece).map { it.value }.toList()
        // "bought 2 shirts 900" counts things: small numbers aren't taken for amounts here.
        val amounts = parts.map { p -> Regex("""\d[\d,]*""").find(p)!!.value.replace(",", "").toLongOrNull() ?: 0 }
        return if (amounts.all { it >= 10 }) parts else listOf(piece)
    }

    private const val ONE = """\s*\p{L}[\p{L}' ]*\s(?:rs\.?\s?|₹\s?)?\d[\d,]*(?:\.\d{1,2})?(?:\s(?:rs|rupees|inr|today|yesterday|cash|card|upi)\b)*"""
    private val one = Regex(ONE, RegexOption.IGNORE_CASE)
    private val run = Regex("""(?:$ONE){2,}\s*""", RegexOption.IGNORE_CASE)

    fun parse(
        text: String,
        today: LocalDate,
        categories: List<QuickEntryParser.NamedItem>,
        accounts: List<QuickEntryParser.AccountItem>,
        incomeCategoryIds: Set<Long>,
    ): List<Draft> {
        // "coffee120" is coffee 120.
        val pieces = text.replace(glued, "$1 $2").replace(':', ' ').split(separators).flatMap(::unpunctuated).map { it.trim() }.filter { it.isNotEmpty() }
        // Join number-less pieces onto the previous entry ("lunch 350, paid by card"); leading ones
        // ("Yesterday: coffee 120") go onto the next entry instead.
        val segments = mutableListOf<String>()
        var prefix = ""
        for (p in pieces) {
            when {
                hasNumber.containsMatchIn(p) -> { segments += (prefix + " " + p).trim(); prefix = "" }
                segments.isNotEmpty() -> segments[segments.lastIndex] = segments.last() + " " + p
                else -> prefix = (prefix + " " + p).trim()
            }
        }
        return segments.filter { hasNumber.containsMatchIn(it) }.map { seg ->
            val r = QuickEntryParser.parse(seg, today, categories, accounts)
            val words = seg.lowercase().split(Regex("\\W+")).toSet()
            val income = words.any { it in incomeWords } || (r.categoryId != null && r.categoryId in incomeCategoryIds)
            val type = if (income) TransactionType.INCOME else TransactionType.EXPENSE
            // A category of the other kind ("salary" matched an income category on an expense) is dropped.
            val categoryId = r.categoryId?.takeIf { (it in incomeCategoryIds) == income }
            val note = r.note?.split(Regex("\\s+"))
                ?.filterNot { w -> w.lowercase().trim(',', '.', ';', ':') in filler || w.lowercase() in incomeWords }
                ?.joinToString(" ")?.trim()?.ifBlank { null }
            Draft(type, r.amount, r.date, categoryId, r.accountId, note?.replaceFirstChar { it.uppercase() }, seg)
        }
    }
}
