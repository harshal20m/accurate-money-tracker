package com.androidwalesir.accuratemoneytracker.domain

import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountType
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Rule-based parser for quick entries like "250 coffee yesterday card".
 * Finds an amount, a date word, a category and an account; leftover words become the note.
 * Keywords are English for now; an AI fallback can be added later (Phase 6).
 */
object QuickEntryParser {

    data class NamedItem(val id: Long, val names: List<String>)
    data class AccountItem(val id: Long, val name: String, val type: AccountType)

    data class Result(
        val amount: BigDecimal? = null,
        val date: LocalDate? = null,
        val categoryId: Long? = null,
        val accountId: Long? = null,
        val note: String? = null,
    )

    private val amountRegex = Regex("""^\d{1,3}(,\d{2,3})+(\.\d+)?$|^\d+([.,]\d+)?$""")

    fun parse(
        text: String,
        today: LocalDate,
        categories: List<NamedItem>,
        accounts: List<AccountItem>,
    ): Result {
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        var amount: BigDecimal? = null
        var date: LocalDate? = null
        var categoryId: Long? = null
        var accountId: Long? = null
        val rest = mutableListOf<String>()

        val it = tokens.listIterator()
        while (it.hasNext()) {
            val raw = it.next()
            val t = raw.lowercase().trim(',', '.', ';')
            val stripped = raw.trimStart('₹', '$', '€', '£', '¥').trimEnd(',', ';')
            when {
                amount == null && amountRegex.matches(stripped) -> amount = parseAmount(stripped)
                date == null && dateWord(t, today) != null -> date = dateWord(t, today)
                accountId == null && matchAccount(t, accounts) != null -> accountId = matchAccount(t, accounts)
                categoryId == null && t.length >= 3 && matchCategory(t, categories) != null -> categoryId = matchCategory(t, categories)
                else -> rest += raw
            }
        }
        return Result(amount, date, categoryId, accountId, rest.joinToString(" ").ifBlank { null })
    }

    private fun parseAmount(s: String): BigDecimal? {
        // "1,200" / "1,00,000" are grouping; "12,5" is a decimal comma.
        val normalized = if (Regex("""^\d+,\d{1,2}$""").matches(s)) s.replace(',', '.') else s.replace(",", "")
        return normalized.toBigDecimalOrNull()
    }

    private fun dateWord(t: String, today: LocalDate): LocalDate? = when (t) {
        "today", "aaj" -> today
        // What was spent "kal" lies in the past.
        "yesterday", "yday", "kal" -> today.minusDays(1)
        "parso" -> today.minusDays(2)
        else -> DayOfWeek.entries.firstOrNull { d -> t == d.name.lowercase() || t == d.name.lowercase().take(3) }
            ?.let { today.with(TemporalAdjusters.previousOrSame(it)) }
    }

    private fun matchAccount(t: String, accounts: List<AccountItem>): Long? {
        accounts.firstOrNull { a -> a.name.lowercase().split(' ').any { w -> w.length >= 3 && w == t } }?.let { return it.id }
        val types = when (t) {
            "card", "cc" -> listOf(AccountType.CREDIT_CARD, AccountType.DEBIT_CARD)
            "credit" -> listOf(AccountType.CREDIT_CARD)
            "debit" -> listOf(AccountType.DEBIT_CARD)
            "cash" -> listOf(AccountType.CASH)
            "bank" -> listOf(AccountType.BANK)
            "wallet", "upi" -> listOf(AccountType.WALLET)
            else -> return null
        }
        return types.firstNotNullOfOrNull { type -> accounts.firstOrNull { it.type == type }?.id }
    }

    private fun matchCategory(t: String, categories: List<NamedItem>): Long? {
        // exact word first, then prefix ("groc" -> Groceries)
        categories.firstOrNull { c -> c.names.any { n -> n.lowercase().split(' ', '&', '-').any { it == t } } }?.let { return it.id }
        return categories.firstOrNull { c -> c.names.any { n -> n.lowercase().split(' ', '&', '-').any { it.length >= 4 && it.startsWith(t) } } }?.id
    }
}
