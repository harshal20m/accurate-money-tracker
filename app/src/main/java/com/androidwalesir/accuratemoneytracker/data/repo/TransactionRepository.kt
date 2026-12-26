package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountMonth
import com.androidwalesir.accuratemoneytracker.data.db.dao.FoundTotals
import com.androidwalesir.accuratemoneytracker.data.db.dao.MonthTotal
import com.androidwalesir.accuratemoneytracker.detection.MerchantNames
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import com.androidwalesir.accuratemoneytracker.core.money.CurrencyCode
import com.androidwalesir.accuratemoneytracker.core.money.Money
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.androidwalesir.accuratemoneytracker.data.db.dao.MerchantRuleDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.MerchantRuleEntity
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
import com.androidwalesir.accuratemoneytracker.domain.SearchText
import com.androidwalesir.accuratemoneytracker.core.time.DayKey
import com.androidwalesir.accuratemoneytracker.data.db.AppDatabase
import com.androidwalesir.accuratemoneytracker.data.db.dao.DayTotal
import com.androidwalesir.accuratemoneytracker.data.db.dao.TagDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionDao
import com.androidwalesir.accuratemoneytracker.data.db.dao.TransactionRow
import com.androidwalesir.accuratemoneytracker.data.db.entity.TagEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionTagEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

data class TransactionFilter(
    val text: String = "",
    val types: Set<TransactionType> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
    /** Selecting a parent category also matches its subcategories. */
    val categoryIds: Set<Long> = emptySet(),
    val fromDay: Int? = null,
    val toDay: Int? = null,
    val tag: String = "",
) {
    val isEmpty get() = text.isBlank() && types.isEmpty() && accountIds.isEmpty() && categoryIds.isEmpty() &&
        fromDay == null && toDay == null && tag.isBlank()
}

/** What the search needs to read a text like the user: the categories' names on screen (the table has keys for the built-in ones) and the decimal sign. */
data class SearchNames(val categories: Map<Long, String> = emptyMap(), val decimal: Char = '.')

@Singleton
class TransactionRepository @Inject constructor(
    private val db: AppDatabase,
    private val dao: TransactionDao,
    private val tags: TagDao,
    private val merchantRules: MerchantRuleDao,
    private val clock: Clock,
) {
    fun observeDayTotals(fromDay: Int, toDay: Int): Flow<List<DayTotal>> = dao.observeDayTotals(fromDay, toDay)
    fun observeMonthTotals(): Flow<List<MonthTotal>> = dao.observeMonthTotals()
    fun observeDay(day: Int): Flow<List<TransactionRow>> = dao.observeDay(day)
    fun observeAccountMonths(accountId: Long): Flow<List<AccountMonth>> = dao.observeAccountMonths(accountId)
    fun observeAccountMonth(accountId: Long, month: Int, limit: Int): Flow<List<TransactionRow>> = dao.observeAccountMonth(accountId, month, limit)
    fun observeTypeBetween(type: TransactionType, fromDay: Int, toDay: Int, limit: Int): Flow<List<TransactionRow>> =
        dao.observeTypeBetween(type, fromDay, toDay, limit)
    fun countTypeBetween(type: TransactionType, fromDay: Int, toDay: Int): Flow<Int> = dao.countTypeBetween(type, fromDay, toDay)
    fun observeRecentCategoryIds(type: TransactionType): Flow<List<Long>> = dao.observeRecentCategoryIds(type)

    /** The newest entries that fit. Every word has to be found in the note, a name (shop, category, account, project, person), a tag or the amount. */
    fun search(f: TransactionFilter, names: SearchNames = SearchNames(), limit: Int = 500): Flow<List<TransactionRow>> =
        dao.observeRaw(query(TransactionDao.ROW_SELECT, f, names, " ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT $limit"))

    /** These entries, in no particular order. */
    fun observeRows(ids: List<Long>): Flow<List<TransactionRow>> =
        dao.observeRaw(SimpleSQLiteQuery("${TransactionDao.ROW_SELECT} WHERE t.isDeleted = 0 AND t.id IN (${ids.joinToString()})"))

    /** All of what [search] would find without its limit, added up. */
    fun searchTotals(f: TransactionFilter, names: SearchNames = SearchNames()): Flow<FoundTotals> =
        dao.observeSums(query(TransactionDao.SUMS_SELECT, f, names))

    private fun query(select: String, f: TransactionFilter, names: SearchNames, end: String = ""): SimpleSQLiteQuery {
        val where = mutableListOf("t.isDeleted = 0")
        val args = mutableListOf<Any>()
        for (word in SearchText.words(f.text)) {
            val any = SEARCHED.mapTo(mutableListOf()) { "$it LIKE ? ESCAPE '\\'" }
            repeat(SEARCHED.size) { args += "%${escaped(word)}%" }
            any += "t.id IN ($TAGGED g.name LIKE ? ESCAPE '\\')"
            args += "%${escaped(word)}%"
            // The main category's name stands for its sub-categories too.
            val ids = names.categories.filterValues { it.contains(word, ignoreCase = true) }.keys.joinToString()
            if (ids.isNotEmpty()) any += "t.categoryId IN ($ids) OR c.parentId IN ($ids)"
            SearchText.range(word, names.decimal)?.let { any += "$AMOUNT BETWEEN ${it.first} AND ${it.last}" }
            where += any.joinToString(" OR ", "(", ")")
        }
        if (f.types.isNotEmpty()) where += "t.type IN (${f.types.joinToString { "'${it.name}'" }})"
        if (f.accountIds.isNotEmpty()) {
            val ids = f.accountIds.joinToString()
            where += "(t.accountId IN ($ids) OR t.toAccountId IN ($ids))"
        }
        if (f.categoryIds.isNotEmpty()) {
            val ids = f.categoryIds.joinToString()
            where += "(t.categoryId IN ($ids) OR c.parentId IN ($ids))"
        }
        f.fromDay?.let { where += "t.localDate >= ?"; args += it }
        f.toDay?.let { where += "t.localDate <= ?"; args += it }
        if (f.tag.isNotBlank()) {
            // Already while it's being typed.
            where += "t.id IN ($TAGGED g.name LIKE ? ESCAPE '\\')"
            args += "${escaped(f.tag.trim())}%"
        }
        return SimpleSQLiteQuery("$select WHERE ${where.joinToString(" AND ")}$end", args.toTypedArray())
    }

    private fun escaped(text: String) = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    suspend fun get(id: Long) = dao.get(id)
    suspend fun tagsFor(id: Long) = tags.namesFor(id)

    suspend fun rowsBetween(from: LocalDate, to: LocalDate): List<TransactionRow> = dao.rowsBetween(DayKey.of(from), DayKey.of(to))

    /** Days with at least one entry. */
    suspend fun loggedDays(from: LocalDate, to: LocalDate): Set<LocalDate> =
        dao.observeLoggedDays(DayKey.of(from), DayKey.of(to)).first().map(DayKey::toDate).toSet()

    /** Rows plus a txId → "tag1 tag2" map, for export. */
    suspend fun exportRows(fromDay: Int, toDay: Int): Pair<List<TransactionRow>, Map<Long, String>> =
        dao.rowsBetween(fromDay, toDay) to tags.namesBetween(fromDay, toDay).associate { it.txId to it.names }

    /** Inserts (id == 0) or updates, and replaces the transaction's tags. Returns the id. */
    suspend fun save(tx: TransactionEntity, tagNames: List<String> = emptyList()): Long = db.withTransaction {
        val now = clock.millis()
        val id = if (tx.id == 0L) dao.insert(tx.copy(createdAt = now, updatedAt = now))
        else { dao.update(tx.copy(updatedAt = now)); tx.id }
        tags.clearFor(id)
        tagNames.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.forEach { name ->
            val tagId = tags.idOf(name) ?: tags.insertTag(TagEntity(name = name))
            tags.link(TransactionTagEntity(id, tagId))
        }
        learnMerchant(tx)
        id
    }

    /** Remembers merchant → category from the user's own entries (the rules engine's learned mappings). */
    private suspend fun learnMerchant(tx: TransactionEntity) {
        val merchant = tx.merchant?.takeIf { it.isNotBlank() } ?: return
        val category = tx.categoryId ?: return
        if (tx.type == TransactionType.TRANSFER) return
        val key = InsightsCalculator.merchantKey(merchant)
        val old = merchantRules.get(key)
        val hits = if (old?.categoryId == category) old.hits + 1 else 1
        merchantRules.upsert(MerchantRuleEntity(key, category, hits, clock.millis()))
    }

    /** The category last used with this merchant, else where a well-known brand belongs ("Swiggy": food delivery). Check its type: it may not fit. */
    suspend fun suggestCategory(merchant: String): Long? {
        if (merchant.isBlank()) return null
        merchantRules.get(InsightsCalculator.merchantKey(merchant))?.let { return it.categoryId }
        return MerchantNames.categoryKey(merchant)?.let { db.categoryDao().idByKey(it) }
    }

    /** Another entry of the same kind and amount on the same day, or null. */
    suspend fun sameDayTwin(tx: TransactionEntity, exceptId: Long = tx.id): TransactionRow? =
        dao.sameDayTwin(tx.type, tx.amountMinor, tx.currency, tx.localDate, exceptId)

    suspend fun hasSameDayTwin(type: TransactionType, amount: Money, day: LocalDate): Boolean =
        dao.sameDayTwin(type, amount.minor, amount.currency.code, DayKey.of(day), exceptId = 0) != null

    /** Links an existing entry to a recurring occurrence it already covers. True when there was one. */
    suspend fun adoptForRule(tx: TransactionEntity, ruleId: Long, slackDays: Long): Boolean {
        val day = DayKey.toDate(tx.localDate)
        val id = dao.unlinkedOccurrence(
            tx.type, tx.amountMinor, tx.currency, tx.accountId, tx.localDate,
            DayKey.of(day.minusDays(slackDays)), DayKey.of(day.plusDays(slackDays)),
        ) ?: return false
        dao.linkToRule(id, ruleId, clock.millis())
        return true
    }

    suspend fun countForRule(ruleId: Long, day: Int) = dao.countForRule(ruleId, day)

    /** Soft delete, so it can be undone. */
    suspend fun delete(id: Long) = setDeleted(id, true)
    suspend fun restore(id: Long) = setDeleted(id, false)

    /** With the shares of the others, when the entry is a split bill. */
    private suspend fun setDeleted(id: Long, deleted: Boolean) = db.withTransaction {
        val now = clock.millis()
        dao.setDeleted(id, deleted, now)
        db.lendDao().setSplitDeleted(id, deleted, now)
    }

    private companion object {
        /** Where a search looks for every word. */
        val SEARCHED = listOf("t.note", "t.merchant", "c.name", "a.name", "ta.name", "p.name", "pe.name")
        const val TAGGED = "SELECT x.transactionId FROM transaction_tags x JOIN tags g ON g.id = x.tagId WHERE"

        /** An entry's amount with [SearchText.DECIMALS] decimals, whatever its currency has: yen have none, Kuwaiti dinars three. */
        val AMOUNT by lazy {
            CurrencyCode.all().groupBy({ it.minorUnits }, { "'${it.code}'" }).filterKeys { it != 2 && it <= SearchText.DECIMALS }.entries
                .joinToString(" ", "t.amountMinor * (CASE ", " ELSE 100 END)") { (digits, codes) ->
                    "WHEN t.currency IN (${codes.joinToString()}) THEN 1${"0".repeat(SearchText.DECIMALS - digits)}"
                }
        }
    }
}
