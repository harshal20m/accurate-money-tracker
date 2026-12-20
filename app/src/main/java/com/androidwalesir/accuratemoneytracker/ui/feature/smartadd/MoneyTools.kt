package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import com.androidwalesir.accuratemoneytracker.ai.Tool
import com.androidwalesir.accuratemoneytracker.ai.ToolRequest
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryType
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import com.androidwalesir.accuratemoneytracker.data.repo.TransactionRepository
import com.androidwalesir.accuratemoneytracker.domain.CategoryKeywords
import com.androidwalesir.accuratemoneytracker.domain.SmallTalk
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** What the user means by a word: a category (with its subcategories), or entries that mention it. */
data class Subject(val about: About, val category: CategoryEntity? = null, val word: String? = null)

/** Finds the entries a request is about. Only reads: changes go through [ChatCommandRunner] after the user's yes. */
class MoneyTools @Inject constructor(
    private val transactions: TransactionRepository,
    private val facts: MoneyFacts,
    private val clock: Clock,
) {
    sealed interface Found {
        /** [period] null = any time. [ideas]: other things to ask about when there are no [rows]. */
        data class Rows(
            val rows: List<TransactionRow>, val subject: Subject?, val period: SmallTalk.Period?, val income: Boolean?, val ideas: List<About> = emptyList(),
        ) : Found
        /** Nothing in the app is called [word]; said openly instead of answering about something else. */
        data class Unknown(val word: String, val ideas: List<About>) : Found
    }

    suspend fun find(r: ToolRequest, cats: MoneyFacts.Categories): Found {
        val today = LocalDate.now(clock)
        // Loan payments belong to their loan and transfers are neither spent nor earned, as in all totals.
        val all = transactions.rowsBetween(today.minusDays(HISTORY_DAYS), today.plusDays(31)).filter { it.tx.lendBorrowId == null && it.tx.type != TransactionType.TRANSFER }
        val subject = r.about?.let { subject(it, all, cats) ?: return Found.Unknown(it, guesses(it, all, cats)) } ?: r.maybe?.let { subject(it, all, cats, sure = true) }
        // "delete xyz": never offer some other entry instead.
        if (r.tool.changes && subject == null && r.maybe != null && r.count == null && r.amount == null && r.oldAmount == null && r.period == null && !r.those) return Found.Unknown(r.maybe, emptyList())
        val income = when {
            subject?.category?.type == CategoryType.INCOME -> true
            r.income != null -> r.income
            r.tool == Tool.TOTAL || r.sort != ToolRequest.Sort.NEWEST -> false
            else -> null
        }
        val period = r.period ?: if (r.tool == Tool.TOTAL) SmallTalk.Period.ThisMonth else null
        val which = all.filter { income == null || it.tx.type == if (income) TransactionType.INCOME else TransactionType.EXPENSE }
        val wanted = r.oldAmount ?: r.amount.takeIf { r.tool != Tool.CHANGE }
        val inPeriod = period?.let { facts.range(it) }.let { range -> which.filter { range == null || it.tx.localDate in range.startKey..range.endKey } }
        val rows = inPeriod.filter { subject == null || covers(subject, it, cats) }
            .filter { wanted == null || Money(it.tx.amountMinor, CurrencyCode(it.tx.currency)).toMajor().compareTo(wanted) == 0 }
        val sorted = when (r.sort) {
            ToolRequest.Sort.BIGGEST -> rows.filter { it.tx.baseAmountMinor != null }.sortedByDescending { it.tx.baseAmountMinor }
            ToolRequest.Sort.SMALLEST -> rows.filter { it.tx.baseAmountMinor != null }.sortedBy { it.tx.baseAmountMinor }
            // "The last one" to change or delete is the one added last; a list is read by day.
            ToolRequest.Sort.NEWEST -> rows.sortedWith(
                if (r.tool.changes) compareByDescending<TransactionRow> { it.tx.createdAt }.thenByDescending { it.tx.id }
                else compareByDescending<TransactionRow> { it.tx.localDate }.thenByDescending { it.tx.dateTime }.thenByDescending { it.tx.id },
            )
        }
        val ideas = if (sorted.isNotEmpty() || subject?.category == null) emptyList() else related(subject.category, inPeriod, cats)
        return Found.Rows(sorted, subject, period, income, ideas)
    }

    /** The entries with these ids that still exist, in that order ("delete them"). */
    suspend fun rows(ids: List<Long>): List<TransactionRow> {
        val today = LocalDate.now(clock)
        val byId = transactions.rowsBetween(today.minusDays(HISTORY_DAYS), today.plusDays(31)).associateBy { it.tx.id }
        return ids.mapNotNull(byId::get)
    }

    private fun covers(s: Subject, r: TransactionRow, cats: MoneyFacts.Categories) = s.category?.let { cats.covers(it, r.tx) } ?: mentions(r, s.word.orEmpty())

    private fun mentions(r: TransactionRow, word: String) = listOfNotNull(r.tx.merchant, r.tx.note).any { it.contains(word, ignoreCase = true) }

    /**
     * In this order: the name of a category (also "vehicle" for Transport), entries that mention the word, a word filed
     * under a category ("train"), and last a name with a typo. [sure]: for a word that may mean nothing, no guessing.
     */
    internal fun subject(about: String, rows: List<TransactionRow>, cats: MoneyFacts.Categories, sure: Boolean = false): Subject? {
        val words = about.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 && it !in FILLER }
        if (words.isEmpty()) return null
        fun of(c: CategoryEntity) = Subject(cats.about(c.id)!!, category = c)
        fun nameWords(c: CategoryEntity) = (cats.names[c.id] ?: c.name).lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 3 && it != "other" }
        fun byKey(map: Map<String, List<String>>) = words.firstNotNullOfOrNull { w -> map.entries.firstOrNull { w in it.value }?.key?.let { k -> cats.all.firstOrNull { it.nameResKey == k } } }
        words.firstNotNullOfOrNull { w -> cats.all.firstOrNull { w in nameWords(it) } }?.let { return of(it) }
        byKey(CategoryKeywords.broad)?.let { return of(it) }
        words.firstNotNullOfOrNull { w -> cats.all.firstOrNull { c -> nameWords(c).any { sameStem(it, w) } } }?.let { return of(it) }
        (listOf(words.joinToString(" ")) + words.filter { it.length >= 3 }).firstOrNull { w -> rows.any { mentions(it, w) } }?.let { return Subject(About(it), word = it) }
        byKey(CategoryKeywords.byKey)?.let { return of(it) }
        if (sure) return null
        val long = words.filter { it.length >= 5 }
        long.firstNotNullOfOrNull { w -> cats.all.firstOrNull { c -> nameWords(c).any { it.length >= 5 && distance(it, w) == 1 } } }?.let { return of(it) }
        return long.firstNotNullOfOrNull { w -> rows.firstNotNullOfOrNull { r -> r.tx.merchant?.takeIf { it.length >= 5 && distance(it.lowercase(), w) == 1 } } }?.let { Subject(About(it), word = it) }
    }

    /** "Did you mean": names that look alike, else what the user spends most on. */
    private fun guesses(word: String, rows: List<TransactionRow>, cats: MoneyFacts.Categories): List<About> {
        val w = word.lowercase()
        val alike = cats.all.filter { c -> (cats.names[c.id] ?: c.name).lowercase().split(Regex("[^\\p{L}]+")).any { it.length >= 4 && w.length >= 4 && distance(it, w) <= 2 } }
        val used = rows.filter { it.tx.type == TransactionType.EXPENSE }.groupingBy { cats.topOf(it.tx) }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { it.key }
        return (alike.map { it.id } + used).distinct().take(IDEAS).mapNotNull(cats::about)
    }

    private fun related(c: CategoryEntity, rows: List<TransactionRow>, cats: MoneyFacts.Categories): List<About> {
        val key = c.nameResKey ?: return emptyList()
        return cats.all.filter { o -> o.nameResKey in RELATED[key].orEmpty() && rows.any { cats.covers(o, it.tx) } }.take(IDEAS).mapNotNull { cats.about(it.id) }
    }

    private companion object {
        const val HISTORY_DAYS = 400L
        const val IDEAS = 3
        val FILLER = setOf("the", "a", "an", "my", "of", "on", "for", "and", "ka", "ki", "ke", "pe", "wala", "wali", "wale", "one", "ones", "stuff", "things", "thing", "entry", "entries", "expense", "expenses", "spending", "cost")
        val RELATED = mapOf(
            "travel" to listOf("transport", "public_transport", "taxi", "fuel"), "transport" to listOf("travel"), "fuel" to listOf("transport"), "taxi" to listOf("transport"),
            "public_transport" to listOf("transport"), "groceries" to listOf("food"), "food" to listOf("groceries"), "restaurants" to listOf("food"), "coffee" to listOf("food"),
            "food_delivery" to listOf("food"), "clothing" to listOf("shopping"), "electronics" to listOf("shopping"), "subscriptions" to listOf("bills", "entertainment"),
            "entertainment" to listOf("subscriptions"), "utilities" to listOf("bills"), "phone_internet" to listOf("bills"), "rent" to listOf("bills"),
        )

        /** "travelling" and "travel", "restaurants" and "restaurant"; not "car" and "care". */
        fun sameStem(a: String, b: String) = minOf(a.length, b.length) >= 4 && kotlin.math.abs(a.length - b.length) <= 4 && (a.startsWith(b) || b.startsWith(a))

        /** Letters to change, add, drop or swap with a neighbour. */
        fun distance(a: String, b: String): Int {
            val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
            for (i in 1..a.length) for (j in 1..b.length) {
                d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
            }
            return d[a.length][b.length]
        }
    }
}
