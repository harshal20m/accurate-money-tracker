package com.androidwalesir.accuratemoneytracker.data.repo

import androidx.sqlite.db.SimpleSQLiteQuery
import com.androidwalesir.accuratemoneytracker.core.time.DateRange
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatRow
import com.androidwalesir.accuratemoneytracker.data.db.dao.StatsDao
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** What Insights, Budgets and Reports aggregate over. Transfers are never included. */
data class StatsFilter(
    val range: DateRange,
    val accountIds: Set<Long> = emptySet(),
    /** Selecting a parent category also matches its subcategories. */
    val categoryIds: Set<Long> = emptySet(),
    val tag: String = "",
    /** null = everything, valued in the base currency; a code = only that currency, at face value. */
    val currency: String? = null,
    /** Monthly stats leave out projects marked "exclude from monthly stats"; exports keep them. */
    val includeExcludedProjects: Boolean = false,
    /** Only this project's transactions (project screen); implies [includeExcludedProjects]. */
    val projectId: Long? = null,
)

@Singleton
class StatsRepository @Inject constructor(private val dao: StatsDao) {
    fun observe(f: StatsFilter): Flow<List<StatRow>> = dao.observe(query(f))
    suspend fun get(f: StatsFilter): List<StatRow> = dao.get(query(f))
    fun observeCurrencies(): Flow<List<String>> = dao.observeCurrencies()
    fun observeTags() = dao.observeTags()
    fun observeSpending(from: java.time.LocalDate) = dao.observeSpending(com.androidwalesir.accuratemoneytracker.core.time.DayKey.of(from))

    companion object {
        fun query(f: StatsFilter): SimpleSQLiteQuery {
            val where = mutableListOf(
                "t.isDeleted = 0",
                "t.type != 'TRANSFER'",
                "t.localDate BETWEEN ? AND ?",
                // Loan payments move money between you and a person; they are not income or spending.
                "t.lendBorrowId IS NULL",
            )
            val args = mutableListOf<Any>(f.range.startKey, f.range.endKey)
            f.projectId?.let { where += "t.projectId = ?"; args += it }
            if (!f.includeExcludedProjects && f.projectId == null) where += "(p.id IS NULL OR p.excludeFromMonthlyStats = 0)"
            if (f.accountIds.isNotEmpty()) where += "t.accountId IN (${f.accountIds.joinToString()})"
            if (f.categoryIds.isNotEmpty()) {
                val ids = f.categoryIds.joinToString()
                where += "(t.categoryId IN ($ids) OR c.parentId IN ($ids))"
            }
            if (f.tag.isNotBlank()) {
                where += "t.id IN (SELECT x.transactionId FROM transaction_tags x JOIN tags g ON g.id = x.tagId WHERE g.name = ? COLLATE NOCASE)"
                args += f.tag.trim()
            }
            f.currency?.let { where += "t.currency = ?"; args += it }
            val sql = """
                SELECT t.id, t.type, t.localDate, t.amountMinor, t.currency, t.baseAmountMinor, t.categoryId,
                  COALESCE(c.parentId, t.categoryId) AS topCategoryId, t.accountId, t.paymentMode, t.merchant
                FROM transactions t
                LEFT JOIN categories c ON c.id = t.categoryId
                LEFT JOIN projects p ON p.id = t.projectId
                WHERE ${where.joinToString(" AND ")}
            """.trimIndent()
            return SimpleSQLiteQuery(sql, args.toTypedArray())
        }
    }
}
