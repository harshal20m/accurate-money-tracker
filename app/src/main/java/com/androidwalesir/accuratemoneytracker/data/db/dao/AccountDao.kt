package com.androidwalesir.accuratemoneytracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountEntity
import com.androidwalesir.accuratemoneytracker.data.db.entity.AccountWithBalance
import com.androidwalesir.accuratemoneytracker.domain.CardMove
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

    /** What came onto the cards with a statement day and what was paid with them, by day. */
    @Query(
        """
        SELECT accountId, day, SUM(inMinor) AS inMinor, SUM(outMinor) AS outMinor FROM (
          SELECT t.accountId AS accountId, t.localDate AS day,
            CASE t.type WHEN 'INCOME' THEN t.amountMinor ELSE 0 END AS inMinor, CASE t.type WHEN 'INCOME' THEN 0 ELSE t.amountMinor END AS outMinor
          FROM transactions t WHERE t.isDeleted = 0 AND t.localDate >= :fromDay
          UNION ALL
          SELECT t.toAccountId, t.localDate, COALESCE(t.toAmountMinor, t.amountMinor), 0
          FROM transactions t WHERE t.isDeleted = 0 AND t.type = 'TRANSFER' AND t.toAccountId IS NOT NULL AND t.localDate >= :fromDay
        ) WHERE accountId IN (SELECT id FROM accounts WHERE type = 'CREDIT_CARD' AND statementDay IS NOT NULL)
        GROUP BY accountId, day
        """
    )
    fun observeCardMoves(fromDay: Int): Flow<List<CardMove>>

    /** The account the last payment to this card came from. */
    @Query("SELECT accountId FROM transactions WHERE toAccountId = :cardId AND type = 'TRANSFER' AND isDeleted = 0 ORDER BY localDate DESC, id DESC LIMIT 1")
    suspend fun lastPaidFrom(cardId: Long): Long?

    @Query("UPDATE accounts SET openingBalanceMinor = openingBalanceMinor + :byMinor, updatedAt = :now WHERE id = :id")
    suspend fun shiftOpening(id: Long, byMinor: Long, now: Long)

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)
}
