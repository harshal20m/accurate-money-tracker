package com.androidwalesir.accuratemoneytracker.data.repo

import com.androidwalesir.accuratemoneytracker.data.db.dao.AccountMonth
import com.androidwalesir.accuratemoneytracker.data.db.dao.MonthTotal
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import com.androidwalesir.accuratemoneytracker.core.money.Money
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.androidwalesir.accuratemoneytracker.data.db.dao.MerchantRuleDao
import com.androidwalesir.accuratemoneytracker.data.db.entity.MerchantRuleEntity
import com.androidwalesir.accuratemoneytracker.domain.InsightsCalculator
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

    fun search(f: TransactionFilter, limit: Int = 500): Flow<List<TransactionRow>> {
        val where = mutableListOf("t.isDeleted = 0")
        val args = mutableListOf<Any>()
        if (f.text.isNotBlank()) {
            where += "(t.note LIKE ? OR t.merchant LIKE ? OR c.name LIKE ? OR a.name LIKE ?)"
            val like = "%${f.text.trim().replace("%", "").replace("_", "")}%"
            repeat(4) { args += like }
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
            where += "t.id IN (SELECT x.transactionId FROM transaction_tags x JOIN tags g ON g.id = x.tagId WHERE g.name = ? COLLATE NOCASE)"
            args += f.tag.trim()
        }
        val sql = "${TransactionDao.ROW_SELECT} WHERE ${where.joinToString(" AND ")} " +
            "ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT $limit"
        return dao.observeRaw(SimpleSQLiteQuery(sql, args.toTypedArray()))
    }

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

    /** The category last used with this merchant, if any. */
    suspend fun suggestCategory(merchant: String): Long? =
        merchant.takeIf { it.isNotBlank() }?.let { merchantRules.get(InsightsCalculator.merchantKey(it))?.categoryId }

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
}
