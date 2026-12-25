package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    /** Balance = opening + income − expense − transfers out + transfers in (in each account's own currency). */
    @Query(
        """
        SELECT a.*,
          a.openingBalanceMinor
          + COALESCE((SELECT SUM(CASE t.type WHEN 'INCOME' THEN t.amountMinor ELSE -t.amountMinor END)
                      FROM transactions t WHERE t.accountId = a.id AND t.isDeleted = 0), 0)
          + COALESCE((SELECT SUM(COALESCE(t.toAmountMinor, t.amountMinor))
                      FROM transactions t WHERE t.toAccountId = a.id AND t.type = 'TRANSFER' AND t.isDeleted = 0), 0)
            AS balanceMinor,
          (SELECT COUNT(*) FROM transactions t WHERE t.accountId = a.id OR t.toAccountId = a.id) AS transactionCount
        FROM accounts a
        WHERE (:includeArchived = 1 OR a.isArchived = 0)
        ORDER BY a.isArchived, a.sortOrder, a.id
        """
    )
    fun observeWithBalances(includeArchived: Boolean = false): Flow<List<AccountWithBalance>>

    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY sortOrder, id")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Long): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM accounts")
    suspend fun nextSortOrder(): Int

    /** Entries (deleted ones too) and recurring payments with this account. */
    @Query(
        """
        SELECT (SELECT COUNT(*) FROM transactions WHERE accountId = :id OR toAccountId = :id)
             + (SELECT COUNT(*) FROM recurring_rules WHERE accountId = :id)
        """
    )
    suspend fun useCount(id: Long): Int

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)
}
