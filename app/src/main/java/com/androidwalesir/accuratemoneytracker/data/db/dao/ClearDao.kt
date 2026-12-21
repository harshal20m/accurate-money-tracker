package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import com.androidwalesir.accuratemoneytracker.data.db.entity.LendBorrowEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.TransactionType
import kotlinx.coroutines.flow.Flow

/** A day with entries, for choosing what to clear. [spentMinor] is in the base currency, without loans. */
data class DayCount(val day: Int, val count: Int, val spentMinor: Long)

data class ClearRow(
    val id: Long, val day: Int, val type: TransactionType, val amountMinor: Long, val toAmountMinor: Long?,
    val accountId: Long, val toAccountId: Long?, val loanId: Long?, val isDeleted: Boolean,
)

/** Deleting for good (Settings → Clear data). Everything else in the app only marks entries as deleted. */
@Dao
interface ClearDao {
    @Query(
        """
        SELECT localDate AS day, COUNT(*) AS count,
          COALESCE(SUM(CASE WHEN type = 'EXPENSE' AND lendBorrowId IS NULL THEN baseAmountMinor END), 0) AS spentMinor
        FROM transactions WHERE isDeleted = 0 GROUP BY localDate ORDER BY localDate DESC
        """
    )
    fun observeDays(): Flow<List<DayCount>>

    @Query("SELECT id, localDate AS day, type, amountMinor, toAmountMinor, accountId, toAccountId, lendBorrowId AS loanId, isDeleted FROM transactions")
    suspend fun entries(): List<ClearRow>

    @Query("SELECT * FROM lend_borrow")
    suspend fun loans(): List<LendBorrowEntity>

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteEntries(ids: List<Long>)

    @Query("DELETE FROM lend_borrow WHERE id IN (:ids)")
    suspend fun deleteLoans(ids: List<Long>)

    @Query("DELETE FROM people WHERE id NOT IN (SELECT personId FROM lend_borrow)")
    suspend fun deletePeopleWithoutLoans()

    @Query("DELETE FROM import_batches WHERE id NOT IN (SELECT importBatchId FROM transactions WHERE importBatchId IS NOT NULL)")
    suspend fun deleteEmptyImports()

    @Query("UPDATE accounts SET openingBalanceMinor = openingBalanceMinor + :minor, updatedAt = :now WHERE id = :id")
    suspend fun addToOpening(id: Long, minor: Long, now: Long)

    /** The details of handled bank messages go; the hash stays until the normal clean-up, so a repeated alert isn't new. */
    @Query(
        """
        UPDATE detected_transactions SET status = CASE status WHEN 'MERGED' THEN 'MERGED' ELSE 'REMOVED' END,
          merchant = NULL, rawText = NULL, last4 = NULL, accountId = NULL, toAccountId = NULL, categoryId = NULL, projectId = NULL
        WHERE status IN ('ACCEPTED', 'REJECTED', 'MERGED') AND localDate IN (:days)
        """
    )
    suspend fun forgetMessages(days: List<Int>)
}
