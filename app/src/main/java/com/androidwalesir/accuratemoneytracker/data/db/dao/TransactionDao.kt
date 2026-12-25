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
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.PersonEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.ProjectEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.coroutines.flow.Flow

/**
 * Per-day totals in the base currency. Transfers and loan payments are excluded (they move money, they
 * are not spending); unconverted rows are counted, never added 1:1.
 */
data class DayTotal(
    val localDate: Int,
    val expenseMinor: Long,
    val incomeMinor: Long,
    val unconverted: Int,
    val count: Int,
)

/** A calendar month's sums; [month] is yyyyMM. */
data class MonthTotal(val month: Int, val expenseMinor: Long, val incomeMinor: Long, val count: Int)

/** Everything a search found: how many entries, and their sums in the base currency (loans and transfers don't count). */
data class FoundTotals(val count: Int = 0, val expenseMinor: Long = 0, val incomeMinor: Long = 0)

/** What went into and out of one account in a calendar month (yyyyMM), in its currency, transfers and loans included. */
data class AccountMonth(val month: Int, val inMinor: Long, val outMinor: Long, val count: Int)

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
    val projectName: String? = null,
    val projectIcon: String? = null,
    /** For a loan payment: the person it was with. */
    val personName: String? = null,
)

data class RuleDay(val id: Long, val day: Int)

@Dao
interface TransactionDao {
    /** Income and expenses in another currency that have no value in the base currency yet. */
    @Query("SELECT * FROM transactions WHERE isDeleted = 0 AND type != 'TRANSFER' AND baseAmountMinor IS NULL AND currency != :base")
    fun observeUnconverted(base: String): Flow<List<TransactionEntity>>

    /** Only if the entry is still as it was read, and never over a rate the user typed. */
    @Query("UPDATE transactions SET fxRate = :rate, baseAmountMinor = :baseMinor WHERE id = :id AND baseAmountMinor IS NULL AND amountMinor = :amount AND currency = :currency AND localDate = :day")
    suspend fun setConverted(id: Long, amount: Long, currency: String, day: Int, rate: String, baseMinor: Long)


    @Query(
        """
        SELECT localDate,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN baseAmountMinor END), 0) AS expenseMinor,
          COALESCE(SUM(CASE WHEN type = 'INCOME' THEN baseAmountMinor END), 0) AS incomeMinor,
          SUM(CASE WHEN type != 'TRANSFER' AND baseAmountMinor IS NULL THEN 1 ELSE 0 END) AS unconverted,
          COUNT(*) AS count
        FROM transactions
        WHERE isDeleted = 0 AND lendBorrowId IS NULL AND localDate BETWEEN :from AND :to
        GROUP BY localDate
        """
    )
    fun observeDayTotals(from: Int, to: Int): Flow<List<DayTotal>>

    /** Every month that has entries, counted like the calendar's totals. */
    @Query(
        """
        SELECT localDate / 100 AS month,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN baseAmountMinor END), 0) AS expenseMinor,
          COALESCE(SUM(CASE WHEN type = 'INCOME' THEN baseAmountMinor END), 0) AS incomeMinor,
          COUNT(*) AS count
        FROM transactions
        WHERE isDeleted = 0 AND lendBorrowId IS NULL
        GROUP BY localDate / 100 ORDER BY month
        """
    )
    fun observeMonthTotals(): Flow<List<MonthTotal>>

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.localDate = :day ORDER BY t.dateTime DESC, t.id DESC")
    fun observeDay(day: Int): Flow<List<TransactionRow>>

    /** Newest month first; the sums add up like the account's balance. */
    @Query(
        """
        SELECT localDate / 100 AS month,
          SUM(CASE WHEN type = 'INCOME' AND accountId = :accountId THEN amountMinor
                   WHEN type = 'TRANSFER' AND toAccountId = :accountId THEN COALESCE(toAmountMinor, amountMinor) ELSE 0 END) AS inMinor,
          SUM(CASE WHEN type != 'INCOME' AND accountId = :accountId THEN amountMinor ELSE 0 END) AS outMinor,
          COUNT(*) AS count
        FROM transactions
        WHERE isDeleted = 0 AND (accountId = :accountId OR toAccountId = :accountId)
        GROUP BY localDate / 100 ORDER BY month DESC
        """
    )
    fun observeAccountMonths(accountId: Long): Flow<List<AccountMonth>>

    /** The newest [limit] entries of an account in one month (yyyyMM). */
    @Query(
        "$ROW_SELECT WHERE t.isDeleted = 0 AND t.localDate BETWEEN :month * 100 AND :month * 100 + 99 AND (t.accountId = :accountId OR t.toAccountId = :accountId) " +
            "ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT :limit"
    )
    fun observeAccountMonth(accountId: Long, month: Int, limit: Int): Flow<List<TransactionRow>>

    /** Every live row in a date range, oldest first (for export; no limit). */
    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.localDate BETWEEN :fromDay AND :toDay ORDER BY t.localDate, t.dateTime, t.id")
    suspend fun rowsBetween(fromDay: Int, toDay: Int): List<TransactionRow>

    /** Income or expense entries in a period, newest first, for the totals sheet (loan payments excluded, as in the calendar totals). */
    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.lendBorrowId IS NULL AND t.type = :type AND t.localDate BETWEEN :fromDay AND :toDay ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT :limit")
    fun observeTypeBetween(type: TransactionType, fromDay: Int, toDay: Int, limit: Int): Flow<List<TransactionRow>>

    @Query("SELECT COUNT(*) FROM transactions WHERE isDeleted = 0 AND lendBorrowId IS NULL AND type = :type AND localDate BETWEEN :fromDay AND :toDay")
    fun countTypeBetween(type: TransactionType, fromDay: Int, toDay: Int): Flow<Int>

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.projectId = :projectId ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC")
    fun observeByProject(projectId: Long): Flow<List<TransactionRow>>

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.projectId = :projectId ORDER BY t.localDate, t.dateTime, t.id")
    suspend fun rowsForProject(projectId: Long): List<TransactionRow>

    /** Income/expense rows in a date range that are not in [projectId] yet (candidates to add in bulk). */
    @Query(
        "$ROW_SELECT WHERE t.isDeleted = 0 AND t.type != 'TRANSFER' AND t.lendBorrowId IS NULL " +
            "AND (t.projectId IS NULL OR t.projectId != :projectId) AND t.localDate BETWEEN :fromDay AND :toDay " +
            "ORDER BY t.localDate DESC, t.dateTime DESC, t.id DESC LIMIT 500"
    )
    suspend fun candidatesForProject(projectId: Long, fromDay: Int, toDay: Int): List<TransactionRow>

    @Query("UPDATE transactions SET projectId = :projectId, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setProject(ids: List<Long>, projectId: Long?, now: Long)

    @Query("$ROW_SELECT WHERE t.isDeleted = 0 AND t.lendBorrowId = :loanId ORDER BY t.localDate, t.dateTime, t.id")
    fun observeByLoan(loanId: Long): Flow<List<TransactionRow>>

    /** Days with at least one live entry of any kind (for "log every day" habits). */
    @Query("SELECT DISTINCT localDate FROM transactions WHERE isDeleted = 0 AND localDate BETWEEN :fromDay AND :toDay")
    fun observeLoggedDays(fromDay: Int, toDay: Int): Flow<List<Int>>

    @RawQuery(observedEntities = [TransactionEntity::class, AccountEntity::class, CategoryEntity::class, ProjectEntity::class, LendBorrowEntity::class, PersonEntity::class])
    fun observeRaw(query: SupportSQLiteQuery): Flow<List<TransactionRow>>

    @RawQuery(observedEntities = [TransactionEntity::class, AccountEntity::class, CategoryEntity::class, ProjectEntity::class, LendBorrowEntity::class, PersonEntity::class])
    fun observeSums(query: SupportSQLiteQuery): Flow<FoundTotals>

    /** Categories used most often for [type] since [from] (for the quick add widget). */
    @Query(
        """
        SELECT categoryId FROM transactions
        WHERE type = :type AND categoryId IS NOT NULL AND isDeleted = 0 AND lendBorrowId IS NULL AND localDate >= :from
        GROUP BY categoryId ORDER BY COUNT(*) DESC, MAX(localDate) DESC LIMIT :limit
        """
    )
    suspend fun mostUsedCategoryIds(type: TransactionType, from: Int, limit: Int): List<Long>

    /** Categories used most recently for [type], newest first (for the add sheet's chip order). */
    @Query(
        """
        SELECT categoryId FROM transactions
        WHERE type = :type AND categoryId IS NOT NULL AND isDeleted = 0
        GROUP BY categoryId ORDER BY MAX(createdAt) DESC LIMIT :limit
        """
    )
    fun observeRecentCategoryIds(type: TransactionType, limit: Int = 12): Flow<List<Long>>

    /** When each recurring rule was last entered, to know which bills are still open. */
    @Query("SELECT recurringRuleId AS id, MAX(localDate) AS day FROM transactions WHERE recurringRuleId IS NOT NULL AND isDeleted = 0 GROUP BY recurringRuleId")
    fun observeLastByRule(): Flow<List<RuleDay>>

    /** Guards against creating the same recurring occurrence twice. */
    @Query("SELECT COUNT(*) FROM transactions WHERE isDeleted = 0")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM transactions WHERE recurringRuleId = :ruleId AND localDate = :day AND isDeleted = 0")
    suspend fun countForRule(ruleId: Long, day: Int): Int

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    /**
     * An entry the user already has for a bank message: same amount, currency and direction, and either
     * close in time, or (for entries without a real clock time: typed in, recurring, imported) on the same
     * day. Recurring ones may be a day off, and a statement may post up to two days later. Those count for
     * any account, since the user may have picked another one. An entry already matched to another
     * message isn't matched again by day, so a second equal payment that day still gets through.
     * [selfId] is the detection being checked (0 = not saved yet).
     */
    @Query(
        """SELECT id FROM transactions t WHERE isDeleted = 0 AND currency = :currency
           AND (amountMinor = :amountMinor OR amountMinor + (SELECT COALESCE(SUM(l.amountMinor), 0) FROM lend_borrow l WHERE l.splitTxId = t.id AND l.direction = 'LENT') = :amountMinor)
           AND NOT EXISTS (SELECT 1 FROM lend_borrow l WHERE l.id = t.lendBorrowId AND l.splitTxId IS NOT NULL
             AND t.type = CASE l.direction WHEN 'LENT' THEN 'EXPENSE' ELSE 'INCOME' END)
           AND (type = 'TRANSFER' OR (type = 'INCOME') = :incoming)
           AND (
             (dateTime BETWEEN :from AND :to AND (:accountId IS NULL OR accountId = :accountId OR toAccountId = :accountId
               OR source NOT IN ('SMS', 'NOTIFICATION')))
             OR (
               ((source = 'MANUAL' AND localDate = :day)
                 OR (source = 'RECURRING' AND localDate BETWEEN :dayBefore AND :dayAfter)
                 OR (source = 'STATEMENT_IMPORT' AND localDate BETWEEN :day AND :twoDaysAfter))
               AND NOT EXISTS (SELECT 1 FROM detected_transactions d
                 WHERE d.id != :selfId AND (d.duplicateOfTxId = t.id OR d.transactionId = t.id))
             )
           )
           ORDER BY ABS(dateTime - :at) LIMIT 1"""
    )
    suspend fun findSimilar(
        amountMinor: Long, currency: String, incoming: Boolean, accountId: Long?, at: Long, from: Long, to: Long,
        day: Int, dayBefore: Int, dayAfter: Int, twoDaysAfter: Int, selfId: Long,
    ): Long?

    /** Another entry of the same kind, amount and currency on the same day (to warn about a double entry). Equal shares of a split bill are none. */
    @Query(
        """$ROW_SELECT WHERE t.isDeleted = 0 AND t.id != :exceptId AND t.type = :type AND t.amountMinor = :amountMinor
           AND t.lendBorrowId IS NULL
           AND t.currency = :currency AND t.localDate = :day ORDER BY t.createdAt DESC LIMIT 1"""
    )
    suspend fun sameDayTwin(type: TransactionType, amountMinor: Long, currency: String, day: Int, exceptId: Long): TransactionRow?

    /** An entry that already covers a recurring occurrence (from a bank message, a statement or typed in). */
    @Query(
        """SELECT id FROM transactions WHERE isDeleted = 0 AND recurringRuleId IS NULL AND lendBorrowId IS NULL
           AND type = :type AND amountMinor = :amountMinor AND currency = :currency AND accountId = :accountId
           AND localDate BETWEEN :fromDay AND :toDay ORDER BY ABS(localDate - :day) LIMIT 1"""
    )
    suspend fun unlinkedOccurrence(type: TransactionType, amountMinor: Long, currency: String, accountId: Long, day: Int, fromDay: Int, toDay: Int): Long?

    @Query("UPDATE transactions SET recurringRuleId = :ruleId, updatedAt = :now WHERE id = :id")
    suspend fun linkToRule(id: Long, ruleId: Long, now: Long)

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("UPDATE transactions SET isDeleted = :deleted, updatedAt = :now WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean, now: Long)

    companion object {
        private const val ROW_FROM = """
            FROM transactions t
            JOIN accounts a ON a.id = t.accountId
            LEFT JOIN accounts ta ON ta.id = t.toAccountId
            LEFT JOIN categories c ON c.id = t.categoryId
            LEFT JOIN projects p ON p.id = t.projectId
            LEFT JOIN lend_borrow lb ON lb.id = t.lendBorrowId
            LEFT JOIN people pe ON pe.id = lb.personId
        """

        const val ROW_SELECT = """
            SELECT t.*, c.name AS categoryName, c.nameResKey AS categoryNameKey, c.icon AS categoryIcon,
              c.color AS categoryColor, a.name AS accountName, ta.name AS toAccountName, ta.currency AS toCurrency,
              p.name AS projectName, p.icon AS projectIcon, pe.name AS personName
            $ROW_FROM
        """

        /** For [FoundTotals]. */
        const val SUMS_SELECT = """
            SELECT COUNT(*) AS count,
              COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' AND t.lendBorrowId IS NULL THEN t.baseAmountMinor END), 0) AS expenseMinor,
              COALESCE(SUM(CASE WHEN t.type = 'INCOME' AND t.lendBorrowId IS NULL THEN t.baseAmountMinor END), 0) AS incomeMinor
            $ROW_FROM
        """
    }
}
