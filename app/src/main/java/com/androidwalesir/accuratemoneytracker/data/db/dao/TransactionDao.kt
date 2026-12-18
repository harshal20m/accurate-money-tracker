package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.CategoryEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.coroutines.flow.Flow

/** Per-day totals in the base currency. Transfers are excluded; unconverted rows are counted, never added 1:1. */
data class DayTotal(
    val localDate: Int,
    val expenseMinor: Long,
    val incomeMinor: Long,
    val unconverted: Int,
    val count: Int,
)

/** A transaction with the names needed to display it. */
data class TransactionRow(
    @Embedded val tx: TransactionEntity,
    val categoryName: String?,
    val categoryNameKey: String?,
    val categoryIcon: String?,
    val categoryColor: Int?,
    val accountName: String,
    val toAccountName: String?,
    val toCurrency: String?,
)

@Dao
interface TransactionDao {

    @Query(
        """
        SELECT localDate,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN baseAmountMinor END), 0) AS expenseMinor,
          COALESCE(SUM(CASE WHEN type = 'INCOME' THEN baseAmountMinor END), 0) AS incomeMinor,
          SUM(CASE WHEN type != 'TRANSFER' AND baseAmountMinor IS NULL THEN 1 ELSE 0 END) AS unconverted,
          COUNT(*) AS count
        FROM transactions
        WHERE isDeleted = 0 AND localDate BETWEEN :from AND :to
        GROUP BY localDate
        """
    )
    fun observeDayTotals(from: Int, to: Int): Flow<List<DayTotal>>

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.localDate = :day ORDER BY t.dateTime DESC, t.id DESC")
    fun observeDay(day: Int): Flow<List<TransactionRow>>

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND (t.accountId = :accountId OR t.toAccountId = :accountId) ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT :limit")
    fun observeByAccount(accountId: Long, limit: Int = 500): Flow<List<TransactionRow>>

    /** Every live row in a date range, oldest first (for export; no limit). */
    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.localDate BETWEEN :fromDay AND :toDay ORDER BY t.localDate, t.dateTime, t.id")
    suspend fun rowsBetween(fromDay: Int, toDay: Int): List<TransactionRow>

    @RawQuery(observedEntities = [TransactionEntity::class, AccountEntity::class, CategoryEntity::class])
    fun observeRaw(query: SupportSQLiteQuery): Flow<List<TransactionRow>>

    /** Categories used most recently for [type], newest first (for the add sheet's chip order). */
    @Query(
        """
        SELECT categoryId FROM transactions
        WHERE type = :type AND categoryId IS NOT NULL AND isDeleted = 0
        GROUP BY categoryId ORDER BY MAX(createdAt) DESC LIMIT :limit
        """
    )
    fun observeRecentCategoryIds(type: TransactionType, limit: Int = 12): Flow<List<Long>>

    /** Guards against creating the same recurring occurrence twice. */
    @Query("SELECT COUNT(*) FROM transactions WHERE recurringRuleId = :ruleId AND localDate = :day AND isDeleted = 0")
    suspend fun countForRule(ruleId: Long, day: Int): Int

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("UPDATE transactions SET isDeleted = :deleted, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean, now: Long)

    companion object {
        const val ROW_SELECT = """
            SELECT t.*, c.name AS categoryName, c.nameResKey AS categoryNameKey, c.icon AS categoryIcon,
              c.color AS categoryColor, a.name AS accountName, ta.name AS toAccountName, ta.currency AS toCurrency
            FROM transactions t
            JOIN accounts a ON a.id = t.accountId
            LEFT JOIN accounts ta ON ta.id = t.toAccountId
            LEFT JOIN categories c ON c.id = t.categoryId
        """
    }
}
